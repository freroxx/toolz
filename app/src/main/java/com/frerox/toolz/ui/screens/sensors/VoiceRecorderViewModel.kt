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

package com.frerox.toolz.ui.screens.sensors

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.IBinder
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.VoiceRecorderService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject

data class RecordingItem(
    val file: File,
    val marks: List<Long> = emptyList()
)

data class RecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val durationMillis: Long = 0L,
    val maxAmplitude: Int = 0,
    val recordings: List<RecordingItem> = emptyList(),
    val playingFile: File? = null,
    val isPlaying: Boolean = false,
    val playbackPosition: Int = 0,
    val playbackDuration: Int = 0,
    val gainLevel: Float = 1.0f,
    val isBackgroundEnabled: Boolean = true,
    val availableDevices: List<String> = emptyList(),
    val selectedDevice: String = "Default",
    val marks: List<Long> = emptyList(),
    val customOutputPath: String? = null
)

@HiltViewModel
class VoiceRecorderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {

    private val recorderSandboxed: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.RECORDER)

    private var fakeRecordJob: Job? = null
    private var fakePlaybackJob: Job? = null
    private var fakeMemoCounter = 0

    private val _uiState = MutableStateFlow(RecordingState())
    val uiState: StateFlow<RecordingState> = _uiState.asStateFlow()

    private var recorderService: VoiceRecorderService? = null
    private var isBound = false
    private var mediaPlayer: MediaPlayer? = null
    private var playbackJob: Job? = null
    
    // In-memory cache for marks of the session's files, keyed by absolute path
    private val sessionMarks = mutableMapOf<String, List<Long>>()

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as VoiceRecorderService.LocalBinder
            recorderService = binder.getService()
            isBound = true
            
            viewModelScope.launch {
                recorderService?.isRecording?.collect { recording ->
                    // DEV-SPOOF: real service emissions must not clobber fake state.
                    if (recorderSandboxed) return@collect
                    if (!recording && _uiState.value.isRecording) {
                        // Recording stopped — clear in-session marks from UI; they were
                        // already persisted to sessionMarks in stopRecording() before the
                        // service cleared currentPath.
                        _uiState.update { it.copy(isRecording = false, marks = emptyList()) }
                        loadRecordings()
                    } else if (recording && !_uiState.value.isRecording) {
                        _uiState.update { it.copy(isRecording = true, marks = emptyList()) }
                    } else {
                        _uiState.update { it.copy(isRecording = recording) }
                    }
                }
            }
            viewModelScope.launch {
                recorderService?.isPaused?.collect { paused ->
                    if (recorderSandboxed) return@collect
                    _uiState.update { it.copy(isPaused = paused) }
                }
            }
            viewModelScope.launch {
                recorderService?.durationMillis?.collect { duration ->
                    if (recorderSandboxed) return@collect
                    _uiState.update { it.copy(durationMillis = duration) }
                }
            }
            viewModelScope.launch {
                recorderService?.maxAmplitude?.collect { amplitude ->
                    if (recorderSandboxed) return@collect
                    _uiState.update { it.copy(maxAmplitude = (amplitude * _uiState.value.gainLevel).toInt()) }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            recorderService = null
            isBound = false
        }
    }

    init {
        Intent(context, VoiceRecorderService::class.java).also { intent ->
            context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        }
        
        viewModelScope.launch {
            settingsRepository.converterCustomOutputPath.collect { path ->
                _uiState.update { it.copy(customOutputPath = path) }
                loadRecordings()
            }
        }
        // DEV-SPOOF: entering the recorder sandbox swaps the list to fixtures
        // and tears down any real capture or playback; leaving reloads files.
        viewModelScope.launch {
            gate.active(com.frerox.toolz.data.developer.DevToolId.RECORDER).collect { spoofed ->
                if (spoofed) {
                    fakeRecordJob?.cancel()
                    fakePlaybackJob?.cancel()
                    recorderService?.stopRecording(save = false)
                    stopPlayback()
                    _uiState.update {
                        it.copy(isRecording = false, isPaused = false, durationMillis = 0L, marks = emptyList())
                    }
                    loadRecordings()
                } else {
                    // Leaving the sandbox: a fake capture/playback loop may
                    // still be flagged recording — retire it before real data.
                    fakeRecordJob?.cancel()
                    fakePlaybackJob?.cancel()
                    stopPlayback()
                    _uiState.update {
                        it.copy(isRecording = false, isPaused = false, durationMillis = 0L, maxAmplitude = 0, marks = emptyList())
                    }
                    loadRecordings()
                }
            }
        }
        discoverDevices()
    }

    private fun discoverDevices() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { it.productName.toString() }
        } else {
            listOf("Default Microphone")
        }
        _uiState.update { it.copy(availableDevices = devices.distinct()) }
    }

    fun setGainLevel(level: Float) {
        _uiState.update { it.copy(gainLevel = level) }
        if (!recorderSandboxed) recorderService?.setGainLevel(level)
    }

    fun setBackgroundEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isBackgroundEnabled = enabled) }
    }

    fun setSelectedDevice(device: String) {
        _uiState.update { it.copy(selectedDevice = device) }
    }

    private fun loadRecordings() {
        // DEV-SPOOF: fixture list replaces the real recordings folder scan.
        if (recorderSandboxed) {
            _uiState.update { it.copy(recordings = FakeRecorderSandbox.entries(context)) }
            return
        }
        val files = mutableListOf<File>()
        
        // Load from default internal recordings folder
        val internalFolder = context.getExternalFilesDir("recordings")
        internalFolder?.listFiles()?.let { files.addAll(it) }
        
        // Load from custom output folder if configured
        _uiState.value.customOutputPath?.let { uriString ->
            try {
                val uri = Uri.parse(uriString)
                val documentFile = DocumentFile.fromTreeUri(context, uri)
                documentFile?.listFiles()?.forEach { doc ->
                    if (doc.isFile) {
                        // Attempt to get a File reference, though SAF uris might not always map easily
                        // For display purposes, we might need a more robust model than java.io.File
                        // but let's try to filter for audio extensions at least
                        val name = doc.name ?: ""
                        if (isAudioFile(name)) {
                            // This is a placeholder since SAF files aren't always java.io.Files
                            // However, we'll keep the File list for now and see if we can adapt
                        }
                    }
                }
                
                // Alternative: if it's a file path
                val folder = File(uriString)
                if (folder.exists() && folder.isDirectory) {
                    folder.listFiles()?.let { files.addAll(it) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        val audioExtensions = setOf("m4a", "3gp", "mp3", "wav", "ogg", "opus", "aac", "flac")
        val filtered = files.filter { it.extension.lowercase() in audioExtensions }
            .distinctBy { it.absolutePath }
            .sortedByDescending { it.lastModified() }
            .map { RecordingItem(it, sessionMarks[it.absolutePath] ?: emptyList()) }
            
        _uiState.update { it.copy(recordings = filtered) }
    }

    private fun isAudioFile(name: String): Boolean {
        val audioExtensions = setOf("m4a", "3gp", "mp3", "wav", "ogg", "opus", "aac", "flac")
        return audioExtensions.any { name.lowercase().endsWith(".$it") }
    }

    fun startRecording() {
        stopPlayback()
        // DEV-SPOOF: fake capture advances duration and amplitude in RAM.
        // The microphone and the recorder service are never engaged.
        if (recorderSandboxed) {
            fakeRecordJob?.cancel()
            _uiState.update {
                it.copy(isRecording = true, isPaused = false, durationMillis = 0L, maxAmplitude = 0, marks = emptyList())
            }
            fakeRecordJob = viewModelScope.launch {
                while (true) {
                    delay(100)
                    if (!recorderSandboxed || !_uiState.value.isRecording) break
                    if (!_uiState.value.isPaused) {
                        val now = _uiState.value.durationMillis + 100L
                        val amplitude = (kotlin.math.abs(kotlin.math.sin(now / 420.0)) * 24_000).toInt()
                        _uiState.update {
                            it.copy(
                                durationMillis = now,
                                maxAmplitude = (amplitude * it.gainLevel).toInt(),
                            )
                        }
                    }
                }
            }
            return
        }
        recorderService?.startRecording()
    }

    fun pauseRecording() {
        if (recorderSandboxed) {
            _uiState.update { it.copy(isPaused = true) }
            return
        }
        recorderService?.pauseRecording()
    }

    fun resumeRecording() {
        if (recorderSandboxed) {
            _uiState.update { it.copy(isPaused = false) }
            return
        }
        recorderService?.resumeRecording()
    }

    fun stopRecording() {
        // DEV-SPOOF: stopping a fake capture mints a RAM fixture recording.
        if (recorderSandboxed) {
            fakeRecordJob?.cancel()
            if (_uiState.value.isRecording) {
                fakeMemoCounter++
                val file = File(
                    FakeRecorderSandbox.fixtureDir(context),
                    "fixture-memo-$fakeMemoCounter.m4a",
                )
                if (!file.exists()) file.createNewFile()
                val duration = _uiState.value.durationMillis
                FakeRecorderSandbox.register(file, duration.coerceAtLeast(1_000L))
                val item = RecordingItem(file, _uiState.value.marks)
                _uiState.update {
                    it.copy(
                        recordings = listOf(item) + it.recordings,
                        isRecording = false,
                        isPaused = false,
                        durationMillis = 0L,
                        maxAmplitude = 0,
                        marks = emptyList(),
                    )
                }
            }
            return
        }
        // Capture path + marks NOW, before the service clears currentPath.
        val marks = _uiState.value.marks
        val path = recorderService?.currentPath?.value
        if (path != null && marks.isNotEmpty()) {
            sessionMarks[path] = marks
        }
        recorderService?.stopRecording(save = true)
    }

    fun addMark() {
        if (_uiState.value.isRecording) {
            val currentMark = _uiState.value.durationMillis
            _uiState.update { it.copy(marks = it.marks + currentMark) }
        }
    }

    fun togglePlayback(file: File) {
        // DEV-SPOOF: fixture playback advances a fake position; MediaPlayer
        // never opens while sandboxed — not even for a stale real file that
        // raced the fixture list swap.
        if (recorderSandboxed) {
            val state = _uiState.value
            when {
                state.playingFile == file && state.isPlaying -> {
                    fakePlaybackJob?.cancel()
                    _uiState.update { it.copy(isPlaying = false) }
                }
                state.playingFile == file -> {
                    _uiState.update { it.copy(isPlaying = true) }
                    startFakePlaybackTimer(file)
                }
                else -> {
                    fakePlaybackJob?.cancel()
                    val duration = FakeRecorderSandbox.durationFor(file).toInt()
                    _uiState.update {
                        it.copy(
                            playingFile = file,
                            isPlaying = true,
                            playbackDuration = duration,
                            playbackPosition = 0,
                        )
                    }
                    startFakePlaybackTimer(file)
                }
            }
            return
        }
        if (_uiState.value.playingFile == file && _uiState.value.isPlaying) {
            pausePlayback()
        } else if (_uiState.value.playingFile == file && !_uiState.value.isPlaying) {
            resumePlayback()
        } else {
            startPlayback(file)
        }
    }

    private fun startFakePlaybackTimer(file: File) {
        fakePlaybackJob?.cancel()
        fakePlaybackJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && _uiState.value.playingFile == file) {
                delay(100)
                if (!recorderSandboxed || !_uiState.value.isPlaying) break
                val next = _uiState.value.playbackPosition + 100
                if (next >= _uiState.value.playbackDuration) {
                    stopPlayback()
                    break
                }
                _uiState.update { it.copy(playbackPosition = next) }
            }
        }
    }

    private fun startPlayback(file: File) {
        if (recorderSandboxed) {
            android.util.Log.w("DevSpoof", "Recorder sandbox active — real playback blocked")
            return
        }
        stopPlayback()
        mediaPlayer = MediaPlayer().apply {
            try {
                setDataSource(file.absolutePath)
                prepare()
                start()
                _uiState.update { 
                    it.copy(
                        playingFile = file, 
                        isPlaying = true, 
                        playbackDuration = duration,
                        playbackPosition = 0
                    ) 
                }
                startPlaybackTimer()
                setOnCompletionListener {
                    stopPlayback()
                }
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }

    private fun pausePlayback() {
        fakePlaybackJob?.cancel()
        mediaPlayer?.pause()
        _uiState.update { it.copy(isPlaying = false) }
        playbackJob?.cancel()
    }

    private fun resumePlayback() {
        if (recorderSandboxed) {
            val file = _uiState.value.playingFile ?: return
            _uiState.update { it.copy(isPlaying = true) }
            startFakePlaybackTimer(file)
            return
        }
        mediaPlayer?.start()
        _uiState.update { it.copy(isPlaying = true) }
        startPlaybackTimer()
    }

    private fun stopPlayback() {
        fakePlaybackJob?.cancel()
        mediaPlayer?.release()
        mediaPlayer = null
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = false, playingFile = null, playbackPosition = 0) }
    }

    private fun startPlaybackTimer() {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (_uiState.value.isPlaying) {
                _uiState.update { it.copy(playbackPosition = mediaPlayer?.currentPosition ?: 0) }
                delay(100)
            }
        }
    }

    fun deleteRecording(file: File) {
        if (_uiState.value.playingFile == file) {
            stopPlayback()
        }
        // DEV-SPOOF: RAM list removal only; no file is deleted.
        if (recorderSandboxed) {
            FakeRecorderSandbox.remove(file)
            _uiState.update { st ->
                st.copy(recordings = st.recordings.filterNot { it.file == file })
            }
            return
        }
        if (file.exists()) {
            file.delete()
            loadRecordings()
        }
    }

    fun renameRecording(file: File, newName: String) {
        if (newName.isBlank()) return
        // DEV-SPOOF: RAM rename only; the fixture file keeps its real name.
        if (recorderSandboxed) {
            val renamed = File(file.parentFile, "$newName.${file.extension}")
            FakeRecorderSandbox.register(renamed, FakeRecorderSandbox.durationFor(file))
            _uiState.update { st ->
                st.copy(
                    recordings = st.recordings.map { item ->
                        if (item.file == file) item.copy(file = renamed) else item
                    },
                    playingFile = if (st.playingFile == file) renamed else st.playingFile,
                )
            }
            return
        }
        val extension = file.extension
        val folder = file.parentFile ?: return
        val newFile = File(folder, "$newName.$extension")
        
        if (file.renameTo(newFile)) {
            if (_uiState.value.playingFile == file) {
                _uiState.update { it.copy(playingFile = newFile) }
            }
            loadRecordings()
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (isBound) {
            context.unbindService(connection)
        }
        stopPlayback()
        fakeRecordJob?.cancel()
    }
}
