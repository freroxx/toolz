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

package com.frerox.toolz.ui.screens.media.ai

import java.util.Locale
import kotlin.math.abs

/**
 * Pure, testable lyrics query normalization, candidate confidence scoring,
 * sync detection, and hardened LRC parsing (supports multi-timestamp lines,
 * `[offset:+/-ms]` headers, and `<mm:ss.xx>word` enhanced word timing).
 */
object LyricsEngine {

    private val SYNC_TIMESTAMP_REGEX = Regex("\\[\\d{1,2}:\\d{2}[.:|]\\d{1,3}]")
    private val LINE_TAG_REGEX = Regex("^((?:\\[\\d{1,2}:\\d{2}[.:|]\\d{1,3}])+)(.*)$")
    private val SINGLE_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})[.:|](\\d{1,3})]")
    private val WORD_TAG_REGEX = Regex("<(\\d{1,2}):(\\d{2})[.:|](\\d{1,3})>([^<]*)")
    private val OFFSET_TAG_REGEX = Regex("(?i)\\[offset:\\s*([+-]?\\d+)\\s*]")
    private val DASH_SPLIT_REGEX = Regex("\\s+[-–—]\\s+")

    data class NormalizedQuery(val title: String, val artist: String)

    fun normalizeQuery(rawTitle: String, rawArtist: String): NormalizedQuery {
        var artist = rawArtist
            .replace(Regex("(?i)\\s*-\\s*topic$"), "")
            .replace(Regex("(?i)\\bvevo\\b"), "")
            .trim()
        if (artist.equals("Unknown Artist", true) || artist.equals("Unknown", true) || artist.equals("<unknown>", true)) {
            artist = ""
        }

        var title = rawTitle
            .replace(Regex("(?i)\\.(mp3|m4a|flac|wav|aac|ogg|opus|wma)$"), "")
            .replace(Regex("^\\d{1,3}[\\s._-]+"), "")
            .replace('_', ' ')
            .trim()

        if (artist.isBlank() && DASH_SPLIT_REGEX.containsMatchIn(title)) {
            val parts = title.split(DASH_SPLIT_REGEX, 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                artist = parts[0].trim()
                title = parts[1].trim()
            }
        }

        title = title
            .replace(Regex("(?i)\\([^)]*\\)"), " ")
            .replace(Regex("(?i)\\[[^]]*]"), " ")
            .replace(Regex("(?i)-?\\s*(official|lyric|lyrics|music|audio|hd|4k|video|visualizer)\\b.*"), " ")
            .replace(Regex("(?i)\\b(feat|ft|featuring)\\.?\\s+.*"), " ")
            .replace(Regex("(?i)\\bremaster(ed)?\\b.*"), " ")
            .replace(Regex("(?i)\\s+"), " ")
            .trim()

        return NormalizedQuery(title = title, artist = artist)
    }

    fun isSyncedLrc(content: String?): Boolean {
        if (content.isNullOrBlank()) return false
        return SYNC_TIMESTAMP_REGEX.containsMatchIn(content)
    }

    /**
     * Scores a lyrics API candidate so a wrong artist's synced lyrics never beats
     * the right song's accurate match.
     */
    fun scoreCandidate(
        candidateTitle: String?,
        candidateArtist: String?,
        candidateDurationSec: Double?,
        hasSynced: Boolean,
        hasPlain: Boolean,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long
    ): Double {
        if (!hasSynced && !hasPlain) return Double.NEGATIVE_INFINITY
        var score = 0.0

        val ntTarget = normalizeTokenString(targetTitle)
        val ntCand = normalizeTokenString(candidateTitle.orEmpty())
        val naTarget = normalizeTokenString(targetArtist)
        val naCand = normalizeTokenString(candidateArtist.orEmpty())

        // Title match (essential)
        score += when {
            ntTarget.isNotEmpty() && ntCand == ntTarget -> 60.0
            ntTarget.isNotEmpty() && (ntCand.contains(ntTarget) || ntTarget.contains(ntCand)) -> 38.0
            else -> {
                val overlap = tokenOverlap(ntTarget, ntCand)
                if (overlap < 0.35 && targetArtist.isBlank()) return Double.NEGATIVE_INFINITY
                overlap * 40.0
            }
        }

        // Artist match
        if (naTarget.isNotEmpty()) {
            score += when {
                naCand == naTarget -> 45.0
                naCand.contains(naTarget) || naTarget.contains(naCand) -> 30.0
                else -> {
                    val overlap = tokenOverlap(naTarget, naCand)
                    if (overlap > 0.0) overlap * 24.0 else -30.0
                }
            }
        }

        // Duration match
        if (targetDurationMs > 0L && candidateDurationSec != null && candidateDurationSec > 0.0) {
            val targetSec = targetDurationMs / 1000.0
            val diff = abs(candidateDurationSec - targetSec)
            score += when {
                diff <= 3.0 -> 25.0
                diff <= 8.0 -> 15.0
                diff <= 15.0 -> 5.0
                diff <= 30.0 -> -10.0
                else -> -35.0
            }
        }

        // Prefer synced lyrics when match quality is already strong.
        if (hasSynced) score += 18.0
        else if (hasPlain) score += 4.0

        return score
    }

    fun parseLrc(lrc: String, extraOffsetMs: Long = 0L): List<LyricsLine> {
        if (lrc.isBlank()) return emptyList()
        val normalized = lrc.replace("\r\n", "\n").replace('\r', '\n')
        val headerOffsetMs = OFFSET_TAG_REGEX.find(normalized)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val totalOffset = headerOffsetMs + extraOffsetMs

        val rawEntries = ArrayList<Pair<Long, String>>()
        for (raw in normalized.lineSequence()) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val m = LINE_TAG_REGEX.find(trimmed) ?: continue
            val tagCluster = m.groupValues[1]
            val remainder = m.groupValues[2]
            for (tag in SINGLE_TAG_REGEX.findAll(tagCluster)) {
                val timeMs = parseMsGroup(tag.groupValues[1], tag.groupValues[2], tag.groupValues[3])
                    ?: continue
                rawEntries.add(((timeMs + totalOffset).coerceAtLeast(0L)) to remainder)
            }
        }

        if (rawEntries.isEmpty()) return emptyList()
        rawEntries.sortBy { it.first }

        val lines = ArrayList<LyricsLine>(rawEntries.size)
        rawEntries.forEachIndexed { idx, (startTime, remainder) ->
            val wordMatches = WORD_TAG_REGEX.findAll(remainder).toList()
            if (wordMatches.isNotEmpty()) {
                val words = ArrayList<LyricsWord>(wordMatches.size)
                wordMatches.forEachIndexed { wIdx, wm ->
                    val wStartRaw = parseMsGroup(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3])
                        ?: startTime
                    val wStart = (wStartRaw + totalOffset).coerceAtLeast(0L)
                    val text = wm.groupValues[4].trim()
                    val dur = if (wIdx < wordMatches.size - 1) {
                        val nm = wordMatches[wIdx + 1]
                        val nextRaw = parseMsGroup(nm.groupValues[1], nm.groupValues[2], nm.groupValues[3])
                            ?: (wStartRaw + 600L)
                        (nextRaw - wStartRaw).coerceIn(120L, 6_000L)
                    } else 800L
                    if (text.isNotEmpty()) {
                        words.add(LyricsWord(text, wStart, dur))
                    }
                }
                val plainContent = remainder.replace(WORD_TAG_REGEX, "$4").trim()
                lines.add(LyricsLine(startTime, plainContent, words))
            } else {
                val content = remainder.trim()
                val wordList = content.split(Regex("\\s+")).filter { it.isNotBlank() }
                val words = ArrayList<LyricsWord>(wordList.size)
                if (wordList.isNotEmpty()) {
                    val nextStart = rawEntries.getOrNull(idx + 1)?.first
                    val lineDur = if (nextStart != null && nextStart > startTime) {
                        (nextStart - startTime).coerceIn(1_000L, 8_000L)
                    } else 4_500L
                    val wordDur = (lineDur / wordList.size).coerceAtLeast(100L)
                    wordList.forEachIndexed { i, w ->
                        words.add(LyricsWord(w, startTime + i * wordDur, wordDur, KaraokeWordStatus.PENDING))
                    }
                }
                lines.add(LyricsLine(startTime, content, words))
            }
        }
        return lines
    }

    private fun parseMsGroup(minStr: String, secStr: String, fracStr: String): Long? {
        val min = minStr.toLongOrNull() ?: return null
        val sec = secStr.toLongOrNull() ?: return null
        val frac = fracStr.toLongOrNull() ?: return null
        val ms = when (fracStr.length) {
            1 -> frac * 100L
            2 -> frac * 10L
            else -> frac.coerceAtMost(999L)
        }
        return min * 60_000L + sec * 1_000L + ms
    }

    private fun normalizeTokenString(input: String): String = input
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun tokenOverlap(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val setA = a.split(' ').toSet()
        val setB = b.split(' ').toSet()
        val common = setA.intersect(setB).size.toDouble()
        return common / maxOf(setA.size, setB.size).coerceAtLeast(1)
    }
}
