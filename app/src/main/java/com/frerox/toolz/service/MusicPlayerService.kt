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

import android.util.Log

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.music.MusicDao
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.PlaybackConstants
import com.frerox.toolz.data.music.PreviousTrackAction
import com.frerox.toolz.data.music.toMediaItem
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.widget.WidgetUpdateManager
import com.frerox.toolz.widget.glance.MusicActionCallback.Companion.EXTRA_QUEUE_INDEX
import com.frerox.toolz.widget.glance.QueueTrackInfo
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import kotlin.math.sqrt

/** Process-wide duck flag so UI fades don't stomp the service's duck volume. */
internal object MusicFocusState {
    @Volatile var isDucking: Boolean = false
    /** True while a focus fight backoff is active (repeated LOSS bursts). */
    @Volatile var fightActive: Boolean = false
    /** Human-readable last stall cause, e.g. FOCUS_FIGHT / FOCUS_BLOCKED / ERROR_... */
    @Volatile var stallReason: String? = null
}

@AndroidEntryPoint
class MusicPlayerService : MediaSessionService(), SensorEventListener {

    companion object {
        // Service-facing action names. The widget receiver maps its own
        // broadcast actions (MUSIC_ACTION_*) onto these — kept as constants
        // here rather than duplicated string literals in both files, so
        // renaming or adding one can't silently drift out of sync.
        const val ACTION_TOGGLE_PLAY = "com.frerox.toolz.action.TOGGLE_PLAY"
        const val ACTION_SKIP_NEXT = "com.frerox.toolz.action.SKIP_NEXT"
        const val ACTION_SKIP_PREV = "com.frerox.toolz.action.SKIP_PREV"
        const val ACTION_TOGGLE_FAVORITE = "com.frerox.toolz.action.TOGGLE_FAVORITE"
        const val ACTION_SEEK_TO_QUEUE_INDEX = "com.frerox.toolz.action.SEEK_TO_QUEUE_INDEX"
        const val ACTION_TOGGLE_SHUFFLE = "com.frerox.toolz.action.TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.frerox.toolz.action.CYCLE_REPEAT"
        const val ACTION_SEEK_TO_POSITION = "com.frerox.toolz.action.SEEK_TO_POSITION"
        // Explicit user recovery: steal focus back and play even after a
        // permanent LOSS latched the player paused. Used by the UI refresh /
        // retry button so "refresh" actually heals a focus stall (a MediaStore
        // rescan alone never could).
        const val ACTION_FORCE_RESUME = "com.frerox.toolz.action.FORCE_RESUME"
        // Tear down stale focus state (abandon + fresh request + volume reset)
        // without starting playback. Sent after library rescans.
        const val ACTION_RESET_AUDIO_FOCUS = "com.frerox.toolz.action.RESET_AUDIO_FOCUS"
        // Manual-resume steal window: a LOSS arriving right after the user
        // pressed play is usually stale redelivery (HyperOS) or a race with
        // our own re-request — retry instead of latching paused forever
        // ("resume instantly pauses" loop). Bursts of stale LOSS events are
        // real (3 in 30ms observed), so allow several steals per window; past
        // that it's a genuine fight and we back off instead of machine-gunning
        // GAIN requests at millisecond scale.
        private const val MANUAL_RESUME_GRACE_MS = 2_000L
        private const val MAX_STEALS_PER_WINDOW = 3
        private const val STEAL_WINDOW_MS = 3_000L
        // After MAX steals in one window, stop auto-stealing for this long and
        // surface FOCUS_FIGHT. Manual taps still retry (fresh window each tap).
        private const val FOCUS_FIGHT_BACKOFF_MS = 10_000L
        // Headset/BT broadcasts often arrive in bursts (NOISY + ACL + PLUG for
        // one unplug). Debounce so one physical event pauses once.
        private const val NOISY_DEBOUNCE_MS = 1_500L
        const val DUCK_VOLUME = 0.2f

        /**
         * Process-wide single-flight audio-focus ownership.
         *
         * Proved necessary by a 24h stall dump: two live service objects each
         * built their own AudioFocusRequest and stole focus back and forth at
         * ~10ms intervals (alternating req ids, alternating steal counters,
         * denials=0 throughout). One shared holder makes a rival request
         * structurally impossible: concurrent owners reuse-or-return instead
         * of building competing requests.
         */
        private object FocusGate {
            @Volatile var request: AudioFocusRequest? = null
            @Volatile var hasFocus: Boolean = false
            @Volatile var lastRequestMs: Long = 0L
            @Volatile var ownerGeneration: Int = -1
            @Volatile var duckPrefOfRequest: Boolean = false
        }
        /** Bumped in onCreate; callbacks from older generations self-skip. */
        @Volatile private var activeGeneration: Int = 0

        // How many upcoming tracks the widget's "Up Next" queue shows.
        // Bounded deliberately: Glance's RemoteViews-backed LazyColumn has
        // real per-row overhead, and nobody scans an 40-deep widget queue
        // anyway — the next handful is what's actually useful at a glance.
        private const val MAX_QUEUE_ROWS = 8

        // Live progress: throttled correction every 10s while playing. The
        // widget interpolates position between pushes from the captured
        // timestamp, so 10s keeps the bar and time labels roughly live at
        // one-fifth the re-render, DataStore and PNG-write cost of 2s.
        private const val PROGRESS_CORRECTION_INTERVAL_MS = 10_000L

        // Pocket-resume persistence: while playing we checkpoint the exact
        // position every 5s (was 30s — up to 30s of drift if the process died).
        // Pauses/seeks/task-removed/destroy also checkpoint immediately, so the
        // last song resumes at the exact second even with the phone in a pocket.
        private const val POSITION_PERSIST_INTERVAL_MS = 5_000L

        // FGS safeguard: every startForegroundService() call MUST be followed by
        // startForeground() within the system timeout, or the system raises
        // "Context.startForegroundService() did not then call
        // Service.startForeground()" ANR. Media3's MediaSessionService only
        // shows a notification once a queue exists, so non-playback commands
        // (favorite/shuffle/repeat/warm-up) sent while the queue is still empty
        // have nothing to promote. We post a lightweight placeholder ONLY in
        // that case, and it shares Media3's notification id/channel so the real
        // media notification replaces it in place (no second notification, no
        // flicker, no cancel race). When a queue exists Media3 always owns the
        // single notification on this id.
        private const val FGS_NOTIFICATION_ID = 1101
        private const val FGS_CHANNEL_ID = "music_playback"
        private const val FGS_CHANNEL_NAME = "Music playback"

        // Listening-time accounting: flush the time actually spent playing to
        // the library every 15s so "Most played" reflects real listening, not
        // just start counts. A 60s ceiling per tick keeps a suspended/slept
        // process from crediting minutes it never played.
        private const val LISTEN_TIME_TICK_MS = 15_000L
        private const val LISTEN_TIME_MAX_TICK_GAP_MS = 60_000L

        // E2: minimum heard playing-time before a transition counts a play.
        // Absorbs seek-scrubs and repeat-one restarts (<5s loops never count).
        private const val PLAY_COUNT_MIN_HEARD_MS = 5_000L
    }

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var widgetCorrectionJob: Job? = null
    private var statePersistenceJob: Job? = null
    private var placeholderDemoteJob: Job? = null
    private var isPlaceholderActive = false

    // Listening-time bookkeeping. The service owns this (not the ViewModel) so
    // playback keeps counting while the UI is closed or backgrounded.
    private var listenSessionJob: Job? = null
    private var listenTrackUri: String? = null
    private var listenTrackSourceUrl: String? = null
    private var listenTickElapsedMs: Long = 0L

    // E2 play counting (service-owned; the VM no longer increments on
    // transition): a play counts only when the track was actually heard for
    // >= PLAY_COUNT_MIN_HEARD_MS of playing time before transitioning away.
    private var playTrackUri: String? = null
    private var playTrackSourceUrl: String? = null
    private var playStartElapsedMs: Long = 0L
    private var playPausedAtElapsedMs: Long = 0L
    private var sleepDeadlineJob: Job? = null

    private var sensorManager: SensorManager? = null
    private var audioManager: AudioManager? = null
    private var acceleration = 0f
    private var currentAcceleration = 0f
    private var lastAcceleration = 0f
    private var shakeThreshold = 15f // Increased default
    private var lastShakeTime: Long = 0
    private var isShakeRegistered = false

    private var audioFocusEnabled = true
    private var audioFocusDucking = false
    private var isDucking = false
    private var shouldResumeOnFocusGain = false
    // Instance identity + generation for the multi-owner defence (see FocusGate).
    // Logged on every focus/route line so the next dump proves 1 vs N instances.
    private val svcId: Int = System.identityHashCode(this)
    private var myGeneration: Int = -1
    private fun isActiveGeneration(): Boolean = myGeneration != -1 && myGeneration == activeGeneration
    // Consecutive playback-error guard: prevents an error-skip storm from
    // walking the whole queue in milliseconds when every item shares the same
    // root cause (permission revoked, MediaStore re-index, dead cache).
    // Timestamps (elapsedRealtime) of recent onPlayerError calls.
    private val recentPlaybackErrors = ArrayDeque<Long>()
    private var lastAudioLossMs = 0L
    private var lastManualResumeMs = 0L
    private var lastNoisyPauseMs = 0L
    private var consecutiveFocusDenials = 0
    // Timestamps (elapsedRealtime) of steal-back attempts in the current burst
    // window. Pruned on every LOSS; full window => genuine fight => back off.
    private val stealAttempts = ArrayDeque<Long>()
    private var fightBackoffUntilMs = 0L

    private fun markManualResume() {
        lastManualResumeMs = SystemClock.elapsedRealtime()
    }

