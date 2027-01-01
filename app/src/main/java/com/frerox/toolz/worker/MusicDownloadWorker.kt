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

package com.frerox.toolz.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.frerox.toolz.data.catalog.CatalogRepository
import com.frerox.toolz.data.catalog.innertube.InnerTubeClient
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.di.CatalogDownloadClient
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.Locale

@HiltWorker
class MusicDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val catalogRepository: CatalogRepository,
    private val musicRepository: MusicRepository,
    @CatalogDownloadClient private val okHttpClient: OkHttpClient,
    private val gate: com.frerox.toolz.data.developer.SpoofGate
) : CoroutineWorker(context, workerParams) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val CHANNEL_ID = com.frerox.toolz.util.NotificationHelper.CHANNEL_MUSIC_DOWNLOADS
        const val NOTIFICATION_ID_BASE = com.frerox.toolz.util.NotificationHelper.ID_MUSIC_BASE
        
        const val KEY_TRACK_ID = "track_id"
        const val KEY_TRACK_TITLE = "track_title"
        const val KEY_TRACK_ARTIST = "track_artist"
        const val KEY_SOURCE_URL = "source_url"
        const val KEY_THUMBNAIL_URL = "thumbnail_url"
        const val KEY_DURATION = "duration"
        const val KEY_FORMAT = "format"
        const val KEY_QUALITY = "quality"
        const val KEY_PROGRESS = "progress"
        const val KEY_STAGE = "stage"
        const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_SPEED_BPS = "speed_bps"
        const val KEY_OUTPUT_URI = "output_uri"
        const val KEY_ERROR = "error"

        const val TAG_MUSIC_DOWNLOAD = "music_download"
        const val TAG_DOWNLOAD_PREFIX = "download_"
    }

    override suspend fun doWork(): Result {
        // DEV-SPOOF: a download queued before the sandbox turned on must not
        // touch network/files/Room while MUSIC is sandboxed.
        if (gate.isActive(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            android.util.Log.w("DevSpoof", "MusicDownloadWorker suppressed — music sandbox active")
            return Result.failure()
        }
        return withContext(Dispatchers.IO) {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TRACK_TITLE) ?: "Unknown"
        val artist = inputData.getString(KEY_TRACK_ARTIST) ?: "Unknown"
        val sourceUrl = inputData.getString(KEY_SOURCE_URL) ?: return@withContext Result.failure()
        val thumbnailUrl = inputData.getString(KEY_THUMBNAIL_URL)
        val duration = inputData.getLong(KEY_DURATION, 0L)
        val format = inputData.getString(KEY_FORMAT) ?: "M4A"
        val quality = inputData.getString(KEY_QUALITY) ?: "HIGH"

        val notificationId = com.frerox.toolz.util.NotificationHelper.downloadId(NOTIFICATION_ID_BASE, trackId)
        createNotificationChannel()

        publishProgress(notificationId, "Preparing $title...", 0.02f, stage = "RESOLVING")

        try {
            val safeTitle = title.replace(Regex("[^a-zA-Z0-9 \\-\\.]"), "_").trim().ifBlank { trackId }
            val safeArtist = artist.replace(Regex("[^a-zA-Z0-9 \\-\\.]"), "_").trim().ifBlank { "Unknown" }

            val partFile = File(applicationContext.cacheDir, "dl_${trackId}.part")
            val metaFile = File(applicationContext.cacheDir, "dl_${trackId}.meta")
            val tempFile = File(applicationContext.cacheDir, "temp_download_${trackId}.source")
            val extension = format.lowercase(Locale.US).let { if (it in setOf("m4a", "mp3", "opus")) it else "m4a" }
            val processedFile = File(applicationContext.cacheDir, "toolz_${trackId}_${System.currentTimeMillis()}.$extension")
            val thumbFile = if (!thumbnailUrl.isNullOrEmpty()) {
                File(applicationContext.cacheDir, "temp_thumb_${trackId}.jpg")
            } else null

            // Fast path first: resolve ranked audio stream candidates (NewPipe + InnerTube multi-client).
            // Try each candidate with matching UA + Android/Desktop fallback UAs + chunked Range resume.
            var resolvedStream: InnerTubeClient.ResolvedAudioStream? = null
            var detectedMime: String? = null
            var downloadSuccess = false
            var lastHttpCode = -1
            var lastFailureDetail: String? = null

            for (resolvePass in 0..1) {
                if (isStopped || downloadSuccess) break
                if (resolvePass == 1) {
                    delay(400L)
                    publishProgress(notificationId, "Re-resolving $title...", 0.04f, stage = "RESOLVING")
                }
                val candidates = runCatching {
                    catalogRepository.resolveAudioStreamCandidates(
                        sourceUrl = sourceUrl,
                        quality = quality,
                        preferredFormat = extension
                    )
                }.onFailure { err ->
                    lastFailureDetail = err.message
                }.getOrDefault(emptyList())

                for (candidate in candidates) {
                    if (isStopped) break
                    publishProgress(notificationId, "Downloading $title...", 0.05f, stage = "DOWNLOADING")
                    val res = downloadCandidateWithResume(
                        candidate = candidate,
                        partFile = partFile,
                        metaFile = metaFile,
                        notificationId = notificationId,
                        title = title
                    )
                    if (res.success) {
                        resolvedStream = candidate
                        detectedMime = res.mimeType ?: candidate.mimeType
                        partFile.copyTo(tempFile, overwrite = true)
                        partFile.delete()
                        metaFile.delete()
                        downloadSuccess = true
                        break
                    } else {
                        if (res.lastHttpCode > 0) lastHttpCode = res.lastHttpCode
                        if (!res.errorDetail.isNullOrBlank()) lastFailureDetail = res.errorDetail
                        // Don't keep corrupt partial data from a different stream format.
                        if (partFile.exists()) partFile.delete()
                        if (metaFile.exists()) metaFile.delete()
                    }
                }
                // Only run yt-dlp after first full direct pass fails; if yt-dlp succeeds, skip pass 2.
                if (!downloadSuccess && !isStopped && resolvePass == 0) {
                    publishProgress(notificationId, "Retrying with yt-dlp...", 0.08f, stage = "DOWNLOADING")
                    val ytdlpFile = downloadWithYtDlp(
                        sourceUrl = sourceUrl,
                        trackId = trackId,
                        requestedFormat = extension,
                        quality = quality,
                        notificationId = notificationId,
                        title = title
                    )
                    if (ytdlpFile != null && ytdlpFile.exists() && ytdlpFile.length() > 0L) {
                        ytdlpFile.copyTo(tempFile, overwrite = true)
                        ytdlpFile.delete()
                        downloadSuccess = true
                    }
                }
            }

            if (isStopped) {
                partFile.delete(); metaFile.delete(); tempFile.delete(); processedFile.delete(); thumbFile?.delete()
                return@withContext Result.failure(workDataOf(KEY_ERROR to "Cancelled"))
            }

            if (!downloadSuccess || !tempFile.exists() || tempFile.length() <= 0L) {
                partFile.delete(); metaFile.delete(); tempFile.delete()
                val reason = when {
                    lastHttpCode == 403 -> "Stream rejected (HTTP 403). Try again."
                    lastHttpCode == 429 -> "Rate limited (HTTP 429). Wait a moment."
                    lastHttpCode > 0 -> "Download failed (HTTP $lastHttpCode)"
                    !lastFailureDetail.isNullOrBlank() -> lastFailureDetail!!.take(90)
                    else -> "Could not download audio stream"
                }
                showErrorNotification(notificationId, title, reason)
                return@withContext Result.failure(workDataOf(KEY_ERROR to reason))
            }

            // Download thumbnail if available
            if (thumbFile != null && thumbnailUrl != null) {
                downloadThumbnail(thumbnailUrl, thumbFile)
            }

            val chosenUrl = resolvedStream?.url.orEmpty()
            publishProgress(notificationId, "Converting to ${extension.uppercase(Locale.US)}...", 0.84f, stage = "CONVERTING")
            val sourceMatchesTarget = isStreamCompatibleForCopy(detectedMime, chosenUrl, extension)
            var success = processAudio(
                input = tempFile,
                thumb = thumbFile,
                output = processedFile,
                format = extension,
                quality = quality,
                title = title,
                artist = artist,
                sourceUrl = sourceUrl,
                canStreamCopy = sourceMatchesTarget && quality.uppercase(Locale.US) == "HIGH"
            )
            if (!success && thumbFile?.exists() == true && !isStopped) {
                android.util.Log.w("MusicDownloadWorker", "Conversion with cover failed. Retrying audio-only.")
                if (processedFile.exists()) processedFile.delete()
                success = processAudio(tempFile, null, processedFile, extension, quality, title, artist, sourceUrl, canStreamCopy = false)
            }

            if (success && processedFile.exists() && processedFile.length() > 0L) {
                publishProgress(notificationId, "Saving $title...", 0.94f, stage = "TAGGING")
                val storedUri = savePlayableFile(
                    sourceFile = processedFile,
                    displayName = "$safeArtist - $safeTitle.$extension"
                ) ?: run {
                    showErrorNotification(notificationId, title, "Could not save file")
                    return@withContext Result.failure(workDataOf(KEY_ERROR to "Could not save file"))
                }

                val localThumbUri = persistThumbnail(thumbFile, trackId, thumbnailUrl)
                val sizeBytes = processedFile.length()

                tempFile.delete(); processedFile.delete(); thumbFile?.delete()

                val musicTrack = MusicTrack(
                    uri = storedUri,
                    title = title,
                    artist = artist,
                    album = "Toolz Downloads",
                    duration = duration,
                    thumbnailUri = localThumbUri,
                    path = storedUri,
                    sourceUrl = sourceUrl,
                    dateAdded = System.currentTimeMillis(),
                    stableId = "${trackId}_${title.hashCode()}",
                    sizeBytes = sizeBytes
                )
                musicRepository.upsertDownloadedTrack(musicTrack)

                publishProgress(notificationId, "Download complete", 1f, stage = "COMPLETED")
                showCompletedNotification(notificationId, title)
                Result.success(workDataOf(KEY_OUTPUT_URI to storedUri))
            } else {
                android.util.Log.w("MusicDownloadWorker", "Conversion failed. Saving downloaded stream without conversion.")
                publishProgress(notificationId, "Saving original audio...", 0.94f, stage = "TAGGING")
                val rawExtension = rawExtensionForStream(chosenUrl, extension)
                val storedUri = savePlayableFile(
                    sourceFile = tempFile,
                    displayName = "$safeArtist - $safeTitle.$rawExtension"
                ) ?: run {
                    tempFile.delete(); processedFile.delete(); thumbFile?.delete()
                    showErrorNotification(notificationId, title, "Could not save file")
                    return@withContext Result.failure(workDataOf(KEY_ERROR to "Could not save file"))
                }

                val localThumbUri = persistThumbnail(thumbFile, trackId, thumbnailUrl)
                val sizeBytes = tempFile.length()
                val musicTrack = MusicTrack(
                    uri = storedUri,
                    title = title,
                    artist = artist,
                    album = "Toolz Downloads",
                    duration = duration,
                    thumbnailUri = localThumbUri,
                    path = storedUri,
                    sourceUrl = sourceUrl,
                    dateAdded = System.currentTimeMillis(),
                    stableId = "${trackId}_${title.hashCode()}",
                    sizeBytes = sizeBytes
                )
                musicRepository.upsertDownloadedTrack(musicTrack)

                tempFile.delete(); processedFile.delete(); thumbFile?.delete()
                publishProgress(notificationId, "Download complete", 1f, stage = "COMPLETED")
                showCompletedNotification(notificationId, title)
                Result.success(workDataOf(KEY_OUTPUT_URI to storedUri))
            }
        } catch (e: Exception) {
            showErrorNotification(notificationId, title, e.localizedMessage ?: "Download error")
            Result.failure(workDataOf(KEY_ERROR to (e.localizedMessage ?: "Download error")))
        }
        }
    }

    @Volatile private var lastFgAt = 0L
    @Volatile private var lastFgPct = -1

    /**
     * Expedited workers MUST supply an initial foreground notification.
     * Same hardening as the video workers (validated small icon) so a stripped
     * drawable can never crash SystemForegroundService.
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        try {
            createNotificationChannel()
        } catch (_: Exception) {}
        val notificationId = try {
            val trackId = inputData.getString(KEY_TRACK_ID) ?: "audio"
            com.frerox.toolz.util.NotificationHelper.downloadId(NOTIFICATION_ID_BASE, trackId)
        } catch (_: Exception) {
            NOTIFICATION_ID_BASE
        }
        val title = try {
            val t = inputData.getString(KEY_TRACK_TITLE)?.take(60) ?: "audio"
            "Preparing $t..."
        } catch (_: Exception) {
            "Preparing download..."
        }
        val notification = try {
            createNotification(notificationId, title, 0)
        } catch (_: Exception) {
            com.frerox.toolz.util.NotificationHelper.safeForegroundNotification(
                applicationContext, CHANNEL_ID, title, null, 0
            )
        }
        val hasIcon = try {
            notification.smallIcon != null
        } catch (_: Exception) {
            false
        }
        val safe = if (hasIcon) notification else com.frerox.toolz.util.NotificationHelper.safeForegroundNotification(
            applicationContext, CHANNEL_ID, title, null, 0
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, safe, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, safe)
        }
    }

    private suspend fun publishProgress(
        notificationId: Int,
        contentTitle: String,
        progress: Float,
        stage: String = "DOWNLOADING",
        bytesDownloaded: Long = 0L,
        totalBytes: Long = -1L,
        speedBps: Long = 0L
    ) {
        val clamped = progress.coerceIn(0f, 1f)
        try {
            setProgress(
                workDataOf(
                    KEY_PROGRESS to clamped,
                    KEY_STAGE to stage,
                    KEY_BYTES_DOWNLOADED to bytesDownloaded,
                    KEY_TOTAL_BYTES to totalBytes,
                    KEY_SPEED_BPS to speedBps
                )
            )
        } catch (_: Exception) {}
        val progressInt = (clamped * 100).toInt()
        val now = System.currentTimeMillis()
        if (!com.frerox.toolz.util.NotificationHelper.shouldPublishProgress(lastFgAt, lastFgPct, now, progressInt)) return
        lastFgAt = now
        lastFgPct = progressInt
        try {
            setForeground(createForegroundInfo(notificationId, contentTitle, progressInt))
        } catch (e: Exception) {
            android.util.Log.w("MusicDownloadWorker", "setForeground failed (non-fatal): ${e.message}")
        }
    }

    private data class CandidateDownloadResult(
        val success: Boolean,
        val mimeType: String? = null,
        val lastHttpCode: Int = -1,
        val errorDetail: String? = null
    )

    /**
     * Buffered 64KB chunked HTTP Range download with multi-UA fallback and safe resume.
     *
     * - Tries the candidate's matching client UA first, then Android YouTube UA, then desktop Chrome.
     * - Always sends `Origin`, `Referer`, and `Accept-Language` so googlevideo CDN doesn't 403.
     * - Downloads in 2 MB HTTP Range chunks to bypass YouTube's single-stream throttling and
     *   recover cleanly from mid-stream EOF/connection resets.
     * - Persists expected MIME + total Content-Length in [metaFile] and appends ONLY when HTTP 206
     *   matches both.
     */
    private suspend fun downloadCandidateWithResume(
        candidate: InnerTubeClient.ResolvedAudioStream,
        partFile: File,
        metaFile: File,
        notificationId: Int,
        title: String
    ): CandidateDownloadResult = withContext(Dispatchers.IO) {
        val uas = listOf(
            candidate.userAgent,
            "com.google.android.youtube/21.03.36 (Linux; U; Android 15; en_US) gzip",
            "com.google.android.apps.youtube.music/7.19.52 (Linux; U; Android 14; en_US) gzip",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36"
        ).distinct()
        val origin = if (candidate.clientName == "ANDROID_MUSIC") "https://music.youtube.com" else "https://www.youtube.com"

        var lastHttpCode = -1
        var lastError: String? = null

        for (ua in uas) {
            if (isStopped) return@withContext CandidateDownloadResult(false, errorDetail = "Cancelled")
            val result = downloadWithChunkedRanges(
                url = candidate.url,
                userAgent = ua,
                origin = origin,
                partFile = partFile,
                metaFile = metaFile,
                notificationId = notificationId,
                title = title
            )
            if (result.success) return@withContext result
            if (result.lastHttpCode > 0) lastHttpCode = result.lastHttpCode
            if (!result.errorDetail.isNullOrBlank()) lastError = result.errorDetail
            // Only keep retrying other UAs when it's a UA/header rejection or transient error.
            if (result.lastHttpCode == 404 || result.lastHttpCode == 410) break
        }
        CandidateDownloadResult(
            success = false,
            mimeType = candidate.mimeType,
            lastHttpCode = lastHttpCode,
            errorDetail = lastError
        )
    }

    private suspend fun downloadWithChunkedRanges(
        url: String,
        userAgent: String,
        origin: String,
        partFile: File,
        metaFile: File,
        notificationId: Int,
        title: String
    ): CandidateDownloadResult = withContext(Dispatchers.IO) {
        val chunkSizeBytes = 2L * 1024L * 1024L
        var downloaded = if (partFile.exists()) partFile.length() else 0L
        val savedMeta = if (metaFile.exists()) runCatching { metaFile.readText().trim() }.getOrNull() else null
        var expectedMime = savedMeta?.substringBefore('|')?.takeIf { it.isNotBlank() }
        var totalBytes = savedMeta?.substringAfter('|', "")?.toLongOrNull() ?: -1L
        var transientRetries = 0
        val maxTransientRetries = 3
        val buffer = ByteArray(64 * 1024)
        var lastTick = System.currentTimeMillis()
        var bytesSinceTick = 0L

        while (!isStopped) {
            val rangeEnd = if (totalBytes > 0L) {
                minOf(downloaded + chunkSizeBytes - 1L, totalBytes - 1L)
            } else {
                downloaded + chunkSizeBytes - 1L
            }
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "*/*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Origin", origin)
                .header("Referer", "$origin/")
                .header("Range", "bytes=$downloaded-$rangeEnd")
                .build()

            val response = try {
                okHttpClient.newCall(request).execute()
            } catch (e: Exception) {
                if (++transientRetries <= maxTransientRetries && !isStopped) {
                    delay(250L * transientRetries)
                    continue
                }
                return@withContext CandidateDownloadResult(false, expectedMime, -1, e.message)
            }

            val chunkResult = response.use { resp ->
                if (resp.code == 416 && totalBytes > 0L && downloaded >= totalBytes) {
                    return@withContext CandidateDownloadResult(true, expectedMime)
                }
                if (!resp.isSuccessful) {
                    return@withContext CandidateDownloadResult(false, expectedMime, resp.code, "HTTP ${resp.code}")
                }
                val body = resp.body ?: return@withContext CandidateDownloadResult(false, expectedMime, resp.code, "Empty response")
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.US)
                val isPartial = resp.code == 206
                val contentRangeTotal = if (isPartial) {
                    resp.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                } else {
                    body.contentLength()
                }

                // Resume safety: if server returned a full 200 or mismatched MIME/length, restart cleanly.
                val shouldAppend = downloaded > 0L &&
                    isPartial &&
                    (expectedMime == null || mime == expectedMime) &&
                    (totalBytes <= 0L || contentRangeTotal <= 0L || contentRangeTotal == totalBytes)

                if (!shouldAppend && downloaded > 0L) {
                    partFile.delete()
                    downloaded = 0L
                }
                if (!mime.isNullOrBlank()) expectedMime = mime
                if (contentRangeTotal > 0L) totalBytes = contentRangeTotal
                if (!expectedMime.isNullOrBlank() && totalBytes > 0L) {
                    runCatching { metaFile.writeText("$expectedMime|$totalBytes") }
                }

                var chunkRead = 0L
                try {
                    FileOutputStream(partFile, shouldAppend).use { out ->
                        body.byteStream().use { input ->
                            while (!isStopped) {
                                val n = input.read(buffer)
                                if (n <= 0) break
                                out.write(buffer, 0, n)
                                downloaded += n
                                chunkRead += n
                                bytesSinceTick += n

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastTick
                                if (elapsed >= 250L) {
                                    val speed = (bytesSinceTick * 1000L) / elapsed.coerceAtLeast(1L)
                                    val frac = if (totalBytes > 0L) {
                                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else 0.5f
                                    publishProgress(
                                        notificationId = notificationId,
                                        contentTitle = "Downloading $title...",
                                        progress = 0.05f + frac * 0.75f,
                                        stage = "DOWNLOADING",
                                        bytesDownloaded = downloaded,
                                        totalBytes = totalBytes,
                                        speedBps = speed
                                    )
                                    lastTick = now
                                    bytesSinceTick = 0L
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    return@use "RETRY:${e.message}"
                }

                // If server ignored Range and returned 200 full body, we're done once stream ends.
                if (!isPartial) return@use "DONE"
                if (chunkRead <= 0L) return@use "EOF"
                "CONTINUE"
            }

            when {
                chunkResult == "DONE" -> {
                    val ok = partFile.exists() && partFile.length() > 0L && (totalBytes <= 0L || partFile.length() >= totalBytes)
                    return@withContext CandidateDownloadResult(ok, expectedMime, if (ok) -1 else 0)
                }
                chunkResult == "EOF" -> {
                    val ok = partFile.exists() && partFile.length() > 0L && (totalBytes <= 0L || partFile.length() >= totalBytes)
                    return@withContext CandidateDownloadResult(ok, expectedMime)
                }
                chunkResult.startsWith("RETRY:") -> {
                    if (++transientRetries <= maxTransientRetries && !isStopped) {
                        delay(250L * transientRetries)
                        continue
                    }
                    return@withContext CandidateDownloadResult(false, expectedMime, -1, chunkResult.removePrefix("RETRY:"))
                }
                else -> {
                    transientRetries = 0
                    if (totalBytes > 0L && downloaded >= totalBytes) {
                        return@withContext CandidateDownloadResult(true, expectedMime)
                    }
                }
            }
        }
        CandidateDownloadResult(false, expectedMime, errorDetail = "Cancelled")
    }

    private fun isStreamCompatibleForCopy(mime: String?, streamUrl: String, targetFormat: String): Boolean {
        val m = mime.orEmpty().lowercase(Locale.US)
        val u = runCatching { URLDecoder.decode(streamUrl, "UTF-8") }.getOrDefault(streamUrl).lowercase(Locale.US)
        return when (targetFormat.lowercase(Locale.US)) {
            "m4a" -> m.contains("mp4") || u.contains("audio/mp4") || u.contains("mime=audio/mp4")
            "opus" -> m.contains("opus") || (m.contains("webm") && u.contains("opus"))
            else -> false
        }
    }

    // Chunk callback path: same single-owner throttled foreground update.
    private suspend fun publishProgressBlocking(notificationId: Int, contentTitle: String, progress: Float) {
        publishProgress(notificationId, contentTitle, progress)
    }

    private fun downloadThumbnail(url: String, file: File) {
        try {
            val request = Request.Builder().url(url).build()
            val response = okHttpClient.newCall(request).execute()
            if (response.isSuccessful) {
                response.body?.byteStream()?.use { input ->
                    FileOutputStream(file).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            response.close()
        } catch (e: Exception) {
            android.util.Log.e("MusicDownloadWorker", "Failed to download thumbnail", e)
        }
    }

    private fun processAudio(
        input: File,
        thumb: File?,
        output: File,
        format: String,
        quality: String,
        title: String,
        artist: String,
        sourceUrl: String = "",
        canStreamCopy: Boolean = false
    ): Boolean {
        val safeFormat = format.lowercase().let { if (it in setOf("m4a","mp3","opus")) it else "m4a" }
        val bitrate = when (safeFormat) {
            "mp3" -> when (quality.uppercase()) { "LOW" -> "128k"; "MEDIUM" -> "192k"; else -> "320k" }
            "opus" -> when (quality.uppercase()) { "LOW" -> "64k"; "MEDIUM" -> "128k"; else -> "160k" }
            else -> when (quality.uppercase()) { "LOW" -> "96k"; "MEDIUM" -> "160k"; else -> "256k" }
        }
        val extension = safeFormat

        val includeCover = thumb?.exists() == true && extension != "opus"
        val args = mutableListOf<String>()
        args.addAll(listOf("-i", input.absolutePath))
        if (includeCover) {
            args.addAll(listOf("-i", thumb!!.absolutePath))
        }

        if (includeCover) {
            args.addAll(listOf("-map", "0:a", "-map", "1:v"))
        } else {
            args.addAll(listOf("-map", "0:a"))
        }

        // Fast stream-copy path when container/codec already matches requested format.
        if (canStreamCopy) {
            args.addAll(listOf("-c:a", "copy"))
            if (extension == "m4a") args.addAll(listOf("-movflags", "+faststart"))
        } else {
            when (extension) {
                "mp3" -> args.addAll(listOf("-c:a", "libmp3lame", "-b:a", bitrate, "-id3v2_version", "3"))
                "opus" -> args.addAll(listOf("-vn", "-c:a", "libopus", "-vbr", "on", "-b:a", bitrate))
                "m4a" -> args.addAll(listOf("-c:a", "aac", "-b:a", bitrate, "-movflags", "+faststart"))
                else -> args.addAll(listOf("-c:a", "copy"))
            }
        }

        args.addAll(
            listOf(
                "-metadata", "title=$title",
                "-metadata", "artist=$artist",
                "-metadata", "album=Toolz Downloads"
            )
        )
        if (sourceUrl.isNotBlank()) {
            args.addAll(listOf("-metadata", "comment=$sourceUrl"))
        }

        if (includeCover) {
            args.addAll(listOf("-c:v", "copy"))
            if (extension == "mp3") {
                args.addAll(listOf("-metadata:s:v", "title=Album cover", "-metadata:s:v", "comment=Cover (front)"))
            } else {
                args.addAll(listOf("-disposition:v", "attached_pic"))
            }
        }

        args.addAll(listOf("-y", output.absolutePath))

        val session = FFmpegKit.executeWithArguments(args.toTypedArray())
        return ReturnCode.isSuccess(session.returnCode)
    }

    private fun savePlayableFile(sourceFile: File, displayName: String): String? {
        return try {
            val extension = displayName.substringAfterLast('.', "m4a")
            val mimeType = mimeTypeFor(extension)
            val resolver = applicationContext.contentResolver

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Toolz Downloads")
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                try {
                    resolver.openOutputStream(uri)?.use { output ->
                        sourceFile.inputStream().use { input -> input.copyTo(output) }
                    } ?: return null
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri.toString()
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            } else {
                val musicDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "Toolz Downloads"
                ).apply { mkdirs() }
                val finalFile = File(musicDir, displayName)
                sourceFile.copyTo(finalFile, overwrite = true)
                MediaScannerConnection.scanFile(
                    applicationContext,
                    arrayOf(finalFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                Uri.fromFile(finalFile).toString()
            }
        } catch (e: Exception) {
            android.util.Log.e("MusicDownloadWorker", "Failed to save playable file", e)
            null
        }
    }

    private suspend fun downloadWithYtDlp(
        sourceUrl: String,
        trackId: String,
        requestedFormat: String,
        quality: String,
        notificationId: Int,
        title: String
    ): File? = withContext(Dispatchers.IO) {
        val outputDir = File(applicationContext.cacheDir, "yt_dlp_music").apply { mkdirs() }
        outputDir.listFiles { file -> file.name.startsWith("toolz_${trackId}_") }?.forEach { it.delete() }
        val outputTemplate = File(outputDir, "toolz_${trackId}_%(title).80B.%(ext)s").absolutePath
        return@withContext runCatching {
            val youtubeDlClass = Class.forName("com.yausername.youtubedl_android.YoutubeDL")
            val requestClass = Class.forName("com.yausername.youtubedl_android.YoutubeDLRequest")
            val request = requestClass.getConstructor(String::class.java).newInstance(sourceUrl)
            val addOption = requestClass.methods.firstOrNull {
                it.name == "addOption" &&
                    it.parameterTypes.size == 2 &&
                    it.parameterTypes[0] == String::class.java &&
                    it.parameterTypes[1] == String::class.java
            } ?: return@runCatching null
            val addFlag = requestClass.methods.firstOrNull {
                it.name == "addOption" &&
                    it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == String::class.java
            }

            fun option(name: String, value: String) {
                addOption.invoke(request, name, value)
            }
            fun flag(name: String) {
                addFlag?.invoke(request, name)
            }

            flag("--no-playlist")
            flag("--newline")
            option("-f", "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio")
            option("-o", outputTemplate)
            if (requestedFormat in setOf("m4a", "mp3", "opus")) {
                flag("--extract-audio")
                option("--audio-format", requestedFormat)
                option("--audio-quality", when (quality.uppercase(Locale.US)) {
                    "LOW" -> "96K"
                    "MEDIUM" -> "160K"
                    else -> "0"
                })
            }

            publishProgress(notificationId, "Downloading with yt-dlp...", 0.08f)
            val youtubeDl = youtubeDlClass.getMethod("getInstance").invoke(null)
            try {
                youtubeDl.javaClass.getMethod("init", Context::class.java).invoke(youtubeDl, applicationContext)
            } catch (e: Exception) {
                android.util.Log.e("MusicDownloadWorker", "yt-dlp init failed", e)
            }

            val callbackClass = Class.forName("com.yausername.youtubedl_android.DownloadProgressCallback")
            val callback = java.lang.reflect.Proxy.newProxyInstance(
                callbackClass.classLoader,
                arrayOf(callbackClass)
            ) { _, method, args ->
                if (method.name == "onProgressUpdate" && args.isNotEmpty()) {
                    val progressVal = (args[0] as? Float) ?: 0f
                    // Progress is 0.0 to 100.0. Scale it within our 0.08 to 0.80 window.
                    val normalized = 0.08f + ((progressVal / 100f) * 0.72f)
                    val pct = (normalized * 100).toInt()
                    val now = System.currentTimeMillis()
                    // Throttle at the callback: claim the slot synchronously so
                    // concurrent callbacks collapse instead of storming setForeground.
                    if (com.frerox.toolz.util.NotificationHelper.shouldPublishProgress(lastFgAt, lastFgPct, now, pct)) {
                        lastFgAt = now
                        lastFgPct = pct
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            try { setProgress(workDataOf(KEY_PROGRESS to normalized)) } catch (_: Exception) {}
                            try { setForeground(createForegroundInfo(notificationId, "Downloading $title", pct)) } catch (_: Exception) {}
                        }
                    }
                }
                null
            }

            val executeMethod = youtubeDl.javaClass.methods.firstOrNull {
                it.name == "execute" && 
                it.parameterTypes.size == 3 && 
                it.parameterTypes[0].isAssignableFrom(requestClass) &&
                it.parameterTypes[1] == String::class.java &&
                it.parameterTypes[2] == callbackClass
            }

            if (executeMethod != null) {
                executeMethod.invoke(youtubeDl, request, trackId, callback)
            } else {
                // Fallback to 1-arg if 3-arg not found
                youtubeDl.javaClass.methods.firstOrNull {
                    it.name == "execute" && it.parameterTypes.size == 1 && it.parameterTypes[0].isAssignableFrom(requestClass)
                }?.invoke(youtubeDl, request) ?: return@runCatching null
            }

            publishProgress(notificationId, "yt-dlp finished", 0.80f)
            outputDir.listFiles { file -> file.name.startsWith("toolz_${trackId}_") && file.length() > 0L }
                ?.maxByOrNull { it.lastModified() }
        }.onFailure {
            android.util.Log.w("MusicDownloadWorker", "yt-dlp download failed; falling back to extractor download", it)
        }.getOrNull()
    }

    private fun rawExtensionForStream(streamUrl: String, requestedExtension: String): String {
        val decoded = runCatching { URLDecoder.decode(streamUrl, "UTF-8") }.getOrDefault(streamUrl)
        return when {
            decoded.contains("audio/mp4", ignoreCase = true) ||
                decoded.contains("mime=audio%2Fmp4", ignoreCase = true) -> "m4a"
            decoded.contains("audio/webm", ignoreCase = true) ||
                decoded.contains("mime=audio%2Fwebm", ignoreCase = true) -> "webm"
            decoded.contains("opus", ignoreCase = true) -> "opus"
            requestedExtension in setOf("m4a", "mp3", "opus") -> requestedExtension
            else -> "webm"
        }
    }

    private fun mimeTypeFor(extension: String): String = when (extension.lowercase(Locale.US)) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/ogg"
        else -> "audio/*"
    }

    private fun ffmpegEscape(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
    }

    private fun createNotificationChannel() {
        com.frerox.toolz.util.NotificationHelper.createAllChannels(applicationContext)
    }

    private fun createForegroundInfo(id: Int, title: String, progress: Int): ForegroundInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, createNotification(id, title, progress), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, createNotification(id, title, progress))
        }
    }

    private fun createNotification(id: Int, contentTitle: String, progress: Int): android.app.Notification {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: id.toString()
        val cancelIntent = Intent(applicationContext, DownloadCancelReceiver::class.java).apply {
            putExtra("work_id", trackId)
        }
        val cancelPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            trackId.hashCode(),
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return com.frerox.toolz.util.NotificationHelper.progressBuilder(
            applicationContext, CHANNEL_ID, contentTitle, "$progress%", progress
        )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
            .build()
            .let {
                // Crash guard: never hand an icon-less notification to setForeground.
                com.frerox.toolz.util.NotificationHelper.withValidatedIcon(
                    applicationContext, CHANNEL_ID, contentTitle, "$progress%", progress, it
                )
            }
    }

    private fun showCompletedNotification(id: Int, title: String) {
        val notification = com.frerox.toolz.util.NotificationHelper.terminalBuilder(
            applicationContext, CHANNEL_ID, "Download complete", title
        ).build()
        notificationManager.notify(id, notification)
    }

    private fun showErrorNotification(id: Int, title: String, error: String) {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: ""
        val retryIntent = Intent(applicationContext, DownloadCancelReceiver::class.java).apply {
            putExtra("work_id", trackId)
            putExtra("retry", true)
            putExtra(KEY_SOURCE_URL, inputData.getString(KEY_SOURCE_URL))
            putExtra(KEY_TRACK_TITLE, title)
            putExtra(KEY_TRACK_ARTIST, inputData.getString(KEY_TRACK_ARTIST))
            putExtra(KEY_THUMBNAIL_URL, inputData.getString(KEY_THUMBNAIL_URL))
            putExtra(KEY_DURATION, inputData.getLong(KEY_DURATION, 0L))
            putExtra(KEY_FORMAT, inputData.getString(KEY_FORMAT))
            putExtra(KEY_QUALITY, inputData.getString(KEY_QUALITY))
        }
        // Reuse same receiver for retry; if not handling retry, at least dismiss
        val retryPending = PendingIntent.getBroadcast(
            applicationContext, ("retry_$trackId").hashCode(), retryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = com.frerox.toolz.util.NotificationHelper.terminalBuilder(
            applicationContext, CHANNEL_ID, "Download failed", "$title: $error", highPriority = true
        )
            .addAction(com.frerox.toolz.R.drawable.ic_stat_toolz, "Retry", retryPending)
            .build()
        notificationManager.notify(id, notification)
    }

    private fun persistThumbnail(thumbFile: File?, trackId: String, fallbackUrl: String?): String? {
        if (thumbFile?.exists() == true) {
            return try {
                val thumbDir = File(applicationContext.filesDir, "thumbnails")
                if (!thumbDir.exists()) thumbDir.mkdirs()
                val persistentThumb = File(thumbDir, "${trackId}.jpg")
                thumbFile.copyTo(persistentThumb, overwrite = true)
                Uri.fromFile(persistentThumb).toString()
            } catch (e: Exception) {
                android.util.Log.e("MusicDownloadWorker", "Failed to save local thumb", e)
                fallbackUrl
            }
        }
        return fallbackUrl
    }
}
