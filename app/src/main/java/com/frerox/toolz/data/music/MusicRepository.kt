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

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicDao: MusicDao
) {

    val allTracks: Flow<List<MusicTrack>> = musicDao.getAllTracks()
    val allPlaylists: Flow<List<Playlist>> = musicDao.getAllPlaylists()
    val favoriteTracks: Flow<List<MusicTrack>> = musicDao.getFavoriteTracks()
    val recentlyPlayed: Flow<List<MusicTrack>> = musicDao.getRecentlyPlayed()
    val mostPlayed: Flow<List<MusicTrack>> = musicDao.getMostPlayed()

    private var liveObserver: ContentObserver? = null
    private var debounceJob: Job? = null
    private var lastThumbFixMs: Long = 0L

    fun hasAudioPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager())
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager())
        }
    }

    /**
     * Registers a MediaStore ContentObserver for real-time live refresh
     * whenever audio files are added, modified, moved, or deleted on the device.
     * P0-06 fix: paired with [stopLiveObserver] to avoid leaks on rotation/recreate.
     */
    fun startLiveObserver(scope: CoroutineScope) {
        if (liveObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                if (!hasAudioPermission()) return
                debounceJob?.cancel()
                debounceJob = scope.launch(Dispatchers.IO) {
                    delay(1200) // Debounce rapid file events
                    runCatching { scanDeviceForMusic() }
                }
            }
        }
        liveObserver = observer
        try {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        } catch (e: Exception) {
            android.util.Log.w("MusicRepository", "registerContentObserver failed", e)
        }
    }

    /**
     * P0-06 fix: unregisters the observer and cancels pending debounce.
     * Must be called from ViewModel.onCleared / Service.onDestroy as appropriate.
     */
    fun stopLiveObserver() {
        liveObserver?.let { observer ->
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (e: Exception) {
                android.util.Log.w("MusicRepository", "unregisterContentObserver failed", e)
            }
            liveObserver = null
        }
        debounceJob?.cancel()
        debounceJob = null
    }

    suspend fun getTrackByUri(uri: String): MusicTrack? = withContext(Dispatchers.IO) {
        musicDao.getTrackByUri(uri)
    }

    suspend fun getTrackBySourceUrl(sourceUrl: String): MusicTrack? = withContext(Dispatchers.IO) {
        musicDao.getTrackBySourceUrl(sourceUrl)
    }

    suspend fun getTrackByStableId(stableId: String): MusicTrack? = withContext(Dispatchers.IO) {
        if (stableId.isBlank()) null else musicDao.getTrackByStableId(stableId)
    }

    /**
     * User-first queue resolution: MediaStore re-index changes content:// IDs,
     * so a saved URI alone is not enough. Try URI → sourceUrl → stableId, in
     * that order, so pocket-resume and widget restores survive re-index.
     */
    suspend fun resolveTrackForPlayback(
        uri: String,
        sourceUrl: String? = null,
        stableId: String? = null
    ): MusicTrack? = withContext(Dispatchers.IO) {
        musicDao.getTrackByUri(uri)?.let { return@withContext it }
        if (!sourceUrl.isNullOrBlank()) {
            musicDao.getTrackBySourceUrl(sourceUrl)?.let { return@withContext it }
        }
        if (!stableId.isNullOrBlank()) {
            musicDao.getTrackByStableId(stableId)?.let { return@withContext it }
        }
        null
    }

    suspend fun getPlaylistById(id: Int): Playlist? = withContext(Dispatchers.IO) {
        musicDao.getPlaylistById(id)
    }

    private fun computeStableId(path: String?, sourceUrl: String?, uri: String, title: String, artist: String?): String {
        // P-Quality: reduce hashCode collision via SHA chunk (still cheap determinism)
        val base = path?.takeIf { it.isNotBlank() } ?: sourceUrl?.takeIf { it.isNotBlank() } ?: uri
        val raw = "$base|${title.trim()}|${artist?.trim() ?: ""}"
        // Use SHA-256 hex take 16 char + hash suffix for human uniqueness without full length
        return try {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            val hex = md.digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
            "${hex}_${raw.hashCode().toString(36)}"
        } catch (_: Exception) {
            "${base.hashCode()}_${title.hashCode()}_${artist.hashCode()}"
        }
    }

    suspend fun updateTrackAiData(
        uri: String,
        lyrics: String? = null,
        vitals: String? = null,
        meaning: String? = null,
        recommendationsJson: String? = null
    ) = withContext(Dispatchers.IO) {
        // E2: targeted AI-fields update — a null param keeps the stored value
        // (COALESCE in SQL), so a stale read can no longer clobber play stats.
        musicDao.updateTrackAiFields(
            uri = uri,
            aiLyrics = lyrics,
            aiArtistVitals = vitals,
            aiSongMeaning = meaning,
            aiRecommendationsJson = recommendationsJson,
            lastAiSync = System.currentTimeMillis()
        )
    }

    private fun getArtworkStorageDir(): File {
        val dir = File(context.filesDir, "album_thumbs")
        if (!dir.exists() && !dir.mkdirs()) {
            android.util.Log.w("MusicRepository", "getArtworkStorageDir: failed to create $dir")
        }
        return dir
    }

    private fun isThumbnailValid(thumbUri: String?): Boolean {
        if (thumbUri.isNullOrBlank()) return false
        if (thumbUri.startsWith("content://media/external/audio/albumart")) return false
        if (thumbUri.startsWith("file://")) {
            val filePath = Uri.parse(thumbUri).path ?: return false
            val file = File(filePath)
            // P2-09 fix: use canonicalPath for cache check (encoded paths could bypass contains)
            val canonical = runCatching { file.canonicalPath }.getOrDefault(filePath)
            return file.exists() && file.length() > 0 && !canonical.contains("/cache/")
        }
        return true
    }

    private fun getEmbeddedArtworkUri(uri: Uri, path: String? = null, albumId: Long = -1, forceRefresh: Boolean = false): String? {
        val thumbsDir = getArtworkStorageDir()
        val uniqueKey = "${path ?: uri.toString()}_${albumId}".hashCode()
        val targetFile = File(thumbsDir, "thumb_${uniqueKey}.jpg")

        // Unless forced, serve the cached extraction. forceRefresh is used right after
        // a file rewrite so the cache can't serve stale pre-edit artwork.
        if (!forceRefresh && targetFile.exists() && targetFile.length() > 0) {
            return Uri.fromFile(targetFile).toString()
        }

        // 1. Try extracting embedded picture via MediaMetadataRetriever
        val retriever = MediaMetadataRetriever()
        try {
            if (path != null && File(path).exists()) {
                retriever.setDataSource(path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val artwork = retriever.embeddedPicture
            if (artwork != null && artwork.isNotEmpty()) {
                FileOutputStream(targetFile).use { it.write(artwork) }
                return Uri.fromFile(targetFile).toString()
            }
        } catch (e: Exception) {
            android.util.Log.d("MusicRepository", "embeddedPicture failed for $uri: ${e.message}")
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }

        // P1 thumb ordering: albumArt before loadThumbnail (binder cheaper)
        // 2. Fallback to MediaStore album art URI if available
        if (albumId >= 0) {
            val albumArt = getAlbumArtUri(albumId)
            if (albumArt != null) {
                try {
                    context.contentResolver.openInputStream(albumArt)?.use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (targetFile.exists() && targetFile.length() > 0) {
                        return Uri.fromFile(targetFile).toString()
                    }
                } catch (e: Exception) {}
            }
        }

        // 3. Last resort: ContentResolver.loadThumbnail on Android 10+ (Q+) — binder heavy so last
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
            try {
                val bitmap = context.contentResolver.loadThumbnail(uri, Size(512, 512), null)
                FileOutputStream(targetFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                return Uri.fromFile(targetFile).toString()
            } catch (e: Exception) {}
        }

        return null
    }

    private fun getAlbumArtUri(albumId: Long): Uri? {
        if (albumId < 0) return null
        return ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        )
    }

    suspend fun scanDeviceForMusic(): List<MusicTrack> = withContext(Dispatchers.IO) {
        if (!hasAudioPermission()) return@withContext emptyList()

        val scannedUris = mutableSetOf<String>()
        // E2: the full cursor is collected into memory FIRST (no DB writes, no
        // thumbnail extraction while the cursor is open); reconcile runs after.
        val scannedRaw = mutableListOf<MusicTrack>()
        val newOrUpdatedTracks = mutableListOf<MusicTrack>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )

            cursor?.use {
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                // SIZE exists on API 30+; tolerate older devices (size stays 0).
                val sizeColumn = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val title = cursor.getString(titleColumn) ?: "Unknown"
                    val artist = cursor.getString(artistColumn) ?: "Unknown Artist"
                    val album = cursor.getString(albumColumn) ?: "Unknown Album"
                    val albumId = cursor.getLong(albumIdColumn)
                    val duration = cursor.getLong(durationColumn)
                    val path = cursor.getString(dataColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val contentUriString = contentUri.toString()

                    scannedUris.add(contentUriString)

                    val size = if (sizeColumn >= 0) cursor.getLong(sizeColumn).coerceAtLeast(0L) else 0L
                    scannedRaw.add(
                        MusicTrack(
                            uri = contentUriString,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            duration = duration,
                            path = path,
                            fingerprint = musicFingerprint(title, artist, album, duration, size),
                            sizeBytes = size
                        )
                    )
                }
            }

            // ── Reconcile ────────────────────────────────────────────────────
            // Match priority: uri -> path -> sourceUrl -> fingerprint singleton
            // among dead candidates (see resolveScanMatch). A match against an
            // existing row at a different URI migrates atomically (merging user
            // data when the destination row already exists); a tombstoned match
            // resurrects. Fingerprint ties with multiple live rows insert new —
            // never merge distinct files that merely share metadata.
            val scanNowMs = System.currentTimeMillis()
            val existingSnapshot = musicDao.getAllTracksSync()
            val working = existingSnapshot.associateBy { it.uri }.toMutableMap()
            val scanIndexes = ScanMatchIndexes(existingSnapshot)
            val deadUris = existingSnapshot
                .filter {
                    it.uri !in scannedUris &&
                        it.path?.startsWith("/") == true && !File(it.path!!).exists()
                }
                .map { it.uri }
                .toSet()

            for (scanned in scannedRaw) {
                val contentUri = Uri.parse(scanned.uri)
                val match = resolveScanMatch(scanned, scanIndexes, scannedUris, deadUris)

                if (match == null) {
                    val thumbnailUri = getEmbeddedArtworkUri(contentUri, scanned.path, scanned.albumId)
                    val newTrack = scanned.copy(
                        thumbnailUri = thumbnailUri,
                        dateAdded = scanNowMs,
                        stableId = computeStableId(scanned.path, null, scanned.uri, scanned.title, scanned.artist),
                        lastSeenMs = scanNowMs,
                        deletedAtMs = 0L
                    )
                    musicDao.insertTrack(newTrack)
                    working[newTrack.uri] = newTrack
                    scanIndexes.put(newTrack)
                    newOrUpdatedTracks.add(newTrack)
                    continue
                }

                val currentThumb = match.thumbnailUri
                val isThumbValid = isThumbnailValid(currentThumb) && currentThumb != match.uri && currentThumb != match.path
                val newThumb = if (!isThumbValid) {
                    getEmbeddedArtworkUri(contentUri, scanned.path, scanned.albumId) ?: currentThumb
                } else {
                    currentThumb
                }
                val stable = match.stableId.takeIf { it.isNotBlank() }
                    ?: computeStableId(scanned.path ?: match.path, match.sourceUrl, scanned.uri, scanned.title, scanned.artist)

                if (match.uri != scanned.uri) {
                    // Primary key changed (file relocated or re-indexed) — atomic migration
                    val migrated = match.copy(
                        uri = scanned.uri,
                        title = if (scanned.title != "Unknown") scanned.title else match.title,
                        artist = if (scanned.artist != "Unknown Artist") scanned.artist else match.artist,
                        album = if (scanned.album != "Unknown Album") scanned.album else match.album,
                        albumId = scanned.albumId,
                        duration = if (scanned.duration > 0) scanned.duration else match.duration,
                        path = scanned.path,
                        thumbnailUri = newThumb,
                        stableId = stable,
                        fingerprint = scanned.fingerprint,
                        sizeBytes = scanned.sizeBytes,
                        lastSeenMs = scanNowMs,
                        deletedAtMs = 0L,
                        sourceUrl = scanned.sourceUrl ?: match.sourceUrl
                    )
                    val destinationBefore = working[scanned.uri]
                    // P0-01 fix: single transaction guarantees playlist consistency on crash
                    musicDao.atomicMigrateUri(match.uri, migrated)
                    working.remove(match.uri)
                    scanIndexes.remove(match.uri)
                    val resulting = if (destinationBefore != null) {
                        mergeUserData(destinationBefore, match).copy(
                            uri = migrated.uri,
                            title = migrated.title,
                            artist = migrated.artist,
                            album = migrated.album,
                            albumId = migrated.albumId,
                            duration = migrated.duration,
                            path = migrated.path,
                            thumbnailUri = migrated.thumbnailUri,
                            sourceUrl = migrated.sourceUrl,
                            stableId = migrated.stableId,
                            fingerprint = migrated.fingerprint,
                            sizeBytes = migrated.sizeBytes,
                            lastSeenMs = migrated.lastSeenMs,
                            deletedAtMs = 0L
                        )
                    } else {
                        migrated
                    }
                    working[scanned.uri] = resulting
                    scanIndexes.put(resulting)
                    newOrUpdatedTracks.add(resulting)
                } else {
                    // Same URI: targeted metadata update only (user columns and
                    // title/artist/album preserved exactly as before this slice).
                    val resurrected = match.deletedAtMs > 0L
                    val needsUpdate = resurrected ||
                        match.path != scanned.path ||
                        match.albumId != scanned.albumId ||
                        (scanned.duration > 0 && match.duration <= 0) ||
                        newThumb != currentThumb ||
                        match.stableId.isBlank() ||
                        match.fingerprint != scanned.fingerprint ||
                        match.sizeBytes != scanned.sizeBytes

                    if (needsUpdate) {
                        musicDao.updateTrackMetadata(
                            uri = match.uri,
                            title = match.title,
                            artist = match.artist,
                            album = match.album,
                            albumId = scanned.albumId,
                            duration = scanned.duration,
                            thumbnailUri = newThumb,
                            path = scanned.path,
                            sourceUrl = scanned.sourceUrl,
                            stableId = stable,
                            fingerprint = scanned.fingerprint,
                            sizeBytes = scanned.sizeBytes,
                            lastSeenMs = scanNowMs,
                            deletedAtMs = 0L
                        )
                        val updated = match.copy(
                            albumId = scanned.albumId,
                            duration = if (scanned.duration > 0) scanned.duration else match.duration,
                            path = scanned.path,
                            thumbnailUri = newThumb,
                            stableId = stable,
                            fingerprint = scanned.fingerprint,
                            sizeBytes = scanned.sizeBytes,
                            lastSeenMs = scanNowMs,
                            deletedAtMs = 0L
                        )
                        working[match.uri] = updated
                        scanIndexes.put(updated)
                        newOrUpdatedTracks.add(updated)
                    }
                }
            }

            // ── Prune → tombstone ────────────────────────────────────────────
            // Scan-pruning never hard-deletes: candidates are tombstoned so a
            // partial/outage scan cannot destroy library stats, and a later
            // reappearance resurrects the row (playlists keep the URI meanwhile).
            // Hard delete stays on the explicit user-delete path only.
            val allAfterScan = musicDao.getAllTracksSync()
            if (scannedUris.isEmpty() && allAfterScan.isNotEmpty()) {
                android.util.Log.w(
                    "MusicRepository",
                    "scan prune skipped: empty scan against ${allAfterScan.size} existing tracks"
                )
            } else {
                val pruneCandidates = allAfterScan.filter { track ->
                    // Do not tombstone remote online-only catalog tracks
                    if (track.deletedAtMs > 0L) {
                        false
                    } else if (track.sourceUrl != null && track.path == null && !track.uri.startsWith("content://")) {
                        false
                    } else if (scannedUris.contains(track.uri)) {
                        false
                    } else {
                        // P0-01 double-check preserved: file AND content:// fd must both miss
                        val fileOnDiskExists = track.path?.let { File(it).exists() } == true
                        val contentExists = if (!fileOnDiskExists && track.uri.startsWith("content://")) {
                            runCatching {
                                context.contentResolver.openFileDescriptor(Uri.parse(track.uri), "r")?.use { true } ?: false
                            }.getOrDefault(false)
                        } else false
                        !fileOnDiskExists && !contentExists
                    }
                }
                // Denominator: ALIVE LOCAL rows only — tombstones and remote
                // online-only catalog rows would dilute the 20% threshold.
                val aliveLocalCount = allAfterScan.count { track ->
                    track.deletedAtMs == 0L &&
                        !(track.sourceUrl != null && track.path == null && !track.uri.startsWith("content://"))
                }
                if (shouldSkipPrune(scannedUris.size, aliveLocalCount, pruneCandidates.size)) {
                    android.util.Log.w(
                        "MusicRepository",
                        "scan prune skipped: ${pruneCandidates.size} candidates vs aliveLocal=$aliveLocalCount " +
                            "(> max(10, 20%)) — will re-evaluate next scan"
                    )
                } else if (pruneCandidates.isNotEmpty()) {
                    val tombstoneNow = System.currentTimeMillis()
                    pruneCandidates.forEach { musicDao.tombstoneTrack(it.uri, tombstoneNow) }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("MusicRepository", "scanDeviceForMusic failed", e)
        }

        // P2: throttle redundant thumbnail pass (scan already handled per-track thumbs)
        val now = System.currentTimeMillis()
        val shouldFix = newOrUpdatedTracks.isNotEmpty() || now - lastThumbFixMs > 300_000L // 5 min
        if (shouldFix) {
            // P1-13: prefer lazy backfill worker instead of inline heavy pass
            try {
                enqueueBackfillWorker()
            } catch (_: Exception) {
                fixAllThumbnails()
            }
            lastThumbFixMs = now
        }
        newOrUpdatedTracks
    }

    private fun enqueueBackfillWorker() {
        try {
            val wm = androidx.work.WorkManager.getInstance(context)
            val req = androidx.work.OneTimeWorkRequestBuilder<com.frerox.toolz.worker.ThumbnailBackfillWorker>()
                .addTag(com.frerox.toolz.worker.ThumbnailBackfillWorker.TAG_THUMB_BACKFILL)
                .build()
            wm.enqueueUniqueWork("thumb_backfill", androidx.work.ExistingWorkPolicy.KEEP, req)
        } catch (e: Exception) {
            android.util.Log.w("MusicRepository", "enqueueBackfill failed", e)
        }
    }

    suspend fun fixAllThumbnails() = withContext(Dispatchers.IO) {
        val allTracks = musicDao.getAllTracksSync()
        allTracks.forEach { track ->
            val currentThumb = track.thumbnailUri
            val isThumbValid = isThumbnailValid(currentThumb) && currentThumb != track.uri && currentThumb != track.path
            val isCatalogDownload = track.sourceUrl != null && track.path != null

            val needsFix = !isThumbValid || isCatalogDownload

            if (needsFix) {
                val fileUri = track.path?.let {
                    if (it.startsWith("content://") || it.startsWith("file://")) Uri.parse(it)
                    else Uri.fromFile(File(it))
                } ?: Uri.parse(track.uri)

                val newThumb = getEmbeddedArtworkUri(fileUri, track.path, track.albumId)
                if (newThumb != null && newThumb != currentThumb) {
                    musicDao.setThumbnailUri(track.uri, newThumb)
                }
            }
        }
    }

    suspend fun scanCustomFolder(folderUri: Uri): List<MusicTrack> = withContext(Dispatchers.IO) {
        // persist permission for re-scan after reboot
        try {
            val takeFlags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(folderUri, takeFlags)
        } catch (_: Exception) {}
        val tracks = mutableListOf<MusicTrack>()
        val rootFolder = DocumentFile.fromTreeUri(context, folderUri)

        suspend fun scanRecursive(directory: DocumentFile) {
            directory.listFiles().forEach { file ->
                try {
                    if (file.isDirectory) {
                        scanRecursive(file)
                    } else if (isAudioFile(file.name ?: "")) {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(context, file.uri)
                            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                                ?: file.name?.substringBeforeLast(".") ?: "Unknown"
                            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Unknown Artist"
                            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Unknown Album"
                            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L

                            val fileUriString = file.uri.toString()
                            val sizeBytes = runCatching { file.length() }.getOrDefault(0L).coerceAtLeast(0L)
                            val fingerprint = musicFingerprint(title, artist, album, duration, sizeBytes)
                            val existingTrack = musicDao.getTrackByUri(fileUriString)
                                ?: file.uri.path?.let { musicDao.getTrackByPath(it) }
                                ?: musicDao.findDuplicate(title, artist, album, duration, file.uri.path)

                            val thumb = getEmbeddedArtworkUri(file.uri, file.uri.path)
                            val scanNow = System.currentTimeMillis()

                            if (existingTrack == null) {
                                val track = MusicTrack(
                                    uri = fileUriString,
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    duration = duration,
                                    thumbnailUri = thumb,
                                    isFavorite = false,
                                    lastPlayed = 0L,
                                    playCount = 0,
                                    path = file.uri.path,
                                    dateAdded = scanNow,
                                    stableId = computeStableId(file.uri.path, null, fileUriString, title, artist),
                                    fingerprint = fingerprint,
                                    sizeBytes = sizeBytes,
                                    lastSeenMs = scanNow
                                )
                                musicDao.insertTrack(track)
                                tracks.add(track)
                            } else {
                                if (existingTrack.uri != fileUriString) {
                                    val stable = existingTrack.stableId.takeIf { it.isNotBlank() }
                                        ?: computeStableId(file.uri.path, existingTrack.sourceUrl, fileUriString, title, artist)
                                    val updated = existingTrack.copy(
                                        uri = fileUriString,
                                        title = title,
                                        artist = artist,
                                        album = album,
                                        duration = if (duration > 0) duration else existingTrack.duration,
                                        thumbnailUri = thumb ?: existingTrack.thumbnailUri,
                                        stableId = stable,
                                        fingerprint = fingerprint,
                                        sizeBytes = sizeBytes,
                                        lastSeenMs = scanNow,
                                        deletedAtMs = 0L
                                    )
                                    // atomic migration via DAO
                                    musicDao.atomicMigrateUri(existingTrack.uri, updated)
                                    tracks.add(updated)
                                } else {
                                    musicDao.updateTrackMetadata(
                                        uri = existingTrack.uri,
                                        title = title,
                                        artist = artist,
                                        album = album,
                                        albumId = existingTrack.albumId,
                                        duration = duration,
                                        thumbnailUri = thumb,
                                        // Preserve stored path (SAF file.uri.path is not a file path)
                                        path = existingTrack.path,
                                        sourceUrl = null,
                                        stableId = existingTrack.stableId,
                                        fingerprint = fingerprint,
                                        sizeBytes = sizeBytes,
                                        lastSeenMs = scanNow,
                                        deletedAtMs = 0L
                                    )
                                    val updated = existingTrack.copy(
                                        title = title,
                                        artist = artist,
                                        album = album,
                                        duration = if (duration > 0) duration else existingTrack.duration,
                                        thumbnailUri = thumb ?: existingTrack.thumbnailUri,
                                        fingerprint = fingerprint,
                                        sizeBytes = sizeBytes,
                                        lastSeenMs = scanNow,
                                        deletedAtMs = 0L
                                    )
                                    tracks.add(updated)
                                }
                            }
                        } finally {
                            try { retriever.release() } catch (e: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        rootFolder?.let { scanRecursive(it) }
        tracks
    }

    private fun isAudioFile(name: String): Boolean {
        // P2: support more lossless/compressed formats seen via SAF / downloads
        val extensions = listOf(".mp3", ".wav", ".m4a", ".ogg", ".flac", ".opus", ".aac", ".wma", ".aiff", ".m4b", ".oga")
        return extensions.any { name.lowercase().endsWith(it) }
    }

    suspend fun extractMetadata(uri: Uri): MusicTrack = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?: uri.lastPathSegment?.substringBeforeLast(".")
                ?: "Unknown"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Unknown Artist"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Unknown Album"
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L

            val thumbnailUri = getEmbeddedArtworkUri(uri)

            MusicTrack(
                uri = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                duration = duration,
                thumbnailUri = thumbnailUri,
                isFavorite = false,
                lastPlayed = 0L,
                playCount = 0,
                path = null,
                dateAdded = System.currentTimeMillis(),
                stableId = computeStableId(null, null, uri.toString(), title, artist),
                fingerprint = musicFingerprint(title, artist, album, duration, 0L),
                lastSeenMs = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            val fallbackTitle = uri.lastPathSegment?.substringBeforeLast(".") ?: "Unknown"
            MusicTrack(
                uri = uri.toString(),
                title = fallbackTitle,
                artist = "Unknown Artist",
                album = "Unknown Album",
                duration = 0,
                thumbnailUri = null,
                isFavorite = false,
                lastPlayed = 0L,
                playCount = 0,
                path = null,
                dateAdded = System.currentTimeMillis(),
                stableId = computeStableId(null, null, uri.toString(), fallbackTitle, "Unknown Artist"),
                fingerprint = musicFingerprint(fallbackTitle, "Unknown Artist", "Unknown Album", 0L, 0L),
                lastSeenMs = System.currentTimeMillis()
            )
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {}
        }
    }

    suspend fun incrementPlayCount(track: MusicTrack) {
        if (track.sourceUrl != null) {
            musicDao.incrementPlayCountBySourceUrl(track.sourceUrl, System.currentTimeMillis())
        } else {
            musicDao.incrementPlayCount(track.uri, System.currentTimeMillis())
        }
    }

    /**
     * Adds real listening time to a track. Catalog tracks are keyed by their
     * source URL because the resolved stream URI changes between sessions;
     * local tracks fall back to the stable content:// URI.
     */
    suspend fun addListenTime(uri: String, sourceUrl: String?, deltaMs: Long) {
        if (deltaMs <= 0L) return
        withContext(Dispatchers.IO) {
            if (!sourceUrl.isNullOrBlank()) {
                musicDao.addListenTimeBySourceUrl(sourceUrl, deltaMs)
            } else if (uri.isNotBlank()) {
                musicDao.addListenTime(uri, deltaMs)
            }
        }
    }

    suspend fun incrementKaraokeSingCount(uri: String) {
        musicDao.incrementKaraokeSingCount(uri)
    }

    suspend fun addKaraokeListenMs(uri: String, deltaMs: Long) {
        if (deltaMs > 0L) musicDao.addKaraokeListenMs(uri, deltaMs)
    }

    // ── Toolz Music Wrapped permanent event log ──
    suspend fun recordPlayEvent(
        track: MusicTrack,
        startedAtMs: Long,
        endedAtMs: Long,
        listenedMs: Long,
        playbackSpeed: Float = 1.0f,
        equalizerPreset: String = "Flat",
        mode: String = "NORMAL",
        karaokeScore: Int? = null
    ) {
        if (listenedMs < 3_000L) return
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = startedAtMs }
        val ym = cal.get(java.util.Calendar.YEAR) * 100 + (cal.get(java.util.Calendar.MONTH) + 1)
        val completion = if (track.duration > 0L) {
            (listenedMs.toFloat() / track.duration.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val folder = track.path?.let { java.io.File(it).parentFile?.name }.orEmpty()
        musicDao.insertPlayEvent(
            MusicPlayEvent(
                trackUri = track.uri,
                stableId = track.stableId,
                fingerprint = track.fingerprint,
                title = track.title,
                artist = track.artist.orEmpty(),
                album = track.album.orEmpty(),
                sourceUrl = track.sourceUrl,
                folderName = folder,
                durationMs = track.duration,
                listenedMs = listenedMs,
                completionRatio = completion,
                wasSkipped = completion < 0.35f && track.duration > 0L,
                wasCompleted = completion >= 0.80f && track.duration > 0L,
                isFavoriteAtTime = track.isFavorite,
                startedAtMs = startedAtMs,
                endedAtMs = endedAtMs,
                yearMonth = ym,
                hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY),
                dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK),
                playbackSpeed = playbackSpeed,
                equalizerPreset = equalizerPreset,
                mode = mode,
                karaokeScore = karaokeScore,
                isOffline = !track.path.isNullOrBlank()
            )
        )
    }

    suspend fun getPlayEventsForTrack(track: MusicTrack): List<MusicPlayEvent> =
        musicDao.getPlayEventsForTrack(track.uri, track.stableId, track.fingerprint)

    suspend fun getWrappedSummary(year: Int? = null): WrappedSummary {
        val events = if (year != null) {
            musicDao.getPlayEventsInRange(year * 100 + 1, year * 100 + 12)
        } else {
            musicDao.getAllPlayEventsSync()
        }
        val karaokeEvents = events.filter { it.mode == "KARAOKE" || it.mode == "SING_CONFIDENTLY" }
        val scoredKaraoke = karaokeEvents.mapNotNull { it.karaokeScore }
        return WrappedSummary(
            totalListenMs = events.sumOf { it.listenedMs },
            totalPlays = events.size,
            completedPlays = events.count { it.wasCompleted },
            skippedPlays = events.count { it.wasSkipped },
            uniqueTracks = events.mapTo(HashSet()) { it.stableId.ifBlank { it.fingerprint.ifBlank { it.title } } }.size,
            uniqueArtists = events.mapNotNull { it.artist.takeIf(String::isNotBlank) }.toSet().size,
            topTracks = events.groupBy { it.title }.mapValues { (_, list) -> list.sumOf { it.listenedMs } }
                .entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
            topArtists = events.filter { it.artist.isNotBlank() }
                .groupBy { it.artist }.mapValues { (_, list) -> list.sumOf { it.listenedMs } }
                .entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
            topAlbums = events.filter { it.album.isNotBlank() }
                .groupBy { it.album }.mapValues { (_, list) -> list.sumOf { it.listenedMs } }
                .entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
            peakHourOfDay = events.groupBy { it.hourOfDay }.maxByOrNull { it.value.size }?.key,
            peakDayOfWeek = events.groupBy { it.dayOfWeek }.maxByOrNull { it.value.size }?.key,
            karaokeSessions = karaokeEvents.size,
            karaokeListenMs = karaokeEvents.sumOf { it.listenedMs },
            averageKaraokeScore = if (scoredKaraoke.isNotEmpty()) scoredKaraoke.average().toInt() else null,
            onlineListenMs = events.filter { !it.isOffline }.sumOf { it.listenedMs },
            offlineListenMs = events.filter { it.isOffline }.sumOf { it.listenedMs }
        )
    }

    suspend fun setLrcOffset(uri: String, offsetMs: Long) {
        musicDao.setLrcOffset(uri, offsetMs)
    }

    /** VM snapshot writers: fill a still-unknown duration without a whole-row write. */
    suspend fun backfillTrackDuration(uri: String, durationMs: Long) {
        if (durationMs > 0L && uri.isNotBlank()) musicDao.setDurationIfMissing(uri, durationMs)
    }

    suspend fun insertTrack(track: MusicTrack) {
        // Safety net for inserters outside this file (VM ephemeral rows,
        // downloaders): never store a row with no anchor fingerprint.
        val anchored = if (track.fingerprint.isBlank()) {
            track.copy(
                fingerprint = effectiveMusicFingerprint(track),
                lastSeenMs = if (track.lastSeenMs > 0L) track.lastSeenMs else System.currentTimeMillis()
            )
        } else track
        musicDao.insertTrack(anchored)
    }

    suspend fun upsertDownloadedTrack(track: MusicTrack) = withContext(Dispatchers.IO) {
        val existing = track.sourceUrl?.let { musicDao.getTrackBySourceUrl(it) }
            ?: musicDao.getTrackByUri(track.uri)

        // Ensure incoming has stableId; downloads anchor on a sourceUrl-based
        // fingerprint variant (preserved across re-tagging), local rows on the
        // metadata fingerprint.
        val incomingStable = track.stableId.takeIf { it.isNotBlank() }
            ?: computeStableId(track.path, track.sourceUrl, track.uri, track.title, track.artist)
        val now = System.currentTimeMillis()
        val incomingFingerprint = track.fingerprint.ifBlank {
            if (!track.sourceUrl.isNullOrBlank()) musicFingerprintForSourceUrl(track.sourceUrl)
            else musicFingerprint(track.title, track.artist, track.album, track.duration, track.sizeBytes)
        }
        val incoming = track.copy(
            stableId = incomingStable,
            fingerprint = incomingFingerprint,
            lastSeenMs = if (track.lastSeenMs > 0L) track.lastSeenMs else now
        )
        if (existing == null) {
            musicDao.insertTrack(incoming)
        } else if (existing.uri == incoming.uri) {
            val stable = existing.stableId.takeIf { it.isNotBlank() } ?: incomingStable
            musicDao.updateTrackMetadata(
                uri = incoming.uri,
                title = incoming.title.takeIf { it.isNotBlank() } ?: existing.title,
                artist = incoming.artist?.takeIf { it.isNotBlank() } ?: existing.artist,
                album = incoming.album?.takeIf { it.isNotBlank() } ?: existing.album,
                albumId = incoming.albumId,
                duration = incoming.duration,
                thumbnailUri = incoming.thumbnailUri,
                path = incoming.path,
                sourceUrl = incoming.sourceUrl,
                stableId = stable,
                fingerprint = incomingFingerprint,
                sizeBytes = incoming.sizeBytes,
                lastSeenMs = now,
                deletedAtMs = 0L
            )
        } else {
            val stable = existing.stableId.takeIf { it.isNotBlank() } ?: incomingStable
            val merged = incoming.copy(
                isFavorite            = existing.isFavorite,
                playCount             = existing.playCount,
                totalListenMs         = existing.totalListenMs,
                lastPlayed            = existing.lastPlayed,
                aiLyrics              = existing.aiLyrics,
                aiArtistVitals        = existing.aiArtistVitals,
                aiSongMeaning         = existing.aiSongMeaning,
                aiRecommendationsJson = existing.aiRecommendationsJson,
                lastAiSync            = existing.lastAiSync,
                karaokeSingCount      = existing.karaokeSingCount,
                thumbnailUri          = incoming.thumbnailUri ?: existing.thumbnailUri,
                sourceUrl             = incoming.sourceUrl ?: existing.sourceUrl,
                stableId              = stable,
                fingerprint           = incomingFingerprint,
                lastSeenMs            = now,
                deletedAtMs           = 0L,
                lrcOffsetMs           = existing.lrcOffsetMs
            )
            // P0-01: atomic to keep playlist consistency
            musicDao.atomicMigrateUri(existing.uri, merged)
        }
    }

    // Backfill helpers (exposed for worker periodic throttle)
    suspend fun getAllTracksSyncForBackfill(): List<com.frerox.toolz.data.music.MusicTrack> = withContext(Dispatchers.IO) {
        musicDao.getAllTracksSync()
    }
    suspend fun fixThumbnailForTrack(track: com.frerox.toolz.data.music.MusicTrack) = withContext(Dispatchers.IO) {
        val current = track.thumbnailUri
        val valid = isThumbnailValid(current) && current != track.uri && current != track.path
        if (valid && !(track.sourceUrl != null && track.path != null)) return@withContext
        val fileUri = track.path?.let {
            if (it.startsWith("content://") || it.startsWith("file://")) Uri.parse(it) else Uri.fromFile(File(it))
        } ?: Uri.parse(track.uri)
        val newThumb = getEmbeddedArtworkUri(fileUri, track.path, track.albumId)
        if (newThumb != null && newThumb != current) {
            musicDao.setThumbnailUri(track.uri, newThumb)
        }
    }

    suspend fun updateTrack(track: MusicTrack) {
        musicDao.updateTrack(track)
    }

    suspend fun createPlaylist(playlist: Playlist) {
        musicDao.insertPlaylist(playlist)
    }

    suspend fun updatePlaylist(playlist: Playlist) {
        musicDao.updatePlaylist(playlist)
    }

    suspend fun deletePlaylist(playlist: Playlist) {
        musicDao.deletePlaylist(playlist)
    }

    suspend fun deleteTrack(track: MusicTrack) {
        musicDao.deleteTrack(track)
    }

    suspend fun toggleFavorite(track: MusicTrack) {
        musicDao.toggleFavorite(track.uri)
    }

    /**
     * Edit track metadata: title/artist/album/thumbnail/embedded lyrics.
     * Updates DB immediately (optimistic) and, if the file exists on disk,
     * attempts to rewrite ID3 tags via FFmpeg (MediaStore file).
     * Returns the updated track or null if not found.
     */
    suspend fun updateTrackTags(
        trackUri: String,
        newTitle: String?,
        newArtist: String?,
        newAlbum: String?,
        newThumbnailUri: String?, // content:// or file:// from picker, or null to keep
        embeddedLyrics: String?
    ): MusicTrack? = withContext(Dispatchers.IO) {
        val track = musicDao.getTrackByUri(trackUri) ?: return@withContext null
        var thumbToPersist = track.thumbnailUri
        // True when this save actually picked a new cover — used below to decide
        // whether re-extracting embedded art is safe (vs. clobbering a custom pick).
        val hadThumbChange = !newThumbnailUri.isNullOrBlank() && newThumbnailUri != track.thumbnailUri
        // Handle thumbnail picker copy
        if (hadThumbChange) {
            try {
                val sourceUri = Uri.parse(newThumbnailUri)
                val dir = getArtworkStorageDir()
                val target = File(dir, "thumb_custom_${track.stableId.ifBlank { track.uri.hashCode().toString() }}.jpg")
                // Already pointing at our persisted custom thumb — nothing to copy.
                if (newThumbnailUri == Uri.fromFile(target).toString()) {
                    thumbToPersist = newThumbnailUri
                } else {
                    val input = context.contentResolver.openInputStream(sourceUri)
                        // contentResolver may refuse temp/cache URIs; fall back to a direct file read.
                        ?: if (newThumbnailUri.startsWith("file://")) {
                            sourceUri.path?.let { File(it) }?.takeIf { it.exists() && it.isFile }?.inputStream()
                        } else null
                    if (input != null) {
                        input.use { ins ->
                            FileOutputStream(target).use { out -> ins.copyTo(out) }
                        }
                        // Persist the file URI only when the copy actually landed.
                        thumbToPersist =
                            if (target.exists() && target.length() > 0) Uri.fromFile(target).toString()
                            else newThumbnailUri
                    } else {
                        thumbToPersist = newThumbnailUri
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("MusicRepository", "thumb copy failed", e)
                thumbToPersist = newThumbnailUri
            }
        }

        val updated = track.copy(
            title = newTitle?.takeIf { it.isNotBlank() } ?: track.title,
            artist = newArtist?.takeIf { it.isNotBlank() } ?: track.artist,
            album = newAlbum?.takeIf { it.isNotBlank() } ?: track.album,
            thumbnailUri = thumbToPersist,
            aiLyrics = embeddedLyrics?.takeIf { it.isNotBlank() } ?: track.aiLyrics,
            lastAiSync = if (!embeddedLyrics.isNullOrBlank()) System.currentTimeMillis() else track.lastAiSync
        )
        // E2: `updated` is only the planned state for now — the DB write lands
        // after the file-write attempt below (see tail of this function).
        var finalThumb = thumbToPersist

        // Attempt to write ID3 tags to file if path is a real file
        val path = updated.path
        if (!path.isNullOrBlank() && File(path).exists() && File(path).canWrite()) {
            val writeOk = try {
                writeId3TagsToFile(
                    filePath = path,
                    title = updated.title,
                    artist = updated.artist,
                    album = updated.album,
                    thumbnailPath = thumbToPersist?.let { Uri.parse(it).path }?.let { File(it) }?.takeIf { it.exists() }?.absolutePath,
                    lyrics = embeddedLyrics
                )
            } catch (e: Exception) {
                android.util.Log.w("MusicRepository", "writeId3Tags failed (non-fatal)", e)
                false
            }
            // Re-extract embedded art ONLY when this save rewrote the file
            // WITHOUT a new cover pick (metadata-only edit). When a new cover was
            // picked (hadThumbChange), thumbToPersist already points at the persisted
            // custom file and must not be clobbered by a re-extraction that would
            // write to a different thumb_<hash>.jpg and return a different URI for
            // the same image. Guarding on !hadThumbChange keeps the custom thumb stable.
            if (writeOk && !hadThumbChange) {
                val refreshedThumb = runCatching {
                    getEmbeddedArtworkUri(Uri.fromFile(File(path)), path, updated.albumId, forceRefresh = true)
                }.getOrNull()
                if (refreshedThumb != null && refreshedThumb != updated.thumbnailUri) {
                    finalThumb = refreshedThumb
                }
            }
        } else if (!path.isNullOrBlank() && path.startsWith("content://")) {
            // Content URI (MediaStore on Android 10+ with scoped storage): copy to temp,
            // FFmpeg-edit the temp, then write back via ContentResolver. This is the
            // path most real device tracks hit (path is content://media/external/audio/...),
            // while the File() branch above only fires for raw file paths.
            try {
                val inputUri = Uri.parse(path)
                val needsWrite = hadThumbChange || newTitle != null || newArtist != null || newAlbum != null || embeddedLyrics != null
                if (needsWrite) {
                    val tmpIn = File.createTempFile("toolz_saf_in_", ".tmp", context.cacheDir)
                    val tmpThumbPath = if (hadThumbChange) thumbToPersist?.let { Uri.parse(it).path }?.let { File(it) }?.takeIf { it.exists() }?.absolutePath else null
                    try {
                        context.contentResolver.openInputStream(inputUri)?.use { ins ->
                            FileOutputStream(tmpIn).use { out -> ins.copyTo(out) }
                        }
                        if (tmpIn.exists() && tmpIn.length() > 0) {
                            val writeOkSaf = try {
                                writeId3TagsToFile(
                                    filePath = tmpIn.absolutePath,
                                    title = updated.title,
                                    artist = updated.artist,
                                    album = updated.album,
                                    thumbnailPath = tmpThumbPath,
                                    lyrics = embeddedLyrics
                                )
                            } catch (e: Exception) {
                                android.util.Log.w("MusicRepository", "writeId3 SAF temp failed", e)
                                false
                            }
                            if (writeOkSaf && tmpIn.exists() && tmpIn.length() > 0) {
                                // Write back to the ContentProvider. "wt" truncates as required by MediaStore.
                                try {
                                    context.contentResolver.openOutputStream(inputUri, "wt")?.use { outs ->
                                        tmpIn.inputStream().use { ins -> ins.copyTo(outs) }
                                    }
                                    android.media.MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                                } catch (e: Exception) {
                                    android.util.Log.w("MusicRepository", "SAF write-back failed (permission?) for $path", e)
                                }
                            }
                        }
                    } finally {
                        tmpIn.delete()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("MusicRepository", "SAF content tag edit failed for $path", e)
            }
        }

        // E2: persist AFTER the file attempt (a failed tag write no longer
        // leaves the DB claiming tags the file never received). Targeted
        // columns only; fingerprint recomputed from the edited fields.
        val newFingerprint = musicFingerprint(
            updated.title, updated.artist, updated.album, track.duration, track.sizeBytes
        )
        musicDao.updateTrackTags(
            uri = track.uri,
            title = updated.title,
            artist = updated.artist,
            album = updated.album,
            thumbnailUri = finalThumb,
            aiLyrics = embeddedLyrics?.takeIf { it.isNotBlank() },
            lastAiSync = updated.lastAiSync,
            fingerprint = newFingerprint
        )
        updated.copy(thumbnailUri = finalThumb, fingerprint = newFingerprint)
    }

    /**
     * Rewrites ID3/comment tags (plus optional attached cover) via FFmpeg.
     * If the file was created from a picker copy, [thumbnailPath] points at the
     * copied artwork so a successful rewrite re-embeds it into the track file.
     * Returns true only when the rewritten file replaced the original on disk.
     */
    private fun writeId3TagsToFile(
        filePath: String,
        title: String?,
        artist: String?,
        album: String?,
        thumbnailPath: String?,
        lyrics: String?
    ): Boolean {
        return try {
            val inputFile = File(filePath)
            if (!inputFile.exists()) return false
            val ext = inputFile.extension.lowercase()
            val tmpOut = File.createTempFile("toolz_tagedit_", ".$ext", context.cacheDir)

            val args = buildTagEditArgs(
                inputPath = inputFile.absolutePath,
                thumbnailPath = thumbnailPath,
                title = title,
                artist = artist,
                album = album,
                lyrics = lyrics,
                tmpOutPath = tmpOut.absolutePath
            )

            val session = com.arthenica.ffmpegkit.FFmpegKit.executeWithArguments(args)
            if (!com.arthenica.ffmpegkit.ReturnCode.isSuccess(session.returnCode)) {
                android.util.Log.w("MusicRepository", "FFmpeg tag write failed: ${session.failStackTrace}")
                tmpOut.delete()
                return false
            }
            if (!tmpOut.exists() || tmpOut.length() <= 0) {
                tmpOut.delete()
                return false
            }

            // Atomic-ish replace with a rollback backup: a failed copy can never
            // destroy the original file (previous version deleted it first, which
            // risked losing the track if the copy then failed).
            val backup = File(inputFile.parentFile, ".${inputFile.name}.toolz.bak")
            try {
                inputFile.copyTo(backup, overwrite = true)
                tmpOut.copyTo(inputFile, overwrite = true)
                tmpOut.delete()
                backup.delete()
            } catch (e: Exception) {
                android.util.Log.w("MusicRepository", "tag file replace failed, restoring backup", e)
                runCatching { backup.copyTo(inputFile, overwrite = true) }
                backup.delete()
                tmpOut.delete()
                return false
            }

            // Let MediaStore know the file changed so embedded art / metadata
            // consumers pick up the new values.
            android.media.MediaScannerConnection.scanFile(context, arrayOf(inputFile.absolutePath), null, null)
            true
        } catch (e: Exception) {
            android.util.Log.w("MusicRepository", "writeId3TagsToFile exception", e)
            false
        }
    }
}

/**
 * Builds the FFmpeg arguments for a tag/cover rewrite. Pure string building kept
 * top-level (internal) so it is unit-testable without Android/FFmpegKit.
 *
 * Stream mapping:
 *  - With cover: keep ONLY the original audio streams and take the picked image
 *    as the attached-picture stream (`-map 0:a -map 1:v`). Mapping the full `0`
 *    would also carry a pre-existing cover stream across, producing duplicated
 *    artwork on mp3/m4a that already had art.
 *  - Without cover: preserve every original stream untouched (`-map 0`).
 */
internal fun buildTagEditArgs(
    inputPath: String,
    thumbnailPath: String?,
    title: String?,
    artist: String?,
    album: String?,
    lyrics: String?,
    tmpOutPath: String
): Array<String> {
    val ext = inputPath.substringAfterLast('.').lowercase()
    val args = mutableListOf<String>()
    args.addAll(listOf("-i", inputPath))
    var hasCover = false
    if (!thumbnailPath.isNullOrBlank() && File(thumbnailPath).exists() && ext != "opus") {
        args.addAll(listOf("-i", thumbnailPath))
        hasCover = true
    }
    if (hasCover) {
        args.addAll(listOf("-map", "0:a", "-map", "1:v"))
    } else {
        args.addAll(listOf("-map", "0"))
    }
    // Copy codecs where possible to avoid re-encode, but ensure metadata written
    args.addAll(listOf("-c", "copy"))
    // id3v2.3 is the most widely compatible tag version for players.
    if (ext == "mp3") args.addAll(listOf("-id3v2_version", "3"))
    if (!title.isNullOrBlank()) args.addAll(listOf("-metadata", "title=$title"))
    if (!artist.isNullOrBlank()) args.addAll(listOf("-metadata", "artist=$artist"))
    if (!album.isNullOrBlank()) args.addAll(listOf("-metadata", "album=$album"))
    if (!lyrics.isNullOrBlank()) {
        // MP3: ffmpeg maps `lyrics` to the USLT frame with id3v2.3;
        // MP4/M4A: written as the ©lyr metadata tag.
        args.addAll(listOf("-metadata", "lyrics=$lyrics"))
    }
    if (hasCover) {
        if (ext == "mp3") {
            args.addAll(listOf("-metadata:s:v", "title=Album cover", "-metadata:s:v", "comment=Cover (front)"))
        } else {
            args.addAll(listOf("-disposition:v", "attached_pic"))
        }
    }
    args.addAll(listOf("-y", tmpOutPath))
    return args.toTypedArray()
}

// ── E2 pure anchoring helpers (unit-testable; no Android dependencies) ───────

private val fingerprintWhitespaceRun = Regex("\\s+")

/** One fingerprint part: null → "", else trimmed, lowercased, runs collapsed. */
internal fun normalizeFingerprintPart(value: String?): String =
    value?.trim()?.lowercase()?.replace(fingerprintWhitespaceRun, " ") ?: ""

/**
 * Content fingerprint for a local track. Mirrors the MIGRATION_76_77 SQL
 * backfill (lower(trim(...)) parts joined by '|', then `duration`, then
 * `sizeBytes`); the Kotlin form additionally collapses internal whitespace
 * runs, and matchers also compare a recomputed Kotlin fingerprint against
 * SQL-backfilled rows so the two spellings still meet.
 */
internal fun musicFingerprint(
    title: String?,
    artist: String?,
    album: String?,
    durationMs: Long,
    sizeBytes: Long
): String = listOf(
    normalizeFingerprintPart(title),
    normalizeFingerprintPart(artist),
    normalizeFingerprintPart(album),
    durationMs.coerceAtLeast(0L).toString(),
    sizeBytes.coerceAtLeast(0L).toString()
).joinToString("|")

/** Downloads anchor on their source URL instead of re-tag-able metadata. */
internal fun musicFingerprintForSourceUrl(sourceUrl: String): String =
    "src|" + sourceUrl.trim()

/**
 * The fingerprint a row effectively carries: its stored value, or — for rows
 * inserted before v77 / by paths that never set one — a recomputed value
 * (sourceUrl variant for online-only rows, metadata fingerprint otherwise).
 */
internal fun effectiveMusicFingerprint(track: MusicTrack): String {
    if (track.fingerprint.isNotBlank()) return track.fingerprint
    val sourceUrl = track.sourceUrl?.trim().orEmpty()
    return if (sourceUrl.isNotEmpty() && track.path == null) {
        musicFingerprintForSourceUrl(sourceUrl)
    } else {
        musicFingerprint(track.title, track.artist, track.album, track.duration, track.sizeBytes)
    }
}

/**
 * Merge [source]'s user data into [target] (target keeps its identity/metadata):
 * play/listen/karaoke counts sum, lastPlayed/lastAiSync take the max, favorite
 * is OR-ed, AI text is latest-non-blank (source preferred), and lrcOffsetMs
 * follows the source unless it is 0 (unset).
 */
internal fun mergeUserData(target: MusicTrack, source: MusicTrack): MusicTrack {
    fun latest(sourceValue: String?, targetValue: String?): String? =
        sourceValue?.takeIf { it.isNotBlank() } ?: targetValue

    return target.copy(
        playCount = target.playCount + source.playCount,
        totalListenMs = target.totalListenMs + source.totalListenMs,
        lastPlayed = maxOf(target.lastPlayed, source.lastPlayed),
        isFavorite = target.isFavorite || source.isFavorite,
        aiLyrics = latest(source.aiLyrics, target.aiLyrics),
        aiArtistVitals = latest(source.aiArtistVitals, target.aiArtistVitals),
        aiSongMeaning = latest(source.aiSongMeaning, target.aiSongMeaning),
        aiRecommendationsJson = latest(source.aiRecommendationsJson, target.aiRecommendationsJson),
        lastAiSync = maxOf(target.lastAiSync, source.lastAiSync),
        lrcOffsetMs = if (source.lrcOffsetMs != 0L) source.lrcOffsetMs else target.lrcOffsetMs,
        karaokeSingCount = target.karaokeSingCount + source.karaokeSingCount,
        karaokeListenMs = target.karaokeListenMs + source.karaokeListenMs
    )
}

/**
 * Merge for the exact-uri backup tier: both rows are the SAME track on the
 * same device, so counts take the max instead of summing — restoring the
 * same backup twice is idempotent. All other fields follow [mergeUserData].
 */
internal fun mergeExactUriUserData(target: MusicTrack, source: MusicTrack): MusicTrack =
    mergeUserData(target, source).copy(
        playCount = maxOf(target.playCount, source.playCount),
        totalListenMs = maxOf(target.totalListenMs, source.totalListenMs)
    )

/**
 * Resolve which existing row a freshly scanned track belongs to.
 *
 * Priority: exact uri → exact path → sourceUrl → fingerprint, where the
 * fingerprint tier only matches a SINGLETON among dead candidates (tombstoned,
 * uri absent from this scan, or in [deadUris] i.e. file-missing as computed by
 * the caller). Multiple live rows sharing a fingerprint are distinct files:
 * they return null here (caller inserts new, merging nothing). [deadUris] is
 * passed in so this stays pure (no filesystem access).
 */
/**
 * Precomputed scan-match indexes, built once per scan from the existing rows
 * (uri / path / trimmed sourceUrl / effective fingerprint / recomputed
 * fingerprint) so matching never linear-scans the library or recomputes a
 * row fingerprint per comparison. The scan loop keeps the indexes in sync
 * via [put]/[remove] at every point where its working map mutates
 * (insert, migration, same-uri metadata update). Lists preserve insertion
 * order, matching the old first-match-wins linear scans.
 */
internal class ScanMatchIndexes(existing: List<MusicTrack>) {
    private val byUri = mutableMapOf<String, MusicTrack>()
    private val byPath = mutableMapOf<String, MutableList<MusicTrack>>()
    private val bySourceUrl = mutableMapOf<String, MutableList<MusicTrack>>()
    private val byEffectiveFingerprint = mutableMapOf<String, MutableList<MusicTrack>>()
    private val byRecomputedFingerprint = mutableMapOf<String, MutableList<MusicTrack>>()

    init {
        existing.forEach { put(it) }
    }

    fun put(track: MusicTrack) {
        remove(track.uri)
        byUri[track.uri] = track
        track.path?.takeIf { it.isNotBlank() }?.let { path ->
            byPath.getOrPut(path) { mutableListOf() } += track
        }
        track.sourceUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { sourceUrl ->
            bySourceUrl.getOrPut(sourceUrl) { mutableListOf() } += track
        }
        effectiveMusicFingerprint(track).takeIf { it.isNotBlank() }?.let { fingerprint ->
            byEffectiveFingerprint.getOrPut(fingerprint) { mutableListOf() } += track
        }
        musicFingerprint(track.title, track.artist, track.album, track.duration, track.sizeBytes)
            .let { fingerprint ->
                byRecomputedFingerprint.getOrPut(fingerprint) { mutableListOf() } += track
            }
    }

    fun remove(uri: String) {
        val old = byUri.remove(uri) ?: return
        old.path?.let { path -> byPath[path]?.remove(old) }
        old.sourceUrl?.trim()?.let { sourceUrl -> bySourceUrl[sourceUrl]?.remove(old) }
        effectiveMusicFingerprint(old).let { fingerprint ->
            byEffectiveFingerprint[fingerprint]?.remove(old)
        }
        musicFingerprint(old.title, old.artist, old.album, old.duration, old.sizeBytes).let { fingerprint ->
            byRecomputedFingerprint[fingerprint]?.remove(old)
        }
    }

    fun trackByUri(uri: String): MusicTrack? = byUri[uri]

    fun tracksByPath(path: String): List<MusicTrack> = byPath[path].orEmpty()

    fun tracksBySourceUrl(sourceUrl: String): List<MusicTrack> = bySourceUrl[sourceUrl].orEmpty()

    /**
     * Rows whose effective OR recomputed fingerprint equals [fingerprint]
     * (SQL-backfilled rows trim but do not collapse whitespace; the recomputed
     * Kotlin spelling bridges the two). Deduped by uri.
     */
    fun fingerprintCandidates(fingerprint: String): List<MusicTrack> {
        val effective = byEffectiveFingerprint[fingerprint].orEmpty()
        val recomputed = byRecomputedFingerprint[fingerprint].orEmpty()
        if (recomputed.isEmpty()) return effective
        val seenUris = effective.mapTo(mutableSetOf()) { it.uri }
        return effective + recomputed.filter { it.uri !in seenUris }
    }
}

internal fun resolveScanMatch(
    scanned: MusicTrack,
    indexes: ScanMatchIndexes,
    scannedUris: Set<String>,
    deadUris: Set<String> = emptySet()
): MusicTrack? {
    indexes.trackByUri(scanned.uri)?.let { return it }

    val scannedPath = scanned.path?.takeIf { it.isNotBlank() }
    if (scannedPath != null) {
        indexes.tracksByPath(scannedPath).firstOrNull()?.let { return it }
    }

    val scannedSourceUrl = scanned.sourceUrl?.trim().orEmpty()
    if (scannedSourceUrl.isNotEmpty()) {
        val bySourceUrl = indexes.tracksBySourceUrl(scannedSourceUrl)
        bySourceUrl.firstOrNull { it.deletedAtMs == 0L }?.let { return it }
        bySourceUrl.firstOrNull()?.let { return it }
    }

    val scannedFingerprint = effectiveMusicFingerprint(scanned)
    if (scannedFingerprint.isBlank()) return null

    fun isDead(row: MusicTrack): Boolean =
        row.deletedAtMs > 0L || row.uri !in scannedUris || row.uri in deadUris

    val deadCandidates = indexes.fingerprintCandidates(scannedFingerprint)
        .filter { it.uri != scanned.uri && isDead(it) }
    return deadCandidates.singleOrNull()
}

/**
 * Prune safety gate: an empty scan over a non-empty library, or a candidate
 * set larger than max(10, 20% of library), skips tombstoning this pass.
 * [libraryCount] is the caller's alive-local row count (tombstones and
 * remote catalog rows excluded), so the percentage tracks the prunable base.
 */
internal fun shouldSkipPrune(scannedCount: Int, libraryCount: Int, candidateCount: Int): Boolean {
    if (candidateCount <= 0) return false
    if (scannedCount <= 0 && libraryCount > 0) return true
    val threshold = maxOf(10, libraryCount / 5)
    return candidateCount > threshold
}