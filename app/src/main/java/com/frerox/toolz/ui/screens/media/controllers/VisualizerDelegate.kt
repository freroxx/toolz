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

package com.frerox.toolz.ui.screens.media.controllers

import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.screens.media.MusicUiState
import com.frerox.toolz.util.MusicVisualizerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Coordinates FFT polling with zero steady-state array allocation.
 *
 * Publishes only a monotonic [frameVersion] counter so StateFlow always emits
 * cleanly while UI Canvas renderers read [bandsBuffer], [bassEnergy], and
 * [rmsEnergy] exclusively during the draw phase.
 *
 * Uses a consumer refcount ([acquire]/[release]) so zero CPU is spent running
 * FFT when no visualizer surface is visible on screen.
 */
class VisualizerDelegate(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MusicUiState>,
    private val visualizerManager: MusicVisualizerManager,
    private val settingsRepository: SettingsRepository
) {
    private val _visualizerData = MutableStateFlow(FloatArray(0))
    val visualizerData: StateFlow<FloatArray> = _visualizerData.asStateFlow()

    val bandsBuffer = FloatArray(MusicVisualizerManager.BAND_COUNT)
    @Volatile var bassEnergy: Float = 0f
        private set
    @Volatile var rmsEnergy: Float = 0f
        private set

    private val _frameVersion = MutableStateFlow(0)
    val frameVersion: StateFlow<Int> = _frameVersion.asStateFlow()

    private val activeConsumers = AtomicInteger(0)

    var visualizerAttachJob: Job? = null
        private set

    fun acquire() {
        val count = activeConsumers.incrementAndGet()
        if (count == 1 && uiState.value.showVisualizer && uiState.value.isPlaying) {
            startVisualizer()
        }
    }

    fun release() {
        val remaining = activeConsumers.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0) {
            activeConsumers.set(0)
            detachVisualizer()
        }
    }

    fun startVisualizer() {
        if (!uiState.value.showVisualizer || uiState.value.isKaraokeActive) return
        if (activeConsumers.get() <= 0) return
        if (visualizerAttachJob?.isActive == true) return

        visualizerManager.setAutoSensitivity(uiState.value.visualizerAutoSensitivity)
        visualizerAttachJob = scope.launch(Dispatchers.Default) {
            while (
                currentCoroutineContext().isActive &&
                uiState.value.showVisualizer &&
                activeConsumers.get() > 0
            ) {
                if (uiState.value.isPlaying) {
                    val hasData = visualizerManager.computeSpectrum(
                        outBands = bandsBuffer,
                        sensitivity = uiState.value.visualizerSensitivity
                    )
                    if (hasData) {
                        bassEnergy = visualizerManager.getLastBassEnergy()
                        rmsEnergy = visualizerManager.getLastRmsEnergy()
                        _frameVersion.value = _frameVersion.value + 1
                    }
                } else {
                    // Gently decay buffers when paused, then stop wasting work.
                    var anyAlive = false
                    for (i in bandsBuffer.indices) {
                        val next = bandsBuffer[i] * 0.80f
                        bandsBuffer[i] = if (next < 0.004f) 0f else { anyAlive = true; next }
                    }
                    bassEnergy *= 0.72f
                    rmsEnergy *= 0.72f
                    _frameVersion.value = _frameVersion.value + 1
                    if (!anyAlive && bassEnergy < 0.01f) {
                        bassEnergy = 0f
                        rmsEnergy = 0f
                        break
                    }
                }
                val intervalMs = if (uiState.value.performanceMode) 50L else 16L
                delay(intervalMs)
            }
        }
    }

    fun restartVisualizer() {
        detachVisualizer()
        startVisualizer()
    }

    fun detachVisualizer() {
        visualizerAttachJob?.cancel()
        visualizerAttachJob = null
    }

    fun stopVisualizer() {
        detachVisualizer()
        bandsBuffer.fill(0f)
        bassEnergy = 0f
        rmsEnergy = 0f
        _frameVersion.value = _frameVersion.value + 1
        _visualizerData.value = FloatArray(0)
    }

    fun setVisualizerSensitivity(sensitivity: Float) {
        scope.launch {
            settingsRepository.setMusicVisualizerSensitivity(sensitivity)
            uiState.update { it.copy(visualizerSensitivity = sensitivity) }
        }
    }

    fun setVisualizerAutoSensitivity(enabled: Boolean) {
        visualizerManager.setAutoSensitivity(enabled)
        scope.launch {
            settingsRepository.setMusicVisualizerAutoSensitivity(enabled)
            uiState.update { it.copy(visualizerAutoSensitivity = enabled) }
        }
    }

    fun clearVisualizerData() {
        bandsBuffer.fill(0f)
        bassEnergy = 0f
        rmsEnergy = 0f
        visualizerManager.reset()
        _frameVersion.value = _frameVersion.value + 1
        _visualizerData.value = FloatArray(0)
    }

    fun onCleared() {
        detachVisualizer()
        bandsBuffer.fill(0f)
        _visualizerData.value = FloatArray(0)
    }
}
