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

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.worker.MusicDownloadWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates multi-song music downloads with strict admission control.
 *
 * - Admits at most [MAX_CONCURRENT_DOWNLOADS] (3) active WorkManager jobs at a time
 *   instead of blocking waiting workers on a semaphore.
 * - Persists ONLY stage transitions (queued/resolving/downloading/converting/tagging/
 *   completed/failed/cancelled) to DataStore JSON — never high-frequency progress ticks.
 * - Reconciles live WorkManager state on startup so stale spinners never survive restarts.
 */
@Singleton
class MusicDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) {
    companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 3
        private const val MAX_HISTORY_ITEMS = 25
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val workManager by lazy { WorkManager.getInstance(context) }

    private val _tasks = MutableStateFlow<List<MusicDownloadTask>>(emptyList())
    val tasks: StateFlow<List<MusicDownloadTask>> = _tasks.asStateFlow()

    val activeCount: StateFlow<Int> = tasks
        .map { list -> list.count { it.stage.isActive } }
        .stateIn(scope, SharingStarted.Eagerly, 0)

    val aggregateProgress: StateFlow<Float> = tasks
        .map { list ->
            val active = list.filter { it.stage.isActive }
            if (active.isEmpty()) 0f
            else active.map { it.progress.coerceIn(0f, 1f) }.average().toFloat()
        }
        .stateIn(scope, SharingStarted.Eagerly, 0f)

    init {
        scope.launch {
            restorePersistedTasks()
            observeWorkManager()
        }
    }

    private suspend fun restorePersistedTasks() {
        val raw = runCatching { settingsRepository.musicDownloadTasksJson.first() }.getOrNull()
        if (raw.isNullOrBlank()) return
        val restored = runCatching {
            json.decodeFromString(ListSerializer(MusicDownloadTask.serializer()), raw)
        }.getOrDefault(emptyList())
        if (restored.isNotEmpty()) {
            _tasks.value = restored.take(MAX_HISTORY_ITEMS)
        }
    }

    private fun persistStageSnapshot(list: List<MusicDownloadTask>) {
        scope.launch {
            val trimmed = list.take(MAX_HISTORY_ITEMS)
            val encoded = runCatching {
                json.encodeToString(ListSerializer(MusicDownloadTask.serializer()), trimmed)
            }.getOrNull()
            settingsRepository.setMusicDownloadTasksJson(encoded)
        }
    }

