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

import com.frerox.toolz.data.catalog.innertube.InnerTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The extraction engine powering the Music Catalog tab.
 * Uses NewPipeExtractor to search YouTube, resolve audio-only streams,
 * and fetch timed captions for LRC sync.
 *
 * STRICT CONSTRAINT: Never initializes video decoders. All stream resolution
 * is filtered to audio-only codecs (M4A/Opus).
 */
@Singleton
class CatalogRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    val innerTubeClient: InnerTubeClient
) {
    class StreamResolutionException(message: String, val causeType: String? = null) : Exception(message)
    private var isInitialized = false

    private val youtubeService: YoutubeService
        get() {
            initNewPipe()
            return ServiceList.YouTube as YoutubeService
        }

    private fun initNewPipe() {
        if (isInitialized) return
        try {
            // Localization can affect redirects. Standardizing on US/English.
            NewPipe.init(OkHttpDownloader(okHttpClient), Localization.DEFAULT, ContentCountry.DEFAULT)
            isInitialized = true
        } catch (_: Exception) { 
            isInitialized = true
        }
    }

    init {
        initNewPipe()
    }

    /**
     * Search YouTube for tracks matching the query.
     * Returns a pair of (results, nextPage token for pagination).
     */
    suspend fun search(
        query: String,
        page: Page? = null
    ): Pair<List<CatalogTrack>, Page?> = withContext(Dispatchers.IO) {
        try {
            // High-speed InnerTube search first
            val continuation = if (page is InnerTubePage) page.continuation else null
            val (tracks, nextToken) = innerTubeClient.search(query, continuation)
            
            if (tracks.isNotEmpty()) {
                val nextP = nextToken?.let { InnerTubePage(it) }
                return@withContext tracks to nextP
            }

            // Fallback to NewPipe if InnerTube is empty (rare)
            performInternalSearch(query, page, useMusicFilter = true)
        } catch (e: Exception) {
            val isParsingError = e.message?.contains("HTML") == true || 
                                e.message?.contains("JSON") == true ||
                                e.message?.contains("regex", ignoreCase = true) == true ||
                                e.message?.contains("group", ignoreCase = true) == true

            if (isParsingError) {
                android.util.Log.w("CatalogRepo", "Filtered search failed, falling back to broad search: $query")
                try {
                    // Fallback to broad search (which uses main YouTube instead of YouTube Music)
                    performInternalSearch(query, null, useMusicFilter = false)
                } catch (e2: Exception) {
                    android.util.Log.e("CatalogRepo", "Search failed completely for query \"$query\": ${e2.message}")
                    throw e2
                }
            } else {
                android.util.Log.e("CatalogRepo", "Network error during search for \"$query\": ${e.message}")
                throw e
            }
        }
    }

    private class InnerTubePage(val continuation: String) : Page(continuation)

    private fun performInternalSearch(
        query: String,
        page: Page?,
        useMusicFilter: Boolean
    ): Pair<List<CatalogTrack>, Page?> {
        val contentFilters = if (useMusicFilter) listOf("music_songs") else emptyList()
        val sortFilter = ""

        return if (page == null) {
            val searchInfo = SearchInfo.getInfo(
                youtubeService,
                youtubeService.searchQHFactory.fromQuery(
                    query,
                    contentFilters,
                    sortFilter
                )
            )
            val tracks = searchInfo.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toCatalogTrack() }
            
            Pair(tracks, searchInfo.nextPage)
        } else {
            val moreItems = SearchInfo.getMoreItems(
                youtubeService,
                youtubeService.searchQHFactory.fromQuery(
                    query,
                    contentFilters,
                    sortFilter
                ),
                page
            )
            val tracks = moreItems.items
                .filterIsInstance<StreamInfoItem>()
                .map { it.toCatalogTrack() }
            Pair(tracks, moreItems.nextPage)
        }
    }

    /**
     * Fetch trending/kiosk content as a fallback discovery mechanism.
     * Modified to use search with "music_songs" filter to ensure only songs are shown.
     */
    suspend fun getTrending(
        page: Page? = null
    ): Pair<List<CatalogTrack>, Page?> = withContext(Dispatchers.IO) {
        // We use search instead of kiosk to strictly enforce the "music_songs" filter
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        search("trending music $year", page)
    }

    /**
     * Resolve the audio-only stream URL for a given YouTube video URL.
     *
     * @param quality "AUTO" (default, highest), "HIGH", "MEDIUM", or "LOW"
     * @param excludeUrls URLs that already failed (e.g. HTTP 403 on ExoPlayer) so retries rotate candidates.
     */
    suspend fun resolveAudioStream(
        sourceUrl: String,
        quality: String = "AUTO",
        excludeUrls: Set<String> = emptySet()
    ): String = withContext(Dispatchers.IO) {
        val candidates = resolveAudioStreamCandidates(sourceUrl, quality)
        val match = candidates.firstOrNull { it.url !in excludeUrls } ?: candidates.firstOrNull()
        match?.url ?: throw StreamResolutionException(
            "No playable streams found for this content",
            "UNPLAYABLE"
        )
    }

    /**
     * Resolves ranked, deduplicated audio-only stream candidates combining
     * NewPipeExtractor (deciphered signatureCipher + n-param) and multi-client
     * InnerTube (`ANDROID_MUSIC` -> `ANDROID` -> `IOS`).
     *
     * Preserves each candidate's MIME type, bitrate, and matching User-Agent so
     * downloaders can try fallback URLs + UAs immediately on HTTP 403 without
     * re-scraping YouTube.
     */
    suspend fun resolveAudioStreamCandidates(
        sourceUrl: String,
        quality: String = "AUTO",
        preferredFormat: String? = null
    ): List<InnerTubeClient.ResolvedAudioStream> = withContext(Dispatchers.IO) {
        val videoId = sourceUrl.substringAfter("v=", "")
            .substringBefore("&")
            .ifBlank { sourceUrl.substringAfterLast("/", "").substringBefore("?") }
        val cleanUrl = if (sourceUrl.startsWith("http")) sourceUrl else "https://www.youtube.com/watch?v=$videoId"

        val startTime = System.currentTimeMillis()
        var lastNpError: Throwable? = null
        val seenUrls = LinkedHashSet<String>()
        val candidates = mutableListOf<InnerTubeClient.ResolvedAudioStream>()
        val normalizedFormat = preferredFormat?.lowercase()?.takeIf { it in setOf("m4a", "opus", "webm") }
        val androidYtUa = "com.google.android.youtube/21.03.36 (Linux; U; Android 15; en_US) gzip"

        fun addCandidate(candidate: InnerTubeClient.ResolvedAudioStream) {
            if (candidate.url.isNotBlank() && seenUrls.add(candidate.url)) {
                candidates.add(candidate)
            }
        }

        try {
            // Step 1: Prefer NewPipeExtractor first (deciphers signatureCipher + n-param).
            runCatching {
                val streamInfo = StreamInfo.getInfo(youtubeService, cleanUrl)
                val audioStreams = streamInfo.audioStreams.orEmpty()
                android.util.Log.d("CatalogRepo", "Extractor found ${audioStreams.size} audio streams for $cleanUrl")

                val filtered = audioStreams
                    .filter { stream ->
                        val format = stream.getFormat() ?: return@filter true
                        val name = format.name.lowercase()
                        name.contains("m4a") ||
                            name.contains("mp4a") ||
                            name.contains("webma") ||
                            name.contains("opus") ||
                            name.contains("webm")
                    }
                    .ifEmpty { audioStreams }

                val ordered = sortNewPipeAudioStreams(filtered, quality, normalizedFormat)
                for (stream in ordered) {
                    val url = stream.content ?: continue
                    val mime = stream.getFormat()?.mimeType ?: stream.getFormat()?.name
                    addCandidate(
                        InnerTubeClient.ResolvedAudioStream(
                            url = url,
                            mimeType = mime,
                            bitrate = (stream.averageBitrate.takeIf { it > 0 } ?: 0) * 1000L,
                            clientName = "NEWPIPE",
                            userAgent = androidYtUa
                        )
                    )
                }

                // Only include low-res muxed fallback if no audio-only streams were extracted.
                if (candidates.isEmpty()) {
                    streamInfo.videoStreams
                        ?.sortedBy { it.resolution.replace("p", "").toIntOrNull() ?: Int.MAX_VALUE }
                        ?.firstOrNull()
                        ?.content
                        ?.let { fallbackUrl ->
                            addCandidate(
                                InnerTubeClient.ResolvedAudioStream(
                                    url = fallbackUrl,
                                    mimeType = "video/mp4",
                                    bitrate = 0L,
                                    clientName = "NEWPIPE_MUXED",
                                    userAgent = androidYtUa
                                )
                            )
                        }
                }
            }.onFailure { err ->
                lastNpError = err
                android.util.Log.w("CatalogRepo", "NewPipe extraction failed for $videoId: ${err.message}")
            }

            if (candidates.isNotEmpty()) {
                android.util.Log.d("CatalogRepo", "Resolved ${candidates.size} NewPipe candidate(s) in ${System.currentTimeMillis() - startTime}ms")
            }

            // Step 2: Always append InnerTube multi-client candidates as fast 403/EOF fallbacks
            // (and primary source when NewPipe fails).
            val innerTubeStreams = runCatching {
                innerTubeClient.resolveAudioStreams(videoId, quality)
            }.getOrDefault(emptyList())
            val sortedInnerTube = if (normalizedFormat != null) {
                innerTubeStreams.sortedByDescending { formatMatches(it.mimeType, normalizedFormat) }
            } else innerTubeStreams
            sortedInnerTube.forEach(::addCandidate)

            // Step 3: If both failed, one quick retry of NewPipe handles cold cipher / transient resets.
            if (candidates.isEmpty()) {
                kotlinx.coroutines.delay(250L)
                runCatching {
                    val streamInfo = StreamInfo.getInfo(youtubeService, cleanUrl)
                    val retryOrdered = sortNewPipeAudioStreams(
                        streamInfo.audioStreams.orEmpty(),
                        quality,
                        normalizedFormat
                    )
                    retryOrdered.forEach { stream ->
                        val url = stream.content ?: return@forEach
                        addCandidate(
                            InnerTubeClient.ResolvedAudioStream(
                                url = url,
                                mimeType = stream.getFormat()?.mimeType ?: stream.getFormat()?.name,
                                bitrate = (stream.averageBitrate.takeIf { it > 0 } ?: 0) * 1000L,
                                clientName = "NEWPIPE_RETRY",
                                userAgent = androidYtUa
                            )
                        )
                    }
                    if (candidates.isEmpty()) {
                        streamInfo.videoStreams?.firstOrNull()?.content?.let { fallbackUrl ->
                            addCandidate(
                                InnerTubeClient.ResolvedAudioStream(
                                    url = fallbackUrl,
                                    mimeType = "video/mp4",
                                    bitrate = 0L,
                                    clientName = "NEWPIPE_RETRY_MUXED",
                                    userAgent = androidYtUa
                                )
                            )
                        }
                    }
                }.onFailure { err ->
                    lastNpError = err
                }
            }

            if (candidates.isNotEmpty()) {
                return@withContext candidates
            }

            val detail = lastNpError?.message ?: "No playable streams found for this content"
            val errorType = when {
                detail.contains("403") -> "FORBIDDEN"
                detail.contains("429") -> "TOO_MANY_REQUESTS"
                detail.contains("Age restricted", true) -> "AGE_RESTRICTED"
                detail.contains("Region", true) -> "REGION_RESTRICTED"
                lastNpError != null -> "NETWORK_ERROR"
                else -> "UNPLAYABLE"
            }
            throw StreamResolutionException(detail, errorType)
        } catch (e: CancellationException) {
            throw e
        } catch (e: StreamResolutionException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Unknown resolution error"
            android.util.Log.e("CatalogRepo", "resolveAudioStreamCandidates failed: $msg")

            val errorType = when {
                msg.contains("403") -> "FORBIDDEN"
                msg.contains("429") -> "TOO_MANY_REQUESTS"
                msg.contains("Age restricted") -> "AGE_RESTRICTED"
                msg.contains("Region") -> "REGION_RESTRICTED"
                else -> "NETWORK_ERROR"
            }
            throw StreamResolutionException(msg, errorType)
        }
    }

    private fun sortNewPipeAudioStreams(
        streams: List<AudioStream>,
        quality: String,
        preferredFormat: String?
    ): List<AudioStream> {
        val byQuality = when (quality.uppercase()) {
            "LOW" -> compareBy<AudioStream> { it.averageBitrate.takeIf { b -> b > 0 } ?: Int.MAX_VALUE }
            "MEDIUM" -> compareBy<AudioStream> { kotlin.math.abs((it.averageBitrate.takeIf { b -> b > 0 } ?: 128) - 128) }
            else -> compareByDescending<AudioStream> { it.averageBitrate }
        }
        return if (preferredFormat != null) {
            streams.sortedWith(
                compareByDescending<AudioStream> {
                    formatMatches(it.getFormat()?.mimeType ?: it.getFormat()?.name, preferredFormat)
                }.then(byQuality)
            )
        } else {
            streams.sortedWith(byQuality)
        }
    }

    private fun formatMatches(mimeOrName: String?, targetFormat: String): Boolean {
        val m = mimeOrName.orEmpty().lowercase()
        return when (targetFormat) {
            "m4a" -> m.contains("m4a") || m.contains("mp4a") || m.contains("mp4")
            "opus" -> m.contains("opus") || m.contains("webma")
            "webm" -> m.contains("webm")
            else -> false
        }
    }

    /**
     * HD video+audio pair for on-device merge (true 720p/1080p H264 with audio).
     * NewPipe FIRST (it deciphers signatureCipher + n-param internally, so its
     * DASH urls actually download), InnerTube adaptive second. Cap at 1080p:
     * higher VP9/AV1 needs re-encode and is skipped on purpose.
     */
    data class HdVideoPair(val videoUrl: String, val audioUrl: String, val height: Int)

    suspend fun resolveHdVideoPair(sourceUrl: String, maxHeight: Int = 1080): HdVideoPair? =
        withContext(Dispatchers.IO) {
            val videoId = sourceUrl.substringAfter("v=", "")
                .substringBefore("&")
                .ifBlank { sourceUrl.substringAfterLast("/", "").substringBefore("?") }
            // Cap scope: 1080p H264. A 4K ask still resolves the best <=1080p
            // H264 pair instead of a VP9/AV1 file that would need re-encode.
            val ceiling = minOf(maxHeight, 1080)

            // 1) NewPipe videoOnly + audio (deciphered, downloads reliably)
            try {
                val cleanUrl = if (sourceUrl.startsWith("http")) sourceUrl else "https://www.youtube.com/watch?v=$videoId"
                val streamInfo = StreamInfo.getInfo(youtubeService, cleanUrl)
                fun npHeight(res: String?): Int {
                    if (res == null) return 0
                    val wxh = Regex("(\\d+)x(\\d+)").find(res)
                    if (wxh != null) return wxh.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                    return Regex("(\\d{3,4})").find(res)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                }
                // Prefer H264/mp4 (muxes with -c:v copy); VP9/AV1 only if no H264
                // reaches a useful height.
                val inScope = streamInfo.videoOnlyStreams
                    ?.filter { npHeight(it.resolution) in 1..ceiling } ?: emptyList()
                val h264 = inScope.filter {
                    val fmt = it.format?.name?.lowercase() ?: ""
                    fmt.contains("m4v") || fmt.contains("mp4") || fmt.contains("avc")
                }.sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> { npHeight(it.resolution) }
                        .thenByDescending { it.bitrate },
                )
                val fallback = inScope.sortedWith(
                    compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> { npHeight(it.resolution) }
                        .thenByDescending { it.bitrate },
                )
                val videoOnly = h264.firstOrNull() ?: fallback.firstOrNull()
                val audio = streamInfo.audioStreams?.sortedByDescending { it.averageBitrate }?.firstOrNull()
                if (videoOnly?.content != null && audio?.content != null) {
                    val h = npHeight(videoOnly.resolution)
                    android.util.Log.i("CatalogRepo", "HD pair via NewPipe ${h}p (${videoOnly.resolution} ${videoOnly.format?.name}) for $videoId (h264=${h264.size} total=${inScope.size})")
                    return@withContext HdVideoPair(videoOnly.content, audio.content, h)
                } else {
                    android.util.Log.w("CatalogRepo", "NewPipe HD pair empty for $videoId (videoOnly=${streamInfo.videoOnlyStreams?.size} audio=${streamInfo.audioStreams?.size} inScope=${inScope.size})")
                }
            } catch (e: Exception) {
                android.util.Log.w("CatalogRepo", "NewPipe HD pair failed: ${e.message}")
            }

            // 2) InnerTube adaptive (fastest, no page scrape) — best effort when
            // NewPipe scrape fails. Uses fresh multi-client player above.
            try {
                val adaptive = innerTubeClient.resolveAdaptivePair(videoId, ceiling)
                if (adaptive != null) {
                    android.util.Log.i("CatalogRepo", "HD pair via InnerTube ${adaptive.height}p for $videoId")
                    return@withContext HdVideoPair(adaptive.videoUrl, adaptive.audioUrl, adaptive.height)
                }
            } catch (e: Exception) {
                android.util.Log.w("CatalogRepo", "InnerTube HD pair failed: ${e.message}")
            }
            null
        }

    /**
     * Available video heights for quality sheets — ONLY real, currently playable
     * heights (muxed + adaptive with direct urls). Returns empty when the probe
     * fails (offline / InnerTube disabled / page scrape failed) so callers can
     * show an "unknown, offer full ladder if-available" state instead of lying.
     * Previously this injected a fake classic ladder, which made has1080 always
     * true and let 1080p/720p presets silently save 360p files.
     */
    suspend fun availableVideoHeights(sourceUrl: String): List<Int> = withContext(Dispatchers.IO) {
        val videoId = sourceUrl.substringAfter("v=", "")
            .substringBefore("&")
            .ifBlank { sourceUrl.substringAfterLast("/", "").substringBefore("?") }
        val heights = mutableSetOf<Int>()
        try {
            heights += innerTubeClient.listMuxedHeights(videoId)
        } catch (_: Exception) {}
        // Always union with NewPipe (deciphered DASH): InnerTube alone is often
        // cipher-only and reports just [360], hiding real 720p/1080p that
        // resolveHdVideoPair() can actually mux. Union fixes the visible cap.
        try {
            val cleanUrl = if (sourceUrl.startsWith("http")) sourceUrl else "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(youtubeService, cleanUrl)
            streamInfo.videoStreams?.mapNotNullTo(heights) { parseStreamHeight(it.resolution) }
            streamInfo.videoOnlyStreams?.mapNotNullTo(heights) { parseStreamHeight(it.resolution) }
        } catch (e: Exception) {
            android.util.Log.w("CatalogRepo", "availableVideoHeights NewPipe probe failed: ${e.message}")
        }
        heights.distinct().sorted()
    }

    companion object {
        /** Parses "720p", "720p60", "1280x720" → 720. Returns null when unparseable. */
        fun parseStreamHeight(resolution: String?): Int? {
            if (resolution == null) return null
            val wxh = Regex("(\\d+)x(\\d+)").find(resolution)
            if (wxh != null) return wxh.groupValues.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 }
            return Regex("(\\d{3,4})").find(resolution)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
        }
    }

    /**
     * Resolves a direct playable and downloadable video stream URL (MP4) for a YouTube video.
     * Uses InnerTube first, then falls back to NewPipeExtractor muxed/video streams.
     *
     * Returns the url WITH its real height so callers can reject a silent
     * downgrade (e.g. 1080p requested but only 360p muxed exists).
     */
    data class VideoStream(val url: String, val height: Int, val hasAudio: Boolean = true)

    suspend fun resolveVideoStream(sourceUrl: String, maxHeight: Int = 720): VideoStream? = withContext(Dispatchers.IO) {
        val videoId = sourceUrl.substringAfter("v=", "")
            .substringBefore("&")
            .ifBlank { sourceUrl.substringAfterLast("/", "") }

        try {
            // Step 1: Try InnerTube resolution first (fastest)
            val innerTubeMuxed = innerTubeClient.resolveVideoStream(videoId, maxHeight)
            if (innerTubeMuxed != null) {
                android.util.Log.i("CatalogRepo", "Resolved video stream via InnerTube ${innerTubeMuxed.height}p (ceiling ${maxHeight}p) for $videoId")
                return@withContext VideoStream(innerTubeMuxed.url, innerTubeMuxed.height)
            }

            // Step 2: Fallback to NewPipeExtractor
            val cleanUrl = if (sourceUrl.startsWith("http")) sourceUrl else "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(youtubeService, cleanUrl)

            // Prefer muxed streams (video + audio in one stream, e.g. 720p or 360p MP4).
            // NOTE: YouTube progressive rarely exceeds 360p now — callers must check
            // .height against the request and prefer DASH merge / yt-dlp for HD.
            val muxed = streamInfo.videoStreams
            if (!muxed.isNullOrEmpty()) {
                val matched = muxed
                    .filter { stream ->
                        val res = parseStreamHeight(stream.resolution) ?: 0
                        res in 1..maxHeight
                    }
                    .maxByOrNull { parseStreamHeight(it.resolution) ?: 0 }
                    // Do NOT fall back to a *higher* stream than requested (would waste
                    // bandwidth and mislabel); only fall back to the smallest playable
                    // when everything exceeds the ceiling for very low requests.
                    ?: muxed.minByOrNull { parseStreamHeight(it.resolution) ?: Int.MAX_VALUE }
                        ?.takeIf { (parseStreamHeight(it.resolution) ?: Int.MAX_VALUE) > maxHeight && maxHeight < 360 }

                if (matched?.content != null) {
                    val h = parseStreamHeight(matched.resolution) ?: 0
                    android.util.Log.i("CatalogRepo", "Resolved muxed video stream via NewPipe (${matched.resolution}) for $videoId")
                    return@withContext VideoStream(matched.content, h)
                }
            }

            // Fallback to videoOnlyStreams (silent — no audio; worker should merge,
            // only used for inline playback where ExoPlayer handles DASH separately).
            val videoOnly = streamInfo.videoOnlyStreams
            if (!videoOnly.isNullOrEmpty()) {
                val matched = videoOnly
                    .filter { (parseStreamHeight(it.resolution) ?: 0) in 1..maxHeight }
                    .maxByOrNull { parseStreamHeight(it.resolution) ?: 0 }
                    ?: videoOnly.firstOrNull()
                if (matched?.content != null) {
                    val h = parseStreamHeight(matched.resolution) ?: 0
                    android.util.Log.w("CatalogRepo", "Falling back to SILENT video-only ${h}p for $videoId (no audio)")
                    return@withContext VideoStream(matched.content, h, hasAudio = false)
                }
            }
            null
        } catch (e: Exception) {
            android.util.Log.w("CatalogRepo", "resolveVideoStream failed for $videoId: ${e.message}")
            null
        }
    }

    /**
     * Fetch timed captions (subtitles) from a YouTube video and convert to LRC format.
     * Returns null if no captions are available.
     */
    suspend fun fetchCaptions(sourceUrl: String): String? = withContext(Dispatchers.IO) {
        try {
            val streamInfo = StreamInfo.getInfo(youtubeService, sourceUrl)
            val subtitles = streamInfo.subtitles

            // Prefer auto-generated English captions, then any available
            val subtitle = subtitles.firstOrNull { 
                it.languageTag?.startsWith("en") == true 
            } ?: subtitles.firstOrNull()

            if (subtitle != null) {
                val subtitleUrl = subtitle.content
                // Download the VTT content
                val request = Request.Builder().url(subtitleUrl).build()
                val response = okHttpClient.newCall(request).execute()
                val vttContent = response.body?.string()
                response.close()

                if (vttContent != null) {
                    CaptionConverter.convertToLrc(vttContent)
                } else null
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Download the audio stream to a specified file and report progress.
     */
    suspend fun downloadAudioStream(
        streamUrl: String,
        outputFile: java.io.File,
        onProgress: suspend (Float) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        // Same client-UA rule as YtVideoMerge: Android UA first, desktop fallback.
        val uas = listOf(
            "com.google.android.youtube/21.03.36 (Linux; U; Android 15; en_US) gzip",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36",
        )
        var lastCode = -1
        for (ua in uas) {
        try {
            val request = Request.Builder()
                .url(streamUrl)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/")
                .build()
            val response = okHttpClient.newCall(request).execute()
            
            if (!response.isSuccessful) {
                lastCode = response.code
                response.close()
                android.util.Log.w("CatalogRepo", "downloadAudioStream http=$lastCode ua=${ua.take(24)}")
                continue
            }
            
            val body = response.body
            if (body == null) {
                response.close()
                return@withContext false
            }
            
            val contentLength = body.contentLength()
            val inputStream = body.byteStream()
            val outputStream = java.io.FileOutputStream(outputFile)
            
            val buffer = ByteArray(8 * 1024)
            var bytesRead: Int
            var totalBytesRead = 0L
            
            var lastProgressTime = 0L
            var syntheticProgress = 0.02f
            withContext(Dispatchers.Main) {
                onProgress(syntheticProgress)
            }
            
            inputStream.use { input ->
                outputStream.use { output ->
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead
                        
                        val currentTime = System.currentTimeMillis()
                        if (currentTime - lastProgressTime > 200 || totalBytesRead == contentLength) {
                            lastProgressTime = currentTime
                            val progress = if (contentLength > 0) {
                                totalBytesRead.toFloat() / contentLength.toFloat()
                            } else {
                                syntheticProgress = (syntheticProgress + 0.015f).coerceAtMost(0.9f)
                                syntheticProgress
                            }
                            withContext(Dispatchers.Main) {
                                onProgress(progress)
                            }
                        }
                    }
                }
            }
            response.close()
            withContext(Dispatchers.Main) {
                onProgress(1f)
            }
            return@withContext true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("CatalogRepo", "downloadAudioStream failed ua=${ua.take(24)}: ${e.message}")
            continue
        }
        }
        if (outputFile.exists()) outputFile.delete()
        android.util.Log.w("CatalogRepo", "downloadAudioStream all UA attempts failed lastHttp=$lastCode")
        false
    }

    /**
     * Map a NewPipe StreamInfoItem to our lightweight CatalogTrack model.
     */
    private fun StreamInfoItem.toCatalogTrack(): CatalogTrack {
        val videoId = url.substringAfter("v=", "")
            .substringBefore("&")
            .ifBlank { url.substringAfterLast("/", "") }
            .ifBlank { url.hashCode().toString() }

        val bestThumb = thumbnails.maxByOrNull { it.width * it.height }
        var thumbUrl = bestThumb?.url ?: ""
        
        // Try to get higher quality YouTube thumbnail if possible
        if (thumbUrl.contains("hqdefault.jpg")) {
            thumbUrl = thumbUrl.replace("hqdefault.jpg", "maxresdefault.jpg")
        } else if (thumbUrl.contains("vi/")) {
            thumbUrl = "https://img.youtube.com/vi/$videoId/maxresdefault.jpg"
        }

        return CatalogTrack(
            id = videoId,
            title = name ?: "Unknown",
            artist = uploaderName ?: "Unknown Artist",
            thumbnailUrl = thumbUrl,
            streamUrl = null, // Resolved lazily
            duration = duration * 1000L, // NewPipe returns seconds, we use millis
            sourceUrl = url ?: ""
        )
    }

    /**
     * Lightweight OkHttp-based Downloader implementation for NewPipe.
     */
    private class OkHttpDownloader(
        private val client: OkHttpClient
    ) : Downloader() {

        override fun execute(request: org.schabi.newpipe.extractor.downloader.Request): Response {
            val url = request.url()
            val builder = Request.Builder()
                .url(url)
                .method(
                    request.httpMethod(),
                    if (request.dataToSend() != null) {
                        okhttp3.RequestBody.create(null, request.dataToSend()!!)
                    } else null
                )

            // Use a standard browser User-Agent for better compatibility with extractor 0.26.4
            builder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36")
            builder.header("Accept-Language", "en-US,en;q=0.9")
            builder.header("Origin", "https://www.youtube.com")
            builder.header("Referer", "https://www.youtube.com/")
            
            // Minimal essential cookies
            builder.header("Cookie", "SOCS=CAI+ish")

            // Add headers from NewPipe, but avoid duplicates with our safety headers
            request.headers().forEach { (key, values) ->
                values.forEach { value ->
                    val k = key.lowercase()
                    if (k == "user-agent" || k == "cookie" || k == "origin" || k == "referer") return@forEach
                    builder.addHeader(key, value)
                }
            }

            val response = client.newCall(builder.build()).execute()
            return response.use { resp ->
                val bodyString = resp.body?.string()
                val responseHeaders = mutableMapOf<String, MutableList<String>>()
                for (name in resp.headers.names()) {
                    responseHeaders[name] = resp.headers.values(name).toMutableList()
                }
                Response(
                    resp.code,
                    resp.message,
                    responseHeaders,
                    bodyString,
                    resp.request.url.toString()
                )
            }
        }
    }
}
