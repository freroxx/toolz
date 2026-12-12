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

package com.frerox.toolz.util.haptics

import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator

// Owns platform dispatch so OEM vibration quirks stay in one place.
class HapticDriver(private val vibrator: Vibrator) {

    fun hasVibrator(): Boolean = try {
        vibrator.hasVibrator()
    } catch (_: Exception) {
        false
    }

    fun hasAmplitudeControl(): Boolean = try {
        vibrator.hasAmplitudeControl()
    } catch (_: Exception) {
        false
    }

    fun pulse(spec: HapticSpec) {
        // Odd indexes are the on phases, so their sum is the legacy fallback length.
        val totalOnMs = if (spec.timings.size > 1) {
            spec.timings.filterIndexed { index, _ -> index % 2 == 1 }.sum().coerceAtLeast(1L)
        } else {
            spec.timings.firstOrNull()?.coerceAtLeast(1L) ?: 20L
        }
        val effect = try {
            buildEffect(spec)
        } catch (_: Exception) {
            null
        }
        if (effect == null) {
            legacyVibrate(totalOnMs)
            return
        }
        try {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect)
        } catch (_: Exception) {
            // Plain first: some HyperOS builds log attribution errors on the attributed call.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_TOUCH)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } catch (_: Exception) {
                    legacyVibrate(totalOnMs)
                }
            } else {
                legacyVibrate(totalOnMs)
            }
        }
    }

    fun cancel() {
        try {
            vibrator.cancel()
        } catch (_: Exception) {
        }
    }

    private fun buildEffect(spec: HapticSpec): VibrationEffect =
        if (spec.timings.size > 2) {
            val timings = spec.timings.toLongArray()
            if (hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, spec.amplitudes.toIntArray(), -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
        } else {
            VibrationEffect.createOneShot(
                spec.timings.getOrElse(1) { 20L }.coerceAtLeast(1L),
                spec.amplitudes.getOrElse(1) { 255 },
            )
        }

    private fun legacyVibrate(durationMs: Long) {
        try {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs)
        } catch (_: Exception) {
        }
    }
}