    private fun observeWorkManager() {
        scope.launch {
            workManager.getWorkInfosByTagFlow(MusicDownloadWorker.TAG_MUSIC_DOWNLOAD).collect { infos ->
                val byTrackId = infos.mapNotNull { info ->
                    val id = info.tags
                        .firstOrNull { it.startsWith(MusicDownloadWorker.TAG_DOWNLOAD_PREFIX) }
                        ?.removePrefix(MusicDownloadWorker.TAG_DOWNLOAD_PREFIX)
                        ?.takeIf { it.isNotBlank() }
                    id?.let { it to info }
                }.groupBy({ it.first }, { it.second })

                var stageChanged = false
                _tasks.update { current ->
                    current.map { task ->
                        val candidates = byTrackId[task.track.id].orEmpty()
                        if (candidates.isEmpty()) return@map task
                        // Match the exact WorkRequest UUID when known so stale FAILED
                        // runs from previous retries can never overwrite a newer run.
                        val info = task.workId?.let { id ->
                            candidates.firstOrNull { it.id.toString() == id }
                        } ?: candidates.firstOrNull { !it.state.isFinished }
                            ?: candidates.firstOrNull { it.state == WorkInfo.State.SUCCEEDED }
                            ?: candidates.firstOrNull { it.state == WorkInfo.State.FAILED }
                            ?: candidates.first()
                        val nextTask = when (info.state) {
                            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                                if (task.stage.isTerminal) task
                                else task.copy(stage = DownloadStage.QUEUED)
                            }
                            WorkInfo.State.RUNNING -> {
                                val rawStage = info.progress.getString(MusicDownloadWorker.KEY_STAGE)
                                val parsedStage = rawStage?.let {
                                    runCatching { DownloadStage.valueOf(it) }.getOrNull()
                                } ?: DownloadStage.DOWNLOADING
                                val p = info.progress.getFloat(MusicDownloadWorker.KEY_PROGRESS, task.progress)
                                    .coerceIn(0f, 0.99f)
                                val bytes = info.progress.getLong(MusicDownloadWorker.KEY_BYTES_DOWNLOADED, task.bytesDownloaded)
                                val total = info.progress.getLong(MusicDownloadWorker.KEY_TOTAL_BYTES, task.totalBytes)
                                val speed = info.progress.getLong(MusicDownloadWorker.KEY_SPEED_BPS, task.speedBytesPerSec)
                                task.copy(
                                    stage = parsedStage,
                                    progress = maxOf(task.progress.coerceAtMost(0.99f), p),
                                    bytesDownloaded = bytes,
                                    totalBytes = total,
                                    speedBytesPerSec = speed,
                                    error = null
                                )
                            }
                            WorkInfo.State.SUCCEEDED -> task.copy(
                                stage = DownloadStage.COMPLETED,
                                progress = 1f,
                                speedBytesPerSec = 0L,
                                error = null,
                                outputUri = info.outputData.getString(MusicDownloadWorker.KEY_OUTPUT_URI) ?: task.outputUri
                            )
                            WorkInfo.State.FAILED -> task.copy(
                                stage = DownloadStage.FAILED,
                                speedBytesPerSec = 0L,
                                error = info.outputData.getString(MusicDownloadWorker.KEY_ERROR)
                                    ?: "Download failed. Check connection or format."
                            )
                            WorkInfo.State.CANCELLED -> task.copy(
                                stage = DownloadStage.CANCELLED,
                                speedBytesPerSec = 0L
                            )
                        }
                        if (nextTask.stage != task.stage) stageChanged = true
                        nextTask
                    }
                }
                if (stageChanged) {
                    persistStageSnapshot(_tasks.value)
                }
            }
        }
    }

    /**
     * Admits a download if fewer than [MAX_CONCURRENT_DOWNLOADS] are active.
     * Never blocks a worker thread; returns [EnqueueDownloadResult.LimitReached]
     * so the UI can inform the user immediately.
     */
    fun enqueue(track: CatalogTrack, format: String, quality: String): EnqueueDownloadResult {
        val current = _tasks.value
        val existingActive = current.firstOrNull { it.track.id == track.id && it.stage.isActive }
        if (existingActive != null) {
            return EnqueueDownloadResult.AlreadyActive
        }

        val currentActiveCount = current.count { it.stage.isActive }
        if (currentActiveCount >= MAX_CONCURRENT_DOWNLOADS) {
            return EnqueueDownloadResult.LimitReached(
                maxConcurrent = MAX_CONCURRENT_DOWNLOADS,
                activeCount = currentActiveCount
            )
        }

        val taskFormat = format.uppercase()
        val taskQuality = quality.uppercase()
        val request = OneTimeWorkRequestBuilder<MusicDownloadWorker>()
            .setInputData(
                workDataOf(
                    MusicDownloadWorker.KEY_TRACK_ID to track.id,
                    MusicDownloadWorker.KEY_TRACK_TITLE to track.title,
                    MusicDownloadWorker.KEY_TRACK_ARTIST to track.artist,
                    MusicDownloadWorker.KEY_SOURCE_URL to track.sourceUrl,
                    MusicDownloadWorker.KEY_THUMBNAIL_URL to track.thumbnailUrl,
                    MusicDownloadWorker.KEY_DURATION to track.duration,
                    MusicDownloadWorker.KEY_FORMAT to taskFormat,
                    MusicDownloadWorker.KEY_QUALITY to taskQuality
                )
            )
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag("${MusicDownloadWorker.TAG_DOWNLOAD_PREFIX}${track.id}")
            .addTag(MusicDownloadWorker.TAG_MUSIC_DOWNLOAD)
            .build()

        val taskWithWorkId = MusicDownloadTask(
            track = track,
            format = taskFormat,
            quality = taskQuality,
            stage = DownloadStage.QUEUED,
            progress = 0.01f,
            createdAtMs = System.currentTimeMillis(),
            workId = request.id.toString()
        )
        _tasks.update { list ->
            (listOf(taskWithWorkId) + list.filterNot { it.track.id == track.id }).take(MAX_HISTORY_ITEMS)
        }
        persistStageSnapshot(_tasks.value)

        workManager.enqueueUniqueWork(
            "music_download_${track.id}",
            ExistingWorkPolicy.REPLACE,
            request
        )
        return EnqueueDownloadResult.Enqueued
    }

    fun cancel(trackId: String) {
        workManager.cancelAllWorkByTag("${MusicDownloadWorker.TAG_DOWNLOAD_PREFIX}$trackId")
        _tasks.update { list ->
            list.map {
                if (it.track.id == trackId && it.stage.isActive) {
                    it.copy(stage = DownloadStage.CANCELLED, speedBytesPerSec = 0L)
                } else it
            }
        }
        persistStageSnapshot(_tasks.value)
    }

    fun cancelAll() {
        val activeIds = _tasks.value.filter { it.stage.isActive }.map { it.track.id }
        activeIds.forEach { id ->
            workManager.cancelAllWorkByTag("${MusicDownloadWorker.TAG_DOWNLOAD_PREFIX}$id")
        }
        _tasks.update { list ->
            list.map {
                if (it.stage.isActive) it.copy(stage = DownloadStage.CANCELLED, speedBytesPerSec = 0L)
                else it
            }
        }
        persistStageSnapshot(_tasks.value)
    }

    fun retry(trackId: String): EnqueueDownloadResult {
        val task = _tasks.value.firstOrNull { it.track.id == trackId } ?: return EnqueueDownloadResult.AlreadyActive
        return enqueue(task.track, task.format, task.quality)
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.stage.isActive } }
        persistStageSnapshot(_tasks.value)
    }

    fun removeTask(trackId: String) {
        _tasks.update { list -> list.filterNot { it.track.id == trackId } }
        persistStageSnapshot(_tasks.value)
    }
}
