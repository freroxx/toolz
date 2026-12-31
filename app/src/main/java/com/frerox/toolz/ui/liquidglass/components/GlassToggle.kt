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
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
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
 * MaterialGlass switch built on the `m3e x LG` aesthetic:
 * - Clean single-family Material 3 track (crisp hairline border when off, rich
 *   primary accent when on) — never glass-on-glass mud.
 * - One crystal-clear refracting [GlassScope.glass] thumb scaled specifically
 *   for 24dp optics (`sizedFor(24.dp)`), turning translucent while pressed or
 *   dragged so the track bends cleanly through the droplet.
 * - Non-overflowing stretch geometry, RTL drag support, switch semantics,
 *   reduced-motion snap, and a subtle check glyph when active.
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
        base = GlassAppearance(
            bevelWidth = 5.dp,
            extrusion = 2.dp,
            strength = 72f,
            aberration = 18f,
            blurRadius = 1.dp,
            rimStrength = 0.55f,
        ),
    ).sizedFor(24.dp),
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    PressSpring(interactionSource, press, MaterialTheme.motionScheme.slowSpatialSpec())

    val trackWidth = 56.dp
    val trackHeight = 32.dp
    val padding = 4.dp
    val innerWidth = trackWidth - padding * 2 // 48.dp
    val restCheckedWidth = 24.dp
    val restUncheckedWidth = 20.dp
    val activeThumbWidth = 30.dp
    val maxThumbHeight = 24.dp
    val density = LocalDensity.current
    val innerWidthPx = with(density) { innerWidth.toPx() }
    val dragTravelPx = with(density) { (innerWidth - restCheckedWidth).toPx() }.coerceAtLeast(1f)

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        if (!dragging) dragFraction = if (checked) 1f else 0f
    }

    val active = (pressed || dragging) && enabled
    val fraction by animateFloatAsState(
        targetValue = if (dragging) dragFraction else if (checked) 1f else 0f,
        animationSpec = if (noMotion || dragging) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "glassToggleFraction",
    )
    val clampedFraction = fraction.coerceIn(0f, 1f)

    val thumbHeight by animateDpAsState(
        targetValue = when {
            active -> maxThumbHeight
            checked -> maxThumbHeight
            else -> 20.dp
        },
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glassToggleThumbHeight",
    )
    val thumbWidth by animateDpAsState(
        targetValue = when {
            active -> activeThumbWidth
            checked -> restCheckedWidth
            else -> restUncheckedWidth
        },
        animationSpec = if (noMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glassToggleThumbWidth",
    )
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> uncheckedTrackColor.copy(alpha = 0.45f)
            clampedFraction > 0.5f -> checkedTrackColor
            else -> uncheckedTrackColor
        },
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "glassToggleTrack",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            clampedFraction > 0.5f -> checkedTrackColor.copy(alpha = 0f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        },
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "glassToggleBorder",
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (active) 0.30f else 0.90f,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "glassToggleThumbAlpha",
    )
    val iconAlpha by animateFloatAsState(
        targetValue = if (checked && !active) 1f else 0f,
        animationSpec = if (noMotion) snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "glassToggleIconAlpha",
    )

    // Press scale stays bounded cleanly at MaterialGlass's 1.12x so the lens
    // swells like a real droplet without distorting across the whole track.
    val thumbScale = if (noMotion) 1f else (1f + press.value.coerceIn(0f, 1f) * (PressShape.Scale - 1f))
    val thumbWidthPx = with(density) { thumbWidth.toPx() }
    val uncheckedPadPx = with(density) { lerp(2.dp, 0.dp, if (active) 1f else 0f).toPx() }

    Box(
        modifier = modifier
            .size(trackWidth, trackHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .clip(CircleShape)
            .background(trackColor)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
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
            .pointerInput(enabled, dragTravelPx, isRtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        dragFraction = if (checked) 1f else 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val delta = if (isRtl) -dragAmount else dragAmount
                        dragFraction = (dragFraction + delta / dragTravelPx).coerceIn(0f, 1f)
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
            .padding(horizontal = padding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset {
                    val startX = uncheckedPadPx * (1f - clampedFraction)
                    val endX = (innerWidthPx - thumbWidthPx).coerceAtLeast(0f)
                    val x = startX + (endX - startX) * clampedFraction
                    IntOffset(x.roundToInt().coerceIn(0, endX.roundToInt()), 0)
                }
                .size(width = thumbWidth, height = thumbHeight)
                .glass(
                    corners = GlassCorners(thumbHeight / 2),
                    tint = thumbTint.copy(alpha = thumbAlpha),
                    scale = thumbScale,
                    appearance = appearance.copy(rimStrength = if (active) 0.72f else 0.42f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (iconAlpha > 0.01f) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = checkedTrackColor,
                    modifier = Modifier
                        .size(14.dp)
                        .graphicsLayer { alpha = iconAlpha },
                )
            }
        }
    }
}
