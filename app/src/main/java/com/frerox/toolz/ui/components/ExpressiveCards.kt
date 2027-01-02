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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.engine.materialGlassSurface
import com.frerox.toolz.ui.liquidglass.glassSurfaceTint
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.ToolzTheme

/**
 * Premium card with physics-based scaling and expressive state changes.
 *
 * [compactGlass] selects the lightweight single-pass glass treatment for dense
 * grids and long lists, where the full multi-layer refraction is invisible but
 * expensive per item.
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
    content: @Composable ColumnScope.() -> Unit
) {
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedContainerColor by animateColorAsState(
        targetValue = containerColor,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveCardContainer",
    )
    val animatedContentColor by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressiveCardContent",
    )
    val baseRim = if (compactGlass) 0.30f else 0.40f
    val rimStrength by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) (baseRim + 0.16f).coerceAtMost(0.68f) else baseRim,
        animationSpec = if (noMotion) snap() else spring(stiffness = Spring.StiffnessMedium),
        label = "expressiveCardRim",
    )

    // Scrolling cards use real in-place AGSL MaterialGlass (refraction, bevel,
    // aberration, Fresnel rim) in exact Compose z-order and clipping.
    // Explicitly pinned overlays can pass floatingGlass = true for GlassScope.
    val useFloatingGlass = floatingGlass && liquidGlassEnabled && !performanceMode && backdrop != null
    val useInlineGlass = !useFloatingGlass && liquidGlassEnabled && !performanceMode
    val clickModifier = if (enabled) {
        Modifier.bouncyClick(
            enabled = enabled,
            interactionSource = interactionSource,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else Modifier
    val glassContent: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalContentColor provides animatedContentColor) {
            content()
        }
    }

    if (useFloatingGlass) {
        com.frerox.toolz.ui.liquidglass.GlassCard(
            backdrop = backdrop,
            modifier = modifier
                .then(clickModifier)
                .then(if (border != null) Modifier.border(border, shape) else Modifier),
            shape = shape,
            tint = animatedContainerColor.copy(alpha = 0.56f),
            floating = true,
            content = glassContent
        )
    } else if (useInlineGlass) {
        val cardTint = glassSurfaceTint(
            containerColor = animatedContainerColor,
            minAlpha = if (compactGlass) 0.40f else 0.44f,
            maxAlpha = 0.76f,
            multiplier = if (compactGlass) 1.35f else 1.55f,
        )
        Box(
            modifier = modifier
                .then(clickModifier)
                .materialGlassSurface(
                    shape = shape,
                    tint = cardTint,
                    rimStrength = rimStrength,
                    bevelScale = if (compactGlass) 0.70f else 0.85f,
                    fallbackBackingColor = MaterialTheme.colorScheme.surface,
                    fastMode = compactGlass,
                )
                .then(if (border != null) Modifier.border(border, shape) else Modifier),
        ) {
            Column(
                modifier = Modifier.clip(shape),
                content = glassContent,
            )
        }
    } else {
        Surface(
            modifier = modifier.then(clickModifier),
            shape = shape,
            color = animatedContainerColor,
            contentColor = animatedContentColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = border
        ) {
            Column(content = content)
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
    content: @Composable ColumnScope.() -> Unit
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
        content = content
    )
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExpressiveCardPreview() {
    ToolzTheme(dynamicColor = false) {
        ExpressiveCard(
            onClick = {},
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Expressive Card",
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.headlineSmall
            )
        }
    }
}
