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

package com.frerox.toolz.ui.screens.math

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.TireRepair
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconToggleButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.delay

private enum class PickerSide { FROM, TO }
private enum class LowerTab { ALL_UNITS, FAVORITES, RECENT }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UnitConverterScreen(
    viewModel: UnitConverterViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val haptics = rememberToolzHapticFeedback()
    val clipboard = LocalClipboardManager.current
    val performanceMode = LocalPerformanceMode.current
    val isFavorite = viewModel.isCurrentFavorite()
    val approxLabel = stringResource(R.string.st_UnitConverterScreen_7e8f)

    var showCategoryBrowser by rememberSaveable { mutableStateOf(false) }
    var showPrecisionSheet by rememberSaveable { mutableStateOf(false) }
    var activeTab by rememberSaveable { mutableStateOf(LowerTab.ALL_UNITS) }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    var valueFocused by remember { mutableStateOf(false) }
    var resultBottomPx by remember { mutableStateOf(0) }
    var viewportTopPx by remember { mutableStateOf(0) }
    var viewportHeightPx by remember { mutableStateOf(0) }
    var imeBottomPx by remember { mutableStateOf(0) }
    val imeBottomNow = WindowInsets.ime.getBottom(density)
    LaunchedEffect(imeBottomNow) { imeBottomPx = imeBottomNow }

    val scrollResultIntoView: suspend () -> Unit = {
        val viewportBottom = viewportTopPx + viewportHeightPx - imeBottomPx
        val marginPx = with(density) { 16.dp.toPx() }
        val delta = resultBottomPx - viewportBottom + marginPx.toInt()
        if (delta > 0 && viewportHeightPx > 0) {
            scrollState.animateScrollTo(scrollState.value + delta)
        }
    }
    LaunchedEffect(valueFocused) {
        if (valueFocused) {
            delay(400)
            scrollResultIntoView()
        }
    }
    LaunchedEffect(state.outputValue, state.hasUndefinedResult) {
        if (valueFocused) scrollResultIntoView()
    }

    Scaffold(
        topBar = {
            BoxWithConstraints {
                val narrow = maxWidth < 340.dp
                ExpressiveTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.st_UnitConverterScreen_f1a2),
                            style = (if (narrow) MaterialTheme.typography.titleMedium
                            else MaterialTheme.typography.titleLarge).copy(fontWeight = FontWeight.Black),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    titleHorizontalAlignment = if (narrow) Alignment.Start else Alignment.CenterHorizontally,
                    subtitle = {
                        Text(
                            text = categoryName(state.type),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        ToolzTonalExpressiveIconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(start = 8.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.st_UnitConverterScreen_1a2b)
                            )
                        }
                    },
                    actions = {
                        ToolzTonalExpressiveIconButton(
                            onClick = { showPrecisionSheet = true },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.st_UnitConverter_Precision),
                                tint = if (state.precision != ConversionPrecision.AUTO) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        ToolzTonalExpressiveIconToggleButton(
                            checked = isFavorite,
                            onCheckedChange = { viewModel.toggleFavorite() },
                            modifier = Modifier.padding(end = 8.dp),
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                checkedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                checkedContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = stringResource(
                                    if (isFavorite) R.string.st_UnitConverterScreen_1b2c
                                    else R.string.st_UnitConverterScreen_3c4d
                                )
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                    modifier = Modifier.statusBarsPadding()
                )
            }
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .toolzBackground()
                .padding(top = padding.calculateTopPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .onGloballyPositioned {
                        viewportTopPx = it.positionInWindow().y.toInt()
                        viewportHeightPx = it.size.height
                    }
                    .then(if (performanceMode) Modifier else Modifier.fadingEdges(top = 20.dp, bottom = 20.dp))
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StaggeredEntrance(index = 0) {
                    CategoryStrip(
                        selected = state.type,
                        onSelect = { type ->
                            haptics.tick()
                            viewModel.onTypeChange(type)
                        },
                        onBrowseAll = { showCategoryBrowser = true }
                    )
                }

                StaggeredEntrance(index = 1) {
                    HeroConverterCard(
                        state = state,
                        onValueFocusChanged = { valueFocused = it },
                        onResultBottomPositioned = { bottom -> resultBottomPx = bottom },
                        onInputChange = viewModel::onInputValueChange,
                        onOutputChange = viewModel::onOutputValueChange,
                        onFromUnitChange = viewModel::onFromUnitChange,
                        onToUnitChange = viewModel::onToUnitChange,
                        onSwap = {
                            haptics.longClick()
                            viewModel.swapUnits()
                        },
                        onNudge = { direction ->
                            haptics.tick()
                            viewModel.nudgeInput(direction)
                        },
                        onToggleSign = {
                            haptics.tick()
                            viewModel.toggleSign()
                        },
                        onApplyPreset = { preset ->
                            haptics.tick()
                            viewModel.applyQuickPreset(preset)
                        },
                        onTogglePin = { unit -> viewModel.togglePinned(state.type, unit) },
                        onCopyResult = {
                            val suffix = if (state.isApproximate) " ($approxLabel)" else ""
                            clipboard.setText(
                                AnnotatedString(
                                    "${state.inputValue} ${state.fromUnit} = ${state.outputValue} ${state.toUnit}$suffix"
                                )
                            )
                            haptics.tick()
                        }
                    )
                }

                AnimatedVisibility(visible = state.type == ConversionType.CURRENCY) {
                    NoticeBanner(text = stringResource(R.string.st_UnitConverterScreen_c3d4))
                }

                StaggeredEntrance(index = 2) {
                    LowerWorkspaceSection(
                        state = state,
                        activeTab = activeTab,
                        onTabChange = { activeTab = it },
                        onSelectUnit = { unit ->
                            haptics.tick()
                            viewModel.onToUnitChange(unit)
                        },
                        onTogglePin = { unit ->
                            haptics.tick()
                            viewModel.togglePinned(state.type, unit)
                        },
                        onCopyRow = { row ->
                            row.valueText?.let { text ->
                                val suffix = if (state.isApproximate) " ($approxLabel)" else ""
                                clipboard.setText(AnnotatedString("$text ${row.name}$suffix"))
                                haptics.tick()
                            }
                        },
                        onAllUnitsQueryChange = viewModel::onAllUnitsQueryChange,
                        onSelectEntry = { entry ->
                            haptics.tick()
                            viewModel.applyHistory(entry)
                        },
                        onRemoveFavorite = viewModel::removeFavorite,
                        onClearHistory = viewModel::clearHistory
                    )
                }

                Spacer(Modifier.height(20.dp))
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }

    if (showCategoryBrowser) {
        CategoryBrowserSheet(
            selected = state.type,
            onDismiss = { showCategoryBrowser = false },
            onSelect = { type ->
                haptics.tick()
                viewModel.onTypeChange(type)
                showCategoryBrowser = false
            }
        )
    }

    if (showPrecisionSheet) {
        PrecisionOptionsSheet(
            current = state.precision,
            onSelect = { precision ->
                haptics.tick()
                viewModel.onPrecisionChange(precision)
                showPrecisionSheet = false
            },
            onDismiss = { showPrecisionSheet = false }
        )
    }
}

// ---------------------------------------------------------------------------------------
// Category strip + Browse all button
// ---------------------------------------------------------------------------------------

@Composable
private fun CategoryStrip(
    selected: ConversionType,
    onSelect: (ConversionType) -> Unit,
    onBrowseAll: () -> Unit
) {
    val listState = rememberLazyListState()
    val types = ConversionType.entries
    val reducedMotion = rememberReducedMotionEnabled()

    LaunchedEffect(selected) {
        val index = types.indexOf(selected)
        if (index >= 0) {
            if (reducedMotion) listState.scrollToItem(index) else listState.animateScrollToItem(index)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        ToolzTonalExpressiveIconButton(
            onClick = onBrowseAll,
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GridView,
                contentDescription = stringResource(R.string.st_UnitConverter_BrowseCategories),
                modifier = Modifier.size(20.dp)
            )
        }

        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(types, key = { it.name }) { type ->
                CategoryChip(
                    type = type,
                    isSelected = type == selected,
                    onClick = { onSelect(type) }
                )
            }
        }
    }
}

