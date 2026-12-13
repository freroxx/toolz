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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatsCalculatorTest {

    private fun snap(
        timestampMs: Long,
        level: Int?,
        status: BatteryStatus = BatteryStatus.DISCHARGING,
        currentNowUa: Int? = null,
        currentAverageUa: Int? = null,
        chargeCounterUah: Long? = null,
        capacityMah: Int? = null,
        learnedCapacityMah: Int? = null,
        voltageMv: Int? = 4000,
    ): BatterySnapshot {
        val pluggedMask = if (status == BatteryStatus.CHARGING || status == BatteryStatus.FULL) 1 else 0
        return BatterySnapshot(
            level = level,
            status = status,
            health = BatteryHealth.GOOD,
            pluggedMask = pluggedMask,
            powerSource = BatteryStateMapper.powerSourceForMask(pluggedMask),
            temperatureTenths = 250,
            voltageMv = voltageMv,
            technology = "Li-ion",
            currentNowUa = currentNowUa,
            currentAverageUa = currentAverageUa,
            chargeCounterUah = chargeCounterUah,
            energyCounterNwh = null,
            capacityMah = capacityMah,
            learnedCapacityMah = learnedCapacityMah,
            timestampMs = timestampMs,
        )
    }

    @Test
    fun dischargingDrainPerHourAndSession() {
        val t0 = 1_000_000_000L
        val twoHoursMs = 2L * 60L * 60L * 1000L
        val start = snap(t0, 90)
        val current = snap(t0 + twoHoursMs, 70)
        val samples = listOf(start, current)

        val stats = BatteryStatsCalculator.compute(current, samples)

        assertEquals(10f, stats.drainPerHourPercent!!, 0.001f)
        assertEquals(90, stats.sessionStartLevel)
        assertEquals(120L, stats.sessionDurationMinutes)
        assertNull(stats.chargePerHourPercent)
    }

    @Test
    fun chargingEtaFullNullFromSingleInstantaneousSample() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.CHARGING,
            currentNowUa = 1_000_000,
            chargeCounterUah = 2_500_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, listOf(current))

        // Adjusted expectation: the old implementation returned 150 from the
        // instantaneous current alone. A single sample has no coulomb rate,
        // no smoothed current and no percent slope, so ETA must be null.
        assertNull(stats.etaFullMinutes)
    }

    @Test
    fun dischargingEtaEmptyNullFromSingleInstantaneousSample() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 2_500_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        // Adjusted expectation: the old implementation returned 150 from the
        // instantaneous current alone. A single sample has no trusted rate.
        assertNull(stats.etaEmptyMinutes)
    }

    @Test
    fun estimatedHealthPercentAtFullCharge() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 100,
            status = BatteryStatus.FULL,
            chargeCounterUah = 4_500_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertEquals(90f, stats.estimatedHealthPercent!!, 0.001f)
    }

    @Test
    fun etaFullNullAt100WhileCharging() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 100,
            status = BatteryStatus.CHARGING,
            currentNowUa = 1_000_000,
            chargeCounterUah = 4_000_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertNull(stats.etaFullMinutes)
    }

    @Test
    fun estimatedHealthNullBelowGate() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 100,
            status = BatteryStatus.FULL,
            chargeCounterUah = 50_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertNull(stats.estimatedHealthPercent)
    }

    @Test
    fun averageCurrentWithinSixtyMinutes() {
        val t = 1_000_000_000L
        val minuteMs = 60_000L
        val oldOutsideWindow = snap(
            timestampMs = t - 120L * minuteMs,
            level = 60,
            currentNowUa = -5_000_000,
        )
        val sample1000ma = snap(
            timestampMs = t - 30L * minuteMs,
            level = 55,
            currentNowUa = -1_000_000,
        )
        val current = snap(
            timestampMs = t,
            level = 50,
            currentNowUa = -2_000_000,
        )

        val stats = BatteryStatsCalculator.compute(
            current,
            listOf(oldOutsideWindow, sample1000ma),
        )

        // Median of |now| values 1A and 2A is 1.5A.
        assertEquals(1500, stats.averageCurrentMa)
    }

    @Test
    fun sessionSplitAtChargingStateChange() {
        val t0 = 1_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val chargingOld = snap(t0, 50, status = BatteryStatus.CHARGING)
        val chargingNew = snap(t0 + hourMs, 60, status = BatteryStatus.CHARGING)
        val dischargingStart = snap(t0 + 2L * hourMs, 80, status = BatteryStatus.DISCHARGING)
        val current = snap(t0 + 4L * hourMs, 60, status = BatteryStatus.DISCHARGING)

        val stats = BatteryStatsCalculator.compute(
            current,
            listOf(chargingOld, chargingNew, dischargingStart),
        )

        assertEquals(80, stats.sessionStartLevel)
        assertEquals(120L, stats.sessionDurationMinutes)
        assertEquals(10f, stats.drainPerHourPercent!!, 0.001f)
    }

    @Test
    fun singlePointRatesAreNull() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.DISCHARGING,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertNull(stats.drainPerHourPercent)
        assertNull(stats.chargePerHourPercent)
        assertNull(stats.averageCurrentMa)
        assertNull(stats.etaFullMinutes)
        assertNull(stats.etaEmptyMinutes)
        assertNull(stats.estimatedHealthPercent)
        assertNull(stats.sessionDurationMinutes)
        assertEquals(50, stats.sessionStartLevel)
    }

    @Test
    fun etaFullNullWhenNotCharging() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 2_500_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertNull(stats.etaFullMinutes)
    }

    @Test
    fun etaFullNullWhenFull() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 100,
            status = BatteryStatus.FULL,
            currentNowUa = 1_000_000,
            chargeCounterUah = 5_000_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertNull(stats.etaFullMinutes)
    }

    @Test
    fun powerWattsFromCurrentAndVoltage() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            currentNowUa = -1_800_000,
            voltageMv = 4000,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertEquals(7.2f, stats.powerWatts!!, 0.001f)
    }

    @Test
    fun powerWattsNullWhenVoltageNull() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            currentNowUa = -1_800_000,
            voltageMv = null,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertNull(stats.powerWatts)
    }

    @Test
    fun chargingChargePerHour() {
        val t0 = 1_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val start = snap(t0, 40, status = BatteryStatus.CHARGING)
        val current = snap(t0 + hourMs, 60, status = BatteryStatus.CHARGING)

        val stats = BatteryStatsCalculator.compute(current, listOf(start))

        assertEquals(20f, stats.chargePerHourPercent!!, 0.001f)
        assertEquals(40, stats.sessionStartLevel)
        assertEquals(60L, stats.sessionDurationMinutes)
    }

    @Test
    fun noisyCurrentImmunityUsesCoulombRate() {
        val t0 = 1_000_000_000L
        val minuteMs = 60_000L
        val samples = listOf(
            snap(
                timestampMs = t0,
                level = 40,
                status = BatteryStatus.CHARGING,
                currentNowUa = 0,
                chargeCounterUah = 1_000_000L,
                capacityMah = 5000,
            ),
            snap(
                timestampMs = t0 + 15L * minuteMs,
                level = 45,
                status = BatteryStatus.CHARGING,
                currentNowUa = 5_000_000,
                chargeCounterUah = 1_500_000L,
                capacityMah = 5000,
            ),
            snap(
                timestampMs = t0 + 30L * minuteMs,
                level = 50,
                status = BatteryStatus.CHARGING,
                currentNowUa = -2_000_000,
                chargeCounterUah = 2_000_000L,
                capacityMah = 5000,
            ),
            snap(
                timestampMs = t0 + 45L * minuteMs,
                level = 55,
                status = BatteryStatus.CHARGING,
                currentNowUa = 4_000_000,
                chargeCounterUah = 2_500_000L,
                capacityMah = 5000,
            ),
        )
        val current = snap(
            timestampMs = t0 + 60L * minuteMs,
            level = 60,
            status = BatteryStatus.CHARGING,
            currentNowUa = 0,
            chargeCounterUah = 3_000_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, samples + current)

        // Coulomb rate: 2000 mAh over 60 min = 2000 mA.
        // Remaining: 5000 - 3000 = 2000 mAh, so ETA = 60 min.
        assertEquals(60, stats.etaFullMinutes)
        // Median |now| of [0, 5, 2, 4, 0] A is 2 A (the mean would be 2.2 A).
        assertEquals(2000, stats.averageCurrentMa)
    }

    @Test
    fun taperEtaUsesRecentCoulombWindow() {
        val t0 = 1_000_000_000L
        val minuteMs = 60_000L
        val start = snap(
            timestampMs = t0,
            level = 70,
            status = BatteryStatus.CHARGING,
            currentNowUa = 2_000_000,
            chargeCounterUah = 3_000_000L,
            capacityMah = 5000,
        )
        val middle = snap(
            timestampMs = t0 + 30L * minuteMs,
            level = 88,
            status = BatteryStatus.CHARGING,
            currentNowUa = 1_000_000,
            chargeCounterUah = 4_200_000L,
            capacityMah = 5000,
        )
        val current = snap(
            timestampMs = t0 + 60L * minuteMs,
            level = 96,
            status = BatteryStatus.CHARGING,
            currentNowUa = 400_000,
            chargeCounterUah = 4_800_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, listOf(start, middle, current))

        // 60-min coulomb rate: (4800 - 3000) mAh / 1 h = 1800 mA.
        // Remaining 200 mAh / 1800 mA = 6.67 min -> 7. The tapered
        // instantaneous 400 mA alone would have given 30 min.
        assertEquals(7, stats.etaFullMinutes)
        assertTrue(stats.etaFullMinutes!! < 15)
    }

    @Test
    fun insufficientDataGivesNullEtasAndRates() {
        val t0 = 1_000_000_000L
        val minuteMs = 60_000L

        val singleCharging = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.CHARGING,
            currentNowUa = 1_000_000,
            chargeCounterUah = 2_500_000L,
            capacityMah = 5000,
        )
        val chargingStats = BatteryStatsCalculator.compute(singleCharging, listOf(singleCharging))
        assertNull(chargingStats.etaFullMinutes)
        assertNull(chargingStats.etaEmptyMinutes)
        assertNull(chargingStats.chargePerHourPercent)
        assertNull(chargingStats.drainPerHourPercent)

        val singleDischarging = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 2_500_000L,
            capacityMah = 5000,
        )
        val dischargingStats = BatteryStatsCalculator.compute(singleDischarging, emptyList())
        assertNull(dischargingStats.etaEmptyMinutes)
        assertNull(dischargingStats.drainPerHourPercent)

        val shortStart = snap(
            timestampMs = t0,
            level = 50,
            status = BatteryStatus.CHARGING,
            currentNowUa = 1_000_000,
            chargeCounterUah = 2_000_000L,
            capacityMah = 5000,
        )
        val shortCurrent = snap(
            timestampMs = t0 + 5L * minuteMs,
            level = 51,
            status = BatteryStatus.CHARGING,
            currentNowUa = 1_000_000,
            chargeCounterUah = 2_100_000L,
            capacityMah = 5000,
        )
        val shortStats = BatteryStatsCalculator.compute(shortCurrent, listOf(shortStart))
        assertNull(shortStats.etaFullMinutes)
        assertNull(shortStats.chargePerHourPercent)

        val shortDischargeStart = snap(
            timestampMs = t0,
            level = 52,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 2_600_000L,
            capacityMah = 5000,
        )
        val shortDischargeCurrent = snap(
            timestampMs = t0 + 5L * minuteMs,
            level = 50,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 2_500_000L,
            capacityMah = 5000,
        )
        val shortDischargeStats = BatteryStatsCalculator.compute(
            shortDischargeCurrent,
            listOf(shortDischargeStart),
        )
        assertNull(shortDischargeStats.etaEmptyMinutes)
        assertNull(shortDischargeStats.drainPerHourPercent)
    }

    @Test
    fun frozenCounterFallsBackToPercentSlope() {
        val t0 = 1_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val start = snap(
            timestampMs = t0,
            level = 60,
            status = BatteryStatus.CHARGING,
            chargeCounterUah = 2_500_000L,
        )
        val current = snap(
            timestampMs = t0 + hourMs,
            level = 64,
            status = BatteryStatus.CHARGING,
            chargeCounterUah = 2_500_000L,
        )

        val stats = BatteryStatsCalculator.compute(current, listOf(start, current))

        // Counter delta is zero, so coulomb rate is null. Level slope is
        // +4%/h, so ETA = (100 - 64) / 4 * 60 = 540 min.
        assertEquals(4f, stats.chargePerHourPercent!!, 0.001f)
        assertEquals(540, stats.etaFullMinutes)
    }

    @Test
    fun dischargingCoulombEtaEmpty() {
        val t0 = 1_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val start = snap(
            timestampMs = t0,
            level = 60,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 3_000_000L,
            capacityMah = 5000,
        )
        val current = snap(
            timestampMs = t0 + hourMs,
            level = 40,
            status = BatteryStatus.DISCHARGING,
            currentNowUa = -1_000_000,
            chargeCounterUah = 2_000_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(current, listOf(start, current))

        // Coulomb rate: 1000 mAh over 60 min = 1000 mA.
        // Remaining charge 2000 mAh, so ETA empty = 120 min.
        assertEquals(120, stats.etaEmptyMinutes)
        assertEquals(20f, stats.drainPerHourPercent!!, 0.001f)
    }

    @Test
    fun sessionBreakDoesNotMixChargingAndDischargingCounters() {
        val t0 = 1_000_000_000L
        val minuteMs = 60_000L
        val chargingStart = snap(
            timestampMs = t0,
            level = 20,
            status = BatteryStatus.CHARGING,
            chargeCounterUah = 1_000_000L,
            capacityMah = 5000,
        )
        val chargingEnd = snap(
            timestampMs = t0 + 60L * minuteMs,
            level = 80,
            status = BatteryStatus.CHARGING,
            chargeCounterUah = 4_000_000L,
            capacityMah = 5000,
        )
        val dischargingStart = snap(
            timestampMs = t0 + 75L * minuteMs,
            level = 76,
            status = BatteryStatus.DISCHARGING,
            chargeCounterUah = 3_800_000L,
            capacityMah = 5000,
        )
        val current = snap(
            timestampMs = t0 + 90L * minuteMs,
            level = 70,
            status = BatteryStatus.DISCHARGING,
            chargeCounterUah = 3_500_000L,
            capacityMah = 5000,
        )

        val stats = BatteryStatsCalculator.compute(
            current,
            listOf(chargingStart, chargingEnd, dischargingStart),
        )

        // Session-only coulomb rate: (3800 - 3500) mAh over 15 min = 1200 mA.
        // Remaining 3500 mAh / 1200 mA = 175 min. Mixing in the charging
        // sample at +60 min would give 500 mAh over 30 min = 1000 mA -> 210.
        assertEquals(76, stats.sessionStartLevel)
        assertEquals(175, stats.etaEmptyMinutes)
        // The 15-min discharge segment is below the 20-min percent-slope gate.
        assertNull(stats.drainPerHourPercent)
    }

    @Test
    fun learnedCapacityEtaWithoutDesignCapacity() {
        val t0 = 1_000_000_000L
        val hourMs = 60L * 60L * 1000L
        val start = snap(
            timestampMs = t0,
            level = 30,
            status = BatteryStatus.CHARGING,
            chargeCounterUah = 1_200_000L,
            capacityMah = null,
            learnedCapacityMah = 4800,
        )
        val current = snap(
            timestampMs = t0 + hourMs,
            level = 50,
            status = BatteryStatus.CHARGING,
            chargeCounterUah = 2_400_000L,
            capacityMah = null,
            learnedCapacityMah = 4800,
        )

        val stats = BatteryStatsCalculator.compute(current, listOf(start, current))

        // Remaining: 4800 - 2400 = 2400 mAh. Coulomb rate:
        // (2400 - 1200) mAh over 60 min = 1200 mA. ETA = 120 min.
        assertEquals(120, stats.etaFullMinutes)
    }

    @Test
    fun healthFromLearnedCapacityBelowFullGate() {
        val t0 = 1_000_000_000L
        val current = snap(
            timestampMs = t0,
            level = 50,
            capacityMah = 5000,
            learnedCapacityMah = 4500,
        )

        val stats = BatteryStatsCalculator.compute(current, emptyList())

        assertEquals(90f, stats.estimatedHealthPercent!!, 0.001f)
    }

    @Test
    fun averageCurrentPrefersMeanOfCurrentAverage() {
        val t = 1_000_000_000L
        val minuteMs = 60_000L
        val earlier = snap(
            timestampMs = t - 30L * minuteMs,
            level = 55,
            currentNowUa = -5_000_000,
            currentAverageUa = -1_000_000,
        )
        val current = snap(
            timestampMs = t,
            level = 50,
            currentNowUa = 0,
            currentAverageUa = -3_000_000,
        )

        val stats = BatteryStatsCalculator.compute(current, listOf(earlier))

        // Mean of |currentAverage|: (1A + 3A) / 2 = 2A.
        // The wild currentNow values must not be used here.
        assertEquals(2000, stats.averageCurrentMa)
    }
}
