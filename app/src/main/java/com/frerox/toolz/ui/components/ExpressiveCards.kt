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

package com.frerox.toolz.ui.components

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.engine.toGlassAppearance
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.ToolzTheme

/**
 * Unified Toolz card with three intentional, high-craft visual tiers:
 *
 * 1. **FloatingGlass** (`floatingGlass = true` inside `GlassScope`): true
 *    `Rahkeen/MaterialGlass` optical overlay surface with smooth-union SDF refraction.
 * 2. **InlineGlass** (Liquid Glass ON, scrolling safe): razor-clean architectural
 *    glass via the redesigned `SingleGlassShaderSource` — balanced container tint,
 *    thin crisp 1–2px Fresnel edge catch (no puffy white halo), and strict
 *    [LocalInsideGlassSurface] propagation so nested badges/rows stay crisp flat tonal.
 * 3. **Performance** (dedicated zero-shader variant): crisp opaque Material 3
 *    Expressive tonal surface with a subtle structural hairline border (`0.75dp`),
 *    sharp contrast, and zero shader/blur/capture cost.
 */
@Composable
fun ExpressiveCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    elevation: Dp = 2.dp,
    border: BorderStroke? = null,
    compactGlass: Boolean = false,
    floatingGlass: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tier = currentToolzVisualTier(preferFloatingGlass = floatingGlass)
    val alreadyInsideGlass = LocalInsideGlassSurface.current
    val isDark = LocalIsDarkTheme.current
    val noMotion = isToolzReducedMotion()

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val animatedContainerColor by animateColorAsState(
        targetValue = containerColor,
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "expressiveCardContainer",
    )
    val animatedContentColor by animateColorAsState(
        targetValue = contentColor,
        animationSpec = ToolzSurfaceTokens.colorSpec(),
        label = "expressiveCardContent",
    )
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) 0.92f else 1f,
        animationSpec = ToolzSurfaceTokens.pressSpec(),
        label = "expressiveCardPressAlpha",
    )

    val clickModifier = if (enabled) {
        Modifier.bouncyClick(
            enabled = enabled,
            scaleDown = if (tier == ToolzVisualTier.Performance) 0.985f else 0.975f,
            interactionSource = interactionSource,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier
    }

    val nestedContent: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(
            LocalContentColor provides animatedContentColor,
            LocalInsideGlassSurface provides true,
        ) {
            content()
        }
    }

    // Never double-glass a card nested inside another glass card/sheet/dialog.
    val effectiveTier = when {
        tier == ToolzVisualTier.FloatingGlass -> ToolzVisualTier.FloatingGlass
        tier == ToolzVisualTier.InlineGlass && alreadyInsideGlass -> ToolzVisualTier.Performance
        else -> tier
    }

    when (effectiveTier) {
        ToolzVisualTier.FloatingGlass -> {
            GlassCard(
                backdrop = LocalLiquidGlassBackdrop.current,
                modifier = modifier
                    .then(clickModifier)
                    .then(if (border != null) Modifier.border(border, shape) else Modifier),
                shape = shape,
                tint = animatedContainerColor.copy(alpha = 0.36f),
                floating = true,
                content = nestedContent,
            )
        }

        ToolzVisualTier.InlineGlass -> {
            val baseTint = glassSurfaceTint(
                containerColor = animatedContainerColor,
                minAlpha = if (compactGlass) 0.24f else 0.28f,
                maxAlpha = 0.56f,
                multiplier = if (compactGlass) 1.00f else 1.15f,
            )
            // Subtle tactile light-angle glide on press so glass feels physically alive (zero idle cost).
            val lightShift by animateFloatAsState(
                targetValue = if (isPressed && enabled && !noMotion) 18f else 0f,
                animationSpec = ToolzSurfaceTokens.pressSpec(),
                label = "expressiveCardLightShift",
            )
            val pressRim by animateFloatAsState(
                targetValue = if (isPressed && enabled && !noMotion) 1.0f else if (compactGlass) 0.78f else 0.92f,
                animationSpec = ToolzSurfaceTokens.pressSpec(),
                label = "expressiveCardRimLift",
            )
            val baseAppearance = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current
            val gravityAngle = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle.current
            val glassAppearance = if (lightShift != 0f) {
                baseAppearance.toGlassAppearance(lightAngleDeg = gravityAngle + lightShift)
                    .copy(rimStrength = pressRim)
            } else null
            Box(
                modifier = modifier
                    .then(clickModifier)
                    .graphicsLayer { alpha = pressAlpha }
                    .materialGlassSurface(
                        shape = shape,
                        tint = baseTint,
                        appearance = glassAppearance,
                        rimStrength = pressRim,
                        bevelScale = if (compactGlass) 0.85f else 1.0f,
                        fallbackBackingColor = MaterialTheme.colorScheme.surface,
                        fastMode = compactGlass,
                    )
                    .then(if (border != null) Modifier.border(border, shape) else Modifier),
            ) {
                Column(
                    modifier = Modifier.clip(shape),
                    content = nestedContent,
                )
            }
        }

        ToolzVisualTier.Performance -> {
            // Dedicated crisp zero-shader M3 Expressive card: opaque tonal fill
            // + subtle structural hairline border (never shadows or mud).
            val perfBorder = border ?: if (!alreadyInsideGlass) {
                ToolzSurfaceTokens.performanceCardBorder()
            } else {
                ToolzSurfaceTokens.performanceCardBorder(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            Surface(
                modifier = modifier
                    .then(clickModifier)
                    .graphicsLayer { alpha = pressAlpha },
                shape = shape,
                color = animatedContainerColor,
                contentColor = animatedContentColor,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = perfBorder,
            ) {
                Column(content = nestedContent)
            }
        }
    }
}

@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    elevation: Dp = 2.dp,
    border: BorderStroke? = null,
    compactGlass: Boolean = false,
    floatingGlass: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpressiveCard(
        onClick = {},
        modifier = modifier,
        enabled = false,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        elevation = elevation,
        border = border,
        compactGlass = compactGlass,
        floatingGlass = floatingGlass,
        content = content,
    )
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveCardPreview() {
    ToolzTheme(dynamicColor = false) {
        ExpressiveCard(
            onClick = {},
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = "Expressive Card",
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
    }
}
