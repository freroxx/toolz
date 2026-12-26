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

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {
    // E2: observe* queries exclude tombstoned rows (deletedAtMs > 0). Internal
    // sync reads (getAllTracksSync/remap/resurrection) stay unfiltered.
    @Query("SELECT * FROM music_tracks WHERE deletedAtMs = 0")
    fun getAllTracks(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM music_tracks WHERE isFavorite = 1 AND deletedAtMs = 0")
    fun getFavoriteTracks(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM music_tracks WHERE lastPlayed > 0 AND deletedAtMs = 0 ORDER BY lastPlayed DESC LIMIT 100")
    fun getRecentlyPlayed(): Flow<List<MusicTrack>>

    @Query("SELECT * FROM music_tracks WHERE totalListenMs > 0 AND deletedAtMs = 0 ORDER BY totalListenMs DESC LIMIT 100")
    fun getMostPlayed(): Flow<List<MusicTrack>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrack(track: MusicTrack): Long

    @Update
    suspend fun updateTrack(track: MusicTrack)

    @Delete
    suspend fun deleteTrack(track: MusicTrack)

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylistById(id: Int): Playlist?

    @Query("SELECT * FROM playlists")
    fun getAllPlaylists(): Flow<List<Playlist>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist)

    @Update
    suspend fun updatePlaylist(playlist: Playlist)

    @Delete
    suspend fun deletePlaylist(playlist: Playlist)
    
    @Query("SELECT * FROM music_tracks WHERE uri = :uri")
    suspend fun getTrackByUri(uri: String): MusicTrack?

    @Query("SELECT * FROM music_tracks WHERE stableId = :stableId LIMIT 1")
    suspend fun getTrackByStableId(stableId: String): MusicTrack?

    @Query("SELECT * FROM music_tracks WHERE sourceUrl = :sourceUrl ORDER BY CASE WHEN path IS NULL THEN 1 ELSE 0 END LIMIT 1")
    suspend fun getTrackBySourceUrl(sourceUrl: String): MusicTrack?

    @Query("SELECT * FROM music_tracks WHERE path = :path")
    suspend fun getTrackByPath(path: String): MusicTrack?

    // P2-15 fix: include album when known + duration>0 guard to reduce "Remastered" clash
    @Query("SELECT * FROM music_tracks WHERE (title = :title AND artist = :artist AND (:album IS NULL OR album = :album) AND (:duration <= 0 OR duration BETWEEN :duration - 2000 AND :duration + 2000)) OR path = :path LIMIT 1")
    suspend fun findDuplicate(title: String, artist: String?, album: String? = null, duration: Long, path: String?): MusicTrack?

    @Query("UPDATE music_tracks SET playCount = playCount + 1, lastPlayed = :timestamp WHERE uri = :uri")
    suspend fun incrementPlayCount(uri: String, timestamp: Long)

    @Query("UPDATE music_tracks SET playCount = playCount + 1, lastPlayed = :timestamp WHERE sourceUrl = :sourceUrl")
    suspend fun incrementPlayCountBySourceUrl(sourceUrl: String, timestamp: Long)

    @Query("UPDATE music_tracks SET totalListenMs = totalListenMs + :deltaMs WHERE uri = :uri")
    suspend fun addListenTime(uri: String, deltaMs: Long)

    @Query("UPDATE music_tracks SET totalListenMs = totalListenMs + :deltaMs WHERE sourceUrl = :sourceUrl")
    suspend fun addListenTimeBySourceUrl(sourceUrl: String, deltaMs: Long)

    // E2 targeted writers: whole-row updateTrack(copy(...)) from a stale read
    // clobbered play stats written after the read. These touch only their own
    // columns, so concurrent counters/AI writes can no longer erase each other.
    @Query("UPDATE music_tracks SET isFavorite = 1 - isFavorite WHERE uri = :uri")
    suspend fun toggleFavorite(uri: String)

    @Query("UPDATE music_tracks SET lrcOffsetMs = :offsetMs WHERE uri = :uri")
    suspend fun setLrcOffset(uri: String, offsetMs: Long)

    @Query("UPDATE music_tracks SET karaokeSingCount = karaokeSingCount + 1 WHERE uri = :uri")
    suspend fun incrementKaraokeSingCount(uri: String)

    @Query("UPDATE music_tracks SET karaokeListenMs = karaokeListenMs + :deltaMs WHERE uri = :uri")
    suspend fun addKaraokeListenMs(uri: String, deltaMs: Long)

    @Query("UPDATE music_tracks SET duration = :duration WHERE uri = :uri AND duration <= 0")
    suspend fun setDurationIfMissing(uri: String, duration: Long)

    @Query("UPDATE music_tracks SET thumbnailUri = :thumbnailUri WHERE uri = :uri")
    suspend fun setThumbnailUri(uri: String, thumbnailUri: String?)

    @Query(
        "UPDATE music_tracks SET aiLyrics = COALESCE(:aiLyrics, aiLyrics), " +
            "aiArtistVitals = COALESCE(:aiArtistVitals, aiArtistVitals), " +
            "aiSongMeaning = COALESCE(:aiSongMeaning, aiSongMeaning), " +
            "aiRecommendationsJson = COALESCE(:aiRecommendationsJson, aiRecommendationsJson), " +
            "lastAiSync = :lastAiSync WHERE uri = :uri"
    )
    suspend fun updateTrackAiFields(
        uri: String,
        aiLyrics: String?,
        aiArtistVitals: String?,
        aiSongMeaning: String?,
        aiRecommendationsJson: String?,
        lastAiSync: Long
    )

    // Scan/download metadata refresh. Never touches user columns (playCount,
    // totalListenMs, lastPlayed, isFavorite, AI fields, lrcOffsetMs, karaoke).
    // Blank stableId/fingerprint and null thumbnail/sourceUrl keep the stored
    // value; duration only advances when the scan actually measured one.
    @Query(
        "UPDATE music_tracks SET title = :title, artist = :artist, album = :album, " +
            "albumId = :albumId, " +
            "duration = CASE WHEN :duration > 0 THEN :duration ELSE duration END, " +
            "thumbnailUri = COALESCE(:thumbnailUri, thumbnailUri), " +
            "path = :path, sourceUrl = COALESCE(:sourceUrl, sourceUrl), " +
            "stableId = CASE WHEN :stableId = '' THEN stableId ELSE :stableId END, " +
            "fingerprint = CASE WHEN :fingerprint = '' THEN fingerprint ELSE :fingerprint END, " +
            "sizeBytes = :sizeBytes, lastSeenMs = :lastSeenMs, deletedAtMs = :deletedAtMs " +
            "WHERE uri = :uri"
    )
    suspend fun updateTrackMetadata(
        uri: String,
        title: String,
        artist: String?,
        album: String?,
        albumId: Long,
        duration: Long,
        thumbnailUri: String?,
        path: String?,
        sourceUrl: String?,
        stableId: String,
        fingerprint: String,
        sizeBytes: Long,
        lastSeenMs: Long,
        deletedAtMs: Long
    )

    // Tag-edit write (title/artist/album + cover + embedded lyrics). Fingerprint
    // is recomputed by the caller from the edited fields.
    @Query(
        "UPDATE music_tracks SET title = :title, artist = :artist, album = :album, " +
            "thumbnailUri = COALESCE(:thumbnailUri, thumbnailUri), " +
            "aiLyrics = COALESCE(:aiLyrics, aiLyrics), lastAiSync = :lastAiSync, " +
            "fingerprint = CASE WHEN :fingerprint = '' THEN fingerprint ELSE :fingerprint END " +
            "WHERE uri = :uri"
    )
    suspend fun updateTrackTags(
        uri: String,
        title: String,
        artist: String?,
        album: String?,
        thumbnailUri: String?,
        aiLyrics: String?,
        lastAiSync: Long,
        fingerprint: String
    )

    // User-data columns only — used when merging a source row into a live
    // destination row (scan migrate / backup restore) without touching the
    // destination's metadata.
    @Query(
        "UPDATE music_tracks SET playCount = :playCount, totalListenMs = :totalListenMs, " +
            "lastPlayed = :lastPlayed, isFavorite = :isFavorite, " +
            "aiLyrics = :aiLyrics, aiArtistVitals = :aiArtistVitals, " +
            "aiSongMeaning = :aiSongMeaning, aiRecommendationsJson = :aiRecommendationsJson, " +
            "lastAiSync = :lastAiSync, lrcOffsetMs = :lrcOffsetMs, karaokeSingCount = :karaokeSingCount, " +
            "karaokeListenMs = :karaokeListenMs " +
            "WHERE uri = :uri"
    )
    suspend fun updateUserData(
        uri: String,
        playCount: Int,
        totalListenMs: Long,
        lastPlayed: Long,
        isFavorite: Boolean,
        aiLyrics: String?,
        aiArtistVitals: String?,
        aiSongMeaning: String?,
        aiRecommendationsJson: String?,
        lastAiSync: Long,
        lrcOffsetMs: Long,
        karaokeSingCount: Int,
        karaokeListenMs: Long = 0L
    )

    @Query("UPDATE music_tracks SET deletedAtMs = :deletedAtMs WHERE uri = :uri")
    suspend fun tombstoneTrack(uri: String, deletedAtMs: Long)

    @Query("DELETE FROM music_tracks WHERE uri = :uri")
    suspend fun deleteTrackByUri(uri: String)

    @Query("SELECT * FROM music_tracks")
    suspend fun getAllTracksSync(): List<MusicTrack>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylists(playlists: List<Playlist>)
    @Query("SELECT * FROM playlists")
    suspend fun getAllPlaylistsSync(): List<Playlist>

    // ── Toolz Music Wrapped permanent event log ──
    @Insert
    suspend fun insertPlayEvent(event: MusicPlayEvent)

    @Insert
    suspend fun insertPlayEvents(events: List<MusicPlayEvent>)

    @Query("SELECT * FROM music_play_events ORDER BY startedAtMs DESC")
    suspend fun getAllPlayEventsSync(): List<MusicPlayEvent>

    @Query("SELECT * FROM music_play_events WHERE yearMonth >= :fromYm AND yearMonth <= :toYm ORDER BY startedAtMs DESC")
    suspend fun getPlayEventsInRange(fromYm: Int, toYm: Int): List<MusicPlayEvent>

    @Query("SELECT COUNT(*) FROM music_play_events")
    suspend fun getPlayEventCount(): Int

    @Query(
        "SELECT * FROM music_play_events " +
            "WHERE trackUri = :uri " +
            "OR (:stableId != '' AND stableId = :stableId) " +
            "OR (:fingerprint != '' AND fingerprint = :fingerprint) " +
            "ORDER BY startedAtMs DESC"
    )
    suspend fun getPlayEventsForTrack(uri: String, stableId: String, fingerprint: String): List<MusicPlayEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<MusicTrack>)

    // P0-01 fix: atomic URI migration + playlist repair in a single transaction.
    // Crash between deleteTrackByUri and insertTrack or playlist updates left
    // playlists referencing a deleted URI — now either all succeed or none.
    @Transaction
    suspend fun atomicMigrateUri(oldUri: String, newTrack: MusicTrack) {
        if (oldUri == newTrack.uri) {
            updateTrackMetadata(
                uri = newTrack.uri,
                title = newTrack.title,
                artist = newTrack.artist,
                album = newTrack.album,
                albumId = newTrack.albumId,
                duration = newTrack.duration,
                thumbnailUri = newTrack.thumbnailUri,
                path = newTrack.path,
                sourceUrl = newTrack.sourceUrl,
                stableId = newTrack.stableId,
                fingerprint = newTrack.fingerprint,
                sizeBytes = newTrack.sizeBytes,
                lastSeenMs = newTrack.lastSeenMs,
                deletedAtMs = 0L
            )
            return
        }
        val source = getTrackByUri(oldUri)
        val destination = getTrackByUri(newTrack.uri)
        if (destination != null) {
            // E2 P1 trap fix: the destination row already exists (re-indexed or
            // re-downloaded copy). The old IGNORE-insert silently dropped it and
            // the source's stats with it — merge the source's user data into the
            // destination, refresh its metadata from newTrack, then drop source.
            if (source != null) {
                val merged = mergeUserData(destination, source)
                updateUserData(
                    uri = merged.uri,
                    playCount = merged.playCount,
                    totalListenMs = merged.totalListenMs,
                    lastPlayed = merged.lastPlayed,
                    isFavorite = merged.isFavorite,
                    aiLyrics = merged.aiLyrics,
                    aiArtistVitals = merged.aiArtistVitals,
                    aiSongMeaning = merged.aiSongMeaning,
                    aiRecommendationsJson = merged.aiRecommendationsJson,
                    lastAiSync = merged.lastAiSync,
                    lrcOffsetMs = merged.lrcOffsetMs,
                    karaokeSingCount = merged.karaokeSingCount,
                    karaokeListenMs = merged.karaokeListenMs
                )
                deleteTrackByUri(oldUri)
            }
            updateTrackMetadata(
                uri = newTrack.uri,
                title = newTrack.title,
                artist = newTrack.artist,
                album = newTrack.album,
                albumId = newTrack.albumId,
                duration = newTrack.duration,
                thumbnailUri = newTrack.thumbnailUri,
                path = newTrack.path,
                sourceUrl = newTrack.sourceUrl,
                stableId = newTrack.stableId,
                fingerprint = newTrack.fingerprint,
                sizeBytes = newTrack.sizeBytes,
                lastSeenMs = newTrack.lastSeenMs,
                deletedAtMs = 0L
            )
        } else {
            // Build the inserted row from a FRESH source read (inside this tx)
            // plus the caller's new metadata — never the caller's snapshot,
            // whose user-data fields may be stale. Source hard-deleted
            // mid-scan: skip the insert entirely (no zombie row).
            val freshSource = getTrackByUri(oldUri)
            if (freshSource != null) {
                deleteTrackByUri(oldUri)
                insertTrack(
                    freshSource.copy(
                        uri = newTrack.uri,
                        title = newTrack.title,
                        artist = newTrack.artist,
                        album = newTrack.album,
                        albumId = newTrack.albumId,
                        duration = newTrack.duration,
                        thumbnailUri = newTrack.thumbnailUri,
                        path = newTrack.path,
                        sourceUrl = newTrack.sourceUrl,
                        stableId = newTrack.stableId,
                        fingerprint = newTrack.fingerprint,
                        sizeBytes = newTrack.sizeBytes,
                        lastSeenMs = newTrack.lastSeenMs,
                        deletedAtMs = 0L
                    )
                )
            }
        }
        val playlists = getAllPlaylistsSync()
        playlists.forEach { pl ->
            if (pl.trackUris.contains(oldUri)) {
                updatePlaylist(
                    pl.copy(
                        trackUris = pl.trackUris
                            .map { if (it == oldUri) newTrack.uri else it }
                            .distinct()
                    )
                )
            }
        }
    }

    @Transaction
    suspend fun atomicDeleteTrackAndCleanPlaylists(track: MusicTrack) {
        deleteTrack(track)
        val playlists = getAllPlaylistsSync()
        playlists.forEach { pl ->
            if (pl.trackUris.contains(track.uri)) {
                updatePlaylist(pl.copy(trackUris = pl.trackUris - track.uri))
            }
        }
    }
}
