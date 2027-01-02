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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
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
import com.frerox.toolz.ui.components.ToolzExpressiveButton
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
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

private enum class PickerSide { FROM, TO }

/** Plus over minus: the sign-toggle glyph, drawn as two strokes so it renders at any size and tint. */
private val PlusMinusIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "PlusMinus",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Plus on top, minus below: two independent rectangles.
        path(fill = SolidColor(Color.Black)) {
            // Plus horizontal bar
            moveTo(5f, 5.7f)
            horizontalLineTo(19f)
            verticalLineTo(9.3f)
            horizontalLineTo(5f)
            close()
            // Plus vertical bar
            moveTo(10.2f, 1f)
            horizontalLineTo(13.8f)
            verticalLineTo(14f)
            horizontalLineTo(10.2f)
            close()
            // Minus bar
            moveTo(5f, 15.7f)
            horizontalLineTo(19f)
            verticalLineTo(19.3f)
            horizontalLineTo(5f)
            close()
        }
    }.build()
}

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
    val addedFavoriteLabel = stringResource(R.string.st_UnitConverter_AddedFavorite)
    val removedFavoriteLabel = stringResource(R.string.st_UnitConverter_RemovedFavorite)
    val undoLabel = stringResource(R.string.st_UnitConverter_Undo)
    val copiedLabel = stringResource(R.string.st_UnitConverter_Copied)
    val historyClearedLabel = stringResource(R.string.st_UnitConverter_HistoryCleared)

    var showCategoryBrowser by rememberSaveable { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val valueFocusRequester = remember { FocusRequester() }
    var valueFocused by remember { mutableStateOf(false) }
    var resultBottomPx by remember { mutableStateOf(0) }
    var viewportTopPx by remember { mutableStateOf(0) }
    val scrollResultIntoView: suspend () -> Unit = {
        // ScrollState.viewportSize is the actual visible scroll height
        // (already excludes IME padding and window resize), unlike the
        // Column node height which spans the full window.
        val viewport = scrollState.viewportSize
        val marginPx = with(density) { 16.dp.toPx() }
        val delta = (resultBottomPx - viewportTopPx) - viewport + marginPx.toInt()
        if (delta > 0 && viewport > 0) {
            scrollState.animateScrollTo(scrollState.value + delta)
        }
    }
    LaunchedEffect(valueFocused) {
        if (valueFocused) {
            delay(400)
            scrollResultIntoView()
        }
    }
    // Re-run when the IME inset settles: the focus-gain computation can fire
    // mid-animation while the viewport still spans the full window.
    val imeBottomNow = WindowInsets.ime.getBottom(density)
    LaunchedEffect(imeBottomNow, valueFocused) {
        if (valueFocused && imeBottomNow > 0) scrollResultIntoView()
    }
    LaunchedEffect(state.outputValue, state.hasUndefinedResult) {
        if (valueFocused) scrollResultIntoView()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.st_UnitConverterScreen_1a2b)
                            )
                        }
                    },
                    actions = {
                        ToolzTonalExpressiveIconToggleButton(
                            checked = isFavorite,
                            enabled = state.hasValidValue,
                            onCheckedChange = {
                                val wasFavorite = isFavorite
                                viewModel.toggleFavorite()
                                scope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = if (wasFavorite) removedFavoriteLabel else addedFavoriteLabel,
                                        actionLabel = undoLabel
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.toggleFavorite()
                                    }
                                }
                            },
                            modifier = Modifier.padding(end = 8.dp),
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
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
        // No second toolzBackground here: MainActivity already paints the
        // recorded backdrop layer once for the whole window. A second copy
        // sampled differently by glass surfaces caused a visible seam.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .onGloballyPositioned {
                        viewportTopPx = it.positionInWindow().y.toInt()
                    }
                    .then(if (performanceMode) Modifier else Modifier.fadingEdges(top = 20.dp, bottom = 20.dp))
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CategoryButton(
                    selected = state.type,
                    onClick = { showCategoryBrowser = true }
                )

                HeroConverterCard(
                        state = state,
                        valueFocusRequester = valueFocusRequester,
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
                        onToggleSign = {
                            haptics.tick()
                            viewModel.toggleSign()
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
                            scope.launch { snackbarHostState.showSnackbar(copiedLabel) }
                        }
                )

                AnimatedVisibility(visible = state.type == ConversionType.CURRENCY) {
                    NoticeBanner(text = stringResource(R.string.st_UnitConverterScreen_c3d4))
                }

                LowerWorkspaceSection(
                    state = state,
                    onSelectUnit = { unit ->
                        haptics.tick()
                        viewModel.onToUnitChange(unit)
                    },
                    onSelectEntry = { entry ->
                        haptics.tick()
                        viewModel.applyHistory(entry)
                        scope.launch {
                            scrollState.animateScrollTo(0)
                            snackbarHostState.showSnackbar("${state.inputValue} ${state.fromUnit} = ${state.outputValue} ${state.toUnit}")
                        }
                    },
                    onRemoveFavorite = { entry ->
                        haptics.tick()
                        viewModel.removeFavorite(entry)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = removedFavoriteLabel,
                                actionLabel = undoLabel
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.addFavoriteEntry(entry)
                            }
                        }
                    },
                    onClearHistory = {
                        val previousHistory = state.history
                        haptics.tick()
                        viewModel.clearHistory()
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = historyClearedLabel,
                                actionLabel = undoLabel
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restoreHistory(previousHistory)
                            }
                        }
                    }
                )

                Spacer(Modifier.height(8.dp))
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

}