    private fun setDucking(ducked: Boolean, volume: Float) {
        isDucking = ducked
        MusicFocusState.isDucking = ducked
        runCatching { player.volume = volume }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (!audioFocusEnabled) return@OnAudioFocusChangeListener
        val now = SystemClock.elapsedRealtime()
        val playing = runCatching { player.isPlaying }.getOrDefault(false)
        val playWhenReady = runCatching { player.playWhenReady }.getOrDefault(false)
        val playbackState = runCatching { player.playbackState }.getOrDefault(-1)
        if (!isActiveGeneration()) {
            MusicEventLog.add("focus", "change=$focusChange svc=$svcId STALE gen=$myGeneration active=$activeGeneration — ignored")
            Log.i("MusicPlayerService", "onAudioFocusChange=$focusChange svc=$svcId STALE — ignored")
            return@OnAudioFocusChangeListener
        }
        MusicEventLog.add("focus", "change=$focusChange svc=$svcId playing=$playing pwr=$playWhenReady state=$playbackState hasFocus=${FocusGate.hasFocus} resume=$shouldResumeOnFocusGain duck=$isDucking denials=$consecutiveFocusDenials")
        Log.i("MusicPlayerService", "onAudioFocusChange=$focusChange svc=$svcId isPlaying=$playing playWhenReady=$playWhenReady state=$playbackState hasFocus=${FocusGate.hasFocus} shouldResume=$shouldResumeOnFocusGain ducking=$isDucking prefDuck=$audioFocusDucking denials=$consecutiveFocusDenials fight=${MusicFocusState.fightActive}")
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                synchronized(FocusGate) { FocusGate.hasFocus = true }
                consecutiveFocusDenials = 0
                if (MusicFocusState.fightActive) {
                    MusicFocusState.fightActive = false
                    MusicFocusState.stallReason = null
                    MusicEventLog.add("focus", "GAIN cleared fight backoff")
                    Log.i("MusicPlayerService", "GAIN cleared fight backoff")
                }
                if (isDucking) setDucking(false, 1.0f)
                if (shouldResumeOnFocusGain) {
                    shouldResumeOnFocusGain = false
                    if (runCatching { !player.isPlaying }.getOrDefault(false)) {
                        MusicEventLog.add("play", "auto-resume on GAIN")
                        runCatching { player.play() }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                synchronized(FocusGate) { FocusGate.hasFocus = false }
                lastAudioLossMs = now
                // Burst-tolerant steal-back: a permanent LOSS inside the manual
                // resume window is usually stale HyperOS redelivery (bursts of
                // 3 in 30ms observed) — steal back up to MAX per window. Past
                // that it's a genuine fight: back off, pause, surface
                // FOCUS_FIGHT. Transient losses (calls) are never stolen.
                if (now - lastManualResumeMs < MANUAL_RESUME_GRACE_MS) {
                    while (stealAttempts.isNotEmpty() && now - stealAttempts.first() > STEAL_WINDOW_MS) {
                        stealAttempts.removeFirst()
                    }
                    if (now < fightBackoffUntilMs) {
                        MusicEventLog.add("focus", "LOSS in fight backoff, pausing without steal")
                        Log.w("MusicPlayerService", "LOSS in fight backoff, pausing without steal")
                    } else if (stealAttempts.size < MAX_STEALS_PER_WINDOW) {
                        stealAttempts.addLast(now)
                        FocusGate.lastRequestMs = 0L
                        MusicEventLog.add("focus", "LOSS in grace, steal #${stealAttempts.size}/$MAX_STEALS_PER_WINDOW")
                        Log.i("MusicPlayerService", "LOSS in manual-resume grace, attempting steal-back #${stealAttempts.size}")
                        if (requestAudioFocus("steal")) {
                            MusicEventLog.add("focus", "steal-back granted, keeping playback")
                            Log.i("MusicPlayerService", "steal-back granted, keeping playback")
                            updateWidget()
                            return@OnAudioFocusChangeListener
                        }
                        MusicEventLog.add("focus", "steal-back denied, pausing")
                        Log.w("MusicPlayerService", "steal-back denied, pausing")
                    } else {
                        fightBackoffUntilMs = now + FOCUS_FIGHT_BACKOFF_MS
                        MusicFocusState.fightActive = true
                        MusicFocusState.stallReason = "FOCUS_FIGHT"
                        MusicEventLog.add("focus", "LOSS burst exceeded $MAX_STEALS_PER_WINDOW steals — FOCUS_FIGHT, backing off ${FOCUS_FIGHT_BACKOFF_MS}ms")
                        Log.w("MusicPlayerService", "LOSS burst: focus fight declared, backing off")
                    }
                }
                shouldResumeOnFocusGain = false
                if (isDucking) setDucking(false, 1.0f)
                if (runCatching { player.isPlaying }.getOrDefault(false)) runCatching { player.pause() }
                MusicEventLog.add("pause", "on LOSS latched paused")
                abandonAudioFocus("loss")
                MusicEventLog.dumpStall("permanent LOSS latched paused")
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                lastAudioLossMs = now
                shouldResumeOnFocusGain = runCatching { player.isPlaying }.getOrDefault(false)
                MusicEventLog.add("focus", "TRANSIENT resume=$shouldResumeOnFocusGain (never stolen)")
                if (runCatching { player.isPlaying }.getOrDefault(false)) runCatching { player.pause() }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (audioFocusDucking) {
                    if (!isDucking && runCatching { player.isPlaying }.getOrDefault(false)) {
                        setDucking(true, DUCK_VOLUME)
                        MusicEventLog.add("focus", "CAN_DUCK ducking to $DUCK_VOLUME")
                        Log.i("MusicPlayerService", "ducking to $DUCK_VOLUME")
                        // UI fades (100ms anti-pop in PlaybackTransport) run on
                        // the same singleton player and restore 1.0f — re-apply
                        // duck slightly after so ducking stays audible.
                        serviceScope.launch {
                            kotlinx.coroutines.delay(350L)
                            if (isDucking && audioFocusDucking &&
                                runCatching { player.isPlaying }.getOrDefault(false)
                            ) {
                                runCatching { player.volume = DUCK_VOLUME }
                            }
                        }
                    }
                } else {
                    shouldResumeOnFocusGain = runCatching { player.isPlaying }.getOrDefault(false)
                    MusicEventLog.add("focus", "CAN_DUCK ducking off -> pause resume=$shouldResumeOnFocusGain")
                    if (runCatching { player.isPlaying }.getOrDefault(false)) runCatching { player.pause() }
                }
            }
        }
    }

    private fun requestAudioFocus(caller: String = "unknown"): Boolean {
        if (!audioFocusEnabled) return false
        val am = audioManager ?: return false
        if (!isActiveGeneration()) {
            MusicEventLog.add("focus", "request[$caller] svc=$svcId STALE gen=$myGeneration active=$activeGeneration — skipped")
            return FocusGate.hasFocus
        }
        // Don't flap focus: if the process-wide holder already has it, keep it.
        // Abandoning + re-requesting on every onIsPlayingChanged(true) could
        // dispatch LOSS to our own listener and instantly pause the fresh play().
        synchronized(FocusGate) {
            if (FocusGate.request != null && FocusGate.hasFocus) return true
        }
        // Throttle rapid re-requests (resume spam) to one per 500ms.
        val now = SystemClock.elapsedRealtime()
        synchronized(FocusGate) {
            if (now - FocusGate.lastRequestMs < 500 && FocusGate.request != null) return FocusGate.hasFocus
            FocusGate.lastRequestMs = now
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val frameworkAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            // Single-flight: reuse the process-wide request when it is ours and
            // matches the ducking pref; otherwise abandon the stale holder and
            // take over (logs the takeover so rival builders are visible).
            val req = synchronized(FocusGate) {
                val cur = FocusGate.request
                if (cur != null && FocusGate.ownerGeneration == myGeneration &&
                    FocusGate.duckPrefOfRequest == audioFocusDucking
                ) {
                    cur
                } else {
                    if (cur != null) {
                        MusicEventLog.add("focus", "takeover svc=$svcId gen=$myGeneration (prev owner=${FocusGate.ownerGeneration})")
                        Log.i("MusicPlayerService", "audio focus takeover svc=$svcId gen=$myGeneration prevOwner=${FocusGate.ownerGeneration}")
                        runCatching { am.abandonAudioFocusRequest(cur) }
                    }
                    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(frameworkAttrs)
                        .setWillPauseWhenDucked(!audioFocusDucking)
                        // Explicit Main handler: callbacks on a known thread, no binder-thread race
                        // with player.play()/pause() and no AppOps attribution surprises.
                        .setOnAudioFocusChangeListener(audioFocusListener, Handler(Looper.getMainLooper()))
                        .build().also {
                            FocusGate.request = it
                            FocusGate.ownerGeneration = myGeneration
                            FocusGate.duckPrefOfRequest = audioFocusDucking
                        }
                }
            }
            val res = try {
                am.requestAudioFocus(req)
            } catch (e: Exception) {
                Log.w("MusicPlayerService", "requestAudioFocus threw", e)
                AudioManager.AUDIOFOCUS_REQUEST_FAILED
            }
            val granted = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            synchronized(FocusGate) { FocusGate.hasFocus = granted }
            val reqId = System.identityHashCode(req)
            MusicEventLog.add("focus", "request[$caller] svc=$svcId req=$reqId res=$res granted=$granted duckPref=$audioFocusDucking")
            if (granted) {
                consecutiveFocusDenials = 0
                if (MusicFocusState.stallReason == "FOCUS_BLOCKED") MusicFocusState.stallReason = null
            } else {
                consecutiveFocusDenials++
                MusicFocusState.stallReason = "FOCUS_BLOCKED"
                Log.w("MusicPlayerService", "audio focus not granted res=$res denials=$consecutiveFocusDenials, continuing playback (pause only on LOSS callback)")
            }
            granted
        } else {
            @Suppress("DEPRECATION")
            val res = try {
                am.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            } catch (e: Exception) {
                Log.w("MusicPlayerService", "legacy requestAudioFocus threw", e)
                AudioManager.AUDIOFOCUS_REQUEST_FAILED
            }
            val granted = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            synchronized(FocusGate) { FocusGate.hasFocus = granted }
            if (!granted) {
                consecutiveFocusDenials++
                Log.w("MusicPlayerService", "legacy audio focus not granted res=$res denials=$consecutiveFocusDenials")
            } else {
                consecutiveFocusDenials = 0
            }
            granted
        }
    }

    /**
     * Explicit user recovery after a latched LOSS stall: drop any stale
     * request, steal focus back, and play. Unlike the passive path (play then
     * best-effort request), this requests FIRST so a grant is in hand before
     * playback starts — and still plays on denial so a broken OEM focus
     * implementation can't brick music forever (a real LOSS will pause again
     * with a clear log if focus is truly unavailable, e.g. a call).
     */
    private fun forceResume() {
        markManualResume()
        FocusGate.lastRequestMs = 0L
        // Fresh burst window: an explicit force-resume must NOT self-block its
        // own steal-back (old code stamped lastStealRetryMs=now, so the very
        // LOSS following a force-resume skipped the steal and latched paused).
        stealAttempts.clear()
        fightBackoffUntilMs = 0L
        MusicFocusState.fightActive = false
        runCatching { abandonAudioFocus("forceResume") }
        val granted = requestAudioFocus("forceResume")
        MusicEventLog.add("play", "forceResume granted=$granted denials=$consecutiveFocusDenials items=${runCatching { player.mediaItemCount }.getOrDefault(-1)}")
        Log.i("MusicPlayerService", "forceResume granted=$granted denials=$consecutiveFocusDenials items=${runCatching { player.mediaItemCount }.getOrDefault(-1)}")
        runCatching {
            if (player.mediaItemCount == 0) {
                restorePlaybackState(autoPlay = true)
            } else {
                player.prepare()
                player.play()
            }
        }
        updateWidget()
    }

    /** Heal stale focus state without starting playback (used after rescans). */
    private fun resetAudioFocus() {
        runCatching { abandonAudioFocus("reset") }
        shouldResumeOnFocusGain = false
        consecutiveFocusDenials = 0
        FocusGate.lastRequestMs = 0L
        stealAttempts.clear()
        fightBackoffUntilMs = 0L
        MusicFocusState.fightActive = false
        if (MusicFocusState.stallReason == "FOCUS_FIGHT" || MusicFocusState.stallReason == "FOCUS_BLOCKED") {
            MusicFocusState.stallReason = null
        }
        setDucking(false, 1.0f)
        if (audioFocusEnabled && runCatching { player.isPlaying }.getOrDefault(false)) {
            val granted = requestAudioFocus("reset")
            Log.i("MusicPlayerService", "resetAudioFocus granted=$granted")
        } else {
            Log.i("MusicPlayerService", "resetAudioFocus cleared (idle)")
        }
        MusicEventLog.add("focus", "resetAudioFocus cleared")
        updateWidget()
    }

