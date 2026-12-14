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

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Pure math: playback order, render budgeting, shuffle. No Android dependencies. */
object LivingFrameEngine {

    /** Hard ceiling for one resampled display sequence (allocation guard). */
    const val MAX_DISPLAY_TICKS = 7_200

    /**
     * Child order for the widget's flipper. BOOMERANG replays the middle
     * frames backwards (0..n-1, n-2..1) so the loop seam has no duplicate.
     */
    fun playbackOrder(frameCount: Int, mode: LivingFrameLoopMode): List<Int> {
        if (frameCount <= 1) return listOf(0)
        val forward = (0 until frameCount).toList()
        return when (mode) {
            LivingFrameLoopMode.LOOP -> forward
            LivingFrameLoopMode.BOOMERANG ->
                if (frameCount == 2) forward else forward + (frameCount - 2 downTo 1).toList()
        }
    }

    fun loopDurationMs(
        frameCount: Int,
        fps: Int,
        mode: LivingFrameLoopMode,
        speed: Float = LivingFrameSpeed.DEFAULT
    ): Long {
        val steps = playbackOrder(frameCount, mode).size
        val source = LivingFrameFps.snap(fps).coerceAtLeast(1)
        val multiplier = LivingFrameSpeed.snap(speed)
        return (steps * 1000.0 / (source * multiplier)).roundToLong()
    }

    /**
     * Flipper rate for a set. The user's fps is a ceiling: running the
     * flipper faster than `sourceFps × speed` only repeats frames, which
     * costs binder transactions and host redraws for zero extra motion. So
     * the flipper runs at the rate the content needs, or at the user's
     * ceiling when that is lower (decimating frames to save battery).
     *
     * The layout picked for the widget MUST use this same value, because
     * [displaySequence] is resampled for exactly this flipper interval.
     */
    /** Exact source rate in milli-fps, falling back to the snapped legacy rate. */
    fun sourceRateMilli(frame: LivingFrame): Int =
        if (frame.capturedFpsMilli > 0L) {
            // Threshold must match LivingFrameValidation.normalize, which
            // preserves legitimate sub-1fps rates (2 frames over 10 s).
            // Discarding them here played such sets at the fallback rate.
            frame.capturedFpsMilli.coerceAtMost(120_000L).toInt()
        } else {
            frame.sourceFps * 1000
        }

    fun playbackFpsExact(sourceMilli: Int, requestedFps: Int, speed: Float): Int =
        minOf(
            LivingFrameFps.snap((sourceMilli / 1000.0 * LivingFrameSpeed.snap(speed)).toFloat()),
            LivingFrameFps.snap(requestedFps)
        ).coerceAtLeast(1)

    fun playbackFps(sourceFps: Int, requestedFps: Int, speed: Float): Int =
        playbackFpsExact(sourceFps * 1000, requestedFps, speed)

    fun playbackFps(frame: LivingFrame): Int =
        playbackFpsExact(sourceRateMilli(frame), frame.fps, frame.speed)

    /**
     * Frames the widget should actually display for [displayFps] and [speed].
     *
     * Speed is a resampling multiplier, not a stored-frame edit. At 2× a
     * 10-frame / 30 fps loop becomes 5 display frames; at 0.5× it becomes 20.
     * Sampling follows the flipper's real interval ([LivingFrameFps.actualRate])
     * and picks the source frame at the centre of each display slot, so
     * duplicates and drops are spread evenly instead of bunching up.
     * The returned list contains source frame indices in order and already
     * includes the boomerang return path.
     */
    fun displaySequence(
        frameCount: Int,
        sourceFps: Int,
        displayFps: Int,
        speed: Float,
        mode: LivingFrameLoopMode
    ): List<Int> = displaySequenceExact(
        frameCount,
        LivingFrameFps.snap(sourceFps) * 1000,
        displayFps,
        speed,
        mode
    )

