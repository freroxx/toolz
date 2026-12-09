/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.clipboard.ClipboardAiProcessor
import com.frerox.toolz.data.clipboard.ClipboardCaptureProcessor
import com.frerox.toolz.data.clipboard.ClipboardCaptureState
import com.frerox.toolz.data.clipboard.ClipboardGate
import com.frerox.toolz.data.clipboard.ClipboardHashing
import com.frerox.toolz.data.clipboard.ClipboardPayload
import com.frerox.toolz.data.clipboard.ClipboardPayloadItem
import com.frerox.toolz.data.clipboard.ClipboardScreenshotIngestor
import com.frerox.toolz.data.clipboard.ClipboardSelfCopyGuard
import com.frerox.toolz.data.clipboard.ClipboardSource
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.NotificationHelper
import com.frerox.toolz.util.shizuku.ShizukuHelper
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

private const val TAG = "ClipboardService"

/**
 * Foreground clipboard watcher.
 *
 * Android 10+ blocks background clipboard reads for ordinary apps. Toolz only
 * runs this service when Shizuku is authorized, and background reads go
 * through the Shizuku user service, which calls `IClipboard` as the shell
 * user (UID 2000). The Toolz UID app-op path is gone: the clipboard service
 * checks the calling UID, so it never unlocked background reads.
 *
 * Otherwise the service stops and the UI falls back to manual capture, the QS
 * tile, the popup, share targets and `ACTION_PROCESS_TEXT`. No fake promises.
 */
@AndroidEntryPoint
class ClipboardService : Service() {

