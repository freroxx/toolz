package com.frerox.toolz.widget

import com.frerox.toolz.data.livingframes.LivingFrame
import com.frerox.toolz.data.livingframes.LivingFrameEngine
import com.frerox.toolz.data.livingframes.LivingFrameEstimate
import com.frerox.toolz.data.livingframes.LivingFrameFit
import com.frerox.toolz.data.livingframes.LivingFrameFps
import com.frerox.toolz.data.livingframes.LivingFrameLoopMode
import com.frerox.toolz.data.livingframes.LivingFrameLoopTransition
import com.frerox.toolz.data.livingframes.AnimatedImageDuration
import com.frerox.toolz.data.livingframes.LivingFrameQuality
import com.frerox.toolz.data.livingframes.LivingFrameSpeed
import com.frerox.toolz.data.livingframes.LivingFrameTapAction
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import java.io.ByteArrayInputStream
import com.frerox.toolz.data.livingframes.LivingFrameType
import com.frerox.toolz.data.livingframes.LivingFrameValidation
import com.frerox.toolz.widget.livingframes.LivingFramesSlideshow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingFrameEngineTest {

    @Test
    fun fps_snapsToFlipperSteps() {
        assertEquals(12, LivingFrameFps.snap(12))
        assertEquals(30, LivingFrameFps.snap(30))
        assertEquals(60, LivingFrameFps.snap(100))
        assertEquals(1, LivingFrameFps.snap(-5))
        assertEquals(60, LivingFrameFps.MAX)
        assertEquals(12, LivingFrameFps.DEFAULT)
        assertEquals(48, LivingFrameFps.snap(48))
        assertEquals(40, LivingFrameFps.snap(40))
    }

    @Test
    fun fps_atMostNeverExceedsTheCap() {
        // 900 frames over 20 s is 45 fps. Rounding up to 48 would need 960
        // frames and shorten the loop, so hard caps must round down.
        assertEquals(40, LivingFrameFps.atMost(45f))
        assertEquals(48, LivingFrameFps.atMost(48f))
        assertEquals(60, LivingFrameFps.atMost(100f))
        assertEquals(1, LivingFrameFps.atMost(0.5f))
    }

    @Test
    fun fps_intervalMatchesFlipperLayouts() {
        assertEquals(1000, LivingFrameFps.intervalMs(1))
        assertEquals(83, LivingFrameFps.intervalMs(12))
        assertEquals(33, LivingFrameFps.intervalMs(30))
        assertEquals(25, LivingFrameFps.intervalMs(40))
        assertEquals(21, LivingFrameFps.intervalMs(48))
        assertEquals(17, LivingFrameFps.intervalMs(60))
        assertEquals(12, LivingFrameFps.stepIndex(30))
        assertEquals(16, LivingFrameFps.stepIndex(60))
        assertEquals(40, LivingFrameFps.intervalMs(25))
        assertEquals(20, LivingFrameFps.intervalMs(50))
    }

    @Test
    fun playbackOrder_loopIsForward() {
        assertEquals(listOf(0, 1, 2), LivingFrameEngine.playbackOrder(3, LivingFrameLoopMode.LOOP))
        assertEquals(listOf(0), LivingFrameEngine.playbackOrder(1, LivingFrameLoopMode.LOOP))
    }

    @Test
    fun playbackOrder_boomerangHasNoSeamDuplicate() {
        assertEquals(
            listOf(0, 1, 2, 3, 2, 1),
            LivingFrameEngine.playbackOrder(4, LivingFrameLoopMode.BOOMERANG)
        )
        assertEquals(
            listOf(0, 1),
            LivingFrameEngine.playbackOrder(2, LivingFrameLoopMode.BOOMERANG)
        )
    }

    @Test
    fun loopDuration_keepsRealTimeLength() {
        assertEquals(4 * 1000L / 12, LivingFrameEngine.loopDurationMs(4, 12, LivingFrameLoopMode.LOOP))
    }

    @Test
    fun loopDuration_appliesSpeed() {
        assertEquals(1_000L, LivingFrameEngine.loopDurationMs(12, 12, LivingFrameLoopMode.LOOP))
        assertEquals(500L, LivingFrameEngine.loopDurationMs(12, 12, LivingFrameLoopMode.LOOP, 2f))
        assertEquals(2_000L, LivingFrameEngine.loopDurationMs(12, 12, LivingFrameLoopMode.LOOP, 0.5f))
    }

    @Test
    fun displaySequence_identityAtSourceRate() {
        assertEquals(
            listOf(0, 1, 2, 3),
            LivingFrameEngine.displaySequence(4, 12, 12, 1f, LivingFrameLoopMode.LOOP)
        )
    }

    @Test
    fun displaySequence_speedResamplesWithoutReencoding() {
        // 2× drops every other source frame; 0.5× repeats each one.
        assertEquals(
            listOf(0, 2),
            LivingFrameEngine.displaySequence(4, 12, 12, 2f, LivingFrameLoopMode.LOOP)
        )
        assertEquals(
            listOf(0, 0, 1, 1, 2, 2, 3, 3),
            LivingFrameEngine.displaySequence(4, 12, 12, 0.5f, LivingFrameLoopMode.LOOP)
        )
    }

    @Test
    fun displaySequence_higherDisplayFpsRepeatsFrames() {
        // 24 fps from a 12 fps capture repeats each frame. It cannot add detail,
        // but it keeps the real-time length and gives the launcher a smoother
        // flip cadence.
        assertEquals(
            listOf(0, 0, 1, 1, 2, 2, 3, 3),
            LivingFrameEngine.displaySequence(4, 12, 24, 1f, LivingFrameLoopMode.LOOP)
        )
    }

    @Test
    fun displaySequence_includesBoomerangReturnPath() {
        assertEquals(
            listOf(0, 1, 2, 3, 2, 1),
            LivingFrameEngine.displaySequence(4, 12, 12, 1f, LivingFrameLoopMode.BOOMERANG)
        )
    }

    @Test
    fun requiredSourceSide_coversTheCroppedAxisForFill() {
        // A 466×473 widget showing a 16:9 clip keeps only the middle 466 px
        // of a 841×473 scaled source, so 473 alone would decode at 480×270
        // and upscale. The crop requires the source's long side.
        assertEquals(
            841,
            LivingFrameEngine.requiredSourceSide(
                466, 473, 1920, 1080, LivingFrameFit.FILL
            )
        )
        assertEquals(
            829,
            LivingFrameEngine.requiredSourceSide(
                466, 473, 1080, 1920, LivingFrameFit.FILL
            )
        )
        assertEquals(
            800,
            LivingFrameEngine.requiredSourceSide(
                800, 400, 1080, 1080, LivingFrameFit.FILL
            )
        )
    }

    @Test
    fun requiredSourceSide_fitOnlyNeedsTheWidgetBounds() {
        assertEquals(
            473,
            LivingFrameEngine.requiredSourceSide(
                466, 473, 1920, 1080, LivingFrameFit.FIT
            )
        )
        assertEquals(
            1600,
            LivingFrameEngine.requiredSourceSide(
                1600, 900, 1080, 1920, LivingFrameFit.FIT
            )
        )
    }

    @Test
    fun requiredSourceSide_isNeverZeroForTinyGeometry() {
        assertTrue(
            LivingFrameEngine.requiredSourceSide(
                1, 1, 1, 1, LivingFrameFit.FILL
            ) >= 1
        )
        assertEquals(
            2,
            LivingFrameEngine.requiredSourceSide(
                0, 0, 0, 0, LivingFrameFit.FIT
            )
        )
    }

    @Test
    fun displayDuration_keepsRealTimeLengthAcrossDisplayRates() {
        // flipInterval is a whole number of milliseconds, so the flipper's
        // real rate is 12.05 or 58.8 fps and a loop can miss the nominal
        // length by one tick. What matters is that changing the display rate
        // does not make the same clip play noticeably longer or shorter.
        fun assertWithinOneTick(expected: Long, actual: Long, tickMs: Long) {
            assertTrue(
                "expected $expected ± $tickMs but was $actual",
                actual in (expected - tickMs)..(expected + tickMs)
            )
        }
        assertWithinOneTick(
            1_000L,
            LivingFrameEngine.displayDurationMs(12, 12, 12, 1f, LivingFrameLoopMode.LOOP),
            83L
        )
        assertWithinOneTick(
            1_000L,
            LivingFrameEngine.displayDurationMs(12, 12, 60, 1f, LivingFrameLoopMode.LOOP),
            17L
        )
        assertWithinOneTick(
            500L,
            LivingFrameEngine.displayDurationMs(12, 12, 60, 2f, LivingFrameLoopMode.LOOP),
            17L
        )
    }

    @Test
    fun estimate_preservesAspectAndCapsLongestEdge() {
        assertEquals(
            1920 to 1080,
            LivingFrameEstimate.storedSize(1920, 1080, LivingFrameQuality.HIGH)
        )
        assertEquals(
            1920 to 1080,
            LivingFrameEstimate.storedSize(3840, 2160, LivingFrameQuality.HIGH)
        )
        assertEquals(
            1080 to 1920,
            LivingFrameEstimate.storedSize(1080, 1920, LivingFrameQuality.HIGH)
        )
        // Never upscale a source that is already smaller than the preset.
        assertEquals(
            100 to 100,
            LivingFrameEstimate.storedSize(100, 100, LivingFrameQuality.COMPACT)
        )
        assertEquals(
            2 to 2,
            LivingFrameEstimate.storedSize(0, 0, LivingFrameQuality.COMPACT)
        )
    }

    @Test
    fun estimate_matchesMeasured1080pHighSet() {
        val bytes = LivingFrameEstimate.bytes(1920, 1080, LivingFrameQuality.HIGH, 900)
        // The real 900-frame High set the user measured was 62.5 MB. The old
        // estimate showed ~250 MB because it squared the preset side and
        // treated the WebP quality value as bytes.
        assertTrue("bytes=$bytes", bytes in 58_000_000L..68_000_000L)
        assertTrue(
            bytes < LivingFrameEstimate.bytes(1920, 1080, LivingFrameQuality.ULTRA, 900)
        )
        assertTrue(
            bytes > LivingFrameEstimate.bytes(1920, 1080, LivingFrameQuality.COMPACT, 900)
        )
    }

    @Test
    fun estimate_effectiveFpsHonoursPresetCap() {
        assertEquals(30, LivingFrameEstimate.effectiveFps(60, LivingFrameQuality.HIGH))
        assertEquals(24, LivingFrameEstimate.effectiveFps(60, LivingFrameQuality.COMPACT))
        assertEquals(12, LivingFrameEstimate.effectiveFps(12, LivingFrameQuality.COMPACT))
        assertEquals(1, LivingFrameEstimate.effectiveFps(0, LivingFrameQuality.ULTRA))
    }

    @Test
    fun sourceFps_fallsBackToFifteenForOldMetadata() {
        val base = LivingFrame(
            id = "old", name = "x", type = LivingFrameType.VIDEO,
            frameCount = 10, width = 100, height = 100, fps = 60
        )
        assertEquals(15, base.sourceFps)
        assertEquals(24, base.copy(capturedFps = 24).sourceFps)
    }

    @Test
    fun plan_staticUsesFullScaleWhenTheBudgetFits() {
        val full = LivingFrameEngine.planStatic(
            frameCount = 4,
            sourceFps = 12,
            speed = 1f,
            requestedFps = 12,
            widthPx = 100,
            heightPx = 100,
            opaque = true,
            budgetBytes = 10_000_000L,
            loopMode = LivingFrameLoopMode.LOOP
        )!!
        assertEquals(1f, full.scale)
        assertEquals(1, full.step)
        assertEquals(4, full.frames)
        assertEquals(12, full.effectiveFps)
        assertEquals(false, full.reduced)
        assertEquals(false, full.transition)
    }

    @Test
    fun plan_staticBudgetsParcelChildrenNotUniqueBitmaps() {
        val p = LivingFrameEngine.planStatic(
            frameCount = 12,
            sourceFps = 12,
            speed = 1f,
            requestedFps = 60,
            widthPx = 100,
            heightPx = 100,
            opaque = true,
            budgetBytes = 1_000_000L,
            loopMode = LivingFrameLoopMode.LOOP
        )!!
        val steps = LivingFrameEngine.displaySteps(
            12, 12, 60, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.NONE
        )
        // 59 children, 12 unique pictures. RemoteViews marshalling copies
        // the bitmap into the parcel once per CHILD, so the budget must
        // price children (59 × ~40 KB ARGB ≈ 2.4 MB > 1 MB budget), not
        // unique pictures (12 × 40 KB would fit at full scale pretending
        // repeats are free — the push then got rejected by the host and
        // everything re-rendered at halved budgets). The planner now
        // downscales slightly to fit honestly instead.
        assertEquals(steps.size, p.frames)
        assertEquals(12, steps.toHashSet().size)
        assertEquals(60, p.effectiveFps)
        assertTrue("parcel pricing must force a downscale here", p.scale < 1f)
        assertTrue(p.bytes <= 1_000_000L)
    }

    @Test
    fun plan_staticUsesRgb565BeforeDownscalingOpaqueVideo() {
        val p = LivingFrameEngine.planStatic(
            frameCount = 4,
            sourceFps = 12,
            speed = 1f,
            requestedFps = 12,
            widthPx = 1_000,
            heightPx = 500,
            opaque = true,
            budgetBytes = 5_000_000L,
            loopMode = LivingFrameLoopMode.LOOP
        )!!
        // ARGB at full size is ~8 MB; 565 at full size is ~4 MB, so keep the
        // pixels and spend colour depth instead of scaling the video down.
        assertEquals(1f, p.scale)
        assertTrue(p.rgb565)
        assertTrue(p.bytes <= 5_000_000L)
    }

    @Test
    fun plan_staticIncludesSeamBlendsInTheBudget() {
        val plain = LivingFrameEngine.planStatic(
            frameCount = 4,
            sourceFps = 12,
            speed = 1f,
            requestedFps = 12,
            widthPx = 100,
            heightPx = 100,
            opaque = true,
            budgetBytes = 10_000_000L,
            loopMode = LivingFrameLoopMode.LOOP,
            transition = LivingFrameLoopTransition.NONE
        )!!
        val faded = LivingFrameEngine.planStatic(
            frameCount = 4,
            sourceFps = 12,
            speed = 1f,
            requestedFps = 12,
            widthPx = 100,
            heightPx = 100,
            opaque = true,
            budgetBytes = 10_000_000L,
            loopMode = LivingFrameLoopMode.LOOP,
            transition = LivingFrameLoopTransition.FADE
        )!!
        assertEquals(4, plain.frames)
        // Seam blends are reserved from the normal ticks, not appended, so
        // the loop length and duration do not grow when a transition is on.
        assertEquals(plain.frames, faded.frames)
        assertEquals(true, faded.transition)
        assertTrue(faded.bytes >= plain.bytes)
    }

    @Test
    fun plan_staticReturnsNullInsteadOfBlurringBelowItsFloor() {
        val p = LivingFrameEngine.planStatic(
            frameCount = 40,
            sourceFps = 30,
            speed = 1f,
            requestedFps = 30,
            widthPx = 1000,
            heightPx = 1000,
            opaque = true,
            budgetBytes = 1_000L,
            loopMode = LivingFrameLoopMode.LOOP
        )
        assertNull(p)
    }

    @Test
    fun plan_staticAlwaysFitsTheProvidedBudgetWhenItReturns() {
        for (n in listOf(2, 4, 12, 40)) {
            for (opaque in listOf(true, false)) {
                for (mode in LivingFrameLoopMode.entries) {
                    for (transition in LivingFrameLoopTransition.entries) {
                        for (budget in listOf(100_000L, 1_000_000L, 8_500_000L)) {
                            val p = LivingFrameEngine.planStatic(
                                n, 12, 1f, 30, 1080, 2400, opaque, budget,
                                mode, transition
                            ) ?: continue
                            val expected = LivingFrameEngine.displaySteps(
                                n, 12, p.effectiveFps, 1f, mode, transition
                            ).size
                            assertTrue(
                                "n=$n opaque=$opaque mode=$mode transition=$transition " +
                                        "budget=$budget bytes=${p.bytes}",
                                p.bytes <= budget
                            )
                            assertEquals(expected, p.frames)
                            assertTrue(p.outW >= 2 && p.outH >= 2)
                            assertTrue(p.scale >= LivingFrameEngine.MIN_STATIC_SCALE)
                            assertTrue(p.effectiveFps >= LivingFrameEngine.MIN_STATIC_FPS)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun plan_stillAlwaysFitsASaneBudget() {
        for (pixels in listOf(100 to 100, 1080 to 2400)) {
            for (opaque in listOf(true, false)) {
                for (budget in listOf(100_000L, 1_000_000L, 8_500_000L)) {
                    val p = LivingFrameEngine.planStill(
                        pixels.first, pixels.second, opaque, budget
                    )
                    assertTrue(
                        "opaque=$opaque budget=$budget bytes=${p.bytes}",
                        p.bytes <= budget
                    )
                    assertEquals(1, p.frames)
                    assertTrue(p.outW >= 2 && p.outH >= 2)
                }
            }
        }
    }

    @Test
    fun plan_extremeAspectStillFitsItsBudget() {
        for ((opaque, budget) in listOf(true to 4_096L, false to 4_096L)) {
            val p = LivingFrameEngine.planStill(2, 8_000, opaque, budget)
            assertTrue("opaque=$opaque bytes=${p.bytes}", p.bytes <= budget)
            assertTrue(p.outW >= 2 && p.outH >= 2)
            assertEquals(1, p.frames)
        }
    }

    @Test
    fun displaySteps_noneHasNoBlends() {
        val steps = LivingFrameEngine.displaySteps(
            4, 12, 12, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.NONE
        )
        assertEquals(4, steps.size)
        assertTrue(steps.none { it.blended })
    }

    @Test
    fun displaySteps_fadeAddsOrderedSeamBlends() {
        val steps = LivingFrameEngine.displaySteps(
            24, 12, 12, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.FADE
        )
        // Reserved, not appended: total ticks match the NONE loop exactly.
        assertEquals(24, steps.size)
        val seam = steps.filter { it.blended }
        assertTrue(seam.isNotEmpty())
        assertTrue(seam.all { it.to == 0 && it.mix in 0f..1f })
        assertTrue(seam.zipWithNext().all { (a, b) -> b.mix > a.mix })
        assertEquals(23, seam.last().from)
        // Tiny loops keep every frame pure instead of dissolving most of it.
        val tiny = LivingFrameEngine.displaySteps(
            4, 12, 12, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.FADE
        )
        assertEquals(4, tiny.size)
        assertTrue(tiny.none { it.blended })
    }

    @Test
    fun displaySteps_boomerangIgnoresTransition() {
        val plain = LivingFrameEngine.displaySteps(
            4, 12, 12, 1f, LivingFrameLoopMode.BOOMERANG, LivingFrameLoopTransition.NONE
        )
        val faded = LivingFrameEngine.displaySteps(
            4, 12, 12, 1f, LivingFrameLoopMode.BOOMERANG, LivingFrameLoopTransition.BLUR
        )
        assertEquals(plain, faded)
        assertTrue(faded.none { it.blended })
    }

    @Test
    fun displaySteps_singleFrameHasNothingToFade() {
        val steps = LivingFrameEngine.displaySteps(
            1, 12, 12, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.FADE
        )
        assertEquals(1, steps.size)
        assertEquals(0, steps.single().from)
    }

    @Test
    fun displayDuration_seamDoesNotExtendLoop() {
        val none = LivingFrameEngine.displayDurationMs(
            4, 12, 12, 1f, LivingFrameLoopMode.LOOP,
            LivingFrameLoopTransition.NONE
        )
        assertEquals(4 * 83L, none)
        assertEquals(
            none,
            LivingFrameEngine.displayDurationMs(
                4, 12, 12, 1f, LivingFrameLoopMode.LOOP,
                LivingFrameLoopTransition.FADE
            )
        )
    }

    @Test
    fun rotateSteps_startsAtTheSavedPausePoint() {
        val steps = LivingFrameEngine.displaySteps(
            4, 12, 12, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.FADE
        )
        val rotated = LivingFrameEngine.rotateSteps(steps, 2)
        assertEquals(steps.size, rotated.size)
        assertEquals(steps[2], rotated.first())
        assertEquals(steps[0], LivingFrameEngine.rotateSteps(steps, 0).first())
        // A stale index from a larger previous loop clamps instead of crashing.
        assertEquals(steps.last(), LivingFrameEngine.rotateSteps(steps, 999).first())
    }

    @Test
    fun nearestStepIndex_findsBlendsAndSurvivesMissingFrames() {
        val steps = LivingFrameEngine.displaySteps(
            4, 12, 12, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.FADE
        )
        val seam = steps.last()
        assertEquals(steps.lastIndex, LivingFrameEngine.nearestStepIndex(steps, 3, 0, seam.mix))
        assertEquals(2, LivingFrameEngine.nearestStepIndex(steps, 2, 2, 0f))
        // The loop changed and `to` no longer exists: keep the `from` frame.
        assertEquals(2, LivingFrameEngine.nearestStepIndex(steps, 2, 9, 0f))
        assertEquals(0, LivingFrameEngine.nearestStepIndex(emptyList(), seam.from, seam.to, 0f))
    }

    @Test
    fun cornerRadii_compensateForRenderScale() {
        val r = LivingFrameEngine.cornerRadii(
            cornerDp = 24,
            densityX = 5f,
            densityY = 3f,
            widthPx = 1000,
            heightPx = 600
        )
        assertEquals(120f, r.rx, 0.01f)
        assertEquals(72f, r.ry, 0.01f)
    }

    @Test
    fun cornerRadii_clampToHalfTheOutputAndIgnoreZero() {
        val clamped = LivingFrameEngine.cornerRadii(40, 10f, 10f, 100, 50)
        assertEquals(50f, clamped.rx, 0.01f)
        assertEquals(25f, clamped.ry, 0.01f)
        assertEquals(0f, LivingFrameEngine.cornerRadii(0, 3f, 3f, 100, 100).rx, 0f)
    }

    @Test
    fun densityScale_matchesOutputOverWidget() {
        assertEquals(2f, LivingFrameEngine.densityScale(1f, 400, 200), 0.0001f)
        assertEquals(1f, LivingFrameEngine.densityScale(1f, 200, 200), 0.0001f)
        assertEquals(3f, LivingFrameEngine.densityScale(1.5f, 400, 200), 0.0001f)
    }

    @Test
    fun validation_rejectsUnsafeIds() {
        val base = LivingFrame(
            id = "../escape", name = "x",
            type = LivingFrameType.PHOTO,
            frameCount = 1, width = 100, height = 100
        )
        assertNull(LivingFrameValidation.normalize(base))
        assertNull(LivingFrameValidation.normalize(base.copy(id = "")))
    }

    @Test
    fun validation_clampsCorruptMetadata() {
        val frame = LivingFrame(
            id = "safe_id-1",
            name = "  ",
            type = LivingFrameType.SLIDESHOW,
            frameCount = 999,
            width = 99_999,
            height = -5,
            fps = 999,
            opacity = 5f,
            cornerRadiusDp = 999,
            slideshowIntervalMin = 99_999
        )
        val fixed = LivingFrameValidation.normalize(frame)!!
        // Blank stays blank; the UI renders the localized untitled string.
        assertEquals("", fixed.name)
        assertEquals(LivingFramesRepository.MAX_SLIDES, fixed.frameCount)
        assertEquals(8_192, fixed.width)
        assertEquals(1, fixed.height)
        assertEquals(60, fixed.fps)
        assertEquals(1f, fixed.opacity)
        assertEquals(48, fixed.cornerRadiusDp)
        assertEquals(1_440, fixed.slideshowIntervalMin)
    }

    @Test
    fun validation_clampsSpeedResolutionAndCaptureRate() {
        val base = LivingFrame(
            id = "clamps", name = "x", type = LivingFrameType.VIDEO,
            frameCount = 10, width = 100, height = 100
        )
        assertEquals(4f, LivingFrameValidation.normalize(base.copy(speed = 99f))!!.speed)
        assertEquals(0.25f, LivingFrameValidation.normalize(base.copy(speed = -1f))!!.speed)
        assertEquals(1f, LivingFrameValidation.normalize(base.copy(speed = 1.1f))!!.speed)
        assertEquals(
            100,
            LivingFrameValidation.normalize(base.copy(resolutionPercent = 999))!!.resolutionPercent
        )
        assertEquals(
            40,
            LivingFrameValidation.normalize(base.copy(resolutionPercent = 0))!!.resolutionPercent
        )
        assertEquals(
            45,
            LivingFrameValidation.normalize(base.copy(resolutionPercent = 47))!!.resolutionPercent
        )
        assertEquals(
            60,
            LivingFrameValidation.normalize(base.copy(capturedFps = 999))!!.capturedFps
        )
        assertEquals(
            0,
            LivingFrameValidation.normalize(base.copy(capturedFps = -5))!!.capturedFps
        )
    }

    @Test
    fun validation_trimsTapTargetRoute() {
        val base = LivingFrame(
            id = "tap", name = "x", type = LivingFrameType.PHOTO,
            frameCount = 1, width = 100, height = 100,
            tapAction = LivingFrameTapAction.OPEN_TOOL,
            tapTargetRoute = "  notes/editor  "
        )
        assertEquals(
            "notes/editor",
            LivingFrameValidation.normalize(base)!!.tapTargetRoute
        )
    }

    @Test
    fun validation_clampsFrameCountByType() {
        val base = LivingFrame(
            id = "typed", name = "x", type = LivingFrameType.GIF,
            frameCount = 9999, width = 100, height = 100
        )
        assertEquals(LivingFramesRepository.MAX_FRAMES, LivingFrameValidation.normalize(base)!!.frameCount)
        assertEquals(
            LivingFramesRepository.MAX_SLIDES,
            LivingFrameValidation.normalize(base.copy(type = LivingFrameType.SLIDESHOW))!!.frameCount
        )
        assertEquals(
            1,
            LivingFrameValidation.normalize(base.copy(type = LivingFrameType.PHOTO))!!.frameCount
        )
    }

    @Test
    fun shuffle_cyclesNeverRepeatAtTheSeam() {
        val count = 7
        var previousLast: Int? = null
        for (position in 0 until count * 20) {
            val index = LivingFrameEngine.slideIndex(position, count, true, 1234L)
            if (position % count == 0 && previousLast != null) {
                assertTrue("cycle seam repeated $index", index != previousLast)
            }
            if (position % count == count - 1) previousLast = index
        }
    }

    @Test
    fun shuffle_isDeterministicPermutation() {
        val a = LivingFrameEngine.shuffleOrder(5, 42L)
        val b = LivingFrameEngine.shuffleOrder(5, 42L)
        assertEquals(a, b)
        assertEquals(listOf(0, 1, 2, 3, 4), a.sorted())
    }

    @Test
    fun slideIndex_plainOrderWithoutShuffle() {
        assertEquals(2, LivingFrameEngine.slideIndex(7, 5, false, 1L))
        assertEquals(0, LivingFrameEngine.slideIndex(99, 1, true, 1L))
    }

    @Test
    fun slideshow_defaultsAreSane() {
        val frame = LivingFrame(
            id = "x", name = "s",
            type = LivingFrameType.SLIDESHOW,
            frameCount = 5, width = 100, height = 100
        )
        assertEquals(60, frame.slideshowIntervalMin)
        assertEquals(false, frame.shuffle)
        assertTrue(frame.isSlideshow)
    }

    @Test
    fun slideshow_intervalOptions_coverMinutesToDaily() {
        val opts = LivingFramesSlideshow.INTERVALS_MIN
        assertTrue(opts.contains(15))
        assertTrue(opts.contains(1440))
        assertTrue(opts.all { it in 1..1440 })
    }

    @Test
    fun slideshow_nextParts_roundsMinutesUpAndKeepsExactHours() {
        assertEquals(
            LivingFramesSlideshow.NextParts.UnderMinute,
            LivingFramesSlideshow.nextParts(30_000L)
        )
        assertEquals(
            LivingFramesSlideshow.NextParts.Minutes(2),
            LivingFramesSlideshow.nextParts(119_000L)
        )
        assertEquals(
            LivingFramesSlideshow.NextParts.Hours(1, 0),
            LivingFramesSlideshow.nextParts(3_600_000L)
        )
        assertEquals(
            LivingFramesSlideshow.NextParts.Hours(1, 1),
            LivingFramesSlideshow.nextParts(3_660_000L)
        )
        assertEquals(
            LivingFramesSlideshow.NextParts.Hours(24, 0),
            LivingFramesSlideshow.nextParts(86_400_000L)
        )
    }

    @Test
    fun playbackFps_requestedFpsIsACeiling() {
        assertEquals(30, LivingFrameEngine.playbackFps(30, 60, 1f))
        assertEquals(12, LivingFrameEngine.playbackFps(30, 12, 1f))
        assertEquals(30, LivingFrameEngine.playbackFps(30, 30, 1f))
    }

    @Test
    fun playbackFps_speedChangesTheNeededRate() {
        assertEquals(60, LivingFrameEngine.playbackFps(30, 60, 2f))
        assertEquals(15, LivingFrameEngine.playbackFps(30, 60, 0.5f))
        assertEquals(20, LivingFrameEngine.playbackFps(15, 60, 1.25f))
        assertEquals(8, LivingFrameEngine.playbackFps(30, 60, 0.25f))
    }

    @Test
    fun playbackFps_zeroInputsDoNotExplode() {
        assertEquals(1, LivingFrameEngine.playbackFps(0, 30, 1f))
        assertEquals(1, LivingFrameEngine.playbackFps(30, 0, 1f))
    }

    @Test
    fun playbackFps_frameOverloadFallsBackThroughSourceFps() {
        val legacy = LivingFrame(
            id = "legacy", name = "x", type = LivingFrameType.VIDEO,
            frameCount = 30, width = 100, height = 100,
            fps = 60, speed = 1f, capturedFps = 0
        )
        // Old metadata: sourceFps caps the fallback at 15.
        assertEquals(15, LivingFrameEngine.playbackFps(legacy))
        assertEquals(30, LivingFrameEngine.playbackFps(legacy.copy(capturedFps = 30)))
    }

    @Test
    fun displaySequence_extremeDecimationDoesNotCollapseToLastFrame() {
        val seq = LivingFrameEngine.displaySequence(
            10, 30, 1, 4f, LivingFrameLoopMode.LOOP
        )
        assertEquals(1, seq.size)
        assertTrue("collapsed to last frame: $seq", seq[0] != 9)
    }

    @Test
    fun displaySequence_highFpsRatesResampleAgainstRealInterval() {
        val seq48 = LivingFrameEngine.displaySequence(
            48, 24, 48, 1f, LivingFrameLoopMode.LOOP
        )
        assertEquals(95, seq48.size)
        assertEquals(0, seq48.first())
        assertTrue(seq48.zipWithNext().all { (a, b) -> b >= a })

        val seq60 = LivingFrameEngine.displaySequence(
            30, 30, 60, 1f, LivingFrameLoopMode.LOOP
        )
        assertEquals(59, seq60.size)
        assertEquals(29, seq60.last())
    }

    @Test
    fun planStatic_capsChildrenAt360() {
        assertEquals(360, LivingFrameEngine.MAX_STATIC_CHILDREN)
        // Decimation floor is top/3 (10 fps here): 900@30 fits the child cap
        // at 10 fps (300 children) but nothing lower — deeper cuts stream.
        val plan = LivingFrameEngine.planStatic(
            frameCount = 900, sourceFps = 30, speed = 1f, requestedFps = 30,
            widthPx = 400, heightPx = 400, opaque = false,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP
        )!!
        assertTrue(plan.frames <= LivingFrameEngine.MAX_STATIC_CHILDREN)
        assertEquals(10, plan.effectiveFps)
        val plan600 = LivingFrameEngine.planStatic(
            frameCount = 600, sourceFps = 30, speed = 1f, requestedFps = 30,
            widthPx = 400, heightPx = 400, opaque = false,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP
        )!!
        assertEquals(15, plan600.effectiveFps)
    }

    @Test
    fun planStatic_singleFrameAndZeroBudgetReturnNull() {
        assertNull(
            LivingFrameEngine.planStatic(
                1, 30, 1f, 30, 400, 400, false, 500_000_000L, LivingFrameLoopMode.LOOP
            )
        )
        assertNull(
            LivingFrameEngine.planStatic(
                100, 30, 1f, 30, 400, 400, false, 0L, LivingFrameLoopMode.LOOP
            )
        )
    }

    @Test
    fun planStatic_deepDecimationAllowsRatesBelowThirdDownToMinStaticFps() {
        // 1200 frames at 30 fps is a 40 s loop: at the normal decimation
        // floor (top/3 = 10 fps) it needs 400 children, over the 360 cap,
        // so the normal planner returns null and the caller streams.
        val normal = LivingFrameEngine.planStatic(
            frameCount = 1200, sourceFps = 30, speed = 1f, requestedFps = 30,
            widthPx = 400, heightPx = 400, opaque = false,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP
        )
        assertNull(normal)
        // Deep decimation (attempted before streaming): 8 fps keeps the
        // loop duration and fits 320 children, so it can play statically
        // on hosts that mishandle streaming view loads.
        val deep = LivingFrameEngine.planStatic(
            frameCount = 1200, sourceFps = 30, speed = 1f, requestedFps = 30,
            widthPx = 400, heightPx = 400, opaque = false,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP,
            deepDecimation = true
        )!!
        assertEquals(8, deep.effectiveFps)
        assertEquals(LivingFrameEngine.MIN_STATIC_FPS, deep.effectiveFps)
        assertTrue(deep.frames <= LivingFrameEngine.MAX_STATIC_CHILDREN)
    }

    @Test
    fun planStatic_dropsFpsWhenTopRateDoesNotFitAtFullScale() {
        val plan = LivingFrameEngine.planStatic(
            frameCount = 100, sourceFps = 30, speed = 1f, requestedFps = 30,
            widthPx = 100, heightPx = 100, opaque = false,
            budgetBytes = 3_000_000L, loopMode = LivingFrameLoopMode.LOOP,
            minScale = 1f
        )!!
        assertEquals(20, plan.effectiveFps)
    }

    @Test
    fun validation_sanitizesNonFiniteAndHugeValues() {
        val base = LivingFrame(
            id = "nan", name = "x", type = LivingFrameType.VIDEO,
            frameCount = 10, width = 100, height = 100
        )
        val fixed = LivingFrameValidation.normalize(
            base.copy(speed = Float.NaN, opacity = Float.NaN, avgFrameBytes = Long.MAX_VALUE)
        )!!
        assertEquals(1f, fixed.speed)
        assertEquals(1f, fixed.opacity)
        assertEquals(LivingFramesRepository.MAX_SET_BYTES, fixed.avgFrameBytes)
        assertEquals(
            LivingFramesRepository.MAX_SET_BYTES * 900L,
            base.copy(avgFrameBytes = LivingFramesRepository.MAX_SET_BYTES, frameCount = 900).storedBytes
        )
    }

    @Test
    fun validation_idLengthBoundary() {
        val base = LivingFrame(
            id = "a".repeat(64), name = "x", type = LivingFrameType.PHOTO,
            frameCount = 1, width = 10, height = 10
        )
        assertTrue(LivingFrameValidation.normalize(base) != null)
        assertNull(LivingFrameValidation.normalize(base.copy(id = "a".repeat(65))))
    }

    @Test
    fun estimate_zeroFramesCoercesToOne() {
        val one = LivingFrameEstimate.bytesForStoredSize(1920, 1080, LivingFrameQuality.HIGH, 1)
        assertTrue(one > 0)
        assertEquals(one, LivingFrameEstimate.bytesForStoredSize(1920, 1080, LivingFrameQuality.HIGH, 0))
        assertEquals(60, LivingFrameEstimate.effectiveFps(120, LivingFrameQuality.ULTRA))
        assertEquals(1, LivingFrameEstimate.effectiveFps(0, LivingFrameQuality.ULTRA))
    }

    @Test
    fun slideIndex_twoPhotosAlternateEvenWhenShuffled() {
        assertEquals(1, LivingFrameEngine.slideIndex(5, 2, true, 9L))
        assertEquals(0, LivingFrameEngine.slideIndex(4, 2, true, 9L))
    }

    @Test
    fun speed_labelUsesLocaleNumberFormat() {
        // Test environments run with a dot decimal separator by default.
        assertEquals("×1.0", LivingFrameSpeed.label(1f))
        assertEquals("×0.25", LivingFrameSpeed.label(0.25f))
        assertEquals("×1.0", LivingFrameSpeed.label(Float.NaN))
    }

    @Test
    fun formatBytes_negativeAndSmallValues() {
        assertEquals("0 B", LivingFramesRepository.formatBytes(-50L))
        assertEquals("512 B", LivingFramesRepository.formatBytes(512L))
        assertTrue(LivingFramesRepository.formatBytes(1536L).endsWith("KB"))
    }

    @Test
    fun playbackOrder_boomerangEdgesAndDuration() {
        assertEquals(listOf(0), LivingFrameEngine.playbackOrder(1, LivingFrameLoopMode.BOOMERANG))
        assertEquals(
            listOf(0, 1, 2, 1),
            LivingFrameEngine.playbackOrder(3, LivingFrameLoopMode.BOOMERANG)
        )
        assertEquals(
            600L,
            LivingFrameEngine.loopDurationMs(4, 10, LivingFrameLoopMode.BOOMERANG, 1f)
        )
    }

    @Test
    fun animatedDuration_parsesGifDelays() {
        fun gce(delayCs: Int) = byteArrayOf(
            0x21, 0xF9.toByte(), 0x04, 0x00,
            (delayCs and 0xFF).toByte(), (delayCs shr 8 and 0xFF).toByte(), 0x00, 0x00
        )
        val gif = "GIF89a".encodeToByteArray() +
            byteArrayOf(1, 0, 1, 0, 0x70, 0, 0) +
            gce(5) +
            byteArrayOf(
                0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0x00,
                0x02, 0x01, 0x00, 0x00
            ) +
            gce(20) +
            byteArrayOf(0x3B)
        assertEquals(250L, AnimatedImageDuration.readDurationMs(ByteArrayInputStream(gif)))
    }

    @Test
    fun animatedDuration_parsesWebpFrameDurations() {
        fun chunk(type: String, payload: ByteArray): ByteArray {
            val size = payload.size
            val header = type.encodeToByteArray() + byteArrayOf(
                (size and 0xFF).toByte(),
                (size shr 8 and 0xFF).toByte(),
                (size shr 16 and 0xFF).toByte(), 0
            )
            val pad = if (size % 2 == 1) byteArrayOf(0) else byteArrayOf()
            return header + payload + pad
        }
        fun anmf(durationMs: Int): ByteArray {
            val payload = ByteArray(20)
            payload[12] = (durationMs and 0xFF).toByte()
            payload[13] = (durationMs shr 8 and 0xFF).toByte()
            payload[14] = (durationMs shr 16 and 0xFF).toByte()
            return chunk("ANMF", payload)
        }
        val body = "WEBP".encodeToByteArray() +
            chunk("ANIM", ByteArray(6)) + anmf(100) + anmf(250)
        val riff = ByteArray(8)
        riff[0] = 'R'.code.toByte(); riff[1] = 'I'.code.toByte()
        riff[2] = 'F'.code.toByte(); riff[3] = 'F'.code.toByte()
        val total = 4 + body.size
        riff[4] = (total and 0xFF).toByte()
        riff[5] = (total shr 8 and 0xFF).toByte()
        riff[6] = (total shr 16 and 0xFF).toByte()
        assertEquals(350L, AnimatedImageDuration.readDurationMs(ByteArrayInputStream(riff + body)))
    }

    @Test
    fun animatedDuration_unknownInputReturnsNull() {
        assertNull(AnimatedImageDuration.readDurationMs(ByteArrayInputStream(byteArrayOf(1, 2, 3))))
        assertNull(AnimatedImageDuration.readDurationMs(null))
    }

    @Test
    fun playbackFps_exactMilliRatesKeepNativeLayout() {
        fun frame(milli: Int) = LivingFrame(
            id = "m$milli", name = "x", type = LivingFrameType.VIDEO,
            frameCount = 100, width = 100, height = 100,
            fps = 60, speed = 1f, capturedFpsMilli = milli.toLong()
        )
        assertEquals(24, LivingFrameEngine.playbackFps(frame(23_976)))
        assertEquals(25, LivingFrameEngine.playbackFps(frame(25_000)))
        assertEquals(30, LivingFrameEngine.playbackFps(frame(29_970)))
        assertEquals(50, LivingFrameEngine.playbackFps(frame(50_000)))
        assertEquals(60, LivingFrameEngine.playbackFps(frame(59_940)))
    }

    @Test
    fun exactRate_25fpsLoopDurationIsExact() {
        val frame = LivingFrame(
            id = "pal25", name = "x", type = LivingFrameType.VIDEO,
            frameCount = 250, width = 100, height = 100,
            fps = 60, speed = 1f, capturedFpsMilli = 25_000,
            loopTransition = LivingFrameLoopTransition.NONE
        )
        val steps = LivingFrameEngine.displaySteps(frame)
        assertEquals(250, steps.size)
        assertEquals(
            10_000L,
            LivingFrameEngine.displayDurationMs(frame, LivingFrameEngine.playbackFps(frame))
        )
    }

    @Test
    fun seam_reservedSoLongLoopKeepsRequestedRate() {
        val plan = LivingFrameEngine.planStatic(
            frameCount = 360, sourceFps = 60, speed = 1f, requestedFps = 60,
            widthPx = 400, heightPx = 400, opaque = false,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP,
            transition = LivingFrameLoopTransition.FADE
        )!!
        assertEquals(60, plan.effectiveFps)
        assertTrue(plan.frames <= LivingFrameEngine.MAX_STATIC_CHILDREN)
    }

    @Test
    fun meanAbsDiff_detectsRealChangeAndIgnoresIdentical() {
        val a = IntArray(64) { 100 }
        assertEquals(0, LivingFrameEngine.meanAbsDiff(a, a.copyOf()))
        val moved = a.copyOf().also { it[10] = 200; it[20] = 0 }
        // 2 of 64 cells change by 100 -> mean 200/64 = 3 (consecutive threshold)
        assertEquals(3, LivingFrameEngine.meanAbsDiff(a, moved))
        val faded = IntArray(64) { 60 }
        assertEquals(40, LivingFrameEngine.meanAbsDiff(a, faded))
        assertEquals(0, LivingFrameEngine.meanAbsDiff(intArrayOf(), a))
    }

    @Test
    fun encodeJobScan_runningDeferredMustNotThrow() = runBlocking {
        // Regression: Writer.add() scanned encode Deferreds with
        // getCompletionExceptionOrNull() unguarded. On a still-running job
        // JobSupport throws IllegalStateException("This job has not
        // completed yet") — the exact message users saw, aborting video
        // imports whenever a frame encode was in flight at the next add().
        val scope = CoroutineScope(SupervisorJob())
        try {
            val running = scope.async { delay(60_000L); 1L }
            val done = scope.async { 2L }
            done.await()
            val jobs = listOf(running, done)
            // Old unguarded scan: throws on the running job.
            val threw = try {
                jobs.firstNotNullOfOrNull { it.getCompletionExceptionOrNull() }
                false
            } catch (e: IllegalStateException) {
                assertTrue(e.message!!.contains("not completed"))
                true
            }
            assertTrue("unguarded scan should throw on a running Deferred", threw)
            // Fixed guarded scan (completed jobs only): no throw, no failure.
            val failure = jobs.firstOrNull { it.isCompleted }?.getCompletionExceptionOrNull()
            assertNull(failure)
            running.cancel()
        } finally {
            scope.cancel()
        }
    }

    // -- exact milli-rate playback (regression pins, recomputed from formulas)

    private fun rateFrame(milli: Long, captured: Int = 0, fps: Int = 60, n: Int = 300) =
        LivingFrame(
            id = "rate", name = "x", type = LivingFrameType.VIDEO,
            frameCount = n, width = 100, height = 100,
            fps = fps, capturedFps = captured, capturedFpsMilli = milli
        )

    @Test
    fun sourceRateMilli_prefersExactMilliWithCapAndFallback() {
        assertEquals(29970, LivingFrameEngine.sourceRateMilli(rateFrame(29970, captured = 12)))
        assertEquals(23976, LivingFrameEngine.sourceRateMilli(rateFrame(23976, captured = 30)))
        assertEquals(59940, LivingFrameEngine.sourceRateMilli(rateFrame(59940)))
        assertEquals(24000, LivingFrameEngine.sourceRateMilli(rateFrame(0, captured = 24)))
        // Sub-1fps milli is legitimate when uncontradicted (2 frames/10 s);
        // normalize preserves it, sourceRateMilli must not discard it.
        assertEquals(500, LivingFrameEngine.sourceRateMilli(rateFrame(500)))
        assertEquals(120000, LivingFrameEngine.sourceRateMilli(rateFrame(200000)))
        // Legacy fallback: min(snap(fps), 15) for video…
        assertEquals(15000, LivingFrameEngine.sourceRateMilli(rateFrame(0, fps = 60)))
        // …but GIF capture was never 15-capped: its fps IS the capture rate.
        val gifLegacy = rateFrame(0, fps = 30).copy(type = LivingFrameType.GIF)
        assertEquals(30000, LivingFrameEngine.sourceRateMilli(gifLegacy))
        assertEquals(30, gifLegacy.sourceFps)
        val videoLegacy = rateFrame(0, fps = 30)
        assertEquals(15, videoLegacy.sourceFps)
    }

    @Test
    fun playbackFpsExact_milliCeilingAndSpeed() {
        fun pf(milli: Int, req: Int, speed: Float) =
            LivingFrameEngine.playbackFpsExact(milli, req, speed)
        assertEquals(24, pf(24000, 60, 1f))
        assertEquals(25, pf(25000, 60, 1f))
        assertEquals(30, pf(30000, 60, 1f))
        assertEquals(48, pf(48000, 60, 1f))
        assertEquals(50, pf(50000, 60, 1f))
        assertEquals(60, pf(60000, 60, 1f))
        assertEquals(24, pf(23976, 60, 1f))
        assertEquals(30, pf(29970, 60, 1f))
        assertEquals(60, pf(59940, 60, 1f))
        assertEquals(30, pf(59940, 30, 1f))
        assertEquals(48, pf(59940, 48, 1f))
        assertEquals(48, pf(23976, 60, 2f))
        assertEquals(60, pf(29970, 60, 2f))
        assertEquals(30, pf(59940, 60, 0.5f))
        assertEquals(15, pf(29970, 60, 0.5f))
        assertEquals(40, pf(48000, 60, 0.75f))
        assertEquals(20, pf(25000, 60, 0.75f))
    }

    @Test
    fun exactMilli_nativeDisplayKeepsRealDurationAt1x() {
        // hasAudio=true selects exact-duration resampling (the smooth
        // identity path is pinned separately below). Expected steps are
        // round(N/step) against the REAL flipper rate, not nominal.
        data class Row(val milli: Long, val n: Int, val display: Int, val steps: Int, val durMs: Long)
        val rows = listOf(
            Row(23976, 240, 24, 238, 9996),
            Row(24000, 240, 24, 238, 9996),
            Row(25000, 250, 25, 250, 10000),
            Row(29970, 300, 30, 303, 9999),
            Row(30000, 300, 30, 303, 9999),
            Row(48000, 480, 48, 476, 9996),
            Row(50000, 500, 50, 500, 10000),
            Row(59940, 599, 60, 588, 9996),
            Row(60000, 600, 60, 588, 9996)
        )
        for (r in rows) {
            val frame = rateFrame(r.milli, n = r.n).copy(hasAudio = true)
            val display = LivingFrameEngine.playbackFps(frame)
            assertEquals("display for milli=${r.milli}", r.display, display)
            assertEquals("steps for milli=${r.milli}", r.steps, LivingFrameEngine.displaySteps(frame).size)
            assertEquals(
                "duration for milli=${r.milli}",
                r.durMs,
                LivingFrameEngine.displayDurationMs(frame, display)
            )
        }
    }

    @Test
    fun displaySequenceExact_longLoopSeparatesExactMilliFromSnapped() {
        fun dur(seq: List<Int>, display: Int) =
            seq.size.toLong() * LivingFrameFps.intervalMs(display)
        val s2997 = LivingFrameEngine.displaySequenceExact(2997, 29970, 30, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(3030, s2997.size)
        assertEquals(99990L, dur(s2997, 30))
        val s5994 = LivingFrameEngine.displaySequenceExact(5994, 59940, 60, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(5882, s5994.size)
        assertEquals(99994L, dur(s5994, 60))
        val s1200 = LivingFrameEngine.displaySequenceExact(1200, 23976, 24, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(1192, s1200.size)
        assertEquals(50064L, dur(s1200, 24))
    }

    @Test
    fun displaySequenceExact_dropsAndDuplicatesSpreadEvenly() {
        fun missing(seq: List<Int>, n: Int) = (0 until n).filter { it !in seq.toSet() }
        fun duplicated(seq: List<Int>) = seq.groupingBy { it }.eachCount().filter { it.value > 1 }.keys

        val s60 = LivingFrameEngine.displaySequenceExact(600, 60000, 60, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(588, s60.size)
        assertEquals(listOf(25, 76, 127, 178, 229, 280, 331, 382, 433, 484, 535, 586), missing(s60, 600))

        val s5994 = LivingFrameEngine.displaySequenceExact(120, 59940, 60, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(118, s5994.size)
        assertEquals(listOf(26, 80), missing(s5994, 120))

        val s2997 = LivingFrameEngine.displaySequenceExact(100, 29970, 30, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(101, s2997.size)
        assertEquals(setOf(44), duplicated(s2997))

        val s23976 = LivingFrameEngine.displaySequenceExact(100, 23976, 24, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(99, s23976.size)
        assertEquals(listOf(72), missing(s23976, 100))

        val s24 = LivingFrameEngine.displaySequenceExact(240, 24000, 24, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(238, s24.size)
        assertEquals(listOf(62, 188), missing(s24, 240))

        val s48 = LivingFrameEngine.displaySequenceExact(480, 48000, 48, 1f, LivingFrameLoopMode.LOOP)
        assertEquals(476, s48.size)
        assertEquals(listOf(62, 188, 314, 440), missing(s48, 480))
    }

    @Test
    fun displaySequenceExact_speedWithMilliRates() {
        fun dur(seq: List<Int>, display: Int) =
            seq.size.toLong() * LivingFrameFps.intervalMs(display)
        fun missing(seq: List<Int>, n: Int) = (0 until n).filter { it !in seq.toSet() }
        fun duplicated(seq: List<Int>) = seq.groupingBy { it }.eachCount().filter { it.value > 1 }.keys

        val fast = LivingFrameEngine.displaySequenceExact(300, 29970, 60, 2f, LivingFrameLoopMode.LOOP)
        assertEquals(294, fast.size)
        assertEquals(4998L, dur(fast, 60))
        assertEquals(listOf(26, 80, 134, 187, 241, 295), missing(fast, 300))

        val slow = LivingFrameEngine.displaySequenceExact(599, 59940, 30, 0.5f, LivingFrameLoopMode.LOOP)
        assertEquals(606, slow.size)
        assertEquals(19998L, dur(slow, 30))
        assertEquals(setOf(44, 134, 224, 314, 404, 494, 584), duplicated(slow))

        val mid = LivingFrameEngine.displaySequenceExact(480, 48000, 60, 1.25f, LivingFrameLoopMode.LOOP)
        assertEquals(471, mid.size)
        assertEquals(8007L, dur(mid, 60))
        assertEquals(listOf(25, 76, 127, 178, 229, 280, 331, 382, 433), missing(mid, 480))

        val half = LivingFrameEngine.displaySequenceExact(240, 24000, 12, 0.5f, LivingFrameLoopMode.LOOP)
        assertEquals(241, half.size)
        assertEquals(20003L, dur(half, 12))
        assertEquals(setOf(124), duplicated(half))
    }

    @Test
    fun displaySequenceExact_boomerangWithMilliRates() {
        val b2997 = LivingFrameEngine.displaySequenceExact(
            101, 29970, 30, 1f, LivingFrameLoopMode.BOOMERANG
        )
        assertEquals(202, b2997.size)
        assertEquals(listOf(100, 99, 98), b2997.subList(101, 104))
        val b60 = LivingFrameEngine.displaySequenceExact(
            61, 60000, 60, 1f, LivingFrameLoopMode.BOOMERANG
        )
        assertEquals(118, b60.size)
        assertEquals(60, b60[59])
    }

    @Test
    fun smoothCadence_identityWhenStepNearOneAndNoAudio() {
        // No-audio sets at step≈1 play every stored frame once per loop:
        // perfectly regular cadence at a <=2% uniform rate error, instead
        // of periodic drop/hold hitches from exact-duration resampling.
        val smooth = LivingFrameEngine.displaySequenceExact(
            600, 60000, 60, 1f, LivingFrameLoopMode.LOOP, smoothCadence = true
        )
        assertEquals((0 until 600).toList(), smooth)
        val resampled = LivingFrameEngine.displaySequenceExact(
            600, 60000, 60, 1f, LivingFrameLoopMode.LOOP, smoothCadence = false
        )
        assertEquals(588, resampled.size)
        // Frame-level: no-audio (and boomerang) sets take the smooth path.
        val noAudio = rateFrame(60000, n = 600)
        assertEquals(600, LivingFrameEngine.displaySteps(noAudio).size)
        val withAudio = noAudio.copy(hasAudio = true)
        assertEquals(588, LivingFrameEngine.displaySteps(withAudio).size)
        val boomerangAudio = withAudio.copy(loopMode = LivingFrameLoopMode.BOOMERANG)
        assertEquals(1198, LivingFrameEngine.displaySteps(boomerangAudio).size)
    }

    @Test
    fun seamTransition_walksReservedFrames() {
        // Seam blends must walk the reserved tail frames as blend sources;
        // blending every reserved tick from `last` silently dropped them.
        val steps = LivingFrameEngine.displayStepsExact(
            48, 25000, 25, 1f, LivingFrameLoopMode.LOOP, LivingFrameLoopTransition.FADE
        )
        val shown = steps.flatMap { listOf(it.from, it.to) }.toSet()
        assertEquals((0 until 48).toSet(), shown)
        val blends = steps.filter { it.blended }
        assertTrue("expected seam blends", blends.isNotEmpty())
        // Reserved tail frames walk as blend sources: 45, 46, 47 → 0.
        assertEquals(45, blends.first().from)
        assertEquals(0, blends.first().to)
        assertEquals(listOf(45, 46, 47), blends.map { it.from })
    }

    @Test
    fun planStatic_sourceMilliOverridesLegacySourceFps() {
        val plan1 = LivingFrameEngine.planStatic(
            frameCount = 300, sourceFps = 0, speed = 1f, requestedFps = 30,
            widthPx = 100, heightPx = 100, opaque = true,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP,
            sourceMilli = 29970
        )
        assertTrue(plan1 != null)
        assertEquals(30, plan1!!.effectiveFps)
        assertEquals(303, plan1.frames)

        val plan2 = LivingFrameEngine.planStatic(
            frameCount = 200, sourceFps = 12, speed = 1f, requestedFps = 24,
            widthPx = 100, heightPx = 100, opaque = true,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP,
            sourceMilli = 23976
        )
        assertTrue(plan2 != null)
        assertEquals(24, plan2!!.effectiveFps)
        assertEquals(199, plan2.frames)

        val plan3 = LivingFrameEngine.planStatic(
            frameCount = 183, sourceFps = 60, speed = 1f, requestedFps = 60,
            widthPx = 100, heightPx = 100, opaque = true,
            budgetBytes = 500_000_000L, loopMode = LivingFrameLoopMode.LOOP,
            sourceMilli = 59940
        )
        assertTrue(plan3 != null)
        assertEquals(60, plan3!!.effectiveFps)
        assertEquals(180, plan3.frames)
    }

    @Test
    fun validation_milliReconciliation() {
        fun norm(captured: Int, milli: Long): LivingFrame =
            LivingFrameValidation.normalize(
                rateFrame(milli, captured = captured)
            )!!
        val a = norm(0, 29970)
        assertEquals(30, a.capturedFps)
        assertEquals(29970, a.capturedFpsMilli)
        assertEquals(29970, LivingFrameEngine.sourceRateMilli(a))
        val b = norm(24, 23976)
        assertEquals(24, b.capturedFps)
        assertEquals(23976, b.capturedFpsMilli)
        val c = norm(0, 59940)
        assertEquals(60, c.capturedFps)
        assertEquals(59940, c.capturedFpsMilli)
        // Sub-1fps milli contradicted by an Int rate: Int wins.
        val d = norm(24, 500)
        assertEquals(24, d.capturedFps)
        assertEquals(24000, d.capturedFpsMilli)
        val e = norm(0, 500)
        assertEquals(500, e.capturedFpsMilli)
        assertEquals(500, LivingFrameEngine.sourceRateMilli(e))
        val f = norm(999, 999999)
        assertEquals(60, f.capturedFps)
        assertEquals(120000, f.capturedFpsMilli)
        val g = norm(29, 0)
        assertEquals(29, g.capturedFps)
        assertEquals(29000, g.capturedFpsMilli)
    }

    @Test
    fun fps_intervalAndActualRatePins() {
        assertEquals(42, LivingFrameFps.intervalMs(24))
        assertEquals(67, LivingFrameFps.intervalMs(15))
        assertEquals(50, LivingFrameFps.intervalMs(20))
        assertEquals(100, LivingFrameFps.intervalMs(10))
        assertEquals(125, LivingFrameFps.intervalMs(8))
        assertEquals(167, LivingFrameFps.intervalMs(6))
        assertEquals(200, LivingFrameFps.intervalMs(5))
        assertEquals(250, LivingFrameFps.intervalMs(4))
        assertEquals(500, LivingFrameFps.intervalMs(2))
        assertEquals(1000.0 / 42.0, LivingFrameFps.actualRate(24), 1e-9)
        assertEquals(1000.0 / 33.0, LivingFrameFps.actualRate(30), 1e-9)
        assertEquals(1000.0 / 83.0, LivingFrameFps.actualRate(12), 1e-9)
        assertEquals(1000.0 / 67.0, LivingFrameFps.actualRate(15), 1e-9)
    }

    @Test
    fun layoutParity_everyStepHasStaticAndStreamFlipper() {
        val roots = listOf(
            java.io.File("src/main/res/layout"),
            java.io.File("app/src/main/res/layout")
        )
        val layoutDir = roots.firstOrNull { it.isDirectory }
        assertTrue("layout dir not found from ${java.io.File(".").absolutePath}", layoutDir != null)
        for (fps in LivingFrameFps.STEPS) {
            val interval = LivingFrameFps.intervalMs(fps)
            for (prefix in listOf("living_frames_widget_f", "living_frames_widget_stream_f")) {
                val file = java.io.File(layoutDir, "$prefix$fps.xml")
                assertTrue("missing ${file.path}", file.isFile)
                assertTrue(
                    "${file.name} flipInterval != $interval",
                    file.readText().contains("android:flipInterval=\"$interval\"")
                )
            }
        }
    }
}
