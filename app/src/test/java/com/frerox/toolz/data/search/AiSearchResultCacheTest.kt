package com.frerox.toolz.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSearchResultCacheTest {

    private fun result(url: String) = SearchResult(
        title = url,
        snippet = "snippet",
        url = url,
        displayUrl = url,
    )

    @Test
    fun `stores and returns fresh entries`() {
        var now = 1_000L
        val cache = AiSearchResultCache(ttlMs = 60_000, nowMs = { now })
        val results = listOf(result("https://example.com"))
        cache.put("q|8", results)
        now += 30_000
        assertEquals(results, cache.get("q|8"))
    }

    @Test
    fun `expired entries are evicted`() {
        var now = 1_000L
        val cache = AiSearchResultCache(ttlMs = 60_000, nowMs = { now })
        cache.put("q|8", listOf(result("https://example.com")))
        now += 60_001
        assertNull(cache.get("q|8"))
    }

    @Test
    fun `empty results are never cached`() {
        val cache = AiSearchResultCache()
        cache.put("q|8", emptyList())
        assertNull(cache.get("q|8"))
        assertTrue(true)
    }
}
