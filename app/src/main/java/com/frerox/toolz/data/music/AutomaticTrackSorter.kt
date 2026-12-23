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

package com.frerox.toolz.data.music

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

/**
 * Computes an engaging, balanced "Automatic" ordering across a library by mixing:
 * - Real-song confidence (real music always precedes non-song audio)
 * - Play count + estimated completion strength (listening time vs duration)
 * - Recency decay with a gentle anti-fatigue cooldown for tracks just played
 * - Freshness boost for recently added songs
 * - Affinity boost (favorites, karaoke sings, playlist membership)
 * - Deterministic per-session variety so the feed rotates smoothly
 * - Artist spacing pass in the top 20 so one artist never crowds the top
 *
 * The caller should freeze the resulting order per session (until explicit refresh
 * or a new session) so live play-count/cooldown updates never make the list jump
 * underneath the user.
 */
object AutomaticTrackSorter {

    private const val DAY_MS = 86_400_000.0
    private const val HOUR_MS = 3_600_000.0
    private const val COOLDOWN_HOURS = 2.0

    fun sort(
        tracks: List<MusicTrack>,
        playlistTrackUris: Set<String> = emptySet(),
        classifications: Map<String, TrackClassification> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
        sessionSeed: Long = (nowMs / (3L * 3_600_000L))
    ): List<MusicTrack> {
        if (tracks.size <= 1) return tracks

        val maxPlays = tracks.maxOfOrNull { it.playCount }.takeIf { it != null && it > 0 } ?: 1
        val maxListen = tracks.maxOfOrNull { it.totalListenMs }.takeIf { it != null && it > 0L } ?: 1L
        val logMaxPlays = ln(1.0 + maxPlays.toDouble()).coerceAtLeast(1.0)
        val logMaxListen = ln(1.0 + maxListen.toDouble()).coerceAtLeast(1.0)

        data class Scored(val track: MusicTrack, val isReal: Boolean, val score: Double)

        val scored = tracks.map { track ->
            val cls = classifications[track.uri]
                ?: MusicTrackClassifier.classify(track, inUserPlaylist = track.uri in playlistTrackUris)

            // 1. Engagement quality (32%): log-normalized plays + listen time + completion proxy.
            val playNorm = ln(1.0 + track.playCount.coerceAtLeast(0).toDouble()) / logMaxPlays
            val listenNorm = ln(1.0 + track.totalListenMs.coerceAtLeast(0L).toDouble()) / logMaxListen
            val completionProxy = if (track.playCount > 0 && track.duration > 0L) {
                val avgListenPerPlay = track.totalListenMs.toDouble() / track.playCount.toDouble()
                (avgListenPerPlay / track.duration.toDouble()).coerceIn(0.0, 1.35)
            } else 0.0
            val engagement = (0.35 * playNorm) + (0.40 * listenNorm) + (0.25 * (completionProxy / 1.35))

            // 2. Recency curve with anti-fatigue cooldown (24%).
            val recency = if (track.lastPlayed > 0L) {
                val ageMs = (nowMs - track.lastPlayed).coerceAtLeast(0L).toDouble()
                val ageDays = ageMs / DAY_MS
                val ageHours = ageMs / HOUR_MS
                val decay = exp(-ageDays / 14.0) // ~14-day half-life feel
                val cooldown = if (ageHours < COOLDOWN_HOURS) {
                    // Gently step down songs played very recently so Automatic stays varied.
                    0.55 + 0.45 * (ageHours / COOLDOWN_HOURS)
                } else 1.0
                decay * cooldown
            } else 0.0

            // 3. Freshness discovery boost (18%).
            val addedAgeDays = ((nowMs - track.dateAdded).coerceAtLeast(0L).toDouble()) / DAY_MS
            val freshnessRaw = exp(-addedAgeDays / 12.0)
            // Slightly stronger discovery lift for newer tracks not yet overplayed.
            val noveltyMultiplier = if (track.playCount <= 2) 1.0 else 0.65
            val freshness = freshnessRaw * noveltyMultiplier

            // 4. Affinity boost (12%).
            var affinity = 0.0
            if (track.isFavorite) affinity += 0.65
            if (track.uri in playlistTrackUris) affinity += 0.25
            if (track.karaokeSingCount > 0) affinity += 0.15
            affinity = affinity.coerceAtMost(1.0)

            // 5. Controlled session variety (14%).
            val key = track.stableId.ifBlank { track.uri }
            val jitter = deterministicUnitHash(key, sessionSeed)

            val musicBoost = if (cls.isRealSong) 10.0 else 0.0
            val totalScore = musicBoost +
                (0.32 * engagement) +
                (0.24 * recency) +
                (0.18 * freshness) +
                (0.12 * affinity) +
                (0.14 * jitter) +
                (0.05 * cls.confidence.toDouble())

            Scored(track = track, isReal = cls.isRealSong, score = totalScore)
        }.sortedWith(
            compareByDescending<Scored> { it.isReal }
                .thenByDescending { it.score }
                .thenBy { it.track.title.lowercase(Locale.ROOT) }
        )

        val realTracks = scored.filter { it.isReal }.map { it.track }
        val otherTracks = scored.filterNot { it.isReal }.map { it.track }

        return spaceArtistsInTop(realTracks, window = 20) + otherTracks
    }

    /**
     * Prevents the top section from clustering 3+ consecutive songs by the same artist
     * when other highly ranked songs are available nearby.
     */
    private fun spaceArtistsInTop(tracks: List<MusicTrack>, window: Int): List<MusicTrack> {
        if (tracks.size <= 3) return tracks
        val remaining = tracks.toMutableList()
        val result = ArrayList<MusicTrack>(tracks.size)
        val topLimit = window.coerceAtMost(tracks.size)

        while (result.size < topLimit && remaining.isNotEmpty()) {
            val prev1 = result.lastOrNull()?.artist?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val prev2 = result.getOrNull(result.size - 2)?.artist?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val avoidSameArtist = prev1.isNotEmpty() && prev1 != "unknown artist" && prev1 == prev2

            val pickIndex = if (avoidSameArtist) {
                val alt = remaining.indexOfFirst {
                    it.artist?.trim()?.lowercase(Locale.ROOT).orEmpty() != prev1
                }
                if (alt >= 0) alt else 0
            } else 0

            result.add(remaining.removeAt(pickIndex))
        }
        result.addAll(remaining)
        return result
    }

    /** Deterministic pseudo-random double in [0.0, 1.0) using SplitMix64 mixing. */
    private fun deterministicUnitHash(key: String, seed: Long): Double {
        var z = key.hashCode().toLong() * 0x9E3779B97F4A7C15UL.toLong() + seed
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
        z = z xor (z ushr 31)
        val positive = z ushr 11 // 53 bits
        return positive.toDouble() / (1L shl 53).toDouble()
    }
}