    fun displaySequenceExact(
        frameCount: Int,
        sourceMilli: Int,
        displayFps: Int,
        speed: Float,
        mode: LivingFrameLoopMode,
        smoothCadence: Boolean = false
    ): List<Int> {
        val base = playbackOrder(frameCount, mode)
        if (base.size <= 1) return base
        val source = (if (sourceMilli <= 0) 1000 else sourceMilli) / 1000.0
        val display = LivingFrameFps.snap(displayFps).coerceAtLeast(1)
        val multiplier = LivingFrameSpeed.snap(speed).toDouble()
        // Source frames consumed per flipper tick.
        var step = source * multiplier / LivingFrameFps.actualRate(display)
        // Smooth-cadence mode (no synced audio): when the flipper rate is
        // within ~3% of the content rate, resampling to keep the duration
        // mathematically exact spends the integer-ms rate error as a
        // periodic dropped/duplicated frame — a visible hitch whose
        // frequency grows with fps (every 0.85 s at 60 fps). Playing every
        // frame once per loop is perfectly regular at the cost of a
        // uniform <=2% speed error, which reads far better. Audio sets
        // keep exact-duration resampling so picture stays married to sound.
        if (smoothCadence && step in 0.97..1.03) return base
        // Hard cap before allocation: corrupt milli values (e.g. 1) with a
        // large boomerang base would otherwise try to build millions of steps.
        var count = (base.size / step).roundToInt().coerceIn(1, MAX_DISPLAY_TICKS)
        if (count >= MAX_DISPLAY_TICKS && base.size / step > MAX_DISPLAY_TICKS) {
            // Clamping the count alone would truncate the sampled range
            // (only the first part of the loop played, then wrap). Widen
            // the step so the whole loop still plays, just coarser.
            step = base.size / MAX_DISPLAY_TICKS.toDouble()
            count = MAX_DISPLAY_TICKS
        }
        val positions = List(count) { i ->
            // Sample modulo the loop length: at extreme decimation the centre
            // of the only display slot lies past the end of the base order, and
            // clamping would pin every loop to the last frame. Wrapping keeps
            // the sampled position spread across the loop instead.
            floor((i + 0.5) * step + 1e-9).toInt() % base.size
        }
        val result = positions.map { base[it.coerceAtLeast(0)] }
        // Drop the closing tick only when it wrapped back to loop position 0
        // (a genuine duplicate of tick 0). Keying on source-index equality
        // misfires for BOOMERANG, whose endpoints legitimately coincide.
        return if (result.size > 1 && positions.last().coerceAtLeast(0) == 0) {
            result.dropLast(1)
        } else {
            result
        }
    }

    /**
     * Source bitmap size needed to draw [sourceWidth]×[sourceHeight] into an
     * [outW]×[outH] widget without upscaling.
     *
     * A widget is not a square. Asking the decoder for `max(outW, outH)` is
     * enough for FIT, but wrong for FILL on a portrait widget showing a
     * landscape clip: the crop keeps only the middle of the source, so the
     * source's *longest* side must be larger than the widget's short side.
     * For a 466×473 widget and a 16:9 clip that is 841 px, not 473 px.
     */
    fun requiredSourceSide(
        outW: Int,
        outH: Int,
        sourceWidth: Int,
        sourceHeight: Int,
        fit: LivingFrameFit
    ): Int {
        val w = outW.coerceAtLeast(2)
        val h = outH.coerceAtLeast(2)
        val sw = sourceWidth.coerceAtLeast(1)
        val sh = sourceHeight.coerceAtLeast(1)
        if (fit == LivingFrameFit.FIT) return maxOf(w, h)
        val sourceAspect = sw / sh.toFloat()
        val destAspect = w / h.toFloat()
        val required = if (sourceAspect > destAspect) {
            h * sourceAspect
        } else {
            w / sourceAspect
        }
        return ceil(required).toInt().coerceAtLeast(1)
    }

    /** Real-time length of a display sequence; used by previews and summaries. */
    fun displayDurationMs(
        frameCount: Int,
        sourceFps: Int,
        displayFps: Int,
        speed: Float,
        mode: LivingFrameLoopMode,
        transition: LivingFrameLoopTransition = LivingFrameLoopTransition.NONE
    ): Long {
        val frames = displaySteps(
            frameCount, sourceFps, displayFps, speed, mode, transition
        ).size
        return frames.toLong() * LivingFrameFps.intervalMs(displayFps)
    }

