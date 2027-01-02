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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.ui.theme.SquircleShape
import kotlin.math.absoluteValue
import kotlinx.coroutines.flow.drop
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.animateIntSizeAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import com.frerox.toolz.data.dashboard.GridItemCapabilities
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.frerox.toolz.data.dashboard.DashboardDensity
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardGridItemEntity
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import com.frerox.toolz.data.dashboard.DashboardWidgetRef
import com.frerox.toolz.data.dashboard.FeaturedSuggestion
import com.frerox.toolz.data.dashboard.GridItemType
import com.frerox.toolz.data.dashboard.isSeededGeneral
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.shortcuts.ToolShortcutDefinitions
import com.frerox.toolz.ui.screens.developer.components.SpoofSandboxStar
import com.frerox.toolz.ui.screens.developer.components.routeToDevTool
import com.frerox.toolz.shortcuts.ToolShortcutManager
import com.frerox.toolz.ui.components.AutoMarqueeText
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.media.MusicPlayerViewModel
import com.frerox.toolz.ui.screens.media.MusicUiState
import com.frerox.toolz.ui.screens.pdf.PdfViewModel
import com.frerox.toolz.ui.screens.sensors.RecordingState
import com.frerox.toolz.ui.screens.time.PomodoroState
import com.frerox.toolz.ui.screens.time.StopwatchState
import com.frerox.toolz.ui.screens.time.TimerState
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.frerox.toolz.ui.components.ExpressiveAssistChip
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveListItem
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton

// ─────────────────────────────────────────────────────────────────────────────
//  Layout engine (public API unchanged)
// ─────────────────────────────────────────────────────────────────────────────

data class PlacedGridItem(
    val item: DashboardGridItemEntity,
    val gridX: Int,
    val gridY: Int,
    val spanX: Int,
    val spanY: Int,
)

data class GridPlacementResult(
    val placed: List<PlacedGridItem>,
    val totalRows: Int,
)

/**
 * 2D bin-packing layout engine (iOS Control Center / Phone Home Screen style).
 * Places each item in the first available (col, row) rectangle of size [spanX x spanY]
 * without overlaps, packing 1x1, 2x1, 2x2, 4x1, and 4x2 items seamlessly.
 */
fun placeItemsOn2DGrid(
    items: List<DashboardGridItemEntity>,
    maxCols: Int,
    recentToolsRows: Int = 1,
): GridPlacementResult {
    if (items.isEmpty() || maxCols <= 0) return GridPlacementResult(emptyList(), 0)
    val occupied = mutableListOf<BooleanArray>()
    val placed = ArrayList<PlacedGridItem>(items.size)

    fun ensureRows(rowsNeeded: Int) {
        while (occupied.size < rowsNeeded) occupied += BooleanArray(maxCols)
    }

    fun fitsAt(col: Int, row: Int, sx: Int, sy: Int): Boolean {
        if (col + sx > maxCols) return false
        ensureRows(row + sy)
        for (r in row until row + sy) {
            for (c in col until col + sx) {
                if (occupied[r][c]) return false
            }
        }
        return true
    }

    fun markOccupied(col: Int, row: Int, sx: Int, sy: Int) {
        ensureRows(row + sy)
        for (r in row until row + sy) {
            for (c in col until col + sx) occupied[r][c] = true
        }
    }

    for (item in items) {
        val sx = item.spanX.coerceIn(1, maxCols)
        // The Recent tools widget renders one tile row per configured
        // recent-tools row. Its stored spanY can lag the settings value, so
        // the placement span must grow with the setting or the extra rows
        // are measured into a one-row cell and clipped.
        val sy = if (item.itemType == GridItemType.WIDGET &&
            item.refId == DashboardWidgetRef.RECENT_TOOLS
        ) {
            maxOf(item.spanY, recentToolsRows).coerceIn(1, 4)
        } else {
            item.spanY.coerceIn(1, 3)
        }
        var row = 0
        var found = false
        while (!found) {
            for (col in 0..(maxCols - sx)) {
                if (fitsAt(col, row, sx, sy)) {
                    markOccupied(col, row, sx, sy)
                    placed += PlacedGridItem(item, gridX = col, gridY = row, spanX = sx, spanY = sy)
                    found = true
                    break
                }
            }
            if (!found) row++
        }
    }

    val totalRows = placed.maxOfOrNull { it.gridY + it.spanY } ?: 0
    return GridPlacementResult(placed, totalRows)
}

/**
 * Whether [recentTools] resolves to anything the dashboard would actually
 * show, given the tool routes currently available (the same category list
 * `RecentSection` resolves against). Stale routes for removed/filtered
 * tools do not count: a widget holding only those renders nothing.
 */
fun hasVisibleRecentTool(recentTools: List<String>, availableRoutes: Set<String>): Boolean =
    recentTools.any { it in availableRoutes }

/**
 * Whether [item] is a hide-when-empty widget (Quick notes / Recently used)
 * with nothing to show. The widget stays in the stored layout: it is only
 * dropped at render time, so it reappears as soon as a note is created or a
 * tool is opened. Every other item type is never hidden by this check.
 */
fun isHideWhenEmptyWidget(
    item: DashboardGridItemEntity,
    hasVisibleRecentTools: Boolean,
    hasNotes: Boolean,
    hasStats: Boolean = true,
): Boolean = item.itemType == GridItemType.WIDGET && when (item.refId) {
    DashboardWidgetRef.RECENT_TOOLS -> !hasVisibleRecentTools
    DashboardWidgetRef.QUICK_NOTES -> !hasNotes
    // StatsRow collapses both cards when battery/storage evidence is
    // absent; the widget must not leave an empty cell behind either.
    DashboardWidgetRef.STATS -> !hasStats
    else -> false
}

/**
 * Items a grid section should render. In normal view, hide-when-empty
 * widgets with no data are removed before banding/placement, so they take
 * no span rows and leave no gap (a section holding only such widgets
 * becomes empty and is not rendered at all). In edit mode every item is
 * kept, so the widget stays reachable for drag, resize and its options.
 */
fun visibleDashboardGridItems(
    items: List<DashboardGridItemEntity>,
    isEditMode: Boolean,
    hasVisibleRecentTools: Boolean,
    hasNotes: Boolean,
    hasStats: Boolean = true,
): List<DashboardGridItemEntity> {
    if (isEditMode || (hasVisibleRecentTools && hasNotes && hasStats)) return items
    return items.filterNot { isHideWhenEmptyWidget(it, hasVisibleRecentTools, hasNotes, hasStats) }
}

/**
 * Valid size presets for a given [DashboardGridItemEntity] clamped to its span limits.
 */
fun validSizePresetsFor(item: DashboardGridItemEntity, maxCols: Int): List<Pair<Int, Int>> {
    val allPresets = listOf(1 to 1, 2 to 1, 2 to 2, 4 to 1, 4 to 2)
    return allPresets.filter { (sx, sy) ->
        sx in item.minSpanX..item.maxSpanX.coerceAtMost(maxCols) &&
                sy in item.minSpanY..item.maxSpanY
    }.distinct()
}

/**
 * The preset closest to where the resize handle currently is, restricted to what actually fits
 * to the right of the tile. The ghost and the committed size are always the same footprint.
 */
private fun nearestPreset(
    item: DashboardGridItemEntity,
    rawX: Int,
    rawY: Int,
    cols: Int,
    gridX: Int,
    fallback: Pair<Int, Int>,
): Pair<Int, Int> {
    val room = (cols - gridX).coerceAtLeast(1)
    return validSizePresetsFor(item, cols)
        .filter { it.first <= room }
        .minByOrNull { (sx, sy) -> (sx - rawX) * (sx - rawX) + (sy - rawY) * (sy - rawY) }
        ?: fallback
}

// ─────────────────────────────────────────────────────────────────────────────
//  Design tokens & motion
//
//  Design rules for this screen:
//   • Tools are quiet: one neutral surface, colour lives only in the glyph.
//   • Actions are loud: filled with their accent, because they DO something.
//   • "Live" (timer running, music playing…) floods a tool tile with its accent.
//   • No borders, no per-tile badges, no wobble. Edit mode is a calm settle:
//     empty cells fade in, tiles step back, the tile you hold lifts and leaves a soft slot.
//   • Motion is deliberately unhurried and never overshoots visibly: position springs sit just
//     under critical damping, size and effects springs are critically damped. Tune the four
//     constants below to make everything faster or slower in one place.
// ─────────────────────────────────────────────────────────────────────────────

private val TileCorner = 28.dp
private val TilePressedCorner = 18.dp
private val TileShape = DashShape.Card

/** Default spatial spring: slow, soft landing. For movement. */
private fun <T> spatialSpring(): SpringSpec<T> = spring(dampingRatio = 0.92f, stiffness = 220f)

/** Fast spatial spring: still smooth, for small elements popping in. */
private fun <T> fastSpatialSpring(): SpringSpec<T> = spring(dampingRatio = 0.95f, stiffness = 420f)

/** Critically damped spring for size, so neighbours never overlap mid-animation. */
private fun <T> settledSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 240f)

/** Effects spring: colour / alpha, never overshoots. */
private fun <T> effectsSpring(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 180f)

/** How long the finger has to rest at a screen edge before the Home page changes. */
private const val EdgeDwellMillis = 220

/**
 * Extra travel beyond the dwell zone that cancels it. Without hysteresis a
 * tile resting within a pixel of the zone boundary toggles in/out on finger
 * jitter, and every toggle restarts the dwell timer — the switch never fires
 * however still the user holds.
 */
private const val EdgeHysteresisDp = 18

/** Pointer (finger) enter zone for edge dwell; small so the last column stays droppable. */
private const val EdgeEnterZoneDp = 16

// Kept small: a wide bottom zone stole drops aimed at the bottom row.
private val AutoScrollTopZone = 84.dp
private val AutoScrollBottomZone = 110.dp
private val AutoScrollMaxSpeed = 440.dp

/**
 * Screen-edge direction for a dragged tile centre at [centerX] (overlay-local px).
 * Enters at [enterZonePx] from either edge; once inside, the tile must travel
 * [hysteresisPx] back out before the direction clears. A jump straight across
 * into the opposite zone still switches immediately.
 */
internal fun edgeDirForTileCenter(
    centerX: Float,
    widthPx: Int,
    enterZonePx: Float,
    hysteresisPx: Float,
    previousDir: Int,
): Int {
    if (widthPx <= 0 || enterZonePx <= 0f) return 0
    return when {
        centerX < enterZonePx -> -1
        centerX > widthPx - enterZonePx -> 1
        previousDir == -1 && centerX < enterZonePx + hysteresisPx -> -1
        previousDir == 1 && centerX > widthPx - enterZonePx - hysteresisPx -> 1
        else -> 0
    }
}

/**
 * Screen-edge direction for the finger itself at [pointerX] (overlay-local px).
 * Pointer-based, not tile-centre-based: grabbing a tile left of its centre
 * must not make the edge zone unreachable, and releasing at the edge with the
 * finger in the zone must still count. Same hysteresis as the tile-centre
 * variant, which existing tests/logic keep using.
 */
internal fun edgeDirForPointer(
    pointerX: Float,
    widthPx: Int,
    enterZonePx: Float,
    hysteresisPx: Float,
    previousDir: Int,
): Int = edgeDirForTileCenter(pointerX, widthPx, enterZonePx, hysteresisPx, previousDir)

/**
 * The single derivation for a held tile's centres, anchored in WINDOW space:
 * pointer = finger, tile centre = finger minus the grab offset (finger minus
 * tile centre at pickup, also window space), local centre = tile minus the
 * band origin. Deriving from the finger every event — instead of accumulating
 * drag deltas and layout-shift compensation separately — keeps the tile
 * truthful when the layout moves under it (pager slide, auto-scroll): the
 * band origin cancels out of the window values entirely.
 */
internal fun windowDragCenters(
    fingerWindow: Offset,
    grabOffset: Offset,
    bandOrigin: Offset,
): Triple<Offset, Offset, Offset> {
    val tile = fingerWindow - grabOffset
    return Triple(fingerWindow, tile, tile - bandOrigin)
}

/**
 * Latest placement of one grid band, reported to the page probe so a
 * cross-home drop can compute an insertion index on the destination page:
 * [placed] grid coords plus the band's window origin and geometry.
 * [itemsBeforeBand] counts section items in earlier bands (full-width bands
 * included) excluding the dragged item, so band-local counts lift to
 * section-local insertion indices.
 */
internal data class BandPlacementSnapshot(
    val bandKey: String,
    val placed: List<PlacedGridItem>,
    val origin: Offset,
    val stepPx: Float,
    val cellPx: Float,
    val gapPx: Float,
    val heightPx: Float,
    val itemsBeforeBand: Int,
)

/**
 * Insertion index of [pointer] (window px) in the section whose bands are
 * [bands], within that section's item list excluding [draggedItemId]:
 * counts placed items whose centre precedes the pointer in reading order
 * (row, then column) in the band under the pointer. Returns null when no
 * band placement is available (caller falls back to append, never a
 * wrong-section index).
 */
internal fun insertionIndexForPointer(
    bands: List<BandPlacementSnapshot>,
    pointer: Offset,
    draggedItemId: String?,
): Int? {
    if (bands.isEmpty()) return null
    val sorted = bands.sortedWith(compareBy<BandPlacementSnapshot>({ it.origin.y }, { it.origin.x }))
    val band = sorted.firstOrNull { pointer.y in it.origin.y..(it.origin.y + it.heightPx) }
        ?: sorted.lastOrNull { it.origin.y <= pointer.y }
        ?: sorted.first()
    val tol = band.stepPx * 0.5f
    var before = 0
    for (p in band.placed) {
        if (p.item.id == draggedItemId) continue
        val w = band.cellPx * p.spanX + band.gapPx * (p.spanX - 1)
        val h = band.cellPx * p.spanY + band.gapPx * (p.spanY - 1)
        val cx = band.origin.x + p.gridX * band.stepPx + w / 2f
        val cy = band.origin.y + p.gridY * band.stepPx + h / 2f
        val dy = pointer.y - cy
        if (dy > tol || (kotlin.math.abs(dy) <= tol && cx < pointer.x)) before++
    }
    return band.itemsBeforeBand + before
}

/**
 * Quadratic-ramped auto-scroll intensity in [-1, 1] for a finger at [fingerY]:
 * 0 outside the top/bottom zones, saturating at the screen extremes.
 */
internal fun edgeScrollIntensity(
    fingerY: Float,
    screenHeightPx: Float,
    topZonePx: Float,
    bottomZonePx: Float,
): Float {
    if (screenHeightPx <= 0f || topZonePx <= 0f || bottomZonePx <= 0f) return 0f
    val linear = when {
        fingerY < topZonePx -> -((topZonePx - fingerY) / topZonePx)
        fingerY > screenHeightPx - bottomZonePx -> (fingerY - (screenHeightPx - bottomZonePx)) / bottomZonePx
        else -> 0f
    }.coerceIn(-1f, 1f)
    return linear * kotlin.math.abs(linear)
}

/**
 * Whether [targetSection] is a drop the coordinator's finish() will honour
 * as a section move: it must be a different section than the held tile's,
 * resolvable, and owned by the effective target home. Used by finish() and
 * by the section highlight so what lights up is what a release will do.
 */
internal fun isValidSectionDrop(
    sectionHome: String?,
    effectiveHome: String?,
    targetSection: String?,
    heldSectionId: String?,
): Boolean =
    targetSection != null && targetSection != heldSectionId &&
        sectionHome != null && sectionHome == effectiveHome

/** Swap probes only run on the origin home, away from the edge, outside the page-switch cooldown. */
internal fun canProbeReorder(pageBusy: Boolean, edge: Int, isOverOtherHome: Boolean): Boolean =
    !pageBusy && edge == 0 && !isOverOtherHome

/** Everything the dashboard widgets / live tiles need, bundled so internal composables stay readable. */
@Stable
private data class DashboardWidgetData(
    val featuredSuggestions: List<FeaturedSuggestion>,
    val showFeaturedReasons: Boolean,
    val stats: DashboardStats,
    val recentTools: List<String>,
    val recentToolsRows: Int,
    val notes: List<Note>,
    val categories: List<ToolCategory>,
    val timerState: TimerState,
    val stopwatchState: StopwatchState,
    val pomodoroState: PomodoroState,
    val recordingState: RecordingState,
    val musicState: MusicUiState,
    val musicViewModel: MusicPlayerViewModel,
    val pdfViewModel: PdfViewModel,
    val showToolLabels: Boolean = false,
)

@Immutable
private data class GridGeometry(
    val cols: Int,
    val cellPx: Float,
    val gapPx: Float,
) {
    val stepPx: Float get() = cellPx + gapPx
    fun spanPx(span: Int): Float = cellPx * span + gapPx * (span - 1)
}

/** Transient gesture state shared by every cell of one grid band. */
@Stable
private class GridGestureState {
    var draggingId by mutableStateOf<String?>(null)

    /** Id of the tile whose release animation is still running (keeps it above its neighbours). */
    var settlingId by mutableStateOf<String?>(null)

    /** Absolute centre of the dragged tile, in grid-local pixels. */
    var dragCenter by mutableStateOf(Offset.Zero)
    var resizingId by mutableStateOf<String?>(null)
    var resizePreview by mutableStateOf<Pair<Int, Int>?>(null)

    /** Window position of the grid's top-left corner. Kept current by the grid. */
    var gridOrigin: Offset = Offset.Zero

    /** Where the finger is, relative to the dragged tile's centre. Constant for one drag. */
    var fingerOffset: Offset = Offset.Zero

    /** Re-runs the swap hit-test; the grid calls it while auto-scrolling under a still finger. */
    var probe: (() -> Unit)? = null

    /**
     * Optimistic band order (item ids) while a drag reorders locally. Derived
     * against the host item list at composition time, so host span/label/home
     * changes always win immediately and a system-cancel just drops the
     * override. Cleared by the grid once the host order catches up.
     */
    var orderOverride by mutableStateOf<List<String>?>(null)
}

private class SwapMemory {
    /** Partner of the last swap; ignored until the finger has left its footprint. */
    var blockedId: String? = null
    var clock: Long = 0L
}

// ─────────────────────────────────────────────────────────────────────────────
//  Cross-home dragging
//
//  The page that owns a dragged tile can scroll away (a pager), so while a coordinator is
//  attached the held tile is drawn by [HomeDragOverlay] above the pager instead of inside its
//  cell. The overlay also watches the screen edges: resting a finger there for
//  [EdgeDwellMillis] asks the host to switch page, and releasing over another Home moves the
//  tile to it. Hosts attach one coordinator to every page and put the overlay on top:
//
//      val drag = rememberHomeDragCoordinator(
//          canSwitchHome = { d -> pagerState.currentPage + d in homes.indices },
//          onSwitchHome = { d -> scope.launch {
//              pagerState.animateScrollToPage(pagerState.currentPage + d,
//                  animationSpec = tween(520, easing = FastOutSlowInEasing)) } },
//          onDropOnHome = { itemId, homeId -> viewModel.moveItemToHome(itemId, homeId) },
//          homeTitle = { id -> homes.firstOrNull { it.id == id }?.title },
//      )
//      LaunchedEffect(pagerState.settledPage) { drag.hoverHomeId = homes.getOrNull(pagerState.settledPage)?.id }
//
//      Box {
//          HorizontalPager(pagerState, beyondViewportPageCount = 1, userScrollEnabled = drag.item == null) { page ->
//              HomeGridPage(…, dragCoordinator = drag)
//          }
//          HomeDragOverlay(drag)            // last child, so it draws above the pager
//      }
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Tools with an active sandbox, provided once at the dashboard root.
 * Tiles whose route maps to a tool in this set wear a red star.
 */
val LocalSandboxedTools = staticCompositionLocalOf<Set<DevToolId>> { emptySet() }

/** True when [route]'s tool currently runs on local fixture data. */
@Composable
fun isRouteSandboxed(route: String): Boolean {
    val tool = routeToDevTool(route) ?: return false
    return tool in LocalSandboxedTools.current
}

