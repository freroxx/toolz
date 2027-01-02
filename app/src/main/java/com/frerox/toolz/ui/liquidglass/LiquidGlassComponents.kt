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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.components.LocalInsideGlassSurface
import com.frerox.toolz.ui.components.ToolzSurfaceTokens
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.components.GlassButtonSize
import com.frerox.toolz.ui.liquidglass.components.GlassIconButton
import com.frerox.toolz.ui.liquidglass.components.PressShape
import com.frerox.toolz.ui.liquidglass.components.PressSpring
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.engine.glassInScope
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.engine.sizedFor
import com.frerox.toolz.ui.liquidglass.engine.toGlassAppearance
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * Computes a high-clarity glass tint scaled by the user's `tintAlpha` slider.
 */
@Composable
internal fun glassSurfaceTint(
    containerColor: Color,
    minAlpha: Float = 0.42f,
    maxAlpha: Float = 0.82f,
    multiplier: Float = 1.65f,
): Color {
    val config = LocalLiquidGlassConfig.current
    val alpha = (config.tintAlpha * multiplier).coerceIn(minAlpha, maxAlpha)
    return containerColor.copy(alpha = alpha)
}

private fun liquidGlassBaseSurface(isDark: Boolean, tintAlpha: Float): Color =
    if (isDark) {
        Color(0xFF1A1D24).copy(alpha = (tintAlpha * 1.85f).coerceIn(0.54f, 0.78f))
    } else {
        Color.White.copy(alpha = (tintAlpha * 1.75f).coerceIn(0.56f, 0.82f))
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
    val insideGlass = LocalInsideGlassSurface.current
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current

    val nestedContent: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalInsideGlassSurface provides true) {
            content()
        }
    }

    if (!liquidGlassEnabled || performanceMode || (!floating && insideGlass)) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = if (tint.isSpecified && tint != Color.Transparent) {
                tint.copy(alpha = 1f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = ToolzSurfaceTokens.performanceCardBorder(),
        ) {
            Column(content = nestedContent)
        }
        return
    }

    val resolvedTint = if (tint.isSpecified && tint != Color.Transparent) {
        tint.copy(alpha = (tint.alpha.coerceAtLeast(config.tintAlpha * 1.55f)).coerceIn(0.48f, 0.84f))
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
            content = nestedContent,
        )
        return
    }

    Column(
        modifier = modifier
            .materialGlassSurface(
                shape = shape,
                tint = resolvedTint,
                rimStrength = if (isDark) 0.30f else 0.38f,
                bevelScale = 0.80f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
            )
            .clip(shape),
        content = nestedContent,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Glass Settings Row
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
    val insideGlass = LocalInsideGlassSurface.current
    val isDark = LocalIsDarkTheme.current

    if (!LocalLiquidGlassEnabled.current || performanceMode || insideGlass) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = ToolzSurfaceTokens.performanceCardBorder(),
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
                rimStrength = if (isDark) 0.26f else 0.34f,
                bevelScale = 0.72f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
                fastMode = true,
            )
            .clip(shape),
    ) {
        CompositionLocalProvider(LocalInsideGlassSurface provides true) {
            content()
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Dialog Container
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LiquidGlassDialogContainer(
    backdrop: GlassScope?,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(28.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable ColumnScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val isDark = LocalIsDarkTheme.current

    val nestedContent: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalInsideGlassSurface provides true) {
            content()
        }
    }

    if (!liquidGlassEnabled || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            tonalElevation = 0.dp,
            border = ToolzSurfaceTokens.performanceCardBorder(emphasized = true),
        ) {
            Column(content = nestedContent)
        }
        return
    }

    Column(
        modifier = modifier
            .materialGlassSurface(
                shape = shape,
                tint = containerColor.copy(alpha = 0.94f),
                backgroundSource = null,
                rimStrength = if (isDark) 0.34f else 0.42f,
                bevelScale = 0.75f,
                fallbackBackingColor = containerColor,
            )
            .clip(shape),
        content = nestedContent,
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
    val insideGlass = LocalInsideGlassSurface.current
    val isDark = LocalIsDarkTheme.current
    val noMotion = performanceMode || rememberReducedMotionEnabled()

    if (!LocalLiquidGlassEnabled.current || performanceMode || (!floating && insideGlass)) {
        val bg by animateColorAsState(
            targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            animationSpec = ToolzSurfaceTokens.colorSpec(),
            label = "chipPerfBg",
        )
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.semantics {
                role = Role.Checkbox
                this.selected = selected
                if (!enabled) disabled()
            },
            shape = CircleShape,
            color = bg,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            border = if (selected) null else ToolzSurfaceTokens.performanceCardBorder(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        return
    }

    val targetChipTint = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = (config.tintAlpha * 2.1f).coerceIn(0.68f, 0.88f))
    } else if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = (config.tintAlpha * 1.6f).coerceIn(0.46f, 0.70f))
    } else {
        Color.White.copy(alpha = (config.tintAlpha * 1.7f).coerceIn(0.50f, 0.76f))
    }
    val chipTint by animateColorAsState(
        targetValue = targetChipTint,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "liquidChipTint",
    )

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
            rimStrength = if (selected) 0.34f else if (isDark) 0.24f else 0.30f,
            bevelScale = 0.68f,
            fallbackBackingColor = MaterialTheme.colorScheme.surface,
            fastMode = true,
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
                .bouncyClick(enabled = enabled, scaleDown = 0.96f, onClick = onClick)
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
    if (!floating && LocalInsideGlassSurface.current) return this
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
        .copy(rimStrength = if (isDark) 0.30f else 0.38f)
    return this.materialGlassSurface(
        shape = shape,
        tint = resolvedTint,
        appearance = appearance,
        bevelScale = 0.78f,
        fallbackBackingColor = MaterialTheme.colorScheme.surface,
    )
}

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
    if (performanceMode || LocalInsideGlassSurface.current) return this.background(color = tint, shape = shape)
    val isDark = LocalIsDarkTheme.current
    return this.materialGlassSurface(
        shape = shape,
        tint = tint,
        rimStrength = if (isDark) 0.24f else 0.32f,
        bevelScale = 0.68f,
        fallbackBackingColor = MaterialTheme.colorScheme.surface,
        fastMode = true,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Icon Button (MaterialGlass PressShape squish)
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
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    content: @Composable () -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val insideGlass = LocalInsideGlassSurface.current
    val isDark = LocalIsDarkTheme.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)
    val resolvedFg = if (contentColor.isSpecified) contentColor else LocalContentColor.current

    if (floating && LocalLiquidGlassEnabled.current && backdrop != null && !performanceMode) {
        val glassSize = when {
            size <= 34.dp -> GlassButtonSize.ExtraSmall
            size <= 44.dp -> GlassButtonSize.Small
            size <= 64.dp -> GlassButtonSize.Medium
            else -> GlassButtonSize.Large
        }
        with(backdrop) {
            GlassIconButton(
                onClick = currentOnClick,
                modifier = modifier,
                enabled = enabled,
                size = glassSize,
                containerColor = if (containerColor.isSpecified) containerColor else MaterialTheme.colorScheme.primaryContainer,
                contentColor = resolvedFg,
                tintAlpha = config.tintAlpha.coerceIn(0.45f, 0.80f),
                contentDescription = contentDescription,
                content = content,
            )
        }
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val squish by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "LiquidGlassIconButtonSquish",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) 0.94f else 1f,
        animationSpec = if (noMotion) snap() else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "LiquidGlassIconButtonScale",
    )

    val morphShape = if (shape === CircleShape) {
        RoundedCornerShape(lerp(size / 2, PressShape.corner(size), squish).coerceAtLeast(0.dp))
    } else {
        shape
    }

    if (!LocalLiquidGlassEnabled.current || performanceMode || insideGlass) {
        val bg = if (containerColor.isSpecified) containerColor else MaterialTheme.colorScheme.surfaceContainerHigh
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
            shape = morphShape,
            interactionSource = interactionSource,
            color = bg,
            contentColor = resolvedFg,
            border = if (insideGlass) null else ToolzSurfaceTokens.performanceCardBorder(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f },
            ) { content() }
        }
        return
    }

    val iconTint = if (containerColor.isSpecified && containerColor != Color.Transparent) {
        glassSurfaceTint(containerColor, minAlpha = 0.56f, maxAlpha = 0.86f, multiplier = 1.85f)
    } else if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = (config.tintAlpha * 1.75f).coerceIn(0.48f, 0.74f))
    } else {
        Color.White.copy(alpha = (config.tintAlpha * 1.75f).coerceIn(0.54f, 0.78f))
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
                shape = morphShape,
                tint = iconTint,
                rimStrength = if (isDark) 0.28f else 0.36f,
                bevelScale = 0.70f,
                fallbackBackingColor = MaterialTheme.colorScheme.surface,
                fastMode = true,
            )
            .clip(morphShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { haptic.click(); currentOnClick() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedFg) {
            Box(modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f }) {
                content()
            }
        }
    }
}
