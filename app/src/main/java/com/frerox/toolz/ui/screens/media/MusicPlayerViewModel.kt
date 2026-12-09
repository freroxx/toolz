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

package com.frerox.toolz.ui.screens.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import android.os.SystemClock
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.frerox.toolz.data.catalog.CatalogRepository
import com.frerox.toolz.data.catalog.CatalogTrack
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.Playlist
import com.frerox.toolz.data.music.toMediaItem
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.MusicPlayerService
import com.frerox.toolz.ui.screens.media.controllers.EqualizerController
import com.frerox.toolz.ui.screens.media.controllers.PlaybackTransport
import com.frerox.toolz.ui.screens.media.controllers.PlaylistManager
import com.frerox.toolz.ui.screens.media.controllers.QueueManager
import com.frerox.toolz.ui.screens.media.controllers.SleepTimerManager
import com.frerox.toolz.ui.screens.media.controllers.VisualizerDelegate
import com.frerox.toolz.util.MusicVisualizerManager
import com.frerox.toolz.util.OfflineManager
import com.frerox.toolz.util.OfflineState
import com.frerox.toolz.util.VibrationManager
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import java.io.File
import java.util.Locale

// P1-02: MusicUiState/QueueEntry/SortOrder extracted to MusicUiState.kt

@HiltViewModel
class MusicPlayerViewModel @Inject constructor(
    val repository: MusicRepository,
    private val catalogRepository: CatalogRepository,
    private val settingsRepository: SettingsRepository,
    private val offlineManager: OfflineManager,
    val vibrationManager: VibrationManager,
    val player: ExoPlayer,
    private val visualizerManager: MusicVisualizerManager,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState = _uiState.asStateFlow()
    // P2-01 fix: sliced flows so sections can collect only what they need without full-screen recomposition
    val currentTrackFlow = uiState.map { it.currentTrack }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val isPlayingFlow = uiState.map { it.isPlaying }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // Controllers — thin facade delegates
    @Suppress("UNNECESSARY_LATEINIT")
    private lateinit var queueManager: QueueManager
    @Suppress("UNNECESSARY_LATEINIT")
    private lateinit var playbackTransport: PlaybackTransport
    @Suppress("UNNECESSARY_LATEINIT")
    private lateinit var equalizerController: EqualizerController
    @Suppress("UNNECESSARY_LATEINIT")
    private lateinit var visualizerDelegate: VisualizerDelegate
    @Suppress("UNNECESSARY_LATEINIT")
    private lateinit var playlistManager: PlaylistManager
    @Suppress("UNNECESSARY_LATEINIT")
    private lateinit var sleepTimerManager: SleepTimerManager

    private val _fallbackPlaybackPosition = MutableStateFlow(0L)
    private val _fallbackDuration = MutableStateFlow(0L)
    private val _fallbackSlider = MutableStateFlow<Long?>(null)
    private val _fallbackShowSleep = MutableStateFlow(false)
    private val _fallbackVisualizer = MutableStateFlow(FloatArray(0))
    private val _fallbackEqualizer = MutableStateFlow<List<String>>(emptyList())
    private val _fallbackQueue = MutableStateFlow<List<QueueEntry>>(emptyList())
    private val _fallbackQueueIndex = MutableStateFlow(0)

    // DEV-SPOOF streams: the fake library/queue fed while the music sandbox is on.
    private val _sandboxPosition = MutableStateFlow(0L)
    private val _sandboxDuration = MutableStateFlow(0L)
    private val _sandboxSlider = MutableStateFlow<Long?>(null)
    private val _sandboxVisualizer = MutableStateFlow(FloatArray(0))
    private val _sandboxQueue = MutableStateFlow<List<QueueEntry>>(emptyList())
    private val _sandboxQueueIndex = MutableStateFlow(0)
    private val _sandboxControllerReady = MutableStateFlow(true)
    private var musicSandboxJob: Job? = null
    private var realMusicPipelineStarted = false
    private var sandboxSessionActive = false
    private var sandboxSleepRemainingMs: Long? = null

    // Exposed flows delegating to controllers (public API identical). The DEV-SPOOF
    // music sandbox takes precedence: every consumer reads the fake stream instead.
    val playbackPosition: StateFlow<Long>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxPosition
        } else if (::playbackTransport.isInitialized) {
            playbackTransport.playbackPosition
        } else {
            _fallbackPlaybackPosition
        }
    val duration: StateFlow<Long>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxDuration
        } else if (::playbackTransport.isInitialized) {
            playbackTransport.duration
        } else {
            _fallbackDuration
        }
    val sliderPosition: StateFlow<Long?>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxSlider
        } else if (::playbackTransport.isInitialized) {
            playbackTransport.sliderPosition
        } else {
            _fallbackSlider
        }
    val showSleepTimer: StateFlow<Boolean> get() = if (::sleepTimerManager.isInitialized) sleepTimerManager.showSleepTimer else _fallbackShowSleep
    val visualizerData: StateFlow<FloatArray>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxVisualizer
        } else if (::visualizerDelegate.isInitialized) {
            visualizerDelegate.visualizerData
        } else {
            _fallbackVisualizer
        }
    val equalizerPresets: StateFlow<List<String>> get() = if (::equalizerController.isInitialized) equalizerController.equalizerPresets else _fallbackEqualizer

    // Additional queue flows as per spec
    val queueFlow: StateFlow<List<QueueEntry>>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxQueue
        } else if (::queueManager.isInitialized) {
            queueManager.queueFlow
        } else {
            _fallbackQueue
        }
    val currentQueueIndexFlow: StateFlow<Int>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxQueueIndex
        } else if (::queueManager.isInitialized) {
            queueManager.currentQueueIndexFlow
        } else {
            _fallbackQueueIndex
        }

    /** DEV-SPOOF: true while the music sandbox is driving this screen. */
    val isMusicSandboxActive: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var isConnecting = false
    private val pendingActions = mutableListOf<() -> Unit>()
    private val _isControllerReady = MutableStateFlow(false)
    // DEV-SPOOF: sandboxed consumers always see "ready" so no UI stalls on the binder.
    val isControllerReady: StateFlow<Boolean>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxControllerReady
        } else {
            _isControllerReady
        }
    private var lastErrorScanMs = 0L

    private fun hapticClick() { if (!_uiState.value.isKaraokeActive) vibrationManager.vibrateClick() }
    private fun hapticSuccess() { if (!_uiState.value.isKaraokeActive) vibrationManager.vibrateSuccess() }
    private fun hapticTick() { if (!_uiState.value.isKaraokeActive) vibrationManager.vibrateTick() }

    // ─────────────────────────────────────────────────────────────────────────
    // Player listener — delegates to controllers
    // ─────────────────────────────────────────────────────────────────────────

    private val playerListener = object : Player.Listener {

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying, playbackError = if (isPlaying) null else it.playbackError, playbackErrorCode = if (isPlaying) null else it.playbackErrorCode) }
            if (isPlaying) {
                playbackTransport.startProgressUpdate()
                startPlayerService()
                if (_uiState.value.showVisualizer) visualizerDelegate.startVisualizer()
                equalizerController.initEqualizer()
                hapticClick()
            } else {
                playbackTransport.stopProgressUpdate()
                if (!_uiState.value.playWhenReady) visualizerDelegate.stopVisualizer()
                hapticClick()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _uiState.update { it.copy(playWhenReady = playWhenReady) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _uiState.update { it.copy(isResolvingCatalog = false) }
            visualizerDelegate.clearVisualizerData()

            val uri = mediaItem?.mediaId ?: mediaItem?.requestMetadata?.mediaUri?.toString()
            val metadata = mediaItem?.mediaMetadata
            val sourceUrl = metadata?.extras?.getString("source_url")

            viewModelScope.launch {
                var track = repository.getTrackByUri(uri ?: "")

                if (track == null && sourceUrl != null) {
                    track = repository.getTrackBySourceUrl(sourceUrl)
                }

                if (track == null && mediaItem != null) {
                    val ephUri = uri ?: ""
                    val ephTitle = metadata?.title?.toString() ?: "External Audio"
                    val ephArtist = metadata?.artist?.toString() ?: "Unknown"
                    track = MusicTrack(
                        uri = ephUri,
                        title = ephTitle,
                        artist = ephArtist,
                        album = metadata?.albumTitle?.toString() ?: "Unknown",
                        duration = player.duration.coerceAtLeast(0L),
                        thumbnailUri = metadata?.artworkUri?.toString() ?: "",
                        sourceUrl = sourceUrl,
                        lastPlayed = System.currentTimeMillis(),
                        stableId = (sourceUrl ?: ephUri).hashCode().toString() + "_" + ephTitle.hashCode()
                    )
                    repository.insertTrack(track)
                } else if (track != null) {
                    val updated = track.copy(
                        lastPlayed = System.currentTimeMillis(),
                        duration = if (player.duration > 0 && track.duration <= 0)
                            player.duration else track.duration
                    )
                    repository.updateTrack(updated)
                    track = updated
                }

                val dur = player.duration.coerceAtLeast(0L)
                _uiState.update { it.copy(currentTrack = track, duration = dur) }
                playbackTransport.updateDuration(dur)

                if (track != null) repository.incrementPlayCount(track)
                queueManager.updateQueue()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _uiState.update { it.copy(isResolvingCatalog = false) }
                }

                Player.STATE_READY -> {
                    val dur = player.duration.coerceAtLeast(0L)
                    _uiState.update { it.copy(duration = dur, isResolvingCatalog = false, playbackError = null, playbackErrorCode = null) }
                    playbackTransport.updateDuration(dur)

                    val currentTrack = _uiState.value.currentTrack
                    if (currentTrack != null && dur > 0 && currentTrack.duration <= 0) {
                        val updated = currentTrack.copy(duration = dur)
                        viewModelScope.launch { repository.updateTrack(updated) }
                        _uiState.update { it.copy(currentTrack = updated) }
                    }

                    if (_uiState.value.showVisualizer && player.isPlaying) {
                        visualizerDelegate.startVisualizer()
                    }
                }

                Player.STATE_ENDED -> {
                    _uiState.update { it.copy(isResolvingCatalog = false, isPlaying = false) }
                }

                Player.STATE_IDLE -> {
                    _uiState.update { it.copy(isResolvingCatalog = false) }
                }
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _uiState.update { it.copy(repeatMode = repeatMode) }
            hapticClick()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _uiState.update { it.copy(isShuffleOn = shuffleModeEnabled) }
            hapticClick()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            super.onPlayerError(error)
            val errorName = error.errorCodeName
            Log.e("MusicPlayerViewModel", "Playback error: $errorName code=${error.errorCode}", error)
            // Service owns queue recovery (single skipper). The VM only reflects
            // state + triggers a debounced rescan for IO errors. Previously both
            // layers called seekToNext()+play() per error, skipping 2 tracks per
            // failure and walking the whole queue in ms when the cause was global
            // (permission revoked / re-index) — the "all songs blocked" look.
            _uiState.update { it.copy(isResolvingCatalog = false, isPlaying = false, isLoading = false, playbackError = errorName, playbackErrorCode = error.errorCode) }

            // User-first: never toast-loop or full-scan on every bad file.
            // Live-window/timeout is transient — just re-prepare.
            if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
                || error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_TIMEOUT
            ) {
                runCatching { player.prepare() }
                return
            }
            val isIoError = error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ||
                error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
            if (isIoError) {
                val now = System.currentTimeMillis()
                if (now - lastErrorScanMs > 5 * 60 * 1000L) {
                    lastErrorScanMs = now
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { repository.scanDeviceForMusic() }
                    }
                } else {
                    Log.w("MusicPlayerVM", "Skipping error-triggered rescan (debounced)")
                }
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            queueManager.updateQueue()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Data aggregation
    // ─────────────────────────────────────────────────────────────────────────

    private data class MusicData(
        val tracks: List<MusicTrack>,
        val playlists: List<Playlist>,
        val favorites: List<MusicTrack>,
        val recent: List<MusicTrack>,
        val most: List<MusicTrack>
    )

    init {
        // Initialize delegates first so init logic can use them
        queueManager = QueueManager(viewModelScope, _uiState, player, { controller }, vibrationManager)
        playbackTransport = PlaybackTransport(
            scope = viewModelScope,
            uiState = _uiState,
            player = player,
            controllerProvider = { controller },
            repository = repository,
            catalogRepository = catalogRepository,
            settingsRepository = settingsRepository,
            context = context,
            vibrationManager = vibrationManager,
            queueManager = queueManager,
            onStartService = { startPlayerService() }
        )
        equalizerController = EqualizerController(viewModelScope, _uiState, player, settingsRepository, vibrationManager)
        visualizerDelegate = VisualizerDelegate(viewModelScope, _uiState, visualizerManager, settingsRepository)
        playlistManager = PlaylistManager(viewModelScope, _uiState, repository, context, vibrationManager)
        sleepTimerManager = SleepTimerManager(viewModelScope, _uiState, player, { controller }, vibrationManager)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player.setAudioAttributes(audioAttributes, false)
        player.setHandleAudioBecomingNoisy(true)
        // P0-02 fix: listener added in connectToMediaController logic instead of here to prevent duplication
        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                if (_uiState.value.showVisualizer && player.isPlaying) {
                    visualizerDelegate.restartVisualizer()
                }
            }
        })

        // Initial listener on local player until controller connects
        player.addListener(playerListener)

        // DEV-SPOOF: with the music sandbox on, never bind a media session, never
        // wire the DB or MediaStore observer — the fake track stream runs instead.
        // Leaving the sandbox wires the real pipeline up (idempotent guard below).
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            sandboxSessionActive = true
            startMusicSandbox()
        } else {
            realMusicPipelineStarted = true
            connectToMediaController()
            observeSettings()
            observeLibrary()
            repository.startLiveObserver(viewModelScope)
            if (player.isPlaying) playbackTransport.startProgressUpdate()
        }
        viewModelScope.launch {
            gate.active(com.frerox.toolz.data.developer.DevToolId.MUSIC).collect { spoofed ->
                // Edge-triggered: unrelated gate emissions (other tools'
                // spooftoggles) must not restart the fixture session and
                // wipe queue edits, favourites, and position.
                if (spoofed && !sandboxSessionActive) {
                    sandboxSessionActive = true
                    startMusicSandbox()
                } else if (!spoofed && sandboxSessionActive) {
                    sandboxSessionActive = false
                    stopMusicSandbox()
                }
            }
        }
        viewModelScope.launch {
            // Live fixture params: editing track, album, duration, or lyrics
            // in the configurator updates the playing fixture in place
            // instead of waiting for a sandbox re-toggle.
            gate.params.collect { p ->
                if (sandboxSessionActive) applySandboxParams(p)
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Music sandbox (DEV-SPOOF) — RAM-only fake playback, no media session
    // ─────────────────────────────────────────────────────────────────────────

    private fun startMusicSandbox() {
        musicSandboxJob?.cancel()
        sandboxSleepRemainingMs = null
        val p = gate.params.value
        val tracks = com.frerox.toolz.data.developer.FakeMusicSandbox.library(p)
        val startPosition = (p.musicStartPositionSecs * 1000L).coerceIn(0L, tracks[0].duration - 1_000L)
        _uiState.update {
            it.copy(
                tracks = tracks,
                playlists = emptyList(),
                favoriteTracks = listOf(tracks[0], tracks[2]),
                recentlyPlayed = tracks.take(3),
                mostPlayed = listOf(tracks[2], tracks[1]),
                folders = mapOf("Fixture" to tracks),
                currentTrack = tracks[0],
                isPlaying = true,
                playWhenReady = true,
                duration = tracks[0].duration,
                playbackPosition = startPosition,
                isLoading = false,
                playbackError = null,
                playbackErrorCode = null,
                isResolvingCatalog = false,
                isKaraokeActive = false,
                performanceMode = it.performanceMode,
                hasKnownLibrary = tracks.isNotEmpty(),
            )
        }
        _sandboxDuration.value = tracks[0].duration
        _sandboxPosition.value = startPosition
        _sandboxQueue.value = tracks.map { QueueEntry("spoof-${it.uri}", it) }
        _sandboxQueueIndex.value = 0
        _sandboxControllerReady.value = true
        musicSandboxJob = viewModelScope.launch {
            while (true) {
                if (_uiState.value.isPlaying) {
                    val speed = _uiState.value.playbackSpeed.coerceIn(0.25f, 4f)
                    val advance = (250L * speed).toLong().coerceAtLeast(10L)
                    // Sandbox sleep timer: counts down with playback, then pauses.
                    val remaining = sandboxSleepRemainingMs
                    if (remaining != null) {
                        val nextRemaining = remaining - advance
                        if (nextRemaining <= 0L) {
                            sandboxSleepRemainingMs = null
                            _uiState.update {
                                it.copy(
                                    isPlaying = false,
                                    playWhenReady = false,
                                    sleepTimerMinutes = null,
                                    sleepTimerActive = false,
                                    sleepTimerRemaining = null,
                                )
                            }
                        } else {
                            sandboxSleepRemainingMs = nextRemaining
                            _uiState.update { it.copy(sleepTimerRemaining = nextRemaining) }
                        }
                    }
                    if (_uiState.value.isPlaying) {
                        val next = _sandboxPosition.value + advance
                        if (next >= _sandboxDuration.value) {
                            sandboxTrackEnded()
                        } else {
                            _sandboxPosition.value = next
                            _uiState.update { it.copy(playbackPosition = next) }
                        }
                    }
                    _sandboxVisualizer.value = com.frerox.toolz.data.developer.SpoofSim
                        .visualizerBins(SystemClock.elapsedRealtime(), 32)
                }
                delay(250)
            }
        }
        android.util.Log.w(
            "DevSpoof",
            "Music sandbox active — fake \"${tracks[0].title}\" playing, no scan, no media session",
        )
    }

    private fun stopMusicSandbox() {
        musicSandboxJob?.cancel()
        musicSandboxJob = null
        // Wire the real pipeline up the first time the sandbox turns off; it is
        // then left running — it self-updates and no fixtures fight it anymore.
        if (!realMusicPipelineStarted) {
            realMusicPipelineStarted = true
            connectToMediaController()
            observeSettings()
            observeLibrary()
            repository.startLiveObserver(viewModelScope)
        }
        android.util.Log.w("DevSpoof", "Music sandbox over — real player pipelines resumed")
    }

    /** DEV-SPOOF: jump the fake transport to a queue index. Play state is preserved. */
    private fun jumpSandboxToIndex(index: Int) {
        val queue = _sandboxQueue.value
        if (queue.isEmpty()) return
        val idx = index.mod(queue.size)
        val next = queue[idx].track
        _sandboxQueueIndex.value = idx
        _sandboxDuration.value = next.duration
        _sandboxPosition.value = 0L
        _uiState.update {
            it.copy(currentTrack = next, playbackPosition = 0L, duration = next.duration)
        }
    }

    private fun sandboxRandomIndex(): Int {
        val queue = _sandboxQueue.value
        if (queue.size <= 1) return 0
        var idx = kotlin.random.Random.nextInt(queue.size)
        while (idx == _sandboxQueueIndex.value) {
            idx = kotlin.random.Random.nextInt(queue.size)
        }
        return idx
    }

    /** DEV-SPOOF: natural track end — honours repeat and shuffle like ExoPlayer. */
    private fun sandboxTrackEnded() {
        val queue = _sandboxQueue.value
        val state = _uiState.value
        when {
            queue.isEmpty() -> _uiState.update { it.copy(isPlaying = false, playWhenReady = false) }
            state.repeatMode == Player.REPEAT_MODE_ONE -> {
                _sandboxPosition.value = 0L
                _uiState.update { it.copy(playbackPosition = 0L) }
            }
            state.isShuffleOn -> jumpSandboxToIndex(sandboxRandomIndex())
            _sandboxQueueIndex.value < queue.lastIndex -> jumpSandboxToIndex(_sandboxQueueIndex.value + 1)
            state.repeatMode == Player.REPEAT_MODE_ALL -> jumpSandboxToIndex(0)
            else -> {
                _sandboxPosition.value = _sandboxDuration.value
                _uiState.update {
                    it.copy(
                        isPlaying = false,
                        playWhenReady = false,
                        playbackPosition = _sandboxDuration.value,
                    )
                }
            }
        }
    }

    /** DEV-SPOOF: live configurator edits replace fixture track data in place. */
    private fun applySandboxParams(p: com.frerox.toolz.data.developer.SpoofParams) {
        val fresh = com.frerox.toolz.data.developer.FakeMusicSandbox.library(p)
        val byUri = fresh.associateBy { it.uri }
        fun remap(track: MusicTrack): MusicTrack =
            byUri[track.uri]?.copy(isFavorite = track.isFavorite) ?: track
        _uiState.update { st ->
            val newTracks = st.tracks.map { remap(it) }
            val newCurrent = st.currentTrack?.let { cur -> newTracks.firstOrNull { it.uri == cur.uri } ?: cur }
            st.copy(
                tracks = newTracks,
                currentTrack = newCurrent,
                favoriteTracks = st.favoriteTracks.map { remap(it) },
                recentlyPlayed = st.recentlyPlayed.map { remap(it) },
                mostPlayed = st.mostPlayed.map { remap(it) },
                folders = st.folders.mapValues { (_, list) -> list.map { remap(it) } },
                duration = newCurrent?.duration ?: st.duration,
            )
        }
        _sandboxQueue.update { queue -> queue.map { entry -> entry.copy(track = remap(entry.track)) } }
        val currentUri = _uiState.value.currentTrack?.uri
        byUri[currentUri]?.let { head ->
            _sandboxDuration.value = head.duration
            if (_sandboxPosition.value > head.duration) {
                _sandboxPosition.value = (head.duration - 1_000L).coerceAtLeast(0L)
                _uiState.update { it.copy(playbackPosition = _sandboxPosition.value) }
            }
        }
    }

    /** DEV-SPOOF: advance (or rewind) through the fake queue. Play state is preserved. */
    private fun advanceSandboxQueue(delta: Int) {
        jumpSandboxToIndex(_sandboxQueueIndex.value + delta)
    }

    private fun toggleSandboxPlayback() {
        val playing = _uiState.value.isPlaying
        _uiState.update { it.copy(isPlaying = !playing, playWhenReady = !playing) }
    }

    /** Whether music is currently indistinguishably sandboxed (used by command guards). */
    private val musicSandboxed: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)

    private companion object {
        /** Start each sandboxed session 12s into the track so progress isn't a hard zero. */
        const val SANDBOX_START_POSITION_MS = 12_000L

        /** DEV-SPOOF: threshold for restart-on-previous behaviour. */
        const val SMALL_PREVIOUS_SEEK_MS = 5_000L
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.musicLibraryHasTracks.collect { known ->
                if (known) _uiState.update { it.copy(hasKnownLibrary = true) }
            }
        }
        viewModelScope.launch {
            settingsRepository.showMusicVisualizer.collect { show ->
                _uiState.update { it.copy(showVisualizer = show) }
                if (show && _uiState.value.isPlaying) visualizerDelegate.startVisualizer() else if (!show) visualizerDelegate.stopVisualizer()
            }
        }
        viewModelScope.launch {
            settingsRepository.performanceMode.collect { perf ->
                _uiState.update { it.copy(performanceMode = perf) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicArtShape.collect { shape ->
                _uiState.update { it.copy(artShape = shape) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicRotationEnabled.collect { enabled ->
                _uiState.update { it.copy(rotationEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicPlaybackSpeed.collect { speed ->
                player.playbackParameters = PlaybackParameters(speed)
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicEqualizerPreset.collect { preset ->
                _uiState.update { it.copy(equalizerPreset = preset) }
                equalizerController.applyEqualizerPreset(preset)
            }
        }
        viewModelScope.launch {
            settingsRepository.musicCustomEqualizer.collect { data ->
                if (data.isNotBlank()) {
                    val gains = data.split(",").mapNotNull { it.toFloatOrNull() }
                    if (gains.size >= 5) {
                        _uiState.update { it.copy(customEqualizerGains = gains) }
                        if (_uiState.value.equalizerPreset == "Custom") equalizerController.applyCustomEqualizer(gains)
                    }
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicVisualizerSensitivity.collect { sens ->
                _uiState.update { it.copy(visualizerSensitivity = sens) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicVisualizerAutoSensitivity.collect { enabled ->
                visualizerManager.setAutoSensitivity(enabled)
                _uiState.update { it.copy(visualizerAutoSensitivity = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.catalogStreamQuality.collect { quality ->
                _uiState.update { it.copy(catalogStreamQuality = quality) }
            }
        }
        viewModelScope.launch {
            settingsRepository.hapticFeedback.collect { enabled ->
                _uiState.update { it.copy(hapticEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.hapticIntensity.collect { intensity ->
                _uiState.update { it.copy(hapticIntensity = intensity) }
            }
        }
        viewModelScope.launch {
            settingsRepository.karaokeEnabled.collect { enabled ->
                _uiState.update { it.copy(karaokeEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicPipEnabled.collect { enabled ->
                _uiState.update { it.copy(pipEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            offlineManager.offlineState.collect { state ->
                _uiState.update { it.copy(isOnline = state == OfflineState.ONLINE) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicDownloadedOnlyFilter.collect { enabled ->
                _uiState.update { it.copy(downloadedOnlyFilter = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicSortOrder.collect { stored ->
                SortOrder.entries.firstOrNull { it.name == stored }
                    ?.let { order -> _uiState.update { it.copy(sortOrder = order) } }
            }
        }
    }

    private fun observeLibrary() {
        viewModelScope.launch(Dispatchers.Default) {
            var persistedKnownLibrary = settingsRepository.musicLibraryHasTracks.first()
            val combinedFlow = combine(
                repository.allTracks,
                repository.allPlaylists,
                repository.favoriteTracks,
                repository.recentlyPlayed,
                repository.mostPlayed
            ) { tracks, playlists, favorites, recent, most ->
                MusicData(tracks, playlists, favorites, recent, most)
            }

            // Debounce before the heavy sort/group/folder work so a scan burst
            // (one DB emission per inserted track) coalesces into a single UI
            // recompute instead of N full re-sorts while the user is on screen.
            combinedFlow.debounce(250).combine(
                combine(
                    _uiState.map { it.sortOrder }.distinctUntilChanged(),
                    _uiState.map { it.isOnline }.distinctUntilChanged(),
                    _uiState.map { it.downloadedOnlyFilter }.distinctUntilChanged()
                ) { sort, online, downloadedOnly -> Triple(sort, online, downloadedOnly) }
            ) { data, (sortOrder, isOnline, downloadedOnly) ->

                val deduped = data.tracks
                    .groupBy { "${it.title}|${it.artist}" }
                    .map { (_, group) -> group.find { it.path != null } ?: group.first() }

                var visible = if (!isOnline) deduped.filter { it.path != null } else deduped
                if (downloadedOnly) visible = visible.filter { it.path != null || it.album == "Toolz Downloads" }

                // Keep each sort literal. A former presentation-oriented second
                // sort (artwork/artist availability) silently overrode the
                // user's chosen order, making "recent" and "artist" feel
                // unreliable in real libraries.
                val sorted = when (sortOrder) {
                    SortOrder.TITLE -> visible.sortedWith(
                        compareBy<MusicTrack> { it.title.lowercase(Locale.ROOT) }
                            .thenBy { it.artist.orEmpty().lowercase(Locale.ROOT) }
                    )
                    SortOrder.ARTIST -> visible.sortedWith(
                        compareBy<MusicTrack> { it.artist.orEmpty().lowercase(Locale.ROOT) }
                            .thenBy { it.title.lowercase(Locale.ROOT) }
                    )
                    SortOrder.ALBUM -> visible.sortedWith(
                        compareBy<MusicTrack> { it.album.orEmpty().lowercase(Locale.ROOT) }
                            .thenBy { it.title.lowercase(Locale.ROOT) }
                    )
                    SortOrder.RECENT -> visible.sortedWith(
                        compareByDescending<MusicTrack> { it.lastPlayed }
                            .thenByDescending { it.dateAdded }
                    )
                    SortOrder.DATE_ADDED -> visible.sortedWith(
                        compareByDescending<MusicTrack> { it.dateAdded }
                            .thenBy { it.title.lowercase(Locale.ROOT) }
                    )
                    SortOrder.MOST_PLAYED -> visible.sortedWith(
                        compareByDescending<MusicTrack> { it.playCount }
                            .thenByDescending { it.lastPlayed }
                    )
                    SortOrder.LISTENING_TIME -> visible.sortedWith(
                        compareByDescending<MusicTrack> { it.totalListenMs }
                            .thenByDescending { it.playCount }
                    )
                    SortOrder.LONGEST -> visible.sortedWith(
                        compareByDescending<MusicTrack> { it.duration }
                            .thenBy { it.title.lowercase(Locale.ROOT) }
                    )
                    SortOrder.SHORTEST -> visible.sortedWith(
                        compareBy<MusicTrack> { it.duration }
                            .thenBy { it.title.lowercase(Locale.ROOT) }
                    )
                }

                if (data.tracks.isNotEmpty() && !persistedKnownLibrary) {
                    persistedKnownLibrary = true
                    runCatching { settingsRepository.setMusicLibraryHasTracks(true) }
                }

                val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS
                )
                val toolzPath = File(downloadsDir, "Toolz").absolutePath
                val folders = sorted.groupBy { track ->
                    if (track.album == "Toolz Downloads" ||
                        (track.path != null && track.path.startsWith(toolzPath))
                    ) "Toolz Downloads"
                    else {
                        val p = track.path ?: track.uri.toUri().path ?: ""
                        if (p.contains("/")) p.substringBeforeLast("/").substringAfterLast("/").ifEmpty { "Internal Storage" }
                        else "Internal Storage"
                    }
                }

                withContext(Dispatchers.Main) {
                    _uiState.update { state ->
                        val currentMediaId = player.currentMediaItem?.mediaId
                        val newCurrentTrack = data.tracks.find { it.uri == currentMediaId || (it.sourceUrl != null && it.sourceUrl == currentMediaId) }
                            ?: state.currentTrack

                        state.copy(
                            tracks = sorted,
                            playlists = data.playlists.sortedByDescending { it.createdAt },
                            favoriteTracks = data.favorites,
                            recentlyPlayed = data.recent,
                            mostPlayed = data.most,
                            folders = folders,
                            currentTrack = newCurrentTrack,
                            isPlaying = player.isPlaying,
                            playWhenReady = player.playWhenReady,
                            isShuffleOn = player.shuffleModeEnabled,
                            repeatMode = player.repeatMode,
                            duration = player.duration.coerceAtLeast(0L),
                            hasKnownLibrary = state.hasKnownLibrary || data.tracks.isNotEmpty()
                        )
                    }
                    playbackTransport.updateDuration(player.duration.coerceAtLeast(0L))
                }
            }.collect()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // MediaController
    // ─────────────────────────────────────────────────────────────────────────

    private fun connectToMediaController() {
        if (isConnecting || controller != null) return
        isConnecting = true
        // The MediaSessionService must be warmed before the controller binds,
        // otherwise buildAsync can hang and every tap gets deferred forever
        // (the "see songs but nothing plays" bug). Foreground-capable start
        // works from background on O+; plain startService() throws there.
        startPlayerService()
        val token = SessionToken(context, ComponentName(context, MusicPlayerService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync()
        controllerFuture?.addListener({
            runCatching {
                isConnecting = false
                controller = controllerFuture?.get()
                _isControllerReady.value = controller != null
                
                // P0-02 fix: media controller acts as the single source of truth for UI events
                // to prevent double listener execution when controller is available.
                player.removeListener(playerListener)
                controller?.addListener(playerListener)

                val dur = controller?.duration?.coerceAtLeast(0L) ?: 0L
                val currentMediaItem = controller?.currentMediaItem
                val mediaId = currentMediaItem?.mediaId ?: currentMediaItem?.requestMetadata?.mediaUri?.toString()
                val metadata = currentMediaItem?.mediaMetadata
                val sourceUrl = metadata?.extras?.getString("source_url")

                _uiState.update {
                    it.copy(
                        isPlaying = controller?.isPlaying ?: false,
                        isShuffleOn = controller?.shuffleModeEnabled ?: false,
                        repeatMode = controller?.repeatMode ?: Player.REPEAT_MODE_OFF,
                        duration = dur
                    )
                }

                if (mediaId != null) {
                    viewModelScope.launch {
                        var track = repository.getTrackByUri(mediaId)
                        if (track == null && sourceUrl != null) {
                            track = repository.getTrackBySourceUrl(sourceUrl)
                        }

                        if (track == null && metadata != null) {
                            val cTitle = metadata.title?.toString() ?: "External Audio"
                            track = MusicTrack(
                                uri = mediaId,
                                title = cTitle,
                                artist = metadata.artist?.toString() ?: "Unknown",
                                album = metadata.albumTitle?.toString() ?: "Unknown",
                                duration = dur,
                                thumbnailUri = metadata.artworkUri?.toString() ?: "",
                                sourceUrl = sourceUrl,
                                lastPlayed = System.currentTimeMillis(),
                                stableId = (sourceUrl ?: mediaId).hashCode().toString() + "_" + cTitle.hashCode()
                            )
                        }

                        _uiState.update { it.copy(currentTrack = track) }
                    }
                }

                playbackTransport.updateDuration(dur)
                queueManager.updateQueue()
                val queued = synchronized(pendingActions) {
                    val copy = pendingActions.toList()
                    pendingActions.clear()
                    copy
                }
                queued.forEach { action -> runCatching { action() } }
            }.onFailure {
                isConnecting = false
                _isControllerReady.value = false
                Log.w("MusicPlayerVM", "MediaController connect failed, will retry on next tap", it)
            }
        }, MoreExecutors.directExecutor())
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Service
    // ─────────────────────────────────────────────────────────────────────────

    private var playerServiceStarted = false
    private fun startPlayerService() {
        if (playerServiceStarted) return
        try {
            val intent = Intent(context, MusicPlayerService::class.java)
            // Warm-up only: the ViewModel lives while the UI is foreground, so
            // plain startService() is allowed and avoids the FGS timeout ANR
            // ("did not then call startForeground") that a foreground start
            // with an empty/non-playing queue would trigger. Playback paths
            // promote via MediaController/Media3 when play() is actually called.
            context.startService(intent)
            playerServiceStarted = true
        } catch (e: Exception) {
            // Don't latch the flag: a background-start throw must be retryable
            // on the next tap, otherwise playback stays dead for the session.
            Log.w("MusicPlayerVM", "startPlayerService failed, will retry", e)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Facade delegations — Queue
    // ─────────────────────────────────────────────────────────────────────────

    @Deprecated("Queue warning toast removed; no-op.", ReplaceWith(""))
    fun consumeQueueWarning() { /* no-op: kept for binary compat */ }
    fun seekToQueueIndex(index: Int) = queueManager.seekToQueueIndex(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = queueManager.moveQueueItem(fromIndex, toIndex)
    fun removeQueueItem(index: Int) = queueManager.removeQueueItem(index)
    fun undoRemoveQueueItem() = queueManager.undoRemove()
    fun hasUndoQueue() = queueManager.hasUndo()
    fun shuffleRemaining() {
        if (musicSandboxed) {
            // Shuffle the not-yet-played tail of the fake queue in RAM.
            val queue = _sandboxQueue.value
            val from = _sandboxQueueIndex.value + 1
            if (from < queue.lastIndex) {
                val shuffled = queue.toMutableList()
                val tail = shuffled.subList(from, shuffled.size).shuffled(kotlin.random.Random(System.nanoTime()))
                for (i in tail.indices) shuffled[from + i] = tail[i]
                _sandboxQueue.value = shuffled
                _uiState.update { it.copy(queue = shuffled) }
            }
            return
        }
        queueManager.shuffleRemaining()
    }
    fun clearQueue() = queueManager.clearQueue()

    // ─────────────────────────────────────────────────────────────────────────
    // Facade delegations — Visualizer / Equalizer
    // ─────────────────────────────────────────────────────────────────────────

    fun setVisualizerSensitivity(sensitivity: Float) = visualizerDelegate.setVisualizerSensitivity(sensitivity)
    fun setVisualizerAutoSensitivity(enabled: Boolean) = visualizerDelegate.setVisualizerAutoSensitivity(enabled)

    fun setCustomEqualizerGain(band: Int, gain: Float) {
        if (musicSandboxed) {
            _uiState.update { st ->
                val gains = st.customEqualizerGains.toMutableList()
                if (band in gains.indices) gains[band] = gain
                st.copy(customEqualizerGains = gains, equalizerPreset = "Custom")
            }
            return
        }
        equalizerController.setCustomEqualizerGain(band, gain)
    }

    fun setEqualizerPreset(preset: String) {
        if (musicSandboxed) {
            _uiState.update { it.copy(equalizerPreset = preset) }
            return
        }
        equalizerController.setEqualizerPreset(preset)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Facade delegations — Playback Transport
    // ─────────────────────────────────────────────────────────────────────────

    fun onSliderChange(position: Long) {
        // DEV-SPOOF: sandboxed → scrub through the fake track directly.
        if (musicSandboxed) { seekTo(position); return }
        playbackTransport.onSliderChange(position)
    }
    fun onSliderChangeFinished() {
        // DEV-SPOOF: scrub commits already landed in seekTo; never seek the real player.
        if (musicSandboxed) return
        playbackTransport.onSliderChangeFinished()
    }

    // Throttled silent entry sync — the lag-free replacement for the old
    // "full scan + thumbnail pass on every open". Cached Room Flows render
    // instantly; this only tops up the delta in the background (no isLoading
    // spinner, no fixAllThumbnails pass, concurrency-guarded, max once/10min).
    // True live-refresh comes from startLiveObserver's MediaStore ContentObserver
    // (event-driven, 1200ms debounced), not from polling.
    private var lastAutoScanMs = 0L
    private var autoScanJob: Job? = null

    fun onScreenOpened() {
        // DEV-SPOOF: no MediaStore scan while sandboxed — the fake library is live.
        if (musicSandboxed) return
        if (!repository.hasAudioPermission()) return
        val now = System.currentTimeMillis()
        if (lastAutoScanMs != 0L && now - lastAutoScanMs < 10 * 60 * 1000L) return
        if (autoScanJob?.isActive == true) return
        lastAutoScanMs = now
        autoScanJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.scanDeviceForMusic() }
        }
    }

    @Deprecated("Use onScreenOpened() — throttled, no spinner.", ReplaceWith("onScreenOpened()"))
    fun refreshLibraryOnOpen() = onScreenOpened()

    fun refreshLibrarySilent() {
        if (musicSandboxed) return
        if (!repository.hasAudioPermission()) return
        if (autoScanJob?.isActive == true) return
        autoScanJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.scanDeviceForMusic() }
        }
    }

    // Manual pull-to-refresh keeps the full pass (scan + thumbnails + spinner).
    // Cancels any background delta scan first so the two never contend on IO/DB.
    fun scanMusic() {
        // DEV-SPOOF: sandboxed → never touch MediaStore/Room, fake library serves.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Music scan suppressed — sandbox active")
            return
        }
        autoScanJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            runCatching { repository.scanDeviceForMusic() }
            runCatching { repository.fixAllThumbnails() }
            lastAutoScanMs = System.currentTimeMillis()
            _uiState.update { it.copy(isLoading = false) }
            hapticSuccess()
            // A focus stall (permanent LOSS latched paused) survives rescans —
            // heal stale focus state too so refresh actually recovers playback.
            resetServiceAudioFocus()
        }
    }

    /** Explicit user recovery: steal audio focus back and resume playback. */
    fun forceResumeMusic() {
        // DEV-SPOOF: never poke the real playback service while sandboxed.
        if (musicSandboxed) return
        runCatching {
            val intent = Intent(context, MusicPlayerService::class.java).apply {
                action = MusicPlayerService.ACTION_FORCE_RESUME
            }
            context.startService(intent)
        }.onFailure {
            Log.w("MusicPlayerVM", "forceResumeMusic failed", it)
        }
        hapticSuccess()
    }

    private fun resetServiceAudioFocus() {
        if (musicSandboxed) return
        runCatching {
            val intent = Intent(context, MusicPlayerService::class.java).apply {
                action = MusicPlayerService.ACTION_RESET_AUDIO_FOCUS
            }
            context.startService(intent)
        }.onFailure {
            Log.w("MusicPlayerVM", "resetServiceAudioFocus failed", it)
        }
    }

    fun fixThumbnails() {
        if (musicSandboxed) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.fixAllThumbnails()
            _uiState.update { it.copy(isLoading = false) }
            hapticSuccess()
        }
    }

    fun addCustomFolder(uri: Uri) {
        if (musicSandboxed) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.scanCustomFolder(uri)
            _uiState.update { it.copy(isLoading = false) }
            hapticSuccess()
        }
    }

    fun toggleTrackSelection(uri: String) {
        _uiState.update { state ->
            val sel = if (state.selectedTracks.contains(uri)) state.selectedTracks - uri
            else state.selectedTracks + uri
            state.copy(selectedTracks = sel, isSelectionMode = sel.isNotEmpty())
        }
        hapticClick()
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedTracks = emptySet(), isSelectionMode = false) }
    }

    fun playTrack(track: MusicTrack, tracks: List<MusicTrack>? = null) {
        // DEV-SPOOF: sandboxed → adopt the tapped fake track into the fixture queue.
        if (musicSandboxed) {
            _uiState.update {
                it.copy(
                    currentTrack = track,
                    playbackPosition = 0L,
                    duration = track.duration,
                    isPlaying = true,
                    playWhenReady = true,
                )
            }
            _sandboxDuration.value = track.duration
            _sandboxPosition.value = 0L
            _sandboxQueue.value.indexOfFirst { it.track.uri == track.uri }
                .takeIf { it >= 0 }
                ?.let { _sandboxQueueIndex.value = it }
            return
        }
        val effectiveTracks = tracks ?: _uiState.value.tracks
        // Best for the user: never make a tap a no-op. The transport already
        // falls back to the local ExoPlayer when the controller isn't bound yet,
        // so play NOW and let the controller attach in the background for
        // headset/notification/queue sync. Only defer when there is literally
        // nothing to play.
        startPlayerService()
        if (controller == null && !isConnecting) connectToMediaController()
        if (effectiveTracks.isEmpty()) {
            // Library snapshot not loaded yet — still play the tapped song.
            playbackTransport.playTrack(track, listOf(track))
            return
        }
        playbackTransport.playTrack(track, effectiveTracks)
    }

    fun playUri(
        uri: Uri,
        title: String? = null,
        artist: String? = null,
        thumbUrl: String? = null,
        sourceUrl: String? = null
    ) {
        // DEV-SPOOF: a real URI must never reach the player while sandboxed.
        // Fixture URIs adopt the matching fake track instead.
        if (musicSandboxed) {
            _uiState.value.tracks.firstOrNull { it.uri == uri.toString() }
                ?.let { playTrack(it) }
            return
        }
        startPlayerService()
        if (controller == null && !isConnecting) connectToMediaController()
        playbackTransport.playUri(uri, title, artist, thumbUrl, sourceUrl)
    }

    fun addToQueue(track: MusicTrack) {
        // DEV-SPOOF: sandboxed → the fake queue grows in RAM, nothing persists.
        if (musicSandboxed) {
            _sandboxQueue.value = _sandboxQueue.value + QueueEntry("spoof-${track.uri}", track)
            return
        }
        playbackTransport.addToQueue(track)
    }

    fun playNext(track: MusicTrack) {
        // DEV-SPOOF: sandboxed → insert into the fake queue after the head.
        if (musicSandboxed) {
            val queue = _sandboxQueue.value.toMutableList()
            queue.add(_sandboxQueueIndex.value + 1, QueueEntry("spoof-${track.uri}", track))
            _sandboxQueue.value = queue
            return
        }
        playbackTransport.playNext(track)
    }

    fun playCatalogTracks(tracks: List<CatalogTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        // DEV-SPOOF: catalog streams are network-backed; the sandbox refuses them.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Catalog playback suppressed in music sandbox")
            return
        }
        startPlayerService()
        if (controller == null && !isConnecting) connectToMediaController()
        playbackTransport.playCatalogTracks(tracks, startIndex)
    }

    fun addToQueue(track: CatalogTrack) {
        if (!musicSandboxed) playbackTransport.addToQueue(track)
    }

    fun playNext(track: CatalogTrack) {
        if (!musicSandboxed) playbackTransport.playNext(track)
    }

    fun setResolvingCatalog(resolving: Boolean) = playbackTransport.setResolvingCatalog(resolving)

    fun enqueueCatalogTrack(track: CatalogTrack, playNext: Boolean) {
        if (!musicSandboxed) playbackTransport.enqueueCatalogTrack(track, playNext)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Playlist helpers — delegated to PlaylistManager
    // ─────────────────────────────────────────────────────────────────────────

    fun playPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        val tracks = playlist.trackUris.mapNotNull { uri -> _uiState.value.tracks.find { it.uri == uri } }
        if (tracks.isEmpty()) return
        // DEV-SPOOF: sandboxed → playlists resolve against the fake library only.
        if (musicSandboxed) { playTrack(tracks.first(), tracks); return }
        playbackTransport.playPlaylist(tracks, shuffle)
    }

    fun togglePlayPause() {
        // DEV-SPOOF: sandboxed → toggle the fake transport, no MediaController.
        if (musicSandboxed) { toggleSandboxPlayback(); return }
        playbackTransport.togglePlayPause()
    }

    fun play() {
        if (musicSandboxed) { _uiState.update { it.copy(isPlaying = true, playWhenReady = true) }; return }
        playbackTransport.play()
    }

    fun pause() {
        if (musicSandboxed) { _uiState.update { it.copy(isPlaying = false, playWhenReady = false) }; return }
        playbackTransport.pause()
    }

    fun stop() {
        if (musicSandboxed) {
            _uiState.update { it.copy(isPlaying = false, playWhenReady = false, playbackPosition = 0L) }
            _sandboxPosition.value = 0L
            return
        }
        playbackTransport.stop()
    }

    fun seekTo(position: Long) {
        if (musicSandboxed) {
            val clamped = position.coerceIn(0L, _sandboxDuration.value)
            _sandboxPosition.value = clamped
            _uiState.update { it.copy(playbackPosition = clamped) }
            return
        }
        playbackTransport.seekTo(position)
    }

    fun setVolume(volume: Float) {
        if (!musicSandboxed) playbackTransport.setVolume(volume)
    }

    fun setMutedByAi(muted: Boolean) {
        if (musicSandboxed) {
            _uiState.update { it.copy(isMutedByAi = muted) }
            return
        }
        playbackTransport.setMutedByAi(muted)
    }

    fun updateKaraokeStats(count: Int, avgScore: Int) {
        _uiState.update { it.copy(karaokeSessionsCount = count, karaokeAvgScore = avgScore) }
    }

    fun skipNext() {
        // DEV-SPOOF: sandboxed → walk the fake queue (random when shuffled).
        if (musicSandboxed) {
            if (_uiState.value.isShuffleOn) jumpSandboxToIndex(sandboxRandomIndex())
            else advanceSandboxQueue(1)
            return
        }
        playbackTransport.skipNext()
    }

    fun skipPrevious() {
        if (musicSandboxed) {
            // Same UX as a real player: a few seconds in restarts the track,
            // further in jumps to the previous item.
            if (_sandboxPosition.value > SMALL_PREVIOUS_SEEK_MS) {
                _sandboxPosition.value = 0L
                _uiState.update { it.copy(playbackPosition = 0L) }
            } else {
                advanceSandboxQueue(-1)
            }
            return
        }
        playbackTransport.skipPrevious()
    }

    fun toggleShuffle() {
        if (musicSandboxed) { _uiState.update { it.copy(isShuffleOn = !it.isShuffleOn) }; return }
        playbackTransport.toggleShuffle()
    }

    fun toggleRepeat() {
        if (musicSandboxed) {
            _uiState.update {
                val next = when (it.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                it.copy(repeatMode = next)
            }
            return
        }
        playbackTransport.toggleRepeat()
    }

    /** Loop the current item (used by note attachments so one song repeats). */
    fun setRepeatMode(mode: Int) {
        if (musicSandboxed) {
            _uiState.update { it.copy(repeatMode = mode) }
            return
        }
        playbackTransport.setRepeatMode(mode)
    }

    fun setSortOrder(order: SortOrder) {
        playbackTransport.setSortOrder(order)
        viewModelScope.launch { settingsRepository.setMusicSortOrder(order.name) }
    }
    fun toggleDownloadedOnlyFilter() {
        viewModelScope.launch { settingsRepository.setMusicDownloadedOnlyFilter(!_uiState.value.downloadedOnlyFilter); hapticClick() }
    }
    fun setLrcOffset(track: MusicTrack, offsetMs: Long) {
        // DEV-SPOOF: offset applies to the RAM fixture copy only.
        if (musicSandboxed) {
            val clamped = offsetMs.coerceIn(-2000L, 2000L)
            _uiState.update { s ->
                s.copy(
                    tracks = s.tracks.map { if (it.uri == track.uri) it.copy(lrcOffsetMs = clamped) else it },
                    currentTrack = if (s.currentTrack?.uri == track.uri) {
                        s.currentTrack?.copy(lrcOffsetMs = clamped)
                    } else {
                        s.currentTrack
                    },
                )
            }
            hapticTick()
            return
        }
        viewModelScope.launch {
            val clamped = offsetMs.coerceIn(-2000L, 2000L)
            repository.updateTrack(track.copy(lrcOffsetMs = clamped))
            // also update uiState currentTrack if same
            _uiState.update { s -> if (s.currentTrack?.uri == track.uri) s.copy(currentTrack = s.currentTrack?.copy(lrcOffsetMs = clamped)) else s }
            hapticTick()
        }
    }

    fun setSleepTimer(minutes: Int?) {
        // DEV-SPOOF: the fake ticker owns the countdown while sandboxed.
        if (musicSandboxed) {
            sandboxSleepRemainingMs = minutes?.toLong()?.times(60_000L)
            _uiState.update {
                it.copy(
                    sleepTimerMinutes = minutes,
                    sleepTimerActive = minutes != null,
                    sleepTimerRemaining = sandboxSleepRemainingMs,
                )
            }
            return
        }
        sleepTimerManager.setSleepTimer(minutes)
    }

    fun toggleSleepTimerDialog() = sleepTimerManager.toggleSleepTimerDialog()

    fun toggleShowVisualizer() {
        viewModelScope.launch {
            settingsRepository.setShowMusicVisualizer(!_uiState.value.showVisualizer)
            hapticClick()
        }
    }

    fun toggleKaraokeMode() {
        // DEV-SPOOF: karaoke pauses the fake transport only; the real
        // player must never be paused by a fixture screen.
        if (musicSandboxed) {
            _uiState.update { st ->
                val newActive = !st.isKaraokeActive
                st.copy(
                    isKaraokeActive = newActive,
                    isPlaying = if (newActive) false else st.isPlaying,
                    playWhenReady = if (newActive) false else st.playWhenReady,
                )
            }
            hapticClick()
            return
        }
        _uiState.update {
            val newActive = !it.isKaraokeActive
            if (newActive) {
                val p: Player = controller ?: player
                if (p.isPlaying) p.pause()
                visualizerDelegate.stopVisualizer()
            }
            it.copy(isKaraokeActive = newActive)
        }
        hapticClick()
    }

    fun setKaraokeMode(enabled: Boolean) {
        if (musicSandboxed) {
            _uiState.update { st ->
                st.copy(
                    isKaraokeActive = enabled,
                    isPlaying = if (enabled) false else st.isPlaying,
                    playWhenReady = if (enabled) false else st.playWhenReady,
                )
            }
            hapticClick()
            return
        }
        _uiState.update {
            if (enabled && !it.isKaraokeActive) {
                val p: Player = controller ?: player
                if (p.isPlaying) p.pause()
            }
            it.copy(isKaraokeActive = enabled)
        }
        hapticClick()
    }

    fun incrementKaraokeSingCount(track: MusicTrack) {
        if (musicSandboxed) {
            _uiState.update { it.copy(karaokeSessionsCount = it.karaokeSessionsCount + 1) }
            return
        }
        viewModelScope.launch { repository.incrementKaraokeSingCount(track.uri) }
    }

    fun setArtShape(shape: String) {
        viewModelScope.launch { settingsRepository.setMusicArtShape(shape); hapticClick() }
    }

    fun toggleRotation() {
        viewModelScope.launch { settingsRepository.setMusicRotationEnabled(!_uiState.value.rotationEnabled); hapticClick() }
    }

    fun togglePipEnabled() {
        viewModelScope.launch { settingsRepository.setMusicPipEnabled(!_uiState.value.pipEnabled); hapticClick() }
    }

    // DEV-SPOOF: playlist and track mutations while sandboxed apply to the
    // RAM uiState only. Room playlists, files, and metadata stay untouched,
    // and sandbox-off restores the real lists from their flows.
    fun createPlaylist(name: String, thumbnailUri: String? = null) {
        if (musicSandboxed) {
            _uiState.update { st ->
                val id = (st.playlists.maxOfOrNull { it.id } ?: 0) + 1
                st.copy(playlists = st.playlists + Playlist(id = id, name = name, thumbnailUri = thumbnailUri))
            }
            return
        }
        playlistManager.createPlaylist(name, thumbnailUri)
    }

    fun addTrackToPlaylist(playlist: Playlist, track: MusicTrack) {
        if (musicSandboxed) {
            _uiState.update { st ->
                st.copy(playlists = st.playlists.map { pl ->
                    if (pl.id == playlist.id && track.uri !in pl.trackUris) {
                        pl.copy(trackUris = pl.trackUris + track.uri)
                    } else pl
                })
            }
            return
        }
        playlistManager.addTrackToPlaylist(playlist, track)
    }

    fun addSelectedTracksToPlaylist(playlist: Playlist) {
        if (musicSandboxed) {
            _uiState.update { st ->
                val additions = st.selectedTracks.filter { uri -> st.tracks.any { it.uri == uri } }
                st.copy(playlists = st.playlists.map { pl ->
                    if (pl.id == playlist.id) pl.copy(trackUris = (pl.trackUris + additions).distinct())
                    else pl
                })
            }
            return
        }
        playlistManager.addSelectedTracksToPlaylist(playlist)
    }

    fun removeTrackFromPlaylist(playlist: Playlist, trackUri: String) {
        if (musicSandboxed) {
            _uiState.update { st ->
                st.copy(playlists = st.playlists.map { pl ->
                    if (pl.id == playlist.id) pl.copy(trackUris = pl.trackUris - trackUri) else pl
                })
            }
            return
        }
        playlistManager.removeTrackFromPlaylist(playlist, trackUri)
    }

    fun updatePlaylistThumbnail(playlist: Playlist, uri: Uri) {
        if (musicSandboxed) {
            _uiState.update { st ->
                st.copy(playlists = st.playlists.map { pl ->
                    if (pl.id == playlist.id) pl.copy(thumbnailUri = uri.toString()) else pl
                })
            }
            return
        }
        playlistManager.updatePlaylistThumbnail(playlist, uri)
    }

    fun createPlaylistWithTracks(name: String, trackUris: List<String>) {
        if (musicSandboxed) {
            _uiState.update { st ->
                val id = (st.playlists.maxOfOrNull { it.id } ?: 0) + 1
                val valid = trackUris.filter { uri -> st.tracks.any { it.uri == uri } }
                st.copy(playlists = st.playlists + Playlist(id = id, name = name, trackUris = valid))
            }
            return
        }
        playlistManager.createPlaylistWithTracks(name, trackUris)
    }

    fun deletePlaylist(playlist: Playlist) {
        if (musicSandboxed) {
            _uiState.update { st -> st.copy(playlists = st.playlists.filterNot { it.id == playlist.id }) }
            return
        }
        playlistManager.deletePlaylist(playlist)
    }

    fun deleteTrack(track: MusicTrack) {
        if (musicSandboxed) {
            _sandboxQueue.update { queue -> queue.filterNot { it.track.uri == track.uri } }
            _uiState.update { st ->
                val wasCurrent = st.currentTrack?.uri == track.uri
                st.copy(
                    tracks = st.tracks.filterNot { it.uri == track.uri },
                    favoriteTracks = st.favoriteTracks.filterNot { it.uri == track.uri },
                    recentlyPlayed = st.recentlyPlayed.filterNot { it.uri == track.uri },
                    mostPlayed = st.mostPlayed.filterNot { it.uri == track.uri },
                    folders = st.folders.mapValues { (_, list) -> list.filterNot { it.uri == track.uri } },
                    playlists = st.playlists.map { pl -> pl.copy(trackUris = pl.trackUris - track.uri) },
                    currentTrack = if (wasCurrent) null else st.currentTrack,
                    isPlaying = if (wasCurrent) false else st.isPlaying,
                    playWhenReady = if (wasCurrent) false else st.playWhenReady,
                )
            }
            return
        }
        playlistManager.deleteTrack(track)
    }

    fun setPlaybackSpeed(speed: Float) {
        // DEV-SPOOF: speed scales the fake ticker; the preference persists
        // like any user setting, the real player stays untouched.
        if (musicSandboxed) {
            _uiState.update { it.copy(playbackSpeed = speed) }
            viewModelScope.launch { settingsRepository.setMusicPlaybackSpeed(speed) }
            hapticClick()
            return
        }
        playbackTransport.setPlaybackSpeed(speed)
    }

    fun setCatalogStreamQuality(quality: String) {
        if (musicSandboxed) {
            _uiState.update { it.copy(catalogStreamQuality = quality) }
            return
        }
        playbackTransport.setCatalogStreamQuality(quality) { q ->
            _uiState.value.currentTrack?.let { track ->
                playbackTransport.refreshCurrentCatalogStream(track, q) { (controller ?: player).currentMediaItem }
            }
        }
    }

    fun toggleMusicSettings() { _uiState.update { it.copy(showMusicSettings = !it.showMusicSettings) }; hapticClick() }
    fun setCacheSize(mb: Int) { viewModelScope.launch { settingsRepository.setMusicCacheSizeMb(mb); hapticClick() } }

    fun toggleFavorite(track: MusicTrack) {
        // DEV-SPOOF: sandboxed → flip the favorite on the RAM fixture; Room untouched.
        if (musicSandboxed) {
            val flipped = track.copy(isFavorite = !track.isFavorite)
            _uiState.update { st ->
                st.copy(
                    tracks = st.tracks.map { if (it.uri == track.uri) flipped else it },
                    favoriteTracks = if (flipped.isFavorite) {
                        st.favoriteTracks + flipped
                    } else {
                        st.favoriteTracks.filterNot { it.uri == track.uri }
                    },
                    currentTrack = if (st.currentTrack?.uri == track.uri) flipped else st.currentTrack,
                )
            }
            return
        }
        playlistManager.toggleFavorite(track)
    }

    fun editTrackTags(
        track: MusicTrack,
        newTitle: String?,
        newArtist: String?,
        newAlbum: String?,
        newThumbnailUri: String?,
        newLyrics: String?,
        onDone: (Boolean) -> Unit = {}
    ) {
        // DEV-SPOOF: tag edits land on the RAM fixture copy only.
        if (musicSandboxed) {
            val edited = track.copy(
                title = newTitle ?: track.title,
                artist = newArtist ?: track.artist,
                album = newAlbum ?: track.album,
                thumbnailUri = newThumbnailUri ?: track.thumbnailUri,
                aiLyrics = newLyrics ?: track.aiLyrics,
            )
            _sandboxQueue.update { queue ->
                queue.map { entry -> if (entry.track.uri == track.uri) entry.copy(track = edited) else entry }
            }
            _uiState.update { st ->
                fun swap(t: MusicTrack) = if (t.uri == track.uri) edited else t
                st.copy(
                    tracks = st.tracks.map { swap(it) },
                    favoriteTracks = st.favoriteTracks.map { swap(it) },
                    recentlyPlayed = st.recentlyPlayed.map { swap(it) },
                    mostPlayed = st.mostPlayed.map { swap(it) },
                    folders = st.folders.mapValues { (_, list) -> list.map { swap(it) } },
                    currentTrack = st.currentTrack?.let { swap(it) },
                )
            }
            hapticSuccess()
            onDone(true)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = repository.updateTrackTags(track.uri, newTitle, newArtist, newAlbum, newThumbnailUri, newLyrics)
                withContext(Dispatchers.Main) {
                    if (res != null) {
                        // Optimistic currentTrack refresh for immediate UI feedback
                        _uiState.update { s -> if (s.currentTrack?.uri == track.uri) s.copy(currentTrack = res) else s }
                        // If this track is currently playing, update its MediaItem metadata live
                        try {
                            val p: Player = controller ?: player
                            val idx = p.currentMediaItemIndex
                            if (idx != -1 && p.getMediaItemAt(idx).mediaId == track.uri) {
                                val pos = p.currentPosition
                                val wasPlaying = p.isPlaying
                                p.replaceMediaItem(idx, res.toMediaItem())
                                p.prepare()
                                p.seekTo(idx, pos)
                                if (wasPlaying) p.play()
                            }
                        } catch (_: Exception) {}
                        hapticSuccess()
                        onDone(true)
                    } else {
                        onDone(false)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("MusicPlayerVM", "editTrackTags failed", e)
                withContext(Dispatchers.Main) { onDone(false) }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Cleanup
    // ─────────────────────────────────────────────────────────────────────────

    override fun onCleared() {
        super.onCleared()
        playbackTransport.onCleared()
        visualizerDelegate.onCleared()
        equalizerController.onCleared()
        sleepTimerManager.onCleared()
        playbackTransport.stopProgressUpdate()
        // visualizer already cleared via delegate
        runCatching { repository.stopLiveObserver() }
        player.removeListener(playerListener)
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        _isControllerReady.value = false
        synchronized(pendingActions) { pendingActions.clear() }
    }
}

/**
 * True when [current] is the player-side incarnation of the attachment [uri].
 *
 * Streaming/catalog songs are re-emitted with a resolved direct-stream URL
 * ([MusicTrack.uri]) while [MusicTrack.sourceUrl] keeps the original that
 * notes store in `attachedAudioUri` — plain `uri ==` comparison therefore
 * never matches for attached songs, killing their slider, progress and
 * play/pause toggle. Match either side.
 */
fun isCurrentNoteTrack(current: MusicTrack?, uri: String): Boolean {
    if (current == null) return false
    return current.uri == uri || current.sourceUrl == uri
}
