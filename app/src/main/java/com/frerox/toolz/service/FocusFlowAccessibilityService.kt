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

package com.frerox.toolz.service

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.app.NotificationCompat
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.focus.AppLimitRepository
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.data.focus.UsageStatsRepository
import com.frerox.toolz.data.focus.activeLimitsMap
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.focus.FocusLockActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Monitors foreground app transitions and immediately launches [FocusLockActivity]
 * when a manually blocked app, focus-session distraction, or over-limit app opens.
 *
 * Uses a single safe Activity blocker (no transparent WindowManager overlay) so system
 * gestures, notification shade, lock screen, and power menu always stay responsive.
 */
@AndroidEntryPoint
class FocusFlowAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var appLimitRepository: AppLimitRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var usageRepository: UsageStatsRepository

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var validationJob: Job? = null
    private var usageCacheJob: Job? = null
    private var sessionBlocklistRefreshJob: Job? = null
    private var systemEventReceiver: BroadcastReceiver? = null

    private var currentPackage: String? = null
    private var currentPackageResumedTime: Long = 0L
    private var isGuardNotificationVisible = false

    @Volatile
    private var sessionActiveSinceMs: Long = 0L
    private var lastBlocklistRefreshMs: Long = 0L
    private var lastLaunchAttemptPkg: String? = null
    private var lastLaunchAttemptMs: Long = 0L

    // Audio suppression state
    private var previousMusicVolume: Int? = null
    private var mutedPackage: String? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    // In-memory hot-path caches (zero IPC on window state changes)
    private val labelCache = ConcurrentHashMap<String, String>()
    private val launchableCache = ConcurrentHashMap<String, Boolean>()
    private val activeValidations = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var homePackages = setOf<String>()
    @Volatile
    private var sessionDistractionSet = emptySet<String>()
    @Volatile
    private var cachedTodayUsage = emptyMap<String, Long>()
    @Volatile
    private var cachedTodayUsageAtMs: Long = 0L

    // Settings caches
    @Volatile
    private var isFocusSessionActive = false
    @Volatile
    private var categoryMappings = emptyMap<String, String>()
    @Volatile
    private var appLimits = emptyMap<String, Long>()
    @Volatile
    private var aiCategoryMappings = emptyMap<String, String>()
    @Volatile
    private var manuallyBlockedPackages = emptySet<String>()

    private fun isSessionActiveNow(): Boolean =
        isFocusSessionActive || FocusEnforcementState.isFocusSessionActive

    private val toolzPackage: String get() = packageName

    companion object {
        private const val TAG = "FocusFlowService"
        private const val DISMISS_GRACE_PERIOD_MS = FocusEnforcementState.DEFAULT_GRACE_PERIOD_MS
        private const val RELAUNCH_COOLDOWN_MS = 450L
        private const val USAGE_CACHE_TTL_MS = 5_000L
        private const val MAX_SESSION_ACTIVE_MS = 8 * 60 * 60 * 1000L
        private const val GUARD_NOTIF_CHANNEL_ID = "focus_flow_guard_channel"
        private const val GUARD_NOTIF_ID = 4912
        private const val PREFS_SESSION = "focus_session_blocklist"
        private const val KEY_BLOCKLIST = "blocklist_set"

        private val SYSTEM_UI_PACKAGES = setOf(
            "com.android.systemui",
            "android",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.google.android.gms",
            "com.android.settings",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.app.aodservice",
            "com.samsung.android.dynamiclock",
            "com.samsung.android.homemode",
            "com.samsung.android.lockscreen",
            "com.samsung.systemui.lockscreen",
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.biometrics.app.setting",
            "com.samsung.android.brightnesscontroller",
            "com.samsung.android.app.smartcapture",
            "com.samsung.android.Bixby",
            "com.samsung.android.bixby.agent",
            "com.samsung.android.bixby.wakeup",
            "com.samsung.android.app.routines",
            "com.miui.aod",
            "com.oplus.aod",
            "com.coloros.lockscreen",
            "com.oppo.lockscreen",
        )

        private val KNOWN_LAUNCHERS = setOf(
            "com.android.launcher3",
            "com.android.launcher",
            "com.google.android.apps.nexuslauncher",
            "com.google.android.launcher",
            "com.sec.android.app.launcher",
            "com.samsung.android.app.launcher",
            "com.samsung.android.app.homescreen",
            "com.miui.home",
            "com.huawei.android.launcher",
            "com.hihonor.android.launcher",
            "com.oppo.launcher",
            "com.coloros.home",
            "com.realme.launcher",
            "com.oneplus.launcher",
            "net.oneplus.launcher",
            "net.oneplus.h2launcher",
            "com.vivo.launcher",
            "com.bbk.launcher2",
            "com.transsion.hilauncher",
            "com.transsion.XOSLauncher",
            "com.motorola.launcher3",
            "com.asus.launcher",
            "com.sonyericsson.home",
            "com.lge.launcher2",
            "com.lge.launcher3",
            "com.teslacoilsw.launcher",
            "ch.deletescape.lawnchair.plah",
            "app.lawnchair",
            "app.lawnchair.playstore",
            "com.actionlauncher.playstore",
            "com.microsoft.launcher",
            "com.nothing.launcher",
            "com.smartlauncher.smartlauncher5",
            "ginlemon.flowerfree",
            "com.niagara.launcher",
            "bitpit.launcher",
        )
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "FocusFlowAccessibilityService created")
        ensureGuardNotificationChannel()
        registerSystemEventReceiver()
        refreshHomePackages()
        loadPersistedBlocklist()
        observeSettings()
        startPeriodicValidation()
        startUsageCacheRefresher()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        FocusEnforcementState.setAccessibilityConnected(true)
        Log.i(
            TAG,
            "FocusFlowAccessibilityService connected (sessionMem=${FocusEnforcementState.isFocusSessionActive}, sessionPref=$isFocusSessionActive)",
        )
        refreshHomePackages()
        if (isSessionActiveNow()) {
            scheduleSessionBlocklistRefresh(force = true)
        }
        startPeriodicValidation()
        startUsageCacheRefresher()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        FocusEnforcementState.setAccessibilityConnected(false)
        restoreAudioAfterBlock()
        return super.onUnbind(intent)
    }

    private fun ensureGuardNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    GUARD_NOTIF_CHANNEL_ID,
                    getString(R.string.focus_notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.focus_notif_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateGuardNotification(active: Boolean) {
        if (active == isGuardNotificationVisible) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!active) {
            nm.cancel(GUARD_NOTIF_ID)
            isGuardNotificationVisible = false
            return
        }
        try {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_NAVIGATE_TO, Screen.FocusFlow.route)
            }
            val contentPi = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val pausePi = PendingIntent.getBroadcast(
                this,
                1,
                Intent(this, FocusEnforcementActionReceiver::class.java)
                    .setAction(FocusEnforcementActionReceiver.ACTION_PAUSE_5M),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stopPi = PendingIntent.getBroadcast(
                this,
                2,
                Intent(this, FocusEnforcementActionReceiver::class.java)
                    .setAction(FocusEnforcementActionReceiver.ACTION_STOP_SESSION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(this, GUARD_NOTIF_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shortcut_focus_flow)
                .setContentTitle(getString(R.string.focus_notif_title_session))
                .setContentText(getString(R.string.focus_notif_text_session))
                .setContentIntent(contentPi)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, getString(R.string.focus_notif_action_pause), pausePi)
                .addAction(0, getString(R.string.focus_notif_action_stop), stopPi)
                .build()
            nm.notify(GUARD_NOTIF_ID, notification)
            isGuardNotificationVisible = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to show guard notification", e)
        }
    }

    private fun registerSystemEventReceiver() {
        if (systemEventReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> {
                        Log.d(TAG, "System event ${intent.action}: clearing lock state and restoring audio")
                        FocusEnforcementState.bumpEpoch()
                        FocusEnforcementState.currentLockedPackage = null
                        FocusEnforcementState.currentLockIsSession = false
                        restoreAudioAfterBlock()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
            systemEventReceiver = receiver
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register system event receiver", e)
        }
    }

    private fun observeSettings() {
        serviceScope.launch {
            settingsRepository.focusFlowSessionActive.collect { active ->
                val wasActive = isFocusSessionActive
                isFocusSessionActive = active
                if (active) {
                    FocusEnforcementState.setSessionActive(true)
                    if (sessionActiveSinceMs == 0L) sessionActiveSinceMs = System.currentTimeMillis()
                    scheduleSessionBlocklistRefresh(force = true)
                    startPeriodicValidation()
                } else if (wasActive) {
                    FocusEnforcementState.setSessionActive(false)
                    sessionActiveSinceMs = 0L
                    restoreAudioAfterBlock()
                }
                updateGuardNotification(isSessionActiveNow())
                currentPackage?.let { validateAndLock(it, isFromWindowEvent = false) }
            }
        }
        serviceScope.launch {
            settingsRepository.appCategoryMappings.collect { mappings ->
                categoryMappings = mappings
                if (isSessionActiveNow()) scheduleSessionBlocklistRefresh()
                currentPackage?.let { validateAndLock(it, isFromWindowEvent = false) }
            }
        }
        serviceScope.launch {
            appLimitRepository.allLimits.collect { limits ->
                val enabled = activeLimitsMap(limits)
                appLimits = enabled
                if (enabled.isNotEmpty()) {
                    refreshTodayUsageCacheAsync()
                    startPeriodicValidation()
                }
                currentPackage?.let { validateAndLock(it, isFromWindowEvent = false) }
            }
        }
        serviceScope.launch {
            settingsRepository.focusManuallyBlockedPackages.collect { blocked ->
                val wasEmpty = manuallyBlockedPackages.isEmpty()
                manuallyBlockedPackages = blocked
                if (wasEmpty && blocked.isNotEmpty()) {
                    startPeriodicValidation()
                }
                currentPackage?.let { validateAndLock(it, isFromWindowEvent = false) }
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val prefs = getSharedPreferences("focus_ai_category_cache", Context.MODE_PRIVATE)
                    val jsonStr = prefs.getString("categories_json", null)
                    if (jsonStr != null) {
                        val json = JSONObject(jsonStr)
                        val newAiMappings = mutableMapOf<String, String>()
                        json.keys().forEach { pkg -> newAiMappings[pkg] = json.getString(pkg) }
                        if (newAiMappings != aiCategoryMappings) {
                            aiCategoryMappings = newAiMappings
                            if (isSessionActiveNow()) scheduleSessionBlocklistRefresh()
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error loading AI categories", e)
                }
                delay(30_000L)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val packageName = event.packageName?.toString() ?: return
                val className = event.className?.toString() ?: ""

                if (packageName == toolzPackage && className.contains("FocusLockActivity")) {
                    return
                }
                if (packageName == toolzPackage && !className.contains("Activity") && !className.contains("MainActivity")) {
                    return
                }
                if (isSystemUi(packageName)) return

                if (packageName != currentPackage) {
                    currentPackage = packageName
                    currentPackageResumedTime = System.currentTimeMillis()
                }

                // Returning to Home or Toolz clears audio suppression cleanly.
                if (isHomePackage(packageName) || packageName == toolzPackage) {
                    restoreAudioAfterBlock()
                    return
                }

                // Ultra-fast synchronous path: block immediately on Main before the app renders a frame or plays audio.
                if (tryImmediateBlock(packageName)) return

                validateAndLock(packageName, isFromWindowEvent = true)
            }

            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                val detected = try {
                    getDetectedForegroundPackage()
                } catch (_: Exception) {
                    null
                } ?: return
                if (detected == currentPackage) return
                if (isSystemUi(detected)) return

                currentPackage = detected
                currentPackageResumedTime = System.currentTimeMillis()

                if (isHomePackage(detected) || detected == toolzPackage) {
                    restoreAudioAfterBlock()
                    return
                }

                if (tryImmediateBlock(detected)) return
                validateAndLock(detected, isFromWindowEvent = false)
            }
        }
    }

    /**
     * Zero-latency blocking check using only in-memory caches (no binder IPC, no coroutine hop).
     * Returns true if [packageName] was immediately blocked.
     */
    private fun tryImmediateBlock(packageName: String): Boolean {
        if (packageName == toolzPackage || isHomePackage(packageName) || isSystemUi(packageName)) {
            return false
        }
        if (isInGrace(packageName)) return false

        // 1. Manual block
        if (manuallyBlockedPackages.contains(packageName)) {
            suppressAppAudio(packageName)
            launchLockScreen(
                packageName = packageName,
                isSessionBlock = false,
                isManualBlock = true,
            )
            return true
        }

        // 2. Focus session distraction block
        if (isSessionActiveNow() && isDistractionForSessionCached(packageName) == true) {
            suppressAppAudio(packageName)
            launchLockScreen(
                packageName = packageName,
                isSessionBlock = true,
                isManualBlock = false,
            )
            return true
        }

        // 3. Cached app limit already reached
        val limitMs = appLimits[packageName]
        if (limitMs != null && limitMs > 0L) {
            val cachedUsed = cachedTodayUsage[packageName]
            if (cachedUsed != null && cachedUsed >= limitMs) {
                suppressAppAudio(packageName)
                launchLockScreen(
                    packageName = packageName,
                    isSessionBlock = false,
                    isManualBlock = false,
                    usedMillis = cachedUsed,
                    limitMillis = limitMs,
                )
                return true
            }
        }
        return false
    }

    private fun startUsageCacheRefresher() {
        usageCacheJob?.cancel()
        usageCacheJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                if (appLimits.isNotEmpty()) {
                    try {
                        cachedTodayUsage = usageRepository.queryTodayUsageMap()
                        cachedTodayUsageAtMs = System.currentTimeMillis()
                    } catch (_: Exception) {
                    }
                    delay(USAGE_CACHE_TTL_MS)
                } else {
                    delay(15_000L)
                }
            }
        }
    }

    private fun refreshTodayUsageCacheAsync() {
        if (System.currentTimeMillis() - cachedTodayUsageAtMs < 2_000L) return
        serviceScope.launch(Dispatchers.IO) {
            try {
                cachedTodayUsage = usageRepository.queryTodayUsageMap()
                cachedTodayUsageAtMs = System.currentTimeMillis()
            } catch (_: Exception) {
            }
        }
    }

    private fun startPeriodicValidation() {
        validationJob?.cancel()
        validationJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive) {
                val enforcing = isSessionActiveNow() || appLimits.isNotEmpty() || manuallyBlockedPackages.isNotEmpty()
                delay(if (enforcing) 1_000L else 10_000L)

                if (isSessionActiveNow() && sessionActiveSinceMs == 0L) {
                    sessionActiveSinceMs = System.currentTimeMillis()
                }
                if (isSessionActiveNow() && sessionActiveSinceMs > 0L &&
                    System.currentTimeMillis() - sessionActiveSinceMs > MAX_SESSION_ACTIVE_MS
                ) {
                    Log.w(TAG, "Stale focus session (>8h), auto-clearing")
                    FocusEnforcementState.setSessionActive(false)
                    try {
                        settingsRepository.clearFocusFlowSessionState()
                    } catch (_: Exception) {
                    }
                    sessionActiveSinceMs = 0L
                    restoreAudioAfterBlock()
                    continue
                }

                if (!enforcing) continue

                val detected = try {
                    getCombinedForegroundPackage()
                } catch (_: Exception) {
                    null
                }
                val pkg = detected ?: currentPackage
                if (detected != null && detected != currentPackage) {
                    currentPackage = detected
                    currentPackageResumedTime = System.currentTimeMillis()
                }

                if (pkg == null || isHomePackage(pkg) || pkg == toolzPackage || isSystemUi(pkg)) {
                    if (pkg != null && (isHomePackage(pkg) || pkg == toolzPackage)) {
                        restoreAudioAfterBlock()
                    }
                    continue
                }

                validateAndLock(pkg, isFromWindowEvent = false)
            }
        }
    }

    private fun validateAndLock(packageName: String, isFromWindowEvent: Boolean) {
        if (packageName == toolzPackage || isHomePackage(packageName) || isSystemUi(packageName)) {
            return
        }
        if (isInGrace(packageName)) return
        if (!activeValidations.add(packageName)) return

        val startEpoch = FocusEnforcementState.dismissEpoch.get()

        serviceScope.launch(Dispatchers.Default) {
            try {
                if (!isFromWindowEvent) {
                    val fg0 = try {
                        getCombinedForegroundPackage()
                    } catch (_: Exception) {
                        null
                    } ?: currentPackage
                    if (fg0 != packageName) return@launch
                } else if (currentPackage != packageName) {
                    return@launch
                }

                if (startEpoch != FocusEnforcementState.dismissEpoch.get() || isInGrace(packageName)) {
                    return@launch
                }

                // 1. Manual block
                if (manuallyBlockedPackages.contains(packageName)) {
                    withContext(Dispatchers.Main) {
                        if (startEpoch == FocusEnforcementState.dismissEpoch.get() && !isInGrace(packageName)) {
                            suppressAppAudio(packageName)
                            launchLockScreen(packageName, isSessionBlock = false, isManualBlock = true)
                        }
                    }
                    return@launch
                }

                // 2. Focus session block
                if (isSessionActiveNow()) {
                    val cached = isDistractionForSessionCached(packageName)
                    val isDistraction = cached ?: run {
                        scheduleSessionBlocklistRefresh()
                        withContext(Dispatchers.IO) { isUnknownAppDistraction(packageName) }
                    }
                    if (startEpoch != FocusEnforcementState.dismissEpoch.get() || isInGrace(packageName)) {
                        return@launch
                    }
                    if (!isFromWindowEvent) {
                        val fg1 = try {
                            getCombinedForegroundPackage()
                        } catch (_: Exception) {
                            null
                        } ?: currentPackage
                        if (fg1 != packageName) return@launch
                    } else if (currentPackage != packageName) {
                        return@launch
                    }
                    if (isDistraction) {
                        withContext(Dispatchers.Main) {
                            if (startEpoch == FocusEnforcementState.dismissEpoch.get() && !isInGrace(packageName)) {
                                suppressAppAudio(packageName)
                                launchLockScreen(packageName, isSessionBlock = true, isManualBlock = false)
                            }
                        }
                        return@launch
                    }
                }

                // 3. Daily app limit check
                val limitMs = appLimits[packageName] ?: return@launch
                if (limitMs <= 0L) return@launch
                val usedMs = withContext(Dispatchers.IO) {
                    try {
                        usageRepository.queryPackageUsageToday(packageName)
                    } catch (_: Exception) {
                        cachedTodayUsage[packageName] ?: 0L
                    }
                }
                if (usedMs > 0L) {
                    cachedTodayUsage = cachedTodayUsage + (packageName to usedMs)
                }

                if (startEpoch != FocusEnforcementState.dismissEpoch.get() || isInGrace(packageName)) {
                    return@launch
                }
                if (!isFromWindowEvent) {
                    val fgNow = try {
                        getCombinedForegroundPackage()
                    } catch (_: Exception) {
                        null
                    } ?: currentPackage
                    if (fgNow != packageName) return@launch
                } else if (currentPackage != packageName) {
                    return@launch
                }

                if (usedMs >= limitMs) {
                    withContext(Dispatchers.Main) {
                        if (startEpoch == FocusEnforcementState.dismissEpoch.get() && !isInGrace(packageName)) {
                            suppressAppAudio(packageName)
                            launchLockScreen(
                                packageName = packageName,
                                isSessionBlock = false,
                                isManualBlock = false,
                                usedMillis = usedMs,
                                limitMillis = limitMs,
                            )
                        }
                    }
                }
            } finally {
                activeValidations.remove(packageName)
            }
        }
    }

    private fun launchLockScreen(
        packageName: String,
        isSessionBlock: Boolean,
        isManualBlock: Boolean,
        usedMillis: Long = 0L,
        limitMillis: Long = 0L,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (lastLaunchAttemptPkg == packageName && now - lastLaunchAttemptMs < RELAUNCH_COOLDOWN_MS) {
            return
        }
        if (FocusEnforcementState.isLockActivityVisible &&
            FocusEnforcementState.currentLockedPackage == packageName
        ) {
            return
        }
        lastLaunchAttemptPkg = packageName
        lastLaunchAttemptMs = now

        val label = labelCache[packageName] ?: packageName
        FocusEnforcementState.currentLockedPackage = packageName
        FocusEnforcementState.currentLockIsSession = isSessionBlock

        if (labelCache[packageName] == null) {
            serviceScope.launch(Dispatchers.IO) {
                resolveAppLabel(packageName)
            }
        }

        val intent = FocusLockActivity.createIntent(
            context = this,
            packageName = packageName,
            appName = label,
            isSessionBlock = isSessionBlock,
            isManualBlock = isManualBlock,
            usedMillis = usedMillis,
            limitMillis = limitMillis,
        )

        val optionsBundle = try {
            ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
        } catch (_: Exception) {
            null
        }

        try {
            if (optionsBundle != null) {
                startActivity(intent, optionsBundle)
            } else {
                startActivity(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch FocusLockActivity for $packageName; falling back to HOME", e)
            try {
                performGlobalAction(GLOBAL_ACTION_HOME)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Immediately stops distracting apps from playing audio behind the lock screen:
     * 1. Requests exclusive transient audio focus so players pause themselves cleanly.
     * 2. Sends KEYCODE_MEDIA_PAUSE for players ignoring audio focus.
     * 3. Mutes STREAM_MUSIC as final safeguard (restored cleanly on exit/screen-off).
     */
    private fun suppressAppAudio(packageName: String) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (mutedPackage != packageName) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setOnAudioFocusChangeListener {}
                        .build()
                    audioFocusRequest = req
                    audioManager.requestAudioFocus(req)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
                    )
                }
            } catch (_: Exception) {
            }

            try {
                if (audioManager.isMusicActive) {
                    val now = SystemClock.uptimeMillis()
                    audioManager.dispatchMediaKeyEvent(
                        KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
                    )
                    audioManager.dispatchMediaKeyEvent(
                        KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
                    )
                }
            } catch (_: Exception) {
            }

            try {
                val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (previousMusicVolume == null) {
                    previousMusicVolume = currentVol
                }
                if (currentVol > 0) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                }
            } catch (_: Exception) {
            }
            mutedPackage = packageName
        }
    }

    private fun restoreAudioAfterBlock() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let {
                    audioManager.abandonAudioFocusRequest(it)
                    audioFocusRequest = null
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }

        val volToRestore = previousMusicVolume ?: run {
            mutedPackage = null
            return
        }
        try {
            if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 && volToRestore > 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volToRestore, 0)
            }
        } catch (_: Exception) {
        }
        previousMusicVolume = null
        mutedPackage = null
    }

    private fun isInGrace(packageName: String): Boolean {
        if (FocusEnforcementState.isSnoozed(packageName)) return true
        return FocusEnforcementState.isInGrace(packageName, gracePeriodMs = DISMISS_GRACE_PERIOD_MS)
    }

    private fun refreshHomePackages() {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PackageManager.MATCH_ALL else 0
            val resolveInfos = packageManager.queryIntentActivities(intent, flags)
            val pkgs = resolveInfos.mapNotNull { it.activityInfo?.packageName }.toMutableSet()
            packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let {
                pkgs.add(it)
            }
            pkgs.addAll(KNOWN_LAUNCHERS)
            homePackages = pkgs
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh home packages", e)
            homePackages = KNOWN_LAUNCHERS
        }
    }

    private fun isHomePackage(packageName: String): Boolean {
        if (homePackages.isEmpty()) refreshHomePackages()
        return homePackages.contains(packageName)
    }

    private fun isSystemUi(packageName: String): Boolean {
        if (SYSTEM_UI_PACKAGES.contains(packageName) || packageName == "android") return true
        val lower = packageName.lowercase()
        if (lower.contains("inputmethod") || lower.contains("keyboard") || lower.contains("swiftkey")) return true
        return packageName.startsWith("com.android.systemui") ||
            packageName.startsWith("com.google.android.permissioncontroller") ||
            packageName.startsWith("com.android.permissioncontroller") ||
            packageName.startsWith("com.samsung.android.app.aodservice") ||
            packageName.startsWith("com.samsung.android.dynamiclock") ||
            packageName.startsWith("com.miui.aod") ||
            packageName.startsWith("com.oplus.aod")
    }

    private fun isDistractionForSessionCached(packageName: String): Boolean? {
        if (packageName == toolzPackage) return false
        categoryMappings[packageName]?.let { mapped ->
            if (mapped.equals("Distraction", ignoreCase = true)) return true
            if (mapped.equals("Productive", ignoreCase = true)) return false
        }
        aiCategoryMappings[packageName]?.let { ai ->
            if (ai.equals("DISTRACTION", ignoreCase = true)) return true
            if (ai.equals("TOOLZ", ignoreCase = true) || ai.equals("productive", ignoreCase = true)) return false
        }
        if (sessionDistractionSet.contains(packageName)) return true
        if (isLikelyDistraction(packageName)) return true
        return null
    }

    private fun scheduleSessionBlocklistRefresh(force: Boolean = false) {
        if (!isSessionActiveNow()) return
        if (sessionBlocklistRefreshJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!force && now - lastBlocklistRefreshMs < 60_000L) return
        sessionBlocklistRefreshJob = serviceScope.launch(Dispatchers.IO) {
            try {
                refreshSessionBlocklist()
            } catch (e: Exception) {
                Log.w(TAG, "Session blocklist refresh failed", e)
            }
        }
    }

    private fun refreshSessionBlocklist() {
        val pm = packageManager
        val apps = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "getInstalledApplications failed", e)
            return
        }
        val result = HashSet<String>(apps.size / 4)
        for (app in apps) {
            try {
                val pkg = app.packageName
                if (pkg.isBlank() || pkg == toolzPackage) continue
                if (homePackages.contains(pkg) || isSystemUi(pkg)) continue
                if (pm.getLaunchIntentForPackage(pkg) == null && !isLikelyDistraction(pkg)) continue
                if (isSessionDistraction(pkg, app)) result.add(pkg)
            } catch (_: Exception) {
            }
        }
        sessionDistractionSet = result
        lastBlocklistRefreshMs = System.currentTimeMillis()
        try {
            getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_BLOCKLIST, HashSet(result)).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadPersistedBlocklist() {
        try {
            val saved = getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE)
                .getStringSet(KEY_BLOCKLIST, null) ?: return
            if (saved.isNotEmpty()) {
                sessionDistractionSet = HashSet(saved)
            }
        } catch (_: Exception) {
        }
    }

    private fun isSessionDistraction(packageName: String, appInfo: ApplicationInfo?): Boolean {
        categoryMappings[packageName]?.let { mapped ->
            if (mapped.equals("Distraction", ignoreCase = true)) return true
            if (mapped.equals("Productive", ignoreCase = true)) return false
        }
        aiCategoryMappings[packageName]?.let { ai ->
            if (ai.equals("DISTRACTION", ignoreCase = true)) return true
            if (ai.equals("TOOLZ", ignoreCase = true) || ai.equals("productive", ignoreCase = true)) return false
        }
        return try {
            val pm = packageManager
            val info = appInfo ?: pm.getApplicationInfo(packageName, 0)
            val cat = info.category
            if (cat == ApplicationInfo.CATEGORY_GAME || cat == ApplicationInfo.CATEGORY_SOCIAL) {
                return true
            }
            val label = try {
                pm.getApplicationLabel(info).toString()
            } catch (_: Exception) {
                ""
            }
            if (cat == ApplicationInfo.CATEGORY_VIDEO || cat == ApplicationInfo.CATEGORY_AUDIO) {
                if (isLikelyDistraction(packageName) || isLikelyDistractionLabel(label) || isLikelyBrowserLabel(label)) {
                    return true
                }
                val t = label.lowercase()
                return t.contains("video") || t.contains("stream") || t.contains("play") ||
                    t.contains("tv") || t.contains("movie") || t.contains("music") ||
                    t.contains("tube") || t.contains("reel") || t.contains("short")
            }
            isLikelyDistraction(packageName) || isLikelyDistractionLabel(label) || isLikelyBrowserLabel(label)
        } catch (_: Exception) {
            isLikelyDistraction(packageName)
        }
    }

    private fun isUnknownAppDistraction(packageName: String): Boolean {
        if (packageName == toolzPackage || isHomePackage(packageName) || isSystemUi(packageName)) return false
        if (!isLaunchableApp(packageName) && !isLikelyDistraction(packageName)) return false
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            isSessionDistraction(packageName, info)
        } catch (_: Exception) {
            isLikelyDistraction(packageName)
        }
    }

    private fun isLaunchableApp(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return launchableCache.computeIfAbsent(packageName) { pkg ->
            try {
                packageManager.getLaunchIntentForPackage(pkg) != null
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        labelCache[packageName]?.let { return it }
        val label = try {
            val ai = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            packageName
        }
        if (label.isNotBlank()) labelCache[packageName] = label
        return label
    }

    private fun getForegroundViaUsageEvents(): String? {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager
                ?: return null
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 6_000L, now) ?: return null
            var lastPkg: String? = null
            val ev = android.app.usage.UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                @Suppress("DEPRECATION")
                if (ev.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND ||
                    ev.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
                ) {
                    ev.packageName?.takeIf { it.isNotBlank() }?.let { lastPkg = it }
                }
            }
            lastPkg
        } catch (_: Exception) {
            null
        }
    }

    private fun getDetectedForegroundPackage(): String? {
        try {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) {
                val pkg = activeRoot.packageName?.toString()
                if (!pkg.isNullOrBlank()) return pkg
            }
            val appWindow = windows?.firstOrNull {
                it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION
            }
            val pkg = appWindow?.root?.packageName?.toString()
            if (!pkg.isNullOrBlank()) return pkg
        } catch (_: Exception) {
        }
        return null
    }

    private fun getCombinedForegroundPackage(): String? {
        val a11y = getDetectedForegroundPackage()
        if (a11y == toolzPackage) return a11y
        val usage = getForegroundViaUsageEvents()
        if (usage == null) return a11y ?: currentPackage
        if (a11y == null) return usage
        if (a11y == usage) return a11y
        if (isSystemUi(a11y)) return usage
        if (isSystemUi(usage)) return a11y
        if (isHomePackage(usage) && !isHomePackage(a11y)) {
            if (a11y == currentPackage && System.currentTimeMillis() - currentPackageResumedTime < 2_500L) {
                return a11y
            }
            return usage
        }
        if (isHomePackage(a11y) && !isHomePackage(usage)) return a11y
        if (a11y == toolzPackage || usage == toolzPackage) {
            return if (isSystemUi(a11y)) usage else a11y
        }
        if (usage == currentPackage && a11y != currentPackage) return a11y
        return usage
    }

    private fun isLikelyDistractionLabel(label: String): Boolean {
        if (label.isBlank()) return false
        val lower = label.lowercase()
        val keywords = setOf(
            "instagram", "tiktok", "facebook", "youtube", "netflix", "twitch",
            "snapchat", "reddit", "pinterest", "disney", "prime video", "hotstar",
            "candy crush", "clash", "pubg", "free fire", "fortnite", "minecraft",
            "roblox", "brawl stars", "ludo", "dream11", "casino", "poker", "slots",
            "tinder", "bumble", "dating", "firefox", "brave", "opera", "vivaldi",
            "duckduckgo", "ecosia", "samsung internet", "threads", "bluesky", "twitter",
        )
        if (lower.trim() == "x") return true
        return keywords.any { lower.contains(it) }
    }

    private fun isLikelyDistraction(packageName: String): Boolean {
        val lower = packageName.lowercase()
        val keywords = setOf(
            "facebook", "instagram", "tiktok", "youtube", "twitter", "x.android",
            "snapchat", "netflix", "disney", "game", "pubg", "freefire", "reels",
            "shorts", "twitch", "reddit", "pinterest", "tumblr", "spotify",
            "soundcloud", "clash", "candy", "minecraft", "roblox", "brawl",
            "among", "fortnite", "garena", "mlbb", "mobilelegends", "likee",
            "kwai", "vigo", "helo", "moj", "roposo", "josh", "ludo", "carrom",
            "whatsapp", "telegram", "discord", "messenger", "viber", "wechat", "line.",
            "tinder", "bumble", "dating", "badoo", "hinge",
            "hotstar", "primevideo", "hbomax", "crunchyroll", "kick.", "rumble",
            "dailymotion", "vlive", "plex", "stream",
            "supercell", "playrix", "zynga", "niantic", "pokem", "riot", "activision",
            "easports", "king.", "outfit7", "talkingtom", "subwaysurf", "templerun",
            "dream11", "casino", "poker", "slots", "betting", "lotto", "chess",
            "firefox", "mozilla", "brave", "opera", "vivaldi", "duckduckgo",
            "ecosia", "samsungbrowser", "naver", "whale", "kiwi", "stargon",
            "yandex.browser", "miuibrowser", "heytapbrowser",
            "musically", "trill", "mxsharing", "threads", "bluesky",
            "chrome", "chromium",
        )
        return keywords.any { lower.contains(it) }
    }

    private fun isLikelyBrowserLabel(label: String): Boolean {
        if (label.isBlank()) return false
        val t = label.lowercase().trim()
        if (t == "internet" || t == "browser") return true
        val keywords = setOf(
            "chrome", "firefox", "brave", "edge", "opera", "vivaldi",
            "duckduckgo", "ecosia", "samsung internet", "mi browser",
        )
        return keywords.any { t.contains(it) }
    }

    override fun onDestroy() {
        FocusEnforcementState.setAccessibilityConnected(false)
        systemEventReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
            systemEventReceiver = null
        }
        updateGuardNotification(false)
        validationJob?.cancel()
        usageCacheJob?.cancel()
        sessionBlocklistRefreshJob?.cancel()
        restoreAudioAfterBlock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility service interrupted")
    }
}
