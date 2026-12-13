package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlin.math.abs

/**
 * Liquid glass slider.
 *
 * Gesture model (the part that used to be buggy):
 * - Direction lock: a drag only claims the gesture after crossing touch
 *   slop horizontally. A vertical start is left unconsumed so a parent
 *   scroll container wins, exactly like a standard slider in a list.
 * - Grabbing the thumb drags *relatively* (value follows finger travel from
 *   the grab point), so the thumb never jumps away from the finger.
 * - Grabbing the track jumps to the finger (absolute), like M3 Slider.
 * - A tap only counts on a clean, unconsumed up with sub-slop movement. The
 *   old code treated a parent-consumed up as a tap, so scrolling a list that
 *   started on a slider randomly changed its value.
 * - Drag state is the value itself (not a signed fraction), so LTR/RTL,
 *   semantics `setProgress`, and the visual fraction all derive from one
 *   number and cannot disagree. Accessibility `setProgress` no longer
 *   leaves a stale drag fraction overriding the external value.
 */
@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    visibilityThreshold: Float,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current || LocalLiquidGlassConfig.current.performanceMode
    val reducedMotion = rememberReducedMotionEnabled()
    val gravityAngle = if (performanceMode) 135f else LocalLiquidGlassGravityAngle.current
    val haptic = rememberToolzHapticFeedback()

    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f)

    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)
    val currentEnabled by rememberUpdatedState(enabled)

    val density = LocalDensity.current
    val thumbWidthDp = 36.dp
    val thumbHeightDp = 24.dp
    val thumbWidthPx = remember(density) { with(density) { thumbWidthDp.toPx() } }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val currentIsLtr by rememberUpdatedState(isLtr)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(thumbWidthPx + 1f)
        val usableWidthPx = (totalWidthPx - thumbWidthPx).coerceAtLeast(1f)
        val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)

        var isDragging by remember { mutableStateOf(false) }
        var isDown by remember { mutableStateOf(false) }
        var dragValue by remember { mutableStateOf<Float?>(null) }

        val activeValue = dragValue ?: value()
        val activeFraction = ((activeValue - valueRange.start) / range).coerceIn(0f, 1f)

        val thumbScale by animateFloatAsState(
            targetValue = if ((isDragging || isDown) && !performanceMode && !reducedMotion) 1.28f else 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
            label = "LiquidSliderThumbScale",
        )

        val thumbGlassModifier = remember(backdrop, performanceMode, isDark, gravityAngle, density) {
            if (performanceMode) {
                Modifier
                    .shadow(4.dp, Capsule())
                    .background(Color.White, Capsule())
                    .border(1.dp, Color.Black.copy(alpha = 0.08f), Capsule())
            } else {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        blur(4f.dp.toPx())
                        lens(
                            refractionHeight = 6f.dp.toPx(),
                            refractionAmount = 12f.dp.toPx(),
                            depthEffect = false,
                            chromaticAberration = false,
                        )
                    },
                    highlight = {
                        Highlight(
                            style = HighlightStyle.Default(
                                color = Color.White.copy(alpha = if (isDark) 0.65f else 0.85f),
                                angle = gravityAngle,
                                falloff = 1.2f,
                            )
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 6.dp,
                            color = Color.Black.copy(alpha = if (isDark) 0.28f else 0.16f),
                        )
                    },
                    onDrawSurface = {
                        drawRect(Color.White.copy(alpha = if (isDark) 0.72f else 0.88f))
                    },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                // No Role.Slider exists in Compose; range info + setProgress is
                // the adjustable contract (same as foundation progressSemantics).
                // mergeDescendants makes the node screen-reader focusable.
                .semantics(mergeDescendants = true) {
                    progressBarRangeInfo = ProgressBarRangeInfo(activeFraction, 0f..1f)
                    if (!enabled) disabled()
                    setProgress { newFraction ->
                        if (enabled) {
                            val frac = newFraction.coerceIn(0f, 1f)
                            currentOnValueChange(currentRange.start + frac * (currentRange.endInclusive - currentRange.start))
                            currentOnValueChangeFinished?.invoke()
                            true
                        } else {
                            false
                        }
                    }
                }
                .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                .then(if (enabled) Modifier.pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop

                    // Helpers live inside the gesture block and read updated
                    // state, so they can never go stale while pointerInput(Unit)
                    // keeps this block alive across recompositions.
                    fun valueAtX(x: Float, widthPx: Float): Float {
                        val usable = (widthPx - thumbWidthPx).coerceAtLeast(1f)
                        val visualFraction = ((x - thumbWidthPx / 2f) / usable).coerceIn(0f, 1f)
                        val fraction = if (currentIsLtr) visualFraction else 1f - visualFraction
                        val r = currentRange
                        return (r.start + fraction * (r.endInclusive - r.start)).coerceIn(r)
                    }

                    fun thumbCenterXAt(fraction: Float, widthPx: Float): Float {
                        val usable = (widthPx - thumbWidthPx).coerceAtLeast(1f)
                        val left = if (currentIsLtr) usable * fraction else usable * (1f - fraction)
                        return left + thumbWidthPx / 2f
                    }
                    awaitEachGesture {
                      try {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position
                        isDown = true
                        var lockedHorizontal = false
                        var moved = false
                        var tapped = false
                        var absoluteMode = false
                        var lockX = startPos.x
                        var lockValue = currentValue()
                        var lastTickBucket = -1

                        fun tickIfCrossed(newValue: Float) {
                            val frac = ((newValue - currentRange.start) /
                                (currentRange.endInclusive - currentRange.start).coerceAtLeast(0.0001f))
                                .coerceIn(0f, 1f)
                            val bucket = (frac * 24f).toInt()
                            if (bucket != lastTickBucket) {
                                lastTickBucket = bucket
                                haptic.tick()
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.fastFirstOrNull { it.id == down.id }
                            if (change == null || change.changedToUpIgnoreConsumed()) {
                                val cleanUp = change != null && change.changedToUp()
                                if (cleanUp && !lockedHorizontal && !moved) {
                                    val travelled = abs(change.position.x - startPos.x) +
                                        abs(change.position.y - startPos.y)
                                    if (travelled < touchSlop) {
                                        // Clean tap: jump to the tapped position.
                                        val target = valueAtX(change.position.x, size.width.toFloat())
                                        dragValue = target
                                        tapped = true
                                        haptic.tick()
                                        currentOnValueChange(target)
                                    }
                                }
                                if (lockedHorizontal || tapped) {
                                    currentOnValueChangeFinished?.invoke()
                                }
                                break
                            }

                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if (!lockedHorizontal) {
                                if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) {
                                    lockedHorizontal = true
                                    isDragging = true
                                    // Thumb grab: drag relative to the value at
                                    // lock, so the thumb stays under the finger.
                                    // Track grab: jump to the finger first.
                                    val center = thumbCenterXAt(
                                        ((currentValue() - currentRange.start) /
                                            (currentRange.endInclusive - currentRange.start).coerceAtLeast(0.0001f))
                                            .coerceIn(0f, 1f),
                                        size.width.toFloat(),
                                    )
                                    absoluteMode = abs(startPos.x - center) > thumbWidthPx * 0.75f
                                    lockX = change.position.x
                                    lockValue = currentValue()
                                    if (absoluteMode) {
                                        lockValue = valueAtX(change.position.x, size.width.toFloat())
                                        dragValue = lockValue
                                        currentOnValueChange(lockValue)
                                    }
                                    haptic.tick()
                                    lastTickBucket = -1
                                } else if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                                    // Vertical scroll won; release cleanly and
                                    // leave every event unconsumed for the parent.
                                    break
                                }
                            }

                            if (lockedHorizontal && currentEnabled) {
                                moved = true
                                change.consume()
                                val usable = (size.width.toFloat() - thumbWidthPx).coerceAtLeast(1f)
                                val r = (currentRange.endInclusive - currentRange.start).coerceAtLeast(0.0001f)
                                val travelledPx = change.position.x - lockX
                                val directed = if (currentIsLtr) travelledPx else -travelledPx
                                val newValue = if (absoluteMode) {
                                    valueAtX(change.position.x, size.width.toFloat())
                                } else {
                                    (lockValue + directed / usable * r).coerceIn(currentRange)
                                }
                                dragValue = newValue
                                tickIfCrossed(newValue)
                                currentOnValueChange(newValue)
                            }
                        }

                      } finally {
                        // Runs on up, on vertical-scroll release, and on
                        // cancellation (enabled toggled off, parent takeover),
                        // so drag state can never outlive its gesture.
                        isDown = false
                        isDragging = false
                        dragValue = null
                      }
                    }
                } else Modifier),
            contentAlignment = Alignment.CenterStart
        ) {
            // Capsule track. The fill aligns to CenterStart, which is the
            // reading direction start in both LTR and RTL, so no manual
            // mirroring of the fill fraction is needed.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(Capsule())
                    .background(trackColor)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(fraction = activeFraction)
                        .height(8.dp)
                        .clip(Capsule())
                        .background(
                            Brush.horizontalGradient(
                                if (isLtr) {
                                    listOf(accentColor.copy(alpha = 0.85f), accentColor)
                                } else {
                                    listOf(accentColor, accentColor.copy(alpha = 0.85f))
                                }
                            )
                        )
                )
            }

            // Glass capsule thumb, bounded inside [0, usableWidthPx].
            val thumbOffsetX = if (isLtr) {
                usableWidthPx * activeFraction
            } else {
                usableWidthPx * (1f - activeFraction)
            }
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = thumbOffsetX
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .size(thumbWidthDp, thumbHeightDp)
                    .then(thumbGlassModifier)
            )
        }
    }
}