    fun displayDurationMs(frame: LivingFrame, displayFps: Int): Long {
        val frames = displaySteps(frame, displayFps).size
        return frames.toLong() * LivingFrameFps.intervalMs(displayFps)
    }

    /**
     * One flipper child. Normal frames are `from == to`; seam frames blend the
     * last source frame into the first. [mix] is 0 for normal frames and
     * (0, 1) for a blend.
     */
    data class DisplayStep(
        val from: Int,
        val to: Int,
        val mix: Float
    ) {
        val blended: Boolean get() = from != to && mix > 0f
    }

    /** Target length of the loop-seam crossfade. */
    const val LOOP_SEAM_MS = 200

    /**
     * Number of extra blend children needed to fade the seam over roughly
     * [LOOP_SEAM_MS]. The wrap back to the first frame completes the last
     * step, so this is one less than the number of flipper intervals in the
     * fade. At least one blend child is always produced, so a slow loop still
     * softens instead of snapping.
     */
    fun seamStepCount(displayFps: Int): Int {
        val interval = LivingFrameFps.intervalMs(displayFps).coerceAtLeast(1)
        return ((LOOP_SEAM_MS.toFloat() / interval).roundToInt() - 1).coerceAtLeast(1)
    }

    /**
     * Playback children, including the loop-seam crossfade. BOOMERANG already
     * has matching endpoints, and a single-frame or identical-endpoint loop
     * has nothing to fade, so those ignore [transition].
     */
    fun displaySteps(
        frameCount: Int,
        sourceFps: Int,
        displayFps: Int,
        speed: Float,
        mode: LivingFrameLoopMode,
        transition: LivingFrameLoopTransition
    ): List<DisplayStep> = displayStepsExact(
        frameCount,
        LivingFrameFps.snap(sourceFps) * 1000,
        displayFps,
        speed,
        mode,
        transition
    )

    fun displayStepsExact(
        frameCount: Int,
        sourceMilli: Int,
        displayFps: Int,
        speed: Float,
        mode: LivingFrameLoopMode,
        transition: LivingFrameLoopTransition,
        smoothCadence: Boolean = false
    ): List<DisplayStep> {
        val base = displaySequenceExact(frameCount, sourceMilli, displayFps, speed, mode, smoothCadence)
        val normal = base.map { DisplayStep(it, it, 0f) }
        if (transition == LivingFrameLoopTransition.NONE) return normal
        if (mode == LivingFrameLoopMode.BOOMERANG || base.size < 8) return normal
        val first = base.first()
        val last = base.last()
        if (first == last) return normal
        // Reserve a few tail ticks for the dissolve instead of appending:
        // total duration stays identical to NONE. The reserved frames walk
        // as blend sources (each blends FROM its own picture into the
        // loop's first frame) so no source frame is dropped — blending
        // every reserved tick from `last` silently ate the tail frames.
        // Capped at 3 so short loops never become mostly crossfade.
        val reserved = seamStepCount(displayFps)
            .coerceIn(1, 3)
            .coerceAtMost(base.size / 4)
        if (reserved < 1) return normal
        val kept = base.dropLast(reserved)
        val seam = List(reserved) { i ->
            DisplayStep(
                base[base.size - reserved + i],
                first,
                (i + 1f) / (reserved + 1f)
            )
        }
        return kept.map { DisplayStep(it, it, 0f) } + seam
    }

    fun displaySteps(
        frame: LivingFrame,
        displayFps: Int = playbackFps(frame)
    ): List<DisplayStep> = displayStepsExact(
        frame.frameCount,
        sourceRateMilli(frame),
        displayFps,
        frame.speed,
        frame.loopMode,
        frame.loopTransition,
        // Exact-duration resampling exists to keep picture married to the
        // extracted audio loop (LOOP + hasAudio). Every other set plays
        // smoother with uniform cadence at a <=2% rate error.
        smoothCadence = !(frame.hasAudio && frame.loopMode == LivingFrameLoopMode.LOOP)
    )

    /** Rotate a loop so [first] becomes child 0; used when resuming from a pause. */
    fun rotateSteps(steps: List<DisplayStep>, first: Int): List<DisplayStep> {
        if (steps.size <= 1) return steps
        val i = first.coerceIn(0, steps.lastIndex)
        if (i == 0) return steps
        return steps.subList(i, steps.size) + steps.subList(0, i)
    }

