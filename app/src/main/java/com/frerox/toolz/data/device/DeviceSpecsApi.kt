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

package com.frerox.toolz.data.device

import kotlinx.serialization.json.JsonObject
import retrofit2.http.GET
import retrofit2.http.Query

interface DeviceSpecsApi {
    @GET("api/specs")
    suspend fun getDeviceSpecs(
        @Query("model") model: String,
        @Query("refresh") refresh: String? = null,
    ): DeviceSpecResponse

    @GET("api/spec")
    suspend fun getCatalog(
        @Query("q") query: String? = null,
        @Query("brand") brand: String? = null,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
        @Query("indexOffset") indexOffset: Int? = null,
        @Query("indexLimit") indexLimit: Int? = null,
    ): CatalogResponse

    @GET("api/devicebot")
    suspend fun getById(@Query("id") id: String): DeviceSpecResponse

    @GET("api/devicebot")
    suspend fun getByQueryJson(@Query("q") q: String): JsonObject
}
