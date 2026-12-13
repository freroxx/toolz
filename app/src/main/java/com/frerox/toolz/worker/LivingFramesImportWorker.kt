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
import kotlinx.coroutines.cancel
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

    @Volatile private var lastProgressAtMs = 0L
    @Volatile private var stallTimedOut = false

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

        // Progress publishing and the stall watchdog live in their OWN
        // scope: as children of this withContext they would be joined
        // before doWork can return, so one missed cancel (or a wedged
        // setForeground await) holds completion hostage forever. The
        // finally below closes the channel and cancels the scope on
        // EVERY exit path.
        val progressChannel = Channel<Float>(Channel.CONFLATED)
        val progressScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )
        lastProgressAtMs = System.currentTimeMillis()
        stallTimedOut = false
        val progressJob = progressScope.launch {
            loop@ while (true) {
                val p = try {
                    withTimeoutOrNull(PROGRESS_POLL_MS) { progressChannel.receive() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (progressChannel.isClosedForReceive) break@loop else continue@loop
                }
                if (p == null) {
                    if (progressChannel.isClosedForReceive) break@loop else continue@loop
                }
                try {
                    setProgress(workDataOf(KEY_PROGRESS to p.coerceIn(0f, 1f)))
                } catch (e: CancellationException) {
                    throw e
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
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
        // Stall watchdog: no progress callback for STALL_MS (wedged native
        // decode, dead provider, stuck encode permit) means this job will
        // otherwise sit RUNNING forever, indistinguishable from working.
        // Cancel the import cooperatively and report a timeout failure.
        // The importer-side cancel flag is NOT consumed here: the
        // importer's own progress callback is the single consumer, and
        // WM cancelAllWorkByTag remains the hard stop.
        val doWorkJob = currentCoroutineContext()[kotlinx.coroutines.Job]
        val watchdogJob = progressScope.launch {
            while (true) {
                kotlinx.coroutines.delay(WATCHDOG_POLL_MS)
                if (System.currentTimeMillis() - lastProgressAtMs > STALL_MS) {
                    stallTimedOut = true
                    Log.w(TAG, "Import stalled with no progress; timing out")
                    doWorkJob?.cancel(CancellationException("Import stalled"))
                    break
                }
            }
        }

        try {
            val onProgress: (Float) -> Unit = { p ->
                lastProgressAtMs = System.currentTimeMillis()
                if (LivingFramesImportCancellation.consume()) {
                    throw CancellationException("Import cancelled")
                }
                progressChannel.trySend(p)
            }
            // Hard overall deadline as backstop for cooperative-but-slow
            // paths (e.g. a full retriever redo): better a clear timeout
            // failure than a job that runs for half an hour.
            val result = withTimeoutOrNull(OVERALL_DEADLINE_MS) {
                when (kind) {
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
                    else -> return@withTimeoutOrNull null
                }
            } ?: return@withContext timeoutFailure()
            // Only a successful import releases its URI staging file: a
            // failed job's file must survive so Retry can re-read it.
            cleanupUrisFile()
            runCatching {
                postTerminal(
                    applicationContext.getString(R.string.lw_import_ready, result.frame.name)
                )
            }
            Result.success(
                workDataOf(
                    KEY_FRAME_ID to result.frame.id,
                    KEY_FRAME_NAME to result.frame.name,
                    KEY_NOTE to result.note
                )
            )
        } catch (e: CancellationException) {
            if (stallTimedOut) {
                timeoutFailure()
            } else {
                throw e
            }
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Import ran out of memory", e)
            runCatching { postTerminal(applicationContext.getString(R.string.lw_import_oom)) }
            Result.failure(workDataOf(KEY_ERROR to "", KEY_ERROR_KIND to ERROR_OOM))
        } catch (t: Throwable) {
            val kindName = if (t is SecurityException) ERROR_SOURCE_GONE else ERROR_GENERIC
            Log.w(TAG, "Import failed", t)
            val detail = t.message?.take(200).orEmpty()
            runCatching {
                postTerminal(
                    (if (kindName == ERROR_SOURCE_GONE) {
                        applicationContext.getString(R.string.lw_import_source_gone)
                    } else {
                        applicationContext.getString(R.string.lw_import_failed_detail)
                    }) + if (detail.isNotBlank()) "\n$detail" else ""
                )
            }
            Result.failure(
                workDataOf(KEY_ERROR to (t.message.orEmpty()), KEY_ERROR_KIND to kindName)
            )
        } finally {
            progressChannel.close()
            progressJob.cancel()
            watchdogJob.cancel()
            progressScope.cancel()
        }
    }

    private fun timeoutFailure(): Result {
        runCatching {
            postTerminal(applicationContext.getString(R.string.lw_import_timed_out))
        }
        return Result.failure(
            workDataOf(KEY_ERROR to "timeout", KEY_ERROR_KIND to ERROR_TIMEOUT)
        )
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
                .notify(NotificationHelper.ID_LIVING_FRAMES_IMPORT_DONE, notification)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "LivingFramesImport"

        const val TAG_IMPORT = "living_frames_import"

        /**
         * Single fixed unique-work name: the UI observes exactly this chain
         * via getWorkInfosForUniqueWorkFlow. Timestamped names accumulated
         * zombie ENQUEUED works that the observer re-adopted forever.
         */
        const val UNIQUE_NAME = "living_frames_import_unique"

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
        const val ERROR_TIMEOUT = "timeout"

        private const val PROGRESS_POLL_MS = 2_000L

        /** No progress callback for this long = wedged decode, not slow decode. */
        private const val STALL_MS = 90_000L
        private const val WATCHDOG_POLL_MS = 15_000L

        /** Hard cap for one import attempt (codec + fallback + encode). */
        private const val OVERALL_DEADLINE_MS = 10 * 60_000L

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
                    UNIQUE_NAME,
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
