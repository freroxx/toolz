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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.ElementSortOption
import com.frerox.toolz.data.periodic.MassDisplayMode
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TableOverlayMode
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale

@Composable
fun ElementIndexView(
    elements: List<ChemicalElement>,
    totalCount: Int,
    overlayMode: TableOverlayMode,
    sortOption: ElementSortOption,
    sortAscending: Boolean,
    compactList: Boolean,
    activeFilterCount: Int,
    selectedCategories: Set<String>,
    savedOnly: Boolean,
    savedCount: Int,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    tempKelvin: Double,
    bookmarks: Set<Int>,
    compareMode: Boolean,
    compareSelected: Set<Int>,
    ranges: OverlayRanges,
    onSelectSort: (ElementSortOption) -> Unit,
    onSelectOverlay: (TableOverlayMode) -> Unit,
    onToggleQuickCategory: (String) -> Unit,
    onOpenFilters: () -> Unit,
    onToggleCompactList: () -> Unit,
    onElementTap: (Int) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val noMotion = rememberPeriodicNoMotion()

    var sortMenuOpen by remember { mutableStateOf(false) }
    var overlayMenuOpen by remember { mutableStateOf(false) }
    val chipRowState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val sortArrowRot by animateFloatAsState(
        targetValue = if (sortAscending) 0f else 180f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "sortArrowRot",
    )

    Column(modifier = modifier.fillMaxSize()) {
        // Single calm fading horizontal control strip with 1-tap category pills
        LazyRow(
            state = chipRowState,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (performanceMode) Modifier
                    else Modifier.horizontalFadingEdges(chipRowState, left = 24.dp, right = 24.dp),
                ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "ctrl_filters") {
                ExpressiveMorphChip(
                    label = if (activeFilterCount > 0) {
                        stringResource(R.string.ps_filters_count, activeFilterCount)
                    } else {
                        stringResource(R.string.periodic_filters)
                    },
                    selected = activeFilterCount > 0,
                    leadingIcon = Icons.Rounded.FilterList,
                    onClick = onOpenFilters,
                )
            }

            item(key = "ctrl_sort") {
                Box {
                    ExpressiveMorphChip(
                        label = sortOption.labelRes(),
                        selected = sortOption != ElementSortOption.ATOMIC_NUMBER || !sortAscending,
                        leadingIcon = Icons.AutoMirrored.Rounded.Sort,
                        trailingIcon = null,
                        onClick = { sortMenuOpen = true },
                    )
                    // Overlay directional arrow subtly on top-end when not default order
                    if (sortOption != ElementSortOption.ATOMIC_NUMBER || !sortAscending) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(12.dp)
                                .graphicsLayer { rotationZ = sortArrowRot },
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        ElementSortOption.entries.forEach { opt ->
                            val isCurrent = opt == sortOption
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            opt.labelRes(),
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .graphicsLayer { rotationZ = sortArrowRot },
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    onSelectSort(opt)
                                    sortMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            item(key = "ctrl_overlay") {
                Box {
                    ExpressiveMorphChip(
                        label = overlayMode.labelRes(),
                        selected = overlayMode != TableOverlayMode.CATEGORY,
                        leadingIcon = Icons.Rounded.Palette,
                        trailingIcon = Icons.Rounded.ArrowDropDown,
                        onClick = { overlayMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = overlayMenuOpen,
                        onDismissRequest = { overlayMenuOpen = false },
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        TableOverlayMode.entries.forEach { mode ->
                            val isCurrent = mode == overlayMode
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        mode.labelRes(),
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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

            item(key = "ctrl_layout") {
                ExpressiveMorphChip(
                    label = if (compactList) "Grid" else "List",
                    selected = compactList,
                    leadingIcon = if (compactList) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                    onClick = onToggleCompactList,
                )
            }

            // Quick 1-tap element family chips
            items(PeriodicElementPalette.ALL_CATEGORIES, key = { "cat_$it" }) { cat ->
                val catColors = PeriodicElementPalette.categoryTileColors(cat, isDark)
                ExpressiveMorphChip(
                    label = cat,
                    selected = cat in selectedCategories,
                    showCheckWhenSelected = true,
                    accentContainer = catColors.container,
                    accentContent = catColors.content,
                    onClick = { onToggleQuickCategory(cat) },
                )
            }
        }

        // Main content area with smooth animated mode transitions
        AnimatedContent(
            targetState = when {
                elements.isEmpty() -> 0
                compactList -> 1
                else -> 2
            },
            transitionSpec = {
                if (noMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (fadeIn(PeriodicMotion.effectsSpring()) +
                        scaleIn(initialScale = 0.96f, animationSpec = PeriodicMotion.spatialSpring())) togetherWith
                        (fadeOut(PeriodicMotion.effectsSpring()) +
                            scaleOut(targetScale = 0.98f, animationSpec = PeriodicMotion.effectsSpring()))
                }
            },
            modifier = Modifier.weight(1f),
            label = "indexContentMode",
        ) { mode ->
            when (mode) {
                0 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (savedOnly) Icons.Rounded.BookmarkBorder else Icons.Rounded.SearchOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = if (savedOnly && savedCount == 0) {
                                        stringResource(R.string.ps_empty_saved_pool)
                                    } else {
                                        stringResource(R.string.ps_no_elements_found)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (savedOnly && savedCount == 0) {
                                        stringResource(R.string.ps_open_saved_empty_hint)
                                    } else {
                                        stringResource(R.string.ps_no_elements_hint)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(18.dp))
                                ToolzExpressiveButton(onClick = onResetFilters) {
                                    Text(stringResource(R.string.ps_reset_filters))
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (performanceMode) Modifier
                                else Modifier.fadingEdges(listState, top = 18.dp, bottom = 72.dp),
                            ),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 148.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(elements, key = { _, el -> el.atomicNumber }) { index, el ->
                            val colors = resolveTileColors(el, overlayMode, tempKelvin, ranges, isDark)
                            val selected = compareMode && el.atomicNumber in compareSelected
                            val metricText = activeElementMetric(el, sortOption, overlayMode, massMode, tempUnit)
                            val phaseText = phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(el, tempKelvin))
                            StaggeredEntrance(
                                index = index.coerceAtMost(12),
                                delayMillis = index.coerceAtMost(8) * 18L,
                                modifier = Modifier.animateItem(
                                    placementSpec = if (noMotion) null else PeriodicMotion.spatialSpring(),
                                ),
                            ) {
                                SpecimenListRow(
                                    element = el,
                                    containerColor = colors.container,
                                    contentColor = colors.content,
                                    borderColor = colors.border,
                                    metricText = metricText,
                                    phaseText = phaseText,
                                    bookmarked = el.atomicNumber in bookmarks,
                                    selected = selected,
                                    onClick = { onElementTap(el.atomicNumber) },
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 108.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (performanceMode) Modifier
                                else Modifier.fadingEdges(gridState, top = 18.dp, bottom = 72.dp),
                            ),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 148.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(elements, key = { _, el -> el.atomicNumber }) { index, el ->
                            val colors = resolveTileColors(el, overlayMode, tempKelvin, ranges, isDark)
                            val selected = compareMode && el.atomicNumber in compareSelected
                            val metricText = activeElementMetric(el, sortOption, overlayMode, massMode, tempUnit)
                            StaggeredEntrance(
                                index = index.coerceAtMost(15),
                                delayMillis = index.coerceAtMost(9) * 16L,
                                modifier = Modifier.animateItem(
                                    placementSpec = if (noMotion) null else PeriodicMotion.spatialSpring(),
                                ),
                            ) {
                                SpecimenTileCard(
                                    element = el,
                                    containerColor = colors.container,
                                    contentColor = colors.content,
                                    borderColor = colors.border,
                                    metricText = metricText,
                                    bookmarked = el.atomicNumber in bookmarks,
                                    selected = selected,
                                    onClick = { onElementTap(el.atomicNumber) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean, iconic specimen tile modeled after a real periodic table square
 * with Material 3 Expressive corner morphing, smooth color crossfade, and
 * spring tap feedback. Zero dividers, zero nested boxes, zero clutter.
 */
@Composable
private fun SpecimenTileCard(
    element: ChemicalElement,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    metricText: String,
    bookmarked: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val noMotion = rememberPeriodicNoMotion()
    val liquidGlass = LocalLiquidGlassEnabled.current
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var focused by remember { mutableStateOf(false) }

    val corner by animateDpAsState(
        targetValue = when {
            isPressed -> 14.dp
            selected -> 30.dp
            else -> 24.dp
        },
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "specimenCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 0.92f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "specimenScale",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) lerp(containerColor, contentColor, 0.14f) else containerColor,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "specimenBg",
    )
    val fg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "specimenFg",
    )
    val border by animateColorAsState(
        targetValue = if (selected || focused) fg else borderColor,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "specimenBorder",
    )
    val shape = RoundedCornerShape(corner)
    val tileDesc = stringResource(
        R.string.ps_tile_desc_main,
        element.name,
        element.symbol,
        element.atomicNumber,
        element.category,
    ) + ", $metricText"

    Surface(
        shape = shape,
        color = if (liquidGlass) Color.Transparent else bg,
        border = BorderStroke(if (selected || focused) 2.2.dp else 1.dp, border),
        modifier = Modifier
            .aspectRatio(0.92f)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassTile(
                        shape = shape,
                        tint = bg.copy(alpha = 0.80f),
                        rimColor = Color.White.copy(alpha = 0.30f),
                        shadowRadius = null,
                    )
                } else Modifier,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.click()
                    onClick()
                },
            )
            .semantics(mergeDescendants = true) { contentDescription = tileDesc },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = element.atomicNumber.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = fg.copy(alpha = 0.84f),
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.ps_selected_comparison_desc),
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                } else if (bookmarked) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = stringResource(R.string.ps_saved_desc),
                        tint = fg,
                        modifier = Modifier.size(15.dp),
                    )
                } else if (element.radioactive) {
                    Text(
                        text = "rad",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = fg.copy(alpha = 0.78f),
                    )
                }
            }

            Text(
                text = element.symbol,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = fg,
                maxLines = 1,
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = element.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                AnimatedContent(
                    targetState = metricText,
                    transitionSpec = {
                        if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else fadeIn(PeriodicMotion.effectsSpring()) togetherWith fadeOut(PeriodicMotion.effectsSpring())
                    },
                    label = "specimenMetric",
                ) { txt ->
                    Text(
                        text = txt,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = fg.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecimenListRow(
    element: ChemicalElement,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    metricText: String,
    phaseText: String,
    bookmarked: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val noMotion = rememberPeriodicNoMotion()
    val liquidGlass = LocalLiquidGlassEnabled.current
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var focused by remember { mutableStateOf(false) }

    val corner by animateDpAsState(
        targetValue = when {
            isPressed -> 14.dp
            selected -> 28.dp
            else -> 22.dp
        },
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "listRowCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 0.96f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "listRowScale",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) lerp(containerColor, contentColor, 0.14f) else containerColor,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "listRowBg",
    )
    val fg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.fastColorTween(),
        label = "listRowFg",
    )
    val shape = RoundedCornerShape(corner)

    Surface(
        shape = shape,
        color = if (liquidGlass) Color.Transparent else bg,
        border = BorderStroke(if (selected || focused) 2.dp else 1.dp, if (selected || focused) fg else borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassTile(
                        shape = shape,
                        tint = bg.copy(alpha = 0.80f),
                        rimColor = Color.White.copy(alpha = 0.28f),
                        shadowRadius = null,
                    )
                } else Modifier,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.click()
                    onClick()
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(52.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = element.atomicNumber.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = fg.copy(alpha = 0.8f),
                )
                Text(
                    text = element.symbol,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = fg,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = element.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                    } else if (bookmarked) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                    }
                }
                Text(
                    text = element.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = metricText,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = fg,
                    maxLines = 1,
                )
                Text(
                    text = phaseText,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.8f),
                )
            }
        }
    }
}

private fun activeElementMetric(
    el: ChemicalElement,
    sortOption: ElementSortOption,
    overlayMode: TableOverlayMode,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
): String {
    val locale = Locale.US
    return when (sortOption) {
        ElementSortOption.ELECTRONEGATIVITY -> el.electronegativityPauling?.let { String.format(locale, "EN %.2f", it) } ?: "N/A"
        ElementSortOption.ATOMIC_RADIUS -> el.atomicRadiusPm?.let { "$it pm" } ?: "N/A"
        ElementSortOption.IONIZATION_ENERGY -> el.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.0f kJ", it) } ?: "N/A"
        ElementSortOption.DENSITY -> el.densityGcm3?.let { String.format(locale, "%.3g g/cm³", it) } ?: "N/A"
        ElementSortOption.MELTING_POINT -> PeriodicTableRepository.formatTemperature(el.meltingPointK, tempUnit, el.isThermalPredicted)
        ElementSortOption.BOILING_POINT -> PeriodicTableRepository.formatTemperature(el.boilingPointK, tempUnit, el.isThermalPredicted)
        ElementSortOption.DISCOVERY_YEAR -> el.discoveryYearDisplay
        ElementSortOption.ATOMIC_NUMBER,
        ElementSortOption.NAME,
        ElementSortOption.ATOMIC_MASS -> when (overlayMode) {
            TableOverlayMode.ELECTRONEGATIVITY -> el.electronegativityPauling?.let { String.format(locale, "EN %.2f", it) } ?: "N/A"
            TableOverlayMode.ATOMIC_RADIUS -> el.atomicRadiusPm?.let { "$it pm" } ?: "N/A"
            TableOverlayMode.IONIZATION_ENERGY -> el.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.0f kJ", it) } ?: "N/A"
            TableOverlayMode.DENSITY -> el.densityGcm3?.let { String.format(locale, "%.3g g/cm³", it) } ?: "N/A"
            TableOverlayMode.MELTING_POINT -> PeriodicTableRepository.formatTemperature(el.meltingPointK, tempUnit, el.isThermalPredicted)
            TableOverlayMode.DISCOVERY_ERA -> el.discoveryYearDisplay
            TableOverlayMode.ABUNDANCE_CRUST -> PeriodicTableRepository.formatPpm(el.abundanceCrustPpm)
            TableOverlayMode.BLOCK -> "${el.block}-block"
            else -> PeriodicTableRepository.formatWeight(el, massMode)
        }
    }
}
