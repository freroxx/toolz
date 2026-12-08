package com.kyant.backdrop.catalog.components

// Based on upstream AndroidLiquidGlass LiquidButton (Apache 2.0, © Kyant)
// Toolz additions: enabled, shape override, contentPadding, haptic feedback, performance mode

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule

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
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    content: @Composable RowScope.() -> Unit
) {
    val haptic = rememberToolzHapticFeedback()
    val performanceMode = LocalPerformanceMode.current
    val isDark = LocalIsDarkTheme.current
    val gravityAngle = if (performanceMode) 135f else LocalLiquidGlassGravityAngle.current
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val interactive = isInteractive && enabled
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && interactive && !performanceMode) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "LiquidButtonScale",
    )

    val backdropModifier = remember(
        backdrop,
        shape,
        tint,
        surfaceColor,
        performanceMode,
        isDark,
        gravityAngle,
    ) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                if (!performanceMode) {
                    vibrancy()
                    blur(4f.dp.toPx())
                    lens(8f.dp.toPx(), 16f.dp.toPx(), depthEffect = false, chromaticAberration = false)
                } else {
                    blur(2f.dp.toPx())
                }
            },
            highlight = {
                Highlight(
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = if (isDark) 0.34f else 0.58f),
                        angle = gravityAngle,
                        falloff = 1.4f,
                    )
                )
            },
            shadow = {
                Shadow(
                    radius = if (performanceMode) 2.dp else 6.dp,
                    color = Color.Black.copy(alpha = 0.12f),
                )
            },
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

    Row(
        modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(backdropModifier)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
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
