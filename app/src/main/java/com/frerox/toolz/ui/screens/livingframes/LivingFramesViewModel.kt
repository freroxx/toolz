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

package com.frerox.toolz.ui.screens.livingframes

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.frerox.toolz.R
import com.frerox.toolz.data.livingframes.LivingFrame
import com.frerox.toolz.data.livingframes.LivingFrameCorners
import com.frerox.toolz.data.livingframes.LivingFrameFit
import com.frerox.toolz.data.livingframes.LivingFrameFps
import com.frerox.toolz.data.livingframes.LivingFrameImportResult
import com.frerox.toolz.data.livingframes.LivingFrameImporter
import com.frerox.toolz.data.livingframes.LivingFrameLoopMode
import com.frerox.toolz.data.livingframes.LivingFrameLoopTransition
import com.frerox.toolz.data.livingframes.LivingFrameQuality
import com.frerox.toolz.data.livingframes.LivingFrameResolution
import com.frerox.toolz.data.livingframes.LivingFrameSpeed
import com.frerox.toolz.data.livingframes.LivingFrameTapAction
import com.frerox.toolz.data.livingframes.LivingFrameType
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import com.frerox.toolz.data.livingframes.LivingFramesStorage
import com.frerox.toolz.widget.livingframes.LivingFramesSlideshow
import com.frerox.toolz.widget.livingframes.LivingFramesWidgetHelper
import com.frerox.toolz.worker.LivingFramesImportWorker
import com.frerox.toolz.worker.LivingFramesRenderWorker
import com.frerox.toolz.worker.LivingFramesWatchdogWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.LinkedHashMap
import javax.inject.Inject
import kotlin.math.roundToInt

data class ImportState(val label: String, val progress: Float?)

data class PendingVideo(
    val uri: Uri,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Float = 0f,
    val hasAudio: Boolean = false
)

/** One home-screen instance of the selected set, plus how it was last rendered. */
data class PlacedWidget(
    val widgetId: Int,
    val cells: String,
    val info: LivingFramesWidgetHelper.WidgetInfo?,
    val nextSlideIn: String?
)

data class LivingFramesUiState(
    val frames: List<LivingFrame> = emptyList(),
    val selectedId: String? = null,
    val loaded: Boolean = false,
    val import: ImportState? = null,
    /** True when the user hid the import dialog to keep customizing. */
    val importHidden: Boolean = false,
    val pendingVideo: PendingVideo? = null,
    val storage: LivingFramesStorage? = null,
    val loadFailed: Boolean = false,
    /** Applies to the next import; stored pixels can't be upgraded later. */
    val importQuality: LivingFrameQuality = LivingFrameQuality.DEFAULT,
    /** Widgets with a refresh enqueued but not yet known to have rendered. */
    val busyWidgets: Set<Int> = emptySet(),
    val busySkip: Boolean = false,
    val cleaningStorage: Boolean = false,
    /** Last import failure, kept until dismissed or retried. */
    val importError: String? = null,
    /** Work is enqueued but has not started running yet (quota/standby). */
    val importWaiting: Boolean = false,
    /** Waiting far too long: offer Restart instead of spinning forever. */
    val importStaleWaiting: Boolean = false,
    val probingVideo: Boolean = false
) {
    val selected: LivingFrame? get() = frames.firstOrNull { it.id == selectedId } ?: frames.firstOrNull()
}

