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

package com.frerox.toolz.ui.screens.dashboard

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.ai.ChatRepository
import com.frerox.toolz.data.dashboard.ActionPlacement
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.CustomActionUndoSnapshot
import com.frerox.toolz.data.dashboard.DashboardDao
import com.frerox.toolz.data.dashboard.DashboardGridItemEntity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardLayoutRepository
import com.frerox.toolz.data.dashboard.DashboardSectionEntity
import com.frerox.toolz.data.dashboard.FeaturedSuggestion
import com.frerox.toolz.data.dashboard.LocalRecommendationEngine
import com.frerox.toolz.data.dashboard.PinCustomActionResult
import com.frerox.toolz.data.dashboard.RecommendationContext
import com.frerox.toolz.data.dashboard.SaveCustomActionResult
import com.frerox.toolz.data.dashboard.ToolActionExecutor
import com.frerox.toolz.data.dashboard.ToolActionRegistry
import com.frerox.toolz.data.skin.HomeShortcutPinner
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.todo.TaskDao
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.update.UpdateManager
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.util.OfflineManager
import com.frerox.toolz.util.OfflineState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─────────────────────────────────────────────────────────────────────────────
// Data Models
// ─────────────────────────────────────────────────────────────────────────────

enum class DashboardTab(@StringRes val titleRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME(com.frerox.toolz.R.string.st_Dashboard_Tab_Home, Icons.Rounded.Home),
    TIME(com.frerox.toolz.R.string.st_Dashboard_Tab_Time, Icons.Rounded.Schedule),
    MEDIA(com.frerox.toolz.R.string.st_Dashboard_Tab_Media, Icons.Rounded.LibraryMusic),
    UTILITIES(com.frerox.toolz.R.string.st_Dashboard_Tab_Utilities, Icons.Rounded.Construction),
    SYSTEM(com.frerox.toolz.R.string.st_Dashboard_Tab_System, Icons.Rounded.SettingsInputComponent)
}

data class ToolCategory(
    @StringRes val titleRes: Int,
    val items: List<ToolItem>,
)

data class ToolItem(
    @StringRes val titleRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val route: String,
    @StringRes val descriptionRes: Int,
    val color: Color = Color.Unspecified,
    val isBeta: Boolean = false,
    val requiresNetwork: Boolean = false,
    val webSlug: String? = null,
)

data class DashboardStats(
    val batteryLevel: Int = 0,
    val isBatteryCharging: Boolean = false,
    val batteryTemperatureC: Float? = null,
    val storageUsedPercentage: Float = 0f,
    val storageAvailableGb: Double = 0.0,
    val storageTotalGb: Double = 0.0,
)

// Index sentinel meaning "All categories shown"
const val CATEGORY_ALL = -1

