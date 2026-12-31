/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.focus

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.IBinder
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.ai.AiSettingsManager
import com.frerox.toolz.data.ai.MessageContent
import com.frerox.toolz.data.ai.OpenAiMessage
import com.frerox.toolz.data.ai.OpenAiRequest
import com.frerox.toolz.data.ai.OpenAiService
import com.frerox.toolz.data.ai.ResponseFormat
import com.frerox.toolz.data.focus.AppCategory
import com.frerox.toolz.data.focus.AppLimit
import com.frerox.toolz.data.focus.AppLimitRepository
import com.frerox.toolz.data.focus.AppUsageInfo
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.data.focus.FocusPermissionChecks
import com.frerox.toolz.data.focus.FocusPrefsLocks
import com.frerox.toolz.data.focus.UsageStatsRepository
import com.frerox.toolz.data.focus.WeekSummaryMetrics
import com.frerox.toolz.data.focus.computeFocusStreakDays
import com.frerox.toolz.data.focus.computeWeekSummary
import com.frerox.toolz.data.focus.validateFocusMinutes
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.ToolService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.*
import javax.inject.Inject

// ─────────────────────────────────────────────────────────────
//  Over-limit status — consumed by the accessibility service
// ─────────────────────────────────────────────────────────────

data class OverLimitStatus(
    val isOverLimit : Boolean,
    val usageMillis : Long,
    val limitMillis : Long,
    /** 0..2f — values > 1.0 mean limit is exceeded. */
    val percentUsed : Float,
)

// ─────────────────────────────────────────────────────────────
//  Focus session state (persisted via SettingsRepository + ToolService)
// ─────────────────────────────────────────────────────────────

enum class FocusSessionState { IDLE, RUNNING, PAUSED, COMPLETED }

enum class FocusCategoryFilter { ALL, FOCUS, DISTRACTION, LIMITED, BLOCKED }

enum class FocusSortOrder { USAGE_DESC, NAME_ASC, LIMIT_FIRST }

data class FocusInsightTip(
    val title: String,
    val action: String,
    val impact: String,
    val packageName: String? = null,
    val suggestedLimitMinutes: Int? = null,
)

data class FocusInsightReport(
    val summary: String,
    val timeframeLabel: String,
    val tips: List<FocusInsightTip>,
)

sealed interface AiInsightsUiState {
    data object Idle : AiInsightsUiState
    data object Loading : AiInsightsUiState
    data class Ready(val report: FocusInsightReport) : AiInsightsUiState
    data object Offline : AiInsightsUiState
    data object MissingKey : AiInsightsUiState
    data class Error(val message: String) : AiInsightsUiState
}

data class FocusSessionUiState(
    val state: FocusSessionState = FocusSessionState.IDLE,
    val totalMillis: Long = 25 * 60_000L,
    val remainingMillis: Long = 25 * 60_000L,
)

// ─────────────────────────────────────────────────────────────
//  ViewModel
// ─────────────────────────────────────────────────────────────