@Stable
class HomeDragCoordinator internal constructor(
    private val canSwitchHome: (delta: Int) -> Boolean,
    private val switchHome: (delta: Int) -> Unit,
    private val dropOnHome: (itemId: String, targetHomeId: String) -> Unit,
    private val dropOnSection: (itemId: String, targetSectionId: String) -> Unit = { _, _ -> },
    private val titleOf: (homeId: String) -> String?,
    private val targetTitleOf: (delta: Int) -> String? = { null },
    private val targetIdOf: (delta: Int) -> String? = { null },
    private val sectionHomeOf: (sectionId: String) -> String? = { null },
    private val sectionTitleOf: (sectionId: String) -> String? = { null },
    private val commitDragDrop: ((itemId: String, targetHomeId: String, targetSectionId: String?, targetIndex: Int?, originHomeId: String, originOrderedItemIds: List<String>?) -> Unit)? = null,
    private val firstSectionOf: (homeId: String) -> String? = { null },
) {
    /** The tile currently held, or null. */
    var item by mutableStateOf<DashboardGridItemEntity?>(null)
        private set

    /** Id of the Home the user is currently looking at. The host keeps this in sync with its pager. */
    var hoverHomeId by mutableStateOf<String?>(null)

    /** Id of the Section the pointer is currently hovering over (on the same Home). */
    var hoverSectionId by mutableStateOf<String?>(null)

    /**
     * Insertion position in the hovered section's item list excluding the
     * dragged item, computed by the hovered page's probe. Null = append.
     * Not cleared by finish() (endDrag reads origin state after it); cleared
     * on begin/cancel and when the hover home changes under a settled edge.
     */
    internal var dropIndex by mutableStateOf<Int?>(null)

    /**
     * Section [dropIndex] was computed against, written by the probe
     * alongside dropIndex (null when no section was indexed). finish()
     * trusts index+section only as a pair: an index computed for one
     * section must never transfer to another.
     */
    internal var dropSectionId by mutableStateOf<String?>(null)

    /** Optimistic origin-band order from the last successful swap probe this drag. */
    internal var originOrderedIds by mutableStateOf<List<String>?>(null)

    /** True while a host-driven page switch animation is still running. */
    internal var homeSwitchInFlight by mutableStateOf(false)

    /** Host hook to abort an in-flight page switch; invoked from cancel(). */
    var cancelPageSwitch: (() -> Unit)? = null

    internal val hasCommitDragDrop: Boolean get() = commitDragDrop != null

    /** Finger position and dragged-tile centre, both in window pixels. */
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var tileCenter by mutableStateOf(Offset.Zero)
        private set
    var tileSize by mutableStateOf(IntSize.Zero)
        private set
    var ghost by mutableStateOf<(@Composable () -> Unit)?>(null)
        private set

    /** True for a moment after a cross-home release, while the ghost folds away. */
    var dropping by mutableStateOf(false)
        private set

    /** Incremented on every pickup; lets the overlay restart per-drag animations. */
    var dragSession by mutableIntStateOf(0)
        private set

    /** Incremented on every cancel; cells watch it to revert local drag state. */
    var cancelEpoch by mutableIntStateOf(0)
        private set

    fun cancel() {
        cancelPageSwitch?.invoke()
        item = null
        ghost = null
        dropping = false
        hoverHomeId = null
        hoverSectionId = null
        dropIndex = null
        dropSectionId = null
        originOrderedIds = null
        homeSwitchInFlight = false
        cancelEpoch++
        // An overturned edge switch may have left the overlay's cooldown
        // delay cancelled before it cleared these; a stale pageBusy would
        // block every swap probe of the next drag.
        edge = 0
        dwell = 0f
        pageBusy = false
    }

    // Owned by HomeDragOverlay.
    /** -1 left, 0 none, 1 right. */
    var edge by mutableIntStateOf(0)
    var dwell by mutableFloatStateOf(0f)
    var pageBusy by mutableStateOf(false)

    val isDragging: Boolean get() = item != null
    val isOverOtherHome: Boolean
        get() {
            val current = item ?: return false
            val hover = hoverHomeId ?: return false
            return hover != current.homeId
        }

    fun canSwitch(delta: Int): Boolean = canSwitchHome(delta)
    fun requestSwitch(delta: Int) = switchHome(delta)
    fun titleFor(homeId: String): String? = titleOf(homeId)
    fun targetTitleFor(delta: Int): String? = targetTitleOf(delta)

    internal fun targetIdFor(delta: Int): String? = targetIdOf(delta)

    fun sectionHomeFor(sectionId: String): String? = sectionHomeOf(sectionId)

    fun sectionTitleFor(sectionId: String): String? = sectionTitleOf(sectionId)

    internal fun begin(
        item: DashboardGridItemEntity,
        size: IntSize,
        pointer: Offset,
        tileCenter: Offset,
        ghost: @Composable () -> Unit,
    ) {
        this.item = item
        this.tileSize = size
        this.pointer = pointer
        this.tileCenter = tileCenter
        this.ghost = ghost
        this.dropping = false
        this.edge = 0
        this.dwell = 0f
        this.pageBusy = false
        this.dropIndex = null
        this.dropSectionId = null
        this.originOrderedIds = null
        this.homeSwitchInFlight = false
        // The grab always happens on the tile's own Home; never inherit a
        // stale other-home hover from the previous drag's settled page.
        this.hoverHomeId = item.homeId
        this.hoverSectionId = item.sectionId
        this.dragSession++
    }

    internal fun move(pointer: Offset, tileCenter: Offset) {
        this.pointer = pointer
        this.tileCenter = tileCenter
    }

    /** Ends the drag. Returns true when the tile was dropped on a different Home or Section. */
    internal fun finish(itemId: String): Boolean {
        val held = item ?: return false
        if (held.id != itemId) return false
        val targetHome = hoverHomeId
        val targetSection = hoverSectionId
        val crossedHome = targetHome != null && targetHome != held.homeId
        // A hovered section wins over the bare home: the section repository
        // path resolves the section's own home, so cross-home drops land in
        // the exact section the finger is over instead of a general bucket.
        // The section must belong to the effective target home: hover is
        // sticky and section probes pause at screen edges, so an origin-home
        // section can still be recorded after a page switch. Dropping into
        // it would silently cancel the cross-home move. An unknown section
        // (deleted mid-drag, so the host no longer maps it) must not pass
        // either: dropOnSection would no-op in the repository while the UI
        // already hid the tile as transferred. Fall back to the home instead.
        val effectiveHome = targetHome ?: held.homeId
        val sectionHome = targetSection?.let { sectionHomeOf(it) }
        val crossedSection = isValidSectionDrop(sectionHome, effectiveHome, targetSection, held.sectionId)
        // The probe's section+index pair is preferred verbatim when valid:
        // it is fresher than the sticky hover section and the index was
        // computed against exactly that section. When it is invalid/absent,
        // fall back to the logic below but with a null index — an index
        // computed for another section must not transfer.
        val probeSec = dropSectionId
        val probeValid = isValidSectionDrop(
            probeSec?.let { sectionHomeOf(it) }, effectiveHome, probeSec, held.sectionId,
        )
        val sectionCrossed = crossedSection || probeValid
        item = null
        edge = 0
        dwell = 0f
        pageBusy = false
        homeSwitchInFlight = false
        hoverSectionId = null
        // dropIndex/originOrderedIds deliberately not cleared here: endDrag
        // captures them before finish() to decide whether the commit above
        // already carried the optimistic origin order.
        when {
            commitDragDrop != null && sectionCrossed -> {
                dropping = true
                if (probeValid) {
                    commitDragDrop(held.id, effectiveHome, probeSec, dropIndex, held.homeId, originOrderedIds)
                } else {
                    commitDragDrop(held.id, effectiveHome, targetSection, null, held.homeId, originOrderedIds)
                }
            }
            commitDragDrop != null && crossedHome -> {
                dropping = true
                // No valid probe section: name the target home's first
                // section explicitly (a null section would fall back to
                // General, which may not be first) — with a null index,
                // since any probed index belonged to another section.
                val firstSec = firstSectionOf(targetHome!!)
                if (firstSec != null) {
                    commitDragDrop(held.id, targetHome!!, firstSec, null, held.homeId, originOrderedIds)
                } else {
                    commitDragDrop(held.id, targetHome!!, null, null, held.homeId, originOrderedIds)
                }
            }
            commitDragDrop != null && originOrderedIds != null -> {
                // Same-home reorder with no section crossing (a valid
                // cross-section took the sectionCrossed branch above).
                val sameHomeSection = if (probeValid) {
                    probeSec
                } else {
                    targetSection?.takeIf {
                        isValidSectionDrop(sectionHomeOf(it), held.homeId, it, held.sectionId)
                    } ?: held.sectionId
                }
                commitDragDrop(
                    held.id, held.homeId, sameHomeSection,
                    if (probeValid) dropIndex else null,
                    held.homeId, originOrderedIds,
                )
                ghost = null
            }
            sectionCrossed -> {
                dropping = true
                dropOnSection(held.id, if (probeValid) probeSec!! else targetSection!!)
            }
            crossedHome -> {
                dropping = true
                dropOnHome(held.id, targetHome!!)
            }
            else -> {
                ghost = null
            }
        }
        return crossedHome || sectionCrossed
    }

    internal fun clearGhost() {
        dropping = false
        if (item == null) ghost = null
    }
}

@Composable
fun rememberHomeDragCoordinator(
    canSwitchHome: (delta: Int) -> Boolean,
    onSwitchHome: (delta: Int) -> Unit,
    onDropOnHome: (itemId: String, targetHomeId: String) -> Unit,
    onDropOnSection: (itemId: String, targetSectionId: String) -> Unit = { _, _ -> },
    homeTitle: (homeId: String) -> String?,
    targetHomeTitle: (delta: Int) -> String? = { null },
    targetHomeId: (delta: Int) -> String? = { null },
    sectionHome: (sectionId: String) -> String? = { null },
    sectionTitle: (sectionId: String) -> String? = { null },
    onCommitDragDrop: ((itemId: String, targetHomeId: String, targetSectionId: String?, targetIndex: Int?, originHomeId: String, originOrderedItemIds: List<String>?) -> Unit)? = null,
    onCancelPageSwitch: (() -> Unit)? = null,
    firstSectionOf: ((String) -> String?)? = null,
): HomeDragCoordinator {
    val canSwitch by rememberUpdatedState(canSwitchHome)
    val switch by rememberUpdatedState(onSwitchHome)
    val drop by rememberUpdatedState(onDropOnHome)
    val dropSec by rememberUpdatedState(onDropOnSection)
    val title by rememberUpdatedState(homeTitle)
    val targetTitle by rememberUpdatedState(targetHomeTitle)
    val targetId by rememberUpdatedState(targetHomeId)
    val secHome by rememberUpdatedState(sectionHome)
    val secTitle by rememberUpdatedState(sectionTitle)
    val commit by rememberUpdatedState(onCommitDragDrop)
    val cancelSwitch by rememberUpdatedState(onCancelPageSwitch)
    val firstSec by rememberUpdatedState(firstSectionOf)
    val hasCommit = onCommitDragDrop != null
    return remember(hasCommit) {
        HomeDragCoordinator(
            canSwitchHome = { canSwitch(it) },
            switchHome = { switch(it) },
            dropOnHome = { id, home -> drop(id, home) },
            dropOnSection = { id, sec -> dropSec(id, sec) },
            titleOf = { title(it) },
            targetTitleOf = { targetTitle(it) },
            targetIdOf = { targetId(it) },
            sectionHomeOf = { secHome(it) },
            sectionTitleOf = { secTitle(it) },
            commitDragDrop = if (hasCommit) {
                { id, home, sec, idx, origin, order -> commit?.invoke(id, home, sec, idx, origin, order) }
            } else {
                null
            },
            firstSectionOf = { homeId -> firstSec?.invoke(homeId) },
        ).also { it.cancelPageSwitch = { cancelSwitch?.invoke() } }
    }
}

/**
 * Draws the held tile above everything, the edge cues and the "Move to …" hint.
 * Put it as the last child of the box that contains the pager. It never intercepts touches.
 */
@Composable
fun HomeDragOverlay(
    coordinator: HomeDragCoordinator,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val vibration = LocalVibrationManager.current
    // Back mid-drag cancels the drag (cells revert via the coordinator's
    // cancel epoch) instead of leaving the dashboard with a held tile.
    BackHandler(enabled = coordinator.isDragging) { coordinator.cancel() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Edge zone is measured from the POINTER: grabbing a tile left of its
    // centre must not make the zone unreachable (tile-centre based dwell
    // needed the centre inside 30dp, past the last column's centre).
    val zonePx = with(density) { EdgeEnterZoneDp.dp.toPx() }
    val hysteresisPx = with(density) { EdgeHysteresisDp.dp.toPx() }

    // Edge dwell: pointer rests in the zone, ring fills, page switches.
    // Parking at the edge loops leg by leg (wait for the host switch to
    // settle, re-dwell), never traversing past the first/last home.
    LaunchedEffect(coordinator.isDragging, size) {
        if (!coordinator.isDragging || size.width == 0) return@LaunchedEffect
        var previousDir = 0
        // Hysteresis state advances in map(), i.e. once per collected sample
        // in the collector coroutine — never inside snapshotFlow's block,
        // which the snapshot system may execute outside that sequencing.
        snapshotFlow { coordinator.pointer.x - origin.x }
            .distinctUntilChanged()
            .map { pointerX ->
                val dir = edgeDirForPointer(
                    pointerX = pointerX,
                    widthPx = size.width,
                    enterZonePx = zonePx,
                    hysteresisPx = hysteresisPx,
                    previousDir = previousDir,
                )
                previousDir = dir
                dir
            }
            .distinctUntilChanged()
            .collectLatest { dir ->
            coordinator.edge = dir
            coordinator.dwell = 0f
            if (dir == 0) return@collectLatest
            if (!coordinator.canSwitch(dir)) return@collectLatest
            val legDir = dir
            while (true) {
                coordinator.dwell = 0f
                vibration?.vibrateTick()
                animate(0f, 1f, animationSpec = tween(EdgeDwellMillis, easing = LinearEasing)) { v, _ ->
                    coordinator.dwell = v
                }
                // Re-validate before switching: the finger may have left the zone
                // (fast pass across the edge) in the same frame the dwell completed.
                if (!coordinator.isDragging || coordinator.edge != legDir) return@collectLatest
                val stillInZone = edgeDirForPointer(
                    pointerX = coordinator.pointer.x - origin.x,
                    widthPx = size.width,
                    enterZonePx = zonePx,
                    hysteresisPx = hysteresisPx,
                    previousDir = legDir,
                ) == legDir
                if (!stillInZone) return@collectLatest
                if (!coordinator.canSwitch(legDir)) return@collectLatest
                vibration?.vibrateClick()
                // Optimistic hover sync: finish() must see the destination
                // home even when the finger lifts during the page animation.
                // The origin home's sticky section/index must not leak into it.
                coordinator.targetIdFor(legDir)?.let { coordinator.hoverHomeId = it }
                coordinator.hoverSectionId = null
                coordinator.dropIndex = null
                coordinator.dropSectionId = null
                coordinator.pageBusy = true
                try {
                    coordinator.requestSwitch(legDir)
                    coordinator.dwell = 0f
                } finally {
                    // collectLatest cancels this block on zone exit / lift;
                    // pageBusy must still clear or every later swap probe
                    // of this drag is silently blocked.
                    coordinator.pageBusy = false
                }
                // Wait for the host switch animation (cancellable via
                // coordinator.cancelPageSwitch), then re-dwell for the next
                // leg only if the pointer is still parked in the zone.
                withTimeoutOrNull(1200L) {
                    snapshotFlow { coordinator.homeSwitchInFlight }.first { !it }
                }
                delay(60)
                if (!coordinator.isDragging || coordinator.edge != legDir) return@collectLatest
                val parkedDir = edgeDirForPointer(
                    pointerX = coordinator.pointer.x - origin.x,
                    widthPx = size.width,
                    enterZonePx = zonePx,
                    hysteresisPx = hysteresisPx,
                    previousDir = legDir,
                )
                if (parkedDir != legDir || !coordinator.canSwitch(parkedDir)) return@collectLatest
                coordinator.dwell = 0f
            }
        }
    }

    // Ghost physics: ONE 2D animatable springs toward the tile centre, so X
    // and Y share a single coherent velocity, and the held tile trails the
    // finger slightly. Retargets launch into the composition-lived
    // ghostScope and are never cancelled by the collector: each animateTo
    // supersedes its predecessor via Animatable's mutator mutex and starts
    // from the current velocity, so fast moves keep their momentum instead
    // of restarting from rest. (collectLatest must NOT wrap this — it
    // cancels the in-flight spring on every pointer move and the ghost
    // crawls.) Keyed by drag session + that session's item id, captured at
    // pickup: a new grab starts exactly on the tile (never springing in
    // from the previous drop point), while a cross-home drop (item null,
    // `dropping` true) keeps the SAME animatable, so the ghost springs on
    // to the release point while it fades instead of teleporting.
    // Performance mode swaps the spring for a snap: glued to the finger.
    val performanceMode = LocalPerformanceMode.current
    val ghostItemId = remember(coordinator.dragSession) { coordinator.item?.id }
    val ghostAnim = remember(ghostItemId, coordinator.dragSession) {
        Animatable(coordinator.tileCenter, Offset.VectorConverter, Offset.VisibilityThreshold)
    }
    // Pickup fade-in: keyed by drag session and started at 0 on pickup, so
    // the held tile fades/scales in instead of being composed already at 1
    // (animateFloatAsState starts at its target on first composition).
    // Separate from ghostAnim: the 0.9/1000 position spring and its velocity
    // continuity are untouched.
    val ghostPresentAnim = remember(coordinator.dragSession) { Animatable(0f) }
    LaunchedEffect(coordinator.dragSession, coordinator.dropping) {
        if (coordinator.dropping) {
            ghostPresentAnim.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        } else if (coordinator.item != null) {
            ghostPresentAnim.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
    }
    val ghostScope = rememberCoroutineScope()
    LaunchedEffect(ghostItemId, coordinator.dragSession, performanceMode) {
        val spec: AnimationSpec<Offset> = if (performanceMode) {
            snap()
        } else {
            spring(0.9f, 1000f, Offset.VisibilityThreshold)
        }
        snapshotFlow { coordinator.tileCenter }.collect { center ->
            if (coordinator.item == null && !coordinator.dropping) return@collect
            ghostScope.launch { ghostAnim.animateTo(center, spec) }
        }
    }
    // Lean derived from the ghost spring's own velocity: tips into fast
    // moves, and settles to 0 as the spring settles when the finger stops —
    // no separate sampler and no decay loop fighting it. Driven per
    // animation frame off the ghost value; smoothed by its own spring.
    val tiltAnim = remember(ghostItemId, coordinator.dragSession) { Animatable(0f) }
    LaunchedEffect(ghostItemId, coordinator.dragSession, performanceMode) {
        var lastTiltTarget = Float.NaN
        snapshotFlow { ghostAnim.value }.collect {
            val target = if (performanceMode || !coordinator.isDragging) {
                0f
            } else {
                // Divisor rescaled for the stiffer follow spring (320 -> 1000
                // stiffness raises peak velocity ~1.8x); clamp unchanged.
                (ghostAnim.velocity.x * 0.0022f).coerceIn(-7f, 7f)
            }
            if (lastTiltTarget.isNaN() || kotlin.math.abs(target - lastTiltTarget) > 0.02f) {
                lastTiltTarget = target
                ghostScope.launch { tiltAnim.animateTo(target, effectsSpring()) }
            }
        }
    }

    LaunchedEffect(coordinator.dropping) {
        if (coordinator.dropping) {
            delay(260)
            coordinator.clearGhost()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin = it.positionInWindow()
                size = it.size
            },
    ) {
        EdgeCue(dir = -1, coordinator = coordinator)
        EdgeCue(dir = 1, coordinator = coordinator)

        // The held tile
        val ghost = coordinator.ghost
        val held = coordinator.item
        if (ghost != null && (held != null || coordinator.dropping)) {
            val present = ghostPresentAnim.value
            val edgeActive = coordinator.edge != 0 && coordinator.canSwitch(coordinator.edge)
            val lifted by animateFloatAsState(
                targetValue = if (edgeActive) 0.94f else 1.04f,
                animationSpec = spatialSpring(),
                label = "ghostLift",
            )
            val w = coordinator.tileSize.width
            val h = coordinator.tileSize.height
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (ghostAnim.value.x - origin.x - w / 2f).roundToInt(),
                            (ghostAnim.value.y - origin.y - h / 2f).roundToInt(),
                        )
                    }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .graphicsLayer {
                        val s = lifted * (0.82f + 0.18f * present)
                        scaleX = s
                        scaleY = s
                        rotationZ = tiltAnim.value * present
                        alpha = present
                        shadowElevation = 14.dp.toPx() * present
                        shape = TileShape
                        clip = false
                    },
            ) {
                // Solid (non-glass) ghost: liquid glass re-renders every
                // frame under the finger and costs the most while dragging.
                CompositionLocalProvider(LocalLiquidGlassEnabled provides false) { ghost() }
            }

        }
    }
}

