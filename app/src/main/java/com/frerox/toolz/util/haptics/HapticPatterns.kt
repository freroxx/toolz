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

enum class HapticKind { CLICK, TICK, NAVIGATION, LONG_CLICK, SUCCESS, ERROR, FINISH }

// Timings and amplitudes stay paired: index 0 is the leading off phase.
class HapticSpec(
    val kind: HapticKind,
    val timings: List<Long>,
    val amplitudes: List<Int>,
)

// Pure mapping so intensity rules can be unit tested without Android.
object HapticMapping {

    const val MIN_INTENSITY = 0.1f
    const val MAX_INTENSITY = 1.0f
    const val DEFAULT_INTENSITY = 0.5f

    fun coerceIntensity(value: Float): Float =
        if (value.isNaN()) DEFAULT_INTENSITY else value.coerceIn(MIN_INTENSITY, MAX_INTENSITY)

    fun amplitudeFor(intensity: Float, factor: Float = 1f): Int =
        ((coerceIntensity(intensity) * factor).coerceIn(0f, 1f) * 255).toInt().coerceIn(1, 255)

    fun specFor(kind: HapticKind, intensity: Float, hasAmplitudeControl: Boolean): HapticSpec {
        val i = coerceIntensity(intensity)
        return when (kind) {
            HapticKind.CLICK -> single(kind, i, hasAmplitudeControl, factor = 1.0f, ampDuration = 25L, base = 10f, span = 30f)
            HapticKind.TICK -> single(kind, i, hasAmplitudeControl, factor = 0.65f, ampDuration = 12L, base = 6f, span = 12f)
            HapticKind.NAVIGATION -> single(kind, i, hasAmplitudeControl, factor = 0.5f, ampDuration = 15L, base = 8f, span = 14f)
            HapticKind.LONG_CLICK -> single(kind, i, hasAmplitudeControl, factor = 1.0f, ampDuration = 45L, base = 25f, span = 45f)
            HapticKind.SUCCESS -> if (hasAmplitudeControl) {
                HapticSpec(
                    kind,
                    listOf(0L, 25L, 70L, 45L),
                    listOf(0, amplitudeFor(i, 1.0f), 0, amplitudeFor(i, 1.15f)),
                )
            } else {
                HapticSpec(
                    kind,
                    listOf(0L, (15f + 20f * i).toLong(), 60L, (25f + 25f * i).toLong()),
                    listOf(0, 255, 0, 255),
                )
            }
            HapticKind.ERROR -> if (hasAmplitudeControl) {
                HapticSpec(
                    kind,
                    listOf(0L, 40L, 60L, 40L),
                    listOf(0, amplitudeFor(i, 1.0f), 0, amplitudeFor(i, 1.0f)),
                )
            } else {
                val pulse = (25f + 25f * i).toLong()
                HapticSpec(
                    kind,
                    listOf(0L, pulse, 55L, pulse),
                    listOf(0, 255, 0, 255),
                )
            }
            HapticKind.FINISH -> HapticSpec(
                kind,
                listOf(0L, 300L, 100L, 300L, 100L, 600L),
                if (hasAmplitudeControl) {
                    listOf(0, amplitudeFor(i, 1f), 0, amplitudeFor(i, 1f), 0, amplitudeFor(i, 1f))
                } else {
                    listOf(0, 255, 0, 255, 0, 255)
                },
            )
        }
    }

    // Without amplitude control, duration is the only intensity lever.
    private fun single(
        kind: HapticKind,
        intensity: Float,
        hasAmplitudeControl: Boolean,
        factor: Float,
        ampDuration: Long,
        base: Float,
        span: Float,
    ): HapticSpec = if (hasAmplitudeControl) {
        HapticSpec(kind, listOf(0L, ampDuration), listOf(0, amplitudeFor(intensity, factor)))
    } else {
        HapticSpec(kind, listOf(0L, (base + span * intensity).toLong()), listOf(0, 255))
    }
}
