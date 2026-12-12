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
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Full-decode frame extraction (MediaExtractor + MediaCodec, no surface).
 * Decodes the stream and hands uniform samples to [extractTo] one at a time,
 * so a 6-second clip never holds 40 full bitmaps in RAM.
 *
 * Honours the container's rotation tag, the decoder's crop rect and a start
 * offset, and reports progress.
 */
/**
 * Result of a codec extraction pass. [lastLandedTargetUs] vs
 * [windowEndTargetUs] tells the caller whether landed frames reach the
 * tail of the requested window (a prefix-only decode must not be
 * stretched over the full window by the derived playback rate).
 */
data class CodecExtraction(
    val emitted: Int,
    val lastLandedTargetUs: Long,
    val windowEndTargetUs: Long
)

@Singleton
class LivingFrameCodecExtractor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    // Reused NV21 scratch (fully overwritten every frame before use;
    // guarded because the extractor is a singleton). Avoids allocating
    // and zeroing a multi-MB array for every converted frame.
    private val nv21Lock = Any()
    private var nv21Cache: ByteArray? = null
    /**
     * Captures [count] samples in the window. [onFrame] must not recycle the
     * bitmap; the extractor recycles it after all callbacks for that frame.
     * Returns the number of frames emitted.
     */
    suspend fun extractTo(
        uri: Uri,
        startMs: Long,
        lengthMs: Long,
        count: Int,
        targetSide: Int,
        onFrame: suspend (Bitmap) -> Unit,
        onProgress: (Float) -> Unit = {}
    ): CodecExtraction = withContext(Dispatchers.IO) {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var emitted = 0
        try {
            extractor = MediaExtractor().also { it.setDataSource(context, uri, null) }
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) {
                    track = i
                    format = f
                    break
                }
            }
            require(track >= 0 && format != null) { "No video track" }
            extractor.selectTrack(track)

            val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                format.getInteger(MediaFormat.KEY_ROTATION)
            } else {
                0
            }
            val startUs = startMs.coerceAtLeast(0L) * 1000L
            val lengthUs = lengthMs.coerceAtLeast(100L) * 1000L
            if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            // Some containers start presentation time at a non-zero offset.
            // Anchor targets to the first real sample so they are all not
            // satisfied by one early frame.
            val firstPts = extractor.sampleTime.takeIf { it >= 0L } ?: 0L
            val timeBase = if (firstPts > startUs) firstPts else startUs
            // Fail fast to the retriever fallback instead of silently
            // decoding a later segment (or nothing) when the first sample
            // already sits past the requested window.
            if (firstPts >= startUs + lengthUs) {
                throw IOException("No frames in requested window")
            }
            val targets = LongArray(count) { i ->
                (timeBase + i * lengthUs / count).coerceIn(startUs, startUs + lengthUs - 1L)
            }

            val mime = format.getString(MediaFormat.KEY_MIME) ?: "video/avc"
            codec = MediaCodec.createDecoderByType(mime)
            // Only SDR primaries are handled by the YUV->JPEG path below;
            // BT.2020/HDR would come out with badly wrong colours. There
            // is no COLOR_STANDARD_BT601 constant: BT.601 splits into
            // PAL (2) / NTSC (4), and 1 is BT.709. 0 is unspecified.
            if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) {
                val std = format.getInteger(MediaFormat.KEY_COLOR_STANDARD)
                val supportedSdr = std == MediaFormat.COLOR_STANDARD_BT709 ||
                    std == MediaFormat.COLOR_STANDARD_BT601_PAL ||
                    std == MediaFormat.COLOR_STANDARD_BT601_NTSC
                if (std != 0 && !supportedSdr) {
                    throw IOException("Unsupported colour standard $std; retriever fallback")
                }
            }
            codec.configure(format, null, null, 0)
            codec.start()

            // MediaCodec usually hands back limited-range YUV for SDR video,
            // but YuvImage writes those samples straight into a full-range
            // JPEG. The result is visibly washed out (std dev ~12% low on a
            // 1080p test clip). Expand once per stream before encoding. When
            // the container does not declare a range, inspect the first
            // decoded luma plane instead of guessing.
            // Unspecified (0) means "detect from the first frame", not
            // "limited": only an explicit LIMITED enables expansion, only
            // an explicit FULL suppresses it.
            val range = RangeState(
                if (format.containsKey(MediaFormat.KEY_COLOR_RANGE)) {
                    when (format.getInteger(MediaFormat.KEY_COLOR_RANGE)) {
                        MediaFormat.COLOR_RANGE_LIMITED -> true
                        MediaFormat.COLOR_RANGE_FULL -> false
                        else -> null
                    }
                } else {
                    null
                }
            )
            val info = MediaCodec.BufferInfo()
            val startedAt = SystemClock.elapsedRealtime()
            var lastOutputAt = startedAt
            var inputEos = false
            var next = 0
            var nullConversions = 0
            var firstFedPts = Long.MIN_VALUE
            var rebased = false
            var lastPtsSeen = Long.MIN_VALUE
            var lastLandedTargetUs = Long.MIN_VALUE

            // Pick the frame NEAREST each target, not the first one at or
            // after it. Targets are integer microseconds and frame pts are
            // rounded by the container, so a target 1 us past a frame used to
            // grab the following frame: a whole source frame of jitter that
            // showed up as judder in the loop. Half a frame period is the
            // tolerance; the period is read from the stream and refined from
            // the real output spacing.
            var frameDeltaUs = runCatching {
                val key = MediaFormat.KEY_FRAME_RATE
                if (!format.containsKey(key)) {
                    0L
                } else {
                    val rate = runCatching { format.getInteger(key).toFloat() }
                        .getOrElse { format.getFloat(key) }
                    if (rate > 0f) (1_000_000f / rate).toLong() else 0L
                }
            }.getOrDefault(0L)
            var prevPts = Long.MIN_VALUE

            while (next < count) {
                currentCoroutineContext().ensureActive()
                val now = SystemClock.elapsedRealtime()
                if (now - lastOutputAt > 20_000L) break // stall guard
                // Keep the decoder fed: queue every free input buffer instead
                // of one per loop, so it never idles waiting on us.
                var fed = 0
                while (!inputEos && fed < 8) {
                    val inIdx = codec.dequeueInputBuffer(if (fed == 0) 5_000L else 0L)
                    if (inIdx < 0) break
                    val buf = codec.getInputBuffer(inIdx)
                    val n = if (buf != null) extractor.readSampleData(buf, 0) else -1
                    if (n < 0) {
                        codec.queueInputBuffer(
                            inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        inputEos = true
                    } else {
                        // Never decode far past the requested window: a
                        // stalled cover loop must not turn into decoding
                        // the rest of a long file. Slack covers the last
                        // frame that can still be within tolerance of the
                        // final target. Anchored at timeBase (the first
                        // real sample), not startUs: containers whose pts
                        // start at a large offset would otherwise cut the
                        // tail of the window.
                        if (extractor.sampleTime > timeBase + lengthUs + 2_000_000L) {
                            codec.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEos = true
                        } else {
                            if (firstFedPts == Long.MIN_VALUE) {
                                firstFedPts = extractor.sampleTime
                            }
                            codec.queueInputBuffer(inIdx, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                    fed++
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    var ptsAdvancedThisBuffer = false
                    try {
                        val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (info.size > 0) {
                            // Progress-based stall guard: only a pts that
                            // actually advances counts as liveness. Repeated
                            // zero-size/same-pts outputs from a wedged
                            // decoder must still trip the 20 s guard.
                            if (info.presentationTimeUs > lastPtsSeen) {
                                lastPtsSeen = info.presentationTimeUs
                                lastOutputAt = SystemClock.elapsedRealtime()
                                ptsAdvancedThisBuffer = true
                            }
                            // Rebase once: targets live in container-sample
                            // time; some decoders emit a shifted pts domain
                            // (rebased to 0). The constant shift between
                            // the first fed sample and the first output
                            // picture is that domain offset.
                            if (!rebased && firstFedPts != Long.MIN_VALUE) {
                                rebased = true
                                val shift = info.presentationTimeUs - firstFedPts
                                if (shift != 0L && kotlin.math.abs(shift) <= lengthUs) {
                                    for (t in targets.indices) targets[t] += shift
                                }
                            }
                            if (prevPts != Long.MIN_VALUE) {
                                val delta = info.presentationTimeUs - prevPts
                                if (delta >= 2_000L && (frameDeltaUs == 0L || delta < frameDeltaUs)) {
                                    frameDeltaUs = delta
                                }
                            }
                            prevPts = info.presentationTimeUs
                            // frameDeltaUs only ever shrinks (one bursty
                            // small delta would pin tolerance near 1 ms and
                            // miss every slot boundary), so floor the
                            // tolerance at a quarter slot.
                            val slotUs = lengthUs / count.coerceAtLeast(1)
                            val toleranceUs = maxOf(frameDeltaUs / 2, slotUs / 4, 1_000L)
                            // Bound lateness too: without it the first frame
                            // past every target filled the whole loop (or a
                            // frame seconds late was stamped onto all
                            // remaining slots). A frame may be at most one
                            // target slot late for the target it covers.
                            val maxLateUs = maxOf(
                                toleranceUs,
                                lengthUs / count.coerceAtLeast(1)
                            )
                            // Drop targets this frame is already too late for.
                            // Without this, one VFR gap (or one frame whose
                            // conversion failed) blocks the oldest target
                            // forever: every later frame is even later, the
                            // loop decodes to EOF, and the import either
                            // stalls for minutes or falls through to the
                            // retriever having wasted the whole decode.
                            // Skipped slots simply never land; the caller
                            // derives the honest rate from landed frames.
                            var skippedAny = false
                            while (next < count &&
                                info.presentationTimeUs - targets[next] > maxLateUs
                            ) {
                                next++
                                skippedAny = true
                            }
                            // One decoded picture can satisfy several targets
                            // (slow clips or a low requested fps).
                            var covered = 0
                            while (next + covered < count) {
                                val target = targets[next + covered]
                                if (info.presentationTimeUs + toleranceUs >= target &&
                                    info.presentationTimeUs - target <= maxLateUs
                                ) {
                                    covered++
                                } else {
                                    break
                                }
                            }
                            if (covered > 0) {
                                val bmp = yuvToBitmap(codec, outIdx, targetSide, rotation, range)
                                if (bmp != null) {
                                    nullConversions = 0
                                    lastLandedTargetUs = targets[next + covered - 1]
                                    try {
                                        // One decoded picture can fill several
                                        // slots. Reuse it rather than allocating
                                        // hundreds of full-resolution copies.
                                        repeat(covered) {
                                            onFrame(bmp)
                                            emitted++
                                        }
                                        next += covered
                                        onProgress(next / count.toFloat())
                                    } finally {
                                        if (!bmp.isRecycled) bmp.recycle()
                                    }
                                } else {
                                    // Conversion failed for this picture: skip
                                    // the slots it would have covered instead
                                    // of stalling on them. Three failures in a
                                    // row mean this output format cannot be
                                    // converted at all: fail fast so the
                                    // retriever starts now, not after a
                                    // whole-window decode.
                                    next += covered
                                    onProgress(next / count.toFloat())
                                    if (++nullConversions >= 3) {
                                        throw IOException("Frame conversion unsupported")
                                    }
                                }
                            } else if (skippedAny) {
                                onProgress(next / count.toFloat())
                            }
                        }
                        if (eos) break
                    } finally {
                        runCatching { codec.releaseOutputBuffer(outIdx, false) }
                        // pts-advance above already refreshed the stall
                        // clock for this picture, after conversion time;
                        // any time spent in onFrame backpressure is not
                        // decoder stall.
                        if (ptsAdvancedThisBuffer) {
                            lastOutputAt = SystemClock.elapsedRealtime()
                        }
                    }
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    lastOutputAt = SystemClock.elapsedRealtime()
                    runCatching {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_COLOR_RANGE)) {
                            range.expand = when (outFormat.getInteger(MediaFormat.KEY_COLOR_RANGE)) {
                                MediaFormat.COLOR_RANGE_LIMITED -> true
                                MediaFormat.COLOR_RANGE_FULL -> false
                                else -> null
                            }
                        }
                    }
                }
                if (inputEos && SystemClock.elapsedRealtime() - lastOutputAt > 5_000L) break
            }
            // Partial coverage is the caller's call (accept ≥half reaching
            // the window tail, else retriever redo): only total failure is
            // an error here.
            require(emitted > 0) { "Decoder produced no frames" }
            CodecExtraction(
                emitted = emitted,
                lastLandedTargetUs = lastLandedTargetUs,
                windowEndTargetUs = targets[count - 1]
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
        }
    }

    private fun yuvToBitmap(
        codec: MediaCodec,
        index: Int,
        targetSide: Int,
        rotation: Int,
        range: RangeState
    ): Bitmap? {
        // [owned] is the bitmap this call currently owns; the outer catch
        // recycles it so a failed scale/rotate never leaks the decoded
        // frame. On the happy path [owned] is the returned bitmap.
        var owned: Bitmap? = null
        return try {
            val image = codec.getOutputImage(index) ?: return null
            try {
                val crop = image.cropRect
                val cropW = crop.width().coerceAtLeast(2)
                val cropH = crop.height().coerceAtLeast(2)
                val target = targetSide.coerceAtLeast(1)
                val cropLongest = maxOf(cropW, cropH)
                val scale = if (cropLongest > target) target / cropLongest.toFloat() else 1f
                val outW = ((cropW * scale).toInt() / 2 * 2).coerceAtLeast(2)
                val outH = ((cropH * scale).toInt() / 2 * 2).coerceAtLeast(2)
                val expand = range.expand
                    ?: detectLimitedRange(image).also { range.expand = it }
                val nv21 = yuv420ToNv21(
                    image, crop.left, crop.top, cropW, cropH, outW, outH, expand
                ) ?: return null
                // Guard the ByteArrayOutputStream initial capacity (and the
                // outW*outH arithmetic behind it) against Int overflow.
                if (outW.toLong() * outH.toLong() > Int.MAX_VALUE - 8L) return null
                val stream = ByteArrayOutputStream((outW * outH / 6).coerceAtLeast(8192))
                val ok = YuvImage(nv21, ImageFormat.NV21, outW, outH, null)
                    .compressToJpeg(Rect(0, 0, outW, outH), 95, stream)
                if (!ok) return null
                val bytes = stream.toByteArray()
                var bmp = BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = 1 }
                ) ?: return null
                owned = bmp
                val side = maxOf(bmp.width, bmp.height)
                if (side > target) {
                    val s = target / side.toFloat()
                    val scaled = Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * s).toInt().coerceAtLeast(1),
                        (bmp.height * s).toInt().coerceAtLeast(1),
                        true
                    )
                    if (scaled !== bmp) {
                        bmp.recycle()
                        bmp = scaled
                        owned = scaled
                    }
                }
                if (rotation % 360 != 0) {
                    val rotated = Bitmap.createBitmap(
                        bmp, 0, 0, bmp.width, bmp.height,
                        Matrix().apply { postRotate(rotation.toFloat()) }, true
                    )
                    if (rotated !== bmp) {
                        bmp.recycle()
                        bmp = rotated
                        owned = rotated
                    }
                }
                bmp
            } finally {
                runCatching { image.close() }
            }
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Out of memory decoding a video frame", e)
            owned?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            null
        } catch (_: Exception) {
            owned?.let { if (!it.isRecycled) runCatching { it.recycle() } }
            null
        }
    }

    /**
     * A container may omit the range flag. A full-range luma plane almost
     * always has samples below 16 or above 235; a limited-range plane stays
     * inside that window. Sample the plane instead of scanning every pixel.
     */
    private fun detectLimitedRange(image: Image): Boolean {
        // Sample only inside the crop rect: padding outside it (stride
        // slack, uncropped coded area) can hold values that would flip
        // the verdict, and a flat scan of the whole plane buffer walks
        // far more than the displayed picture.
        return try {
            val planes = image.planes
            if (planes.isEmpty()) return true
            val plane = planes[0]
            val yBuf = plane.buffer ?: return true
            val crop = image.cropRect
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val cropW = crop.width()
            val cropH = crop.height()
            if (rowStride <= 0 || pixelStride <= 0 || cropW <= 0 || cropH <= 0) {
                return true
            }
            val limit = yBuf.limit()
            // Step rows/cols so roughly 4096 pixels are sampled.
            var step = 1
            while ((cropW / step).toLong() * (cropH / step).toLong() > 4096L) step++
            var min = 255
            var max = 0
            var sampled = false
            // 16-bit samples: the high byte carries the top 8 bits, which
            // is the right scale for the limited-range window test.
            val hiByteOffset = if (pixelStride == 2 &&
                yBuf.order() == java.nio.ByteOrder.LITTLE_ENDIAN
            ) {
                1
            } else {
                0
            }
            var row = 0
            while (row < cropH) {
                var col = 0
                while (col < cropW) {
                    val idx = (crop.top + row) * rowStride + (crop.left + col) * pixelStride +
                        hiByteOffset
                    if (idx >= 0 && idx < limit) {
                        val v = yBuf.get(idx).toInt() and 0xFF
                        if (v < min) min = v
                        if (v > max) max = v
                        sampled = true
                    }
                    col += step
                }
                row += step
            }
            if (!sampled) return true
            min >= 12 && max <= 239
        } catch (_: Exception) {
            true
        }
    }

    private fun yuv420ToNv21(
        image: Image,
        xOff: Int,
        yOff: Int,
        srcW: Int,
        srcH: Int,
        outW: Int,
        outH: Int,
        expandLimitedRange: Boolean
    ): ByteArray? {
        return try {
            // Guard the outW*outH*3/2 allocation against Int overflow.
            if (outW.toLong() * outH.toLong() * 3L / 2L > Int.MAX_VALUE) return null
            if (srcW <= 0 || srcH <= 0 || outW <= 0 || outH <= 0) return null
            val planes = image.planes
            if (planes.size < 3) return null
            val nv21Size = outW * outH + outW * outH / 2
            val nv21 = synchronized(nv21Lock) {
                val cached = nv21Cache
                if (cached != null && cached.size == nv21Size) {
                    cached
                } else {
                    ByteArray(nv21Size).also { nv21Cache = it }
                }
            }
            val yBuf = planes[0].buffer
            val yStride = planes[0].rowStride
            val yPix = planes[0].pixelStride
            // 10-bit planes (P010 and friends) store each sample in a 16-bit
            // slot with the valid bits at the top: reading the low byte
            // alone yields near-black noise, which used to sail through as
            // a "static" loop. Luma pixelStride 2 plus interleaved 16-bit
            // chroma pairs (stride 4) is the tell; luma stride 2 alone also
            // occurs on some 8-bit vendor layouts and must stay 8-bit.
            val sixteenBit = yPix == 2 &&
                maxOf(planes[1].pixelStride, planes[2].pixelStride) >= 4
            val yOrderBig = yBuf.order() == java.nio.ByteOrder.BIG_ENDIAN
            var pos = 0
            // Precompute the source column for every output column once:
            // the old per-pixel Long division dominated conversion time
            // on large frames (the single biggest decode hotspot).
            val xMap = IntArray(outW) { xOff + (it.toLong() * srcW / outW).toInt() }
            if (!expandLimitedRange && !sixteenBit && yPix == 1 && outW == srcW) {
                // Identity scale, native-range, packed luma: bulk-copy rows.
                val dup = yBuf.duplicate()
                for (outY in 0 until outH) {
                    val rowBase = (yOff + outY) * yStride
                    dup.position(rowBase)
                    dup.get(nv21, pos, outW)
                    pos += outW
                }
            } else {
                for (outY in 0 until outH) {
                    val srcY = yOff + (outY.toLong() * srcH / outH).toInt()
                    val rowBase = srcY * yStride
                    if (sixteenBit) {
                        for (outX in 0 until outW) {
                            val idx = rowBase + xMap[outX] * 2
                            val hi = (if (yOrderBig) yBuf.get(idx) else yBuf.get(idx + 1)).toInt() and 0xFF
                            val lo = (if (yOrderBig) yBuf.get(idx + 1) else yBuf.get(idx)).toInt() and 0xFF
                            val y = ((hi shl 8 or lo) shr 6) shr 2
                            nv21[pos + outX] = if (expandLimitedRange) LIMITED_Y[y] else y.toByte()
                        }
                    } else if (expandLimitedRange) {
                        for (outX in 0 until outW) {
                            val y = yBuf.get(rowBase + xMap[outX] * yPix).toInt() and 0xFF
                            nv21[pos + outX] = LIMITED_Y[y]
                        }
                    } else {
                        for (outX in 0 until outW) {
                            nv21[pos + outX] = yBuf.get(rowBase + xMap[outX] * yPix)
                        }
                    }
                    pos += outW
                }
            }
            val uBuf = planes[1].buffer
            val vBuf = planes[2].buffer
            val uRow = planes[1].rowStride
            val vRow = planes[2].rowStride
            val uPix = planes[1].pixelStride
            val vPix = planes[2].pixelStride
            val uOrderBig = uBuf.order() == java.nio.ByteOrder.BIG_ENDIAN
            val vOrderBig = vBuf.order() == java.nio.ByteOrder.BIG_ENDIAN
            val cw = outW / 2
            val ch = outH / 2
            val cxMap = IntArray(cw) { (xOff + ((it * 2).toLong() * srcW / outW).toInt()) / 2 }
            // In 16-bit mode the chroma sample width follows its stride:
            // stride 4 = interleaved 16-bit pairs (P010 semi-planar),
            // stride 2 = planar 16-bit. 8-bit semi-planar keeps stride 2
            // on both chroma planes but one-byte samples, hence the gate
            // on the luma stride above.
            val cSixteen = sixteenBit
            val cStep = if (cSixteen) maxOf(uPix, 2) else uPix
            for (row in 0 until ch) {
                val srcY = (yOff + ((row * 2).toLong() * srcH / outH).toInt()) / 2
                val uBase = srcY * uRow
                val vBase = srcY * vRow
                val o0 = pos + row * outW
                for (col in 0 until cw) {
                    val srcX = cxMap[col]
                    val o = o0 + col * 2
                    if (cSixteen) {
                        val ui = uBase + srcX * cStep
                        val vi = vBase + srcX * maxOf(vPix, 2)
                        val uHi = (if (uOrderBig) uBuf.get(ui) else uBuf.get(ui + 1)).toInt() and 0xFF
                        val uLo = (if (uOrderBig) uBuf.get(ui + 1) else uBuf.get(ui)).toInt() and 0xFF
                        val vHi = (if (vOrderBig) vBuf.get(vi) else vBuf.get(vi + 1)).toInt() and 0xFF
                        val vLo = (if (vOrderBig) vBuf.get(vi + 1) else vBuf.get(vi)).toInt() and 0xFF
                        val u = (((uHi shl 8 or uLo) shr 6) shr 2).coerceIn(0, 255)
                        val v = (((vHi shl 8 or vLo) shr 6) shr 2).coerceIn(0, 255)
                        if (expandLimitedRange) {
                            nv21[o] = LIMITED_C[v]
                            nv21[o + 1] = LIMITED_C[u]
                        } else {
                            nv21[o] = v.toByte()
                            nv21[o + 1] = u.toByte()
                        }
                    } else {
                        val v = vBuf.get(vBase + srcX * vPix).toInt() and 0xFF
                        val u = uBuf.get(uBase + srcX * uPix).toInt() and 0xFF
                        if (expandLimitedRange) {
                            nv21[o] = LIMITED_C[v]
                            nv21[o + 1] = LIMITED_C[u]
                        } else {
                            nv21[o] = v.toByte()
                            nv21[o + 1] = u.toByte()
                        }
                    }
                }
            }
            nv21
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Out of memory converting a video frame", e)
            null
        } catch (_: Exception) {
            null
        }
    }

    /** Whether the decoder's current stream still needs limited→full expansion. */
    private class RangeState(var expand: Boolean?)

    companion object {
        private const val TAG = "LivingFrameCodec"

        /** Limited-range luma (16..235) to full-range (0..255). */
        private val LIMITED_Y = ByteArray(256) { i ->
            (((i - 16) * 255 + 109) / 219).coerceIn(0, 255).toByte()
        }

        /** Limited-range chroma (16..240, centred at 128) to full range. */
        private val LIMITED_C = ByteArray(256) { i ->
            (((i - 128) * 255 + 112) / 224 + 128).coerceIn(0, 255).toByte()
        }
    }
}