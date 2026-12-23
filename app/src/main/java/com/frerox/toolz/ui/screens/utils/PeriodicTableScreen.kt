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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.*
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ExpressiveSlider
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconToggleButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzHorizontalFloatingToolbar
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.screens.utils.periodic.*
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PeriodicTableScreen(
    onBack: () -> Unit,
    viewModel: PeriodicTableViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    val chipRowState = rememberLazyListState()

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

    Scaffold(
        containerColor = Color.Transparent,
        // Zero insets, like the other Toolz screens: the top bar column pads
        // for the status bar itself. With the default system-bar insets the
        // Scaffold consumes them first and the title lands under the clock.
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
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
                    navigationIcon = {
                        ToolzExpressiveIconButton(onClick = onBack, modifier = Modifier.padding(start = 6.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.st_WorldClockScreen_c3d4),
                            )
                        }
                    },
                    actions = {
                        ToolzExpressiveIconButton(onClick = { viewModel.openSheet(ActiveSheet.MOLAR_MASS) }) {
                            Icon(
                                Icons.Rounded.Calculate,
                                contentDescription = stringResource(R.string.periodic_molar_calc),
                            )
                        }
                        ToolzExpressiveIconToggleButton(
                            checked = state.compareMode,
                            onCheckedChange = { viewModel.toggleCompareMode(it) },
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = stringResource(R.string.st_PeriodicTableScreen_c3d4),
                            )
                        }
                    },
                )

                if (dataset != null) {
                    ExpressiveSearchField(
                        query = state.searchQuery,
                        onQueryChange = { viewModel.setSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        placeholder = { Text(stringResource(R.string.st_PeriodicTableScreen_e5f6)) },
                        trailingIcon = if (state.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.periodic_clear_search),
                                    )
                                }
                            }
                        } else null,
                    )

                    Spacer(Modifier.height(6.dp))

                    ToolzConnectedButtonGroup(
                        selectedIndex = TableViewMode.entries.indexOf(state.viewMode),
                        options = TableViewMode.entries.map { it.labelRes() },
                        onOptionSelected = { viewModel.setViewMode(TableViewMode.entries[it]) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    )

                    if (state.viewMode != TableViewMode.TRENDS) {
                        LazyRow(
                            state = chipRowState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (performanceMode) Modifier
                                    else Modifier.horizontalFadingEdges(chipRowState, left = 20.dp, right = 20.dp),
                                ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                val filterCount = state.filters.activeCount
                                ExpressiveFilterChip(
                                    selected = filterCount > 0,
                                    onClick = { viewModel.openSheet(ActiveSheet.FILTERS) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.FilterList,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (filterCount > 0) stringResource(R.string.ps_filters_count, filterCount)
                                            else stringResource(R.string.periodic_filters),
                                        )
                                    },
                                )
                            }
                            items(TableOverlayMode.entries) { mode ->
                                ExpressiveFilterChip(
                                    selected = state.overlayMode == mode,
                                    onClick = { viewModel.setOverlayMode(mode) },
                                    label = { Text(mode.labelRes()) },
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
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
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.st_PeriodicTableScreen_i9j0),
                                style = MaterialTheme.typography.bodyMedium,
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
                        Column(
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
                            )
                            ToolzExpressiveButton(onClick = { viewModel.loadElements(forceReload = true) }) {
                                Text(stringResource(R.string.periodic_retry))
                            }
                        }
                    }
                }

                is PeriodicDataState.Ready -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(visible = state.compareMode) {
                            CompareBanner(
                                first = state.compareFirstZ?.let { elementsByZ[it] },
                                second = state.compareSecondZ?.let { elementsByZ[it] },
                                onOpenCompare = {
                                    if (state.compareFirstZ != null && state.compareSecondZ != null) {
                                        viewModel.openSheet(ActiveSheet.COMPARE)
                                    }
                                },
                                onExit = { viewModel.toggleCompareMode(false) },
                            )
                        }

                        AnimatedVisibility(
                            visible = state.viewMode == TableViewMode.TABLE && filteredElements.isEmpty(),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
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
                                    fadeIn() togetherWith fadeOut()
                                } else {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    val floatSpec = spring<Float>(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                    val intSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                    ((fadeIn(floatSpec) +
                                        slideInHorizontally(intSpec) { w -> if (forward) w / 4 else -w / 4 } +
                                        scaleIn(initialScale = 0.985f, animationSpec = floatSpec)) togetherWith
                                        (fadeOut(floatSpec) +
                                            slideOutHorizontally(intSpec) { w -> if (forward) -w / 5 else w / 5 } +
                                            scaleOut(targetScale = 0.99f, animationSpec = floatSpec)))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            label = "periodicViewMode",
                        ) { mode ->
                            when (mode) {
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
                                    onElementTap = { viewModel.onTileTapped(it) },
                                )

                                TableViewMode.INDEX -> ElementIndexView(
                                    elements = filteredElements,
                                    overlayMode = state.overlayMode,
                                    sortOption = state.sortOption,
                                    sortAscending = state.sortAscending,
                                    compactList = state.indexAsCompactList,
                                    massMode = state.prefs.massDisplayMode,
                                    tempUnit = state.prefs.tempUnit,
                                    tempKelvin = state.temperatureK,
                                    bookmarks = state.prefs.bookmarks,
                                    compareMode = state.compareMode,
                                    compareSelected = compareSelected,
                                    ranges = ranges,
                                    onSelectSort = { viewModel.setSortOption(it) },
                                    onToggleCompactList = { viewModel.toggleIndexLayout() },
                                    onElementTap = { viewModel.onTileTapped(it) },
                                    onResetFilters = { viewModel.resetFilters() },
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
                                    onOpenElementDetail = { viewModel.selectElement(it) },
                                )
                            }
                        }
                    }

                    // Bottom floating controls: Temperature simulator (when active) + Expressive toolbar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = state.viewMode != TableViewMode.TRENDS && state.overlayMode == TableOverlayMode.PHASE_AT_TEMP,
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

                        ToolzHorizontalFloatingToolbar(
                            expanded = true,
                            content = {
                                ToolbarAction(
                                    icon = Icons.Rounded.School,
                                    label = stringResource(R.string.periodic_quiz),
                                    active = state.activeSheet == ActiveSheet.QUIZ,
                                    onClick = { viewModel.openSheet(ActiveSheet.QUIZ) },
                                )
                                ToolbarAction(
                                    icon = Icons.Rounded.Info,
                                    label = stringResource(R.string.periodic_legend),
                                    active = state.activeSheet == ActiveSheet.LEGEND,
                                    onClick = { viewModel.openSheet(ActiveSheet.LEGEND) },
                                )
                                ToolbarAction(
                                    icon = Icons.Rounded.Tune,
                                    label = stringResource(R.string.periodic_settings),
                                    active = state.activeSheet == ActiveSheet.SETTINGS,
                                    onClick = { viewModel.openSheet(ActiveSheet.SETTINGS) },
                                )
                                ToolbarAction(
                                    icon = if (state.filters.savedOnly) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    label = if (state.prefs.bookmarks.isNotEmpty()) {
                                        "Saved (${state.prefs.bookmarks.size})"
                                    } else {
                                        stringResource(R.string.periodic_saved)
                                    },
                                    active = state.filters.savedOnly,
                                    onClick = { viewModel.toggleSavedOnlyQuick() },
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    // Active element detail sheet
    val selectedElement = state.selectedElementZ?.let { elementsByZ[it] }
    if (selectedElement != null) {
        ElementDetailSheet(
            element = selectedElement,
            isBookmarked = selectedElement.atomicNumber in state.prefs.bookmarks,
            audienceDepth = state.prefs.audienceDepth,
            massMode = state.prefs.massDisplayMode,
            tempUnit = state.prefs.tempUnit,
            currentTempK = state.temperatureK,
            onDepthSelected = { viewModel.setAudienceDepth(it) },
            onToggleBookmark = { viewModel.toggleBookmark(selectedElement.atomicNumber) },
            onCompare = { viewModel.startComparisonWith(selectedElement.atomicNumber) },
            onStepElement = { delta -> viewModel.stepSelectedElement(delta) },
            onDismiss = { viewModel.selectElement(null) },
        )
    }

    // Active companion sheets
    if (dataset != null) {
        when (state.activeSheet) {
            ActiveSheet.COMPARE -> {
                val e1 = state.compareFirstZ?.let { elementsByZ[it] } ?: allElements.first()
                val e2 = state.compareSecondZ?.let { elementsByZ[it] } ?: allElements.getOrElse(7) { allElements.first() }
                ElementComparisonSheet(
                    allElements = allElements,
                    element1 = e1,
                    element2 = e2,
                    massMode = state.prefs.massDisplayMode,
                    tempUnit = state.prefs.tempUnit,
                    onSwap = { viewModel.swapComparisonElements() },
                    onChangeElements = { a, b -> viewModel.setComparisonElements(a, b) },
                    onOpenDetail = { z ->
                        viewModel.closeSheet()
                        viewModel.selectElement(z)
                    },
                    onDismiss = { viewModel.closeSheet() },
                )
            }

            ActiveSheet.MOLAR_MASS -> {
                MolarMassSheet(
                    formulaInput = state.formulaInput,
                    outcome = state.formulaOutcome,
                    onFormulaChange = { viewModel.updateFormulaInput(it) },
                    onOpenElement = { z ->
                        viewModel.closeSheet()
                        viewModel.selectElement(z)
                    },
                    onDismiss = { viewModel.closeSheet() },
                )
            }

            ActiveSheet.QUIZ -> {
                QuizAndFlashcardsSheet(
                    allElements = allElements,
                    bookmarks = state.prefs.bookmarks,
                    quizState = state.quiz,
                    bestScore = state.prefs.quizBestScore,
                    bestStreak = state.prefs.quizBestStreak,
                    onSelectTopic = { viewModel.setQuizTopic(it) },
                    onSelectPool = { viewModel.setQuizPool(it) },
                    onToggleFlashcardMode = { viewModel.setFlashcardMode(it) },
                    onStartRound = { viewModel.startQuizRound() },
                    onAnswerOption = { viewModel.answerQuizOption(it) },
                    onNextQuestion = { viewModel.nextQuizQuestion() },
                    onResetRound = { viewModel.resetQuizSession() },
                    onFlipCard = { viewModel.flipFlashcard() },
                    onStepCard = { d, size -> viewModel.stepFlashcard(d, size) },
                    onDismiss = { viewModel.closeSheet() },
                )
            }

            ActiveSheet.LEGEND -> {
                LegendAndBeyond118Sheet(
                    dataset = dataset,
                    overlayMode = state.overlayMode,
                    onDismiss = { viewModel.closeSheet() },
                )
            }

            ActiveSheet.SETTINGS -> {
                DisplaySettingsSheet(
                    tempUnit = state.prefs.tempUnit,
                    massMode = state.prefs.massDisplayMode,
                    audienceDepth = state.prefs.audienceDepth,
                    tileMetric = state.prefs.tileMetric,
                    onSelectTempUnit = { viewModel.setTempUnit(it) },
                    onSelectMassMode = { viewModel.setMassDisplayMode(it) },
                    onSelectAudienceDepth = { viewModel.setAudienceDepth(it) },
                    onSelectTileMetric = { viewModel.setTileMetric(it) },
                    onDismiss = { viewModel.closeSheet() },
                )
            }

            ActiveSheet.FILTERS -> {
                FilterSheet(
                    filters = state.filters,
                    savedCount = state.prefs.bookmarks.size,
                    matchCount = filteredElements.size,
                    tempDescription = PeriodicTableRepository.formatTemperature(
                        state.temperatureK,
                        state.prefs.tempUnit,
                    ),
                    onUpdateFilters = { viewModel.updateFilters(it) },
                    onReset = { viewModel.resetFilters() },
                    onDismiss = { viewModel.closeSheet() },
                )
            }

            ActiveSheet.NONE -> Unit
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
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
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
            IconButton(onClick = onExit, modifier = Modifier.size(32.dp)) {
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
    // Isolate 60/120 Hz drag scrubbing locally so the entire PeriodicTableScreen
    // only updates phase colors when the user releases the thumb or taps a preset.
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

    val shape = RoundedCornerShape(24.dp)
    val dockModifier = if (liquidGlass && !performanceMode) {
        Modifier
            .fillMaxWidth()
            .liquidGlassEffect(shape = shape, shadowRadius = 10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
    }

    Surface(
        modifier = dockModifier,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val switchUnitDesc = stringResource(R.string.ps_switch_unit_desc)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .bouncyClick(scaleDown = 0.94f, onClick = onCycleUnit)
                        .semantics { contentDescription = switchUnitDesc },
                ) {
                    Text(
                        text = PeriodicTableRepository.formatTemperature(localTempK, tempUnit),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.then(
                    if (performanceMode) Modifier
                    else Modifier.horizontalFadingEdges(presetRowState, left = 14.dp, right = 14.dp),
                ),
            ) {
                items(presets) { (label, k) ->
                    val active = kotlin.math.abs(localTempK - k) < 5.0
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .bouncyClick(scaleDown = 0.92f) {
                                localTempK = k
                                onTemperatureChange(k)
                            },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val fg = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .bouncyClick(scaleDown = 0.94f, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 2.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
            )
        }
    }
}
