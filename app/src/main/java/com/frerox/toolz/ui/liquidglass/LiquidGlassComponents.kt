/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Uses backdrop library © Kyant, Apache License 2.0
 * https://github.com/Kyant0/AndroidLiquidGlass
 */

package com.frerox.toolz.ui.liquidglass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule

/**
 * Translucent tint drawn over the blurred backdrop. Alpha is clamped so the
 * surface always reads as solid glass (text contrast) in both themes.
 */
private fun liquidGlassBaseSurface(isDark: Boolean, tintAlpha: Float): Color =
    if (isDark) {
        Color(0xFF141822).copy(alpha = (tintAlpha * 1.15f).coerceIn(0.18f, 0.42f))
    } else {
        Color.White.copy(alpha = (tintAlpha * 0.85f).coerceIn(0.14f, 0.36f))
    }

// Effective ranges span the full user slider ranges (blur 0..20, refraction
// 4..36 in LiquidGlassDefaults) so no part of a slider is a dead zone. The
// old caps clamped blur at 14dp and refraction minimums at 5-12dp, leaving
// the top of the blur slider and the bottom of the refraction slider with
// no visible effect at all.
private fun effBlurDp(config: LiquidGlassConfig): Float =
    config.blurRadiusDp.coerceIn(1f, LiquidGlassDefaults.BLUR_MAX_DP)

private fun effRefractionHeightDp(config: LiquidGlassConfig, factor: Float): Float =
    (config.refractionDp * factor).coerceIn(1.5f, 20f)

private fun effRefractionAmountDp(config: LiquidGlassConfig, factor: Float): Float =
    (config.refractionDp * factor).coerceIn(2f, 32f)

// ─────────────────────────────────────────────────────────────────────────────
// Glass Card
// Shape defaults follow the M3 scale: card = large (16 dp), dialog =
// extra-large (28 dp), chip = full (capsule). Glass replaces the container
// fill only; sizes, state layers, and semantics stay the M3 component's.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(
        backdrop = LocalLiquidGlassBackdrop.current,
        modifier = modifier,
        shape = shape,
        tint = tint,
        content = content,
    )
}

/**
 * Authentic Liquid Glass card surface using Kyant's backdrop engine.
 *
 * Provides physical lens refraction, chromatic dispersion, specular highlights,
 * ambient shadow, and inner glass edge highlights dynamically tuned by [LocalLiquidGlassConfig].
 */
