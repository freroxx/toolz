/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.media.controllers

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import com.frerox.toolz.data.catalog.CatalogRepository
import com.frerox.toolz.data.catalog.CatalogTrack
import com.frerox.toolz.data.music.MusicRepository
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.PlaybackConstants
import com.frerox.toolz.data.music.PreviousTrackAction
import com.frerox.toolz.data.music.toMediaItem
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.MusicEventLog
import com.frerox.toolz.service.MusicFocusState
import com.frerox.toolz.service.MusicPlayerService
import com.frerox.toolz.ui.screens.media.MusicUiState
import com.frerox.toolz.util.VibrationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns playback transport: playTrack, executePlay, playUri, playCatalogTracks,
 * enqueueCatalogTrack, togglePlayPause, play/pause, skipNext/Prev, seekTo,
 * onSliderChange, fadeVolume, setPlaybackSpeed. Owns progress polling.
 */
class PlaybackTransport(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<MusicUiState>,
    private val player: ExoPlayer,
    private val controllerProvider: () -> MediaController?,
    private val repository: MusicRepository,
    private val catalogRepository: CatalogRepository,
    private val settingsRepository: SettingsRepository,
    private val context: Context,
    private val vibrationManager: VibrationManager,
    private val queueManager: QueueManager,
    private val onStartService: () -> Unit
) {
    private val _playbackPosition = MutableStateFlow(0L)
    val playbackPosition: StateFlow<Long> = _playbackPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _sliderPosition = MutableStateFlow<Long?>(null)
    val sliderPosition: StateFlow<Long?> = _sliderPosition.asStateFlow()

    private var progressJob: Job? = null
    private var fadeJob: Job? = null

    private fun hapticClick() { if (!uiState.value.isKaraokeActive) vibrationManager.vibrateClick() }
    private fun hapticSuccess() { if (!uiState.value.isKaraokeActive) vibrationManager.vibrateSuccess() }

    private fun playerOrController(): Player = controllerProvider() ?: player

    // ── Slider ───────────────────────────────────────────────────────────────

    fun onSliderChange(position: Long) { _sliderPosition.value = position }

    fun onSliderChangeFinished() {
        _sliderPosition.value?.let { pos ->
            val p: Player = playerOrController()
            p.seekTo(pos)
            uiState.update { it.copy(playbackPosition = pos) }
            _playbackPosition.value = pos
            hapticClick()
        }
        _sliderPosition.value = null
    }

    // ── Progress polling ───────────────────────────────────────────────────

    fun startProgressUpdate() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                if (_sliderPosition.value == null) {
                    val p: Player = playerOrController()
                    val pos = p.currentPosition.coerceAtLeast(0)
                    _playbackPosition.value = pos

                    val dur = p.duration
                    if (uiState.value.isKaraokeActive && dur > 0 && pos >= dur - 800 && p.isPlaying) {
                        p.pause()
                    }
                }
                val isSynced = uiState.value.currentTrack?.aiLyrics?.contains("[0") == true
                val interval = when {
                    uiState.value.performanceMode -> 500L
                    uiState.value.fastSeeking || isSynced || uiState.value.isKaraokeActive -> 16L
                    else -> 100L
                }
                delay(interval)
            }
        }
    }

    fun stopProgressUpdate() {
        progressJob?.cancel()
    }

    fun updateDuration(value: Long) {
        _duration.value = value
    }

    fun updatePlaybackPosition(value: Long) {
        _playbackPosition.value = value
    }

    // ── Fade ───────────────────────────────────────────────────────────────

    fun fadeVolume(toVolume: Float, duration: Long, onEnd: () -> Unit = {}) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val startVolume = player.volume
            val steps = 15
            val interval = duration / steps
            val delta = (toVolume - startVolume) / steps
            for (i in 1..steps) {
                delay(interval)
                player.volume = (startVolume + delta * i).coerceIn(0f, 1f)
            }
            player.volume = toVolume
            onEnd()
        }
    }

    // ── Playback controls ─────────────────────────────────────────────────

    fun playTrack(track: MusicTrack, tracks: List<MusicTrack> = uiState.value.tracks) {
        onStartService()
        hapticClick()
        // Permission revoked (auto-revoke after inactivity): don't feed dead
        // content:// URIs that instantly error + look "blocked". The screen's
        // permission gate explains the fix.
        if (!repository.hasAudioPermission() && !track.uri.startsWith("http")) {
            uiState.update { it.copy(isResolvingCatalog = false, playbackError = "NO_PERMISSION", playbackErrorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION) }
            android.util.Log.w("MusicPlayerVM", "playTrack blocked: no audio permission")
            return
        }
        scope.launch {
            if (track.path == null && track.sourceUrl != null && !track.uri.startsWith("content://") && !track.uri.startsWith("file://")) {
                uiState.update { it.copy(isResolvingCatalog = true) }
                try {
                    val quality = settingsRepository.catalogStreamQuality.first()
                    val resolvedUrl = withContext(Dispatchers.IO) {
                        catalogRepository.resolveAudioStream(track.sourceUrl, quality)
                    }
                    val resolvedTrack = track.copy(uri = resolvedUrl)
                    val resolvedTracks = tracks.map { if (it.uri == track.uri) resolvedTrack else it }
                    executePlay(resolvedTrack, resolvedTracks)
                } catch (e: Exception) {
                    uiState.update { it.copy(isResolvingCatalog = false) }
                } finally {
                    uiState.update { it.copy(isResolvingCatalog = false) }
                }
            } else {
                executePlay(track, tracks)
            }
        }
    }

    private suspend fun executePlay(track: MusicTrack, tracks: List<MusicTrack>) {
        scope.launch(Dispatchers.Default) {
            // P0-01 fix: if tracks is empty (library not yet loaded), ensure at least the clicked track is played
            val effectiveTracks = if (tracks.isEmpty() || tracks.none { it.uri == track.uri }) {
                listOf(track)
            } else {
                tracks
            }
            if (effectiveTracks.isEmpty()) {
                android.util.Log.w("MusicPlayerVM", "executePlay: nothing to play")
                return@launch
            }
            val trackUris = effectiveTracks.map { it.uri }
            val isSameQueue = trackUris == queueManager.currentQueueUris && trackUris.isNotEmpty()
            val mediaItems = effectiveTracks.map { t -> t.toMediaItem() }
            if (mediaItems.isEmpty()) {
                android.util.Log.w("MusicPlayerVM", "executePlay: no media items built")
                return@launch
            }
            val startIndex = effectiveTracks.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
                .coerceIn(0, mediaItems.size - 1)

            withContext(Dispatchers.Main) {
                val p: Player = playerOrController()
                uiState.update { it.copy(isKaraokeActive = false) }
                runCatching {
                    if (isSameQueue && p.mediaItemCount == mediaItems.size) {
                        val idx = trackUris.indexOf(track.uri)
                        if (idx in 0 until p.mediaItemCount) {
                            p.seekTo(idx, 0L)
                            p.prepare()
                            p.play()
                            return@withContext
                        }
                    }
                    p.stop()
                    p.setMediaItems(mediaItems, startIndex, 0L)
                    p.prepare()
                    p.play()
                }.onFailure {
                    android.util.Log.e("MusicPlayerVM", "executePlay failed", it)
                }
            }
        }
    }

    fun playUri(
        uri: Uri,
        title: String? = null,
        artist: String? = null,
        thumbUrl: String? = null,
        sourceUrl: String? = null
    ) {
        onStartService()
        hapticClick()
        scope.launch {
            var displayTitle = title ?: "External Audio"
            if (title == null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx != -1 && cursor.moveToFirst()) displayTitle = cursor.getString(idx)
                        }
                    }
                }
            }

            val metaBuilder = MediaMetadata.Builder()
                .setTitle(displayTitle).setDisplayTitle(displayTitle)
                .setArtist(artist ?: "Unknown Artist")
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).setIsPlayable(true)
            thumbUrl?.let { metaBuilder.setArtworkUri(Uri.parse(it)) }
            sourceUrl?.let {
                metaBuilder.setExtras(android.os.Bundle().apply { putString("source_url", it) })
            }

            val item = MediaItem.Builder()
                .setMediaId(uri.toString()).setUri(uri)
                .setMediaMetadata(metaBuilder.build()).build()

            withContext(Dispatchers.Main) {
                val p: Player = playerOrController()
                uiState.update { it.copy(isKaraokeActive = false) }
                runCatching {
                    p.stop()
                    p.setMediaItem(item)
                    p.prepare()
                    p.play()
                }.onFailure {
                    android.util.Log.e("MusicPlayerVM", "playUri failed for $uri", it)
                }
            }
        }
    }

    fun addToQueue(track: MusicTrack) {
        val p: Player = playerOrController()
        p.addMediaItem(track.toMediaItem())
        hapticClick()
    }

    fun playNext(track: MusicTrack) {
        val p: Player = playerOrController()
        val nextIndex = if (p.mediaItemCount > 0) p.currentMediaItemIndex + 1 else 0
        p.addMediaItem(nextIndex, track.toMediaItem())
        hapticClick()
    }

    fun playCatalogTracks(tracks: List<CatalogTrack>, startIndex: Int = 0) {
        onStartService()
        hapticClick()
        if (tracks.isEmpty()) return
        scope.launch {
            uiState.update { it.copy(isResolvingCatalog = true) }
            try {
                val quality = settingsRepository.catalogStreamQuality.first()
                val items = tracks.map { track ->
                    val localTrack = withContext(Dispatchers.IO) {
                        repository.getTrackBySourceUrl(track.sourceUrl)?.takeIf { it.deletedAtMs == 0L }
                    }
                    val playableUri = if (localTrack != null && localTrack.uri.isNotBlank()) {
                        localTrack.uri
                    } else {
                        track.sourceUrl
                    }

                    val meta = MediaMetadata.Builder()
                        .setTitle(track.title).setArtist(track.artist)
                        .setAlbumTitle("YouTube Catalog").setDisplayTitle(track.title)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).setIsPlayable(true)
                        .setArtworkUri(track.thumbnailUrl?.toUri())
                        .setExtras(android.os.Bundle().apply {
                            putString("source_url", track.sourceUrl)
                            putBoolean("is_catalog", true)
                        }).build()

                    MediaItem.Builder()
                        .setMediaId(track.sourceUrl).setUri(playableUri.toUri())
                        .setMediaMetadata(meta).build()
                }
                if (items.isEmpty()) {
                    android.util.Log.w("MusicPlayerVM", "playCatalogTracks: no items")
                    return@launch
                }
                val safeIndex = startIndex.coerceIn(0, items.size - 1)

                // Resolve the tapped track to a direct stream BEFORE setMediaItems
                // so the first play() has a playable URL immediately. Without this
                // the player errors on the watch URL before the service's lazy
                // resolve lands, error-skips the queue, and no notification shows.
                val resolvedItems = items.toMutableList()
                runCatching {
                    val startTrack = tracks[safeIndex]
                    val startLocal = withContext(Dispatchers.IO) {
                        repository.getTrackBySourceUrl(startTrack.sourceUrl)?.takeIf { it.deletedAtMs == 0L }
                    }
                    if (startLocal == null || startLocal.uri.isBlank()) {
                        val streamUrl = withContext(Dispatchers.IO) {
                            catalogRepository.resolveAudioStream(startTrack.sourceUrl, quality)
                        }
                        if (streamUrl.isNotBlank()) {
                            resolvedItems[safeIndex] = resolvedItems[safeIndex].buildUpon()
                                .setUri(streamUrl.toUri())
                                .build()
                        }
                    }
                }.onFailure {
                    android.util.Log.w("MusicPlayerVM", "playCatalogTracks: start-track resolve failed, lazy resolve will retry", it)
                }

                withContext(Dispatchers.Main) {
                    val p: Player = playerOrController()
                    runCatching {
                        p.stop()
                        p.setMediaItems(resolvedItems, safeIndex, 0L)
                        p.prepare()
                        p.play()
                    }.onFailure {
                        android.util.Log.e("MusicPlayerVM", "playCatalogTracks failed", it)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("MusicPlayerVM", "playCatalogTracks failed", e)
            } finally {
                uiState.update { it.copy(isResolvingCatalog = false) }
            }
        }
    }

    fun addToQueue(track: CatalogTrack) {
        val p: Player = playerOrController()
        p.addMediaItem(track.toMediaItem())
        hapticClick()
    }

    fun playNext(track: CatalogTrack) {
        val p: Player = playerOrController()
        val idx = if (p.mediaItemCount > 0) p.currentMediaItemIndex + 1 else 0
        p.addMediaItem(idx, track.toMediaItem())
        hapticClick()
    }

    fun setResolvingCatalog(resolving: Boolean) {
        uiState.update { it.copy(isResolvingCatalog = resolving) }
    }

    fun enqueueCatalogTrack(track: CatalogTrack, playNext: Boolean) {
        scope.launch {
            val localTrack = withContext(Dispatchers.IO) {
                repository.getTrackBySourceUrl(track.sourceUrl)?.takeIf { it.deletedAtMs == 0L }
            }
            val item = if (localTrack != null && localTrack.uri.isNotBlank()) {
                localTrack.toMediaItem()
            } else {
                track.toMediaItem()
            }
            withContext(Dispatchers.Main) {
                val p: Player = playerOrController()
                if (playNext) {
                    val idx = if (p.mediaItemCount > 0) p.currentMediaItemIndex + 1 else 0
                    p.addMediaItem(idx, item)
                } else {
                    p.addMediaItem(item)
                }
                if (!p.isPlaying && !p.playWhenReady) p.prepare()
                hapticClick()
            }
        }
    }

    fun playPlaylist(tracks: List<MusicTrack>, shuffle: Boolean) {
        val p: Player = playerOrController()
        if (tracks.isEmpty()) return
        if (shuffle) {
            p.shuffleModeEnabled = true
            uiState.update { it.copy(isShuffleOn = true) }
            // play random track from list
            val random = tracks.random()
            playTrack(random, tracks)
        } else {
            p.shuffleModeEnabled = false
            uiState.update { it.copy(isShuffleOn = false) }
            playTrack(tracks.first(), tracks)
        }
        hapticSuccess()
    }

    fun togglePlayPause() {
        onStartService()
        val p: Player = playerOrController()
        MusicEventLog.add("ui", "togglePlayPause playing=${p.isPlaying} items=${p.mediaItemCount}")
        runCatching {
            if (p.mediaItemCount == 0) {
                // Empty after process death: rebuild from the visible library so
                // the button never looks dead. Prefer the last current track.
                // If permission is gone the cached tracks are stale content://
                // URIs — don't rebuild a dead queue, surface NO_PERMISSION.
                if (!repository.hasAudioPermission()) {
                    uiState.update { it.copy(playbackError = "NO_PERMISSION", playbackErrorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION) }
                    android.util.Log.w("MusicPlayerVM", "togglePlayPause: no audio permission, not rebuilding queue")
                    return@runCatching
                }
                val tracks = uiState.value.tracks
                if (tracks.isNotEmpty()) {
                    val anchor = uiState.value.currentTrack?.let { cur ->
                        tracks.indexOfFirst { it.uri == cur.uri }.coerceAtLeast(0)
                    } ?: 0
                    val safeAnchor = anchor.coerceIn(0, tracks.size - 1)
                    p.setMediaItems(tracks.map { it.toMediaItem() }, safeAnchor, 0L)
                    p.prepare()
                    p.play()
                    hapticClick()
                    return@runCatching
                }
            }
            if (p.isPlaying) p.pause() else p.play()
        }.onFailure {
            android.util.Log.e("MusicPlayerVM", "togglePlayPause failed", it)
        }
        hapticClick()
    }

    fun play() {
        onStartService()
        val p: Player = playerOrController()
        MusicEventLog.add("ui", "play playing=${p.isPlaying} items=${p.mediaItemCount}")
        runCatching {
            if (p.mediaItemCount == 0) {
                if (!repository.hasAudioPermission()) {
                    uiState.update { it.copy(playbackError = "NO_PERMISSION", playbackErrorCode = androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION) }
                    android.util.Log.w("MusicPlayerVM", "play: no audio permission, not rebuilding queue")
                    return@runCatching
                }
                val tracks = uiState.value.tracks
                if (tracks.isNotEmpty()) {
                    val anchor = uiState.value.currentTrack?.let { cur ->
                        tracks.indexOfFirst { it.uri == cur.uri }.coerceAtLeast(0)
                    } ?: 0
                    p.setMediaItems(tracks.map { it.toMediaItem() }, anchor.coerceIn(0, tracks.size - 1), 0L)
                    p.prepare()
                } else {
                    return@runCatching
                }
            }
            if (!p.isPlaying) {
                p.volume = 0f
                p.play()
                if (!uiState.value.isMutedByAi) {
                    // Duck-aware: never fade back to full volume while the
                    // service is ducked — that silently un-ducked playback.
                    fadeVolume(if (MusicFocusState.isDucking) MusicPlayerService.DUCK_VOLUME else 1f, 100)
                } else {
                    p.volume = 0f
                }
            }
        }.onFailure {
            android.util.Log.e("MusicPlayerVM", "play failed", it)
        }
        hapticClick()
    }

    fun pause() {
        val p: Player = playerOrController()
        MusicEventLog.add("ui", "pause playing=${p.isPlaying}")
        if (p.isPlaying) {
            p.pause()
            if (!uiState.value.isMutedByAi) {
                fadeVolume(0f, 80) {
                    p.volume = if (MusicFocusState.isDucking) MusicPlayerService.DUCK_VOLUME else 1f
                }
            }
        }
        hapticClick()
    }

    fun stop() {
        val p: Player = playerOrController()
        p.stop(); p.clearMediaItems()
        uiState.update { it.copy(currentTrack = null, isPlaying = false, isKaraokeActive = false, playbackPosition = 0L, duration = 0L, isResolvingCatalog = false) }
        _playbackPosition.value = 0L; _duration.value = 0L
        hapticClick()
    }

    fun seekTo(position: Long) {
        val p: Player = playerOrController()
        p.seekTo(position)
        uiState.update { it.copy(playbackPosition = position) }
        _playbackPosition.value = position
        hapticClick()
    }

    fun setVolume(volume: Float) {
        fadeJob?.cancel()
        val p: Player = playerOrController()
        p.volume = volume
    }

    fun setMutedByAi(muted: Boolean) {
        uiState.update { it.copy(isMutedByAi = muted) }
        setVolume(if (muted) 0f else 1f)
    }

    fun skipNext() {
        val p: Player = playerOrController()
        val targetVol = if (!uiState.value.isMutedByAi) {
            if (MusicFocusState.isDucking) MusicPlayerService.DUCK_VOLUME else 1f
        } else 0f
        if (p.hasNextMediaItem()) p.seekToNext()
        else if (p.repeatMode == Player.REPEAT_MODE_ALL && p.mediaItemCount > 0) p.seekTo(0, 0)
        hapticClick()

        if (!uiState.value.isMutedByAi) {
            p.volume = 0f
            fadeVolume(targetVol, 120)
        } else {
            p.volume = 0f
        }
    }

    fun skipPrevious(): PreviousTrackAction {
        val p: Player = playerOrController()
        val action = PlaybackConstants.resolvePreviousAction(
            positionMs = p.currentPosition.coerceAtLeast(0L),
            hasPrevious = p.hasPreviousMediaItem(),
            repeatMode = p.repeatMode,
            mediaItemCount = p.mediaItemCount
        )
        when (action) {
            PreviousTrackAction.RESTART_CURRENT -> {
                p.seekTo(0L)
                _playbackPosition.value = 0L
                uiState.update { it.copy(playbackPosition = 0L) }
            }
            PreviousTrackAction.SKIP_PREVIOUS -> p.seekToPrevious()
            PreviousTrackAction.WRAP_TO_LAST -> p.seekTo(p.mediaItemCount - 1, 0L)
            PreviousTrackAction.NO_OP -> Unit
        }
        hapticClick()

        if (action != PreviousTrackAction.NO_OP && !uiState.value.isMutedByAi) {
            val targetVol = if (MusicFocusState.isDucking) MusicPlayerService.DUCK_VOLUME else 1f
            p.volume = 0f
            fadeVolume(targetVol, 120)
        } else if (uiState.value.isMutedByAi) {
            p.volume = 0f
        }
        return action
    }

    fun toggleShuffle() {
        val p: Player = playerOrController()
        val new = !p.shuffleModeEnabled
        p.shuffleModeEnabled = new
        uiState.update { it.copy(isShuffleOn = new) }
        if (new) hapticSuccess() else hapticClick()
    }

    fun toggleRepeat() {
        val p: Player = playerOrController()
        val new = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        p.repeatMode = new
        uiState.update { it.copy(repeatMode = new) }
        if (new != Player.REPEAT_MODE_OFF) hapticSuccess() else hapticClick()
    }

    /**
     * Direct repeat-mode set without haptics (for programmatic use, e.g. note
     * attachments that must loop the single track instead of the queue).
     */
    fun setRepeatMode(mode: Int) {
        val p: Player = playerOrController()
        if (p.repeatMode == mode) return
        p.repeatMode = mode
        uiState.update { it.copy(repeatMode = mode) }
    }

    fun setSortOrder(order: com.frerox.toolz.ui.screens.media.SortOrder) {
        uiState.update { it.copy(sortOrder = order) }
        scope.launch { settingsRepository.setMusicSortOrder(order.name) }
        hapticClick()
    }

    fun setPlaybackSpeed(speed: Float) {
        scope.launch {
            settingsRepository.setMusicPlaybackSpeed(speed)
            val p: Player = playerOrController()
            p.playbackParameters = PlaybackParameters(speed)
            uiState.update { it.copy(playbackSpeed = speed) }
            hapticClick()
        }
    }

    fun setCatalogStreamQuality(quality: String, onRefresh: (String) -> Unit) {
        scope.launch {
            settingsRepository.setCatalogStreamQuality(quality)
            uiState.update { it.copy(catalogStreamQuality = quality) }

            val currentTrack = uiState.value.currentTrack
            if (currentTrack != null && currentTrack.sourceUrl != null && currentTrack.path == null) {
                onRefresh(quality)
            } else {
                hapticClick()
            }
        }
    }

    fun refreshCurrentCatalogStream(
        track: MusicTrack,
        quality: String,
        getCurrentMediaItem: () -> MediaItem?
    ) {
        scope.launch {
            val sourceUrl = track.sourceUrl ?: return@launch
            val streamUrl = try {
                catalogRepository.resolveAudioStream(sourceUrl, quality)
            } catch (e: Exception) {
                hapticClick()
                return@launch
            }

            val p: Player = playerOrController()
            val index = p.currentMediaItemIndex
            if (index < 0) {
                hapticClick()
                return@launch
            }

            val wasPlaying = p.isPlaying
            val resumePosition = p.currentPosition.coerceAtLeast(0L)
            val metadata = getCurrentMediaItem()?.mediaMetadata ?: MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist ?: "Unknown Artist")
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setIsPlayable(true)
                .setArtworkUri(track.thumbnailUri?.toUri())
                .setExtras(android.os.Bundle().apply {
                    putString("source_url", sourceUrl)
                    putBoolean("is_catalog", true)
                })
                .build()

            val replacement = MediaItem.Builder()
                .setMediaId(streamUrl)
                .setUri(streamUrl.toUri())
                .setMediaMetadata(metadata)
                .build()

            withContext(Dispatchers.Main) {
                p.replaceMediaItem(index, replacement)
                p.prepare()
                p.seekTo(index, resumePosition)
                if (wasPlaying) p.play() else p.pause()
            }
            hapticClick()
        }
    }

    fun onCleared() {
        progressJob?.cancel()
        fadeJob?.cancel()
    }
}
