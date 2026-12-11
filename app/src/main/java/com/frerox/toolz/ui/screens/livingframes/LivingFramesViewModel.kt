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

    private var importJob: Job? = null
    private var retryJob: Job? = null
    private var probeJob: Job? = null
    private var lastImport: Pair<String, suspend ((Float) -> Unit) -> LivingFrameImportResult>? = null

    @Volatile private var importCancelRequested = false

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
        // An import notification left by a dead process would never be dismissed.
        LivingFramesImportNotifications.cancel(context)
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

    private fun runImport(
        label: String,
        onAccepted: () -> Unit = {},
        block: suspend ((Float) -> Unit) -> LivingFrameImportResult
    ): Boolean {
        if (importJob?.isActive == true || _ui.value.import != null) {
            _messages.tryEmit(context.getString(R.string.lw_already_importing))
            return false
        }
        if (!_ui.value.loaded) {
            _messages.tryEmit(context.getString(R.string.lw_library_loading))
            return false
        }
        if (repo.isLoadFailed()) {
            _messages.tryEmit(context.getString(R.string.lw_library_failed))
            return false
        }
        importJob = viewModelScope.launch {
            LivingFramesImportCancellation.reset()
            _ui.update { it.copy(import = ImportState(label, 0f), importHidden = false, importError = null) }
            LivingFramesImportNotifications.start(context, label)
            var lastNotifiedPct = -1
            try {
                val res = block { p ->
                    // The notification's Cancel action cannot cancel a
                    // coroutine directly; it raises this flag and the next
                    // progress callback aborts through the normal cleanup path.
                    if (LivingFramesImportCancellation.consume()) {
                        importCancelRequested = true
                        throw CancellationException("Import cancelled")
                    }
                    val progress = p.coerceIn(0f, 1f)
                    _ui.update { s ->
                        s.copy(import = s.import?.copy(progress = progress))
                    }
                    val pct = (progress * 100).toInt()
                    if (pct / 5 != lastNotifiedPct / 5) {
                        lastNotifiedPct = pct
                        LivingFramesImportNotifications.update(context, label, progress)
                    }
                }
                savedStateHandle["lw_selected_id"] = res.frame.id
                _ui.update { it.copy(selectedId = res.frame.id) }
                _messages.emit(
                    res.note ?: context.getString(R.string.lw_import_ready, res.frame.name)
                )
            } catch (e: CancellationException) {
                val wasCancelled = importCancelRequested || LivingFramesImportCancellation.peek()
                if (wasCancelled) {
                    _messages.tryEmit(context.getString(R.string.lw_import_cancelled))
                }
                throw e
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                val message = when (e) {
                    is OutOfMemoryError -> context.getString(R.string.lw_import_oom)
                    is IllegalArgumentException, is IOException ->
                        e.message ?: context.getString(R.string.lw_import_failed)
                    else -> context.getString(R.string.lw_import_failed)
                }
                _ui.update { it.copy(importError = message) }
            } finally {
                importCancelRequested = false
                LivingFramesImportCancellation.reset()
                LivingFramesImportNotifications.cancel(context)
                _ui.update { it.copy(import = null, importHidden = false) }
                refreshStorage()
            }
        }
        onAccepted()
        lastImport = label to block
        return true
    }

    fun clearImportError() = _ui.update { it.copy(importError = null) }

    fun retryImport() {
        val last = lastImport ?: return
        if (importJob?.isActive == true || _ui.value.import != null) return
        runImport(last.first, block = last.second)
    }

    fun hideImport() = _ui.update { it.copy(importHidden = true) }

    fun showImport() = _ui.update { it.copy(importHidden = false) }

    fun cancelImport() {
        importCancelRequested = true
        LivingFramesImportCancellation.request()
        importJob?.cancel()
    }

    fun setImportQuality(quality: LivingFrameQuality) {
        savedStateHandle["lw_import_quality"] = quality.name
        _ui.update { it.copy(importQuality = quality) }
    }

    fun importGif(uri: Uri) {
        val quality = _ui.value.importQuality
        runImport(context.getString(R.string.lw_import_reading_gif)) { p ->
            importer.importGif(uri, quality, p)
        }
    }

    fun importPhoto(uri: Uri) {
        val quality = _ui.value.importQuality
        runImport(context.getString(R.string.lw_import_adding_photo)) { p ->
            importer.importPhoto(uri, quality, p)
        }
    }

    fun importSlideshow(uris: List<Uri>) {
        val quality = _ui.value.importQuality
        runImport(context.getString(R.string.lw_import_adding_photos)) { p ->
            importer.importSlideshow(uris, quality, p)
        }
    }

    fun onVideoPicked(uri: Uri) {
        if (importJob?.isActive == true || _ui.value.import != null) {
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
        runImport(
            context.getString(R.string.lw_import_decoding_video),
            onAccepted = { _ui.update { it.copy(pendingVideo = null) } }
        ) { p ->
            importer.importVideo(pv.uri, startMs, lengthMs, quality, fps, includeAudio = includeAudio, onProgress = p)
        }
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
    }
}