@Composable
fun GlassCard(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val gravityAngle = LocalLiquidGlassGravityAngle.current
    val isLight = !LocalIsDarkTheme.current
    val density = LocalDensity.current

    // No backdrop to sample, or performance mode: flat surface, zero shader cost.
    if (backdrop == null || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = if (tint.isSpecified) tint else MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(content = content)
        }
        return
    }

    val effBlur = effBlurDp(config)
    val effRefractH = effRefractionHeightDp(config, 0.46f)
    val effRefractAmt = effRefractionAmountDp(config, 0.85f)
    val baseGlassSurface = liquidGlassBaseSurface(isDark = !isLight, tintAlpha = config.tintAlpha)

    // Keyed on derived primitives, not the whole config object, so changing
    // one slider field does not recreate unrelated backdrop layers.
    val glassModifier = remember(
        backdrop,
        shape,
        tint,
        effBlur,
        effRefractH,
        effRefractAmt,
        baseGlassSurface,
        gravityAngle,
        isLight,
        density,
    ) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(effBlur.dp.toPx())
                lens(
                    refractionHeight = effRefractH.dp.toPx(),
                    refractionAmount = effRefractAmt.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = false,
                )
            },
            highlight = {
                Highlight(
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = if (isLight) 0.62f else 0.36f),
                        angle = gravityAngle,
                        falloff = 1.3f,
                    )
                )
            },
            shadow = { Shadow(radius = 10.dp, color = Color.Black.copy(alpha = 0.14f)) },
            innerShadow = null,
            onDrawSurface = {
                if (tint.isSpecified) {
                    drawRect(tint)
                } else {
                    drawRect(baseGlassSurface)
                }
            },
        )
    }

    Column(
        // Clip after the backdrop pass so children cannot paint square corners
        // over the rounded glass; the shadow is drawn outside this clip.
        modifier = modifier.then(glassModifier).clip(shape),
        content = content,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Glass Settings Row
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Wraps any settings row content with an authentic glass surface.
 */
@Composable
fun GlassSettingsRow(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val isLight = !LocalIsDarkTheme.current
    val density = LocalDensity.current

    if (backdrop == null || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            content()
        }
        return
    }

    val effBlur = effBlurDp(config)
    val effRefractH = effRefractionHeightDp(config, 0.42f)
    val effRefractAmt = effRefractionAmountDp(config, 0.72f)
    val baseGlassSurface = liquidGlassBaseSurface(isDark = !isLight, tintAlpha = config.tintAlpha)

    val rowGlassModifier = remember(
        backdrop,
        shape,
        effBlur,
        effRefractH,
        effRefractAmt,
        baseGlassSurface,
        isLight,
        density,
    ) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                blur(effBlur.dp.toPx())
                lens(
                    refractionHeight = effRefractH.dp.toPx(),
                    refractionAmount = effRefractAmt.dp.toPx(),
                    depthEffect = false,
                    chromaticAberration = false,
                )
            },
            highlight = { Highlight.Plain },
            shadow = null,
            onDrawSurface = {
                drawRect(baseGlassSurface)
            },
        )
    }

    Box(
        modifier = modifier.then(rowGlassModifier).clip(shape),
    ) {
        content()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Dialog Container (1-to-1 matching AndroidLiquidGlass Dialog)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LiquidGlassDialogContainer(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = RoundedCornerShape(28.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val isLight = !LocalIsDarkTheme.current
    val density = LocalDensity.current
    // Clamp the glass alpha: a near-transparent dialog container destroys text
    // contrast over busy content, whatever the user slider is set to.
    val containerAlpha = config.tintAlpha.coerceIn(0.55f, 0.95f)
    val containerColor = if (isLight) Color(0xFFFAFAFA).copy(alpha = containerAlpha)
    else Color(0xFF121212).copy(alpha = containerAlpha)

    if (backdrop == null || performanceMode) {
        Surface(
            modifier = modifier,
            shape = shape,
            // Flat fallback must be effectively opaque to keep dialog text readable.
            color = if (performanceMode) containerColor.copy(alpha = 0.98f) else containerColor,
        ) {
            Column(content = content)
        }
        return
    }

    val effBlur = effBlurDp(config)
    val effRefractH = effRefractionHeightDp(config, 0.6f)
    val effRefractAmt = effRefractionAmountDp(config, 1.1f)

    val dialogGlassModifier = remember(
        backdrop,
        shape,
        effBlur,
        effRefractH,
        effRefractAmt,
        containerColor,
        isLight,
        density,
    ) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(effBlur.dp.toPx())
                lens(
                    refractionHeight = effRefractH.dp.toPx(),
                    refractionAmount = effRefractAmt.dp.toPx(),
                    depthEffect = true,
                    // Chromatic aberration is reserved for small interactive
                    // glass (button/thumb); on a full dialog it costs extra
                    // shader taps across the largest surface on screen.
                    chromaticAberration = false,
                )
            },
            highlight = { Highlight.Plain },
            shadow = { Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.25f)) },
            innerShadow = {
                InnerShadow(radius = 6.dp, color = Color.White.copy(alpha = 0.25f))
            },
            onDrawSurface = { drawRect(containerColor) },
        )
    }

    Column(
        modifier = modifier.then(dialogGlassModifier).clip(shape),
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
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val isLight = !LocalIsDarkTheme.current
    val density = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary

    if (backdrop == null || performanceMode) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.semantics {
                role = Role.Checkbox
                this.selected = selected
                if (!enabled) disabled()
            },
            shape = Capsule(),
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

    val effBlur = (config.blurRadiusDp * 0.5f).coerceIn(1f, 10f)

    val chipGlassModifier = remember(
        backdrop,
        selected,
        effBlur,
        isLight,
        accent,
        density,
    ) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { Capsule() },
            effects = {
                blur(effBlur.dp.toPx())
                lens(
                    refractionHeight = 8f.dp.toPx(),
                    refractionAmount = 14f.dp.toPx(),
                    depthEffect = false,
                    chromaticAberration = false,
                )
            },
            highlight = { Highlight.Plain },
            shadow = null,
            onDrawSurface = {
                if (selected) {
                    drawRect(accent.copy(alpha = 0.22f))
                } else {
                    drawRect(if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f))
                }
            },
        )
    }

    // Same text contract as LiquidButton: M3 chips use labelLarge, so a bare
    // Text label must not inherit the host screen's ambient style.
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
                .then(chipGlassModifier)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Modifier Extension
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Universal modifier extension to apply authentic liquid glass backdrop effects.
 *
 * Reads [LocalLiquidGlassConfig] dynamically. Highlight angle is the static
 * [LocalLiquidGlassGravityAngle]; no sensor is tracked.
 *
 * When glass is disabled or performance mode is on this is a no-op — the
 * caller's own background shows through with zero shader cost.
 */
