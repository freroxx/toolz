/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Uses MaterialGlass engine (MIT License, © 2026 Rikin Marfatia)
 * https://github.com/Rahkeen/MaterialGlass
 */

package com.frerox.toolz.ui.liquidglass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.components.GlassIconButton
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.glassInScope
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.engine.toGlassAppearance
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * Computes a readable glass tint scaled by the user's `tintAlpha` slider.
 */
@Composable
internal fun glassSurfaceTint(
    containerColor: Color,
    minAlpha: Float = 0.28f,
    maxAlpha: Float = 0.68f,
    multiplier: Float = 1.35f,
): Color {
    val config = LocalLiquidGlassConfig.current
    val alpha = (config.tintAlpha * multiplier).coerceIn(minAlpha, maxAlpha)
    return containerColor.copy(alpha = alpha)
}

private fun liquidGlassBaseSurface(isDark: Boolean, tintAlpha: Float): Color =
    if (isDark) {
        Color(0xFF141822).copy(alpha = (tintAlpha * 1.25f).coerceIn(0.28f, 0.56f))
    } else {
        Color.White.copy(alpha = (tintAlpha * 1.15f).coerceIn(0.26f, 0.54f))
    }

private fun shapeToCornerDp(shape: Shape, fallback: Dp = 16.dp): Dp = when (shape) {
    CircleShape -> 999.dp
    else -> fallback
}

private fun shapeToGlassCorners(
    shape: Shape,
    density: androidx.compose.ui.unit.Density,
    fallback: Dp = 16.dp,
): GlassCorners {
    if (shape === CircleShape) return GlassCorners(999.dp)
    if (shape is RoundedCornerShape) {
        val dummySize = androidx.compose.ui.geometry.Size(1000f, 1000f)
        val ts = with(density) { shape.topStart.toPx(dummySize, density).toDp() }
        val te = with(density) { shape.topEnd.toPx(dummySize, density).toDp() }
        val be = with(density) { shape.bottomEnd.toPx(dummySize, density).toDp() }
        val bs = with(density) { shape.bottomStart.toPx(dummySize, density).toDp() }
        return GlassCorners(ts, te, be, bs)
    }
    return GlassCorners(shapeToCornerDp(shape, fallback))
}

// ─────────────────────────────────────────────────────────────────────────────
// Glass Card
// Uses overlay GlassScope when `floating = true`, or real in-place AGSL
// MaterialGlass (`materialGlassSurface`) otherwise so scrolling cards get true
// refraction, bevel, chromatic aberration, and Fresnel rim lighting while
// keeping exact Compose z-order and clipping.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = Color.Unspecified,
    floating: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(
        backdrop = LocalLiquidGlassBackdrop.current,
        modifier = modifier,
        shape = shape,
        tint = tint,
        floating = floating,
        content = content,
    )
}

