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
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.data.focus.activeLimitsMap
import com.frerox.toolz.ui.screens.focus.FocusLockActivity
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.data.focus.AppLimitRepository
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * FocusFlowAccessibilityService provides app locking functionality by monitoring
 * window state changes and usage stats. It overlays a lock screen when an app's
 * daily limit is reached.
 */
@AndroidEntryPoint
class FocusFlowAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var appLimitRepository: AppLimitRepository
    
    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var usageRepository: com.frerox.toolz.data.focus.UsageStatsRepository

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var isOverlayShowing = false
    private var overlayShowingForPackage: String? = null
    private var currentPackage: String? = null
    private var currentPackageResumedTime: Long = 0
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var validationJob: Job? = null
    private var backgroundStopJob: Job? = null
    private var cachedHomePackage: String? = null
    private var blockedPackagePendingDismissal: String? = null
    private var previousMusicVolume: Int? = null
    private var mutedPackage: String? = null

    private var lastDismissedTime: Long = 0
    private var lastDismissedPackage: String? = null
    // Per-package dismiss times: single-slot grace let a second dismissal
    // orphan the first app's grace (re-lock while the user was still leaving).
    private val dismissedAtMs = ConcurrentHashMap<String, Long>()
    // Incremented on every user-initiated dismiss (RETURN / EXIT). Stale
    // validateAndLock coroutines capture the epoch at start and abort if it
    // changed while they were doing IO — this stops the "tap button, overlay
    // instantly reappears" stuck loop.
    private var dismissEpoch: Long = 0L
    // When the overlay was successfully added. Used to bound
    // shouldKeepOverlayVisibleOnHome() and the hard max-lifetime watchdog so
    // an overlay can never remain permanently stuck.
    private var overlayShownAtMs: Long = 0L
    private var systemEventReceiver: BroadcastReceiver? = null
    private var overlayTimeoutJob: Job? = null
    private var isGuardNotificationVisible = false
    // When the current focus session became active (service memory). Backs the
    // stale-session watchdog that clears a flag orphaned by process death.
    @Volatile
    private var sessionActiveSinceMs: Long = 0L
    // Resolved app-label cache so showOverlay never does PM IPC on Main.
    private val labelCache = ConcurrentHashMap<String, String>()
    // Guards overlapping validateAndLock coroutines for the same package.
    private val activeValidations = ConcurrentHashMap.newKeySet<String>()

    // Full-coverage session blocklist: ALL installed distraction apps, not just
    // today's used ones. Warmed async; single-app fallback covers uncached pkgs.
    private var sessionDistractionSet = emptySet<String>()
    private var sessionBlocklistRefreshJob: Job? = null
    private var lastBlocklistRefreshMs: Long = 0L

    // Settings Cache
    @Volatile
    private var isFocusSessionActive = false
    private fun isSessionActiveNow(): Boolean = isFocusSessionActive || FocusEnforcementState.isFocusSessionActive
    private var categoryMappings = emptyMap<String, String>()
    private var appLimits = emptyMap<String, Long>()
    private var aiCategoryMappings = emptyMap<String, String>()
    @Volatile
    private var manuallyBlockedPackages = emptySet<String>()

    companion object {
        private const val TAG = "FocusFlowService"
        private const val DISMISS_GRACE_PERIOD_MS = FocusEnforcementState.DEFAULT_GRACE_PERIOD_MS
        // Anti-bypass keep-alive is bounded: after this long on Home the
        // overlay auto-hides so the user can never be permanently stuck.
        private const val HOME_KEEP_OVERLAY_MS = 3000L
        // Hard safety ceiling for any fallback overlay instance.
        private const val MAX_OVERLAY_LIFETIME_MS = 15_000L
        private const val GUARD_NOTIF_CHANNEL_ID = "focus_flow_guard_channel"
        private const val GUARD_NOTIF_ID = 4912
        // Stale focus-session watchdog: a flag orphaned by process death /
        // failed timer start must never block forever.
        private const val MAX_SESSION_ACTIVE_MS = 8 * 60 * 60 * 1000L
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
            // Samsung OneUI lock screen & AOD packages
            "com.samsung.android.app.aodservice",
            "com.samsung.android.dynamiclock",
            "com.samsung.android.homemode",
            "com.samsung.android.lockscreen",
            "com.samsung.systemui.lockscreen",
            "com.samsung.android.app.cocktailbarservice", // Edge panel
            "com.samsung.android.biometrics.app.setting",
            "com.samsung.android.brightnesscontroller",
            "com.samsung.android.app.smartcapture",
            "com.samsung.android.Bixby",
            "com.samsung.android.bixby.agent",
            "com.samsung.android.bixby.wakeup",
            "com.samsung.android.app.routines",
            // Other OEM system packages
            "com.miui.aod",
            "com.oplus.aod",
            "com.coloros.lockscreen",
            "com.oppo.lockscreen"
        )
        private val KNOWN_LAUNCHERS = setOf(
            "com.android.launcher3",
            "com.android.launcher",
            "com.google.android.apps.nexuslauncher",
            "com.google.android.launcher",
            // Samsung OneUI launchers
            "com.sec.android.app.launcher",
            "com.samsung.android.app.launcher",
            "com.samsung.android.app.homescreen",   // OneUI 6+
            // MIUI
            "com.miui.home",
            // Huawei / Honor
            "com.huawei.android.launcher",
            "com.hihonor.android.launcher",
            // Oppo / Realme / OnePlus
            "com.oppo.launcher",
            "com.coloros.home",
            "com.realme.launcher",
            "com.oneplus.launcher",
            "net.oneplus.launcher",
            "net.oneplus.h2launcher",
            // Vivo / BBK / Transsion
            "com.vivo.launcher",
            "com.bbk.launcher2",
            "com.transsion.hilauncher",
            "com.transsion.XOSLauncher",
            // Motorola / LG / Asus / Sony
            "com.motorola.launcher3",
            "com.asus.launcher",
            "com.sonyericsson.home",
            "com.lge.launcher2",
            "com.lge.launcher3",
            // Third-party launchers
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
            "bitpit.launcher"
        )
    }

    private val toolzPackage: String get() = packageName

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "FocusFlowAccessibilityService created")
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        ensureGuardNotificationChannel()
        registerSystemEventReceiver()
        refreshHomePackage()
        loadPersistedBlocklist()
        startPeriodicValidation()
        observeSettings()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "FocusFlowAccessibilityService connected (sessionMem=${FocusEnforcementState.isFocusSessionActive}, sessionPref=$isFocusSessionActive)")
        refreshHomePackage()
        if (isSessionActiveNow()) {
            scheduleSessionBlocklistRefresh(force = true)
        }
        startPeriodicValidation()
    }

    private fun ensureGuardNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    GUARD_NOTIF_CHANNEL_ID,
                    getString(R.string.focus_notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.focus_notif_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            } catch (_: Exception) {}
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
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pausePi = PendingIntent.getBroadcast(
                this, 1,
                Intent(this, FocusEnforcementActionReceiver::class.java).setAction(FocusEnforcementActionReceiver.ACTION_PAUSE_5M),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val stopPi = PendingIntent.getBroadcast(
                this, 2,
                Intent(this, FocusEnforcementActionReceiver::class.java).setAction(FocusEnforcementActionReceiver.ACTION_STOP_SESSION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
                // Always drop any active fallback overlay on lock screen, unlock, or system dialog (power menu / shade).
                Log.d(TAG, "System event ${intent?.action}: dismissing overlay for safety")
                FocusEnforcementState.bumpEpoch()
                hideOverlay()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            @Suppress("DEPRECATION")
            addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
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
                Log.i(TAG, "Settings: focusFlowSessionActive = $active (was $isFocusSessionActive, mem=${FocusEnforcementState.isFocusSessionActive})")
                val wasActive = isFocusSessionActive
                isFocusSessionActive = active
                // Only clear the in-memory flag on a true->false transition so a stale
                // initial DataStore emission never wipes a freshly started session.
                if (active) {
                    FocusEnforcementState.setSessionActive(true)
                } else if (wasActive) {
                    FocusEnforcementState.setSessionActive(false)
                }
                if (active && !wasActive) {
                    if (sessionActiveSinceMs == 0L) sessionActiveSinceMs = System.currentTimeMillis()
                    scheduleSessionBlocklistRefresh(force = true)
                    startPeriodicValidation()
                }
                updateGuardNotification(isSessionActiveNow())
                if (!isSessionActiveNow()) {
                    sessionActiveSinceMs = 0L
                    if (isOverlayShowing) hideOverlay()
                }
                currentPackage?.let { validateAndLock(it) }
            }
        }
        serviceScope.launch {
            settingsRepository.appCategoryMappings.collect { mappings ->
                Log.d(TAG, "Settings: categoryMappings size = ${mappings.size}")
                categoryMappings = mappings
                if (isFocusSessionActive) scheduleSessionBlocklistRefresh()
                currentPackage?.let { validateAndLock(it) }
            }
        }
        serviceScope.launch {
            appLimitRepository.allLimits.collect { limits ->
                // Respect isEnabled: disabled limits must never block apps.
                val enabled = activeLimitsMap(limits)
                Log.d(TAG, "Settings: enabled appLimits size = ${enabled.size} (total ${limits.size})")
                appLimits = enabled
                currentPackage?.let { validateAndLock(it) }
            }
        }
        serviceScope.launch {
            settingsRepository.focusManuallyBlockedPackages.collect { blocked ->
                val wasEmpty = manuallyBlockedPackages.isEmpty()
                Log.d(TAG, "Settings: manuallyBlockedPackages size = ${blocked.size}")
                manuallyBlockedPackages = blocked
                if (wasEmpty && blocked.isNotEmpty()) {
                    startPeriodicValidation()
                }
                currentPackage?.let { validateAndLock(it) }
            }
        }
        // Load AI categories from SharedPreferences
        serviceScope.launch {
            while(isActive) {
                try {
                    val prefs = getSharedPreferences("focus_ai_category_cache", Context.MODE_PRIVATE)
                    val jsonStr = prefs.getString("categories_json", null)
                    if (jsonStr != null) {
                        val json = org.json.JSONObject(jsonStr)
                        val newAiMappings = mutableMapOf<String, String>()
                        json.keys().forEach { pkg ->
                            newAiMappings[pkg] = json.getString(pkg)
                        }
                        if (newAiMappings != aiCategoryMappings) {
                            Log.d(TAG, "Settings: aiCategoryMappings updated, size = ${newAiMappings.size}")
                            aiCategoryMappings = newAiMappings
                            if (isFocusSessionActive) scheduleSessionBlocklistRefresh()
                            currentPackage?.let { validateAndLock(it) }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading AI categories", e)
                }
                delay(30000) // Every 30s is enough for cache
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val packageName = event.packageName?.toString() ?: return
                val className = event.className?.toString() ?: ""

                // Hot path: verbose only, never info/debug per window change (logspam).
                Log.v(TAG, "STATE_CHANGED: $packageName / $className")

                // Handle package change for precise tracking
                if (packageName != currentPackage) {
                    currentPackage = packageName
                    currentPackageResumedTime = System.currentTimeMillis()
                }

                // Ignore events from FocusLockActivity itself so it keeps audio muted
                // and is never torn down while actively blocking an app.
                if (packageName == toolzPackage && className.contains("FocusLockActivity")) {
                    return
                }

                // Ignore events from the overlay itself or non-Activity Toolz UI
                if (packageName == toolzPackage && !className.contains("Activity") && !className.contains("MainActivity")) {
                    return
                }

                // Handle "Safe" contexts
                if (isHomePackage(packageName) || (packageName == toolzPackage && (className.contains("Activity") || className.contains("MainActivity")))) {
                    if (isHomePackage(packageName) && shouldKeepOverlayVisibleOnHome()) {
                        Log.d(TAG, "Keeping overlay visible on Home")
                        return
                    }
                    Log.d(TAG, "Hiding overlay because of safe context: $packageName")
                    hideOverlay()
                    return
                }

                if (isSystemUi(packageName)) {
                    return
                }

                validateAndLock(packageName, isFromWindowEvent = true)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                // Gesture nav often emits ONLY this (no STATE_CHANGED): track it
                // or currentPackage goes stale and the blocker either misses the
                // new app or re-locks a ghost of the old one (stuck loop).
                // Uses the combined detector (not a11y-only) so secure windows
                // and gesture-nav transitions stay accurate.
                try {
                    val detected = getCombinedForegroundPackage()
                    if (detected != null && detected != currentPackage) {
                        Log.v(TAG, "WINDOWS_CHANGED: foreground now $detected (was $currentPackage)")
                        currentPackage = detected
                        currentPackageResumedTime = System.currentTimeMillis()
                        if (!isHomePackage(detected) && detected != toolzPackage &&
                            !isSystemUi(detected)
                        ) {
                            validateAndLock(detected)
                        } else if (isHomePackage(detected) && !shouldKeepOverlayVisibleOnHome()) {
                            hideOverlay()
                        } else if (detected == toolzPackage) {
                            // Returning to our own UI always clears a stale blocker.
                            if (!shouldKeepOverlayVisibleOnHome()) hideOverlay()
                        }
                    } else if (detected != null && isHomePackage(detected) && !shouldKeepOverlayVisibleOnHome()) {
                        if (isOverlayShowing) hideOverlay()
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private var homePackages = setOf<String>()

    private fun refreshHomePackage() {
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
            Log.d(TAG, "Refreshed home packages: $homePackages")
            cachedHomePackage = resolveInfos.firstOrNull()?.activityInfo?.packageName
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh home packages", e)
            homePackages = KNOWN_LAUNCHERS
        }
    }

    private fun isHomePackage(packageName: String): Boolean {
        if (homePackages.isEmpty()) refreshHomePackage()
        return homePackages.contains(packageName)
    }

    private fun startPeriodicValidation() {
        validationJob?.cancel()
        // Default dispatcher: the combined detector does UsageStats + PM IPC
        // that must never run on Main (it janked blocking + buttons before).
        validationJob = serviceScope.launch(Dispatchers.Default) {
            while (isActive) {
                // Thrift: 1s only while enforcing, 10s idle. Same checks, less IPC/battery.
                val sessionActive = isSessionActiveNow()
                val enforcing = sessionActive || appLimits.isNotEmpty() || manuallyBlockedPackages.isNotEmpty()
                delay(if (enforcing) 1000L else 10_000L)
                // Stale-session watchdog: a persisted active flag orphaned by
                // process death or a failed timer start must never block forever.
                if (isSessionActiveNow() && sessionActiveSinceMs == 0L) {
                    sessionActiveSinceMs = System.currentTimeMillis()
                }
                if (isSessionActiveNow() && sessionActiveSinceMs > 0L &&
                    System.currentTimeMillis() - sessionActiveSinceMs > MAX_SESSION_ACTIVE_MS
                ) {
                    Log.w(TAG, "Stale focus session (>8h), auto-clearing")
                    FocusEnforcementState.setSessionActive(false)
                    try { settingsRepository.setFocusFlowSessionActive(false) } catch (_: Exception) {}
                    sessionActiveSinceMs = 0L
                    withContext(Dispatchers.Main) { hideOverlay() }
                    continue
                }
                // Combined detector: usage-events truth keeps currentPackage
                // honest when a11y goes blind (secure windows) or events are
                // missing (gesture nav) — the stale-relock stuck loop lived here.
                val detected = try { getCombinedForegroundPackage() } catch (_: Exception) { null }
                val pkg = detected ?: currentPackage
                if (detected != null && detected != currentPackage) {
                    Log.d(TAG, "Periodic: foreground now $detected (was $currentPackage)")
                    currentPackage = detected
                    currentPackageResumedTime = System.currentTimeMillis()
                }

                if (pkg != null && !isHomePackage(pkg) && pkg != toolzPackage && !isSystemUi(pkg)) {
                    validateAndLock(pkg)
                } else if (pkg != null && isHomePackage(pkg) && !shouldKeepOverlayVisibleOnHome()) {
                    // Bounded anti-bypass: Home always escapes after HOME_KEEP_OVERLAY_MS.
                    if (isOverlayShowing) withContext(Dispatchers.Main) { hideOverlay() }
                }
            }
        }
    }

    private fun validateAndLock(packageName: String, isFromWindowEvent: Boolean = false) {
        if (packageName == toolzPackage) {
            hideOverlay()
            return
        }

        if (isInGrace(packageName)) {
            return
        }

        // Single-flight per package: overlapping event+periodic checks pile up
        // coroutines that race to show/hide. Next tick re-checks if needed.
        if (!activeValidations.add(packageName)) return

        // Capture shared epoch so any user dismiss, snooze, or notification action invalidates us.
        val startEpoch = currentEpoch()

        // Default dispatcher: freshness checks query UsageStats + PM (binder
        // IPC) that must never run on Main. show/hideOverlay self-hop to Main.
        serviceScope.launch(Dispatchers.Default) {
            try {
            // Freshness check: when triggered directly by TYPE_WINDOW_STATE_CHANGED,
            // UsageEvents often lags 200ms-1.5s behind and still reports Home. Trust
            // currentPackage for fresh window events so opening a distraction app
            // from Home is blocked immediately instead of silently dropped.
            if (!isFromWindowEvent) {
                val fg0 = try { getCombinedForegroundPackage() } catch (_: Exception) { null } ?: currentPackage
                if (fg0 != packageName) return@launch
            } else if (currentPackage != packageName) {
                return@launch
            }
            if (startEpoch != currentEpoch()) return@launch
            if (isInGrace(packageName)) return@launch

            // ── Fast path 0: manually blocked apps are ALWAYS blocked immediately
            // (unless temporarily snoozed or inside post-dismiss grace).
            if (manuallyBlockedPackages.contains(packageName)) {
                Log.d(TAG, "validateAndLock: Blocking $packageName due to manual block")
                val usedActivity = presentBlocker(
                    packageName = packageName,
                    isSessionBlock = false,
                    isManualBlock = true,
                    startEpoch = startEpoch,
                )
                if (usedActivity) {
                    muteLockedAppAudio(packageName)
                } else {
                    enforceLockedApp(packageName)
                }
                return@launch
            }

            // ── Fast path 1: focus session blocks ALL distraction apps (even with
            // zero usage today). Cache-only here (Main-safe); unknown pkgs fall
            // through to a single IO lookup below — never PM on Main.
            var sessionDistr: Boolean? = null
            if (isSessionActiveNow()) {
                when (isDistractionForSessionCached(packageName)) {
                    true -> {
                        Log.d(TAG, "validateAndLock: Blocking $packageName due to focus session")
                        val usedActivity = presentBlocker(packageName, isSessionBlock = true, startEpoch = startEpoch)
                        if (usedActivity) muteLockedAppAudio(packageName) else enforceLockedApp(packageName)
                        return@launch
                    }
                    false -> sessionDistr = false
                    null -> {
                        scheduleSessionBlocklistRefresh()
                        val resolved = withContext(Dispatchers.IO) { isUnknownAppDistraction(packageName) }
                        if (startEpoch != currentEpoch()) return@launch
                        if (isInGrace(packageName)) return@launch
                        if (!isFromWindowEvent) {
                            val fg1 = try { getCombinedForegroundPackage() } catch (_: Exception) { null } ?: currentPackage
                            if (fg1 != packageName) return@launch
                            if (fg1 == toolzPackage || isHomePackage(fg1) || isSystemUi(fg1)) return@launch
                        } else if (currentPackage != packageName) {
                            return@launch
                        }
                        sessionDistr = resolved
                        if (resolved) {
                            Log.d(TAG, "validateAndLock: Blocking $packageName due to focus session")
                            val usedActivity = presentBlocker(packageName, isSessionBlock = true, startEpoch = startEpoch)
                            if (usedActivity) muteLockedAppAudio(packageName) else enforceLockedApp(packageName)
                            return@launch
                        }
                    }
                }
            }

            val limitMillis = appLimits[packageName]
            val usageTime = withContext(Dispatchers.IO) { getTodayUsage(packageName) }

            // ── Stale guards: abort if user dismissed or navigated away mid-IO.
            // Without these, an in-flight check re-shows the overlay right after
            // RETURN/EXIT hides it — the "button does nothing, stuck" loop.
            if (startEpoch != currentEpoch()) return@launch
            if (isInGrace(packageName)) return@launch
            if (!isFromWindowEvent) {
                val foreground = try { getCombinedForegroundPackage() } catch (_: Exception) { null } ?: currentPackage
                if (foreground != packageName) return@launch
                if (foreground == toolzPackage || isHomePackage(foreground) || isSystemUi(foreground)) {
                    if (isOverlayShowing && overlayShowingForPackage == packageName) hideOverlay()
                    return@launch
                }
            } else if (currentPackage != packageName) {
                return@launch
            }

            val isSessionActive = isSessionActiveNow()
            // PM-free: reuse the session resolution above when active; otherwise
            // maps + pkg-keywords only (no PM on Main). If the session toggled
            // on mid-IO and the pkg is still uncached, resolve once via IO.
            var isDistraction = if (isSessionActive) {
                sessionDistr ?: (isDistractionForSessionCached(packageName) ?: false)
            } else (
                categoryMappings[packageName]?.equals("Distraction", ignoreCase = true) == true ||
                    aiCategoryMappings[packageName]?.equals("DISTRACTION", ignoreCase = true) == true ||
                    (categoryMappings[packageName] == null && aiCategoryMappings[packageName] == null && isLikelyDistraction(packageName))
                )
            if (isSessionActive && sessionDistr == null && isDistractionForSessionCached(packageName) == null) {
                scheduleSessionBlocklistRefresh()
                isDistraction = withContext(Dispatchers.IO) { isUnknownAppDistraction(packageName) }
                if (startEpoch != currentEpoch()) return@launch
                if (isInGrace(packageName)) return@launch
            }

            val shouldLock = if (isSessionActive && isDistraction) {
                Log.d(TAG, "validateAndLock: Blocking $packageName due to focus session")
                true
            } else if (limitMillis != null && limitMillis > 0) {
                val locked = usageTime >= limitMillis
                if (locked) Log.d(TAG, "validateAndLock: Blocking $packageName due to limit ($usageTime >= $limitMillis)")
                locked
            } else {
                false
            }

            if (startEpoch != currentEpoch()) return@launch
            // Re-verify foreground right before showing — paranoid but cheap.
            // Respect isFromWindowEvent so stale UsageEvents right after opening
            // an app from Home never drop a valid block.
            if (!isFromWindowEvent) {
                val fgNow = try { getCombinedForegroundPackage() } catch (_: Exception) { null } ?: currentPackage
                if (shouldLock && fgNow != packageName) return@launch
            } else if (shouldLock && currentPackage != packageName) {
                return@launch
            }

            if (shouldLock) {
                val usedActivity = presentBlocker(
                    packageName = packageName,
                    isSessionBlock = isSessionActive && isDistraction,
                    startEpoch = startEpoch,
                    usedMillis = usageTime,
                    limitMillis = limitMillis ?: 0L,
                )
                // Only use GLOBAL_ACTION_HOME enforcement for the fallback overlay.
                // When FocusLockActivity is launched, calling HOME immediately yanks
                // the user out of FocusLockActivity and makes both disappear!
                if (usedActivity) {
                    muteLockedAppAudio(packageName)
                } else {
                    enforceLockedApp(packageName)
                }
            } else {
                if (isOverlayShowing && overlayShowingForPackage == packageName) {
                    Log.d(TAG, "hiding overlay for $packageName because shouldLock is false (usage: $usageTime)")
                    hideOverlay()
                }
            }
            } finally {
                activeValidations.remove(packageName)
            }
        }
    }

    /**
     * Main-thread-safe session lookup: explicit mappings + warmed blocklist
     * only. Returns null when unknown — caller must resolve via IO, never do
     * PackageManager IPC on Main (binder calls there jank the service and make
     * the block feel dead / buttons unresponsive).
     */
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

    /**
     * Session-blocking decision covering ALL installed apps, not just today's
     * usage. Priority: explicit user mapping → AI cache → warmed blocklist →
     * single-app fallback (Play category + pkg/label keywords).
     * May do PackageManager IPC — call on IO only, never on Main.
     */
    private fun isDistractionForSession(packageName: String): Boolean {
        if (packageName == toolzPackage) return false
        categoryMappings[packageName]?.let { return it == "Distraction" }
        aiCategoryMappings[packageName]?.let { return it == "DISTRACTION" }
        if (sessionDistractionSet.contains(packageName)) return true
        // Opportunistically warm the full list (throttled) so future checks hit cache.
        if (isSessionActiveNow()) scheduleSessionBlocklistRefresh()
        return isUnknownAppDistraction(packageName)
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
                if (pkg == toolzPackage) continue
                if (pkg.isBlank()) continue
                // Skip launchers / system UI early (cheap set checks, no PM calls).
                if (homePackages.contains(pkg) || SYSTEM_UI_PACKAGES.contains(pkg)) continue
                if (isSystemUi(pkg)) continue
                if (pm.getLaunchIntentForPackage(pkg) == null) {
                    // Still consider obvious distractions with no launcher entry
                    // (work profile / disabled activity); skip everything else.
                    if (!isLikelyDistraction(pkg)) continue
                }
                if (isSessionDistraction(pkg, app)) result.add(pkg)
            } catch (_: Exception) { }
        }
        sessionDistractionSet = result
        lastBlocklistRefreshMs = System.currentTimeMillis()
        persistBlocklist(result)
        Log.d(TAG, "Session blocklist refreshed: ${result.size} distraction apps")
    }

    private fun persistBlocklist(set: Set<String>) {
        try {
            getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_BLOCKLIST, HashSet(set)).apply()
        } catch (_: Exception) {}
    }

    private fun loadPersistedBlocklist() {
        try {
            val saved = getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE)
                .getStringSet(KEY_BLOCKLIST, null) ?: return
            if (saved.isNotEmpty()) {
                sessionDistractionSet = HashSet(saved)
                Log.d(TAG, "Loaded persisted blocklist: ${saved.size} apps")
            }
        } catch (_: Exception) {}
    }

    private fun isSessionDistraction(packageName: String, appInfo: android.content.pm.ApplicationInfo?): Boolean {
        categoryMappings[packageName]?.let { return it.equals("Distraction", ignoreCase = true) }
        aiCategoryMappings[packageName]?.let { ai ->
            if (ai.equals("DISTRACTION", ignoreCase = true)) return true
            // AI productive verdicts (TOOLZ/productive) exempt from heuristics.
            if (ai.equals("TOOLZ", ignoreCase = true) || ai.equals("productive", ignoreCase = true)) return false
        }
        // Productive overrides (user) never blocked by heuristics below.
        if (categoryMappings[packageName].equals("Productive", ignoreCase = true)) return false
        try {
            val pm = packageManager
            val info = appInfo ?: pm.getApplicationInfo(packageName, 0)
            val cat = info.category
            if (cat == android.content.pm.ApplicationInfo.CATEGORY_GAME ||
                cat == android.content.pm.ApplicationInfo.CATEGORY_SOCIAL
            ) return true
            // VIDEO / AUDIO: block only with keyword/label evidence
            // to avoid false-positives on camera/gallery/dialer.
            if (cat == android.content.pm.ApplicationInfo.CATEGORY_VIDEO ||
                cat == android.content.pm.ApplicationInfo.CATEGORY_AUDIO
            ) {
                val label = try { pm.getApplicationLabel(info).toString() } catch (_: Exception) { "" }
                if (isLikelyDistraction(packageName) || isLikelyDistractionLabel(label) || isLikelyBrowserLabel(label)) return true
                // Bare VIDEO/AUDIO with a media-like label is still a
                // distraction vector (streaming apps with novel package names).
                val t = label.lowercase()
                if (t.contains("video") || t.contains("stream") || t.contains("play") ||
                    t.contains("tv") || t.contains("movie") || t.contains("music") ||
                    t.contains("tube") || t.contains("reel") || t.contains("short")
                ) return true
                return false
            }
            val label = try { pm.getApplicationLabel(info).toString() } catch (_: Exception) { "" }
            if (isLikelyDistraction(packageName) || isLikelyDistractionLabel(label) || isLikelyBrowserLabel(label)) return true
        } catch (_: Exception) {
            return isLikelyDistraction(packageName)
        }
        return false
    }

    /** Single-app fallback used when the warmed blocklist hasn't covered [pkg] yet. */
    private fun isUnknownAppDistraction(packageName: String): Boolean {
        if (packageName == toolzPackage) return false
        if (isHomePackage(packageName) || isSystemUi(packageName)) return false
        // Keyboards / non-launchable system entries are excluded via isSystemUi
        // above. For anything else, fall through to heuristics even when
        // getLaunchIntentForPackage() is null (work profile, disabled launcher
        // activity, instant app) — otherwise obvious distractions silently
        // escape the session block.
        if (!isLaunchableApp(packageName) && !isLikelyDistraction(packageName)) return false
        return try {
            val pm = packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            isSessionDistraction(packageName, info)
        } catch (_: Exception) {
            isLikelyDistraction(packageName)
        }
    }

    private fun isLikelyDistractionLabel(label: String): Boolean {
        if (label.isBlank()) return false
        val lower = label.lowercase()
        val keywords = setOf(
            "instagram", "tiktok", "facebook", "youtube", "netflix", "twitch",
            "snapchat", "reddit", "pinterest", "disney", "prime video", "hotstar",
            "candy crush", "clash", "pubg", "free fire", "fortnite", "minecraft",
            "roblox", "brawl stars", "ludo", "dream11", "casino", "poker", "slots",
            "tinder", "bumble", "dating",
            // Browsers (session-blocked unless user marks Productive)
            "firefox", "brave", "opera", "vivaldi", "duckduckgo", "ecosia",
            "samsung internet",
            // More social / short-video
            "threads", "bluesky", "twitter",
        )
        if (lower.trim() == "x") return true // X (Twitter rebrand) — exact match only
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
            // Messengers / social / dating (session-blocked unless marked productive)
            "whatsapp", "telegram", "discord", "messenger", "viber", "wechat", "line.",
            "tinder", "bumble", "dating", "badoo", "hinge",
            // Streaming / video
            "hotstar", "primevideo", "hbomax", "crunchyroll", "kick.", "rumble",
            "dailymotion", "vlive", "plex", "stream",
            // Games publishers / genres missed by generic "game"
            "supercell", "playrix", "zynga", "niantic", "pokem", "riot", "activision",
            "easports", "king.", "outfit7", "talkingtom", "subwaysurf", "templerun",
            "dream11", "casino", "poker", "slots", "betting", "lotto", "chess",
            // Browsers (session-blocked unless user marks Productive)
            "firefox", "mozilla", "brave", "opera", "vivaldi", "duckduckgo",
            "ecosia", "samsungbrowser", "naver", "whale", "kiwi", "stargon",
            "yandex.browser", "miuibrowser", "heytapbrowser",
            // More social / short-video (obscure pkgs)
            "musically", "trill", "likee", "mxsharing", "threads", "bluesky",
            "chrome", "chromium",
        )
        return keywords.any { lower.contains(it) }
    }

    /** Browsers are a top distraction vector: label-based catch-all. */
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

    private val launchableCache = ConcurrentHashMap<String, Boolean>()

    private fun isLaunchableApp(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return launchableCache.computeIfAbsent(packageName) { pkg ->
            try {
                packageManager.getLaunchIntentForPackage(pkg) != null
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun isSystemUi(packageName: String): Boolean {
        if (SYSTEM_UI_PACKAGES.contains(packageName)) return true
        if (packageName == "android") return true
        val lower = packageName.lowercase()
        // Keyboards / IMEs are transient system windows, never block targets.
        if (lower.contains("inputmethod") || lower.contains("keyboard") || lower.contains("swiftkey")) return true
        return packageName.startsWith("com.android.systemui") ||
                packageName.startsWith("com.google.android.permissioncontroller") ||
                packageName.startsWith("com.android.permissioncontroller") ||
                packageName.startsWith("com.samsung.android.app.aodservice") ||
                packageName.startsWith("com.samsung.android.dynamiclock") ||
                packageName.startsWith("com.miui.aod") ||
                packageName.startsWith("com.oplus.aod")
    }


    private fun currentEpoch(): Long = dismissEpoch + FocusEnforcementState.dismissEpoch.get()

    private fun markDismissed(packageName: String) {
        val now = System.currentTimeMillis()
        lastDismissedTime = now
        lastDismissedPackage = packageName
        dismissedAtMs[packageName] = now
        FocusEnforcementState.markDismissed(packageName, now)
    }

    private fun isInGrace(packageName: String): Boolean {
        if (FocusEnforcementState.isSnoozed(packageName)) return true
        if (FocusEnforcementState.isInGrace(packageName, gracePeriodMs = DISMISS_GRACE_PERIOD_MS)) return true
        if (packageName == lastDismissedPackage && System.currentTimeMillis() - lastDismissedTime < DISMISS_GRACE_PERIOD_MS) return true
        val t = dismissedAtMs[packageName] ?: return false
        return System.currentTimeMillis() - t < DISMISS_GRACE_PERIOD_MS
    }

    /**
     * Ground-truth foreground via UsageEvents. Accessibility APIs go blind for
     * FLAG_SECURE windows (banking, DRM video) and often miss gesture-nav
     * transitions; UsageEvents covers both. Null when the permission is off.
     */
    private fun getForegroundViaUsageEvents(): String? {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager
                ?: return null
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 6000L, now) ?: return null
            var lastPkg: String? = null
            val ev = android.app.usage.UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    ev.packageName?.takeIf { it.isNotBlank() }?.let { lastPkg = it }
                }
            }
            lastPkg
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Accessibility-only foreground, no stale fallback (null when undetectable). */
    private fun getDetectedForegroundPackage(): String? {
        try {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) {
                val pkg = activeRoot.packageName?.toString()
                if (!pkg.isNullOrBlank()) return pkg
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val appWindow = windows?.firstOrNull { it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                val pkg = appWindow?.root?.packageName?.toString()
                if (!pkg.isNullOrBlank()) return pkg
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to detect foreground package", e)
        }
        return null
    }

    /**
     * Combined foreground: accessibility (real-time) reconciled with
     * UsageEvents (blind-spot-proof). UsageEvents is OS-reported truth and
     * covers FLAG_SECURE windows + gesture-nav transitions that a11y misses;
     * the a11y root is often a keyboard, shade, or PiP remnant when they differ.
     */
    private fun getCombinedForegroundPackage(): String? {
        val a11y = getDetectedForegroundPackage()
        // Fast path: no session/limits work needed for our own UI.
        if (a11y == toolzPackage) return a11y
        val usage = try { getForegroundViaUsageEvents() } catch (_: Exception) { null }
        if (usage == null) return a11y ?: currentPackage
        if (a11y == null) return usage
        if (a11y == usage) return a11y
        // Transient system (keyboard / shade / permission controller) defers to usage truth.
        if (isSystemUi(a11y)) return usage
        if (isSystemUi(usage)) {
            // Usage log lagging on a transient system entry while the live
            // window already shows the real app — trust the live window.
            return a11y
        }
        // Home/launcher truth wins ONLY if we haven't just transitioned into a real app window.
        // UsageEvents lags 200ms-1.5s behind fast app launches from Home.
        if (isHomePackage(usage) && !isHomePackage(a11y)) {
            if (a11y == currentPackage && System.currentTimeMillis() - currentPackageResumedTime < 2_500L) {
                return a11y
            }
            return usage
        }
        if (isHomePackage(a11y) && !isHomePackage(usage)) return a11y
        // Our own UI wins when either side reports it (prevents relock loop
        // while RETURN/EXIT is bringing Toolz/Home forward).
        if (a11y == toolzPackage || usage == toolzPackage) {
            // Prefer the live window unless it is a transient system entry
            // (handled above). If a11y is a real app and usage says Toolz, the
            // Toolz launch landed — report Toolz so validate aborts.
            return if (isSystemUi(a11y)) usage else a11y
        }
        // App-vs-app: prefer OS usage truth. The usage log can lag ~1s behind
        // fast switches, but trusting a stale a11y window blocks the wrong app
        // (or misses PiP / split-screen foreground), which is worse.
        // Exception: if usage still equals the previously tracked package and
        // a11y reports a *different launchable* app, the live window is fresher.
        if (usage == currentPackage && a11y != currentPackage) return a11y
        return usage
    }

    private fun getTodayUsage(packageName: String): Long {
        // Aggregate query already includes foreground time up to now; adding a
        // manual session delta double-counts and fires limits early.
        return try {
            usageRepository.queryPackageUsageToday(packageName)
        } catch (e: Exception) {
            Log.e(TAG, "Error querying usage stats", e)
            0L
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

    private fun lockMessage(packageName: String, isSessionBlock: Boolean, appName: String): String =
        if (isSessionBlock) getString(R.string.st_FocusLock_MessageSession, appName)
        else getString(R.string.st_FocusLock_MessageLimit, appName)

    /**
     * Primary blocker: launches [FocusLockActivity] inside Android's normal Activity stack so
     * system gestures, Back, Home, Recents, notification shade, lock screen, and Power Menu
     * remain fully usable. Falls back to the hardened non-focusable overlay only if launch fails.
     *
     * @return true when [FocusLockActivity] was launched successfully (caller must NOT send
     * GLOBAL_ACTION_HOME or it will immediately close the lock screen).
     */
    private fun presentBlocker(
        packageName: String,
        isSessionBlock: Boolean,
        isManualBlock: Boolean = false,
        startEpoch: Long,
        usedMillis: Long = 0L,
        limitMillis: Long = 0L,
    ): Boolean {
        if (startEpoch != currentEpoch() || isInGrace(packageName)) return true
        val label = resolveAppLabel(packageName)
        FocusEnforcementState.currentLockedPackage = packageName
        FocusEnforcementState.currentLockIsSession = isSessionBlock
        try {
            val lockIntent = FocusLockActivity.createIntent(
                context = this@FocusFlowAccessibilityService,
                packageName = packageName,
                appName = label,
                isSessionBlock = isSessionBlock,
                isManualBlock = isManualBlock,
                usedMillis = usedMillis,
                limitMillis = limitMillis,
            )
            Log.i(TAG, "Launching FocusLockActivity for $packageName (session=$isSessionBlock, manual=$isManualBlock)")
            FocusEnforcementState.isLockActivityVisible = false
            startActivity(lockIntent)
            if (isOverlayShowing) hideOverlay()
            // Android 10–17 can silently drop background startActivity() without throwing.
            // Check FocusLockActivity's own onResume flag instead of guessing via rootInActiveWindow:
            // if FocusLockActivity did NOT actually come to the front within 300ms, show the
            // hardened non-focusable TYPE_ACCESSIBILITY_OVERLAY directly over the blocked app
            // (do NOT call GLOBAL_ACTION_HOME immediately or it yanks Home and hides the overlay).
            serviceScope.launch(Dispatchers.Default) {
                delay(300L)
                if (startEpoch != currentEpoch() || isInGrace(packageName)) return@launch
                if (FocusEnforcementState.isLockActivityVisible) return@launch
                val fgAfter = try { getDetectedForegroundPackage() } catch (_: Exception) { null } ?: currentPackage
                if (fgAfter == toolzPackage || (fgAfter != null && isHomePackage(fgAfter))) return@launch
                Log.w(TAG, "FocusLockActivity did not resume for $packageName (fg=$fgAfter); showing hardened overlay fallback")
                showOverlay(packageName, isSessionBlock, startEpoch)
                muteLockedAppAudio(packageName)
            }
            return true
        } catch (e: Exception) {
            Log.w(TAG, "FocusLockActivity launch failed, using safe fallback overlay", e)
        }
        showOverlay(packageName, isSessionBlock, startEpoch)
        return false
    }

    private fun showOverlay(
        packageName: String,
        isSessionBlock: Boolean = false,
        startEpoch: Long = currentEpoch(),
    ) {
        if (startEpoch != currentEpoch() || isInGrace(packageName)) return
        // WindowManager must be touched on Main. Re-check epoch + grace ON Main
        // to close the race where a queued show re-adds the overlay right after Exit.
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            val cached = labelCache[packageName] ?: packageName
            serviceScope.launch(Dispatchers.Main) {
                showOverlayInternal(packageName, isSessionBlock, cached, startEpoch)
            }
        } else {
            showOverlayInternal(packageName, isSessionBlock, labelCache[packageName] ?: packageName, startEpoch)
        }
        if (labelCache[packageName] != null) return
        serviceScope.launch(Dispatchers.IO) {
            val label = resolveAppLabel(packageName)
            withContext(Dispatchers.Main) {
                if (isOverlayShowing && overlayShowingForPackage == packageName) {
                    try {
                        overlayView?.findViewById<TextView>(R.id.tv_lock_message)?.text =
                            lockMessage(packageName, isSessionBlock, label)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    private fun showOverlayInternal(
        packageName: String,
        isSessionBlock: Boolean,
        appName: String,
        startEpoch: Long,
    ) {
        // Re-verify freshness on the Main thread immediately before attaching any window.
        if (startEpoch != currentEpoch() || isInGrace(packageName)) {
            Log.d(TAG, "showOverlayInternal: Dropped stale show for $packageName")
            return
        }
        if (packageName == toolzPackage || isHomePackage(packageName) || isSystemUi(packageName)) {
            return
        }
        // Single-flight sync guard — no async gap, so no leaked duplicates.
        if (isOverlayShowing && overlayShowingForPackage == packageName && overlayView?.isAttachedToWindow == true) {
            Log.d(TAG, "showOverlay: Already showing for $packageName")
            return
        }

        Log.d(TAG, "Showing hardened fallback overlay for: $packageName (Session block: $isSessionBlock)")

        try {
            removeOverlayInternal()

            // Safe window flags: NEVER steal input focus, NEVER cover status/nav bars or power dialog.
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val inflater = LayoutInflater.from(this@FocusFlowAccessibilityService)
            val view = inflater.inflate(R.layout.layout_focus_lock, null)

            val message = if (isSessionBlock) {
                getString(R.string.st_FocusLock_MessageSession, appName)
            } else {
                getString(R.string.st_FocusLock_MessageLimit, appName)
            }
            view.findViewById<TextView>(R.id.tv_lock_message)?.text = message

            view.findViewById<Button>(R.id.btn_exit)?.setOnClickListener {
                Log.d(TAG, "Overlay: Open-Focus-Flow clicked for $packageName")
                onReturnToFocusFlowClicked(packageName)
            }

            view.findViewById<Button>(R.id.btn_dismiss)?.setOnClickListener {
                Log.d(TAG, "Overlay: Exit-to-Home clicked for $packageName")
                onExitToHomeClicked(packageName)
            }

            view.findViewById<Button>(R.id.btn_snooze)?.setOnClickListener {
                Log.d(TAG, "Overlay: Allow-5m snooze clicked for $packageName")
                FocusEnforcementState.snoozePackage(packageName)
                dismissEpoch++
                hideOverlay()
            }

            windowManager?.addView(view, params)
            overlayView = view
            isOverlayShowing = true
            overlayShowingForPackage = packageName
            overlayShownAtMs = System.currentTimeMillis()
            scheduleOverlayAutoDismiss()
            Log.d(TAG, "Hardened fallback overlay added for $packageName")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add window overlay", e)
            overlayView = null
            isOverlayShowing = false
            overlayShowingForPackage = null
            overlayShownAtMs = 0L
        }
    }

    private fun scheduleOverlayAutoDismiss() {
        overlayTimeoutJob?.cancel()
        overlayTimeoutJob = serviceScope.launch {
            delay(MAX_OVERLAY_LIFETIME_MS)
            if (isOverlayShowing) {
                Log.w(TAG, "Fallback overlay hit ${MAX_OVERLAY_LIFETIME_MS}ms safety timeout, dismissing")
                hideOverlay()
            }
        }
    }

    /**
     * Escape hatch: dismiss blocker, grant grace, and open Toolz Focus Flow once cleanly.
     * No competing retry/HOME timers that could yank the user back unexpectedly.
     */
    private fun onReturnToFocusFlowClicked(blockedPackage: String) {
        markDismissed(blockedPackage)
        dismissEpoch++
        hideOverlay()
        try {
            val intent = Intent(this@FocusFlowAccessibilityService, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                putExtra(MainActivity.EXTRA_NAVIGATE_TO, Screen.FocusFlow.route)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Return-to-Focus-Flow startActivity failed, going Home", e)
            try {
                performGlobalAction(GLOBAL_ACTION_HOME)
            } catch (_: Exception) {}
            try {
                Toast.makeText(
                    this@FocusFlowAccessibilityService,
                    getString(R.string.st_FocusLock_ToastCantOpen),
                    Toast.LENGTH_LONG
                ).show()
            } catch (_: Exception) {}
        }
    }

    /**
     * Secondary escape hatch (small button): just exit the blocked app to the
     * launcher without opening Toolz. Grace period prevents instant re-lock.
     */
    private fun onExitToHomeClicked(blockedPackage: String) {
        markDismissed(blockedPackage)
        dismissEpoch++
        hideOverlay()
        try {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } catch (e: Exception) {
            Log.w(TAG, "Exit-to-Home global action failed", e)
        }
        serviceScope.launch(Dispatchers.Default) {
            delay(300)
            try {
                getCombinedForegroundPackage()?.let {
                    currentPackage = it
                    currentPackageResumedTime = System.currentTimeMillis()
                }
            } catch (_: Exception) {}
            delay(200)
            stopLockedAppInBackground(blockedPackage)
        }
    }

    private fun hideOverlay() {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            serviceScope.launch(Dispatchers.Main) { hideOverlay() }
            return
        }
        if (isOverlayShowing) {
            Log.d(TAG, "Hiding overlay for $overlayShowingForPackage")
        }
        // Always attempt removal — guarantees no leaked WindowManager view
        // can leave the user stuck on a stale blocker.
        removeOverlayInternal()
        overlayTimeoutJob?.cancel()
        overlayTimeoutJob = null
        isOverlayShowing = false
        overlayShowingForPackage = null
        overlayShownAtMs = 0L
        clearBlockEnforcement()
    }

    private fun removeOverlayInternal() {
        overlayView?.let {
            try {
                if (it.isAttachedToWindow) {
                    windowManager?.removeView(it)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error removing view from window manager", e)
            }
            overlayView = null
        }
    }

    private fun enforceLockedApp(packageName: String) {
        if (blockedPackagePendingDismissal == packageName) return // Already enforcing
        Log.d(TAG, "Enforcing block for $packageName")
        blockedPackagePendingDismissal = packageName
        muteLockedAppAudio(packageName)

        backgroundStopJob?.cancel()
        backgroundStopJob = serviceScope.launch {
            Log.d(TAG, "Performing Global Action HOME")
            performGlobalAction(GLOBAL_ACTION_HOME)
            delay(500)
            stopLockedAppInBackground(packageName)
        }
    }

    private fun shouldKeepOverlayVisibleOnHome(): Boolean {
        if (!isOverlayShowing) return false
        if (overlayShowingForPackage == null) return false
        if (blockedPackagePendingDismissal != overlayShowingForPackage) return false
        // Bounded anti-bypass: Home always escapes after HOME_KEEP_OVERLAY_MS
        // so the user can never be permanently stuck on the blocker.
        if (System.currentTimeMillis() - overlayShownAtMs > HOME_KEEP_OVERLAY_MS) return false
        return true
    }

    private fun muteLockedAppAudio(packageName: String) {
        if (mutedPackage == packageName) return

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (previousMusicVolume == null) {
            previousMusicVolume = currentVolume
        }
        if (currentVolume > 0) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        }
        mutedPackage = packageName
    }

    private fun restoreAudioAfterBlock() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val volumeToRestore = previousMusicVolume ?: return
        if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeToRestore, 0)
        }
        previousMusicVolume = null
        mutedPackage = null
    }

    private fun stopLockedAppInBackground(packageName: String) {
        // Best-effort only: killBackgroundProcesses is a no-op for the current
        // foreground app on modern Android. The real enforcement is the overlay
        // + GLOBAL_ACTION_HOME above; never rely on this to close the app.
        try {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.killBackgroundProcesses(packageName)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to request background stop for $packageName", e)
        }
    }

    private fun clearBlockEnforcement() {
        backgroundStopJob?.cancel()
        backgroundStopJob = null
        blockedPackagePendingDismissal = null
        restoreAudioAfterBlock()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Remove synchronously: hideOverlay() posts via the scope when
        // off-thread, but the scope is cancelled below — a posted hide would
        // never run and leak the window (stuck overlay across restarts).
        try {
            overlayView?.let {
                try {
                    if (it.isAttachedToWindow) windowManager?.removeView(it)
                } catch (_: Exception) {}
                overlayView = null
            }
        } catch (_: Exception) {}
        systemEventReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
            systemEventReceiver = null
        }
        updateGuardNotification(false)
        overlayTimeoutJob?.cancel()
        overlayTimeoutJob = null
        isOverlayShowing = false
        overlayShowingForPackage = null
        validationJob?.cancel()
        backgroundStopJob?.cancel()
        backgroundStopJob = null
        blockedPackagePendingDismissal = null
        try { restoreAudioAfterBlock() } catch (_: Exception) {}
        serviceScope.cancel()
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility Service Interrupted")
    }
}
