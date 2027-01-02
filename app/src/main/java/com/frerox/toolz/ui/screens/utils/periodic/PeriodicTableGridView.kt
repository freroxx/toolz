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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.Job
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.ElementPhase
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
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveSurface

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
 * (57 to 71) and Actinides (89 to 103), powered by a GPU 2D camera supporting:
 * - Free diagonal 1-finger pan with smooth exponential fling momentum
 * - True pinch-to-zoom anchored directly under the finger midpoint
 * - Double-tap zoom between Fit and 1.35x centered where tapped
 * - One-hand `-`, `Fit`, `+` zoom pill controls
 * - Animated 4-edge viewport fading masks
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
    onSelectOverlay: (TableOverlayMode) -> Unit,
    onTogglePhaseSimulator: () -> Unit,
    onElementTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val noMotion = rememberPeriodicNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val baseCellW = 62.dp
    val baseCellH = 68.dp
    val gap = 4.dp
    val headerSize = 24.dp
    val boardW = headerSize + gap + (baseCellW + gap) * 18
    val boardH = headerSize + gap + (baseCellH + gap) * 9 + 18.dp
    val boardWPx = with(density) { boardW.toPx() }
    val boardHPx = with(density) { boardH.toPx() }
    val bottomClearancePx = with(density) { 128.dp.toPx() }
    val edgePadPx = with(density) { 16.dp.toPx() }

    var overlayMenuOpen by remember { mutableStateOf(false) }
    var showLegendStrip by remember { mutableStateOf(false) }
    val ctrlRowState = rememberLazyListState()
    val legendRowState = rememberLazyListState()
    val byCoord = remember(elements) { elements.associateBy { it.gridRow to it.gridCol } }

    // Zoom pill sits at TopEnd so it never collides with bottom nav or simulator dock.
    var camScale by remember { mutableFloatStateOf(0f) }
    var camOffset by remember { mutableStateOf(Offset.Zero) }
    var cameraJob by remember { mutableStateOf<Job?>(null) }
    var initialized by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Calm single fading horizontal control strip (outside pan surface)
        LazyRow(
            state = ctrlRowState,
            modifier = Modifier
                .fillMaxWidth()
                .periodicRowFade(ctrlRowState, left = 26.dp, right = 26.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "tbl_overlay") {
                Box {
                    ExpressiveMorphChip(
                        label = overlayMode.labelRes(),
                        selected = overlayMode != TableOverlayMode.CATEGORY,
                        leadingIcon = Icons.Rounded.Palette,
                        trailingIcon = Icons.Rounded.ArrowDropDown,
                        minHeight = 40.dp,
                        onClick = { overlayMenuOpen = true },
                    )
                    ExpressiveDropdownMenu(
                        expanded = overlayMenuOpen,
                        onDismissRequest = { overlayMenuOpen = false },
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        TableOverlayMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        mode.labelRes(),
                                        fontWeight = if (mode == overlayMode) FontWeight.Bold else FontWeight.Medium,
                                        color = if (mode == overlayMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                },
                                onClick = {
                                    onSelectOverlay(mode)
                                    overlayMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            item(key = "tbl_phase_sim") {
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_phase_sim_chip),
                    selected = overlayMode == TableOverlayMode.PHASE_AT_TEMP,
                    leadingIcon = Icons.Rounded.Thermostat,
                    accentContainer = MaterialTheme.colorScheme.primaryContainer,
                    accentContent = MaterialTheme.colorScheme.onPrimaryContainer,
                    minHeight = 40.dp,
                    onClick = onTogglePhaseSimulator,
                )
            }

            item(key = "tbl_key_toggle") {
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_legend_toggle_chip),
                    selected = showLegendStrip,
                    minHeight = 40.dp,
                    onClick = { showLegendStrip = !showLegendStrip },
                )
            }

            if (matchingAtomicNumbers.size < elements.size) {
                item(key = "tbl_match_count") {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        AnimatedContent(
                            targetState = matchingAtomicNumbers.size,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "tblMatchCount",
                        ) { count ->
                            Text(
                                text = "$count/${elements.size}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // Collapsible inline legend strip (keeps Table calm and uncluttered by default)
        AnimatedVisibility(
            visible = showLegendStrip,
            enter = if (noMotion) fadeIn(tween(0)) else fadeIn(PeriodicMotion.effectsSpring()) + expandVertically(PeriodicMotion.spatialSpring()),
            exit = if (noMotion) fadeOut(tween(0)) else fadeOut(PeriodicMotion.effectsSpring()) + shrinkVertically(PeriodicMotion.spatialSpring()),
        ) {
            AnimatedContent(
                targetState = overlayMode,
                transitionSpec = {
                    if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else fadeIn(PeriodicMotion.effectsSpring()) togetherWith fadeOut(PeriodicMotion.effectsSpring())
                },
                label = "tableLegendMode",
            ) { mode ->
                LazyRow(
                    state = legendRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                        .periodicRowFade(legendRowState, left = 26.dp, right = 26.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (mode) {
                        TableOverlayMode.CATEGORY -> items(PeriodicElementPalette.ALL_CATEGORIES) { cat ->
                            InlineLegendSwatch(label = categoryLabelRes(cat), color = PeriodicElementPalette.categoryAccent(cat, isDark))
                        }
                        TableOverlayMode.BLOCK -> items(PeriodicElementPalette.ALL_BLOCKS) { block ->
                            InlineLegendSwatch(label = stringResource(R.string.ps_block_chip_fmt, block), color = PeriodicElementPalette.blockTileColors(block, isDark).border.copy(alpha = 1f))
                        }
                        TableOverlayMode.PHASE_AT_TEMP -> items(
                            listOf(ElementPhase.SOLID, ElementPhase.LIQUID, ElementPhase.GAS, ElementPhase.UNKNOWN),
                        ) { phase ->
                            InlineLegendSwatch(label = phaseLabelRes(phase), color = PeriodicElementPalette.phaseTileColors(phase, isDark).border.copy(alpha = 1f))
                        }
                        TableOverlayMode.RADIOACTIVITY -> {
                            item { InlineLegendSwatch(label = stringResource(R.string.ps_stable_label), color = PeriodicElementPalette.radioactivityTileColors(false, isDark).border.copy(alpha = 1f)) }
                            item { InlineLegendSwatch(label = stringResource(R.string.ps_radioactive_pill), color = PeriodicElementPalette.radioactivityTileColors(true, isDark).border.copy(alpha = 1f)) }
                        }
                        TableOverlayMode.SUPPLY_RISK -> items(listOf("low", "moderate", "elevated", "critical", "synthetic_lab")) { risk ->
                            InlineLegendSwatch(label = supplyRiskLabelRes(risk), color = PeriodicElementPalette.supplyRiskTileColors(risk, isDark).border.copy(alpha = 1f))
                        }
                        else -> {
                            val warm = mode in setOf(
                                TableOverlayMode.ELECTRONEGATIVITY,
                                TableOverlayMode.IONIZATION_ENERGY,
                                TableOverlayMode.MELTING_POINT,
                                TableOverlayMode.DISCOVERY_ERA,
                            )
                            item { InlineLegendSwatch(label = stringResource(R.string.ps_low_value), color = PeriodicElementPalette.sequentialTileColors(0.1f, isDark, warm).container) }
                            item { InlineLegendSwatch(label = stringResource(R.string.ps_mid_value), color = PeriodicElementPalette.sequentialTileColors(0.55f, isDark, warm).container) }
                            item { InlineLegendSwatch(label = stringResource(R.string.ps_high_value), color = PeriodicElementPalette.sequentialTileColors(1.0f, isDark, warm).container) }
                            item { InlineLegendSwatch(label = stringResource(R.string.ps_unknown_na), color = PeriodicElementPalette.sequentialTileColors(null, isDark).container) }
                        }
                    }
                }
            }
        }

        // Interactive GPU 2D camera viewport
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val viewportWPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val viewportHPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val usableHPx = (viewportHPx - bottomClearancePx).coerceAtLeast(180f)

            val fitScale = remember(viewportWPx, usableHPx, boardWPx, boardHPx) {
                val sx = (viewportWPx - edgePadPx * 2f) / boardWPx
                val sy = (usableHPx - edgePadPx * 2f) / boardHPx
                minOf(sx, sy).coerceIn(0.22f, 1.35f)
            }
            val minScale = (fitScale * 0.90f).coerceAtLeast(0.20f)
            val maxScale = 2.4f

            fun clampOffset(raw: Offset, scale: Float): Offset {
                val contentW = boardWPx * scale
                val contentH = boardHPx * scale
                val minX: Float
                val maxX: Float
                if (contentW <= viewportWPx - edgePadPx * 2f) {
                    val centeredX = (viewportWPx - contentW) / 2f
                    minX = centeredX
                    maxX = centeredX
                } else {
                    minX = viewportWPx - contentW - edgePadPx
                    maxX = edgePadPx
                }
                val minY: Float
                val maxY: Float
                if (contentH <= usableHPx - edgePadPx * 2f) {
                    val centeredY = (usableHPx - contentH) / 2f
                    minY = centeredY
                    maxY = centeredY
                } else {
                    minY = usableHPx - contentH - edgePadPx
                    maxY = edgePadPx
                }
                return Offset(
                    x = raw.x.coerceIn(minX, maxX),
                    y = raw.y.coerceIn(minY, maxY),
                )
            }

            fun fitOffset(scale: Float): Offset = clampOffset(Offset.Zero, scale)

            fun animateCameraTo(targetScale: Float, focalPointInViewport: Offset? = null, targetOffsetOverride: Offset? = null) {
                cameraJob?.cancel()
                val clampedScale = targetScale.coerceIn(minScale, maxScale)
                val startScale = if (camScale <= 0f) fitScale else camScale
                val startOff = camOffset
                val targetOff = targetOffsetOverride?.let { clampOffset(it, clampedScale) }
                    ?: if (focalPointInViewport != null) {
                        val worldPoint = (focalPointInViewport - startOff) / startScale.coerceAtLeast(0.01f)
                        clampOffset(focalPointInViewport - worldPoint * clampedScale, clampedScale)
                    } else {
                        fitOffset(clampedScale)
                    }
                if (noMotion) {
                    camScale = clampedScale
                    camOffset = targetOff
                    return
                }
                cameraJob = scope.launch {
                    animate(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = PeriodicMotion.spatialSpring(dampingRatio = 0.80f, stiffness = 340f),
                    ) { t, _ ->
                        camScale = startScale + (clampedScale - startScale) * t
                        camOffset = Offset(
                            startOff.x + (targetOff.x - startOff.x) * t,
                            startOff.y + (targetOff.y - startOff.y) * t,
                        )
                    }
                }
            }

            LaunchedEffect(fitScale) {
                if (!initialized) {
                    camScale = fitScale
                    camOffset = fitOffset(fitScale)
                    initialized = true
                } else {
                    val clampedScale = camScale.coerceIn(minScale, maxScale)
                    camScale = clampedScale
                    camOffset = clampOffset(camOffset, clampedScale)
                }
            }

            val currentScale = if (camScale <= 0f) fitScale else camScale
            val currentOffset = camOffset
            val lodLevel = when {
                currentScale < 0.56f -> 0 // Overview: crisp symbol only
                currentScale < 0.86f -> 1 // Compact: atomic number + symbol
                else -> 2                 // Full: Z + symbol + metric + badges
            }

            val canPanLeft = currentOffset.x < edgePadPx - 2f
            val canPanRight = currentOffset.x + boardWPx * currentScale > viewportWPx - edgePadPx + 2f
            val canPanUp = currentOffset.y < edgePadPx - 2f
            val canPanDown = currentOffset.y + boardHPx * currentScale > usableHPx - edgePadPx + 2f

            val topFade by animateDpAsState(if (canPanUp) 24.dp else 0.dp, tween(180), label = "tblFadeTop")
            val bottomFade by animateDpAsState(if (canPanDown) 88.dp else 44.dp, tween(180), label = "tblFadeBottom")
            val leftFade by animateDpAsState(if (canPanLeft) 24.dp else 0.dp, tween(180), label = "tblFadeLeft")
            val rightFade by animateDpAsState(if (canPanRight) 24.dp else 0.dp, tween(180), label = "tblFadeRight")

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .fadingEdges(top = topFade, bottom = bottomFade)
                    .horizontalFadingEdges(left = leftFade, right = rightFade)
                    .pointerInput(fitScale, minScale, maxScale) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                haptic.tick()
                                val target = if (camScale < 1.05f) 1.35f else fitScale
                                animateCameraTo(target, focalPointInViewport = tapOffset)
                            },
                        )
                    }
                    .pointerInput(fitScale, minScale, maxScale, viewportWPx, usableHPx) {
                        val decay = exponentialDecay<Offset>(frictionMultiplier = 1.6f)
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            cameraJob?.cancel()
                            val velocityTracker = VelocityTracker()
                            var isTransforming = false
                            var pastSlop = false
                            var hadMultiTouch = false
                            val touchSlop = viewConfiguration.touchSlop
                            var accumPan = Offset.Zero

                            while (true) {
                                // Observe on Initial pass so pinch-to-zoom and drag-pan
                                // ALWAYS work directly over element tiles without child
                                // clickable handlers swallowing pointers or firing taps.
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    // If this gesture was a pan or pinch, consume the final
                                    // release events so child tiles never register a click.
                                    if (pastSlop || hadMultiTouch) {
                                        event.changes.forEach { it.consume() }
                                    }
                                    break
                                }

                                if (pressed.size >= 2) {
                                    isTransforming = true
                                    pastSlop = true
                                    hadMultiTouch = true
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    if (centroid != Offset.Unspecified && (abs(zoomChange - 1f) > 0.001f || panChange != Offset.Zero)) {
                                        val prevScale = camScale.coerceAtLeast(0.01f)
                                        val nextScale = (prevScale * zoomChange).coerceIn(minScale, maxScale)
                                        val worldAtCentroid = (centroid - camOffset) / prevScale
                                        camScale = nextScale
                                        camOffset = clampOffset(
                                            centroid - worldAtCentroid * nextScale + panChange,
                                            nextScale,
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (!hadMultiTouch) {
                                    val panChange = event.calculatePan()
                                    if (!pastSlop) {
                                        accumPan += panChange
                                        if (accumPan.getDistance() > touchSlop) {
                                            pastSlop = true
                                            isTransforming = true
                                        }
                                    }
                                    if (pastSlop) {
                                        val change = pressed.first()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        camOffset = clampOffset(camOffset + panChange, camScale)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }

                            if (isTransforming && !noMotion && pastSlop && !hadMultiTouch) {
                                val v = velocityTracker.calculateVelocity()
                                val velOffset = Offset(v.x, v.y)
                                if (velOffset.getDistance() > 160f) {
                                    val s = camScale
                                    val start = camOffset
                                    cameraJob = scope.launch {
                                        var prev = Offset.Zero
                                        AnimationState(
                                            typeConverter = Offset.VectorConverter,
                                            initialValue = Offset.Zero,
                                            initialVelocity = velOffset,
                                        ).animateDecay(decay) {
                                            val step = value - prev
                                            prev = value
                                            camOffset = clampOffset(camOffset + step, s)
                                        }
                                        val rest = clampOffset(camOffset, s)
                                        if (rest != start) camOffset = rest
                                    }
                                }
                            }
                        }
                    },
            ) {
                // Full IUPAC board transformed on GPU with zero layout churn
                Box(
                    modifier = Modifier
                        .size(width = boardW, height = boardH)
                        .graphicsLayer {
                            translationX = currentOffset.x
                            translationY = currentOffset.y
                            scaleX = currentScale
                            scaleY = currentScale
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

                    val centerFocus = Offset(viewportWPx / 2f, usableHPx / 2f)

                    // Helper to focus a tile cleanly when tapped in Overview mode
                    fun handleTileTap(el: ChemicalElement, cellX: Dp, cellY: Dp) {
                        if (lodLevel == 0 && !compareMode) {
                            val targetS = 1.12f
                            val tileCenterX = with(density) { (cellX + baseCellW / 2).toPx() }
                            val tileCenterY = with(density) { (cellY + baseCellH / 2).toPx() }
                            val targetOff = Offset(
                                centerFocus.x - tileCenterX * targetS,
                                centerFocus.y - tileCenterY * targetS,
                            )
                            animateCameraTo(targetS, targetOffsetOverride = targetOff)
                        } else {
                            onElementTap(el.atomicNumber)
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
                                bottomText = if (tileMetric == TileMetric.PHASE) {
                                    phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(el, tempKelvin))
                                } else {
                                    PeriodicTableRepository.tileMetricText(el, tileMetric, massMode, tempUnit, tempKelvin)
                                },
                                lodLevel = lodLevel,
                                width = baseCellW,
                                height = baseCellH,
                                dimmed = !isMatch,
                                bookmarked = el.atomicNumber in bookmarks,
                                compareSelected = compareMode && el.atomicNumber in compareSelected,
                                onClick = { handleTileTap(el, x, y) },
                                modifier = Modifier.offset(x = x, y = y),
                            )
                        }
                    }

                    // Detached f-block rows (gridRow 9 = Lanthanides, 10 = Actinides)
                    val fBlockTopY = headerSize + gap + (baseCellH + gap) * 7 + 16.dp

                    SeriesSlotCell(
                        label = "57-71",
                        sublabel = "Ln",
                        colors = PeriodicElementPalette.categoryTileColors("Lanthanide", isDark),
                        width = baseCellW,
                        height = baseCellH,
                        onClick = {
                            val targetS = maxOf(currentScale, 1.0f)
                            val fY = with(density) { (fBlockTopY + baseCellH / 2).toPx() }
                            val fX = with(density) { (headerSize + gap + (baseCellW + gap) * 9).toPx() }
                            animateCameraTo(targetS, targetOffsetOverride = Offset(centerFocus.x - fX * targetS, centerFocus.y - fY * targetS))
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
                            val targetS = maxOf(currentScale, 1.0f)
                            val fY = with(density) { (fBlockTopY + baseCellH + gap + baseCellH / 2).toPx() }
                            val fX = with(density) { (headerSize + gap + (baseCellW + gap) * 9).toPx() }
                            animateCameraTo(targetS, targetOffsetOverride = Offset(centerFocus.x - fX * targetS, centerFocus.y - fY * targetS))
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
                                bottomText = if (tileMetric == TileMetric.PHASE) {
                                    phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(el, tempKelvin))
                                } else {
                                    PeriodicTableRepository.tileMetricText(el, tileMetric, massMode, tempUnit, tempKelvin)
                                },
                                lodLevel = lodLevel,
                                width = baseCellW,
                                height = baseCellH,
                                dimmed = !isMatch,
                                bookmarked = el.atomicNumber in bookmarks,
                                compareSelected = compareMode && el.atomicNumber in compareSelected,
                                onClick = { handleTileTap(el, x, y) },
                                modifier = Modifier.offset(x = x, y = y),
                            )
                        }
                    }
                }
            }

            // Compact one-hand zoom pill floating at top-end so it never collides with bottom dock or temperature simulator
            val zoomPct = ((currentScale / fitScale) * 100f).roundToInt()
            val pillShape = RoundedCornerShape(22.dp)
            val useGlassPill = liquidGlass && !performanceMode
            val pillMod = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 16.dp, top = 8.dp)
                .then(
                    if (useGlassPill) {
                        Modifier.liquidGlassEffect(
                            shape = pillShape,
                            tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.44f),
                            shadowRadius = 6.dp,
                        )
                    } else Modifier,
                )
            ExpressiveSurface(
                shape = pillShape,
                color = if (useGlassPill) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (useGlassPill) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                modifier = pillMod,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    val center = Offset(viewportWPx / 2f, usableHPx / 2f)
                    ZoomPillButton(
                        icon = Icons.Rounded.Remove,
                        contentDesc = stringResource(R.string.ps_zoom_desc_fmt, "-"),
                        enabled = currentScale > minScale + 0.02f,
                        onClick = { animateCameraTo(currentScale / 1.32f, focalPointInViewport = center) },
                    )
                    val isAtFit = abs(currentScale - fitScale) < 0.05f
                    val fitBg by animateColorAsState(
                        targetValue = if (isAtFit) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
                        label = "fitPillBg",
                    )
                    val fitCorner by animateDpAsState(
                        targetValue = if (isAtFit) 18.dp else 12.dp,
                        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
                        label = "fitPillCorner",
                    )
                    ExpressiveSurface(
                        shape = RoundedCornerShape(fitCorner),
                        color = fitBg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(fitCorner))
                            .bouncyClick(scaleDown = 0.90f) {
                                animateCameraTo(if (isAtFit) 1.15f else fitScale, focalPointInViewport = center)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitScreen,
                                contentDescription = stringResource(R.string.ps_zoom_fit),
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "$zoomPct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    ZoomPillButton(
                        icon = Icons.Rounded.Add,
                        contentDesc = stringResource(R.string.ps_zoom_desc_fmt, "+"),
                        enabled = currentScale < maxScale - 0.02f,
                        onClick = { animateCameraTo(currentScale * 1.32f, focalPointInViewport = center) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    ExpressiveSurface(
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .bouncyClick(enabled = enabled, scaleDown = 0.86f, onClick = onClick)
            .semantics { contentDescription = contentDesc },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.34f),
                modifier = Modifier.size(18.dp),
            )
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
    val noMotion = rememberPeriodicNoMotion()
    val shape = RoundedCornerShape(12.dp)
    val animatedBg by animateColorAsState(
        targetValue = colors.container,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "gridCellBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = colors.content,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "gridCellFg",
    )
    val cellAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.20f else 1f,
        animationSpec = if (noMotion) tween(0) else tween(200),
        label = "gridCellAlpha",
    )
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = when {
            compareSelected || isFocused -> MaterialTheme.colorScheme.primary
            else -> colors.border
        },
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "gridCellBorder",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (compareSelected || isFocused) 2.2.dp else 1.dp,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "gridCellBorderW",
    )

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
                    tint = animatedBg.copy(alpha = 0.80f),
                    rimColor = Color.White.copy(alpha = 0.28f),
                    shadowRadius = null,
                )
            } else {
                Modifier.background(animatedBg, shape)
            },
        )
        .bouncyClick(scaleDown = 0.90f, onClick = onClick)
        .semantics(mergeDescendants = true) {
            contentDescription = tileDesc
        }

    ExpressiveSurface(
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
                    color = animatedFg,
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
                        color = animatedFg.copy(alpha = 0.88f),
                        maxLines = 1,
                    )
                    if (lodLevel >= 2) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = compareSelected,
                            enter = if (noMotion) fadeIn(tween(0)) else fadeIn() + scaleIn(initialScale = 0.5f, animationSpec = PeriodicMotion.bouncySpatialSpring()),
                            exit = if (noMotion) fadeOut(tween(0)) else fadeOut() + scaleOut(targetScale = 0.5f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        if (!compareSelected && bookmarked) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = animatedFg,
                                modifier = Modifier.size(10.dp),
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
                    color = animatedFg,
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
                        color = animatedFg.copy(alpha = 0.88f),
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
    val liquidGlass = LocalLiquidGlassEnabled.current
    val slotShape = RoundedCornerShape(12.dp)
    ExpressiveSurface(
        modifier = modifier
            .size(width = width, height = height)
            .clip(slotShape)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassTile(
                        shape = slotShape,
                        tint = colors.container.copy(alpha = 0.52f),
                        rimColor = Color.White.copy(alpha = 0.26f),
                        shadowRadius = null,
                    )
                } else Modifier,
            )
            .bouncyClick(scaleDown = 0.92f, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = slotDesc
            },
        shape = slotShape,
        color = if (liquidGlass) Color.Transparent else colors.container.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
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
private fun InlineLegendSwatch(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
