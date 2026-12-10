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

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Glyph edge as a fraction of its squircle well edge. The house wells used a
 * fixed 50% icon box (20dp in 40dp, 24dp in 48dp, ...), which reads as a tiny
 * floating glyph because Material icons carry padding inside their 24dp
 * viewport, so the visible strokes were only ~40% of the well. At 62% the
 * icon box fills the well while the visible glyph lands near half of it.
 */
const val TOOL_ICON_FRACTION_OF_WELL = 0.62f

/** Well edge as a fraction of a square (1x1) tile edge, icon-only tiles. */
const val TOOL_COMPACT_WELL_FRACTION = 0.62f

/** Well edge as a fraction of a square (1x1) tile edge when a label sits below it. */
const val TOOL_COMPACT_LABELLED_WELL_FRACTION = 0.54f

/** Largest well a dashboard tile ever needs; keeps foldable/tablet cells sane. */
val ToolIconWellMaxSize = 80.dp

enum class ToolIconWellPlacement { Compact, Wide, Large }

/** Icon edge for a well of [wellSize]: always the same fraction of the well. */
fun toolIconSizeForWell(wellSize: Dp): Dp = wellSize * TOOL_ICON_FRACTION_OF_WELL

/**
 * Well edge for a grid tile of the given measured size, so the well (and
 * therefore the glyph, via [toolIconSizeForWell]) scales with the tile span
 * instead of staying a fixed 26-28dp glyph in 1x1, 2x1 and 2x2 tiles alike.
 *
 * - Compact (1x1): fraction of the tile's smaller edge, capped so a label
 *   row (padding + spacer + label) still fits the tile height.
 * - Wide (spanY 1): fraction of the row height, capped by width so the text
 *   column keeps room on a 2x1 tile.
 * - Large (spanY >= 2): fraction of the tile height (the top zone above the
 *   title block), capped by the inner width minus the end padding. Height
 *   governs so 2x2 and 4x2 tiles in the same row align at the same size.
 */
fun toolTileIconWellSize(
    tileWidth: Dp,
    tileHeight: Dp,
    placement: ToolIconWellPlacement,
    labelled: Boolean = false,
): Dp {
    val w = tileWidth.value
    val h = tileHeight.value
    val desired = when (placement) {
        ToolIconWellPlacement.Compact -> {
            val fraction = if (labelled) TOOL_COMPACT_LABELLED_WELL_FRACTION else TOOL_COMPACT_WELL_FRACTION
            val byTile = min(w, h) * fraction
            // Reserve the compact column's vertical padding (2 x 4dp) +
            // spacer (6dp) + label line (~16dp) so the label never clips.
            if (labelled) min(byTile, (h - 30f).coerceAtLeast(24f)) else byTile
        }
        ToolIconWellPlacement.Wide -> min(h * 0.66f, w * 0.36f)
        ToolIconWellPlacement.Large -> min(h * 0.36f, ((w - 32f) * 0.78f).coerceAtLeast(24f))
    }
    return desired.coerceIn(0f, ToolIconWellMaxSize.value).dp
}

/**
 * Tinted squircle well with a full-colour glyph at [TOOL_ICON_FRACTION_OF_WELL]
 * of the well edge. Callers keep their existing well colour/tint pairing
 * (e.g. `tool.color.copy(alpha = 0.15f)` well with `tool.color` glyph, or a
 * live-state ink well); this composable only owns the fill ratio.
 */
@Composable
fun ToolIconWell(
    icon: ImageVector,
    wellSize: Dp,
    tint: Color,
    wellColor: Color,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(wellSize),
        shape = DashShape.Tile,
        color = wellColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(toolIconSizeForWell(wellSize)),
            )
        }
    }
}
