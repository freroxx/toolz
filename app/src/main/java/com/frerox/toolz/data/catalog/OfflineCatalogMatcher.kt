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
import java.util.Locale
import kotlin.math.abs

/**
 * Fast lookup index matching online [CatalogTrack] items against local offline
 * [MusicTrack] rows.
 *
 * STRICT AUTO-PLAY RULE: Only exact canonical YouTube video ID or exact normalized
 * sourceUrl matches are returned by [findExactOfflineMatch] and allowed to
 * auto-play locally. Fuzzy title/artist/duration matches are exposed separately
 * via [isLikelyOfflineFuzzy] as a UI hint only so a live version or remix is
 * never silently substituted.
 */
class OfflineCatalogMatcher(localTracks: List<MusicTrack>) {

    private val byVideoId = HashMap<String, MusicTrack>()
    private val byNormalizedUrl = HashMap<String, MusicTrack>()
    private val byCleanMeta = HashMap<String, MutableList<MusicTrack>>()

    init {
        for (track in localTracks) {
            if (track.deletedAtMs != 0L) continue
            val isOfflineLocal = track.path != null ||
                track.uri.startsWith("content://") ||
                track.uri.startsWith("file://") ||
                track.album == "Toolz Downloads"
            if (!isOfflineLocal) continue

            val src = track.sourceUrl
            if (!src.isNullOrBlank()) {
                val norm = src.normalizeYoutubeUrl()
                byNormalizedUrl.putIfAbsent(norm, track)
                extractYoutubeVideoId(src)?.let { id ->
                    byVideoId.putIfAbsent(id, track)
                }
            }

            val metaKey = metaKey(track.title, track.artist)
            if (metaKey.isNotBlank()) {
                byCleanMeta.getOrPut(metaKey) { mutableListOf() }.add(track)
            }
        }
    }

    /** Exact canonical video ID or normalized sourceUrl match. Safe for automatic offline playback. */
    fun findExactOfflineMatch(track: CatalogTrack): MusicTrack? {
        extractYoutubeVideoId(track.sourceUrl)?.let { vid ->
            byVideoId[vid]?.let { return it }
        }
        val norm = track.sourceUrl.normalizeYoutubeUrl()
        return byNormalizedUrl[norm]
    }

    fun isDownloadedExact(track: CatalogTrack): Boolean = findExactOfflineMatch(track) != null

    /** Fuzzy hint only (title + primary artist + duration within ±3s). Never auto-plays. */
    fun isLikelyOfflineFuzzy(track: CatalogTrack): Boolean {
        if (isDownloadedExact(track)) return true
        val key = metaKey(track.title, track.artist)
        val candidates = byCleanMeta[key] ?: return false
        return candidates.any { local ->
            track.duration <= 0L || local.duration <= 0L || abs(local.duration - track.duration) <= 3_000L
        }
    }

    companion object {
        private val VIDEO_ID_REGEX = Regex("(?:v=|youtu\\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})")

        fun extractYoutubeVideoId(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return VIDEO_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
        }

        private fun cleanToken(raw: String?): String = raw.orEmpty()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("\\b(official|audio|video|lyrics|lyric|visualizer|hd|4k|topic|vevo|feat|ft)\\b"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

        private fun metaKey(title: String, artist: String?): String {
            val t = cleanToken(title)
            val a = cleanToken(artist).split(' ').firstOrNull().orEmpty()
            return if (t.isBlank()) "" else "$t|$a"
        }
    }
}
