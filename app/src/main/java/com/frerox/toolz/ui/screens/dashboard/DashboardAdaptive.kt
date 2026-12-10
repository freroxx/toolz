/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License,
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.separatingVerticalHingeBounds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/**
 * Width breakpoints for the dashboard, mirroring Material 3 window size
 * classes (compact < 600dp, medium 600–839dp, expanded >= 840dp).
 *
 * Widths fed into these functions are *available* widths: the `maxWidth`
 * reported by the surrounding `BoxWithConstraints` (i.e. after parent
 * padding / a capped content container), except for [contentMaxWidth]
 * callers that pass the full window width from configuration.
 *
 * Phone behaviour is a hard regression guard: below 600dp the helpers
 * reproduce the historical column counts exactly (main grid: the user's
 * preferred columns coerced to 3–4; category tool grid: 2), and
 * [contentMaxWidth] applies no cap. Scaling by minimum cell size only
 * kicks in at medium/expanded widths, where the old code used a flat
 * 6-column (main grid) / 3-column (tool grid) layout regardless of how
 * wide the window actually was.
 */
enum class DashboardSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

object DashboardAdaptive {
    val MediumMinWidthDp = 600.dp
    val ExpandedMinWidthDp = 840.dp

    /** Single-column sections (status hero, notes) cap here at medium widths. */
    val MediumContentMaxWidthDp = 640.dp

    /** Whole dashboard content caps here at expanded widths. */
    val ExpandedContentMaxWidthDp = 1200.dp

    /** Main 2D grid: smallest acceptable tile edge at medium/expanded widths. */
    val MainGridMinCellDp = 80.dp
    val MainGridGapDp = 12.dp
    const val MainGridMaxCols = 12

    /** Category tool grid cards are wide rectangles, so their minimum is larger. */
    val ToolGridMinCellDp = 160.dp
    val ToolGridGapDp = 12.dp
    const val ToolGridMaxCols = 6

    fun sizeClass(widthDp: Dp): DashboardSizeClass = when {
        widthDp < MediumMinWidthDp -> DashboardSizeClass.COMPACT
        widthDp < ExpandedMinWidthDp -> DashboardSizeClass.MEDIUM
        else -> DashboardSizeClass.EXPANDED
    }

    /**
     * Largest column count whose cells are at least [minCellDp] wide:
     * `floor((available + gap) / (minCell + gap))`, coerced to `1..maxCols`.
     * Pure width math — no phone-size policy lives here (see
     * [dashboardGridColumns] / [toolGridColumns] for the size-class guards
     * that preserve the historical compact counts).
     */
    fun adaptiveColumns(
        availableWidthDp: Dp,
        minCellDp: Dp,
        maxCols: Int,
        gapDp: Dp = MainGridGapDp,
    ): Int {
        val cap = maxCols.coerceAtLeast(1)
        val stepDp = minCellDp.value + gapDp.value
        if (stepDp <= 0f) return cap
        val available = availableWidthDp.value.coerceAtLeast(0f)
        val gap = gapDp.value.coerceAtLeast(0f)
        return floor((available + gap) / stepDp).toInt().coerceIn(1, cap)
    }

    /** Edge length of one cell when [cols] columns and [gapDp] gaps fill [availableWidthDp]. */
    fun cellSizeDp(availableWidthDp: Dp, cols: Int, gapDp: Dp): Dp {
        val safeCols = cols.coerceAtLeast(1)
        return ((availableWidthDp - gapDp * (safeCols - 1)) / safeCols).coerceAtLeast(0.dp)
    }

