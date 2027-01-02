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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DeviceSpecsRepositoryTest {

    private class FakeDao : DeviceSpecsDao {
        val byQuery = mutableMapOf<String, DeviceSpecCacheEntity>()

        override suspend fun getSpecsByQuery(query: String): DeviceSpecCacheEntity? =
            byQuery[query]

        override fun countCachedSpecs(): Flow<Int> = flowOf(byQuery.size)

        override suspend fun countCachedSpecsNow(): Int = byQuery.size

        override suspend fun getAllCachedSpecs(): List<DeviceSpecCacheEntity> =
            byQuery.values.sortedByDescending { it.timestamp }

        override suspend fun insertSpecs(specs: DeviceSpecCacheEntity) {
            byQuery[specs.query] = specs
        }

        override suspend fun clearAllSpecs() {
            byQuery.clear()
        }

        override suspend fun deleteOldSpecs(expirationTime: Long) {
            byQuery.entries.removeAll { it.value.timestamp < expirationTime }
        }

        override suspend fun deleteByQuery(query: String) {
            byQuery.remove(query)
        }

        override suspend fun deleteOlderThan(beforeMs: Long) {
            byQuery.entries.removeAll { it.value.timestamp < beforeMs }
        }
    }

    private class FakeApi : DeviceSpecsApi {
        var getDeviceSpecsCallCount = 0
        var lastModel: String? = null
        var lastRefresh: String? = null
        var onGetDeviceSpecs: (String, String?) -> DeviceSpecResponse =
            { _, _ -> throw IOException("network down") }

        override suspend fun getDeviceSpecs(model: String, refresh: String?): DeviceSpecResponse {
            getDeviceSpecsCallCount++
            lastModel = model
            lastRefresh = refresh
            return onGetDeviceSpecs(model, refresh)
        }

        override suspend fun getCatalog(
            query: String?,
            brand: String?,
            offset: Int,
            limit: Int,
            indexOffset: Int?,
            indexLimit: Int?,
        ): CatalogResponse = throw UnsupportedOperationException()

        override suspend fun getById(id: String): DeviceSpecResponse =
            throw UnsupportedOperationException()

        override suspend fun getByQueryJson(q: String): JsonObject =
            throw UnsupportedOperationException()
    }

    private fun spec(name: String) = DeviceSpecResponse(
        matchedDevice = name,
        specifications = mapOf("Display" to mapOf("Size" to "6.1 inches")),
    )

    private fun entity(query: String, name: String, ageMs: Long): DeviceSpecCacheEntity =
        DeviceSpecCacheEntity(
            query = query,
            specs = spec(name),
            timestamp = System.currentTimeMillis() - ageMs,
        )

    private val fifteenDaysMs = 15L * 24 * 60 * 60 * 1000

    @Test
    fun `fresh cache hit returns cached without network`() = runTest {
        val dao = FakeDao()
        dao.byQuery["pixel 9"] = entity("pixel 9", "Pixel 9", ageMs = 1000)
        val api = FakeApi()
        val repo = DeviceSpecsRepository(api, dao)

        val result = repo.getDeviceSpecs("pixel 9")

        assertTrue(result.isSuccess)
        val (payload, fromCache) = result.getOrThrow()
        assertEquals("Pixel 9", payload.matchedDevice)
        assertTrue(fromCache)
        assertEquals(0, api.getDeviceSpecsCallCount)
    }

    @Test
    fun `stale cache plus network failure returns stale cached`() = runTest {
        val dao = FakeDao()
        dao.byQuery["pixel 9"] = entity("pixel 9", "Pixel 9", ageMs = fifteenDaysMs + 1000)
        val api = FakeApi()
        api.onGetDeviceSpecs = { _, _ -> throw IOException("boom") }
        val repo = DeviceSpecsRepository(api, dao)

        val result = repo.getDeviceSpecs("pixel 9")

        assertTrue(result.isSuccess)
        val (payload, fromCache) = result.getOrThrow()
        assertEquals("Pixel 9", payload.matchedDevice)
        assertTrue(fromCache)
    }

    @Test
    fun `stale cache plus network success inserts under normalized key`() = runTest {
        val dao = FakeDao()
        dao.byQuery["pixel 9"] = entity("pixel 9", "Old Pixel", ageMs = fifteenDaysMs + 1000)
        val api = FakeApi()
        api.onGetDeviceSpecs = { _, _ -> spec("Pixel 9") }
        val repo = DeviceSpecsRepository(api, dao)

        val result = repo.getDeviceSpecs("Pixel 9")

        assertTrue(result.isSuccess)
        val (payload, fromCache) = result.getOrThrow()
        assertEquals("Pixel 9", payload.matchedDevice)
        assertEquals(false, fromCache)
        val stored = dao.byQuery["pixel 9"]
        assertNotNull(stored)
        assertEquals("Pixel 9", stored!!.specs.matchedDevice)
        assertNull(dao.byQuery["Pixel 9"])
    }

    @Test
    fun `no cache plus network failure returns failure`() = runTest {
        val dao = FakeDao()
        val api = FakeApi()
        api.onGetDeviceSpecs = { _, _ -> throw IOException("boom") }
        val repo = DeviceSpecsRepository(api, dao)

        val result = repo.getDeviceSpecs("pixel 9")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
    }

    @Test
    fun `forceRefresh skips fresh cache and sends refresh 1`() = runTest {
        val dao = FakeDao()
        dao.byQuery["pixel 9"] = entity("pixel 9", "Pixel 9", ageMs = 1000)
        val api = FakeApi()
        api.onGetDeviceSpecs = { _, _ -> spec("Pixel 9 Pro") }
        val repo = DeviceSpecsRepository(api, dao)

        val result = repo.getDeviceSpecs("pixel 9", forceRefresh = true)

        assertTrue(result.isSuccess)
        val (payload, fromCache) = result.getOrThrow()
        assertEquals("Pixel 9 Pro", payload.matchedDevice)
        assertEquals(false, fromCache)
        assertEquals(1, api.getDeviceSpecsCallCount)
        assertEquals("1", api.lastRefresh)
    }

    @Test
    fun `normalization hits cache stored under normalized key`() = runTest {
        val dao = FakeDao()
        dao.byQuery["pixel 9"] = entity("pixel 9", "Pixel 9", ageMs = 1000)
        val api = FakeApi()
        val repo = DeviceSpecsRepository(api, dao)

        val result = repo.getDeviceSpecs("  Pixel   9 ")

        assertTrue(result.isSuccess)
        assertEquals("Pixel 9", result.getOrThrow().first.matchedDevice)
        assertEquals(0, api.getDeviceSpecsCallCount)
        assertEquals(
            "pixel 9",
            DeviceSpecsRepository.normalizeQuery("  Pixel   9 "),
        )
    }

    @Test
    fun `CancellationException from api propagates`() {
        val dao = FakeDao()
        val api = FakeApi()
        api.onGetDeviceSpecs = { _, _ -> throw CancellationException("cancelled") }
        val repo = DeviceSpecsRepository(api, dao)

        var caught: CancellationException? = null
        try {
            runBlocking { repo.getDeviceSpecs("pixel 9") }
        } catch (e: CancellationException) {
            caught = e
        }

        assertNotNull(caught)
        assertEquals("cancelled", caught!!.message)
    }
}