@Composable
private fun BoxScope.EdgeCue(dir: Int, coordinator: HomeDragCoordinator) {
    val performanceMode = LocalPerformanceMode.current
    val canSwitch = coordinator.canSwitch(dir)
    val active = coordinator.isDragging && coordinator.edge == dir
    // Springs in only while crossing the active boundary; at rest it sits
    // on the settled endpoint, so an idle cue costs no frames.
    val enter by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (performanceMode) snap() else spatialSpring(),
        label = "edgeCueEnter",
    )
    if (enter <= 0.01f && !active) return

    // Dwell resets to 0 on every switch leg, so glow and chevron travel
    // restart for each home instead of staying pegged at full.
    val dwell = if (active && canSwitch) coordinator.dwell.coerceIn(0f, 1f) else 0f
    val blocked = active && !canSwitch
    val enterC = enter.coerceIn(0f, 1f)
    val colorScheme = MaterialTheme.colorScheme
    val primary = colorScheme.primary
    val sign = dir.toFloat()

    val glowLevel = when {
        blocked -> 0.09f
        performanceMode -> 0.16f + 0.20f * dwell
        else -> 0.13f + 0.37f * dwell
    }
    val glowAlpha = enterC * glowLevel
    val chevronAlpha = enterC * if (blocked) 0.35f else 0.55f + 0.45f * dwell
    val chevronScale = (0.8f + 0.2f * enter) * (1f + 0.06f * dwell)
    // Starts a few dp inward, springs out to the edge on activation, then
    // creeps further outward as dwell fills. Outward is toward `dir`.
    val mainShiftDp = sign * (dwell * 5f - (1f - enterC) * 4f)
    val trailShiftDp = sign * (dwell * 3f - (1f - enterC) * 4f - 12f)
    val trailAlpha = if (blocked) 0f else enterC * ((dwell - 0.25f) / 0.75f).coerceIn(0f, 1f)
    val chevronTint = if (blocked) colorScheme.onSurfaceVariant else primary
    val chevron = if (dir < 0) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight

    // Horizontal gradient fades from the edge into the screen (reversed on
    // the right). Perf mode skips the brush for a flat alpha strip.
    val glowModifier = if (performanceMode) {
        Modifier.background(primary.copy(alpha = glowAlpha))
    } else {
        val edgeColor = primary.copy(alpha = glowAlpha)
        val midColor = primary.copy(alpha = glowAlpha * 0.4f)
        Modifier.background(
            Brush.horizontalGradient(
                if (dir < 0) listOf(edgeColor, midColor, Color.Transparent)
                else listOf(Color.Transparent, midColor, edgeColor),
            ),
        )
    }

    Box(
        modifier = Modifier
            .align(if (dir < 0) Alignment.CenterStart else Alignment.CenterEnd)
            .width(32.dp)
            .fillMaxHeight()
            .then(glowModifier)
            .clearAndSetSemantics { },
    ) {
        if (!performanceMode && trailAlpha > 0.001f) {
            Icon(
                imageVector = chevron,
                contentDescription = null,
                tint = chevronTint,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = trailShiftDp.dp)
                    .graphicsLayer {
                        alpha = trailAlpha
                        val s = chevronScale * 0.85f
                        scaleX = s
                        scaleY = s
                    }
                    .size(20.dp),
            )
        }
        Icon(
            imageVector = chevron,
            contentDescription = null,
            tint = chevronTint,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = mainShiftDp.dp)
                .graphicsLayer {
                    alpha = chevronAlpha
                    scaleX = chevronScale
                    scaleY = chevronScale
                }
                .size(26.dp),
        )
    }
}

@Composable
private fun formatClock(millis: Long): String {
    val total = (millis / 1000L).coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) stringResource(R.string.st_Grid_ClockHms, h, m, s)
        else stringResource(R.string.st_Grid_ClockMs, m, s)
}

@Composable
private fun rememberFlashlightOn(enabled: Boolean): Boolean {
    if (!enabled) return false
    val flashlightRepo = com.frerox.toolz.MainActivity.LocalFlashlightRepository.current
    val isOn by flashlightRepo?.isOn?.collectAsState(false) ?: remember { mutableStateOf(false) }
    return isOn
}

@Composable
private fun rememberToolLiveStatus(tool: ToolItem, data: DashboardWidgetData): String? {
    val isFlashlightOn = rememberFlashlightOn(tool.route == Screen.Flashlight.route)
    return when (tool.route) {
        Screen.Timer.route -> if (data.timerState.isRunning) formatClock(data.timerState.remainingTime) else null
        Screen.Pomodoro.route -> if (data.pomodoroState.isRunning) formatClock(data.pomodoroState.remainingTime) else null
        Screen.Stopwatch.route -> if (data.stopwatchState.isRunning) formatClock(data.stopwatchState.elapsedTime) else null
        Screen.VoiceRecorder.route -> if (data.recordingState.isRecording) stringResource(R.string.st_VoiceRecorderScreen_r1e3) else null
        Screen.Flashlight.route -> if (isFlashlightOn) stringResource(R.string.st_Grid_On) else null
        else -> if (tool.route.startsWith("music_player") && data.musicState.isPlaying) {
            data.musicState.currentTrack?.title ?: stringResource(R.string.st_Grid_Playing)
        } else null
    }
}

@Composable
private fun DashboardWidgetContent(
    refId: String,
    spanY: Int,
    data: DashboardWidgetData,
    onNavigate: (String) -> Unit,
    isEditMode: Boolean = false,
) {
    when (refId) {
        DashboardWidgetRef.STATS -> StatsRow(data.stats, onNavigate, isEditMode)
        DashboardWidgetRef.FEATURED -> FeaturedForYouSection(
            suggestions = data.featuredSuggestions,
            showReasons = data.showFeaturedReasons,
            compact = spanY == 1,
            onNavigate = onNavigate,
        )
        DashboardWidgetRef.RECENT_TOOLS -> {
            // Resolved emptiness, matching RecentSection: raw routes that no
            // longer resolve to a live tool must hide the widget too.
            val availableRoutes = remember(data.categories) {
                data.categories.asSequence().flatMap { it.items }.map { it.route }.toSet()
            }
            val hasVisibleRecentTools = remember(data.recentTools, availableRoutes) {
                hasVisibleRecentTool(data.recentTools, availableRoutes)
            }
            if (hasVisibleRecentTools) {
                RecentSection(
                    recentTools = data.recentTools,
                    categories = data.categories,
                    onNavigate = onNavigate,
                    rows = data.recentToolsRows,
                    showHeader = false,
                    showToolLabels = data.showToolLabels,
                )
            } else if (isEditMode) {
                EmptyDashboardWidgetGhost(
                    title = stringResource(R.string.st_Grid_RecentlyUsed),
                    icon = Icons.Rounded.History,
                    height = (56 * data.recentToolsRows.coerceIn(1, 4)).dp,
                )
            }
        }
        DashboardWidgetRef.QUICK_NOTES -> {
            if (data.notes.isNotEmpty()) {
                NotesSection(data.notes, onNavigate, data.musicViewModel, data.pdfViewModel)
            } else if (isEditMode) {
                EmptyDashboardWidgetGhost(
                    title = stringResource(R.string.st_Grid_WidgetQuickNotes),
                    icon = Icons.Rounded.StickyNote2,
                    height = (60 * spanY.coerceIn(1, 2)).dp,
                )
            }
        }
        else -> {}
    }
}

/**
 * Edit-mode-only placeholder for a hide-when-empty widget with no data.
 * Normal view filters these widgets out entirely (see
 * [visibleDashboardGridItems]); while editing, the ghost keeps the widget
 * tappable/draggable so its options sheet stays reachable.
 */
