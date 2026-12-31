/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 *
 * Adapted from MaterialGlass (https://github.com/Rahkeen/MaterialGlass)
 * MIT License — Copyright (c) 2026 Rikin Marfatia
 */

package com.frerox.toolz.ui.liquidglass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.engine.GlassAppearance
import com.frerox.toolz.ui.liquidglass.engine.GlassCorners
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode

enum class GlassIconButtonWidth { Narrow, Default, Wide }

fun GlassButtonSize.iconButtonWidth(width: GlassIconButtonWidth): Dp = when (width) {
    GlassIconButtonWidth.Default -> height
    GlassIconButtonWidth.Narrow -> when (this) {
        GlassButtonSize.ExtraSmall -> 28.dp
        GlassButtonSize.Small -> 32.dp
        GlassButtonSize.Medium -> 48.dp
        GlassButtonSize.Large -> 64.dp
        GlassButtonSize.ExtraLarge -> 104.dp
    }
    GlassIconButtonWidth.Wide -> when (this) {
        GlassButtonSize.ExtraSmall -> 40.dp
        GlassButtonSize.Small -> 52.dp
        GlassButtonSize.Medium -> 72.dp
        GlassButtonSize.Large -> 128.dp
        GlassButtonSize.ExtraLarge -> 184.dp
    }
}

val GlassButtonSize.iconButtonIconSize: Dp
    get() = when (this) {
        GlassButtonSize.ExtraSmall -> 20.dp
        GlassButtonSize.Small -> 24.dp
        GlassButtonSize.Medium -> 24.dp
        GlassButtonSize.Large -> 32.dp
        GlassButtonSize.ExtraLarge -> 40.dp
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlassScope.GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: GlassButtonSize = GlassButtonSize.Medium,
    width: GlassIconButtonWidth = GlassIconButtonWidth.Default,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    tintAlpha: Float = GlassSplitButtonDefaults.TintAlpha,
    appearance: GlassAppearance = GlassSplitButtonDefaults.appearance(size),
    contentDescription: String? = null,
    content: @Composable () -> Unit,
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
        label = "glassIconButtonSquish",
    )

    val scale = if (noMotion) 1f else PressShape.scale(press.value)
    val corner = (lerp(size.height / 2, PressShape.corner(size.height), squish) / scale).coerceAtLeast(0.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(DpSize(size.iconButtonWidth(width), size.height))
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (!enabled) disabled()
            }
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .glass(
                corners = GlassCorners(corner),
                tint = containerColor.withTint(tintAlpha),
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
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(
                modifier = Modifier
                    .size(size.iconButtonIconSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}
