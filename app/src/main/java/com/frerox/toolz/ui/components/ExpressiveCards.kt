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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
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
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current
    // Scrolling cards NEVER lift into the MaterialGlass overlay; they use the
    // lightweight single-pass liquidGlassTile sheen when glass is enabled, or
    // crisp M3 tonal surfaces otherwise. Only explicitly pinned overlays pass
    // floatingGlass = true.
    val useFloatingGlass = floatingGlass && liquidGlassEnabled && !performanceMode && backdrop != null
    val useTileGlass = !useFloatingGlass && liquidGlassEnabled && (compactGlass || !performanceMode)
    val clickModifier = if (enabled) {
        Modifier.bouncyClick(
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else Modifier
    val glassContent: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }

    if (useFloatingGlass) {
        val glassBorder = border ?: BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        com.frerox.toolz.ui.liquidglass.GlassCard(
            backdrop = backdrop,
            modifier = modifier
                .then(clickModifier)
                .border(glassBorder, shape),
            shape = shape,
            tint = containerColor.copy(alpha = 0.24f),
            floating = true,
            content = glassContent
        )
    } else if (useTileGlass) {
        val cornerShape = shape as? CornerBasedShape ?: RoundedCornerShape(24.dp)
        Box(
            modifier = modifier
                .then(clickModifier)
                .liquidGlassTile(
                    shape = cornerShape,
                    tint = containerColor.copy(alpha = if (compactGlass) 0.22f else 0.34f),
                    rimColor = if (border != null) {
                        Color.Transparent
                    } else {
                        Color.White.copy(alpha = 0.26f)
                    },
                    shadowRadius = 2.dp,
                )
                .then(if (border != null) Modifier.border(border, shape) else Modifier)
        ) {
            Column(content = glassContent)
        }
    } else {
        Surface(
            modifier = modifier.then(clickModifier),
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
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
