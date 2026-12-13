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

package com.frerox.toolz.data.livingframes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.media.ExifInterface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.util.Log
import com.frerox.toolz.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class LivingFrameImportResult(
    val frame: LivingFrame,
    /** Something worth telling the user (single-frame GIF, skipped photos…). */
    val note: String? = null
)

data class VideoProbe(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Float = 0f,
    val hasAudio: Boolean = false,
    val fpsMilli: Int = 0
)

/** A quota/free-space failure must abort the import, not trigger a fallback decoder. */
private class LivingFrameStorageException(message: String) : IOException(message)

/**
 * Turns GIFs, video windows, photos and photo sets into stored WebP frames.
 *
 * Memory rule: frames are encoded and written one at a time. Holding every
 * source bitmap until the whole set was stored would need hundreds of
 * megabytes for a 30 s high-resolution clip and crash on low-end devices.
 * The import is staged in <id>.tmp and atomically published only after the
 * last frame is durable.
 *
 * Timing rule: the playback fps is always derived from (frames captured ÷
 * real duration covered), never assumed.
 */
@Singleton
class LivingFrameImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: LivingFramesRepository,
    private val codec: LivingFrameCodecExtractor
) {
    private val importLock = Mutex()

    // -- public API --------------------------------------------------------

    suspend fun probeVideo(uri: Uri): VideoProbe? = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: return@withContext probeViaExtractor(uri)
            if (dur <= 0) return@withContext probeViaExtractor(uri)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            // Native-rate cap priority: frame_count/duration AVERAGE first.
            // CAPTURE_FRAMERATE is the sensor's nominal/peak rate, which for
            // VFR phone video overstates the sustained container rate and
            // made the importer oversample (duplicate-filled slots, steppy
            // cadence) even though stored milli stayed duration-honest.
            val captureMilli = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()?.let { (it * 1000f).roundToInt() }?.takeIf { it > 0 } ?: 0
            val captureFps = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()?.takeIf { it > 0f } ?: 0f
            val frameCount = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                ?.toLongOrNull() ?: 0L
            val avgFps = if (frameCount > 1L && dur > 0L) {
                (frameCount * 1000f / dur).takeIf { it.isFinite() && it > 0f } ?: 0f
            } else {
                0f
            }
            var fps = if (avgFps > 0f) avgFps else captureFps
            val fpsMilli = if (avgFps > 0f) {
                (avgFps * 1000f).roundToInt().coerceIn(1, 240_000)
            } else {
                captureMilli
            }
            var hasAudio = false
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("video/") && fps <= 0f && fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        // Float first: integer reads truncate NTSC rates
                        // (29.97 -> 29) where the muxer stored a float.
                        fps = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse { runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrDefault(0f) }
                    } else if (mime.startsWith("audio/")) {
                        hasAudio = true
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { extractor.release() }
            }
            // Container dimensions are the coded frame; a 90°/270° matrix
            // swaps the displayed axes. Without this the clip sheet reports
            // a portrait clip as landscape and sizes the stored copy wrong.
            val swap = rotation % 180 != 0
            VideoProbe(
                durationMs = dur,
                width = if (swap) h else w,
                height = if (swap) w else h,
                fps = fps.coerceAtLeast(0f),
                hasAudio = hasAudio,
                // Fall back to the derived track/frame-count rate when the
                // container declares no capture framerate, so the importer's
                // native-rate cap still binds instead of oversampling.
                fpsMilli = if (fpsMilli > 0) fpsMilli else (fps * 1000f).roundToInt()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Retriever metadata is missing for some containers (MKV/WebM,
            // odd durations) that the codec can still decode fine; the
            // extractor's track format often carries the duration.
            probeViaExtractor(uri)
        } finally {
            runCatching { r.release() }
        }
    }

    /** Metadata-only probe via MediaExtractor, for containers the retriever reports nothing for. */
    private fun probeViaExtractor(uri: Uri): VideoProbe? {
        var extractor: MediaExtractor? = null
        return try {
            extractor = MediaExtractor().also { it.setDataSource(context, uri, null) }
            var durationMs = 0L
            var width = 0
            var height = 0
            var rotation = 0
            var fps = 0f
            var hasAudio = false
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = maxOf(durationMs, fmt.getLong(MediaFormat.KEY_DURATION) / 1000L)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH)) width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                    if (fmt.containsKey(MediaFormat.KEY_ROTATION)) {
                        rotation = fmt.getInteger(MediaFormat.KEY_ROTATION)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse { runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrDefault(0f) }
                    }
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                }
            }
            if (durationMs <= 0L) return null
            val swap = rotation % 180 != 0
            VideoProbe(
                durationMs = durationMs,
                width = if (swap) height else width,
                height = if (swap) width else height,
                fps = fps.coerceAtLeast(0f),
                hasAudio = hasAudio,
                fpsMilli = (fps * 1000f).roundToInt()
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor?.release() }
        }
    }

    suspend fun videoThumbnail(uri: Uri, atMs: Long, maxSide: Int = 480): Bitmap? =
        withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val rotation = r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                )?.toIntOrNull() ?: 0
                val rawW = r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                )?.toIntOrNull() ?: 0
                val rawH = r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                )?.toIntOrNull() ?: 0
                val portrait = displayPortrait(rawW, rawH, rotation)
                r.getFrameAtTime(
                    atMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )?.let { downscale(oriented(it, rotation, portrait), maxSide) }
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "Out of memory reading a video thumbnail", e)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                runCatching { r.release() }
            }
        }

    suspend fun importGif(
        uri: Uri,
        quality: LivingFrameQuality = LivingFrameQuality.DEFAULT,
        onProgress: (Float) -> Unit = {}
    ): LivingFrameImportResult = withContext(Dispatchers.IO) {
        importLock.withLock {
            repo.ensureLoaded()
            if (repo.isLoadFailed()) {
                throw IOException(context.getString(R.string.lw_library_failed))
            }
            val movie = decodeMovieToWriter(uri, quality, onProgress)
            if (movie != null) return@withLock finishAnimated(movie, onProgress, uri)

            val animated = decodeAnimatedImageToWriter(uri, quality, onProgress)
            if (animated != null) return@withLock finishAnimated(animated, onProgress, uri)

            val still = loadDownscaled(uri, quality.storedSide)
                ?: throw IllegalArgumentException(context.getString(R.string.lw_import_gif_failed))
            val writer = newWriter(
                maxFrames = LivingFramesRepository.MAX_FRAMES,
                quality = quality
            )
            try {
                writer.add(still)
                onProgress(1f)
                writer.finish(
                    name = context.getString(R.string.lw_import_name_photo),
                    type = LivingFrameType.PHOTO,
                    fps = 1,
                    sourceLabel = uri.toString(),
                    note = context.getString(R.string.lw_import_note_gif_single)
                )
            } catch (t: Throwable) {
                writer.abort()
                throw t
            }
        }
    }

    suspend fun importVideo(
        uri: Uri,
        startMs: Long,
        lengthMs: Long,
        quality: LivingFrameQuality = LivingFrameQuality.DEFAULT,
        targetFps: Int = 0,
        onProgress: (Float) -> Unit = {},
        includeAudio: Boolean = true
    ): LivingFrameImportResult {
        // Probe outside the lock: it is cheap metadata-only work and lets us
        // clamp a too-long start/length to the real clip.
        val probe = probeVideo(uri)
        return withContext(Dispatchers.IO) {
            importLock.withLock {
                repo.ensureLoaded()
                if (repo.isLoadFailed()) {
                    throw IOException(context.getString(R.string.lw_library_failed))
                }
                val duration = probe?.durationMs?.takeIf { it > 0L }
                // The window must never exceed the real clip: a 100 ms clip
                // requested at 200 ms fits in 100 ms, not a 150 ms floor.
                val len = if (duration != null) {
                    lengthMs.coerceIn(1L, LivingFramesRepository.MAX_CLIP_MS)
                        .coerceAtMost(duration)
                } else {
                    lengthMs.coerceIn(150L, LivingFramesRepository.MAX_CLIP_MS)
                }
                val start = if (duration != null) {
                    startMs.coerceIn(0L, (duration - len).coerceAtLeast(0L))
                } else {
                    startMs.coerceAtLeast(0L)
                }
                // Respect the user's rate (or native video fps when unspecified),
                // but never capture more frames than the library can store.
                // Work in milli-fps end to end: snapping the wanted rate to a
                // flipper step first (29.97→25) would quantize the slot count
                // and defeat the exact-rate capture stored at finish.
                val nativeMilli = probe?.fpsMilli?.takeIf { it > 0 }
                val wantedMilli = minOf(
                    (if (targetFps > 0) targetFps * 1000 else quality.maxCaptureFps * 1000).toLong(),
                    quality.maxCaptureFps * 1000L,
                    (nativeMilli ?: Int.MAX_VALUE).toLong(),
                    LivingFramesRepository.MAX_FRAMES * 1_000_000L / len.coerceAtLeast(1L)
                )
                val count = (len * wantedMilli / 1_000_000.0).roundToInt()
                    .coerceIn(2, LivingFramesRepository.MAX_FRAMES)
                if (probe != null && probe.width > 0 && probe.height > 0) {
                    val est = LivingFrameEstimate.bytes(probe.width, probe.height, quality, count)
                    val used = repo.usageBytes()
                    // +10% headroom over the estimate only: the estimate can
                // overshoot simple content by >2x, and the Writer/finish
                // checks enforce the real caps against landed bytes.
                if (used + est + est / 10 > LivingFramesRepository.MAX_STORE_BYTES) {
                        throw LivingFrameStorageException(
                            context.getString(
                                R.string.lw_storage_full_usage,
                                LivingFramesRepository.formatBytes(used),
                                LivingFramesRepository.formatBytes(
                                    LivingFramesRepository.MAX_STORE_BYTES
                                )
                            )
                        )
                    }
                }
                val hasAudio = probe?.hasAudio == true && includeAudio

                var lastError: Throwable? = null
                val recordError: (Throwable) -> Unit = { lastError = it }
                val fromCodec = videoAttempt(
                    uri, start, len, count, quality,
                    useCodec = true, hasAudio = hasAudio, onProgress = onProgress,
                    onError = recordError
                )
                if (fromCodec != null) return@withLock fromCodec
                val fallback = videoAttempt(
                    uri, start, len, count, quality,
                    useCodec = false, hasAudio = hasAudio, onProgress = onProgress,
                    onError = recordError
                )
                if (fallback != null) return@withLock fallback

                // Both decoders produced nothing. Our own localized strings
                // surface as-is; framework/technical text (codec names,
                // paths, native messages) is logged, never shown: the user
                // gets one clear sentence with next steps.
                val reason = lastError?.message?.takeIf { it.isNotBlank() }
                Log.w(TAG, "Video import failed after both decoders", lastError)
                val userReason = reason?.takeIf { !looksTechnical(it) }
                throw IllegalArgumentException(
                    userReason ?: context.getString(R.string.lw_import_failed_detail)
                )
            }
        }
    }

    suspend fun importPhoto(
        uri: Uri,
        quality: LivingFrameQuality = LivingFrameQuality.DEFAULT,
        onProgress: (Float) -> Unit = {}
    ): LivingFrameImportResult = withContext(Dispatchers.IO) {
        importLock.withLock {
            repo.ensureLoaded()
            if (repo.isLoadFailed()) {
                throw IOException(context.getString(R.string.lw_library_failed))
            }
            val bmp = loadDownscaled(uri, quality.photoSide)
                ?: throw IllegalArgumentException(context.getString(R.string.lw_import_image_failed))
            val writer = newWriter(maxFrames = 1, quality = quality)
            try {
                writer.add(bmp)
                onProgress(1f)
                writer.finish(
                    name = context.getString(R.string.lw_import_name_photo),
                    type = LivingFrameType.PHOTO,
                    fps = 1,
                    sourceLabel = uri.toString()
                )
            } catch (t: Throwable) {
                writer.abort()
                throw t
            }
        }
    }

    suspend fun importSlideshow(
        uris: List<Uri>,
        quality: LivingFrameQuality = LivingFrameQuality.DEFAULT,
        onProgress: (Float) -> Unit = {}
    ): LivingFrameImportResult = withContext(Dispatchers.IO) {
        importLock.withLock {
            repo.ensureLoaded()
            if (repo.isLoadFailed()) {
                throw IOException(context.getString(R.string.lw_library_failed))
            }
            val picked = uris.take(LivingFramesRepository.MAX_SLIDES)
            require(picked.isNotEmpty()) { context.getString(R.string.lw_import_photos_failed) }
            val writer = newWriter(
                maxFrames = LivingFramesRepository.MAX_SLIDES,
                quality = quality
            )
            var skipped = 0
            try {
                picked.forEachIndexed { i, uri ->
                    currentCoroutineContext().ensureActive()
                    val bmp = loadDownscaled(uri, quality.photoSide)
                    if (bmp == null) {
                        skipped++
                    } else {
                        writer.add(bmp)
                    }
                    onProgress((i + 1) / picked.size.toFloat())
                }
                require(writer.count > 0) { context.getString(R.string.lw_import_photos_failed) }
                onProgress(1f)
                val note = when {
                    uris.size > LivingFramesRepository.MAX_SLIDES ->
                        context.getString(
                            R.string.lw_import_note_slides_limit,
                            LivingFramesRepository.MAX_SLIDES
                        )
                    skipped > 0 -> context.resources.getQuantityString(
                        R.plurals.lw_skipped_photos,
                        skipped,
                        skipped
                    )
                    else -> null
                }
                writer.finish(
                    name = context.getString(R.string.lw_import_name_slideshow),
                    type = LivingFrameType.SLIDESHOW,
                    fps = 1,
                    sourceLabel = context.resources.getQuantityString(
                        R.plurals.lw_photos_count,
                        writer.count,
                        writer.count
                    ),
                    note = note
                )
            } catch (t: Throwable) {
                writer.abort()
                throw t
            }
        }
    }

    // -- GIF / animated image decoding ------------------------------------

    private suspend fun decodeMovieToWriter(
        uri: Uri,
        quality: LivingFrameQuality,
        onProgress: (Float) -> Unit
    ): Writer? {
        val writer = newWriter(
            maxFrames = LivingFramesRepository.MAX_FRAMES,
            quality = quality,
            trackMotion = true
        )
        try {
            context.contentResolver.openInputStream(uri)?.use { ins ->
                @Suppress("DEPRECATION")
                val movie = Movie.decodeStream(ins)
                if (movie == null) {
                    writer.abort()
                    return null
                }
                if (movie.width() <= 0 || movie.height() <= 0 || movie.duration() <= 0) {
                    writer.abort()
                    return null
                }
                val w = movie.width()
                val h = movie.height()
                val dur = movie.duration()
                writer.setDuration(dur.toLong())
                val side = quality.storedSide
                val scale = minOf(1f, side / maxOf(w, h).toFloat())
                val tw = (w * scale).roundToInt().coerceAtLeast(1)
                val th = (h * scale).roundToInt().coerceAtLeast(1)
                // GIF movies have unreliable per-frame timing, so 30 fps is
                // the practical ceiling; MAX_FRAMES still clamps long clips.
                // Pick down (not up) so a 40 s GIF stores 800 frames at 20 fps
                // and keeps its real duration instead of 960 frames clamped to
                // 900 and played back slightly fast.
                val fps = LivingFrameFps.atMost(
                    minOf(
                        30f,
                        quality.maxCaptureFps.toFloat(),
                        LivingFramesRepository.MAX_FRAMES * 1000f / dur
                    )
                )
                val count = (dur / 1000f * fps).roundToInt()
                    .coerceIn(2, LivingFramesRepository.MAX_FRAMES)
                for (i in 0 until count) {
                    currentCoroutineContext().ensureActive()
                    val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                    try {
                        movie.setTime((i.toLong() * dur / count).toInt())
                        val canvas = Canvas(bmp)
                        canvas.scale(tw / w.toFloat(), th / h.toFloat())
                        movie.draw(canvas, 0f, 0f)
                        if (isBlank(bmp)) {
                            bmp.recycle()
                        } else {
                            writer.add(bmp)
                        }
                    } catch (t: Throwable) {
                        if (!bmp.isRecycled) bmp.recycle()
                        throw t
                    }
                    onProgress((i + 1) / count.toFloat() * 0.6f)
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException || t is LivingFrameStorageException || t is OutOfMemoryError) {
                writer.abort()
                throw t
            }
            Log.w(TAG, "Movie decoder failed; trying ImageDecoder", t)
            writer.abort()
            return null
        }
        if (writer.count == 0) {
            writer.abort()
            return null
        }
        return writer
    }

    private suspend fun decodeAnimatedImageToWriter(
        uri: Uri,
        quality: LivingFrameQuality,
        onProgress: (Float) -> Unit
    ): Writer? {
        if (Build.VERSION.SDK_INT < 28) return null
        val writer = newWriter(
            maxFrames = LivingFramesRepository.MAX_FRAMES,
            quality = quality,
            trackMotion = true
        )
        var drawable: AnimatedImageDrawable? = null
        try {
            // AnimatedImageDrawable exposes no duration; learn the real loop
            // length from the container so a 10 s GIF is sampled over 10 s,
            // not squeezed into the old fixed three seconds.
            val sourceDurationMs = AnimatedImageDuration.readDurationMs(
                runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            )
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            val decoded = ImageDecoder.decodeDrawable(src)
            if (decoded !is AnimatedImageDrawable) {
                writer.abort()
                return null
            }
            drawable = decoded
            val w = decoded.intrinsicWidth.coerceAtLeast(1)
            val h = decoded.intrinsicHeight.coerceAtLeast(1)
            decoded.setBounds(0, 0, w, h)
            val side = quality.storedSide
            val scale = minOf(1f, side / maxOf(w, h).toFloat())
            val tw = (w * scale).roundToInt().coerceAtLeast(1)
            val th = (h * scale).roundToInt().coerceAtLeast(1)
            // Sample the real loop (clamped to 15 s) when the container
            // declares one; three seconds was the old blind default.
            // fps is at least 1 (LivingFrameFps.atMost floors at MIN).
            val samplingDurationMs = sourceDurationMs?.coerceIn(100L, 20_000L) ?: 3_000L
            val fps = LivingFrameFps.atMost(
                minOf(
                    30f,
                    quality.maxCaptureFps.toFloat(),
                    LivingFramesRepository.MAX_FRAMES * 1000f / samplingDurationMs
                )
            )
            val count = (samplingDurationMs / 1000f * fps).roundToInt()
                .coerceIn(2, LivingFramesRepository.MAX_FRAMES)
            // Keep the stored duration truthful to the frames that landed.
            writer.setDuration(count * 1000L / fps)
            if (sourceDurationMs != null && sourceDurationMs > 20_000L) {
                writer.finishNote = context.getString(
                    R.string.lw_import_note_animation_truncated,
                    20
                )
            }
            decoded.start()
            val startNanos = System.nanoTime()
            for (i in 0 until count) {
                currentCoroutineContext().ensureActive()
                val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(bmp)
                    canvas.scale(tw / w.toFloat(), th / h.toFloat())
                    decoded.draw(canvas)
                    if (isBlank(bmp)) {
                        bmp.recycle()
                    } else {
                        writer.add(bmp)
                    }
                } catch (t: Throwable) {
                    if (!bmp.isRecycled) bmp.recycle()
                    throw t
                }
                onProgress((i + 1) / count.toFloat() * 0.6f)
                val targetNanos = startNanos + (i + 1) * 1_000_000_000L / fps
                val remainingMs = ((targetNanos - System.nanoTime()) / 1_000_000L)
                    .coerceIn(0L, 5000L)
                delay(remainingMs)
            }
            if (writer.count == 0) {
                writer.abort()
                return null
            }
            return writer
        } catch (t: Throwable) {
            if (t is CancellationException || t is LivingFrameStorageException || t is OutOfMemoryError) {
                writer.abort()
                throw t
            }
            Log.w(TAG, "ImageDecoder animation failed", t)
            writer.abort()
            return null
        } finally {
            runCatching { drawable?.stop() }
        }
    }

    private suspend fun finishAnimated(
        writer: Writer,
        onProgress: (Float) -> Unit,
        uri: Uri
    ): LivingFrameImportResult {
        return try {
            onProgress(1f)
            // Fingerprints are ground truth the hashes can both miss
            // (gain-invariant dHash): encoded frames that differ move,
            // even when hash motion stayed silent.
            val moving = writer.count > 1 &&
                (writer.hasMotion || writer.distinctFrameFingerprints() > 1)
            if (!moving) {
                writer.finish(
                    name = context.getString(R.string.lw_import_name_photo),
                    type = LivingFrameType.PHOTO,
                    fps = 1,
                    sourceLabel = uri.toString(),
                    note = writer.finishNote ?: context.getString(
                        if (writer.count <= 1) R.string.lw_import_note_gif_single
                        else R.string.lw_import_note_image_still
                    )
                )
            } else {
                val fps = LivingFrameFps.snap(
                    writer.count * 1000f / writer.durationMs.coerceAtLeast(1L)
                )
                val milli = if (writer.durationMs > 0L) {
                    (writer.count * 1_000_000L / writer.durationMs).toInt()
                        .coerceIn(0, 120_000)
                } else {
                    0
                }
                writer.finish(
                    name = context.getString(R.string.lw_import_name_gif),
                    type = LivingFrameType.GIF,
                    fps = fps,
                    capturedFps = fps,
                    capturedFpsMilli = milli.toLong(),
                    sourceLabel = uri.toString(),
                    note = writer.finishNote
                )
            }
        } catch (t: Throwable) {
            writer.abort()
            throw t
        }
    }

    // -- video fallback ---------------------------------------------------

    /** True for framework/native exception text that must never reach the UI. */
    private fun looksTechnical(message: String): Boolean {
        if (message.length > 160) return true
        val markers = listOf(
            "android.", "java.", "Codec", "Decoder", "decoding", "Partial",
            "Frame conversion", "No video track", "No frames", "Staged",
            "presentationTimeUs", "MediaCodec", "MediaExtractor",
            "failed to connect", "resource failed", "src/", "ContentProvider",
            "not completed", "This job"
        )
        return markers.any { message.contains(it, ignoreCase = true) }
    }

    private suspend fun videoAttempt(
        uri: Uri,
        start: Long,
        len: Long,
        count: Int,
        quality: LivingFrameQuality,
        useCodec: Boolean,
        hasAudio: Boolean,
        onProgress: (Float) -> Unit,
        onError: (Throwable) -> Unit = {}
    ): LivingFrameImportResult? {
        val writer = newWriter(
            maxFrames = LivingFramesRepository.MAX_FRAMES,
            quality = quality,
            trackMotion = true
        )
        try {
            if (useCodec) {
                val extraction = codec.extractTo(
                    uri = uri,
                    startMs = start,
                    lengthMs = len,
                    count = count,
                    targetSide = quality.storedSide,
                    // The extractor may reuse one decoded frame for several
                    // playback slots; it owns the bitmap until all are encoded.
                    onFrame = { writer.add(it, takeOwnership = false) },
                    onProgress = { onProgress(it * 0.6f) }
                )
                // Accept a substantially-covered codec result ONLY when its
                // landed frames reach the window tail (its stored rate is
                // derived over the covered span — see Writer.noteSpan — but
                // a prefix-only decode still means the tail content is gone;
                // the retriever redo fills it honestly instead). Head
                // shortfall is covered by the span denominator in finish:
                // hold-fill makes head slots land as the first picture, so
                // spanFirst is 0 whenever anything landed.
                writer.noteSpan(
                    extraction.firstLandedTargetIndex,
                    extraction.lastLandedTargetIndex,
                    count
                )
                val slotUs = len * 1_000L / count.coerceAtLeast(1)
                val tailMissing = extraction.lastLandedTargetUs <
                    extraction.windowEndTargetUs - slotUs
                if (extraction.emitted < maxOf(1, count / 2) || tailMissing) {
                    throw IOException(
                        "Partial video decode: ${extraction.emitted} of $count frames, " +
                            "tailMissing=$tailMissing"
                    )
                }
            } else {
                // Retriever only runs after the codec pass failed, so map
                // it past the codec range: progress must never jump
                // backwards to 0 and read as a restart/hang.
                val span = retrieverToWriter(uri, start, len, count, quality, writer) {
                    onProgress(0.6f + it * 0.3f)
                }
                if (span.first >= 0) {
                    writer.noteSpan(span.first, span.second, count)
                }
            }
            // Motion never rejects a video import (finish() downgrades a
            // truly static window to a photo); here only the frame count.
            if (writer.count < 1) {
                onError(IOException(context.getString(R.string.lw_import_failed_detail)))
                writer.abort()
                return null
            }
            // Let finish() recompute the exact rate from the final landed
            // count (post-compaction), not the pre-encode admission count.
            writer.setDuration(len)
            val savedAudio = if (hasAudio) writer.extractAudio(uri, start, len) else false
            onProgress(1f)
            // Base the stored rate on what actually landed on disk. A codec
            // timeout or a missing retriever frame must not claim a higher
            // capture rate than the files contain, or playback would run fast.
            val actualFps = LivingFrameFps.snap(writer.count * 1000f / len.coerceAtLeast(1L))
            val milli = (writer.count * 1_000_000L / len.coerceAtLeast(1L)).toInt()
                .coerceIn(1, 120_000)
            return writer.finish(
                name = context.getString(R.string.lw_import_name_video),
                type = LivingFrameType.VIDEO,
                fps = actualFps,
                capturedFps = actualFps,
                capturedFpsMilli = milli.toLong(),
                sourceLabel = uri.toString(),
                hasAudio = savedAudio
            )
        } catch (t: Throwable) {
            writer.abort()
            if (t is CancellationException || t is LivingFrameStorageException) {
                throw t
            }
            // A codec-pass OOM (full-res conversion buffers) must not kill
            // the import: the retriever's scaled path needs far less RAM.
            // Only a retriever-pass OOM is terminal.
            if (t is OutOfMemoryError && !useCodec) {
                throw t
            }
            Log.w(TAG, "Video ${if (useCodec) "decoder" else "retriever"} failed", t)
            onError(t)
            return null
        }
    }

    private suspend fun retrieverToWriter(
        uri: Uri,
        startMs: Long,
        lengthMs: Long,
        count: Int,
        quality: LivingFrameQuality,
        writer: Writer,
        onProgress: (Float) -> Unit
    ): Pair<Int, Int> {
        // (firstLandedSlot, lastLandedSlot) for the span denominator:
        // the retriever historically accepted ANY coverage and the rate
        // was derived over the full window, stretching partial content
        // slow at 1.0x. The caller divides by the covered span instead.
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val rotation = r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull() ?: 0
            val rawW = r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: 0
            val rawH = r.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: 0
            val portrait = displayPortrait(rawW, rawH, rotation)
            val (tw, th) = if (Build.VERSION.SDK_INT >= 31 && rawW > 0 && rawH > 0) {
                if (rotation % 180 != 0) {
                    LivingFrameEstimate.storedSize(rawH, rawW, quality)
                } else {
                    LivingFrameEstimate.storedSize(rawW, rawH, quality)
                }
            } else {
                0 to 0
            }
            var loggedFrameFailure = false
            var firstLandedSlot = -1
            var lastLandedSlot = -1
            // Circuit breakers: once a retrieval method fails for this
            // source, retrying it per frame only multiplies seek-decodes
            // (up to 3 per frame). Remember and go straight to the method
            // that works on this device.
            // Exceptions and nulls mean different things: exceptions say
            // the METHOD is broken on this device (break after 3), nulls
            // usually say this timestamp is missing (break only after a
            // long streak, and re-probe periodically in case the early
            // frames were a corrupt intro GOP).
            var scaledExcStreak = 0
            var scaledNullStreak = 0
            var closestExcStreak = 0
            var closestNullStreak = 0
            for (i in 0 until count) {
                currentCoroutineContext().ensureActive()
                var wasScaled = false
                // Per-frame resilience: one undecodable timestamp (corrupt
                // GOP, scaled-frame rejection on this OEM) must skip that
                // frame, never abort the whole import.
                val bmp = try {
                    val tUs = (startMs + i * lengthMs / count) * 1000L
                    val reprobe = i % 60 == 59
                    val scaled = if (Build.VERSION.SDK_INT >= 31 && tw > 0 && th > 0 &&
                        scaledExcStreak < 3 && (scaledNullStreak < 10 || reprobe)
                    ) {
                        val res = runCatching {
                            r.getScaledFrameAtTime(
                                tUs, MediaMetadataRetriever.OPTION_CLOSEST, tw, th
                            )
                        }
                        res.onFailure { scaledExcStreak++ }
                        res.onSuccess {
                            if (it != null) {
                                wasScaled = true
                                scaledExcStreak = 0
                                scaledNullStreak = 0
                            } else {
                                scaledNullStreak++
                            }
                        }
                        res.getOrNull()
                    } else {
                        null
                    }
                    val closest = if (scaled == null && closestExcStreak < 3 &&
                        (closestNullStreak < 10 || reprobe)
                    ) {
                        val res = runCatching {
                            r.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        }
                        res.onFailure { closestExcStreak++ }
                        res.onSuccess {
                            if (it != null) {
                                closestExcStreak = 0
                                closestNullStreak = 0
                            } else {
                                closestNullStreak++
                            }
                        }
                        res.getOrNull()
                    } else {
                        null
                    }
                    scaled ?: closest ?: runCatching {
                        r.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }.getOrNull()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: OutOfMemoryError) {
                    Log.w(TAG, "Out of memory in video fallback", e)
                    throw e
                } catch (t: Throwable) {
                    if (!loggedFrameFailure) {
                        loggedFrameFailure = true
                        Log.w(TAG, "Skipping retriever frames after failure", t)
                    }
                    null
                }
                if (bmp != null) {
                    // Scaled frames come back display-oriented; rotating them
                    // again would double-apply 180° (oriented() cannot detect
                    // that case). Only unscaled frames need oriented(), and
                    // they get scaled first (coded orientation) so the
                    // full-resolution rotate pass runs on the small bitmap.
                    // downscale takes ownership of its input.
                    val d = try {
                        if (wasScaled) {
                            downscale(bmp, quality.storedSide)
                        } else {
                            downscale(bmp, quality.storedSide)?.let {
                                oriented(it, rotation, portrait)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        if (!loggedFrameFailure) {
                            loggedFrameFailure = true
                            Log.w(TAG, "Skipping retriever frame after scale failure", t)
                        }
                        null
                    }
                    if (d != null) {
                        writer.add(d)
                        if (firstLandedSlot < 0) firstLandedSlot = i
                        lastLandedSlot = i
                    }
                }
                onProgress((i + 1) / count.toFloat())
            }
            return firstLandedSlot to lastLandedSlot
        } finally {
            runCatching { r.release() }
        }
    }

    /**
     * Whether the *displayed* video is portrait. Coded dimensions are swapped
     * for 90°/270° matrix rotations.
     */
    private fun displayPortrait(width: Int, height: Int, rotation: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        return if (rotation % 180 != 0) width > height else height > width
    }

    /**
     * Applies the container rotation to a retriever frame. Some platform
     * versions already return display-oriented frames; for 90°/270° the
     * bitmap's aspect tells us whether another rotation would double it.
     * 180° cannot be detected from the aspect, so it is always applied.
     */
    private fun oriented(bitmap: Bitmap, rotation: Int, displayPortrait: Boolean): Bitmap {
        val normalized = ((rotation % 360) + 360) % 360
        if (normalized == 0) return bitmap
        if (normalized % 180 != 0) {
            val bitmapPortrait = bitmap.height > bitmap.width
            if (bitmapPortrait == displayPortrait) return bitmap
        }
        val rotated = try {
            Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height,
                Matrix().apply { postRotate(normalized.toFloat()) }, true
            )
        } catch (t: Throwable) {
            runCatching { bitmap.recycle() }
            throw t
        }
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    // -- writer ------------------------------------------------------------

    private fun newWriter(
        maxFrames: Int,
        quality: LivingFrameQuality,
        trackMotion: Boolean = false
    ): Writer = Writer(maxFrames, quality, trackMotion)

    private inner class Writer(
        private val maxFrames: Int,
        private val quality: LivingFrameQuality,
        private val trackMotion: Boolean
    ) {
        private val id = repo.newId()
        // Staging only: the live directory is created atomically on finish.
        private val dir: File = repo.stagingDir(id).apply { mkdirs() }

        init {
            repo.trackImport(id)
        }

        private var published = false
        var count: Int = 0
            private set
        var width: Int = 0
            private set
        var height: Int = 0
            private set
        var durationMs: Long = 0L
            private set
        fun setDuration(duration: Long) {
            durationMs = duration.coerceAtLeast(0L)
        }

        // Covered-span truth for the rate denominator (see finish): the
        // first/last intended slot indices that actually landed, out of
        // `spanTotalSlots` intended slots over `durationMs`. Unset (-1)
        // for paths that land contiguously (photo/GIF/slideshow).
        private var spanFirstSlot = -1
        private var spanLastSlot = -1
        private var spanTotalSlots = 0

        fun noteSpan(firstSlot: Int, lastSlot: Int, totalSlots: Int) {
            if (totalSlots > 0 && lastSlot >= firstSlot && firstSlot >= 0) {
                spanFirstSlot = firstSlot
                spanLastSlot = lastSlot
                spanTotalSlots = totalSlots
            }
        }
        private var totalBytes = 0L
        private var previousHash: Long? = null
        private var previousMean: Int? = null
        private var previousGrid: IntArray? = null
        private var anchorHash: Long? = null
        private var anchorMean: Int? = null
        private var anchorGrid: IntArray? = null

        /** FNV fingerprints of encoded frame files; distinct values prove motion. */
        private val frameFingerprints = ArrayList<Long>()

        /** Frames whose encode failed individually (import survives; finish compacts). */
        private val encodeFailures = java.util.concurrent.atomic.AtomicInteger(0)
        private var startUsedBytes = -1L
        /** Optional user-facing note carried into finish() (e.g. truncated loop). */
        var finishNote: String? = null
        var hasMotion: Boolean = false
            private set

        /** Distinct encoded-frame fingerprints; >1 proves the frames differ. */
        fun distinctFrameFingerprints(): Int =
            synchronized(frameFingerprints) { frameFingerprints.toSet().size }

        private val encodeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val encodePermits = Semaphore(
            Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        )
        private val encodeJobs = ArrayList<Deferred<Long>>()
        private val bytesLock = Any()

        /** Estimates of in-flight encodes, counted against quota at admission. */
        private var reservedBytes = 0L
        private var lastBitmapRef: Bitmap? = null
        private var lastFrameFile: File? = null

        suspend fun add(bitmap: Bitmap, takeOwnership: Boolean = true) {
            try {
                currentCoroutineContext().ensureActive()
                // Prune finished-success jobs so the failure scan below is
                // not O(n) per frame over thousands of frames. Failed jobs
                // stay until finish() awaits them (storage errors must
                // surface, never be pruned away).
                encodeJobs.removeAll { job ->
                    job.isCompleted && job.getCompletionExceptionOrNull() == null
                }
                // Surface a completed job's failure (storage/cancel) here
                // instead of at finish(). MUST scan completed jobs only:
                // getCompletionExceptionOrNull() on a still-running
                // Deferred throws IllegalStateException("This job has not
                // completed yet") from JobSupport — the exact message users
                // saw, aborting the import whenever a frame encode was
                // still in flight at the next add() (i.e. most videos).
                encodeJobs.firstOrNull { it.isCompleted }
                    ?.getCompletionExceptionOrNull()
                    ?.let {
                        encodeScope.cancel()
                        throw it
                    }
                if (count >= maxFrames) {
                    throw LivingFrameStorageException(context.getString(R.string.lw_import_too_many_frames))
                }
                if (startUsedBytes < 0L) startUsedBytes = repo.usageBytes()
                val estimate = (bitmap.byteCount.toLong() / 2)
                    .coerceIn(64L * 1024, 8L * 1024 * 1024)
                // One snapshot plus the bytes we wrote. The old code called
                // checkStorage() every four frames, which walked every stored
                // set (and built orphan lists) dozens of times per import.
                // In-flight encodes reserve their estimate at admission so
                // parallel workers cannot collectively overshoot the caps.
                val committed = synchronized(bytesLock) { totalBytes + reservedBytes }
                val projected = startUsedBytes + committed + estimate
                if (projected > LivingFramesRepository.MAX_STORE_BYTES) {
                    throw LivingFrameStorageException(
                        context.getString(R.string.lw_import_storage_full)
                    )
                }
                if (count == 0 || count % 8 == 0) {
                    // statfs is cheap; this catches other apps filling the
                    // device without rescanning our own directory tree.
                    val free = context.filesDir.usableSpace.coerceAtLeast(0L)
                    if (free - estimate < LivingFramesRepository.MIN_FREE_BYTES) {
                        throw LivingFrameStorageException(
                            context.getString(
                                R.string.lw_import_need_space,
                                LivingFramesRepository.formatBytes(
                                    LivingFramesRepository.MIN_FREE_BYTES
                                )
                            )
                        )
                    }
                }
                if (committed + estimate > LivingFramesRepository.MAX_SET_BYTES) {
                    throw LivingFrameStorageException(context.getString(R.string.lw_import_set_too_large))
                }
                val file = File(dir, String.format(Locale.US, "frame_%04d.webp", count))
                val isFirst = count == 0
                if (isFirst) {
                    width = bitmap.width
                    height = bitmap.height
                    // The cover is cosmetic: its failure must never abort
                    // an otherwise valid import.
                    runCatching { writeCover(bitmap) }
                        .onFailure { Log.w(TAG, "Cover write failed; continuing import", it) }
                    startUsedBytes += File(dir, "cover.webp").length()
                }
                // Motion is consecutive change (bitCount > 1 vs the previous
                // frame) OR drift from the first tracked frame (bitCount > 8
                // vs the anchor). The anchor catches a slow pan/drift whose
                // per-step change never exceeds one bit at a time.
                // A slot reusing the previous picture verbatim would hash
                // to the previous frame's values (zero consecutive delta,
                // same anchor delta already judged): skip the full-frame
                // scale. Seed previous* from the anchor on the first
                // duplicate so later comparisons stay well-formed.
                val isDuplicateSlot = trackMotion && bitmap === lastBitmapRef
                val hashed = if (trackMotion && !isDuplicateSlot) {
                    try {
                        hash(bitmap)
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        null
                    }
                } else if (isDuplicateSlot && previousHash == null && anchorHash != null && anchorGrid != null) {
                    Triple(anchorHash!!, anchorMean ?: 0, anchorGrid!!.copyOf())
                } else {
                    null
                }
                if (trackMotion && hashed != null) {
                    val (h, mean, grid) = hashed
                    if (anchorHash == null) {
                        anchorHash = h
                        anchorMean = mean
                        anchorGrid = grid
                    }
                    // dHash is gain-invariant: a pure fade/dim clip keeps
                    // identical bits, so mean-luminance deltas also count.
                    // Mean absolute grid difference is the ground truth both
                    // thresholds miss on: any real pixel change moves it.
                    val madFrom = { other: IntArray? ->
                        if (other == null) 0 else LivingFrameEngine.meanAbsDiff(grid, other)
                    }
                    val consecutiveMoved = previousHash != null && (
                        java.lang.Long.bitCount(h xor previousHash!!) > 1 ||
                            kotlin.math.abs(mean - (previousMean ?: mean)) > 10 ||
                            madFrom(previousGrid) > 3
                        )
                    val driftedFromAnchor = anchorHash != null && (
                        java.lang.Long.bitCount(h xor anchorHash!!) > 8 ||
                            kotlin.math.abs(mean - (anchorMean ?: mean)) > 20 ||
                            madFrom(anchorGrid) > 8
                        )
                    if (consecutiveMoved || driftedFromAnchor) {
                        hasMotion = true
                    }
                    previousHash = h
                    previousMean = mean
                    previousGrid = grid
                }
                count++

                var toEncodeRef: Bitmap? = null
                var handedOff = false
                var acquired = false
                try {
                    encodePermits.acquire()
                    acquired = true
                    // Reserve only at admission: cover/hash failures above
                    // must not leak quota for a frame that never encodes.
                    synchronized(bytesLock) { reservedBytes += estimate }
                    val duplicateSource = if (!takeOwnership && bitmap === lastBitmapRef) {
                        lastFrameFile?.takeIf { it.isFile }
                    } else {
                        null
                    }
                    if (duplicateSource != null) {
                        val prevJob = encodeJobs.lastOrNull()
                        val settled = java.util.concurrent.atomic.AtomicBoolean(false)
                        val started = java.util.concurrent.atomic.AtomicBoolean(false)
                        val job = encodeScope.async {
                            started.set(true)
                            try {
                                // Never copy a partial file from a failed
                                // encode: await propagates storage/cancel,
                                // a tolerated source failure surfaces as
                                // NoSuchFileException below and is counted.
                                prevJob?.await()
                                Files.copy(
                                    duplicateSource.toPath(),
                                    file.toPath(),
                                    StandardCopyOption.REPLACE_EXISTING
                                )
                                accountEncodedFrame(file, estimate, settled)
                            } catch (t: Throwable) {
                                if (t is CancellationException || t is LivingFrameStorageException) throw t
                                encodeFailures.incrementAndGet()
                                runCatching { file.delete() }
                                0L
                            } finally {
                                if (!settled.getAndSet(true)) {
                                    synchronized(bytesLock) { reservedBytes -= estimate }
                                }
                                encodePermits.release()
                            }
                        }
                        job.invokeOnCompletion {
                            if (!started.get()) {
                                encodePermits.release()
                                synchronized(bytesLock) { reservedBytes -= estimate }
                            }
                        }
                        handedOff = true
                        encodeJobs.add(job)
                    } else {
                        // Copy only when the caller retains ownership (e.g., codec frame reuse).
                        val toEncode = if (takeOwnership) {
                            bitmap
                        } else {
                            bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
                                ?: throw OutOfMemoryError("Could not copy frame for encoding")
                        }
                        toEncodeRef = toEncode
                        lastBitmapRef = bitmap
                        lastFrameFile = file
                        val settled = java.util.concurrent.atomic.AtomicBoolean(false)
                        val started = java.util.concurrent.atomic.AtomicBoolean(false)
                        val job = encodeScope.async {
                            started.set(true)
                            try {
                                encodeWebpFrame(file, toEncode, estimate, settled)
                            } catch (t: Throwable) {
                                // One bad frame must not kill the import:
                                // drop it (finish compacts the survivors).
                                // Storage/cancellation still abort everything.
                                if (t is CancellationException || t is LivingFrameStorageException) throw t
                                encodeFailures.incrementAndGet()
                                runCatching { file.delete() }
                                0L
                            } finally {
                                if (!settled.getAndSet(true)) {
                                    synchronized(bytesLock) { reservedBytes -= estimate }
                                }
                                runCatching { if (!toEncode.isRecycled) toEncode.recycle() }
                                encodePermits.release()
                            }
                        }
                        job.invokeOnCompletion {
                            if (!started.get()) {
                                runCatching { if (!toEncode.isRecycled) toEncode.recycle() }
                                encodePermits.release()
                                synchronized(bytesLock) { reservedBytes -= estimate }
                            }
                        }
                        handedOff = true
                        encodeJobs.add(job)
                    }
                } catch (t: Throwable) {
                    if (!handedOff) {
                        // Release only if acquire actually succeeded: releasing
                        // after a cancelled acquire() steals another job's permit.
                        // The reservation is added only after a successful
                        // acquire, so undo it under the same condition —
                        // unconditional subtraction drives it negative and
                        // inflates the quota for the frames that follow.
                        if (acquired) {
                            encodePermits.release()
                            synchronized(bytesLock) { reservedBytes -= estimate }
                        }
                        toEncodeRef?.let {
                            if (it !== bitmap && !it.isRecycled) {
                                runCatching { it.recycle() }
                            }
                        }
                    }
                    throw t
                }
            } catch (t: Throwable) {
                if (takeOwnership) {
                    runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
                }
                throw t
            }
        }

        private fun encodeWebpFrame(
            file: File,
            bitmap: Bitmap,
            estimate: Long,
            settled: java.util.concurrent.atomic.AtomicBoolean
        ): Long {
            try {
                java.io.BufferedOutputStream(FileOutputStream(file), 64 * 1024).use { out ->
                    if (!bitmap.compress(webp(), quality.webpQuality, out)) {
                        // HARDWARE bitmaps refuse software compression
                        // (returns false, no exception): retry once from a
                        // software copy before declaring the frame failed.
                        var retried = false
                        if (bitmap.config == Bitmap.Config.HARDWARE) {
                            val soft = runCatching {
                                bitmap.copy(Bitmap.Config.ARGB_8888, true)
                            }.getOrNull()
                            if (soft != null) {
                                retried = soft.compress(webp(), quality.webpQuality, out)
                                runCatching { soft.recycle() }
                            }
                        }
                        if (!retried) {
                            if (context.filesDir.usableSpace < LivingFramesRepository.MIN_FREE_BYTES) {
                                throw LivingFrameStorageException(
                                    context.getString(
                                        R.string.lw_import_need_space,
                                        LivingFramesRepository.formatBytes(LivingFramesRepository.MIN_FREE_BYTES)
                                    )
                                )
                            }
                            throw IOException(context.getString(R.string.lw_import_frame_encode_failed))
                        }
                    }
                }
            } catch (e: IOException) {
                if (e is LivingFrameStorageException) throw e
                if (e.message?.contains("No space left", ignoreCase = true) == true) {
                    throw LivingFrameStorageException(
                        runCatching {
                            context.getString(
                                R.string.lw_import_need_space,
                                LivingFramesRepository.formatBytes(LivingFramesRepository.MIN_FREE_BYTES)
                            )
                        }.getOrElse { e.message ?: "No space left on device" }
                    )
                }
                throw e
            }
            return accountEncodedFrame(file, estimate, settled)
        }

        /**
         * FNV-1a over length + head/middle/tail windows: identical frames
         * collide, but a small moving subject past byte 8192 (common in
         * screen recordings) must not fingerprint as the previous frame —
         * the old head-only sample manufactured false "static" verdicts.
         */
        private fun fingerprintOf(file: File, len: Long): Long {
            var h = -3750763034362895579L xor len
            fun mix(bytes: ByteArray, count: Int) {
                for (i in 0 until count) {
                    h = h xor (bytes[i].toLong() and 0xFF)
                    h *= 1099511628211L
                }
            }
            try {
                java.io.RandomAccessFile(file, "r").use { raf ->
                    val buf = ByteArray(8192)
                    val windows = listOf(
                        0L,
                        (len / 2 - buf.size / 2).coerceAtLeast(0L),
                        (len - buf.size).coerceAtLeast(0L)
                    )
                    for (start in windows) {
                        raf.seek(start)
                        val read = raf.read(buf)
                        if (read > 0) mix(buf, read)
                        h = h xor 0xFFL
                    }
                }
            } catch (_: Exception) {
                // Unreadable file: length alone still distinguishes most frames.
            }
            return h
        }

        private fun accountEncodedFrame(
            file: File,
            estimate: Long,
            settled: java.util.concurrent.atomic.AtomicBoolean
        ): Long {
            val len = file.length()
            if (len <= 0L) throw IOException(context.getString(R.string.lw_import_frame_encode_failed))
            synchronized(frameFingerprints) { frameFingerprints.add(fingerprintOf(file, len)) }
            synchronized(bytesLock) {
                totalBytes += len
                reservedBytes -= estimate
                settled.set(true)
                if (totalBytes > LivingFramesRepository.MAX_SET_BYTES) {
                    throw LivingFrameStorageException(context.getString(R.string.lw_import_set_too_large))
                }
            }
            return len
        }

        suspend fun extractAudio(uri: Uri, startMs: Long, lengthMs: Long): Boolean =
            withContext(Dispatchers.IO) {
                val outFile = File(dir, "audio.m4a")
                var extractor: MediaExtractor? = null
                var muxer: MediaMuxer? = null
                var started = false
                var saved = false
                try {
                    extractor = MediaExtractor().also { it.setDataSource(context, uri, null) }
                    var audioTrack = -1
                    var audioFormat: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("audio/")) {
                            audioTrack = i
                            audioFormat = fmt
                            break
                        }
                    }
                    if (audioTrack < 0 || audioFormat == null) return@withContext false
                    extractor.selectTrack(audioTrack)
                    val startUs = startMs.coerceAtLeast(0L) * 1000L
                    val endUs = startUs + lengthMs.coerceAtLeast(100L) * 1000L
                    if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val dstTrack = muxer.addTrack(audioFormat)
                    muxer.start()
                    started = true
                    val maxBuf = runCatching { audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }
                        .getOrDefault(256 * 1024).coerceIn(64 * 1024, 1024 * 1024)
                    val buffer = ByteBuffer.allocate(maxBuf)
                    val info = MediaCodec.BufferInfo()
                    var wroteAny = false
                    var basePts = -1L
                    var samples = 0
                    while (samples < MAX_AUDIO_SAMPLES) {
                        currentCoroutineContext().ensureActive()
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) break
                        val pts = extractor.sampleTime
                        if (pts < 0L || pts > endUs) break
                        if (pts >= startUs) {
                            if (basePts < 0L) basePts = pts
                            info.offset = 0
                            info.size = sampleSize
                            info.presentationTimeUs = (pts - basePts).coerceAtLeast(0L)
                            info.flags = extractor.sampleFlags
                            muxer.writeSampleData(dstTrack, buffer, info)
                            wroteAny = true
                        }
                        samples++
                        // advance() returning false = stream exhausted even
                        // if readSampleData kept returning samples (broken
                        // containers with constant timestamps looped here
                        // forever, progress frozen, job never completing).
                        if (!extractor.advance()) break
                    }
                    saved = wroteAny
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    saved = false
                } finally {
                    // Stop BEFORE judging the file: a muxer whose stop()
                    // failed leaves a corrupt/partial container, and
                    // deleting before stop races the still-open muxer.
                    if (started) {
                        runCatching { muxer?.stop() }.onFailure { saved = false }
                    }
                    runCatching { muxer?.release() }
                    runCatching { extractor?.release() }
                }
                if (!saved || outFile.length() <= 0L) {
                    runCatching { outFile.delete() }
                    false
                } else {
                    true
                }
            }

        private fun writeCover(bitmap: Bitmap) {
            // On OOM scaling the cover, encode the source directly rather
            // than aborting an otherwise-good frame write.
            val cover = try {
                downscaleCopy(bitmap, LivingFramesRepository.COVER_SIDE)
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "Out of memory scaling the cover; using the source", e)
                bitmap
            }
            val coverFile = File(dir, "cover.webp")
            try {
                FileOutputStream(coverFile).use { out ->
                    if (!cover.compress(webp(), 80, out)) {
                        throw IOException(context.getString(R.string.lw_import_cover_failed))
                    }
                    out.fd.sync()
                }
                if (coverFile.length() == 0L) {
                    throw IOException(context.getString(R.string.lw_import_cover_failed))
                }
            } catch (t: Throwable) {
                // A failed cover must leave NO file behind: publish fsyncs
                // and verifies every staged file, so a 0-byte cover would
                // abort an otherwise valid import.
                runCatching { coverFile.delete() }
                throw t
            } finally {
                if (cover !== bitmap && !cover.isRecycled) cover.recycle()
            }
        }

        suspend fun finish(
            name: String,
            type: LivingFrameType,
            fps: Int,
            sourceLabel: String,
            capturedFps: Int = 0,
            capturedFpsMilli: Long = 0L,
            note: String? = null,
            hasAudio: Boolean = false
        ): LivingFrameImportResult {
            // Bounded drain: a wedged native encode must not hold finish
            // (and the import job) hostage forever. On timeout the
            // surviving-files logic below publishes what actually landed;
            // a late-finishing job writes into a staging path that publish
            // has moved away from and fails harmlessly.
            val drained = kotlinx.coroutines.withTimeoutOrNull(120_000L) {
                encodeJobs.awaitAll()
            }
            if (drained == null) {
                Log.w(TAG, "Encode drain timed out; publishing landed frames only")
            }
            encodeJobs.clear()
            // Compact survivors: per-frame encode failures left holes in the
            // numbering (dropped files), renumber contiguously before publish.
            val surviving = dir.listFiles { f ->
                f.isFile && f.name.startsWith("frame_") && f.name.endsWith(".webp") && f.length() > 0L
            }?.sortedBy { f ->
                f.name.removePrefix("frame_").removeSuffix(".webp").toIntOrNull() ?: Int.MAX_VALUE
            }.orEmpty()
            if (surviving.size != count) {
                // Record the covered span from the survivors' ORIGINAL slot
                // indices before renumbering: clustered encode failures at
                // the head/tail otherwise shrink the covered span silently
                // and the rate denominator in finish stretches the rest.
                if (spanTotalSlots > 0 && surviving.isNotEmpty()) {
                    val indices = surviving.mapNotNull {
                        it.name.removePrefix("frame_").removeSuffix(".webp").toIntOrNull()
                    }
                    if (indices.isNotEmpty()) {
                        spanFirstSlot = minOf(spanFirstSlot.takeIf { it >= 0 } ?: Int.MAX_VALUE, indices.min())
                        spanLastSlot = maxOf(spanLastSlot, indices.max())
                    }
                }
                // Verify every rename and recount from the final paths:
                // trusting rename results or summing lengths over the
                // pre-rename File objects (now moved away) shipped wrong
                // byte counts and could publish holes.
                val staged = ArrayList<File>(surviving.size)
                surviving.forEachIndexed { i, f ->
                    val tmp = File(dir, ".compact_$i.tmp")
                    if (f.renameTo(tmp)) {
                        staged.add(tmp)
                    } else {
                        Log.w(TAG, "Compaction staging rename failed for ${f.name}")
                        runCatching { f.delete() }
                    }
                }
                var landed = 0
                staged.forEachIndexed { i, tmp ->
                    val target = File(dir, String.format(Locale.US, "frame_%04d.webp", landed))
                    if (tmp == target) {
                        landed++
                    } else if (tmp.renameTo(target)) {
                        landed++
                    } else {
                        Log.w(TAG, "Compaction place rename failed at slot $i")
                        runCatching { tmp.delete() }
                    }
                }
                // Ground truth: contiguous prefix actually on disk now.
                var bytes = 0L
                var prefix = 0
                while (true) {
                    val f = File(dir, String.format(Locale.US, "frame_%04d.webp", prefix))
                    if (!f.isFile || f.length() <= 0L) break
                    bytes += f.length()
                    prefix++
                }
                dir.listFiles()?.forEach { f ->
                    val idx = f.name.removePrefix("frame_").removeSuffix(".webp").toIntOrNull()
                    if ((idx == null || idx >= prefix) &&
                        (f.name.startsWith("frame_") || f.name.startsWith(".compact_"))
                    ) {
                        runCatching { f.delete() }
                    }
                }
                count = prefix
                totalBytes = bytes
                // Fingerprints were recorded in encode-completion order and
                // include dropped frames: recompute over the survivors so
                // the distinct-frames verdict describes the published set.
                synchronized(frameFingerprints) {
                    frameFingerprints.clear()
                    for (i in 0 until count) {
                        val f = File(dir, String.format(Locale.US, "frame_%04d.webp", i))
                        frameFingerprints.add(fingerprintOf(f, f.length()))
                    }
                }
                Log.w(TAG, "Import compacted to $count frames after ${encodeFailures.get()} encode failure(s)")
            }
            if (count <= 0) {
                // Every frame encode failed (e.g. unsupported bitmap config
                // on this device): say so, not the misleading "nothing".
                val resId = if (encodeFailures.get() > 0) {
                    R.string.lw_import_frame_encode_failed
                } else {
                    R.string.lw_import_nothing
                }
                throw IOException(context.getString(resId))
            }
            // Motion is advisory, never a rejection gate for video: hash
            // detectors have false negatives (gain-invariant hashes, VFR
            // cadence, hardware-bitmap frames), and a false "no motion"
            // error on a moving clip is far worse than importing a still
            // loop. Byte fingerprints upgrade hasMotion when frames differ;
            // a truly static VIDEO window downgrades to a single photo.
            var effectiveType = type
            if ((type == LivingFrameType.GIF || type == LivingFrameType.VIDEO) && count > 1) {
                val distinct = synchronized(frameFingerprints) { frameFingerprints.toSet().size }
                if (distinct > 1) {
                    hasMotion = true
                } else if (type == LivingFrameType.VIDEO && !hasMotion) {
                    // Downgrade only when BOTH detectors agree the window is
                    // static: head-fingerprints can collide on a moving clip
                    // with a small subject, and hash motion already proved
                    // the loop moves. (Still never an error either way.)
                    Log.w(TAG, "Static video window: saving first frame as photo (count=$count)")
                    for (i in 1 until count) {
                        runCatching {
                            File(dir, String.format(Locale.US, "frame_%04d.webp", i)).delete()
                        }
                    }
                    count = 1
                    totalBytes = File(dir, String.format(Locale.US, "frame_%04d.webp", 0)).length()
                    effectiveType = LivingFrameType.PHOTO
                }
            }
            // A still GIF can arrive as several identical frames from Movie.
            // Keep only frame 0 so PHOTO metadata and storage stay truthful.
            if (type == LivingFrameType.PHOTO && count > 1) {
                for (i in 1 until count) {
                    runCatching { File(dir, String.format(Locale.US, "frame_%04d.webp", i)).delete() }
                }
                count = 1
                totalBytes = File(dir, String.format(Locale.US, "frame_%04d.webp", 0)).length()
            }
            // The writer has tracked every byte it wrote; do not walk the
            // whole library again here. Free space is a single statfs call.
            if (startUsedBytes < 0L) startUsedBytes = repo.usageBytes()
            if (startUsedBytes + totalBytes > LivingFramesRepository.MAX_STORE_BYTES) {
                throw LivingFrameStorageException(
                    context.getString(R.string.lw_import_storage_full)
                )
            }
            if (context.filesDir.usableSpace < LivingFramesRepository.MIN_FREE_BYTES) {
                throw LivingFrameStorageException(
                    context.getString(
                        R.string.lw_import_need_space,
                        LivingFramesRepository.formatBytes(LivingFramesRepository.MIN_FREE_BYTES)
                    )
                )
            }
            val animated = (effectiveType == LivingFrameType.GIF || effectiveType == LivingFrameType.VIDEO) &&
                    count > 1
            // Rates were computed from the admission count before encodes
            // landed; compaction may have dropped frames since. Recompute
            // from the final landed count whenever a real duration is known
            // so dropped frames cannot overstate the capture rate.
            //
            // Denominator must be the COVERED SPAN, not the full window:
            // uniform interior loss is rate-honest either way, but a
            // missing head/tail (retriever partial coverage, clustered
            // encode failures) otherwise stretches the surviving content
            // over the whole window — the "slowed at 1.0x" bug. With the
            // span denominator the surviving motion plays at true speed.
            var effectiveFps = fps
            var effectiveCaptured = capturedFps
            var effectiveMilli = capturedFpsMilli
            if (animated && durationMs > 0L) {
                val coveredMs = if (spanTotalSlots > 0 && spanLastSlot >= spanFirstSlot) {
                    val spanSlots = (spanLastSlot - spanFirstSlot + 1)
                        .coerceIn(count, spanTotalSlots)
                    (durationMs.toDouble() * spanSlots / spanTotalSlots)
                        .toLong().coerceAtLeast(1L)
                } else {
                    durationMs
                }
                effectiveMilli = (count * 1_000_000L / coveredMs).coerceIn(1L, 120_000L)
                effectiveCaptured = LivingFrameFps.snap(count * 1000f / coveredMs)
                effectiveFps = effectiveCaptured
            }
            val frame = LivingFrame(
                id = id,
                name = name,
                type = effectiveType,
                frameCount = count,
                width = width.coerceAtLeast(1),
                height = height.coerceAtLeast(1),
                // fps is the user's display-rate CEILING (playbackFpsExact
                // mins it against source×speed). Storing the captured rate
                // there (the old behaviour) meant speed >1 could never
                // raise the flipper unless the user separately raised the
                // fps slider — decimated, choppy fast playback. New sets
                // start at the ceiling; the slider still caps it down.
                // sourceFps reads capturedFps/milli, never this field, for
                // sets that have them, so nothing else changes.
                fps = if (animated) LivingFrameFps.MAX else LivingFrameFps.snap(effectiveFps),
                avgFrameBytes = totalBytes / count.coerceAtLeast(1),
                sourceLabel = sourceLabel.take(160),
                capturedFps = effectiveCaptured.coerceIn(0, LivingFrameFps.MAX),
                capturedFpsMilli = effectiveMilli.coerceIn(0L, 120_000L),
                quality = quality,
                // Animations are useful only if a tap can stop them on the
                // exact frame the user saw. Stills keep the neutral default.
                tapAction = if (animated) {
                    LivingFrameTapAction.PAUSE_PLAY
                } else {
                    LivingFrameTapAction.OPEN_PREVIEW
                },
                // Hard cuts are the neutral default. A seam transition is an
                // explicit style choice: fading every loop to frame zero is
                // exactly what makes a continuous video look like it restarts.
                loopTransition = LivingFrameLoopTransition.NONE,
                hasAudio = hasAudio
            )
            // Once the files are in place, finish the metadata swap even if the
            // caller is being cancelled. Otherwise a cancellation at exactly
            // this point could leave new files with old/no metadata, or delete
            // a set that was already published.
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    val previous = repo.publishImport(id)
                    published = true
                    try {
                        repo.upsert(frame)
                        // Metadata is now durable; the old copy is disposable. A
                        // failure here only leaves an orphan for the cleanup pass.
                        runCatching { previous?.deleteRecursively() }
                    } catch (t: Throwable) {
                        val target = repo.frameDir(id)
                        runCatching { target.deleteRecursively() }
                        if (previous != null && !target.exists() && !previous.renameTo(target)) {
                            Log.e(TAG, "Could not restore previous files for $id", t)
                        }
                        published = false
                        throw t
                    }
                } finally {
                    repo.untrackImport(id)
                }
            }
            return LivingFrameImportResult(frame, note)
        }

        fun abort() {
            // Non-suspending on purpose: this runs from cancellation handlers,
            // where a suspending withContext would throw before deleting.
            encodeJobs.forEach { it.cancel() }
            // Bounded: a job wedged in native compress cannot be
            // interrupted; waiting for it forever also held importLock and
            // blocked every later import. Proceed to delete staging.
            runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(15_000L) { encodeJobs.joinAll() }
            }
            encodeJobs.clear()
            if (!published) runCatching { dir.deleteRecursively() }
            repo.untrackImport(id)
        }
    }

    // -- image loading (EXIF-aware) ---------------------------------------

    private fun loadDownscaled(uri: Uri, maxSide: Int): Bitmap? = try {
        val raw: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                var sample = 1
                while (longest / (sample * 2) >= maxSide) sample *= 2
                if (sample > 1) decoder.setTargetSampleSize(sample)
            }
        } else {
            legacyDecode(uri, maxSide)
        }
        raw?.let { downscale(it, maxSide) }
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "Out of memory loading a photo", e)
        null
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        null
    }

    private fun legacyDecode(uri: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxSide) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(
                it,
                null,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } ?: return null
        // Full EXIF orientation (all 8 values), not rotate-only: mirrored
        // 2/4/5/7 images otherwise stay flipped. The InputStream
        // ExifInterface constructor does not exist below API 24, so any
        // Throwable there (including NoSuchMethodError) means "unknown".
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { ins ->
                ExifInterface(ins).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
            } ?: 1
        } catch (_: Throwable) {
            1
        }
        if (orientation == 1) return bmp
        // Matrix values are [sx, skewX, tx, skewY, sy, ty] per the EXIF
        // spec table. createBitmap re-anchors the result, so the pure
        // linear maps (no translation terms) are sufficient. Orientation
        // 6 uses the postRotate(90) equivalent [0,-1,0, 1,0,0].
        val values = when (orientation) {
            2 -> floatArrayOf(-1f, 0f, 0f, 0f, 1f, 0f)
            3 -> floatArrayOf(-1f, 0f, 0f, 0f, -1f, 0f)
            4 -> floatArrayOf(1f, 0f, 0f, 0f, -1f, 0f)
            5 -> floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f)
            6 -> floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f)
            7 -> floatArrayOf(0f, -1f, 0f, -1f, 0f, 0f)
            8 -> floatArrayOf(0f, 1f, 0f, -1f, 0f, 0f)
            else -> return bmp
        }
        return try {
            val transformed = Bitmap.createBitmap(
                bmp, 0, 0, bmp.width, bmp.height,
                Matrix().apply { setValues(values) }, true
            )
            if (transformed !== bmp) bmp.recycle()
            transformed
        } catch (_: Exception) {
            bmp
        }
    }

    /**
     * Takes ownership of [src]: recycles it when a scaled copy replaces it,
     * or when scaling runs out of memory (returns null). Never returns the
     * oversized source as a fallback.
     */
    private fun downscale(src: Bitmap, maxSide: Int): Bitmap? {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxSide) {
            // Retriever scaled frames can arrive as HARDWARE bitmaps, which
            // software scaling/compression refuse: convert once here.
            if (src.config == Bitmap.Config.HARDWARE) {
                val soft = runCatching { src.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull()
                if (soft != null) {
                    runCatching { src.recycle() }
                    return soft
                }
            }
            return src
        }
        val s = maxSide / longest.toFloat()
        return try {
            val scaled = Bitmap.createScaledBitmap(
                src,
                (src.width * s).roundToInt().coerceAtLeast(1),
                (src.height * s).roundToInt().coerceAtLeast(1),
                true
            )
            if (scaled !== src) src.recycle()
            scaled
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Out of memory scaling a frame", e)
            runCatching { if (!src.isRecycled) src.recycle() }
            null
        } catch (_: IllegalStateException) {
            // HARDWARE source: copy to software, then scale the copy.
            val soft = runCatching { src.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull()
            runCatching { if (!src.isRecycled) src.recycle() }
            if (soft == null) null else downscale(soft, maxSide)
        }
    }

    private fun downscaleCopy(src: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxSide) return src
        val s = maxSide / longest.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * s).roundToInt().coerceAtLeast(1),
            (src.height * s).roundToInt().coerceAtLeast(1),
            true
        )
    }

    private fun webp(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= 30) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

    private fun isBlank(bmp: Bitmap): Boolean {
        var copy: Bitmap? = null
        return try {
            if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
                true
            } else {
                // Downscale first, then scan every pixel of the small copy:
                // a sparse grid could step over a thin drawing entirely.
                // downscaleCopy returns bmp itself when already small; only
                // a distinct copy is ours to recycle (in finally below).
                copy = downscaleCopy(bmp, 128)
                val c = copy!!
                val px = IntArray(c.width * c.height)
                c.getPixels(px, 0, c.width, 0, 0, c.width, c.height)
                px.none { (it ushr 24) > 8 }
            }
        } catch (_: Exception) {
            true
        } finally {
            copy?.let { if (it !== bmp && !it.isRecycled) it.recycle() }
        }
    }

    /** (dHash bits, mean luminance 0..255, 8×8 luminance grid) for motion detection. */
    private fun hash(bmp: Bitmap): Triple<Long, Int, IntArray>? {
        var tiny: Bitmap? = null
        return try {
            tiny = Bitmap.createScaledBitmap(bmp, 8, 8, true)
            val px = IntArray(64)
            tiny!!.getPixels(px, 0, 8, 0, 0, 8, 8)
            val lum = IntArray(64) { i ->
                val p = px[i]
                (((p shr 16) and 0xFF) * 3 + ((p shr 8) and 0xFF) * 4 + (p and 0xFF)) / 8
            }
            val avg = lum.sum() / 64
            var h = 0L
            for (v in lum) {
                h = h shl 1
                if (v > avg) h = h or 1L
            }
            Triple(h, avg, lum.copyOf())
        } catch (_: Exception) {
            null
        } finally {
            // Recycle even when getPixels threw, not only on the happy path.
            tiny?.let { if (it !== bmp && !it.isRecycled) it.recycle() }
        }
    }

    companion object {
        private const val TAG = "LivingFrameImporter"

        /** Hard bound for the audio remux loop (300 s of AAC is ~15k samples). */
        private const val MAX_AUDIO_SAMPLES = 500_000
    }
}