    /**
     * Find the display step closest to a saved pause point. Fps, speed or a
     * resize can change the step list while a widget is paused; the paused
     * look should survive that instead of jumping to frame 0.
     */
    fun nearestStepIndex(steps: List<DisplayStep>, from: Int, to: Int, mix: Float): Int {
        if (steps.isEmpty()) return 0
        var best = 0
        var bestScore = Float.MAX_VALUE
        steps.forEachIndexed { index, step ->
            val score = when {
                step.from == from && step.to == to -> abs(step.mix - mix)
                step.from == from -> 1f + abs(step.mix - mix)
                else -> 2f + abs(step.mix - mix)
            }
            if (score < bestScore) {
                bestScore = score
                best = index
            }
        }
        return best
    }

    /** Baked corner radius in output pixels, before the ImageView scales it back. */
    data class CornerRadii(val rx: Float, val ry: Float)

    /**
     * Corner radius for a bitmap that will be drawn into a [widthPx]×
     * [heightPx] view. [densityX]/[densityY] already include `outPx /
     * widgetPx`, so when the view scales the bitmap back to widget size the
     * radius lands on the configured dp at every resolution and aspect ratio.
     */
    fun cornerRadii(
        cornerDp: Int,
        densityX: Float,
        densityY: Float,
        widthPx: Int,
        heightPx: Int
    ): CornerRadii {
        if (cornerDp <= 0) return CornerRadii(0f, 0f)
        val maxRx = widthPx.coerceAtLeast(1) / 2f
        val maxRy = heightPx.coerceAtLeast(1) / 2f
        return CornerRadii(
            rx = (cornerDp * densityX.coerceAtLeast(0f)).coerceIn(0f, maxRx),
            ry = (cornerDp * densityY.coerceAtLeast(0f)).coerceIn(0f, maxRy)
        )
    }

    /** Density for a bitmap that scales [outPx] → [widgetPx] in the view. */
    fun densityScale(density: Float, outPx: Int, widgetPx: Int): Float =
        density * outPx.coerceAtLeast(1) / widgetPx.coerceAtLeast(1)

    /**
     * How a widget gets rendered so the RemoteViews fit the system's bitmap
     * memory ceiling. [bytes] counts every child bitmap in the RemoteViews,
     * including seam blends and the duplicates a boomerang order creates.
     * [frames] is the number of flipper children (not the number of stored
     * source frames).
     */
    data class RenderPlan(
        val scale: Float,
        val step: Int,
        val rgb565: Boolean,
        val frames: Int,
        val outW: Int,
        val outH: Int,
        val bytes: Long,
        val effectiveFps: Int,
        val transition: Boolean = false
    ) {
        val reduced: Boolean get() = scale < 0.999f || step > 1 || rgb565
    }

    private val SCALES = floatArrayOf(
        1f, 0.9f, 0.8f, 0.7f, 0.6f, 0.55f, 0.5f, 0.4f, 0.33f, 0.25f, 0.2f, 0.15f, 0.1f
    )

    /** Binder/serialization cost per child; without it tiny budgets are fictional. */
    private const val FRAME_OVERHEAD_BYTES = 1024L

    /** Below this fps a static push is no better than a slideshow. */
    const val MIN_STATIC_FPS = 8

    /**
     * A static push must stay close to the widget's real pixel size. Below
     * this a video is visibly soft next to the launcher's own UI; streaming
     * (even at a reduced size) keeps the motion smooth and avoids locking a
     * blurry copy into the launcher forever.
     */
    const val MIN_STATIC_SCALE = 0.55f

    /**
     * A 900-child RemoteViews would be enormous regardless of the bitmap
     * budget. 360 children is 12 s at 30 fps (or 30 s at 12 fps).
     */
    const val MAX_STATIC_CHILDREN = 360

