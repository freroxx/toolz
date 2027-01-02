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

package com.frerox.toolz.ui.screens.utils

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.*
import com.frerox.toolz.ui.components.ExpressiveContainedLoadingIndicator
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ExpressiveSlider
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconToggleButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzHorizontalFloatingToolbar
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.screens.utils.periodic.*
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlin.math.abs
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PeriodicTableScreen(
    onBack: () -> Unit,
    viewModel: PeriodicTableViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val performanceMode = LocalPerformanceMode.current
    val noMotion = rememberPeriodicNoMotion()
    val searchFocusRequester = remember { FocusRequester() }

    val dataset = (state.dataState as? PeriodicDataState.Ready)?.dataset
    val allElements = dataset?.elements ?: emptyList()

    val ranges = remember(allElements) {
        if (allElements.isEmpty()) {
            OverlayRanges()
        } else {
            OverlayRanges(
                enMin = allElements.mapNotNull { it.electronegativityPauling }.minOrNull() ?: 0.7,
                enMax = allElements.mapNotNull { it.electronegativityPauling }.maxOrNull() ?: 3.98,
                radiusMin = allElements.mapNotNull { it.atomicRadiusPm?.toDouble() }.minOrNull() ?: 31.0,
                radiusMax = allElements.mapNotNull { it.atomicRadiusPm?.toDouble() }.maxOrNull() ?: 348.0,
                ieMin = allElements.mapNotNull { it.ionizationEnergiesKjMol.firstOrNull() }.minOrNull() ?: 375.7,
                ieMax = allElements.mapNotNull { it.ionizationEnergiesKjMol.firstOrNull() }.maxOrNull() ?: 2372.3,
                densityMin = allElements.mapNotNull { it.densityGcm3 }.filter { it > 0.0 }.minOrNull() ?: 0.00009,
                densityMax = allElements.mapNotNull { it.densityGcm3 }.maxOrNull() ?: 40.7,
                meltMin = allElements.mapNotNull { it.meltingPointK }.filter { it > 0.0 }.minOrNull() ?: 0.95,
                meltMax = allElements.mapNotNull { it.meltingPointK }.maxOrNull() ?: 3823.0,
                abundMin = allElements.mapNotNull { it.abundanceCrustPpm }.filter { it > 0.0 }.minOrNull() ?: 0.0001,
                abundMax = allElements.mapNotNull { it.abundanceCrustPpm }.maxOrNull() ?: 461000.0,
            )
        }
    }

    val filteredElements = remember(
        allElements,
        state.searchQuery,
        state.filters,
        state.prefs.bookmarks,
        state.temperatureK,
        state.sortOption,
        state.sortAscending,
    ) {
        val matched = allElements.filter { el ->
            PeriodicTableViewModel.matchesSearchAndFilters(
                element = el,
                query = state.searchQuery,
                filters = state.filters,
                bookmarks = state.prefs.bookmarks,
                tempKelvin = state.temperatureK,
            )
        }
        PeriodicTableViewModel.sortElements(matched, state.sortOption, state.sortAscending)
    }

    val matchingZ = remember(filteredElements) { filteredElements.mapTo(hashSetOf()) { it.atomicNumber } }
    val compareSelected = remember(state.compareFirstZ, state.compareSecondZ) {
        listOfNotNull(state.compareFirstZ, state.compareSecondZ).toSet()
    }
    val elementsByZ = remember(allElements) { allElements.associateBy { it.atomicNumber } }

    LaunchedEffect(state.searchExpanded) {
        if (state.searchExpanded) {
            try {
                searchFocusRequester.requestFocus()
            } catch (_: IllegalStateException) {
                // Field may not be attached yet during entrance transition.
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .background(Color.Transparent)
                    .statusBarsPadding(),
            ) {
                ExpressiveTopAppBar(
                    title = stringResource(R.string.st_PeriodicTableScreen_a1b2),
                    subtitle = if (allElements.isNotEmpty()) {
                        stringResource(R.string.st_PeriodicTableScreen_indexed, allElements.size)
                    } else {
                        null
                    },
                    titleHorizontalAlignment = Alignment.Start,
                    navigationIcon = {
                        ToolzExpressiveIconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                            ),
                            modifier = Modifier.padding(start = 6.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.st_WorldClockScreen_c3d4),
                            )
                        }
                    },
                    actions = {
                        if (dataset != null) {
                            val searchOpen = state.searchExpanded || state.searchQuery.isNotEmpty()
                            ToolzExpressiveIconToggleButton(
                                checked = searchOpen,
                                onCheckedChange = { viewModel.setSearchExpanded(it) },
                            ) {
                                AnimatedContent(
                                    targetState = searchOpen,
                                    transitionSpec = {
                                        if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                        else (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.7f))
                                    },
                                    label = "searchIcon",
                                ) { open ->
                                    Icon(
                                        imageVector = if (open) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.ps_search_toggle_desc),
                                    )
                                }
                            }
                            ToolzExpressiveIconToggleButton(
                                checked = state.filters.savedOnly,
                                onCheckedChange = { viewModel.toggleSavedOnlyQuick() },
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (state.prefs.bookmarks.isNotEmpty()) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ) {
                                                Text(state.prefs.bookmarks.size.toString())
                                            }
                                        }
                                    },
                                ) {
                                    AnimatedContent(
                                        targetState = state.filters.savedOnly,
                                        transitionSpec = {
                                            if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            else (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.7f))
                                        },
                                        label = "savedIcon",
                                    ) { saved ->
                                        Icon(
                                            imageVector = if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = stringResource(R.string.periodic_saved),
                                        )
                                    }
                                }
                            }
                        }
                    },
                )

                if (dataset != null) {
                    AnimatedVisibility(
                        visible = state.searchExpanded || state.searchQuery.isNotEmpty(),
                        enter = if (noMotion) fadeIn(tween(0)) else fadeIn(PeriodicMotion.effectsSpring()) + expandVertically(PeriodicMotion.spatialSpring()),
                        exit = if (noMotion) fadeOut(tween(0)) else fadeOut(PeriodicMotion.effectsSpring()) + shrinkVertically(PeriodicMotion.spatialSpring()),
                    ) {
                        ExpressiveSearchField(
                            query = state.searchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 8.dp)
                                .focusRequester(searchFocusRequester),
                            placeholder = { Text(stringResource(R.string.st_PeriodicTableScreen_e5f6)) },
                            trailingIcon = if (state.searchQuery.isNotEmpty()) {
                                {
                                    ExpressiveIconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.periodic_clear_search),
                                        )
                                    }
                                }
                            } else null,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .toolzBackground()
                .padding(innerPadding),
        ) {
            when (val ds = state.dataState) {
                PeriodicDataState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ExpressiveContainedLoadingIndicator(
                                modifier = Modifier.size(64.dp),
                            )
                            Text(
                                text = stringResource(R.string.st_PeriodicTableScreen_i9j0),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is PeriodicDataState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ExpressiveSurface(
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text(
                                    text = stringResource(R.string.ps_could_not_load),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = ds.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                ToolzExpressiveButton(onClick = { viewModel.loadElements(forceReload = true) }) {
                                    Text(stringResource(R.string.periodic_retry))
                                }
                            }
                        }
                    }
                }

                is PeriodicDataState.Ready -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = state.compareMode,
                            enter = if (noMotion) fadeIn(tween(0)) else fadeIn(PeriodicMotion.effectsSpring()) + expandVertically(PeriodicMotion.spatialSpring()) + scaleIn(initialScale = 0.96f),
                            exit = if (noMotion) fadeOut(tween(0)) else fadeOut(PeriodicMotion.effectsSpring()) + shrinkVertically(PeriodicMotion.spatialSpring()),
                        ) {
                            CompareBanner(
                                first = state.compareFirstZ?.let { elementsByZ[it] },
                                second = state.compareSecondZ?.let { elementsByZ[it] },
                                onOpenCompare = {
                                    val a = state.compareFirstZ
                                    val b = state.compareSecondZ
                                    if (a != null && b != null) {
                                        viewModel.pushSheet(PeriodicSheetRoute.Compare(a, b))
                                    }
                                },
                                onExit = { viewModel.toggleCompareMode(false) },
                            )
                        }

                        AnimatedVisibility(
                            visible = state.viewMode == TableViewMode.TABLE && filteredElements.isEmpty(),
                            enter = if (noMotion) fadeIn(tween(0)) else fadeIn() + expandVertically(PeriodicMotion.spatialSpring()),
                            exit = if (noMotion) fadeOut(tween(0)) else fadeOut() + shrinkVertically(),
                        ) {
                            ExpressiveSurface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.ps_no_match_banner),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    ToolzExpressiveTextButton(onClick = { viewModel.resetFilters() }) {
                                        Text(stringResource(R.string.ps_reset_short))
                                    }
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = state.viewMode,
                            transitionSpec = {
                                if (noMotion) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    (fadeIn(PeriodicMotion.effectsSpring()) +
                                        slideInHorizontally(PeriodicMotion.intOffsetSpring()) { w -> if (forward) w / 4 else -w / 4 } +
                                        scaleIn(initialScale = 0.96f, animationSpec = PeriodicMotion.spatialSpring())) togetherWith
                                        (fadeOut(PeriodicMotion.effectsSpring()) +
                                            slideOutHorizontally(PeriodicMotion.intOffsetSpring()) { w -> if (forward) -w / 5 else w / 5 } +
                                            scaleOut(targetScale = 0.97f, animationSpec = PeriodicMotion.spatialSpring()))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            label = "periodicViewMode",
                        ) { mode ->
                            when (mode) {
                                TableViewMode.INDEX -> ElementIndexView(
                                    elements = filteredElements,
                                    totalCount = allElements.size,
                                    overlayMode = state.overlayMode,
                                    sortOption = state.sortOption,
                                    sortAscending = state.sortAscending,
                                    compactList = state.indexAsCompactList,
                                    activeFilterCount = state.filters.activeCount,
                                    selectedCategories = state.filters.categories,
                                    savedOnly = state.filters.savedOnly,
                                    savedCount = state.prefs.bookmarks.size,
                                    massMode = state.prefs.massDisplayMode,
                                    tempUnit = state.prefs.tempUnit,
                                    tempKelvin = state.temperatureK,
                                    bookmarks = state.prefs.bookmarks,
                                    compareMode = state.compareMode,
                                    compareSelected = compareSelected,
                                    ranges = ranges,
                                    onSelectSort = { viewModel.setSortOption(it) },
                                    onSelectOverlay = { viewModel.setOverlayMode(it) },
                                    onToggleQuickCategory = { cat ->
                                        viewModel.updateFilters { f ->
                                            val next = if (cat in f.categories) f.categories - cat else setOf(cat)
                                            f.copy(categories = next)
                                        }
                                    },
                                    onOpenFilters = { viewModel.pushSheet(PeriodicSheetRoute.Filters) },
                                    onToggleCompactList = { viewModel.toggleIndexLayout() },
                                    onElementTap = { viewModel.onTileTapped(it) },
                                    onResetFilters = { viewModel.resetFilters() },
                                )

                                TableViewMode.TABLE -> PeriodicTableGridView(
                                    elements = allElements,
                                    matchingAtomicNumbers = matchingZ,
                                    overlayMode = state.overlayMode,
                                    tileMetric = state.prefs.tileMetric,
                                    massMode = state.prefs.massDisplayMode,
                                    tempUnit = state.prefs.tempUnit,
                                    tempKelvin = state.temperatureK,
                                    bookmarks = state.prefs.bookmarks,
                                    compareMode = state.compareMode,
                                    compareSelected = compareSelected,
                                    ranges = ranges,
                                    onSelectOverlay = { viewModel.setOverlayMode(it) },
                                    onTogglePhaseSimulator = {
                                        val next = if (state.overlayMode == TableOverlayMode.PHASE_AT_TEMP) {
                                            TableOverlayMode.CATEGORY
                                        } else {
                                            TableOverlayMode.PHASE_AT_TEMP
                                        }
                                        viewModel.setOverlayMode(next)
                                    },
                                    onElementTap = { viewModel.onTileTapped(it) },
                                )

                                TableViewMode.TRENDS -> ElementTrendsView(
                                    allElements = allElements,
                                    property = state.trendProperty,
                                    periodFilter = state.trendPeriodFilter,
                                    groupFilter = state.trendGroupFilter,
                                    logScale = state.trendLogScale,
                                    selectedZ = state.selectedTrendZ,
                                    onSelectProperty = { viewModel.setTrendProperty(it) },
                                    onSelectPeriod = { viewModel.setTrendPeriodFilter(it) },
                                    onSelectGroup = { viewModel.setTrendGroupFilter(it) },
                                    onToggleLogScale = { viewModel.toggleTrendLogScale() },
                                    onSelectElementPoint = { viewModel.selectTrendElement(it) },
                                    onOpenElementDetail = { viewModel.pushSheet(PeriodicSheetRoute.Detail(it)) },
                                )
                            }
                        }
                    }

                    // Bottom thumb-zone dock: optional Phase Simulator + Floating Pill Navigation + Morphing Tools FAB
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = state.viewMode != TableViewMode.TRENDS && state.overlayMode == TableOverlayMode.PHASE_AT_TEMP,
                            enter = if (noMotion) fadeIn(tween(0)) else fadeIn(PeriodicMotion.effectsSpring()) +
                                slideInVertically(PeriodicMotion.intOffsetSpring()) { it / 2 } +
                                expandVertically(PeriodicMotion.spatialSpring()) +
                                scaleIn(initialScale = 0.92f, animationSpec = PeriodicMotion.bouncySpatialSpring()),
                            exit = if (noMotion) fadeOut(tween(0)) else fadeOut(PeriodicMotion.effectsSpring()) +
                                slideOutVertically(PeriodicMotion.intOffsetSpring()) { it / 2 } +
                                shrinkVertically(PeriodicMotion.spatialSpring()),
                        ) {
                            TemperatureSimulatorDock(
                                elements = allElements,
                                temperatureK = state.temperatureK,
                                tempUnit = state.prefs.tempUnit,
                                onTemperatureChange = { viewModel.setTemperatureK(it) },
                                onCycleUnit = {
                                    val next = when (state.prefs.tempUnit) {
                                        TempUnit.CELSIUS -> TempUnit.KELVIN
                                        TempUnit.KELVIN -> TempUnit.FAHRENHEIT
                                        TempUnit.FAHRENHEIT -> TempUnit.CELSIUS
                                    }
                                    viewModel.setTempUnit(next)
                                },
                            )
                        }

                        val filterCount = state.filters.activeCount
                        val toolsOpen = state.sheetStack.lastOrNull() is PeriodicSheetRoute.ToolsHub
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ToolzHorizontalFloatingToolbar(
                                expanded = true,
                                content = {
                                    FloatingNavTab(
                                        icon = Icons.Rounded.GridView,
                                        label = TableViewMode.INDEX.labelRes(),
                                        selected = state.viewMode == TableViewMode.INDEX,
                                        onClick = { viewModel.setViewMode(TableViewMode.INDEX) },
                                    )
                                    FloatingNavTab(
                                        icon = Icons.Rounded.TableChart,
                                        label = TableViewMode.TABLE.labelRes(),
                                        selected = state.viewMode == TableViewMode.TABLE,
                                        onClick = { viewModel.setViewMode(TableViewMode.TABLE) },
                                    )
                                    FloatingNavTab(
                                        icon = Icons.AutoMirrored.Rounded.ShowChart,
                                        label = TableViewMode.TRENDS.labelRes(),
                                        selected = state.viewMode == TableViewMode.TRENDS,
                                        onClick = { viewModel.setViewMode(TableViewMode.TRENDS) },
                                    )
                                },
                            )

                            ToolsCompanionFab(
                                active = toolsOpen || state.compareMode || filterCount > 0,
                                badgeCount = filterCount,
                                onClick = { viewModel.pushSheet(PeriodicSheetRoute.ToolsHub) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Unified sealed sheet back-stack
    if (dataset != null) {
        val hasBackStack = state.sheetStack.size > 1
        when (val top = state.sheetStack.lastOrNull()) {
            PeriodicSheetRoute.ToolsHub -> {
                PeriodicToolsHubSheet(
                    overlayMode = state.overlayMode,
                    activeFilterCount = state.filters.activeCount,
                    compareMode = state.compareMode,
                    bestScore = state.prefs.quizBestScore,
                    bestStreak = state.prefs.quizBestStreak,
                    onOpenMolarMass = { viewModel.pushSheet(PeriodicSheetRoute.MolarMass) },
                    onToggleCompare = {
                        viewModel.popSheet()
                        viewModel.toggleCompareMode(!state.compareMode)
                    },
                    onOpenQuiz = { viewModel.pushSheet(PeriodicSheetRoute.Quiz) },
                    onOpenFilters = { viewModel.pushSheet(PeriodicSheetRoute.Filters) },
                    onOpenLegend = { viewModel.pushSheet(PeriodicSheetRoute.Legend) },
                    onOpenSettings = { viewModel.pushSheet(PeriodicSheetRoute.Settings) },
                    onDismiss = { viewModel.popSheet() },
                )
            }

            is PeriodicSheetRoute.Detail -> {
                val selectedElement = elementsByZ[top.atomicNumber]
                if (selectedElement != null) {
                    val prevElement = elementsByZ[top.atomicNumber - 1]
                    val nextElement = elementsByZ[top.atomicNumber + 1]
                    ElementDetailSheet(
                        element = selectedElement,
                        prevElement = prevElement,
                        nextElement = nextElement,
                        isBookmarked = selectedElement.atomicNumber in state.prefs.bookmarks,
                        audienceDepth = state.prefs.audienceDepth,
                        massMode = state.prefs.massDisplayMode,
                        tempUnit = state.prefs.tempUnit,
                        currentTempK = state.temperatureK,
                        showBack = hasBackStack,
                        onDepthSelected = { viewModel.setAudienceDepth(it) },
                        onToggleBookmark = { viewModel.toggleBookmark(selectedElement.atomicNumber) },
                        onCompare = { viewModel.startComparisonWith(selectedElement.atomicNumber) },
                        onStepElement = { delta -> viewModel.stepSelectedElement(delta) },
                        onDismiss = { viewModel.popSheet() },
                    )
                }
            }

            is PeriodicSheetRoute.Compare -> {
                val e1 = elementsByZ[top.firstZ] ?: allElements.first()
                val e2 = elementsByZ[top.secondZ] ?: allElements.getOrElse(7) { allElements.first() }
                ElementComparisonSheet(
                    allElements = allElements,
                    element1 = e1,
                    element2 = e2,
                    massMode = state.prefs.massDisplayMode,
                    tempUnit = state.prefs.tempUnit,
                    showBack = hasBackStack,
                    onSwap = { viewModel.swapComparisonElements() },
                    onChangeElements = { a, b -> viewModel.setComparisonElements(a, b) },
                    onOpenDetail = { z -> viewModel.pushSheet(PeriodicSheetRoute.Detail(z)) },
                    onDismiss = { viewModel.popSheet() },
                )
            }

            PeriodicSheetRoute.MolarMass -> {
                MolarMassSheet(
                    formulaInput = state.formulaInput,
                    outcome = state.formulaOutcome,
                    showBack = hasBackStack,
                    onFormulaChange = { viewModel.updateFormulaInput(it) },
                    onOpenElement = { z -> viewModel.pushSheet(PeriodicSheetRoute.Detail(z)) },
                    onDismiss = { viewModel.popSheet() },
                )
            }

            PeriodicSheetRoute.Quiz -> {
                QuizAndFlashcardsSheet(
                    allElements = allElements,
                    bookmarks = state.prefs.bookmarks,
                    quizState = state.quiz,
                    bestScore = state.prefs.quizBestScore,
                    bestStreak = state.prefs.quizBestStreak,
                    showBack = hasBackStack,
                    onSelectTopic = { viewModel.setQuizTopic(it) },
                    onSelectPool = { viewModel.setQuizPool(it) },
                    onToggleFlashcardMode = { viewModel.setFlashcardMode(it) },
                    onStartRound = { viewModel.startQuizRound() },
                    onAnswerOption = { viewModel.answerQuizOption(it) },
                    onNextQuestion = { viewModel.nextQuizQuestion() },
                    onResetRound = { viewModel.resetQuizSession() },
                    onFlipCard = { viewModel.flipFlashcard() },
                    onStepCard = { d, size -> viewModel.stepFlashcard(d, size) },
                    onShuffleCard = { size -> viewModel.shuffleFlashcard(size) },
                    onOpenElement = { z -> viewModel.pushSheet(PeriodicSheetRoute.Detail(z)) },
                    onDismiss = { viewModel.popSheet() },
                )
            }

            PeriodicSheetRoute.Legend -> {
                LegendAndBeyond118Sheet(
                    dataset = dataset,
                    overlayMode = state.overlayMode,
                    showBack = hasBackStack,
                    onDismiss = { viewModel.popSheet() },
                )
            }

            PeriodicSheetRoute.Settings -> {
                DisplaySettingsSheet(
                    tempUnit = state.prefs.tempUnit,
                    massMode = state.prefs.massDisplayMode,
                    audienceDepth = state.prefs.audienceDepth,
                    tileMetric = state.prefs.tileMetric,
                    currentTempK = state.temperatureK,
                    showBack = hasBackStack,
                    onSelectTempUnit = { viewModel.setTempUnit(it) },
                    onSelectMassMode = { viewModel.setMassDisplayMode(it) },
                    onSelectAudienceDepth = { viewModel.setAudienceDepth(it) },
                    onSelectTileMetric = { viewModel.setTileMetric(it) },
                    onDismiss = { viewModel.popSheet() },
                )
            }

            PeriodicSheetRoute.Filters -> {
                FilterSheet(
                    filters = state.filters,
                    overlayMode = state.overlayMode,
                    savedCount = state.prefs.bookmarks.size,
                    matchCount = filteredElements.size,
                    tempDescription = PeriodicTableRepository.formatTemperature(
                        state.temperatureK,
                        state.prefs.tempUnit,
                    ),
                    showBack = hasBackStack,
                    onSelectOverlay = { viewModel.setOverlayMode(it) },
                    onUpdateFilters = { viewModel.updateFilters(it) },
                    onReset = { viewModel.resetFilters() },
                    onDismiss = { viewModel.popSheet() },
                )
            }

            null -> Unit
        }
    }
}

@Composable
private fun FloatingNavTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val noMotion = rememberPeriodicNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "navTabBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "navTabFg",
    )
    val corner by animateDpAsState(
        targetValue = when {
            isPressed -> 14.dp
            selected -> 26.dp
            else -> 20.dp
        },
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "navTabCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 0.90f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "navTabScale",
    )

    ExpressiveSurface(
        shape = RoundedCornerShape(corner),
        color = bg,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(corner))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.tick()
                    onClick()
                },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = label
                this.selected = selected
            }
            .animateContentSize(
                animationSpec = if (noMotion) tween(0) else PeriodicMotion.spatialSpring(),
            ),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (selected) 16.dp else 14.dp,
                vertical = 12.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(21.dp),
            )
            AnimatedVisibility(
                visible = selected,
                enter = if (noMotion) fadeIn(tween(0)) else fadeIn(PeriodicMotion.effectsSpring()) + expandHorizontally(PeriodicMotion.spatialSpring()),
                exit = if (noMotion) fadeOut(tween(0)) else fadeOut(PeriodicMotion.effectsSpring()) + shrinkHorizontally(PeriodicMotion.spatialSpring()),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ToolsCompanionFab(
    active: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val noMotion = rememberPeriodicNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val liquidGlass = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val rotation by animateFloatAsState(
        targetValue = if (active && !noMotion) 90f else 0f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "toolsFabRotate",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 0.88f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "toolsFabScale",
    )
    val corner by animateDpAsState(
        targetValue = when {
            isPressed -> 14.dp
            active -> 28.dp
            else -> 18.dp
        },
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "toolsFabCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "toolsFabBg",
    )
    val fg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.effectsSpring(),
        label = "toolsFabFg",
    )
    val toolsDesc = stringResource(R.string.ps_tools_hub_desc)
    val shape = RoundedCornerShape(corner)
    val isDark = com.frerox.toolz.ui.theme.LocalIsDarkTheme.current
    val useGlass = liquidGlass && !performanceMode
    val baseMod = Modifier
        .size(56.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (useGlass) {
                Modifier.liquidGlassEffect(
                    shape = shape,
                    tint = bg.copy(alpha = if (active) 0.72f else if (isDark) 0.42f else 0.62f),
                    shadowRadius = 8.dp,
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                haptic.click()
                onClick()
            },
        )
        .semantics(mergeDescendants = true) { contentDescription = toolsDesc }

    ExpressiveSurface(
        shape = shape,
        color = if (useGlass) Color.Transparent else bg,
        shadowElevation = if (liquidGlass) 0.dp else 4.dp,
        modifier = baseMod,
    ) {
        Box(contentAlignment = Alignment.Center) {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ) {
                            Text(badgeCount.toString())
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
        }
    }
}

@Composable
private fun CompareBanner(
    first: ChemicalElement?,
    second: ChemicalElement?,
    onOpenCompare: () -> Unit,
    onExit: () -> Unit,
) {
    val message = when {
        first == null -> stringResource(R.string.ps_compare_select_two)
        second == null -> stringResource(R.string.ps_compare_selected_one_fmt, first.symbol)
        else -> stringResource(R.string.ps_comparing_two_fmt, first.symbol, second.symbol)
    }
    ExpressiveSurface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (first != null && second != null) {
                ToolzExpressiveTextButton(onClick = onOpenCompare) {
                    Text(stringResource(R.string.ps_view_button))
                }
            }
            ExpressiveIconButton(onClick = onExit, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.ps_exit_compare_desc),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun TemperatureSimulatorDock(
    elements: List<ChemicalElement>,
    temperatureK: Double,
    tempUnit: TempUnit,
    onTemperatureChange: (Double) -> Unit,
    onCycleUnit: () -> Unit,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    var localTempK by remember(temperatureK) { mutableDoubleStateOf(temperatureK) }
    val counts by remember(elements) {
        derivedStateOf {
            var s = 0
            var l = 0
            var g = 0
            var u = 0
            elements.forEach { el ->
                when (PeriodicTableRepository.phaseAtTemperature(el, localTempK)) {
                    ElementPhase.SOLID -> s++
                    ElementPhase.LIQUID -> l++
                    ElementPhase.GAS -> g++
                    ElementPhase.UNKNOWN -> u++
                }
            }
            intArrayOf(s, l, g, u)
        }
    }

    val presets = listOf(
        stringResource(R.string.ps_preset_space) to 3.0,
        "N2" to 77.0,
        "STP" to 298.15,
        stringResource(R.string.ps_preset_body) to 310.15,
        stringResource(R.string.ps_preset_boil) to 373.15,
        "Fe" to 1811.0,
        stringResource(R.string.ps_preset_sun) to 5778.0,
    )

    val shape = RoundedCornerShape(26.dp)
    val useGlass = liquidGlass && !performanceMode
    val dockModifier = if (useGlass) {
        Modifier
            .fillMaxWidth()
            .liquidGlassEffect(
                shape = shape,
                tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f),
                shadowRadius = 10.dp,
            )
    } else {
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    }

    ExpressiveSurface(
        modifier = dockModifier,
        shape = shape,
        color = Color.Transparent,
        border = if (useGlass) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val switchUnitDesc = stringResource(R.string.ps_switch_unit_desc)
                ExpressiveSurface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .bouncyClick(scaleDown = 0.93f, onClick = onCycleUnit)
                        .semantics { contentDescription = switchUnitDesc },
                ) {
                    AnimatedContent(
                        targetState = PeriodicTableRepository.formatTemperature(localTempK, tempUnit),
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tempDockReadout",
                    ) { readout ->
                        Text(
                            text = readout,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.ps_phase_counts_fmt, counts[0], counts[1], counts[2], counts[3]),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }

            ExpressiveSlider(
                value = localTempK.toFloat(),
                onValueChange = { localTempK = it.toDouble() },
                onValueChangeFinished = { onTemperatureChange(localTempK) },
                valueRange = 0f..6000f,
                modifier = Modifier.fillMaxWidth(),
            )

            val presetRowState = rememberLazyListState()
            LazyRow(
                state = presetRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .periodicRowFade(presetRowState, left = 22.dp, right = 22.dp),
            ) {
                items(presets) { (label, k) ->
                    val active = abs(localTempK - k) < 5.0
                    ExpressiveMorphChip(
                        label = label,
                        selected = active,
                        onClick = {
                            localTempK = k
                            onTemperatureChange(k)
                        },
                        accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                        accentContent = MaterialTheme.colorScheme.onSecondaryContainer,
                        restCorner = 12.dp,
                        selectedCorner = 20.dp,
                        minHeight = 36.dp,
                    )
                }
            }
        }
    }
}