@Composable
private fun EmptyDashboardWidgetGhost(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    height: Dp,
) {
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth().height(height),
        shape = DashShape.Tile,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Unified section label: ALL CAPS, labelLarge, black weight, 1.4sp tracking. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardSectionHeader(
    title: String,
    count: Int? = null,
    isEnabled: Boolean = true,
    isCollapsed: Boolean = false,
    isEditMode: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    onToggleCollapse: (() -> Unit)? = null,
    onToggleEnabled: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val vibrationManager = LocalVibrationManager.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                when {
                    onLongPress != null -> Modifier.combinedClickable(
                        onClick = {
                            vibrationManager?.vibrateTick()
                            if (!isEditMode) onToggleCollapse?.invoke()
                        },
                        onLongClick = {
                            vibrationManager?.vibrateLongClick()
                            onLongPress()
                        },
                    )
                    onToggleCollapse != null && !isEditMode -> Modifier.clickable {
                        vibrationManager?.vibrateTick()
                        onToggleCollapse()
                    }
                    else -> Modifier
                }
            )
            .padding(top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            val titleAlpha by animateFloatAsState(
                targetValue = when {
                    !isEnabled -> 0.45f
                    isCollapsed -> 0.72f
                    else -> 1f
                },
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "sectionTitleAlpha",
            )
            // Brush keyed without the animating alpha (recreating a Brush per
            // alpha tick was waste); overall alpha is applied in the draw
            // phase via graphicsLayer below.
            val titleBrush = remember(cs.onSurface, cs.primary, cs.secondary, cs.onSurfaceVariant, isEnabled) {
                if (isEnabled) {
                    val c0 = androidx.compose.ui.graphics.lerp(cs.onSurface, cs.primary, 0.72f)
                    val c1 = androidx.compose.ui.graphics.lerp(cs.onSurface, cs.secondary, 0.55f)
                    val c2 = cs.secondary
                    Brush.horizontalGradient(
                        colors = listOf(
                            c0,
                            c1.copy(alpha = 0.85f),
                            c2.copy(alpha = 0.36f),
                        ),
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(
                            cs.onSurfaceVariant,
                            cs.onSurfaceVariant.copy(alpha = 0.45f),
                        ),
                    )
                }
            }
            Text(
                text = title.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = MaterialTheme.typography.titleMedium.fontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.4.sp,
                    brush = titleBrush,
                ),
                modifier = Modifier.graphicsLayer { alpha = titleAlpha },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(
                visible = !isEnabled && isEditMode,
                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180)) +
                    shrinkHorizontally(tween(180, easing = FastOutSlowInEasing)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.st_Grid_Hidden),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.error.copy(alpha = 0.85f),
                    )
                }
            }
        }

        // Fixed 30dp trailing slot: chevron (non-edit) and edit controls
        // crossfade inside it, so the header row height never jumps when
        // edit mode toggles. Rotation hoisted so it survives the crossfade.
        val chevronRotation by animateFloatAsState(
            targetValue = if (isCollapsed) -90f else 0f,
            animationSpec = DashMotion.spatial(),
            label = "secChevron",
        )
        Box(
            modifier = Modifier.height(30.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Crossfade(
                targetState = isEditMode,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "sectionHeaderChrome",
            ) { edit ->
                if (edit) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(180)) +
                            shrinkHorizontally(tween(180, easing = FastOutSlowInEasing)),
                    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onMoveUp != null) {
                    ExpressiveIconButton(onClick = onMoveUp, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = stringResource(R.string.st_Grid_MoveSectionUp),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onMoveDown != null) {
                    ExpressiveIconButton(onClick = onMoveDown, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = stringResource(R.string.st_Grid_MoveSectionDown),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onToggleEnabled != null) {
                    ExpressiveIconButton(onClick = onToggleEnabled, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (isEnabled) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = stringResource(if (isEnabled) R.string.st_Grid_HideSection else R.string.st_Grid_ShowSection),
                            tint = if (isEnabled) cs.onSurfaceVariant else cs.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onRename != null) {
                    ExpressiveIconButton(onClick = onRename, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.st_Grid_RenameSection),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (onDelete != null) {
                    ExpressiveIconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.st_Grid_DeleteSection),
                            tint = cs.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
                    }
                } else if (onToggleCollapse != null) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(if (isCollapsed) R.string.st_TodoScreen_y5z6 else R.string.st_TodoScreen_w3x4),
                        tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderText(text: String, modifier: Modifier = Modifier) {
    DashboardSectionHeader(title = text, modifier = modifier)
}

/** 32dp touch target, 22dp visual. */
@Composable
private fun RemoveBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        ExpressiveSurface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shadowElevation = 3.dp,
            modifier = Modifier.size(22.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Remove, stringResource(R.string.st_Grid_Remove), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun LiveDot(color: Color, modifier: Modifier = Modifier) {
    val performanceMode = LocalPerformanceMode.current
    val alpha = if (performanceMode || rememberReducedMotionEnabled()) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "liveDot")
        val pulse by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "liveDotAlpha",
        )
        pulse
    }
    Box(
        modifier = modifier
            .size(8.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Container used by tool and action tiles: liquid glass when enabled, solid tonal surface otherwise.
 * Elevation is applied by the cell (graphicsLayer) so it works identically in both modes.
 */
@Composable
private fun TileSurface(
    shape: Shape,
    glassTint: Color,
    containerColor: Color,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val glassEnabled = LocalLiquidGlassEnabled.current
    if (glassEnabled) {
        GlassCard(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
            shape = shape,
            tint = glassTint,
        ) {
            Box(modifier = Modifier.fillMaxSize()) { content() }
        }
    } else {
        ExpressiveSurface(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                ),
            shape = shape,
            color = containerColor,
        ) {
            Box(modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Edit top bar
//
//  Appears by morphing: a small round chip grows sideways into the full bar while its corner
//  radius eases from fully round to the card radius. The pencil in the chip hands over to the
//  real controls, which fade in once the bar is mostly open. Pass visible = isEditMode and keep
//  it composed to get the reverse morph on exit.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun HomeEditTopBar(
    homeTitle: String,
    onAddClick: () -> Unit,
    onManageHomesClick: () -> Unit,
    onActionsClick: () -> Unit,
    onDoneClick: () -> Unit,
    visible: Boolean = true,
) {
    val glassEnabled = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val progress = remember { Animatable(0f) }
    // Exit completion tracked as state (flips once) so composition never
    // reads progress.value outside graphicsLayer/layout.
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) gone = false
        progress.animateTo(
            targetValue = if (visible) 1f else 0f,
            animationSpec = if (performanceMode || reducedMotion) snap()
            else spring(dampingRatio = 1f, stiffness = 240f),
        )
        if (!visible) gone = true
    }
    if (gone) return

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = ((progress.value - 0.4f) / 0.45f).coerceIn(0f, 1f) }
                // Semantics gated on the visible flag (not progress reads in
                // composition); progress is read in graphicsLayer/layout only.
                .then(if (!visible) Modifier.clearAndSetSemantics { } else Modifier)
                .padding(start = 18.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = homeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.st_Grid_HoldToMove),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ToolzTonalExpressiveIconButton(onClick = onAddClick, enabled = visible) {
                Icon(Icons.Rounded.Add, stringResource(R.string.st_Grid_AddToHome), modifier = Modifier.size(20.dp))
            }
            ExpressiveIconButton(onClick = onManageHomesClick, enabled = visible) {
                Icon(Icons.Rounded.ViewCarousel, stringResource(R.string.st_Grid_ManageHomes), modifier = Modifier.size(20.dp))
            }
            ExpressiveIconButton(onClick = onActionsClick, enabled = visible) {
                Icon(Icons.Rounded.Tune, stringResource(R.string.st_Grid_CustomizeControlBar), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            com.frerox.toolz.ui.components.ToolzExpressiveButton(
                onClick = onDoneClick,
                enabled = visible,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.lw_done), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DashSpace.Xl, vertical = DashSpace.S)
            .graphicsLayer {
                val p = progress.value
                translationY = -12.dp.toPx() * (1f - p)
                alpha = (p * 3f).coerceIn(0f, 1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                // Outer: clip + shadow follow the animated size reported by the layout below.
                .graphicsLayer {
                    val p = progress.value
                    val round = size.height / 2f
                    val radius = round + (TileCorner.toPx() - round) * p
                    shadowElevation = if (glassEnabled) 0f else 6.dp.toPx() * p
                    shape = RoundedCornerShape(radius)
                    clip = true
                }
                // Inner: measure at full width, report a narrower box, keep the content centred.
                .layout { measurable, constraints ->
                    val full = measurable.measure(constraints)
                    val collapsed = full.height
                    val p = progress.value
                    val w = (collapsed + (full.width - collapsed) * p)
                        .roundToInt()
                        .coerceIn(minOf(collapsed, full.width), full.width)
                    layout(w, full.height) { full.place((w - full.width) / 2, 0) }
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (glassEnabled) {
                    GlassCard(modifier = Modifier.fillMaxWidth(), shape = DashShape.Card) { content() }
                } else {
                    ExpressiveSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = DashShape.Card,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) { content() }
                }
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { alpha = (1f - progress.value / 0.5f).coerceIn(0f, 1f) },
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Home page
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeGridPage(
    home: DashboardHomeEntity,
    items: List<DashboardGridItemEntity>,
    allTools: List<ToolItem>,
    customActions: List<CustomActionEntity>,
    featuredSuggestions: List<FeaturedSuggestion>,
    showFeaturedReasons: Boolean,
    stats: DashboardStats,
    recentTools: List<String>,
    recentToolsRows: Int,
    notes: List<Note>,
    categories: List<ToolCategory>,
    userName: String,
    offlineState: com.frerox.toolz.util.OfflineState,
    newsUnread: Int,
    timerState: TimerState,
    stopwatchState: StopwatchState = StopwatchState(),
    pomodoroState: PomodoroState = PomodoroState(),
    recordingState: RecordingState = RecordingState(),
    musicState: MusicUiState,
    musicViewModel: MusicPlayerViewModel,
    pdfViewModel: PdfViewModel,
    isEditMode: Boolean,
    gridColumns: Int,
    showToolLabels: Boolean = false,
    onEnterEditMode: () -> Unit,
    onNavigate: (String) -> Unit,
    onExecuteAction: (CustomActionEntity) -> Unit,
    onResizeItem: (itemId: String, spanX: Int, spanY: Int) -> Unit,
    onSwapItems: (firstId: String, secondId: String) -> Unit,
    onReorderItems: (homeId: String, orderedIds: List<String>) -> Unit = { _, _ -> },
    onMoveItemToSection: (itemId: String, targetSectionId: String) -> Unit = { _, _ -> },
    onAddItem: (sectionId: String?) -> Unit = {},
    onRemoveItem: (itemId: String) -> Unit,
    onInspectItem: (DashboardGridItemEntity) -> Unit,
    pinnedTools: Set<String> = emptySet(),
    onTogglePin: (String) -> Unit = {},
    dragCoordinator: HomeDragCoordinator? = null,
    onToggleOffline: (Boolean) -> Unit,
    onTogglePerformance: (Boolean) -> Unit,
    onNewsClick: (() -> Unit)?,
    sections: List<com.frerox.toolz.data.dashboard.DashboardSectionEntity> = emptyList(),
    onToggleSectionEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onToggleSectionCollapsed: (String, Boolean) -> Unit = { _, _ -> },
    onRenameSection: (String, String) -> Unit = { _, _ -> },
    onDeleteSection: (com.frerox.toolz.data.dashboard.DashboardSectionEntity, Int) -> Unit = { _, _ -> },
    onCreateSection: (String) -> Unit = {},
    onReorderSections: (List<String>) -> Unit = {},
    topChrome: (@Composable () -> Unit)? = null,
    onCreateActionFromTool: ((String) -> Unit)? = null,
    onPinActionToHome: ((String) -> Unit)? = null,
) {
    val performanceMode = LocalPerformanceMode.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val vibrationManager = LocalVibrationManager.current
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val toolsByRoute = remember(allTools) { allTools.associateBy { it.route } }
    val actionsById = remember(customActions) { customActions.associateBy { it.id } }
    // Keyed by home: pager pages are indexed, so a deleted/reordered home
    // reuses this composition slot for a different home — scroll position
    // (and the states below) must not leak across homes.
    val scrollState = remember(home.id) { ScrollState(0) }

    val widgetData = remember(
        featuredSuggestions, showFeaturedReasons, stats, recentTools, recentToolsRows,
        notes, categories, timerState, stopwatchState, pomodoroState, recordingState,
        musicState, musicViewModel, pdfViewModel, showToolLabels,
    ) {
        DashboardWidgetData(
            featuredSuggestions = featuredSuggestions,
            showFeaturedReasons = showFeaturedReasons,
            stats = stats,
            recentTools = recentTools,
            recentToolsRows = recentToolsRows,
            notes = notes,
            categories = categories,
            timerState = timerState,
            stopwatchState = stopwatchState,
            pomodoroState = pomodoroState,
            recordingState = recordingState,
            musicState = musicState,
            musicViewModel = musicViewModel,
            pdfViewModel = pdfViewModel,
            showToolLabels = showToolLabels,
        )
    }

    // Hide-when-empty inputs, resolved the same way the widgets render:
    // recent routes must resolve to a live tool, notes are shown unfiltered
    // (already excluding trashed notes upstream) capped at 12.
    val availableToolRoutes = remember(categories) {
        categories.asSequence().flatMap { it.items }.map { it.route }.toSet()
    }
    val hasVisibleRecentTools = remember(recentTools, availableToolRoutes) {
        hasVisibleRecentTool(recentTools, availableToolRoutes)
    }
    val hasNotes = notes.isNotEmpty()
    // Mirrors StatsRow's evidence gates so an all-sentinel stats read
    // (fresh start / unsupported battery) hides the STATS widget too.
    val hasStats = stats.batteryLevel in 1..100 ||
        stats.storageTotalGb > 0 || stats.storageAvailableGb > 0 ||
        stats.storageUsedPercentage > 0f

    // Fade the edges out while a tile is held instead of uninstalling the
    // modifier (which popped the fade in/out abruptly).
    val dragFade by animateFloatAsState(
        targetValue = if (dragCoordinator?.isDragging == true) 0f else 1f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "homeGridDragFade",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .let {
                if (performanceMode) it
                else it.fadingEdges(scrollState, top = 22.dp, bottom = 36.dp, fadeScale = dragFade)
            }
            .verticalScroll(scrollState, enabled = dragCoordinator?.isDragging != true)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = {
                    if (!isEditMode) {
                        vibrationManager?.vibrateLongClick()
                        onEnterEditMode()
                    }
                },
            ),
    ) {
        topChrome?.invoke()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (home.id != com.frerox.toolz.data.dashboard.DashboardLayoutRepository.HOME_ID_MAIN) {
                CustomHomeHeader(
                    home = home,
                    isEditMode = isEditMode,
                    onCustomize = {
                        vibrationManager?.vibrateTick()
                        onEnterEditMode()
                    },
                )
            }

        var renamingSection by remember(home.id) { mutableStateOf<com.frerox.toolz.data.dashboard.DashboardSectionEntity?>(null) }
        var renameInput by remember(home.id) { mutableStateOf("") }
        var deletingSection by remember(home.id) { mutableStateOf<Pair<com.frerox.toolz.data.dashboard.DashboardSectionEntity, Int>?>(null) }
        var creatingSection by remember(home.id) { mutableStateOf(false) }
        var newSectionTitle by remember(home.id) { mutableStateOf("") }

        if (items.isEmpty() && sections.size <= 1 && !isEditMode) {
            EmptyHomeCard(onClick = onEnterEditMode)
        } else {
            val orderedSections = remember(sections) {
                sections.sortedWith(
                    compareBy<com.frerox.toolz.data.dashboard.DashboardSectionEntity>(
                        { it.sortOrder },
                        { it.createdAt },
                        { it.id },
                    )
                )
            }
            val fallbackSectionId = orderedSections.firstOrNull()?.id
            val itemsBySection = remember(items, orderedSections) {
                if (orderedSections.isEmpty()) {
                    mapOf("default" to items)
                } else {
                    val validIds = orderedSections.mapTo(HashSet()) { it.id }
                    items.groupBy { item ->
                        item.sectionId?.takeIf { it in validIds } ?: fallbackSectionId ?: "default"
                    }
                }
            }

            val sectionBounds = remember(home.id) { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
            // Bumped only when a section rect actually changes (scroll/settle/
            // layout), so the probe below re-runs after the page settles under
            // a still finger without recomposing on every pointer move.
            var sectionBoundsVersion by remember(home.id) { mutableIntStateOf(0) }
            // Latest placement per grid band (keyed "<sectionId>#<bandIndex>"),
            // reported by ControlCenter2DGrid; read only inside the probe
            // collector, never during composition.
            val bandSnapshots = remember(home.id) { mutableStateMapOf<String, BandPlacementSnapshot>() }
            val currentItemsBySection by rememberUpdatedState(itemsBySection)
            val currentOrderedSections by rememberUpdatedState(orderedSections)
            LaunchedEffect(home.id, dragCoordinator) {
                val co = dragCoordinator ?: return@LaunchedEffect
                snapshotFlow {
                    Triple(co.pointer, co.hoverHomeId, co.edge) to (sectionBoundsVersion to co.homeSwitchInFlight)
                }
                    .collect { (triple, _) ->
                    val (ptr, hoverHome, edge) = triple
                    if (!co.isDragging || edge != 0) {
                        if (hoverHome == home.id) {
                            co.dropIndex = null
                            co.dropSectionId = null
                        }
                        return@collect
                    }
                    // Only the hovered home's sections may claim the hover; the
                    // neighbouring pager page runs the same probe and must not
                    // fight over stale sections from the previous home. A null
                    // hover (mid-teardown) claims nothing either.
                    if (hoverHome != home.id) return@collect
                    // Mid page-switch the geometry is in flight: clear any
                    // index from the previous page and write nothing until
                    // the switch settles (bounds/inFlight changes re-emit).
                    if (co.homeSwitchInFlight) {
                        co.dropIndex = null
                        co.dropSectionId = null
                        return@collect
                    }
                    val ordSecs = currentOrderedSections
                    // Bounds are only ever written for composed sections; guard
                    // against a stale rect outliving its section anyway.
                    val validSectionIds = ordSecs.mapTo(HashSet()) { it.id }
                    val hit = sectionBounds.entries.firstOrNull { (id, rect) ->
                        id in validSectionIds && rect.contains(ptr)
                    }?.key
                    // The captured triple may be stale by the time this runs
                    // (switch settled, drag ended): recheck live state
                    // before writing anything.
                    if (!co.isDragging || co.hoverHomeId != home.id) return@collect
                    // Drop a sticky section owned by another home: the edge
                    // switch nulls it, but a settle-probe before that must
                    // not resurrect it either.
                    if (hit == null && ordSecs.isNotEmpty()) {
                        val sticky = co.hoverSectionId
                        if (sticky != null) {
                            val stickyHome = co.sectionHomeFor(sticky)
                            if (stickyHome != null && stickyHome != home.id) co.hoverSectionId = null
                        }
                    }
                    // Sticky hover: gaps between sections keep the last section
                    // instead of clearing it, so releasing just past a section
                    // edge still lands in that section.
                    if (hit != null && co.hoverSectionId != hit) {
                        co.hoverSectionId = hit
                    }
                    val draggedId = co.item?.id
                    val targetSectionId = when {
                        ordSecs.isEmpty() -> null
                        hit != null -> hit
                        else -> co.hoverSectionId?.takeIf { it in validSectionIds }
                    }
                    // Cross-home with no section hovered indexes into the
                    // first section (see finish()'s commit contract).
                    val indexSectionId = targetSectionId ?: ordSecs.firstOrNull()?.id
                    val prefix = "${indexSectionId ?: "_"}#"
                    val snaps = bandSnapshots.entries
                        .filter { it.key.startsWith(prefix) }
                        .map { it.value }
                    val computedIndex = if (snaps.isNotEmpty()) {
                        insertionIndexForPointer(snaps, ptr, draggedId)
                    } else {
                        val secItems = when {
                            ordSecs.isEmpty() -> currentItemsBySection["default"].orEmpty()
                            indexSectionId != null -> currentItemsBySection[indexSectionId].orEmpty()
                            else -> emptyList()
                        }
                        // Empty section: index 0. Items but no placement
                        // (e.g. only full-width bands): null = append.
                        if (secItems.none { it.id != draggedId }) 0 else null
                    }
                    // Final live recheck before the paired writes.
                    if (!co.isDragging || co.hoverHomeId != home.id) return@collect
                    co.dropSectionId = indexSectionId
                    co.dropIndex = computedIndex
                }
            }

            // Cross-home auto-scroll: the origin grid's loop scrolls the
            // (now invisible) origin page, so the page actually under the
            // finger must scroll itself while it is the hover home. The
            // finger stays put in window space; this page's sections slide
            // under it and the probe above re-runs on scrollState.value.
            LaunchedEffect(dragCoordinator?.isDragging, dragCoordinator?.hoverHomeId, dragCoordinator?.item?.homeId) {
                val co = dragCoordinator ?: return@LaunchedEffect
                if (!co.isDragging || co.hoverHomeId != home.id || co.item?.homeId == home.id) {
                    return@LaunchedEffect
                }
                val topZone = with(density) { AutoScrollTopZone.toPx() }
                val bottomZone = with(density) { AutoScrollBottomZone.toPx() }
                val maxSpeedPxPerSec = with(density) { AutoScrollMaxSpeed.toPx() }
                var last = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    last = now
                    val intensity = edgeScrollIntensity(co.pointer.y, screenHeightPx, topZone, bottomZone)
                    if (intensity != 0f) {
                        scrollState.scrollBy(intensity * maxSpeedPxPerSec * dt)
                    }
                }
            }

            Column(
                modifier = Modifier.animateContentSize(
                    if (performanceMode) snap() else settledSpring()
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                val renderGroups: List<Pair<com.frerox.toolz.data.dashboard.DashboardSectionEntity?, List<DashboardGridItemEntity>>> =
                    if (orderedSections.isEmpty()) {
                        listOf(null to items)
                    } else {
                        orderedSections.map { sec -> sec to itemsBySection[sec.id].orEmpty() }
                    }

                renderGroups.forEachIndexed { secIdx, (section, secItems) ->
                    // Filtering before banding/placement is what makes a
                    // hidden widget take no space and leave no gap; when
                    // every item is hidden the section (header included)
                    // is omitted entirely. Edit mode keeps all items.
                    val visibleSecItems = visibleDashboardGridItems(
                        items = secItems,
                        isEditMode = isEditMode,
                        hasVisibleRecentTools = hasVisibleRecentTools,
                        hasNotes = hasNotes,
                        hasStats = hasStats,
                    )
                    val shouldRenderSection = when {
                        !isEditMode && secItems.isNotEmpty() && visibleSecItems.isEmpty() -> false
                        section == null -> true
                        !section.isEnabled && !isEditMode -> false
                        secItems.isEmpty() && !isEditMode && orderedSections.size > 1 -> false
                        else -> true
                    }
                    AnimatedVisibility(
                        visible = shouldRenderSection,
                        enter = expandVertically(animationSpec = settledSpring()) + fadeIn(tween(220)),
                        exit = shrinkVertically(animationSpec = settledSpring()) + fadeOut(tween(160)),
                    ) {
                        // Highlight only drops finish() would honour as a
                        // section move (same rule, via isValidSectionDrop):
                        // a sticky foreign/unknown section must not light
                        // up while the release falls back to the home.
                        val isCrossSectionTarget = section != null &&
                            dragCoordinator?.isDragging == true &&
                            dragCoordinator.edge == 0 &&
                            dragCoordinator.hoverSectionId == section.id &&
                            dragCoordinator.item?.sectionId != section.id &&
                            isValidSectionDrop(
                                sectionHome = dragCoordinator.sectionHomeFor(section.id),
                                effectiveHome = dragCoordinator.hoverHomeId ?: dragCoordinator.item?.homeId,
                                targetSection = section.id,
                                heldSectionId = dragCoordinator.item?.sectionId,
                            )
                        val sectionHighlightColor by animateColorAsState(
                            targetValue = if (isCrossSectionTarget) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            } else Color.Transparent,
                            animationSpec = tween(180),
                            label = "crossSectionHighlight",
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (section != null) {
                                        Modifier.onGloballyPositioned { coords ->
                                            val rect = coords.boundsInWindow()
                                            if (sectionBounds[section.id] != rect) {
                                                sectionBounds[section.id] = rect
                                                sectionBoundsVersion++
                                            }
                                        }
                                    } else Modifier
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .background(sectionHighlightColor),
                        ) {
                        if (section != null && (orderedSections.size > 1 || !section.isSeededGeneral() || isEditMode)) {
                            DashboardSectionHeader(
                                title = section.title,
                                count = visibleSecItems.size,
                                isEnabled = section.isEnabled,
                                isCollapsed = section.isCollapsed,
                                isEditMode = isEditMode,
                                onToggleCollapse = {
                                    onToggleSectionCollapsed(section.id, !section.isCollapsed)
                                },
                                onLongPress = if (!isEditMode) {
                                    { onEnterEditMode() }
                                } else null,
                                onToggleEnabled = {
                                    onToggleSectionEnabled(section.id, !section.isEnabled)
                                },
                                onMoveUp = if (isEditMode && secIdx > 0) {
                                    {
                                        val ids = orderedSections.map { it.id }.toMutableList()
                                        val tmp = ids[secIdx]
                                        ids[secIdx] = ids[secIdx - 1]
                                        ids[secIdx - 1] = tmp
                                        onReorderSections(ids)
                                    }
                                } else null,
                                onMoveDown = if (isEditMode && secIdx < orderedSections.lastIndex) {
                                    {
                                        val ids = orderedSections.map { it.id }.toMutableList()
                                        val tmp = ids[secIdx]
                                        ids[secIdx] = ids[secIdx + 1]
                                        ids[secIdx + 1] = tmp
                                        onReorderSections(ids)
                                    }
                                } else null,
                                onRename = {
                                    renamingSection = section
                                    renameInput = section.title
                                },
                                onDelete = if (orderedSections.size > 1 && !section.isSeededGeneral()) {
                                    { deletingSection = section to visibleSecItems.size }
                                } else null,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        val showBody = section == null || !section.isCollapsed || isEditMode
                        val bodyAlpha by animateFloatAsState(
                            targetValue = if (section != null && !section.isEnabled && isEditMode) 0.45f else 1f,
                            animationSpec = tween(durationMillis = if (performanceMode) 0 else 200),
                            label = "sectionBodyAlpha",
                        )
                        AnimatedVisibility(
                            visible = showBody,
                            enter = if (performanceMode) fadeIn(tween(80)) else expandVertically(
                                animationSpec = settledSpring(),
                            ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
                            exit = if (performanceMode) fadeOut(tween(60)) else shrinkVertically(
                                animationSpec = settledSpring(),
                            ) + fadeOut(tween(160, easing = FastOutSlowInEasing)),
                        ) {
                        if (visibleSecItems.isEmpty() && isEditMode && section != null) {
                            ExpressiveSurface(
                                onClick = { onAddItem(section.id) },
                                shape = DashShape.Tile,
                                color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                ),
                                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = bodyAlpha },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.st_Grid_AddItemsTo, section.title),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else if (visibleSecItems.isNotEmpty()) {
                            // Force solid tiles while editing (glass re-render per
                            // frame is the costliest part of edit-mode jiggle/drag);
                            // glassEnabled && !isEditMode never turns glass ON
                            // where the scene root had it off.
                            CompositionLocalProvider(
                                LocalLiquidGlassEnabled provides (glassEnabled && !isEditMode)
                            ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.graphicsLayer { alpha = bodyAlpha },
                            ) {
                                val bands = remember(visibleSecItems) {
                                    val result = mutableListOf<Pair<Boolean, List<DashboardGridItemEntity>>>()
                                    var currentGrid = mutableListOf<DashboardGridItemEntity>()
                                    for (item in visibleSecItems) {
                                        val isFullBand = item.itemType == GridItemType.SECTION_HEADER ||
                                            (item.itemType == GridItemType.WIDGET && item.spanX >= 4)
                                        if (isFullBand) {
                                            if (currentGrid.isNotEmpty()) {
                                                result += false to currentGrid
                                                currentGrid = mutableListOf()
                                            }
                                            result += true to listOf(item)
                                        } else {
                                            currentGrid += item
                                        }
                                    }
                                    if (currentGrid.isNotEmpty()) result += false to currentGrid
                                    result
                                }

                                var itemsBeforeBand = 0
                                val dragNowId = dragCoordinator?.item?.id
                                bands.forEachIndexed { bandIdx, (isFullBand, bandItems) ->
                                    val beforeThisBand = itemsBeforeBand
                                    itemsBeforeBand += bandItems.count { it.id != dragNowId }
                                    if (isFullBand) {
                                        val item = bandItems.first()
                                        key(item.id) {
                                            FullWidthBandItem(
                                                item = item,
                                                data = widgetData,
                                                isEditMode = isEditMode,
                                                onNavigate = onNavigate,
                                                onRemoveItem = onRemoveItem,
                                                onInspectItem = onInspectItem,
                                                onEnterEditMode = onEnterEditMode,
                                            )
                                        }
                                    } else {
                                        ControlCenter2DGrid(
                                            items = bandItems,
                                            gridColumns = gridColumns,
                                            isEditMode = isEditMode,
                                            showToolLabels = showToolLabels,
                                            scrollState = scrollState,
                                            toolsByRoute = toolsByRoute,
                                            actionsById = actionsById,
                                            data = widgetData,
                                            pinnedTools = pinnedTools,
                                            coordinator = dragCoordinator,
                                            onTogglePin = onTogglePin,
                                            onEnterEditMode = onEnterEditMode,
                                            onNavigate = onNavigate,
                                            onExecuteAction = onExecuteAction,
                                            onResizeItem = onResizeItem,
                                            onSwapItems = onSwapItems,
                                            onCommitOrder = { bandOrder ->
                                                val byId = items.associateBy { it.id }
                                                val bandIds = bandOrder.toSet()
                                                val positions = items.indices.filter { items[it].id in bandIds }
                                                if (positions.size == bandOrder.size) {
                                                    val newOrder = items.toMutableList()
                                                    positions.forEachIndexed { i, pos ->
                                                        byId[bandOrder[i]]?.let { newOrder[pos] = it }
                                                    }
                                                    onReorderItems(home.id, newOrder.map { it.id })
                                                }
                                            },
                                            bandKey = "${section?.id ?: "_"}#$bandIdx",
                                            itemsBeforeBand = beforeThisBand,
                                            onBandSnapshot = { snap ->
                                                if (bandSnapshots[snap.bandKey] != snap) {
                                                    bandSnapshots[snap.bandKey] = snap
                                                }
                                            },
                                            onAddItem = { onAddItem(section?.id) },
                                            onRemoveItem = onRemoveItem,
                                            onInspectItem = onInspectItem,
                                            onCreateActionFromTool = onCreateActionFromTool,
                                            onPinActionToHome = onPinActionToHome,
                                        )
                                    }
                                }
                            }
                            }
                        }
                        }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isEditMode,
                    enter = expandVertically(animationSpec = settledSpring()) + fadeIn(tween(220)),
                    exit = shrinkVertically(animationSpec = settledSpring()) + fadeOut(tween(160)),
                ) {
                    com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton(
                        onClick = {
                            newSectionTitle = ""
                            creatingSection = true
                        },
                        shape = DashShape.Tile,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.st_Grid_NewSection))
                    }
                }
            }
        }

        renamingSection?.let { sec ->
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = { renamingSection = null },
                title = { Text(stringResource(R.string.st_Grid_RenameSection)) },
                text = {
                    ExpressiveOutlinedTextField(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.st_Grid_SectionTitleLabel)) },
                    )
                },
                confirmButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = {
                            if (renameInput.isNotBlank()) onRenameSection(sec.id, renameInput.trim())
                            renamingSection = null
                        },
                    ) { Text(stringResource(R.string.lw_save)) }
                },
                dismissButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { renamingSection = null }) { Text(stringResource(R.string.st_Common_Cancel)) }
                },
            )
        }

        deletingSection?.let { (sec, count) ->
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = { deletingSection = null },
                title = { Text(stringResource(R.string.st_Grid_DeleteSectionQuestion)) },
                text = {
                    val itemText = pluralStringResource(R.plurals.st_Grid_DeleteSectionItemsCount, count, count)
                    Text(stringResource(R.string.st_Grid_DeleteSectionBody, sec.title, itemText))
                },
                confirmButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = {
                            onDeleteSection(sec, count)
                            deletingSection = null
                        },
                    ) { Text(stringResource(R.string.lw_delete), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { deletingSection = null }) { Text(stringResource(R.string.st_Common_Cancel)) }
                },
            )
        }

        if (creatingSection) {
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = { creatingSection = false },
                title = { Text(stringResource(R.string.st_Grid_NewSection)) },
                text = {
                    ExpressiveOutlinedTextField(
                        value = newSectionTitle,
                        onValueChange = { newSectionTitle = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.st_Grid_SectionNameLabel)) },
                    )
                },
                confirmButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = {
                            if (newSectionTitle.isNotBlank()) onCreateSection(newSectionTitle.trim())
                            creatingSection = false
                        },
                    ) { Text(stringResource(R.string.st_Grid_Create)) }
                },
                dismissButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { creatingSection = false }) { Text(stringResource(R.string.st_Common_Cancel)) }
                },
            )
        }

        Spacer(Modifier.navigationBarsPadding().height(204.dp))
        }
    }
}

