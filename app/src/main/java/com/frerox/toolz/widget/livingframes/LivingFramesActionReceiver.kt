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

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.frerox.toolz.data.livingframes.LivingFrame
import com.frerox.toolz.data.livingframes.LivingFrameEngine
import com.frerox.toolz.data.livingframes.LivingFrameLoopMode
import com.frerox.toolz.data.livingframes.LivingFrameFps
import com.frerox.toolz.data.livingframes.LivingFrameSpeed
import com.frerox.toolz.data.livingframes.LivingFrameTapAction
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import com.frerox.toolz.worker.LivingFramesRenderWorker
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Non-exported target for the PendingIntents that handle taps, slideshow
 * ticks and the pin callback. Keeping it separate stops other apps from
 * broadcasting ACTION_NEXT / ACTION_PINNED into the exported widget provider.
 */
class LivingFramesActionReceiver : BroadcastReceiver() {

    private fun repo(context: Context): LivingFramesRepository? = try {
        EntryPointAccessors.fromApplication(
            context.applicationContext, LivingFramesEntryPoint::class.java
        ).livingFramesRepository()
    } catch (_: Exception) {
        null
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            LivingFramesWidgetReceiver.ACTION_PINNED -> handlePin(context, intent)
            LivingFramesWidgetHelper.ACTION_NEXT,
            LivingFramesWidgetHelper.ACTION_SLIDE_ADVANCE -> handleAdvance(context, intent)
            LivingFramesWidgetHelper.ACTION_PAUSE_PLAY -> handlePausePlay(context, intent)
            LivingFramesWidgetHelper.ACTION_PLAY_AUDIO -> handleAudio(context, intent)
        }
    }

    private fun handleAudio(context: Context, intent: Intent) {
        val id = intent.getIntExtra(LivingFramesWidgetHelper.EXTRA_WIDGET_ID, -1)
        if (id <= 0) return
        val frameId = intent.getStringExtra(LivingFramesWidgetHelper.EXTRA_FRAME_ID).orEmpty()
        if (frameId.isBlank()) return
        // Toggle-off must work even if the set was deleted/retargeted since
        // the push: stop any active player for this frame BEFORE validation.
        if (LivingFramesAudioService.companionActiveFrameId == frameId) {
            runCatching {
                context.startService(
                    android.content.Intent(context, LivingFramesAudioService::class.java).apply {
                        action = LivingFramesAudioService.ACTION_STOP
                    }
                )
            }
            return
        }
        if (LivingFramesAudioPlayer.activeFrameId == frameId) {
            LivingFramesAudioPlayer.stop()
            return
        }
        val speed = intent.getFloatExtra(
            LivingFramesWidgetHelper.EXTRA_SPEED, LivingFrameSpeed.DEFAULT
        )
        val title = intent.getStringExtra(LivingFramesWidgetHelper.EXTRA_TITLE).orEmpty()
        var positionMs = intent.getIntExtra(
            LivingFramesWidgetHelper.EXTRA_AUDIO_POSITION_MS, -1
        )
        if (positionMs < 0) {
            val info = LivingFramesWidgetHelper.readInfo(context, id) ?: return
            val intervalExtra = intent.getIntExtra(
                LivingFramesWidgetHelper.EXTRA_AUDIO_INTERVAL_MS, 0
            )
            val interval = (if (intervalExtra > 0) intervalExtra
            else LivingFrameFps.intervalMs(info.fps)).coerceAtLeast(1)
            val elapsed = elapsedSincePush(context, info)
            val stepCount = intent.getIntExtra(
                LivingFramesWidgetHelper.EXTRA_AUDIO_STEP_COUNT, 0
            )
            if (stepCount <= 0) return
            val index = ((Math.floorMod(info.startIndex, stepCount) + elapsed / interval) % stepCount).toInt()
            positionMs = index * interval
        }
        val audioPosMs = (positionMs * speed).toLong().coerceAtLeast(0L)
        val appContext = context.applicationContext
        // PendingIntent extras were baked at push time and can be stale after
        // a rebind/delete/retarget: validate against the live binding first.
        val result = goAsync()
        scope.launch {
            try {
                val r = repo(appContext) ?: return@launch
                r.ensureLoaded()
                val frame = r.boundFrame(id)?.let { r.get(it) } ?: return@launch
                if (frame.id != frameId ||
                    frame.tapAction != LivingFrameTapAction.PLAY_AUDIO ||
                    frame.loopMode == LivingFrameLoopMode.BOOMERANG ||
                    !runCatching { r.audioFile(frame.id).isFile }.getOrDefault(false)
                ) {
                    return@launch
                }
                // Fallback player has no service to toggle off; stop it directly.
                if (LivingFramesAudioPlayer.activeFrameId == frameId) {
                    LivingFramesAudioPlayer.stop()
                    return@launch
                }
                try {
                    LivingFramesAudioService.toggle(
                        context = appContext,
                        frameId = frame.id,
                        speed = speed,
                        title = title,
                        positionMs = audioPosMs
                    )
                } catch (e: Exception) {
                    // ForegroundServiceStartNotAllowedException (API 31) is an
                    // Exception subclass; catching Exception covers it without an
                    // API-31 class reference on minSdk 26 runtimes.
                    fallbackAudio(appContext, frame.id, speed, audioPosMs, e)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Audio tap failed", e)
            } finally {
                runCatching { result.finish() }
            }
        }
    }

    private fun fallbackAudio(
        context: Context,
        frameId: String,
        speed: Float,
        positionMs: Long,
        cause: Exception
    ) {
        Log.w(TAG, "Audio FGS denied, fallback player frame=$frameId", cause)
        if (LivingFramesAudioPlayer.activeFrameId == frameId) {
            LivingFramesAudioPlayer.stop()
            return
        }
        val file = runCatching { repo(context)?.audioFile(frameId) }.getOrNull() ?: return
        LivingFramesAudioPlayer.play(context, frameId, file, speed, positionMs)
    }

    /**
     * Exact pause/resume. The tapped display step arrives in the intent, so
     * the frozen frame is the one the user saw, not the animation's first
     * frame. Resuming keeps that step as the new loop start.
     */
    private fun handlePausePlay(context: Context, intent: Intent) {
        val id = intent.getIntExtra(LivingFramesWidgetHelper.EXTRA_WIDGET_ID, -1)
        if (id <= 0) return
        val result = goAsync()
        scope.launch {
            try {
                val r = repo(context) ?: return@launch
                r.ensureLoaded()
                val frame = r.boundFrame(id)?.let { r.get(it) } ?: return@launch
                // A stale tap from an old RemoteViews must not freeze a widget
                // that no longer offers a way to resume.
                if (!frame.isAnimated ||
                    frame.tapAction != LivingFrameTapAction.PAUSE_PLAY
                ) {
                    LivingFramesPause.clear(context, id)
                    return@launch
                }
                // Two quick taps must toggle twice. Without this lock both
                // coroutines could read the same pre-toggle state and end up
                // paused (or both resume) after a double tap.
                synchronized(PAUSE_TOGGLE_LOCK) {
                    if (LivingFramesPause.point(context, id) != null) {
                        LivingFramesPause.resume(context, id)
                    } else {
                        val point = exactTapPoint(intent, frame)
                            ?: approximateCurrentPoint(context, id, frame)
                            ?: return@launch
                        LivingFramesPause.pause(context, id, point)
                    }
                }
                LivingFramesRenderWorker.enqueue(context, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pause toggle failed", e)
            } finally {
                runCatching { result.finish() }
            }
        }
    }

    /** The exact step carried by a child tap. Root taps omit the extras. */
    private fun exactTapPoint(
        intent: Intent,
        frame: LivingFrame
    ): LivingFramesPause.Point? {
        val from = intent.getIntExtra(LivingFramesWidgetHelper.EXTRA_STEP_FROM, -1)
        val to = intent.getIntExtra(LivingFramesWidgetHelper.EXTRA_STEP_TO, -1)
        if (from !in 0 until frame.frameCount ||
            to !in 0 until frame.frameCount
        ) {
            return null
        }
        val milli = intent.getIntExtra(LivingFramesWidgetHelper.EXTRA_STEP_MIX, 0)
        return LivingFramesPause.Point(
            from = from,
            to = to,
            mix = milli.coerceIn(0, 1000) / 1000f
        )
    }

    /**
     * Fallback for a root tap on a widget whose launcher does not deliver
     * child clicks. The last render report says when the loop started and
     * which child was first; the flipper advances on the launcher's clock, so
     * this reconstructs the child that should be on screen now. Exact child
     * taps always win, and a pause never needs this path.
     */
    /**
     * Elapsed wall time since the push that wrote [info]. Uptime is the
     * better clock (immune to wall-clock changes) but only while it is
     * sane: after a reboot the stored uptime refers to the PREVIOUS boot
     * and exceeds the new one, which used to freeze reconstruction at the
     * start index until uptime caught up (potentially days). Fall back to
     * the wall-clock anchor whenever the uptime anchor is impossible.
     */
    private fun elapsedSincePush(
        context: Context,
        info: LivingFramesWidgetHelper.WidgetInfo
    ): Long {
        val nowUptime = SystemClock.uptimeMillis()
        // Cross-boot check: uptime values from different boots are
        // incomparable even when now >= stored (push at prev-boot uptime
        // 5 min, tap at new-boot uptime 6 min reads as 1 min elapsed).
        val bootNow = LivingFramesWidgetHelper.currentBootCount(context)
        val sameBoot = info.bootCount < 0 || bootNow < 0 || bootNow == info.bootCount
        return if (sameBoot && info.uptimeMs > 0L && nowUptime >= info.uptimeMs) {
            nowUptime - info.uptimeMs
        } else {
            (System.currentTimeMillis() - info.atMs).coerceAtLeast(0L)
        }
    }

    private fun approximateCurrentPoint(
        context: Context,
        appWidgetId: Int,
        frame: LivingFrame
    ): LivingFramesPause.Point? {
        val info = LivingFramesWidgetHelper.readInfo(context, appWidgetId) ?: return null
        val fps = info.fps.takeIf { it > 0 } ?: LivingFrameEngine.playbackFps(frame)
        // Reconstruct with the PUSHED speed, not the live frame's: during
        // the edit→re-render window the children on screen were built from
        // the old frame, and mixing live speed in points at a step that
        // was never displayed.
        val pushedFrame = if (info.speed > 0f) frame.copy(speed = info.speed) else frame
        val steps = LivingFrameEngine.displaySteps(pushedFrame, fps)
        if (steps.isEmpty()) return null
        val start = info.startIndex.coerceIn(0, steps.lastIndex)
        val interval = LivingFrameFps.intervalMs(fps).coerceAtLeast(1)
        val elapsed = elapsedSincePush(context, info)
        val index = ((start + elapsed / interval) % steps.size).toInt()
        val step = steps[index.coerceIn(0, steps.lastIndex)]
        return LivingFramesPause.Point(step.from, step.to, step.mix)
    }

    private fun handlePin(context: Context, intent: Intent) {
        val result = goAsync()
        val requestedFrame = intent.getStringExtra(LivingFramesWidgetReceiver.EXTRA_FRAME_ID)
        val requestedWidget = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        scope.launch {
            try {
                val r = repo(context) ?: return@launch
                r.ensureLoaded()
                val loadFailed = r.isLoadFailed()
                // The frame carried by the callback is authoritative. Falling
                // back to the pending pin when that frame is missing could
                // attach a completely different set to the new widget.
                val frameId = if (requestedFrame != null) {
                    requestedFrame.takeIf { r.get(it) != null }
                } else {
                    LivingFramesWidgetHelper.peekPendingPinFrame(context)
                        ?.takeIf { r.get(it) != null }
                }
                if (frameId == null) {
                    // Keep a pending pin while the library is unreadable; the
                    // user may repair metadata and pin again.
                    if (!loadFailed) LivingFramesWidgetHelper.clearPendingPin(context)
                    return@launch
                }

                val target = if (
                    requestedWidget != AppWidgetManager.INVALID_APPWIDGET_ID &&
                    requestedWidget > 0
                ) {
                    requestedWidget
                } else {
                    // Ancient launchers omitted EXTRA_APPWIDGET_ID. Only bind
                    // when there is exactly one unbound widget, so a second
                    // pin can never steal the first widget.
                    val unbound = LivingFramesWidgetHelper.allWidgetIdsOrNull(context)
                        ?.filter { r.boundFrame(it) == null }
                        .orEmpty()
                    if (unbound.size == 1) unbound.single()
                    else AppWidgetManager.INVALID_APPWIDGET_ID
                }
                if (target != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val existing = r.boundFrame(target)
                    if (existing != null && existing != frameId) {
                        // Delayed callback for a widget the user already
                        // configured with another set: never overwrite it.
                        LivingFramesWidgetHelper.clearPendingPin(context)
                    } else if (r.bindWidget(target, frameId)) {
                        if (existing == frameId) {
                            // Rebind of the same set: drop stale per-widget state.
                            LivingFramesSlideshow.cancel(context, target)
                            LivingFramesPause.clear(context, target)
                            LivingFramesWidgetHelper.clearInfo(context, target)
                        }
                        LivingFramesWidgetHelper.clearPendingPin(context)
                        LivingFramesRenderWorker.enqueue(context, target)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pin callback failed", e)
            } finally {
                runCatching { result.finish() }
            }
        }
    }

    private fun handleAdvance(context: Context, intent: Intent) {
        val id = intent.getIntExtra(LivingFramesWidgetHelper.EXTRA_WIDGET_ID, -1)
        if (id <= 0) return
        val result = goAsync()
        scope.launch {
            try {
                val r = repo(context) ?: return@launch
                r.ensureLoaded()
                val frame = r.boundFrame(id)?.let { r.get(it) } ?: return@launch
                if (!frame.isSlideshow) return@launch
                val moved = if (intent.action == LivingFramesWidgetHelper.ACTION_SLIDE_ADVANCE) {
                    // The alarm is one-shot, but a concurrent refresh may
                    // already have advanced an overdue slot. Only move once.
                    LivingFramesSlideshow.ensureScheduled(context, id, frame)
                } else {
                    // A tap on a slideshow means "next photo now", even when
                    // the scheduled slot has not elapsed yet.
                    LivingFramesSlideshow.advanceNow(context, id, frame)
                    true
                }
                if (moved) {
                    // Rendering runs in a worker; this receiver finishes quickly.
                    LivingFramesRenderWorker.enqueue(context, id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Slideshow tick failed", e)
            } finally {
                runCatching { result.finish() }
            }
        }
    }

    private companion object {
        const val TAG = "LivingFramesAction"
        val PAUSE_TOGGLE_LOCK = Any()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
