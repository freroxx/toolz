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

import com.frerox.toolz.data.device.cache.DeviceSpecCacheEntity
import com.frerox.toolz.data.device.cache.DeviceSpecsDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceSpecsRepository @Inject constructor(
    private val api: DeviceSpecsApi,
    private val dao: DeviceSpecsDao,
) {
    companion object {
        const val CACHE_FRESHNESS_MS: Long = 15L * 24 * 60 * 60 * 1000
        private const val CACHE_RETENTION_MS: Long = 90L * 24 * 60 * 60 * 1000

        fun normalizeQuery(q: String): String =
            q.trim().lowercase().replace(Regex("\\s+"), " ")
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun cachedCountFlow(): Flow<Int> = dao.countCachedSpecs()

    suspend fun findCachedByDevIdOrQuery(devId: String?, query: String?): DeviceSpecResponse? {
        val cleanId = devId?.trim()?.takeIf { it.matches(Regex("""^\d{1,10}$""")) }
        val cleanQuery = query?.trim()?.takeIf { it.isNotBlank() }
        if (cleanQuery != null) {
            val direct = lookupCache(normalizeQuery(cleanQuery), cleanQuery)
            if (direct != null) return direct.specs
        }
        val all = try {
            dao.getAllCachedSpecs()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (cleanId != null) {
            all.firstOrNull {
                it.specs.isCacheValid() && DeviceSpecExporter.extractDevId(it.specs.sourceUrl) == cleanId
            }?.let { return it.specs }
        }
        if (cleanQuery != null) {
            val norm = normalizeQuery(cleanQuery)
            all.firstOrNull {
                it.specs.isCacheValid() && normalizeQuery(it.specs.matchedDevice) == norm
            }?.let { return it.specs }
        }
        return null
    }

    suspend fun saveOffline(payload: DeviceSpecResponse) {
        if (!payload.isCacheValid()) return
        runCatching {
            dao.insertSpecs(DeviceSpecCacheEntity(normalizeQuery(payload.matchedDevice), payload))
        }.exceptionOrNull()?.let { error ->
            if (error is CancellationException) throw error
        }
    }

    suspend fun getDeviceSpecs(
        model: String,
        forceRefresh: Boolean = false,
        persistCache: Boolean = true,
    ): Result<Pair<DeviceSpecResponse, Boolean>> {
        val key = normalizeQuery(model)
        val legacyKey = model.trim()

        val cached = lookupCache(key, legacyKey)

        if (cached != null && !forceRefresh &&
            System.currentTimeMillis() - cached.timestamp < CACHE_FRESHNESS_MS
        ) {
            return Result.success(cached.specs to true)
        }

        val networkSpecs = try {
            api.getDeviceSpecs(model.trim(), refresh = if (forceRefresh) "1" else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return if (cached != null) {
                Result.success(cached.specs to true)
            } else {
                Result.failure(e)
            }
        }

        if (persistCache) {
            try {
                dao.insertSpecs(DeviceSpecCacheEntity(key, networkSpecs))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Cache write failure must not lose a successful network response.
            }
            pruneOldCache()
        }

        return Result.success(networkSpecs to false)
    }

    suspend fun getById(devId: String, persistCache: Boolean = true): Result<DeviceSpecResponse> {
        val response = try {
            api.getById(devId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (persistCache && response.matchedDevice.isNotBlank()) {
            runCatching {
                dao.insertSpecs(
                    DeviceSpecCacheEntity(normalizeQuery(response.matchedDevice), response),
                )
            }.exceptionOrNull()?.let { error ->
                if (error is CancellationException) throw error
            }
            pruneOldCache()
        }
        return Result.success(response)
    }

    suspend fun getCatalogPage(
        query: String?,
        brand: String?,
        offset: Int,
        limit: Int,
        indexOffset: Int?,
        indexLimit: Int?,
        persistCache: Boolean = true,
    ): Result<CatalogResponse> {
        val normalizedBrand = brand?.takeIf { it.isNotBlank() && it != "All" }
        val page = try {
            api.getCatalog(
                query = query,
                brand = normalizedBrand,
                offset = offset,
                limit = limit,
                indexOffset = indexOffset,
                indexLimit = indexLimit,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (persistCache) {
            for (payload in page.devices) {
                if (payload.matchedDevice.isNotBlank()) {
                    runCatching {
                        dao.insertSpecs(
                            DeviceSpecCacheEntity(normalizeQuery(payload.matchedDevice), payload),
                        )
                    }.exceptionOrNull()?.let { error ->
                        if (error is CancellationException) throw error
                    }
                }
            }
            pruneOldCache()
        }
        return Result.success(page)
    }

    suspend fun lookupWithSuggestions(query: String, persistCache: Boolean = true): SpecLookup {
        val obj = try {
            api.getByQueryJson(query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            return lookupFromHttpError(e)
        } catch (e: Exception) {
            return SpecLookup.Failed(e.message)
        }

        if (obj.containsKey("specifications")) {
            val payload = try {
                json.decodeFromJsonElement<DeviceSpecResponse>(obj)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return SpecLookup.Failed(e.message)
            }
            if (persistCache) {
                val cacheKey = payload.matchedDevice.takeIf { it.isNotBlank() } ?: query
                runCatching {
                    dao.insertSpecs(DeviceSpecCacheEntity(normalizeQuery(cacheKey), payload))
                }.exceptionOrNull()?.let { error ->
                    if (error is CancellationException) throw error
                }
                pruneOldCache()
            }
            return SpecLookup.Found(payload)
        }

        val suggestions = decodeSuggestions(obj["suggestions"])
        return if (suggestions.isEmpty()) {
            SpecLookup.Failed("Empty response")
        } else {
            SpecLookup.Suggestions(suggestions)
        }
    }

    suspend fun clearCache() {
        dao.clearAllSpecs()
    }

    private suspend fun pruneOldCache() {
        runCatching {
            dao.deleteOlderThan(System.currentTimeMillis() - CACHE_RETENTION_MS)
        }.exceptionOrNull()?.let { error ->
            if (error is CancellationException) throw error
        }
    }

    // Mirror the server validity gate: a row whose JSON failed to decode
    // (converter falls back to an empty "Unknown" response) is a miss, not a
    // fresh cache hit — evict it so the next read reaches the network.
    private fun DeviceSpecResponse.isCacheValid(): Boolean =
        matchedDevice.isNotBlank() && specifications.values.any { it.isNotEmpty() }

    private suspend fun lookupCache(key: String, legacyKey: String): DeviceSpecCacheEntity? {
        val direct = try {
            dao.getSpecsByQuery(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (direct != null) {
            if (direct.specs.isCacheValid()) return direct
            runCatching { dao.deleteByQuery(direct.query) }
            return null
        }
        if (legacyKey == key) return null

        val legacy = try {
            dao.getSpecsByQuery(legacyKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null

        if (!legacy.specs.isCacheValid()) {
            runCatching { dao.deleteByQuery(legacyKey) }
            return null
        }

        try {
            dao.insertSpecs(DeviceSpecCacheEntity(key, legacy.specs, legacy.timestamp))
            dao.deleteByQuery(legacyKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Migration failure must not fail the read; legacy row stays as-is.
        }
        return legacy
    }

    private fun lookupFromHttpError(e: HttpException): SpecLookup {
        val body = try {
            e.response()?.errorBody()?.string()
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            null
        }

        var errorMessage: String? = null
        var suggestions: List<SpecSuggestion> = emptyList()
        if (!body.isNullOrBlank()) {
            try {
                val parsed = json.parseToJsonElement(body).let {
                    it as? kotlinx.serialization.json.JsonObject
                }
                if (parsed != null) {
                    errorMessage = (parsed["error"] as? JsonPrimitive)?.content
                    suggestions = decodeSuggestions(parsed["suggestions"])
                }
            } catch (err: CancellationException) {
                throw err
            } catch (err: Exception) {
                // Fall through to code-based message below.
            }
        }

        if (suggestions.isNotEmpty()) return SpecLookup.Suggestions(suggestions)
        if (e.code() == 429) return SpecLookup.Failed("Too many requests")
        return SpecLookup.Failed(errorMessage ?: "HTTP ${e.code()}")
    }

    private fun decodeSuggestions(element: kotlinx.serialization.json.JsonElement?): List<SpecSuggestion> {
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { item ->
            try {
                json.decodeFromJsonElement<SpecSuggestion>(item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }
}