@Composable
fun GlassCard(
    backdrop: GlassScope?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = Color.Unspecified,
    floating: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current

    if (!liquidGlassEnabled || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = if (tint.isSpecified && tint != Color.Transparent) {
                tint
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ) {
            Column(content = content)
        }
        return
    }

    val resolvedTint = if (tint.isSpecified && tint != Color.Transparent) {
        tint.copy(alpha = (tint.alpha.coerceAtLeast(config.tintAlpha * 1.15f)).coerceIn(0.24f, 0.72f))
    } else {
        liquidGlassBaseSurface(isDark = isDark, tintAlpha = config.tintAlpha)
    }

    if (floating && backdrop != null) {
        val corners = shapeToGlassCorners(shape, density, 16.dp)
        val appearance = config.toGlassAppearance().sizedFor(96.dp)
        Column(
            modifier = modifier
                .glassInScope(
                    scope = backdrop,
                    corners = corners,
                    tint = resolvedTint,
                    appearance = appearance,
                )
                .clip(shape),
            content = content,
        )
        return
    }

    Column(
        modifier = modifier
            .materialGlassSurface(
                shape = shape,
                tint = resolvedTint,
                rimStrength = 0.40f,
                bevelScale = 0.85f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
            )
            .clip(shape),
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Glass Settings Row (real in-place AGSL MaterialGlass)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun GlassSettingsRow(
    backdrop: GlassScope?,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val isDark = LocalIsDarkTheme.current

    if (!LocalLiquidGlassEnabled.current || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            content()
        }
        return
    }

    Box(
        modifier = modifier
            .materialGlassSurface(
                shape = shape,
                tint = liquidGlassBaseSurface(isDark = isDark, tintAlpha = config.tintAlpha),
                rimStrength = 0.36f,
                bevelScale = 0.80f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
                fastMode = true,
            )
            .clip(shape),
    ) {
        content()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Dialog Container
// Dialogs live in separate windows, so render high-opacity MaterialGlass bevel
// and Fresnel rim over the themed surface color.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LiquidGlassDialogContainer(
    backdrop: GlassScope?,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(28.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current

    if (!liquidGlassEnabled || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(content = content)
        }
        return
    }

    Column(
        modifier = modifier
            .materialGlassSurface(
                shape = shape,
                tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                backgroundSource = null,
                rimStrength = 0.48f,
                bevelScale = 0.85f,
                fallbackBackingColor = MaterialTheme.colorScheme.surfaceContainer,
            )
            .clip(shape),
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Chip / Pill
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LiquidGlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    backdrop: GlassScope?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    floating: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val isDark = LocalIsDarkTheme.current
    val accent = MaterialTheme.colorScheme.primary

    if (!LocalLiquidGlassEnabled.current || performanceMode) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.semantics {
                role = Role.Checkbox
                this.selected = selected
                if (!enabled) disabled()
            },
            shape = CircleShape,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        return
    }

    val chipTint = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = (config.tintAlpha * 1.6f).coerceIn(0.45f, 0.78f))
    } else if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = (config.tintAlpha * 1.25f).coerceIn(0.30f, 0.56f))
    } else {
        accent.copy(alpha = 0.08f).let {
            Color.White.copy(alpha = (config.tintAlpha * 1.35f).coerceIn(0.34f, 0.62f))
        }
    }

    val chipModifier = if (floating && backdrop != null) {
        Modifier.glassInScope(
            scope = backdrop,
            corners = GlassCorners(999.dp),
            tint = chipTint,
            appearance = config.toGlassAppearance().sizedFor(32.dp),
        )
    } else {
        Modifier.materialGlassSurface(
            shape = CircleShape,
            tint = chipTint,
            rimStrength = 0.42f,
            bevelScale = 0.85f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
        )
    }

    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.labelLarge,
        LocalContentColor provides if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Row(
            modifier = modifier
                .defaultMinSize(minHeight = 32.dp)
                .semantics {
                    role = Role.Checkbox
                    this.selected = selected
                    if (!enabled) disabled()
                }
                .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                .bouncyClick(enabled = enabled, onClick = onClick)
                .then(chipModifier)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Modifier Extensions
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Applies overlay MaterialGlass when `floating == true` and an active
 * [GlassScope] is present; otherwise applies real in-place AGSL
 * [materialGlassSurface] so every caller keeps exact z-order & clipping.
 */
@Composable
fun Modifier.liquidGlassEffect(
    backdrop: GlassScope? = LocalLiquidGlassBackdrop.current,
    shape: CornerBasedShape = RoundedCornerShape(16.dp),
    tint: Color = Color.Unspecified,
    refractionFactor: Float = 1.0f,
    shadowRadius: Dp = 12.dp,
    innerGlow: Boolean = true,
    floating: Boolean = false,
): Modifier {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    if (!LocalLiquidGlassEnabled.current || performanceMode) return this
    val isDark = LocalIsDarkTheme.current
    val resolvedTint = if (tint.isSpecified && tint != Color.Transparent) {
        tint
    } else {
        liquidGlassBaseSurface(isDark = isDark, tintAlpha = config.tintAlpha)
    }

    if (floating && backdrop != null) {
        val density = LocalDensity.current
        val corners = shapeToGlassCorners(shape, density, 16.dp)
        val appearance = config.copy(refractionDp = (config.refractionDp * refractionFactor).coerceIn(4f, 36f))
            .toGlassAppearance()
            .sizedFor(56.dp)
        return this.glassInScope(
            scope = backdrop,
            corners = corners,
            tint = resolvedTint,
            appearance = appearance,
        )
    }

    val appearance = config.copy(refractionDp = (config.refractionDp * refractionFactor).coerceIn(4f, 36f))
        .toGlassAppearance(lightAngleDeg = LocalLiquidGlassGravityAngle.current)
        .copy(rimStrength = 0.44f)
    return this.materialGlassSurface(
        shape = shape,
        tint = resolvedTint,
        appearance = appearance,
        bevelScale = 0.85f,
        fallbackBackingColor = MaterialTheme.colorScheme.surface,
    )
}

/**
 * Renders a real in-place AGSL MaterialGlass surface for legacy callers that
 * previously used the custom frosted gradient sheen. Zero fake CSS sheen or
 * sticker shadows; respects exact Compose z-order, scrolling, and clipping.
 */
@Composable
fun Modifier.liquidGlassTile(
    shape: CornerBasedShape,
    tint: Color,
    rimColor: Color = Color.Transparent,
    shadowRadius: Dp? = null,
    sheenAlpha: Float = 0f,
): Modifier {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    if (!LocalLiquidGlassEnabled.current) return this
    if (performanceMode) return this.background(color = tint, shape = shape)
    return this.materialGlassSurface(
        shape = shape,
        tint = tint,
        rimStrength = 0.38f,
        bevelScale = 0.82f,
        fallbackBackingColor = MaterialTheme.colorScheme.surface,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Icon Button
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: GlassScope? = LocalLiquidGlassBackdrop.current,
    size: Dp = 48.dp,
    shape: Shape = CircleShape,
    contentDescription: String? = null,
    floating: Boolean = false,
    content: @Composable () -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)

    if (floating && LocalLiquidGlassEnabled.current && backdrop != null && !performanceMode) {
        with(backdrop) {
            GlassIconButton(
                onClick = currentOnClick,
                modifier = modifier,
                enabled = enabled,
                containerColor = if (isDark) Color(0xFF141822) else Color.White,
                contentColor = LocalContentColor.current,
                tintAlpha = config.tintAlpha.coerceIn(0.24f, 0.72f),
                contentDescription = contentDescription,
                content = content,
            )
        }
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !performanceMode && !reducedMotion) 0.92f else 1f,
        animationSpec = if (performanceMode || reducedMotion) snap() else spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "LiquidGlassIconButtonScale",
    )

    if (!LocalLiquidGlassEnabled.current || performanceMode) {
        Surface(
            onClick = { haptic.click(); currentOnClick() },
            enabled = enabled,
            modifier = modifier
                .defaultMinSize(minWidth = size, minHeight = size)
                .semantics {
                    role = Role.Button
                    if (contentDescription != null) this.contentDescription = contentDescription
                    if (!enabled) disabled()
                }
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale },
            shape = shape,
            interactionSource = interactionSource,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f },
            ) { content() }
        }
        return
    }

    val iconTint = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = (config.tintAlpha * 1.35f).coerceIn(0.32f, 0.58f))
    } else {
        Color.White.copy(alpha = (config.tintAlpha * 1.35f).coerceIn(0.34f, 0.62f))
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .semantics {
                role = Role.Button
                if (contentDescription != null) this.contentDescription = contentDescription
                if (!enabled) disabled()
            }
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .materialGlassSurface(
                shape = shape,
                tint = iconTint,
                rimStrength = 0.46f,
                bevelScale = 0.85f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
            )
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { haptic.click(); currentOnClick() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f }) {
            content()
        }
    }
}
