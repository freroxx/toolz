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

package com.frerox.toolz.ui.screens.utils

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.log10

@HiltViewModel
class SoundMeterViewModel @Inject constructor(
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {

    private val _decibels = MutableStateFlow(0f)
    val decibels: StateFlow<Float> = _decibels.asStateFlow()

    private val _maxDecibels = MutableStateFlow(0f)
    val maxDecibels: StateFlow<Float> = _maxDecibels.asStateFlow()

    private val _decibelHistory = MutableStateFlow<List<Float>>(emptyList())
    val decibelHistory: StateFlow<List<Float>> = _decibelHistory.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private val sampleRate = 44100
    private val bufferSize = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    )

    init {
        // DEV-SPOOF: live switch — entering the sandbox mid-recording releases
        // the real mic and swaps in the fake loop; leaving stops the fake loop
        // (the user taps start again for the real mic).
        viewModelScope.launch {
            gate.active(com.frerox.toolz.data.developer.DevToolId.SENSORS).collect { spoofed ->
                if (spoofed) {
                    if (audioRecord != null) {
                        recordingJob?.cancel()
                        try { audioRecord?.stop() } catch (_: Exception) { }
                        audioRecord?.release()
                        audioRecord = null
                        _isRecording.value = false
                        android.util.Log.w("DevSpoof", "Sound sandbox active — real mic released, fixture loop on")
                        startSpoofLoop()
                    }
                } else if (audioRecord == null && _isRecording.value) {
                    stopRecording()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (_isRecording.value) return

        // DEV-SPOOF: never open the mic while sandboxed — fake a loud room.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SENSORS)) {
            startSpoofLoop()
            return
        }

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            audioRecord?.startRecording()
            _isRecording.value = true

            recordingJob = viewModelScope.launch {
                val buffer = ShortArray(bufferSize)
                while (_isRecording.value) {
                    val readSize = audioRecord?.read(buffer, 0, bufferSize) ?: 0
                    if (readSize > 0) {
                        var sum = 0.0
                        for (i in 0 until readSize) {
                            sum += buffer[i] * buffer[i]
                        }
                        val amplitude = Math.sqrt(sum / readSize)
                        // Reference level for dB is subjective here, using 1.0 as a base
                        val db = if (amplitude > 0) 20 * log10(amplitude) else 0.0
                        val dbFloat = db.toFloat()
                        _decibels.value = dbFloat
                        if (dbFloat > _maxDecibels.value) {
                            _maxDecibels.value = dbFloat
                        }
                        
                        val currentHistory = _decibelHistory.value.toMutableList()
                        currentHistory.add(dbFloat)
                        if (currentHistory.size > 50) {
                            currentHistory.removeAt(0)
                        }
                        _decibelHistory.value = currentHistory
                    }
                    delay(100)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _isRecording.value = false
        }
    }

    private fun startSpoofLoop() {
        // DEV-SPOOF fixture: simulated ambient level (breathing + passer-by dips),
        // RAM-only, mic stays closed. Slider = target loudness, not a frozen value.
        _isRecording.value = true
        val base = gate.params.value.soundDb
        if (base > _maxDecibels.value) _maxDecibels.value = base.toFloat()
        recordingJob = viewModelScope.launch {
            while (_isRecording.value) {
                val db = com.frerox.toolz.data.developer.SpoofSim
                    .decibels(SystemClock.elapsedRealtime(), gate.params.value)
                _decibels.value = db
                if (db > _maxDecibels.value) _maxDecibels.value = db
                val h = _decibelHistory.value.toMutableList()
                h.add(db)
                if (h.size > 50) h.removeAt(0)
                _decibelHistory.value = h
                delay(100)
            }
        }
        android.util.Log.w("DevSpoof", "Sound sandbox active — mic closed, simulating up to ${base}dB")
    }

    fun resetMax() {
        _maxDecibels.value = 0f
    }

    fun stopRecording() {
        _isRecording.value = false
        recordingJob?.cancel()
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        _decibels.value = 0f
        _decibelHistory.value = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        stopRecording()
    }
}