    /**
     * Sharpness-first static planner: try the requested rate first, then each
     * lower supported rate, and return the first one that fits at or above
     * [minScale]. Repeated display steps share one bitmap, so the byte budget
     * counts unique pictures rather than every flipper child.
     *
     * Returns null when no rate meets [minFps] and [minScale]; callers stream
     * in that case instead of pinning a soft copy into the launcher. The
     * transition is included in the byte count, so enabling Fade/Blur can
     * legitimately tip a clip over the line.
     */
    fun planStatic(
        frameCount: Int,
        sourceFps: Int,
        speed: Float,
        requestedFps: Int,
        widthPx: Int,
        heightPx: Int,
        opaque: Boolean,
        budgetBytes: Long,
        loopMode: LivingFrameLoopMode,
        transition: LivingFrameLoopTransition = LivingFrameLoopTransition.NONE,
        minFps: Int = MIN_STATIC_FPS,
        minScale: Float = MIN_STATIC_SCALE,
        sourceMilli: Int = 0,
        smoothCadence: Boolean = false,
        deepDecimation: Boolean = false
    ): RenderPlan? {
        val n = frameCount.coerceAtLeast(1)
        if (n <= 1) return null
        // Unknown source rate (legacy 0/0): fabricating 1 fps would never
        // fit statically; let the caller stream instead.
        if (sourceMilli <= 0 && sourceFps <= 0) return null
        val budget = budgetBytes.coerceAtLeast(0L)
        val width = widthPx.coerceAtLeast(2)
        val height = heightPx.coerceAtLeast(2)
        // Never play faster than the user asked: minFps is the floor for
        // lowering a faster request, not a reason to raise a slow one.
        val top = LivingFrameFps.snap(requestedFps).coerceAtLeast(1)
        val floor = minOf(minFps, top).coerceAtLeast(1)
        // Planner may decimate for budget/child-cap, but normally not below
        // a third of the requested rate (and never below MIN_STATIC_FPS):
        // past that the cadence judders worse than streaming at full rate.
        // Deep decimation (only when the caller asks) drops that third-rate
        // guard down to MIN_STATIC_FPS: a correct-duration loop shown at
        // 8 fps still beats streaming on hosts that visibly mishandle
        // per-frame view loads. The floor must never exceed `top` itself,
        // or slow requests (<=6 fps) would have no candidate rate at all.
        val decimationFloor =
            if (deepDecimation) minOf(top, MIN_STATIC_FPS)
            else minOf(top, maxOf(MIN_STATIC_FPS, top / 3))
        for (rate in LivingFrameFps.STEPS.filter { it in floor..top }.sortedDescending()) {
            if (rate < decimationFloor) break
            val steps = if (sourceMilli > 0) {
                displayStepsExact(n, sourceMilli, rate, speed, loopMode, transition, smoothCadence)
            } else {
                displaySteps(n, sourceFps, rate, speed, loopMode, transition)
            }
            // Child count and unique bitmap count are different limits: a
            // 60 fps request over a 12 fps source repeats each picture five
            // times, which is one bitmap but five RemoteViews children.
            if (steps.size > MAX_STATIC_CHILDREN) continue
            // Budget by CHILDREN, not unique pictures: RemoteViews marshalling
            // copies the bitmap bytes into the parcel once per child (the
            // same Bitmap object added 300 times parcels 300 times), and the
            // host ceiling/transaction limits bind on that total. Unique
            // counting underpriced duplicate-heavy resamples ~2x, then the
            // push was rejected and everything re-rendered at half budgets.
            val bitmaps = steps.size
            val plan = bestFit(
                children = steps.size,
                bitmaps = bitmaps,
                width = width,
                height = height,
                opaque = opaque,
                budget = budget,
                fps = rate,
                minScale = minScale,
                transition = transition != LivingFrameLoopTransition.NONE
            ) ?: continue
            // Rates are descending, so the first fit is the smoothest loop
            // that still clears the sharpness floor.
            return plan
        }
        return null
    }

    /** One still image, scaled only as far as the budget requires. */
    fun planStill(
        widthPx: Int,
        heightPx: Int,
        opaque: Boolean,
        budgetBytes: Long
    ): RenderPlan {
        val width = widthPx.coerceAtLeast(2)
        val height = heightPx.coerceAtLeast(2)
        val budget = budgetBytes.coerceAtLeast(0L)
        return bestFit(
            children = 1,
            width = width,
            height = height,
            opaque = opaque,
            budget = budget,
            fps = 1,
            minScale = 0.1f,
            transition = false
        ) ?: oneFramePlan(width, height, opaque, 1, budget)
    }