// ─────────────────────────────────────────────────────────────────────────────
// Dashboard ViewModel
// ─────────────────────────────────────────────────────────────────────────────

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val aiRepository: ChatRepository,
    private val noteDao: NoteDao,
    private val taskDao: TaskDao,
    private val aiDao: com.frerox.toolz.data.ai.AiDao,
    private val settingsRepository: SettingsRepository,
    private val updateManager: UpdateManager,
    private val offlineManager: OfflineManager,
    private val dashboardDao: DashboardDao,
    private val layoutRepository: DashboardLayoutRepository,
    private val recommendationEngine: LocalRecommendationEngine,
    private val actionExecutor: ToolActionExecutor,
    private val batteryRepository: com.frerox.toolz.data.battery.BatteryRepository,
) : ViewModel() {

    // ── Search ────────────────────────────────────────────────────────────────
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _isAiSearching = MutableStateFlow(false)
    val isAiSearching = _isAiSearching.asStateFlow()

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking = _isAiThinking.asStateFlow()

    private val _aiResponse = MutableStateFlow<String?>(null)
    val aiResponse = _aiResponse.asStateFlow()

    private val _aiSuggestedRoutes = MutableStateFlow<List<String>>(emptyList())
    val aiSuggestedRoutes = _aiSuggestedRoutes.asStateFlow()

    val aiSearchChatEnabled: StateFlow<Boolean> = settingsRepository.aiSearchChatEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    // ── Navigation & Dynamic Homes ───────────────────────────────────────────
    private val _selectedTab = MutableStateFlow(DashboardTab.HOME)
    val selectedTab = _selectedTab.asStateFlow()

    fun setSelectedTab(tab: DashboardTab) {
        _selectedTab.value = tab
    }

    val homes: StateFlow<List<DashboardHomeEntity>> = layoutRepository.homes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedHomeId = MutableStateFlow(DashboardLayoutRepository.HOME_ID_MAIN)
    val selectedHomeId = _selectedHomeId.asStateFlow()

    fun selectHome(homeId: String) {
        _selectedHomeId.value = homeId
    }

    val allGridItems: StateFlow<List<DashboardGridItemEntity>> = layoutRepository.allGridItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sections: StateFlow<List<DashboardSectionEntity>> = layoutRepository.sections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dashboardStatusVisible: StateFlow<Boolean> = settingsRepository.dashboardStatusVisible
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val dashboardControlBarItems: StateFlow<List<String>> = settingsRepository.dashboardControlBarItems
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SettingsRepository.DEFAULT_CONTROL_BAR_IDS,
        )

    val customActions: StateFlow<List<CustomActionEntity>> = layoutRepository.customActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pillCustomActions: StateFlow<List<CustomActionEntity>> = layoutRepository.pillCustomActions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _executingActionIds = MutableStateFlow<Set<String>>(emptySet())
    val executingActionIds: StateFlow<Set<String>> = _executingActionIds.asStateFlow()

    private val _isEditMode = MutableStateFlow(false)
    val isEditMode = _isEditMode.asStateFlow()

    fun setEditMode(enabled: Boolean) {
        _isEditMode.value = enabled
    }

    private val _actionFeedback = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val actionFeedback = _actionFeedback.asSharedFlow()

    private var lastRecordedRoute: String? = null

    // ── Stats ─────────────────────────────────────────────────────────────────
    private val _dashboardStats = MutableStateFlow(DashboardStats())
    val dashboardStats = _dashboardStats.asStateFlow()

    // ── Offline / update ──────────────────────────────────────────────────────
    val offlineState = offlineManager.offlineState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OfflineState.ONLINE)

    val manualOfflineMode = settingsRepository.offlineModeEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val pinnedTools = settingsRepository.pinnedTools
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val recentTools = settingsRepository.recentTools
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ── Full category list, filtered for offline state ────────────────────────
    val categories: StateFlow<List<ToolCategory>> = offlineState.map { state ->
        val base = getDashboardCategories()
        if (state == OfflineState.OFFLINE) {
            base.map { cat ->
                // Honor each tool's declared network need. The old hardcoded
                // route list let Media Downloader / WebToApp (both flagged
                // requiresNetwork) stay visible — and fail — while offline.
                cat.copy(items = cat.items.filter { !it.requiresNetwork })
            }.filter { it.items.isNotEmpty() }
        } else {
            base
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), getDashboardCategories())

    // ── Derived: categories visible in the current tab ────────────────────────
    val tabCategories: StateFlow<List<ToolCategory>> = combine(
        categories,
        _selectedTab,
        _searchQuery
    ) { allCats, tab, query ->
        val tabSpecificCats = when (tab) {
            DashboardTab.HOME -> allCats.filter { it.titleRes == com.frerox.toolz.R.string.st_Dashboard_Cat_SmartFlow }
            DashboardTab.TIME -> allCats.filter { it.titleRes == com.frerox.toolz.R.string.st_Dashboard_Cat_Time }
            DashboardTab.MEDIA -> allCats.filter { it.titleRes == com.frerox.toolz.R.string.st_Dashboard_Cat_Media }
            DashboardTab.UTILITIES -> allCats.filter { 
                it.titleRes == com.frerox.toolz.R.string.st_Dashboard_Cat_Utilities || 
                it.titleRes == com.frerox.toolz.R.string.st_Dashboard_Cat_Sensors 
            }
            DashboardTab.SYSTEM -> allCats.filter { it.titleRes == com.frerox.toolz.R.string.st_Dashboard_Cat_System }
        }

        if (query.isBlank()) {
            tabSpecificCats
        } else {
            val q = query.trim().lowercase()
            tabSpecificCats.map { cat ->
                cat.copy(items = cat.items.filter { 
                    context.getString(it.titleRes).lowercase().contains(q) || 
                    context.getString(it.descriptionRes).lowercase().contains(q) 
                })
            }.filter { it.items.isNotEmpty() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ── Update availability ───────────────────────────────────────────────────
    val updateAvailableVersion = combine(settingsRepository.updateAvailableVersion, offlineState) { v, s ->
        if (s == OfflineState.OFFLINE) null else v
    }
    val updateChangelog = combine(settingsRepository.updateChangelog, offlineState) { c, s ->
        if (s == OfflineState.OFFLINE) null else c
    }
    val updateApkUrl = combine(settingsRepository.updateApkUrl, offlineState) { u, s ->
        if (s == OfflineState.OFFLINE) null else u
    }

    private var searchJob: Job? = null

    // ── Spotlight & Offline Featured ("For You") ─────────────────────────────
    val featuredSuggestions: StateFlow<List<FeaturedSuggestion>> = combine(
        dashboardDao.observeRecentUsageEvents(2000),
        dashboardDao.observeRecommendationFeedback(),
        _dashboardStats,
        offlineState,
        settingsRepository.featuredExplorationRate,
    ) { events, feedback, stats, offState, explorationRate ->
        val catalog = getDashboardCategories()
        val allTools = catalog.flatMap { it.items }
        // Never recommend what Recently Used already shows at the top of
        // the same home: duplicate hero + recent tile reads as a bug.
        // The pool only shrinks when a recent-route list exists, and the
        // engine still fills `limit` from the remaining catalog.
        val recentRoutes = runCatching { settingsRepository.recentTools.first() }
            .getOrDefault(emptyList<String>()).toSet()
        val featuredPool = if (recentRoutes.isEmpty()) {
            allTools
        } else {
            allTools.filterNot { it.route in recentRoutes }.ifEmpty { allTools }
        }
        val categoryByRoute = catalog.flatMap { cat ->
            cat.items.map { it.route to cat.titleRes.toString() }
        }.toMap()
        val activeTasks = runCatching { taskDao.getActiveTasks().first().size }.getOrDefault(0)
        // Recency-filtered (past 7 days by last update): the engine's notes
        // reason claims recency, so a lifetime note total would make it false.
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000L
        val recentNotes = runCatching {
            noteDao.getAllNotes().first().count { note ->
                maxOf(note.updatedAt, note.timestamp) >= weekAgo
            }
        }.getOrDefault(0)
        val ctx = RecommendationContext(
            isOffline = offState == OfflineState.OFFLINE,
            batteryLevel = stats.batteryLevel,
            isCharging = stats.isBatteryCharging,
            storageUsedPct = stats.storageUsedPercentage,
            activeTaskCount = activeTasks,
            recentNoteCount = recentNotes,
            lastUsedRoute = lastRecordedRoute,
        )
        recommendationEngine.rankTools(
            allTools = featuredPool,
            events = events,
            feedbackList = feedback,
            context = ctx,
            limit = 4,
            explorationRate = explorationRate,
            categoryByRoute = categoryByRoute,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Spotlight derived from the featured list it must never duplicate: the
     * old set-once `_spotlightTool` was picked with `allTools.random()` (a
     * different tool on every recreation, with no regard for Featured) and
     * could name the same tool the featured section/pill already showed in
     * the same view. Deriving it here keeps one deterministic pick per
     * (catalog, featured, hour) input and excludes every featured route
     * when the catalog has alternatives.
     */
    val spotlightTool: StateFlow<ToolItem?> = combine(featuredSuggestions, categories) { featured, cats ->
        val pool = cats.flatMap { it.items }
            .ifEmpty { getDashboardCategories().flatMap { it.items } }
        pickSpotlightTool(
            tools = pool,
            featuredRoutes = featured.map { it.tool.route },
            hourOfDay = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        /**
         * Deterministic spotlight pick: first preferred tool for the hour
         * band that is available and not already featured. Falls back to
         * the alphabetically first non-featured route (never `random()`),
         * then to the alphabetically first tool if every tool is featured.
         */
        fun pickSpotlightTool(
            tools: List<ToolItem>,
            featuredRoutes: List<String>,
            hourOfDay: Int,
        ): ToolItem? {
            if (tools.isEmpty()) return null
            val preferred = when (hourOfDay) {
                in 6..9 -> listOf(
                    Screen.Todo.route, Screen.Calendar.route, Screen.Timer.route,
                    Screen.Notepad.route, Screen.Calculator.route,
                )
                in 22..23, in 0..4 -> listOf(
                    Screen.Notepad.route, Screen.Flashlight.route, Screen.ScreenLight.route,
                    Screen.Calculator.route, Screen.Timer.route,
                )
                else -> listOf(
                    Screen.Timer.route, Screen.Calculator.route, Screen.Todo.route,
                    Screen.MusicPlayer.createRoute(0), Screen.Notepad.route, Screen.FileCleaner.route,
                )
            }
            val featured = featuredRoutes.toSet()
            val candidates = tools.filter { it.route !in featured }
                .ifEmpty { tools.filter { it.route != featuredRoutes.firstOrNull() } }
                .ifEmpty { tools }
            return preferred.firstNotNullOfOrNull { route ->
                    candidates.firstOrNull { it.route == route }
                }
                ?: candidates.minByOrNull { it.route }
        }
    }

    init {
        viewModelScope.launch {
            layoutRepository.ensureInitialized(getDashboardCategories())
        }
        setupSearchDebounce()
        checkForUpdates()
        startStatsUpdate()
    }

    // ── Search ────────────────────────────────────────────────────────────────

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        
        // Instant URL detection
        if (query.trim().let { it.startsWith("http://") || it.startsWith("https://") || (it.contains(".") && !it.contains(" ") && it.length > 3) }) {
            // We don't auto-navigate here to avoid jarring the user, 
            // but we could provide a special "Open URL" suggestion.
        }
    }

    @OptIn(FlowPreview::class)
    private fun setupSearchDebounce() {
        viewModelScope.launch {
            _searchQuery
                .debounce(280)
                .collect { query ->
                    if (query.isBlank()) {
                        clearAiSearch()
                        return@collect
                    }

                    // Local hits are derived in the UI (SmartSearchBar) and in
                    // tabCategories; nothing to compute here.
                    val aiChatEnabled = settingsRepository.aiSearchChatEnabled.first()
                    if (aiChatEnabled && query.trim().length > 2 && offlineState.value != OfflineState.OFFLINE) {
                        performPowerfulSmartSearch(query)
                    } else {
                        clearAiSearch()
                    }
                }
        }
    }

    /**
     * Clears every AI-search surface AND cancels any in-flight AI job.
     * Without the cancel, a slow AI answer for a previous query landed
     * after the user had already cleared/shortened the query.
     */
    private fun clearAiSearch() {
        searchJob?.cancel()
        searchJob = null
        _aiSuggestedRoutes.value = emptyList()
        _aiResponse.value = null
        _isAiSearching.value = false
        _isAiThinking.value = false
    }

    private fun performPowerfulSmartSearch(query: String) {
        if (offlineState.value == OfflineState.OFFLINE || query.isBlank()) {
            _isAiSearching.value = false
            _isAiThinking.value = false
            return
        }
        searchJob?.cancel()
        var myJob: Job? = null
        myJob = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            _isAiSearching.value = true
            _isAiThinking.value = true
            _aiResponse.value = null
            // Drop the previous query's suggestions up front; the dropdown is
            // keyed on aiRoutes, so stale routes stayed visible all through
            // the new search otherwise.
            _aiSuggestedRoutes.value = emptyList()

            try {
                val currentCategories = categories.value
                if (currentCategories.isEmpty()) {
                    _isAiSearching.value = false
                    _isAiThinking.value = false
                    return@launch
                }

                val toolContext = currentCategories.flatMap { it.items }
                    .joinToString("\n") { "[TOOL] ${context.getString(it.titleRes)}: ${context.getString(it.descriptionRes)} (Route: ${it.route})" }

                val notes = noteDao.getAllNotes().first().take(10)
                val notesContext = if (notes.isNotEmpty()) {
                    "\nUSER'S RECENT NOTES:\n" +
                            notes.joinToString("\n") { "[NOTE] ${it.title}: ${it.content.take(100)}" }
                } else ""

                val tasks = taskDao.getActiveTasks().first().take(10)
                val tasksContext = if (tasks.isNotEmpty()) {
                    "\nUSER'S ACTIVE TASKS:\n" +
                            tasks.joinToString("\n") { "[TASK] ${it.title}" }
                } else ""

                val prompt = """
                    You are the 'Toolz Intelligence Engine'.
                    
                    Phase 1: Direct Tool Match
                    Match user intent to the most relevant tools.
                    USER QUERY: "$query"
                    $toolContext
                    $notesContext
                    $tasksContext
                    Return ONLY a comma-separated list of the TOP 3 most relevant tool routes.
                    If no tool is relevant, respond with "NONE".
                """.trimIndent()

                var fullResponse = ""
                // Internal tool-matching prompt carries notes/tasks context:
                // web search must never see it.
                aiRepository.getChatResponse(prompt, emptyList(), null, allowWebSearch = false).collect { result ->
                    result.onSuccess { chunk ->
                        fullResponse += chunk.text
                    }.onFailure {
                        triggerConversationalFallback(query)
                    }
                }

                val response = fullResponse.trim().removeSurrounding("\"").removeSurrounding("'")
                if (response != "NONE" && response.isNotBlank()) {
                    // Validate against real catalog routes (base, before any
                    // "?args") and emit the tool's own route string. The old
                    // contains("_")/contains("/") filter silently dropped
                    // single-word routes (todo, notepad, calculator, …) and
                    // bare bases ("music_player") never matched a tool row.
                    val knownByBase = currentCategories.flatMap { it.items }
                        .associateBy { it.route.substringBefore("?") }
                    val routes = response.split(",")
                        .map { it.trim().trim('"', '\'', '`', '[', ']') }
                        .mapNotNull { token -> knownByBase[token.substringBefore("?")]?.route }
                        .distinct()

                    if (routes.isNotEmpty()) {
                        _aiSuggestedRoutes.value = routes
                    } else {
                        triggerConversationalFallback(query)
                    }
                } else {
                    triggerConversationalFallback(query)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                if (searchJob === myJob) _aiSuggestedRoutes.value = emptyList()
            } finally {
                // Only the current job may clear the busy flags — a cancelled
                // predecessor must not stomp its successor's state.
                if (searchJob === myJob) {
                    _isAiThinking.value = false
                    _isAiSearching.value = false
                }
            }
        }
        // Publish before starting so the finally-guard above always sees
        // this job as current, even on a synchronous completion path.
        searchJob = myJob
        myJob.start()
    }

    private suspend fun triggerConversationalFallback(query: String) {
        _aiSuggestedRoutes.value = emptyList()
        if (settingsRepository.aiSearchChatEnabled.first()) {
            performConversationalSearch(query)
        }
    }

    private suspend fun performConversationalSearch(query: String) {
        val prompt = "You are Toolz Assistant. The user is searching for something that doesn't match a tool. Answer VERY BRIEFLY (max 2 sentences), stay concise, and use Markdown for formatting: \"$query\""
        
        try {
            aiRepository.getChatResponse(prompt, emptyList(), null).collect { result ->
                result.onSuccess { chunk ->
                    _aiResponse.value = (_aiResponse.value ?: "") + chunk.text
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Error handled by finally in caller or just ignored
        }
    }

    fun transferToAiAssistant(onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            val query = _searchQuery.value
            val response = _aiResponse.value ?: return@launch
            
            val chat = com.frerox.toolz.data.ai.AiChat(title = query.take(30))
            val chatId = aiDao.insertChat(chat).toInt()
            
            aiDao.insertMessage(com.frerox.toolz.data.ai.AiMessage(
                chatId = chatId,
                text = query,
                isUser = true
            ))
            
            aiDao.insertMessage(com.frerox.toolz.data.ai.AiMessage(
                chatId = chatId,
                text = response,
                isUser = false
            ))
            
            onComplete(chatId)
        }
    }

    // ── Mutations ─────────────────────────────────────────────────────────────

    fun togglePinnedTool(route: String) {
        viewModelScope.launch { settingsRepository.togglePinnedTool(route) }
    }

    fun addRecentTool(route: String) {
        viewModelScope.launch {
            settingsRepository.addRecentTool(route)
            val prev = lastRecordedRoute
            lastRecordedRoute = route
            recommendationEngine.recordUsage(
                route = route,
                previousRoute = prev,
                wasOffline = offlineState.value == OfflineState.OFFLINE,
                batteryLevel = _dashboardStats.value.batteryLevel,
            )
        }
    }

    // ── Homes & Grid Customization ────────────────────────────────────────────

    fun createHome(title: String, iconName: String, accentColorHex: Long? = null) {
        viewModelScope.launch {
            val created = layoutRepository.createHome(title, iconName, accentColorHex)
            if (created != null) {
                _selectedHomeId.value = created.id
            }
        }
    }

    fun updateHome(home: DashboardHomeEntity) {
        viewModelScope.launch { layoutRepository.updateHome(home) }
    }

    fun reorderHomes(orderedIds: List<String>) {
        viewModelScope.launch { layoutRepository.reorderHomes(orderedIds) }
    }

    fun duplicateHome(homeId: String) {
        viewModelScope.launch {
            val dup = layoutRepository.duplicateHome(homeId)
            if (dup != null) {
                _selectedHomeId.value = dup.id
            }
        }
    }

    fun setDefaultHome(homeId: String) {
        viewModelScope.launch { layoutRepository.setDefaultHome(homeId) }
    }

    fun deleteHome(homeId: String, moveItemsToHomeId: String? = null) {
        viewModelScope.launch {
            val deleted = layoutRepository.deleteHome(homeId, moveItemsToHomeId)
            if (deleted && _selectedHomeId.value == homeId) {
                val first = layoutRepository.homes.first().firstOrNull()
                if (first != null) _selectedHomeId.value = first.id
            }
        }
    }

    fun resetHome(homeId: String) {
        viewModelScope.launch {
            layoutRepository.resetHome(homeId, getDashboardCategories())
        }
    }

    // ── Chrome Prefs (Status Hero + Control Bar) ──────────────────────────────

    fun setStatusBarVisible(visible: Boolean) {
        viewModelScope.launch { settingsRepository.setDashboardStatusVisible(visible) }
    }

    fun setControlBarItems(ids: List<String>) {
        viewModelScope.launch { settingsRepository.setDashboardControlBarItems(ids) }
    }

    fun resetControlBarItems() {
        viewModelScope.launch { settingsRepository.resetDashboardControlBarItems() }
    }

    // ── Section Management ────────────────────────────────────────────────────

    private var lastDeletedSectionSnapshot: Pair<DashboardSectionEntity, List<DashboardGridItemEntity>>? = null

    fun createSection(homeId: String, title: String) {
        viewModelScope.launch { layoutRepository.createSection(homeId, title) }
    }

    fun renameSection(sectionId: String, title: String) {
        viewModelScope.launch { layoutRepository.renameSection(sectionId, title) }
    }

    fun setSectionEnabled(sectionId: String, enabled: Boolean) {
        viewModelScope.launch { layoutRepository.setSectionEnabled(sectionId, enabled) }
    }

    fun setSectionCollapsed(sectionId: String, collapsed: Boolean) {
        viewModelScope.launch { layoutRepository.setSectionCollapsed(sectionId, collapsed) }
    }

    fun reorderSections(homeId: String, orderedSectionIds: List<String>) {
        viewModelScope.launch { layoutRepository.reorderSections(homeId, orderedSectionIds) }
    }

    fun deleteSectionWithUndo(sectionId: String, onDeleted: (title: String, itemCount: Int) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val snapshot = layoutRepository.deleteSectionWithCascade(sectionId)
            if (snapshot != null) {
                lastDeletedSectionSnapshot = snapshot
                onDeleted(snapshot.first.title, snapshot.second.size)
            }
        }
    }

    fun undoDeleteSection() {
        val snapshot = lastDeletedSectionSnapshot ?: return
        lastDeletedSectionSnapshot = null
        viewModelScope.launch {
            layoutRepository.restoreSectionSnapshot(snapshot.first, snapshot.second)
        }
    }

    fun moveItemToSection(itemId: String, targetSectionId: String) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_MoveItemFailed) {
            layoutRepository.moveItemToSection(itemId, targetSectionId)
        }
    }

    /**
     * Single-launch atomic drag-drop commit. [targetIndex] is the insertion
     * position in the target section's list EXCLUDING the moved item
     * (null = end of section); see DashboardLayoutRepository.commitDragDrop.
     */
    fun commitDragDrop(
        itemId: String,
        targetHomeId: String,
        targetSectionId: String?,
        targetIndex: Int?,
        originHomeId: String,
        originOrderedItemIds: List<String>?,
    ) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_MoveItemFailed) {
            layoutRepository.commitDragDrop(
                itemId = itemId,
                targetHomeId = targetHomeId,
                targetSectionId = targetSectionId,
                targetIndex = targetIndex,
                originHomeId = originHomeId,
                originOrderedItemIds = originOrderedItemIds,
            )
        }
    }

    /**
     * Runs a layout write once, converting any failure (exception or a
     * `false` result) into [_actionFeedback] instead of crashing the scope
     * or silently no-oping. Cancellation is rethrown, never reported.
     */
    private fun launchLayoutWrite(@StringRes failureRes: Int, block: suspend () -> Boolean) {
        viewModelScope.launch {
            val result = runCatching { block() }
            val failure = result.exceptionOrNull()
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            if (result.isFailure || result.getOrNull() == false) {
                _actionFeedback.tryEmit(context.getString(failureRes))
            }
        }
    }

    fun addItemToHome(
        homeId: String,
        itemType: String,
        refId: String,
        spanX: Int = 2,
        spanY: Int = 2,
        customLabel: String? = null,
        sectionId: String? = null,
    ) {
        viewModelScope.launch {
            layoutRepository.addItemToHome(homeId, itemType, refId, spanX, spanY, customLabel, sectionId)
        }
    }

    fun resizeGridItem(itemId: String, newSpanX: Int, newSpanY: Int, maxCols: Int = 4) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_ResizeItemFailed) {
            layoutRepository.resizeGridItem(itemId, newSpanX, newSpanY, maxCols)
        }
    }

    fun moveItemToHome(itemId: String, targetHomeId: String) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_MoveItemFailed) {
            layoutRepository.moveItemToHome(itemId, targetHomeId)
        }
    }

    fun moveItemStep(homeId: String, itemId: String, delta: Int) {
        // The repository re-reads fresh rows under its lock; the old code
        // stepped against a possibly stale StateFlow snapshot here.
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_MoveItemFailed) {
            layoutRepository.stepItemInHome(homeId, itemId, delta)
        }
    }

    fun swapGridItems(homeId: String, firstId: String, secondId: String) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_MoveItemFailed) {
            layoutRepository.swapItemsInHome(homeId, firstId, secondId)
        }
    }

    fun reorderGridItems(homeId: String, orderedIds: List<String>) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Dashboard_ReorderItemsFailed) {
            layoutRepository.reorderItemsInHome(homeId, orderedIds)
        }
    }

    fun removeGridItem(itemId: String) {
        viewModelScope.launch { layoutRepository.removeGridItem(itemId) }
    }

    fun resetDashboardLayout() {
        viewModelScope.launch {
            layoutRepository.resetToDefaults(getDashboardCategories())
            _selectedHomeId.value = DashboardLayoutRepository.HOME_ID_MAIN
            _isEditMode.value = false
        }
    }

    // ── Custom Actions ────────────────────────────────────────────────────────

    fun saveCustomAction(
        action: CustomActionEntity,
        placeOnHomeId: String? = null,
        asWidget: Boolean = false,
        placeSectionId: String? = null,
    ) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_SaveFailed) {
            // Spans resolve from the user's live density (repo defaults stay
            // the fallback for callers that pass no placement at all).
            val placement = placeOnHomeId?.let { homeId ->
                // Density read failure (e.g. DataStore error) must not fail
                // the save: fall back to repo-default spans (null here).
                val density = runCatching {
                    settingsRepository.dashboardDensity.first()
                }.getOrNull()
                val spans = density?.let { densityValue ->
                    com.frerox.toolz.data.dashboard.DashboardDensity.spanFor(
                        if (asWidget) {
                            com.frerox.toolz.data.dashboard.GridItemType.ACTION_WIDGET
                        } else {
                            com.frerox.toolz.data.dashboard.GridItemType.ACTION_BUTTON
                        },
                        action.id,
                        densityValue,
                    )
                }
                ActionPlacement(
                    homeId = homeId,
                    sectionId = placeSectionId,
                    asWidget = asWidget,
                    spanX = spans?.first,
                    spanY = spans?.second,
                )
            }
            // The repository owns validation, canonical dedup/merge, pill
            // cap, stats preservation, sortOrder, and placement (applied
            // on create, update, AND merge — the old VM silently dropped
            // placement for identical re-creates).
            val outcome = layoutRepository.saveCustomAction(action, placement)
            if (outcome.result == SaveCustomActionResult.Rejected) {
                false
            } else {
                // savedId is authoritative — including the merge survivor,
                // whose id the caller never knew. Fallback is a plain
                // lookup by that id (no dedup re-derivation here).
                val saved = outcome.savedId?.let { dashboardDao.getCustomActionById(it) }
                if (saved != null) {
                    syncShortcut(saved)
                }
                // Edit-into-duplicate merged into a different row: the source
                // row (and its home-screen pin) no longer exists.
                if (outcome.savedId != null && outcome.savedId != action.id) {
                    disableShortcut(action.id)
                }
                val displayTitle = saved?.title ?: action.title.trim()
                val isUpdate = outcome.result == SaveCustomActionResult.Updated ||
                    outcome.result == SaveCustomActionResult.MergedExisting
                val alreadyHomeTitle = if (outcome.alreadyPlaced) {
                    homes.value.firstOrNull { home -> home.id == placeOnHomeId }?.title
                } else {
                    null
                }
                val plainFeedback = {
                    context.getString(
                        if (isUpdate) {
                            com.frerox.toolz.R.string.st_Actions_UpdatedTitle
                        } else {
                            com.frerox.toolz.R.string.st_Actions_SavedTitle
                        },
                        displayTitle,
                    )
                }
                _actionFeedback.tryEmit(
                    when {
                        outcome.alreadyPlaced && alreadyHomeTitle != null ->
                            context.getString(
                                com.frerox.toolz.R.string.st_Actions_AlreadyPlaced,
                                alreadyHomeTitle,
                            )
                        outcome.pinCapped -> context.getString(
                            if (isUpdate) {
                                com.frerox.toolz.R.string.st_Actions_UpdatedPillFullTitle
                            } else {
                                com.frerox.toolz.R.string.st_Actions_SavedPillFullTitle
                            },
                            displayTitle,
                            com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS,
                        )
                        else -> plainFeedback()
                    }
                )
                true
            }
        }
    }

    /**
     * Requests/updates the home-screen pin for [action] after save/undo.
     * Shortcut APIs can throw on some launchers — never let that crash the
     * write that triggered the sync.
     */
    private suspend fun syncShortcut(action: CustomActionEntity, requestIfMissing: Boolean = false) {
        val result = runCatching {
            HomeShortcutPinner.syncCustomActionShortcut(context, action, requestIfMissing)
        }
        val failure = result.exceptionOrNull()
        if (failure is kotlinx.coroutines.CancellationException) throw failure
    }

    /** Greys out the pin of a deleted action (its entity is already gone). */
    private suspend fun disableShortcut(actionId: String) {
        val result = runCatching {
            HomeShortcutPinner.disableCustomActionShortcutById(context, actionId)
        }
        val failure = result.exceptionOrNull()
        if (failure is kotlinx.coroutines.CancellationException) throw failure
    }

    /**
     * Explicit "add to home screen" entry point for the studio/menu: asks
     * the launcher to pin (or update) this action's shortcut. Success
     * feedback uses the existing pinning string; the launcher dialog (or
     * its own toasts) owns the final outcome.
     */
    /** Persists the studio's manual action order (repo anchors unlisted rows). */
    fun reorderCustomActions(orderedIds: List<String>) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_SaveFailed) {
            layoutRepository.reorderCustomActions(orderedIds)
        }
    }

    fun pinCustomActionToHome(actionId: String) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_PinShortcutFailed) {
            val action = dashboardDao.getCustomActionById(actionId) ?: return@launchLayoutWrite false
            syncShortcut(action, requestIfMissing = true)
            _actionFeedback.tryEmit(
                context.getString(
                    com.frerox.toolz.R.string.st_Shortcut_Pinning,
                    action.title,
                )
            )
            true
        }
    }

    fun deleteCustomAction(actionId: String) {
        if (lastDeletedCustomAction?.action?.id == actionId) {
            lastDeletedCustomAction = null
        }
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_DeleteFailed) {
            val title = dashboardDao.getCustomActionById(actionId)?.title
            val deleted = layoutRepository.deleteCustomAction(actionId)
            if (deleted) {
                disableShortcut(actionId)
                _actionFeedback.tryEmit(
                    title?.let { context.getString(com.frerox.toolz.R.string.st_Actions_DeletedMessage, it) }
                        ?: context.getString(com.frerox.toolz.R.string.st_Actions_DeletedGeneric)
                )
            }
            deleted
        }
    }

    private var lastDeletedCustomAction: CustomActionUndoSnapshot? = null

    fun deleteCustomActionWithUndo(actionId: String, onDeleted: () -> Unit = {}) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_DeleteFailed) {
            // Snapshot + delete happen in one repository lock hold (no
            // pre-read here racing concurrent layout writes).
            val snapshot = layoutRepository.deleteCustomActionWithUndoSnapshot(actionId)
                ?: return@launchLayoutWrite false
            lastDeletedCustomAction = snapshot
            disableShortcut(actionId)
            onDeleted()
            true
        }
    }

    fun undoDeleteCustomAction() {
        val snapshot = lastDeletedCustomAction ?: return
        lastDeletedCustomAction = null
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_RestoreFailed) {
            val restored = layoutRepository.restoreCustomActionSnapshot(snapshot.action, snapshot.tiles)
            if (restored) {
                syncShortcut(snapshot.action)
            }
            restored
        }
    }

    /** Pin/unpin an existing action for the pill; enforces the pill pin cap. */
    fun setCustomActionPinned(actionId: String, pinned: Boolean) {
        launchLayoutWrite(com.frerox.toolz.R.string.st_Actions_UpdateFailed) {
            // Title is read for feedback only; the cap decision itself is
            // re-checked against fresh rows inside the repository lock.
            val current = dashboardDao.getCustomActionById(actionId)
            when (layoutRepository.setCustomActionPinned(actionId, pinned)) {
                PinCustomActionResult.Done -> {
                    if (current != null) {
                        _actionFeedback.tryEmit(
                            context.getString(
                                if (pinned) {
                                    com.frerox.toolz.R.string.st_Actions_PinnedToPill
                                } else {
                                    com.frerox.toolz.R.string.st_Actions_UnpinnedFromPill
                                },
                                current.title,
                            )
                        )
                    }
                    true
                }
                PinCustomActionResult.CapReached -> {
                    _actionFeedback.tryEmit(
                        context.getString(
                            com.frerox.toolz.R.string.st_Actions_PillFullUnpinFirst,
                            com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS,
                        )
                    )
                    true
                }
                PinCustomActionResult.NotFound -> false
            }
        }
    }

    private val executingActions = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun executeCustomAction(
        action: CustomActionEntity,
        timerViewModel: com.frerox.toolz.ui.screens.time.TimerViewModel? = null,
        stopwatchViewModel: com.frerox.toolz.ui.screens.time.StopwatchViewModel? = null,
        pomodoroViewModel: com.frerox.toolz.ui.screens.time.PomodoroViewModel? = null,
        musicViewModel: com.frerox.toolz.ui.screens.media.MusicPlayerViewModel? = null,
        recorderViewModel: com.frerox.toolz.ui.screens.sensors.VoiceRecorderViewModel? = null,
        caffeinateViewModel: com.frerox.toolz.ui.screens.focus.CaffeinateViewModel? = null,
        onNavigate: (String) -> Unit = {},
    ) {
        // Double-tap on a toggle action (flashlight/timer/…) fired twice and
        // cancelled itself out; drop re-entry while a run is in flight.
        if (!executingActions.add(action.id)) return
        _executingActionIds.update { it + action.id }
        viewModelScope.launch {
            try {
                // Re-read: the tapped entity may be stale (deleted/renamed/re-pinned
                // on a surface that hasn't recomposed yet). Never run a ghost.
                val fresh = dashboardDao.getCustomActionById(action.id)
                if (fresh == null) {
                    _actionFeedback.tryEmit(context.getString(com.frerox.toolz.R.string.st_Actions_NoLongerExists))
                    return@launch
                }
                // The executor can throw (DB read/write, clipboard, service
                // start): convert that to honest feedback instead of letting
                // it escape viewModelScope and crash the dashboard.
                val result = try {
                    actionExecutor.execute(
                        action = fresh,
                        timerViewModel = timerViewModel,
                        stopwatchViewModel = stopwatchViewModel,
                        pomodoroViewModel = pomodoroViewModel,
                        musicViewModel = musicViewModel,
                        recorderViewModel = recorderViewModel,
                        caffeinateViewModel = caffeinateViewModel,
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _actionFeedback.tryEmit(
                        context.getString(com.frerox.toolz.R.string.st_Actions_RunFailed, fresh.title)
                    )
                    return@launch
                }
                // Only count usage that actually happened: success-only
                // (the executor marks RanSilent/OpenedTool successes as
                // success=true by construction; a failed run that merely
                // navigates must not pollute the recommendation engine).
                // Telemetry failures never fail the action itself.
                if (result.success) {
                    val usageRoute = ToolActionRegistry.resolveRoute(fresh.actionTypeId, fresh.toolRoute)
                    try {
                        recommendationEngine.recordUsage(
                            route = usageRoute,
                            actionId = fresh.id,
                            previousRoute = lastRecordedRoute,
                            wasOffline = offlineState.value == OfflineState.OFFLINE,
                            batteryLevel = _dashboardStats.value.batteryLevel,
                        )
                        lastRecordedRoute = usageRoute
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Best-effort telemetry; the action itself already ran.
                    }
                }
                _actionFeedback.tryEmit(result.feedbackMessage)
                result.navigateRoute?.let(onNavigate)
            } finally {
                executingActions.remove(action.id)
                _executingActionIds.update { it - action.id }
            }
        }
    }

    fun toggleOfflineMode(enabled: Boolean) {
        viewModelScope.launch { offlineManager.setOfflineMode(enabled) }
    }

    fun dismissUpdate() {
        updateManager.dismissOffer()
    }

    fun togglePerformanceMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPerformanceMode(enabled) }
    }

    // ── System stats ──────────────────────────────────────────────────────────

    private fun startStatsUpdate() {
        // Battery comes from the shared BatteryRepository (the same source the
        // Battery screen reads): sticky intent + property poll + sandbox gate,
        // so dashboard, pill and battery screen can never disagree.
        viewModelScope.launch {
            batteryRepository.state.collect { snap ->
                _dashboardStats.update { cur ->
                    cur.copy(
                        batteryLevel = snap?.level ?: 0,
                        isBatteryCharging = snap?.isCharging ?: false,
                        batteryTemperatureC = snap?.temperatureC?.takeIf { it > 0f },
                    )
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                updateStorageStats()
                delay(60_000)
            }
        }
    }

    private fun updateStorageStats() {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes
        val available = stat.availableBytes
        val usedPct = if (total > 0) ((total - available).toFloat() / total.toFloat()) else 0f
        val availGb = available.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val totalGb = total.toDouble() / (1024.0 * 1024.0 * 1024.0)

        _dashboardStats.update { cur ->
            cur.copy(
                storageUsedPercentage = usedPct,
                storageAvailableGb = availGb,
                storageTotalGb = totalGb,
            )
        }
    }

    private fun checkForUpdates() {
        viewModelScope.launch {
            val lastCheck = settingsRepository.lastUpdateCheck.first()
            if (System.currentTimeMillis() - lastCheck > 12 * 60 * 60 * 1000L) {
                // Background checks only notify; the manager also stamps the
                // last-check time and persists the offer for later.
                updateManager.check(showNotification = true)
            }
        }
    }

    // ── Static category definitions ───────────────────────────────────────────

    fun getDashboardCategories(): List<ToolCategory> =
        com.frerox.toolz.data.catalog.DefaultToolCatalog.getDashboardCategories()
}