@Composable
private fun CustomHomeHeader(
    home: DashboardHomeEntity,
    isEditMode: Boolean,
    onCustomize: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val accent = home.accentColorHex?.let { Color(it) } ?: cs.primary
    val titleBrush = remember(cs.onSurface, cs.secondary, accent) {
        val c0 = androidx.compose.ui.graphics.lerp(cs.onSurface, accent, 0.78f)
        val c1 = androidx.compose.ui.graphics.lerp(cs.onSurface, cs.secondary, 0.50f)
        Brush.horizontalGradient(
            colors = listOf(
                c0,
                c1.copy(alpha = 0.88f),
                accent.copy(alpha = 0.38f),
            ),
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveSurface(
                shape = DashShape.Tile,
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        DashboardIconCatalog.resolve(home.iconName),
                        null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = home.title.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = MaterialTheme.typography.titleMedium.fontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.8.sp,
                    brush = titleBrush,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AnimatedVisibility(
            visible = !isEditMode,
            enter = scaleIn(fastSpatialSpring()) + fadeIn(tween(280)),
            exit = scaleOut(fastSpatialSpring()) + fadeOut(tween(220)),
        ) {
            ExpressiveIconButton(onClick = onCustomize) {
                Icon(Icons.Rounded.Tune, stringResource(R.string.st_Grid_CustomizeHome))
            }
        }
    }
}

@Composable
private fun EmptyHomeCard(onClick: () -> Unit) {
    val performanceMode = LocalPerformanceMode.current
    val pulse = if (performanceMode) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "emptyPulse")
        val value by transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "emptyPulseScale",
        )
        value
    }
    ExpressiveSurface(
        shape = DashShape.Card,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = DashSpace.Xxl)
            .bouncyClick { onClick() },
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.AddCircleOutline,
                null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.st_Grid_NothingHereYet),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.st_Grid_TapToAddItems),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Full-width bands (section headers + wide widgets)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullWidthBandItem(
    item: DashboardGridItemEntity,
    data: DashboardWidgetData,
    isEditMode: Boolean,
    onNavigate: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onInspectItem: (DashboardGridItemEntity) -> Unit,
    onEnterEditMode: () -> Unit = {},
) {
    val vibrationManager = LocalVibrationManager.current
    val performanceMode = LocalPerformanceMode.current
    val scope = rememberCoroutineScope()
    val currentOnRemove by rememberUpdatedState(onRemoveItem)
    val isWidget = item.itemType == GridItemType.WIDGET

    var removing by remember { mutableStateOf(false) }
    val removeProgress by animateFloatAsState(
        targetValue = if (removing) 0f else 1f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "bandRemove",
    )
    val outlineAlpha by animateFloatAsState(
        targetValue = if (isEditMode && isWidget) 0.5f else 0f,
        animationSpec = effectsSpring(),
        label = "bandOutline",
    )
    val editScale by animateFloatAsState(
        targetValue = if (isEditMode && isWidget) 0.97f else 1f,
        animationSpec = spatialSpring(),
        label = "bandScale",
    )
    val outlineColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = editScale * (0.92f + 0.08f * removeProgress)
                scaleX = s
                scaleY = s
                alpha = removeProgress
            }
            .border(2.dp, outlineColor.copy(alpha = outlineAlpha), TileShape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (isEditMode) onInspectItem(item) },
                onLongClick = {
                    vibrationManager?.vibrateLongClick()
                    if (!isEditMode) onEnterEditMode()
                    onInspectItem(item)
                },
            )
    ) {
        when (item.itemType) {
            GridItemType.SECTION_HEADER -> SectionHeaderText(
                text = item.customLabel ?: item.refId,
                modifier = Modifier.padding(top = 8.dp, bottom = 0.dp),
            )
            GridItemType.WIDGET -> DashboardWidgetContent(
                refId = item.refId,
                spanY = item.spanY,
                data = data,
                onNavigate = { route ->
                    if (isEditMode) onInspectItem(item) else onNavigate(route)
                },
                isEditMode = isEditMode,
            )
        }

        if (isEditMode) {
            // In edit mode, block all child navigation/clicks so tapping any widget opens its options sheet.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onInspectItem(item) },
                        onLongClick = {
                            vibrationManager?.vibrateLongClick()
                            onInspectItem(item)
                        },
                    ),
            )
        }

        AnimatedVisibility(
            visible = isEditMode && !removing,
            enter = if (performanceMode) scaleIn(tween(0)) + fadeIn(tween(0))
            else scaleIn(fastSpatialSpring()) + fadeIn(tween(260)),
            exit = if (performanceMode) scaleOut(tween(0)) + fadeOut(tween(0))
            else scaleOut(fastSpatialSpring()) + fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp),
        ) {
            RemoveBadge(onClick = {
                vibrationManager?.vibrateClick()
                removing = true
                scope.launch {
                    delay(240)
                    currentOnRemove(item.id)
                }
            })
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  2D grid with drag-to-reorder, drag-to-resize and edge auto-scroll
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ControlCenter2DGrid(
    items: List<DashboardGridItemEntity>,
    gridColumns: Int,
    isEditMode: Boolean,
    showToolLabels: Boolean,
    scrollState: ScrollState? = null,
    toolsByRoute: Map<String, ToolItem>,
    actionsById: Map<String, CustomActionEntity>,
    data: DashboardWidgetData,
    pinnedTools: Set<String>,
    coordinator: HomeDragCoordinator?,
    onTogglePin: (String) -> Unit,
    onEnterEditMode: () -> Unit,
    onNavigate: (String) -> Unit,
    onExecuteAction: (CustomActionEntity) -> Unit,
    onResizeItem: (itemId: String, spanX: Int, spanY: Int) -> Unit,
    onSwapItems: (firstId: String, secondId: String) -> Unit,
    onCommitOrder: (List<String>) -> Unit,
    bandKey: String = "",
    itemsBeforeBand: Int = 0,
    onBandSnapshot: ((BandPlacementSnapshot) -> Unit)? = null,
    onAddItem: () -> Unit = {},
    onRemoveItem: (itemId: String) -> Unit,
    onInspectItem: (DashboardGridItemEntity) -> Unit,
    onCreateActionFromTool: ((String) -> Unit)? = null,
    onPinActionToHome: ((String) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val gapDp = 12.dp
    val gestures = remember { GridGestureState() }

    LaunchedEffect(isEditMode) {
        if (!isEditMode) {
            gestures.draggingId = null
            gestures.resizingId = null
            gestures.settlingId = null
            gestures.resizePreview = null
            gestures.probe = null
            gestures.orderOverride = null
            coordinator?.cancel()
        }
    }

    // Optimistic band order: drags reorder by id immediately (no Room
    // round-trip) and the host persists the final order once on drop.
    // Derived from the host list on every composition, so host changes
    // (spans, labels, removals, cross-section moves) land mid-drag instead
    // of being swallowed by a sync that only ran when idle — the old
    // snapshot-list sync never re-ran after a cancel, leaving the band in
    // its cancelled order until some unrelated emission arrived.
    val overrideOrder = gestures.orderOverride
    val effectiveItems = remember(items, overrideOrder) {
        if (overrideOrder == null) {
            items
        } else {
            val byId = items.associateBy { it.id }
            val seen = HashSet<String>(overrideOrder.size)
            val reordered = overrideOrder.mapNotNull { id ->
                byId[id]?.also { seen.add(it.id) }
            }
            reordered + items.filter { it.id !in seen }
        }
    }
    // Once the host order matches the optimistic one, drop the override so
    // later host reorders (options-sheet move-step, undo) are not overridden.
    SideEffect {
        if (gestures.orderOverride != null &&
            effectiveItems.map { it.id } == items.map { it.id }
        ) {
            gestures.orderOverride = null
        }
    }

    val guideColor = MaterialTheme.colorScheme.onSurface
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = performanceMode || rememberReducedMotionEnabled()
    // Amplitude ramps in/out with edit mode (read in each tile's draw phase),
    // so neither entering nor exiting teleports the wobble angle.
    val jiggleProgress: State<Float> = animateFloatAsState(
        targetValue = if (isEditMode) 1f else 0f,
        animationSpec = effectsSpring(),
        label = "gridJiggleProgress",
    )
    // The infinite transition only exists while editing idle (never ticks
    // forever outside edit mode). Outside edit the phase is frozen at its
    // last editing value, so exit rotation = sin(frozen) * ramp decays
    // monotonically to 0 as jiggleProgress -> 0 instead of teleporting.
    val idleEdit = isEditMode && !reducedMotion
    val frozenJigglePhase = remember { mutableFloatStateOf(0f) }
    val jigglePhase: State<Float> = if (idleEdit) {
        rememberInfiniteTransition(label = "gridJiggle").animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "gridJigglePhase",
        )
    } else {
        frozenJigglePhase
    }
    SideEffect {
        if (idleEdit) frozenJigglePhase.floatValue = jigglePhase.value
    }
    val slotColor = MaterialTheme.colorScheme.primary
    val guideAlpha by animateFloatAsState(
        targetValue = if (isEditMode) 1f else 0f,
        animationSpec = effectsSpring(),
        label = "gridGuides",
    )
    // Landing-slot fade-in on pickup (alpha 0 -> 0.14). Drawn only while a
    // drag is active, so release still clears the slot instantly as before.
    val slotAlpha by animateFloatAsState(
        targetValue = if (gestures.draggingId != null) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(120, easing = FastOutSlowInEasing),
        label = "dragSlotFade",
    )

    // Edge auto-scroll, driven by the FINGER (not the tile centre): while it is held near the top or
    // bottom of the screen the page scrolls, and the tile's grid-space centre moves with it so the
    // tile stays under the finger. Speed ramps in quadratically so it starts gently.
    val draggingId = gestures.draggingId
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        val topZone = with(density) { AutoScrollTopZone.toPx() }
        val bottomZone = with(density) { AutoScrollBottomZone.toPx() }
        val maxSpeedPxPerSec = with(density) { AutoScrollMaxSpeed.toPx() }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            val fingerY = gestures.gridOrigin.y + gestures.dragCenter.y + gestures.fingerOffset.y
            val intensity = edgeScrollIntensity(fingerY, screenHeightPx, topZone, bottomZone)
            // Over another Home the destination page scrolls itself (see
            // HomeGridPage); scrolling this invisible origin page would
            // leave it scrolled somewhere the user never saw.
            if (intensity != 0f && coordinator?.isOverOtherHome != true) {
                val consumed = scrollState?.scrollBy(intensity * maxSpeedPxPerSec * dt) ?: 0f
                if (consumed != 0f) {
                    gestures.gridOrigin -= Offset(0f, consumed)
                    // Derive from the coordinator's window tile centre when
                    // it holds this band's tile (single-writer uniformity);
                    // algebraically identical to += consumed.
                    val co = coordinator
                    if (co != null && co.item?.id == gestures.draggingId && gestures.draggingId != null) {
                        gestures.dragCenter = co.tileCenter - gestures.gridOrigin
                    } else {
                        gestures.dragCenter += Offset(0f, consumed)
                    }
                    gestures.probe?.invoke()
                }
            }
        }
    }

    BoxWithConstraints(
        // Lift the whole band above its siblings while a tile is held or settling, otherwise the
        // tile would slide underneath the next section.
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (gestures.draggingId != null || gestures.settlingId != null) 5f else 0f),
    ) {
        val effectiveCols = DashboardAdaptive.dashboardGridColumns(
            availableWidthDp = maxWidth,
            preferredColumns = gridColumns,
            gapDp = gapDp,
        )
        val cellSizeDp = DashboardAdaptive.cellSizeDp(maxWidth, effectiveCols, gapDp)
        val geometry = remember(effectiveCols, cellSizeDp, density) {
            with(density) { GridGeometry(effectiveCols, cellSizeDp.toPx(), gapDp.toPx()) }
        }

        val placement = remember(effectiveItems, effectiveCols, data.recentToolsRows) {
            placeItemsOn2DGrid(effectiveItems, effectiveCols, data.recentToolsRows)
        }

        fun bandSnapshot(origin: Offset): BandPlacementSnapshot = BandPlacementSnapshot(
            bandKey = bandKey,
            placed = placement.placed,
            origin = origin,
            stepPx = geometry.stepPx,
            cellPx = geometry.cellPx,
            gapPx = geometry.gapPx,
            heightPx = if (placement.totalRows > 0) {
                geometry.cellPx * placement.totalRows + geometry.gapPx * (placement.totalRows - 1)
            } else {
                0f
            },
            itemsBeforeBand = itemsBeforeBand,
        )
        SideEffect { onBandSnapshot?.invoke(bandSnapshot(gestures.gridOrigin)) }

        val targetHeightPx = run {
            // In edit mode reserve one extra row for the "add tile" ghost so
            // the dashed plus is always reachable at the end of the grid.
            val rows = placement.totalRows + if (isEditMode) 1 else 0
            if (rows > 0) geometry.cellPx * rows + geometry.gapPx * (rows - 1) else 0f
        }
        val totalHeightPx by animateFloatAsState(
            targetValue = targetHeightPx,
            animationSpec = settledSpring(),
            label = "gridTotalHeight",
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned {
                    val o = it.positionInWindow()
                    // If the layout moves under a held tile (edit bar appearing, page sliding),
                    // keep the tile where the finger is instead of letting it drift.
                    // Derivation from the coordinator's window centre (when it
                    // holds this band's tile) replaces shift accumulation, so
                    // this writer can never disagree with the pointer writer.
                    if (gestures.draggingId != null) {
                        val co = coordinator
                        if (co != null && co.item?.id == gestures.draggingId) {
                            gestures.dragCenter = co.tileCenter - o
                        } else {
                            val shift = gestures.gridOrigin - o
                            if (shift.getDistance() > 0.5f) gestures.dragCenter += shift
                        }
                    }
                    gestures.gridOrigin = o
                    onBandSnapshot?.invoke(bandSnapshot(o))
                }
                .layout { measurable, constraints ->
                    val h = totalHeightPx.roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(placeable.width, h) { placeable.place(0, 0) }
                }
                .drawBehind {
                    val corner = CornerRadius(TileCorner.toPx())
                    val step = geometry.stepPx

                    // Empty-cell guides: the grid becomes visible while editing.
                    if (guideAlpha > 0.01f) {
                        val guide = guideColor.copy(alpha = 0.055f * guideAlpha)
                        val cell = Size(geometry.cellPx, geometry.cellPx)
                        for (r in 0 until placement.totalRows) {
                            for (c in 0 until geometry.cols) {
                                drawRoundRect(guide, Offset(c * step, r * step), cell, corner)
                            }
                        }
                    }

                    // Landing slot under the tile being dragged. Over another
                    // Home the origin slot would falsely suggest the tile
                    // will land back here, so it hides while crossed.
                    val dragId = gestures.draggingId
                    if (dragId != null && coordinator?.isOverOtherHome != true && slotAlpha > 0.01f) {
                        placement.placed.firstOrNull { it.item.id == dragId }?.let { p ->
                            drawRoundRect(
                                color = slotColor.copy(alpha = 0.14f * slotAlpha),
                                topLeft = Offset(p.gridX * step, p.gridY * step),
                                size = Size(geometry.spanPx(p.spanX), geometry.spanPx(p.spanY)),
                                cornerRadius = corner,
                            )
                        }
                    }
                }
        ) {
            placement.placed.forEachIndexed { index, placedItem ->
                key(placedItem.item.id) {
                    GridCell(
                        placed = placedItem,
                        placement = placement,
                        geometry = geometry,
                        gestures = gestures,
                        coordinator = coordinator,
                        staggerIndex = index,
                        isEditMode = isEditMode,
                        showToolLabels = showToolLabels,
                        jigglePhase = jigglePhase,
                        jiggleProgress = jiggleProgress,
                        jiggleIndex = index,
                        tool = toolsByRoute[placedItem.item.refId],
                        action = actionsById[placedItem.item.refId],
                        data = data,
                        pinnedTools = pinnedTools,
                        onTogglePin = onTogglePin,
                        onEnterEditMode = onEnterEditMode,
                        onNavigate = onNavigate,
                        onExecuteAction = onExecuteAction,
                        onResizeItem = onResizeItem,
                        onSwapItems = onSwapItems,
                        onReorderLocal = { bandOrder ->
                            gestures.orderOverride = bandOrder
                        },
                        onCommitOrder = { onCommitOrder(effectiveItems.map { it.id }) },
                        onRemoveItem = onRemoveItem,
                        onInspectItem = onInspectItem,
                        onCreateActionFromTool = onCreateActionFromTool,
                        onPinActionToHome = onPinActionToHome,
                        reducedMotion = reducedMotion,
                    )
                }
            }
            AnimatedVisibility(
                visible = isEditMode,
                enter = if (performanceMode) fadeIn(tween(0)) + scaleIn(tween(0))
                else fadeIn(tween(200)) + scaleIn(fastSpatialSpring()),
                exit = if (performanceMode) fadeOut(tween(0)) + scaleOut(tween(0))
                else fadeOut(tween(160)) + scaleOut(fastSpatialSpring()),
            ) {
                val ghostRow = placement.totalRows
                val strokeWidth = 1.5.dp
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, (ghostRow * geometry.stepPx).roundToInt()) }
                        .size(cellSizeDp)
                        .clip(RoundedCornerShape(TileCorner))
                        .clickable { onAddItem() }
                        .drawBehind {
                            val stroke = strokeWidth.toPx()
                            drawRoundRect(
                                color = slotColor.copy(alpha = 0.40f),
                                topLeft = Offset(stroke / 2f, stroke / 2f),
                                size = Size(size.width - stroke, size.height - stroke),
                                cornerRadius = CornerRadius(TileCorner.toPx()),
                                style = Stroke(
                                    width = stroke,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                                ),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.st_Grid_AddToHome),
                        tint = slotColor.copy(alpha = 0.75f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.GridCell(
    placed: PlacedGridItem,
    placement: GridPlacementResult,
    geometry: GridGeometry,
    gestures: GridGestureState,
    coordinator: HomeDragCoordinator?,
    staggerIndex: Int,
    isEditMode: Boolean,
    showToolLabels: Boolean,
    jigglePhase: State<Float>,
    jiggleProgress: State<Float>,
    jiggleIndex: Int,
    tool: ToolItem?,
    action: CustomActionEntity?,
    data: DashboardWidgetData,
    pinnedTools: Set<String>,
    onTogglePin: (String) -> Unit,
    onEnterEditMode: () -> Unit,
    onNavigate: (String) -> Unit,
    onExecuteAction: (CustomActionEntity) -> Unit,
    onResizeItem: (itemId: String, spanX: Int, spanY: Int) -> Unit,
    onSwapItems: (firstId: String, secondId: String) -> Unit,
    onReorderLocal: (List<String>) -> Unit,
    onCommitOrder: () -> Unit,
    onRemoveItem: (itemId: String) -> Unit,
    onInspectItem: (DashboardGridItemEntity) -> Unit,
    onCreateActionFromTool: ((String) -> Unit)? = null,
    onPinActionToHome: ((String) -> Unit)? = null,
    reducedMotion: Boolean = false,
) {
    val item = placed.item
    val vibrationManager = LocalVibrationManager.current
    val performanceMode = LocalPerformanceMode.current
    val perfOrReduced = performanceMode || reducedMotion
    val scope = rememberCoroutineScope()
    // Latest layout coordinates of the cell box (attached outside the
    // graphicsLayer), used to anchor drag positions in window space.
    var cellCoordinates: LayoutCoordinates? by remember { mutableStateOf(null) }

    val isDragging = gestures.draggingId == item.id
    val isResizing = gestures.resizingId == item.id

    val latestPlaced by rememberUpdatedState(placed)
    val latestItem by rememberUpdatedState(item)
    val latestTool by rememberUpdatedState(tool)
    val latestAction by rememberUpdatedState(action)
    val latestData by rememberUpdatedState(data)
    val latestPlacement by rememberUpdatedState(placement)
    val latestGeometry by rememberUpdatedState(geometry)
    val latestEditMode by rememberUpdatedState(isEditMode)
    val currentOnEnterEditMode by rememberUpdatedState(onEnterEditMode)
    val currentOnReorder by rememberUpdatedState(onReorderLocal)
    val currentOnCommit by rememberUpdatedState(onCommitOrder)
    val currentOnResize by rememberUpdatedState(onResizeItems(onResizeItem))
    val currentOnInspect by rememberUpdatedState(onInspectItem)
    val currentOnRemove by rememberUpdatedState(onRemoveItem)

    LaunchedEffect(coordinator?.item?.id) {
        if (gestures.draggingId == item.id && coordinator?.item?.id != item.id) {
            gestures.probe = null
            gestures.draggingId = null
        }
    }

    val targetOffset = IntOffset(
        (placed.gridX * geometry.stepPx).roundToInt(),
        (placed.gridY * geometry.stepPx).roundToInt(),
    )
    val targetSize = IntSize(
        geometry.spanPx(placed.spanX).roundToInt(),
        geometry.spanPx(placed.spanY).roundToInt(),
    )
    // Spatial spring in both directions (edit entry and exit morph instead
    // of snapping); snap only while this cell itself is dragged/resized.
    // Neighbours of a dragged tile use the fast spring so the visual
    // landing tracks the logical order sooner.
    val positionSpec: AnimationSpec<IntOffset> = when {
        isDragging || isResizing -> snap()
        perfOrReduced -> snap()
        gestures.draggingId != null -> fastSpatialSpring()
        else -> spatialSpring()
    }
    val animOffset by animateIntOffsetAsState(targetOffset, positionSpec, label = "cellOffset")
    val animSize by animateIntSizeAsState(
        targetSize,
        if (isDragging || isResizing || perfOrReduced) snap() else settledSpring(),
        label = "cellSize",
    )

    val tileScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.06f
            isEditMode -> 0.96f
            else -> 1f
        },
        animationSpec = if (perfOrReduced) snap() else spatialSpring(),
        label = "cellScale",
    )
    val othersDragging = gestures.draggingId != null && !isDragging
    val dim by animateFloatAsState(
        targetValue = if (othersDragging) 0.65f else 1f,
        animationSpec = if (perfOrReduced) snap() else effectsSpring(),
        label = "cellDim",
    )
    val lift by animateDpAsState(
        targetValue = if (isDragging) 18.dp else 0.dp,
        animationSpec = if (perfOrReduced) snap() else effectsSpring(),
        label = "cellLift",
    )

    val settle = remember { Animatable(0f) }
    var releaseFrom by remember { mutableStateOf(Offset.Zero) }

    val appear = remember { Animatable(if (perfOrReduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            delay((staggerIndex * 28L).coerceAtMost(240L))
            appear.animateTo(1f, spatialSpring())
        }
    }

    // Removal: shrink and fade, then tell the host. Neighbours reflow with their own springs.
    var removing by remember { mutableStateOf(false) }
    val removeProgress by animateFloatAsState(
        targetValue = if (removing) 0f else 1f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "cellRemove",
    )
    fun requestRemove() {
        if (removing) return
        removing = true
        scope.launch {
            delay(240)
            currentOnRemove(item.id)
        }
    }

    // Set once the tile has been handed to another Home; hides it until the host removes it here.
    var transferred by remember { mutableStateOf(false) }
    // Self-heal if that host removal never lands (failed write): resurrect
    // the tile instead of leaving an invisible, still-grabbable cell.
    LaunchedEffect(transferred) {
        if (transferred) {
            delay(1200)
            transferred = false
        }
    }

    val currentCoordinator by rememberUpdatedState(coordinator)
    // If this page is disposed mid-drag (pager moved two pages away), still complete the drop.
    // Also release this grid's finger state: disposal cancels the pointer
    // detectors without onDragCancel, so a stuck draggingId would keep the
    // edge auto-scroll loop (and the blocked host sync) alive forever.
    DisposableEffect(item.id) {
        onDispose {
            val wasDragging = gestures.draggingId == item.id
            if (wasDragging) {
                gestures.probe = null
                gestures.draggingId = null
                // Disposed mid-drag: finish() below resolves home/section
                // but never reverts the optimistic order, so drop it here
                // or the band stays in its cancelled order and the next
                // drop commits it for real.
                gestures.orderOverride = null
            }
            if (gestures.resizingId == item.id) {
                gestures.resizingId = null
                gestures.resizePreview = null
            }
            if (gestures.settlingId == item.id) gestures.settlingId = null
            if (wasDragging && currentCoordinator?.item?.id == item.id) {
                currentCoordinator?.finish(item.id)
            }
        }
    }

    fun baseCenter(): Offset = Offset(
        animOffset.x + animSize.width / 2f,
        animOffset.y + animSize.height / 2f,
    )

    // Swap only when the finger is well inside another tile (not its edge or the gap), and never
    // straight back with the tile we just swapped with: that one stays blocked until the finger has
    // left its footprint. Together these stop tiles of different sizes from ping-ponging.
    val swapMemory = remember { SwapMemory() }
    var orderChanged by remember { mutableStateOf(false) }
    var swapRetryPending by remember { mutableStateOf(false) }

    // External cancel (back-press via the overlay, edit-mode exit): the
    // coordinator drops the held item but this cell's local drag state must
    // revert too — above all the optimistic order override, which otherwise
    // keeps the band in its cancelled order until an unrelated drop commits
    // it for real. cancelDrag() clears synchronously before the epoch
    // changes, so it skips this via the guards below.
    var lastCancelEpoch by remember { mutableIntStateOf(coordinator?.cancelEpoch ?: 0) }
    var dragActiveThisCell by remember { mutableStateOf(false) }
    // Epoch when this drag began; endDrag compares to tell a normal lift
    // apart from a lift after an external cancel already reverted state.
    var cancelEpochAtDragStart by remember { mutableIntStateOf(coordinator?.cancelEpoch ?: 0) }
    var probeRetryPending by remember { mutableStateOf(false) }
    var probeRetryCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(coordinator?.cancelEpoch) {
        val co = coordinator ?: return@LaunchedEffect
        if (co.cancelEpoch == lastCancelEpoch) return@LaunchedEffect
        lastCancelEpoch = co.cancelEpoch
        if (dragActiveThisCell) {
            dragActiveThisCell = false
            gestures.probe = null
            if (gestures.draggingId == item.id) gestures.draggingId = null
            gestures.orderOverride = null
            orderChanged = false
            releaseFrom = gestures.dragCenter - baseCenter()
            vibrationManager?.vibrateError()
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                gestures.settlingId = item.id
                settle.snapTo(1f)
                settle.animateTo(0f, spatialSpring())
                if (gestures.settlingId == item.id) gestures.settlingId = null
            }
        }
    }
    fun probeReorder() {
        val co = coordinator
        if (co != null && !canProbeReorder(co.pageBusy, co.edge, co.isOverOtherHome)) {
            // Gated by page-switch busy / edge dwell / other-home hover: a
            // still finger produces no further drag events once the gate
            // clears, so re-probe shortly (bounded: 4 x 200ms) instead of
            // dropping the swap until the finger next moves.
            if (!probeRetryPending && probeRetryCount < 4 && gestures.draggingId == item.id) {
                probeRetryPending = true
                probeRetryCount++
                scope.launch {
                    delay(200)
                    probeRetryPending = false
                    if (gestures.draggingId == item.id) probeReorder()
                }
            }
            return
        }
        probeRetryCount = 0
        val g = latestGeometry
        // Use the user's finger position so large multi-column/multi-row cards target accurately.
        val c = gestures.dragCenter + gestures.fingerOffset

        fun inside(other: PlacedGridItem, insetFraction: Float): Boolean {
            val left = other.gridX * g.stepPx
            val top = other.gridY * g.stepPx
            val w = g.spanPx(other.spanX)
            val h = g.spanPx(other.spanY)
            val inset = minOf(w, h) * insetFraction
            return c.x in (left + inset)..(left + w - inset) && c.y in (top + inset)..(top + h - inset)
        }

        val blocked = swapMemory.blockedId
        if (blocked != null) {
            val b = latestPlacement.placed.firstOrNull { it.item.id == blocked }
            if (b == null || !inside(b, 0f)) swapMemory.blockedId = null
        }

        val hit = latestPlacement.placed.firstOrNull { other ->
            other.item.id != item.id && other.item.id != swapMemory.blockedId && inside(other, 0.12f)
        } ?: return
        val now = System.currentTimeMillis()
        if (now - swapMemory.clock > 220L) {
            val orderedIds = latestPlacement.placed.map { it.item.id }
            val from = orderedIds.indexOf(item.id)
            val to = orderedIds.indexOf(hit.item.id)
            if (from != -1 && to != -1 && from != to) {
                swapMemory.clock = now
                swapMemory.blockedId = hit.item.id
                vibrationManager?.vibrateTick()
                val reordered = orderedIds.toMutableList()
                reordered.removeAt(from)
                reordered.add(to.coerceIn(0, reordered.size), item.id)
                orderChanged = true
                co?.originOrderedIds = reordered
                currentOnReorder(reordered)
            }
        } else if (!swapRetryPending) {
            // Finger arrived inside a target during the anti-ping-pong
            // window and then stopped: no further drag events would ever
            // re-probe, so the swap (and the drop) would silently miss.
            swapRetryPending = true
            scope.launch {
                delay((220L - (now - swapMemory.clock)).coerceAtLeast(1L))
                swapRetryPending = false
                if (gestures.draggingId == item.id) probeReorder()
            }
        }
    }

    var showContextMenu by remember { mutableStateOf(false) }

    fun cancelDrag() {
        // System-cancelled gesture: revert. No finish (no home or section
        // move), no reorder commit; dropping the order override restores
        // host order. The tile animates back to its slot.
        vibrationManager?.vibrateError()
        dragActiveThisCell = false
        coordinator?.cancel()
        gestures.probe = null
        gestures.draggingId = null
        gestures.orderOverride = null
        orderChanged = false
        releaseFrom = gestures.dragCenter - baseCenter()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            gestures.settlingId = item.id
            settle.snapTo(1f)
            settle.animateTo(0f, spatialSpring())
            if (gestures.settlingId == item.id) gestures.settlingId = null
        }
    }

    fun endDrag(openMenuOrOptions: Boolean) {
        // Lift after an external cancel (back-press): the epoch effect may
        // already have reverted this cell (dragActiveThisCell false), or
        // not run yet (epoch advanced since pickup — then finish() would
        // no-op on the cleared coordinator while orderChanged still
        // looks committable). Either way: no second settle, no commit of
        // the cancelled order, no menu popped by the lift.
        val epochNow = coordinator?.cancelEpoch
        val externallyCancelled = epochNow != null && epochNow != cancelEpochAtDragStart
        if (!dragActiveThisCell || externallyCancelled) {
            val wasActive = dragActiveThisCell
            dragActiveThisCell = false
            if (externallyCancelled) {
                gestures.orderOverride = null
                orderChanged = false
                if (wasActive) {
                    // Epoch effect has not run yet (it will skip: dragActive
                    // is now false), so revert with its settle here instead.
                    releaseFrom = gestures.dragCenter - baseCenter()
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        gestures.settlingId = item.id
                        settle.snapTo(1f)
                        settle.animateTo(0f, spatialSpring())
                        if (gestures.settlingId == item.id) gestures.settlingId = null
                    }
                }
            }
            gestures.probe = null
            if (gestures.draggingId == item.id) gestures.draggingId = null
            return
        }
        dragActiveThisCell = false
        // Captured before finish(): the commitDragDrop path (when present)
        // already carried this origin order, so committing it again below
        // would double-write the reorder.
        val commitHandledOrder = coordinator?.originOrderedIds != null &&
            coordinator?.hasCommitDragDrop == true
        val crossed = coordinator?.finish(item.id) == true
        gestures.probe = null
        if (crossed) {
            vibrationManager?.vibrateSuccess()
            transferred = true
            gestures.draggingId = null
            // Persist same-home reorders made earlier in this drag. The
            // layout repository serializes reorder vs move writes, and its
            // reorder filters by current home, so the moved tile is excluded
            // and other tiles keep their new order either way round.
            if (orderChanged) {
                orderChanged = false
                if (!commitHandledOrder) currentOnCommit()
            }
            return
        }
        releaseFrom = gestures.dragCenter - baseCenter()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            gestures.settlingId = item.id
            settle.snapTo(1f)
            settle.animateTo(0f, spatialSpring())
            if (gestures.settlingId == item.id) gestures.settlingId = null
        }
        gestures.draggingId = null
        if (orderChanged) {
            orderChanged = false
            if (!commitHandledOrder) currentOnCommit()
        }
        if (openMenuOrOptions) {
            if (latestEditMode) {
                currentOnInspect(latestItem)
            } else {
                showContextMenu = true
            }
        }
    }

    // What the overlay draws while this tile is held (kept live so timers keep ticking).
    val ghostContent = remember(item.id) {
        val content: @Composable () -> Unit = {
            GridTileContent(
                item = latestItem,
                overrideSpanX = latestPlaced.spanX,
                overrideSpanY = latestPlaced.spanY,
                tool = latestTool,
                action = latestAction,
                data = latestData,
                isEditMode = true,
                showToolLabels = true,
                onNavigate = {},
                onExecuteAction = {},
                onInspectItem = {},
            )
        }
        content
    }

    val reorderModifier = if (GridItemCapabilities.forItem(item.itemType, item.refId).canMove) {
        Modifier.pointerInput(item.id) {
            var moved = false
            var attemptedMove = false
            var wasEditModeOnStart = false
            var dragBegun = false
            var downWindow = Offset.Zero
            var grabOffsetWindow = Offset.Zero

            // Cell-local -> window. LayoutCoordinates already accounts for
            // pager slide and scroll; the fallback (pre-first-layout) is the
            // band origin plus the cell's animated offset.
            fun toWindow(local: Offset): Offset {
                // localToWindow throws on a detached node; fall back instead.
                val coords = cellCoordinates?.takeIf { it.isAttached }
                return coords?.localToWindow(local)
                    ?: (gestures.gridOrigin +
                            Offset(animOffset.x.toFloat(), animOffset.y.toFloat()) + local)
            }

            fun beginActiveDrag(localPos: Offset): Boolean {
                if (dragBegun) return true
                // A resize in flight on this tile owns the finger, and a
                // second finger must not steal the coordinator mid-drag:
                // claiming either would run drag and resize against the
                // same pointer (and the loser's endDrag would clear the
                // winner's draggingId).
                if (gestures.resizingId != null) return false
                if (coordinator?.isDragging == true && coordinator.item?.id != item.id) return false
                val halfSize = Offset(animSize.width / 2f, animSize.height / 2f)
                val fingerWindow = toWindow(localPos)
                val tileWindowNow = toWindow(halfSize)
                grabOffsetWindow = fingerWindow - tileWindowNow
                dragBegun = true
                probeRetryCount = 0
                transferred = false
                gestures.dragCenter = tileWindowNow - gestures.gridOrigin
                gestures.fingerOffset = localPos - halfSize
                gestures.draggingId = item.id
                dragActiveThisCell = true
                cancelEpochAtDragStart = coordinator?.cancelEpoch ?: cancelEpochAtDragStart
                gestures.probe = { probeReorder() }
                swapMemory.blockedId = null
                coordinator?.begin(
                    item = latestItem,
                    // Ghost footprint from the placed span (the same source
                    // the landing slot draws from), not the still-animating
                    // cell size, which can lag a layout/span change.
                    size = IntSize(
                        latestGeometry.spanPx(latestPlaced.spanX).roundToInt(),
                        latestGeometry.spanPx(latestPlaced.spanY).roundToInt(),
                    ),
                    pointer = fingerWindow,
                    tileCenter = tileWindowNow,
                    ghost = ghostContent,
                )
                return true
            }

            detectDragGesturesAfterLongPress(
                onDragStart = { down ->
                    vibrationManager?.vibrateLongClick()
                    moved = false
                    attemptedMove = false
                    dragBegun = false
                    wasEditModeOnStart = latestEditMode
                    downWindow = toWindow(down)
                    if (wasEditModeOnStart) {
                        beginActiveDrag(down)
                    } else {
                        // Long-press enters edit mode but does NOT open the
                        // menu yet: onDragEnd opens it only if the drag never
                        // began (lift without move). Opening it here made menu
                        // and drag fight over the same lift.
                        onEnterEditMode()
                    }
                },
                onDragEnd = {
                    if (dragBegun) {
                        endDrag(openMenuOrOptions = !moved && !attemptedMove && wasEditModeOnStart)
                    } else if (!wasEditModeOnStart && !attemptedMove) {
                        showContextMenu = true
                    }
                },
                onDragCancel = {
                    if (dragBegun) {
                        cancelDrag()
                    }
                },
                onDrag = { change, _ ->
                    change.consume()
                    if (dragBegun && gestures.draggingId != item.id) return@detectDragGesturesAfterLongPress
                    // Window-anchored: change.position converted through the
                    // cell's current layout. Compose re-bases drag deltas
                    // into the current layout, so accumulating dragAmount
                    // would lose any layout shift (pager slide) and clobber
                    // the compensated centre on the first post-switch event.
                    val fingerWindowNow = toWindow(change.position)
                    if (!moved && (fingerWindowNow - downWindow).getDistance() > viewConfiguration.touchSlop) {
                        // Attempted move is tracked independently of begin
                        // success (menu gating uses it); moved/menu-dismiss
                        // only once the drag actually began, and a failed
                        // begin retries on the next onDrag.
                        attemptedMove = true
                        if (beginActiveDrag(change.position)) {
                            moved = true
                            showContextMenu = false
                        }
                    }
                    if (dragBegun && gestures.draggingId == item.id) {
                        val (pointerWin, tileWin, localCenter) = windowDragCenters(
                            fingerWindowNow, grabOffsetWindow, gestures.gridOrigin,
                        )
                        gestures.dragCenter = localCenter
                        coordinator?.move(pointerWin, tileWin)
                        if (moved) probeReorder()
                    }
                },
            )
        }
    } else {
        Modifier
    }

    // In edit mode a drag starts after a short press (like a home screen), instead of the full
    // long-press delay. Outside edit mode the system long-press timing is kept.
    val baseViewConfiguration = LocalViewConfiguration.current
    val cellViewConfiguration = remember(baseViewConfiguration, isEditMode) {
        if (isEditMode) {
            object : ViewConfiguration by baseViewConfiguration {
                override val longPressTimeoutMillis: Long get() = 200L
            }
        } else baseViewConfiguration
    }

    CompositionLocalProvider(LocalViewConfiguration provides cellViewConfiguration) {
        // ── Resize ghost: the footprint the tile will snap to, labelled with its size ──
        val preview = gestures.resizePreview
        if (isResizing && preview != null) {
            val ghostTarget = IntSize(
                geometry.spanPx(preview.first).roundToInt(),
                geometry.spanPx(preview.second).roundToInt(),
            )
            val ghostSize by animateIntSizeAsState(
                targetValue = ghostTarget,
                animationSpec = fastSpatialSpring(),
                label = "ghostSize",
            )
            Box(
                modifier = Modifier
                    .zIndex(25f)
                    .offset { animOffset }
                    .layout { measurable, _ ->
                        val p = measurable.measure(
                            Constraints.fixed(ghostSize.width.coerceAtLeast(0), ghostSize.height.coerceAtLeast(0))
                        )
                        layout(p.width, p.height) { p.place(0, 0) }
                    }
                    .clip(TileShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), TileShape),
                contentAlignment = Alignment.Center,
            ) {
                ExpressiveSurface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = stringResource(R.string.st_Grid_TileSize, preview.first, preview.second),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .zIndex(if (isDragging || isResizing || settle.isRunning) 20f else 1f)
                .offset { animOffset }
                .layout { measurable, _ ->
                    val p = measurable.measure(
                        Constraints.fixed(animSize.width.coerceAtLeast(0), animSize.height.coerceAtLeast(0))
                    )
                    layout(p.width, p.height) { p.place(0, 0) }
                }
                // Coordinates captured OUTSIDE graphicsLayer, so change.position
                // in the pointerInput below is untranslated local coords that
                // cellCoordinates.localToWindow can anchor to the window.
                .onGloballyPositioned { cellCoordinates = it }
                // pointerInput sits OUTSIDE graphicsLayer so the lifted tile never feeds back into its own deltas.
                .then(reorderModifier)
                .graphicsLayer {
                    val dragging = gestures.draggingId == item.id
                    val t = when {
                        dragging -> gestures.dragCenter - baseCenter()
                        settle.value > 0f -> releaseFrom * settle.value
                        else -> Offset.Zero
                    }
                    translationX = t.x
                    translationY = t.y
                    val entrance = appear.value
                    // Jiggle amplitude ramped by the grid: starts at 0 on edit
                    // entry and fades out on exit instead of teleporting.
                    // Phase is only read while the ramp is non-zero, so idle
                    // tiles outside edit mode pay no draw invalidation.
                    val jiggleAmp = jiggleProgress.value
                    val idleEdit = gestures.draggingId == null &&
                        gestures.resizingId == null && !perfOrReduced && jiggleAmp > 0.001f
                    val wobble = if (idleEdit) {
                        sin(jigglePhase.value + jiggleIndex * 0.85f) * jiggleAmp
                    } else {
                        0f
                    }
                    rotationZ = wobble * 0.35f
                    val s = tileScale * (1f + wobble * 0.004f) *
                        (0.92f + 0.08f * entrance) * (0.8f + 0.2f * removeProgress)
                    scaleX = s
                    scaleY = s
                    // With a coordinator attached the overlay draws the held tile; this one stays hidden.
                    val hidden = (coordinator != null && dragging) || transferred
                    alpha = if (hidden) 0f else entrance.coerceIn(0f, 1f) * dim * removeProgress
                    shadowElevation = if (coordinator != null) 0f else lift.toPx()
                    shape = TileShape
                    clip = false
                }
        ) {
            val tileData = if (item.itemType == GridItemType.WIDGET) {
                data
            } else {
                remember(data.musicViewModel, data.pdfViewModel) {
                    DashboardWidgetData(
                        featuredSuggestions = emptyList(),
                        showFeaturedReasons = false,
                        stats = DashboardStats(),
                        recentTools = emptyList(),
                        recentToolsRows = 1,
                        notes = emptyList(),
                        categories = emptyList(),
                        timerState = TimerState(),
                        stopwatchState = StopwatchState(),
                        pomodoroState = PomodoroState(),
                        recordingState = RecordingState(),
                        musicState = MusicUiState(),
                        musicViewModel = data.musicViewModel,
                        pdfViewModel = data.pdfViewModel,
                    )
                }
            }
            GridTileContent(
                item = item,
                overrideSpanX = placed.spanX,
                overrideSpanY = placed.spanY,
                tool = tool,
                action = action,
                data = tileData,
                isEditMode = isEditMode,
                showToolLabels = showToolLabels,
                onNavigate = onNavigate,
                onExecuteAction = onExecuteAction,
                onInspectItem = onInspectItem,
            )

            // Edit mode: top-left remove badge
            AnimatedVisibility(
                visible = isEditMode && !isDragging && !removing,
                enter = if (performanceMode || reducedMotion) scaleIn(tween(0)) + fadeIn(tween(0))
                else scaleIn(fastSpatialSpring()) + fadeIn(tween(260)),
                exit = if (performanceMode || reducedMotion) scaleOut(tween(0)) + fadeOut(tween(0))
                else scaleOut(fastSpatialSpring()) + fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                RemoveBadge(onClick = {
                    vibrationManager?.vibrateClick()
                    requestRemove()
                })
            }

            // Edit mode: bottom-right corner resize handle (backed by a disc so it reads on any tile colour)
            val capabilities = remember(item.itemType, item.refId) {
                GridItemCapabilities.forItem(item.itemType, item.refId)
            }
            val canResize = capabilities.canResize && (item.maxSpanX > item.minSpanX || item.maxSpanY > item.minSpanY)
            AnimatedVisibility(
                visible = isEditMode && canResize && !isDragging && !removing,
                enter = if (performanceMode || reducedMotion) scaleIn(tween(0)) + fadeIn(tween(0))
                else scaleIn(fastSpatialSpring()) + fadeIn(tween(260)),
                exit = if (performanceMode || reducedMotion) scaleOut(tween(0)) + fadeOut(tween(0))
                else scaleOut(fastSpatialSpring()) + fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                val gripColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                val resizeTileCd = stringResource(R.string.st_Grid_ResizeTile)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .semantics { contentDescription = resizeTileCd }
                        .pointerInput(item.id) {
                            var accum = Offset.Zero
                            var startSpan = 1 to 1
                            detectDragGestures(
                                onDragStart = {
                                    vibrationManager?.vibrateTick()
                                    // If this tile's long-press drag somehow
                                    // began first (held handle), revert it so
                                    // resize owns the pointer outright.
                                    if (gestures.draggingId == latestItem.id) cancelDrag()
                                    accum = Offset.Zero
                                    startSpan = latestPlaced.spanX to latestPlaced.spanY
                                    gestures.resizingId = latestItem.id
                                    gestures.resizePreview = startSpan
                                },
                                onDragEnd = {
                                    val result = gestures.resizePreview
                                    if (gestures.resizingId == latestItem.id &&
                                        result != null && result != startSpan
                                    ) {
                                        vibrationManager?.vibrateClick()
                                        currentOnResize(latestItem.id, result.first, result.second)
                                    }
                                    gestures.resizingId = null
                                    gestures.resizePreview = null
                                },
                                onDragCancel = {
                                    gestures.resizingId = null
                                    gestures.resizePreview = null
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    accum += dragAmount
                                    val g = latestGeometry
                                    val rawX = startSpan.first + (accum.x / g.stepPx).roundToInt()
                                    val rawY = startSpan.second + (accum.y / g.stepPx).roundToInt()
                                    val snapped = nearestPreset(
                                        item = latestItem,
                                        rawX = rawX,
                                        rawY = rawY,
                                        cols = g.cols,
                                        gridX = latestPlaced.gridX,
                                        fallback = startSpan,
                                    )
                                    if (snapped != gestures.resizePreview) {
                                        vibrationManager?.vibrateTick()
                                        gestures.resizePreview = snapped
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ExpressiveSurface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shadowElevation = 3.dp,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val r = 5.dp.toPx()
                            val c = Offset(size.width / 2f - 2.dp.toPx(), size.height / 2f - 2.dp.toPx())
                            drawArc(
                                color = gripColor,
                                startAngle = 0f,
                                sweepAngle = 90f,
                                useCenter = false,
                                topLeft = Offset(c.x - r, c.y - r),
                                size = Size(r * 2f, r * 2f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                }
            }

            // Compact Home-Screen Context Menu (long-press without dragging)
            val context = LocalContext.current
            val shortcutDef = remember(tool?.route) {
                tool?.route?.let { ToolShortcutDefinitions.findByRoute(it) }
            }
            ExpressiveDropdownMenu(
                expanded = showContextMenu,
                onDismissRequest = { showContextMenu = false },
                shape = DashShape.Card,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                if (tool != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.st_Dashboard_OpenUtility)) },
                        leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) },
                        onClick = {
                            showContextMenu = false
                            vibrationManager?.vibrateClick()
                            onNavigate(tool.route)
                        },
                    )
                    if (shortcutDef != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.lw_add_to_home)) },
                            leadingIcon = { Icon(Icons.Rounded.AddToHomeScreen, null) },
                            onClick = {
                                showContextMenu = false
                                vibrationManager?.vibrateTick()
                                ToolShortcutManager.requestPinShortcut(context, shortcutDef)
                            },
                        )
                    }
                    if (onCreateActionFromTool != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.st_Grid_CreateAction)) },
                            leadingIcon = { Icon(Icons.Rounded.Bolt, null) },
                            onClick = {
                                showContextMenu = false
                                vibrationManager?.vibrateClick()
                                onCreateActionFromTool.invoke(tool.route)
                            },
                        )
                    }
                } else if (action != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.st_Grid_RunActionMenu)) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                        onClick = {
                            showContextMenu = false
                            vibrationManager?.vibrateClick()
                            onExecuteAction(action)
                        },
                    )
                    if (onPinActionToHome != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.lw_add_to_home)) },
                            leadingIcon = { Icon(Icons.Rounded.AddToHomeScreen, null) },
                            onClick = {
                                showContextMenu = false
                                vibrationManager?.vibrateTick()
                                onPinActionToHome.invoke(action.id)
                            },
                        )
                    }
                }
                if (canResize) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.st_Grid_ResizeAndMove)) },
                        leadingIcon = { Icon(Icons.Rounded.OpenInFull, null) },
                        onClick = {
                            showContextMenu = false
                            onInspectItem(item)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.st_CtrlBar_EditGrid)) },
                    leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                    onClick = {
                        showContextMenu = false
                        onEnterEditMode()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.st_Grid_Remove), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        showContextMenu = false
                        vibrationManager?.vibrateClick()
                        requestRemove()
                    },
                )
            }
        }
    }
}