    private fun bestFit(
        children: Int,
        width: Int,
        height: Int,
        opaque: Boolean,
        budget: Long,
        fps: Int,
        minScale: Float,
        transition: Boolean,
        bitmaps: Int = children
    ): RenderPlan? {
        for (scale in SCALES) {
            if (scale < minScale) break
            val w = (width * scale).roundToInt().coerceAtLeast(2)
            val h = (height * scale).roundToInt().coerceAtLeast(2)
            val formats = if (opaque) listOf(false, true) else listOf(false)
            for (is565 in formats) {
                val bpp = if (is565) 2L else 4L
                val bytes = bitmaps.toLong() *
                        (w.toLong() * h * bpp + FRAME_OVERHEAD_BYTES)
                if (bytes <= budget) {
                    return RenderPlan(
                        scale = scale,
                        step = 1,
                        rgb565 = is565,
                        frames = children,
                        outW = w,
                        outH = h,
                        bytes = bytes,
                        effectiveFps = fps,
                        transition = transition
                    )
                }
            }
        }
        return null
    }

    private fun oneFramePlan(
        width: Int,
        height: Int,
        opaque: Boolean,
        fps: Int,
        budget: Long
    ): RenderPlan {
        val bpp = if (opaque) 2L else 4L
        val available = (budget - FRAME_OVERHEAD_BYTES).coerceAtLeast(0L)
        if (available < bpp * 4L) {
            return RenderPlan(
                scale = 0.1f, step = 1, rgb565 = opaque,
                frames = 1, outW = 2, outH = 2,
                bytes = (2L * 2L * bpp) + FRAME_OVERHEAD_BYTES,
                effectiveFps = fps
            )
        }
        val scale = sqrt(
            available.toDouble() / (bpp.toDouble() * width.toDouble() * height.toDouble())
        )
        var w = (width * scale).toInt().coerceIn(2, width)
        var h = (height * scale).toInt().coerceIn(2, height)
        // Coercing an extreme aspect ratio up to 2 px can overshoot again.
        // Shrink the long side until the rectangle fits this budget.
        while (w > 2 && w.toLong() * h * bpp + FRAME_OVERHEAD_BYTES > budget) w--
        while (h > 2 && w.toLong() * h * bpp + FRAME_OVERHEAD_BYTES > budget) h--
        val bytes = w.toLong() * h * bpp + FRAME_OVERHEAD_BYTES
        return RenderPlan(
            scale = (w.toFloat() / width).coerceIn(0.001f, 1f),
            step = 1, rgb565 = opaque,
            frames = 1, outW = w, outH = h, bytes = bytes,
            effectiveFps = fps
        )
    }

    /**
     * Mean absolute per-cell difference between two same-size luminance
     * grids (import motion detection). 0 means identical frames.
     */
    fun meanAbsDiff(a: IntArray, b: IntArray): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        val n = minOf(a.size, b.size)
        var sum = 0
        for (i in 0 until n) sum += kotlin.math.abs(a[i] - b[i])
        return sum / n
    }

    /** Deterministic shuffle cycle: same widget + cycle always gives the same order. */
    fun shuffleOrder(count: Int, seed: Long): List<Int> =
        (0 until count).shuffled(java.util.Random(seed))

    /**
     * Slideshow cursor → photo index. [position] only ever increases; each
     * cycle through [count] photos is its own shuffle, and a cycle never
     * starts on the photo the previous one ended on.
     */
    fun slideIndex(position: Int, count: Int, shuffle: Boolean, seed: Long): Int {
        if (count <= 1) return 0
        val pos = position.coerceAtLeast(0)
        if (!shuffle || count == 2) return pos % count
        val cycle = pos / count
        val inCycle = pos % count
        val order = shuffleOrder(count, seed + cycle).toMutableList()
        if (cycle > 0) {
            val prevLast = shuffleOrder(count, seed + cycle - 1).last()
            if (order[0] == prevLast) {
                val t = order[0]; order[0] = order[1]; order[1] = t
            }
        }
        return order[inCycle]
    }
}