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

package com.frerox.toolz.widget.livingframes

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.frerox.toolz.R
import com.frerox.toolz.data.livingframes.LivingFrameSpeed
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import dagger.hilt.android.EntryPointAccessors
import java.io.File

/**
 * Plays and loops a Living Widget's extracted audio track when the user taps
 * a widget configured with [LivingFrameTapAction.PLAY_AUDIO]. Tapping the same
 * widget again stops playback.
 */
class LivingFramesAudioService : Service() {

    private var player: MediaPlayer? = null
    private var activeFrameId: String? = null
    private var pendingPositionMs: Long = 0L
    private var focusRequest: AudioFocusRequest? = null
    private var audioManager: AudioManager? = null
    private var pausedForFocus = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlayback()
                LivingFramesAudioPlayer.stop()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                val frameId = intent.getStringExtra(EXTRA_FRAME_ID)
                val speed = intent.getFloatExtra(EXTRA_SPEED, LivingFrameSpeed.DEFAULT)
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val sourceUri = intent.getStringExtra(EXTRA_SOURCE_URI).orEmpty()
                val positionMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
                if (frameId.isNullOrBlank()) {
                    // No-op: never kill another widget's playback for a bad tap.
                    if (player == null) stopSelf()
                    return START_NOT_STICKY
                }
                if (activeFrameId == frameId) {
                    stopPlayback()
                    LivingFramesAudioPlayer.stop()
                    stopSelf()
                    return START_NOT_STICKY
                }
                val file = audioFileFor(frameId)?.takeIf { it.isFile }
                val uri = if (file == null && sourceUri.isNotBlank()) runCatching { Uri.parse(sourceUri) }.getOrNull() else null
                if (file == null && uri == null) {
                    if (player == null) stopSelf()
                    return START_NOT_STICKY
                }
                startPlayback(frameId, file, uri, speed, title, positionMs)
            }
        }
        return START_NOT_STICKY
    }

    private fun audioFileFor(frameId: String): File? = try {
        val repo: LivingFramesRepository = EntryPointAccessors.fromApplication(
            applicationContext,
            LivingFramesEntryPoint::class.java
        ).livingFramesRepository()
        repo.audioFile(frameId)
    } catch (_: Exception) {
        null
    }

    private fun startPlayback(
        frameId: String,
        file: File?,
        uri: Uri?,
        speed: Float,
        title: String,
        positionMs: Long = 0L
    ) {
        // Request focus BEFORE stopping current playback: a denied request
        // must not silence the widget that is currently playing.
        val newFocus = requestFocus()
        if (Build.VERSION.SDK_INT >= 26 && newFocus == null) {
            Log.w(TAG, "Audio focus denied; not starting widget audio")
            stopSelf()
            return
        }
        stopPlayback()
        LivingFramesAudioPlayer.stop()
        focusRequest = newFocus
        pendingPositionMs = positionMs.coerceAtLeast(0L)
        ensureChannel()
        val notification = buildNotification(title)
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not promote audio service to foreground", t)
            stopSelf()
            return
        }

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            if (file != null) {
                mp.setDataSource(file.absolutePath)
            } else if (uri != null) {
                mp.setDataSource(applicationContext, uri)
            }
            mp.isLooping = false
            mp.setOnPreparedListener { prepared ->
                // Stale callbacks from a replaced player must not start/stop
                // the current one; focus may have been lost while preparing.
                if (player === prepared && !pausedForFocus) {
                    runCatching {
                        val duration = prepared.duration
                        if (duration > 0) {
                            prepared.seekTo(
                                pendingPositionMs.coerceIn(0L, (duration - 1).toLong()).toInt()
                            )
                        }
                        applyPlaybackSpeed(prepared, speed)
                        prepared.start()
                    }
                }
            }
            mp.setOnCompletionListener { completed ->
                if (player === completed && !pausedForFocus) {
                    runCatching {
                        completed.seekTo(0)
                        completed.start()
                    }
                }
            }
            mp.setOnErrorListener { errMp, _, _ ->
                if (player === errMp) {
                    stopPlayback()
                    stopSelf()
                }
                true
            }
            player = mp
            activeFrameId = frameId
            companionActiveFrameId = frameId
            mp.prepareAsync()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to play widget audio", t)
            stopPlayback()
            stopSelf()
        }
    }

    private fun requestFocus(): AudioFocusRequest? {
        if (Build.VERSION.SDK_INT < 26) return null
        val manager = audioManager ?: getSystemService(AudioManager::class.java)?.also {
            audioManager = it
        } ?: return null
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        // Permanent loss: stop entirely instead of zombie-looping paused.
                        stopPlayback()
                        stopSelf()
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        pausedForFocus = true
                        runCatching { if (player?.isPlaying == true) player?.pause() }
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        if (pausedForFocus) {
                            pausedForFocus = false
                            runCatching { player?.start() }
                        }
                    }
                }
            }
            .build()
        val result = manager.requestAudioFocus(request)
        return if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) request else null
    }

    private fun abandonFocus(request: AudioFocusRequest) {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching { audioManager?.abandonAudioFocusRequest(request) }
    }

    private fun stopPlayback() {
        activeFrameId = null
        companionActiveFrameId = null
        pausedForFocus = false
        pendingPositionMs = 0L
        focusRequest?.let { abandonFocus(it) }
        focusRequest = null
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
        @Suppress("DEPRECATION")
        runCatching { stopForeground(true) }
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.lw_audio_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.lw_audio_channel_desc)
                setShowBadge(false)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, LivingFramesAudioService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = title.ifBlank { getString(R.string.lw_title) }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_play)
            .setContentTitle(label)
            .setContentText(getString(R.string.lw_audio_playing))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(R.drawable.ic_widget_pause, getString(R.string.lw_audio_stop), stopIntent)
            .build()
    }

    companion object {
        /** Mirrors the playing frame so tap receivers can toggle off without loading the library. */
        @Volatile
        var companionActiveFrameId: String? = null
            private set

        private const val TAG = "LivingFramesAudio"
        private const val CHANNEL_ID = "living_frames_audio"
        private const val NOTIFICATION_ID = 42091
        const val ACTION_TOGGLE = "com.frerox.toolz.LIVING_FRAME_AUDIO_TOGGLE"
        const val ACTION_STOP = "com.frerox.toolz.LIVING_FRAME_AUDIO_STOP"
        const val EXTRA_FRAME_ID = "frame_id"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_TITLE = "title"
        const val EXTRA_SOURCE_URI = "source_uri"
        const val EXTRA_POSITION_MS = "position_ms"

        fun toggle(
            context: Context,
            frameId: String,
            speed: Float,
            title: String,
            sourceUri: String = "",
            positionMs: Long = 0L
        ) {
            val intent = Intent(context, LivingFramesAudioService::class.java).apply {
                action = ACTION_TOGGLE
                putExtra(EXTRA_FRAME_ID, frameId)
                putExtra(EXTRA_SPEED, speed)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SOURCE_URI, sourceUri)
                putExtra(EXTRA_POSITION_MS, positionMs)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

private fun applyPlaybackSpeed(mp: MediaPlayer, speed: Float) {
    runCatching {
        val params = mp.playbackParams
        params.speed = LivingFrameSpeed.snap(speed).coerceIn(0.25f, 4f)
        mp.playbackParams = params
    }
}

/**
 * In-process fallback when the system denies foreground-service start from a
 * widget tap. Same seek/speed/loop behavior as the service, but playback dies
 * with the process and has no notification or stop affordance.
 */
object LivingFramesAudioPlayer {

    private const val TAG = "LivingFramesAudio"

    private val lock = Any()

    @Volatile
    private var player: MediaPlayer? = null

    @Volatile
    var activeFrameId: String? = null
        private set

    private var focusRequest: AudioFocusRequest? = null
    private var pausedForFocus = false
    private var playerContext: Context? = null

    fun play(context: Context, frameId: String, file: File, speed: Float, positionMs: Long) {
        playerContext = context.applicationContext
        synchronized(lock) {
            // Focus first: a denied request must not kill current playback.
            var newFocus: AudioFocusRequest? = null
            if (Build.VERSION.SDK_INT >= 26) {
                val manager = context.getSystemService(AudioManager::class.java) ?: return
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attributes)
                    .setOnAudioFocusChangeListener { change ->
                        when (change) {
                            AudioManager.AUDIOFOCUS_LOSS -> stop()
                            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                                pausedForFocus = true
                                runCatching { if (player?.isPlaying == true) player?.pause() }
                            }
                            AudioManager.AUDIOFOCUS_GAIN -> {
                                if (pausedForFocus) {
                                    pausedForFocus = false
                                    runCatching { player?.start() }
                                }
                            }
                        }
                    }
                    .build()
                if (manager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    return
                }
                newFocus = request
            }
            stop()
            focusRequest = newFocus
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                mp.setDataSource(file.absolutePath)
                mp.isLooping = false
                mp.setOnPreparedListener { prepared ->
                    if (player === prepared && !pausedForFocus) {
                        runCatching {
                            val duration = prepared.duration
                            if (duration > 0) {
                                prepared.seekTo(
                                    positionMs.coerceIn(0L, (duration - 1).toLong()).toInt()
                                )
                            }
                            applyPlaybackSpeed(prepared, speed)
                            prepared.start()
                        }
                    }
                }
                mp.setOnCompletionListener { completed ->
                    if (player === completed && !pausedForFocus) {
                        runCatching {
                            completed.seekTo(0)
                            completed.start()
                        }
                    }
                }
                mp.setOnErrorListener { errMp, _, _ ->
                    if (player === errMp) stop()
                    true
                }
                player = mp
                activeFrameId = frameId
                mp.prepareAsync()
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to play widget audio (fallback)", t)
                runCatching { mp.release() }
                player = null
                activeFrameId = null
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            activeFrameId = null
            pausedForFocus = false
            player?.let { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
            }
            player = null
            focusRequest?.let { req ->
                if (Build.VERSION.SDK_INT >= 26) {
                    runCatching {
                        (playerContext?.getSystemService(AudioManager::class.java))
                            ?.abandonAudioFocusRequest(req)
                    }
                }
            }
            focusRequest = null
        }
    }

    fun toggle(context: Context, frameId: String, file: File, speed: Float, positionMs: Long) {
        // Atomic check-and-act: two rapid taps must toggle, not restart.
        synchronized(lock) {
            if (activeFrameId == frameId) {
                stop()
            } else {
                play(context, frameId, file, speed, positionMs)
            }
        }
    }
}
