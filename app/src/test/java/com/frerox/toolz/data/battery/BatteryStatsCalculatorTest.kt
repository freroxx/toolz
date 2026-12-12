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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatteryStatsCalculatorTest {

    private fun snap(
        timestampMs: Long,
        level: Int?,
        status: BatteryStatus = BatteryStatus.DISCHARGING,
        currentNowUa: Int? = null,
        chargeCounterUah: Long? = null,
        capacityMah: Int? = null,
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
            currentAverageUa = null,
            chargeCounterUah = chargeCounterUah,
            energyCounterNwh = null,
            capacityMah = capacityMah,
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
    fun chargingEtaFullFromChargeCounterAndCurrent() {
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

        // Remaining 2500 mAh at 1000 mA = 2.5 h = 150 min.
        assertEquals(150, stats.etaFullMinutes)
    }

    @Test
    fun dischargingEtaEmptyFromChargeCounterAndCurrent() {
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

        assertEquals(150, stats.etaEmptyMinutes)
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
}