    private fun abandonAudioFocus(caller: String = "unknown") {
        val am = audioManager ?: return
        if (!isActiveGeneration()) {
            MusicEventLog.add("focus", "abandon[$caller] svc=$svcId STALE gen=$myGeneration — skipped, gate untouched")
            return
        }
        synchronized(FocusGate) { FocusGate.hasFocus = false }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val cur = synchronized(FocusGate) { FocusGate.request }
            if (cur != null) {
                // Only abandon what this generation owns; a rival holder's
                // request is left alone (its owner manages it).
                val owned = synchronized(FocusGate) { FocusGate.ownerGeneration == myGeneration }
                if (owned) {
                    MusicEventLog.add("focus", "abandon[$caller] svc=$svcId req=${System.identityHashCode(cur)}")
                    runCatching { am.abandonAudioFocusRequest(cur) }
                    synchronized(FocusGate) { FocusGate.request = null }
                } else {
                    MusicEventLog.add("focus", "abandon[$caller] svc=$svcId not owner (owner=${FocusGate.ownerGeneration}) — skipped")
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(audioFocusListener) }
        }
        if (isDucking) setDucking(false, 1.0f)
    }

    private var cachedProcessedBitmap: Bitmap? = null
    private var lastTrackUri: String? = null
    private var lastShape: String? = null
    private var lastAccentColor: String? = null

    // Multi-tap detection for earphone center button (Spotify/YT Music style timing)
    private val mediaButtonMultiTapHandler by lazy {
        MediaButtonMultiTapHandler(
            coroutineScope = serviceScope,
            multiTapTimeoutMs = 380L,
            doubleTapSettleMs = 350L,
            tripleTapCooldownMs = 350L,
            onSingleTap = { handleMediaButtonPlayPause() },
            onDoubleTap = { handleMediaButtonNext() },
            onTripleTap = { handleMediaButtonPrevious() }
        )
    }

    @Inject
    lateinit var player: ExoPlayer

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var catalogRepository: com.frerox.toolz.data.catalog.CatalogRepository

    @Inject
    lateinit var widgetUpdateManager: WidgetUpdateManager

    @Inject
    lateinit var musicRepository: MusicRepository

    @Inject
    lateinit var musicDao: MusicDao

    @Inject
    lateinit var vibrationManager: com.frerox.toolz.util.VibrationManager

    @Inject
    lateinit var moshi: Moshi

