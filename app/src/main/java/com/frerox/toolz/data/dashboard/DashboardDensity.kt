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

package com.frerox.toolz.data.dashboard

/**
 * User-selectable density for the dashboard grid.
 *
 * - [DENSE]  app-icon style: tools are 1×1, labels optional.
 * - [MIXED]  1×1 tools, 2×1 wide actions, 2×2 actions/widgets.
 * - [LARGE]  every tool is a 2×2 tile.
 *
 * Spans are always clamped through [GridSpanLimits] so widget minimums
 * (e.g. Featured needs 4 columns) are respected.
 */
object DashboardDensity {
    const val DENSE = "DENSE"
    const val MIXED = "MIXED"
    const val LARGE = "LARGE"

    val options = listOf(DENSE, MIXED, LARGE)

    fun sanitize(value: String?): String = if (value in options) value!! else MIXED

    fun label(value: String): String = when (sanitize(value)) {
        DENSE -> "Dense"
        LARGE -> "Large"
        else -> "Mixed"
    }

    @androidx.annotation.StringRes
    fun labelRes(value: String): Int = when (sanitize(value)) {
        DENSE -> com.frerox.toolz.R.string.st_Density_Dense
        LARGE -> com.frerox.toolz.R.string.st_Density_Large
        else -> com.frerox.toolz.R.string.st_Density_Mixed
    }

    /**
     * Preferred span for a freshly seeded or reset item at the given density.
     */
    fun spanFor(itemType: String, refId: String, density: String): Pair<Int, Int> {
        val (x, y) = when (sanitize(density)) {
            DENSE -> when (itemType) {
                GridItemType.TOOL -> 1 to 1
                GridItemType.ACTION_BUTTON -> 1 to 1
                GridItemType.ACTION_WIDGET -> 2 to 2
                GridItemType.WIDGET -> 2 to 2
                else -> 4 to 1
            }
            LARGE -> when (itemType) {
                GridItemType.TOOL -> 2 to 2
                GridItemType.ACTION_BUTTON -> 2 to 1
                GridItemType.ACTION_WIDGET -> 2 to 2
                GridItemType.WIDGET -> 2 to 2
                else -> 4 to 1
            }
            else -> when (itemType) {
                GridItemType.TOOL -> 1 to 1
                GridItemType.ACTION_BUTTON -> 2 to 1
                GridItemType.ACTION_WIDGET -> 2 to 2
                GridItemType.WIDGET -> 2 to 2
                else -> 4 to 1
            }
        }
        return GridSpanLimits.forItem(itemType, refId).clamp(x, y)
    }
}
