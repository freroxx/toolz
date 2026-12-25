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

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "music_tracks",
    indices = [
        Index(value = ["lastPlayed"]),
        Index(value = ["playCount"]),
        Index(value = ["totalListenMs"]),
        Index(value = ["sourceUrl"]),
        Index(value = ["path"]),
        Index(value = ["stableId"]),
        Index(value = ["fingerprint"]),
        Index(value = ["deletedAtMs"])
    ]
)
data class MusicTrack(
    @PrimaryKey val uri: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val albumId: Long = -1,
    val duration: Long,
    val thumbnailUri: String? = null,
    val isFavorite: Boolean = false,
    val lastPlayed: Long = 0L,
    val playCount: Int = 0,
    // Actual time spent listening (foreground + background playback). "Most
    // played" ranks by this instead of completion count, so a long favourite
    // that is usually skipped halfway does not outrank a song played through.
    @ColumnInfo(defaultValue = "0")
    val totalListenMs: Long = 0L,
    val path: String? = null,
    val sourceUrl: String? = null,
    val dateAdded: Long = java.lang.System.currentTimeMillis(),
    // Stable business key (hash of path|sourceUrl) — URI can change on re-index, this persists
    val stableId: String = "",
    // P3-14 per-track LRC offset in ms (−2000..+2000) for manual sync
    val lrcOffsetMs: Long = 0L,
    // AI Cache Fields
    val aiLyrics: String? = null,
    val aiArtistVitals: String? = null,
    val aiSongMeaning: String? = null,
    val aiRecommendationsJson: String? = null, // Store list of recommendations as JSON string
    val lastAiSync: Long = 0L,
    val karaokeSingCount: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val karaokeListenMs: Long = 0L,
    // E2 (v77): content fingerprint title|artist|album|duration|size (normalized),
    // or a sourceUrl variant for downloads. Anchors scan/backup matching when the
    // content:// URI changes on re-index.
    @ColumnInfo(defaultValue = "''")
    val fingerprint: String = "",
    @ColumnInfo(defaultValue = "0")
    val sizeBytes: Long = 0L,
    // E2 (v77): last scan that saw this track; 0 = never seen by a v77+ scan.
    @ColumnInfo(defaultValue = "0")
    val lastSeenMs: Long = 0L,
    // E2 (v77): tombstone — pruned-from-scan tracks stay (with user stats) until
    // an explicit user delete; 0 = alive. Queries exclude tombstoned rows.
    @ColumnInfo(defaultValue = "0")
    val deletedAtMs: Long = 0L
)

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val thumbnailUri: String? = null,
    val trackUris: List<String> = emptyList(),
    val isSystemPlaylist: Boolean = false,
    val createdAt: Long = java.lang.System.currentTimeMillis()
)
