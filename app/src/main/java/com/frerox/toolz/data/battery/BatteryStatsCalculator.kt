/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.data.battery

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class BatteryStats(
    val drainPerHourPercent: Float?,
    val chargePerHourPercent: Float?,
    val averageCurrentMa: Int?,
    val powerWatts: Float?,
    val etaFullMinutes: Int?,
    val etaEmptyMinutes: Int?,
    val estimatedHealthPercent: Float?,
    val sessionDurationMinutes: Long?,
    val sessionStartLevel: Int?,
)

object BatteryStatsCalculator {

    private const val MAX_SESSION_GAP_MS = 6L * 60L * 60L * 1000L
    private const val MIN_RATE_DURATION_MINUTES = 15L
    private const val AVERAGE_WINDOW_MS = 60L * 60L * 1000L
    private const val MIN_CURRENT_UA = 50_000

    fun compute(current: BatterySnapshot, samplesAsc: List<BatterySnapshot>): BatteryStats {
        // History up to current, deduplicated against current itself.
        val history = samplesAsc
            .filter { it.timestampMs <= current.timestampMs && it.timestampMs < current.timestampMs }
            .sortedBy { it.timestampMs }

        val allPoints = history + current

        // Session: walk newest backwards while charging state matches current,
        // stopping at the first differing sample or a gap over 6h.
        val sessionReversed = mutableListOf<BatterySnapshot>()
        var previousTimestampMs = current.timestampMs
        for (sample in history.asReversed()) {
            if (sample.isCharging != current.isCharging) break
            if (previousTimestampMs - sample.timestampMs > MAX_SESSION_GAP_MS) break
            sessionReversed.add(sample)
            previousTimestampMs = sample.timestampMs
        }
        val session = sessionReversed.asReversed() + current

        val sessionStartLevel = session.firstOrNull()?.level
        val firstTimestampMs = session.firstOrNull()?.timestampMs ?: current.timestampMs
        val sessionDurationMinutes = ((current.timestampMs - firstTimestampMs) / 60_000L)
            .takeIf { it >= 1L }

        val durationForRate = sessionDurationMinutes?.takeIf { it >= MIN_RATE_DURATION_MINUTES }
        val startLevel = sessionStartLevel
        val currentLevel = current.level

        val drainPerHourPercent = if (
            !current.isCharging &&
            durationForRate != null &&
            startLevel != null &&
            currentLevel != null
        ) {
            val drop = (startLevel - currentLevel).toFloat()
            if (drop > 0f) drop / (durationForRate / 60f) else null
        } else {
            null
        }

        val chargePerHourPercent = if (
            current.isCharging &&
            durationForRate != null &&
            startLevel != null &&
            currentLevel != null
        ) {
            val gain = (currentLevel - startLevel).toFloat()
            if (gain > 0f) gain / (durationForRate / 60f) else null
        } else {
            null
        }

        val averageCurrentMa = run {
            val windowStartMs = current.timestampMs - AVERAGE_WINDOW_MS
            val values = allPoints
                .filter { it.timestampMs >= windowStartMs && it.timestampMs <= current.timestampMs }
                .mapNotNull { it.currentNowUa }
            if (values.size < 2) {
                // A single instantaneous reading is not an average.
                null
            } else {
                val meanUa = values.sumOf { abs(it.toLong()) }.toDouble() / values.size
                (meanUa / 1000.0).roundToInt()
            }
        }

        val etaFullMinutes = computeEtaFull(current, chargePerHourPercent)
        val etaEmptyMinutes = computeEtaEmpty(current, drainPerHourPercent)

        val estimatedHealthPercent = run {
            val level = current.level
            val chargeCounter = current.chargeCounterUah
            val capacity = current.capacityMah
            if (level != null && level >= 99 && chargeCounter != null && capacity != null && capacity > 0) {
                val ratio = chargeCounter / (capacity * 1000f)
                if (ratio in 0.5f..1.15f) {
                    (ratio * 100f).coerceIn(50f, 115f)
                } else {
                    null
                }
            } else {
                null
            }
        }

        val powerWatts = run {
            val currentNowUa = current.currentNowUa
            val voltageMv = current.voltageMv
            if (currentNowUa != null && currentNowUa != 0 && voltageMv != null && voltageMv > 0) {
                (abs(currentNowUa.toLong()) / 1_000_000.0 * (voltageMv / 1000.0)).toFloat()
            } else {
                null
            }
        }

        return BatteryStats(
            drainPerHourPercent = drainPerHourPercent,
            chargePerHourPercent = chargePerHourPercent,
            averageCurrentMa = averageCurrentMa,
            powerWatts = powerWatts,
            etaFullMinutes = etaFullMinutes,
            etaEmptyMinutes = etaEmptyMinutes,
            estimatedHealthPercent = estimatedHealthPercent,
            sessionDurationMinutes = sessionDurationMinutes,
            sessionStartLevel = sessionStartLevel,
        )
    }