/** Identity helper so the resize callback can be wrapped by rememberUpdatedState without a lambda copy. */
private fun onResizeItems(f: (itemId: String, spanX: Int, spanY: Int) -> Unit) = f

// ─────────────────────────────────────────────────────────────────────────────
//  Tile content
// ─────────────────────────────────────────────────────────────────────────────

private enum class TileLayout { Compact, Wide, Large }

private fun tileLayoutFor(spanX: Int, spanY: Int): TileLayout = when {
    spanX == 1 && spanY == 1 -> TileLayout.Compact
    spanY == 1 -> TileLayout.Wide
    else -> TileLayout.Large
}

@Composable
private fun GridTileContent(
    item: DashboardGridItemEntity,
    overrideSpanX: Int = item.spanX,
    overrideSpanY: Int = item.spanY,
    tool: ToolItem?,
    action: CustomActionEntity?,
    data: DashboardWidgetData,
    isEditMode: Boolean,
    showToolLabels: Boolean,
    onNavigate: (String) -> Unit,
    onExecuteAction: (CustomActionEntity) -> Unit,
    onInspectItem: (DashboardGridItemEntity) -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    val perfOrReduced = LocalPerformanceMode.current || rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    // Corner morph kept as a param through TileSurface (see note below):
    // gating to a fixed corner in perf/reduced avoids per-frame shape
    // recomposition there. The interactionSource only feeds TOOL/ACTION
    // tiles (and the orphan placeholder), so WIDGET/SECTION_HEADER never
    // pressed it — the outer scale layer is applied only where it can move.
    val cornerDp by animateFloatAsState(
        targetValue = if (isPressed && !perfOrReduced) TilePressedCorner.value else TileCorner.value,
        animationSpec = if (perfOrReduced) snap() else fastSpatialSpring(),
        label = "morphCorner",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !perfOrReduced) 0.95f else 1f,
        animationSpec = if (perfOrReduced) snap() else fastSpatialSpring(),
        label = "morphScale",
    )
    val pressable = item.itemType == GridItemType.TOOL ||
        item.itemType == GridItemType.ACTION_BUTTON ||
        item.itemType == GridItemType.ACTION_WIDGET

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (pressable) Modifier.graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                } else Modifier
            )
    ) {
        when (item.itemType) {
            GridItemType.SECTION_HEADER -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = isEditMode) { onInspectItem(item) },
                    contentAlignment = Alignment.BottomStart,
                ) {
                    SectionHeaderText(
                        text = item.customLabel ?: item.refId,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }

            GridItemType.WIDGET -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(enabled = isEditMode) { onInspectItem(item) },
                ) {
                    DashboardWidgetContent(
                        refId = item.refId,
                        spanY = item.spanY,
                        data = data,
                        onNavigate = onNavigate,
                        isEditMode = isEditMode,
                    )
                }
            }

            GridItemType.TOOL -> {
                if (tool != null) {
                    ResizableToolTile(
                        tool = tool,
                        spanX = overrideSpanX,
                        spanY = overrideSpanY,
                        liveStatus = rememberToolLiveStatus(tool, data),
                        showToolLabels = showToolLabels,
                        cornerDp = cornerDp.dp,
                        interactionSource = interactionSource,
                        onClick = {
                            if (isEditMode) {
                                onInspectItem(item)
                            } else {
                                vibrationManager?.vibrateClick()
                                onNavigate(tool.route)
                            }
                        },
                    )
                }
            }

            GridItemType.ACTION_BUTTON, GridItemType.ACTION_WIDGET -> {
                if (action != null) {
                    ResizableActionTile(
                        action = action,
                        spanX = overrideSpanX,
                        spanY = overrideSpanY,
                        cornerDp = cornerDp.dp,
                        interactionSource = interactionSource,
                        data = data,
                        isEditMode = isEditMode,
                        onClick = {
                            if (isEditMode) {
                                onInspectItem(item)
                            } else {
                                vibrationManager?.vibrateClick()
                                onExecuteAction(action)
                            }
                        },
                    )
                } else {
                    // Orphaned tile (action deleted/imported away): render a
                    // visible placeholder instead of a dead blank cell, and
                    // let a tap open the options sheet so it can be removed.
                    val missingActionCd = stringResource(R.string.st_Grid_MissingActionCd)
                    ExpressiveSurface(
                        shape = RoundedCornerShape(cornerDp.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(cornerDp.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(),
                                onClick = { onInspectItem(item) },
                            )
                            .semantics { contentDescription = missingActionCd },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(DashSpace.S),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Bolt,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.st_Grid_MissingAction),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResizableToolTile(
    tool: ToolItem,
    spanX: Int,
    spanY: Int,
    liveStatus: String? = null,
    showToolLabels: Boolean = false,
    cornerDp: Dp,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
) {
    val isLive = liveStatus != null
    val sandboxed = isRouteSandboxed(tool.route)
    val liveInk = onAccent(tool.color)
    val iconTint by animateColorAsState(
        targetValue = if (isLive) liveInk else tool.color,
        animationSpec = effectsSpring(),
        label = "toolGlyph",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isLive) liveInk else MaterialTheme.colorScheme.onSurface,
        animationSpec = effectsSpring(),
        label = "toolTitle",
    )

    val shape = RoundedCornerShape(cornerDp)
    val containerColor by animateColorAsState(
        targetValue = if (isLive) tool.color else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = effectsSpring(),
        label = "toolContainer",
    )

    TileSurface(
        shape = shape,
        glassTint = if (isLive) tool.color.copy(alpha = 0.25f) else Color.Unspecified,
        containerColor = containerColor,
        interactionSource = interactionSource,
        onClick = onClick,
    ) {
      // Measured tile size drives the icon well, so the glyph scales with the
      // tile span (1x1/2x1/2x2/4x2) instead of a fixed 26-28dp everywhere.
      // The drag ghost renders through this same content, so it inherits this.
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val tileLayout = tileLayoutFor(spanX, spanY)
        val wellSize = toolTileIconWellSize(
            tileWidth = maxWidth,
            tileHeight = maxHeight,
            placement = when (tileLayout) {
                TileLayout.Compact -> ToolIconWellPlacement.Compact
                TileLayout.Wide -> ToolIconWellPlacement.Wide
                TileLayout.Large -> ToolIconWellPlacement.Large
            },
            labelled = showToolLabels || isLive,
        )
        when (tileLayout) {
            TileLayout.Compact -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            // Trimmed vertical padding (was DashSpace.S) so the
                            // labelled well + label fit small 1x1 tiles; the
                            // well sizing in ToolIconWell.kt reserves for this.
                            .padding(horizontal = DashSpace.S, vertical = DashSpace.Xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ToolIconWell(icon = tool.icon, wellSize = wellSize, tint = iconTint)
                        if (showToolLabels || isLive) {
                            Spacer(Modifier.height(6.dp))
                            AutoMarqueeText(
                                text = liveStatus ?: stringResource(tool.titleRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = titleColor,
                                textAlign = TextAlign.Center,
                                marqueeThreshold = 10,
                                fadingEdge = 8.dp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (sandboxed) {
                        SpoofSandboxStar(
                            Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                    }
                    if (isLive) {
                        LiveDot(
                            color = liveInk,
                            modifier = Modifier
                                .align(if (sandboxed) Alignment.TopStart else Alignment.TopEnd)
                                .padding(10.dp),
                        )
                    }
                }
            }
            TileLayout.Wide -> {
              Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = DashSpace.L),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolIconWell(icon = tool.icon, wellSize = wellSize, tint = iconTint)
                    Spacer(Modifier.width(DashSpace.M))
                    Column(modifier = Modifier.weight(1f)) {
                        AutoMarqueeText(
                            text = stringResource(tool.titleRes),
                            style = MaterialTheme.typography.titleSmall,
                            color = titleColor,
                            marqueeThreshold = 18,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val subtitle = liveStatus ?: if (spanX >= 3) stringResource(tool.descriptionRes) else null
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isLive) liveInk.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (isLive) {
                        LiveDot(color = liveInk)
                    }
                }
                if (sandboxed) {
                    SpoofSandboxStar(
                        Modifier.align(Alignment.TopEnd).padding(horizontal = DashSpace.S, vertical = 6.dp),
                    )
                }
              }
            }
            TileLayout.Large -> {
              Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DashSpace.L),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        ToolIconWell(icon = tool.icon, wellSize = wellSize, tint = iconTint)
                        if (isLive) {
                            ExpressiveSurface(
                                shape = CircleShape,
                                color = liveInk.copy(alpha = 0.18f),
                            ) {
                                Text(
                                    text = liveStatus ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = liveInk,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = DashSpace.S, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Column {
                        AutoMarqueeText(
                            text = stringResource(tool.titleRes),
                            style = MaterialTheme.typography.titleSmall,
                            color = titleColor,
                            marqueeThreshold = 18,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (spanX >= 3) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(tool.descriptionRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isLive) liveInk.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (sandboxed) {
                    // Below the live-status pill, which owns the top-right slot.
                    SpoofSandboxStar(
                        Modifier.align(Alignment.TopEnd).padding(end = DashSpace.L, top = 44.dp),
                    )
                }
              }
            }
        }
      }
    }
}

@Composable
private fun ResizableActionTile(
    action: CustomActionEntity,
    spanX: Int,
    spanY: Int,
    cornerDp: Dp,
    interactionSource: MutableInteractionSource,
    data: DashboardWidgetData,
    isEditMode: Boolean = false,
    onClick: () -> Unit,
) {
    // colorHex 0 is an unset accent (transparent): fall back to primary ink
    // surface instead of rendering an invisible white-on-transparent tile.
    val accent = if (action.colorHex != 0L) Color(action.colorHex) else MaterialTheme.colorScheme.primary
    val ink = onAccent(accent)
    val icon = DashboardIconCatalog.resolve(action.iconName, Icons.Rounded.Bolt)
    val sandboxed = isRouteSandboxed(action.toolRoute)
    val displayTitle = action.title.ifBlank {
        action.subtitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.st_Grid_Action)
    }
    // Live state mirrors the tool tile (rememberToolLiveStatus): timer,
    // pomodoro, stopwatch, music and recorder actions report their running
    // state instead of the static subtitle.
    val liveSubtitle: String? = when {
        action.actionTypeId.startsWith("timer") && data.timerState.isRunning ->
            stringResource(R.string.st_Grid_ClockRunning, formatClock(data.timerState.remainingTime))
        action.actionTypeId.startsWith("pomodoro") && data.pomodoroState.isRunning ->
            stringResource(R.string.st_Grid_ClockRunning, formatClock(data.pomodoroState.remainingTime))
        action.actionTypeId.startsWith("stopwatch") && data.stopwatchState.isRunning ->
            formatClock(data.stopwatchState.elapsedTime)
        action.actionTypeId.startsWith("music") && data.musicState.isPlaying ->
            data.musicState.currentTrack?.title ?: stringResource(R.string.st_Grid_Playing)
        action.actionTypeId.startsWith("recorder") && data.recordingState.isRecording ->
            stringResource(R.string.st_VoiceRecorderScreen_r1e3)
        else -> null
    }
    val subtitle = liveSubtitle
        ?: action.subtitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.st_Dashboard_TapToRun)
    val tileSemantics = if (isEditMode) {
        stringResource(R.string.st_Grid_ActionOptionsCd, displayTitle)
    } else {
        stringResource(R.string.st_Grid_TitleSubtitleCd, displayTitle, subtitle)
    }

    val shape = RoundedCornerShape(cornerDp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics(mergeDescendants = true) { contentDescription = tileSemantics },
    ) {
        TileSurface(
            shape = shape,
            glassTint = accent.copy(alpha = 0.25f),
            containerColor = accent,
            interactionSource = interactionSource,
            onClick = onClick,
        ) {
            when (tileLayoutFor(spanX, spanY)) {
                TileLayout.Compact -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(DashSpace.S),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(icon, null, tint = ink, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(6.dp))
                            // One line only at 1x1: live text replaces the
                            // title, matching ResizableToolTile compact.
                            Text(
                                text = liveSubtitle ?: displayTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (sandboxed) {
                            SpoofSandboxStar(
                                Modifier.align(Alignment.TopEnd).padding(6.dp),
                            )
                        }
                    }
                }
                TileLayout.Wide -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = DashSpace.L),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, null, tint = ink, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(DashSpace.M))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ink.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(Icons.Rounded.PlayArrow, null, tint = ink)
                        }
                        if (sandboxed) {
                            SpoofSandboxStar(
                                Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
                            )
                        }
                    }
                }
                TileLayout.Large -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(DashSpace.L),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(icon, null, tint = ink, modifier = Modifier.size(36.dp))
                                ExpressiveSurface(
                                    shape = CircleShape,
                                    color = ink.copy(alpha = 0.22f),
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = ink, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Column {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ink.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (sandboxed) {
                            // Below the play affordance, which owns the top-right slot.
                            SpoofSandboxStar(
                                Modifier.align(Alignment.TopEnd).padding(end = DashSpace.L, top = 52.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Item options sheet
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SizeGlyph(spanX: Int, spanY: Int, color: Color, cell: Float = 6f) {
    val gap = 2f
    Canvas(
        modifier = Modifier.size(
            width = (spanX * cell + (spanX - 1) * gap).dp,
            height = (spanY * cell + (spanY - 1) * gap).dp,
        )
    ) {
        val cellPx = cell.dp.toPx()
        val gapPx = gap.dp.toPx()
        for (x in 0 until spanX) {
            for (y in 0 until spanY) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x * (cellPx + gapPx), y * (cellPx + gapPx)),
                    size = Size(cellPx, cellPx),
                    cornerRadius = CornerRadius(1.5.dp.toPx()),
                )
            }
        }
    }
}

/** One selectable size: proportional glyph over its label. Settles up slightly when chosen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GridItemOptionsSheet(
    item: DashboardGridItemEntity,
    homes: List<DashboardHomeEntity>,
    sections: List<com.frerox.toolz.data.dashboard.DashboardSectionEntity> = emptyList(),
    maxCols: Int,
    recentToolsRows: Int = 1,
    onRecentToolsRowsChange: (Int) -> Unit = {},
    toolTitle: String? = null,
    toolItem: ToolItem? = null,
    actionTitle: String? = null,
    matchedAction: com.frerox.toolz.data.dashboard.CustomActionEntity? = null,
    stats: DashboardStats = DashboardStats(),
    featuredShowReasons: Boolean = true,
    onToggleFeaturedReasons: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onResize: (spanX: Int, spanY: Int) -> Unit,
    onMoveStep: (delta: Int) -> Unit,
    onMoveToHome: (targetHomeId: String) -> Unit,
    onMoveToSection: (targetSectionId: String) -> Unit = {},
    onRemove: () -> Unit,
    onEnterEditMode: () -> Unit,
    onOpenToolOrNotes: (() -> Unit)? = null,
    onOpenBattery: (() -> Unit)? = null,
    onOpenDeviceInfo: (() -> Unit)? = null,
    onExecuteAction: (() -> Unit)? = null,
    onEditAction: (() -> Unit)? = null,
    onCreateActionFromTool: ((String) -> Unit)? = null,
    onPinActionToHome: ((String) -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val perf = LocalPerformanceMode.current
    val optionsScrollState = rememberScrollState()
    val vibrationManager = LocalVibrationManager.current
    val capabilities = remember(item.itemType, item.refId) {
        GridItemCapabilities.forItem(item.itemType, item.refId)
    }
    val homeSections = remember(sections, item.homeId) {
        sections.filter { it.homeId == item.homeId }.sortedBy { it.sortOrder }
    }
    val generalTitle = stringResource(R.string.st_Grid_General)
    val currentSectionTitle = remember(homeSections, item.sectionId, generalTitle) {
        homeSections.firstOrNull { it.id == item.sectionId }?.title ?: generalTitle
    }
    val homeTitle = stringResource(R.string.st_Dashboard_Tab_Home)
    val currentHomeTitle = remember(homes, item.homeId, homeTitle) {
        homes.firstOrNull { it.id == item.homeId }?.title ?: homeTitle
    }

    val isStats = item.itemType == GridItemType.WIDGET && item.refId == DashboardWidgetRef.STATS
    val isNotes = item.itemType == GridItemType.WIDGET && item.refId == DashboardWidgetRef.QUICK_NOTES
    val isFeatured = item.itemType == GridItemType.WIDGET && item.refId == DashboardWidgetRef.FEATURED
    val isRecentTools = item.itemType == GridItemType.WIDGET && item.refId == DashboardWidgetRef.RECENT_TOOLS
    val isTool = item.itemType == GridItemType.TOOL
    val isAction = item.itemType == GridItemType.ACTION_BUTTON || item.itemType == GridItemType.ACTION_WIDGET

    val sheetTitle = when {
        isStats -> stringResource(R.string.st_Grid_SystemStats)
        isNotes -> stringResource(R.string.st_Grid_WidgetQuickNotes)
        isFeatured -> stringResource(R.string.st_Grid_FeaturedForYou)
        isRecentTools -> stringResource(R.string.st_Grid_RecentlyUsed)
        isTool -> toolTitle ?: item.customLabel ?: item.refId
        isAction -> matchedAction?.title ?: actionTitle ?: item.customLabel ?: stringResource(R.string.st_Grid_Action)
        else -> item.customLabel ?: item.refId
    }
    val sheetSubtitle = when {
        isStats -> stringResource(R.string.st_Grid_StatsSubtitle, stats.batteryLevel, stats.storageAvailableGb.toInt())
        isNotes -> stringResource(R.string.st_Grid_NotesSubtitle, currentSectionTitle)
        isFeatured -> stringResource(R.string.st_Grid_FeaturedSubtitle, currentSectionTitle)
        isRecentTools -> pluralStringResource(
            R.plurals.st_Grid_RecentRowsCount,
            recentToolsRows, recentToolsRows, currentSectionTitle
        )
        isAction && matchedAction == null -> stringResource(R.string.st_Grid_MissingActionSubtitle, currentHomeTitle, currentSectionTitle)
        isAction && matchedAction != null -> stringResource(
            R.string.st_Grid_ActionSubtitle,
            matchedAction.subtitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.st_Dashboard_TapToRun),
            currentSectionTitle
        )
        isTool && toolItem != null -> stringResource(toolItem.descriptionRes)
        else -> stringResource(R.string.st_Grid_ActionSubtitle, currentHomeTitle, currentSectionTitle)
    }
    val headerIcon = when {
        isStats -> Icons.Rounded.Insights
        isNotes -> Icons.Rounded.StickyNote2
        isFeatured -> Icons.Rounded.AutoAwesome
        isRecentTools -> Icons.Rounded.History
        isTool && toolItem != null -> toolItem.icon
        isAction && matchedAction != null -> DashboardIconCatalog.resolve(matchedAction.iconName)
        isAction -> Icons.Rounded.Bolt
        else -> Icons.Rounded.Tune
    }
    val accentColor = when {
        isTool && toolItem != null -> toolItem.color
        isAction && matchedAction != null && matchedAction.colorHex != 0L -> Color(matchedAction.colorHex)
        isNotes -> Color(0xFFFBC02D)
        isStats -> cs.tertiary
        isRecentTools -> cs.secondary
        else -> cs.primary
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = cs.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(max = 600.dp)
                .let {
                    if (perf) it
                    else it.fadingEdges(optionsScrollState, top = 16.dp, bottom = 28.dp)
                }
                .verticalScroll(optionsScrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ── Element-adaptive Hero Header ────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(headerIcon, null, tint = accentColor, modifier = Modifier.size(toolIconSizeForWell(48.dp)))
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sheetTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = sheetSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val primaryCta: Pair<String, () -> Unit>? = when {
                    isTool && onOpenToolOrNotes != null -> stringResource(R.string.st_Grid_Open) to {
                        onDismiss()
                        onOpenToolOrNotes()
                    }
                    isNotes && onOpenToolOrNotes != null -> stringResource(R.string.st_Grid_Open) to {
                        onDismiss()
                        onOpenToolOrNotes()
                    }
                    isAction && matchedAction != null && onExecuteAction != null -> stringResource(R.string.st_Grid_Run) to {
                        onDismiss()
                        onExecuteAction()
                    }
                    else -> null
                }
                if (primaryCta != null) {
                    Spacer(Modifier.width(10.dp))
                    com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            primaryCta.second()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentColor.copy(alpha = 0.16f),
                            contentColor = accentColor,
                        ),
                    ) {
                        Text(primaryCta.first, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ── Element-specific adaptive controls ──────────────────────────
            if (isRecentTools) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.st_Grid_VisibleRows),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurfaceVariant,
                    )
                    ExpressiveSurface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            (1..4).forEach { rows ->
                                val selected = recentToolsRows == rows
                                ExpressiveSurface(
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        onRecentToolsRowsChange(rows)
                                    },
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = CircleShape,
                                    color = if (selected) cs.primary else Color.Transparent,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(R.string.st_Grid_VisibleRowsValue, rows),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isFeatured && onToggleFeaturedReasons != null) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                ) {
                    ExpressiveListItem(
                        headlineContent = { Text(stringResource(R.string.st_Grid_ShowPickReasons), fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(stringResource(R.string.st_Grid_ShowPickReasonsDesc)) },
                        trailingContent = {
                            com.frerox.toolz.ui.components.ExpressiveSwitch(
                                checked = featuredShowReasons,
                                onCheckedChange = {
                                    vibrationManager?.vibrateTick()
                                    onToggleFeaturedReasons()
                                },
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }

            if (isStats && (onOpenBattery != null || onOpenDeviceInfo != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onOpenBattery != null) {
                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                            onClick = {
                                vibrationManager?.vibrateClick()
                                onDismiss()
                                onOpenBattery()
                            },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = DashShape.Tile,
                        ) {
                            Icon(Icons.Rounded.BatteryChargingFull, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_DeviceInfoScreen_g3h4), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (onOpenDeviceInfo != null) {
                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                            onClick = {
                                vibrationManager?.vibrateClick()
                                onDismiss()
                                onOpenDeviceInfo()
                            },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = DashShape.Tile,
                        ) {
                            Icon(Icons.Rounded.Storage, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.lw_storage), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (isAction && matchedAction != null && onEditAction != null) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                ) {
                    ExpressiveListItem(
                        headlineContent = { Text(stringResource(R.string.st_Grid_EditInActionsStudio), fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(stringResource(R.string.st_Grid_EditInActionsStudioDesc)) },
                        leadingContent = { Icon(Icons.Rounded.Tune, null, tint = accentColor) },
                        trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            vibrationManager?.vibrateClick()
                            onDismiss()
                            onEditAction()
                        },
                    )
                }
            }

            if (isAction && matchedAction != null && onPinActionToHome != null) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                ) {
                    ExpressiveListItem(
                        headlineContent = { Text(stringResource(R.string.lw_add_to_home), fontWeight = FontWeight.SemiBold) },
                        leadingContent = { Icon(Icons.Rounded.AddToHomeScreen, null, tint = accentColor) },
                        trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            vibrationManager?.vibrateClick()
                            onDismiss()
                            onPinActionToHome.invoke(matchedAction.id)
                        },
                    )
                }
            }

            if (isTool && onCreateActionFromTool != null) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                ) {
                    ExpressiveListItem(
                        headlineContent = { Text(stringResource(R.string.st_Grid_CreateAction), fontWeight = FontWeight.SemiBold) },
                        leadingContent = { Icon(Icons.Rounded.Bolt, null, tint = accentColor) },
                        trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            vibrationManager?.vibrateClick()
                            onDismiss()
                            onCreateActionFromTool.invoke(item.refId)
                        },
                    )
                }
            }

            // ── Size ────────────────────────────────────────────────────────
            // The only non-drag resize path (the corner handle needs a
            // precise drag). Recent-tools is excluded: its
            // height comes from the rows setting above, not stored span.
            val sizePresets = remember(item.id, item.spanX, item.spanY, maxCols) {
                validSizePresetsFor(item, maxCols)
            }
            if (capabilities.canResize && !isRecentTools && sizePresets.size > 1) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.st_Grid_Size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            sizePresets.forEach { (sx, sy) ->
                                com.frerox.toolz.ui.components.ExpressiveFilterChip(
                                    selected = item.spanX == sx && item.spanY == sy,
                                    onClick = {
                                        vibrationManager?.vibrateTick()
                                        onResize(sx, sy)
                                    },
                                    label = { Text(stringResource(R.string.st_Grid_SizePreset, sx, sy)) },
                                )
                            }
                        }
                    }
                }
            }

            // ── Placement (Order, Section, Home) ────────────────────────────
            if (capabilities.canMove || homeSections.size > 1 || homes.size > 1) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainer,
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (capabilities.canMove) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.st_Grid_Order), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = stringResource(R.string.st_Grid_ShiftWithin, currentSectionTitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ToolzTonalExpressiveIconButton(
                                        onClick = {
                                            vibrationManager?.vibrateTick()
                                            onMoveStep(-1)
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.st_Grid_MoveEarlier), modifier = Modifier.size(18.dp))
                                    }
                                    ToolzTonalExpressiveIconButton(
                                        onClick = {
                                            vibrationManager?.vibrateTick()
                                            onMoveStep(1)
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.st_Grid_MoveLater), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        if (homeSections.size > 1) {
                            if (capabilities.canMove) ExpressiveDivider(color = cs.outlineVariant.copy(alpha = 0.2f))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.st_Grid_Section),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurfaceVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    homeSections.forEach { sec ->
                                        com.frerox.toolz.ui.components.ExpressiveFilterChip(
                                            selected = item.sectionId == sec.id,
                                            onClick = {
                                                vibrationManager?.vibrateClick()
                                                onMoveToSection(sec.id)
                                                onDismiss()
                                            },
                                            label = { Text(sec.title) },
                                        )
                                    }
                                }
                            }
                        }

                        if (homes.size > 1) {
                            if (capabilities.canMove || homeSections.size > 1) {
                                ExpressiveDivider(color = cs.outlineVariant.copy(alpha = 0.2f))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.st_Grid_MoveToHome),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurfaceVariant,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    homes.filter { it.id != item.homeId }.forEach { home ->
                                        ExpressiveAssistChip(
                                            onClick = {
                                                vibrationManager?.vibrateClick()
                                                onMoveToHome(home.id)
                                                onDismiss()
                                            },
                                            label = { Text(home.title) },
                                            leadingIcon = {
                                                Icon(
                                                    DashboardIconCatalog.resolve(home.iconName),
                                                    null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Bottom Actions: Arrange Grid / Remove ───────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                    onClick = {
                        vibrationManager?.vibrateClick()
                        onEnterEditMode()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = DashShape.Tile,
                ) {
                    Icon(Icons.Rounded.DragIndicator, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.st_Grid_ArrangeGrid), fontWeight = FontWeight.SemiBold)
                }

                if (capabilities.canRemove) {
                    com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            onRemove()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = DashShape.Tile,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = cs.errorContainer.copy(alpha = 0.72f),
                            contentColor = cs.onErrorContainer,
                        ),
                    ) {
                        Icon(
                            if (isNotes) Icons.Rounded.VisibilityOff else Icons.Rounded.DeleteOutline,
                            null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (isNotes) R.string.st_Onboarding_Access_Hide else R.string.st_Grid_Remove), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Add to Home sheet
//  Stays open so several things can be added in one go; each pick confirms with
//  a check (or ×n when added repeatedly) and "Done" closes it.
// ─────────────────────────────────────────────────────────────────────────────

private data class WidgetOption(
    val ref: String,
    @androidx.annotation.StringRes val labelRes: Int,
    @androidx.annotation.StringRes val subtitleRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val spanX: Int,
    val spanY: Int,
)

@Composable
private fun AddedBadge(count: Int, color: Color, modifier: Modifier = Modifier) {
    val performanceMode = LocalPerformanceMode.current
    AnimatedVisibility(
        visible = count > 0,
        enter = if (performanceMode) scaleIn(tween(0)) + fadeIn(tween(0))
        else scaleIn(fastSpatialSpring()) + fadeIn(tween(240)),
        exit = if (performanceMode) scaleOut(tween(0)) + fadeOut(tween(0))
        else scaleOut(fastSpatialSpring()) + fadeOut(tween(200)),
        modifier = modifier,
    ) {
        ExpressiveSurface(
            shape = CircleShape,
            color = color,
            contentColor = Color.White,
            modifier = Modifier.size(18.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (count > 1) {
                    Text(stringResource(R.string.st_Grid_AddedCount, count), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PickerTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    label: String,
    tonal: Boolean = false,
    count: Int = 0,
    allowRepeat: Boolean = false,
    iconTint: Color? = null,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isAdded = count > 0
    val container = when {
        isAdded -> color.copy(alpha = 0.14f)
        tonal -> color.copy(alpha = 0.11f)
        else -> cs.surfaceContainerHigh
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        ExpressiveSurface(
            shape = DashShape.Tile,
            color = container,
            border = BorderStroke(
                width = if (isAdded) 1.25.dp else 0.75.dp,
                color = if (isAdded) color.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.18f),
            ),
            modifier = Modifier
                .fillMaxSize()
                .then(if (isAdded && !allowRepeat) Modifier else Modifier.bouncyClick { onClick() }),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier.size(38.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint ?: color,
                        // Box above is a fixed 38dp footprint, so the glyph is
                        // the shared fraction of it (23.6dp, was 20dp); no fill.
                        modifier = Modifier.size(toolIconSizeForWell(38.dp)),
                    )
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isAdded) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isAdded) cs.onSurface.copy(alpha = 0.78f) else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        AddedBadge(
            count = count,
            color = color,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToHomeSheet(
    home: DashboardHomeEntity,
    sections: List<com.frerox.toolz.data.dashboard.DashboardSectionEntity> = emptyList(),
    existingItems: List<DashboardGridItemEntity> = emptyList(),
    initialSectionId: String? = null,
    allTools: List<ToolItem>,
    customActions: List<CustomActionEntity>,
    onDismiss: () -> Unit,
    onAddItem: (itemType: String, refId: String, spanX: Int, spanY: Int, customLabel: String?, sectionId: String?) -> Unit,
    onOpenActionsStudio: () -> Unit,
    density: String = DashboardDensity.MIXED,
) {
    val cs = MaterialTheme.colorScheme
    val vibrationManager = LocalVibrationManager.current
    val performanceMode = LocalPerformanceMode.current
    val context = LocalContext.current
    var tab by remember { mutableStateOf("TOOLS") }
    var search by remember { mutableStateOf("") }
    val added = remember { mutableStateMapOf<String, Int>() }
    val totalAdded = added.values.sum()
    val orderedSections = remember(sections) { sections.sortedBy { it.sortOrder } }
    val existingToolRoutes = remember(existingItems) {
        existingItems.filter { it.itemType == GridItemType.TOOL }.mapTo(HashSet()) { it.refId }
    }
    val existingActionCounts = remember(existingItems) {
        existingItems
            .filter { it.itemType == GridItemType.ACTION_BUTTON || it.itemType == GridItemType.ACTION_WIDGET }
            .groupingBy { it.refId }
            .eachCount()
    }
    var selectedSectionId by remember(home.id, initialSectionId) {
        mutableStateOf(
            initialSectionId?.takeIf { id -> orderedSections.any { it.id == id } }
                ?: orderedSections.firstOrNull { it.isSeededGeneral() }?.id
                ?: orderedSections.firstOrNull { it.title.equals("General", ignoreCase = true) }?.id
                ?: orderedSections.firstOrNull()?.id
        )
    }
    val selectedSectionTitle = remember(orderedSections, selectedSectionId) {
        orderedSections.firstOrNull { it.id == selectedSectionId }?.title
    }

    fun add(key: String, itemType: String, refId: String, spanX: Int, spanY: Int) {
        vibrationManager?.vibrateClick()
        onAddItem(itemType, refId, spanX, spanY, null, selectedSectionId)
        added[key] = (added[key] ?: 0) + 1
    }

    val labeledTools = remember(allTools, context) {
        allTools.map { it to context.getString(it.titleRes) }
    }
    val filteredTools = remember(labeledTools, search) {
        val q = search.trim()
        if (q.isEmpty()) labeledTools
        else labeledTools.filter { (tool, title) ->
            title.contains(q, ignoreCase = true) || tool.route.contains(q, ignoreCase = true)
        }
    }
    val filteredActions = remember(customActions, search) {
        val q = search.trim()
        if (q.isEmpty()) customActions
        else customActions.filter { action ->
            action.title.contains(q, ignoreCase = true) ||
                (action.subtitle ?: "").contains(q, ignoreCase = true) ||
                action.toolRoute.contains(q, ignoreCase = true)
        }
    }
    val widgetOptions = remember {
        listOf(
            WidgetOption(DashboardWidgetRef.FEATURED, R.string.st_Grid_WidgetFeatured, R.string.st_Grid_WidgetFeaturedDesc, Icons.Rounded.AutoAwesome, 4, 2),
            WidgetOption(DashboardWidgetRef.STATS, R.string.st_Grid_WidgetStats, R.string.st_Grid_WidgetStatsDesc, Icons.Rounded.Speed, 4, 1),
            WidgetOption(DashboardWidgetRef.RECENT_TOOLS, R.string.st_Grid_WidgetRecentTools, R.string.st_Grid_WidgetRecentToolsDesc, Icons.Rounded.History, 4, 1),
            WidgetOption(DashboardWidgetRef.QUICK_NOTES, R.string.st_Grid_WidgetQuickNotes, R.string.st_Grid_WidgetQuickNotesDesc, Icons.Rounded.StickyNote2, 4, 2),
        )
    }
    val tabs = remember { listOf("TOOLS" to R.string.st_Grid_TabTools, "WIDGETS" to R.string.st_Grid_TabWidgets, "ACTIONS" to R.string.st_Grid_TabActions) }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = cs.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.st_Grid_AddToTitle, home.title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val targetHint = selectedSectionTitle?.let { stringResource(R.string.st_Grid_SectionHint, it) }
                        ?: stringResource(R.string.st_Grid_TapToAdd)
                    val statusHint = when (totalAdded) {
                        0 -> stringResource(R.string.st_Grid_HintTapAnyTile, targetHint)
                        1 -> stringResource(R.string.st_Grid_HintOneAdded, targetHint)
                        else -> stringResource(R.string.st_Grid_HintManyAdded, targetHint, totalAdded)
                    }
                    Text(
                        text = statusHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (totalAdded > 0) cs.primary else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.lw_done), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, (k, label) ->
                    SegmentedButton(
                        selected = tab == k,
                        onClick = {
                            vibrationManager?.vibrateTick()
                            tab = k
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        label = { Text(stringResource(label), fontWeight = FontWeight.SemiBold) },
                    )
                }
            }

            if (orderedSections.size > 1) {
                Spacer(Modifier.height(10.dp))
                val sectionScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .let {
                            if (performanceMode) it
                            else it.horizontalFadingEdges(sectionScroll, left = 16.dp, right = 16.dp)
                        }
                        .horizontalScroll(sectionScroll),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    orderedSections.forEach { sec ->
                        val selected = selectedSectionId == sec.id
                        com.frerox.toolz.ui.components.ExpressiveFilterChip(
                            selected = selected,
                            onClick = {
                                vibrationManager?.vibrateTick()
                                selectedSectionId = sec.id
                            },
                            shape = CircleShape,
                            label = {
                                Text(
                                    text = sec.title,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = tab == "TOOLS" || tab == "ACTIONS",
                enter = expandVertically(spatialSpring()) + fadeIn(tween(200)),
                exit = shrinkVertically(spatialSpring()) + fadeOut(tween(150)),
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    ExpressiveOutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(stringResource(if (tab == "ACTIONS") R.string.st_Grid_SearchActions else R.string.st_Grid_SearchTools)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = cs.onSurfaceVariant) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                ExpressiveIconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.cd_Whisper_ClearSearch))
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(if (tab == "WIDGETS") 2 else 4),
                horizontalArrangement = Arrangement.spacedBy(DashSpace.S),
                verticalArrangement = Arrangement.spacedBy(DashSpace.S),
                contentPadding = PaddingValues(top = DashSpace.Xs, bottom = DashSpace.Xl),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .let {
                        if (performanceMode) it
                        else it.fadingEdges(gridState, top = 16.dp, bottom = 32.dp)
                    },
            ) {
                when (tab) {
                    "TOOLS" -> {
                        if (filteredTools.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                Text(
                                    text = stringResource(R.string.st_Dashboard_NoToolsMatch, search),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                )
                            }
                        }
                        gridItems(
                            items = filteredTools,
                            key = { (tool, _) -> tool.route },
                            contentType = { "tool" },
                        ) { (tool, label) ->
                            val key = "tool:${tool.route}"
                            val alreadyAdded = tool.route in existingToolRoutes || added.containsKey(key)
                            PickerTile(
                                icon = tool.icon,
                                color = tool.color,
                                label = label,
                                count = if (alreadyAdded) 1 else 0,
                                onClick = {
                                    if (!alreadyAdded) {
                                        val (sx, sy) = DashboardDensity.spanFor(GridItemType.TOOL, tool.route, density)
                                        add(key, GridItemType.TOOL, tool.route, sx, sy)
                                    }
                                },
                            )
                        }
                    }

                    "WIDGETS" -> {
                        gridItems(
                            items = widgetOptions,
                            key = { it.ref },
                            contentType = { "widget" },
                        ) { option ->
                            val key = "widget:${option.ref}"
                            val count = added[key] ?: 0
                            Box(modifier = Modifier.fillMaxWidth()) {
                                ExpressiveSurface(
                                    shape = DashShape.Card,
                                    color = cs.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.2f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClick {
                                            add(key, GridItemType.WIDGET, option.ref, option.spanX, option.spanY)
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                option.icon,
                                                null,
                                                tint = cs.primary,
                                                modifier = Modifier.size(24.dp),
                                            )
                                            SizeGlyph(
                                                spanX = option.spanX,
                                                spanY = option.spanY,
                                                color = cs.onSurfaceVariant,
                                            )
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            text = stringResource(option.labelRes),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(option.subtitleRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                AddedBadge(
                                    count = count,
                                    color = cs.primary,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp),
                                )
                            }
                        }
                    }

                    "ACTIONS" -> {
                        item(span = { GridItemSpan(maxLineSpan) }, contentType = "create_action") {
                            com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                                onClick = {
                                    onDismiss()
                                    onOpenActionsStudio()
                                },
                                shape = DashShape.Card,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Bolt, null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.st_Grid_CreateCustomAction))
                            }
                        }
                        if (customActions.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, contentType = "empty_actions") {
                                Text(
                                    text = stringResource(R.string.st_Grid_ActionsYouCreate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                )
                            }
                        } else if (filteredActions.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, contentType = "no_match_actions") {
                                Text(
                                    text = stringResource(R.string.st_Grid_NoActionsMatch, search),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                )
                            }
                        }
                        gridItems(
                            items = filteredActions,
                            key = { it.id },
                            contentType = { "action" },
                        ) { action ->
                            val key = "action:${action.id}"
                            // Badge counts copies already on this Home plus
                            // this session's adds; repeats stay tappable so
                            // the same action can sit in several sections.
                            val count = (existingActionCounts[action.id] ?: 0) + (added[key] ?: 0)
                            val resolvedAccent =
                                if (action.colorHex != 0L) Color(action.colorHex) else cs.primary
                            PickerTile(
                                icon = DashboardIconCatalog.resolve(action.iconName, Icons.Rounded.Bolt),
                                color = resolvedAccent,
                                iconTint = tintedWellGlyph(resolvedAccent, cs.surfaceContainerLow),
                                label = action.title,
                                tonal = true,
                                count = count,
                                allowRepeat = true,
                                onClick = {
                                    val (sx, sy) = DashboardDensity.spanFor(GridItemType.ACTION_WIDGET, action.id, density)
                                    add(key, GridItemType.ACTION_WIDGET, action.id, sx, sy)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}