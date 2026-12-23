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

import android.media.audiofx.Equalizer
import androidx.media3.exoplayer.ExoPlayer
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.screens.media.MusicUiState
import com.frerox.toolz.util.VibrationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns Android's Equalizer effect and Toolz's curated built-in 5-band EQ presets.
 *
 * Each preset defines normalized gains (-1.0..+1.0) at 60 Hz, 230 Hz, 910 Hz,
 * 3.6 kHz, and 14 kHz. When applied, gains are interpolated cleanly to the
 * device's actual band center frequencies and scaled to its real bandLevelRange.
 */
class EqualizerController(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MusicUiState>,
    private val player: ExoPlayer,
    private val settingsRepository: SettingsRepository,
    private val vibrationManager: VibrationManager
) {
    companion object {
        val ANCHOR_FREQS_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)

        /** Curated built-in Toolz presets (values normalized -1..+1 for 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz). */
        val PRESET_CURVES: LinkedHashMap<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
            "Acoustic" to listOf(0.25f, 0.10f, 0.15f, 0.25f, 0.15f),
            "Bass Boost" to listOf(0.55f, 0.35f, 0.05f, 0f, 0f),
            "Bass Reducer" to listOf(-0.45f, -0.25f, 0f, 0f, 0f),
            "Classical" to listOf(0.25f, 0.15f, -0.05f, 0.20f, 0.28f),
            "Dance" to listOf(0.42f, 0.22f, -0.05f, 0.28f, 0.32f),
            "Deep" to listOf(0.45f, 0.28f, 0.08f, -0.10f, -0.22f),
            "Electronic" to listOf(0.45f, 0.18f, -0.12f, 0.25f, 0.40f),
            "Hip Hop" to listOf(0.50f, 0.28f, -0.08f, 0.18f, 0.26f),
            "Jazz" to listOf(0.22f, 0.12f, -0.10f, 0.18f, 0.25f),
            "Latin" to listOf(0.32f, 0.05f, -0.08f, 0.15f, 0.35f),
            "Lounge" to listOf(-0.12f, 0.15f, 0.22f, 0.10f, -0.10f),
            "Piano" to listOf(0.18f, 0.05f, 0.20f, 0.28f, 0.15f),
            "Pop" to listOf(-0.08f, 0.22f, 0.32f, 0.15f, -0.08f),
            "R&B" to listOf(0.35f, 0.40f, -0.10f, 0.18f, 0.25f),
            "Rock" to listOf(0.35f, 0.18f, -0.12f, 0.22f, 0.35f),
            "Small Speakers" to listOf(0.35f, 0.22f, 0.08f, -0.05f, -0.15f),
            "Spoken Word" to listOf(-0.30f, -0.08f, 0.32f, 0.35f, 0.05f),
            "Treble Boost" to listOf(0f, 0f, 0.10f, 0.35f, 0.55f),
            "Treble Reducer" to listOf(0f, 0f, -0.05f, -0.25f, -0.45f),
            "Vocal Booster" to listOf(-0.15f, -0.05f, 0.35f, 0.32f, 0.10f)
        )

        val PRESET_NAMES: List<String> = PRESET_CURVES.keys.toList() + "Custom"

        fun curveForPreset(preset: String, customGains: List<Float>): List<Float> {
            if (preset == "Custom") {
                return List(5) { idx -> (customGains.getOrElse(idx) { 0f } / 15f).coerceIn(-1f, 1f) }
            }
            return PRESET_CURVES[preset] ?: PRESET_CURVES["Flat"]!!
        }

        private fun interpolateAtFreq(curve: List<Float>, freqHz: Float): Float {
            if (freqHz <= ANCHOR_FREQS_HZ.first()) return curve.first()
            if (freqHz >= ANCHOR_FREQS_HZ.last()) return curve.last()
            for (i in 0 until ANCHOR_FREQS_HZ.size - 1) {
                val f0 = ANCHOR_FREQS_HZ[i]
                val f1 = ANCHOR_FREQS_HZ[i + 1]
                if (freqHz in f0..f1) {
                    val t = (kotlin.math.ln(freqHz / f0) / kotlin.math.ln(f1 / f0)).coerceIn(0f, 1f)
                    return curve[i] * (1f - t) + curve[i + 1] * t
                }
            }
            return 0f
        }
    }

    private var equalizer: Equalizer? = null

    private val _equalizerPresets = MutableStateFlow(PRESET_NAMES)
    val equalizerPresets: StateFlow<List<String>> = _equalizerPresets.asStateFlow()

    private fun hapticClick() { if (!uiState.value.isKaraokeActive) vibrationManager.vibrateClick() }

    fun initEqualizer() {
        if (equalizer != null || player.audioSessionId == 0) return
        runCatching {
            equalizer = Equalizer(0, player.audioSessionId).apply { enabled = true }
            val hardwarePresets = (0 until (equalizer?.numberOfPresets?.toInt() ?: 0))
                .mapNotNull { equalizer?.getPresetName(it.toShort()) }
            val merged = (PRESET_NAMES.dropLast(1) + hardwarePresets + "Custom").distinct()
            _equalizerPresets.value = merged
            uiState.update { it.copy(equalizerPresets = merged) }
            scope.launch { applyEqualizerPreset(settingsRepository.musicEqualizerPreset.first()) }
        }
    }

    fun applyEqualizerPreset(preset: String) {
        if (preset == "Custom") {
            applyCustomEqualizer(uiState.value.customEqualizerGains)
            return
        }
        val eq = equalizer ?: return
        runCatching {
            val normalizedCurve = PRESET_CURVES[preset]
            if (normalizedCurve != null) {
                applyNormalizedCurve(eq, normalizedCurve)
                return
            }
            for (i in 0 until eq.numberOfPresets.toInt()) {
                if (eq.getPresetName(i.toShort()).equals(preset, ignoreCase = true)) {
                    eq.usePreset(i.toShort())
                    return
                }
            }
            applyNormalizedCurve(eq, PRESET_CURVES["Flat"]!!)
        }
    }

    fun applyCustomEqualizer(gainsDb: List<Float>) {
        val eq = equalizer ?: return
        runCatching {
            val normalized = List(5) { idx -> (gainsDb.getOrElse(idx) { 0f } / 15f).coerceIn(-1f, 1f) }
            applyNormalizedCurve(eq, normalized)
        }
    }

    private fun applyNormalizedCurve(eq: Equalizer, curve: List<Float>) {
        val range = eq.bandLevelRange
        val minMb = range.getOrElse(0) { -1500 }.toInt()
        val maxMb = range.getOrElse(1) { 1500 }.toInt()
        val numBands = eq.numberOfBands.toInt()
        for (i in 0 until numBands) {
            val centerHz = eq.getCenterFreq(i.toShort()) / 1000f
            val norm = interpolateAtFreq(curve, centerHz).coerceIn(-1f, 1f)
            val targetMb = if (norm >= 0f) (norm * maxMb).toInt() else (-norm * minMb).toInt()
            eq.setBandLevel(i.toShort(), targetMb.coerceIn(minMb, maxMb).toShort())
        }
    }

    fun setCustomEqualizerGain(band: Int, gainDb: Float) {
        val gains = uiState.value.customEqualizerGains.toMutableList()
        if (band !in gains.indices) return
        gains[band] = gainDb.coerceIn(-15f, 15f)
        uiState.update { it.copy(customEqualizerGains = gains, equalizerPreset = "Custom") }
        scope.launch {
            settingsRepository.setMusicEqualizerPreset("Custom")
            settingsRepository.setMusicCustomEqualizer(gains.joinToString(","))
        }
        applyCustomEqualizer(gains)
    }

    fun resetCustomToFlat() {
        val flat = List(5) { 0f }
        uiState.update { it.copy(customEqualizerGains = flat) }
        scope.launch { settingsRepository.setMusicCustomEqualizer(flat.joinToString(",")) }
        applyCustomEqualizer(flat)
    }

    fun setEqualizerPreset(preset: String) {
        scope.launch {
            settingsRepository.setMusicEqualizerPreset(preset)
            uiState.update { it.copy(equalizerPreset = preset) }
            applyEqualizerPreset(preset)
            hapticClick()
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
    }

    fun onCleared() {
        release()
    }
}
