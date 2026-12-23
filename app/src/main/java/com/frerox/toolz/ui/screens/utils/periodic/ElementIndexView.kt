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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.ElementSortOption
import com.frerox.toolz.data.periodic.MassDisplayMode
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TableOverlayMode
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode

@Composable
fun ElementIndexView(
    elements: List<ChemicalElement>,
    overlayMode: TableOverlayMode,
    sortOption: ElementSortOption,
    sortAscending: Boolean,
    compactList: Boolean,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    tempKelvin: Double,
    bookmarks: Set<Int>,
    compareMode: Boolean,
    compareSelected: Set<Int>,
    ranges: OverlayRanges,
    onSelectSort: (ElementSortOption) -> Unit,
    onToggleCompactList: () -> Unit,
    onElementTap: (Int) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion

    var sortMenuOpen by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val useTintedSurface = overlayMode != TableOverlayMode.CATEGORY

    Column(modifier = modifier.fillMaxSize()) {
        // Calm, clear sort and layout strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .bouncyClick(scaleDown = 0.96f) { sortMenuOpen = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = sortOption.labelRes(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Icon(
                            imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = if (sortAscending) stringResource(R.string.ps_ascending_desc) else stringResource(R.string.ps_descending_desc),
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                    shape = RoundedCornerShape(20.dp),
                ) {
                    ElementSortOption.entries.forEach { opt ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    opt.labelRes(),
                                    fontWeight = if (opt == sortOption) FontWeight.Bold else FontWeight.Medium,
                                    color = if (opt == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            onClick = {
                                onSelectSort(opt)
                                sortMenuOpen = false
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = stringResource(R.string.ps_shown_fmt, elements.size),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val layoutToggleDesc = stringResource(
                if (compactList) R.string.ps_switch_grid_desc else R.string.ps_switch_list_desc,
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .bouncyClick(scaleDown = 0.92f, onClick = onToggleCompactList)
                    .semantics { contentDescription = layoutToggleDesc },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = compactList,
                        transitionSpec = {
                            if (noMotion) fadeIn() togetherWith fadeOut()
                            else (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith fadeOut()
                        },
                        label = "indexLayoutIcon",
                    ) { isList ->
                        Icon(
                            imageVector = if (isList) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = when {
                elements.isEmpty() -> 0
                compactList -> 1
                else -> 2
            },
            transitionSpec = {
                if (noMotion) {
                    fadeIn() togetherWith fadeOut()
                } else {
                    (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                        scaleIn(initialScale = 0.97f, animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))) togetherWith
                        fadeOut(spring(stiffness = Spring.StiffnessMedium))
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
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.SearchOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.ps_no_elements_found),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.ps_no_elements_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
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
                                else Modifier.fadingEdges(listState, top = 14.dp, bottom = 52.dp),
                            ),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 148.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(elements, key = { _, el -> el.atomicNumber }) { index, el ->
                            val colors = resolveTileColors(el, overlayMode, tempKelvin, ranges, isDark)
                            val accent = PeriodicElementPalette.categoryAccent(el.category, isDark)
                            val selected = compareMode && el.atomicNumber in compareSelected
                            val baseBg = if (useTintedSurface) colors.container else MaterialTheme.colorScheme.surfaceContainerHigh
                            val containerBg by animateColorAsState(
                                targetValue = if (selected) lerp(baseBg, accent, 0.24f) else baseBg,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "listCardBg",
                            )
                            val ink = if (useTintedSurface && !selected) colors.content else MaterialTheme.colorScheme.onSurface
                            val subInk = if (useTintedSurface && !selected) colors.content.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant
                            var focused by remember { mutableStateOf(false) }

                            StaggeredEntrance(
                                index = index.coerceAtMost(14),
                                delayMillis = (index.coerceAtMost(10) * 16L),
                                modifier = Modifier.animateItem(
                                    placementSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                                ),
                            ) {
                                ExpressiveCard(
                                    onClick = { onElementTap(el.atomicNumber) },
                                    compactGlass = true,
                                    modifier = Modifier.onFocusChanged { focused = it.isFocused },
                                    shape = RoundedCornerShape(24.dp),
                                    containerColor = containerBg,
                                    contentColor = if (useTintedSurface && !selected) colors.content else MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(
                                        width = if (selected || focused) 2.dp else 1.dp,
                                        color = if (selected || focused) accent else accent.copy(alpha = if (useTintedSurface) 0.28f else 0.18f),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (useTintedSurface) colors.content.copy(alpha = 0.10f) else accent.copy(alpha = 0.14f),
                                            modifier = Modifier.size(52.dp),
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.Center,
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                Text(
                                                    text = el.atomicNumber.toString(),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    color = if (useTintedSurface) colors.content else accent,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                Text(
                                                    text = el.symbol,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (useTintedSurface) colors.content else accent,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = el.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (el.atomicNumber in bookmarks) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Bookmark,
                                                        contentDescription = stringResource(R.string.ps_saved_desc),
                                                        tint = if (useTintedSurface) colors.content else accent,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = el.category,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = subInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = PeriodicTableRepository.formatWeight(el, massMode),
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = ink,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = phaseLabelRes(PeriodicTableRepository.phaseAtTemperature(el, tempKelvin)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = subInk,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (performanceMode) Modifier
                                else Modifier.fadingEdges(gridState, top = 14.dp, bottom = 52.dp),
                            ),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 148.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(elements, key = { _, el -> el.atomicNumber }) { index, el ->
                            val colors = resolveTileColors(el, overlayMode, tempKelvin, ranges, isDark)
                            val accent = PeriodicElementPalette.categoryAccent(el.category, isDark)
                            val selected = compareMode && el.atomicNumber in compareSelected
                            val baseBg = if (useTintedSurface) colors.container else MaterialTheme.colorScheme.surfaceContainerHigh
                            val containerBg by animateColorAsState(
                                targetValue = if (selected) lerp(baseBg, accent, 0.24f) else baseBg,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "gridCardBg",
                            )
                            var focused by remember { mutableStateOf(false) }
                            val symbolColor = if (useTintedSurface && !selected) colors.content else accent
                            val nameColor = if (useTintedSurface && !selected) colors.content.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurface
                            val subColor = if (useTintedSurface && !selected) colors.content.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant

                            StaggeredEntrance(
                                index = index.coerceAtMost(18),
                                delayMillis = (index.coerceAtMost(12) * 14L),
                                modifier = Modifier.animateItem(
                                    placementSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                                ),
                            ) {
                                ExpressiveCard(
                                    onClick = { onElementTap(el.atomicNumber) },
                                    compactGlass = true,
                                    modifier = Modifier
                                        .aspectRatio(0.94f)
                                        .onFocusChanged { focused = it.isFocused },
                                    shape = RoundedCornerShape(28.dp),
                                    containerColor = containerBg,
                                    contentColor = if (useTintedSurface && !selected) colors.content else MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(
                                        width = if (selected || focused) 2.2.dp else 1.dp,
                                        color = if (selected || focused) accent else accent.copy(alpha = if (useTintedSurface) 0.30f else 0.22f),
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = el.atomicNumber.toString(),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Black,
                                                color = symbolColor,
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = stringResource(R.string.ps_selected_comparison_desc),
                                                    tint = symbolColor,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            } else if (el.atomicNumber in bookmarks) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Bookmark,
                                                    contentDescription = stringResource(R.string.ps_saved_desc),
                                                    tint = symbolColor,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            } else if (el.radioactive) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = symbolColor.copy(alpha = 0.14f),
                                                ) {
                                                    Text(
                                                        text = "rad",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                                        color = symbolColor,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = el.symbol,
                                            style = MaterialTheme.typography.headlineLarge,
                                            fontWeight = FontWeight.Black,
                                            color = symbolColor,
                                            maxLines = 1,
                                        )

                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = el.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = nameColor,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = PeriodicTableRepository.formatWeight(el, massMode),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.5.sp,
                                                    letterSpacing = 0.sp,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = subColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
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
    }
}
