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

package com.frerox.toolz.ui.screens.utils.periodic

import com.frerox.toolz.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.MassDisplayMode
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TableOverlayMode
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.data.periodic.TileColors
import com.frerox.toolz.data.periodic.TileMetric
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.ln

@Composable
fun resolveTileColors(
    element: ChemicalElement,
    overlayMode: TableOverlayMode,
    tempKelvin: Double,
    ranges: OverlayRanges,
    isDark: Boolean,
): TileColors = when (overlayMode) {
    TableOverlayMode.CATEGORY -> PeriodicElementPalette.categoryTileColors(element.category, isDark)
    TableOverlayMode.BLOCK -> PeriodicElementPalette.blockTileColors(element.block, isDark)
    TableOverlayMode.PHASE_AT_TEMP -> PeriodicElementPalette.phaseTileColors(
        PeriodicTableRepository.phaseAtTemperature(element, tempKelvin),
        isDark,
    )
    TableOverlayMode.ELECTRONEGATIVITY -> PeriodicElementPalette.sequentialTileColors(
        ranges.norm(element.electronegativityPauling, ranges.enMin, ranges.enMax),
        isDark,
        warmRamp = true,
    )
    TableOverlayMode.ATOMIC_RADIUS -> PeriodicElementPalette.sequentialTileColors(
        ranges.norm(element.atomicRadiusPm?.toDouble(), ranges.radiusMin, ranges.radiusMax),
        isDark,
        warmRamp = false,
    )
    TableOverlayMode.IONIZATION_ENERGY -> PeriodicElementPalette.sequentialTileColors(
        ranges.norm(element.ionizationEnergiesKjMol.firstOrNull(), ranges.ieMin, ranges.ieMax),
        isDark,
        warmRamp = true,
    )
    TableOverlayMode.DENSITY -> PeriodicElementPalette.sequentialTileColors(
        ranges.normLog(element.densityGcm3, ranges.densityMin, ranges.densityMax),
        isDark,
        warmRamp = false,
    )
    TableOverlayMode.MELTING_POINT -> PeriodicElementPalette.sequentialTileColors(
        ranges.normLog(element.meltingPointK, ranges.meltMin, ranges.meltMax),
        isDark,
        warmRamp = true,
    )
    TableOverlayMode.DISCOVERY_ERA -> PeriodicElementPalette.discoveryEraTileColors(element.discoveryYear, isDark)
    TableOverlayMode.ABUNDANCE_CRUST -> PeriodicElementPalette.sequentialTileColors(
        ranges.normLog(element.abundanceCrustPpm, ranges.abundMin, ranges.abundMax),
        isDark,
        warmRamp = false,
    )
    TableOverlayMode.RADIOACTIVITY -> PeriodicElementPalette.radioactivityTileColors(element.radioactive, isDark)
    TableOverlayMode.SUPPLY_RISK -> PeriodicElementPalette.supplyRiskTileColors(element.supplyRisk, isDark)
}

data class OverlayRanges(
    val enMin: Double = 0.7,
    val enMax: Double = 3.98,
    val radiusMin: Double = 31.0,
    val radiusMax: Double = 348.0,
    val ieMin: Double = 375.7,
    val ieMax: Double = 2372.3,
    val densityMin: Double = 0.00009,
    val densityMax: Double = 40.7,
    val meltMin: Double = 0.95,
    val meltMax: Double = 3823.0,
    val abundMin: Double = 0.0001,
    val abundMax: Double = 461000.0,
) {
    fun norm(value: Double?, min: Double, max: Double): Float? {
        if (value == null || max <= min) return null
        return ((value - min) / (max - min)).toFloat().coerceIn(0f, 1f)
    }

    fun normLog(value: Double?, min: Double, max: Double): Float? {
        if (value == null || value <= 0.0 || min <= 0.0 || max <= min) return null
        return ((ln(value) - ln(min)) / (ln(max) - ln(min))).toFloat().coerceIn(0f, 1f)
    }
}

