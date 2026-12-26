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

package com.frerox.toolz.ui.screens.media.catalog

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.frerox.toolz.data.catalog.CatalogRecommendationEngine
import com.frerox.toolz.data.catalog.CatalogRepository
import com.frerox.toolz.data.catalog.CatalogSearchEntry
import com.frerox.toolz.data.catalog.CatalogTrack
import com.frerox.toolz.data.catalog.EnqueueDownloadResult
import com.frerox.toolz.data.catalog.MusicDownloadManager
import com.frerox.toolz.data.catalog.MusicDownloadTask
import com.frerox.toolz.data.catalog.OfflineCatalogMatcher
import com.frerox.toolz.data.catalog.normalizeYoutubeUrl
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.FakeMusicSandbox
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.Playlist
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.worker.MusicDownloadWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.schabi.newpipe.extractor.Page
import java.util.Calendar
import javax.inject.Inject

enum class CatalogMode { TRENDING, SEARCH }
enum class LayoutMode { GRID, LIST, FEATURED }

data class CatalogUiState(
    val quickPicks: List<CatalogTrack> = emptyList(),
    val trending: List<CatalogTrack> = emptyList(),
    val justForYou: List<CatalogTrack> = emptyList(),
    val tracks: List<CatalogTrack> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingRecommendations: Boolean = false,
    val isLoadingMoreRecommendations: Boolean = false,
    val isResolving: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val mode: CatalogMode = CatalogMode.TRENDING,
    val layoutMode: LayoutMode = LayoutMode.LIST,
    val downloadingTracks: Map<String, Float> = emptyMap(),
    val activeDownload: CatalogTrack? = null,
    val showDownloadPopup: Boolean = false,
    val showDownloadsSheet: Boolean = false,
    val showDownloadLimitDialog: Boolean = false,
    val downloadError: String? = null,
    val selectedGenre: String? = null,
    val recommendationTitle: String = "Just for you",
    val canLoadMore: Boolean = true,
    val hasCompletedSearch: Boolean = false,
    val offlineSongToPlay: CatalogTrack? = null
)