    /**
     * Column count for the main 2D home grid.
     *
     * Compact reproduces the historical `preferredColumns.coerceIn(3, 4)`
     * exactly, so portrait phones (360–430dp windows) keep their current
     * 3/4-column layout for every stored preference. At medium/expanded
     * widths the count scales with available width at [MainGridMinCellDp]
     * per cell, floored at the historical 6 and at the stored preference
     * (which `SettingsRepository` already coerces to 3–6).
     */
    fun dashboardGridColumns(
        availableWidthDp: Dp,
        preferredColumns: Int,
        minCellDp: Dp = MainGridMinCellDp,
        gapDp: Dp = MainGridGapDp,
    ): Int = when (sizeClass(availableWidthDp)) {
        DashboardSizeClass.COMPACT -> preferredColumns.coerceIn(3, 4)
        DashboardSizeClass.MEDIUM,
        DashboardSizeClass.EXPANDED -> maxOf(
            6,
            preferredColumns.coerceIn(3, 6),
            adaptiveColumns(availableWidthDp, minCellDp, MainGridMaxCols, gapDp),
        )
    }

    /**
     * Column count for the category tool grid. Compact keeps the
     * historical 2 columns; wider widths scale by [ToolGridMinCellDp],
     * floored at the historical 3 from 600dp up.
     */
    fun toolGridColumns(
        availableWidthDp: Dp,
        minCellDp: Dp = ToolGridMinCellDp,
        gapDp: Dp = ToolGridGapDp,
    ): Int = when (sizeClass(availableWidthDp)) {
        DashboardSizeClass.COMPACT -> 2
        DashboardSizeClass.MEDIUM,
        DashboardSizeClass.EXPANDED -> maxOf(
            3,
            adaptiveColumns(availableWidthDp, minCellDp, ToolGridMaxCols, gapDp),
        )
    }

    /**
     * Widest the dashboard content may be at [widthDp]: uncapped on
     * compact, [MediumContentMaxWidthDp] at medium, and
     * [ExpandedContentMaxWidthDp] at expanded. Callers centre content
     * narrower than the window instead of stretching heroes/spotlights
     * edge-to-edge on tablets.
     */
    fun contentMaxWidth(widthDp: Dp): Dp {
        val width = widthDp.coerceAtLeast(0.dp)
        return when (sizeClass(width)) {
            DashboardSizeClass.COMPACT -> width
            DashboardSizeClass.MEDIUM -> minOf(width, MediumContentMaxWidthDp)
            DashboardSizeClass.EXPANDED -> minOf(width, ExpandedContentMaxWidthDp)
        }
    }

    /**
     * Fold-aware variant of [contentMaxWidth]. When a vertical hinge
     * separates the window into two planes (half-open book posture),
     * content is capped to the pane before the hinge
     * ([verticalHingeLeftDp]) so nothing is laid across the crease; the
     * caller should place it at the start of the window, not centred.
     * A flat unfolded hinge is not separating and never reaches here, so
     * ordinary unfolded foldables/tablets just use the width cap.
     */
    fun contentMaxWidth(widthDp: Dp, verticalHingeLeftDp: Dp?): Dp {
        val base = contentMaxWidth(widthDp)
        val hingeLeft = verticalHingeLeftDp?.takeIf { it > 0.dp && it < widthDp }
            ?: return base
        return minOf(base, hingeLeft)
    }
}

/** Resolved content cap for the current window; see [DashboardAdaptive.contentMaxWidth]. */
@Immutable
data class DashboardContentWidth(
    val maxWidthDp: Dp,
    val windowWidthDp: Dp,
    val hasVerticalSeparatingHinge: Boolean,
)

/**
 * Current window's content cap, including fold posture. Uses only
 * APIs already on the classpath (`material3-adaptive`, which the app
 * already depends on for its navigation suite scaffold): the V2
 * adaptive info supplies the separating vertical hinge bounds, whose
 * left edge is converted from window pixels to dp. No `androidx.window`
 * types are referenced directly.
 */
@Composable
fun rememberDashboardContentWidth(): DashboardContentWidth {
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val windowWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val density = LocalDensity.current
    val hingeLeftDp = adaptiveInfo.windowPosture.separatingVerticalHingeBounds
        .firstOrNull()
        ?.let { rect -> with(density) { rect.left.toDp() } }
    return DashboardContentWidth(
        maxWidthDp = DashboardAdaptive.contentMaxWidth(windowWidthDp, hingeLeftDp),
        windowWidthDp = windowWidthDp,
        hasVerticalSeparatingHinge = hingeLeftDp != null,
    )
}
