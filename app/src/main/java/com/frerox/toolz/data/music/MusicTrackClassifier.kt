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

data class TrackClassification(
    val isRealSong: Boolean,
    val confidence: Float,
    val platformCategory: String? = null,
    val reason: String? = null
)

/**
 * Classifies audio rows as real songs vs non-music audio (messaging voice notes,
 * call recordings, notifications, ringtones, alarms, short clips).
 *
 * Folder blocklists strictly match WHOLE path segments (exact folder names),
 * never substrings, so real music folders such as "Guitar" or "Studio Recordings"
 * are never accidentally filtered out.
 */
object MusicTrackClassifier {

    private val BLOCKED_FOLDER_SEGMENTS: Map<String, String> = mapOf(
        "whatsapp audio" to "WhatsApp",
        "whatsapp voice notes" to "WhatsApp",
        "whatsapp documents" to "WhatsApp",
        "telegram audio" to "Telegram",
        "telegram voice" to "Telegram",
        "voice notes" to "Voice Note",
        "voicenotes" to "Voice Note",
        "voicerecorder" to "Voice Recording",
        "voice recorder" to "Voice Recording",
        "sound_recorder" to "Voice Recording",
        "sound recorder" to "Voice Recording",
        "call recordings" to "Call Recording",
        "callrecording" to "Call Recording",
        "callrecordings" to "Call Recording",
        "call_rec" to "Call Recording",
        "call rec" to "Call Recording",
        "recordings" to "Recording",
        "notifications" to "Notification",
        "ringtones" to "Ringtone",
        "alarms" to "Alarm",
        "ui" to "System Sound",
        "podcasts" to "Podcast",
        "audiobooks" to "Audiobook",
        "dcim" to "Camera Clip",
        "screenshots" to "Screen Clip",
        "discord" to "Discord",
        "signal" to "Signal",
        "viber" to "Viber",
        "slack" to "Slack",
        "messenger" to "Messenger",
        "sent" to "Sent Media"
    )

    private val FILENAME_BLOCK_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("^ptt-\\d+.*", RegexOption.IGNORE_CASE) to "WhatsApp",
        Regex("^aud-\\d+.*", RegexOption.IGNORE_CASE) to "WhatsApp",
        Regex("^wa\\d+.*", RegexOption.IGNORE_CASE) to "WhatsApp",
        Regex("^vn[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Voice Note",
        Regex("^rec[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Voice Recording",
        Regex("^call[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Call Recording",
        Regex("^voice[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Voice Note",
        Regex("^msg[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Message Audio",
        Regex("^memo[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Voice Memo",
        Regex("^clip[_-]?\\d+.*", RegexOption.IGNORE_CASE) to "Clip",
        Regex("^audio-\\d{4}-\\d{2}-\\d{2}.*", RegexOption.IGNORE_CASE) to "Voice Recording",
        Regex(".*whatsapp.*", RegexOption.IGNORE_CASE) to "WhatsApp"
    )

    private val UNKNOWN_ARTISTS = setOf("", "unknown", "unknown artist", "<unknown>")
    private val UNKNOWN_ALBUMS = setOf("", "unknown", "unknown album", "<unknown>")

    fun classify(
        track: MusicTrack,
        inUserPlaylist: Boolean = false
    ): TrackClassification {
        // Explicit user signals always keep a track classified as real music.
        if (track.isFavorite || track.karaokeSingCount > 0 || inUserPlaylist || track.playCount >= 2) {
            return TrackClassification(isRealSong = true, confidence = 1.0f)
        }

        // Catalog / downloaded Toolz songs are always music.
        if (track.album == "Toolz Downloads" || (!track.sourceUrl.isNullOrBlank() && track.path == null)) {
            return TrackClassification(isRealSong = true, confidence = 0.96f)
        }

        val path = track.path.orEmpty()
        val segments = path
            .replace('\\', '/')
            .split('/')
            .dropLast(1) // folder segments only, excluding filename
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }

        val fileName = path
            .replace('\\', '/')
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .ifBlank { track.title }
            .trim()

        // 1. Check whole-segment folder matches.
        for (segment in segments) {
            val platform = BLOCKED_FOLDER_SEGMENTS[segment]
            if (platform != null) {
                return TrackClassification(
                    isRealSong = false,
                    confidence = 0.95f,
                    platformCategory = platform,
                    reason = "Folder \"$segment\""
                )
            }
        }

        // Check WhatsApp nested media folders explicitly (e.g. "Android/media/com.whatsapp/...")
        if (segments.any { it == "com.whatsapp" || it == "com.whatsapp.w4b" }) {
            return TrackClassification(
                isRealSong = false,
                confidence = 0.97f,
                platformCategory = "WhatsApp",
                reason = "WhatsApp media directory"
            )
        }

        // 2. Check filename / title patterns typical of voice notes & recordings.
        for ((regex, platform) in FILENAME_BLOCK_PATTERNS) {
            if (regex.matches(fileName) || regex.matches(track.title.trim())) {
                return TrackClassification(
                    isRealSong = false,
                    confidence = 0.90f,
                    platformCategory = platform,
                    reason = "Filename pattern"
                )
            }
        }

        // 3. Weighted music quality heuristics.
        var score = 0.50f
        val artistNorm = track.artist.orEmpty().trim().lowercase(Locale.ROOT)
        val albumNorm = track.album.orEmpty().trim().lowercase(Locale.ROOT)
        val hasKnownArtist = artistNorm !in UNKNOWN_ARTISTS
        val hasKnownAlbum = albumNorm !in UNKNOWN_ALBUMS && albumNorm != "toolz downloads"
        val hasThumb = !track.thumbnailUri.isNullOrBlank()
        val durationMs = track.duration

        if (hasThumb) score += 0.22f
        if (hasKnownArtist) score += 0.14f
        if (hasKnownAlbum) score += 0.10f

        when {
            durationMs in 90_000L..480_000L -> score += 0.18f // 1m30s - 8m sweet spot
            durationMs in 45_000L until 90_000L -> score += 0.04f
            durationMs in 480_001L..900_000L -> score -= 0.04f
            durationMs in 1L until 30_000L -> score -= 0.35f // notification / jingle / snippet
            durationMs in 30_000L until 45_000L -> score -= 0.18f
            durationMs > 1_800_000L -> score -= 0.22f // > 30m (likely podcast/recording/mix)
        }

        // Rough bitrate check (only when both duration & size are known)
        if (durationMs >= 10_000L && track.sizeBytes > 0L) {
            val kbps = (track.sizeBytes * 8.0) / durationMs
            if (kbps < 40.0) {
                score -= 0.18f // typical low-bitrate speech/PTT audio
            } else if (kbps >= 112.0) {
                score += 0.08f
            }
        }

        // Music folder mild bonus (exact segment match)
        if (segments.any { it == "music" || it == "songs" || it == "albums" }) {
            score += 0.12f
        }

        val clamped = score.coerceIn(0f, 1f)
        val isReal = clamped >= 0.45f
        val reason = if (!isReal) {
            when {
                durationMs in 1L until 30_000L -> "Short audio clip"
                durationMs > 1_800_000L -> "Long recording"
                !hasKnownArtist && !hasKnownAlbum && !hasThumb -> "Missing music metadata"
                else -> "Low music confidence"
            }
        } else null

        return TrackClassification(
            isRealSong = isReal,
            confidence = if (isReal) clamped else 1f - clamped,
            platformCategory = if (!isReal && durationMs in 1L until 30_000L) "Short Clip" else null,
            reason = reason
        )
    }
}
