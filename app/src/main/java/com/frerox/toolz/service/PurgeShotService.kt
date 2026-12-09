/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import com.frerox.toolz.R
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.purgeshot.PurgeShotHandler
import com.frerox.toolz.data.purgeshot.PurgeShotPermissionHelper
import com.frerox.toolz.data.purgeshot.PurgeShotRepository
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.shizuku.ShizukuHelper
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Live-process event listener: watches MediaStore.Images for new screenshots while Toolz's
 * process is alive, for lower-latency detection than the JobScheduler fallback in
 * [PurgeShotObserverJobService] (which is the path that keeps working once this service and
 * its process are gone).
 *
 * All actual "is this a screenshot / is it new" logic lives in [PurgeShotDetector], shared
 * with the JobScheduler fallback so the two paths can't disagree about what they've seen.
 */
@AndroidEntryPoint
class PurgeShotService : Service() {

    companion object {
        private const val TAG = "PurgeShotService"
        const val ACTION_START = "com.frerox.toolz.PURGESHOT_START"
        const val ACTION_STOP = "com.frerox.toolz.PURGESHOT_STOP"
        const val ACTION_HANDLE_FALLBACK = "com.frerox.toolz.PURGESHOT_HANDLE_FALLBACK"
        private const val NOTIF_ID = 4100
        const val CHANNEL_ID = "purgeshot_channel"
        const val ALERTS_CHANNEL_ID = "purgeshot_alerts_v3"
        private const val OBSERVER_DEBOUNCE_MS = 500L
    }