    private fun computeEtaFull(current: BatterySnapshot, chargePerHourPercent: Float?): Int? {
        val level = current.level ?: return null
        if (level >= 100 || !current.isCharging || current.isFull) return null

        val capacity = current.capacityMah?.takeIf { it > 0 }
        val chargeCounter = current.chargeCounterUah

        val remainingUah: Long? = when {
            chargeCounter != null && capacity != null ->
                (capacity * 1000L - chargeCounter).coerceAtLeast(0L)
            capacity != null ->
                ((100 - level) / 100f * (capacity * 1000f)).toLong()
            else -> null
        }

        if (remainingUah != null && remainingUah <= 0L) return 0

        val rateUa: Long? = run {
            val nowUa = current.currentNowUa
            val absNow = nowUa?.let { abs(it.toLong()) }
            when {
                absNow != null && absNow >= MIN_CURRENT_UA -> absNow
                chargePerHourPercent != null && capacity != null ->
                    (chargePerHourPercent * capacity / 100f * 1000f).roundToLong()
                else -> null
            }
        }

        if (remainingUah != null && rateUa != null && rateUa > 0L) {
            return (remainingUah * 60.0 / rateUa.toDouble()).roundToInt().coerceIn(0, 2880)
        }

        if (chargePerHourPercent != null && chargePerHourPercent > 0f) {
            return (((100 - level) / chargePerHourPercent) * 60f).roundToInt().coerceIn(0, 2880)
        }

        return null
    }

    private fun computeEtaEmpty(current: BatterySnapshot, drainPerHourPercent: Float?): Int? {
        val level = current.level ?: return null
        if (current.status != BatteryStatus.DISCHARGING) return null

        val capacity = current.capacityMah?.takeIf { it > 0 }
        val chargeCounter = current.chargeCounterUah

        val remainingUah: Long? = when {
            chargeCounter != null -> chargeCounter
            capacity != null -> (level / 100f * (capacity * 1000f)).toLong()
            else -> null
        }

        if (remainingUah != null && remainingUah <= 0L) return 0

        val rateUa: Long? = run {
            val nowUa = current.currentNowUa
            val absNow = nowUa?.let { abs(it.toLong()) }
            when {
                absNow != null && absNow >= MIN_CURRENT_UA -> absNow
                drainPerHourPercent != null && capacity != null ->
                    (drainPerHourPercent * capacity / 100f * 1000f).roundToLong()
                else -> null
            }
        }

        if (remainingUah != null && rateUa != null && rateUa > 0L) {
            return (remainingUah * 60.0 / rateUa.toDouble()).roundToInt().coerceIn(0, 10080)
        }

        if (drainPerHourPercent != null && drainPerHourPercent > 0f) {
            return ((level / drainPerHourPercent) * 60f).roundToInt().coerceIn(0, 10080)
        }

        return null
    }
}
