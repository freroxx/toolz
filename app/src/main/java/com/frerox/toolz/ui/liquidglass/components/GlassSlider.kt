/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Built on MaterialGlass engine (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.engine.toGlassAppearance
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.roundToInt

/**
 * MaterialGlass slider built on the `m3e x LG` aesthetic:
 * - Clean rounded 6dp active/inactive track (never double-frosted).
 * - Single optical [GlassScope.glass] pill thumb tuned for 24dp height that
 *   becomes crystal-clear during drag so the track edge visibly refracts
 *   through the lens.
 * - Full RTL support, keyboard focus ring, reduced-motion snap, and TalkBack
 *   `setProgress` actions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    thumbTint: Color = Color.White,
    appearance: GlassAppearance = LocalLiquidGlassConfig.current.toGlassAppearance(
        base = GlassAppearance(
            bevelWidth = 5.dp,
            extrusion = 2.dp,
            strength = 76f,
            aberration = 18f,
            blurRadius = 1.dp,
            rimStrength = 0.55f,
        ),
    ).sizedFor(24.dp),
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val interactionSource = remember { MutableInteractionSource() }
    val press = remember { Animatable(0f) }
    PressSpring(interactionSource, press, MaterialTheme.motionScheme.slowSpatialSpec())

    var isInteracting by remember { mutableStateOf(false) }
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val rawValue = value().coerceIn(valueRange)
    val fraction = ((rawValue - valueRange.start) / span).coerceIn(0f, 1f)

    val thumbScale by animateFloatAsState(
        targetValue = if (isInteracting && enabled && !noMotion) 1.18f else 1f,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "glassSliderThumbScale",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (isInteracting) 0.28f else 0.88f,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "glassSliderThumbAlpha",
    )

    val thumbWidth = 36.dp
    val thumbHeight = 22.dp
    val trackHeight = 6.dp
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .progressSemantics(rawValue, valueRange, steps = 0)
            .semantics {
                if (!enabled) disabled()
                setProgress { target ->
                    if (!enabled) return@setProgress false
                    val clamped = target.coerceIn(valueRange)
                    currentOnValueChange(clamped)
                    currentOnFinished?.invoke()
                    true
                }
            }
            .glassFocusRing(interactionSource, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val thumbWidthPx = with(density) { thumbWidth.toPx() }
        val usableWidthPx = (totalWidthPx - thumbWidthPx).coerceAtLeast(1f)

        fun fractionForX(x: Float): Float {
            val raw = ((x - thumbWidthPx / 2f) / usableWidthPx).coerceIn(0f, 1f)
            return if (isRtl) 1f - raw else raw
        }

        val trackModifier = if (enabled) {
            Modifier.pointerInput(valueRange, usableWidthPx, isRtl) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    isInteracting = true
                    val pressInteraction = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(pressInteraction)
                    haptic.tick()

                    val startFraction = fractionForX(down.position.x)
                    currentOnValueChange(valueRange.start + startFraction * span)

                    val finished = horizontalDrag(down.id) { change ->
                        change.consume()
                        val nextFraction = fractionForX(change.position.x)
                        currentOnValueChange(valueRange.start + nextFraction * span)
                    }
                    isInteracting = false
                    interactionSource.tryEmit(
                        if (finished) PressInteraction.Release(pressInteraction)
                        else PressInteraction.Cancel(pressInteraction),
                    )
                    currentOnFinished?.invoke()
                }
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .then(trackModifier),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Inactive track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(inactiveTrackColor),
            )
            // Active track
            if (fraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(activeTrackColor),
                )
            }
            // Crystal glass pill thumb
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset((fraction * usableWidthPx).roundToInt(), 0)
                    }
                    .size(width = thumbWidth, height = thumbHeight)
                    .glass(
                        corners = GlassCorners(thumbHeight / 2),
                        tint = thumbTint.copy(alpha = thumbAlpha),
                        scale = thumbScale,
                        appearance = appearance.copy(rimStrength = if (isInteracting) 0.72f else 0.42f),
                    ),
            )
        }
    }
}
