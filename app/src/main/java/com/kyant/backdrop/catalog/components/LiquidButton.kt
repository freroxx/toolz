package com.kyant.backdrop.catalog.components

// Based on upstream AndroidLiquidGlass LiquidButton (Apache 2.0, © Kyant)
// Toolz additions: enabled, shape override, contentPadding, haptic feedback, performance mode

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule

/**
 * Liquid glass button.
 *
 * Text contract mirrors M3 `Button` exactly: content is composed with
 * [MaterialTheme.typography.labelLarge] and the resolved content color, so a
 * bare `Text(...)` inside a glass button sits at the same size and weight it
 * would inside a filled tonal button. The old version provided neither,
 * which inherited whatever ambient text style the host screen used (usually
 * larger) — that, plus 16dp side padding instead of M3's 24dp, was the
 * "text too big for the glass button" bug.
 */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isInteractive: Boolean = true,
    shape: Shape = Capsule(),
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val haptic = rememberToolzHapticFeedback()
    val performanceMode = LocalPerformanceMode.current || LocalLiquidGlassConfig.current.performanceMode
    val reducedMotion = rememberReducedMotionEnabled()
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val interactive = isInteractive && enabled
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && interactive && !performanceMode && !reducedMotion) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "LiquidButtonScale",
    )

    // Performance mode: flat background, no backdrop layer or shaders at all.
    val backdropModifier = if (performanceMode) {
        val flatColor = when {
            surfaceColor.isSpecified -> surfaceColor
            tint.isSpecified -> tint
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
        Modifier.background(flatColor, shape)
    } else {
        remember(
            backdrop,
            shape,
            tint,
            surfaceColor,
            isDark,
            density,
        ) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(2f.dp.toPx())
                    lens(12f.dp.toPx(), 24f.dp.toPx())
                },
                highlight = { Highlight.Plain },
                shadow = null,
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.72f))
                    }
                    if (surfaceColor.isSpecified) {
                        drawRect(surfaceColor)
                    } else if (!tint.isSpecified) {
                        drawRect(
                            if (isDark) Color(0xFF141822).copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.28f)
                        )
                    }
                }
            )
        }
    }

    // Resolve the content color M3 Button would use for this tint. Callers
    // that know their color pair (the Toolz wrappers) pass it explicitly;
    // the luminance fallback keeps direct callers legible on a tinted glass.
    val resolvedContentColor = when {
        contentColor.isSpecified -> contentColor
        tint.isSpecified -> if (tint.luminance() > 0.45f) Color(0xFF1C1B1F) else Color.White
        surfaceColor.isSpecified -> if (surfaceColor.luminance() > 0.45f) Color(0xFF1C1B1F) else Color.White
        else -> if (isDark) Color.White else Color(0xFF1C1B1F)
    }

    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.labelLarge,
        LocalContentColor provides resolvedContentColor,
    ) {
        Row(
            modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (enabled) 1f else 0.38f
                }
                .then(backdropModifier)
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    // Upstream: no ripple over glass while interactive (the
                    // press scale is the feedback); ripple only on the flat
                    // non-interactive variant.
                    indication = if (isInteractive) null else LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = {
                        haptic.click()
                        currentOnClick()
                    }
                )
                .defaultMinSize(minHeight = 48.dp)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(8f.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
