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

package com.frerox.toolz.data.developer

import com.frerox.toolz.data.catalog.CatalogTrack
import com.frerox.toolz.data.music.MusicTrack
import java.util.Locale

/**
 * Fixtures for the music sandbox. RAM-only: these tracks are never
 * persisted to Room, never queued into a real media session, and no file on
 * disk backs them (`fixture://` URIs). The head track is whatever title/artist
 * the console sliders are configured with.
 */
object FakeMusicSandbox {

    /** Full-length fake durations so progress bars and the mini-player behave. */
    private val pool = listOf(
        Triple("Unit Test Waltz", "Null Pointer", 179_000L),
        Triple("Regression Blues", "The Overflows", 243_000L),
        Triple("Nullptr Interlude", "Sandbox Ensemble", 61_000L),
        Triple("Race Condition", "The Overflows", 221_000L),
        Triple("Cold Flow", "Sandbox Ensemble", 198_000L),
        Triple("Merge Conflict", "The Overflows", 254_000L),
    )

    /**
     * Synced LRC for [lines] spread over [durationMs], so the lyrics/karaoke
     * surfaces get real timed lines in the sandbox instead of an untimed blob
     * that parses to zero synced lines. First line at 4s, step clamped to
     * 1–12s; timestamps clamp inside the track.
     */
    fun syncedLyrics(lines: List<String>, durationMs: Long): String {
        val clean = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        val startMs = 4_000L
        val step = ((durationMs - startMs - 2_000L).coerceAtLeast(2_000L) / clean.size)
            .coerceIn(1_000L, 12_000L)
        return clean.mapIndexed { i, line ->
            val t = (startMs + i * step).coerceAtMost((durationMs - 1_000L).coerceAtLeast(0L))
            String.format(
                Locale.ROOT, "[%02d:%02d.%02d] %s",
                t / 60_000L, (t % 60_000L) / 1_000L, (t % 1_000L) / 10L, line,
            )
        }.joinToString("\n")
    }

    /** Head lyrics: keep user-supplied LRC verbatim, else sync the plain lines. */
    private fun headLyrics(p: SpoofParams, durationMs: Long): String {
        val raw = p.musicLyrics.ifBlank { SpoofParams.DEFAULT_MUSIC_LYRICS }
        return if (raw.contains("[0")) raw else syncedLyrics(raw.lines(), durationMs)
    }

    /** The simulated library, headed by the console-configured track. */
    fun library(p: SpoofParams): List<MusicTrack> {
        val headDuration = p.musicDurationSecs.coerceIn(30, 1800) * 1000L
        val head = MusicTrack(
            uri = "fixture://0",
            title = p.musicTrack.ifBlank { "Debug Symphony" },
            artist = p.musicArtist.ifBlank { "Null Pointer" },
            album = p.musicAlbum.ifBlank { "Fixture Sessions" },
            duration = headDuration,
            isFavorite = false,
            lastPlayed = System.currentTimeMillis(),
            playCount = 42,
            totalListenMs = 3_600_000L,
            aiLyrics = headLyrics(p, headDuration),
        )
        return listOf(head) + pool.mapIndexed { i, (title, artist, duration) ->
            MusicTrack(
                uri = "fixture://${i + 1}",
                title = title,
                artist = artist,
                album = "Fixture Sessions",
                duration = duration,
                isFavorite = i == 1,
                lastPlayed = System.currentTimeMillis() - (i + 1) * 86_400_000L,
                playCount = (i + 1) * 7,
                totalListenMs = duration * (i + 1) / 2,
                aiLyrics = syncedLyrics(
                    listOf(
                        "Fixture lyrics for $title",
                        "Sung by $artist in RAM",
                        "No stream, no file, no radio wave",
                        "Just the sandbox on parade",
                    ),
                    duration,
                ),
            )
        }
    }

    /**
     * Catalog-tab fixtures in [CatalogTrack] shape. `sourceUrl` is the
     * `fixture://` URI itself, so a catalog tap routes through the sandbox
     * `playUri` fixture match and never reaches the network or Room.
     */
    fun catalog(p: SpoofParams): List<CatalogTrack> = library(p).map { track ->
        CatalogTrack(
            id = track.uri.removePrefix("fixture://"),
            title = track.title,
            artist = track.artist ?: "Unknown",
            thumbnailUrl = track.thumbnailUri ?: "",
            duration = track.duration,
            sourceUrl = track.uri,
        )
    }
}
