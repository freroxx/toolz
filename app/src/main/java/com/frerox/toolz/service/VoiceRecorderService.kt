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

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.util.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

@AndroidEntryPoint
class VoiceRecorderService : Service() {

    @Inject lateinit var settingsRepository: com.frerox.toolz.data.settings.SettingsRepository
    @Inject lateinit var gate: com.frerox.toolz.data.developer.SpoofGate

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var backgroundNotificationsEnabled = true
    private var voiceNotificationsEnabled = true
    
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused

    private val _durationMillis = MutableStateFlow(0L)
    val durationMillis: StateFlow<Long> = _durationMillis

    private val _maxAmplitude = MutableStateFlow(0)
    val maxAmplitude: StateFlow<Int> = _maxAmplitude

    private val _currentPath = MutableStateFlow<String?>(null)
    val currentPath: StateFlow<String?> = _currentPath

    private var gainLevel: Float = 1.0f

    private var mediaRecorder: MediaRecorder? = null
    private var timerJob: Job? = null
    private var currentFile: File? = null
    private var startTime: Long = 0L
    private var pausedTime: Long = 0L

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): VoiceRecorderService = this@VoiceRecorderService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createAllChannels(this)
        serviceScope.launch {
            try {
                settingsRepository.backgroundNotificationsEnabled.collect { enabled ->
                    backgroundNotificationsEnabled = enabled
                    if (!enabled) {
                        try {
                            getSystemService(NotificationManager::class.java)?.cancel(NotificationHelper.ID_VOICE_RECORDER)
                        } catch (_: Exception) {}
                    } else if (_isRecording.value) {
                        updateNotification()
                    }
                }
            } catch (_: Exception) {}
        }
        serviceScope.launch {
            try {
                kotlinx.coroutines.flow.combine(
                    settingsRepository.notificationsEnabled,
                    settingsRepository.voiceRecordNotifications
                ) { global, voice -> global && voice }.collect { enabled ->
                    voiceNotificationsEnabled = enabled
                    if (!enabled) {
                        try {
                            getSystemService(NotificationManager::class.java)?.cancel(NotificationHelper.ID_VOICE_RECORDER)
                        } catch (_: Exception) {}
                    } else if (_isRecording.value && backgroundNotificationsEnabled) {
                        updateNotification()
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun startForegroundHiddenSafe(notification: Notification) {
        // Background toggle OFF (or voice toggle OFF) → satisfy FGS start, then hide.
        if (!backgroundNotificationsEnabled || !voiceNotificationsEnabled) {
            try { startForeground(NotificationHelper.ID_VOICE_RECORDER, notification) } catch (_: Exception) {}
            try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
            try {
                getSystemService(NotificationManager::class.java)?.cancel(NotificationHelper.ID_VOICE_RECORDER)
            } catch (_: Exception) {}
            return
        }
        startForeground(NotificationHelper.ID_VOICE_RECORDER, notification)
    }

    fun startRecording() {
        // DEV-SPOOF: notification/resume paths must never open the mic while sandboxed.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.RECORDER)) {
            android.util.Log.w("DevSpoof", "Recorder sandbox active — service startRecording blocked, mic untouched")
            return
        }
        if (_isRecording.value && !_isPaused.value) return
        
        if (_isPaused.value) {
            resumeRecording()
            return
        }

        val folder = getExternalFilesDir("recordings")
        if (folder?.exists() == false) folder.mkdirs()
        
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        currentFile = File(folder, "REC_$timeStamp.m4a")
        _currentPath.value = currentFile?.absolutePath

        try {
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(currentFile?.absolutePath)
                prepare()
                start()
            }

            _isRecording.value = true
            _isPaused.value = false
            _durationMillis.value = 0L
            startTime = SystemClock.elapsedRealtime()
            startTimer()
            startForegroundHiddenSafe(createNotification())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun pauseRecording() {
        if (!_isRecording.value || _isPaused.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder?.pause()
                _isPaused.value = true
                pausedTime = SystemClock.elapsedRealtime() - startTime
                timerJob?.cancel()
                updateNotification()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun resumeRecording() {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.RECORDER)) {
            android.util.Log.w("DevSpoof", "Recorder sandbox active — service resume blocked, mic untouched")
            return
        }
        if (!_isRecording.value || !_isPaused.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                mediaRecorder?.resume()
                _isPaused.value = false
                startTime = SystemClock.elapsedRealtime() - pausedTime
                startTimer()
                updateNotification()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (_isRecording.value && !_isPaused.value) {
                _durationMillis.value = SystemClock.elapsedRealtime() - startTime
                _maxAmplitude.value = (mediaRecorder?.maxAmplitude ?: 0)
                delay(100)
            }
        }
    }

    fun stopRecording(save: Boolean = true) {
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null
        timerJob?.cancel()
        
        if (!save) {
            currentFile?.delete()
        }
        
        _currentPath.value = null
        _isRecording.value = false
        _isPaused.value = false
        _durationMillis.value = 0L
        _maxAmplitude.value = 0
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    fun setGainLevel(level: Float) {
        this.gainLevel = level
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_NAVIGATE_TO, Screen.VoiceRecorder.route)
        }
        val pendingIntent = PendingIntent.getActivity(this, 4001, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val toggleAction = if (_isPaused.value) ACTION_RESUME else ACTION_PAUSE
        val toggleIntent = Intent(this, VoiceRecorderService::class.java).apply { action = toggleAction }
        val togglePI = PendingIntent.getService(this, 2, toggleIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val stopIntent = Intent(this, VoiceRecorderService::class.java).apply { action = ACTION_STOP }
        val stopPI = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val builder = NotificationHelper.baseBuilder(
            this,
            NotificationHelper.CHANNEL_VOICE_RECORDER,
            showLargeIcon = false
        )
            .setContentTitle(if (_isPaused.value) "Recording Paused" else "Recording Audio...")
            .setSmallIcon(R.drawable.ic_stat_toolz)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setShowWhen(false)
            .setColor(0xFFE91E63.toInt())

        if (!_isPaused.value) {
            builder.setUsesChronometer(true)
            builder.setWhen(System.currentTimeMillis() - (_durationMillis.value))
            builder.setContentText("Recording in progress")
            NotificationHelper.markLiveUpdate(this, builder, true)
        } else {
            builder.setContentText("Duration: ${formatDuration(_durationMillis.value)}")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.addAction(
                if (_isPaused.value) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (_isPaused.value) "Resume" else "Pause",
                togglePI
            )
        }
        builder.addAction(android.R.drawable.ic_menu_save, "Save", stopPI)

        return builder.build()
    }

    private fun formatDuration(millis: Long): String {
        val seconds = (millis / 1000) % 60
        val minutes = (millis / (1000 * 60)) % 60
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    private fun updateNotification() {
        if (!backgroundNotificationsEnabled || !voiceNotificationsEnabled) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NotificationHelper.ID_VOICE_RECORDER, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Ensure foreground immediately if an action is provided
        if (intent?.action != null) {
            val notification = createNotification()
            startForegroundHiddenSafe(notification)
        }

        when (intent?.action) {
            ACTION_STOP -> stopRecording(true)
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val ACTION_STOP = "com.frerox.toolz.action.STOP_RECORDING"
        const val ACTION_PAUSE = "com.frerox.toolz.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.frerox.toolz.action.RESUME_RECORDING"
    }
}