@Composable
fun Modifier.liquidGlassEffect(
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
    shape: CornerBasedShape = RoundedCornerShape(16.dp),
    tint: Color = Color.Unspecified,
    refractionFactor: Float = 1.0f,
    shadowRadius: Dp = 12.dp,
    innerGlow: Boolean = true,
): Modifier {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    if (!LocalLiquidGlassEnabled.current || performanceMode) return this
    val isDark = LocalIsDarkTheme.current
    val fallbackColor = if (isDark) Color(0xFF1C1B1F) else Color(0xFFFFFBFE)
    val effectiveBackdrop = backdrop ?: com.kyant.backdrop.backdrops.rememberCanvasBackdrop {
        drawRect(fallbackColor)
    }
    val gravityAngle = LocalLiquidGlassGravityAngle.current
    val density = LocalDensity.current

    val effBlur = effBlurDp(config)
    val effRefractH = effRefractionHeightDp(config, 0.46f * refractionFactor)
    val effRefractAmt = effRefractionAmountDp(config, 0.80f * refractionFactor)

    val baseGlassSurface = liquidGlassBaseSurface(isDark = isDark, tintAlpha = config.tintAlpha)

    // Keep the node itself stable across recompositions so drawBackdrop offscreen
    // layers stay cached until structural parameters or gravityAngle change.
    // Density is a key: every dp.toPx() below is baked in at remember time.
    val glassModifier = remember(
        effectiveBackdrop,
        shape,
        tint,
        effBlur,
        effRefractH,
        effRefractAmt,
        baseGlassSurface,
        shadowRadius,
        innerGlow,
        gravityAngle,
        isDark,
        density,
    ) {
        Modifier.drawBackdrop(
            backdrop = effectiveBackdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(effBlur.dp.toPx())
                lens(
                    refractionHeight = effRefractH.dp.toPx(),
                    refractionAmount = effRefractAmt.dp.toPx(),
                    depthEffect = true,
                    // Large generic surfaces skip chromatic aberration (extra
                    // shader taps over the whole surface); small interactive
                    // glass keeps it where the effect is actually visible.
                    chromaticAberration = false,
                )
            },
            highlight = {
                Highlight(
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = if (isDark) 0.36f else 0.60f),
                        angle = gravityAngle,
                        falloff = 1.3f,
                    )
                )
            },
            shadow = { Shadow(radius = shadowRadius, color = Color.Black.copy(alpha = 0.16f)) },
            innerShadow = {
                if (innerGlow) {
                    InnerShadow(radius = 3.dp, color = Color.White.copy(alpha = if (isDark) 0.12f else 0.22f))
                } else null
            },
            onDrawSurface = {
                if (tint.isSpecified) {
                    drawRect(tint)
                } else {
                    drawRect(baseGlassSurface)
                }
            },
        )
    }

    return this.then(glassModifier)
}

