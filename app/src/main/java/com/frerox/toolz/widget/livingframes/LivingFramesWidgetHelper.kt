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

package com.frerox.toolz.widget.livingframes

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.livingframes.LivingFrame
import com.frerox.toolz.data.livingframes.LivingFrameEngine
import com.frerox.toolz.data.livingframes.LivingFrameFps
import com.frerox.toolz.data.livingframes.LivingFrameLoopMode
import com.frerox.toolz.data.livingframes.LivingFrameLoopTransition
import com.frerox.toolz.data.livingframes.LivingFrameQuality
import com.frerox.toolz.data.livingframes.LivingFrameRenderer
import com.frerox.toolz.data.livingframes.LivingFrameResolution
import com.frerox.toolz.data.livingframes.LivingFrameTapAction
import com.frerox.toolz.data.livingframes.LivingFrameType
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.livingframes.LivingFrameTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Builds and pushes widget RemoteViews.
 *
 * Model: a widget is pushed ONCE per change. For animated sets the RemoteViews
 * carry every frame inside a ViewFlipper and the launcher advances it on its
 * own clock — no foreground service, no per-frame Binder traffic, nothing
 * running while the launcher is hidden. Pushes only happen on: pin, setting
 * change, resize, slideshow tick, pause/resume.
 *
 * Static ViewFlipper playback is preferred whenever a clip fits the
 * RemoteViews bitmap budget. All children arrive in the same push, so the
 * launcher can never miss a frame and show frame zero; the adapter path is
 * only used for long clips or budgets too small to render a sharp loop.
 */
object LivingFramesWidgetHelper {

    const val ACTION_NEXT = "com.frerox.toolz.LIVING_FRAME_NEXT"
    const val ACTION_SLIDE_ADVANCE = "com.frerox.toolz.LIVING_FRAME_SLIDE"
    const val ACTION_PAUSE_PLAY = "com.frerox.toolz.LIVING_FRAME_PAUSE_PLAY"
    const val ACTION_PLAY_AUDIO = "com.frerox.toolz.LIVING_FRAME_PLAY_AUDIO"
    const val EXTRA_WIDGET_ID = "living_frame_widget_id"
    const val EXTRA_STEP_FROM = "living_frame_step_from"
    const val EXTRA_STEP_TO = "living_frame_step_to"
    const val EXTRA_STEP_MIX = "living_frame_step_mix"
    const val EXTRA_START_INDEX = "living_frame_start_index"
    const val EXTRA_FRAME_ID = "living_frame_id"
    const val EXTRA_SPEED = "living_frame_speed"
    const val EXTRA_TITLE = "living_frame_title"
    const val EXTRA_AUDIO_POSITION_MS = "living_frame_audio_pos_ms"
    const val EXTRA_AUDIO_STEP_COUNT = "living_frame_audio_step_count"
    const val EXTRA_AUDIO_INTERVAL_MS = "living_frame_audio_interval_ms"
    const val EXTRA_AUDIO_START_INDEX = "living_frame_audio_start_index"
    private const val TAG = "LivingFramesWidget"

    /** See displayFps in push(): host flippers cannot hold sub-vsync cadence. */
    const val MAX_WIDGET_FLIP_FPS = 30

    /**
     * Bump when rendering changes in a way that invalidates already-pushed
     * RemoteViews. The hourly watchdog re-renders older widgets once.
     * 9: push now prefers deep-decimated static over streaming, so
     * already-streamed widgets must re-render once to pick it up.
     */
    const val RENDER_VERSION = 9

    /**
     * Last-resort static floor for launchers that reject collection widgets.
     * Normal pushes never go below [LivingFrameEngine.MIN_STATIC_SCALE].
     */
    private const val RELAXED_STATIC_SCALE = 0.4f

    // -- widget geometry ------------------------------------------------------

    /**
     * Kept for callers that only need a best-effort list. Use
     * [allWidgetIdsOrNull] when an empty list must not be confused with a
     * failed binder call (the watchdog used to prune every binding on error).
     */
    fun allWidgetIds(context: Context): IntArray = allWidgetIdsOrNull(context) ?: intArrayOf()

