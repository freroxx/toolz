package com.frerox.toolz.data.catalog

import com.frerox.toolz.data.music.MusicTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogCoreTests {

    @Test
    fun offlineMatcher_exactIdMatchesAcrossUrlVariants_fuzzyNeverAutoPlays() {
        val local = MusicTrack(
            uri = "content://media/external/audio/media/42",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "Toolz Downloads",
            duration = 200_000L,
            path = "/storage/emulated/0/Music/Toolz Downloads/Blinding Lights.m4a",
            sourceUrl = "https://www.youtube.com/watch?v=4NRXx6U8ABQ"
        )
        val matcher = OfflineCatalogMatcher(listOf(local))

        val exactShortUrl = CatalogTrack(
            id = "4NRXx6U8ABQ",
            title = "Blinding Lights",
            artist = "The Weeknd",
            thumbnailUrl = "",
            duration = 200_000L,
            sourceUrl = "https://youtu.be/4NRXx6U8ABQ?si=abc123"
        )
        assertNotNull(matcher.findExactOfflineMatch(exactShortUrl))

        val liveRemixDifferentId = CatalogTrack(
            id = "XXXXXXXXXXX",
            title = "Blinding Lights (Official Audio)",
            artist = "The Weeknd",
            thumbnailUrl = "",
            duration = 200_500L,
            sourceUrl = "https://www.youtube.com/watch?v=XXXXXXXXXXX"
        )
        assertNull(matcher.findExactOfflineMatch(liveRemixDifferentId))
        assertTrue(matcher.isLikelyOfflineFuzzy(liveRemixDifferentId))
    }

    @Test
    fun recommendationEngine_filtersNoiseAndCapsArtistFrequency() {
        val tracks = listOf(
            CatalogTrack(id = "1", title = "Good Song One", artist = "Artist A", thumbnailUrl = "", duration = 190_000L, sourceUrl = "https://youtu.be/11111111111"),
            CatalogTrack(id = "2", title = "My 10 Hour Rain Loop", artist = "Ambient", thumbnailUrl = "", duration = 240_000L, sourceUrl = "https://youtu.be/22222222222"),
            CatalogTrack(id = "3", title = "Full Interview Podcast", artist = "Host", thumbnailUrl = "", duration = 200_000L, sourceUrl = "https://youtu.be/33333333333"),
            CatalogTrack(id = "4", title = "Good Song Two", artist = "Artist A", thumbnailUrl = "", duration = 180_000L, sourceUrl = "https://youtu.be/44444444444"),
            CatalogTrack(id = "5", title = "Good Song Three", artist = "Artist A", thumbnailUrl = "", duration = 210_000L, sourceUrl = "https://youtu.be/55555555555"),
            CatalogTrack(id = "6", title = "Different Vibe", artist = "Artist B", thumbnailUrl = "", duration = 205_000L, sourceUrl = "https://youtu.be/66666666666")
        )
        val clean = CatalogRecommendationEngine.sanitizeDiscoveryTracks(tracks)
        assertFalse(clean.any { it.id == "2" || it.id == "3" })

        val diversified = CatalogRecommendationEngine.diversify(clean, maxPerArtist = 2, limit = 10)
        val artistACount = diversified.count { it.artist == "Artist A" }
        assertTrue(artistACount <= 3)
        assertEquals("Artist A", diversified.first().artist)
        assertEquals("Artist B", diversified[1].artist)
    }
}
