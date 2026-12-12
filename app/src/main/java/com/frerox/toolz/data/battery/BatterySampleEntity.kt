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

package com.frerox.toolz.data.battery

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One persisted battery reading. Written by [BatteryRepository.recordSample]
 * (broadcast-driven while the app process lives, plus the periodic
 * BatterySampleWorker). History is bounded: the repository prunes rows older
 * than 90 days and caps the table at 6000 samples on every insert.
 *
 * Nullable columns are null when the device does not report the property
 * (e.g. BATTERY_PROPERTY_CURRENT_NOW == Int.MIN_VALUE on unsupported OEMs);
 * `level` stores -1 for unknown so the column stays primitive.
 */
@Entity(
    tableName = "battery_samples",
    indices = [Index(value = ["timestampMs"])],
)
data class BatterySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val level: Int,
    val status: String,
    val health: String,
    val pluggedMask: Int,
    val temperatureTenths: Int?,
    val voltageMv: Int?,
    val currentNowUa: Int?,
    val chargeCounterUah: Long?,
    val capacityMah: Int?,
    val isCharging: Boolean,
)

@Dao
interface BatterySampleDao {
    @Insert
    suspend fun insert(sample: BatterySampleEntity): Long

    @Query("SELECT * FROM battery_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    fun observeSince(sinceMs: Long): Flow<List<BatterySampleEntity>>

    @Query("SELECT * FROM battery_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    suspend fun samplesSince(sinceMs: Long): List<BatterySampleEntity>

    @Query("SELECT * FROM battery_samples ORDER BY timestampMs DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<BatterySampleEntity>

    @Query("SELECT MAX(timestampMs) FROM battery_samples")
    suspend fun latestTimestampMs(): Long?

    @Query("DELETE FROM battery_samples WHERE timestampMs < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)

    @Query(
        "DELETE FROM battery_samples WHERE id NOT IN " +
            "(SELECT id FROM battery_samples ORDER BY timestampMs DESC LIMIT :limit)"
    )
    suspend fun pruneToLatest(limit: Int)

    @Query("SELECT COUNT(*) FROM battery_samples")
    suspend fun count(): Int
}

fun BatterySampleEntity.toSnapshot(): BatterySnapshot = BatterySnapshot(
    level = level.takeIf { it >= 0 },
    status = runCatching { BatteryStatus.valueOf(status) }.getOrElse { BatteryStatus.UNKNOWN },
    health = runCatching { BatteryHealth.valueOf(health) }.getOrElse { BatteryHealth.UNKNOWN },
    pluggedMask = pluggedMask,
    powerSource = BatteryStateMapper.powerSourceForMask(pluggedMask),
    temperatureTenths = temperatureTenths,
    voltageMv = voltageMv,
    technology = null,
    currentNowUa = currentNowUa,
    currentAverageUa = null,
    chargeCounterUah = chargeCounterUah,
    energyCounterNwh = null,
    capacityMah = capacityMah,
    timestampMs = timestampMs,
    sandbox = false,
)

fun BatterySnapshot.toSampleEntity(): BatterySampleEntity = BatterySampleEntity(
    timestampMs = timestampMs,
    level = level ?: -1,
    status = status.name,
    health = health.name,
    pluggedMask = pluggedMask,
    temperatureTenths = temperatureTenths,
    voltageMv = voltageMv,
    currentNowUa = currentNowUa,
    chargeCounterUah = chargeCounterUah,
    capacityMah = capacityMah,
    isCharging = isCharging,
)
