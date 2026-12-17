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

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.TireRepair
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ChangeHistory
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveSearchField
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.delay

/**
 * Unit converter, rebuilt around the job: type a number, see every unit.
 *
 * The value field comes first in the hero card and takes focus on entry, so
 * the first thing on screen is the thing you type into. The result field is
 * editable too, conversion runs both ways. Below the card, every unit in the
 * category shows its converted value at once, and tapping a row makes that
 * unit the result. Category chips always show their label, and unit pickers
 * are searchable lists with an explicit pin button.
 *
 * Reading this as: utility tool screen for quick conversion, in the Toolz
 * Material 3 Expressive language, dial ENERGY 2 / RHYTHM 2 / MOTION 2.
 * Cards come from ui/components, so the liquid glass setting applies to the
 * hero card in full and to dense rows as a compact tile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitConverterScreen(
    viewModel: UnitConverterViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val haptics = rememberToolzHapticFeedback()
    val clipboard = LocalClipboardManager.current
    val isFavorite = viewModel.isCurrentFavorite()
    val approxLabel = stringResource(R.string.st_UnitConverterScreen_7e8f)

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_UnitConverterScreen_f1a2),
                subtitle = stringResource(R.string.st_UnitConverterScreen_9e2c),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.st_UnitConverterScreen_1a2b)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            haptics.longClick()
                            viewModel.toggleFavorite()
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = stringResource(
                                if (isFavorite) R.string.st_UnitConverterScreen_1b2c
                                else R.string.st_UnitConverterScreen_3c4d
                            ),
                            tint = if (isFavorite) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                modifier = Modifier.statusBarsPadding()
            )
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
                    .fadingEdges(top = 24.dp, bottom = 24.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                StaggeredEntrance(index = 0) {
                    CategoryChipRow(
                        selected = state.type,
                        onSelect = { type ->
                            haptics.tick()
                            viewModel.onTypeChange(type)
                        }
                    )
                }

                StaggeredEntrance(index = 1) {
                    ConverterCard(
                        state = state,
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
                        onTogglePin = { unit -> viewModel.togglePinned(state.type, unit) },
                        onCopyResult = {
                            val suffix = if (state.isApproximate) " (${approxLabel})" else ""
                            clipboard.setText(
                                AnnotatedString(
                                    "${state.inputValue} ${state.fromUnit} = ${state.outputValue} ${state.toUnit}$suffix"
                                )
                            )
                            haptics.tick()
                        }
                    )
                }

                if (state.type == ConversionType.CURRENCY) {
                    NoticeBanner(text = stringResource(R.string.st_UnitConverterScreen_c3d4))
                }

                StaggeredEntrance(index = 2) {
                    AllUnitsSection(
                        state = state,
                        onSelect = { unit ->
                            haptics.tick()
                            viewModel.onToUnitChange(unit)
                        },
                        onCopy = { row ->
                            row.valueText?.let { text ->
                                clipboard.setText(AnnotatedString("$text ${row.name}"))
                                haptics.tick()
                            }
                        }
                    )
                }

                StaggeredEntrance(index = 3) {
                    ConversionShelf(
                        favorites = state.favorites[state.type].orEmpty(),
                        history = state.history,
                        onSelect = { entry ->
                            haptics.tick()
                            viewModel.applyHistory(entry)
                        }
                    )
                }

                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Category chips: label always visible, selected chip scrolls into view.
// ---------------------------------------------------------------------------------------

@Composable
private fun CategoryChipRow(selected: ConversionType, onSelect: (ConversionType) -> Unit) {
    val listState = rememberLazyListState()
    val types = ConversionType.entries
    val reducedMotion = rememberReducedMotionEnabled()
    LaunchedEffect(selected) {
        val index = types.indexOf(selected)
        if (index >= 0) {
            if (reducedMotion) listState.scrollToItem(index) else listState.animateScrollToItem(index)
        }
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        items(types, key = { it.name }) { type ->
            CategoryChip(type = type, isSelected = type == selected, onClick = { onSelect(type) })
        }
    }
}

@Composable
private fun CategoryChip(type: ConversionType, isSelected: Boolean, onClick: () -> Unit) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chipColor"
    )
    var focused by remember { mutableStateOf(false) }
    ExpressiveCard(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = 52.dp)
            .onFocusChanged { focused = it.isFocused }
            .semantics { this.selected = isSelected },
        shape = RoundedCornerShape(18.dp),
        containerColor = containerColor,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        border = when {
            focused -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            isSelected -> null
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        },
        compactGlass = !isSelected
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(getIconForType(type), contentDescription = null, modifier = Modifier.size(19.dp))
            Text(
                text = categoryName(type),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------------------------------
// Hero card: value first, swap in the middle, editable result below.
// ---------------------------------------------------------------------------------------

private enum class PickerSide { FROM, TO }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConverterCard(
    state: UnitConverterState,
    onInputChange: (String) -> Unit,
    onOutputChange: (String) -> Unit,
    onFromUnitChange: (String) -> Unit,
    onToUnitChange: (String) -> Unit,
    onSwap: () -> Unit,
    onNudge: (Int) -> Unit,
    onTogglePin: (String) -> Unit,
    onCopyResult: () -> Unit
) {
    val haptics = rememberToolzHapticFeedback()
    val focusManager = LocalFocusManager.current
    val valueFocus = remember { FocusRequester() }
    var pickerSide by rememberSaveable { mutableStateOf<PickerSide?>(null) }
    var flipped by rememberSaveable { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotionEnabled()
    val swapRotation by animateFloatAsState(
        targetValue = if (flipped && !reducedMotion) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "swapRotation"
    )

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val accessibility = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE)
            as? android.view.accessibility.AccessibilityManager
        if (accessibility?.isTouchExplorationEnabled != true) valueFocus.requestFocus()
    }

    val fromDef = UnitCatalog.unit(state.type, state.fromUnit)
    val toDef = UnitCatalog.unit(state.type, state.toUnit)
    val pinned = state.pinnedUnits[state.type].orEmpty()

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        elevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            UnitSelectorButton(
                sideLabel = stringResource(R.string.st_UnitConverter_FromUnit),
                name = state.fromUnit,
                symbol = fromDef?.symbol.orEmpty(),
                onClick = { pickerSide = PickerSide.FROM }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StepButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.st_UnitConverter_DecreaseValue),
                    onClick = { onNudge(-1) }
                )
                OutlinedTextField(
                    value = state.inputValue,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(valueFocus),
                    label = { Text(stringResource(R.string.st_UnitConverter_Value)) },
                    placeholder = { Text("0") },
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
                    supportingText = {
                        Text(
                            text = when {
                                state.inputError -> stringResource(R.string.st_UnitConverter_InvalidValue)
                                state.inputValue.isEmpty() -> stringResource(R.string.st_UnitConverter_EnterValueHint)
                                else -> stringResource(R.string.st_UnitConverter_EditEitherSide)
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (state.inputError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
                StepButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.st_UnitConverter_IncreaseValue),
                    onClick = { onNudge(1) }
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                ToolzExpressiveButton(
                    onClick = {
                        flipped = !flipped
                        onSwap()
                    },
                    modifier = Modifier.heightIn(min = 52.dp),
                    shape = RoundedCornerShape(18.dp),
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
            }

            UnitSelectorButton(
                sideLabel = stringResource(R.string.st_UnitConverter_ToUnit),
                name = state.toUnit,
                symbol = toDef?.symbol.orEmpty(),
                onClick = { pickerSide = PickerSide.TO }
            )

            val supportLine = when {
                state.fromUnit == state.toUnit -> stringResource(R.string.st_UnitConverter_SameUnit)
                state.formulaHint.isNotBlank() -> state.formulaHint
                state.type == ConversionType.FUEL_ECONOMY -> stringResource(R.string.st_UnitConverter_FuelHint)
                state.type == ConversionType.TEMPERATURE -> stringResource(R.string.st_UnitConverter_ThroughCelsius)
                else -> null
            }
            ResultField(
                state = state,
                supportLine = supportLine,
                onOutputChange = onOutputChange,
                onCopyResult = onCopyResult
            )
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
private fun StepButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(52.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun UnitSelectorButton(sideLabel: String, name: String, symbol: String, onClick: () -> Unit) {
    val label = if (symbol.isEmpty()) "$sideLabel: $name" else "$sideLabel: $name ($symbol)"
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ResultField(
    state: UnitConverterState,
    supportLine: String?,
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
    OutlinedTextField(
        value = state.outputValue,
        onValueChange = onOutputChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.st_UnitConverter_Result)) },
        placeholder = { Text("--") },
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
        supportingText = {
            Column {
                val line = when {
                    state.outputError -> stringResource(R.string.st_UnitConverter_InvalidValue)
                    state.hasUndefinedResult -> stringResource(R.string.st_UnitConverter_UndefinedHint)
                    supportLine != null -> supportLine
                    else -> null
                }
                if (line != null) Text(line)
                if (state.isApproximate && !state.hasUndefinedResult) {
                    Text(stringResource(R.string.st_UnitConverterScreen_7e8f))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (state.outputError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            focusedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
            unfocusedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
            focusedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            unfocusedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            focusedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            unfocusedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            disabledTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.4f)
        )
    )
}

// ---------------------------------------------------------------------------------------
// Unit picker: searchable list, pinned section, explicit pin button on every row.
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
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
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
// Every unit in the category with its converted value. Tap to make it the result.
// ---------------------------------------------------------------------------------------

@Composable
private fun AllUnitsSection(
    state: UnitConverterState,
    onSelect: (String) -> Unit,
    onCopy: (ConvertedUnit) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.st_UnitConverter_AllUnits, categoryName(state.type)),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.st_UnitConverter_AllUnitsSubtitle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ExpressiveCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
            elevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                state.allResults.forEachIndexed { index, row ->
                    AllUnitRow(
                        row = row,
                        isSelected = row.name == state.toUnit,
                        showUndefined = state.hasValidValue,
                        onClick = { onSelect(row.name) },
                        onCopy = { onCopy(row) }
                    )
                    if (index < state.allResults.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp)
                        )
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
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = row.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                text = row.valueText ?: if (showUndefined) {
                    stringResource(R.string.st_UnitConverter_Undefined)
                } else "--",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (isSelected) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            IconButton(
                onClick = {
                    onCopy()
                    copied = true
                },
                enabled = row.valueText != null
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(
                        if (copied) R.string.st_UnitConverter_Copied
                        else R.string.st_UnitConverter_CopyResultFor,
                        row.name
                    ),
                    modifier = Modifier
                        .size(18.dp)
                        .then(
                            if (copied) Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            else Modifier
                        ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// Favorites and recent shelf, with honest empty states.
// ---------------------------------------------------------------------------------------

private enum class ShelfTab { FAVORITES, RECENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversionShelf(
    favorites: List<ConversionHistoryEntry>,
    history: List<ConversionHistoryEntry>,
    onSelect: (ConversionHistoryEntry) -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(ShelfTab.FAVORITES) }

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        elevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = tab == ShelfTab.FAVORITES,
                    onClick = { tab = ShelfTab.FAVORITES },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {},
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.st_UnitConverterScreen_9f0a), fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
                SegmentedButton(
                    selected = tab == ShelfTab.RECENT,
                    onClick = { tab = ShelfTab.RECENT },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {},
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(stringResource(R.string.st_UnitConverterScreen_a1b2), fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
            }
            Spacer(Modifier.height(14.dp))

            val reducedMotion = rememberReducedMotionEnabled()
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn() togetherWith fadeOut()
                    } else {
                        (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                            slideInHorizontally(spring(stiffness = Spring.StiffnessMedium)) { it / 6 }) togetherWith
                            (fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                                slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { -it / 6 })
                    }
                },
                label = "shelfTab"
            ) { selectedTab ->
                val entries = if (selectedTab == ShelfTab.FAVORITES) favorites else history
                if (entries.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (selectedTab == ShelfTab.FAVORITES) R.string.st_UnitConverter_NoFavoritesYet
                            else R.string.st_UnitConverter_NoRecentYet
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(entries, key = { "${selectedTab}-${it.type}-${it.fromUnit}-${it.toUnit}" }) { entry ->
                            ShelfEntryCard(
                                entry = entry,
                                isFavorite = selectedTab == ShelfTab.FAVORITES,
                                onClick = { onSelect(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfEntryCard(entry: ConversionHistoryEntry, isFavorite: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    ExpressiveCard(
        onClick = onClick,
        modifier = Modifier
            .widthIn(min = 132.dp)
            .onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isFavorite) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isFavorite) MaterialTheme.colorScheme.onTertiaryContainer
        else MaterialTheme.colorScheme.onSurface,
        border = if (focused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        compactGlass = true
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = categoryName(entry.type),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    entry.fromUnit,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isFavorite) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp).padding(start = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(12.dp))
                Text(
                    entry.toUnit,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (entry.inputValue.isNotBlank() && entry.outputValue.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${entry.inputValue} ${entry.fromUnit} = ${entry.outputValue} ${entry.toUnit}",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NoticeBanner(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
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
}