// ---------------------------------------------------------------------------------------
// Category button: one calm entry point into the grouped category browser.
// No horizontal chip strip with dozens of categories.
// ---------------------------------------------------------------------------------------

@Composable
private fun CategoryButton(selected: ConversionType, onClick: () -> Unit) {
    ExpressiveSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier.padding(start = 0.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    getIconForType(selected),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = categoryName(selected),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = stringResource(R.string.st_UnitConverter_BrowseCategories),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
    valueFocusRequester: FocusRequester,
    onValueFocusChanged: (Boolean) -> Unit,
    onResultBottomPositioned: (Int) -> Unit,
    onInputChange: (String) -> Unit,
    onOutputChange: (String) -> Unit,
    onFromUnitChange: (String) -> Unit,
    onToUnitChange: (String) -> Unit,
    onSwap: () -> Unit,
    onToggleSign: () -> Unit,
    onTogglePin: (String) -> Unit,
    onCopyResult: () -> Unit
) {
    val haptics = rememberToolzHapticFeedback()
    val focusManager = LocalFocusManager.current
    val toggleSignLabel = stringResource(R.string.st_UnitConverter_ToggleSign)
    val resultFocusRequester = remember { FocusRequester() }
    var resultFocused by remember { mutableStateOf(false) }
    var pickerSide by rememberSaveable { mutableStateOf<PickerSide?>(null) }
    var flipped by rememberSaveable { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotionEnabled()
    val liquidGlass = LocalLiquidGlassEnabled.current && !LocalPerformanceMode.current &&
        !com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig.current.performanceMode
    val swapRotation by animateFloatAsState(
        targetValue = if (flipped && !reducedMotion) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "swapRotation"
    )

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        if (accessibility?.isTouchExplorationEnabled != true) valueFocusRequester.requestFocus()
    }

    val fromDef = UnitCatalog.unit(state.type, state.fromUnit)
    val toDef = UnitCatalog.unit(state.type, state.toUnit)
    val pinned = state.pinnedUnits[state.type].orEmpty()
    val tabularStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    )

    // No surrounding card: the two fields and two pills are the only
    // containers on this screen, so nothing competes with the number.
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            UnitPillSelector(
                sideLabel = stringResource(R.string.st_UnitConverterScreen_2b8a),
                name = state.fromUnit,
                symbol = fromDef?.symbol.orEmpty(),
                onClick = { pickerSide = PickerSide.FROM },
                modifier = Modifier.fillMaxWidth()
            )

            // FROM numeric input
            ExpressiveOutlinedTextField(
                value = state.inputValue,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(valueFocusRequester)
                    .onFocusChanged { onValueFocusChanged(it.isFocused) },
                label = { Text(stringResource(R.string.st_UnitConverter_Value)) },
                placeholder = {
                    Text(
                        "0",
                        style = tabularStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                },
                suffix = fromDef?.symbol?.takeIf { it.isNotBlank() }?.let { sym ->
                    {
                        Text(
                            text = sym,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                leadingIcon = {
                    ExpressiveIconButton(onClick = onToggleSign) {
                        Icon(
                            imageVector = PlusMinusIcon,
                            contentDescription = toggleSignLabel,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { resultFocusRequester.requestFocus() }),
                // Always reserve the trailing slot so the unit suffix does
                // not jump left when the clear button appears.
                trailingIcon = {
                    if (state.inputValue.isNotEmpty()) {
                        ExpressiveIconButton(onClick = { onInputChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_UnitConverter_ClearValue),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Box(Modifier.size(48.dp))
                    }
                },
                isError = state.inputError,
                // Always present (valid state shows the either-field hint) so
                // the field height never collapses while typing.
                supportingText = {
                    val line = when {
                        state.inputError -> stringResource(R.string.st_UnitConverter_InvalidValue)
                        state.inputValue.isEmpty() -> stringResource(R.string.st_UnitConverter_EnterValueHint)
                        else -> null
                    }
                    if (line != null) {
                        Text(line, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        Text("", modifier = Modifier.heightIn(min = 20.dp))
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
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

            // Swap: one labeled button, centered. Formula is a plain caption
            // under it, not another tinted pill competing for attention.
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolzExpressiveButton(
                    onClick = {
                        flipped = !flipped
                        onSwap()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Icon(
                        Icons.Rounded.SwapVert,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = swapRotation }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.st_UnitConverterScreen_6a1b),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                val badgeText = when {
                    state.fromUnit == state.toUnit -> stringResource(R.string.st_UnitConverter_SameUnit)
                    state.formulaHint.isNotBlank() -> state.formulaHint
                    state.type == ConversionType.FUEL_ECONOMY -> stringResource(R.string.st_UnitConverter_FuelHint)
                    state.type == ConversionType.TEMPERATURE -> stringResource(R.string.st_UnitConverter_ThroughCelsius)
                    else -> null
                }
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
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
                resultFocusRequester = resultFocusRequester,
                onResultFocusChanged = { resultFocused = it },
                onResultBottomPositioned = onResultBottomPositioned,
                onOutputChange = onOutputChange,
                onToggleSign = onToggleSign,
                onCopyResult = onCopyResult
            )

            // Polite announcements for TalkBack: mirror the conversion result
            // (suppressed while the result field itself is being edited, so
            // typing there does not talk over itself).
            if (!resultFocused) {
                val announcement = when {
                    state.inputError || state.outputError ->
                        stringResource(R.string.st_UnitConverter_InvalidValue)
                    state.hasUndefinedResult ->
                        stringResource(R.string.st_UnitConverter_UndefinedHint)
                    state.outputValue.isNotBlank() ->
                        "${state.outputValue} ${state.toUnit}"
                    else -> ""
                }
                if (announcement.isNotBlank()) {
                    Text(
                        text = announcement,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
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
        shape = MaterialTheme.shapes.small,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        compactGlass = true
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // One line, no separate symbol badge: at narrow widths the badge
            // squeezed the unit name into truncation ("From: Met..."). Under
            // 220dp the parenthetical symbol drops too; the value and result
            // fields already show the symbol as a suffix next to the number.
            val displayLabel = if (maxWidth < 220.dp && symbol.isNotBlank()) {
                "$sideLabel: $name"
            } else {
                label
            }
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ResultField(
    state: UnitConverterState,
    toSymbol: String,
    tabularStyle: androidx.compose.ui.text.TextStyle,
    liquidGlass: Boolean,
    resultFocusRequester: FocusRequester,
    onResultFocusChanged: (Boolean) -> Unit,
    onResultBottomPositioned: (Int) -> Unit,
    onOutputChange: (String) -> Unit,
    onToggleSign: () -> Unit,
    onCopyResult: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val toggleSignLabel = stringResource(R.string.st_UnitConverter_ToggleSign)
    var justCopied by remember { mutableStateOf(false) }
    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1600)
            justCopied = false
        }
    }

    val containerAlpha = if (liquidGlass) 0.48f else 1f
    val containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = containerAlpha)
    val contentColor = MaterialTheme.colorScheme.onSecondaryContainer

    ExpressiveOutlinedTextField(
        value = state.outputValue,
        onValueChange = onOutputChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(resultFocusRequester)
            .onFocusChanged { onResultFocusChanged(it.isFocused) }
            .onGloballyPositioned { coords ->
                val top = coords.positionInWindow().y.toInt()
                onResultBottomPositioned(top + coords.size.height)
            },
        label = { Text(stringResource(R.string.st_UnitConverter_Result)) },
        leadingIcon = {
            ExpressiveIconButton(onClick = onToggleSign) {
                Icon(
                    imageVector = PlusMinusIcon,
                    contentDescription = toggleSignLabel,
                    modifier = Modifier.size(20.dp),
                    tint = contentColor.copy(alpha = 0.85f)
                )
            }
        },
        placeholder = {
            Text(
                "--",
                style = tabularStyle,
                color = contentColor.copy(alpha = 0.7f)
            )
        },
        suffix = toSymbol.takeIf { it.isNotBlank() }?.let { sym ->
            {
                Text(
                    text = sym,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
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
            ExpressiveIconButton(
                onClick = {
                    onCopyResult()
                    justCopied = true
                },
                enabled = state.hasValidValue && !state.isIncompleteInput && !state.outputError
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
        } else {
            { Text("", modifier = Modifier.heightIn(min = 20.dp)) }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        textStyle = tabularStyle,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (state.outputError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            focusedTextColor = contentColor,
            unfocusedTextColor = contentColor,
            focusedLabelColor = contentColor,
            unfocusedLabelColor = contentColor,
            focusedTrailingIconColor = contentColor,
            unfocusedTrailingIconColor = contentColor,
            disabledTrailingIconColor = contentColor.copy(alpha = 0.4f)
        )
    )
}

// ---------------------------------------------------------------------------------------
// Lower sections: every unit first, then favorites and recent only when they
// have content. No tab bar, no search field (the picker already searches).
// ---------------------------------------------------------------------------------------

@Composable
private fun LowerWorkspaceSection(
    state: UnitConverterState,
    onSelectUnit: (String) -> Unit,
    onSelectEntry: (ConversionHistoryEntry) -> Unit,
    onRemoveFavorite: (ConversionHistoryEntry) -> Unit,
    onClearHistory: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        val favorites = state.favorites[state.type].orEmpty()
        if (favorites.isNotEmpty()) {
            FavoritesSection(
                favorites = favorites,
                onSelect = onSelectEntry,
                onRemove = onRemoveFavorite
            )
        }
        if (state.history.isNotEmpty()) {
            RecentSection(
                history = state.history,
                onSelect = onSelectEntry,
                onClear = onClearHistory
            )
        }
        AllUnitsSection(
            state = state,
            onSelect = onSelectUnit
        )
    }
}

@Composable
private fun AllUnitsSection(
    state: UnitConverterState,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.st_UnitConverter_AllUnits, categoryName(state.type)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.st_UnitConverter_AllUnitsSubtitle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.allResults.isEmpty()) {
            Text(
                text = stringResource(R.string.st_UnitConverter_NoUnitsMatch),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.allResults.forEach { row ->
                    AllUnitRow(
                        row = row,
                        isSelected = row.name == state.toUnit,
                        showUndefined = state.hasValidValue || state.hasUndefinedResult,
                        onClick = { onSelect(row.name) }
                    )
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
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "allUnitRowColor"
    )
    val pinnedLabel = stringResource(R.string.st_UnitConverterScreen_i9j0)
    ExpressiveSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                this.selected = isSelected
                role = Role.RadioButton
                if (row.isPinned) stateDescription = pinnedLabel
            },
        shape = MaterialTheme.shapes.small,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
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
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = row.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            // Fixed slot so the value column never shifts with selection.
            Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                if (isSelected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Text(
                text = row.valueText ?: if (showUndefined) {
                    stringResource(R.string.st_UnitConverter_Undefined)
                } else "--",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
        }
    }
}


@Composable
private fun FavoritesSection(
    favorites: List<ConversionHistoryEntry>,
    onSelect: (ConversionHistoryEntry) -> Unit,
    onRemove: (ConversionHistoryEntry) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.st_UnitConverterScreen_9f0a),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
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

@Composable
private fun RecentSection(
    history: List<ConversionHistoryEntry>,
    onSelect: (ConversionHistoryEntry) -> Unit,
    onClear: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.st_UnitConverterScreen_a1b2),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            ToolzOutlinedExpressiveButton(
                onClick = onClear,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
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


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfEntryRow(
    entry: ConversionHistoryEntry,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?
) {
    val swatchColor = categorySwatchColor(entry.type)
    val swatchContent = categorySwatchContent(entry.type)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (isFavorite) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f) else Color.Transparent)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(swatchColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = getIconForType(entry.type),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = swatchContent
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${entry.fromUnit} \u2192 ${entry.toUnit}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isFavorite) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val hasValues = entry.inputValue.isNotBlank() && entry.outputValue.isNotBlank()
            val secondary = if (hasValues) {
                "${entry.inputValue} ${entry.fromUnit} = ${entry.outputValue} ${entry.toUnit}"
            } else {
                categoryName(entry.type)
            }
            Text(
                text = secondary,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = if (isFavorite) MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            if (!isFavorite && entry.lastUsedAt > 0L) {
                Text(
                    text = recentWhenLabel(entry.lastUsedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (entry.timesUsed > 1) {
                Text(
                    text = stringResource(R.string.st_UnitConverter_TimesUsed, entry.timesUsed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        if (onRemove != null) {
            ExpressiveIconButton(onClick = onRemove) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.st_UnitConverter_RemoveFavorite),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { searchFocus.requestFocus() }
    val listState = rememberLazyListState()
    val performanceMode = LocalPerformanceMode.current
    var query by rememberSaveable(side, type) { mutableStateOf("") }
    val all = UnitCatalog.units(type)
    val searching = query.isNotBlank()
    val results = if (searching) UnitCatalog.search(type, query) else all
    val pinnedDefs = if (searching) emptyList() else all.filter { it.name in pinnedUnits }
    val restDefs = if (searching) results else all.filterNot { it.name in pinnedUnits }

    ExpressiveModalBottomSheet(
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
                ExpressiveSurface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = stringResource(R.string.st_UnitConverter_UnitCount, all.size),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            ExpressiveSearchField(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                placeholder = { Text(stringResource(R.string.st_UnitConverter_SearchUnits)) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                },

                trailingIcon = {
                    if (query.isNotEmpty()) {
                        ExpressiveIconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_UnitConverter_ClearSearch),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .then(if (performanceMode) Modifier else Modifier.fadingEdges(listState, top = 12.dp, bottom = 20.dp))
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
                                modifier = Modifier.size(16.dp),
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
        targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "pickerRowColor"
    )
    ExpressiveSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = isSelected },
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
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
                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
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
            val pinHaptics = rememberToolzHapticFeedback()
            ExpressiveIconButton(onClick = {
                pinHaptics.tick()
                onTogglePin()
            }) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = stringResource(
                        if (isPinned) R.string.st_UnitConverter_UnpinUnitFor
                        else R.string.st_UnitConverter_PinUnitFor,
                        def.name
                    ),
                    modifier = Modifier.size(20.dp),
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
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { searchFocus.requestFocus() }
    val performanceMode = LocalPerformanceMode.current
    var query by rememberSaveable { mutableStateOf("") }
    val normalizedQuery = remember(query) { UnitCatalog.normalize(query).trim() }
    val listState = rememberLazyListState()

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

    // Land on the currently selected category instead of always opening at
    // the top of a 44-category list.
    LaunchedEffect(filteredTypes, selected) {
        if (normalizedQuery.isNotEmpty()) return@LaunchedEffect
        var counter = 0
        var targetIndex = -1
        for (group in CategoryGroup.entries) {
            val groupItems = filteredTypes.filter { UnitCatalog.category(it).group == group }
            if (groupItems.isEmpty()) continue
            counter++
            val chunked = groupItems.chunked(2)
            val found = chunked.indexOfFirst { selected in it }
            if (found >= 0) {
                targetIndex = counter + found
                break
            }
            counter += chunked.size
        }
        if (targetIndex >= 0) listState.scrollToItem(targetIndex)
    }

    ExpressiveModalBottomSheet(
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
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                placeholder = { Text(stringResource(R.string.st_UnitConverter_SearchCategories)) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        ExpressiveIconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.st_UnitConverter_ClearSearch),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            val browserFade = remember(listState) { listState }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .then(if (performanceMode) Modifier else Modifier.fadingEdges(browserFade, top = 12.dp, bottom = 20.dp))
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
    ExpressiveSurface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 72.dp)
            .semantics { this.selected = isSelected },
        shape = MaterialTheme.shapes.small,
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurface,
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(getIconForType(type), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = categoryName(type),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NoticeBanner(text: String) {
    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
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
private fun recentWhenLabel(lastUsedAt: Long): String {
    val diffMs = System.currentTimeMillis() - lastUsedAt
    val minutes = diffMs / 60000L
    return when {
        minutes < 1 -> stringResource(R.string.st_UnitConverter_RecentJustNow)
        minutes < 60 -> stringResource(R.string.st_UnitConverter_RecentMinutes, minutes.toInt())
        minutes < 1440 -> stringResource(R.string.st_UnitConverter_RecentHours, (minutes / 60).toInt())
        else -> stringResource(R.string.st_UnitConverter_RecentDays, (minutes / 1440).toInt())
    }
}

/** Stable per-category swatch cycling the theme container roles, so swatch discs follow the user's dynamic palette instead of fixed hues. */
@Composable
private fun categorySwatchColor(type: ConversionType): Color {
    val colors = MaterialTheme.colorScheme
    return when (kotlin.math.abs(type.name.hashCode()) % 4) {
        0 -> colors.primaryContainer
        1 -> colors.secondaryContainer
        2 -> colors.tertiaryContainer
        else -> colors.surfaceContainerHighest
    }
}

@Composable
private fun categorySwatchContent(type: ConversionType): Color {
    val colors = MaterialTheme.colorScheme
    return when (kotlin.math.abs(type.name.hashCode()) % 4) {
        0 -> colors.onPrimaryContainer
        1 -> colors.onSecondaryContainer
        2 -> colors.onTertiaryContainer
        else -> colors.onSurface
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