    @Inject lateinit var captureProcessor: ClipboardCaptureProcessor
    @Inject lateinit var aiProcessor: ClipboardAiProcessor
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var shizukuExecutor: ShizukuShellExecutor
    @Inject lateinit var screenshotIngestor: ClipboardScreenshotIngestor
    @Inject lateinit var gate: SpoofGate

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var clipboardManager: ClipboardManager? = null
    @Volatile private var monitoringEnabled = true
    @Volatile private var excludeSensitive = false
    @Volatile private var onboardingSeen = false
    @Volatile private var captureScreenshots = true
    @Volatile private var privilegedClipboardAllowed = true
    @Volatile private var gateStatus: ClipboardGate.Status = ClipboardGate.Status.SETUP_REQUIRED
    @Volatile private var lastFingerprint: String? = null
    /** Revision (ClipDescription timestamp) of the last handled clipboard write. */
    @Volatile private var lastClipTimestamp = 0L
    private val captureMutex = Mutex()
    @Volatile private var foregroundStarted = false
    @Volatile private var stopping = false
    @Volatile private var manualCaptureRequested = false
    @Volatile private var settingsCollectorStarted = false
    @Volatile private var lastScreenshotScanAt = 0L
    private var screenshotObserver: ContentObserver? = null
    private var screenshotScanJob: Job? = null
    private val screenInteractive = MutableStateFlow(true)
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> screenInteractive.value = false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive.value = true
                }
            }
        }
    }

    /** Combined settings snapshot consumed by the service collector. */
    private data class ClipboardSettingsSnapshot(
        val monitoring: Boolean,
        val excludeSensitive: Boolean,
        val onboardingSeen: Boolean,
        val captureScreenshots: Boolean,
        val privilegedClipboard: Boolean,
    )

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        serviceScope.launch {
            if (!monitoringEnabled) return@launch
            if (!backgroundCapable()) return@launch
            // Every real copy event must become a capture, including the same
            // content copied twice. Wait for an in-flight read instead of
            // dropping the event and never dedupe against the previous one.
            captureCurrentClipboard(
                source = ClipboardSource.LISTENER,
                waitForLock = true,
                dedupe = false,
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        // DEV-SPOOF: sandboxed clipboard must stop real capture entirely —
        // never claim ownership, never register listeners, never poll.
        if (gate.sandboxed(DevToolId.CLIPBOARD)) {
            stopping = true
            isRunning = false
            captureReady = false
            stopSelf()
            return
        }
        // Claim capture ownership before anything else so the foreground
        // listener in ClipboardViewModel does not race a capture while the
        // service is still starting up.
        isRunning = true
        NotificationHelper.createAllChannels(this)
        try {
            startForegroundCompat(createNotification())
            foregroundStarted = true
        } catch (e: Exception) {
            // Android 12+ can reject a background FGS start. Stop honestly
            // instead of crash-looping; the UI will show the fallback banner.
            // Release the capture-ownership claim immediately: the screen-level
            // listener must take over even before `onDestroy` runs.
            Log.w(TAG, "Could not start foreground service: ${e.message}")
            stopping = true
            isRunning = false
            captureReady = false
            stopSelf()
            return
        }

        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
        screenInteractive.value = isInteractive()
        registerScreenReceiver()
        registerScreenshotObserver()

        serviceScope.launch { watchLoop() }
        // DEV-SPOOF: turning the clipboard sandbox on must stop a live service.
        serviceScope.launch {
            gate.active(DevToolId.CLIPBOARD).collect { spoofed -> if (spoofed) stopSelf() }
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }
            screenReceiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Could not register screen receiver: ${e.message}")
        }
    }

    /**
     * Watches MediaStore so a new screenshot is copied into clipboard history
     * even when the screen-capture app never touched the clipboard. This is
     * deliberately independent of the PurgeShot feature: PurgeShot may be
     * disabled (or configured to only warn) while the user still wants
     * screenshots in their clipboard history.
     */
    private fun registerScreenshotObserver() {
        if (screenshotObserver != null) return
        try {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    super.onChange(selfChange, uri)
                    screenshotScanJob?.cancel()
                    screenshotScanJob = serviceScope.launch {
                        // MediaStore usually inserts the row before the bytes
                        // are fully written; debounce bursts and let it settle.
                        delay(SCREENSHOT_SETTLE_DELAY_MS)
                        scanScreenshots(minIntervalMs = 0L, isPoll = false)
                    }
                }
            }
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            screenshotObserver = observer
        } catch (e: Exception) {
            Log.w(TAG, "Could not register screenshot observer: ${e.message}")
        }
    }

    /**
     * Polls MediaStore for recent screenshots. The observer handles the live
     * case; this covers OEMs that coalesce or skip change notifications and
     * service restarts. A minimum interval keeps the 5s poll loop cheap.
     */
    private suspend fun scanScreenshots(minIntervalMs: Long, isPoll: Boolean) {
        if (gate.sandboxed(DevToolId.CLIPBOARD)) return
        if (!monitoringEnabled || !captureScreenshots) return
        if (!PurgeShotDetector.hasMediaPermission(this)) return
        val now = System.currentTimeMillis()
        if (minIntervalMs > 0 && now - lastScreenshotScanAt < minIntervalMs) return
        lastScreenshotScanAt = now
        try {
            val ingested = screenshotIngestor.ingestRecentScreenshots(isPoll = isPoll)
            if (ingested > 0) Log.d(TAG, "Captured $ingested screenshot(s)")
        } catch (e: Exception) {
            Log.w(TAG, "Screenshot scan failed: ${e.message}")
        }
    }

    private fun startSettingsCollector() {
        if (settingsCollectorStarted) return
        settingsCollectorStarted = true
        serviceScope.launch {
            combine(
                settingsRepository.clipboardMonitoringEnabled,
                settingsRepository.clipboardExcludeSensitive,
                settingsRepository.clipboardOnboardingSeen,
                settingsRepository.clipboardCaptureScreenshots,
                settingsRepository.privilegedClipboardEnabled,
            ) { monitoring, exclude, seen, screenshots, privClipboard ->
                ClipboardSettingsSnapshot(monitoring, exclude, seen, screenshots, privClipboard)
            }
                .collect { snapshot ->
                    val (monitoring, exclude, seen, screenshots, privClipboard) = snapshot
                    // Changing the sensitivity filter must force the next poll
                    // to re-evaluate the current clip: the fingerprint may be
                    // the same but the capture decision is now different.
                    if (excludeSensitive != exclude) {
                        lastFingerprint = null
                        ClipboardCaptureState.clearFingerprint()
                    }
                    monitoringEnabled = monitoring
                    excludeSensitive = exclude
                    onboardingSeen = seen
                    captureScreenshots = screenshots
                    privilegedClipboardAllowed = privClipboard
                    gateStatus = ClipboardGate.evaluate(
                        context = this@ClipboardService,
                        monitoringEnabled = monitoring,
                        onboardingSeen = seen,
                    )
                    // Tell the screen-level listener whether the service can
                    // really read the clipboard now; `isRunning` alone is not
                    // enough while the gate is still SETUP_REQUIRED.
                    publishCaptureState(monitoring && backgroundCapable())
                    updateNotification()
                    if (!monitoring || !backgroundCapable()) {
                        if (manualCaptureRequested) return@collect
                        Log.d(TAG, "Clipboard gate not background-capable: $gateStatus")
                        stopSelf()
                    }
                }
        }
    }

    private fun backgroundCapable(): Boolean =
        gateStatus == ClipboardGate.Status.ACTIVE_SHIZUKU

    /**
     * Primary path: system listener. Safety net: adaptive interactive poll.
     * Suspends completely when the screen is off so there are zero CPU/binder
     * wakeups in the pocket, then runs one immediate check on screen-on.
     */
    private suspend fun watchLoop() {
        while (serviceScope.isActive) {
            // Suspend with zero wakeups while the screen is off.
            if (!screenInteractive.value && !isInteractive()) {
                screenInteractive.first { it }
            }
            try {
                if (monitoringEnabled && backgroundCapable()) {
                    captureCurrentClipboard(source = ClipboardSource.POLL)
                    scanScreenshots(
                        minIntervalMs = SCREENSHOT_POLL_INTERVAL_MS,
                        isPoll = true,
                    )
                    if (aiProcessor.canAutoProcess()) aiProcessor.processQueued(1)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Clipboard poll failed: ${e.message}")
            }
            val interval = SHIZUKU_POLL_INTERVAL_MS
            delay(interval)
        }
    }

    private fun isInteractive(): Boolean = try {
        (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
    } catch (_: Exception) {
        true
    }

    /**
     * Capture the current clipboard.
     *
     * @param waitForLock true for listener/manual captures: wait for an
     *   in-flight read instead of dropping the event. Polling passes false so
     *   overlapping passes are coalesced.
     * @param dedupe false for listener/manual captures. The system fires
     *   `onPrimaryClipChanged` for every copy, including copying the exact
     *   same text twice; suppressing that would lose a real user event. The
     *   capture processor's content dedupe turns it into a BUMP instead.
     */
    private suspend fun captureCurrentClipboard(
        source: String,
        waitForLock: Boolean = false,
        dedupe: Boolean = true,
    ) {
        // DEV-SPOOF: no real clipboard reads while the sandbox is on.
        if (gate.sandboxed(DevToolId.CLIPBOARD)) return
        if (waitForLock) {
            captureMutex.lock()
        } else if (!captureMutex.tryLock()) {
            return
        }
        try {
            // Background polls must read as the shell user through Shizuku:
            // a Toolz-UID read returns empty while another app is focused.
            // Foreground-capable captures (listener, manual) try the rich
            // standard read first (HTML, URIs, multi-item clips), then fall
            // back to the Shizuku plain-text read.
            val payload = if (source == ClipboardSource.POLL) {
                readShizukuPayload(source) ?: readSystemClipboard(source)
            } else {
                readSystemClipboard(source) ?: readShizukuPayload(source)
            } ?: return
            val fingerprint = fingerprint(payload)
            // Writes initiated from the clipboard history already bumped the
            // entry through markCopied; capturing them again would double-bump
            // and bulk copy would insert its synthesized aggregate as a clip.
            if (ClipboardSelfCopyGuard.consume(payload)) {
                // Remember the revision even when the write is skipped: the
                // guard token is single-use, so a duplicate listener callback
                // (or the next poll) would otherwise treat Toolz's own copy as
                // a brand-new clip.
                rememberHandled(payload.clipTimestamp, fingerprint)
                return
            }
            // Duplicate listener callbacks for one write share the same
            // ClipDescription timestamp; a genuine repeat copy gets a fresh
            // one. Drop only true duplicate callbacks.
            if (isDuplicateCallback(payload.clipTimestamp, fingerprint)) return
            // A manual/listener capture must retry even when the fingerprint
            // matches the last capture. The previous attempt may have been
            // ignored by the sensitivity filter or rejected by a quota.
            if (dedupe && !shouldProcess(fingerprint)) return
            // Read the preference fresh: the service can capture before the
            // settings collector has delivered its first value, and a stale
            // default would store sensitive clips the user asked to discard.
            val result = captureProcessor.process(payload, currentExcludeSensitive())
            handleOutcome(result.outcome, fingerprint, payload.clipTimestamp)
        } catch (e: Exception) {
            Log.w(TAG, "Clipboard capture failed: ${e.message}")
        } finally {
            captureMutex.unlock()
        }
    }

    private suspend fun readShizukuPayload(source: String): ClipboardPayload? {
        if (!privilegedClipboardAllowed) return null
        if (!ShizukuHelper.isAuthorized()) return null
        val text = try {
            shizukuExecutor.getClipboardText()
        } catch (e: Exception) {
            // Shizuku can die between the authorization check and the call,
            // or the ROM may reject `cmd clipboard get`.
            Log.w(TAG, "Shizuku clipboard read failed: ${e.message}")
            null
        }
        if (text.isNullOrBlank()) return null
        return ClipboardPayload(
            items = listOf(ClipboardPayloadItem(text = text)),
            source = source,
        )
    }

    private fun shouldProcess(fingerprint: String): Boolean =
        fingerprint != lastFingerprint

    /**
     * Reads the sensitivity filter directly from settings. Falls back to the
     * last collected value only when the settings store itself fails, so a
     * transient read error cannot silently change the privacy decision.
     */
    private suspend fun currentExcludeSensitive(): Boolean = try {
        settingsRepository.clipboardExcludeSensitive.first()
    } catch (e: Exception) {
        Log.w(TAG, "Could not read clipboard sensitivity preference: ${e.message}")
        excludeSensitive
    }

    private suspend fun handleOutcome(
        outcome: ClipboardCaptureProcessor.Outcome,
        fingerprint: String,
        clipTimestamp: Long? = null,
    ) {
        if (outcome == ClipboardCaptureProcessor.Outcome.FAILED) return
        rememberHandled(clipTimestamp, fingerprint)
        // The capture processor already enforces retention after inserting a
        // clip. Running it again here doubled the DB work on every capture.
        if (outcome == ClipboardCaptureProcessor.Outcome.INSERTED ||
            outcome == ClipboardCaptureProcessor.Outcome.BUMPED
        ) {
            if (aiProcessor.canAutoProcess()) aiProcessor.processQueued(1)
        }
    }

    private fun rememberHandled(timestamp: Long?, fingerprint: String) {
        lastFingerprint = fingerprint
        if (timestamp != null) {
            lastClipTimestamp = maxOf(lastClipTimestamp, timestamp)
        }
        ClipboardCaptureState.markHandled(timestamp, fingerprint)
    }

    /** True when this is a second listener callback for an already handled write. */
    private fun isDuplicateCallback(timestamp: Long?, fingerprint: String): Boolean =
        timestamp != null &&
            timestamp == lastClipTimestamp &&
            fingerprint == lastFingerprint

    private fun readSystemClipboard(source: String): ClipboardPayload? {
        return try {
            val manager = clipboardManager ?: return null
            val clip = manager.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            val description = clip.description
            val items = buildList {
                for (index in 0 until clip.itemCount) {
                    val item = clip.getItemAt(index) ?: continue
                    val rawText = item.text?.toString()
                        ?: if (item.uri == null) item.coerceToText(this@ClipboardService)?.toString() else null
                    add(
                        ClipboardPayloadItem(
                            text = rawText,
                            html = item.htmlText,
                            uri = item.uri,
                            mimeType = description?.getMimeType(index),
                        ),
                    )
                }
            }
            if (items.all { item ->
                    item.text.isNullOrBlank() &&
                        item.html.isNullOrBlank() &&
                        item.uri == null
                }
            ) {
                return null
            }
            ClipboardPayload(
                items = items,
                label = description?.label?.toString(),
                source = source,
                isSensitiveExtra = description?.extras
                    ?.getBoolean("android.content.extra.IS_SENSITIVE", false) ?: false,
                clipTimestamp = description?.timestamp?.takeIf { it > 0L },
            )
        } catch (e: Exception) {
            Log.w(TAG, "Standard clipboard read denied: ${e.message}")
            null
        }
    }

    private fun fingerprint(payload: ClipboardPayload): String =
        ClipboardHashing.payloadFingerprint(payload)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // DEV-SPOOF: a sandboxed start must never capture (covers requestCapture
        // and tile/widget entry points that bypass the ViewModel gate).
        if (gate.sandboxed(DevToolId.CLIPBOARD)) {
            stopping = true
            isRunning = false
            captureReady = false
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // `onCreate` returns early when it could not enter the foreground, and
        // `onStartCommand` is still delivered afterwards. Processing an action
        // against a half-initialized service would capture with a null
        // ClipboardManager and republish a dead capture-ownership claim.
        if (stopping || !foregroundStarted) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CHECK_CLIPBOARD) manualCaptureRequested = true
        startSettingsCollector()
        when (intent?.action) {
            ACTION_PAUSE -> {
                serviceScope.launch {
                    settingsRepository.setClipboardMonitoringEnabled(false)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                serviceScope.launch {
                    settingsRepository.setClipboardMonitoringEnabled(true)
                    refreshGate()
                }
                return START_STICKY
            }
            ACTION_CHECK_CLIPBOARD -> {
                val externalText = intent.getStringExtra(EXTRA_CLIPBOARD_TEXT)
                serviceScope.launch {
                    try {
                        if (externalText != null) {
                            // Build a real payload so external text uses the
                            // exact same fingerprint path as listener/poll
                            // captures. Otherwise the next poll re-inserts it.
                            // Hold the same mutex as listener/poll captures so
                            // an external insert cannot race a clipboard read.
                            captureMutex.withLock {
                                val payload = ClipboardPayload(
                                    items = listOf(ClipboardPayloadItem(text = externalText)),
                                    source = intent.getStringExtra(EXTRA_SOURCE)
                                        ?: ClipboardSource.EXTERNAL,
                                )
                                val fingerprint = fingerprint(payload)
                                // External text (share target, ACTION_PROCESS_TEXT,
                                // QS shortcut) is an explicit user action: always
                                // process it so re-sharing the same text bumps the
                                // existing clip instead of being silently ignored.
                                val result = captureProcessor.process(payload, currentExcludeSensitive())
                                handleOutcome(result.outcome, fingerprint)
                            }
                        } else {
                            val dedupe = intent.getBooleanExtra(EXTRA_DEDUPE, false)
                            captureCurrentClipboard(
                                source = intent.getStringExtra(EXTRA_SOURCE) ?: ClipboardSource.MANUAL,
                                waitForLock = true,
                                dedupe = dedupe,
                            )
                        }
                    } finally {
                        manualCaptureRequested = false
                        refreshGate()
                    }
                }
                return START_STICKY
            }
        }
        serviceScope.launch { refreshGate() }
        return START_STICKY
    }

    private suspend fun refreshGate() {
        try {
            val monitoring = settingsRepository.clipboardMonitoringEnabled.first()
            val seen = settingsRepository.clipboardOnboardingSeen.first()
            excludeSensitive = settingsRepository.clipboardExcludeSensitive.first()
            captureScreenshots = settingsRepository.clipboardCaptureScreenshots.first()
            monitoringEnabled = monitoring
            onboardingSeen = seen
            gateStatus = ClipboardGate.evaluate(this, monitoring, seen)
            publishCaptureState(monitoring && backgroundCapable())
            updateNotification()
            if (!manualCaptureRequested && (!monitoring || !backgroundCapable())) stopSelf()
        } catch (e: Exception) {
            // A transient DataStore failure must not crash this coroutine (or
            // leave the screen believing capture is ready after a stop).
            Log.w(TAG, "Could not refresh clipboard gate: ${e.message}")
        }
    }

    /**
     * Publishes capture ownership only while this instance is actually alive.
     *
     * A settings emission or the `finally` of a manual capture can resume
     * after [onDestroy] (or after the foreground start already failed). Blindly
     * writing `isRunning = true` there leaves the screen believing a dead
     * service owns capture, so it stops running its own listener and every copy
     * is silently dropped until the process restarts.
     */
    private fun publishCaptureState(ready: Boolean) {
        if (stopping || !foregroundStarted) return
        isRunning = true
        captureReady = ready
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopping = true
        isRunning = false
        captureReady = false
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        screenshotObserver?.let { observer ->
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
            }
        }
        screenshotObserver = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        // `specialUse` only exists on Android 14+. On Android 12–13 the
        // two-argument call is the safe path and the manifest type is ignored.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.ID_CLIPBOARD,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NotificationHelper.ID_CLIPBOARD, notification)
        }
    }

    private fun updateNotification() {
        if (!foregroundStarted) return
        try {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NotificationHelper.ID_CLIPBOARD, createNotification())
        } catch (_: Exception) {
        }
    }

    private fun createNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("navigate_to", "clipboard")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            7001,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggleIntent = Intent(this, ClipboardService::class.java).apply {
            action = if (monitoringEnabled) ACTION_PAUSE else ACTION_RESUME
        }
        val togglePi = PendingIntent.getService(
            this,
            7002,
            toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val title = when {
            !monitoringEnabled -> getString(R.string.st_ClipboardService_paused_title)
            gateStatus == ClipboardGate.Status.ACTIVE_SHIZUKU ->
                getString(R.string.st_ClipboardService_watching_title)
            else -> getString(R.string.st_ClipboardService_setup_title)
        }
        val text = when {
            !monitoringEnabled -> getString(R.string.st_ClipboardService_paused_body)
            gateStatus == ClipboardGate.Status.ACTIVE_SHIZUKU ->
                getString(R.string.st_ClipboardService_watching_shizuku)
            else -> getString(R.string.st_ClipboardService_setup_body)
        }
        val toggleLabel = if (monitoringEnabled) {
            getString(R.string.st_ClipboardService_action_pause)
        } else {
            getString(R.string.st_ClipboardService_action_resume)
        }

        return NotificationHelper.baseBuilder(
            this,
            NotificationHelper.CHANNEL_CLIPBOARD,
            showLargeIcon = false,
        )
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_stat_toolz)
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_clipboard, getString(R.string.st_ClipboardService_action_open), openPi)
            .addAction(R.drawable.ic_clipboard, toggleLabel, togglePi)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        /**
         * True between [onCreate] and [onDestroy]. The clipboard screen uses
         * this to decide whether it must run its own foreground listener: a
         * background-capable device whose service failed to start (or was
         * stopped) would otherwise drop every copy made inside Toolz.
         */
        @Volatile
        var isRunning: Boolean = false
            private set

        /**
         * True only while the service both is running and has a privileged
         * clipboard read path. The screen must run its own listener while this
         * is false, even though [isRunning] is true: a service that is stuck
         * in `SETUP_REQUIRED` (or is stopping) cannot read the clipboard, so
         * relying on [isRunning] alone would silently drop copies.
         */
        @Volatile
        var captureReady: Boolean = false
            private set

        const val ACTION_CHECK_CLIPBOARD = "com.frerox.toolz.action.CHECK_CLIPBOARD"
        const val ACTION_PAUSE = "com.frerox.toolz.action.CLIPBOARD_PAUSE"
        const val ACTION_RESUME = "com.frerox.toolz.action.CLIPBOARD_RESUME"
        const val EXTRA_CLIPBOARD_TEXT = "extra_clipboard_text"
        const val EXTRA_SOURCE = "extra_source"
        const val EXTRA_DEDUPE = "extra_dedupe"

        private const val SHIZUKU_POLL_INTERVAL_MS = 4_000L
        /** Polling interval for screenshot scans; the observer covers the live case. */
        private const val SCREENSHOT_POLL_INTERVAL_MS = 60_000L
        /** Give MediaStore a moment to finish writing a screenshot row/bytes. */
        private const val SCREENSHOT_SETTLE_DELAY_MS = 900L

        fun startIfNeeded(context: Context) {
            try {
                context.startForegroundService(
                    Intent(context, ClipboardService::class.java),
                )
            } catch (e: Exception) {
                Log.w(TAG, "startIfNeeded failed: ${e.message}")
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ClipboardService::class.java))
            } catch (_: Exception) {
            }
        }

        fun requestCapture(
            context: Context,
            source: String = ClipboardSource.TILE,
            dedupe: Boolean = false,
        ) {
            try {
                val intent = Intent(context, ClipboardService::class.java).apply {
                    action = ACTION_CHECK_CLIPBOARD
                    putExtra(EXTRA_SOURCE, source)
                    putExtra(EXTRA_DEDUPE, dedupe)
                }
                context.startForegroundService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "requestCapture failed: ${e.message}")
            }
        }
    }
}
