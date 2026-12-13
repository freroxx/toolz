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

enum class BatteryStatus { CHARGING, FULL, DISCHARGING, NOT_CHARGING, UNKNOWN }

enum class BatteryHealth { GOOD, OVERHEAT, DEAD, OVER_VOLTAGE, FAILURE, COLD, UNKNOWN }

enum class PowerSource { AC, USB, WIRELESS, DOCK, BATTERY }

data class BatterySnapshot(
    val level: Int?,
    val status: BatteryStatus,
    val health: BatteryHealth,
    val pluggedMask: Int,
    val powerSource: PowerSource,
    val temperatureTenths: Int?,
    val voltageMv: Int?,
    val technology: String?,
    val currentNowUa: Int?,
    val currentAverageUa: Int?,
    val chargeCounterUah: Long?,
    val energyCounterNwh: Long?,
    val capacityMah: Int?,
    val learnedCapacityMah: Int? = null,
    val timestampMs: Long,
    val sandbox: Boolean = false,
) {
    val temperatureC: Float?
        get() = temperatureTenths?.let { it / 10f }

    val isCharging: Boolean
        get() = status == BatteryStatus.CHARGING || status == BatteryStatus.FULL

    val isFull: Boolean
        get() = status == BatteryStatus.FULL

    val isPlugged: Boolean
        get() = pluggedMask != 0

    val chargeCounterMah: Long?
        get() = chargeCounterUah?.let { it / 1000L }
}

data class BatteryRawInput(
    val levelRaw: Int,
    val scaleRaw: Int,
    val statusInt: Int,
    val healthInt: Int,
    val pluggedMask: Int,
    val temperatureTenths: Int,
    val voltageMv: Int,
    val technology: String?,
    val currentNowUaRaw: Int,
    val currentAverageUaRaw: Int,
    val chargeCounterUahRaw: Int,
    val energyCounterNwhRaw: Long,
    val capacityMah: Int?,
)
