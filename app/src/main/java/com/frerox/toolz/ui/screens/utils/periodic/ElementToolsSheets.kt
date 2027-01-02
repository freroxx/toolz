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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.*
import com.frerox.toolz.ui.components.ExpressiveCircularProgressIndicator
import com.frerox.toolz.ui.components.ExpressiveLinearProgressIndicator
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.screens.utils.ElementFilters
import com.frerox.toolz.ui.screens.utils.QuizSessionState
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodicToolsHubSheet(
    overlayMode: TableOverlayMode,
    activeFilterCount: Int,
    compareMode: Boolean,
    bestScore: Int,
    bestStreak: Int,
    onOpenMolarMass: () -> Unit,
    onToggleCompare: () -> Unit,
    onOpenQuiz: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenLegend: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .periodicSheetScroll(scrollState, top = 28.dp, bottom = 48.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.ps_tools_hub_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )

            StaggeredEntrance(index = 0, delayMillis = 0L) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                ) {
                    ToolHubTile(
                        icon = Icons.Rounded.Calculate,
                        title = stringResource(R.string.periodic_molar_calc),
                        subtitle = stringResource(R.string.ps_tools_molar_sub),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenMolarMass,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    ToolHubTile(
                        icon = Icons.AutoMirrored.Rounded.CompareArrows,
                        title = stringResource(R.string.st_PeriodicTableScreen_c3d4),
                        subtitle = stringResource(R.string.ps_tools_compare_sub),
                        containerColor = if (compareMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (compareMode) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onToggleCompare,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }

            StaggeredEntrance(index = 1, delayMillis = 35L) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                ) {
                    ToolHubTile(
                        icon = Icons.Rounded.School,
                        title = stringResource(R.string.ps_study_quiz),
                        subtitle = if (bestScore > 0) {
                            stringResource(R.string.ps_tools_quiz_best_fmt, bestScore, bestStreak)
                        } else {
                            stringResource(R.string.ps_tools_quiz_sub)
                        },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = onOpenQuiz,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    ToolHubTile(
                        icon = Icons.Rounded.FilterList,
                        title = stringResource(R.string.periodic_filters),
                        subtitle = if (activeFilterCount > 0) {
                            stringResource(R.string.ps_tools_filters_active_fmt, activeFilterCount)
                        } else {
                            stringResource(R.string.ps_tools_filters_sub)
                        },
                        containerColor = if (activeFilterCount > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (activeFilterCount > 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        onClick = onOpenFilters,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }

            StaggeredEntrance(index = 2, delayMillis = 70L) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                ) {
                    ToolHubTile(
                        icon = Icons.Rounded.Info,
                        title = stringResource(R.string.ps_legend_title),
                        subtitle = stringResource(R.string.ps_tools_legend_sub) + " (${overlayMode.labelRes()})",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onOpenLegend,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    ToolHubTile(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.ps_display_title),
                        subtitle = stringResource(R.string.ps_tools_display_sub),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolHubTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val noMotion = rememberPeriodicNoMotion()
    val haptic = rememberToolzHapticFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val corner by animateDpAsState(
        targetValue = if (isPressed) 14.dp else 26.dp,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "hubTileCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 0.94f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "hubTileScale",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isPressed && !noMotion) 1.18f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "hubIconScale",
    )
    val shape = RoundedCornerShape(corner)
    val liquidGlass = LocalLiquidGlassEnabled.current
    val isDark = LocalIsDarkTheme.current

    ExpressiveSurface(
        shape = shape,
        color = if (liquidGlass) Color.Transparent else containerColor,
        modifier = modifier
            .heightIn(min = 136.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassTile(
                        shape = shape,
                        tint = containerColor.copy(alpha = if (isDark) 0.56f else 0.78f),
                        rimColor = Color.White.copy(alpha = if (isDark) 0.24f else 0.50f),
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ExpressiveSurface(
                shape = RoundedCornerShape(12.dp),
                color = contentColor.copy(alpha = 0.12f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.80f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElementComparisonSheet(
    allElements: List<ChemicalElement>,
    element1: ChemicalElement,
    element2: ChemicalElement,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    showBack: Boolean,
    onSwap: () -> Unit,
    onChangeElements: (Int, Int) -> Unit,
    onOpenDetail: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val locale = Locale.US
    val performanceMode = LocalPerformanceMode.current
    val noMotion = rememberPeriodicNoMotion()
    val animateBars = !noMotion
    val mainScrollState = rememberScrollState()
    val pickerListState = rememberLazyListState()
    var pickerSlot by remember { mutableStateOf<Int?>(null) }
    var pickerQuery by remember { mutableStateOf("") }
    var swapAngle by remember { mutableFloatStateOf(0f) }
    val animatedSwapAngle by animateFloatAsState(
        targetValue = swapAngle,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "swapSpin",
    )

    val pickerResults = remember(allElements, pickerQuery) {
        val q = pickerQuery.trim()
        if (q.isEmpty()) allElements
        else allElements.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.symbol.contains(q, ignoreCase = true) ||
                it.atomicNumber.toString() == q
        }
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        AnimatedContent(
            targetState = pickerSlot,
            transitionSpec = {
                if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else {
                    val forward = targetState != null
                    (fadeIn(PeriodicMotion.effectsSpring()) +
                        slideInHorizontally(PeriodicMotion.intOffsetSpring()) { w -> if (forward) w / 4 else -w / 4 }) togetherWith
                        (fadeOut(PeriodicMotion.effectsSpring()) +
                            slideOutHorizontally(PeriodicMotion.intOffsetSpring()) { w -> if (forward) -w / 4 else w / 4 })
                }
            },
            label = "compareVsPicker",
        ) { activePickerSlot ->
            if (activePickerSlot != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                        .padding(horizontal = 20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.ps_choose_element_fmt, if (activePickerSlot == 1) "A" else "B"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        ToolzExpressiveTextButton(onClick = { pickerSlot = null }) {
                            Text(stringResource(R.string.ps_back_button))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ExpressiveOutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        label = { Text(stringResource(R.string.ps_search_elements)) },
                        placeholder = { Text(stringResource(R.string.ps_search_hint)) },
                        trailingIcon = if (pickerQuery.isNotEmpty()) {
                            {
                                ExpressiveIconButton(onClick = { pickerQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.periodic_clear_search))
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    val otherZ = if (activePickerSlot == 1) element2.atomicNumber else element1.atomicNumber
                    if (pickerResults.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ps_picker_empty_fmt, pickerQuery),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        LazyColumn(
                            state = pickerListState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.periodicLazyFade(pickerListState, top = 22.dp, bottom = 40.dp),
                        ) {
                            items(pickerResults, key = { it.atomicNumber }) { el ->
                                val colors = PeriodicElementPalette.categoryTileColors(el.category, isDark)
                                val isOther = el.atomicNumber == otherZ
                                val rowDesc = stringResource(
                                    if (isOther) R.string.ps_picker_row_other_desc else R.string.ps_picker_row_desc,
                                    el.name,
                                    el.atomicNumber,
                                )
                                ExpressiveSurface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isOther) MaterialTheme.colorScheme.surfaceContainerLow else colors.container.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .bouncyClick(enabled = !isOther, scaleDown = 0.96f) {
                                            if (activePickerSlot == 1) onChangeElements(el.atomicNumber, element2.atomicNumber)
                                            else onChangeElements(element1.atomicNumber, el.atomicNumber)
                                            pickerSlot = null
                                            pickerQuery = ""
                                        }
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = rowDesc
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        ExpressiveSurface(shape = RoundedCornerShape(12.dp), color = colors.container, modifier = Modifier.size(42.dp)) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(el.symbol, fontWeight = FontWeight.Black, color = colors.content)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(el.name, fontWeight = FontWeight.Bold)
                                            Text(
                                                stringResource(R.string.ps_z_category_fmt, el.atomicNumber, el.category),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (isOther) {
                                            Text(
                                                text = stringResource(R.string.ps_in_comparison),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val c1 = PeriodicElementPalette.categoryTileColors(element1.category, isDark)
                val c2 = PeriodicElementPalette.categoryTileColors(element2.category, isDark)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .periodicSheetScroll(mainScrollState, top = 28.dp, bottom = 48.dp)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (showBack) {
                        ToolzExpressiveTextButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.Start),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ps_back_to_prev_sheet))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.st_PeriodicTableScreen_e1f2), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = {
                                swapAngle += 180f
                                onSwap()
                            },
                        ) {
                            Icon(
                                Icons.Rounded.SwapHoriz,
                                contentDescription = stringResource(R.string.ps_swap_desc),
                                modifier = Modifier.graphicsLayer { rotationZ = animatedSwapAngle },
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompareHeaderCard(
                            element = element1,
                            container = c1.container,
                            content = c1.content,
                            onChange = { pickerSlot = 1 },
                            onOpen = { onOpenDetail(element1.atomicNumber) },
                            modifier = Modifier.weight(1f),
                        )
                        CompareHeaderCard(
                            element = element2,
                            container = c2.container,
                            content = c2.content,
                            onChange = { pickerSlot = 2 },
                            onOpen = { onOpenDetail(element2.atomicNumber) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    val (bondLabel, bondDesc, delta) = remember(element1, element2) {
                        PeriodicTableRepository.classifyBonding(element1, element2)
                    }
                    AnimatedContent(
                        targetState = Triple(bondLabel, bondDesc, delta),
                        transitionSpec = {
                            if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            else fadeIn(PeriodicMotion.effectsSpring()) togetherWith fadeOut(PeriodicMotion.effectsSpring())
                        },
                        label = "bondHint",
                    ) { (lbl, dsc, dChi) ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.56f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (dChi != null) {
                                        stringResource(R.string.ps_typical_bonding_fmt, lbl, String.format(locale, "%.2f", dChi))
                                    } else {
                                        stringResource(R.string.ps_typical_bonding_plain, lbl)
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = dsc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        CompareBarRow(stringResource(R.string.ps_cmp_number), element1.atomicNumber.toDouble(), element2.atomicNumber.toDouble(), element1.atomicNumber.toString(), element2.atomicNumber.toString(), animateBars)
                        CompareBarRow(stringResource(R.string.ps_cmp_mass), element1.atomicMassValue, element2.atomicMassValue, PeriodicTableRepository.formatWeight(element1, massMode), PeriodicTableRepository.formatWeight(element2, massMode), animateBars)
                        CompareBarRow(stringResource(R.string.ps_electronegativity_label), element1.electronegativityPauling, element2.electronegativityPauling, element1.electronegativityPauling?.let { String.format(locale, "%.2f", it) } ?: "N/A", element2.electronegativityPauling?.let { String.format(locale, "%.2f", it) } ?: "N/A", animateBars)
                        CompareBarRow(stringResource(R.string.ps_cmp_radius), element1.atomicRadiusPm?.toDouble(), element2.atomicRadiusPm?.toDouble(), element1.atomicRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), element2.atomicRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), animateBars)
                        CompareBarRow(stringResource(R.string.ps_cmp_ion), element1.ionizationEnergiesKjMol.firstOrNull(), element2.ionizationEnergiesKjMol.firstOrNull(), element1.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.0f", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), element2.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.0f", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), animateBars)
                        CompareBarRow(stringResource(R.string.ps_cmp_density), element1.densityGcm3, element2.densityGcm3, element1.densityGcm3?.let { String.format(locale, "%.4g", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), element2.densityGcm3?.let { String.format(locale, "%.4g", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), animateBars)
                        CompareBarRow(stringResource(R.string.ps_cmp_melt), element1.meltingPointK, element2.meltingPointK, PeriodicTableRepository.formatTemperature(element1.meltingPointK, tempUnit, element1.isThermalPredicted), PeriodicTableRepository.formatTemperature(element2.meltingPointK, tempUnit, element2.isThermalPredicted), animateBars)
                        CompareBarRow(stringResource(R.string.ps_cmp_boil), element1.boilingPointK, element2.boilingPointK, PeriodicTableRepository.formatTemperature(element1.boilingPointK, tempUnit, element1.isThermalPredicted), PeriodicTableRepository.formatTemperature(element2.boilingPointK, tempUnit, element2.isThermalPredicted), animateBars)
                        CompareTextRow(stringResource(R.string.ps_cmp_phase_stp), element1.phaseStp, element2.phaseStp)
                        CompareTextRow(stringResource(R.string.ps_cmp_config), element1.electronConfig, element2.electronConfig)
                        val fRow = stringResource(R.string.ps_f_row_label)
                        CompareTextRow(
                            stringResource(R.string.ps_cmp_block_group),
                            stringResource(R.string.ps_block_group_fmt, element1.block, element1.group?.toString() ?: fRow),
                            stringResource(R.string.ps_block_group_fmt, element2.block, element2.group?.toString() ?: fRow),
                        )
                        CompareTextRow(stringResource(R.string.ps_cmp_discovery), element1.discoveryYearDisplay, element2.discoveryYearDisplay)
                        CompareTextRow(stringResource(R.string.ps_supply_risk_label), supplyRiskLabelRes(element1.supplyRisk), supplyRiskLabelRes(element2.supplyRisk), showDivider = false)
                    }

                    ToolzExpressiveButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.st_PeriodicTableScreen_k7l8))
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareHeaderCard(
    element: ChemicalElement,
    container: Color,
    content: Color,
    onChange: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val noMotion = rememberPeriodicNoMotion()
    val bg by animateColorAsState(container, if (noMotion) tween(0) else PeriodicMotion.fastColorTween(), label = "cmpHeadBg")
    val fg by animateColorAsState(content, if (noMotion) tween(0) else PeriodicMotion.fastColorTween(), label = "cmpHeadFg")

    ExpressiveSurface(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .bouncyClick(scaleDown = 0.95f, onClick = onOpen),
        shape = RoundedCornerShape(26.dp),
        color = bg,
    ) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(element.atomicNumber.toString(), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = fg.copy(alpha = 0.85f))
            Text(element.symbol, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = fg)
            Text(element.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            ExpressiveSurface(
                shape = RoundedCornerShape(12.dp),
                color = fg.copy(alpha = 0.14f),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .bouncyClick(scaleDown = 0.92f, onClick = onChange),
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.ps_change_button),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompareBarRow(
    label: String,
    v1: Double?,
    v2: Double?,
    t1: String,
    t2: String,
    animateBars: Boolean,
) {
    val maxV = maxOf(v1 ?: 0.0, v2 ?: 0.0).coerceAtLeast(1e-6)
    val f1 = ((v1 ?: 0.0) / maxV).toFloat().coerceIn(0f, 1f)
    val f2 = ((v2 ?: 0.0) / maxV).toFloat().coerceIn(0f, 1f)
    val af1 by animateFloatAsState(targetValue = f1, animationSpec = PeriodicMotion.spatialSpring(), label = "cmpBar1")
    val af2 by animateFloatAsState(targetValue = f2, animationSpec = PeriodicMotion.spatialSpring(), label = "cmpBar2")
    val s1 = if (animateBars) af1 else f1
    val s2 = if (animateBars) af2 else f2

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(t1, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            Text(t2, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (v1 != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(s1)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (v2 != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(s2)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.secondary),
                    )
                }
            }
        }
        if (v1 == null || v2 == null) {
            Text(
                text = stringResource(R.string.ps_bar_hidden_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
}

@Composable
private fun CompareTextRow(label: String, t1: String, t2: String, showDivider: Boolean = true) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t1, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(t2, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
    if (showDivider) {
        ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MolarMassSheet(
    formulaInput: String,
    outcome: FormulaParseOutcome,
    showBack: Boolean,
    onFormulaChange: (String) -> Unit,
    onOpenElement: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val noMotion = rememberPeriodicNoMotion()
    val scrollState = rememberScrollState()
    val presetRowState = rememberLazyListState()
    val presets = listOf("H2O", "NaCl", "CO2", "C6H12O6", "Ca(OH)2", "H2SO4", "CuSO4·5H2O", "K4[Fe(CN)6]")
    val locale = Locale.US

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .periodicSheetScroll(scrollState, top = 28.dp, bottom = 48.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (showBack) {
                ToolzExpressiveTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ps_back_to_prev_sheet))
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.periodic_molar_calc), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            }

            ExpressiveOutlinedTextField(
                value = formulaInput,
                onValueChange = onFormulaChange,
                label = { Text(stringResource(R.string.ps_chemical_formula)) },
                placeholder = { Text(stringResource(R.string.ps_formula_example)) },
                trailingIcon = if (formulaInput.isNotEmpty()) {
                    {
                        ExpressiveIconButton(onClick = { onFormulaChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.periodic_clear_search))
                        }
                    }
                } else null,
                supportingText = if (outcome is FormulaParseOutcome.Error) {
                    { Text(outcome.message) }
                } else null,
                isError = outcome is FormulaParseOutcome.Error,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
            )

            LazyRow(
                state = presetRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .periodicRowFade(presetRowState, left = 24.dp, right = 24.dp),
            ) {
                items(presets) { preset ->
                    ExpressiveMorphChip(
                        label = preset,
                        selected = formulaInput.trim() == preset,
                        minHeight = 40.dp,
                        onClick = { onFormulaChange(preset) },
                    )
                }
            }

            AnimatedContent(
                targetState = outcome,
                transitionSpec = {
                    if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else (fadeIn(PeriodicMotion.effectsSpring()) + scaleIn(initialScale = 0.96f)) togetherWith
                        (fadeOut(PeriodicMotion.effectsSpring()) + scaleOut(targetScale = 0.98f))
                },
                label = "molarMassOutcome",
            ) { current ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (current) {
                        FormulaParseOutcome.Empty -> {
                            ExpressiveSurface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.ps_enter_formula_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                        is FormulaParseOutcome.Error -> {
                            ExpressiveSurface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                    Text(
                                        text = stringResource(R.string.ps_fix_formula_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                        is FormulaParseOutcome.Success -> {
                            val res = current.result
                            ExpressiveSurface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        stringResource(R.string.ps_total_molar_mass),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                    Text(
                                        text = String.format(locale, "%.4f g/mol", res.molarMassGPerMol),
                                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = stringResource(R.string.ps_total_atoms_fmt, res.totalAtoms, res.empiricalFormula),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp)),
                            ) {
                                res.components.forEach { comp ->
                                    val barColor = PeriodicElementPalette.categoryAccent(comp.element.category, isDark)
                                    Box(
                                        modifier = Modifier
                                            .weight(comp.massPercent.toFloat().coerceAtLeast(0.01f))
                                            .fillMaxHeight()
                                            .background(barColor),
                                    )
                                }
                            }

                            Text(stringResource(R.string.ps_composition_by_mass), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            res.components.forEachIndexed { idx, comp ->
                                val colors = PeriodicElementPalette.categoryTileColors(comp.element.category, isDark)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .bouncyClick(scaleDown = 0.97f) { onOpenElement(comp.element.atomicNumber) }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ExpressiveSurface(shape = RoundedCornerShape(14.dp), color = colors.container, modifier = Modifier.size(44.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(comp.element.symbol, fontWeight = FontWeight.Black, color = colors.content)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${comp.element.name} × ${comp.count}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = stringResource(R.string.ps_mass_contribution_fmt, String.format(locale, "%.4f", comp.massContribution)),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = String.format(locale, "%.2f%%", comp.massPercent),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                                if (idx < res.components.lastIndex) {
                                    ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuizAndFlashcardsSheet(
    allElements: List<ChemicalElement>,
    bookmarks: Set<Int>,
    quizState: QuizSessionState,
    bestScore: Int,
    bestStreak: Int,
    showBack: Boolean,
    onSelectTopic: (QuizTopic) -> Unit,
    onSelectPool: (QuizPool) -> Unit,
    onToggleFlashcardMode: (Boolean) -> Unit,
    onStartRound: () -> Unit,
    onAnswerOption: (Int) -> Unit,
    onNextQuestion: () -> Unit,
    onResetRound: () -> Unit,
    onFlipCard: () -> Unit,
    onStepCard: (Int, Int) -> Unit,
    onShuffleCard: (Int) -> Unit,
    onOpenElement: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val noMotion = rememberPeriodicNoMotion()
    val scrollState = rememberScrollState()
    val poolElements = remember(allElements, quizState.pool, bookmarks) {
        PeriodicQuizEngine.buildPool(allElements, quizState.pool, bookmarks)
    }
    val density = LocalDensity.current.density
    var shuffleAngle by remember { mutableFloatStateOf(0f) }
    val animatedShuffleAngle by animateFloatAsState(
        targetValue = shuffleAngle,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "shuffleSpin",
    )
    val wrongShake = remember { Animatable(0f) }
    val currentQ = quizState.questions.getOrNull(quizState.currentIndex)
    LaunchedEffect(quizState.selectedOptionIndex, quizState.currentIndex) {
        val sel = quizState.selectedOptionIndex
        if (!noMotion && sel != null && currentQ != null && sel != currentQ.correctIndex) {
            val offsets = listOf(14f, -12f, 9f, -6f, 3f, 0f)
            offsets.forEach { target ->
                wrongShake.animateTo(target, tween(42))
            }
        } else {
            wrongShake.snapTo(0f)
        }
    }

    val stageKey = when {
        quizState.flashcardMode -> 0
        quizState.questions.isEmpty() -> 1
        quizState.finished -> 2
        else -> 3
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .periodicSheetScroll(scrollState, top = 28.dp, bottom = 48.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (showBack) {
                ToolzExpressiveTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ps_back_to_prev_sheet))
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.ps_study_quiz), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            }

            ToolzConnectedButtonGroup(
                selectedIndex = if (quizState.flashcardMode) 1 else 0,
                options = listOf(stringResource(R.string.periodic_quiz), stringResource(R.string.ps_flashcards_tab)),
                onOptionSelected = { onToggleFlashcardMode(it == 1) },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val statShape = RoundedCornerShape(20.dp)
                val statBg = MaterialTheme.colorScheme.surfaceContainerLow
                val glassOn = LocalLiquidGlassEnabled.current
                val statRim = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.58f)
                ExpressiveSurface(
                    shape = statShape,
                    color = if (glassOn) Color.Transparent else statBg,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (glassOn) Modifier.liquidGlassTile(shape = statShape, tint = statBg.copy(alpha = 0.68f), rimColor = statRim, shadowRadius = null) else Modifier,
                        ),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.ps_best_score), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AnimatedContent(
                            targetState = bestScore,
                            transitionSpec = {
                                if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                else (fadeIn() + slideInVertically { it / 2 }) togetherWith (fadeOut() + slideOutVertically { -it / 2 })
                            },
                            label = "bestScoreAnim",
                        ) { sc ->
                            Text("$sc", style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Black)
                        }
                    }
                }
                ExpressiveSurface(
                    shape = statShape,
                    color = if (glassOn) Color.Transparent else statBg,
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (glassOn) Modifier.liquidGlassTile(shape = statShape, tint = statBg.copy(alpha = 0.68f), rimColor = statRim, shadowRadius = null) else Modifier,
                        ),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.ps_best_streak), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AnimatedContent(
                            targetState = bestStreak,
                            transitionSpec = {
                                if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                else (fadeIn() + slideInVertically { it / 2 }) togetherWith (fadeOut() + slideOutVertically { -it / 2 })
                            },
                            label = "bestStreakAnim",
                        ) { st ->
                            Text("$st", style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = stageKey,
                transitionSpec = {
                    if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else (fadeIn(PeriodicMotion.effectsSpring()) +
                        scaleIn(initialScale = 0.96f, animationSpec = PeriodicMotion.spatialSpring())) togetherWith
                        (fadeOut(PeriodicMotion.effectsSpring()) +
                            scaleOut(targetScale = 0.97f, animationSpec = PeriodicMotion.effectsSpring()))
                },
                label = "quizStage",
            ) { stage ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (stage) {
                        0 -> {
                            Text(stringResource(R.string.ps_element_pool), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuizPool.entries.forEach { pool ->
                                    ExpressiveMorphChip(
                                        label = pool.labelRes(),
                                        selected = quizState.pool == pool,
                                        showCheckWhenSelected = true,
                                        onClick = { onSelectPool(pool) },
                                    )
                                }
                            }
                            if (poolElements.isEmpty()) {
                                ExpressiveSurface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(R.string.ps_empty_saved_pool),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            } else {
                                val idx = quizState.flashcardIndex.coerceIn(0, poolElements.lastIndex)
                                val el = poolElements[idx]
                                val colors = PeriodicElementPalette.categoryTileColors(el.category, isDark)
                                val deckProgress by animateFloatAsState(
                                    targetValue = (idx + 1).toFloat() / poolElements.size.coerceAtLeast(1),
                                    animationSpec = if (noMotion) tween(0) else PeriodicMotion.spatialSpring(),
                                    label = "deckProgress",
                                )

                                // Directional swipe/slide animation across deck cards + true 3D flip inside
                                AnimatedContent(
                                    targetState = idx,
                                    transitionSpec = {
                                        if (noMotion) {
                                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                        } else {
                                            val dir = quizState.flashcardDirection
                                            (fadeIn(PeriodicMotion.effectsSpring()) +
                                                slideInHorizontally(PeriodicMotion.intOffsetSpring()) { w -> dir * (w / 3) } +
                                                scaleIn(initialScale = 0.94f, animationSpec = PeriodicMotion.spatialSpring())) togetherWith
                                                (fadeOut(PeriodicMotion.effectsSpring()) +
                                                    slideOutHorizontally(PeriodicMotion.intOffsetSpring()) { w -> -dir * (w / 3) } +
                                                    scaleOut(targetScale = 0.94f, animationSpec = PeriodicMotion.spatialSpring()))
                                        }
                                    },
                                    label = "flashcardDeckSlide",
                                ) { cardIdx ->
                                    val cardEl = poolElements.getOrElse(cardIdx) { el }
                                    val cardColors = PeriodicElementPalette.categoryTileColors(cardEl.category, isDark)
                                    val flipRotation by animateFloatAsState(
                                        targetValue = if (quizState.flashcardFlipped) 180f else 0f,
                                        animationSpec = if (noMotion) tween(0) else PeriodicMotion.spatialSpring(dampingRatio = 0.74f, stiffness = 260f),
                                        label = "flashcardFlipY",
                                    )
                                    val midFlipSwell = 1f + 0.045f * kotlin.math.sin(Math.toRadians(flipRotation.toDouble())).toFloat()
                                    val showBackFace = flipRotation > 90f

                                    val flashGlass = LocalLiquidGlassEnabled.current
                                    val flashShape = RoundedCornerShape(30.dp)
                                    ExpressiveSurface(
                                        shape = flashShape,
                                        color = if (flashGlass) Color.Transparent else cardColors.container,
                                        border = if (flashGlass) null else BorderStroke(1.5.dp, cardColors.border),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 248.dp)
                                            .graphicsLayer {
                                                rotationY = flipRotation
                                                scaleX = midFlipSwell
                                                scaleY = midFlipSwell
                                                cameraDistance = 14f * density
                                            }
                                            .clip(flashShape)
                                            .then(
                                                if (flashGlass) {
                                                    Modifier.liquidGlassTile(
                                                        shape = flashShape,
                                                        tint = cardColors.container.copy(alpha = 0.80f),
                                                        rimColor = cardColors.content.copy(alpha = 0.34f),
                                                        shadowRadius = null,
                                                    )
                                                } else Modifier,
                                            )
                                            .bouncyClick(scaleDown = 0.96f, onClick = onFlipCard),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(24.dp)
                                                .graphicsLayer {
                                                    rotationY = if (showBackFace) 180f else 0f
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (!showBackFace) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        stringResource(R.string.ps_z_fmt, cardEl.atomicNumber),
                                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                        color = cardColors.content.copy(alpha = 0.8f),
                                                    )
                                                    Text(
                                                        cardEl.symbol,
                                                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp),
                                                        fontWeight = FontWeight.Black,
                                                        color = cardColors.content,
                                                    )
                                                    ShellMicroBars(shells = cardEl.shells, color = cardColors.content)
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        stringResource(R.string.ps_flashcard_flip_hint),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = cardColors.content.copy(alpha = 0.78f),
                                                    )
                                                }
                                            } else {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        cardEl.name,
                                                        style = MaterialTheme.typography.headlineSmall,
                                                        fontWeight = FontWeight.Black,
                                                        color = cardColors.content,
                                                    )
                                                    Text(
                                                        cardEl.category,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = cardColors.content.copy(alpha = 0.85f),
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        cardEl.everydaySummary,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        textAlign = TextAlign.Center,
                                                        color = cardColors.content,
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        stringResource(R.string.ps_config_mass_fmt, cardEl.electronConfig, cardEl.standardAtomicWeightDisplay),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = cardColors.content.copy(alpha = 0.85f),
                                                        textAlign = TextAlign.Center,
                                                    )
                                                    Text(
                                                        stringResource(R.string.ps_flashcard_shells_fmt, cardEl.shells.joinToString(" ")),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = cardColors.content.copy(alpha = 0.78f),
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    ToolzExpressiveTextButton(onClick = { onOpenElement(cardEl.atomicNumber) }) {
                                                        Text(stringResource(R.string.ps_flashcard_open_detail), color = cardColors.content, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                ExpressiveLinearProgressIndicator(
                                    progress = { deckProgress },
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ToolzTonalExpressiveButton(
                                        onClick = { onStepCard(-1, poolElements.size) },
                                        enabled = poolElements.size > 1,
                                    ) {
                                        Text(stringResource(R.string.ps_previous_button))
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        "${idx + 1} / ${poolElements.size}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    )
                                    ToolzTonalExpressiveIconButton(
                                        onClick = {
                                            shuffleAngle += 180f
                                            onShuffleCard(poolElements.size)
                                        },
                                        enabled = poolElements.size > 1,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            contentDescription = stringResource(R.string.ps_flashcard_shuffle_desc),
                                            modifier = Modifier.graphicsLayer { rotationZ = animatedShuffleAngle },
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    ToolzTonalExpressiveButton(
                                        onClick = { onStepCard(1, poolElements.size) },
                                        enabled = poolElements.size > 1,
                                    ) {
                                        Text(stringResource(R.string.ps_next_button))
                                    }
                                }
                            }
                        }

                        1 -> {
                            Text(stringResource(R.string.ps_topic_label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuizTopic.entries.forEach { topic ->
                                    ExpressiveMorphChip(
                                        label = topic.labelRes(),
                                        selected = quizState.topic == topic,
                                        showCheckWhenSelected = true,
                                        onClick = { onSelectTopic(topic) },
                                    )
                                }
                            }
                            Text(stringResource(R.string.ps_element_pool), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuizPool.entries.forEach { pool ->
                                    ExpressiveMorphChip(
                                        label = pool.labelRes(),
                                        selected = quizState.pool == pool,
                                        showCheckWhenSelected = true,
                                        onClick = { onSelectPool(pool) },
                                    )
                                }
                            }
                            if (poolElements.size < PeriodicQuizEngine.MIN_POOL_SIZE) {
                                ExpressiveSurface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(R.string.ps_saved_pool_warning),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            } else if (quizState.error != null) {
                                ExpressiveSurface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                    Text(quizState.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(14.dp))
                                }
                            }
                            ToolzExpressiveButton(
                                onClick = onStartRound,
                                enabled = poolElements.size >= PeriodicQuizEngine.MIN_POOL_SIZE,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val count = minOf(8, poolElements.size)
                                Text(if (count == 8) stringResource(R.string.ps_start_8) else stringResource(R.string.ps_start_n_fmt, count))
                            }
                        }

                        2 -> {
                            val totalQ = quizState.questions.size.coerceAtLeast(1)
                            val accuracyFloat = quizState.score.toFloat() / totalQ
                            val accuracyPct = (accuracyFloat * 100f).toInt()
                            val animAcc by animateFloatAsState(
                                targetValue = accuracyFloat,
                                animationSpec = if (noMotion) tween(0) else PeriodicMotion.spatialSpring(dampingRatio = 0.78f, stiffness = 200f),
                                label = "quizResultRing",
                            )
                            val resultMsg = stringResource(
                                when {
                                    quizState.score == totalQ -> R.string.ps_quiz_perfect_msg
                                    accuracyFloat >= 0.75f -> R.string.ps_quiz_strong_msg
                                    else -> R.string.ps_quiz_keep_msg
                                },
                            )

                val cardShape = RoundedCornerShape(30.dp)
                val cardBg = MaterialTheme.colorScheme.primaryContainer
                val cardGlass = LocalLiquidGlassEnabled.current
                ExpressiveSurface(
                    shape = cardShape,
                    color = if (cardGlass) Color.Transparent else cardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (cardGlass) {
                                Modifier.liquidGlassTile(
                                    shape = cardShape,
                                    tint = cardBg.copy(alpha = 0.80f),
                                    rimColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.28f),
                                    shadowRadius = null,
                                )
                            } else Modifier,
                        ),
                ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(116.dp)) {
                                        ExpressiveCircularProgressIndicator(
                                            progress = { animAcc },
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f),
                                            modifier = Modifier.size(116.dp),
                                        )
                                        Text(
                                            text = "${quizState.score}/${quizState.questions.size}",
                                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.ps_quiz_accuracy_fmt, accuracyPct),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        resultMsg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        stringResource(R.string.ps_best_streak_round_fmt, quizState.bestStreakInRound),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    )
                                }
                            }

                            if (quizState.missedQuestions.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.ps_quiz_review_missed, quizState.missedQuestions.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                quizState.missedQuestions.forEach { missed ->
                                    val el = missed.targetElement
                                    val colors = PeriodicElementPalette.categoryTileColors(el.category, isDark)
                                    ExpressiveSurface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .bouncyClick(scaleDown = 0.97f) { onOpenElement(el.atomicNumber) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            ExpressiveSurface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = colors.container,
                                                modifier = Modifier.size(44.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(el.symbol, fontWeight = FontWeight.Black, color = colors.content)
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    missed.prompt,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    stringResource(R.string.ps_quiz_correct_answer_fmt, missed.options[missed.correctIndex]),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                ToolzTonalExpressiveButton(onClick = onResetRound, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.ps_change_topic)) }
                                ToolzExpressiveButton(onClick = onStartRound, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.ps_play_again)) }
                            }
                        }

                        else -> {
                            val q = quizState.questions.getOrNull(quizState.currentIndex) ?: quizState.questions.first()
                            val answered = quizState.selectedOptionIndex != null
                            val rawProgress = ((quizState.currentIndex + if (answered) 1 else 0).toFloat() / quizState.questions.size.coerceAtLeast(1))
                            val animatedProgress by animateFloatAsState(
                                targetValue = rawProgress,
                                animationSpec = if (noMotion) tween(0) else PeriodicMotion.spatialSpring(),
                                label = "quizProgress",
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.ps_question_of, quizState.currentIndex + 1, quizState.questions.size), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                                Text(stringResource(R.string.ps_score_streak, quizState.score, quizState.streak), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
                            }
                            ExpressiveLinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AnimatedContent(
                                targetState = quizState.currentIndex,
                                transitionSpec = {
                                    if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    else (fadeIn(PeriodicMotion.effectsSpring()) +
                                        slideInHorizontally(PeriodicMotion.intOffsetSpring()) { it / 4 }) togetherWith
                                        (fadeOut(PeriodicMotion.effectsSpring()) +
                                            slideOutHorizontally(PeriodicMotion.intOffsetSpring()) { -it / 5 })
                                },
                                label = "quizQuestionCard",
                            ) { _ ->
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExpressiveSurface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            ExpressiveSurface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                                Text(
                                                    text = q.badgeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
                                            }
                                            Text(q.prompt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    q.options.forEachIndexed { idx, opt ->
                                        val isSelected = quizState.selectedOptionIndex == idx
                                        val isCorrect = idx == q.correctIndex
                                        val targetBg = when {
                                            !answered -> MaterialTheme.colorScheme.surfaceContainerHigh
                                            isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                                            isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                                        }
                                        val targetFg = when {
                                            !answered -> MaterialTheme.colorScheme.onSurface
                                            isCorrect -> MaterialTheme.colorScheme.onSecondaryContainer
                                            isSelected && !isCorrect -> MaterialTheme.colorScheme.onErrorContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        val bg by animateColorAsState(targetBg, if (noMotion) tween(0) else PeriodicMotion.effectsSpring(), label = "optBg")
                                        val fg by animateColorAsState(targetFg, if (noMotion) tween(0) else PeriodicMotion.effectsSpring(), label = "optFg")
                                        val optScale by animateFloatAsState(
                                            targetValue = if (answered && isCorrect && !noMotion) 1.025f else 1f,
                                            animationSpec = PeriodicMotion.bouncySpatialSpring(),
                                            label = "optScale",
                                        )
                                        val shakeX = if (answered && isSelected && !isCorrect) wrongShake.value else 0f
                                        ExpressiveSurface(
                                            shape = RoundedCornerShape(if (answered && isCorrect) 24.dp else 18.dp),
                                            color = bg,
                                            border = if (isSelected || (answered && isCorrect)) BorderStroke(1.5.dp, fg.copy(alpha = 0.45f)) else null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 54.dp)
                                                .graphicsLayer {
                                                    scaleX = optScale
                                                    scaleY = optScale
                                                    translationX = shakeX
                                                }
                                                .clip(RoundedCornerShape(if (answered && isCorrect) 24.dp else 18.dp))
                                                .bouncyClick(enabled = !answered, scaleDown = 0.96f) { onAnswerOption(idx) },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(opt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
                                                if (answered && isCorrect) Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.ps_correct_desc), tint = fg, modifier = Modifier.size(18.dp))
                                                if (answered && isSelected && !isCorrect) Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.ps_incorrect_desc), tint = fg, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = answered,
                                enter = if (noMotion) fadeIn(tween(0)) else fadeIn(PeriodicMotion.effectsSpring()) + expandVertically(PeriodicMotion.spatialSpring()) + slideInVertically(PeriodicMotion.intOffsetSpring()) { it / 3 },
                                exit = if (noMotion) fadeOut(tween(0)) else fadeOut() + shrinkVertically(),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExpressiveSurface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                                        Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(14.dp))
                                    }
                                    ToolzExpressiveButton(onClick = onNextQuestion, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (quizState.currentIndex + 1 >= quizState.questions.size) stringResource(R.string.ps_see_results) else stringResource(R.string.ps_next_question))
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LegendAndBeyond118Sheet(
    dataset: PeriodicDataset,
    overlayMode: TableOverlayMode,
    showBack: Boolean,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .periodicSheetScroll(scrollState, top = 28.dp, bottom = 48.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (showBack) {
                ToolzExpressiveTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ps_back_to_prev_sheet))
                }
            }

            Text(stringResource(R.string.ps_legend_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)

            Text(stringResource(R.string.ps_active_overlay_fmt, overlayMode.labelRes()), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val sequentialOverlays = setOf(
                TableOverlayMode.ELECTRONEGATIVITY,
                TableOverlayMode.ATOMIC_RADIUS,
                TableOverlayMode.IONIZATION_ENERGY,
                TableOverlayMode.DENSITY,
                TableOverlayMode.MELTING_POINT,
                TableOverlayMode.DISCOVERY_ERA,
                TableOverlayMode.ABUNDANCE_CRUST,
            )
            if (overlayMode in sequentialOverlays) {
                Text(
                    text = stringResource(R.string.ps_sequential_note_fmt, overlayMode.labelRes().lowercase()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val warmRamp = overlayMode in setOf(
                TableOverlayMode.ELECTRONEGATIVITY,
                TableOverlayMode.IONIZATION_ENERGY,
                TableOverlayMode.MELTING_POINT,
                TableOverlayMode.DISCOVERY_ERA,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (overlayMode) {
                    TableOverlayMode.CATEGORY -> PeriodicElementPalette.ALL_CATEGORIES.forEach { cat ->
                        val c = PeriodicElementPalette.categoryTileColors(cat, isDark)
                        LegendPill(categoryLabelRes(cat), c.container, c.content)
                    }
                    TableOverlayMode.BLOCK -> listOf("s", "p", "d", "f").forEach { block ->
                        val c = PeriodicElementPalette.blockTileColors(block, isDark)
                        LegendPill("$block-block", c.container, c.content)
                    }
                    TableOverlayMode.PHASE_AT_TEMP -> listOf(
                        ElementPhase.SOLID,
                        ElementPhase.LIQUID,
                        ElementPhase.GAS,
                        ElementPhase.UNKNOWN,
                    ).forEach { ph ->
                        val c = PeriodicElementPalette.phaseTileColors(ph, isDark)
                        LegendPill(phaseLabelRes(ph), c.container, c.content)
                    }
                    TableOverlayMode.RADIOACTIVITY -> {
                        val s = PeriodicElementPalette.radioactivityTileColors(false, isDark)
                        val r = PeriodicElementPalette.radioactivityTileColors(true, isDark)
                        LegendPill(stringResource(R.string.ps_stable_label), s.container, s.content)
                        LegendPill(stringResource(R.string.ps_radioactive_pill), r.container, r.content)
                    }
                    TableOverlayMode.SUPPLY_RISK -> listOf("low", "moderate", "elevated", "critical", "synthetic_lab").forEach { risk ->
                        val c = PeriodicElementPalette.supplyRiskTileColors(risk, isDark)
                        LegendPill(supplyRiskLabelRes(risk), c.container, c.content)
                    }
                    else -> {
                        val lo = PeriodicElementPalette.sequentialTileColors(0.1f, isDark, warmRamp = warmRamp)
                        val md = PeriodicElementPalette.sequentialTileColors(0.55f, isDark, warmRamp = warmRamp)
                        val hi = PeriodicElementPalette.sequentialTileColors(1.0f, isDark, warmRamp = warmRamp)
                        val na = PeriodicElementPalette.sequentialTileColors(null, isDark)
                        LegendPill(stringResource(R.string.ps_low_value), lo.container, lo.content)
                        LegendPill(stringResource(R.string.ps_mid_value), md.container, md.content)
                        LegendPill(stringResource(R.string.ps_high_value), hi.container, hi.content)
                        LegendPill(stringResource(R.string.ps_unknown_na), na.container, na.content)
                    }
                }
            }

            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.ps_dataset_notes_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.ps_source_fmt, dataset.sourceVersion, dataset.lastUpdated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ps_interval_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ps_bracket_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ps_group3_note_fmt, dataset.group3Note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (dataset.beyond118.isNotEmpty()) {
                ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Text(stringResource(R.string.ps_beyond118_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                dataset.beyond118.forEach { ext ->
                    ExpressiveSurface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.26f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${ext.atomicNumber} ${ext.temporaryName} (${ext.temporarySymbol})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                ExpressiveSurface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(stringResource(R.string.ps_undiscovered), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                            Text(stringResource(R.string.ps_expected_fmt, ext.expectedPeriod, ext.expectedGroup, ext.expectedBlock, ext.status), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(ext.synthesisNotes, style = MaterialTheme.typography.bodySmall)
                            Text(ext.predictedProperties, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DisplaySettingsSheet(
    tempUnit: TempUnit,
    massMode: MassDisplayMode,
    audienceDepth: AudienceDepth,
    tileMetric: TileMetric,
    currentTempK: Double,
    showBack: Boolean,
    onSelectTempUnit: (TempUnit) -> Unit,
    onSelectMassMode: (MassDisplayMode) -> Unit,
    onSelectAudienceDepth: (AudienceDepth) -> Unit,
    onSelectTileMetric: (TileMetric) -> Unit,
    onDismiss: () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val noMotion = rememberPeriodicNoMotion()
    val scrollState = rememberScrollState()
    val sampleMass = if (massMode == MassDisplayMode.STANDARD_CIAAW) "55.845(2) u" else "55.85 u"
    val sampleTemp = PeriodicTableRepository.formatTemperature(currentTempK, tempUnit)
    val sampleMelt = PeriodicTableRepository.formatTemperature(1811.0, tempUnit)

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .periodicSheetScroll(scrollState, top = 28.dp, bottom = 48.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (showBack) {
                ToolzExpressiveTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ps_back_to_prev_sheet))
                }
            }

            Text(stringResource(R.string.ps_display_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)

            ExpressiveSurface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = "$sampleMass|$sampleMelt|$sampleTemp|${audienceDepth.name}|${tileMetric.name}",
                    transitionSpec = {
                        if (noMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else fadeIn(PeriodicMotion.effectsSpring()) togetherWith fadeOut(PeriodicMotion.effectsSpring())
                    },
                    label = "settingsSamplePreview",
                ) { _ ->
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.ps_display_preview_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.ps_display_preview_line1_fmt, sampleMass, sampleMelt),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.ps_display_preview_line2_fmt, audienceDepth.labelRes(), tileMetric.labelRes(), sampleTemp),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SettingGroup(stringResource(R.string.ps_temp_unit_group)) {
                TempUnit.entries.forEach { unit ->
                    ExpressiveMorphChip(label = unit.labelRes(), selected = tempUnit == unit, showCheckWhenSelected = true, onClick = { onSelectTempUnit(unit) })
                }
            }
            SettingGroup(stringResource(R.string.ps_mass_notation_group)) {
                MassDisplayMode.entries.forEach { mode ->
                    ExpressiveMorphChip(label = mode.labelRes(), selected = massMode == mode, showCheckWhenSelected = true, onClick = { onSelectMassMode(mode) })
                }
            }
            SettingGroup(stringResource(R.string.ps_depth_group)) {
                AudienceDepth.entries.forEach { depth ->
                    ExpressiveMorphChip(label = depth.labelRes(), selected = audienceDepth == depth, showCheckWhenSelected = true, onClick = { onSelectAudienceDepth(depth) })
                }
            }
            SettingGroup(stringResource(R.string.ps_tile_readout_group)) {
                TileMetric.entries.forEach { metric ->
                    ExpressiveMorphChip(label = metric.labelRes(), selected = tileMetric == metric, showCheckWhenSelected = true, onClick = { onSelectTileMetric(metric) })
                }
            }

            ExpressiveSurface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.ps_settings_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    filters: ElementFilters,
    overlayMode: TableOverlayMode,
    savedCount: Int,
    matchCount: Int,
    tempDescription: String,
    showBack: Boolean,
    onSelectOverlay: (TableOverlayMode) -> Unit,
    onUpdateFilters: ((ElementFilters) -> ElementFilters) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .periodicSheetScroll(scrollState, top = 28.dp, bottom = 48.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (showBack) {
                ToolzExpressiveTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ps_back_to_prev_sheet))
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ps_filter_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                ToolzExpressiveTextButton(onClick = onReset) { Text(stringResource(R.string.ps_reset_all)) }
            }

            SettingGroup(stringResource(R.string.ps_color_overlay_title)) {
                TableOverlayMode.entries.forEach { mode ->
                    ExpressiveMorphChip(
                        label = mode.labelRes(),
                        selected = overlayMode == mode,
                        showCheckWhenSelected = true,
                        onClick = { onSelectOverlay(mode) },
                    )
                }
            }

            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))

            SettingGroup(stringResource(R.string.ps_category_group)) {
                PeriodicElementPalette.ALL_CATEGORIES.forEach { cat ->
                    val active = cat in filters.categories
                    ExpressiveMorphChip(
                        label = categoryLabelRes(cat),
                        selected = active,
                        showCheckWhenSelected = true,
                        onClick = {
                            onUpdateFilters { f ->
                                f.copy(categories = if (active) f.categories - cat else f.categories + cat)
                            }
                        },
                    )
                }
            }

            SettingGroup(stringResource(R.string.ps_block_group)) {
                PeriodicElementPalette.ALL_BLOCKS.forEach { block ->
                    val active = block in filters.blocks
                    ExpressiveMorphChip(
                        label = stringResource(R.string.ps_block_fmt, block),
                        selected = active,
                        showCheckWhenSelected = true,
                        onClick = {
                            onUpdateFilters { f ->
                                f.copy(blocks = if (active) f.blocks - block else f.blocks + block)
                            }
                        },
                    )
                }
            }

            SettingGroup(stringResource(R.string.ps_phase_at_fmt, tempDescription)) {
                listOf(
                    ElementPhase.SOLID,
                    ElementPhase.LIQUID,
                    ElementPhase.GAS,
                    ElementPhase.UNKNOWN,
                ).forEach { phase ->
                    val active = phase in filters.phases
                    ExpressiveMorphChip(
                        label = phaseLabelRes(phase),
                        selected = active,
                        showCheckWhenSelected = true,
                        onClick = {
                            onUpdateFilters { f ->
                                f.copy(phases = if (active) f.phases - phase else f.phases + phase)
                            }
                        },
                    )
                }
            }

            SettingGroup(stringResource(R.string.ps_special_properties)) {
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_radioactive_only),
                    selected = filters.radioactiveOnly,
                    showCheckWhenSelected = true,
                    onClick = { onUpdateFilters { it.copy(radioactiveOnly = !it.radioactiveOnly) } },
                )
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_natural_only),
                    selected = filters.naturalOnly,
                    showCheckWhenSelected = true,
                    onClick = { onUpdateFilters { it.copy(naturalOnly = !it.naturalOnly, syntheticOnly = false) } },
                )
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_synthetic_only),
                    selected = filters.syntheticOnly,
                    showCheckWhenSelected = true,
                    onClick = { onUpdateFilters { it.copy(syntheticOnly = !it.syntheticOnly, naturalOnly = false) } },
                )
                ExpressiveMorphChip(
                    label = stringResource(R.string.ps_saved_count_fmt, savedCount),
                    selected = filters.savedOnly,
                    showCheckWhenSelected = true,
                    onClick = { onUpdateFilters { it.copy(savedOnly = !it.savedOnly) } },
                )
            }

            ToolzExpressiveButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                AnimatedContent(
                    targetState = matchCount,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "filterMatchCountCta",
                ) { cnt ->
                    Text(
                        when (cnt) {
                            1 -> stringResource(R.string.ps_apply_matches_one)
                            else -> stringResource(R.string.ps_apply_matches_fmt, cnt)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
private fun LegendPill(label: String, container: Color, content: Color) {
    ExpressiveSurface(shape = RoundedCornerShape(12.dp), color = container) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
