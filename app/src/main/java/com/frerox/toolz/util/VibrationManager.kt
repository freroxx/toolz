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

package com.frerox.toolz.util

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.haptics.HapticDriver
import com.frerox.toolz.util.haptics.HapticKind
import com.frerox.toolz.util.haptics.HapticMapping
import com.frerox.toolz.util.haptics.HapticSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VibrationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
            ?: @Suppress("DEPRECATION")
            (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private val driver = HapticDriver(vibrator)

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    val hapticEnabled: StateFlow<Boolean> = settingsRepository.hapticFeedback
        .stateIn(scope, SharingStarted.Eagerly, true)

    val hapticIntensity: StateFlow<Float> = settingsRepository.hapticIntensity
        .stateIn(scope, SharingStarted.Eagerly, 0.5f)

    // Cached: capability does not change at runtime, and probing per tap is wasteful.
    private val amplitudeCapable by lazy { driver.hasAmplitudeControl() }

    fun hasAmplitudeControl(): Boolean = amplitudeCapable

    fun hasVibrator(): Boolean = driver.hasVibrator()

    private fun play(kind: HapticKind, intensityOverride: Float? = null) {
        if (!hapticEnabled.value) return
        if (!driver.hasVibrator()) return
        driver.pulse(
            HapticMapping.specFor(
                kind,
                intensityOverride ?: hapticIntensity.value,
                amplitudeCapable,
            )
        )
    }

    fun play(kind: HapticKind) = play(kind, null)

    // Explicit intensity for tuner previews, ignoring the persisted value.
    fun preview(kind: HapticKind, intensity: Float) = play(kind, intensity)

    fun vibrateClick() = play(HapticKind.CLICK)

    fun vibrateTick() = play(HapticKind.TICK)

    fun vibrateLongClick() = play(HapticKind.LONG_CLICK)

    fun vibrateSuccess() = play(HapticKind.SUCCESS)

    fun vibrateError() = play(HapticKind.ERROR)

    fun vibrateNavigation() = play(HapticKind.NAVIGATION)

    fun vibrateClickAt(intensity: Float) = preview(HapticKind.CLICK, intensity)

    fun vibrateTickAt(intensity: Float) = preview(HapticKind.TICK, intensity)

    fun vibrate(durationMs: Long = 20L) {
        if (!hapticEnabled.value) return
        val d = durationMs.coerceIn(1L, 10_000L)
        driver.pulse(
            HapticSpec(
                HapticKind.CLICK,
                listOf(0L, d),
                listOf(0, HapticMapping.amplitudeFor(hapticIntensity.value)),
            )
        )
    }

    fun cancel() = driver.cancel()
}
