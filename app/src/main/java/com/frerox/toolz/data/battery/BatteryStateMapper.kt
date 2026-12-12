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

/**
 * Maps raw Android battery values to a normalized [BatterySnapshot].
 *
 * Numeric literals are used instead of android.os.BatteryManager constants
 * (status CHARGING=2, FULL=5, DISCHARGING=3, NOT_CHARGING=4; health GOOD=2,
 * OVERHEAT=3, DEAD=4, OVER_VOLTAGE=5, FAILURE=6, COLD=7; plugged AC=1, USB=2,
 * WIRELESS=4, DOCK=8) so JVM unit tests run without Android stubs.
 */
object BatteryStateMapper {

    fun fromRaw(raw: BatteryRawInput, timestampMs: Long, sandbox: Boolean = false): BatterySnapshot {
        val level = if (raw.scaleRaw > 0 && raw.levelRaw >= 0) {
            ((raw.levelRaw * 100f) / raw.scaleRaw).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val status = when (raw.statusInt) {
            2 -> BatteryStatus.CHARGING
            5 -> BatteryStatus.FULL
            3 -> BatteryStatus.DISCHARGING
            4 -> BatteryStatus.NOT_CHARGING
            else -> BatteryStatus.UNKNOWN
        }

        val health = when (raw.healthInt) {
            2 -> BatteryHealth.GOOD
            3 -> BatteryHealth.OVERHEAT
            4 -> BatteryHealth.DEAD
            5 -> BatteryHealth.OVER_VOLTAGE
            6 -> BatteryHealth.FAILURE
            7 -> BatteryHealth.COLD
            else -> BatteryHealth.UNKNOWN
        }

        fun normalizeCurrent(rawUa: Int): Int? {
            if (rawUa == Int.MIN_VALUE) return null
            return when (status) {
                BatteryStatus.CHARGING, BatteryStatus.FULL -> abs(rawUa)
                BatteryStatus.DISCHARGING -> -abs(rawUa)
                else -> rawUa
            }
        }

        return BatterySnapshot(
            level = level,
            status = status,
            health = health,
            pluggedMask = raw.pluggedMask,
            powerSource = powerSourceForMask(raw.pluggedMask),
            temperatureTenths = if (raw.temperatureTenths == Int.MIN_VALUE) null else raw.temperatureTenths,
            voltageMv = if (raw.voltageMv == Int.MIN_VALUE || raw.voltageMv <= 0) null else raw.voltageMv,
            technology = raw.technology?.takeIf { it.isNotBlank() },
            currentNowUa = normalizeCurrent(raw.currentNowUaRaw),
            currentAverageUa = normalizeCurrent(raw.currentAverageUaRaw),
            chargeCounterUah = if (raw.chargeCounterUahRaw == Int.MIN_VALUE || raw.chargeCounterUahRaw < 0) {
                null
            } else {
                raw.chargeCounterUahRaw.toLong()
            },
            energyCounterNwh = if (raw.energyCounterNwhRaw == Long.MIN_VALUE || raw.energyCounterNwhRaw < 0) {
                null
            } else {
                raw.energyCounterNwhRaw
            },
            capacityMah = raw.capacityMah?.takeIf { it > 0 },
            timestampMs = timestampMs,
            sandbox = sandbox,
        )
    }

    fun powerSourceForMask(mask: Int): PowerSource {
        if (mask == 0) return PowerSource.BATTERY
        return when {
            mask and 4 != 0 -> PowerSource.WIRELESS
            mask and 1 != 0 -> PowerSource.AC
            mask and 2 != 0 -> PowerSource.USB
            mask and 8 != 0 -> PowerSource.DOCK
            else -> PowerSource.BATTERY
        }
    }
}
