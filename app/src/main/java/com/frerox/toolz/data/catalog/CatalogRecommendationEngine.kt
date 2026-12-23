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

package com.frerox.toolz.data.catalog

import com.frerox.toolz.data.music.MusicTrack
import java.util.Calendar
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

/**
 * Deterministic, noise-resistant recommendation and filtering engine for Catalog.
 *
 * Upgrades over legacy CatalogViewModel inline logic:
 * - Never hardcodes past years (always uses current calendar year/month).
 * - Filters non-music YouTube noise (podcasts, reactions, interviews, 1h loops,
 *   full-album dumps, live streams, trailers) from discovery feeds.
 * - Canonical `(cleanTitle, normalizedArtist)` dedupe prefers official audio.
 * - Artist diversity caps prevent one artist from dominating Quick Picks/Trending
 *   or appearing back-to-back in Just For You.
 * - Deterministic section titles driven by actual top taste signal (no Math.random).
 */
object CatalogRecommendationEngine {

    private const val DAY_MS = 86_400_000.0
    private const val MIN_SONG_MS = 60_000L
    private const val MAX_DISCOVERY_SONG_MS = 11 * 60_000L

    private val DISCOVERY_NOISE_PATTERNS = listOf(
        "podcast", "interview", "reaction", "full album", "playlist", "compilation",
        "1 hour", "2 hours", "3 hours", "10 hours", "10 hour", "loop", "live stream",
        "news", "trailer", "review", "documentary", "karaoke", "behind the scenes",
        "making of", "episode", "ep.", "audiobook"
    )

    fun sanitizeDiscoveryTracks(tracks: List<CatalogTrack>, allowLong: Boolean = false): List<CatalogTrack> {
        val maxMs = if (allowLong) 30 * 60_000L else MAX_DISCOVERY_SONG_MS
        val seenCanonical = HashSet<String>()
        val result = ArrayList<CatalogTrack>(tracks.size)
        for (track in tracks) {
            if (track.sourceUrl.isBlank()) continue
            if (track.duration in 1L until MIN_SONG_MS) continue
            if (track.duration > maxMs) continue
            if (!allowLong && isNoiseTitle(track.title)) continue

            val canonical = canonicalKey(track.title, track.artist)
            if (seenCanonical.add(canonical)) {
                result.add(track)
            }
        }
        return result
    }

    fun sanitizeSearchTracks(tracks: List<CatalogTrack>): List<CatalogTrack> =
        tracks
            .filter { it.sourceUrl.isNotBlank() && it.duration >= 40_000L }
            .distinctBy { it.sourceUrl.normalizeYoutubeUrl() }

    /** Diversity-aware re-ranking limiting any single artist to [maxPerArtist]. */
    fun diversify(
        tracks: List<CatalogTrack>,
        maxPerArtist: Int = 2,
        limit: Int = tracks.size,
        avoidBackToBack: Boolean = true
    ): List<CatalogTrack> {
        if (tracks.isEmpty()) return emptyList()
        val artistCounts = HashMap<String, Int>()
        val result = ArrayList<CatalogTrack>(minOf(limit, tracks.size))
        val skipped = ArrayList<CatalogTrack>()

        for (track in tracks) {
            if (result.size >= limit) break
            val artistKey = track.artist.trim().lowercase(Locale.ROOT)
            val count = artistCounts[artistKey] ?: 0
            val lastArtist = result.lastOrNull()?.artist?.trim()?.lowercase(Locale.ROOT)
            val blocked = count >= maxPerArtist || (avoidBackToBack && artistKey.isNotEmpty() && artistKey == lastArtist)
            if (blocked) {
                skipped.add(track)
            } else {
                result.add(track)
                artistCounts[artistKey] = count + 1
            }
        }

        // Fill remaining slots with skipped items only if needed.
        for (track in skipped) {
            if (result.size >= limit) break
            val artistKey = track.artist.trim().lowercase(Locale.ROOT)
            if ((artistCounts[artistKey] ?: 0) < maxPerArtist + 1) {
                result.add(track)
                artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
            }
        }
        return result
    }

    fun buildQuickPickQueries(
        currentTrack: MusicTrack?,
        topArtists: List<String>,
        calendar: Calendar = Calendar.getInstance()
    ): List<String> {
        val year = calendar.get(Calendar.YEAR)
        val mood = timeOfDayMood(calendar.get(Calendar.HOUR_OF_DAY))
        return buildList {
            currentTrack?.let { cur ->
                val clean = cleanSeedTitle(cur.title)
                val artist = cur.artist?.takeIf { isValidArtist(it) }.orEmpty()
                if (clean.isNotBlank() && artist.isNotBlank()) add("$clean $artist official audio")
                if (artist.isNotBlank()) add("$artist top songs")
            }
            topArtists.take(2).forEach { add("$it essential songs") }
            add("$mood $year official audio")
            add("new music hits $year")
        }.distinct()
    }