    fun allWidgetIdsOrNull(context: Context): IntArray? = try {
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, LivingFramesWidgetReceiver::class.java))
    } catch (_: Exception) {
        null
    }

    /**
     * Widget size in dp as the launcher reports it. Android's contract gives
     * portrait dimensions through MIN_WIDTH/MAX_HEIGHT and landscape through
     * MAX_WIDTH/MIN_HEIGHT; using only the portrait pair squashes landscape
     * widgets.
     */
    fun widgetSizeDp(context: Context, mgr: AppWidgetManager, appWidgetId: Int): Pair<Int, Int> {
        val o = try {
            mgr.getAppWidgetOptions(appWidgetId)
        } catch (_: Exception) {
            null
        }
        return sizeDpFromOptions(context, o)
    }

    /**
     * Size in dp from an options bundle. Split out so the options-changed
     * callback can read the NEW size from its `newOptions` argument instead
     * of racing the manager's stored copy.
     */
    fun sizeDpFromOptions(context: Context, o: Bundle?): Pair<Int, Int> {
        val minW = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxW = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val minH = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxH = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        val portrait =
            context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val w = if (portrait) {
            minW.takeIf { it > 0 } ?: maxW
        } else {
            maxW.takeIf { it > 0 } ?: minW
        }
        val h = if (portrait) {
            maxH.takeIf { it > 0 } ?: minH
        } else {
            minH.takeIf { it > 0 } ?: maxH
        }
        return (if (w > 0) w else 150) to (if (h > 0) h else 150)
    }

    fun widgetSizePx(
        context: Context,
        mgr: AppWidgetManager,
        appWidgetId: Int
    ): Pair<Int, Int> {
        val d = context.resources.displayMetrics.density
        val (w, h) = widgetSizeDp(context, mgr, appWidgetId)
        return (w * d).roundToInt().coerceIn(96, 1600) to
                (h * d).roundToInt().coerceIn(96, 1600)
    }

    /** Launcher grid cells, e.g. "4×2" (standard 70dp-cell rule). */
    fun cellLabel(context: Context, appWidgetId: Int): String {
        val (w, h) = widgetSizeDp(
            context,
            AppWidgetManager.getInstance(context),
            appWidgetId
        )
        return "${((w + 30) / 70).coerceAtLeast(1)}×${((h + 30) / 70).coerceAtLeast(1)}"
    }

    /**
     * RemoteViews' bitmap-memory ceiling is expressed in screen-sized
     * allocations: 6 × width × height × 4 bytes per pixel. The old code
     * omitted the 4-byte pixel size, so it thought the budget was four times
     * smaller than it is and downscaled every large widget for no reason.
     * Keep 55% for binder serialization and ViewFlipper child overhead.
     */
    fun bitmapBudget(context: Context): Long {
        val dm = context.resources.displayMetrics
        val cap = (6.0 * dm.widthPixels.toDouble() * dm.heightPixels.toDouble() * 4.0)
            .toLong()
        return (cap * 0.55).toLong()
            .coerceAtLeast(minOf(256L * 1024, cap))
            .coerceAtMost(cap)
    }

    // -- layouts --------------------------------------------------------------

    /**
     * Single-RemoteViews fallback. Every frame is embedded in one ViewFlipper.
     * This is now the preferred path for every loop that fits the bitmap
     * budget; the adapter path is the fallback for long clips.
     */
    private fun flipperLayout(fps: Int): Int = when (fps) {
        1 -> R.layout.living_frames_widget_f1
        2 -> R.layout.living_frames_widget_f2
        4 -> R.layout.living_frames_widget_f4
        5 -> R.layout.living_frames_widget_f5
        6 -> R.layout.living_frames_widget_f6
        8 -> R.layout.living_frames_widget_f8
        10 -> R.layout.living_frames_widget_f10
        15 -> R.layout.living_frames_widget_f15
        20 -> R.layout.living_frames_widget_f20
        24 -> R.layout.living_frames_widget_f24
        25 -> R.layout.living_frames_widget_f25
        30 -> R.layout.living_frames_widget_f30
        40 -> R.layout.living_frames_widget_f40
        48 -> R.layout.living_frames_widget_f48
        50 -> R.layout.living_frames_widget_f50
        60 -> R.layout.living_frames_widget_f60
        else -> R.layout.living_frames_widget_f12
    }

    /**
     * Streaming layout. The AdapterViewFlipper asks the RemoteViewsService for
     * one frame at a time, so long/high-fps clips are never squashed into the
     * launcher's binder budget. flipInterval is XML-only, hence one layout per
     * supported rate.
     */
    private fun streamingLayout(fps: Int): Int = when (fps) {
        1 -> R.layout.living_frames_widget_stream_f1
        2 -> R.layout.living_frames_widget_stream_f2
        4 -> R.layout.living_frames_widget_stream_f4
        5 -> R.layout.living_frames_widget_stream_f5
        6 -> R.layout.living_frames_widget_stream_f6
        8 -> R.layout.living_frames_widget_stream_f8
        10 -> R.layout.living_frames_widget_stream_f10
        15 -> R.layout.living_frames_widget_stream_f15
        20 -> R.layout.living_frames_widget_stream_f20
        24 -> R.layout.living_frames_widget_stream_f24
        25 -> R.layout.living_frames_widget_stream_f25
        30 -> R.layout.living_frames_widget_stream_f30
        40 -> R.layout.living_frames_widget_stream_f40
        48 -> R.layout.living_frames_widget_stream_f48
        50 -> R.layout.living_frames_widget_stream_f50
        60 -> R.layout.living_frames_widget_stream_f60
        else -> R.layout.living_frames_widget_stream_f12
    }

    // -- tap handling ---------------------------------------------------------

    /**
     * PAUSE_PLAY needs a step for an exact freeze. Both widget paths now attach
     * a root pause intent: static children still carry exact steps, while the
     * root intent reconstructs the current step from the last render report.
     * Collection children cannot carry their own click PendingIntents, so the
     * root intent is the only reliable tap target there.
     */
    private fun effectiveTap(
        frame: LivingFrame,
        allowPause: Boolean,
        audioAvailable: Boolean = false
    ): LivingFrameTapAction {
        val action = frame.tapAction
        return when {
            action == LivingFrameTapAction.NEXT_FRAME && !frame.isSlideshow ->
                LivingFrameTapAction.OPEN_PREVIEW
            action == LivingFrameTapAction.PAUSE_PLAY && !allowPause ->
                LivingFrameTapAction.OPEN_PREVIEW
            action == LivingFrameTapAction.PLAY_AUDIO &&
                (frame.type != LivingFrameType.VIDEO ||
                    frame.loopMode == LivingFrameLoopMode.BOOMERANG ||
                    !audioAvailable) ->
                LivingFrameTapAction.OPEN_PREVIEW
            else -> action
        }
    }

    private fun tapIntent(
        context: Context,
        appWidgetId: Int,
        frame: LivingFrame,
        allowPause: Boolean,
        audioAvailable: Boolean = false,
        stepCount: Int = 0,
        intervalMs: Int = 0,
        startIndex: Int = 0
    ): PendingIntent? {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return when (val action = effectiveTap(frame, allowPause, audioAvailable)) {
            LivingFrameTapAction.NOTHING -> null
            LivingFrameTapAction.PAUSE_PLAY ->
                rootPauseIntent(context, appWidgetId)
            LivingFrameTapAction.PLAY_AUDIO ->
                rootAudioIntent(context, appWidgetId, frame, stepCount, intervalMs, startIndex)
            LivingFrameTapAction.NEXT_FRAME -> PendingIntent.getBroadcast(
                context, appWidgetId,
                Intent(context, LivingFramesActionReceiver::class.java).apply {
                    this.action = ACTION_NEXT
                    putExtra(EXTRA_WIDGET_ID, appWidgetId)
                }, flags
            )
            LivingFrameTapAction.OPEN_PREVIEW,
            LivingFrameTapAction.OPEN_TOOL -> PendingIntent.getActivity(
                context, appWidgetId,
                Intent(context, MainActivity::class.java).apply {
                    val route = if (action == LivingFrameTapAction.OPEN_TOOL) {
                        LivingFrameTools.routeOrNull(frame.tapTargetRoute)
                    } else {
                        null
                    }
                    putExtra(
                        MainActivity.EXTRA_NAVIGATE_TO,
                        route ?: Screen.LivingWidgets.route
                    )
                    this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }, flags
            )
        }
    }

    private fun rootAudioIntent(
        context: Context,
        appWidgetId: Int,
        frame: LivingFrame,
        stepCount: Int,
        intervalMs: Int,
        startIndex: Int
    ): PendingIntent {
        val intent = Intent(context, LivingFramesActionReceiver::class.java).apply {
            action = ACTION_PLAY_AUDIO
            data = Uri.parse("toolz://living-frames/audio/$appWidgetId/root")
            putExtra(EXTRA_WIDGET_ID, appWidgetId)
            putExtra(EXTRA_FRAME_ID, frame.id)
            putExtra(EXTRA_SPEED, frame.speed)
            putExtra(EXTRA_TITLE, frame.name)
            putExtra(EXTRA_AUDIO_STEP_COUNT, stepCount)
            putExtra(EXTRA_AUDIO_INTERVAL_MS, intervalMs)
            putExtra(EXTRA_AUDIO_START_INDEX, startIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            appWidgetId * 4096 + 4094,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun audioIntent(
        context: Context,
        appWidgetId: Int,
        frame: LivingFrame,
        childIndex: Int,
        absIndex: Int,
        stepCount: Int,
        intervalMs: Int,
        startIndex: Int
    ): PendingIntent {
        val intent = Intent(context, LivingFramesActionReceiver::class.java).apply {
            action = ACTION_PLAY_AUDIO
            data = Uri.parse("toolz://living-frames/audio/$appWidgetId/$childIndex")
            putExtra(EXTRA_WIDGET_ID, appWidgetId)
            putExtra(EXTRA_FRAME_ID, frame.id)
            putExtra(EXTRA_SPEED, frame.speed)
            putExtra(EXTRA_TITLE, frame.name)
            putExtra(
                EXTRA_AUDIO_POSITION_MS,
                absIndex.coerceAtLeast(0) * intervalMs.coerceAtLeast(0)
            )
            putExtra(EXTRA_AUDIO_STEP_COUNT, stepCount)
            putExtra(EXTRA_AUDIO_INTERVAL_MS, intervalMs)
            putExtra(EXTRA_AUDIO_START_INDEX, startIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            appWidgetId * 4096 + 2048 + (childIndex.coerceAtLeast(0) % 2048),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Per-child pause toggle. Every child gets a unique data URI, because
     * PendingIntent identity ignores extras: reusing one PendingIntent would
     * make every frame report the last-created step.
     */
    private fun pauseIntent(
        context: Context,
        appWidgetId: Int,
        step: LivingFrameEngine.DisplayStep,
        index: Int
    ): PendingIntent {
        val milli = (step.mix.coerceIn(0f, 1f) * 1000f).roundToInt()
        val intent = Intent(context, LivingFramesActionReceiver::class.java).apply {
            action = ACTION_PAUSE_PLAY
            data = Uri.parse(
                "toolz://living-frames/pause/$appWidgetId/$index/${step.from}/${step.to}/$milli"
            )
            putExtra(EXTRA_WIDGET_ID, appWidgetId)
            putExtra(EXTRA_STEP_FROM, step.from)
            putExtra(EXTRA_STEP_TO, step.to)
            putExtra(EXTRA_STEP_MIX, milli)
        }
        return PendingIntent.getBroadcast(
            context,
            appWidgetId * 4096 + (index.coerceAtLeast(0) % 4096),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Root-level pause toggle used when the launcher will not route taps to a
     * flipper child or collection item. It carries no step: the receiver
     * reconstructs the current step from the last render report and the
     * flipper's elapsed time. Exact child intents, when they arrive, remain
     * authoritative.
     */
    private fun rootPauseIntent(
        context: Context,
        appWidgetId: Int
    ): PendingIntent {
        val intent = Intent(context, LivingFramesActionReceiver::class.java).apply {
            action = ACTION_PAUSE_PLAY
            data = Uri.parse("toolz://living-frames/pause/$appWidgetId/root")
            putExtra(EXTRA_WIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            appWidgetId * 4096 + 4095,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun applyChrome(
        context: Context,
        views: RemoteViews,
        appWidgetId: Int,
        frame: LivingFrame,
        rootTap: PendingIntent?
    ) {
        if (frame.showCaption) {
            views.setTextViewText(R.id.living_frame_caption, frame.name)
            views.setViewVisibility(R.id.living_frame_caption, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.living_frame_caption, View.GONE)
        }
        if (rootTap != null) {
            views.setOnClickPendingIntent(R.id.living_frame_root, rootTap)
        }
        views.setContentDescription(R.id.living_frame_root, frame.name)
    }

    // -- pushing --------------------------------------------------------------

    fun pushPlaceholder(context: Context, appWidgetId: Int, text: String): Boolean = try {
        val v = RemoteViews(context.packageName, R.layout.living_frames_widget_static)
        v.setViewVisibility(R.id.living_frame_static, View.GONE)
        v.setViewVisibility(R.id.living_frame_caption, View.GONE)
        v.setViewVisibility(R.id.living_frame_placeholder, View.VISIBLE)
        v.setTextViewText(R.id.living_frame_placeholder, text)
        v.setContentDescription(R.id.living_frame_root, text)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, v)
        true
    } catch (_: Exception) {
        false
    }

    /**
     * Renders [frame] at this widget's exact size and pushes it. If the system
     * rejects the update (bitmap-memory ceiling), the budget is halved and the
     * plan recomputed — up to four attempts.
     */
    suspend fun push(
        context: Context,
        repo: LivingFramesRepository,
        appWidgetId: Int,
        frame: LivingFrame
    ): Boolean = withContext(Dispatchers.Default) {
        val mgr = AppWidgetManager.getInstance(context)
        val (w, h) = widgetSizePx(context, mgr, appWidgetId)
        val density = context.resources.displayMetrics.density
        val animated = frame.isAnimated
        // Must match LivingFramesRemoteViewsService: the sequence is resampled
        // for this exact flipper rate, and the layout below is chosen from it.
        //
        // Widget flips are capped at 30 fps: a 17 ms flipInterval is at/below
        // one vsync period, and the launcher's flipper (post-delayed handler
        // + a full bitmap swap per flip through RemoteViews) cannot hold
        // that cadence — flips coalesce irregularly, which reads as stutter
        // that gets WORSE the higher the requested fps. At 33 ms the host
        // keeps up on essentially every device; resampling preserves loop
        // duration, so 60 fps sources simply show every other frame evenly.
        // The in-app preview is a canvas, not a flipper, and still shows
        // the full rate.
        val displayFps = if (animated) {
            minOf(LivingFrameEngine.playbackFps(frame), MAX_WIDGET_FLIP_FPS)
        } else {
            LivingFrameFps.snap(frame.fps)
        }
        val resolution = LivingFrameResolution.snap(frame.resolutionPercent)
        val outW = (w * resolution / 100f).roundToInt().coerceAtLeast(48)
        val outH = (h * resolution / 100f).roundToInt().coerceAtLeast(48)
        val opaque = LivingFrameRenderer.isOpaqueForWidget(frame)
        val audioAvailable = runCatching { repo.audioFile(frame.id).isFile }.getOrDefault(false)

        // Pause only exists while it is the configured action on an animation.
        // Changing the action (or deleting the set) must not leave a widget
        // frozen with no visible way to resume.
        if (!animated || frame.tapAction != LivingFrameTapAction.PAUSE_PLAY) {
            LivingFramesPause.clear(context, appWidgetId)
        }

        val pausePoint = if (animated) {
            LivingFramesPause.point(context, appWidgetId)
        } else {
            null
        }
        if (pausePoint != null) {
            val paused = pushPaused(
                context, repo, appWidgetId, frame, pausePoint,
                w, h, outW, outH, density, opaque, displayFps
            )
            if (paused) return@withContext true
            // The paused still could not be produced (usually a memory
            // failure). Drop the pause rather than leaving the old widget
            // frozen behind a resume tap that can never succeed.
            LivingFramesPause.clear(context, appWidgetId)
        }

        if (!animated) {
            val index = if (frame.isSlideshow) {
                LivingFramesSlideshow.currentIndex(context, appWidgetId, frame)
            } else {
                0
            }
            val ok = pushStill(
                context, repo, appWidgetId, frame, index,
                w, h, outW, outH, density, opaque, audioAvailable
            )
            if (ok) LivingFramesPause.clearResume(context, appWidgetId)
            return@withContext ok
        }

        val baseSteps = LivingFrameEngine.displaySteps(frame, displayFps)
        val resume = LivingFramesPause.resumePoint(context, appWidgetId)
        // Streaming always runs at the configured rate, so its resume position
        // is independent of whatever rate the static planner chooses below.
        val streamStart = if (resume != null) {
            LivingFrameEngine.nearestStepIndex(baseSteps, resume.from, resume.to, resume.mix)
        } else {
            0
        }

        var budget = bitmapBudget(context)
        var error = context.getString(R.string.lw_widget_rejected)

        // Static-first: one push carries the whole loop, so the launcher has
        // every frame in memory and cannot miss one and fall back to frame 0.
        // planStatic returns null when the clip is too long or would need to
        // be blurred below 80% to fit; those stream instead.
        suspend fun tryStatic(
            minScale: Float,
            startBudget: Long,
            deepDecimation: Boolean = false
        ): Boolean {
            var attemptBudget = startBudget
            for (attempt in 0 until 4) {
                val plan = LivingFrameEngine.planStatic(
                    frameCount = frame.frameCount,
                    sourceFps = frame.sourceFps,
                    speed = frame.speed,
                    requestedFps = displayFps,
                    widthPx = outW,
                    heightPx = outH,
                    opaque = opaque,
                    budgetBytes = attemptBudget,
                    loopMode = frame.loopMode,
                    transition = frame.loopTransition,
                    minScale = minScale,
                    sourceMilli = LivingFrameEngine.sourceRateMilli(frame),
                    // Must match displaySteps(frame) exactly (Engine rule),
                    // or the planner counts different children than the
                    // renderer builds and the budget math lies.
                    smoothCadence = !(frame.hasAudio && frame.loopMode == LivingFrameLoopMode.LOOP),
                    deepDecimation = deepDecimation
                ) ?: return false
                // The planner may trade fps for sharpness. The children and
                // the flipper layout must use the rate it actually chose, or
                // the loop plays at the wrong speed and the byte budget
                // counts the wrong number of frames.
                val planSteps = if (plan.effectiveFps == displayFps) {
                    baseSteps
                } else {
                    LivingFrameEngine.displaySteps(frame, plan.effectiveFps)
                }
                val planStart = if (resume != null) {
                    LivingFrameEngine.nearestStepIndex(
                        planSteps, resume.from, resume.to, resume.mix
                    )
                } else {
                    0
                }
                val steps = LivingFrameEngine.rotateSteps(planSteps, planStart)
                val bitmaps = try {
                    renderSteps(repo, frame, steps, plan, w, h, density)
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    val message = t.message
                    if (!message.isNullOrBlank()) error = message.take(90)
                    Log.w(TAG, "static render fail attempt=$attempt budget=$attemptBudget err=$error", t)
                    null
                }
                if (bitmaps == null) {
                    // A decode failure is usually an out-of-memory attempt;
                    // retry with half the bitmap budget. A corrupt frame ends
                    // in the clear placeholder after the retries.
                    error = "Some frames are missing. Re-import this widget."
                    Log.w(TAG, "static render null attempt=$attempt budget=$attemptBudget")
                    attemptBudget /= 2
                    continue
                }
                try {
                    val pauseEnabled = frame.tapAction == LivingFrameTapAction.PAUSE_PLAY
                    val views = buildFlipper(
                        context, appWidgetId, frame, steps, bitmaps, plan.effectiveFps,
                        pauseEnabled, audioAvailable = audioAvailable, startOffset = planStart
                    )
                    applyChrome(
                        context, views, appWidgetId, frame,
                        rootTap = if (pauseEnabled) {
                            rootPauseIntent(context, appWidgetId)
                        } else {
                            tapIntent(
                                context, appWidgetId, frame, allowPause = false,
                                audioAvailable = audioAvailable, stepCount = steps.size,
                                intervalMs = LivingFrameFps.intervalMs(plan.effectiveFps),
                                startIndex = planStart
                            )
                        }
                    )
                    // A slow render must not push a set the user deleted or
                    // edited while it was decoding: the edit enqueues its
                    // own re-render, and VM delete pushes the placeholder.
                    if (!stillBoundTo(repo, appWidgetId, frame)) return false
                    mgr.updateAppWidget(appWidgetId, views)
                    writeInfo(
                        context, appWidgetId,
                        WidgetInfo(
                            plan.outW, plan.outH, steps.size,
                            plan.bytes,
                            (plan.outW * 100f / w).roundToInt().coerceIn(1, 100),
                            plan.rgb565, plan.step, plan.effectiveFps,
                            System.currentTimeMillis(), null,
                            streamed = false, speed = frame.speed,
                            paused = false, renderVersion = RENDER_VERSION,
                            startIndex = planStart,
                            uptimeMs = SystemClock.uptimeMillis(),
                            settingsHash = settingsHash(frame),
                            slideshowPos = if (frame.isSlideshow) {
                                LivingFramesSlideshow.currentPosition(context, appWidgetId)
                            } else {
                                -1
                            }
                        )
                    )
                    LivingFramesPause.clearResume(context, appWidgetId)
                    return true
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    val message = t.message
                    if (!message.isNullOrBlank()) error = message.take(90)
                    Log.w(TAG, "static push fail attempt=$attempt budget=$attemptBudget err=$error", t)
                    attemptBudget /= 2
                } finally {
                    bitmaps.values.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
                }
            }
            return false
        }

        if (tryStatic(LivingFrameEngine.MIN_STATIC_SCALE, budget)) {
            return@withContext true
        }

        // Deep decimation before streaming: some launchers animate every
        // newly loaded streaming child in from the loading view, which
        // reads as the widget repeatedly squishing to a sliver at the
        // bottom edge and growing back, on every loop. A static loop
        // decimated to as low as MIN_STATIC_FPS keeps the correct loop
        // duration with no per-flip loads, so it beats streaming there.
        if (tryStatic(LivingFrameEngine.MIN_STATIC_SCALE, budget, deepDecimation = true)) {
            return@withContext true
        }

        // Static was impossible or rejected. Streaming still beats a blank
        // widget, and its last-frame miss fallback avoids a jump to frame 0.
        val streamError = tryStreaming(
            context, repo, appWidgetId, frame, outW, outH,
            displayFps, baseSteps.size, streamStart, audioAvailable
        )
        if (streamError == null) {
            LivingFramesPause.clearResume(context, appWidgetId)
            return@withContext true
        }
        if (streamError.isNotBlank()) error = streamError

        // Some launchers reject collection widgets entirely. A soft static
        // loop is still better than a permanent placeholder there, so relax
        // the sharpness floor only as the last resort.
        budget = bitmapBudget(context)
        if (tryStatic(RELAXED_STATIC_SCALE, budget)) {
            return@withContext true
        }

        writeInfo(
            context, appWidgetId,
            WidgetInfo(
                outW, outH, 0, 0, resolution, false, 1, displayFps,
                System.currentTimeMillis(), error, streamed = false,
                speed = frame.speed, paused = false, renderVersion = RENDER_VERSION,
                uptimeMs = SystemClock.uptimeMillis(),
                settingsHash = settingsHash(frame),
                slideshowPos = if (frame.isSlideshow) {
                    LivingFramesSlideshow.currentPosition(context, appWidgetId)
                } else {
                    -1
                }
            )
        )
        pushPlaceholder(
            context, appWidgetId,
            context.getString(R.string.lw_widget_render_failed)
        )
        false
    }

    /** A still photo, the current slideshow photo, or a paused animation. */
    private suspend fun pushStill(
        context: Context,
        repo: LivingFramesRepository,
        appWidgetId: Int,
        frame: LivingFrame,
        index: Int,
        w: Int,
        h: Int,
        outW: Int,
        outH: Int,
        density: Float,
        opaque: Boolean,
        audioAvailable: Boolean = false
    ): Boolean {
        var budget = bitmapBudget(context)
        for (attempt in 0 until 4) {
            val plan = LivingFrameEngine.planStill(outW, outH, opaque, budget)
            val densityX = LivingFrameEngine.densityScale(density, plan.outW, w)
            val densityY = LivingFrameEngine.densityScale(density, plan.outH, h)
            val bitmap = try {
                renderSingle(repo, frame, index, plan, densityX, densityY)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                null
            }
            if (bitmap == null) {
                budget /= 2
                continue
            }
            try {
                val views = RemoteViews(
                    context.packageName, R.layout.living_frames_widget_static
                )
                views.setImageViewBitmap(R.id.living_frame_static, bitmap)
                views.setViewVisibility(R.id.living_frame_static, View.VISIBLE)
                views.setViewVisibility(R.id.living_frame_placeholder, View.GONE)
                // The bitmap is square; the launcher clips it to this outline.
                LivingFramesCorners.apply(
                    views, R.id.living_frame_static, frame.cornerRadiusDp
                )
                applyChrome(
                    context, views, appWidgetId, frame,
                    tapIntent(
                        context, appWidgetId, frame, allowPause = false,
                        audioAvailable = audioAvailable, stepCount = 1,
                        intervalMs = LivingFrameFps.intervalMs(LivingFrameFps.snap(frame.fps)),
                        startIndex = index
                    )
                )
                if (!stillBoundTo(repo, appWidgetId, frame)) return false
                AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, views)
                writeInfo(
                    context, appWidgetId,
                    WidgetInfo(
                        plan.outW, plan.outH, 1, plan.bytes,
                        (plan.outW * 100f / w).roundToInt().coerceIn(1, 100),
                        plan.rgb565, 1, LivingFrameFps.snap(frame.fps),
                        System.currentTimeMillis(), null,
                        streamed = false, speed = frame.speed,
                        paused = false, renderVersion = RENDER_VERSION,
                        uptimeMs = SystemClock.uptimeMillis(),
                        settingsHash = settingsHash(frame),
                        slideshowPos = if (frame.isSlideshow) {
                            LivingFramesSlideshow.currentPosition(context, appWidgetId)
                        } else {
                            -1
                        }
                    )
                )
                return true
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                budget /= 2
            } finally {
                runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
            }
        }
        val errorText = context.getString(R.string.lw_widget_render_failed)
        writeInfo(
            context, appWidgetId,
            WidgetInfo(
                outW, outH, 0, 0, LivingFrameResolution.snap(frame.resolutionPercent),
                false, 1, LivingFrameFps.snap(frame.fps),
                System.currentTimeMillis(), errorText, streamed = false,
                speed = frame.speed, paused = false, renderVersion = RENDER_VERSION,
                uptimeMs = SystemClock.uptimeMillis(),
                settingsHash = settingsHash(frame),
                slideshowPos = if (frame.isSlideshow) {
                    LivingFramesSlideshow.currentPosition(context, appWidgetId)
                } else {
                    -1
                }
            )
        )
        pushPlaceholder(context, appWidgetId, errorText)
        return false
    }

    /**
     * Exact pause: one pre-rendered image of the tapped display step, with no
     * flipper running. Resuming rotates the loop so that same step becomes
     * child 0, which means no jump back to the first frame.
     */
    private suspend fun pushPaused(
        context: Context,
        repo: LivingFramesRepository,
        appWidgetId: Int,
        frame: LivingFrame,
        point: LivingFramesPause.Point,
        w: Int,
        h: Int,
        outW: Int,
        outH: Int,
        density: Float,
        opaque: Boolean,
        displayFps: Int
    ): Boolean {
        val steps = LivingFrameEngine.displaySteps(frame, displayFps)
        // Reproduce the exact step the tap captured, including the seam
        // blend weight. Snapping to a nearby child would nudge the frozen
        // picture even when nothing changed.
        val exact = LivingFrameEngine.DisplayStep(
            point.from, point.to, point.mix.coerceIn(0f, 1f)
        )
        val step = if (
            exact.from in 0 until frame.frameCount &&
            exact.to in 0 until frame.frameCount
        ) {
            exact
        } else {
            steps.getOrNull(
                LivingFrameEngine.nearestStepIndex(
                    steps, point.from, point.to, point.mix
                )
            ) ?: LivingFrameEngine.DisplayStep(0, 0, 0f)
        }
        val index = LivingFrameEngine.nearestStepIndex(
            steps, step.from, step.to, step.mix
        )

        var budget = bitmapBudget(context)
        // Prefer the same size the animation uses so resuming cannot change
        // sharpness; fall back to a still plan when the loop itself streams.
        for (attempt in 0 until 4) {
            val plan = LivingFrameEngine.planStatic(
                frameCount = frame.frameCount,
                sourceFps = frame.sourceFps,
                speed = frame.speed,
                requestedFps = displayFps,
                widthPx = outW,
                heightPx = outH,
                opaque = opaque,
                budgetBytes = budget,
                loopMode = frame.loopMode,
                transition = frame.loopTransition,
                sourceMilli = LivingFrameEngine.sourceRateMilli(frame),
                smoothCadence = !(frame.hasAudio && frame.loopMode == LivingFrameLoopMode.LOOP)
            ) ?: LivingFrameEngine.planStill(outW, outH, opaque, budget)
            val densityX = LivingFrameEngine.densityScale(density, plan.outW, w)
            val densityY = LivingFrameEngine.densityScale(density, plan.outH, h)
            val bitmap = try {
                renderStep(repo, frame, step, plan, densityX, densityY)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                null
            } ?: return false
            try {
                val views = RemoteViews(
                    context.packageName, R.layout.living_frames_widget_static
                )
                views.setImageViewBitmap(R.id.living_frame_static, bitmap)
                views.setViewVisibility(R.id.living_frame_static, View.VISIBLE)
                views.setViewVisibility(R.id.living_frame_placeholder, View.GONE)
                // The bitmap is square; the launcher clips it to this outline.
                LivingFramesCorners.apply(
                    views, R.id.living_frame_static, frame.cornerRadiusDp
                )
                applyChrome(
                    context, views, appWidgetId, frame,
                    pauseIntent(context, appWidgetId, step, index)
                )
                if (!stillBoundTo(repo, appWidgetId, frame)) return false
                AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, views)
                writeInfo(
                    context, appWidgetId,
                    WidgetInfo(
                        plan.outW, plan.outH, 1, plan.bytes,
                        (plan.outW * 100f / w).roundToInt().coerceIn(1, 100),
                        plan.rgb565, plan.step, displayFps,
                        System.currentTimeMillis(), null,
                        streamed = false, speed = frame.speed,
                        paused = true, renderVersion = RENDER_VERSION,
                        startIndex = index,
                        uptimeMs = SystemClock.uptimeMillis(),
                        settingsHash = settingsHash(frame),
                        slideshowPos = if (frame.isSlideshow) {
                            LivingFramesSlideshow.currentPosition(context, appWidgetId)
                        } else {
                            -1
                        }
                    )
                )
                return true
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                budget /= 2
            } finally {
                runCatching { if (!bitmap.isRecycled) bitmap.recycle() }
            }
        }
        return false
    }

    /**
     * Render every display child (including seam blends) once, keyed by step.
     * Repeated display steps share one bitmap, which keeps large loops from
     * decoding the same source frame multiple times.
     */
    private suspend fun renderSteps(
        repo: LivingFramesRepository,
        frame: LivingFrame,
        steps: List<LivingFrameEngine.DisplayStep>,
        plan: LivingFrameEngine.RenderPlan,
        widgetW: Int,
        widgetH: Int,
        density: Float
    ): Map<LivingFrameEngine.DisplayStep, Bitmap>? {
        val densityX = LivingFrameEngine.densityScale(density, plan.outW, widgetW)
        val densityY = LivingFrameEngine.densityScale(density, plan.outH, widgetH)
        val out = LinkedHashMap<LivingFrameEngine.DisplayStep, Bitmap>(steps.size)
        try {
            for (step in steps) {
                if (out.containsKey(step)) continue
                val bitmap = renderStep(repo, frame, step, plan, densityX, densityY)
                if (bitmap == null) {
                    out.values.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
                    return null
                }
                out[step] = bitmap
            }
        } catch (t: Throwable) {
            // An OOM partway through a long loop must not strand the hundreds
            // of bitmaps already rendered; the caller retries with a smaller
            // plan immediately.
            out.values.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
            throw t
        }
        return out
    }

    private suspend fun renderStep(
        repo: LivingFramesRepository,
        frame: LivingFrame,
        step: LivingFrameEngine.DisplayStep,
        plan: LivingFrameEngine.RenderPlan,
        densityX: Float,
        densityY: Float
    ): Bitmap? {
        val need = LivingFrameEngine.requiredSourceSide(
            plan.outW, plan.outH, frame.width, frame.height, frame.fit
        )
        if (!step.blended) {
            val src = repo.decodeAtLeast(frame.id, step.from, need) ?: return null
            return try {
                LivingFrameRenderer.renderWidget(
                    src, frame, plan.outW, plan.outH,
                    densityX, densityY, plan.rgb565
                )
            } finally {
                runCatching { if (!src.isRecycled) src.recycle() }
            }
        }
        val from = repo.decodeAtLeast(frame.id, step.from, need) ?: return null
        val to = try {
            repo.decodeAtLeast(frame.id, step.to, need)
        } catch (t: Throwable) {
            runCatching { if (!from.isRecycled) from.recycle() }
            throw t
        } ?: run {
            runCatching { if (!from.isRecycled) from.recycle() }
            return null
        }
        return try {
            LivingFrameRenderer.renderBlendWidget(
                from = from,
                to = to,
                frame = frame,
                outW = plan.outW,
                outH = plan.outH,
                densityX = densityX,
                densityY = densityY,
                mix = step.mix,
                rgb565 = plan.rgb565,
                soft = frame.loopTransition == LivingFrameLoopTransition.BLUR,
                transition = frame.loopTransition
            )
        } finally {
            runCatching { if (!from.isRecycled) from.recycle() }
            runCatching { if (!to.isRecycled) to.recycle() }
        }
    }

    private suspend fun renderSingle(
        repo: LivingFramesRepository,
        frame: LivingFrame,
        index: Int,
        plan: LivingFrameEngine.RenderPlan,
        densityX: Float,
        densityY: Float
    ): Bitmap? = renderStep(
        repo, frame, LivingFrameEngine.DisplayStep(index, index, 0f),
        plan, densityX, densityY
    )

    private fun buildFlipper(
        context: Context,
        appWidgetId: Int,
        frame: LivingFrame,
        steps: List<LivingFrameEngine.DisplayStep>,
        bitmaps: Map<LivingFrameEngine.DisplayStep, Bitmap>,
        fps: Int,
        pauseEnabled: Boolean,
        audioAvailable: Boolean = false,
        startOffset: Int = 0
    ): RemoteViews {
        val views = RemoteViews(context.packageName, flipperLayout(fps))
        views.removeAllViews(R.id.living_frame_flip)
        val useAudio = effectiveTap(frame, allowPause = false, audioAvailable = audioAvailable) ==
            LivingFrameTapAction.PLAY_AUDIO
        val intervalMs = LivingFrameFps.intervalMs(fps)
        steps.forEachIndexed { index, step ->
            val child = RemoteViews(context.packageName, R.layout.living_frames_frame)
            val bitmap = bitmaps[step] ?: return@forEachIndexed
            child.setImageViewBitmap(R.id.living_frame_item, bitmap)
            // Square bitmap, host-measured rounded outline: the radius stays
            // correct even when the launcher's real size differs from ours.
            LivingFramesCorners.apply(
                child, R.id.living_frame_item, frame.cornerRadiusDp
            )
            if (pauseEnabled) {
                child.setOnClickPendingIntent(
                    R.id.living_frame_item,
                    pauseIntent(context, appWidgetId, step, index)
                )
            } else if (useAudio) {
                child.setOnClickPendingIntent(
                    R.id.living_frame_item,
                    audioIntent(
                        context, appWidgetId, frame,
                        childIndex = index,
                        absIndex = if (steps.isEmpty()) 0 else (startOffset + index) % steps.size,
                        stepCount = steps.size,
                        intervalMs = intervalMs,
                        startIndex = startOffset
                    )
                )
            }
            views.addView(R.id.living_frame_flip, child)
        }
        return views
    }

    /**
     * Returns null on success, or the launcher's error text (possibly blank)
     * when the collection widget was rejected.
     */
    private suspend fun tryStreaming(
        context: Context,
        repo: LivingFramesRepository,
        appWidgetId: Int,
        frame: LivingFrame,
        outW: Int,
        outH: Int,
        displayFps: Int,
        frames: Int,
        startIndex: Int,
        audioAvailable: Boolean = false
    ): String? {
        var error = ""
        try {
            val views = RemoteViews(
                context.packageName,
                streamingLayout(displayFps)
            )
            val adapter = Intent(context, LivingFramesRemoteViewsService::class.java).apply {
                putExtra(EXTRA_WIDGET_ID, appWidgetId)
                putExtra(EXTRA_START_INDEX, startIndex)
                // The URI also carries the start index: the host can reuse a
                // service/factory when only the extras differ, and a resume
                // must not be served from the pre-pause factory.
                data = livingFramesAdapterUri(appWidgetId, frame.id, startIndex, displayFps)
            }
            views.setRemoteAdapter(R.id.living_frame_flip, adapter)
            // No static first frame behind the flipper. The host builds its
            // loading template once, at metadata load, so a first-frame
            // backdrop (or a first-frame loading view) reappears on every
            // later miss and makes the loop look like it restarts.
            applyChrome(
                context, views, appWidgetId, frame,
                tapIntent(
                    context, appWidgetId, frame, allowPause = true,
                    audioAvailable = audioAvailable, stepCount = frames,
                    intervalMs = LivingFrameFps.intervalMs(displayFps),
                    startIndex = startIndex
                )
            )
            if (!stillBoundTo(repo, appWidgetId, frame)) return "rebound"
            AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, views)
            AppWidgetManager.getInstance(context)
                .notifyAppWidgetViewDataChanged(appWidgetId, R.id.living_frame_flip)
            writeInfo(
                context, appWidgetId,
                WidgetInfo(
                    outW, outH, frames, 0L,
                    LivingFrameResolution.snap(frame.resolutionPercent),
                    false, 1, displayFps,
                    System.currentTimeMillis(), null,
                    streamed = true, speed = frame.speed,
                    paused = false, renderVersion = RENDER_VERSION,
                    startIndex = startIndex,
                    uptimeMs = SystemClock.uptimeMillis(),
                    settingsHash = settingsHash(frame),
                    slideshowPos = if (frame.isSlideshow) {
                        LivingFramesSlideshow.currentPosition(context, appWidgetId)
                    } else {
                        -1
                    }
                )
            )
            return null
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            // Some launchers reject collection widgets. Fall through to the
            // single-RemoteViews path instead of showing nothing.
            error = t.message?.take(90).orEmpty()
            Log.w(TAG, "stream push fail fps=$displayFps start=$startIndex err=$error", t)
        }
        return error
    }

    /**
     * True while [frame] is still exactly what this widget is bound to.
     * Checked right before every push: a render that started before a
     * delete/rebind/edit must not overwrite the newer state.
     */
    internal fun stillBoundTo(
        repo: LivingFramesRepository,
        appWidgetId: Int,
        frame: LivingFrame
    ): Boolean = repo.boundFrame(appWidgetId) == frame.id && repo.get(frame.id) == frame

    /** Binds (if needed) and pushes one widget. The single entry point for every refresh path. */
    suspend fun refresh(
        context: Context,
        repo: LivingFramesRepository,
        appWidgetId: Int
    ): Boolean {
        repo.ensureLoaded()
        var frameId = repo.boundFrame(appWidgetId)
        if (frameId == LivingFramesRepository.DELETED_WIDGET_BINDING) {
            LivingFramesSlideshow.cancel(context, appWidgetId)
            clearInfo(context, appWidgetId)
            pushPlaceholder(
                context, appWidgetId,
                context.getString(R.string.lw_widget_placeholder_deleted)
            )
            return false
        }
        if (frameId == null) {
            val pendingPin = peekPendingPinFrame(context)
            val pending = pendingPin?.let { repo.get(it) }
            // Never attach "the newest set" to an arbitrary widget: that made
            // pinning two sets non-deterministic. A single-set library is a
            // safe migration fallback; otherwise the config activity binds it.
            // When a pin is pending, never substitute a different set.
            val unboundCount = allWidgetIdsOrNull(context)
                ?.count { repo.boundFrame(it) == null }
            val pick = when {
                pending != null && unboundCount == 1 -> pending
                pendingPin != null -> null
                else -> repo.snapshot().singleOrNull()
            }
            if (pick == null) {
                val text = when {
                    repo.isLoadFailed() -> context.getString(R.string.lw_widget_library_failed)
                    pendingPin != null && pending == null -> {
                        // The set was removed while the pin request was in
                        // flight. Drop the stale request and ask for a new one.
                        clearPendingPin(context)
                        context.getString(R.string.lw_widget_set_deleted)
                    }
                    else -> context.getString(R.string.lw_widget_choose_set)
                }
                clearInfo(context, appWidgetId)
                pushPlaceholder(context, appWidgetId, text)
                return false
            }
            if (!repo.bindWidget(appWidgetId, pick.id)) {
                pushPlaceholder(context, appWidgetId, context.getString(R.string.lw_widget_attach_failed))
                return false
            }
            if (pendingPin != null) clearPendingPin(context)
            frameId = pick.id
        }
        val frame = repo.get(frameId)
        if (frame == null) {
            if (repo.isLoadFailed()) {
                // A corrupt/unreadable JSON file must not destroy the
                // association between this widget and its set. Keep the
                // binding; the next successful load restores it.
                clearInfo(context, appWidgetId)
                pushPlaceholder(
                    context, appWidgetId,
                    context.getString(R.string.lw_widget_library_failed)
                )
                return false
            }
            // Keep a tombstone so the single-set migration fallback below
            // cannot later attach this widget to a different set.
            repo.markWidgetDeleted(appWidgetId)
            LivingFramesSlideshow.cancel(context, appWidgetId)
            LivingFramesPause.clear(context, appWidgetId)
            clearInfo(context, appWidgetId)
            pushPlaceholder(
                context, appWidgetId,
                context.getString(R.string.lw_widget_placeholder_deleted)
            )
            return false
        }
        // Repair/advance the timer before rendering so an overdue slideshow
        // shows the new photo immediately instead of the stale one.
        if (frame.isSlideshow) {
            LivingFramesSlideshow.ensureScheduled(context, appWidgetId, frame)
        } else {
            // Reconfiguration from a slideshow to an animation/photo must not
            // leave a stale one-shot alarm behind.
            LivingFramesSlideshow.cancel(context, appWidgetId)
        }
        return push(context, repo, appWidgetId, frame)
    }

    /** Slideshow tick or tap-next: move the cursor, push the photo, arm the next alarm. */
    suspend fun advanceSlideshow(
        context: Context,
        repo: LivingFramesRepository,
        appWidgetId: Int
    ): Boolean {
        repo.ensureLoaded()
        val frame = repo.boundFrame(appWidgetId)?.let { repo.get(it) } ?: return false
        if (!frame.isSlideshow) return false
        LivingFramesSlideshow.advanceNow(context, appWidgetId, frame)
        return push(context, repo, appWidgetId, frame)
    }

    suspend fun refreshFrame(
        context: Context,
        repo: LivingFramesRepository,
        frameId: String
    ) {
        repo.boundWidgetIds(frameId).forEach { refresh(context, repo, it) }
    }

    // -- per-widget render report (shown in the tool) -------------------------

    data class WidgetInfo(
        val widthPx: Int,
        val heightPx: Int,
        val frames: Int,
        val bytes: Long,
        val scalePct: Int,
        val rgb565: Boolean,
        val step: Int,
        val fps: Int,
        val atMs: Long,
        val error: String?,
        /** True when the launcher renders frames through the adapter service. */
        val streamed: Boolean = false,
        val speed: Float = 1f,
        val paused: Boolean = false,
        /** Renderer generation; older widgets are refreshed by the watchdog. */
        val renderVersion: Int = RENDER_VERSION,
        /**
         * First display step of the loop the launcher is currently playing.
         * Pause/resume rotates the loop, so a root tap cannot assume child 0
         * maps to source frame 0.
         */
        val startIndex: Int = 0,
        val uptimeMs: Long = 0L,
        val settingsHash: String = "",
        val slideshowPos: Int = -1,
        /**
         * Settings.Global.BOOT_COUNT at push time. Uptime anchors are only
         * comparable within one boot; reconstruction falls back to the
         * wall clock when the boot changed (see ActionReceiver).
         */
        val bootCount: Int = -1
    ) {
        val reduced: Boolean
            get() = !streamed && (scalePct in 1..99 || step > 1 || rgb565)
    }

    fun settingsHash(frame: LivingFrame): String {
        // Stable across processes: enums by NAME (Enum.hashCode() is an
        // identity hash that changes after process death, which made the
        // watchdog re-render every widget hourly), and a content CRC over
        // the joined fields instead of List.hashCode(). Rate fields that
        // drive the flip interval (capturedFps/Milli) and createdAt (the
        // slideshow seed) are included — their absence let a stale flip
        // interval survive migration reconciliation unnoticed.
        val joined = listOf(
            frame.frameCount, frame.width, frame.height, frame.fps, frame.speed,
            frame.resolutionPercent, frame.cornerRadiusDp, frame.fit.name,
            frame.opacity.toBits(), frame.loopMode.name, frame.loopTransition.name,
            frame.tapAction.name, frame.tapTargetRoute, frame.shuffle,
            frame.slideshowIntervalMin, frame.showCaption, frame.name,
            frame.capturedFps, frame.capturedFpsMilli, frame.createdAt,
            frame.hasAudio
        ).joinToString("|")
        val crc = java.util.zip.CRC32()
        crc.update(joined.toByteArray(Charsets.UTF_8))
        return crc.value.toString()
    }

    private fun infoPrefs(context: Context) =
        context.getSharedPreferences("living_frames_widget_info", Context.MODE_PRIVATE)

    /** Current boot count (Settings.Global.BOOT_COUNT), -1 when unavailable. */
    fun currentBootCount(context: Context): Int = runCatching {
        android.provider.Settings.Global.getInt(
            context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1
        )
    }.getOrDefault(-1)

    private fun writeInfo(context: Context, id: Int, i: WidgetInfo) {
        try {
            val stamped = if (i.bootCount < 0) {
                i.copy(bootCount = currentBootCount(context))
            } else {
                i
            }
            infoPrefs(context).edit().putString(
                "i_$id",
                listOf(
                    stamped.widthPx, stamped.heightPx, stamped.frames, stamped.bytes,
                    stamped.scalePct,
                    if (stamped.rgb565) 1 else 0, stamped.step, stamped.fps, stamped.atMs,
                    (stamped.error ?: "").replace('|', '/'),
                    if (stamped.streamed) 1 else 0, stamped.speed,
                    if (stamped.paused) 1 else 0, stamped.renderVersion, stamped.startIndex,
                    stamped.uptimeMs, stamped.settingsHash.replace('|', '/'),
                    stamped.slideshowPos, stamped.bootCount
                ).joinToString("|")
            ).commit()
        } catch (_: Exception) {
        }
    }

    fun readInfo(context: Context, id: Int): WidgetInfo? = try {
        val p = infoPrefs(context).getString("i_$id", null)?.split("|")
        if (p == null || p.size < 10) {
            null
        } else {
            WidgetInfo(
                p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toLong(),
                p[4].toInt(), p[5] == "1", p[6].toInt(), p[7].toInt(),
                p[8].toLong(), p[9].ifBlank { null },
                streamed = p.getOrNull(10) == "1",
                speed = p.getOrNull(11)?.toFloatOrNull() ?: 1f,
                paused = p.getOrNull(12) == "1",
                // Old records have no version: treat them as stale so the
                // watchdog re-renders the fixed corners once.
                renderVersion = p.getOrNull(13)?.toIntOrNull() ?: 0,
                startIndex = p.getOrNull(14)?.toIntOrNull() ?: 0,
                uptimeMs = p.getOrNull(15)?.toLongOrNull() ?: 0L,
                settingsHash = p.getOrNull(16).orEmpty(),
                slideshowPos = p.getOrNull(17)?.toIntOrNull() ?: -1,
                bootCount = p.getOrNull(18)?.toIntOrNull() ?: -1
            )
        }
    } catch (_: Exception) {
        null
    }

    fun clearInfo(context: Context, id: Int) {
        runCatching { infoPrefs(context).edit().remove("i_$id").apply() }
        // A widget whose report is gone cannot resume from a saved step.
        LivingFramesPause.clear(context, id)
    }

    // -- pin flow -------------------------------------------------------------

    private const val PIN_PREFS = "living_frames_pin"
    private const val PIN_TTL_MS = 120_000L

    fun setPendingPinFrame(context: Context, frameId: String) {
        runCatching {
            context.getSharedPreferences(PIN_PREFS, Context.MODE_PRIVATE).edit()
                .putString("id", frameId)
                .putLong("at", System.currentTimeMillis())
                .apply()
        }
    }

    /** Non-destructive read; the callback may arrive after the launcher UI settles. */
    fun peekPendingPinFrame(context: Context): String? = try {
        val p = context.getSharedPreferences(PIN_PREFS, Context.MODE_PRIVATE)
        val id = p.getString("id", null)
        val at = p.getLong("at", 0L)
        val stale = id == null || at <= 0L ||
            System.currentTimeMillis() - at > PIN_TTL_MS
        if (stale) {
            // Do not leave an expired request around: a later pin callback
            // without its own frame id could otherwise attach the wrong set.
            if (id != null || at != 0L) clearPendingPin(context)
            null
        } else {
            id
        }
    } catch (_: Exception) {
        null
    }

    fun clearPendingPin(context: Context) {
        runCatching {
            context.getSharedPreferences(PIN_PREFS, Context.MODE_PRIVATE)
                .edit().clear().apply()
        }
    }

    @Deprecated("Use peekPendingPinFrame + clearPendingPin")
    fun takePendingPinFrame(context: Context): String? {
        val id = peekPendingPinFrame(context)
        if (id != null) clearPendingPin(context)
        return id
    }

    fun requestPin(context: Context, frame: LivingFrame): Boolean {
        val ok = try {
            val mgr = context.getSystemService(AppWidgetManager::class.java)
            if (mgr == null || !mgr.isRequestPinAppWidgetSupported) {
                false
            } else {
                val callback = PendingIntent.getBroadcast(
                    context, 0x5A17,
                    Intent(context, LivingFramesActionReceiver::class.java).apply {
                        action = LivingFramesWidgetReceiver.ACTION_PINNED
                        data = Uri.parse("toolz://living-frames/pin/${frame.id}")
                        putExtra(LivingFramesWidgetReceiver.EXTRA_FRAME_ID, frame.id)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                mgr.requestPinAppWidget(
                    ComponentName(context, LivingFramesWidgetReceiver::class.java),
                    null,
                    callback
                )
            }
        } catch (_: Exception) {
            false
        }
        if (!ok) clearPendingPin(context)
        return ok
    }

    /**
     * Master toggle for the 4 Glance app widgets (Music / Pomodoro / Toolbar /
     * Stopwatch). Living widgets are never affected. Kept here so existing
     * callers keep compiling.
     */
    fun setAppWidgetsComponentEnabled(context: Context, enabled: Boolean) {
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        listOf(
            "com.frerox.toolz.widget.glance.MusicWidgetReceiver",
            "com.frerox.toolz.widget.glance.PomodoroWidgetReceiver",
            "com.frerox.toolz.widget.glance.SearchBarWidgetReceiver",
            "com.frerox.toolz.widget.glance.TimerWidgetReceiver"
        ).forEach { cls ->
            try {
                context.packageManager.setComponentEnabledSetting(
                    ComponentName(context.packageName, cls),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            } catch (_: Exception) {
            }
        }
    }
}

/**
 * Per-widget pause point. Kept in SharedPreferences because the tap arrives
 * in a broadcast receiver, while the actual render runs in WorkManager.
 */
internal object LivingFramesPause {

    data class Point(val from: Int, val to: Int, val mix: Float)

    private const val PREFS = "living_frames_pause"
    private const val PAUSED = "p_"
    private const val RESUME = "r_"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun point(context: Context, id: Int): Point? = read(context, PAUSED + id)

    fun resumePoint(context: Context, id: Int): Point? = read(context, RESUME + id)

    fun pause(context: Context, id: Int, point: Point) {
        runCatching {
            prefs(context).edit().putString(PAUSED + id, encode(point)).apply()
        }
    }

    fun resume(context: Context, id: Int): Point? {
        val point = point(context, id) ?: return null
        runCatching {
            prefs(context).edit()
                .remove(PAUSED + id)
                .putString(RESUME + id, encode(point))
                .apply()
        }
        return point
    }

    fun clearResume(context: Context, id: Int) {
        runCatching { prefs(context).edit().remove(RESUME + id).apply() }
    }

    fun clear(context: Context, id: Int) {
        runCatching {
            prefs(context).edit().remove(PAUSED + id).remove(RESUME + id).apply()
        }
    }

    fun migrate(context: Context, oldId: Int, newId: Int) {
        if (oldId == newId) return
        runCatching {
            val p = prefs(context)
            val editor = p.edit()
            p.getString(PAUSED + oldId, null)?.let { editor.putString(PAUSED + newId, it) }
            p.getString(RESUME + oldId, null)?.let { editor.putString(RESUME + newId, it) }
            editor.remove(PAUSED + oldId).remove(RESUME + oldId).commit()
        }
    }

    private fun read(context: Context, key: String): Point? = try {
        val parts = prefs(context).getString(key, null)?.split("|") ?: return null
        if (parts.size < 3) {
            null
        } else {
            Point(
                parts[0].toInt().coerceAtLeast(0),
                parts[1].toInt().coerceAtLeast(0),
                (parts[2].toInt().coerceIn(0, 1000)) / 1000f
            )
        }
    } catch (_: Exception) {
        null
    }

    private fun encode(point: Point): String =
        "${point.from}|${point.to}|${(point.mix.coerceIn(0f, 1f) * 1000f).roundToInt()}"
}