@Composable
private fun CategoryChip(type: ConversionType, isSelected: Boolean, onClick: () -> Unit) {
    val liquidGlass = LocalLiquidGlassEnabled.current && !LocalPerformanceMode.current
    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected && liquidGlass -> MaterialTheme.colorScheme.primaryContainer
            isSelected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chipColor"
    )
    var focused by remember { mutableStateOf(false) }

    ExpressiveCard(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .onFocusChanged { focused = it.isFocused }
            .semantics { this.selected = isSelected },
        shape = RoundedCornerShape(18.dp),
        containerColor = containerColor,
        contentColor = when {
            isSelected && liquidGlass -> MaterialTheme.colorScheme.onPrimaryContainer
            isSelected -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = when {
            focused -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            isSelected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
        },
        compactGlass = !isSelected
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(getIconForType(type), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = categoryName(type),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------------------------------
// Hero converter card: compact unit selector pills, tabular figures, inline swap + formula.
// ---------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeroConverterCard(
    state: UnitConverterState,
    onValueFocusChanged: (Boolean) -> Unit,
    onResultBottomPositioned: (Int) -> Unit,
    onInputChange: (String) -> Unit,
    onOutputChange: (String) -> Unit,
    onFromUnitChange: (String) -> Unit,
    onToUnitChange: (String) -> Unit,
    onSwap: () -> Unit,
    onNudge: (Int) -> Unit,
    onToggleSign: () -> Unit,
    onApplyPreset: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onCopyResult: () -> Unit
) {
    val haptics = rememberToolzHapticFeedback()
    val focusManager = LocalFocusManager.current
    val valueFocus = remember { FocusRequester() }
    var pickerSide by rememberSaveable { mutableStateOf<PickerSide?>(null) }
    var flipped by rememberSaveable { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotionEnabled()
    val liquidGlass = LocalLiquidGlassEnabled.current && !LocalPerformanceMode.current
    val swapRotation by animateFloatAsState(
        targetValue = if (flipped && !reducedMotion) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "swapRotation"
    )

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        if (accessibility?.isTouchExplorationEnabled != true) valueFocus.requestFocus()
    }

    val fromDef = UnitCatalog.unit(state.type, state.fromUnit)
    val toDef = UnitCatalog.unit(state.type, state.toUnit)
    val pinned = state.pinnedUnits[state.type].orEmpty()
    val tabularStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    )

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        elevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // FROM header row: Unit selector pill + compact steppers/sign toggle
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val showSteppers = maxWidth >= 280.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UnitPillSelector(
                        sideLabel = stringResource(R.string.st_UnitConverterScreen_2b8a),
                        name = state.fromUnit,
                        symbol = fromDef?.symbol.orEmpty(),
                        onClick = { pickerSide = PickerSide.FROM },
                        modifier = Modifier.weight(1f)
                    )
                    if (showSteppers) {
                        if (state.type == ConversionType.TEMPERATURE) {
                            ToolzTonalExpressiveIconButton(
                                onClick = onToggleSign,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Exposure,
                                    contentDescription = stringResource(R.string.st_UnitConverter_ToggleSign),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = { onNudge(-1) },
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Remove,
                                contentDescription = stringResource(R.string.st_UnitConverter_DecreaseValue),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = { onNudge(1) },
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.st_UnitConverter_IncreaseValue),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // FROM numeric input
            OutlinedTextField(
                value = state.inputValue,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(valueFocus)
                    .onFocusChanged { onValueFocusChanged(it.isFocused) },
                placeholder = {
                    Text(
                        "0",
                        style = tabularStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                },
                suffix = fromDef?.symbol?.takeIf { it.isNotBlank() }?.let { sym ->
                    {
                        Text(
                            text = sym,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                trailingIcon = if (state.inputValue.isNotEmpty()) {
                    {
                        IconButton(onClick = { onInputChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_UnitConverter_ClearValue),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else null,
                isError = state.inputError,
                supportingText = if (state.inputError || state.inputValue.isEmpty()) {
                    {
                        Text(
                            text = if (state.inputError) {
                                stringResource(R.string.st_UnitConverter_InvalidValue)
                            } else {
                                stringResource(R.string.st_UnitConverter_EnterValueHint)
                            }
                        )
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                textStyle = tabularStyle,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (state.inputError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = if (liquidGlass) {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    unfocusedContainerColor = if (liquidGlass) {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                )
            )

            // Middle divider: formula / ratio pill + expressive Swap button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val badgeText = when {
                    state.fromUnit == state.toUnit -> stringResource(R.string.st_UnitConverter_SameUnit)
                    state.formulaHint.isNotBlank() -> state.formulaHint
                    state.type == ConversionType.FUEL_ECONOMY -> stringResource(R.string.st_UnitConverter_FuelHint)
                    state.type == ConversionType.TEMPERATURE -> stringResource(R.string.st_UnitConverter_ThroughCelsius)
                    else -> null
                }
                if (badgeText != null) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = if (liquidGlass) {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }

                ToolzExpressiveIconButton(
                    onClick = {
                        flipped = !flipped
                        onSwap()
                    },
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(
                        Icons.Rounded.SwapVert,
                        contentDescription = stringResource(R.string.st_UnitConverterScreen_6a1b),
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = swapRotation }
                    )
                }
            }

            // TO header row
            UnitPillSelector(
                sideLabel = stringResource(R.string.st_UnitConverterScreen_4d9c),
                name = state.toUnit,
                symbol = toDef?.symbol.orEmpty(),
                onClick = { pickerSide = PickerSide.TO },
                modifier = Modifier.fillMaxWidth()
            )

            // TO editable result field
            ResultField(
                state = state,
                toSymbol = toDef?.symbol.orEmpty(),
                tabularStyle = tabularStyle,
                liquidGlass = liquidGlass,
                onResultBottomPositioned = onResultBottomPositioned,
                onOutputChange = onOutputChange,
                onCopyResult = onCopyResult
            )

            // Quick value presets
            val presets = remember(state.type) {
                if (state.type == ConversionType.TEMPERATURE) {
                    listOf("-40", "0", "20", "37", "100", "273.15")
                } else {
                    listOf("1", "5", "10", "50", "100", "1000")
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(presets, key = { it }) { preset ->
                    val active = state.inputValue == preset
                    ExpressiveCard(
                        onClick = { onApplyPreset(preset) },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = if (active) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        ),
                        compactGlass = true
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    when (pickerSide) {
        PickerSide.FROM -> UnitPickerSheet(
            side = PickerSide.FROM,
            type = state.type,
            selectedUnit = state.fromUnit,
            pinnedUnits = pinned,
            onDismiss = { pickerSide = null },
            onUnitChange = { unit ->
                haptics.tick()
                onFromUnitChange(unit)
                pickerSide = null
            },
            onTogglePin = onTogglePin
        )
        PickerSide.TO -> UnitPickerSheet(
            side = PickerSide.TO,
            type = state.type,
            selectedUnit = state.toUnit,
            pinnedUnits = pinned,
            onDismiss = { pickerSide = null },
            onUnitChange = { unit ->
                haptics.tick()
                onToUnitChange(unit)
                pickerSide = null
            },
            onTogglePin = onTogglePin
        )
        null -> Unit
    }
}

@Composable
private fun UnitPillSelector(
    sideLabel: String,
    name: String,
    symbol: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (symbol.isEmpty()) "$sideLabel: $name" else "$sideLabel: $name ($symbol)"
    ExpressiveCard(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
        shape = RoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        compactGlass = true
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = sideLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
            )
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (symbol.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = symbol,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ResultField(
    state: UnitConverterState,
    toSymbol: String,
    tabularStyle: androidx.compose.ui.text.TextStyle,
    liquidGlass: Boolean,
    onResultBottomPositioned: (Int) -> Unit,
    onOutputChange: (String) -> Unit,
    onCopyResult: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var justCopied by remember { mutableStateOf(false) }
    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1600)
            justCopied = false
        }
    }

    val containerAlpha = if (liquidGlass) 0.48f else 1f
    val containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = containerAlpha)
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer

    OutlinedTextField(
        value = state.outputValue,
        onValueChange = onOutputChange,
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val top = coords.positionInWindow().y.toInt()
                onResultBottomPositioned(top + coords.size.height)
            },
        placeholder = {
            Text(
                "--",
                style = tabularStyle,
                color = contentColor.copy(alpha = 0.45f)
            )
        },
        suffix = toSymbol.takeIf { it.isNotBlank() }?.let { sym ->
            {
                Text(
                    text = sym,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor.copy(alpha = 0.85f)
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        trailingIcon = {
            IconButton(
                onClick = {
                    onCopyResult()
                    justCopied = true
                },
                enabled = state.outputValue.isNotEmpty()
            ) {
                Crossfade(targetState = justCopied, label = "copyIcon") { copied ->
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(
                            if (copied) R.string.st_UnitConverter_Copied
                            else R.string.st_UnitConverterScreen_5d6e
                        ),
                        modifier = Modifier
                            .size(20.dp)
                            .then(
                                if (copied) Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                else Modifier
                            )
                    )
                }
            }
        },
        isError = state.outputError,
        supportingText = if (state.outputError || state.hasUndefinedResult || state.isApproximate) {
            {
                Column {
                    val line = when {
                        state.outputError -> stringResource(R.string.st_UnitConverter_InvalidValue)
                        state.hasUndefinedResult -> stringResource(R.string.st_UnitConverter_UndefinedHint)
                        else -> null
                    }
                    if (line != null) Text(line)
                    if (state.isApproximate && !state.hasUndefinedResult) {
                        Text(stringResource(R.string.st_UnitConverterScreen_7e8f))
                    }
                }
            }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(22.dp),
        textStyle = tabularStyle,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (state.outputError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            focusedTextColor = contentColor,
            unfocusedTextColor = contentColor,
            focusedTrailingIconColor = contentColor,
            unfocusedTrailingIconColor = contentColor,
            disabledTrailingIconColor = contentColor.copy(alpha = 0.4f)
        )
    )
}

// ---------------------------------------------------------------------------------------
// Lower workspace: All Units | Favorites | Recent via ToolzConnectedButtonGroup
// ---------------------------------------------------------------------------------------

@Composable
private fun LowerWorkspaceSection(
    state: UnitConverterState,
    activeTab: LowerTab,
    onTabChange: (LowerTab) -> Unit,
    onSelectUnit: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onCopyRow: (ConvertedUnit) -> Unit,
    onAllUnitsQueryChange: (String) -> Unit,
    onSelectEntry: (ConversionHistoryEntry) -> Unit,
    onRemoveFavorite: (ConversionHistoryEntry) -> Unit,
    onClearHistory: () -> Unit
) {
    val tabLabels = listOf(
        stringResource(R.string.st_UnitConverter_Tab_AllUnits),
        stringResource(R.string.st_UnitConverter_Tab_Favorites),
        stringResource(R.string.st_UnitConverter_Tab_Recent)
    )
    val reducedMotion = rememberReducedMotionEnabled()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolzConnectedButtonGroup(
            selectedIndex = activeTab.ordinal,
            options = tabLabels,
            onOptionSelected = { index -> onTabChange(LowerTab.entries[index]) },
            modifier = Modifier.fillMaxWidth()
        )

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn() togetherWith fadeOut()
                } else {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                        slideInHorizontally(spring(stiffness = Spring.StiffnessMedium)) { it / 8 }) togetherWith
                        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                            slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { -it / 8 })
                }
            },
            label = "lowerWorkspaceTab"
        ) { tab ->
            when (tab) {
                LowerTab.ALL_UNITS -> AllUnitsCard(
                    state = state,
                    onSelect = onSelectUnit,
                    onTogglePin = onTogglePin,
                    onCopy = onCopyRow,
                    onQueryChange = onAllUnitsQueryChange
                )
                LowerTab.FAVORITES -> FavoritesCard(
                    favorites = state.favorites[state.type].orEmpty(),
                    onSelect = onSelectEntry,
                    onRemove = onRemoveFavorite
                )
                LowerTab.RECENT -> RecentCard(
                    history = state.history,
                    onSelect = onSelectEntry,
                    onClear = onClearHistory
                )
            }
        }
    }
}

@Composable
private fun AllUnitsCard(
    state: UnitConverterState,
    onSelect: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onCopy: (ConvertedUnit) -> Unit,
    onQueryChange: (String) -> Unit
) {
    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        elevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.st_UnitConverter_AllUnits, categoryName(state.type)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.st_UnitConverter_AllUnitsSubtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = stringResource(R.string.st_UnitConverter_UnitCount, state.allResults.size),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (UnitCatalog.units(state.type).size > 8) {
                ExpressiveSearchField(
                    query = state.allUnitsQuery,
                    onQueryChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.st_UnitConverter_SearchUnits)) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = if (state.allUnitsQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.st_UnitConverter_ClearSearch),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null
                )
            }

            if (state.allResults.isEmpty()) {
                Text(
                    text = stringResource(R.string.st_UnitConverter_NoUnitsMatch),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.allResults.forEachIndexed { index, row ->
                        AllUnitRow(
                            row = row,
                            isSelected = row.name == state.toUnit,
                            showUndefined = state.hasValidValue || state.hasUndefinedResult,
                            onClick = { onSelect(row.name) },
                            onTogglePin = { onTogglePin(row.name) },
                            onCopy = { onCopy(row) }
                        )
                        if (index < state.allResults.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllUnitRow(
    row: ConvertedUnit,
    isSelected: Boolean,
    showUndefined: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onCopy: () -> Unit
) {
    var copied by remember(row.name) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "allUnitRowColor"
    )
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = isSelected },
        shape = RoundedCornerShape(18.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (row.isPinned) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = row.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Text(
                text = row.valueText ?: if (showUndefined) {
                    stringResource(R.string.st_UnitConverter_Undefined)
                } else "--",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(horizontal = 6.dp)
            )

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = stringResource(
                        if (row.isPinned) R.string.st_UnitConverter_UnpinUnitFor
                        else R.string.st_UnitConverter_PinUnitFor,
                        row.name
                    ),
                    modifier = Modifier.size(17.dp),
                    tint = if (row.isPinned) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }

            IconButton(
                onClick = {
                    onCopy()
                    copied = true
                },
                enabled = row.valueText != null,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(
                        if (copied) R.string.st_UnitConverter_Copied
                        else R.string.st_UnitConverter_CopyResultFor,
                        row.name
                    ),
                    modifier = Modifier
                        .size(17.dp)
                        .then(
                            if (copied) Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            else Modifier
                        ),
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FavoritesCard(
    favorites: List<ConversionHistoryEntry>,
    onSelect: (ConversionHistoryEntry) -> Unit,
    onRemove: (ConversionHistoryEntry) -> Unit
) {
    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        elevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (favorites.isEmpty()) {
                Text(
                    text = stringResource(R.string.st_UnitConverter_NoFavoritesYet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                favorites.forEach { entry ->
                    ShelfEntryRow(
                        entry = entry,
                        isFavorite = true,
                        onClick = { onSelect(entry) },
                        onRemove = { onRemove(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentCard(
    history: List<ConversionHistoryEntry>,
    onSelect: (ConversionHistoryEntry) -> Unit,
    onClear: () -> Unit
) {
    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        elevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (history.isEmpty()) {
                Text(
                    text = stringResource(R.string.st_UnitConverter_NoRecentYet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ToolzOutlinedExpressiveButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.st_UnitConverter_ClearHistory))
                    }
                }
                history.forEach { entry ->
                    ShelfEntryRow(
                        entry = entry,
                        isFavorite = false,
                        onClick = { onSelect(entry) },
                        onRemove = null
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfEntryRow(
    entry: ConversionHistoryEntry,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?
) {
    ExpressiveCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isFavorite) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isFavorite) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onSurface,
        compactGlass = true
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = getIconForType(entry.type),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${categoryName(entry.type)}: ${entry.fromUnit} -> ${entry.toUnit}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.inputValue.isNotBlank() && entry.outputValue.isNotBlank()) {
                    Text(
                        text = "${entry.inputValue} ${entry.fromUnit} = ${entry.outputValue} ${entry.toUnit}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.st_UnitConverter_RemoveFavorite),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Unit Picker ModalBottomSheet
// ---------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitPickerSheet(
    side: PickerSide,
    type: ConversionType,
    selectedUnit: String,
    pinnedUnits: Set<String>,
    onDismiss: () -> Unit,
    onUnitChange: (String) -> Unit,
    onTogglePin: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable(side, type) { mutableStateOf("") }
    val all = UnitCatalog.units(type)
    val searching = query.isNotBlank()
    val results = if (searching) UnitCatalog.search(type, query) else all
    val pinnedDefs = if (searching) emptyList() else all.filter { it.name in pinnedUnits }
    val restDefs = if (searching) results else all.filterNot { it.name in pinnedUnits }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(
                            if (side == PickerSide.FROM) R.string.st_UnitConverter_FromUnit
                            else R.string.st_UnitConverter_ToUnit
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = categoryName(type),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = stringResource(R.string.st_UnitConverter_UnitCount, all.size),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            ExpressiveSearchField(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.st_UnitConverter_SearchUnits)) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_UnitConverter_ClearSearch),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                if (pinnedDefs.isNotEmpty()) {
                    item(key = "pinned-header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                stringResource(R.string.st_UnitConverterScreen_i9j0),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    items(pinnedDefs, key = { "pinned-${it.name}" }) { def ->
                        PickerUnitRow(
                            def = def,
                            isSelected = def.name == selectedUnit,
                            isPinned = true,
                            onClick = { onUnitChange(def.name) },
                            onTogglePin = { onTogglePin(def.name) }
                        )
                    }
                }
                if (results.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(R.string.st_UnitConverter_NoUnitsMatch),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(restDefs, key = { it.name }) { def ->
                        PickerUnitRow(
                            def = def,
                            isSelected = def.name == selectedUnit,
                            isPinned = def.name in pinnedUnits,
                            onClick = { onUnitChange(def.name) },
                            onTogglePin = { onTogglePin(def.name) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerUnitRow(
    def: ConverterUnitDef,
    isSelected: Boolean,
    isPinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "pickerRowColor"
    )
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = isSelected },
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = def.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = def.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (isSelected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = stringResource(
                        if (isPinned) R.string.st_UnitConverter_UnpinUnitFor
                        else R.string.st_UnitConverter_PinUnitFor,
                        def.name
                    ),
                    modifier = Modifier.size(19.dp),
                    tint = if (isPinned) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Category Browser Sheet: grouped & searchable access to all 44 unit categories
// ---------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryBrowserSheet(
    selected: ConversionType,
    onDismiss: () -> Unit,
    onSelect: (ConversionType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val normalizedQuery = remember(query) { UnitCatalog.normalize(query).trim() }

    val resolvedNames = ConversionType.entries.associateWith { categoryName(it) }
    val filteredTypes = remember(normalizedQuery, resolvedNames) {
        if (normalizedQuery.isEmpty()) {
            ConversionType.entries
        } else {
            ConversionType.entries.filter { type ->
                val catMatch = UnitCatalog.normalize(resolvedNames.getValue(type)).contains(normalizedQuery)
                val unitMatch = UnitCatalog.search(type, normalizedQuery).isNotEmpty()
                catMatch || unitMatch
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.st_UnitConverter_AllCategories),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            ExpressiveSearchField(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.st_UnitConverter_SearchCategories)) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_UnitConverter_ClearSearch),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                if (filteredTypes.isEmpty()) {
                    item(key = "no-cats") {
                        Text(
                            text = stringResource(R.string.st_UnitConverter_NoCategoriesMatch),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    CategoryGroup.entries.forEach { group ->
                        val groupItems = filteredTypes.filter { UnitCatalog.category(it).group == group }
                        if (groupItems.isNotEmpty()) {
                            item(key = "group-${group.name}") {
                                Text(
                                    text = categoryGroupName(group),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            val chunked = groupItems.chunked(2)
                            items(chunked, key = { pair -> pair.joinToString("-") { it.name } }) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { type ->
                                        CategoryBrowserTile(
                                            type = type,
                                            isSelected = type == selected,
                                            onClick = { onSelect(type) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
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

@Composable
private fun CategoryBrowserTile(
    type: ConversionType,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 64.dp)
            .semantics { this.selected = isSelected },
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(getIconForType(type), contentDescription = null, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = categoryName(type),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.st_UnitConverter_UnitCount, UnitCatalog.units(type).size),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Precision Options Sheet
// ---------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrecisionOptionsSheet(
    current: ConversionPrecision,
    onSelect: (ConversionPrecision) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        ConversionPrecision.AUTO to stringResource(R.string.st_UnitConverter_Precision_Auto),
        ConversionPrecision.DECIMALS_2 to stringResource(R.string.st_UnitConverter_Precision_2),
        ConversionPrecision.DECIMALS_4 to stringResource(R.string.st_UnitConverter_Precision_4),
        ConversionPrecision.DECIMALS_6 to stringResource(R.string.st_UnitConverter_Precision_6),
        ConversionPrecision.SCIENTIFIC to stringResource(R.string.st_UnitConverter_Precision_Sci)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.st_UnitConverter_Precision),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            ToolzConnectedButtonGroup(
                selectedIndex = options.indexOfFirst { it.first == current }.coerceAtLeast(0),
                options = options.map { it.second },
                onOptionSelected = { index -> onSelect(options[index].first) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun NoticeBanner(text: String) {
    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        compactGlass = true
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun categoryGroupName(group: CategoryGroup): String = stringResource(
    when (group) {
        CategoryGroup.COMMON -> R.string.st_UnitConverter_Group_COMMON
        CategoryGroup.MECHANICS -> R.string.st_UnitConverter_Group_MECHANICS
        CategoryGroup.THERMAL_FLUIDS -> R.string.st_UnitConverter_Group_THERMAL_FLUIDS
        CategoryGroup.ELECTRICITY_MAGNETISM -> R.string.st_UnitConverter_Group_ELECTRICITY_MAGNETISM
        CategoryGroup.LIGHT_RADIATION -> R.string.st_UnitConverter_Group_LIGHT_RADIATION
        CategoryGroup.COMPUTING_TYPOGRAPHY -> R.string.st_UnitConverter_Group_COMPUTING_TYPOGRAPHY
        CategoryGroup.OTHER -> R.string.st_UnitConverter_Group_OTHER
    }
)

@Composable
private fun categoryName(type: ConversionType): String =
    stringResource(
        when (type) {
            ConversionType.LENGTH -> R.string.st_UnitConverter_Category_LENGTH
            ConversionType.WEIGHT -> R.string.st_UnitConverter_Category_WEIGHT
            ConversionType.TEMPERATURE -> R.string.st_UnitConverter_Category_TEMPERATURE
            ConversionType.AREA -> R.string.st_UnitConverter_Category_AREA
            ConversionType.VOLUME -> R.string.st_UnitConverter_Category_VOLUME
            ConversionType.SPEED -> R.string.st_UnitConverter_Category_SPEED
            ConversionType.TIME -> R.string.st_UnitConverter_Category_TIME
            ConversionType.DIGITAL_STORAGE -> R.string.st_UnitConverter_Category_DIGITAL_STORAGE
            ConversionType.ENERGY -> R.string.st_UnitConverter_Category_ENERGY
            ConversionType.FORCE -> R.string.st_UnitConverter_Category_FORCE
            ConversionType.PRESSURE -> R.string.st_UnitConverter_Category_PRESSURE
            ConversionType.POWER -> R.string.st_UnitConverter_Category_POWER
            ConversionType.CURRENCY -> R.string.st_UnitConverter_Category_CURRENCY
            ConversionType.ANGLE -> R.string.st_UnitConverter_Category_ANGLE
            ConversionType.FREQUENCY -> R.string.st_UnitConverter_Category_FREQUENCY
            ConversionType.TORQUE -> R.string.st_UnitConverter_Category_TORQUE
            ConversionType.DENSITY -> R.string.st_UnitConverter_Category_DENSITY
            ConversionType.DATA_RATE -> R.string.st_UnitConverter_Category_DATA_RATE
            ConversionType.FUEL_ECONOMY -> R.string.st_UnitConverter_Category_FUEL_ECONOMY
            ConversionType.VOLTAGE -> R.string.st_UnitConverter_Category_VOLTAGE
            ConversionType.ELECTRIC_CURRENT -> R.string.st_UnitConverter_Category_ELECTRIC_CURRENT
            ConversionType.RESISTANCE -> R.string.st_UnitConverter_Category_RESISTANCE
            ConversionType.ACCELERATION -> R.string.st_UnitConverter_Category_ACCELERATION
            ConversionType.CAPACITANCE -> R.string.st_UnitConverter_Category_CAPACITANCE
            ConversionType.INDUCTANCE -> R.string.st_UnitConverter_Category_INDUCTANCE
            ConversionType.ELECTRIC_CHARGE -> R.string.st_UnitConverter_Category_ELECTRIC_CHARGE
            ConversionType.CONDUCTANCE -> R.string.st_UnitConverter_Category_CONDUCTANCE
            ConversionType.MAGNETIC_FLUX -> R.string.st_UnitConverter_Category_MAGNETIC_FLUX
            ConversionType.MAGNETIC_FIELD -> R.string.st_UnitConverter_Category_MAGNETIC_FIELD
            ConversionType.ILLUMINANCE -> R.string.st_UnitConverter_Category_ILLUMINANCE
            ConversionType.LUMINANCE -> R.string.st_UnitConverter_Category_LUMINANCE
            ConversionType.RADIATION_DOSE -> R.string.st_UnitConverter_Category_RADIATION_DOSE
            ConversionType.RADIOACTIVITY -> R.string.st_UnitConverter_Category_RADIOACTIVITY
            ConversionType.DYNAMIC_VISCOSITY -> R.string.st_UnitConverter_Category_DYNAMIC_VISCOSITY
            ConversionType.KINEMATIC_VISCOSITY -> R.string.st_UnitConverter_Category_KINEMATIC_VISCOSITY
            ConversionType.FLOW_RATE -> R.string.st_UnitConverter_Category_FLOW_RATE
            ConversionType.MASS_FLOW_RATE -> R.string.st_UnitConverter_Category_MASS_FLOW_RATE
            ConversionType.CONCENTRATION -> R.string.st_UnitConverter_Category_CONCENTRATION
            ConversionType.TYPOGRAPHY -> R.string.st_UnitConverter_Category_TYPOGRAPHY
            ConversionType.ANGULAR_VELOCITY -> R.string.st_UnitConverter_Category_ANGULAR_VELOCITY
            ConversionType.THERMAL_CONDUCTIVITY -> R.string.st_UnitConverter_Category_THERMAL_CONDUCTIVITY
            ConversionType.SPECIFIC_HEAT -> R.string.st_UnitConverter_Category_SPECIFIC_HEAT
            ConversionType.SURFACE_TENSION -> R.string.st_UnitConverter_Category_SURFACE_TENSION
            ConversionType.METRIC_PREFIX -> R.string.st_UnitConverter_Category_METRIC_PREFIX
        }
    )

private fun getIconForType(type: ConversionType): ImageVector = when (type) {
    ConversionType.LENGTH -> Icons.Rounded.Straighten
    ConversionType.WEIGHT -> Icons.Rounded.MonitorWeight
    ConversionType.TEMPERATURE -> Icons.Rounded.Thermostat
    ConversionType.VOLUME -> Icons.Rounded.Opacity
    ConversionType.AREA -> Icons.Rounded.Layers
    ConversionType.SPEED -> Icons.Rounded.Speed
    ConversionType.TIME -> Icons.Rounded.Schedule
    ConversionType.DIGITAL_STORAGE -> Icons.Rounded.SdCard
    ConversionType.ENERGY -> Icons.Rounded.FlashOn
    ConversionType.FORCE -> Icons.Rounded.FitnessCenter
    ConversionType.PRESSURE -> Icons.Rounded.TireRepair
    ConversionType.POWER -> Icons.Rounded.ElectricBolt
    ConversionType.CURRENCY -> Icons.Rounded.Paid
    ConversionType.ANGLE -> Icons.Rounded.ChangeHistory
    ConversionType.FREQUENCY -> Icons.Rounded.GraphicEq
    ConversionType.TORQUE -> Icons.Rounded.RotateRight
    ConversionType.DENSITY -> Icons.Rounded.Scale
    ConversionType.DATA_RATE -> Icons.Rounded.Wifi
    ConversionType.FUEL_ECONOMY -> Icons.Rounded.LocalGasStation
    ConversionType.VOLTAGE -> Icons.Rounded.Power
    ConversionType.ELECTRIC_CURRENT -> Icons.Rounded.Bolt
    ConversionType.RESISTANCE -> Icons.Rounded.Cable
    ConversionType.ACCELERATION -> Icons.Rounded.TrendingUp
    ConversionType.CAPACITANCE -> Icons.Rounded.Memory
    ConversionType.INDUCTANCE -> Icons.Rounded.SettingsInputComponent
    ConversionType.ELECTRIC_CHARGE -> Icons.Rounded.BatteryChargingFull
    ConversionType.CONDUCTANCE -> Icons.Rounded.ElectricBolt
    ConversionType.MAGNETIC_FLUX -> Icons.Rounded.Waves
    ConversionType.MAGNETIC_FIELD -> Icons.Rounded.Waves
    ConversionType.ILLUMINANCE -> Icons.Rounded.WbSunny
    ConversionType.LUMINANCE -> Icons.Rounded.LightMode
    ConversionType.RADIATION_DOSE -> Icons.Rounded.RadioButtonChecked
    ConversionType.RADIOACTIVITY -> Icons.Rounded.RadioButtonChecked
    ConversionType.DYNAMIC_VISCOSITY -> Icons.Rounded.WaterDrop
    ConversionType.KINEMATIC_VISCOSITY -> Icons.Rounded.WaterDrop
    ConversionType.FLOW_RATE -> Icons.Rounded.Waves
    ConversionType.MASS_FLOW_RATE -> Icons.Rounded.Scale
    ConversionType.CONCENTRATION -> Icons.Rounded.Science
    ConversionType.TYPOGRAPHY -> Icons.Rounded.TextFields
    ConversionType.ANGULAR_VELOCITY -> Icons.Rounded.RotateRight
    ConversionType.THERMAL_CONDUCTIVITY -> Icons.Rounded.Thermostat
    ConversionType.SPECIFIC_HEAT -> Icons.Rounded.Thermostat
    ConversionType.SURFACE_TENSION -> Icons.Rounded.WaterDrop
    ConversionType.METRIC_PREFIX -> Icons.Rounded.Tune
}