/**
 * Compact liquid glass surface for small or repeated elements — keycaps, chips,
 * badges, segmented controls and dense list tiles.
 *
 * [liquidGlassEffect] is the full material: it records a refracted backdrop layer
 * plus dedicated specular-highlight, drop-shadow and inner-shadow layers, four
 * offscreen layers per element. That is the right price for a handful of large
 * hero surfaces, but across a 30-key keypad or a scrolling grid it dominates the
 * frame — and the extra layers buy nothing when the surface already sits on a
 * frosted, low-detail backdrop.
 *
 * This variant keeps the same material read — translucent tint, top-lit sheen,
 * gradient rim, soft depth — drawn in a single cheap pass with no offscreen
 * layers and no runtime shaders. Reach for it whenever glass is dense, small or
 * repeated; keep [liquidGlassEffect] for large surfaces over rich content.
 */
@Composable
fun Modifier.liquidGlassTile(
    shape: CornerBasedShape,
    tint: Color,
    rimColor: Color = Color.White.copy(alpha = if (LocalIsDarkTheme.current) 0.26f else 0.62f),
    shadowRadius: Dp? = 3.dp,
    sheenAlpha: Float = if (LocalIsDarkTheme.current) 0.10f else 0.26f,
): Modifier {
    if (!LocalLiquidGlassEnabled.current) return this
    val dark = LocalIsDarkTheme.current
    val shadeAlpha = if (dark) 0.18f else 0.05f
    // Light glass needs a shaded lower edge to hold its silhouette; without one
    // a near-white sheet over a light backdrop just smears into it.
    val edgeAlpha = if (dark) 0.22f else 0.09f
    var tile = this
    if (shadowRadius != null) {
        tile = tile.shadow(
            elevation = shadowRadius,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.10f),
            spotColor = Color.Black.copy(alpha = 0.16f),
        )
    }
    return tile
        .background(color = tint, shape = shape)
        .background(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = sheenAlpha),
                0.42f to Color.Transparent,
                0.72f to Color.Transparent,
                1f to Color.Black.copy(alpha = shadeAlpha),
            ),
            shape = shape,
        )
        .drawWithContent {
            drawContent()
            // A lit top edge falling into a shaded lower edge is what makes this
            // read as a sheet of glass rather than a flat outline or a sticker.
            if (rimColor.alpha > 0f) {
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    brush = Brush.verticalGradient(
                        0f to rimColor,
                        0.40f to rimColor.copy(alpha = rimColor.alpha * 0.32f),
                        0.58f to Color.Black.copy(alpha = edgeAlpha * 0.55f),
                        1f to Color.Black.copy(alpha = edgeAlpha),
                    ),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
}

// ─────────────────────────────────────────────────────────────────────────────
// Liquid Glass Icon Button
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
    size: Dp = 48.dp,
    shape: Shape = CircleShape,
    contentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    val config = LocalLiquidGlassConfig.current
    val performanceMode = LocalPerformanceMode.current || config.performanceMode
    val gravityAngle = LocalLiquidGlassGravityAngle.current
    val isLight = !LocalIsDarkTheme.current
    val density = LocalDensity.current
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = rememberToolzHapticFeedback()
    val currentOnClick by rememberUpdatedState(onClick)

    // One interaction source/scale for both paths, hoisted above the branch so
    // toggling backdrop/performance mode never recreates them mid-press.
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !performanceMode && !reducedMotion) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "LiquidGlassIconButtonScale"
    )

    if (backdrop == null || performanceMode) {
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

    val effBlur = (config.blurRadiusDp * 0.5f).coerceIn(1f, 10f)
    val iconSurface = if (isLight) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color(0xFF141822).copy(alpha = config.tintAlpha.coerceIn(0.20f, 0.42f))
    }
    val iconGlassModifier = remember(
        backdrop,
        shape,
        effBlur,
        iconSurface,
        gravityAngle,
        isLight,
        density,
    ) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(effBlur.dp.toPx())
                lens(
                    refractionHeight = 10f.dp.toPx(),
                    refractionAmount = 16f.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = false,
                )
            },
            highlight = {
                Highlight(
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = if (isLight) 0.64f else 0.38f),
                        angle = gravityAngle,
                        falloff = 1.2f,
                    )
                )
            },
            shadow = { Shadow(radius = 8.dp, color = Color.Black.copy(alpha = 0.14f)) },
            onDrawSurface = {
                drawRect(iconSurface)
            },
        )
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
            .then(iconGlassModifier)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { haptic.click(); currentOnClick() }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.38f }) {
            content()
        }
    }
}
