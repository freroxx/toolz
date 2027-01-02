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

package com.frerox.toolz.data.device.cache

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceSpecsDao {
    @Query("SELECT * FROM device_specs_cache WHERE `query` = :query")
    suspend fun getSpecsByQuery(query: String): DeviceSpecCacheEntity?

    @Query("SELECT COUNT(*) FROM device_specs_cache")
    fun countCachedSpecs(): Flow<Int>

    @Query("SELECT COUNT(*) FROM device_specs_cache")
    suspend fun countCachedSpecsNow(): Int

    @Query("SELECT * FROM device_specs_cache ORDER BY timestamp DESC")
    suspend fun getAllCachedSpecs(): List<DeviceSpecCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpecs(specs: DeviceSpecCacheEntity)

    @Query("DELETE FROM device_specs_cache")
    suspend fun clearAllSpecs()

    @Query("DELETE FROM device_specs_cache WHERE timestamp < :expirationTime")
    suspend fun deleteOldSpecs(expirationTime: Long)

    @Query("DELETE FROM device_specs_cache WHERE `query` = :query")
    suspend fun deleteByQuery(query: String)

    @Query("DELETE FROM device_specs_cache WHERE timestamp < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)
}