    private val headsetReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (!isActiveGeneration()) {
                MusicEventLog.add("route", "broadcast $action svc=$svcId STALE — ignored")
                return
            }
            MusicEventLog.add("route", "broadcast $action svc=$svcId")
            runCatching {
                when (action) {
                    Intent.ACTION_HEADSET_PLUG -> {
                        val state = intent.getIntExtra("state", -1)
                        if (state == 1) { // Plugged
                            if (player.mediaItemCount == 0) restorePlaybackState(autoPlay = false)
                        } else if (state == 0) { // Unplugged — checkpoint exact second, then pause
                            if (!debounceNoisy()) return@runCatching
                            MusicEventLog.add("route", "headset unplug -> pause")
                            savePlaybackState()
                            if (player.isPlaying) player.pause()
                        }
                    }
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        if (player.mediaItemCount == 0) restorePlaybackState(autoPlay = false)
                    }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        // Deliberately no pause: ACL fires for ANY BT profile
                        // disconnect (watch, etc.), not just audio output. Real
                        // audio-route loss always arrives as
                        // ACTION_AUDIO_BECOMING_NOISY (plus ExoPlayer's own
                        // handleAudioBecomingNoisy) — pausing here is what made
                        // music randomly stop when a watch disconnected.
                        MusicEventLog.add("route", "BT ACL disconnected (no pause)")
                        Log.i("MusicPlayerService", "BT ACL disconnected (no pause; noisy handles audio loss)")
                    }
                    AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                        // Wired/BT output lost (earphones unplugged, BT dropped):
                        // persist the exact position first so pocket-resume is exact.
                        if (!debounceNoisy()) return@runCatching
                        MusicEventLog.add("route", "BECOMING_NOISY -> pause")
                        if (player.isPlaying) {
                            savePlaybackState()
                            player.pause()
                        }
                    }
                    else -> Unit
                }
            }.onFailure {
                MusicEventLog.add("route", "receiver failed: ${it.message}")
                Log.w("MusicPlayerService", "headsetReceiver failed", it)
            }
        }

        private fun debounceNoisy(): Boolean {
            val now = SystemClock.elapsedRealtime()
            if (now - lastNoisyPauseMs < NOISY_DEBOUNCE_MS) return false
            lastNoisyPauseMs = now
            return true
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            onPlayTransition(mediaItem)
            updateWidget(forceBitmapRefresh = true)
            savePlaybackState()
            onListenTrackChanged()

            // Check if we need to resolve the stream URL for catalog tracks
            mediaItem?.let { item ->
                val isCatalog = item.mediaMetadata.extras?.getBoolean("is_catalog") ?: false
                if (isCatalog && (item.localConfiguration?.uri == null || item.localConfiguration?.uri.toString() == item.mediaId)) {
                    resolveCatalogTrack(item)
                }
            }
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateWidget()
            if (isPlaying) {
                onPlayResumed()
                // Any play start (UI tap, widget, headset, auto-resume) opens
                // the steal-back window so a stale LOSS redelivery can't latch
                // the player paused forever. Transient losses still pause.
                markManualResume()
                startListenSessionLoop()
                // Media3 now owns the foreground with the real media notification.
                // Drop our transient placeholder so "Preparing music…" never sticks
                // and never competes with (or suppresses) the real notification.
                cancelPlaceholderKeepForeground()
                startWidgetCorrectionLoop()
                startStatePersistenceLoop()
                observeShakeSetting()
                if (audioFocusEnabled) {
                    // Best-effort only: NEVER pause here on denial. Pausing
                    // synchronously inside onIsPlayingChanged creates the
                    // "press resume -> instantly pauses" loop when focus is
                    // transiently unavailable (call, assistant, HyperOS quirk).
                    // Real pauses come from the async LOSS/TRANSIENT callbacks.
                    requestAudioFocus("playing")
                }
            } else {
                onPlayPaused()
                stopWidgetCorrectionLoop()
                stopStatePersistenceLoop()
                stopListenSessionLoop()
                unregisterShakeListener()
                savePlaybackState()
                // Playback stopped/paused: if our placeholder is still up (e.g. a
                // restore that never started), drop it now. Never touch Media3's
                // own paused notification — only clean up OUR id.
                if (isPlaceholderActive) demoteForegroundIfIdle()
                // Only abandon if not expecting auto-resume (transient/duck pause)
                // and not currently ducking (still playing at low volume)
                if (!shouldResumeOnFocusGain && !isDucking) {
                    abandonAudioFocus("paused")
                }
            }
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            updateWidget()
            // Async restore path: player may hit READY+playing slightly after
            // onIsPlayingChanged. Belt-and-suspenders: whenever we are actually
            // playing, the placeholder must be gone so the real media
            // notification is the only thing the user sees.
            if (playbackState == Player.STATE_READY) {
                runCatching { if (player.isPlaying) cancelPlaceholderKeepForeground() }
            }
        }
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            // The queue itself can change shape (tracks added/removed/
            // reordered) without a media item transition — re-push so the
            // widget's Up Next list doesn't go stale.
            updateWidget()
            savePlaybackState()
        }
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            // Seeks (user scrub, skip, BT jump) must checkpoint immediately —
            // otherwise a kill before the next 5s tick resumes from a stale second.
            if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ||
                reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
                reason == Player.DISCONTINUITY_REASON_SKIP
            ) {
                savePlaybackState()
            }
        }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            updateWidget()
            persistPlaybackModesNow()
        }
        override fun onRepeatModeChanged(repeatMode: Int) {
            updateWidget()
            persistPlaybackModesNow()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            super.onPlayerError(error)
            val errUri = runCatching { player.currentMediaItem?.localConfiguration?.uri }.getOrNull()
            MusicEventLog.add("error", "${error.errorCodeName} code=${error.errorCode} uri=$errUri cause=${error.cause?.javaClass?.simpleName}")
            MusicFocusState.stallReason = "ERROR_${error.errorCodeName}"
            Log.e("MusicPlayerService", "Playback error in background: ${error.errorCodeName} code=${error.errorCode} uri=$errUri", error)
            // Error-storm guard: when every item shares the same root cause
            // (permission revoked, MediaStore re-index, all SAF perms lost), blindly
            // seeking to next walks the whole queue in ms and leaves everything
            // looking "blocked" + paused. After 4 errors in 10s, stop and stay
            // paused so the user can grant permission / rescan instead.
            val nowErr = SystemClock.elapsedRealtime()
            recentPlaybackErrors.addLast(nowErr)
            while (recentPlaybackErrors.isNotEmpty() && nowErr - recentPlaybackErrors.first() > 10_000) {
                recentPlaybackErrors.removeFirst()
            }
            if (recentPlaybackErrors.size >= 4) {
                Log.w("MusicPlayerService", "error storm (${recentPlaybackErrors.size}/10s) — pausing instead of skipping; likely global cause (permission/re-index)")
                MusicEventLog.add("error", "storm ${recentPlaybackErrors.size}/10s — latched paused")
                MusicEventLog.dumpStall("playback error storm")
                recentPlaybackErrors.clear()
                runCatching { player.pause() }
                // Kick one debounced rescan so a re-index can heal without jank.
                serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { musicRepository.scanDeviceForMusic() }
                }
                return
            }
            // If storage permission is gone, skipping is pointless — every item
            // will fail with IO_NO_PERMISSION. Pause and let the UI gate prompt.
            if (!musicRepository.hasAudioPermission()) {
                Log.w("MusicPlayerService", "playback error with no audio permission — pausing, awaiting grant")
                MusicEventLog.add("error", "no audio permission — pausing")
                MusicFocusState.stallReason = "NO_PERMISSION"
                runCatching { player.pause() }
                return
            }
            // Catalog streams are set with the watch URL first and resolved to a
            // direct stream async in onMediaItemTransition. If the player errors
            // before that resolve lands, the URL was never playable — retry the
            // resolve in place instead of skipping a healthy queue item (which
            // made catalog taps look dead and left the notification empty).
            runCatching {
                val current = player.currentMediaItem
                if (current != null &&
                    (current.mediaMetadata.extras?.getBoolean("is_catalog") ?: false) &&
                    (current.localConfiguration?.uri == null ||
                        current.localConfiguration?.uri.toString() == current.mediaId)
                ) {
                    resolveCatalogTrack(current, retryPlay = true)
                    return
                }
            }
            // User-first: skip the dead file silently so background playback
            // never stalls on one moved/deleted song. No toast, no scan loop.
            MusicEventLog.add("error", "skip to next after error")
            runCatching {
                if (player.hasNextMediaItem()) {
                    player.seekToNext()
                    player.prepare()
                    if (!player.isPlaying) player.play()
                } else {
                    player.pause()
                }
            }.onFailure {
                Log.w("MusicPlayerService", "error-skip failed", it)
            }
        }
    }

    private fun resolveCatalogTrack(item: MediaItem, retryPlay: Boolean = false) {
        serviceScope.launch {
            try {
                val sourceUrl = item.mediaMetadata.extras?.getString("source_url") ?: return@launch
                val failedUri = item.localConfiguration?.uri?.toString()?.takeIf { it.startsWith("http") }
                val exclude = if (retryPlay && failedUri != null) setOf(failedUri) else emptySet()
                val streamUrl = catalogRepository.resolveAudioStream(sourceUrl, excludeUrls = exclude)

                val updatedItem = item.buildUpon()
                    .setUri(Uri.parse(streamUrl))
                    .build()

                // P0-05 fix: validate index still holds same mediaId (queue may have mutated during resolve)
                for (i in 0 until player.mediaItemCount) {
                    if (player.getMediaItemAt(i).mediaId == item.mediaId) {
                        // Double-check before replacing — bound-check + id check on Main
                        withContext(Dispatchers.Main) {
                            if (i < player.mediaItemCount && player.getMediaItemAt(i).mediaId == item.mediaId) {
                                val wasCurrent = i == player.currentMediaItemIndex
                                player.replaceMediaItem(i, updatedItem)
                                // If this is the current item and we got here via an
                                // error-retry (or it is still the active item), make
                                // sure the new stream actually loads instead of
                                // sitting in error/idle with no notification.
                                if (wasCurrent && (retryPlay || player.playWhenReady || player.isPlaying)) {
                                    runCatching {
                                        player.prepare()
                                        if (!player.isPlaying) player.play()
                                    }
                                }
                            } else {
                                Log.w("MusicPlayerService", "Skipping stale catalog resolve: queue mutated")
                            }
                        }
                        break
                    }
                }
            } catch (e: Exception) {
                Log.e("MusicPlayerService", "Catalog resolve failed", e)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Generation fencing (see FocusGate): if a previous service object was
        // leaked without onDestroy, it becomes stale here and its focus/route
        // callbacks self-skip instead of fighting this instance for focus.
        myGeneration = ++activeGeneration
        MusicEventLog.add("svc", "onCreate svc=$svcId gen=$myGeneration items=${runCatching { player.mediaItemCount }.getOrDefault(-1)}")
        Log.i("MusicPlayerService", "onCreate svc=$svcId gen=$myGeneration")

        // Use applicationContext for system services so AudioManager / sensors /
        // vibrator attribution stays on the base package (avoids empty
        // attributionTag AppOps spam seen on HyperOS: "attributionTag not
        // declared in manifest").
        sensorManager = applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        audioManager = applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        acceleration = 10f
        currentAcceleration = SensorManager.GRAVITY_EARTH
        lastAcceleration = SensorManager.GRAVITY_EARTH

        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra("navigate_to", "music_player")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 2001, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setCallback(CustomMediaSessionCallback())
            .build()

        configureMediaNotification()

        // Register the session ourselves instead of waiting for an external
        // MediaController (UI) or a media-button intent. Widget/headset/cold
        // starts drive the singleton player directly, so without this the
        // notification manager never sees the session and no media
        // notification can be posted until Toolz's UI is opened.
        mediaSession?.let { addSession(it) }

        player.addListener(playerListener)

        observeAudioFocusSettings()

        if (player.isPlaying) {
            startWidgetCorrectionLoop()
            startStatePersistenceLoop()
            startListenSessionLoop()
            observeShakeSetting()
        }
        updateWidget(forceBitmapRefresh = true)

        // P0-07 fix: specify receiver export flag on Tiramisu+ (required for dynamic receivers)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(headsetReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(headsetReceiver, filter)
        }
        
        // Restore last state if empty
        if (player.mediaItemCount == 0) {
            restorePlaybackState(autoPlay = false)
        }
    }

    /**
     * Single source of truth for the media notification: one id, one channel,
     * the app's small icon. Sharing the id with the placeholder in
     * [ensureForegroundForStartCommand] means the real media notification
     * replaces "Preparing music…" in place instead of racing/cancelling it.
     */
    @OptIn(UnstableApi::class)
    private fun configureMediaNotification() {
        runCatching {
            ensureMusicNotificationChannel()
            val provider = DefaultMediaNotificationProvider.Builder(this)
                .setNotificationId(FGS_NOTIFICATION_ID)
                .setChannelId(FGS_CHANNEL_ID)
                .build()
            provider.setSmallIcon(R.drawable.ic_music_note)
            setMediaNotificationProvider(provider)
            setShowNotificationForIdlePlayer(
                MediaSessionService.SHOW_NOTIFICATION_FOR_IDLE_PLAYER_ALWAYS
            )
        }.onFailure {
            Log.w("MusicPlayerService", "configureMediaNotification failed", it)
        }
    }

    private fun ensureMusicNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                FGS_CHANNEL_ID,
                FGS_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps music playing in the background"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
        )
    }

    /**
     * Media3 normally demotes the service 10 minutes after a pause, and then
     * the system may destroy it (and its notification) when the UI controller
     * is gone. Any media notification must keep the service in the foreground,
     * so always forward `true` to Media3's update path. The async variant is
     * the one that actually passes this flag to the notification manager and
     * is the documented override point; never override the sync
     * `onUpdateNotification` at the same time.
     */
    @OptIn(UnstableApi::class)
    override fun onUpdateNotificationAsync(
        session: MediaSession,
        startInForegroundRequired: Boolean
    ): ListenableFuture<Void?> = super.onUpdateNotificationAsync(session, true)

    @OptIn(UnstableApi::class)
    private inner class CustomMediaSessionCallback : MediaSession.Callback {
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, android.view.KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            } ?: return super.onMediaButtonEvent(session, controllerInfo, intent)

            val keyCode = keyEvent.keyCode
            val isHandledKey = keyCode == android.view.KeyEvent.KEYCODE_HEADSETHOOK ||
                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY ||
                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PAUSE ||
                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_NEXT ||
                keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS

            if (isHandledKey) {
                // Ignore long-press auto-repeats (repeatCount > 0)
                if (keyEvent.action == android.view.KeyEvent.ACTION_DOWN && keyEvent.repeatCount == 0) {
                    when (keyCode) {
                        android.view.KeyEvent.KEYCODE_HEADSETHOOK,
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            mediaButtonMultiTapHandler.onMediaButtonClick()
                        }
                        // Pocket / lockscreen / BT-remote resume without opening Toolz:
                        // single PLAY/PAUSE keys must also wake + restore the last song.
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> {
                            resumeLastIfEmptyOrPlay()
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            savePlaybackState()
                            if (player.isPlaying) player.pause()
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> {
                            handleMediaButtonNext()
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                            handleMediaButtonPrevious()
                        }
                    }
                }
                return true
            }
            return super.onMediaButtonEvent(session, controllerInfo, intent)
        }

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            return MediaSession.ConnectionResult.accept(
                androidx.media3.session.SessionCommands.EMPTY,
                androidx.media3.common.Player.Commands.Builder().addAllCommands().build()
            )
        }

        @Deprecated("Use onPlaybackResumption(MediaSession, ControllerInfo, Bundle) instead")
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return buildResumptionFuture()
        }

        // Media3 1.11 calls this 3-arg overload (not the deprecated 2-arg one)
        // when the process is dead and a headset/BT play button is pressed days
        // later. Without it, resumption silently fails and the user must reopen
        // Toolz manually — the exact regression reported. Both overloads share
        // the same restore path so resume works on every Media3 version.
        override fun onPlaybackResumption(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playedFromSearch: Boolean
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return buildResumptionFuture()
        }
    }

    /**
     * Shared playback-resumption future used by both onPlaybackResumption
     * overloads. Reads the last-played DataStore checkpoint (uri + position +
     * queue), re-resolves deleted/re-indexed tracks, and returns the items with
     * the exact saved start position so the system can resume without Toolz
     * ever coming to the foreground.
     */
    private fun buildResumptionFuture(): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val setter = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
        serviceScope.launch {
            runCatching {
                // No permission -> fail fast with a clear cause instead of
                // returning stale content:// items that instantly error.
                if (!musicRepository.hasAudioPermission()) {
                    setter.setException(SecurityException("Audio permission revoked"))
                    return@launch
                }
                val uri = settingsRepository.musicLastPlayedUri.first()
                val pos = settingsRepository.musicLastPlayedPosition.first().coerceAtLeast(0L)
                val queueJson = settingsRepository.musicLastPlayedQueue.first()
                val savedStableId = settingsRepository.musicLastPlayedStableId.first()
                val savedSourceUrl = settingsRepository.musicLastPlayedSourceUrl.first()
                val savedRepeatMode = settingsRepository.musicRepeatMode.first()
                val savedShuffleEnabled = settingsRepository.musicShuffleModeEnabled.first()
                val sleepDeadlineMs = settingsRepository.musicSleepDeadlineEpochMs.first()
                if (sleepDeadlineMs > 0L && System.currentTimeMillis() >= sleepDeadlineMs) {
                    // Expired while dead; this BT/headset press is a fresh play
                    // intent, so just clear the stale deadline and resume.
                    runCatching { settingsRepository.setMusicSleepDeadlineEpochMs(0L) }
                }

                if (uri != null) {
                    val saved = readPersistedQueue(queueJson)
                    val resolved = resolveSavedQueue(saved)
                    var items = resolved.map { it.track.toMediaItem() }
                    val lastTrack = musicRepository.resolveTrackForPlayback(uri, savedSourceUrl, savedStableId)
                        ?.takeIf { it.deletedAtMs == 0L }
                    if (items.isEmpty() && lastTrack != null) {
                        items = mutableListOf(lastTrack.toMediaItem())
                    }
                    // Last resort: never return empty when the library still has
                    // songs — fall back to the most recent track so a headset
                    // PLAY press days later always does something.
                    if (items.isEmpty()) {
                        val fallback = runCatching {
                            musicRepository.getAllTracksSyncForBackfill()
                                .firstOrNull { it.deletedAtMs == 0L }
                        }.getOrNull()
                        if (fallback != null) items = mutableListOf(fallback.toMediaItem())
                    }
                    if (items.isEmpty()) {
                        setter.setException(Exception("No playable tracks"))
                        return@launch
                    }
                    val savedIndex = savedIndexOfCurrent(saved, uri, savedStableId, savedSourceUrl)
                    val rawStartIndex = if (resolved.isNotEmpty()) {
                        nearestResolvedIndex(resolved, savedIndex, lastTrack)
                    } else {
                        items.indexOfFirst { it.mediaId == (lastTrack?.uri ?: uri) }.coerceAtLeast(0)
                    }
                    val startIndex = rawStartIndex.coerceIn(0, items.size - 1)
                    val currentTrack = resolved.getOrNull(startIndex)?.track ?: lastTrack
                    val safePos = restoredStartPositionMs(
                        savedPositionMs = pos,
                        savedUri = uri,
                        startTrackUri = currentTrack?.uri,
                        startTrackDurationMs = currentTrack?.duration ?: 0L,
                        fallbackTrackUri = lastTrack?.uri,
                    )
                    runCatching { player.repeatMode = savedRepeatMode }
                    runCatching { player.shuffleModeEnabled = savedShuffleEnabled }
                    // Future sleep deadline survives resumption: enforce it
                    // here too (previously only expired deadlines were cleared).
                    scheduleFutureSleepDeadline(sleepDeadlineMs)
                    setter.set(MediaSession.MediaItemsWithStartPosition(items, startIndex, safePos))
                } else {
                    setter.setException(Exception("No last played track"))
                }
            }.onFailure {
                runCatching { setter.setException(it as? Exception ?: Exception(it)) }
            }
        }
        return setter
    }

    // Shared pocket-resume path: if the process was killed, the queue is empty —
    // restore the last song at its exact saved second and play. Otherwise toggle.
    private fun resumeLastIfEmptyOrPlay() {
        markManualResume()
        if (player.mediaItemCount == 0) {
            restorePlaybackState(autoPlay = true)
        } else {
            if (player.isPlaying) player.pause()
            else {
                FocusGate.lastRequestMs = 0L
                requestAudioFocus("pocketResume")
                player.play()
            }
        }
    }

    private fun handleMediaButtonPlayPause() {
        runCatching {
            markManualResume()
            if (player.mediaItemCount == 0) {
                restorePlaybackState(autoPlay = true)
            } else {
                if (player.isPlaying) player.pause()
                else {
                    FocusGate.lastRequestMs = 0L
                    requestAudioFocus("mediaButton")
                    player.play()
                }
            }
        }
    }

    private fun handleMediaButtonNext() {
        runCatching {
            markManualResume()
            if (player.mediaItemCount == 0) {
                restorePlaybackState(autoPlay = true)
            } else if (player.hasNextMediaItem()) {
                player.seekToNext()
            } else if (player.repeatMode == Player.REPEAT_MODE_ALL) {
                player.seekTo(0, 0L)
            } else {
                FocusGate.lastRequestMs = 0L
                requestAudioFocus("mediaButtonNext")
                player.play()
            }
        }
    }

    private fun handleMediaButtonPrevious() {
        runCatching {
            markManualResume()
            if (player.mediaItemCount == 0) {
                restorePlaybackState(autoPlay = true)
                return@runCatching
            }
            when (PlaybackConstants.resolvePreviousAction(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                hasPrevious = player.hasPreviousMediaItem(),
                repeatMode = player.repeatMode,
                mediaItemCount = player.mediaItemCount
            )) {
                PreviousTrackAction.RESTART_CURRENT -> player.seekTo(0L)
                PreviousTrackAction.SKIP_PREVIOUS -> player.seekToPrevious()
                PreviousTrackAction.WRAP_TO_LAST -> player.seekTo(player.mediaItemCount - 1, 0L)
                PreviousTrackAction.NO_OP -> {
                    FocusGate.lastRequestMs = 0L
                    requestAudioFocus("mediaButtonPrev")
                    player.play()
                }
            }
        }
    }

    private fun observeShakeSetting() {
        serviceScope.launch {
            combine(
                settingsRepository.musicShakeToSkip,
                settingsRepository.musicShakeSensitivity
            ) { enabled, sensitivity ->
                enabled to sensitivity
            }.collectLatest { (enabled, sensitivity) ->
                // Sensitivity 0.0 -> 35f (hard), 1.0 -> 8f (easy)
                shakeThreshold = 35f - (sensitivity * 27f)

                if (enabled && player.isPlaying) {
                    registerShakeListener()
                } else {
                    unregisterShakeListener()
                }
            }
        }
    }

    private fun registerShakeListener() {
        if (isShakeRegistered) return
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor != null) {
            sensorManager?.registerListener(
                this,
                sensor,
                SensorManager.SENSOR_DELAY_UI
            )
            isShakeRegistered = true
        }
    }

    private fun unregisterShakeListener() {
        sensorManager?.unregisterListener(this)
        isShakeRegistered = false
    }

    private fun observeAudioFocusSettings() {
        serviceScope.launch {
            combine(
                settingsRepository.musicAudioFocus,
                settingsRepository.musicAudioFocusDucking
            ) { enabled, ducking -> enabled to ducking }.collect { (enabled, ducking) ->
                val wasEnabled = audioFocusEnabled
                val oldDucking = audioFocusDucking
                val needsAttrUpdate = wasEnabled != enabled || oldDucking != ducking
                audioFocusEnabled = enabled
                audioFocusDucking = ducking

                if (needsAttrUpdate) {
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .build()
                    // Disable ExoPlayer automatic handling; we manage focus manually
                    player.setAudioAttributes(audioAttributes, false)
                    // willPauseWhenDucked is immutable per AudioFocusRequest: drop the
                    // cached request so the next requestAudioFocus() rebuilds it with
                    // the new ducking preference instead of reusing a stale one.
                    // Gated: a stale instance must never drop the live owner's request.
                    if (oldDucking != ducking && isActiveGeneration()) {
                        MusicEventLog.add("focus", "duck pref $oldDucking->$ducking svc=$svcId — dropping cached request")
                        runCatching {
                            synchronized(FocusGate) {
                                FocusGate.request?.let {
                                    (applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                                        ?.abandonAudioFocusRequest(it)
                                }
                                FocusGate.request = null
                                FocusGate.hasFocus = false
                            }
                        }
                    }
                }

                // Stale generations keep pref fields fresh but perform no side
                // effects (no pause/play/volume/request) on the shared player.
                if (!isActiveGeneration()) {
                    MusicEventLog.add("focus", "settings change svc=$svcId STALE — prefs updated, no action")
                    return@collect
                }

                if (!enabled) {
                    // Smart focus OFF: restore volume, clear resume flag, abandon focus,
                    // and keep playing (music mixes with other apps).
                    if (isDucking) setDucking(false, 1.0f)
                    shouldResumeOnFocusGain = false
                    consecutiveFocusDenials = 0
                    abandonAudioFocus("focusOff")
                } else {
                    // Smart focus ON
                    if (isDucking && !ducking) {
                        // Was ducking (playing quietly), but ducking is now disabled
                        // -> restore volume and pause instead, remembering to resume on gain
                        setDucking(false, 1.0f)
                        shouldResumeOnFocusGain = player.isPlaying
                        if (player.isPlaying) player.pause()
                    } else if (!isDucking && ducking && shouldResumeOnFocusGain && !player.isPlaying) {
                        // Was paused due to a previous CAN_DUCK that could not duck (paused),
                        // and ducking is now enabled -> resume at duck volume immediately
                        // if the transient focus is still held. We attempt to resume
                        // ducking; if focus is still held by another app, the system
                        // will keep us ducked via the listener, otherwise we play at full.
                        setDucking(true, DUCK_VOLUME)
                        shouldResumeOnFocusGain = false
                        markManualResume()
                        player.play()
                    }
                    // Re-request focus with updated willPauseWhenDucked if currently
                    // playing, ducking, or waiting to resume (so the pending request
                    // reflects the new ducking preference for future transient losses).
                    if (player.isPlaying || isDucking || shouldResumeOnFocusGain) {
                        requestAudioFocus("settings")
                    } else if (!wasEnabled || oldDucking != ducking) {
                        // Enabled while idle or ducking pref changed while idle:
                        // ensure no stale duck volume.
                        if (isDucking) setDucking(false, 1.0f)
                    }
                }
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        lastAcceleration = currentAcceleration
        currentAcceleration = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
        val delta = currentAcceleration - lastAcceleration
        acceleration = acceleration * 0.9f + delta

        if (acceleration > shakeThreshold) {
            val now = System.currentTimeMillis()
            if (now - lastShakeTime > 1000) {
                lastShakeTime = now
                if (player.hasNextMediaItem()) {
                    vibrationManager.vibrateSuccess()
                    player.seekToNext()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /**
     * Synchronously satisfy the startForegroundService() contract. Must do
     * zero suspend/blocking work — just channel + placeholder notification.
     *
     * Only posts when a real FGS start needs satisfying: a non-null widget /
     * media-button action while NOT already playing. Warm-up starts (null
     * action from MainActivity/ViewModel via plain startService) never need
     * foreground, and posting a placeholder for them is what caused the
     * flickering/stuck "Preparing music…" notification on every app open.
     */
    @OptIn(UnstableApi::class)
    private fun ensureForegroundForStartCommand(action: String?) {
        try {
            if (action == null) return
            if (runCatching { player.isPlaying }.getOrDefault(false)) return
            // If Media3 already holds the foreground with its rich media
            // notification on this same id, never overwrite it with the
            // placeholder. Otherwise (fresh start/update, or nothing playing
            // yet) the placeholder fulfils the startForegroundService()
            // contract until Media3 posts its own notification.
            if (runCatching { isPlaybackOngoing() }.getOrDefault(false)) return
            if (isPlaceholderActive) return
            ensureMusicNotificationChannel()
            val contentIntent = PendingIntent.getActivity(
                this, 2001,
                Intent(this, MainActivity::class.java).apply {
                    putExtra("navigate_to", "music_player")
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(this, FGS_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_music_note)
                .setLargeIcon(com.frerox.toolz.util.NotificationHelper.toolzLargeIcon(this))
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Preparing music…")
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FGS_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                @Suppress("DEPRECATION")
                startForeground(FGS_NOTIFICATION_ID, notification)
            }
            isPlaceholderActive = true
        } catch (e: Exception) {
            Log.w("MusicPlayerService", "ensureForeground failed", e)
        }
    }

    /**
     * Hand the notification back to Media3 without cancelling anything.
     *
     * The placeholder now shares Media3's notification id, so once playback
     * (or a restored queue) exists Media3 has already replaced the placeholder
     * in place. Cancelling by id here would delete the real media notification
     * — the exact race that made it flicker/disappear — so just drop our flag
     * and let Media3's next update own the view.
     */
    private fun cancelPlaceholderKeepForeground() {
        if (!isPlaceholderActive) return
        isPlaceholderActive = false
        placeholderDemoteJob?.cancel()
    }

    /**
     * Remove the placeholder when there is genuinely nothing to play. Only
     * ever calls stopForeground()/cancel() when the queue is empty: a non-empty
     * queue means the notification on this id belongs to Media3 and must stay.
     */
    @OptIn(UnstableApi::class)
    private fun demoteForegroundIfIdle() {
        try {
            if (!isPlaceholderActive) return
            if (runCatching { player.mediaItemCount }.getOrDefault(0) > 0) {
                // Media3 owns the foreground/notification now.
                isPlaceholderActive = false
                placeholderDemoteJob?.cancel()
                triggerNotificationUpdate()
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(FGS_NOTIFICATION_ID)
            }
            isPlaceholderActive = false
            placeholderDemoteJob?.cancel()
        } catch (e: Exception) {
            Log.w("MusicPlayerService", "demoteForeground failed", e)
        }
    }

    private fun scheduleDemoteIfIdle(delayMs: Long) {
        placeholderDemoteJob?.cancel()
        if (!isPlaceholderActive) return
        placeholderDemoteJob = serviceScope.launch {
            kotlinx.coroutines.delay(delayMs)
            demoteForegroundIfIdle()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // ANR fix: promote synchronously BEFORE any async restore/widget work.
        // Empty queue -> lightweight placeholder (Media3 has nothing to show);
        // non-empty queue -> make Media3 re-assert its media notification and
        // foreground immediately (covers cold start/restore and any demotion).
        val action = intent?.action
        if (action != null) MusicEventLog.add("cmd", "onStartCommand $action svc=$svcId")
        ensureForegroundForStartCommand(action)
        // IMPORTANT: only refresh for a real app/media-button command.
        // Media3 promotes the service by calling startForeground(), which
        // re-delivers its own self-intent (NO action) to onStartCommand.
        // Refreshing on that self-intent feeds straight back into
        // startForeground() and spins the main thread forever -> severe jank
        // and frame drops while a queue is loaded (playing or paused).
        if (action != null && runCatching { player.mediaItemCount }.getOrDefault(0) > 0) {
            runCatching { triggerNotificationUpdate() }
        }
        try {
            when (action) {
                ACTION_TOGGLE_PLAY -> {
                    if (player.mediaItemCount == 0) restorePlaybackState(autoPlay = true)
                    else if (player.isPlaying) player.pause()
                    else {
                        // Explicit user resume: request focus FIRST so a grant is
                        // in hand before playback starts (avoids start-then-LOSS
                        // instant-pause), then play regardless — a genuine LOSS
                        // (call) will pause again with a clear log.
                        markManualResume()
                        FocusGate.lastRequestMs = 0L
                        requestAudioFocus("toggle")
                        player.play()
                    }
                }
                ACTION_SKIP_NEXT -> {
                    if (player.mediaItemCount == 0) restorePlaybackState(autoPlay = true)
                    else if (player.hasNextMediaItem()) player.seekToNext()
                    else if (player.repeatMode == Player.REPEAT_MODE_ALL) player.seekTo(0, 0L)
                    else Unit
                }
                ACTION_SKIP_PREV -> {
                    if (player.mediaItemCount == 0) restorePlaybackState(autoPlay = true)
                    else when (PlaybackConstants.resolvePreviousAction(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        hasPrevious = player.hasPreviousMediaItem(),
                        repeatMode = player.repeatMode,
                        mediaItemCount = player.mediaItemCount
                    )) {
                        PreviousTrackAction.RESTART_CURRENT -> player.seekTo(0L)
                        PreviousTrackAction.SKIP_PREVIOUS -> player.seekToPrevious()
                        PreviousTrackAction.WRAP_TO_LAST -> player.seekTo(player.mediaItemCount - 1, 0L)
                        PreviousTrackAction.NO_OP -> Unit
                    }
                }
                ACTION_SEEK_TO_QUEUE_INDEX -> {
                    val index = intent.getIntExtra(EXTRA_QUEUE_INDEX, -1)
                    if (index in 0 until player.mediaItemCount) {
                        markManualResume()
                        player.seekTo(index, 0L)
                        if (!player.isPlaying) {
                            FocusGate.lastRequestMs = 0L
                            requestAudioFocus("seekIndex")
                            player.play()
                        }
                    }
                }
                ACTION_FORCE_RESUME -> forceResume()
                ACTION_RESET_AUDIO_FOCUS -> resetAudioFocus()
            ACTION_TOGGLE_FAVORITE -> {
                serviceScope.launch {
                    val currentMediaId = player.currentMediaItem?.mediaId
                    if (currentMediaId != null) {
                        val track = musicRepository.getTrackByUri(currentMediaId)
                        if (track != null) {
                            musicRepository.toggleFavorite(track)
                            updateWidget()
                        }
                    }
                }
            }
            ACTION_TOGGLE_SHUFFLE -> {
                player.shuffleModeEnabled = !player.shuffleModeEnabled
            }
            ACTION_CYCLE_REPEAT -> {
                player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            }
            ACTION_SEEK_TO_POSITION -> {
                val pos = intent.getLongExtra(com.frerox.toolz.widget.glance.MusicActionCallback.EXTRA_POSITION_MS, -1L)
                val dur = try { player.duration } catch (_: Exception) { -1L }
                if (pos >= 0 && (dur <= 0 || pos <= dur)) {
                    runCatching { player.seekTo(pos) }
                }
            }
                else -> Unit
            }
        } catch (e: Exception) {
            Log.w("MusicPlayerService", "onStartCommand failed for $action", e)
        }
        updateWidget()
        val superResult = try {
            super.onStartCommand(intent, flags, startId)
        } catch (e: Exception) {
            Log.w("MusicPlayerService", "super.onStartCommand failed", e)
            START_STICKY
        }
        // Don't hold the placeholder when idle. Playback-triggering actions may
        // resolve asynchronously (restore from DataStore), so give them a short
        // grace window before demoting — if playback starts in that window,
        // onIsPlayingChanged cancels the placeholder and Media3's real media
        // notification takes over. Non-playback actions demote immediately.
        val needsGrace = action == ACTION_TOGGLE_PLAY ||
            action == ACTION_FORCE_RESUME ||
            action == ACTION_SKIP_NEXT ||
            action == ACTION_SKIP_PREV ||
            action == ACTION_SEEK_TO_QUEUE_INDEX
        val playingNow = runCatching { player.isPlaying }.getOrDefault(false)
        if (playingNow) {
            cancelPlaceholderKeepForeground()
        } else if (needsGrace) {
            scheduleDemoteIfIdle(1_500L)
        } else {
            demoteForegroundIfIdle()
        }
        return superResult
    }

    /**
     * Periodic drift correction while playing. The widget interpolates its
     * own live position between pushes from the captured timestamp, so this
     * loop only needs to re-anchor drift and refresh queue/shuffle state.
     */
    private fun startWidgetCorrectionLoop() {
        widgetCorrectionJob?.cancel()
        widgetCorrectionJob = serviceScope.launch {
            while (isActive) {
                delay(PROGRESS_CORRECTION_INTERVAL_MS)
                updateWidget()
            }
        }
    }

    private fun stopWidgetCorrectionLoop() {
        widgetCorrectionJob?.cancel()
        updateWidget()
    }

    private fun startStatePersistenceLoop() {
        statePersistenceJob?.cancel()
        statePersistenceJob = serviceScope.launch {
            while (isActive) {
                delay(POSITION_PERSIST_INTERVAL_MS) // Checkpoint exact second every 5s while playing
                savePlaybackState()
            }
        }
    }

    private fun stopStatePersistenceLoop() {
        statePersistenceJob?.cancel()
        savePlaybackState()
    }

    // ── Listening time ───────────────────────────────────────────────────────
    // Wall-clock accounting is deliberate: a track that is mostly skipped still
    // earns only the seconds it actually sounded. Ticks flush incrementally so
    // a process death loses at most a few seconds.

    private fun startListenSessionLoop() {
        listenSessionJob?.cancel()
        syncListenTrack()
        listenTickElapsedMs = SystemClock.elapsedRealtime()
        listenSessionJob = serviceScope.launch {
            while (isActive) {
                delay(LISTEN_TIME_TICK_MS)
                flushListenTimeAsync()
            }
        }
    }

    private fun stopListenSessionLoop() {
        listenSessionJob?.cancel()
        listenSessionJob = null
        flushListenTimeAsync()
        listenTrackUri = null
        listenTrackSourceUrl = null
        listenTickElapsedMs = 0L
    }

    private fun onListenTrackChanged() {
        if (listenSessionJob?.isActive != true) return
        flushListenTimeAsync()
        syncListenTrack()
    }

    private fun syncListenTrack() {
        val item = try { player.currentMediaItem } catch (_: Exception) { null }
        listenTrackUri = item?.mediaId?.takeIf { it.isNotBlank() }
        listenTrackSourceUrl = item?.mediaMetadata?.extras?.getString("source_url")
        listenTickElapsedMs = SystemClock.elapsedRealtime()
    }

    private fun consumeListenDelta(): Long {
        val now = SystemClock.elapsedRealtime()
        val last = listenTickElapsedMs
        listenTickElapsedMs = now
        if (last <= 0L || listenTrackUri == null) return 0L
        return (now - last).coerceIn(0L, LISTEN_TIME_MAX_TICK_GAP_MS)
    }

    private fun flushListenTimeAsync() {
        val uri = listenTrackUri ?: return
        val sourceUrl = listenTrackSourceUrl
        val delta = consumeListenDelta()
        if (delta <= 0L) return
        serviceScope.launch {
            runCatching { musicRepository.addListenTime(uri, sourceUrl, delta) }
        }
    }

    private fun flushListenTimeBlocking() {
        val uri = listenTrackUri
        val sourceUrl = listenTrackSourceUrl
        val delta = consumeListenDelta()
        listenTrackUri = null
        listenTrackSourceUrl = null
        listenTickElapsedMs = 0L
        if (uri == null || delta <= 0L) return
        kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeoutOrNull(1_000L) {
                runCatching { musicRepository.addListenTime(uri, sourceUrl, delta) }
            }
        }
    }

    // ── Play counting (E2, service-owned) ───────────────────────────────────
    // Counts the PREVIOUS track when transitioning away, once it was heard for
    // >= PLAY_COUNT_MIN_HEARD_MS of playing time (pauses excluded). Repeat-one
    // restarts the timer for the new iteration, so a <5s loop never counts and
    // a full replay counts on the next transition. Resolution is by uri (or
    // sourceUrl when the item carries one), matching the old VM semantics.

    private fun heardPlayingMs(now: Long): Long {
        if (playStartElapsedMs <= 0L) return 0L
        val end = if (playPausedAtElapsedMs > 0L) playPausedAtElapsedMs else now
        return (end - playStartElapsedMs).coerceAtLeast(0L)
    }

    private fun settlePlayCount() {
        val uri = playTrackUri ?: return
        val sourceUrl = playTrackSourceUrl
        if (heardPlayingMs(SystemClock.elapsedRealtime()) < PLAY_COUNT_MIN_HEARD_MS) return
        val timestamp = System.currentTimeMillis()
        serviceScope.launch {
            runCatching {
                if (!sourceUrl.isNullOrBlank()) {
                    musicDao.incrementPlayCountBySourceUrl(sourceUrl, timestamp)
                } else {
                    musicDao.incrementPlayCount(uri, timestamp)
                }
            }
        }
    }

    private fun settlePlayCountBlocking() {
        val uri = playTrackUri ?: return
        val sourceUrl = playTrackSourceUrl
        if (heardPlayingMs(SystemClock.elapsedRealtime()) < PLAY_COUNT_MIN_HEARD_MS) return
        val timestamp = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeoutOrNull(1_000L) {
                runCatching {
                    if (!sourceUrl.isNullOrBlank()) {
                        musicDao.incrementPlayCountBySourceUrl(sourceUrl, timestamp)
                    } else {
                        musicDao.incrementPlayCount(uri, timestamp)
                    }
                }
            }
        }
    }

    private fun onPlayTransition(mediaItem: MediaItem?) {
        settlePlayCount()
        playTrackUri = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
        playTrackSourceUrl = mediaItem?.mediaMetadata?.extras?.getString("source_url")
        val now = SystemClock.elapsedRealtime()
        playStartElapsedMs = now
        // Paused-at-transition (e.g. auto-pause into a new item): seed the
        // paused marker at the start so heardPlayingMs excludes the paused
        // span until playback actually starts. onPlayResumed shifts
        // playStartElapsedMs forward by (resume - pausedAt), which with the
        // seed counts only post-resume playing time — unchanged math.
        playPausedAtElapsedMs = if (runCatching { player.isPlaying }.getOrDefault(false)) 0L else now
    }

    private fun onPlayPaused() {
        if (playTrackUri != null && playPausedAtElapsedMs <= 0L) {
            playPausedAtElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    private fun onPlayResumed() {
        val now = SystemClock.elapsedRealtime()
        if (playPausedAtElapsedMs > 0L && playStartElapsedMs > 0L) {
            playStartElapsedMs += (now - playPausedAtElapsedMs).coerceAtLeast(0L)
            playPausedAtElapsedMs = 0L
        }
        if (playTrackUri == null) {
            val item = try { player.currentMediaItem } catch (_: Exception) { null }
            playTrackUri = item?.mediaId?.takeIf { it.isNotBlank() }
            playTrackSourceUrl = item?.mediaMetadata?.extras?.getString("source_url")
            if (playTrackUri != null) playStartElapsedMs = now
        }
    }

    /** E2 v2: repeat/shuffle changes persist immediately (the 5s checkpoint
     * loop also carries them). Fire-and-forget, never blocks the listener. */
    /** Schedule enforcement of a still-future persisted sleep deadline. */
    private fun scheduleFutureSleepDeadline(
        deadlineEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        if (deadlineEpochMs > nowEpochMs) {
            scheduleSleepDeadline(deadlineEpochMs)
        }
    }

    /** Enforce a persisted sleep deadline that outlived its VM timer. */
    private fun scheduleSleepDeadline(deadlineEpochMs: Long) {
        sleepDeadlineJob?.cancel()
        val delayMs = deadlineEpochMs - System.currentTimeMillis()
        if (delayMs <= 0L) return
        sleepDeadlineJob = serviceScope.launch {
            delay(delayMs)
            // A newer deadline may have been stored since this job was
            // scheduled (VM timer owns extensions): only clear + pause when
            // the stored deadline is still the one this job captured.
            val storedDeadlineMs = runCatching {
                settingsRepository.musicSleepDeadlineEpochMs.first()
            }.getOrDefault(0L)
            if (storedDeadlineMs == deadlineEpochMs) {
                runCatching { settingsRepository.setMusicSleepDeadlineEpochMs(0L) }
                runCatching { if (player.isPlaying) player.pause() }
            }
        }
    }

    private fun persistPlaybackModesNow() {
        val repeatMode = try { player.repeatMode } catch (_: Exception) { return }
        val shuffle = try { player.shuffleModeEnabled } catch (_: Exception) { return }
        serviceScope.launch {
            runCatching { settingsRepository.setMusicPlaybackModes(repeatMode, shuffle) }
        }
    }

    private fun savePlaybackState() {
        val currentItem = try { player.currentMediaItem } catch (_: Exception) { return }
            ?: return
        val position = try { player.currentPosition } catch (_: Exception) { return }
        val uri = currentItem.mediaId
        if (uri.isBlank()) return
        val currentStableId = currentItem.mediaMetadata.extras?.getString("stable_id")
        val currentSourceUrl = currentItem.mediaMetadata.extras?.getString("source_url")
        val repeatMode = try { player.repeatMode } catch (_: Exception) { null }
        val shuffleEnabled = try { player.shuffleModeEnabled } catch (_: Exception) { null }

        // Persist rich entries (uri + stableId + sourceUrl) so a MediaStore
        // re-index (content:// ID change) can still re-resolve. Reader stays
        // backward-compatible with the legacy List<String> format.
        val entries = mutableListOf<Map<String, String?>>()
        for (i in 0 until try { player.mediaItemCount } catch (_: Exception) { 0 }) {
            runCatching {
                val item = player.getMediaItemAt(i)
                val extras = item.mediaMetadata.extras
                entries.add(
                    mapOf(
                        "uri" to item.mediaId,
                        "stable_id" to extras?.getString("stable_id"),
                        "source_url" to extras?.getString("source_url")
                    )
                )
            }
        }
        val queueJson = runCatching {
            moshi.adapter<List<Map<String, String?>>>(
                Types.newParameterizedType(
                    List::class.java,
                    Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
                )
            ).toJson(entries)
        }.getOrNull() ?: runCatching {
            moshi.adapter<List<String>>(Types.newParameterizedType(List::class.java, String::class.java))
                .toJson(entries.mapNotNull { it["uri"] })
        }.getOrNull()

        serviceScope.launch {
            runCatching {
                settingsRepository.setMusicLastPlayedState(
                    uri = uri,
                    position = position,
                    queue = queueJson,
                    stableId = currentStableId,
                    sourceUrl = currentSourceUrl,
                    repeatMode = repeatMode,
                    shuffleModeEnabled = shuffleEnabled
                    // sleepDeadlineEpochMs stays null: VM-owned, never clobbered here
                )
            }
        }
    }

    /** Reads both the new rich queue format and the legacy List<String> format. */
    private suspend fun readPersistedQueue(queueJson: String?): List<Triple<String, String?, String?>> {
        if (queueJson.isNullOrBlank()) return emptyList()
        // New: List<Map<uri, stable_id, source_url>>
        runCatching {
            val adapter = moshi.adapter<List<Map<String, String?>>>(
                Types.newParameterizedType(
                    List::class.java,
                    Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
                )
            )
            val parsed = adapter.fromJson(queueJson)
            if (parsed != null) {
                val mapped = parsed.mapNotNull { m ->
                    val u = m["uri"] ?: return@mapNotNull null
                    Triple(u, m["stable_id"], m["source_url"])
                }
                // Distinguish from legacy: rich saves always contain the keys,
                // legacy parses as garbage — only accept if at least one entry
                // actually carried metadata or the raw json looks like objects.
                if (mapped.isNotEmpty() && queueJson.trimStart().startsWith("[")) {
                    // If entries have no metadata at all, fall through to legacy parse
                    // to avoid misreading; otherwise accept.
                    if (mapped.any { it.second != null || it.third != null } || queueJson.contains("stable_id") || queueJson.contains("source_url")) {
                        return mapped
                    }
                } else if (mapped.isNotEmpty()) {
                    return mapped
                }
            }
        }
        // Legacy: List<String>
        runCatching {
            val uris = moshi.adapter<List<String>>(Types.newParameterizedType(List::class.java, String::class.java))
                .fromJson(queueJson) ?: emptyList()
            return uris.map { Triple(it, null, null) }
        }
        return emptyList()
    }

    /** E2: a saved-queue entry that resolved to a live, readable track. */
    private data class ResolvedQueueEntry(val savedIndex: Int, val track: MusicTrack)

    private suspend fun resolveSavedQueue(
        saved: List<Triple<String, String?, String?>>
    ): List<ResolvedQueueEntry> {
        if (saved.isEmpty()) return emptyList()
        // Permission gone (auto-revoke / reboot): every content:// will throw
        // IO_NO_PERMISSION. Return empty fast so callers fall back to a clear
        // "grant permission" state instead of feeding a queue of dead items that
        // error-skip one by one and look "blocked".
        if (!musicRepository.hasAudioPermission()) {
            Log.w("MusicPlayerService", "resolveSavedQueue: no audio permission, skipping resolve")
            return emptyList()
        }
        val resolved = mutableListOf<ResolvedQueueEntry>()
        var missing = 0
        var unreadable = 0
        saved.forEachIndexed { index, (uri, stableId, sourceUrl) ->
            val track = musicRepository.resolveTrackForPlayback(uri, sourceUrl, stableId)
            when {
                track == null -> missing++
                // E2: tombstoned rows are not playable restore targets; a later
                // scan resurrects them, restore picks the nearest survivor.
                track.deletedAtMs > 0L -> missing++
                isTrackReadable(track.uri, track.path) -> resolved.add(ResolvedQueueEntry(index, track))
                else -> unreadable++
            }
        }
        if (missing > 0 || unreadable > 0) {
            Log.w("MusicPlayerService", "restore resolved ${resolved.size}/${saved.size} (pruned $missing deleted/tombstoned, $unreadable unreadable)")
        }
        return resolved
    }

    /** Saved-queue index of the current-track triple, or -1 (legacy saves). */
    private fun savedIndexOfCurrent(
        saved: List<Triple<String, String?, String?>>,
        uri: String?,
        stableId: String?,
        sourceUrl: String?
    ): Int = saved.indexOfFirst { (entryUri, entryStableId, entrySourceUrl) ->
        entryUri == uri ||
            (!stableId.isNullOrBlank() && entryStableId == stableId) ||
            (!sourceUrl.isNullOrBlank() && entrySourceUrl == sourceUrl)
    }

    /**
     * Start index into [resolved] for the saved current position: exact track
     * first, else the nearest surviving entry after the saved index, else the
     * nearest before it, else the first resolved entry.
     */
    private fun nearestResolvedIndex(
        resolved: List<ResolvedQueueEntry>,
        savedIndex: Int,
        currentTrack: MusicTrack?
    ): Int {
        if (resolved.isEmpty()) return -1
        if (currentTrack != null) {
            val exact = resolved.indexOfFirst { it.track.uri == currentTrack.uri }
            if (exact >= 0) return exact
        }
        if (savedIndex >= 0) {
            val after = resolved.indexOfFirst { it.savedIndex > savedIndex }
            if (after >= 0) return after
            val before = resolved.indexOfLast { it.savedIndex < savedIndex }
            if (before >= 0) return before
        }
        return 0
    }

    /** Best-effort readability probe: content:// via fd, file via exists+canRead. http(s) assumed readable. */
    private fun isTrackReadable(uri: String, path: String?): Boolean {
        return try {
            when {
                uri.startsWith("http://") || uri.startsWith("https://") -> true
                uri.startsWith("content://") -> {
                    applicationContext.contentResolver.openFileDescriptor(android.net.Uri.parse(uri), "r")?.use { true } ?: false
                }
                uri.startsWith("file://") -> {
                    val p = android.net.Uri.parse(uri).path ?: return false
                    java.io.File(p).exists() && java.io.File(p).canRead()
                }
                uri.startsWith("/") -> java.io.File(uri).exists() && java.io.File(uri).canRead()
                path != null && path.startsWith("content://") -> {
                    applicationContext.contentResolver.openFileDescriptor(android.net.Uri.parse(path), "r")?.use { true } ?: false
                }
                path != null && path.startsWith("/") -> java.io.File(path).exists()
                // SAF tree URIs (document) or unknown schemes: try generic open
                else -> runCatching {
                    applicationContext.contentResolver.openFileDescriptor(android.net.Uri.parse(uri), "r")?.use { true } ?: true
                }.getOrDefault(true)
            }
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            // Probe failures are advisory only — keep the item so a transient
            // I/O blip doesn't prune a healthy song. The player error path will
            // handle truly dead files.
            true
        }
    }

    private fun restorePlaybackState(autoPlay: Boolean = false) {
        MusicEventLog.add("queue", "restore autoPlay=$autoPlay")
        serviceScope.launch {
            // Permission revoked (system auto-revoke after inactivity is common on
            // HyperOS): don't restore a dead queue — every item would error and
            // look "blocked". Stay empty; the UI permission gate explains why.
            if (!musicRepository.hasAudioPermission()) {
                Log.w("MusicPlayerService", "restorePlaybackState: no audio permission, staying empty")
                return@launch
            }
            val uri = settingsRepository.musicLastPlayedUri.first()
            val position = settingsRepository.musicLastPlayedPosition.first().coerceAtLeast(0L)
            val queueJson = settingsRepository.musicLastPlayedQueue.first()
            val savedStableId = settingsRepository.musicLastPlayedStableId.first()
            val savedSourceUrl = settingsRepository.musicLastPlayedSourceUrl.first()
            val savedRepeatMode = settingsRepository.musicRepeatMode.first()
            val savedShuffleEnabled = settingsRepository.musicShuffleModeEnabled.first()
            val sleepDeadlineMs = settingsRepository.musicSleepDeadlineEpochMs.first()
            val nowEpochMs = System.currentTimeMillis()
            val sleepExpired = sleepDeadlineMs > 0L && nowEpochMs >= sleepDeadlineMs
            if (sleepExpired) {
                // The sleep timer fired while the process was dead: honor it by
                // not autoplaying, and clear the stale deadline.
                runCatching { settingsRepository.setMusicSleepDeadlineEpochMs(0L) }
            }

            if (uri != null) {
                // E2 v2: resolve the current track by its full triple
                // (uri -> sourceUrl -> stableId) so re-indexed rows re-anchor.
                val lastTrack = musicRepository.resolveTrackForPlayback(uri, savedSourceUrl, savedStableId)
                    ?.takeIf { it.deletedAtMs == 0L }
                val saved = readPersistedQueue(queueJson)
                val resolved = resolveSavedQueue(saved)
                var items = resolved.map { it.track.toMediaItem() }
                var currentResolved: ResolvedQueueEntry? = null
                if (items.isEmpty() && lastTrack != null) {
                    items = mutableListOf(lastTrack.toMediaItem())
                }
                if (items.isEmpty()) {
                    // Best for the user: never leave the player empty when the
                    // library still has songs. Fall back to the most recent
                    // library track so a headset PLAY press does something.
                    // If the library itself is empty (fresh install / permission
                    // revoked), stay empty silently — nothing to play.
                    val fallback = runCatching {
                        musicRepository.getAllTracksSyncForBackfill()
                            .firstOrNull { it.deletedAtMs == 0L }
                    }.getOrNull()
                    if (fallback != null) {
                        Log.w("MusicPlayerService", "restore queue empty, falling back to most recent library track")
                        items = mutableListOf(fallback.toMediaItem())
                    }
                }
                if (items.isEmpty()) {
                    Log.w("MusicPlayerService", "restorePlaybackState: nothing playable, staying empty")
                    return@launch
                }

                val savedIndex = savedIndexOfCurrent(saved, uri, savedStableId, savedSourceUrl)
                val rawStartIndex = if (resolved.isNotEmpty()) {
                    nearestResolvedIndex(resolved, savedIndex, lastTrack)
                } else {
                    items.indexOfFirst { it.mediaId == (lastTrack?.uri ?: uri) }.coerceAtLeast(0)
                }
                val startIndex = rawStartIndex.coerceIn(0, items.size - 1)
                currentResolved = resolved.getOrNull(startIndex)
                val startTrack = currentResolved?.track ?: lastTrack
                val safePosition = restoredStartPositionMs(
                    savedPositionMs = position,
                    savedUri = uri,
                    startTrackUri = startTrack?.uri,
                    startTrackDurationMs = startTrack?.duration ?: 0L,
                    fallbackTrackUri = lastTrack?.uri,
                )
                val effectiveAutoPlay = autoPlay && !sleepExpired
                withContext(Dispatchers.Main) {
                    runCatching {
                        // Don't clobber a queue the user just built while we
                        // were resolving (tap raced restore): if the player
                        // gained items meanwhile, keep them.
                        if (player.mediaItemCount != 0) {
                            Log.w("MusicPlayerService", "restore skipped: player gained queue during resolve")
                            if (effectiveAutoPlay && !player.isPlaying) player.play()
                            scheduleFutureSleepDeadline(sleepDeadlineMs, nowEpochMs)
                            return@withContext
                        }
                        runCatching { player.repeatMode = savedRepeatMode }
                        runCatching { player.shuffleModeEnabled = savedShuffleEnabled }
                        player.setMediaItems(items, startIndex, safePosition)
                        player.prepare()
                        if (effectiveAutoPlay) player.play()
                        // Future sleep deadline survives restore: enforce it here
                        // (the VM job that set it may be gone with its process).
                        scheduleFutureSleepDeadline(sleepDeadlineMs, nowEpochMs)
                    }.onFailure {
                        Log.e("MusicPlayerService", "restorePlaybackState failed", it)
                    }
                }
            }
        }
    }

    private fun buildQueueSnapshot(): List<QueueTrackInfo> {
        if (player.mediaItemCount == 0) return emptyList()
        val currentIndex = player.currentMediaItemIndex
        val upcoming = (currentIndex + 1) until player.mediaItemCount
        return upcoming.take(MAX_QUEUE_ROWS).map { index ->
            val item = player.getMediaItemAt(index)
            QueueTrackInfo(
                mediaId = item.mediaId,
                title = item.mediaMetadata.title?.toString() ?: "Unknown",
                artist = item.mediaMetadata.artist?.toString() ?: "Unknown Artist",
                queueIndex = index
            )
        }
    }

    private fun updateWidget(forceBitmapRefresh: Boolean = false) {
        val currentItem = player.currentMediaItem
        val mediaId = currentItem?.mediaId
        val queueSnapshot = buildQueueSnapshot()
        val capturedAtElapsedMs = SystemClock.elapsedRealtime()
        val positionMs = player.currentPosition
        val durationMs = player.duration.coerceAtLeast(0L)
        val isPlayingNow = player.isPlaying

        serviceScope.launch {
            val artShape = settingsRepository.musicArtShape.first()
            val artUri = currentItem?.mediaMetadata?.artworkUri?.toString()
            val title = currentItem?.mediaMetadata?.title?.toString() ?: "Not Playing"
            val artist = currentItem?.mediaMetadata?.artist?.toString() ?: "Tap to open Toolz"
            val album = currentItem?.mediaMetadata?.albumTitle?.toString()

            // P2-03 fix: Palette work off Main (was blocking serviceScope/Main)
            var artRegenerated = false
            if (forceBitmapRefresh || artUri != lastTrackUri || artShape != lastShape || cachedProcessedBitmap == null) {
                var bitmap = if (artUri != null) loadBitmap(artUri) else null
                if (bitmap == null) {
                    bitmap = BitmapFactory.decodeResource(resources, R.drawable.ic_music_note)
                }
                bitmap?.let { bmp ->
                    cachedProcessedBitmap = withContext(Dispatchers.Default) { processThumbnail(bmp, artShape) }
                    lastTrackUri = artUri
                    lastShape = artShape

                    // Extract accent color off Main
                    val color = withContext(Dispatchers.Default) {
                        val palette = Palette.from(bmp).generate()
                        palette.getVibrantColor(palette.getMutedColor(Color.BLUE))
                    }
                    lastAccentColor = String.format("#%06X", 0xFFFFFF and color)
                    artRegenerated = true
                }
            }

            // Save bitmap to internal storage so Glance can load it. Only
            // rewrite the PNG when the art actually changed (or the file is
            // missing) — the correction loop pushes every 10s and must not
            // pay a PNG compress + fsync on every tick.
            val artFilePath = cachedProcessedBitmap?.let { bmp ->
                try {
                    val file = File(filesDir, "widget_art.png")
                    if (artRegenerated || !file.exists()) {
                        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 85, it) }
                    }
                    file.absolutePath
                } catch (_: Exception) { null }
            }

            val isFavorite = if (mediaId != null) {
                musicRepository.getTrackByUri(mediaId)?.isFavorite ?: false
            } else false

            val nextTitle = queueSnapshot.firstOrNull()?.title

            // Push state to Glance DataStore using the WidgetUpdateManager
            widgetUpdateManager.updateMusicWidget(
                title = title,
                artist = artist,
                album = album,
                positionMs = positionMs,
                durationMs = durationMs,
                capturedAtElapsedMs = capturedAtElapsedMs,
                isPlaying = isPlayingNow,
                hasNext = player.hasNextMediaItem(),
                hasPrev = player.hasPreviousMediaItem(),
                accentColor = lastAccentColor,
                artShape = artShape,
                artFilePath = artFilePath,
                isFavorite = isFavorite,
                nextTitle = nextTitle,
                queue = queueSnapshot,
                isShuffleOn = player.shuffleModeEnabled,
                repeatMode = player.repeatMode
            )
        }
    }

    private fun processThumbnail(bitmap: Bitmap, shape: String): Bitmap {
        val size = minOf(bitmap.width, bitmap.height).coerceAtMost(256)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, size, size)

        when (shape) {
            "CIRCLE" -> {
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(bitmap, null, rect, paint)
            }
            "SQUIRCLE", "SQUARE_ROUNDED" -> {
                // Squircle: larger radius than square (0.32f vs 0.2f) for superellipse feel
                val cornerRadius = size * 0.32f
                canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), cornerRadius, cornerRadius, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(bitmap, null, rect, paint)
            }
            else -> {
                val cornerRadius = size * 0.2f
                canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), cornerRadius, cornerRadius, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(bitmap, null, rect, paint)
            }
        }
        return output
    }

    private suspend fun loadBitmap(uri: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val loader = ImageLoader(this@MusicPlayerService)
            val request = ImageRequest.Builder(this@MusicPlayerService)
                .data(uri)
                .size(256, 256)
                .allowHardware(false)
                .build()
            val result = loader.execute(request).image
            result?.toBitmap()
        } catch (e: Exception) {
            null
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    @OptIn(UnstableApi::class)
    override fun onTaskRemoved(rootIntent: Intent?) {
        // Save state one last time — swiping the app away must not lose the second.
        savePlaybackState()
        // Media3's default pauses and stops the service whenever playback isn't
        // actively ongoing, which is exactly why a paused Toolz lost its
        // notification after a recents swipe. A loaded queue means the user
        // still has a track: keep the foreground service (and its media
        // notification) alive outside the app instead of delegating to super.
        if (runCatching { player.mediaItemCount }.getOrDefault(0) > 0) {
            runCatching { triggerNotificationUpdate() }
            return
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        // Best-effort synchronous checkpoint: the async savePlaybackState() posts to
        // serviceScope, which we cancel below — so capture the exact position first
        // and persist it blocking (short timeout) before teardown.
        // Rich format (uri + stable_id + source_url), backward-compatible reader.
        runCatching {
            val item = try { player.currentMediaItem } catch (_: Exception) { null }
            if (item != null) {
                val uri = item.mediaId
                val pos = try { player.currentPosition } catch (_: Exception) { -1L }
                if (uri.isNotBlank() && pos >= 0) {
                    val entries = mutableListOf<Map<String, String?>>()
                    runCatching {
                        for (i in 0 until player.mediaItemCount) {
                            val it = player.getMediaItemAt(i)
                            val extras = it.mediaMetadata.extras
                            entries.add(
                                mapOf(
                                    "uri" to it.mediaId,
                                    "stable_id" to extras?.getString("stable_id"),
                                    "source_url" to extras?.getString("source_url")
                                )
                            )
                        }
                    }
                    val queueJson = runCatching {
                        moshi.adapter<List<Map<String, String?>>>(
                            Types.newParameterizedType(
                                List::class.java,
                                Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
                            )
                        ).toJson(entries)
                    }.getOrNull()
                    val extras = item.mediaMetadata.extras
                    val repeatMode = try { player.repeatMode } catch (_: Exception) { null }
                    val shuffleEnabled = try { player.shuffleModeEnabled } catch (_: Exception) { null }
                    kotlinx.coroutines.runBlocking {
                        kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                            settingsRepository.setMusicLastPlayedState(
                                uri = uri,
                                position = pos,
                                queue = queueJson,
                                stableId = extras?.getString("stable_id"),
                                sourceUrl = extras?.getString("source_url"),
                                repeatMode = repeatMode,
                                shuffleModeEnabled = shuffleEnabled
                            )
                        }
                    }
                }
            }
        }
        runCatching { unregisterReceiver(headsetReceiver) }
        unregisterShakeListener()
        abandonAudioFocus("destroy")
        // Detach our player listener so a leaked service object can't keep
        // pausing/stealing on the shared singleton player after death.
        runCatching { player.removeListener(playerListener) }
        MusicEventLog.add("svc", "onDestroy svc=$svcId gen=$myGeneration")
        Log.i("MusicPlayerService", "onDestroy svc=$svcId gen=$myGeneration")
        try { player.volume = 1.0f } catch (_: Exception) {}
        placeholderDemoteJob?.cancel()
        isPlaceholderActive = false
        mediaButtonMultiTapHandler.cancelPending()
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(FGS_NOTIFICATION_ID)
        }
        // Credit the final seconds + final play count before the scope dies.
        listenSessionJob?.cancel()
        listenSessionJob = null
        runCatching { flushListenTimeBlocking() }
        runCatching { settlePlayCountBlocking() }
        sleepDeadlineJob?.cancel()
        serviceScope.cancel()
        mediaSession?.run {
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}

/**
 * Start position for a restored/resumed queue. The saved position belongs to
 * the saved current track (identified by [savedUri], or by its triple-resolved
 * re-indexed row [fallbackTrackUri]): when the resolved start track is a
 * different track, the position must reset to 0 instead of landing mid-song
 * in the wrong track. Same track: clamp to its known duration as before.
 */
internal fun restoredStartPositionMs(
    savedPositionMs: Long,
    savedUri: String?,
    startTrackUri: String?,
    startTrackDurationMs: Long,
    fallbackTrackUri: String?,
): Long {
    val isSavedTrack = startTrackUri != null &&
        (startTrackUri == savedUri || (fallbackTrackUri != null && startTrackUri == fallbackTrackUri))
    if (!isSavedTrack) return 0L
    return if (startTrackDurationMs > 0L) {
        savedPositionMs.coerceIn(0L, startTrackDurationMs)
    } else {
        savedPositionMs.coerceAtLeast(0L)
    }
}