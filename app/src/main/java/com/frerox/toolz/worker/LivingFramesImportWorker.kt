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

import android.app.NotificationManager
import android.content.Context
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.frerox.toolz.R
import com.frerox.toolz.data.livingframes.LivingFrameImporter
import com.frerox.toolz.data.livingframes.LivingFrameQuality
import com.frerox.toolz.ui.screens.livingframes.LivingFramesImportCancellation
import com.frerox.toolz.ui.screens.livingframes.LivingFramesImportNotifications
import com.frerox.toolz.util.NotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

/**
 * Runs a Living Widget import as expedited WorkManager work.
 *
 * The import used to live in the screen's ViewModel scope: leaving the
 * screen cancelled it and taking the app to the background put it at the
 * mercy of process death. As a worker it survives navigation, backgrounding
 * and process death (WorkManager reschedules it), runs under a dataSync
 * foreground notification while expedited, and reports progress/results
 * back through WorkInfo for the UI to reattach to whenever it returns.
 */
@HiltWorker
class LivingFramesImportWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val importer: LivingFrameImporter
) : CoroutineWorker(context, params) {

    @Volatile private var lastFgAt = 0L
    @Volatile private var lastFgPct = -1

    /**
     * Expedited workers must supply foreground info before doWork runs.
     * Built through the same validated-icon path as the downloads workers:
     * an icon-less notification reaching SystemForegroundService is fatal.
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val label = label()
        val notification = try {
            LivingFramesImportNotifications.progressNotification(
                applicationContext, label, 0
            )
        } catch (_: Exception) {
            NotificationHelper.safeForegroundNotification(
                applicationContext,
                NotificationHelper.CHANNEL_LIVING_FRAMES_IMPORT,
                applicationContext.getString(R.string.lw_notification_title),
                label,
                0
            )
        }
        val safe = NotificationHelper.withValidatedIcon(
            applicationContext,
            NotificationHelper.CHANNEL_LIVING_FRAMES_IMPORT,
            applicationContext.getString(R.string.lw_notification_title),
            label,
            0,
            notification
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NotificationHelper.ID_LIVING_FRAMES_IMPORT,
                safe,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NotificationHelper.ID_LIVING_FRAMES_IMPORT, safe)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val kind = inputData.getString(KEY_KIND) ?: return@withContext Result.failure()
        val quality = runCatching {
            LivingFrameQuality.valueOf(inputData.getString(KEY_QUALITY) ?: "")
        }.getOrDefault(LivingFrameQuality.DEFAULT)
        val uris = readUris()
        if (uris.isEmpty()) {
            return@withContext Result.failure(
                workDataOf(KEY_ERROR to "", KEY_ERROR_KIND to ERROR_SOURCE_GONE)
            )
        }

        val progressChannel = Channel<Float>(Channel.CONFLATED)
        val progressJob = launch {
            while (true) {
                val p = withTimeoutOrNull(PROGRESS_POLL_MS) {
                    progressChannel.receive()
                } ?: run {
                    // No frame landed recently (long decode stretch):
                    // still observe notification-cancel promptly.
                    if (LivingFramesImportCancellation.consume()) {
                        throw CancellationException("Import cancelled")
                    }
                    currentCoroutineContext().ensureActive()
                    continue
                }
                if (LivingFramesImportCancellation.consume()) {
                    throw CancellationException("Import cancelled")
                }
                try {
                    setProgress(workDataOf(KEY_PROGRESS to p.coerceIn(0f, 1f)))
                } catch (_: Exception) {
                }
                val pct = (p.coerceIn(0f, 1f) * 100).toInt()
                val now = System.currentTimeMillis()
                if (!NotificationHelper.shouldPublishProgress(lastFgAt, lastFgPct, now, pct)) {
                    continue
                }
                lastFgAt = now
                lastFgPct = pct
                try {
                    val n = NotificationHelper.withValidatedIcon(
                        applicationContext,
                        NotificationHelper.CHANNEL_LIVING_FRAMES_IMPORT,
                        applicationContext.getString(R.string.lw_notification_title),
                        label(),
                        pct,
                        LivingFramesImportNotifications.progressNotification(
                            applicationContext, label(), pct
                        )
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setForeground(
                            ForegroundInfo(
                                NotificationHelper.ID_LIVING_FRAMES_IMPORT,
                                n,
                                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                            )
                        )
                    } else {
                        setForeground(ForegroundInfo(NotificationHelper.ID_LIVING_FRAMES_IMPORT, n))
                    }
                } catch (_: Exception) {
                }
            }
        }

        try {
            val onProgress: (Float) -> Unit = { p ->
                if (LivingFramesImportCancellation.consume()) {
                    throw CancellationException("Import cancelled")
                }
                progressChannel.trySend(p)
            }
            val result = when (kind) {
                KIND_GIF -> importer.importGif(uris.first(), quality, onProgress)
                KIND_PHOTO -> importer.importPhoto(uris.first(), quality, onProgress)
                KIND_SLIDESHOW -> importer.importSlideshow(uris, quality, onProgress)
                KIND_VIDEO -> importer.importVideo(
                    uri = uris.first(),
                    startMs = inputData.getLong(KEY_START_MS, 0L),
                    lengthMs = inputData.getLong(KEY_LENGTH_MS, 0L),
                    quality = quality,
                    targetFps = inputData.getInt(KEY_TARGET_FPS, 0),
                    onProgress = onProgress,
                    includeAudio = inputData.getBoolean(KEY_INCLUDE_AUDIO, true)
                )
                else -> return@withContext Result.failure()
            }
            progressJob.cancel()
            // Only a successful import releases its URI staging file: a
            // failed job's file must survive so Retry can re-read it.
            cleanupUrisFile()
            postTerminal(
                applicationContext.getString(R.string.lw_import_ready, result.frame.name)
            )
            Result.success(
                workDataOf(
                    KEY_FRAME_ID to result.frame.id,
                    KEY_FRAME_NAME to result.frame.name,
                    KEY_NOTE to result.note
                )
            )
        } catch (e: CancellationException) {
            progressJob.cancel()
            throw e
        } catch (e: OutOfMemoryError) {
            progressJob.cancel()
            Log.w(TAG, "Import ran out of memory", e)
            postTerminal(applicationContext.getString(R.string.lw_import_oom))
            Result.failure(workDataOf(KEY_ERROR to "", KEY_ERROR_KIND to ERROR_OOM))
        } catch (t: Throwable) {
            progressJob.cancel()
            val kindName = if (t is SecurityException) ERROR_SOURCE_GONE else ERROR_GENERIC
            Log.w(TAG, "Import failed", t)
            postTerminal(
                if (kindName == ERROR_SOURCE_GONE) {
                    applicationContext.getString(R.string.lw_import_source_gone)
                } else {
                    applicationContext.getString(R.string.lw_import_failed_detail)
                }
            )
            Result.failure(
                workDataOf(KEY_ERROR to (t.message.orEmpty()), KEY_ERROR_KIND to kindName)
            )
        }
    }

    private fun label(): String {
        val resId = inputData.getInt(KEY_LABEL_RES, R.string.lw_notification_title)
        return runCatching { applicationContext.getString(resId) }
            .getOrDefault(applicationContext.getString(R.string.lw_notification_title))
    }

    private fun readUris(): List<Uri> {
        inputData.getString(KEY_URIS_FILE)?.let { path ->
            return runCatching {
                File(path).readLines().mapNotNull { line ->
                    line.trim().takeIf { it.isNotEmpty() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                }
            }.getOrDefault(emptyList())
        }
        val joined = inputData.getString(KEY_URIS).orEmpty()
        return joined.split('\n').mapNotNull { line ->
            line.trim().takeIf { it.isNotEmpty() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        }
    }

    private fun cleanupUrisFile() {
        inputData.getString(KEY_URIS_FILE)?.let { path ->
            runCatching { File(path).delete() }
        }
    }

    private fun postTerminal(text: String) {
        try {
            NotificationHelper.createAllChannels(applicationContext)
            val notification = NotificationHelper.terminalBuilder(
                applicationContext,
                NotificationHelper.CHANNEL_LIVING_FRAMES_IMPORT,
                applicationContext.getString(R.string.lw_notification_title),
                text
            )
                .setContentIntent(LivingFramesImportNotifications.contentIntent(applicationContext))
                .build()
            (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NotificationHelper.ID_LIVING_FRAMES_IMPORT, notification)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "LivingFramesImport"

        const val TAG_IMPORT = "living_frames_import"
        const val UNIQUE_PREFIX = "living_frames_import_"

        const val KIND_GIF = "gif"
        const val KIND_VIDEO = "video"
        const val KIND_PHOTO = "photo"
        const val KIND_SLIDESHOW = "slideshow"

        const val KEY_KIND = "kind"
        const val KEY_URIS = "uris"
        const val KEY_URIS_FILE = "uris_file"
        const val KEY_START_MS = "start_ms"
        const val KEY_LENGTH_MS = "length_ms"
        const val KEY_TARGET_FPS = "target_fps"
        const val KEY_QUALITY = "quality"
        const val KEY_INCLUDE_AUDIO = "include_audio"
        const val KEY_LABEL_RES = "label_res"
        const val KEY_ENQUEUED_AT = "enqueued_at"
        const val KEY_PROGRESS = "progress"

        const val KEY_FRAME_ID = "frame_id"
        const val KEY_FRAME_NAME = "frame_name"
        const val KEY_NOTE = "note"
        const val KEY_ERROR = "error"
        const val KEY_ERROR_KIND = "error_kind"
        const val ERROR_GENERIC = "generic"
        const val ERROR_OOM = "oom"
        const val ERROR_SOURCE_GONE = "source_gone"

        private const val PROGRESS_POLL_MS = 2_000L

        /** URI lists longer than this go to a staging file (Data cap is 10 KB). */
        private const val MAX_INLINE_URIS_CHARS = 8_000

        /**
         * Enqueues an expedited import. Returns the request id, or null if
         * enqueueing itself failed (caller reports the failure inline).
         */
        fun enqueue(
            context: Context,
            kind: String,
            uris: List<Uri>,
            labelRes: Int,
            quality: LivingFrameQuality,
            startMs: Long = 0L,
            lengthMs: Long = 0L,
            targetFps: Int = 0,
            includeAudio: Boolean = true
        ): UUID? {
            return try {
                // Best effort: media-picker grants are normally held by the
                // package, but a persistable grant keeps the source readable
                // if WorkManager restarts this job after process death.
                uris.forEach { uri ->
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri, FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                }
                val joined = uris.joinToString("\n") { it.toString() }
                val builder = Data.Builder()
                    .putString(KEY_KIND, kind)
                    .putString(KEY_QUALITY, quality.name)
                    .putLong(KEY_START_MS, startMs)
                    .putLong(KEY_LENGTH_MS, lengthMs)
                    .putInt(KEY_TARGET_FPS, targetFps)
                    .putBoolean(KEY_INCLUDE_AUDIO, includeAudio)
                    .putInt(KEY_LABEL_RES, labelRes)
                    .putLong(KEY_ENQUEUED_AT, System.currentTimeMillis())
                var urisFile: File? = null
                if (joined.length > MAX_INLINE_URIS_CHARS) {
                    val dir = File(context.cacheDir, "living_import").apply { mkdirs() }
                    // Drop staging lists abandoned by failures nobody retried.
                    val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                    dir.listFiles()?.forEach { f ->
                        if (f.lastModified() < cutoff) runCatching { f.delete() }
                    }
                    urisFile = File(dir, "uris_${System.currentTimeMillis()}.txt")
                    urisFile.writeText(joined)
                    builder.putString(KEY_URIS_FILE, urisFile.absolutePath)
                } else {
                    builder.putString(KEY_URIS, joined)
                }
                val request = OneTimeWorkRequestBuilder<LivingFramesImportWorker>()
                    .setInputData(builder.build())
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .addTag(TAG_IMPORT)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_PREFIX + System.currentTimeMillis(),
                    ExistingWorkPolicy.REPLACE,
                    request
                )
                request.id
            } catch (e: Exception) {
                Log.w(TAG, "Could not enqueue import", e)
                null
            }
        }

        fun cancel(context: Context) {
            LivingFramesImportCancellation.request()
            runCatching {
                WorkManager.getInstance(context).cancelAllWorkByTag(TAG_IMPORT)
            }
        }
    }
}