@HiltViewModel
class LivingFramesViewModel @Inject constructor(
    private val repo: LivingFramesRepository,
    private val importer: LivingFrameImporter,
    private val savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _ui = MutableStateFlow(
        LivingFramesUiState(
            selectedId = savedStateHandle.get<String>("lw_selected_id"),
            importQuality = savedStateHandle.get<String>("lw_import_quality")
                ?.let { runCatching { LivingFrameQuality.valueOf(it) }.getOrNull() }
                ?: LivingFrameQuality.DEFAULT
        )
    )
    val ui: StateFlow<LivingFramesUiState> = _ui.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var retryJob: Job? = null
    private var probeJob: Job? = null

    // Imports run in LivingFramesImportWorker (survives this screen, app
    // backgrounding and process death); the ViewModel only observes them.
    // WorkInfo exposes no input data, so the active id + full import spec
    // (for Retry) live in SavedStateHandle, surviving process death too.
    private var activeImportWorkId: String? =
        savedStateHandle.get<String>("lw_active_import_id")
    private val handledImportIds = mutableSetOf<String>().also { set ->
        savedStateHandle.get<String>("lw_handled_imports")
            ?.split(',')?.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
            ?.let(set::addAll)
    }

    init {
        viewModelScope.launch {
            repo.ensureLoaded()
            _ui.update { it.copy(loadFailed = repo.isLoadFailed()) }
            refreshStorage()
            repo.frames.collect { list ->
                _ui.update {
                    val selectedId = it.selectedId?.takeIf { id -> list.any { f -> f.id == id } }
                        ?: list.firstOrNull()?.id
                    savedStateHandle["lw_selected_id"] = selectedId
                    it.copy(
                        frames = list,
                        loaded = true,
                        loadFailed = repo.isLoadFailed(),
                        selectedId = selectedId
                    )
                }
            }
        }
        // Reattach to any import the worker already runs (screen/process
        // death no longer loses it; WorkManager reschedules after a kill).
        viewModelScope.launch { observeImports() }
        val widgetIds = runCatching {
            LivingFramesWidgetHelper.allWidgetIdsOrNull(context)
        }.getOrNull()
        if (widgetIds == null || widgetIds.isNotEmpty()) {
            LivingFramesWatchdogWorker.schedule(context)
        }
    }

    private val _placedLoaded = MutableStateFlow(false)
    val placedLoaded: StateFlow<Boolean> = _placedLoaded.asStateFlow()

    /** Widgets of the selected set currently on the home screen, polled lightly while the tool is visible. */
    val placed: StateFlow<List<PlacedWidget>> = combine(
        _ui.map { it.selected?.id }.distinctUntilChanged(),
        flow { while (true) { emit(Unit); delay(2_000L) } }
    ) { id, _ -> id }
        .map { id -> if (id == null) null else readPlaced(id) }
        .onEach { if (it != null) _placedLoaded.value = true }
        .scan(emptyList<PlacedWidget>()) { acc, next -> next ?: acc }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private fun readPlaced(frameId: String): List<PlacedWidget>? {
        // Null (binder failure) must not read as "no widgets placed".
        val live = LivingFramesWidgetHelper.allWidgetIdsOrNull(context)?.toSet() ?: return null
        val frame = repo.get(frameId)
        return repo.boundWidgetIds(frameId).filter { it in live }.sorted().map { id ->
            PlacedWidget(
                widgetId = id,
                cells = LivingFramesWidgetHelper.cellLabel(context, id),
                info = LivingFramesWidgetHelper.readInfo(context, id),
                nextSlideIn = if (frame?.isSlideshow == true) LivingFramesSlideshow.nextLabel(context, id) else null
            )
        }
    }

    // -- selection ----------------------------------------------------------------

    fun select(id: String) {
        savedStateHandle["lw_selected_id"] = id
        _ui.update { it.copy(selectedId = id) }
    }

    fun coverFile(id: String): File =
        repo.coverFile(id).takeIf { it.isFile } ?: repo.frameFile(id, 0)

    fun audioFile(id: String): File? =
        repo.audioFile(id).takeIf { it.isFile }

    fun audioFilePath(id: String): String? =
        runCatching { repo.audioFile(id).takeIf { it.isFile }?.absolutePath }.getOrNull()

    fun refreshStorage() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) { repo.storage() }
            _ui.update { it.copy(storage = stats) }
        }
    }

    fun cleanupStorage() {
        if (_ui.value.cleaningStorage) return
        _ui.update { it.copy(cleaningStorage = true) }
        viewModelScope.launch {
            try {
                val freed = withContext(Dispatchers.IO) { repo.cleanupOrphans() }
                refreshStorage()
                _messages.emit(
                    if (freed > 0) {
                        context.getString(
                            R.string.lw_cleaned_up,
                            LivingFramesRepository.formatBytes(freed)
                        )
                    } else {
                        context.getString(R.string.lw_nothing_to_clean)
                    }
                )
            } finally {
                _ui.update { it.copy(cleaningStorage = false) }
            }
        }
    }

    fun retryLoad() {
        // A queued duplicate load could overwrite an import started after the
        // first attempt succeeded.
        if (retryJob?.isActive == true) return
        retryJob = viewModelScope.launch {
            repo.load()
            _ui.update {
                it.copy(
                    frames = repo.snapshot(),
                    loaded = true,
                    loadFailed = repo.isLoadFailed(),
                    selectedId = it.selectedId?.takeIf { id -> repo.get(id) != null }
                        ?: repo.snapshot().firstOrNull()?.id
                )
            }
            refreshStorage()
            if (!repo.isLoadFailed()) {
                // Recovery should restore widgets immediately rather than
                // waiting for the next hourly watchdog pass.
                LivingFramesWidgetHelper.allWidgetIdsOrNull(context)?.forEach { id ->
                    LivingFramesRenderWorker.enqueue(context, id)
                }
            }
        }
    }

    // -- import -----------------------------------------------------------------------

    /**
     * Enqueues an import in the worker (the durable home for decoding).
     * Returns false with a user message when an import is already running,
     * the library is still loading, or the library failed to load.
     */
    private fun startImport(
        kind: String,
        uris: List<Uri>,
        labelRes: Int,
        quality: LivingFrameQuality,
        startMs: Long = 0L,
        lengthMs: Long = 0L,
        targetFps: Int = 0,
        includeAudio: Boolean = true,
        onAccepted: () -> Unit = {}
    ): Boolean {
        if (activeImportWorkId != null || _ui.value.import != null) {
            // Escape hatch: a work stuck ENQUEUED past the stale threshold
            // (expedited quota exhausted, zombie) must not lock out every
            // future import forever. Cancel it and proceed with this one.
            val enqueuedAt = savedStateHandle.get<Long>("lw_imp_enqueued_at") ?: 0L
            val stale = _ui.value.importStaleWaiting ||
                (enqueuedAt > 0L && System.currentTimeMillis() - enqueuedAt > STALE_WAITING_MS)
            if (!stale || activeImportWorkId == null) {
                _messages.tryEmit(context.getString(R.string.lw_already_importing))
                return false
            }
            LivingFramesImportWorker.cancel(context)
            activeImportWorkId = null
            savedStateHandle["lw_active_import_id"] = null
            _ui.update { it.copy(import = null, importWaiting = false, importStaleWaiting = false) }
        }
        if (!_ui.value.loaded) {
            _messages.tryEmit(context.getString(R.string.lw_library_loading))
            return false
        }
        if (repo.isLoadFailed()) {
            _messages.tryEmit(context.getString(R.string.lw_library_failed))
            return false
        }
        LivingFramesImportCancellation.reset()
        val id = LivingFramesImportWorker.enqueue(
            context, kind, uris, labelRes, quality, startMs, lengthMs, targetFps, includeAudio
        )
        if (id == null) {
            _ui.update { it.copy(importError = context.getString(R.string.lw_import_failed_detail)) }
            return false
        }
        activeImportWorkId = id.toString()
        // Persist id + full spec: WorkInfo carries no input data, and both
        // reattachment after process death and Retry need them.
        savedStateHandle["lw_active_import_id"] = id.toString()
        savedStateHandle["lw_imp_kind"] = kind
        savedStateHandle["lw_imp_uris"] = uris.joinToString("\n") { it.toString() }
        savedStateHandle["lw_imp_quality"] = quality.name
        savedStateHandle["lw_imp_label"] = labelRes
        savedStateHandle["lw_imp_start"] = startMs
        savedStateHandle["lw_imp_len"] = lengthMs
        savedStateHandle["lw_imp_fps"] = targetFps
        savedStateHandle["lw_imp_audio"] = includeAudio
        savedStateHandle["lw_imp_enqueued_at"] = System.currentTimeMillis()
        // Indeterminate (null progress) until the worker reports its first
        // frame: a hard 0% reads as stuck.
        _ui.update {
            it.copy(
                import = ImportState(context.getString(labelRes), null),
                importHidden = false,
                importError = null
            )
        }
        onAccepted()
        return true
    }

    /** Records a terminal WorkInfo id once (survives process death via SavedStateHandle). */
    private fun markImportHandled(workId: String): Boolean {
        if (!handledImportIds.add(workId)) return false
        val trimmed = handledImportIds.toList().takeLast(8)
        handledImportIds.clear()
        handledImportIds.addAll(trimmed)
        savedStateHandle["lw_handled_imports"] = trimmed.joinToString(",")
        return true
    }

    private fun mapImportError(info: WorkInfo): String {
        val kind = info.outputData.getString(LivingFramesImportWorker.KEY_ERROR_KIND)
        return when (kind) {
            LivingFramesImportWorker.ERROR_OOM ->
                context.getString(R.string.lw_import_oom)
            LivingFramesImportWorker.ERROR_SOURCE_GONE ->
                context.getString(R.string.lw_import_source_gone)
            LivingFramesImportWorker.ERROR_TIMEOUT ->
                context.getString(R.string.lw_import_timed_out)
            else -> {
                val msg = info.outputData.getString(LivingFramesImportWorker.KEY_ERROR)
                    ?.takeIf { it.isNotBlank() }
                // Localized importer strings pass through; anything that
                // looks like framework/native text collapses to the one
                // clear sentence (the worker logs the raw cause).
                val technical = msg == null || msg.length > 160 ||
                    listOf(
                        "android.", "java.", "Codec", "Decoder", "Partial",
                        "not completed", "This job"
                    ).any {
                        msg.contains(it, ignoreCase = true)
                    }
                if (technical) {
                    context.getString(R.string.lw_import_failed_detail)
                } else {
                    msg
                }
            }
        }
    }

    /**
     * Mirrors the worker's state into the UI. WorkInfo carries no input
     * data, so the current import is identified by the persisted active
     * id (falling back to any running work, then any unhandled terminal
     * work); terminal outcomes are announced exactly once per work id.
     */
    private suspend fun observeImports() {
        // Resubscribe on any failure: a one-shot collect that dies leaves
        // the optimistic UI frozen forever with the active id uncleared.
        var emptySinceMs = 0L
        var lastProgressId: String? = null
        var lastProgressValue = 0f
        while (true) {
            try {
                WorkManager.getInstance(context)
                    .getWorkInfosForUniqueWorkFlow(LivingFramesImportWorker.UNIQUE_NAME)
                    .collect { infos ->
                        fun clearActive(idStr: String) {
                            if (activeImportWorkId == idStr) activeImportWorkId = null
                            if (savedStateHandle.get<String>("lw_active_import_id") == idStr) {
                                savedStateHandle["lw_active_import_id"] = null
                            }
                        }
                        val byId = infos.associateBy { it.id.toString() }
                        val current = activeImportWorkId?.let { byId[it] }
                            ?: infos.firstOrNull {
                                it.state == WorkInfo.State.ENQUEUED ||
                                    it.state == WorkInfo.State.RUNNING ||
                                    it.state == WorkInfo.State.BLOCKED
                            }
                            ?: infos.firstOrNull {
                                it.state.isFinished && it.id.toString() !in handledImportIds
                            }
                        if (current == null) {
                            // Grace window: the enqueue insert may not be
                            // visible yet on the first emissions. Only
                            // forget the active id once the unique chain
                            // has stayed empty for a while.
                            val now = System.currentTimeMillis()
                            if (emptySinceMs == 0L) emptySinceMs = now
                            if (now - emptySinceMs > UNKNOWN_GRACE_MS) {
                                activeImportWorkId = null
                                savedStateHandle["lw_active_import_id"] = null
                                _ui.update { it.copy(import = null, importWaiting = false, importStaleWaiting = false) }
                            }
                            return@collect
                        }
                        emptySinceMs = 0L
                        val idStr = current.id.toString()
                        when (current.state) {
                            WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                                if (activeImportWorkId != idStr) {
                                    activeImportWorkId = idStr
                                    savedStateHandle["lw_active_import_id"] = idStr
                                    lastProgressId = null
                                    lastProgressValue = 0f
                                    _ui.update { it.copy(importHidden = false, importError = null) }
                                }
                                val waiting = current.state == WorkInfo.State.ENQUEUED
                                val enqueuedAt = savedStateHandle.get<Long>("lw_imp_enqueued_at") ?: 0L
                                val staleWaiting = waiting && enqueuedAt > 0L &&
                                    System.currentTimeMillis() - enqueuedAt > STALE_WAITING_MS
                                val specLabel = savedStateHandle.get<Int>("lw_imp_label")
                                val labelRes = when {
                                    waiting -> R.string.lw_import_waiting_start
                                    idStr == activeImportWorkId && specLabel != null -> specLabel
                                    else -> R.string.lw_notification_title
                                }
                                var p = current.progress.getFloat(
                                    LivingFramesImportWorker.KEY_PROGRESS, -1f
                                )
                                if (p >= 0f) {
                                    // Monotonic per work id: a lower value
                                    // (fallback pass restart) never moves
                                    // the bar backwards.
                                    if (lastProgressId == idStr && p < lastProgressValue) {
                                        p = lastProgressValue
                                    } else {
                                        lastProgressId = idStr
                                        lastProgressValue = p
                                    }
                                }
                                _ui.update {
                                    it.copy(
                                        import = ImportState(
                                            context.getString(labelRes),
                                            if (p < 0f) null else p.coerceIn(0f, 1f)
                                        ),
                                        importWaiting = waiting,
                                        importStaleWaiting = staleWaiting
                                    )
                                }
                            }
                            WorkInfo.State.SUCCEEDED -> {
                                clearActive(idStr)
                                _ui.update { it.copy(import = null, importHidden = false, importWaiting = false, importStaleWaiting = false) }
                                if (markImportHandled(idStr)) {
                                    runCatching { WorkManager.getInstance(context).pruneWork() }
                                    val frameId = current.outputData.getString(
                                        LivingFramesImportWorker.KEY_FRAME_ID
                                    )
                                    val name = current.outputData.getString(
                                        LivingFramesImportWorker.KEY_FRAME_NAME
                                    ).orEmpty()
                                    if (frameId != null) {
                                        savedStateHandle["lw_selected_id"] = frameId
                                        _ui.update { it.copy(selectedId = frameId) }
                                    }
                                    val note = current.outputData.getString(
                                        LivingFramesImportWorker.KEY_NOTE
                                    )
                                    _messages.emit(
                                        note ?: context.getString(R.string.lw_import_ready, name)
                                    )
                                    refreshStorage()
                                }
                            }
                            WorkInfo.State.FAILED -> {
                                clearActive(idStr)
                                _ui.update { it.copy(import = null, importHidden = false, importWaiting = false, importStaleWaiting = false) }
                                if (markImportHandled(idStr)) {
                                    runCatching { WorkManager.getInstance(context).pruneWork() }
                                    _ui.update { it.copy(importError = mapImportError(current)) }
                                    refreshStorage()
                                }
                            }
                            WorkInfo.State.CANCELLED -> {
                                clearActive(idStr)
                                _ui.update { it.copy(import = null, importHidden = false, importWaiting = false, importStaleWaiting = false) }
                                if (markImportHandled(idStr)) {
                                    runCatching { WorkManager.getInstance(context).pruneWork() }
                                    _messages.tryEmit(context.getString(R.string.lw_import_cancelled))
                                }
                            }
                        }
                    }
                // Flow completed without error (should not happen): loop
                // resubscribes rather than leaving the UI frozen.
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.w("LivingFramesVM", "Import observation failed; resubscribing", t)
                delay(1_000L)
            }
        }
    }

    fun clearImportError() = _ui.update { it.copy(importError = null) }

    /**
     * Cancels the current (typically stale-waiting) import and re-enqueues
     * the same persisted spec. The old work id is pre-marked handled so
     * its CANCELLED state does not announce as a user cancellation.
     */
    fun restartImport() {
        activeImportWorkId?.let { markImportHandled(it) }
        LivingFramesImportWorker.cancel(context)
        activeImportWorkId = null
        savedStateHandle["lw_active_import_id"] = null
        _ui.update {
            it.copy(import = null, importWaiting = false, importStaleWaiting = false)
        }
        retryImport()
    }

    fun retryImport() {
        if (activeImportWorkId != null || _ui.value.import != null) return
        // The spec persisted at enqueue time (survives process death, unlike
        // the old in-memory lambda): rebuild the same import from it.
        val kind = savedStateHandle.get<String>("lw_imp_kind") ?: return
        val uris = savedStateHandle.get<String>("lw_imp_uris")
            ?.split('\n')
            ?.mapNotNull { it.trim().takeIf { s -> s.isNotEmpty() } }
            ?.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
            ?: return
        if (uris.isEmpty()) return
        val quality = runCatching {
            LivingFrameQuality.valueOf(savedStateHandle.get<String>("lw_imp_quality").orEmpty())
        }.getOrDefault(_ui.value.importQuality)
        startImport(
            kind = kind,
            uris = uris,
            labelRes = savedStateHandle.get<Int>("lw_imp_label")
                ?: R.string.lw_notification_title,
            quality = quality,
            startMs = savedStateHandle.get<Long>("lw_imp_start") ?: 0L,
            lengthMs = savedStateHandle.get<Long>("lw_imp_len") ?: 0L,
            targetFps = savedStateHandle.get<Int>("lw_imp_fps") ?: 0,
            includeAudio = savedStateHandle.get<Boolean>("lw_imp_audio") ?: true
        )
    }

    fun hideImport() = _ui.update { it.copy(importHidden = true) }

    fun showImport() = _ui.update { it.copy(importHidden = false) }

    fun cancelImport() {
        LivingFramesImportWorker.cancel(context)
    }

    fun setImportQuality(quality: LivingFrameQuality) {
        savedStateHandle["lw_import_quality"] = quality.name
        _ui.update { it.copy(importQuality = quality) }
    }

    fun importGif(uri: Uri) {
        startImport(
            LivingFramesImportWorker.KIND_GIF, listOf(uri),
            R.string.lw_import_reading_gif, _ui.value.importQuality
        )
    }

    fun importPhoto(uri: Uri) {
        startImport(
            LivingFramesImportWorker.KIND_PHOTO, listOf(uri),
            R.string.lw_import_adding_photo, _ui.value.importQuality
        )
    }

    fun importSlideshow(uris: List<Uri>) {
        startImport(
            LivingFramesImportWorker.KIND_SLIDESHOW, uris,
            R.string.lw_import_adding_photos, _ui.value.importQuality
        )
    }

    fun onVideoPicked(uri: Uri) {
        if (activeImportWorkId != null || _ui.value.import != null) {
            _messages.tryEmit(context.getString(R.string.lw_already_importing))
            return
        }
        probeJob?.cancel()
        _ui.update { it.copy(probingVideo = true) }
        probeJob = viewModelScope.launch {
            try {
                val probe = importer.probeVideo(uri)
                if (probe == null || probe.durationMs <= 0L) {
                    _messages.emit(context.getString(R.string.lw_video_unreadable))
                } else {
                    _ui.update {
                        it.copy(
                            pendingVideo = PendingVideo(
                                uri = uri,
                                durationMs = probe.durationMs,
                                width = probe.width,
                                height = probe.height,
                                fps = probe.fps,
                                hasAudio = probe.hasAudio
                            )
                        )
                    }
                }
            } finally {
                _ui.update { it.copy(probingVideo = false) }
            }
        }
    }

    fun cancelVideoProbe() {
        probeJob?.cancel()
        _ui.update { it.copy(probingVideo = false) }
    }

    fun cancelVideo() = _ui.update { it.copy(pendingVideo = null) }

    fun confirmVideo(
        startMs: Long,
        lengthMs: Long,
        fps: Int,
        quality: LivingFrameQuality = _ui.value.importQuality,
        includeAudio: Boolean = true
    ) {
        val pv = _ui.value.pendingVideo ?: return
        startImport(
            kind = LivingFramesImportWorker.KIND_VIDEO,
            uris = listOf(pv.uri),
            labelRes = R.string.lw_import_decoding_video,
            quality = quality,
            startMs = startMs,
            lengthMs = lengthMs,
            targetFps = fps,
            includeAudio = includeAudio,
            onAccepted = { _ui.update { it.copy(pendingVideo = null) } }
        )
    }

    suspend fun videoThumb(uri: Uri, atMs: Long): ImageBitmap? =
        importer.videoThumbnail(uri, atMs)?.asImageBitmap()

    // -- editing (instant in memory, debounced to disk and to the widgets) -----------------------

    private fun edit(id: String, pushToWidgets: Boolean = true, transform: (LivingFrame) -> LivingFrame) {
        repo.update(id, transform)
        if (pushToWidgets) scheduleWidgetRefresh(id)
    }

    private fun scheduleWidgetRefresh(id: String) {
        LivingFramesRenderWorker.enqueue(context, repo.boundWidgetIds(id).toIntArray(), delayMs = 600L)
    }

    fun setFps(id: String, fps: Int) = edit(id) { it.copy(fps = LivingFrameFps.snap(fps)) }

    fun setSpeed(id: String, speed: Float) =
        edit(id) { it.copy(speed = LivingFrameSpeed.snap(speed)) }

    fun setResolution(id: String, percent: Int) =
        edit(id) { it.copy(resolutionPercent = LivingFrameResolution.snap(percent)) }

    fun setLoopMode(id: String, mode: LivingFrameLoopMode) = edit(id) { it.copy(loopMode = mode) }

    fun setLoopTransition(id: String, transition: LivingFrameLoopTransition) =
        edit(id) { it.copy(loopTransition = transition) }
    fun setFit(id: String, fit: LivingFrameFit) = edit(id) { it.copy(fit = fit) }

    fun setTapAction(id: String, action: LivingFrameTapAction) = edit(id) { frame ->
        if (action == LivingFrameTapAction.OPEN_TOOL && frame.tapTargetRoute.isBlank()) {
            frame.copy(
                tapAction = action,
                tapTargetRoute = LivingFrameTools.ALL.first().route
            )
        } else {
            frame.copy(tapAction = action)
        }
    }

    fun setTapTarget(id: String, route: String) = edit(id) { frame ->
        frame.copy(
            tapAction = LivingFrameTapAction.OPEN_TOOL,
            tapTargetRoute = LivingFrameTools.routeOrNull(route) ?: frame.tapTargetRoute
        )
    }
    fun setOpacity(id: String, opacity: Float) = edit(id) { it.copy(opacity = opacity.coerceIn(0.4f, 1f)) }
    fun setCorner(id: String, dp: Int) =
        edit(id) { it.copy(cornerRadiusDp = LivingFrameCorners.snap(dp)) }
    fun setShowCaption(id: String, show: Boolean) = edit(id) { it.copy(showCaption = show) }
    fun setShuffle(id: String, shuffle: Boolean) = edit(id, pushToWidgets = false) { it.copy(shuffle = shuffle) }

    fun setName(id: String, name: String) {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return
        edit(id, pushToWidgets = repo.get(id)?.showCaption == true) { it.copy(name = clean) }
    }

    fun setSlideshowInterval(id: String, mins: Int) {
        val clamped = mins.coerceIn(1, 1440)
        edit(id, pushToWidgets = false) { it.copy(slideshowIntervalMin = clamped) }
        repo.boundWidgetIds(id).forEach { LivingFramesSlideshow.schedule(context, it, clamped) }
    }

    // -- widget actions --------------------------------------------------------------------------------

    fun pinToHome(frame: LivingFrame): Boolean {
        LivingFramesWidgetHelper.setPendingPinFrame(context, frame.id)
        return LivingFramesWidgetHelper.requestPin(context, frame)
    }

    fun refreshWidget(widgetId: Int) {
        if (widgetId in _ui.value.busyWidgets) return
        _ui.update { it.copy(busyWidgets = it.busyWidgets + widgetId) }
        LivingFramesRenderWorker.enqueue(context, widgetId)
        viewModelScope.launch {
            delay(3_000L)
            _ui.update { it.copy(busyWidgets = it.busyWidgets - widgetId) }
        }
        _messages.tryEmit(context.getString(R.string.lw_widget_updated))
    }

    fun skipSlide(frameId: String) {
        if (_ui.value.busySkip) return
        _ui.update { it.copy(busySkip = true) }
        viewModelScope.launch {
            try {
                val ids = repo.boundWidgetIds(frameId)
                if (ids.isEmpty()) {
                    _messages.emit(context.getString(R.string.lw_add_slideshow_first))
                    return@launch
                }
                val frame = repo.get(frameId) ?: return@launch
                ids.forEach { id ->
                    LivingFramesSlideshow.advanceNow(context, id, frame)
                    LivingFramesRenderWorker.enqueue(context, id)
                }
                if (ids.isNotEmpty()) {
                    _messages.emit(context.getString(R.string.lw_photo_skipped))
                }
            } finally {
                _ui.update { it.copy(busySkip = false) }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            val widgetIds = repo.boundWidgetIds(id)
            if (!repo.delete(id)) {
                _messages.emit(context.getString(R.string.lw_delete_failed))
                return@launch
            }
            widgetIds.forEach { wid ->
                LivingFramesRenderWorker.cancel(context, wid)
                LivingFramesWidgetHelper.pushPlaceholder(
                    context,
                    wid,
                    context.getString(R.string.lw_widget_placeholder_deleted)
                )
                LivingFramesSlideshow.cancel(context, wid)
                LivingFramesWidgetHelper.clearInfo(context, wid)
            }
            clearPreviewCacheFor(id)
            refreshStorage()
            _messages.emit(context.getString(R.string.lw_set_deleted))
        }
    }

    // -- in-app preview ------------------------------------------------------------------------------------

    private val previewLru = LinkedHashMap<String, ImageBitmap>(32, 0.75f, true)
    private val previewLruSizes = HashMap<String, Long>()
    private var previewLruBytes = 0L

    private fun clearPreviewCacheFor(id: String) {
        synchronized(previewLru) {
            val keys = previewLru.keys.filter { it.startsWith("$id:") }
            keys.forEach { key ->
                previewLru.remove(key)
                previewLruBytes -= previewLruSizes.remove(key) ?: 0L
            }
        }
    }

    /** Inserts [bmp] (recycling it if a concurrent decode already cached [key]). */
    private fun cachePreview(key: String, bmp: ImageBitmap, bytes: Long): ImageBitmap {
        synchronized(previewLru) {
            previewLru[key]?.let { existing ->
                runCatching { bmp.asAndroidBitmap().recycle() }
                return existing
            }
            previewLru.put(key, bmp)
            previewLruSizes[key] = bytes
            previewLruBytes += bytes
            while (previewLruBytes > PREVIEW_CACHE_BUDGET_BYTES && previewLru.isNotEmpty()) {
                val eldest = previewLru.entries.first()
                previewLru.remove(eldest.key)
                previewLruBytes -= previewLruSizes.remove(eldest.key) ?: 0L
            }
            return bmp
        }
    }

    /**
     * Decodes a single preview frame on demand, keeping only a byte-bounded
     * LRU of the most recently shown frames so long clips stream without OOM.
     */
    suspend fun previewFrameAt(frame: LivingFrame, sourceIndex: Int, side: Int = 560): ImageBitmap? {
        if (frame.frameCount <= 0) return null
        val idx = sourceIndex.coerceIn(0, frame.frameCount - 1)
        val key = "${frame.id}:${frame.createdAt}:$idx:$side"
        synchronized(previewLru) { previewLru[key]?.let { return it } }
        var decoded: ImageBitmap? = null
        var decodedBytes = 0L
        try {
            withContext(Dispatchers.IO) {
                val src = repo.decodeAtLeast(frame.id, idx, side) ?: return@withContext null
                val capped = capSide(src, side)
                decodedBytes = capped.byteCount.toLong()
                decoded = capped.asImageBitmap()
                decoded
            }
        } catch (e: CancellationException) {
            // Cancellation lands at the withContext boundary after the
            // (non-interruptible) decode finished: cache the paid-for bitmap
            // before propagating so fast scrubbing does not thrash.
            decoded?.let { bmp -> withContext(kotlinx.coroutines.NonCancellable) { cachePreview(key, bmp, decodedBytes) } }
            throw e
        } catch (t: Throwable) {
            // A decode OOM must degrade to the unavailable placeholder, not
            // crash the preview coroutine (or the prefetch loop feeding it).
            return null
        }
        val bmp = decoded ?: return null
        return withContext(kotlinx.coroutines.NonCancellable) { cachePreview(key, bmp, decodedBytes) }
    }

    private fun capSide(bmp: Bitmap, side: Int): Bitmap {
        val longest = maxOf(bmp.width, bmp.height)
        if (longest <= side) return bmp
        val s = side / longest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            bmp, (bmp.width * s).roundToInt().coerceAtLeast(1), (bmp.height * s).roundToInt().coerceAtLeast(1), true
        )
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }

    private companion object {
        const val PREVIEW_CACHE_BUDGET_BYTES = 24L * 1024 * 1024

        /** Enqueue-visibility grace before forgetting an unknown active id. */
        const val UNKNOWN_GRACE_MS = 10_000L

        /** ENQUEUED this long without starting counts as stale (restartable). */
        const val STALE_WAITING_MS = 90_000L
    }
}
