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

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolIconWellTest {

    @Test
    fun iconIsSharedFractionOfWell() {
        // Target band from the fix spec: glyph fills ~58-65% of the well edge.
        assertTrue(TOOL_ICON_FRACTION_OF_WELL in 0.58f..0.65f)
        assertEquals(24.8f, toolIconSizeForWell(40.dp).value, 0.01f)
        assertEquals(29.76f, toolIconSizeForWell(48.dp).value, 0.01f)
    }

    @Test
    fun compactWellScalesWithTile() {
        val small = toolTileIconWellSize(64.dp, 64.dp, ToolIconWellPlacement.Compact)
        val typical = toolTileIconWellSize(88.dp, 88.dp, ToolIconWellPlacement.Compact)
        val large = toolTileIconWellSize(120.dp, 120.dp, ToolIconWellPlacement.Compact)
        assertTrue(small < typical && typical < large)
        assertEquals(88f * TOOL_COMPACT_WELL_FRACTION, typical.value, 0.01f)
    }

    @Test
    fun compactLabelledWellLeavesRoomForLabel() {
        // 88dp tile: min(0.54*88, 88-30) = 47.52dp well, glyph ~29.5dp.
        val well = toolTileIconWellSize(88.dp, 88.dp, ToolIconWellPlacement.Compact, labelled = true)
        assertEquals(47.52f, well.value, 0.01f)
        assertEquals(29.46f, toolIconSizeForWell(well).value, 0.05f)
        // Small 74dp phone tile: the fraction still governs (39.96dp well)
        // and the reserved label row keeps the total inside the tile height.
        val smallWell = toolTileIconWellSize(74.dp, 74.dp, ToolIconWellPlacement.Compact, labelled = true)
        assertEquals(39.96f, smallWell.value, 0.01f)
        // Labelled wells stay smaller than icon-only wells on the same tile.
        val unlabelled = toolTileIconWellSize(88.dp, 88.dp, ToolIconWellPlacement.Compact)
        assertTrue(well < unlabelled)
    }

    @Test
    fun wideWellFollowsRowHeight() {
        // 2x1 tile at a typical 88dp cell height: height governs over width cap.
        val well = toolTileIconWellSize(176.dp, 88.dp, ToolIconWellPlacement.Wide)
        assertEquals(88f * 0.66f, well.value, 0.01f)
        assertEquals(36.01f, toolIconSizeForWell(well).value, 0.05f)
    }

    @Test
    fun largeWellIsHeightGovernedAndWidthCapped() {
        // 2x2 and 4x2 tiles share the same height, so their wells match.
        val twoByTwo = toolTileIconWellSize(176.dp, 176.dp, ToolIconWellPlacement.Large)
        val fourByTwo = toolTileIconWellSize(344.dp, 176.dp, ToolIconWellPlacement.Large)
        assertEquals(twoByTwo, fourByTwo)
        assertEquals(176f * 0.36f, twoByTwo.value, 0.01f)
        // 1x2 narrow tile: inner-width cap ((88-32)*0.78) governs.
        val oneByTwo = toolTileIconWellSize(88.dp, 176.dp, ToolIconWellPlacement.Large)
        assertEquals(43.68f, oneByTwo.value, 0.01f)
    }

    @Test
    fun wellSizeIsCappedOnHugeTiles() {
        val well = toolTileIconWellSize(400.dp, 400.dp, ToolIconWellPlacement.Compact)
        assertEquals(ToolIconWellMaxSize, well)
    }
}