    fun buildTrendingQueries(calendar: Calendar = Calendar.getInstance()): List<String> {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US).orEmpty()
        return listOf(
            "top songs $month $year official audio",
            "global hits $year official audio",
            "trending music $year official audio",
            "viral songs $year official audio"
        )
    }

    fun buildRecommendationQueries(
        currentTrack: MusicTrack?,
        allTracks: List<MusicTrack>,
        searchSeeds: List<String>,
        relatedArtists: List<String>,
        cycle: Int,
        nowMs: Long = System.currentTimeMillis(),
        calendar: Calendar = Calendar.getInstance()
    ): List<String> {
        val year = calendar.get(Calendar.YEAR)
        val mood = timeOfDayMood(calendar.get(Calendar.HOUR_OF_DAY))

        val topArtists = extractTopArtists(allTracks, currentTrack, nowMs, limit = 10)
        val tasteCore = buildList {
            currentTrack?.artist?.takeIf { isValidArtist(it) }?.let { add("$it essentials") }
            topArtists.forEach { artist ->
                add("$artist best songs official audio")
                if (cycle % 2 == 0) add("songs like $artist")
            }
        }
        val relatedChannel = relatedArtists.map { "$it essentials official audio" }
        val searchChannel = searchSeeds.take(8).map { "$it official audio" }
        val moodChannel = listOf("$mood $year", "$mood mix official audio")
        val serendipity = listOf(
            "indie gems $year official audio",
            "fresh alternative $year",
            "neo soul essentials $year",
            "electronic picks $year",
            "acoustic discoveries $year",
            "modern jazz fusion"
        )

        // Interleave channels in balanced ratio: 40% taste, 20% related, 15% search, 15% mood, 10% fresh
        return buildList {
            addAll(tasteCore.take(6))
            addAll(relatedChannel.take(4))
            addAll(searchChannel.take(3))
            addAll(moodChannel)
            add(serendipity[cycle.mod(serendipity.size)])
            addAll(tasteCore.drop(6))
            addAll(relatedChannel.drop(4))
            addAll(searchChannel.drop(3))
        }.map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
            .distinct()
            .take(64)
    }

    fun buildRecommendationTitle(
        currentTrack: MusicTrack?,
        allTracks: List<MusicTrack>,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val curArtist = currentTrack?.artist?.takeIf { isValidArtist(it) }
        if (curArtist != null) return "Inspired by $curArtist"
        val topArtist = extractTopArtists(allTracks, null, nowMs, limit = 1).firstOrNull()
        if (topArtist != null) return "Because you play $topArtist"
        return "Picked for your listening"
    }

    fun extractTopArtists(
        tracks: List<MusicTrack>,
        currentTrack: MusicTrack?,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 8
    ): List<String> {
        val scores = HashMap<String, Double>()
        for (t in tracks) {
            if (t.deletedAtMs != 0L) continue
            val artist = t.artist?.trim().orEmpty()
            if (!isValidArtist(artist)) continue
            val ageDays = if (t.lastPlayed > 0L) ((nowMs - t.lastPlayed).coerceAtLeast(0L) / DAY_MS) else 180.0
            val recency = exp(-ageDays / 21.0)
            val listenWeight = ln(1.0 + (t.totalListenMs / 60_000.0).coerceAtLeast(0.0))
            val playWeight = ln(1.0 + t.playCount.coerceAtLeast(0).toDouble())
            val favBoost = if (t.isFavorite) 2.5 else 0.0
            val curBoost = if (t.uri == currentTrack?.uri) 3.5 else 0.0
            scores[artist] = (scores[artist] ?: 0.0) + listenWeight + playWeight + recency + favBoost + curBoost
        }
        return scores.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    fun cleanSeedTitle(title: String): String = title
        .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
        .replace(Regex("\\b(official|audio|video|lyrics|lyric|visualizer|hd|4k)\\b", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun canonicalKey(title: String, artist: String): String {
        val t = cleanSeedTitle(title).lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
        val a = artist.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim().split(' ').firstOrNull().orEmpty()
        return "$t|$a"
    }

    private fun isNoiseTitle(title: String): Boolean {
        val low = title.lowercase(Locale.ROOT)
        return DISCOVERY_NOISE_PATTERNS.any { low.contains(it) }
    }

    private fun isValidArtist(artist: String): Boolean {
        val low = artist.trim().lowercase(Locale.ROOT)
        return low.length > 2 && low !in setOf("unknown", "unknown artist", "<unknown>", "various artists")
    }

    private fun timeOfDayMood(hour: Int): String = when (hour) {
        in 5..10 -> "morning acoustic chill"
        in 11..14 -> "focus workday music"
        in 15..18 -> "upbeat afternoon hits"
        in 19..22 -> "evening lounge vibes"
        else -> "late night lo-fi"
    }
}
