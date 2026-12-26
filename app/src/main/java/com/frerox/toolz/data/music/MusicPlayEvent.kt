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

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Permanent, silent listening-history event backing the upcoming Toolz Music Wrapped feature.
 *
 * Intentionally NEVER pruned when a file is deleted or re-indexed on media scans.
 * Stores snapshot metadata (title/artist/album/fingerprint/stableId) so Wrapped stays
 * 100% accurate even after tracks are removed or restored from backups.
 */
@Entity(
    tableName = "music_play_events",
    indices = [
        Index(value = ["yearMonth"]),
        Index(value = ["startedAtMs"]),
        Index(value = ["stableId"]),
        Index(value = ["fingerprint"]),
        Index(value = ["artist"])
    ]
)
data class MusicPlayEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackUri: String,
    val stableId: String = "",
    val fingerprint: String = "",
    val title: String,
    val artist: String = "",
    val album: String = "",
    val sourceUrl: String? = null,
    val folderName: String = "",
    val durationMs: Long = 0L,
    val listenedMs: Long = 0L,
    val completionRatio: Float = 0f,
    val wasSkipped: Boolean = false,
    val wasCompleted: Boolean = false,
    val isFavoriteAtTime: Boolean = false,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val yearMonth: Int,
    val hourOfDay: Int,
    val dayOfWeek: Int,
    val playbackSpeed: Float = 1.0f,
    val equalizerPreset: String = "Flat",
    @ColumnInfo(defaultValue = "'NORMAL'")
    val mode: String = "NORMAL",
    val karaokeScore: Int? = null,
    val isOffline: Boolean = true
) {
    /** Deterministic dedupe key for idempotent backup restore. */
    fun backupKey(): String = "$startedAtMs|${stableId.ifBlank { fingerprint.ifBlank { title } }}|$listenedMs"
}

data class WrappedSummary(
    val totalListenMs: Long,
    val totalPlays: Int,
    val completedPlays: Int,
    val skippedPlays: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val topTracks: List<Pair<String, Long>>,
    val topArtists: List<Pair<String, Long>>,
    val topAlbums: List<Pair<String, Long>>,
    val peakHourOfDay: Int?,
    val peakDayOfWeek: Int?,
    val karaokeSessions: Int,
    val karaokeListenMs: Long,
    val averageKaraokeScore: Int?,
    val onlineListenMs: Long,
    val offlineListenMs: Long
)
