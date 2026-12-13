/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * this program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.data.battery

import kotlin.math.abs
import kotlin.math.roundToInt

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
    private const val WINDOW_60_MIN_MS = 60L * 60L * 1000L
    private const val WINDOW_120_MIN_MS = 120L * 60L * 60L * 1000L
    private const val MIN_COULOMB_SPAN_MS = 10L * 60L * 1000L
    private const val MIN_PERCENT_SPAN_MS = 20L * 60L * 1000L
    private const val MIN_SMOOTHED_SPAN_MS = 10L * 60L * 1000L
    private const val MIN_PERCENT_DELTA = 2
    private const val MIN_CURRENT_UA = 50_000L

    fun compute(current: BatterySnapshot, samplesAsc: List<BatterySnapshot>): BatteryStats {
        // History up to current, deduplicated against current itself.
        val history = samplesAsc
            .filter { it.timestampMs <= current.timestampMs && it.timestampMs < current.timestampMs }
            .sortedBy { it.timestampMs }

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

        val coulombRateUa = coulombRateUa(session, current)
        val percentSlopePerHour = percentSlopePerHour(session, current)
        val smoothedCurrentUa = smoothedCurrentUa(session, current)

        val drainPerHourPercent = if (
            !current.isCharging && percentSlopePerHour != null && percentSlopePerHour < 0f
        ) {
            -percentSlopePerHour
        } else {
            null
        }

        val chargePerHourPercent = if (
            current.isCharging && percentSlopePerHour != null && percentSlopePerHour > 0f
        ) {
            percentSlopePerHour
        } else {
            null
        }

        val averageCurrentMa = run {
            val windowPoints = session.filter {
                it.timestampMs >= current.timestampMs - WINDOW_60_MIN_MS &&
                    it.timestampMs <= current.timestampMs
            }
            val averageValues = windowPoints.mapNotNull { it.currentAverageUa }
            if (averageValues.size >= 2) {
                val meanUa = averageValues.sumOf { abs(it.toLong()) }.toDouble() / averageValues.size
                (meanUa / 1000.0).roundToInt()
            } else {
                val nowValues = windowPoints.mapNotNull { it.currentNowUa }
                if (nowValues.size >= 2) {
                    (medianAbsUa(nowValues).toDouble() / 1000.0).roundToInt()
                } else {
                    // A single reading is not an average.
                    null
                }
            }
        }

        val etaFullMinutes = computeEtaFull(
            current = current,
            coulombRateUa = coulombRateUa,
            percentSlopePerHour = percentSlopePerHour,
            smoothedCurrentUa = smoothedCurrentUa,
        )
        val etaEmptyMinutes = computeEtaEmpty(
            current = current,
            coulombRateUa = coulombRateUa,
            percentSlopePerHour = percentSlopePerHour,
            smoothedCurrentUa = smoothedCurrentUa,
        )

        val estimatedHealthPercent = run {
            val level = current.level
            val chargeCounter = current.chargeCounterUah
            val capacity = current.capacityMah
            val learnedCapacity = current.learnedCapacityMah

            val learnedHealth = if (learnedCapacity != null && capacity != null && capacity > 0) {
                val ratio = learnedCapacity.toFloat() / capacity
                if (ratio in 0.5f..1.15f) {
                    (ratio * 100f).coerceIn(50f, 115f)
                } else {
                    null
                }
            } else {
                null
            }

            if (learnedHealth != null) {
                learnedHealth
            } else if (level != null && level >= 99 && chargeCounter != null && capacity != null && capacity > 0) {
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

    private fun coulombRateUa(session: List<BatterySnapshot>, current: BatterySnapshot): Double? {
        val counterPoints = session.filter { it.chargeCounterUah != null }
        for (windowMs in listOf(WINDOW_60_MIN_MS, WINDOW_120_MIN_MS)) {
            val windowPoints = counterPoints.filter {
                it.timestampMs >= current.timestampMs - windowMs
            }
            if (windowPoints.size < 2) continue
            val first = windowPoints.first()
            val last = windowPoints.last()
            val spanMs = last.timestampMs - first.timestampMs
            if (spanMs < MIN_COULOMB_SPAN_MS) continue

            val deltaUah = last.chargeCounterUah!! - first.chargeCounterUah!!
            val validDelta = if (current.isCharging) deltaUah > 0 else deltaUah < 0
            if (!validDelta) return null

            val deltaSeconds = spanMs / 1000.0
            return deltaUah * 3600.0 / deltaSeconds
        }
        return null
    }

    private fun percentSlopePerHour(session: List<BatterySnapshot>, current: BatterySnapshot): Float? {
        val levelPoints = session.filter { it.level != null }
        for (windowMs in listOf(WINDOW_60_MIN_MS, WINDOW_120_MIN_MS)) {
            val windowPoints = levelPoints.filter {
                it.timestampMs >= current.timestampMs - windowMs
            }
            if (windowPoints.size < 2) continue
            val first = windowPoints.first()
            val last = windowPoints.last()
            val spanMs = last.timestampMs - first.timestampMs
            if (spanMs < MIN_PERCENT_SPAN_MS) continue

            val deltaLevel = last.level!! - first.level!!
            if (abs(deltaLevel) < MIN_PERCENT_DELTA) continue

            val spanHours = spanMs / 3_600_000.0
            return (deltaLevel / spanHours).toFloat()
        }
        return null
    }

    private fun smoothedCurrentUa(session: List<BatterySnapshot>, current: BatterySnapshot): Long? {
        current.currentAverageUa?.let { return abs(it.toLong()) }

        val nowPoints = session.filter {
            it.timestampMs >= current.timestampMs - WINDOW_60_MIN_MS &&
                it.timestampMs <= current.timestampMs &&
                it.currentNowUa != null
        }
        if (nowPoints.size < 2) return null
        val spanMs = nowPoints.last().timestampMs - nowPoints.first().timestampMs
        if (spanMs < MIN_SMOOTHED_SPAN_MS) return null

        return medianAbsUa(nowPoints.mapNotNull { it.currentNowUa })
    }

    private fun medianAbsUa(values: List<Int>): Long {
        val sorted = values.map { abs(it.toLong()) }.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            (sorted[middle - 1] + sorted[middle]) / 2L
        }
    }

    private fun etaCapacityMah(current: BatterySnapshot): Int? =
        current.capacityMah?.takeIf { it > 0 }
            ?: current.learnedCapacityMah?.takeIf { it > 0 }

    private fun computeEtaFull(
        current: BatterySnapshot,
        coulombRateUa: Double?,
        percentSlopePerHour: Float?,
        smoothedCurrentUa: Long?,
    ): Int? {
        val level = current.level ?: return null
        if (level >= 100 || !current.isCharging || current.isFull) return null

        val etaCapacityMah = etaCapacityMah(current)
        val chargeCounter = current.chargeCounterUah

        val remainingUah: Long? = when {
            etaCapacityMah != null && chargeCounter != null ->
                (etaCapacityMah * 1000L - chargeCounter).coerceAtLeast(0L)
            etaCapacityMah != null ->
                ((100 - level) / 100f * (etaCapacityMah * 1000f)).toLong()
            else -> null
        }

        if (remainingUah != null && remainingUah <= 0L) return 0

        val coulombPositive = coulombRateUa?.takeIf { it > 0 }
        if (remainingUah != null && coulombPositive != null) {
            return (remainingUah / coulombPositive * 60.0).roundToInt().coerceIn(0, 2880)
        }

        if (remainingUah != null && smoothedCurrentUa != null && smoothedCurrentUa >= MIN_CURRENT_UA) {
            return (remainingUah * 60.0 / smoothedCurrentUa.toDouble()).roundToInt().coerceIn(0, 2880)
        }

        if (percentSlopePerHour != null && percentSlopePerHour > 0f) {
            return (((100 - level) / percentSlopePerHour) * 60f).roundToInt().coerceIn(0, 2880)
        }

        return null
    }

    private fun computeEtaEmpty(
        current: BatterySnapshot,
        coulombRateUa: Double?,
        percentSlopePerHour: Float?,
        smoothedCurrentUa: Long?,
    ): Int? {
        val level = current.level ?: return null
        if (current.status != BatteryStatus.DISCHARGING) return null

        val etaCapacityMah = etaCapacityMah(current)
        val chargeCounter = current.chargeCounterUah

        val remainingUah: Long? = when {
            chargeCounter != null -> chargeCounter
            etaCapacityMah != null -> (etaCapacityMah * 1000L * level / 100L)
            else -> null
        }

        if (remainingUah != null && remainingUah <= 0L) return 0

        val coulombAbsolute = coulombRateUa?.takeIf { it < 0 }?.let { abs(it) }
        if (remainingUah != null && coulombAbsolute != null) {
            return (remainingUah / coulombAbsolute * 60.0).roundToInt().coerceIn(0, 10080)
        }

        if (remainingUah != null && smoothedCurrentUa != null && smoothedCurrentUa >= MIN_CURRENT_UA) {
            return (remainingUah * 60.0 / smoothedCurrentUa.toDouble()).roundToInt().coerceIn(0, 10080)
        }

        if (percentSlopePerHour != null && percentSlopePerHour < 0f) {
            return ((level / -percentSlopePerHour) * 60f).roundToInt().coerceIn(0, 10080)
        }

        return null
    }
}
