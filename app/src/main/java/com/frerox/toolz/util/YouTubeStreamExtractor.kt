/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */
package com.frerox.toolz.util

import android.content.Context
import com.frerox.toolz.data.catalog.CatalogEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts direct stream URL for YouTube videoId using CatalogRepository (InnerTube + NewPipeExtractor).
 * Returns direct MP4 streaming URL playable natively by ExoPlayer.
 */
/**
 * How a video will be played. A video-only stream must NEVER be played as a
 * single progressive item: it has no audio track, ExoPlayer renders it
 * silently, and no error fires to trigger a fallback. Playback plans are
 * therefore explicit: merged pair, muxed-with-audio stream, or WebView.
 */
sealed interface PlaybackPlan {
    data class Merged(val videoUrl: String, val audioUrl: String, val height: Int) : PlaybackPlan
    data class Muxed(val stream: com.frerox.toolz.data.catalog.CatalogRepository.VideoStream) : PlaybackPlan
    data object WebViewFallback : PlaybackPlan
}

object YouTubeStreamExtractor {

    /** Pure decision, unit-testable without network or Android. */
    internal fun planFor(
        pair: com.frerox.toolz.data.catalog.CatalogRepository.HdVideoPair?,
        muxed: com.frerox.toolz.data.catalog.CatalogRepository.VideoStream?,
    ): PlaybackPlan = when {
        pair != null -> PlaybackPlan.Merged(pair.videoUrl, pair.audioUrl, pair.height)
        muxed != null && muxed.hasAudio -> PlaybackPlan.Muxed(muxed)
        else -> PlaybackPlan.WebViewFallback
    }

    /**
     * Resolves a playable plan for [videoId]: HD pair first (for 480p+ asks,
     * merged video+audio), then a muxed stream that actually has audio.
     * Falls back to the WebView embed instead of ever playing silent video.
     */
    suspend fun extractPlaybackPlan(videoId: String, maxHeight: Int = 720, context: Context): PlaybackPlan =
        withContext(Dispatchers.IO) {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    CatalogEntryPoint::class.java
                )
                val repository = entryPoint.catalogRepository()
                val watchUrl = "https://www.youtube.com/watch?v=$videoId"
                val pair = if (maxHeight >= 480) {
                    runCatching { repository.resolveHdVideoPair(watchUrl, maxHeight) }.getOrNull()
                } else {
                    null
                }
                if (pair != null) {
                    return@withContext PlaybackPlan.Merged(pair.videoUrl, pair.audioUrl, pair.height)
                }
                val muxed = repository.resolveVideoStream(watchUrl, maxHeight)
                planFor(null, muxed)
            } catch (e: Exception) {
                android.util.Log.e("YouTubeExtractor", "playback plan failed for $videoId", e)
                PlaybackPlan.WebViewFallback
            }
        }
    suspend fun extractYouTubeStreamUrl(videoId: String, maxHeight: Int = 720, context: Context): String? = withContext(Dispatchers.IO) {
        try {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                CatalogEntryPoint::class.java
            )
            val repository = entryPoint.catalogRepository()
            repository.resolveVideoStream("https://www.youtube.com/watch?v=$videoId", maxHeight)?.url
        } catch (e: Exception) {
            android.util.Log.e("YouTubeExtractor", "extract failed for $videoId", e)
            null
        }
    }

    /** Same as above but also returns the real height for honest UI labels. */
    suspend fun extractYouTubeStream(videoId: String, maxHeight: Int = 720, context: Context): com.frerox.toolz.data.catalog.CatalogRepository.VideoStream? = withContext(Dispatchers.IO) {
        try {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                CatalogEntryPoint::class.java
            )
            entryPoint.catalogRepository().resolveVideoStream("https://www.youtube.com/watch?v=$videoId", maxHeight)
        } catch (e: Exception) {
            android.util.Log.e("YouTubeExtractor", "extract failed for $videoId", e)
            null
        }
    }
}
