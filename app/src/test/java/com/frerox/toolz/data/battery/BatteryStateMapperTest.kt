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

class BatteryStateMapperTest {

    private fun raw(
        levelRaw: Int = 50,
        scaleRaw: Int = 100,
        statusInt: Int = 3,
        healthInt: Int = 2,
        pluggedMask: Int = 0,
        temperatureTenths: Int = 250,
        voltageMv: Int = 4000,
        technology: String? = "Li-ion",
        currentNowUaRaw: Int = -500_000,
        currentAverageUaRaw: Int = -450_000,
        chargeCounterUahRaw: Int = 2_500_000,
        energyCounterNwhRaw: Long = 10_000_000L,
        capacityMah: Int? = 5000,
    ): BatteryRawInput = BatteryRawInput(
        levelRaw = levelRaw,
        scaleRaw = scaleRaw,
        statusInt = statusInt,
        healthInt = healthInt,
        pluggedMask = pluggedMask,
        temperatureTenths = temperatureTenths,
        voltageMv = voltageMv,
        technology = technology,
        currentNowUaRaw = currentNowUaRaw,
        currentAverageUaRaw = currentAverageUaRaw,
        chargeCounterUahRaw = chargeCounterUahRaw,
        energyCounterNwhRaw = energyCounterNwhRaw,
        capacityMah = capacityMah,
    )

    @Test
    fun levelMath() {
        assertEquals(50, BatteryStateMapper.fromRaw(raw(levelRaw = 50, scaleRaw = 100), 0L).level)
        assertEquals(33, BatteryStateMapper.fromRaw(raw(levelRaw = 1, scaleRaw = 3), 0L).level)
    }

    @Test
    fun levelNullForInvalidScaleOrLevel() {
        assertNull(BatteryStateMapper.fromRaw(raw(scaleRaw = 0), 0L).level)
        assertNull(BatteryStateMapper.fromRaw(raw(scaleRaw = -1), 0L).level)
        assertNull(BatteryStateMapper.fromRaw(raw(levelRaw = -1), 0L).level)
    }

    @Test
    fun powerSourceBitmask() {
        assertEquals(PowerSource.BATTERY, BatteryStateMapper.fromRaw(raw(pluggedMask = 0), 0L).powerSource)
        assertEquals(PowerSource.AC, BatteryStateMapper.fromRaw(raw(pluggedMask = 1), 0L).powerSource)
        assertEquals(PowerSource.USB, BatteryStateMapper.fromRaw(raw(pluggedMask = 2), 0L).powerSource)
        assertEquals(PowerSource.WIRELESS, BatteryStateMapper.fromRaw(raw(pluggedMask = 4), 0L).powerSource)
        assertEquals(PowerSource.DOCK, BatteryStateMapper.fromRaw(raw(pluggedMask = 8), 0L).powerSource)
        assertEquals(PowerSource.AC, BatteryStateMapper.fromRaw(raw(pluggedMask = 3), 0L).powerSource)
        assertEquals(PowerSource.WIRELESS, BatteryStateMapper.fromRaw(raw(pluggedMask = 5), 0L).powerSource)
        assertEquals(PowerSource.BATTERY, BatteryStateMapper.powerSourceForMask(0))
        assertEquals(PowerSource.AC, BatteryStateMapper.powerSourceForMask(1))
    }

    @Test
    fun healthLiterals() {
        assertEquals(
            BatteryHealth.COLD,
            BatteryStateMapper.fromRaw(raw(healthInt = 7), 0L).health,
        )
        assertEquals(
            BatteryHealth.UNKNOWN,
            BatteryStateMapper.fromRaw(raw(healthInt = 99), 0L).health,
        )
        assertEquals(
            BatteryHealth.GOOD,
            BatteryStateMapper.fromRaw(raw(healthInt = 2), 0L).health,
        )
    }

    @Test
    fun statusLiterals() {
        assertEquals(BatteryStatus.CHARGING, BatteryStateMapper.fromRaw(raw(statusInt = 2), 0L).status)
        assertEquals(BatteryStatus.FULL, BatteryStateMapper.fromRaw(raw(statusInt = 5), 0L).status)
        assertEquals(BatteryStatus.DISCHARGING, BatteryStateMapper.fromRaw(raw(statusInt = 3), 0L).status)
        assertEquals(BatteryStatus.NOT_CHARGING, BatteryStateMapper.fromRaw(raw(statusInt = 4), 0L).status)
        assertEquals(BatteryStatus.UNKNOWN, BatteryStateMapper.fromRaw(raw(statusInt = 99), 0L).status)
    }

    @Test
    fun sentinelsBecomeNull() {
        val snapshot = BatteryStateMapper.fromRaw(
            raw(
                currentNowUaRaw = Int.MIN_VALUE,
                currentAverageUaRaw = Int.MIN_VALUE,
                chargeCounterUahRaw = -5,
                energyCounterNwhRaw = Long.MIN_VALUE,
                capacityMah = 0,
            ),
            0L,
        )
        assertNull(snapshot.currentNowUa)
        assertNull(snapshot.currentAverageUa)
        assertNull(snapshot.chargeCounterUah)
        assertNull(snapshot.energyCounterNwh)
        assertNull(snapshot.capacityMah)
    }

    @Test
    fun capacityKeptWhenPositive() {
        assertEquals(
            5000,
            BatteryStateMapper.fromRaw(raw(capacityMah = 5000), 0L).capacityMah,
        )
    }

    @Test
    fun currentSignNormalizedByStatus() {
        assertEquals(
            -900_000,
            BatteryStateMapper.fromRaw(
                raw(statusInt = 3, currentNowUaRaw = 900_000),
                0L,
            ).currentNowUa,
        )
        assertEquals(
            900_000,
            BatteryStateMapper.fromRaw(
                raw(statusInt = 2, currentNowUaRaw = -900_000),
                0L,
            ).currentNowUa,
        )
        assertEquals(
            900_000,
            BatteryStateMapper.fromRaw(
                raw(statusInt = 5, currentNowUaRaw = -900_000),
                0L,
            ).currentNowUa,
        )
    }

    @Test
    fun temperatureSentinelAndNegativeKept() {
        assertNull(
            BatteryStateMapper.fromRaw(raw(temperatureTenths = Int.MIN_VALUE), 0L).temperatureTenths,
        )
        val cold = BatteryStateMapper.fromRaw(raw(temperatureTenths = -50), 0L)
        assertEquals(-50, cold.temperatureTenths)
        assertEquals(-5f, cold.temperatureC!!, 0.0001f)
    }

    @Test
    fun voltageZeroIsNull() {
        assertNull(BatteryStateMapper.fromRaw(raw(voltageMv = 0), 0L).voltageMv)
        assertNull(BatteryStateMapper.fromRaw(raw(voltageMv = Int.MIN_VALUE), 0L).voltageMv)
    }

    @Test
    fun blankTechnologyIsNull() {
        assertNull(BatteryStateMapper.fromRaw(raw(technology = ""), 0L).technology)
        assertNull(BatteryStateMapper.fromRaw(raw(technology = "   "), 0L).technology)
        assertEquals(
            "Li-ion",
            BatteryStateMapper.fromRaw(raw(technology = "Li-ion"), 0L).technology,
        )
    }
}