@OptIn(FlowPreview::class)
@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val repository: CatalogRepository,
    private val appDatabase: com.frerox.toolz.data.AppDatabase,
    val musicRepository: MusicRepository,
    private val settingsRepository: SettingsRepository,
    val downloadManager: MusicDownloadManager,
    private val gate: SpoofGate,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val downloadTasks: StateFlow<List<MusicDownloadTask>> = downloadManager.tasks
    val activeDownloadCount: StateFlow<Int> = downloadManager.activeCount
    val aggregateDownloadProgress: StateFlow<Float> = downloadManager.aggregateProgress

    // DEV-SPOOF: while MUSIC is sandboxed the catalog serves RAM fixtures only —
    // no NewPipe network, no search-history Room writes, no downloads.
    private val musicSandboxed: Boolean
        get() = gate.sandboxed(DevToolId.MUSIC)

    private fun applySandboxCatalog(query: String = "") {
        val all = FakeMusicSandbox.catalog(gate.params.value)
        val filtered = if (query.isBlank()) all else all.filter {
            it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
        }
        _uiState.update {
            it.copy(
                quickPicks = all.take(6),
                trending = all,
                justForYou = all,
                tracks = filtered,
                isLoading = false,
                isLoadingMore = false,
                isRefreshing = false,
                isLoadingRecommendations = false,
                isLoadingMoreRecommendations = false,
                isResolving = false,
                error = null,
                query = query,
                mode = if (query.isBlank()) CatalogMode.TRENDING else CatalogMode.SEARCH,
                canLoadMore = false,
                downloadingTracks = emptyMap(),
                activeDownload = null,
                showDownloadPopup = false,
            )
        }
    }

    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState = _uiState.asStateFlow()

    val hasSeenOnboarding: StateFlow<Boolean> = settingsRepository.catalogOnboardingCompleted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val downloadFormat: StateFlow<String> = settingsRepository.downloadFormat
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "M4A")

    val downloadQuality: StateFlow<String> = settingsRepository.downloadQuality
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "HIGH")

    val catalogStreamQuality: StateFlow<String> = settingsRepository.catalogStreamQuality
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "AUTO")

    val showBetaCard: StateFlow<Boolean> = settingsRepository.showCatalogBetaCard
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private var nextPage: Page? = null
    private var currentSearchJob: Job? = null
    private val searchQueryFlow = MutableSharedFlow<String>(extraBufferCapacity = 1)

    private var recommendationPage: Page? = null
    private var recommendationQueries: List<String> = emptyList()
    private var recommendationQueryIndex = 0
    private var recommendationCycle = 0
    private var storefrontRefreshCount = 0
    private var currentContextTrack: MusicTrack? = null
    private var lastRefreshTime = 0L
    private val REFRESH_THRESHOLD = 30_000L // 30 seconds
    private var storefrontJob: Job? = null
    private var lastSandboxParamsKey: List<Any?>? = null
    private val networkSemaphore = kotlinx.coroutines.sync.Semaphore(8)
    private val seenDiscoveryUrls = ArrayDeque<String>()
    private val maxSeenDiscoveryUrls = 180

    init {
        // DEV-SPOOF: refresh fixture rows when the sandbox toggles or params edit.
        viewModelScope.launch {
            // distinctUntilChanged: combine() re-emits the same Boolean when
            // an unrelated tool toggles; rebuilding fixtures per emission
            // would swap every row for no reason.
            gate.active(DevToolId.MUSIC).distinctUntilChanged().collect { spoofed ->
                if (spoofed) applySandboxCatalog(_uiState.value.query)
            }
        }
        viewModelScope.launch {
            gate.params.collect { p ->
                if (musicSandboxed) {
                    // Only rebuild when a music field changed; params edits
                    // for other tools leave the fixture catalog identical.
                    val key = listOf(p.musicTrack, p.musicArtist, p.musicAlbum, p.musicDurationSecs, p.musicStartPositionSecs, p.musicLyrics)
                    if (key != lastSandboxParamsKey) {
                        lastSandboxParamsKey = key
                        applySandboxCatalog(_uiState.value.query)
                    }
                }
            }
        }

        // Restore active download track if any
        viewModelScope.launch {
            if (musicSandboxed) return@launch
            val json = settingsRepository.activeDownloadJson.first()
            if (json != null) {
                try {
                    val track = Json.decodeFromString<CatalogTrack>(json)
                    _uiState.update { it.copy(activeDownload = track) }
                } catch (_: Exception) {}
            }
        }

        val handler = CoroutineExceptionHandler { _, throwable ->
            android.util.Log.e("CatalogVM", "Unhandled exception: ${throwable.message}")
            _uiState.update { it.copy(isLoading = false, error = "Extraction engine encountered an error. Please restart the tab.") }
        }

        // Mirror MusicDownloadManager's task map into downloadingTracks for Catalog card badges.
        viewModelScope.launch {
            downloadManager.tasks.collect { tasks ->
                if (musicSandboxed) return@collect
                val activeMap = tasks
                    .filter { it.stage.isActive }
                    .associate { it.track.id to it.progress.coerceIn(0.02f, 0.99f) }
                _uiState.update { current ->
                    current.copy(downloadingTracks = activeMap)
                }
            }
        }

        viewModelScope.launch(handler) {
            searchQueryFlow
                .debounce(500)
                .collect { query ->
                    if (musicSandboxed) {
                        currentSearchJob?.cancel()
                        applySandboxCatalog(query)
                        return@collect
                    }
                    currentSearchJob?.cancel()
                    if (query.isBlank()) {
                        loadStorefront(currentContextTrack)
                    } else {
                        currentSearchJob = (viewModelScope + handler).launch {
                            try {
                                performSearch(query, isNewSearch = true)
                            } catch (t: Throwable) {
                                android.util.Log.e("CatalogVM", "Inner search error: ${t.message}")
                            }
                        }
                    }
                }
        }

        // Cold start: don't trust the synchronous gate read inside
        // loadStorefront (see SpoofGate.ready) — a not-yet-warm gate would
        // launch the real network storefront under the sandbox. Once warm,
        // awaitSandboxed returns immediately, so warmed paths are unchanged.
        viewModelScope.launch {
            if (gate.awaitSandboxed(DevToolId.MUSIC)) {
                applySandboxCatalog(_uiState.value.query)
            } else {
                loadStorefront()
            }
        }
    }

    fun refreshOnOpen(currentTrack: MusicTrack?, force: Boolean = false) {
        currentContextTrack = currentTrack
        val now = System.currentTimeMillis()
        if (_uiState.value.query.isBlank() && (force || now - lastRefreshTime > REFRESH_THRESHOLD)) {
            loadStorefront(currentTrack)
        }
    }

    fun loadStorefront(currentTrack: MusicTrack? = currentContextTrack, isRefresh: Boolean = false) {
        if (musicSandboxed) {
            android.util.Log.w("CatalogVM", "Storefront suppressed — music sandbox, serving fixtures")
            applySandboxCatalog("")
            return
        }
        currentContextTrack = currentTrack
        storefrontJob?.cancel()
        storefrontJob = viewModelScope.launch {
            val isInitialLoad = _uiState.value.quickPicks.isEmpty()
            lastRefreshTime = System.currentTimeMillis()
            storefrontRefreshCount++
            
            _uiState.update {
                it.copy(
                    isLoading = isInitialLoad && !isRefresh,
                    isRefreshing = isRefresh,
                    isLoadingRecommendations = true,
                    error = null,
                    mode = CatalogMode.TRENDING,
                    query = "",
                    selectedGenre = null,
                    canLoadMore = true
                )
            }

            try {
                coroutineScope {
                    val quickPicksDeferred = async { fetchQuickPicks(currentTrack) }
                    val trendingDeferred = async { fetchTrendingTracks() }

                    val quickPicks = quickPicksDeferred.await()
                    val trending = trendingDeferred.await()

                    // Sandbox flipped on while loading: fixtures own the
                    // state now — don't overwrite them with real results.
                    if (musicSandboxed) return@coroutineScope

                    _uiState.update { state ->
                        state.copy(
                            quickPicks = quickPicks,
                            trending = trending,
                            isLoading = if (state.query.isBlank()) false else state.isLoading,
                            tracks = if (state.query.isBlank()) emptyList() else state.tracks
                        )
                    }

                    loadJustForYou(reset = true, currentTrack = currentTrack)
                }
            } catch (e: CancellationException) {
                // Ignore cancellation
            } catch (t: Throwable) {
                android.util.Log.e("CatalogVM", "Storefront load failed: ${t.message}")
                if (!musicSandboxed) {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = if (state.query.isBlank()) false else state.isLoading,
                            isLoadingRecommendations = false,
                            error = "Unable to reach extraction engine. Search might still work."
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun loadTrending() {
        loadStorefront(currentContextTrack, isRefresh = true)
    }

    fun onGenreSelected(genre: String?) {
        if (musicSandboxed) {
            _uiState.update { it.copy(selectedGenre = genre) }
            applySandboxCatalog(genre ?: "")
            return
        }
        if (genre == null) {
            _uiState.update {
                it.copy(
                    selectedGenre = null,
                    query = "",
                    isLoading = true,
                    hasCompletedSearch = false,
                    error = null
                )
            }
            loadStorefront(currentContextTrack)
        } else {
            _uiState.update {
                it.copy(
                    selectedGenre = genre,
                    query = genre,
                    tracks = emptyList(),
                    isLoading = true,
                    hasCompletedSearch = false,
                    error = null
                )
            }
            searchQueryFlow.tryEmit(genre)
        }
    }

    fun onSearchQueryChange(query: String) {
        if (musicSandboxed) {
            applySandboxCatalog(query)
            return
        }
        _uiState.update {
            it.copy(
                query = query,
                isLoading = query.isNotBlank(),
                hasCompletedSearch = false,
                tracks = if (query.isBlank()) emptyList() else it.tracks,
                error = null
            )
        }
        searchQueryFlow.tryEmit(query)
    }

    fun loadMore() {
        if (musicSandboxed) {
            android.util.Log.w("CatalogVM", "loadMore suppressed — music sandbox")
            return
        }
        if (_uiState.value.query.isNotBlank()) {
            if (_uiState.value.isLoading || _uiState.value.isLoadingMore || nextPage == null) return
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingMore = true) }
                try {
                    performSearch(_uiState.value.query, isNewSearch = false)
                } catch (t: Throwable) {
                    android.util.Log.e("CatalogVM", "Load more search error: ${t.message}")
                }
            }
            return
        }

        if (_uiState.value.isLoadingRecommendations || _uiState.value.isLoadingMoreRecommendations) return
        viewModelScope.launch { 
            try {
                loadJustForYou(reset = false, currentTrack = currentContextTrack)
            } catch (t: Throwable) {
                android.util.Log.e("CatalogVM", "Load more recs error: ${t.message}")
            }
        }
    }

    fun downloadTrack(track: CatalogTrack) {
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Catalog download suppressed — music sandbox: ${track.title}")
            _uiState.update { it.copy(downloadError = "Downloads are disabled while the music sandbox is on", showDownloadPopup = false) }
            return
        }
        val result = downloadManager.enqueue(track, downloadFormat.value, downloadQuality.value)
        when (result) {
            EnqueueDownloadResult.Enqueued -> {
                _uiState.update { it.copy(downloadError = null, showDownloadsSheet = true) }
            }
            EnqueueDownloadResult.AlreadyActive -> {
                _uiState.update { it.copy(showDownloadsSheet = true) }
            }
            is EnqueueDownloadResult.LimitReached -> {
                _uiState.update { it.copy(showDownloadLimitDialog = true) }
            }
        }
    }

    fun showDownloadsSheet() { _uiState.update { it.copy(showDownloadsSheet = true) } }
    fun hideDownloadsSheet() { _uiState.update { it.copy(showDownloadsSheet = false) } }
    fun dismissDownloadLimitDialog() { _uiState.update { it.copy(showDownloadLimitDialog = false) } }
    fun retryDownload(trackId: String) {
        val res = downloadManager.retry(trackId)
        if (res is EnqueueDownloadResult.LimitReached) {
            _uiState.update { it.copy(showDownloadLimitDialog = true) }
        }
    }
    fun cancelAllDownloads() { downloadManager.cancelAll() }
    fun clearFinishedDownloads() { downloadManager.clearFinished() }

    fun setLayoutMode(mode: LayoutMode) {
        _uiState.update { it.copy(layoutMode = mode) }
    }

    fun dismissOnboarding() {
        viewModelScope.launch { settingsRepository.setCatalogOnboardingCompleted(true) }
    }

    fun resetOnboarding() {
        viewModelScope.launch { settingsRepository.setCatalogOnboardingCompleted(false) }
    }

    fun setDownloadFormat(format: String) {
        viewModelScope.launch { settingsRepository.setDownloadFormat(format) }
    }

    fun setDownloadQuality(quality: String) {
        viewModelScope.launch { settingsRepository.setDownloadQuality(quality) }
    }

    fun setCatalogStreamQuality(quality: String) {
        viewModelScope.launch { settingsRepository.setCatalogStreamQuality(quality) }
    }

    fun setShowBetaCard(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowCatalogBetaCard(show) }
    }

    fun hideDownloadPopup() {
        _uiState.update { it.copy(showDownloadPopup = false) }
    }

    fun showDownloadPopup() {
        _uiState.update { it.copy(showDownloadPopup = true) }
    }

    fun hideOfflineNotice() {
        _uiState.update { it.copy(offlineSongToPlay = null) }
    }

    fun cancelDownload(trackId: String) {
        downloadManager.cancel(trackId)
    }

    fun resolveAndPlay(
        track: CatalogTrack,
        forceOnline: Boolean = false,
        onStreamResolved: (Uri, String, String, String, String) -> Unit
    ) {
        // DEV-SPOOF: no Room lookup, no stream resolution (network) while sandboxed.
        // Fixture rows carry fixture:// sourceUrls and play via playUri instead.
        if (musicSandboxed && !track.sourceUrl.startsWith("fixture://")) {
            android.util.Log.w("DevSpoof", "resolveAndPlay suppressed — music sandbox: ${track.sourceUrl}")
            _uiState.update { it.copy(error = "Online playback is disabled while the music sandbox is on") }
            return
        }
        if (musicSandboxed) {
            onStreamResolved(Uri.parse(track.sourceUrl), track.title, track.artist, track.thumbnailUrl, track.sourceUrl)
            return
        }
        viewModelScope.launch {
            // 1. Check strict exact offline match (canonical video ID or exact normalized URL only).
            // Never silently auto-play fuzzy matches (could be a live version or remix).
            val allLocal = withContext(Dispatchers.IO) { musicRepository.allTracks.first() }
            val matcher = OfflineCatalogMatcher(allLocal)
            val localTrack = matcher.findExactOfflineMatch(track)

            if (localTrack != null && localTrack.uri.isNotBlank() && !forceOnline) {
                val localUri = Uri.parse(localTrack.uri)
                onStreamResolved(
                    localUri,
                    localTrack.title,
                    localTrack.artist ?: "Unknown Artist",
                    localTrack.thumbnailUri ?: track.thumbnailUrl,
                    track.sourceUrl
                )
                _uiState.update { it.copy(offlineSongToPlay = null) }
                return@launch
            }

            _uiState.update { it.copy(isResolving = true, offlineSongToPlay = null) }
            try {
                // 2. Resolve stream online
                var streamUrl: String? = null
                var retryCount = 0
                val maxRetries = 3
                var lastError: Throwable? = null
                
                while (streamUrl == null && retryCount < maxRetries) {
                    if (retryCount > 0) {
                        // Exponential backoff: 1s, 2s, 4s...
                        val delayMs = (1000L * Math.pow(2.0, (retryCount - 1).toDouble())).toLong()
                        delay(delayMs)
                        android.util.Log.d("CatalogVM", "Retrying resolution (attempt ${retryCount + 1}) after ${delayMs}ms")
                    }
                    
                    try {
                        // Use requested quality for first attempt, then AUTO/MEDIUM as fallbacks
                        val attemptQuality = when (retryCount) {
                            0 -> catalogStreamQuality.value
                            1 -> "AUTO"
                            else -> "MEDIUM"
                        }
                        
                        streamUrl = withContext(Dispatchers.IO) {
                            repository.resolveAudioStream(track.sourceUrl, attemptQuality)
                        }
                    } catch (e: Exception) {
                        lastError = e
                        if (e is CancellationException) throw e
                        
                        android.util.Log.w("CatalogVM", "Resolution attempt $retryCount failed: ${e.message}")
                        
                        // If it's a "Forbidden" error, retrying might not help immediately, 
                        // but we try with different qualities just in case.
                    }
                    retryCount++
                }
                
                if (streamUrl != null) {
                    onStreamResolved(
                        Uri.parse(streamUrl),
                        track.title,
                        track.artist,
                        track.thumbnailUrl,
                        track.sourceUrl
                    )
                } else {
                    val errorMessage = when (val e = lastError) {
                        is CatalogRepository.StreamResolutionException -> {
                            when (e.causeType) {
                                "REGION_RESTRICTED" -> "This content is not available in your region."
                                "AGE_RESTRICTED" -> "This content is age-restricted and cannot be played."
                                "FORBIDDEN" -> "Access denied by provider. Please try again later."
                                "UNPLAYABLE" -> "This track cannot be played at the moment."
                                else -> e.message ?: "Could not resolve audio stream."
                            }
                        }
                        else -> "Could not resolve audio stream. Check your connection."
                    }
                    _uiState.update { it.copy(error = errorMessage) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.localizedMessage ?: "Stream resolution failed") }
            } finally {
                _uiState.update { it.copy(isResolving = false) }
            }
        }
    }

    fun fetchCaptionsAsLrc(track: CatalogTrack, onResult: (String?) -> Unit) {
        // DEV-SPOOF: captions are a network fetch — serve the fixture lyrics text.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Caption fetch suppressed — music sandbox, serving fixture lyrics")
            onResult(gate.params.value.musicLyrics)
            return
        }
        viewModelScope.launch {
            runCatching { repository.fetchCaptions(track.sourceUrl) }
                .onSuccess(onResult)
                .onFailure { onResult(null) }
        }
    }

    fun addToPlaylist(playlist: Playlist, track: CatalogTrack) {
        // DEV-SPOOF: would insertTrack + updatePlaylist in Room — honest no-op here.
        if (musicSandboxed) {
            android.util.Log.w("DevSpoof", "Catalog addToPlaylist suppressed — music sandbox: ${track.title}")
            return
        }
        viewModelScope.launch {
            val musicTrack = MusicTrack(
                uri = track.sourceUrl,
                title = track.title,
                artist = track.artist,
                album = "Catalog",
                duration = track.duration,
                thumbnailUri = track.thumbnailUrl,
                sourceUrl = track.sourceUrl
            )
            musicRepository.insertTrack(musicTrack)
            musicRepository.updatePlaylist(
                playlist.copy(trackUris = (playlist.trackUris + musicTrack.uri).distinct())
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private suspend fun performSearch(query: String, isNewSearch: Boolean) {
        // DEV-SPOOF: real search hits network + Room search-history writes.
        if (musicSandboxed) {
            applySandboxCatalog(query)
            return
        }
        if (isNewSearch) {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    mode = CatalogMode.SEARCH,
                    tracks = emptyList(),
                    canLoadMore = true
                )
            }
        } else {
            _uiState.update { it.copy(isLoadingMore = true) }
        }

        try {
            val (tracks, page) = repository.search(query, if (isNewSearch) null else nextPage)
            nextPage = page
            val sanitized = sanitizeTracks(tracks)

            if (isNewSearch && query.isNotBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    appDatabase.catalogSearchDao().insertSearch(CatalogSearchEntry(query = query))
                }
            }

            _uiState.update { state ->
                state.copy(
                    tracks = if (isNewSearch) sanitized else (state.tracks + sanitized).distinctBy { it.sourceUrl },
                    isLoading = false,
                    isLoadingMore = false,
                    hasCompletedSearch = true,
                    canLoadMore = page != null,
                    error = null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            android.util.Log.e("CatalogVM", "Search failed: ${t.message}")
            val errorMessage = when {
                t.message?.contains("403") == true -> "YouTube restricted access. Please try again later."
                t.message?.contains("429") == true -> "Too many requests. YouTube is rate-limiting the app."
                t.message?.contains("HTML") == true -> "YouTube returned an unexpected response. Retrying search might help."
                else -> t.localizedMessage ?: "Search failed. Check your connection."
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = errorMessage
                )
            }
        }
    }

    private suspend fun fetchQuickPicks(currentTrack: MusicTrack?): List<CatalogTrack> {
        val allTracks = runCatching { musicRepository.allTracks.first() }.getOrDefault(emptyList())
        val topArtists = CatalogRecommendationEngine.extractTopArtists(allTracks, currentTrack, limit = 4)
        val preferredArtists = topArtists.mapTo(HashSet()) { CatalogRecommendationEngine.normalizeArtist(it) }
        val ownedKeys = allTracks.mapTo(HashSet()) {
            CatalogRecommendationEngine.canonicalKey(it.title, it.artist.orEmpty())
        }

        val radioTracks = seedVideoIds(currentTrack, allTracks, limit = 1).flatMap { vid ->
            runCatching { repository.innerTubeClient.getWatchPlaylist(vid, limit = 12) }.getOrDefault(emptyList())
        }
        val queries = CatalogRecommendationEngine.buildQuickPickQueries(currentTrack, topArtists)
        val searchCandidates = collectDistinctTracks(queries, limit = 24)

        val combined = CatalogRecommendationEngine.interleaveChannels(
            listOf(
                CatalogRecommendationEngine.sanitizeDiscoveryTracks(radioTracks),
                CatalogRecommendationEngine.sanitizeDiscoveryTracks(searchCandidates)
            )
        ).sortedByDescending {
            CatalogRecommendationEngine.scoreCandidate(it, preferredArtists, ownedKeys)
        }
        return CatalogRecommendationEngine.diversify(
            tracks = combined,
            maxPerArtist = 2,
            limit = 6
        )
    }

    private suspend fun fetchTrendingTracks(): List<CatalogTrack> {
        val queries = CatalogRecommendationEngine.buildTrendingQueries()
        val candidates = collectDistinctTracks(queries, limit = 40)
        val scored = CatalogRecommendationEngine.sanitizeDiscoveryTracks(candidates)
            .sortedByDescending { CatalogRecommendationEngine.scoreCandidate(it) }
        return CatalogRecommendationEngine.diversify(
            tracks = scored,
            maxPerArtist = 2,
            limit = 10
        )
    }

    private suspend fun loadJustForYou(reset: Boolean, currentTrack: MusicTrack?) {
        if (musicSandboxed) return
        val allTracks = runCatching { musicRepository.allTracks.first() }.getOrDefault(emptyList())
        val topArtists = CatalogRecommendationEngine.extractTopArtists(allTracks, currentTrack, limit = 6)
        val preferredArtists = topArtists.mapTo(HashSet()) { CatalogRecommendationEngine.normalizeArtist(it) }
        val ownedKeys = allTracks.mapTo(HashSet()) {
            CatalogRecommendationEngine.canonicalKey(it.title, it.artist.orEmpty())
        }

        if (reset) {
            recommendationCycle++
            recommendationPage = null
            recommendationQueryIndex = 0
            recommendationQueries = buildRecommendationQueries(currentTrack, recommendationCycle)
            val title = buildRecommendationTitle(currentTrack)
            _uiState.update {
                it.copy(
                    justForYou = emptyList(),
                    isLoadingRecommendations = true,
                    isLoadingMoreRecommendations = false,
                    recommendationTitle = title
                )
            }
        } else {
            _uiState.update { it.copy(isLoadingMoreRecommendations = true) }
        }

        val existingUrls = _uiState.value.justForYou.mapTo(mutableSetOf()) { it.sourceUrl }
        val seenSet = if (reset) seenDiscoveryUrls.toSet() else emptySet()

        val appended: List<CatalogTrack> = if (reset) {
            // Pull multiple distinct channels in parallel so page 1 is genuinely diverse & accurate.
            coroutineScope {
                val radioIds = seedVideoIds(currentTrack, allTracks, limit = 2)
                val radioDeferred = radioIds.map { vid ->
                    async {
                        networkSemaphore.withPermit {
                            runCatching { repository.innerTubeClient.getWatchPlaylist(vid, limit = 15) }
                                .getOrDefault(emptyList())
                        }
                    }
                }
                val querySlice = recommendationQueries.take(3)
                val queryDeferred = querySlice.map { q ->
                    async {
                        networkSemaphore.withPermit {
                            runCatching { repository.search(q).first }.getOrDefault(emptyList())
                        }
                    }
                }
                val radioChannels = radioDeferred.awaitAll().map {
                    CatalogRecommendationEngine.sanitizeDiscoveryTracks(it)
                        .sortedByDescending { t -> CatalogRecommendationEngine.scoreCandidate(t, preferredArtists, ownedKeys) }
                }
                val queryChannels = queryDeferred.awaitAll().map {
                    CatalogRecommendationEngine.sanitizeDiscoveryTracks(it)
                        .sortedByDescending { t -> CatalogRecommendationEngine.scoreCandidate(t, preferredArtists, ownedKeys) }
                }
                recommendationQueryIndex = querySlice.size.coerceAtMost(recommendationQueries.size)
                val interleaved = CatalogRecommendationEngine.interleaveChannels(radioChannels + queryChannels)
                val fresh = interleaved.filterNot { it.sourceUrl in existingUrls || it.sourceUrl in seenSet }
                    .ifEmpty { interleaved.filterNot { it.sourceUrl in existingUrls } }
                CatalogRecommendationEngine.diversify(fresh, maxPerArtist = 2, limit = 20)
            }
        } else {
            var attempts = 0
            var result = emptyList<CatalogTrack>()
            val maxAttempts = 3
            while (attempts < recommendationQueries.size.coerceAtMost(maxAttempts) && result.isEmpty()) {
                if (recommendationQueries.isEmpty()) {
                    recommendationQueries = buildRecommendationQueries(currentTrack, recommendationCycle)
                }
                val query = recommendationQueries.getOrElse(recommendationQueryIndex) { "discover new music official audio" }
                try {
                    val (tracks, page) = repository.search(query, recommendationPage)
                    val fresh = sanitizeTracks(tracks)
                        .filterNot { existingUrls.contains(it.sourceUrl) }
                        .sortedByDescending { CatalogRecommendationEngine.scoreCandidate(it, preferredArtists, ownedKeys) }
                    if (fresh.isNotEmpty()) {
                        result = CatalogRecommendationEngine.diversify(fresh, maxPerArtist = 2, limit = 16)
                        recommendationPage = page
                    } else if (page != null) {
                        recommendationPage = page
                        attempts++
                    } else {
                        recommendationPage = null
                        recommendationQueryIndex = (recommendationQueryIndex + 1) % recommendationQueries.size.coerceAtLeast(1)
                        attempts++
                    }
                } catch (t: Throwable) {
                    android.util.Log.e("CatalogVM", "Recommendation query failed: $query - ${t.message}")
                    recommendationPage = null
                    recommendationQueryIndex = (recommendationQueryIndex + 1) % recommendationQueries.size.coerceAtLeast(1)
                    attempts++
                    delay(400)
                }
            }
            result
        }

        // Remember shown URLs across refreshes so pull-to-refresh yields fresh tracks.
        appended.forEach { t ->
            seenDiscoveryUrls.addLast(t.sourceUrl)
            while (seenDiscoveryUrls.size > maxSeenDiscoveryUrls) seenDiscoveryUrls.removeFirst()
        }

        if (appended.isEmpty() && !reset) {
            recommendationCycle++
            recommendationPage = null
            recommendationQueryIndex = 0
            recommendationQueries = buildRecommendationQueries(currentTrack, recommendationCycle)
        }

        _uiState.update { state ->
            state.copy(
                justForYou = (state.justForYou + appended).distinctBy { it.sourceUrl },
                isLoadingRecommendations = false,
                isLoadingMoreRecommendations = false,
                // Recommended For You is always infinite-scrollable across cycling queries.
                canLoadMore = true
            )
        }
    }

    private fun seedVideoIds(currentTrack: MusicTrack?, allTracks: List<MusicTrack>, limit: Int): List<String> {
        val candidates = buildList {
            currentTrack?.sourceUrl?.let { add(it) }
            allTracks
                .filter { it.deletedAtMs == 0L && !it.sourceUrl.isNullOrBlank() }
                .sortedByDescending { it.totalListenMs + (if (it.isFavorite) 600_000L else 0L) + it.lastPlayed / 1_000_000L }
                .forEach { it.sourceUrl?.let(::add) }
        }
        return candidates.mapNotNull { OfflineCatalogMatcher.extractYoutubeVideoId(it) }
            .distinct()
            .take(limit)
    }

    private suspend fun collectDistinctTracks(queries: List<String>, limit: Int): List<CatalogTrack> = coroutineScope {
        // Controlled concurrency using a Semaphore to prevent crashes and bot detection
        val jobs = queries.distinct().take(12).map { query ->
            async {
                networkSemaphore.withPermit {
                    try {
                        repository.search(query).first
                    } catch (t: Throwable) {
                        android.util.Log.e("CatalogVM", "Parallel search failed for $query: ${t.message}")
                        emptyList<CatalogTrack>()
                    }
                }
            }
        }

        val results = jobs.awaitAll()
        val collected = LinkedHashMap<String, CatalogTrack>()
        
        results.forEach { tracks ->
            sanitizeTracks(tracks).forEach { track ->
                if (collected.size < limit) {
                    collected.putIfAbsent(track.sourceUrl, track)
                }
            }
        }
        
        collected.values.toList()
    }

    private fun sanitizeTracks(tracks: List<CatalogTrack>): List<CatalogTrack> =
        CatalogRecommendationEngine.sanitizeDiscoveryTracks(tracks)

    private fun rotateTracks(candidates: List<CatalogTrack>, desired: Int, seedOffset: Int): List<CatalogTrack> {
        if (candidates.size <= desired) return candidates
        val start = seedOffset.mod(candidates.size)
        return List(desired) { index -> candidates[(start + index) % candidates.size] }
    }

    private suspend fun buildRecommendationQueries(currentTrack: MusicTrack?, cycle: Int): List<String> {
        val allTracks = musicRepository.allTracks.first()
        val userSearches = appDatabase.catalogSearchDao().getAllSearchesSync()
        val searchSeeds = userSearches.sortedByDescending { it.timestamp }.take(12).map { it.query }
        val relatedArtists = if (currentTrack?.sourceUrl != null) {
            val videoId = OfflineCatalogMatcher.extractYoutubeVideoId(currentTrack.sourceUrl)
                ?: currentTrack.sourceUrl.substringAfter("v=").substringBefore("&")
            runCatching { repository.innerTubeClient.getRelatedArtists(videoId) }.getOrDefault(emptyList())
        } else emptyList()
        return CatalogRecommendationEngine.buildRecommendationQueries(
            currentTrack = currentTrack,
            allTracks = allTracks,
            searchSeeds = searchSeeds,
            relatedArtists = relatedArtists,
            cycle = cycle
        )
    }

    private suspend fun buildRecommendationTitle(currentTrack: MusicTrack?): String {
        val allTracks = musicRepository.allTracks.first()
        return CatalogRecommendationEngine.buildRecommendationTitle(currentTrack, allTracks)
    }

    private fun cleanSeedTitle(title: String): String {
        return title
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("official|audio|video|lyrics|visualizer", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
