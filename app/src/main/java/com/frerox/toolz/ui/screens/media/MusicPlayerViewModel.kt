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
import com.frerox.toolz.data.music.AutomaticTrackSorter
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.MusicTrackClassifier
import com.frerox.toolz.data.music.PlaybackConstants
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
    // Frozen session order for SortOrder.AUTOMATIC so play counts / cooldown changes
    // never jump the visible list underneath the user until refresh or new session.
    private var frozenAutoOrderUris: List<String> = emptyList()
    private var frozenAutoSessionSeed: Long = System.currentTimeMillis() / (3L * 3_600_000L)
    private var frozenAutoTrackCount: Int = -1
    private val _automaticSeedFlow = MutableStateFlow(frozenAutoSessionSeed)

    // DEV-SPOOF streams: the fake library/queue fed while the music sandbox is on.
    private val _sandboxPosition = MutableStateFlow(0L)
    private val _sandboxDuration = MutableStateFlow(0L)
    private val _sandboxSlider = MutableStateFlow<Long?>(null)
    private val _sandboxVisualizer = MutableStateFlow(FloatArray(0))
    private val _sandboxQueue = MutableStateFlow<List<QueueEntry>>(emptyList())
    private val _sandboxQueueIndex = MutableStateFlow(0)
    private val _sandboxControllerReady = MutableStateFlow(true)
    private val _sandboxEqualizerPresets = MutableStateFlow(MusicUiState().equalizerPresets)
    private var musicSandboxJob: Job? = null
    private var sandboxSpeedJob: Job? = null
    private var realMusicPipelineStarted = false
    private var sandboxSessionActive = false
    private var sandboxSleepRemainingMs: Long? = null
    private var sandboxLastRemoved: Pair<Int, QueueEntry>? = null
    private var lastSandboxStartPositionSecs: Int? = null
    private var lastAppliedSandboxParamsKey: List<Any?>? = null
    private var sandboxVolume = 1f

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
    val visualizerFrameVersion: StateFlow<Int>
        get() = if (::visualizerDelegate.isInitialized) visualizerDelegate.frameVersion else _fallbackQueueIndex
    fun getVisualizerBandsBuffer(): FloatArray =
        if (::visualizerDelegate.isInitialized) visualizerDelegate.bandsBuffer else FloatArray(0)
    fun getVisualizerBassEnergy(): Float =
        if (::visualizerDelegate.isInitialized) visualizerDelegate.bassEnergy else 0f
    fun acquireVisualizer() {
        if (!musicSandboxed && ::visualizerDelegate.isInitialized) visualizerDelegate.acquire()
    }
    fun releaseVisualizer() {
        if (::visualizerDelegate.isInitialized) visualizerDelegate.release()
    }
    val equalizerPresets: StateFlow<List<String>>
        get() = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
            _sandboxEqualizerPresets
        } else if (::equalizerController.isInitialized) {
            equalizerController.equalizerPresets
        } else {
            _fallbackEqualizer
        }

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
            // DEV-SPOOF: real-player events must never overwrite the fixture transport.
            if (sandboxSessionActive) return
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
            if (sandboxSessionActive) return
            _uiState.update { it.copy(playWhenReady = playWhenReady) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // DEV-SPOOF: a real transition would Room-write (insert/update/play-count).
            if (sandboxSessionActive) return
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
                        stableId = (sourceUrl ?: ephUri).hashCode().toString() + "_" + ephTitle.hashCode(),
                        lastSeenMs = System.currentTimeMillis()
                    )
                    repository.insertTrack(track)
                } else if (track != null) {
                    // E2: no whole-row snapshot write and no play counting here —
                    // the service counts plays by heard-time on transition and
                    // its atomic increment sets lastPlayed. Only backfill a
                    // still-unknown duration (in-memory copy for the UI state).
                    if (player.duration > 0 && track.duration <= 0) {
                        repository.backfillTrackDuration(track.uri, player.duration)
                        track = track.copy(duration = player.duration)
                    }
                }

                val dur = player.duration.coerceAtLeast(0L)
                _uiState.update { it.copy(currentTrack = track, duration = dur) }
                playbackTransport.updateDuration(dur)

                queueManager.updateQueue()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (sandboxSessionActive) return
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
                        viewModelScope.launch { repository.backfillTrackDuration(currentTrack.uri, dur) }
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
            if (sandboxSessionActive) return
            _uiState.update { it.copy(repeatMode = repeatMode) }
            hapticClick()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (sandboxSessionActive) return
            _uiState.update { it.copy(isShuffleOn = shuffleModeEnabled) }
            hapticClick()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            // DEV-SPOOF: also suppresses the debounced MediaStore rescan below.
            if (sandboxSessionActive) return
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
            if (sandboxSessionActive) return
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
                if (sandboxSessionActive) return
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
        if (gate.ready.value) {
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
        } else {
            // Cold start: the hot gate flows still hold placeholder defaults
            // until the first DataStore snapshot lands (SpoofGate.ready), so a
            // synchronous read can pick the wrong branch and thrash (real
            // pipeline up, then torn down when the snapshot flips it). Wait
            // for the snapshot — awaitSandboxed also ensures params are the
            // real fixture values — then take the same branch. The
            // gate.active collector below is edge-guarded on
            // sandboxSessionActive/realMusicPipelineStarted, so whichever
            // runs first wins and the other becomes a no-op.
            viewModelScope.launch {
                if (gate.awaitSandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)) {
                    if (!sandboxSessionActive) {
                        sandboxSessionActive = true
                        startMusicSandbox()
                    }
                } else if (!sandboxSessionActive && !realMusicPipelineStarted) {
                    realMusicPipelineStarted = true
                    connectToMediaController()
                    observeSettings()
                    observeLibrary()
                    repository.startLiveObserver(viewModelScope)
                    if (player.isPlaying) playbackTransport.startProgressUpdate()
                }
            }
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

    /** DEV-SPOOF: mirror the sandbox queue flows into uiState.queue/index. */
    private fun syncSandboxQueueToUiState() {
        val queue = _sandboxQueue.value
        val index = _sandboxQueueIndex.value
        _uiState.update { it.copy(queue = queue, currentQueueIndex = index) }
    }

    private fun startMusicSandbox() {
        // DEV-SPOOF: silence every real pipeline first. sandboxSessionActive is
        // already true (set by init/the gate collector), so the pause events
        // below are dropped by the guarded player listener instead of
        // overwriting fixture state.
        runCatching { controller?.pause() }
        runCatching { if (player.isPlaying || player.playWhenReady) player.pause() }
        if (::playbackTransport.isInitialized) playbackTransport.stopProgressUpdate()
        if (::sleepTimerManager.isInitialized) sleepTimerManager.onCleared()
        if (::visualizerDelegate.isInitialized) visualizerDelegate.detachVisualizer()
        runCatching { repository.stopLiveObserver() }
        musicSandboxJob?.cancel()
        sandboxSpeedJob?.cancel()
        sandboxSleepRemainingMs = null
        sandboxLastRemoved = null
        val p = gate.params.value
        lastSandboxStartPositionSecs = p.musicStartPositionSecs
        lastAppliedSandboxParamsKey = sandboxMusicKey(p)
        val tracks = com.frerox.toolz.data.developer.FakeMusicSandbox.library(p)
        val startPosition = (p.musicStartPositionSecs * 1000L).coerceIn(0L, tracks[0].duration - 1_000L)
        val fixtureQueue = tracks.map { QueueEntry("spoof-${it.uri}", it) }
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
                queue = fixtureQueue,
                currentQueueIndex = 0,
                sleepTimerMinutes = null,
                sleepTimerActive = false,
                sleepTimerRemaining = null,
                isMutedByAi = false,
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
        _sandboxQueue.value = fixtureQueue
        _sandboxQueueIndex.value = 0
        _sandboxControllerReady.value = true
        // Settings-screen speed edits have no observeSettings collector while
        // cold-started sandboxed; mirror the pref into the ticker state.
        sandboxSpeedJob = viewModelScope.launch {
            settingsRepository.musicPlaybackSpeed.collect { speed ->
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        musicSandboxJob = viewModelScope.launch {
            while (true) {
                // Sandbox sleep timer: wall-clock like SleepTimerManager —
                // counts down even while paused, unaffected by speed.
                val remaining = sandboxSleepRemainingMs
                if (remaining != null) {
                    val nextRemaining = remaining - 250L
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
                    val speed = _uiState.value.playbackSpeed.coerceIn(0.25f, 4f)
                    val advance = (250L * speed).toLong().coerceAtLeast(10L)
                    val next = _sandboxPosition.value + advance
                    if (next >= _sandboxDuration.value) {
                        sandboxTrackEnded()
                    } else {
                        _sandboxPosition.value = next
                        // No _uiState mirror: nothing reads
                        // MusicUiState.playbackPosition (the real transport's
                        // progress loop only writes its own flow), and copying
                        // the whole state every 250ms recomposes the screen.
                    }
                    _sandboxVisualizer.value = com.frerox.toolz.data.developer.SpoofSim
                        .visualizerBins(SystemClock.elapsedRealtime(), 32)
                } else {
                    _sandboxVisualizer.value = FloatArray(32)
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
        sandboxSpeedJob?.cancel()
        sandboxSpeedJob = null
        sandboxSleepRemainingMs = null
        sandboxLastRemoved = null
        // Wire the real pipeline up the first time the sandbox turns off; it is
        // then left running — it self-updates and no fixtures fight it anymore.
        // The MediaStore observer was stopped on sandbox entry, so restart it
        // on every exit.
        if (!realMusicPipelineStarted) {
            realMusicPipelineStarted = true
            connectToMediaController()
            observeSettings()
            observeLibrary()
        }
        repository.startLiveObserver(viewModelScope)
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
            it.copy(
                currentTrack = next,
                playbackPosition = 0L,
                duration = next.duration,
                queue = queue,
                currentQueueIndex = idx,
            )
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

    /** The only SpoofParams fields the fake music library reads. */
    private fun sandboxMusicKey(p: com.frerox.toolz.data.developer.SpoofParams): List<Any?> =
        listOf(p.musicTrack, p.musicArtist, p.musicAlbum, p.musicDurationSecs, p.musicStartPositionSecs, p.musicLyrics)

    /** DEV-SPOOF: live configurator edits replace fixture track data in place. */
    private fun applySandboxParams(p: com.frerox.toolz.data.developer.SpoofParams) {
        // Params edits for other tools (and the collector's immediate first
        // emission) must not rebuild the fixture library: FakeMusicSandbox
        // only reads the music fields, and rebuilding swaps every track
        // instance (fresh lastPlayed), refiring currentTrack effects.
        val key = sandboxMusicKey(p)
        if (key == lastAppliedSandboxParamsKey) return
        lastAppliedSandboxParamsKey = key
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
        syncSandboxQueueToUiState()
        val currentUri = _uiState.value.currentTrack?.uri
        byUri[currentUri]?.let { head ->
            _sandboxDuration.value = head.duration
            if (_sandboxPosition.value > head.duration) {
                _sandboxPosition.value = (head.duration - 1_000L).coerceAtLeast(0L)
                _uiState.update { it.copy(playbackPosition = _sandboxPosition.value) }
            }
        }
        // Start-position slider is live too — but only seek when that field
        // itself changed, not on every unrelated params edit.
        if (p.musicStartPositionSecs != lastSandboxStartPositionSecs) {
            lastSandboxStartPositionSecs = p.musicStartPositionSecs
            val pos = (p.musicStartPositionSecs * 1000L)
                .coerceIn(0L, (_sandboxDuration.value - 1_000L).coerceAtLeast(0L))
            _sandboxPosition.value = pos
            _uiState.update { it.copy(playbackPosition = pos) }
        }
    }

    /** DEV-SPOOF: advance (or rewind) through the fake queue. Play state is preserved. */
    private fun advanceSandboxQueue(delta: Int) {
        jumpSandboxToIndex(_sandboxQueueIndex.value + delta)
    }

    private fun toggleSandboxPlayback() {
        if (_sandboxQueue.value.isEmpty()) {
            android.util.Log.w("DevSpoof", "Music toggle ignored — sandbox queue empty")
            return
        }
        val playing = _uiState.value.isPlaying
        _uiState.update { it.copy(isPlaying = !playing, playWhenReady = !playing) }
    }

    /** DEV-SPOOF: same comparators as observeLibrary, applied to RAM fixtures. */
    private fun sortSandboxTracks(tracks: List<MusicTrack>, order: SortOrder): List<MusicTrack> =
        when (order) {
            SortOrder.AUTOMATIC -> AutomaticTrackSorter.sort(
                tracks = tracks,
                sessionSeed = frozenAutoSessionSeed
            )
            SortOrder.TITLE -> tracks.sortedWith(
                compareBy<MusicTrack> { it.title.lowercase(Locale.ROOT) }
                    .thenBy { it.artist.orEmpty().lowercase(Locale.ROOT) }
            )
            SortOrder.ARTIST -> tracks.sortedWith(
                compareBy<MusicTrack> { it.artist.orEmpty().lowercase(Locale.ROOT) }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortOrder.ALBUM -> tracks.sortedWith(
                compareBy<MusicTrack> { it.album.orEmpty().lowercase(Locale.ROOT) }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortOrder.RECENT -> tracks.sortedWith(
                compareByDescending<MusicTrack> { it.lastPlayed }
                    .thenByDescending { it.dateAdded }
            )
            SortOrder.DATE_ADDED -> tracks.sortedWith(
                compareByDescending<MusicTrack> { it.dateAdded }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortOrder.MOST_PLAYED -> tracks.sortedWith(
                compareByDescending<MusicTrack> { it.playCount }
                    .thenByDescending { it.lastPlayed }
            )
            SortOrder.LISTENING_TIME -> tracks.sortedWith(
                compareByDescending<MusicTrack> { it.totalListenMs }
                    .thenByDescending { it.playCount }
            )
            SortOrder.LONGEST -> tracks.sortedWith(
                compareByDescending<MusicTrack> { it.duration }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortOrder.SHORTEST -> tracks.sortedWith(
                compareBy<MusicTrack> { it.duration }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
        }

    /** Whether music is currently indistinguishably sandboxed (used by command guards). */
    private val musicSandboxed: Boolean
        get() = gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.MUSIC)

    private companion object {
        /** Start each sandboxed session 12s into the track so progress isn't a hard zero. */
        const val SANDBOX_START_POSITION_MS = 12_000L

        /** DEV-SPOOF: threshold for restart-on-previous behaviour. */
        const val SMALL_PREVIOUS_SEEK_MS = PlaybackConstants.PREVIOUS_RESTART_THRESHOLD_MS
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
                // DEV-SPOOF: fixture bins come from the sandbox ticker, not the real session.
                if (!musicSandboxed) {
                    if (show && _uiState.value.isPlaying) visualizerDelegate.startVisualizer() else if (!show) visualizerDelegate.stopVisualizer()
                }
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
                // DEV-SPOOF: speed drives the fake ticker; never the real player.
                if (!musicSandboxed) player.playbackParameters = PlaybackParameters(speed)
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicEqualizerPreset.collect { preset ->
                _uiState.update { it.copy(equalizerPreset = preset) }
                if (!musicSandboxed) equalizerController.applyEqualizerPreset(preset)
            }
        }
        viewModelScope.launch {
            settingsRepository.musicCustomEqualizer.collect { data ->
                if (data.isNotBlank()) {
                    val gains = data.split(",").mapNotNull { it.toFloatOrNull() }
                    if (gains.size >= 5) {
                        _uiState.update { it.copy(customEqualizerGains = gains) }
                        if (!musicSandboxed && _uiState.value.equalizerPreset == "Custom") equalizerController.applyCustomEqualizer(gains)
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
                if (!musicSandboxed) visualizerManager.setAutoSensitivity(enabled)
                _uiState.update { it.copy(visualizerAutoSensitivity = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicVisualizerStyle.collect { style ->
                _uiState.update { it.copy(visualizerStyle = style) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicVisualizerSmoothing.collect { smoothing ->
                _uiState.update { it.copy(visualizerSmoothing = smoothing) }
            }
        }
        viewModelScope.launch {
            settingsRepository.musicHideNonMusicAudio.collect { hide ->
                _uiState.update { it.copy(hideNonMusicAudio = hide) }
            }
        }
        viewModelScope.launch {
            settingsRepository.catalogStreamQuality.collect { quality ->
                _uiState.update { it.copy(catalogStreamQuality = quality) }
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
                    _uiState.map { it.downloadedOnlyFilter }.distinctUntilChanged(),
                    _uiState.map { it.hideNonMusicAudio }.distinctUntilChanged(),
                    _automaticSeedFlow
                ) { sort, online, downloadedOnly, hideNonMusic, autoSeed ->
                    listOf(sort, online, downloadedOnly, hideNonMusic, autoSeed)
                }
            ) { data, params ->
                val sortOrder = params[0] as SortOrder
                val isOnline = params[1] as Boolean
                val downloadedOnly = params[2] as Boolean
                val hideNonMusic = params[3] as Boolean
                val autoSeed = params[4] as Long

                val deduped = data.tracks
                    .groupBy { "${it.title}|${it.artist}" }
                    .map { (_, group) -> group.find { it.path != null } ?: group.first() }

                val playlistTrackUris = data.playlists
                    .filterNot { it.isSystemPlaylist }
                    .flatMapTo(mutableSetOf()) { it.trackUris }

                val classifications = deduped.associate { track ->
                    track.uri to MusicTrackClassifier.classify(track, inUserPlaylist = track.uri in playlistTrackUris)
                }

                var visible = if (!isOnline) deduped.filter { it.path != null } else deduped
                if (downloadedOnly) visible = visible.filter { it.path != null || it.album == "Toolz Downloads" }

                val nonMusicCount = visible.count { classifications[it.uri]?.isRealSong == false }
                if (hideNonMusic) {
                    visible = visible.filter { classifications[it.uri]?.isRealSong != false }
                }

                val sorted = when (sortOrder) {
                    SortOrder.AUTOMATIC -> {
                        val needsRecompute = autoSeed != frozenAutoSessionSeed ||
                            frozenAutoOrderUris.isEmpty() ||
                            frozenAutoTrackCount != visible.size
                        if (needsRecompute) {
                            frozenAutoSessionSeed = autoSeed
                            val ranked = AutomaticTrackSorter.sort(
                                tracks = visible,
                                playlistTrackUris = playlistTrackUris,
                                classifications = classifications,
                                sessionSeed = autoSeed
                            )
                            frozenAutoOrderUris = ranked.map { it.uri }
                            frozenAutoTrackCount = visible.size
                            ranked
                        } else {
                            val rankMap = frozenAutoOrderUris.withIndex().associate { it.value to it.index }
                            visible.sortedBy { rankMap[it.uri] ?: Int.MAX_VALUE }
                        }
                    }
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

                if (!musicSandboxed && data.tracks.isNotEmpty() && !persistedKnownLibrary) {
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
                    // DEV-SPOOF: a Room/online emission while sandboxed must not
                    // clobber the fixture library/transport.
                    if (musicSandboxed) return@withContext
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
                            hasKnownLibrary = state.hasKnownLibrary || data.tracks.isNotEmpty(),
                            hiddenOtherAudioCount = nonMusicCount,
                            automaticSessionSeed = autoSeed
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
        if (musicSandboxed || isConnecting || controller != null) return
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

                if (sandboxSessionActive) {
                    // Sandbox took over while the binder was connecting:
                    // connection bookkeeping above stands (and the listener
                    // callbacks are sandbox-guarded), but the dying real
                    // pipeline must not overwrite fixture state below, and
                    // queued real intents are discarded with the session.
                    synchronized(pendingActions) { pendingActions.clear() }
                    return@runCatching
                }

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
        if (musicSandboxed || playerServiceStarted) return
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

    // DEV-SPOOF: queue mutations apply to the RAM fixture queue only. The real
    // QueueManager seeks/moves/removes MediaItems on the real player/session.
    fun seekToQueueIndex(index: Int) {
        if (musicSandboxed) {
            if (index in _sandboxQueue.value.indices) {
                jumpSandboxToIndex(index)
                _uiState.update { it.copy(isPlaying = true, playWhenReady = true) }
                hapticClick()
            } else {
                android.util.Log.w("DevSpoof", "seekToQueueIndex($index) ignored — sandbox queue index out of range")
            }
            return
        }
        queueManager.seekToQueueIndex(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (musicSandboxed) {
            val queue = _sandboxQueue.value.toMutableList()
            if (fromIndex in queue.indices && toIndex in queue.indices && fromIndex != toIndex) {
                val entry = queue.removeAt(fromIndex)
                queue.add(toIndex, entry)
                val cur = _sandboxQueueIndex.value
                _sandboxQueueIndex.value = when {
                    cur == fromIndex -> toIndex
                    fromIndex < cur && toIndex >= cur -> cur - 1
                    fromIndex > cur && toIndex <= cur -> cur + 1
                    else -> cur
                }
                _sandboxQueue.value = queue
                syncSandboxQueueToUiState()
                hapticTick()
            }
            return
        }
        queueManager.moveQueueItem(fromIndex, toIndex)
    }

    fun removeQueueItem(index: Int) {
        if (musicSandboxed) {
            val queue = _sandboxQueue.value.toMutableList()
            if (index !in queue.indices) {
                android.util.Log.w("DevSpoof", "removeQueueItem($index) ignored — sandbox queue index out of range")
                return
            }
            sandboxLastRemoved = index to queue[index]
            queue.removeAt(index)
            _sandboxQueue.value = queue
            val cur = _sandboxQueueIndex.value
            when {
                queue.isEmpty() -> {
                    _sandboxQueueIndex.value = 0
                    _sandboxPosition.value = 0L
                    _sandboxDuration.value = 0L
                    _uiState.update {
                        it.copy(
                            queue = queue, currentQueueIndex = 0, currentTrack = null,
                            isPlaying = false, playWhenReady = false,
                            playbackPosition = 0L, duration = 0L,
                        )
                    }
                }
                index < cur -> {
                    _sandboxQueueIndex.value = cur - 1
                    syncSandboxQueueToUiState()
                }
                index == cur -> {
                    val nextIdx = index.coerceAtMost(queue.lastIndex)
                    _sandboxQueueIndex.value = nextIdx
                    val next = queue[nextIdx].track
                    _sandboxDuration.value = next.duration
                    _sandboxPosition.value = 0L
                    _uiState.update {
                        it.copy(
                            currentTrack = next, playbackPosition = 0L, duration = next.duration,
                            queue = queue, currentQueueIndex = nextIdx,
                        )
                    }
                }
                else -> syncSandboxQueueToUiState()
            }
            hapticClick()
            return
        }
        queueManager.removeQueueItem(index)
    }

    fun undoRemoveQueueItem() {
        if (musicSandboxed) {
            val (idx, entry) = sandboxLastRemoved ?: return
            val queue = _sandboxQueue.value.toMutableList()
            val wasEmpty = queue.isEmpty()
            val at = idx.coerceIn(0, queue.size)
            queue.add(at, entry)
            _sandboxQueue.value = queue
            sandboxLastRemoved = null
            if (wasEmpty) {
                _sandboxQueueIndex.value = 0
                _sandboxDuration.value = entry.track.duration
                _sandboxPosition.value = 0L
                _uiState.update {
                    it.copy(
                        currentTrack = entry.track, playbackPosition = 0L,
                        duration = entry.track.duration, queue = queue, currentQueueIndex = 0,
                    )
                }
            } else {
                if (at <= _sandboxQueueIndex.value) {
                    _sandboxQueueIndex.value = _sandboxQueueIndex.value + 1
                }
                syncSandboxQueueToUiState()
            }
            hapticTick()
            return
        }
        queueManager.undoRemove()
    }

    fun hasUndoQueue() = if (musicSandboxed) sandboxLastRemoved != null else queueManager.hasUndo()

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
                syncSandboxQueueToUiState()
                hapticTick()
            }
            return
        }
        queueManager.shuffleRemaining()
    }

    fun clearQueue() {
        if (musicSandboxed) {
            _sandboxQueue.value = emptyList()
            _sandboxQueueIndex.value = 0
            _sandboxPosition.value = 0L
            _sandboxDuration.value = 0L
            sandboxLastRemoved = null
            _uiState.update {
                it.copy(
                    queue = emptyList(), currentQueueIndex = 0, currentTrack = null,
                    isPlaying = false, playWhenReady = false, playbackPosition = 0L, duration = 0L,
                )
            }
            android.util.Log.w("DevSpoof", "Music queue cleared — RAM fixtures only")
            hapticClick()
            return
        }
        queueManager.clearQueue()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Facade delegations — Visualizer / Equalizer
    // ─────────────────────────────────────────────────────────────────────────

    fun setVisualizerSensitivity(sensitivity: Float) = visualizerDelegate.setVisualizerSensitivity(sensitivity)
    fun setVisualizerAutoSensitivity(enabled: Boolean) {
        // DEV-SPOOF: pref + uiState only; never touch the real visualizer session.
        if (musicSandboxed) {
            _uiState.update { it.copy(visualizerAutoSensitivity = enabled) }
            viewModelScope.launch { settingsRepository.setMusicVisualizerAutoSensitivity(enabled) }
            return
        }
        visualizerDelegate.setVisualizerAutoSensitivity(enabled)
    }

    fun setVisualizerStyle(style: String) {
        _uiState.update { it.copy(visualizerStyle = style) }
        viewModelScope.launch { settingsRepository.setMusicVisualizerStyle(style) }
    }

    fun setVisualizerSmoothing(smoothing: String) {
        _uiState.update { it.copy(visualizerSmoothing = smoothing) }
        viewModelScope.launch { settingsRepository.setMusicVisualizerSmoothing(smoothing) }
    }

    fun toggleHideNonMusicAudio() {
        val next = !_uiState.value.hideNonMusicAudio
        _uiState.update { it.copy(hideNonMusicAudio = next) }
        frozenAutoTrackCount = -1 // trigger clean recompute once for the new filter
        viewModelScope.launch { settingsRepository.setMusicHideNonMusicAudio(next) }
        hapticClick()
    }

    fun reshuffleAutomaticOrder() {
        frozenAutoTrackCount = -1
        _automaticSeedFlow.value = System.currentTimeMillis()
        hapticClick()
    }

    fun shuffleRemainingQueue() {
        if (musicSandboxed) return
        queueManager.shuffleRemaining()
    }

    fun resetCustomEqualizer() {
        val flat = List(5) { 0f }
        _uiState.update { it.copy(customEqualizerGains = flat) }
        if (!musicSandboxed) equalizerController.resetCustomToFlat()
        hapticClick()
    }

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
        // DEV-SPOOF: mirror the real transport — stage the scrub position in
        // the slider flow during the drag, seek the fake track on release.
        if (musicSandboxed) { _sandboxSlider.value = position; return }
        playbackTransport.onSliderChange(position)
    }
    fun onSliderChangeFinished() {
        // DEV-SPOOF: commit the staged scrub to the fake track only.
        if (musicSandboxed) {
            _sandboxSlider.value?.let { seekTo(it) }
            _sandboxSlider.value = null
            return
        }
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
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Music entry scan suppressed — sandbox active")
            return
        }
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
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Music refresh suppressed — sandbox active")
            return
        }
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
        // DEV-SPOOF: never poke the real playback service while sandboxed —
        // resume the fake transport instead.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "forceResumeMusic — resuming fake transport, service untouched")
            if (_sandboxQueue.value.isNotEmpty()) {
                _uiState.update { it.copy(isPlaying = true, playWhenReady = true) }
            }
            hapticSuccess()
            return
        }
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
        // DEV-SPOOF: thumbnail pass reads real files/Room — honest no-op here.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Thumbnail fix suppressed — sandbox active")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.fixAllThumbnails()
            _uiState.update { it.copy(isLoading = false) }
            hapticSuccess()
        }
    }

    fun addCustomFolder(uri: Uri) {
        // DEV-SPOOF: folder scan would Room-write real tracks — honest no-op here.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Custom folder scan suppressed — sandbox active")
            return
        }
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
        // DEV-SPOOF: sandboxed → adopt the tapped fake track into the fixture
        // queue (mirrors executePlay: an explicit list becomes the queue).
        // Real tracks from outside consumers are refused, never played.
        if (musicSandboxed) {
            if (!track.uri.startsWith("fixture://")) {
                android.util.Log.w("DevSpoof", "playTrack refused real track in sandbox: ${track.uri}")
                return
            }
            val explicit = tracks?.filter { it.uri.startsWith("fixture://") }
            val queueTracks = when {
                !explicit.isNullOrEmpty() -> explicit
                _sandboxQueue.value.any { it.track.uri == track.uri } -> _sandboxQueue.value.map { it.track }
                else -> listOf(track)
            }
            val effective = if (queueTracks.none { it.uri == track.uri }) listOf(track) else queueTracks
            val idx = effective.indexOfFirst { it.uri == track.uri }
            _sandboxQueue.value = effective.mapIndexed { i, t -> QueueEntry("spoof-${t.uri}-$i", t) }
            _sandboxQueueIndex.value = idx
            sandboxLastRemoved = null
            _sandboxDuration.value = track.duration
            _sandboxPosition.value = 0L
            _uiState.update {
                it.copy(
                    currentTrack = track,
                    playbackPosition = 0L,
                    duration = track.duration,
                    isPlaying = true,
                    playWhenReady = true,
                    isKaraokeActive = false,
                    queue = _sandboxQueue.value,
                    currentQueueIndex = idx,
                )
            }
            hapticClick()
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
            val fixture = _uiState.value.tracks.firstOrNull { it.uri == uri.toString() }
            if (fixture != null) {
                playTrack(fixture)
            } else {
                android.util.Log.w("DevSpoof", "playUri refused non-fixture URI in sandbox: $uri")
            }
            return
        }
        startPlayerService()
        if (controller == null && !isConnecting) connectToMediaController()
        playbackTransport.playUri(uri, title, artist, thumbUrl, sourceUrl)
    }

    fun addToQueue(track: MusicTrack) {
        // DEV-SPOOF: sandboxed → the fake queue grows in RAM, nothing persists.
        if (musicSandboxed) {
            if (!track.uri.startsWith("fixture://")) {
                android.util.Log.w("DevSpoof", "addToQueue refused real track in sandbox: ${track.uri}")
                return
            }
            _sandboxQueue.value = _sandboxQueue.value +
                QueueEntry("spoof-${track.uri}-${System.nanoTime()}", track)
            syncSandboxQueueToUiState()
            hapticClick()
            return
        }
        playbackTransport.addToQueue(track)
    }

    fun playNext(track: MusicTrack) {
        // DEV-SPOOF: sandboxed → insert into the fake queue after the head.
        if (musicSandboxed) {
            if (!track.uri.startsWith("fixture://")) {
                android.util.Log.w("DevSpoof", "playNext refused real track in sandbox: ${track.uri}")
                return
            }
            val queue = _sandboxQueue.value.toMutableList()
            val at = (_sandboxQueueIndex.value + 1).coerceIn(0, queue.size)
            queue.add(at, QueueEntry("spoof-${track.uri}-${System.nanoTime()}", track))
            _sandboxQueue.value = queue
            syncSandboxQueueToUiState()
            hapticClick()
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
        // DEV-SPOOF: catalog items are network-backed — fixture URIs go via playUri.
        if (musicSandboxed) {
            if (track.sourceUrl.startsWith("fixture://")) {
                _uiState.value.tracks.firstOrNull { it.uri == track.sourceUrl }?.let { addToQueue(it) }
            } else {
                android.util.Log.w("DevSpoof", "Catalog addToQueue suppressed in sandbox: ${track.sourceUrl}")
            }
            return
        }
        playbackTransport.addToQueue(track)
    }

    fun playNext(track: CatalogTrack) {
        if (musicSandboxed) {
            if (track.sourceUrl.startsWith("fixture://")) {
                _uiState.value.tracks.firstOrNull { it.uri == track.sourceUrl }?.let { playNext(it) }
            } else {
                android.util.Log.w("DevSpoof", "Catalog playNext suppressed in sandbox: ${track.sourceUrl}")
            }
            return
        }
        playbackTransport.playNext(track)
    }

    fun setResolvingCatalog(resolving: Boolean) = playbackTransport.setResolvingCatalog(resolving)

    fun enqueueCatalogTrack(track: CatalogTrack, playNext: Boolean) {
        if (musicSandboxed) {
            if (track.sourceUrl.startsWith("fixture://")) {
                _uiState.value.tracks.firstOrNull { it.uri == track.sourceUrl }?.let {
                    if (playNext) playNext(it) else addToQueue(it)
                }
            } else {
                android.util.Log.w("DevSpoof", "Catalog enqueue suppressed in sandbox: ${track.sourceUrl}")
            }
            return
        }
        playbackTransport.enqueueCatalogTrack(track, playNext)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Playlist helpers — delegated to PlaylistManager
    // ─────────────────────────────────────────────────────────────────────────

    fun playPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        val tracks = playlist.trackUris.mapNotNull { uri -> _uiState.value.tracks.find { it.uri == uri } }
        if (tracks.isEmpty()) return
        // DEV-SPOOF: sandboxed → playlists resolve against the fake library only,
        // with the same shuffle semantics as the real transport.
        if (musicSandboxed) {
            _uiState.update { it.copy(isShuffleOn = shuffle) }
            playTrack(if (shuffle) tracks.random() else tracks.first(), tracks)
            return
        }
        playbackTransport.playPlaylist(tracks, shuffle)
    }

    fun togglePlayPause() {
        // DEV-SPOOF: sandboxed → toggle the fake transport, no MediaController.
        if (musicSandboxed) { toggleSandboxPlayback(); return }
        playbackTransport.togglePlayPause()
    }

    fun play() {
        if (musicSandboxed) {
            if (_sandboxQueue.value.isEmpty()) {
                android.util.Log.w("DevSpoof", "play ignored — sandbox queue empty")
                return
            }
            _uiState.update { it.copy(isPlaying = true, playWhenReady = true) }
            return
        }
        playbackTransport.play()
    }

    fun pause() {
        if (musicSandboxed) { _uiState.update { it.copy(isPlaying = false, playWhenReady = false) }; return }
        playbackTransport.pause()
    }

    fun stop() {
        // DEV-SPOOF: mirrors PlaybackTransport.stop — queue + current track cleared.
        if (musicSandboxed) {
            _sandboxQueue.value = emptyList()
            _sandboxQueueIndex.value = 0
            _sandboxPosition.value = 0L
            _sandboxDuration.value = 0L
            sandboxLastRemoved = null
            _uiState.update {
                it.copy(
                    queue = emptyList(), currentQueueIndex = 0, currentTrack = null,
                    isPlaying = false, playWhenReady = false,
                    playbackPosition = 0L, duration = 0L, isKaraokeActive = false,
                    isResolvingCatalog = false,
                )
            }
            hapticClick()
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
        // DEV-SPOOF: no audio to scale — retain the level in RAM, player untouched.
        if (musicSandboxed) {
            sandboxVolume = volume.coerceIn(0f, 1f)
            android.util.Log.d("DevSpoof", "Music volume ${sandboxVolume} (RAM only, sandbox)")
            return
        }
        playbackTransport.setVolume(volume)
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
        // At the tail with repeat off this stays put, like PlaybackTransport.
        if (musicSandboxed) {
            val queue = _sandboxQueue.value
            when {
                queue.isEmpty() -> android.util.Log.w("DevSpoof", "skipNext ignored — sandbox queue empty")
                _uiState.value.isShuffleOn -> jumpSandboxToIndex(sandboxRandomIndex())
                _sandboxQueueIndex.value < queue.lastIndex -> jumpSandboxToIndex(_sandboxQueueIndex.value + 1)
                _uiState.value.repeatMode == Player.REPEAT_MODE_ALL -> jumpSandboxToIndex(0)
                else -> { /* tail + repeat off: no-op, parity with real transport */ }
            }
            hapticClick()
            return
        }
        playbackTransport.skipNext()
    }

    fun skipPrevious() {
        if (musicSandboxed) {
            when {
                _sandboxPosition.value > SMALL_PREVIOUS_SEEK_MS -> {
                    _sandboxPosition.value = 0L
                    _uiState.update { it.copy(playbackPosition = 0L) }
                }
                _sandboxQueueIndex.value > 0 -> jumpSandboxToIndex(_sandboxQueueIndex.value - 1)
                _uiState.value.repeatMode == Player.REPEAT_MODE_ALL && _sandboxQueue.value.size > 1 ->
                    jumpSandboxToIndex(_sandboxQueue.value.lastIndex)
                else -> {
                    _sandboxPosition.value = 0L
                    _uiState.update { it.copy(playbackPosition = 0L) }
                }
            }
            hapticClick()
            return
        }
        playbackTransport.skipPrevious()
    }

    fun toggleShuffle() {
        if (musicSandboxed) {
            val next = !_uiState.value.isShuffleOn
            _uiState.update { it.copy(isShuffleOn = next) }
            if (next) hapticSuccess() else hapticClick()
            return
        }
        playbackTransport.toggleShuffle()
    }

    fun toggleRepeat() {
        if (musicSandboxed) {
            var next = Player.REPEAT_MODE_OFF
            _uiState.update {
                next = when (it.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                it.copy(repeatMode = next)
            }
            if (next != Player.REPEAT_MODE_OFF) hapticSuccess() else hapticClick()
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
        // DEV-SPOOF: no observeLibrary pipeline to re-sort against — sort RAM fixtures.
        if (musicSandboxed) {
            _uiState.update {
                it.copy(
                    sortOrder = order,
                    tracks = sortSandboxTracks(it.tracks, order),
                    folders = it.folders.mapValues { (_, list) -> sortSandboxTracks(list, order) },
                )
            }
            viewModelScope.launch { settingsRepository.setMusicSortOrder(order.name) }
            hapticClick()
            return
        }
        playbackTransport.setSortOrder(order)
        viewModelScope.launch { settingsRepository.setMusicSortOrder(order.name) }
    }
    fun toggleDownloadedOnlyFilter() {
        // DEV-SPOOF: fixtures are local by definition — flip RAM state only,
        // don't persist a filter that would hit the real library on exit.
        if (musicSandboxed) {
            _uiState.update { it.copy(downloadedOnlyFilter = !it.downloadedOnlyFilter) }
            android.util.Log.w("DevSpoof", "Downloaded-only filter toggled in sandbox — fixture list unchanged, preference not persisted")
            hapticClick()
            return
        }
        viewModelScope.launch { settingsRepository.setMusicDownloadedOnlyFilter(!_uiState.value.downloadedOnlyFilter); hapticClick() }
    }
    fun setLrcOffset(track: MusicTrack, offsetMs: Long) {
        // DEV-SPOOF: offset applies to the RAM fixture copy only.
        if (musicSandboxed) {
            val clamped = offsetMs.coerceIn(-2000L, 2000L)
            fun swap(t: MusicTrack) = if (t.uri == track.uri) t.copy(lrcOffsetMs = clamped) else t
            _sandboxQueue.update { queue ->
                queue.map { e -> if (e.track.uri == track.uri) e.copy(track = swap(e.track)) else e }
            }
            _uiState.update { s ->
                s.copy(
                    tracks = s.tracks.map { swap(it) },
                    favoriteTracks = s.favoriteTracks.map { swap(it) },
                    recentlyPlayed = s.recentlyPlayed.map { swap(it) },
                    mostPlayed = s.mostPlayed.map { swap(it) },
                    folders = s.folders.mapValues { (_, list) -> list.map { swap(it) } },
                    queue = s.queue.map { e -> if (e.track.uri == track.uri) e.copy(track = swap(e.track)) else e },
                    currentTrack = s.currentTrack?.let { swap(it) },
                )
            }
            hapticTick()
            return
        }
        viewModelScope.launch {
            val clamped = offsetMs.coerceIn(-2000L, 2000L)
            repository.setLrcOffset(track.uri, clamped)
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
        // E2: persist the deadline so it survives process death — the service
        // enforces/clears it on restore; playback checkpoints never clobber it.
        viewModelScope.launch {
            runCatching {
                settingsRepository.setMusicSleepDeadlineEpochMs(
                    if (minutes == null) 0L else System.currentTimeMillis() + minutes * 60_000L
                )
            }
        }
    }

    fun toggleSleepTimerDialog() = sleepTimerManager.toggleSleepTimerDialog()

    fun toggleShowVisualizer() {
        val target = !_uiState.value.showVisualizer
        // DEV-SPOOF: cold-started sandbox has no settings collector — flip RAM now.
        if (musicSandboxed) _uiState.update { it.copy(showVisualizer = target) }
        viewModelScope.launch {
            settingsRepository.setShowMusicVisualizer(target)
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

    fun addKaraokeListenTime(track: MusicTrack, deltaMs: Long, karaokeScore: Int? = null, mode: String = "KARAOKE") {
        if (musicSandboxed || deltaMs <= 0L) return
        val now = System.currentTimeMillis()
        val state = _uiState.value
        viewModelScope.launch {
            repository.addKaraokeListenMs(track.uri, deltaMs)
            repository.recordPlayEvent(
                track = track,
                startedAtMs = now - deltaMs,
                endedAtMs = now,
                listenedMs = deltaMs,
                playbackSpeed = state.playbackSpeed,
                equalizerPreset = state.equalizerPreset,
                mode = mode,
                karaokeScore = karaokeScore
            )
        }
    }

    suspend fun getTrackPlayEvents(track: MusicTrack): List<com.frerox.toolz.data.music.MusicPlayEvent> {
        if (musicSandboxed) return emptyList()
        return repository.getPlayEventsForTrack(track)
    }

    /** Silently logs a listening session into permanent Toolz Music Wrapped storage. */
    fun recordWrappedPlayEvent(
        track: MusicTrack,
        startedAtMs: Long,
        endedAtMs: Long,
        listenedMs: Long
    ) {
        if (musicSandboxed || listenedMs < 3_000L) return
        val state = _uiState.value
        viewModelScope.launch {
            repository.recordPlayEvent(
                track = track,
                startedAtMs = startedAtMs,
                endedAtMs = endedAtMs,
                listenedMs = listenedMs,
                playbackSpeed = state.playbackSpeed,
                equalizerPreset = state.equalizerPreset,
                mode = if (state.isKaraokeActive) "KARAOKE" else "NORMAL"
            )
        }
    }

    fun setArtShape(shape: String) {
        if (musicSandboxed) _uiState.update { it.copy(artShape = shape) }
        viewModelScope.launch { settingsRepository.setMusicArtShape(shape); hapticClick() }
    }

    fun toggleRotation() {
        val target = !_uiState.value.rotationEnabled
        if (musicSandboxed) _uiState.update { it.copy(rotationEnabled = target) }
        viewModelScope.launch { settingsRepository.setMusicRotationEnabled(target); hapticClick() }
    }

    fun togglePipEnabled() {
        val target = !_uiState.value.pipEnabled
        if (musicSandboxed) _uiState.update { it.copy(pipEnabled = target) }
        viewModelScope.launch { settingsRepository.setMusicPipEnabled(target); hapticClick() }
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
            val queue = _sandboxQueue.value
            val removedIndex = queue.indexOfFirst { it.track.uri == track.uri }
            val cur = _sandboxQueueIndex.value
            val newQueue = queue.filterNot { it.track.uri == track.uri }
            _sandboxQueue.value = newQueue
            if (removedIndex >= 0 && removedIndex < cur) {
                _sandboxQueueIndex.value = cur - 1
            } else if (removedIndex == cur) {
                if (newQueue.isEmpty()) {
                    _sandboxQueueIndex.value = 0
                    _sandboxDuration.value = 0L
                    _sandboxPosition.value = 0L
                } else {
                    val nextIdx = cur.coerceAtMost(newQueue.lastIndex)
                    _sandboxQueueIndex.value = nextIdx
                    _sandboxDuration.value = newQueue[nextIdx].track.duration
                    _sandboxPosition.value = 0L
                }
            }
            val nextCurrent = when {
                newQueue.isEmpty() -> null
                removedIndex == cur -> newQueue[_sandboxQueueIndex.value].track
                else -> _uiState.value.currentTrack
            }
            _uiState.update { st ->
                val wasCurrent = st.currentTrack?.uri == track.uri
                st.copy(
                    tracks = st.tracks.filterNot { it.uri == track.uri },
                    favoriteTracks = st.favoriteTracks.filterNot { it.uri == track.uri },
                    recentlyPlayed = st.recentlyPlayed.filterNot { it.uri == track.uri },
                    mostPlayed = st.mostPlayed.filterNot { it.uri == track.uri },
                    folders = st.folders.mapValues { (_, list) -> list.filterNot { it.uri == track.uri } },
                    playlists = st.playlists.map { pl -> pl.copy(trackUris = pl.trackUris - track.uri) },
                    queue = newQueue,
                    currentQueueIndex = _sandboxQueueIndex.value,
                    currentTrack = if (wasCurrent) nextCurrent else st.currentTrack,
                    duration = if (wasCurrent) nextCurrent?.duration ?: 0L else st.duration,
                    playbackPosition = if (wasCurrent) 0L else st.playbackPosition,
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
            fun swap(t: MusicTrack) = if (t.uri == track.uri) flipped else t
            _sandboxQueue.update { queue ->
                queue.map { e -> if (e.track.uri == track.uri) e.copy(track = flipped) else e }
            }
            _uiState.update { st ->
                st.copy(
                    tracks = st.tracks.map { swap(it) },
                    favoriteTracks = if (flipped.isFavorite) {
                        st.favoriteTracks.filterNot { it.uri == track.uri } + flipped
                    } else {
                        st.favoriteTracks.filterNot { it.uri == track.uri }
                    },
                    recentlyPlayed = st.recentlyPlayed.map { swap(it) },
                    mostPlayed = st.mostPlayed.map { swap(it) },
                    folders = st.folders.mapValues { (_, list) -> list.map { swap(it) } },
                    queue = st.queue.map { e -> if (e.track.uri == track.uri) e.copy(track = flipped) else e },
                    currentTrack = if (st.currentTrack?.uri == track.uri) flipped else st.currentTrack,
                )
            }
            hapticClick()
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
        musicSandboxJob?.cancel()
        sandboxSpeedJob?.cancel()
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
