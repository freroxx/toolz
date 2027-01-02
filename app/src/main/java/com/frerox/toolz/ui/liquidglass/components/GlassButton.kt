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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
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

/**
 * MaterialGlass pill/rounded button replacing Kyant's `LiquidButton`.
 * Uses [PressShape] squish + uniform scale on press and respects reduced motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    tintAlpha: Float = GlassSplitButtonDefaults.TintAlpha,
    cornerRadius: Dp = 24.dp,
    shape: Shape? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    appearance: GlassAppearance = LocalLiquidGlassConfig.current.toGlassAppearance(
        base = GlassSplitButtonDefaults.Appearance.sizedFor(48.dp),
        lightAngleDeg = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassGravityAngle.current,
    ),
    content: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    val noMotion = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    PressSpring(interactionSource, press, GlassSplitButtonDefaults.MotionScheme.slowSpatialSpec())
    val squish by animateFloatAsState(
        targetValue = if (pressed && !noMotion) 1f else 0f,
        animationSpec = if (noMotion) snap() else GlassSplitButtonDefaults.MotionScheme.fastSpatialSpec(),
        label = "glassButtonSquish",
    )

    val density = androidx.compose.ui.platform.LocalDensity.current
    val resolvedRestCorner = when (shape) {
        is CornerBasedShape -> with(density) {
            shape.topStart.toPx(androidx.compose.ui.geometry.Size(1000f, 1000f), density).toDp().coerceIn(4.dp, 28.dp)
        }
        else -> cornerRadius
    }
    val scale = if (noMotion) 1f else PressShape.scale(press.value)
    val corner = (lerp(resolvedRestCorner, PressShape.corner(48.dp), squish) / scale).coerceAtLeast(0.dp)
    val effectiveTint = if (tint == Color.Transparent) Color.Transparent else tint.withTint(tintAlpha)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 58.dp, minHeight = 44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .glass(
                corners = GlassCorners(corner),
                tint = effectiveTint,
                scale = scale,
                appearance = appearance,
            )
            .glassFocusRing(interactionSource, RoundedCornerShape(corner))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptic.click()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides MaterialTheme.typography.labelLarge,
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}
