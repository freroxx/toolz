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
import androidx.compose.runtime.mutableFloatStateOf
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
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val gravityAngle = if (performanceMode) 135f else LocalLiquidGlassGravityAngle.current
    val haptic = rememberToolzHapticFeedback()

    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f)

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val density = LocalDensity.current
    val thumbWidthDp = 36.dp
    val thumbHeightDp = 24.dp
    val thumbWidthPx = with(density) { thumbWidthDp.toPx() }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr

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
        var dragFraction by remember { mutableFloatStateOf(-1f) }

        val externalFraction = ((value() - valueRange.start) / range).coerceIn(0f, 1f)
        val activeFraction = (if (dragFraction >= 0f) dragFraction else externalFraction).coerceIn(0f, 1f)

        val thumbScale by animateFloatAsState(
            targetValue = if (isDragging && !performanceMode && !reducedMotion) 1.12f else 1f,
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

        fun xToValue(x: Float): Pair<Float, Float> {
            val rawFrac = ((x - thumbWidthPx / 2f) / usableWidthPx).coerceIn(0f, 1f)
            val directed = if (isLtr) rawFrac else 1f - rawFrac
            val v = (valueRange.start + directed * range).coerceIn(valueRange)
            return rawFrac to v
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
                            dragFraction = if (isLtr) frac else 1f - frac
                            currentOnValueChange(valueRange.start + frac * range)
                            currentOnValueChangeFinished?.invoke()
                            true
                        } else {
                            false
                        }
                    }
                }
                .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                .then(if (enabled) Modifier.pointerInput(usableWidthPx, thumbWidthPx, range, valueRange, isLtr) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position
                        var lockedHorizontal = false
                        var moved = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.fastFirstOrNull { it.id == down.id }
                            if (change == null || change.changedToUpIgnoreConsumed()) {
                                if (!moved && change != null) {
                                    // Clean tap on track: jump to tapped position
                                    val (frac, targetVal) = xToValue(change.position.x)
                                    dragFraction = frac
                                    haptic.tick()
                                    currentOnValueChange(targetVal)
                                }
                                break
                            }

                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if (!lockedHorizontal && !moved) {
                                if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) {
                                    lockedHorizontal = true
                                    isDragging = true
                                    haptic.tick()
                                } else if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                                    // Vertical scroll won; release gesture cleanly
                                    break
                                }
                            }

                            if (lockedHorizontal) {
                                moved = true
                                change.consume()
                                val (frac, targetVal) = xToValue(change.position.x)
                                dragFraction = frac
                                currentOnValueChange(targetVal)
                            }
                        }

                        if (isDragging || moved) {
                            currentOnValueChangeFinished?.invoke()
                        } else if (dragFraction >= 0f) {
                            currentOnValueChangeFinished?.invoke()
                        }
                        isDragging = false
                        dragFraction = -1f
                    }
                } else Modifier),
            contentAlignment = Alignment.CenterStart
        ) {
            // Capsule track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(Capsule())
                    .background(trackColor)
            ) {
                val visualFrac = if (isLtr) activeFraction else 1f - activeFraction
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = visualFrac.coerceIn(0f, 1f))
                        .height(8.dp)
                        .clip(Capsule())
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    accentColor.copy(alpha = 0.85f),
                                    accentColor,
                                )
                            )
                        )
                )
            }

            // Glass capsule thumb (bounded inside [0, usableWidthPx])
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
