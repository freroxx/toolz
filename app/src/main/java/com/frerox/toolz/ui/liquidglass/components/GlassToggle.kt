/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Built on MaterialGlass engine (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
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
 * MaterialGlass switch replacing Kyant's `LiquidToggle`.
 * Renders the thumb through [GlassScope.glass] over a tonal track with spring
 * stretch physics, horizontal drag toggle, reduced-motion snap, and switch semantics.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = MaterialTheme.colorScheme.primary,
    uncheckedTrackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    thumbTint: Color = Color.White,
    appearance: GlassAppearance = LocalLiquidGlassConfig.current.toGlassAppearance(
        GlassAppearance().sizedFor(32.dp),
    ),
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    PressSpring(interactionSource, press, MaterialTheme.motionScheme.slowSpatialSpec())

    val trackWidth = 56.dp
    val trackHeight = 32.dp
    val padding = 4.dp
    val thumbHeight = 24.dp
    val restThumbWidth = 24.dp
    val activeThumbWidth = 30.dp
    val travelPx = with(LocalDensity.current) { (trackWidth - padding * 2 - restThumbWidth).toPx() }

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        if (!dragging) dragFraction = if (checked) 1f else 0f
    }

    val fraction by animateFloatAsState(
        targetValue = if (dragging) dragFraction else if (checked) 1f else 0f,
        animationSpec = if (noMotion || dragging) snap() else spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "glassToggleFraction",
    )
    val thumbWidth by animateDpAsState(
        targetValue = if ((pressed || dragging) && enabled) activeThumbWidth else restThumbWidth,
        animationSpec = if (noMotion) snap() else spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "glassToggleThumbWidth",
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> uncheckedTrackColor.copy(alpha = 0.45f)
            fraction > 0.5f -> checkedTrackColor
            else -> uncheckedTrackColor
        },
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "glassToggleTrack",
    )

    val thumbScale = if (noMotion) 1f else (1f + press.value.coerceAtLeast(0f) * 0.14f)
    val extraWidthPx = with(LocalDensity.current) { (thumbWidth - restThumbWidth).toPx() }

    Box(
        modifier = modifier
            .size(trackWidth, trackHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .clip(CircleShape)
            .background(trackColor)
            .glassFocusRing(interactionSource, CircleShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = {
                    haptic.tick()
                    currentOnCheckedChange(it)
                },
            )
            .pointerInput(enabled, travelPx) {
                if (!enabled || travelPx <= 0f) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        dragFraction = if (checked) 1f else 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        dragFraction = (dragFraction + dragAmount / travelPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        val next = dragFraction >= 0.5f
                        dragging = false
                        if (next != checked) {
                            haptic.tick()
                            currentOnCheckedChange(next)
                        }
                    },
                    onDragCancel = {
                        dragging = false
                    },
                )
            }
            .padding(padding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset {
                    val x = (fraction * travelPx) - (extraWidthPx * fraction)
                    IntOffset(x.roundToInt(), 0)
                }
                .size(width = thumbWidth, height = thumbHeight)
                .glass(
                    corners = GlassCorners(thumbHeight / 2),
                    tint = thumbTint.copy(alpha = 0.85f),
                    scale = thumbScale,
                    appearance = appearance,
                ),
        ) {
            Box(Modifier.fillMaxSize())
        }
    }
}