/**
 * True 18-column x 7-period IUPAC Periodic Table with detached Lanthanides
 * (57 to 71) and Actinides (89 to 103), 2D pan, pinch-to-zoom, and compact
 * single-pass Liquid Glass tile rendering.
 */
@Composable
fun PeriodicTableGridView(
    elements: List<ChemicalElement>,
    matchingAtomicNumbers: Set<Int>,
    overlayMode: TableOverlayMode,
    tileMetric: TileMetric,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    tempKelvin: Double,
    bookmarks: Set<Int>,
    compareMode: Boolean,
    compareSelected: Set<Int>,
    ranges: OverlayRanges,
    onElementTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    val baseCellW = 62.dp
    val baseCellH = 68.dp
    val gap = 4.dp
    val headerSize = 24.dp
    val boardW = headerSize + gap + (baseCellW + gap) * 18
    val boardH = headerSize + gap + (baseCellH + gap) * 9 + 18.dp

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // -1 means "not chosen yet": the effective target is the fit scale for the
    // current width, so the first frame already shows the whole table instead
    // of animating from a guessed zoom.
    var targetZoom by remember { mutableFloatStateOf(-1f) }
    var isPinching by remember { mutableStateOf(false) }
    val byCoord = remember(elements) { elements.associateBy { it.gridRow to it.gridCol } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fitScale = remember(maxWidth) {
            val available = (maxWidth - 36.dp).coerceAtLeast(180.dp)
            (available / boardW).coerceIn(0.20f, 1.35f)
        }
        val effectiveTargetZoom = if (targetZoom < 0f) fitScale else targetZoom
        val currentTargetZoom by rememberUpdatedState(effectiveTargetZoom)
        val animatedZoom by animateFloatAsState(
            targetValue = effectiveTargetZoom,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
            label = "periodicZoom",
        )
        val zoomScale = if (isPinching || noMotion) effectiveTargetZoom else animatedZoom
        // LOD follows the settled target, not the animated value, so tiles do
        // not pop between detail levels while a zoom spring is running.
        val lodLevel = when {
            effectiveTargetZoom < 0.56f -> 0 // Overview: symbol only, clean legibility
            effectiveTargetZoom < 0.85f -> 1 // Compact: atomic number + symbol
            else -> 2              // Full: atomic number + symbol + bottom metric + badges
        }
        val density = androidx.compose.ui.platform.LocalDensity.current

        Column(modifier = Modifier.fillMaxSize()) {
            // Zoom presets row (kept outside pan surface so gestures never collide)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZoomPresetChip(label = stringResource(R.string.ps_zoom_fit), active = kotlin.math.abs(effectiveTargetZoom - fitScale) < 0.04f) {
                    isPinching = false
                    targetZoom = fitScale
                }
                ZoomPresetChip(label = "100%", active = kotlin.math.abs(effectiveTargetZoom - 1.0f) < 0.05f) {
                    isPinching = false
                    targetZoom = 1.0f
                }
                ZoomPresetChip(label = stringResource(R.string.ps_zoom_detail), active = kotlin.math.abs(effectiveTargetZoom - 1.32f) < 0.05f) {
                    isPinching = false
                    targetZoom = 1.32f
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (lodLevel == 0 && !compareMode) {
                        stringResource(R.string.ps_tap_to_zoom)
                    } else {
                        "${matchingAtomicNumbers.size}/${elements.size}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Extra horizontal inset reduces conflict with Android edge-swipe back gesture.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .then(
                        if (performanceMode) Modifier
                        else Modifier
                            .fadingEdges(vScroll, top = 12.dp, bottom = 52.dp)
                            .horizontalFadingEdges(hScroll, left = 16.dp, right = 16.dp),
                    )
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, _, zoom, _ ->
                            if (kotlin.math.abs(zoom - 1f) > 0.005f) {
                                isPinching = true
                                val current = currentTargetZoom
                                val next = (current * zoom).coerceIn(0.20f, 1.85f)
                                targetZoom = next
                                // Keep the pinch centroid fixed on screen by
                                // rescaling both scroll offsets around it.
                                val ratio = next / current
                                scope.launch {
                                    hScroll.scrollTo(
                                        ((hScroll.value + centroid.x) * ratio - centroid.x)
                                            .toInt().coerceAtLeast(0),
                                    )
                                    vScroll.scrollTo(
                                        ((vScroll.value + centroid.y) * ratio - centroid.y)
                                            .toInt().coerceAtLeast(0),
                                    )
                                }
                            }
                        }
                    }
                    // detectTransformGestures here has no gesture-end callback,
                    // so watch for all fingers lifting in a second detector.
                    // The short delay lets the zoom spring catch up to the
                    // pinch target before the animated value takes over.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.none { it.pressed } && isPinching) {
                                    scope.launch {
                                        kotlinx.coroutines.delay(200)
                                        isPinching = false
                                    }
                                }
                            }
                        }
                    }
                    .horizontalScroll(hScroll)
                    .verticalScroll(vScroll)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            ) {
                val scaledW = boardW * zoomScale
                val scaledH = boardH * zoomScale
                Box(modifier = Modifier.size(width = scaledW, height = scaledH + 148.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = boardW, height = boardH)
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                transformOrigin = TransformOrigin(0f, 0f)
                            },
                    ) {
                        // Group headers 1..18
                        for (col in 1..18) {
                            val x = headerSize + gap + (baseCellW + gap) * (col - 1)
                            Box(
                                modifier = Modifier
                                    .offset(x = x, y = 0.dp)
                                    .size(width = baseCellW, height = headerSize),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = col.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Period headers 1..7
                        for (row in 1..7) {
                            val y = headerSize + gap + (baseCellH + gap) * (row - 1)
                            Box(
                                modifier = Modifier
                                    .offset(x = 0.dp, y = y)
                                    .size(width = headerSize, height = baseCellH),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = row.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Main 7 periods
                        for (row in 1..7) {
                            for (col in 1..18) {
                                val el = byCoord[row to col] ?: continue
                                val x = headerSize + gap + (baseCellW + gap) * (col - 1)
                                val y = headerSize + gap + (baseCellH + gap) * (row - 1)
                                val isMatch = el.atomicNumber in matchingAtomicNumbers
                                PeriodicGridCell(
                                    element = el,
                                    colors = resolveTileColors(el, overlayMode, tempKelvin, ranges, isDark),
                                    bottomText = if (tileMetric == TileMetric.PHASE) phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(el, tempKelvin)) else PeriodicTableRepository.tileMetricText(el, tileMetric, massMode, tempUnit, tempKelvin),
                                    lodLevel = lodLevel,
                                    width = baseCellW,
                                    height = baseCellH,
                                    dimmed = !isMatch,
                                    bookmarked = el.atomicNumber in bookmarks,
                                    compareSelected = compareMode && el.atomicNumber in compareSelected,
                                    onClick = {
                                        if (lodLevel == 0 && !compareMode) {
                                            isPinching = false
                                            targetZoom = 1.0f
                                            scope.launch {
                                                // Scroll targets are computed for the
                                                // settled 1.0 scale; wait out the zoom
                                                // spring so max scroll is final, then
                                                // move both axes together (diagonal).
                                                if (!noMotion) kotlinx.coroutines.delay(360)
                                                with(density) {
                                                    val targetX = ((x - 100.dp).coerceAtLeast(0.dp)).toPx().toInt()
                                                    val targetY = ((y - 80.dp).coerceAtLeast(0.dp)).toPx().toInt()
                                                    launch { hScroll.animateScrollTo(targetX) }
                                                    launch { vScroll.animateScrollTo(targetY) }
                                                }
                                            }
                                        } else {
                                            onElementTap(el.atomicNumber)
                                        }
                                    },
                                    modifier = Modifier.offset(x = x, y = y),
                                )
                            }
                        }

                        // Detached f-block rows (gridRow 9 = Lanthanides, 10 = Actinides)
                        val fBlockTopY = headerSize + gap + (baseCellH + gap) * 7 + 16.dp

                        // Lanthanide and Actinide series placeholder cells in group 3.
                        // Tapping one scrolls the detached series into view.
                        SeriesSlotCell(
                            label = "57-71",
                            sublabel = "Ln",
                            colors = PeriodicElementPalette.categoryTileColors("Lanthanide", isDark),
                            width = baseCellW,
                            height = baseCellH,
                            onClick = {
                                scope.launch {
                                    with(density) {
                                        vScroll.animateScrollTo((fBlockTopY * zoomScale).toPx().toInt())
                                    }
                                }
                            },
                            modifier = Modifier.offset(
                                x = headerSize + gap + (baseCellW + gap) * 2,
                                y = headerSize + gap + (baseCellH + gap) * 5,
                            ),
                        )
                        SeriesSlotCell(
                            label = "89-103",
                            sublabel = "An",
                            colors = PeriodicElementPalette.categoryTileColors("Actinide", isDark),
                            width = baseCellW,
                            height = baseCellH,
                            onClick = {
                                scope.launch {
                                    with(density) {
                                        val actinideY = fBlockTopY + (baseCellH + gap)
                                        vScroll.animateScrollTo((actinideY * zoomScale).toPx().toInt())
                                    }
                                }
                            },
                            modifier = Modifier.offset(
                                x = headerSize + gap + (baseCellW + gap) * 2,
                                y = headerSize + gap + (baseCellH + gap) * 6,
                            ),
                        )
                        listOf(9 to "Ln", 10 to "An").forEachIndexed { idx, (gridRow, tag) ->
                            val y = fBlockTopY + (baseCellH + gap) * idx
                            Box(
                                modifier = Modifier
                                    .offset(x = headerSize + gap + (baseCellW + gap) * 2, y = y)
                                    .size(width = baseCellW, height = baseCellH),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                            for (col in 4..18) {
                                val el = byCoord[gridRow to col] ?: continue
                                val x = headerSize + gap + (baseCellW + gap) * (col - 1)
                                val isMatch = el.atomicNumber in matchingAtomicNumbers
                                PeriodicGridCell(
                                    element = el,
                                    colors = resolveTileColors(el, overlayMode, tempKelvin, ranges, isDark),
                                    bottomText = if (tileMetric == TileMetric.PHASE) phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(el, tempKelvin)) else PeriodicTableRepository.tileMetricText(el, tileMetric, massMode, tempUnit, tempKelvin),
                                    lodLevel = lodLevel,
                                    width = baseCellW,
                                    height = baseCellH,
                                    dimmed = !isMatch,
                                    bookmarked = el.atomicNumber in bookmarks,
                                    compareSelected = compareMode && el.atomicNumber in compareSelected,
                                    onClick = {
                                        if (lodLevel == 0 && !compareMode) {
                                            isPinching = false
                                            targetZoom = 1.0f
                                            scope.launch {
                                                // Scroll targets are computed for the
                                                // settled 1.0 scale; wait out the zoom
                                                // spring so max scroll is final, then
                                                // move both axes together (diagonal).
                                                if (!noMotion) kotlinx.coroutines.delay(360)
                                                with(density) {
                                                    val targetX = ((x - 100.dp).coerceAtLeast(0.dp)).toPx().toInt()
                                                    val targetY = ((y - 80.dp).coerceAtLeast(0.dp)).toPx().toInt()
                                                    launch { hScroll.animateScrollTo(targetX) }
                                                    launch { vScroll.animateScrollTo(targetY) }
                                                }
                                            }
                                        } else {
                                            onElementTap(el.atomicNumber)
                                        }
                                    },
                                    modifier = Modifier.offset(x = x, y = y),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodicGridCell(
    element: ChemicalElement,
    colors: TileColors,
    bottomText: String,
    lodLevel: Int,
    width: Dp,
    height: Dp,
    dimmed: Boolean,
    bookmarked: Boolean,
    compareSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val shape = RoundedCornerShape(12.dp)
    // Plain alpha, not a per-tile spring: 118 simultaneous springs made
    // filtering and zooming feel unstable. Dimming is a state, not motion.
    val cellAlpha = if (dimmed) 0.22f else 1f
    // Visible keyboard focus: bouncyClick has no indication, so the border
    // itself carries focus (shape change, not color alone).
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = when {
        compareSelected || isFocused -> MaterialTheme.colorScheme.primary
        else -> colors.border
    }
    val borderWidth = if (compareSelected || isFocused) 2.2.dp else 1.dp

    val tileDesc = buildString {
        append(stringResource(R.string.ps_tile_desc_main, element.name, element.symbol, element.atomicNumber, element.category))
        if (lodLevel >= 2) append(", $bottomText")
        if (bookmarked) append(stringResource(R.string.ps_tile_saved_suffix))
        if (compareSelected) append(stringResource(R.string.ps_tile_compare_suffix))
        if (element.radioactive) append(stringResource(R.string.ps_tile_radioactive_suffix))
        if (dimmed) append(stringResource(R.string.ps_tile_filtered_suffix))
    }
    val tileModifier = modifier
        .size(width = width, height = height)
        .onFocusChanged { isFocused = it.isFocused }
        .alpha(cellAlpha)
        .clip(shape)
        .then(
            if (liquidGlass) {
                Modifier.liquidGlassTile(
                    shape = shape,
                    tint = colors.container.copy(alpha = 0.80f),
                    rimColor = Color.White.copy(alpha = 0.28f),
                    shadowRadius = null,
                )
            } else {
                Modifier.background(colors.container, shape)
            },
        )
        .bouncyClick(scaleDown = 0.92f, onClick = onClick)
        .semantics(mergeDescendants = true) {
            contentDescription = tileDesc
        }

    Surface(
        modifier = tileModifier,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        if (lodLevel == 0) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = element.symbol,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, lineHeight = 25.sp),
                    fontWeight = FontWeight.Black,
                    color = colors.content,
                    maxLines = 1,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = if (lodLevel == 1) Arrangement.Center else Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = element.atomicNumber.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (lodLevel == 1) 11.sp else 9.5.sp,
                            lineHeight = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                        color = colors.content.copy(alpha = 0.88f),
                        maxLines = 1,
                    )
                    if (lodLevel >= 2) {
                        if (compareSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp),
                            )
                        } else if (bookmarked) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(10.dp),
                            )
                        } else if (element.radioactive) {
                            Text(
                                text = "rad",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, lineHeight = 9.sp),
                                color = colors.content.copy(alpha = 0.92f),
                                maxLines = 1,
                            )
                        }
                    }
                }

                Text(
                    text = element.symbol,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (lodLevel == 1) 20.sp else 18.sp,
                        lineHeight = 22.sp,
                    ),
                    fontWeight = FontWeight.Black,
                    color = colors.content,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 1,
                )

                if (lodLevel >= 2) {
                    Text(
                        text = bottomText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            letterSpacing = 0.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = colors.content.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesSlotCell(
    label: String,
    sublabel: String,
    colors: TileColors,
    width: Dp,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slotDesc = stringResource(R.string.ps_series_slot_desc_fmt, label, sublabel)
    Surface(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(10.dp))
            .bouncyClick(scaleDown = 0.94f, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = slotDesc
            },
        shape = RoundedCornerShape(10.dp),
        color = colors.container.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = colors.content,
                maxLines = 1,
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                color = colors.content.copy(alpha = 0.82f),
            )
        }
    }
}

@Composable
private fun ZoomPresetChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "zoomChipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "zoomChipFg",
    )
    val zoomDesc = stringResource(R.string.ps_zoom_desc_fmt, label)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .bouncyClick(scaleDown = 0.93f, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = zoomDesc
                this.selected = active
            },
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
            )
        }
    }
}