@OptIn(FlowPreview::class)
@HiltViewModel
class FocusFlowViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLimitRepository : AppLimitRepository,
    private val settingsRepository : SettingsRepository,
    private val openAiService      : OpenAiService,
    private val aiSettingsManager  : AiSettingsManager,
    private val usageRepository    : UsageStatsRepository,
) : ViewModel() {

    companion object {
        private const val TAG               = "FocusFlowViewModel"
        private const val AI_MODEL_PRIMARY  = "openai/gpt-oss-120b"
        private const val AI_MODEL_FALLBACK = "openai/gpt-oss-20b"
        private const val GROQ_URL          = "https://api.groq.com/openai/v1/chat/completions"
        // SharedPreferences file + key for persisting AI-generated categories
        private const val PREFS_AI_CACHE    = "focus_ai_category_cache"
        private const val KEY_CATEGORIES    = "categories_json"
        private const val PREFS_USAGE_CACHE = "focus_daily_usage_cache"

        private val EXCLUDED_PACKAGES = emptySet<String>() // Moved to UsageStatsRepository
    }

    // ── Persistent AI category cache ───────────────────────────────────────
    // Lazy: getSharedPreferences does disk IO, never on the main thread at construction.
    private val aiPrefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_AI_CACHE, Context.MODE_PRIVATE)
    }

    // ── Local daily usage history cache ──────────────────────────────────
    private val usagePrefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_USAGE_CACHE, Context.MODE_PRIVATE)
    }

    // ── Internal state ─────────────────────────────────────────────────────

    // Memoized PM labels for limit-only rows (combine transform re-runs per emission).
    private val labelCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val _rawStats          = MutableStateFlow<List<AppUsageInfo>>(emptyList())
    private val _isWeekly          = MutableStateFlow(false)
    val isWeekly                   = _isWeekly.asStateFlow()

    private val _productivityScore = MutableStateFlow(0)
    val productivityScore: StateFlow<Int> = _productivityScore.asStateFlow()

    private val _hasUsagePermission = MutableStateFlow(false)
    val hasUsagePermission: StateFlow<Boolean> = _hasUsagePermission.asStateFlow()

    private val _isFullyAuthorized = MutableStateFlow(false)
    val isFullyAuthorized: StateFlow<Boolean> = _isFullyAuthorized.asStateFlow()

    /**
     * AI-determined categories. Loaded async from SharedPreferences on init
     * (never blocking construction) so first frames stay jank-free.
     * User-set mappings always take priority over this cache.
     */
    private val _aiCategoryCache = MutableStateFlow<Map<String, AppCategory>>(emptyMap())
    private val _aiCacheReady = MutableStateFlow(false)
    val aiCacheReady: StateFlow<Boolean> = _aiCacheReady.asStateFlow()

    private val _isAiClassifying = MutableStateFlow(false)
    val isAiClassifying: StateFlow<Boolean> = _isAiClassifying.asStateFlow()

    private val _screenTips = MutableStateFlow<String?>(null)
    val screenTips = _screenTips.asStateFlow()

    private val _insightsState = MutableStateFlow<AiInsightsUiState>(AiInsightsUiState.Idle)
    val insightsState: StateFlow<AiInsightsUiState> = _insightsState.asStateFlow()

    private val _isLoadingTips = MutableStateFlow(false)
    val isLoadingTips = _isLoadingTips.asStateFlow()

    val aiClassifiedPackages: StateFlow<Set<String>> = _aiCategoryCache
        .map { it.keys.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    // ── Focus session state (NEW) ───────────────────────────────────────────

    private val _focusSession = MutableStateFlow(FocusSessionUiState())
    val focusSession: StateFlow<FocusSessionUiState> = _focusSession.asStateFlow()

    // User-visible session start errors (missing permission, service not ready).
    // Consumed by the screen via snackbar.
    private val _sessionError = MutableStateFlow<String?>(null)
    val sessionError: StateFlow<String?> = _sessionError.asStateFlow()
    fun consumeSessionError() { _sessionError.value = null }

    private var toolService: ToolService? = null
    private var isBound = false
    private var pendingSessionMinutes: Int? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as ToolService.LocalBinder
            toolService = binder.getService()
            isBound = true
            bindPomodoroFlows(binder.getService())
            // A start requested before bind completed must not orphan the
            // session flag (active=true with no timer = infinite block).
            pendingSessionMinutes?.let { minutes ->
                pendingSessionMinutes = null
                startFocusSession(minutes)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            toolService = null
            isBound = false
        }
    }

    private var wasPomodoroActiveInFlow = false
    private var isSessionPausedExplicitly = false
    private var persistedSessionTotalMs: Long = 0L
    private var persistedSessionRemainingMs: Long = 0L
    private var sessionJob: kotlinx.coroutines.Job? = null

    private fun bindPomodoroFlows(service: ToolService) {
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            // Hydrate persisted pause state first so returning after navigation or
            // process death restores the exact paused Focus Flow session.
            val savedPaused = runCatching { settingsRepository.focusFlowSessionPaused.first() }.getOrDefault(false)
            val savedActive = runCatching { settingsRepository.focusFlowSessionActive.first() }.getOrDefault(false)
            val savedTotal = runCatching { settingsRepository.focusFlowSessionTotalMs.first() }.getOrDefault(0L)
            val savedRemaining = runCatching { settingsRepository.focusFlowSessionRemainingMs.first() }.getOrDefault(0L)

            if (savedPaused && savedRemaining > 0L && !service.isPomodoroRunning.value) {
                isSessionPausedExplicitly = true
                persistedSessionTotalMs = maxOf(savedTotal, savedRemaining)
                persistedSessionRemainingMs = savedRemaining
                wasPomodoroActiveInFlow = true
                _focusSession.value = FocusSessionUiState(
                    state = FocusSessionState.PAUSED,
                    totalMillis = persistedSessionTotalMs,
                    remainingMillis = savedRemaining,
                )
                FocusEnforcementState.setSessionActive(false)
            } else if (savedActive && !service.isPomodoroRunning.value && !savedPaused) {
                // Orphaned active flag with no running timer: clear safely.
                FocusEnforcementState.setSessionActive(false)
                settingsRepository.clearFocusFlowSessionState()
            }

            combine(
                service.pomodoroRemaining,
                service.pomodoroTotalMs,
                service.isPomodoroRunning,
                service.pomodoroModeState,
            ) { remaining, total, running, _ ->
                val effectiveTotal = if (isSessionPausedExplicitly && persistedSessionTotalMs > 0L) {
                    persistedSessionTotalMs
                } else {
                    total.coerceAtLeast(1L)
                }
                val effectiveRemaining = if (isSessionPausedExplicitly && !running && persistedSessionRemainingMs > 0L) {
                    persistedSessionRemainingMs
                } else {
                    remaining.coerceAtLeast(0L)
                }
                val state = when {
                    running -> FocusSessionState.RUNNING
                    isSessionPausedExplicitly && effectiveRemaining > 0L -> FocusSessionState.PAUSED
                    effectiveRemaining <= 0L && wasPomodoroActiveInFlow -> FocusSessionState.COMPLETED
                    effectiveRemaining < effectiveTotal && wasPomodoroActiveInFlow -> FocusSessionState.PAUSED
                    else -> FocusSessionState.IDLE
                }
                FocusSessionUiState(
                    state = state,
                    totalMillis = effectiveTotal,
                    remainingMillis = effectiveRemaining,
                )
            }.collect { uiState ->
                if (uiState.state == FocusSessionState.RUNNING) {
                    isSessionPausedExplicitly = false
                    persistedSessionTotalMs = uiState.totalMillis
                    persistedSessionRemainingMs = uiState.remainingMillis
                    wasPomodoroActiveInFlow = true
                    FocusEnforcementState.setSessionActive(true)
                } else if (uiState.state == FocusSessionState.PAUSED) {
                    wasPomodoroActiveInFlow = true
                    FocusEnforcementState.setSessionActive(false)
                } else if (wasPomodoroActiveInFlow &&
                    (uiState.state == FocusSessionState.IDLE || uiState.state == FocusSessionState.COMPLETED)
                ) {
                    wasPomodoroActiveInFlow = false
                    isSessionPausedExplicitly = false
                    persistedSessionTotalMs = 0L
                    persistedSessionRemainingMs = 0L
                    FocusEnforcementState.setSessionActive(false)
                    settingsRepository.clearFocusFlowSessionState()
                }
                _focusSession.value = uiState
            }
        }
    }

    fun startFocusSession(minutes: Int) {
        val safeMinutes = validateFocusMinutes(minutes)
        if (safeMinutes == null) {
            _sessionError.value = "invalid_duration"
            return
        }
        val totalMs = safeMinutes * 60_000L
        viewModelScope.launch {
            if (!FocusPermissionChecks.hasUsageStatsPermissionSafe(context)) {
                _sessionError.value = "usage_required"
                return@launch
            }
            if (!FocusPermissionChecks.canDrawOverlaysSafe(context)) {
                _sessionError.value = "overlay_required"
                return@launch
            }
            if (!FocusPermissionChecks.isFocusAccessibilityEnabled(context)) {
                _sessionError.value = "a11y_required"
                return@launch
            }
            val svc = toolService
            if (svc == null) {
                pendingSessionMinutes = safeMinutes
                _sessionError.value = "service_not_ready"
                return@launch
            }
            try {
                svc.startPomodoro(totalMs, "WORK", preserveTotalMs = false)
            } catch (_: Exception) {
                _sessionError.value = "service_not_ready"
                return@launch
            }
            isSessionPausedExplicitly = false
            persistedSessionTotalMs = totalMs
            persistedSessionRemainingMs = totalMs
            wasPomodoroActiveInFlow = true
            _focusSession.value = FocusSessionUiState(
                state = FocusSessionState.RUNNING,
                totalMillis = totalMs,
                remainingMillis = totalMs,
            )
            FocusEnforcementState.setSessionActive(true)
            settingsRepository.saveFocusFlowSessionState(
                active = true,
                paused = false,
                totalMs = totalMs,
                remainingMs = totalMs,
            )
        }
    }

    fun togglePauseFocusSession() {
        val service = toolService
        if (service == null) {
            _sessionError.value = "service_not_ready"
            return
        }
        if (service.isPomodoroRunning.value) {
            isSessionPausedExplicitly = true
            service.pausePomodoro()
            val remaining = service.pomodoroRemaining.value.coerceAtLeast(1_000L)
            val total = maxOf(
                persistedSessionTotalMs,
                service.pomodoroTotalMs.value,
                remaining,
            )
            persistedSessionTotalMs = total
            persistedSessionRemainingMs = remaining
            wasPomodoroActiveInFlow = true
            _focusSession.value = FocusSessionUiState(
                state = FocusSessionState.PAUSED,
                totalMillis = total,
                remainingMillis = remaining,
            )
            FocusEnforcementState.setSessionActive(false)
            viewModelScope.launch {
                settingsRepository.saveFocusFlowSessionState(
                    active = false,
                    paused = true,
                    totalMs = total,
                    remainingMs = remaining,
                )
            }
        } else {
            val remaining = if (persistedSessionRemainingMs > 0L) {
                persistedSessionRemainingMs
            } else {
                _focusSession.value.remainingMillis.coerceAtLeast(1_000L)
            }
            val total = maxOf(persistedSessionTotalMs, _focusSession.value.totalMillis, remaining)
            isSessionPausedExplicitly = false
            persistedSessionTotalMs = total
            persistedSessionRemainingMs = remaining
            wasPomodoroActiveInFlow = true
            service.startPomodoro(remaining, "WORK", preserveTotalMs = true)
            _focusSession.value = FocusSessionUiState(
                state = FocusSessionState.RUNNING,
                totalMillis = total,
                remainingMillis = remaining,
            )
            FocusEnforcementState.setSessionActive(true)
            viewModelScope.launch {
                settingsRepository.saveFocusFlowSessionState(
                    active = true,
                    paused = false,
                    totalMs = total,
                    remainingMs = remaining,
                )
            }
        }
    }

    fun cancelFocusSession() {
        isSessionPausedExplicitly = false
        wasPomodoroActiveInFlow = false
        persistedSessionTotalMs = 0L
        persistedSessionRemainingMs = 0L
        _focusSession.value = FocusSessionUiState(state = FocusSessionState.IDLE)
        viewModelScope.launch {
            FocusEnforcementState.setSessionActive(false)
            settingsRepository.clearFocusFlowSessionState()
            toolService?.resetPomodoro()
        }
    }

    fun dismissCompletedSession() {
        isSessionPausedExplicitly = false
        wasPomodoroActiveInFlow = false
        persistedSessionTotalMs = 0L
        persistedSessionRemainingMs = 0L
        _focusSession.value = FocusSessionUiState(state = FocusSessionState.IDLE)
        viewModelScope.launch {
            FocusEnforcementState.setSessionActive(false)
            settingsRepository.clearFocusFlowSessionState()
            toolService?.resetPomodoro()
        }
    }

    fun resetAllFocusData() {
        isSessionPausedExplicitly = false
        wasPomodoroActiveInFlow = false
        persistedSessionTotalMs = 0L
        persistedSessionRemainingMs = 0L
        _focusSession.value = FocusSessionUiState(state = FocusSessionState.IDLE)
        viewModelScope.launch {
            FocusEnforcementState.setSessionActive(false)
            try { settingsRepository.clearFocusFlowSessionState() } catch (_: Exception) {}
            try { toolService?.resetPomodoro() } catch (_: Exception) {}
            appLimitRepository.deleteAllLimits()
            settingsRepository.clearFocusMappings()
            _aiCategoryCache.value = emptyMap()
            saveAiCacheToPrefs(emptyMap())
            refreshStats()
        }
    }

    // ── Settings / DB flows ────────────────────────────────────────────────

    private val _performanceMode = settingsRepository.performanceMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _appLimits = appLimitRepository.allLimits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val userMappings = settingsRepository.appCategoryMappings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val appNameMappings = settingsRepository.appNameMappings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val manuallyBlockedPackages = settingsRepository.focusManuallyBlockedPackages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val customInstructions = settingsRepository.focusAiCustomInstructions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val offlineModeEnabled: Flow<Boolean> = settingsRepository.offlineModeEnabled

    // ── Combined stats ─────────────────────────────────────────────────────

    /**
     * Primary data source for the UI. Merges raw stats with limits, user
     * mappings, custom names, and AI categories — in that priority order.
     *
     * [distinctUntilChanged] prevents redundant UI recompositions and is the
     * first line of defence against overlay flicker.
     */
    val combinedUsageStats: Flow<List<AppUsageInfo>> = combine(
        _rawStats, _appLimits, userMappings, appNameMappings, _aiCategoryCache
    ) { stats, limits, mappings, nameMap, aiCache ->

        val pm       = context.packageManager
        val statsMap = stats.associateBy { it.packageName }.toMutableMap()

        // Ensure apps with active limits are always visible even with 0 usage
        limits.forEach { limit ->
            if (!statsMap.containsKey(limit.packageName)) {
                // Memoized: this transform re-runs on every upstream emission.
                val displayName = labelCache.getOrPut(limit.packageName) {
                    try {
                        pm.getApplicationLabel(pm.getApplicationInfo(limit.packageName, 0)).toString()
                    } catch (_: Exception) { limit.packageName }
                }
                statsMap[limit.packageName] = AppUsageInfo(
                    packageName     = limit.packageName,
                    appName         = nameMap[limit.packageName] ?: displayName,
                    usageTimeMillis = 0L,
                )
            }
        }

        statsMap.values.map { stat ->
            val limit = limits.find { it.packageName == stat.packageName }
            // Priority: user-set → AI cache → heuristic (matches FocusFlowAccessibilityService)
            val category = when {
                mappings.containsKey(stat.packageName) -> when {
                    mappings[stat.packageName].equals("Productive", ignoreCase = true) -> AppCategory.TOOLZ
                    mappings[stat.packageName].equals("Distraction", ignoreCase = true) -> AppCategory.DISTRACTION
                    else -> aiCache[stat.packageName] ?: guessCategory(stat.packageName)
                }
                aiCache.containsKey(stat.packageName) -> aiCache.getValue(stat.packageName)
                else -> guessCategory(stat.packageName)
            }

            stat.copy(
                appName        = nameMap[stat.packageName] ?: stat.appName,
                limitMillis    = limit?.limitMillis,
                isLimitEnabled = limit?.isEnabled ?: true,
                category       = category,
            )
        }
    }.combine(_focusSession) { stats, session ->
        stats to session
    }.combine(
        combine(
            FocusEnforcementState.snoozeSnapshot,
            FocusEnforcementState.globalSnoozeUntil,
            manuallyBlockedPackages,
        ) { pkgSnoozes, globalUntil, manualBlocked -> Triple(pkgSnoozes, globalUntil, manualBlocked) }
    ) { (stats, session), (_, _, manualBlocked) ->
        val now = System.currentTimeMillis()
        val globalSnoozed = FocusEnforcementState.isGloballySnoozed(now)
        stats.map { stat ->
            val isManual = manualBlocked.contains(stat.packageName)
            val isSnoozed = globalSnoozed || FocusEnforcementState.isSnoozed(stat.packageName, now)
            val activeLimit = stat.limitMillis?.takeIf { stat.isLimitEnabled && it > 0L }
            val isOverLimit = activeLimit != null && stat.todayUsageTimeMillis >= activeLimit
            val isSessionBlocked = session.state == FocusSessionState.RUNNING && stat.category == AppCategory.DISTRACTION

            stat.copy(
                isSnoozed = isSnoozed,
                isManuallyBlocked = isManual,
                isBlocked = !isSnoozed && (isManual || isOverLimit || isSessionBlocked),
            )
        }.sortedByDescending { it.usageTimeMillis }
    }.distinctUntilChanged()

    private val _categoryFilter = MutableStateFlow(FocusCategoryFilter.ALL)
    val categoryFilter: StateFlow<FocusCategoryFilter> = _categoryFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow(FocusSortOrder.USAGE_DESC)
    val sortOrder: StateFlow<FocusSortOrder> = _sortOrder.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    fun setCategoryFilter(filter: FocusCategoryFilter) { _categoryFilter.value = filter }
    fun setSortOrder(order: FocusSortOrder) { _sortOrder.value = order }
    fun setSearchQuery(query: String) { _searchQuery.value = query }

    val filteredUsageStats: StateFlow<List<AppUsageInfo>> = combine(
        combinedUsageStats,
        _categoryFilter,
        _sortOrder,
        _searchQuery,
    ) { stats, filter, sort, query ->
        val trimmed = query.trim().lowercase()
        val filtered = stats.filter { info ->
            val matchesQuery = trimmed.isEmpty() ||
                info.appName.lowercase().contains(trimmed) ||
                info.packageName.lowercase().contains(trimmed)
            val matchesFilter = when (filter) {
                FocusCategoryFilter.ALL -> true
                FocusCategoryFilter.FOCUS -> info.category == AppCategory.TOOLZ
                FocusCategoryFilter.DISTRACTION -> info.category == AppCategory.DISTRACTION
                FocusCategoryFilter.LIMITED -> info.limitMillis != null && info.limitMillis > 0L
                FocusCategoryFilter.BLOCKED -> info.isManuallyBlocked || info.isBlocked
            }
            matchesQuery && matchesFilter
        }
        when (sort) {
            FocusSortOrder.USAGE_DESC -> filtered.sortedByDescending { it.usageTimeMillis }
            FocusSortOrder.NAME_ASC -> filtered.sortedBy { it.appName.lowercase() }
            FocusSortOrder.LIMIT_FIRST -> filtered.sortedWith(
                compareByDescending<AppUsageInfo> { it.limitMillis != null && it.limitMillis > 0L }
                    .thenByDescending { it.usageTimeMillis }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val top5Apps: StateFlow<List<AppUsageInfo>> = combinedUsageStats
        .map { it.take(5) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blockedApps: StateFlow<List<AppUsageInfo>> = combinedUsageStats
        .map { stats -> stats.filter { it.isBlocked } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Debounced over-limit map for the accessibility service.
     */
    val appsOverLimit: StateFlow<Map<String, OverLimitStatus>> = combinedUsageStats
        .map { stats ->
            stats
                .filter { it.limitMillis != null && it.isLimitEnabled && it.limitMillis > 0 }
                .associate { info ->
                    val pct = (info.usageTimeMillis.toFloat() / info.limitMillis!!).coerceIn(0f, 2f)
                    info.packageName to OverLimitStatus(
                        isOverLimit = info.usageTimeMillis >= info.limitMillis,
                        usageMillis = info.usageTimeMillis,
                        limitMillis = info.limitMillis,
                        percentUsed = pct,
                    )
                }
        }
        .distinctUntilChanged()
        .debounce(2_500L)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // ── Weekly bars state ────────────────────────────────────────────────
    // Declared BEFORE init: init launches `refreshWeeklyBars()` on
    // Dispatchers.Main.immediate, which runs eagerly on the constructing
    // thread — any state touched there must already be initialized, or the
    // first access NPEs outside the function's try/catch and crashes on open.

    data class DailyLocalStat(
        val date: String,
        val totalMillis: Long,
        val topApps: List<Pair<String, Long>>,
        val dateKey: String = "",
        val dayLabel: String = "",
        val dayNumber: String = "",
        val focusMillis: Long = 0L,
        val distractionMillis: Long = 0L,
        val otherMillis: Long = 0L,
        val topAppsDetailed: List<Triple<String, String, Long>> = emptyList(),
    )

    private val _weeklyBars = MutableStateFlow<List<DailyLocalStat>>(emptyList())
    val weeklyBars: StateFlow<List<DailyLocalStat>> = _weeklyBars.asStateFlow()

    private val _previousWeekTotalMillis = MutableStateFlow(0L)
    val previousWeekTotalMillis: StateFlow<Long> = _previousWeekTotalMillis.asStateFlow()

    private val _selectedWeeklyDayIndex = MutableStateFlow(6)
    val selectedWeeklyDayIndex: StateFlow<Int> = _selectedWeeklyDayIndex.asStateFlow()
    fun selectWeeklyDay(index: Int) {
        _selectedWeeklyDayIndex.value = index.coerceIn(0, 6)
    }

    val weekSummary: StateFlow<WeekSummaryMetrics> = combine(
        _weeklyBars,
        _previousWeekTotalMillis,
    ) { bars, prevTotal ->
        computeWeekSummary(bars.map { it.totalMillis }, prevTotal)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        WeekSummaryMetrics(totalMs = 0L, dailyAvgMs = 0L, peakDayIndex = -1, deltaPercent = null),
    )

    val focusStreakDays: StateFlow<Int> = _weeklyBars
        .map { bars -> computeFocusStreakDays(bars.map { it.focusMillis to it.distractionMillis }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _weeklyBarsLoading = MutableStateFlow(true)
    val weeklyBarsLoading: StateFlow<Boolean> = _weeklyBarsLoading.asStateFlow()

    /** Synchronous snapshot for non-composable callers; composables collect [weeklyBars]. */
    fun getWeeklyLocalStats(): List<DailyLocalStat> = _weeklyBars.value

    // ── Init ───────────────────────────────────────────────────────────────

    init {
        // Load AI cache off the main thread; combinedUsageStats re-emits when it arrives.
        viewModelScope.launch(Dispatchers.IO) {
            _aiCategoryCache.value = loadAiCacheFromPrefs()
            _aiCacheReady.value = true
        }
        try {
            Intent(context, ToolService::class.java).also { intent ->
                context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }
        } catch (_: Exception) { /* bind retry happens on next start request */ }
        refreshStats()
        // Prewarm weekly bars in parallel so the weekly tab is instant on first open.
        viewModelScope.launch { refreshWeeklyBars() }

        // Auto-refresh adapts interval based on performance mode
        viewModelScope.launch {
            _performanceMode.collectLatest { perfMode ->
                while (true) {
                    kotlinx.coroutines.delay(if (perfMode) 60_000L else 30_000L)
                    refreshStats()
                }
            }
        }

        viewModelScope.launch {
            combinedUsageStats.collect { calculateProductivityScore(it) }
        }

        // Only trigger AI if there are unclassified apps and WiFi is available
        viewModelScope.launch {
            _rawStats.collectLatest { stats ->
                if (stats.isNotEmpty() && isWifiConnected()) {
                    categorizeAppsWithAi(stats)
                }
            }
        }
    }

    fun toggleWeekly(weekly: Boolean) {
        _isWeekly.value = weekly
        refreshStats()
    }

    private suspend fun refreshWeeklyBars() {
        _weeklyBarsLoading.value = true
        try {
            val (bars, prevTotal) = withContext(Dispatchers.IO) {
                loadWeeklyBars() to loadPreviousWeekTotal()
            }
            _weeklyBars.value = bars
            _previousWeekTotalMillis.value = prevTotal
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Weekly bars refresh failed; keeping previous", t)
        } finally {
            _weeklyBarsLoading.value = false
        }
    }

    fun categoryForPackage(pkg: String): AppCategory = resolveCategoryForPackage(pkg)

    private fun resolveCategoryForPackage(pkg: String): AppCategory {
        val mappings = userMappings.value
        val aiCache = _aiCategoryCache.value
        return when {
            mappings.containsKey(pkg) ->
                if (mappings[pkg] == "Productive") AppCategory.TOOLZ else AppCategory.DISTRACTION
            aiCache.containsKey(pkg) -> aiCache.getValue(pkg)
            else -> guessCategory(pkg)
        }
    }

    private fun loadPreviousWeekTotal(): Long {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -7)
        }
        val endMs = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -7)
        val startMs = cal.timeInMillis
        return usageRepository.queryTotalUsageInRange(startMs, endMs)
    }

    private fun loadWeeklyBars(): List<DailyLocalStat> {
        val result = mutableListOf<DailyLocalStat>()
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)
        val nameMap = appNameMappings.value

        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        for (i in 6 downTo 0) {
            val dCal = cal.clone() as Calendar
            dCal.add(Calendar.DAY_OF_YEAR, -i)

            val y = dCal.get(Calendar.YEAR)
            val m = dCal.get(Calendar.MONTH) + 1
            val d = dCal.get(Calendar.DAY_OF_MONTH)
            val key = String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
            val shortDate = runCatching {
                android.text.format.DateFormat.format("EEE dd", dCal).toString()
            }.getOrDefault(key)
            val dayLabel = runCatching {
                android.text.format.DateFormat.format("EEE", dCal).toString()
            }.getOrDefault(shortDate.take(3))
            val dayNum = d.toString()

            val dayStart = dCal.timeInMillis
            val dayEnd = if (i == 0) System.currentTimeMillis() else dayStart + 24 * 3600_000L

            var total = 0L
            var focusMs = 0L
            var distrMs = 0L
            var otherMs = 0L
            val detailedApps = mutableListOf<Triple<String, String, Long>>()

            val jsonStr = if (i == 0) null else runCatching { usagePrefs.getString(key, null) }.getOrNull()
            if (jsonStr != null) {
                try {
                    val array = org.json.JSONArray(jsonStr)
                    for (j in 0 until array.length()) {
                        val obj = array.getJSONObject(j)
                        val pkg = obj.optString("pkg", "")
                        val time = obj.optLong("time", 0L).coerceAtLeast(0L)
                        val name = if (pkg.isNotBlank()) (nameMap[pkg] ?: obj.optString("name", pkg)) else obj.optString("name", "")
                        if (time <= 0L) continue
                        total += time
                        if (pkg.isNotBlank()) {
                            when (resolveCategoryForPackage(pkg)) {
                                AppCategory.TOOLZ -> focusMs += time
                                AppCategory.DISTRACTION -> distrMs += time
                                AppCategory.OTHER -> otherMs += time
                            }
                            detailedApps.add(Triple(pkg, name, time))
                        } else {
                            otherMs += time
                            detailedApps.add(Triple("", name, time))
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed pulling daily usage for $key", e)
                }
            }

            // Backfill today or missing cache days with real event data.
            if (total <= 0L || i == 0) {
                val live = try {
                    usageRepository.queryDailyByEvents(dayStart, dayEnd)
                } catch (_: Exception) {
                    emptyList()
                }
                if (live.isNotEmpty()) {
                    total = 0L
                    focusMs = 0L
                    distrMs = 0L
                    otherMs = 0L
                    detailedApps.clear()
                    live.forEach { info ->
                        val t = info.usageTimeMillis.coerceAtLeast(0L)
                        if (t <= 0L) return@forEach
                        total += t
                        when (resolveCategoryForPackage(info.packageName)) {
                            AppCategory.TOOLZ -> focusMs += t
                            AppCategory.DISTRACTION -> distrMs += t
                            AppCategory.OTHER -> otherMs += t
                        }
                        detailedApps.add(Triple(info.packageName, nameMap[info.packageName] ?: info.appName, t))
                    }
                } else if (total <= 0L) {
                    total = usageRepository.queryTotalUsageInRange(dayStart, dayEnd)
                    otherMs = total
                }
            }

            detailedApps.sortByDescending { it.third }
            result.add(
                DailyLocalStat(
                    date = shortDate,
                    totalMillis = total,
                    topApps = detailedApps.take(10).map { it.second to it.third },
                    dateKey = key,
                    dayLabel = dayLabel,
                    dayNumber = dayNum,
                    focusMillis = focusMs,
                    distractionMillis = distrMs,
                    otherMillis = otherMs,
                    topAppsDetailed = detailedApps.take(20),
                )
            )
        }
        return result
    }

    fun resetAppSettings(packageName: String) {
        viewModelScope.launch {
            removeAppLimit(packageName)
            settingsRepository.removeAppCategoryMapping(packageName)
            settingsRepository.setAppManuallyBlocked(packageName, false)
            FocusEnforcementState.clearSnooze(packageName)
            refreshStats()
        }
    }

    private fun saveDailyUsageLocally(dateKey: String, usageList: List<AppUsageInfo>) {
        try {
            val jsonArray = org.json.JSONArray()
            usageList.forEach { info ->
                val obj = JSONObject()
                obj.put("pkg", info.packageName)
                obj.put("name", info.appName)
                obj.put("time", info.usageTimeMillis)
                jsonArray.put(obj)
            }
            val payload = jsonArray.toString()
            // Shared file with FocusUsageWorker: guard against last-write-wins races.
            synchronized(FocusPrefsLocks.usageCacheLock) {
                usagePrefs.edit().putString(dateKey, payload).apply()
            }
        } catch(e: Exception) {
            Log.e(TAG, "Failed to save daily usage locally", e)
        }
    }

    /**
     * Clears all AI-generated categories (both in-memory and persisted) and
     * immediately re-triggers classification for the current app list.
     * Called when the user taps the refresh AI button.
     */
    fun refreshAiCategories() {
        _aiCategoryCache.value = emptyMap()
        saveAiCacheToPrefs(emptyMap())
        viewModelScope.launch {
            if (_rawStats.value.isNotEmpty() && isWifiConnected()) {
                categorizeAppsWithAi(_rawStats.value)
            }
        }
    }

    fun refreshStats() {
        viewModelScope.launch {
            val usageGranted = FocusPermissionChecks.hasUsageStatsPermissionSafe(context)
            val overlayGranted = FocusPermissionChecks.canDrawOverlaysSafe(context)
            val accessibilityGranted = FocusPermissionChecks.isFocusAccessibilityEnabled(context)
            _hasUsagePermission.value = usageGranted
            _isFullyAuthorized.value = usageGranted && overlayGranted && accessibilityGranted

            if (!usageGranted) {
                _rawStats.value = emptyList()
                return@launch
            }

            val now = System.currentTimeMillis()
            val tz  = TimeZone.getDefault()
            val cal = Calendar.getInstance(tz)

            val todayStr = String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

            cal.apply {
                if (_isWeekly.value) {
                    val dow = get(Calendar.DAY_OF_WEEK)
                    val daysFromMonday = (dow - Calendar.MONDAY + 7) % 7
                    add(Calendar.DAY_OF_YEAR, -daysFromMonday)
                }
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE,      0)
                set(Calendar.SECOND,      0)
                set(Calendar.MILLISECOND, 0)
            }
            val startTime = cal.timeInMillis

            val usageList = withContext(Dispatchers.IO) {
                if (_isWeekly.value) {
                    val weekly = usageRepository.queryWeeklyByAggregate(startTime, now)
                    // One batched IPC instead of N per-package scans (entry speed).
                    val todayMap = usageRepository.queryTodayUsageMap()
                    weekly.map { info ->
                        info.copy(todayUsageTimeMillis = todayMap[info.packageName] ?: 0L)
                    }
                } else {
                    val daily = usageRepository.queryDailyByEvents(startTime, now)
                    daily.map { it.copy(todayUsageTimeMillis = it.usageTimeMillis) }
                }
            }

            _rawStats.value = usageList
            if (!_isWeekly.value && usageList.isNotEmpty()) {
                saveDailyUsageLocally(todayStr, usageList)
                pruneGhostLimits()
            }
            // Keep the trailing-7-day bars fresh (today moves while the screen is open).
            viewModelScope.launch { refreshWeeklyBars() }
            if (usageList.isEmpty()) {
                Log.d(TAG, "No usage stats found. Check permissions or app usage today.")
            }
        }
    }

    fun setAppLimit(packageName: String, limitMinutes: Long) {
        if (packageName == context.packageName) return // Security: Toolz is immune to limits
        viewModelScope.launch {
            appLimitRepository.setLimit(AppLimit(packageName, limitMinutes * 60_000L, isEnabled = true))
            FocusEnforcementState.clearSnooze(packageName)
        }
    }

    fun toggleAppLimitEnabled(packageName: String, enabled: Boolean) {
        if (packageName == context.packageName) return
        viewModelScope.launch {
            val existing = appLimitRepository.getLimitForApp(packageName) ?: return@launch
            appLimitRepository.setLimit(existing.copy(isEnabled = enabled))
            if (!enabled) {
                FocusEnforcementState.markDismissed(packageName)
            }
        }
    }

    fun snoozeApp(packageName: String, minutes: Int = 5) {
        FocusEnforcementState.snoozePackage(packageName, minutes * 60_000L)
    }

    fun toggleManualBlock(packageName: String, blocked: Boolean) {
        if (packageName == context.packageName) return // Security: Toolz cannot block itself
        viewModelScope.launch {
            settingsRepository.setAppManuallyBlocked(packageName, blocked)
            if (blocked) {
                FocusEnforcementState.clearSnooze(packageName)
            } else {
                FocusEnforcementState.markDismissed(packageName)
            }
        }
    }

    fun clearAppSnooze(packageName: String) {
        FocusEnforcementState.clearSnooze(packageName)
    }

    fun removeAppLimit(packageName: String) {
        viewModelScope.launch {
            appLimitRepository.getLimitForApp(packageName)?.let {
                appLimitRepository.removeLimit(it)
            }
            FocusEnforcementState.clearSnooze(packageName)
        }
    }

    fun updateAppCategory(packageName: String, isProductive: Boolean) {
        if (packageName == context.packageName && !isProductive) return // Security: Toolz must be productive
        viewModelScope.launch {
            settingsRepository.setAppCategoryMapping(
                packageName,
                if (isProductive) "Productive" else "Distraction",
            )
        }
    }

    fun renameApp(packageName: String, customName: String) {
        viewModelScope.launch {
            settingsRepository.setAppNameMapping(packageName, customName)
        }
    }

    fun setCustomInstructions(instructions: String) {
        viewModelScope.launch {
            settingsRepository.setFocusAiCustomInstructions(instructions)
        }
    }

    // ── AI categorization ──────────────────────────────────────────────────

    private suspend fun categorizeAppsWithAi(apps: List<AppUsageInfo>) {
        if (settingsRepository.offlineModeEnabled.first()) return
        val currentMappings = userMappings.value
        val currentAiCache  = _aiCategoryCache.value

        // Only classify apps not covered by user mappings, AI cache, or heuristics
        val toClassify = apps.filter { info ->
            !currentMappings.containsKey(info.packageName) &&
                    !currentAiCache.containsKey(info.packageName) &&
                    guessCategory(info.packageName) == AppCategory.OTHER
        }

        if (toClassify.isEmpty()) return

        val groqKey = aiSettingsManager.getApiKey("Groq")
        if (groqKey.isBlank()) {
            Log.d(TAG, "Groq key not configured; skipping AI categorization")
            return
        }

        withContext(Dispatchers.IO) {
            _isAiClassifying.value = true

            val prompt    = buildClassificationPrompt(toClassify)
            val validPkgs = toClassify.map { it.packageName }

            for (model in listOf(AI_MODEL_FALLBACK, AI_MODEL_PRIMARY)) {
                try {
                    val request = OpenAiRequest(
                        model    = model,
                        messages = listOf(
                            OpenAiMessage("system", MessageContent.Text(
                                "You are an Android app classifier. " +
                                        "Classify apps as productive or distraction. " +
                                        "Reply ONLY with a valid JSON object. No prose."
                            )),
                            OpenAiMessage("user", MessageContent.Text(prompt)),
                        ),
                        maxTokens = 1024,
                        responseFormat = ResponseFormat("json_object"),
                    )

                    val raw = runGroqRequest(groqKey) { requestKey ->
                        openAiService.getChatCompletion(
                            url        = GROQ_URL,
                            authHeader = "Bearer $requestKey",
                            request    = request,
                        ).choices.firstOrNull()?.message?.content
                    } ?: continue

                    val parsed = parseClassificationResponse(raw, validPkgs)
                    if (parsed.isNotEmpty()) {
                        _aiCategoryCache.update { it + parsed }
                        saveAiCacheToPrefs(_aiCategoryCache.value)
                        Log.d(TAG, "AI classified ${parsed.size} apps via $model")
                        break
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "AI classification failed ($model): ${e.message}")
                }
            }

            _isAiClassifying.value = false
        }
    }

    private fun buildClassificationPrompt(apps: List<AppUsageInfo>): String = buildString {
        appendLine("Classify each Android app as 'productive' or 'distraction'.")
        appendLine("Productive: tools, utilities, work, education, finance, health, maps, email, calendar, notes.")
        appendLine("Distraction: social media, short-form video, games, entertainment streaming.")
        appendLine()
        appendLine("""Reply ONLY with JSON: {"pkg.name":"productive","pkg2":"distraction"}""")
        appendLine()
        apps.forEach { appendLine(""""${it.packageName}": "${it.appName}"""") }
    }

    fun generateScreenTips(forceRefresh: Boolean = false) {
        if (!forceRefresh && (_insightsState.value is AiInsightsUiState.Ready || _isLoadingTips.value)) return
        _isLoadingTips.value = true
        _insightsState.value = AiInsightsUiState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (settingsRepository.offlineModeEnabled.first()) {
                    _insightsState.value = AiInsightsUiState.Offline
                    _screenTips.value = null
                    return@launch
                }
                val groqKey = aiSettingsManager.getApiKey("Groq")
                if (groqKey.isBlank()) {
                    _insightsState.value = AiInsightsUiState.MissingKey
                    _screenTips.value = null
                    return@launch
                }

                val isWeeklyTab = _isWeekly.value
                val timeframeLabel = if (isWeeklyTab) "Last 7 days" else "Today"
                val stats = combinedUsageStats.first().sortedByDescending { it.usageTimeMillis }
                val totalMs = stats.sumOf { it.usageTimeMillis }
                val focusMs = stats.filter { it.category == AppCategory.TOOLZ }.sumOf { it.usageTimeMillis }
                val distrMs = stats.filter { it.category == AppCategory.DISTRACTION }.sumOf { it.usageTimeMillis }
                val top10Apps = stats.take(10)
                val customInstr = customInstructions.value.trim()
                val streak = focusStreakDays.value
                val delta = weekSummary.value.deltaPercent

                val fmt = { ms: Long ->
                    val mins = (ms / 60_000L).coerceAtLeast(0L)
                    val h = mins / 60L
                    val m = mins % 60L
                    if (h > 0L) "${h}h ${m}m" else "${m}m"
                }

                val appLines = if (top10Apps.isEmpty()) {
                    "No recorded app usage yet."
                } else {
                    top10Apps.joinToString("\n") { app ->
                        val limitNote = app.limitMillis?.takeIf { it > 0L }?.let { " | limit ${fmt(it)}" } ?: ""
                        "- ${app.appName} (${app.packageName}): ${fmt(app.usageTimeMillis)} | ${app.category.name}$limitNote"
                    }
                }

                val userContext = buildString {
                    appendLine("Timeframe: $timeframeLabel")
                    appendLine("Total screen time: ${fmt(totalMs)} | Focus: ${fmt(focusMs)} | Distraction: ${fmt(distrMs)}")
                    appendLine("Focus score: ${_productivityScore.value}% | Streak: ${streak}d")
                    if (isWeeklyTab && delta != null) {
                        appendLine("Week-over-week change: ${if (delta > 0) "+" else ""}$delta%")
                    }
                    appendLine("\nTop apps:")
                    appendLine(appLines)
                    if (customInstr.isNotBlank()) {
                        appendLine("\nUser goals: $customInstr")
                    }
                }

                val systemPrompt = "You are a concise, practical digital wellbeing coach. " +
                    "Return ONLY a valid JSON object matching this schema with no markdown, no code fences, and no emojis:\n" +
                    """{"summary":"One crisp sentence grounded in the numbers.","tips":[{"title":"Short 3-6 word title","action":"One concrete step the user can take today.","impact":"Why this helps based on their data.","packageName":"optional.pkg.name or null","suggestedLimitMinutes":30}]}"""

                var lastError: String? = null
                var report: FocusInsightReport? = null

                val attempts = listOf(
                    AI_MODEL_FALLBACK to true,
                    AI_MODEL_PRIMARY to true,
                    AI_MODEL_FALLBACK to false,
                    AI_MODEL_PRIMARY to false,
                )

                for ((model, useJsonMode) in attempts) {
                    try {
                        val request = OpenAiRequest(
                            model = model,
                            messages = listOf(
                                OpenAiMessage("system", MessageContent.Text(systemPrompt)),
                                OpenAiMessage(
                                    "user",
                                    MessageContent.Text("$userContext\n\nGenerate 3 specific, realistic tips. Use packageName only if it matches an app above. Include suggestedLimitMinutes (15-180) only for distraction apps without a tight limit.")
                                ),
                            ),
                            // Reasoning models on Groq spend tokens internally before outputting JSON.
                            maxTokens = 2048,
                            responseFormat = if (useJsonMode) ResponseFormat("json_object") else null,
                        )
                        val raw = runGroqRequest(groqKey) { key ->
                            openAiService.getChatCompletion(
                                url = GROQ_URL,
                                authHeader = "Bearer $key",
                                request = request,
                            ).choices.firstOrNull()?.message?.content
                        }
                        if (raw.isNullOrBlank()) {
                            lastError = "The AI returned an empty response."
                            continue
                        }

                        report = parseInsightsReport(raw, timeframeLabel, stats)
                            ?: parseInsightsFallback(raw, timeframeLabel)
                        if (report != null) break
                    } catch (e: Exception) {
                        lastError = humanizeAiError(e)
                        Log.w(TAG, "AI insights failed ($model, json=$useJsonMode): ${e.message}")
                    }
                }

                if (report != null) {
                    _insightsState.value = AiInsightsUiState.Ready(report)
                    _screenTips.value = report.summary
                } else {
                    _insightsState.value = AiInsightsUiState.Error(
                        lastError ?: "Could not generate insights right now. Try again in a moment."
                    )
                }
            } catch (e: Exception) {
                _insightsState.value = AiInsightsUiState.Error(
                    e.message ?: "Could not generate insights right now."
                )
            } finally {
                _isLoadingTips.value = false
            }
        }
    }

    private fun humanizeAiError(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("401") -> "Invalid Groq API key. Check your key in AI settings."
            msg.contains("429") -> "Rate limit reached on Groq. Wait a moment and try again."
            msg.contains("timeout", ignoreCase = true) -> "Connection timed out. Check your network and try again."
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to connect", ignoreCase = true) -> "No internet connection. Try again when online."
            else -> "Could not load insights right now. Please try again."
        }
    }

    private fun parseInsightsFallback(
        raw: String,
        timeframeLabel: String,
    ): FocusInsightReport? {
        val lines = raw.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").trim() }
            .filter { it.length >= 12 && !it.startsWith("{") && !it.startsWith("}") && !it.startsWith("```") }
        if (lines.isEmpty()) return null
        val tips = lines.take(3).mapIndexed { index, line ->
            val cleaned = line.replace(Regex("""^\d+[.)]\s*"""), "").replace("**", "").trim()
            val split = cleaned.split(":", limit = 2)
            if (split.size == 2 && split[0].length in 3..42) {
                FocusInsightTip(
                    title = split[0].trim(),
                    action = split[1].trim(),
                    impact = "",
                )
            } else {
                FocusInsightTip(
                    title = "Tip ${index + 1}",
                    action = cleaned,
                    impact = "",
                )
            }
        }
        return FocusInsightReport(
            summary = "Snapshot for $timeframeLabel based on your recent activity.",
            timeframeLabel = timeframeLabel,
            tips = tips,
        )
    }

    private fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    private fun parseInsightsReport(
        raw: String,
        timeframeLabel: String,
        knownApps: List<AppUsageInfo>,
    ): FocusInsightReport? {
        val cleaned = stripCodeFences(raw)
        val validPkgs = knownApps.map { it.packageName }.toSet()
        return try {
            val obj = JSONObject(cleaned)
            val summary = obj.optString("summary", "").trim()
            val arr = obj.optJSONArray("tips") ?: return null
            val tips = mutableListOf<FocusInsightTip>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title", "").trim()
                val action = item.optString("action", "").trim()
                val impact = item.optString("impact", "").trim()
                if (title.isBlank() || action.isBlank()) continue
                val pkg = item.optString("packageName", "")
                    .takeIf { it.isNotBlank() && it != "null" && it in validPkgs }
                val limit = item.optInt("suggestedLimitMinutes", -1)
                    .takeIf { pkg != null && it in 5..240 }
                tips.add(
                    FocusInsightTip(
                        title = title,
                        action = action,
                        impact = impact,
                        packageName = pkg,
                        suggestedLimitMinutes = limit,
                    )
                )
            }
            if (tips.isEmpty()) null
            else FocusInsightReport(
                summary = summary.ifBlank { "Focused snapshot for $timeframeLabel." },
                timeframeLabel = timeframeLabel,
                tips = tips.take(4),
            )
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun <T> runGroqRequest(
        initialKey: String,
        requestBlock: suspend (String) -> T,
    ): T {
        return requestBlock(initialKey)
    }

    private fun parseClassificationResponse(
        json: String,
        validPackages: List<String>,
    ): Map<String, AppCategory> {
        val cleaned = stripCodeFences(json)
        val result = mutableMapOf<String, AppCategory>()
        try {
            val obj = JSONObject(cleaned)
            val validSet = validPackages.toSet()
            obj.keys().forEach { pkg ->
                if (pkg in validSet) {
                    when (obj.optString(pkg, "").lowercase()) {
                        "productive", "toolz", "focus" -> result[pkg] = AppCategory.TOOLZ
                        "distraction" -> result[pkg] = AppCategory.DISTRACTION
                    }
                }
            }
        } catch (_: Exception) {
            Regex(""""([^"]+)"\s*:\s*"(productive|distraction|focus|toolz)"""", RegexOption.IGNORE_CASE)
                .findAll(cleaned)
                .forEach { match ->
                    val pkg = match.groupValues[1]
                    if (pkg in validPackages) {
                        val label = match.groupValues[2].lowercase()
                        result[pkg] = if (label == "distraction") AppCategory.DISTRACTION else AppCategory.TOOLZ
                    }
                }
        }
        return result
    }

    // ── AI cache persistence ───────────────────────────────────────────────

    private fun saveAiCacheToPrefs(cache: Map<String, AppCategory>) {
        try {
            val json = JSONObject().apply { cache.forEach { (k, v) -> put(k, v.name) } }
            val payload = json.toString()
            synchronized(FocusPrefsLocks.aiCacheLock) {
                aiPrefs.edit().putString(KEY_CATEGORIES, payload).apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist AI cache: ${e.message}")
        }
    }

    /**
     * Drops limits for packages that are no longer installed (best-effort).
     * Runs inside refreshStats' coroutine; never throws.
     */
    private suspend fun pruneGhostLimits() {
        try {
            val limits = withContext(Dispatchers.IO) {
                try { appLimitRepository.allLimits.first() } catch (_: Exception) { emptyList() }
            }
            if (limits.isEmpty()) return
            val pm = context.packageManager
            val self = context.packageName
            withContext(Dispatchers.IO) {
                limits.forEach { limit ->
                    try {
                        if (limit.packageName == self) return@forEach
                        if (pm.getLaunchIntentForPackage(limit.packageName) != null) return@forEach
                        // No launcher entry: keep work-profile/disabled apps, drop uninstalled ones.
                        try {
                            pm.getApplicationInfo(limit.packageName, 0)
                        } catch (_: PackageManager.NameNotFoundException) {
                            try {
                                appLimitRepository.getLimitForApp(limit.packageName)?.let {
                                    appLimitRepository.removeLimit(it)
                                }
                            } catch (_: Exception) {}
                        }
                    } catch (_: Exception) { /* best-effort only */ }
                }
            }
        } catch (_: Exception) { /* never break refresh for pruning */ }
    }

    private fun loadAiCacheFromPrefs(): Map<String, AppCategory> {
        val raw = aiPrefs.getString(KEY_CATEGORIES, null) ?: return emptyMap()
        return try {
            val json   = JSONObject(raw)
            val result = mutableMapOf<String, AppCategory>()
            json.keys().forEach { pkg ->
                val cat = AppCategory.entries.firstOrNull { it.name == json.getString(pkg) }
                if (cat != null) result[pkg] = cat
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load AI cache: ${e.message}")
            emptyMap()
        }
    }

    // ── Heuristics ─────────────────────────────────────────────────────────

    private fun guessCategory(packageName: String): AppCategory {
        val lower = packageName.lowercase()
        return when {
            lower == context.packageName.lowercase()         -> AppCategory.TOOLZ
            PRODUCTIVE_KEYWORDS.any  { lower.contains(it) } -> AppCategory.TOOLZ
            DISTRACTION_KEYWORDS.any { lower.contains(it) } -> AppCategory.DISTRACTION
            else                                             -> AppCategory.OTHER
        }
    }

    // ── Score ──────────────────────────────────────────────────────────────

    private fun calculateProductivityScore(list: List<AppUsageInfo>) {
        val toolz   = list.filter { it.category == AppCategory.TOOLZ       }.sumOf { it.usageTimeMillis }
        val distr   = list.filter { it.category == AppCategory.DISTRACTION }.sumOf { it.usageTimeMillis }
        val total   = toolz + distr
        _productivityScore.value =
            if (total == 0L) 50
            else ((toolz.toDouble() / total * 100).toInt()).coerceIn(5, 98)
    }

    // ── Network ────────────────────────────────────────────────────────────

    private fun isWifiConnected(): Boolean {
        val cm   = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun checkAccessibilityEnabled(context: Context): Boolean =
        FocusPermissionChecks.isFocusAccessibilityEnabled(context)

    override fun onCleared() {
        super.onCleared()
        if (isBound) {
            context.unbindService(connection)
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Keyword sets
// ─────────────────────────────────────────────────────────────

private val PRODUCTIVE_KEYWORDS = setOf(
    "calculator", "notes", "note", "pdf", "office", "docs", "studio",
    // Browsers are session-blocked as distractions unless the user explicitly
    // marks them Productive — keep them out of the productive heuristic so the
    // UI category matches the service block decision.
    "calendar", "learn", "translate", "dictionary",
    "finance", "bank", "maps", "navigation", "email", "gmail", "drive",
    "sheets", "slides", "keep", "tasks", "clock", "weather", "camera",
    "gallery", "health", "fitness", "workout", "meditation", "reading",
    "epub", "kindle", "library", "code", "git", "editor",
)

private val DISTRACTION_KEYWORDS = setOf(
    "facebook", "instagram", "tiktok", "youtube", "twitter", "x.android",
    "snapchat", "netflix", "disney", "game", "pubg", "freefire", "reels",
    "shorts", "twitch", "reddit", "pinterest", "tumblr", "spotify",
    "soundcloud", "clash", "candy", "minecraft", "roblox", "brawl",
    "among", "fortnite", "garena", "mlbb", "mobilelegends", "likee",
    "kwai", "vigo", "helo", "moj", "roposo", "josh", "ludo", "carrom",
)