    /**
     * Public so [PurgeShotDetector] (query/heuristic logic) and
     * [com.frerox.toolz.data.purgeshot.PurgeShotHandler] (routing after detection) can share
     * one candidate type instead of each defining their own and drifting apart.
     */
    data class ScreenshotCandidate(
        val uri: android.net.Uri,
        val displayName: String,
        val dateAddedMs: Long,
        val relativePath: String?,
        val filePath: String?,
        val bucketName: String? = null
    )

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var repository: PurgeShotRepository
    @Inject lateinit var shizukuExecutor: ShizukuShellExecutor
    @Inject lateinit var gate: SpoofGate

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observer: ContentObserver? = null
    private var observerThread: HandlerThread? = null
    private var lastTriggerMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        createChannelIfNeeded()
        // DEV-SPOOF: creating this service (even via a STOP intent) must not
        // arm the observer or re-schedule real deletions while sandboxed.
        if (gate.sandboxed(DevToolId.SYSTEM)) {
            Log.w(TAG, "DevSpoof: SYSTEM sandbox active — PurgeShot observer/reschedule skipped")
            return
        }
        registerObserver()
        scope.launch { runCatching { repository.ensureRestoredAndRescheduled() } }
        // Privileged access can silently grant the runtime permissions the
        // detection query needs. Doing it here (not only in the UI) makes
        // PurgeShot work outside Toolz even if the user never opens its screen.
        scope.launch {
            try {
                val privileged = settingsRepository.privilegedPurgeShotEnabled.first()
                val hasBackend = ShizukuHelper.isAuthorized() || ShizukuHelper.isRootBinaryAvailable()
                if (privileged && hasBackend && !PurgeShotDetector.hasMediaPermission(this@PurgeShotService)) {
                    PurgeShotPermissionHelper.forceAllPermissionsViaShizuku(
                        this@PurgeShotService,
                        shizukuExecutor,
                    )
                }
            } catch (_: Exception) {
            }
        }
        // If the process died (or was killed by the OS) after a screenshot was
        // detected but before the user resolved the prompt, re-arm it now.
        scope.launch {
            runCatching { PurgeShotHandler.restorePendingPrompts(this@PurgeShotService, settingsRepository) }
        }
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return
            // 1. Silent low-importance channel for ongoing foreground service
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = android.app.NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.st_PurgeShot_Channel_Service_Name),
                    android.app.NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.st_PurgeShot_Channel_Service_Desc)
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(ch)
            }
            // 2. High-importance channel for screenshot prompts, heads-up notifications & popup alerts
            if (mgr.getNotificationChannel(ALERTS_CHANNEL_ID) == null) {
                val alertCh = android.app.NotificationChannel(
                    ALERTS_CHANNEL_ID,
                    getString(R.string.st_PurgeShot_Channel_Alerts_Name),
                    android.app.NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = getString(R.string.st_PurgeShot_Channel_Alerts_Desc)
                    enableVibration(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setShowBadge(true)
                }
                mgr.createNotificationChannel(alertCh)
            }
        }
    }

    private fun registerObserver() {
        if (observer != null) return
        // Dedicated background thread instead of the main looper: onChange does non-trivial
        // work (dispatch into a coroutine that queries MediaStore), and MediaStore can fire
        // bursts of change notifications (e.g. a gallery sync) — keeping that off the main
        // thread avoids UI jank if the process happens to have UI visible when it fires.
        val thread = HandlerThread("PurgeShotObserver").apply { start() }
        observerThread = thread
        val handler = Handler(thread.looper)
        observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                val now = System.currentTimeMillis()
                if (now - lastTriggerMs < OBSERVER_DEBOUNCE_MS) return
                lastTriggerMs = now
                scope.launch {
                    handleTrigger()
                }
            }
        }
        try {
            val cr = contentResolver
            // BEST fix: observe BOTH Images and Files. Previous Images-only missed OEMs that
            // insert screenshot via Files first (MediaStore.Files) and only index to Images after
            // 1-3s. Without Files observer, handleTrigger never fired for those screenshots and
            // we relied solely on JobScheduler (which has 900ms batch delay). Watching both
            // guarantees first-trigger detection anywhere, with debounce to avoid battery drain.
            cr.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer!!)
            cr.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer!!)
            Log.d(TAG, "ContentObserver registered (Images+Files)")
        } catch (e: Exception) {
            Log.w(TAG, "register observer failed", e)
        }
    }

    private fun unregisterObserver() {
        observer?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        observer = null
        observerThread?.quitSafely()
        observerThread = null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Service killed by swipe — restart if still enabled (outside Toolz resilience)
        scope.launch {
            try {
                if (settingsRepository.purgeShotEnabled.first()) {
                    val restart = Intent(this@PurgeShotService, PurgeShotService::class.java).apply { action = ACTION_START }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(restart) else startService(restart)
                    PurgeShotObserverJobService.schedule(this@PurgeShotService)
                }
            } catch (_: Exception) {
            }
        }
    }


    private suspend fun handleTrigger() {
        try {
            // BEST fix: don't hard-return on missing permission — let detector try File fallback
            // (MANAGE_EXTERNAL_STORAGE) and post permission notification itself. Service's old
            // early-return prevented detector's File fallback from ever running.
            if (!PurgeShotDetector.hasMediaPermission(this)) {
                Log.w(TAG, "Missing media permission — will still attempt detection via File fallback")
                // Don't return; detector will post notification and try File listing
            }
            delay(PurgeShotDetector.SETTLE_DELAY_MS)
            PurgeShotDetector.detectAndHandle(
                context = this,
                repository = repository,
                settingsRepository = settingsRepository,
                awaitSettle = false, // already settled above
                isPoll = false
            )
            // A MediaStore change can also mean the user deleted a queued
            // screenshot from their gallery. Reconcile so the queue does not
            // keep a countdown for a file that no longer exists.
            runCatching { repository.reconcilePending() }
        } catch (e: Exception) {
            Log.w(TAG, "handleTrigger failed", e)
        }
    }

    private fun tryStartForeground(notification: Notification) {
        // Background toggle OFF → satisfy FGS requirement, then hide "PurgeShot active".
        scope.launch {
            val backgroundEnabled = try { settingsRepository.backgroundNotificationsEnabled.first() } catch (_: Exception) { true }
            if (!backgroundEnabled) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    } else {
                        startForeground(NOTIF_ID, notification)
                    }
                } catch (_: Exception) {}
                try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
                try {
                    (getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager)?.cancel(NOTIF_ID)
                } catch (_: Exception) {}
                try { PurgeShotObserverJobService.schedule(this@PurgeShotService) } catch (_: Exception) {}
                return@launch
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIF_ID, notification)
                }
            } catch (e: Exception) {
            // Android 14+ throws ForegroundServiceStartNotAllowedException when starting FGS from background
            // after swipe or boot while app not in foreground. Don't crash — keep the ContentObserver
            // alive as a background observer (works while process is alive) and rely on JobScheduler +
            // WorkManager poll for outside-process detection. The observer will still catch screenshots
            // while the service process lives, just without a sticky notification.
            Log.w(TAG, "startForeground blocked (background), continuing as background observer", e)
            // Still ensure detector + Job are armed so "outside Toolz" path works.
            try { PurgeShotObserverJobService.schedule(this@PurgeShotService) } catch (_: Exception) {}
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // DEV-SPOOF: alarm/boot/restart intents bypass the VM — never arm
        // detection or rescheduling while sandboxed (STOP still passes).
        if (intent?.action != ACTION_STOP && gate.sandboxed(DevToolId.SYSTEM)) {
            Log.w(TAG, "DevSpoof: SYSTEM sandbox active — PurgeShot start blocked")
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> {
                try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HANDLE_FALLBACK -> {
                // Invoked when something (e.g. a manual re-check) wants the live service to
                // re-run detection immediately rather than wait for the next MediaStore change.
                scope.launch { handleTrigger() }
                val notif = buildForegroundNotification()
                tryStartForeground(notif)
                scope.launch { runCatching { repository.ensureRestoredAndRescheduled() } }
                return START_STICKY
            }
        }
        val notif = buildForegroundNotification()
        tryStartForeground(notif)
        scope.launch { runCatching { repository.ensureRestoredAndRescheduled() } }
        return START_STICKY
    }

    private fun buildForegroundNotification(): Notification {
        val launchIntent = Intent(this, com.frerox.toolz.MainActivity::class.java).apply {
            // Must be the real route, not a display label. A stale "purgeshot"
            // extra used to crash Navigation with "destination not found".
            putExtra(com.frerox.toolz.MainActivity.EXTRA_NAVIGATE_TO, com.frerox.toolz.ui.navigation.Screen.PurgeShot.route)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = android.app.PendingIntent.getActivity(
            this, NOTIF_ID, launchIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.st_PurgeShot_Title))
            .setContentText(getString(R.string.st_PurgeShot_Service_Watching))
            .setContentIntent(pi)
            .setSmallIcon(R.drawable.ic_stat_toolz)
            // Ongoing status notification: no large icon so the text stays readable.
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onDestroy() {
        unregisterObserver()
        scope.cancel()
        super.onDestroy()
        Log.d(TAG, "Service destroyed")
    }

    override fun onBind(intent: Intent?): IBinder? = null
}