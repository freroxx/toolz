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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.periodic.*
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton
import com.frerox.toolz.ui.screens.utils.ElementFilters
import com.frerox.toolz.ui.screens.utils.QuizSessionState
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElementComparisonSheet(
    allElements: List<ChemicalElement>,
    element1: ChemicalElement,
    element2: ChemicalElement,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    onSwap: () -> Unit,
    onChangeElements: (Int, Int) -> Unit,
    onOpenDetail: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val c1 = PeriodicElementPalette.categoryTileColors(element1.category, isDark)
    val c2 = PeriodicElementPalette.categoryTileColors(element2.category, isDark)
    val locale = Locale.US
    val performanceMode = LocalPerformanceMode.current
    val mainScrollState = rememberScrollState()
    val pickerListState = rememberLazyListState()
    var pickerSlot by remember { mutableStateOf<Int?>(null) }
    var pickerQuery by remember { mutableStateOf("") }
    val pickerResults = remember(allElements, pickerQuery) {
        val q = pickerQuery.trim()
        if (q.isEmpty()) allElements
        else allElements.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.symbol.contains(q, ignoreCase = true) ||
                it.atomicNumber.toString() == q
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        if (pickerSlot != null) {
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
                        text = stringResource(R.string.ps_choose_element_fmt, if (pickerSlot == 1) "A" else "B"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    ToolzExpressiveTextButton(onClick = { pickerSlot = null }) {
                        Text(stringResource(R.string.ps_back_button))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pickerQuery,
                    onValueChange = { pickerQuery = it },
                    label = { Text(stringResource(R.string.ps_search_elements)) },
                    placeholder = { Text(stringResource(R.string.ps_search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.height(10.dp))
                val otherZ = if (pickerSlot == 1) element2.atomicNumber else element1.atomicNumber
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
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.then(
                            if (performanceMode) Modifier
                            else Modifier.fadingEdges(pickerListState, top = 10.dp, bottom = 24.dp),
                        ),
                    ) {
                        items(pickerResults, key = { it.atomicNumber }) { el ->
                            val colors = PeriodicElementPalette.categoryTileColors(el.category, isDark)
                            val isOther = el.atomicNumber == otherZ
                            val rowDesc = stringResource(
                                if (isOther) R.string.ps_picker_row_other_desc else R.string.ps_picker_row_desc,
                                el.name,
                                el.atomicNumber,
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        enabled = !isOther,
                                        onClickLabel = stringResource(R.string.ps_compare_with_desc, el.name),
                                    ) {
                                        if (pickerSlot == 1) onChangeElements(el.atomicNumber, element2.atomicNumber)
                                        else onChangeElements(element1.atomicNumber, el.atomicNumber)
                                        pickerSlot = null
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
                                    Surface(shape = RoundedCornerShape(10.dp), color = colors.container, modifier = Modifier.size(40.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(el.symbol, fontWeight = FontWeight.Black, color = colors.content)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(el.name, fontWeight = FontWeight.Bold)
                                        Text(stringResource(R.string.ps_z_category_fmt, el.atomicNumber, el.category), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            return@ModalBottomSheet
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(mainScrollState)
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(mainScrollState, top = 12.dp, bottom = 28.dp),
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.st_PeriodicTableScreen_e1f2), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                }
                ToolzTonalExpressiveIconButton(onClick = onSwap) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = stringResource(R.string.ps_swap_desc))
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CompareHeaderCard(element1, c1.container, c1.content, onChange = { pickerSlot = 1 }, onOpen = { onOpenDetail(element1.atomicNumber) }, modifier = Modifier.weight(1f))
                CompareHeaderCard(element2, c2.container, c2.content, onChange = { pickerSlot = 2 }, onOpen = { onOpenDetail(element2.atomicNumber) }, modifier = Modifier.weight(1f))
            }

            // Bond character estimator (category-aware before Pauling Δχ spectrum)
            val (bondLabel, bondDesc, delta) = remember(element1, element2) {
                PeriodicTableRepository.classifyBonding(element1, element2)
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (delta != null) {
                            stringResource(R.string.ps_typical_bonding_fmt, bondLabel, String.format(locale, "%.2f", delta))
                        } else {
                            stringResource(R.string.ps_typical_bonding_plain, bondLabel)
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = bondDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f),
                    )
                }
            }

            CompareBarRow(stringResource(R.string.ps_cmp_number), element1.atomicNumber.toDouble(), element2.atomicNumber.toDouble(), element1.atomicNumber.toString(), element2.atomicNumber.toString())
            CompareBarRow(stringResource(R.string.ps_cmp_mass), element1.atomicMassValue, element2.atomicMassValue, PeriodicTableRepository.formatWeight(element1, massMode), PeriodicTableRepository.formatWeight(element2, massMode))
            CompareBarRow(stringResource(R.string.ps_electronegativity_label), element1.electronegativityPauling, element2.electronegativityPauling, element1.electronegativityPauling?.let { String.format(locale, "%.2f", it) } ?: "N/A", element2.electronegativityPauling?.let { String.format(locale, "%.2f", it) } ?: "N/A")
            CompareBarRow(stringResource(R.string.ps_cmp_radius), element1.atomicRadiusPm?.toDouble(), element2.atomicRadiusPm?.toDouble(), element1.atomicRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), element2.atomicRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown))
            CompareBarRow(stringResource(R.string.ps_cmp_ion), element1.ionizationEnergiesKjMol.firstOrNull(), element2.ionizationEnergiesKjMol.firstOrNull(), element1.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.0f", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), element2.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.0f", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown))
            CompareBarRow(stringResource(R.string.ps_cmp_density), element1.densityGcm3, element2.densityGcm3, element1.densityGcm3?.let { String.format(locale, "%.4g", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown), element2.densityGcm3?.let { String.format(locale, "%.4g", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown))
            CompareBarRow(stringResource(R.string.ps_cmp_melt), element1.meltingPointK, element2.meltingPointK, PeriodicTableRepository.formatTemperature(element1.meltingPointK, tempUnit, element1.isThermalPredicted), PeriodicTableRepository.formatTemperature(element2.meltingPointK, tempUnit, element2.isThermalPredicted))
            CompareBarRow(stringResource(R.string.ps_cmp_boil), element1.boilingPointK, element2.boilingPointK, PeriodicTableRepository.formatTemperature(element1.boilingPointK, tempUnit, element1.isThermalPredicted), PeriodicTableRepository.formatTemperature(element2.boilingPointK, tempUnit, element2.isThermalPredicted))
            CompareTextRow(stringResource(R.string.ps_cmp_phase_stp), element1.phaseStp, element2.phaseStp)
            CompareTextRow(stringResource(R.string.ps_cmp_config), element1.electronConfig, element2.electronConfig)
            CompareTextRow(stringResource(R.string.ps_cmp_block_group), "${element1.block}-block, ${element1.group?.toString() ?: "f-row"}", "${element2.block}-block, ${element2.group?.toString() ?: "f-row"}")
            CompareTextRow(stringResource(R.string.ps_cmp_discovery), element1.discoveryYearDisplay, element2.discoveryYearDisplay)
            CompareTextRow(stringResource(R.string.ps_supply_risk_label), supplyRiskLabelRes(element1.supplyRisk), supplyRiskLabelRes(element2.supplyRisk))

            ToolzExpressiveButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.st_PeriodicTableScreen_k7l8))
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
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        color = container,
    ) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(element.atomicNumber.toString(), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = content.copy(alpha = 0.85f))
            Text(element.symbol, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = content)
            Text(element.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = content.copy(alpha = 0.14f),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = stringResource(R.string.ps_change_desc), onClick = onChange),
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.ps_change_button), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = content, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CompareBarRow(label: String, v1: Double?, v2: Double?, t1: String, t2: String) {
    val maxV = maxOf(v1 ?: 0.0, v2 ?: 0.0).coerceAtLeast(1e-6)
    val f1 = ((v1 ?: 0.0) / maxV).toFloat().coerceIn(0f, 1f)
    val f2 = ((v2 ?: 0.0) / maxV).toFloat().coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(t1, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
                Text(t2, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.CenterEnd) {
                    if (v1 != null) Box(modifier = Modifier.fillMaxWidth(f1).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
                Box(modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.CenterStart) {
                    if (v2 != null) Box(modifier = Modifier.fillMaxWidth(f2).fillMaxHeight().background(MaterialTheme.colorScheme.secondary))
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
    }
}

@Composable
private fun CompareTextRow(label: String, t1: String, t2: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t1, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(t2, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MolarMassSheet(
    formulaInput: String,
    outcome: FormulaParseOutcome,
    onFormulaChange: (String) -> Unit,
    onOpenElement: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    val presets = listOf("H2O", "NaCl", "CO2", "C6H12O6", "Ca(OH)2", "H2SO4", "CuSO4·5H2O", "K4[Fe(CN)6]")
    val locale = Locale.US

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(scrollState, top = 12.dp, bottom = 28.dp),
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.periodic_molar_calc), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            }

            OutlinedTextField(
                value = formulaInput,
                onValueChange = onFormulaChange,
                label = { Text(stringResource(R.string.ps_chemical_formula)) },
                placeholder = { Text(stringResource(R.string.ps_formula_example)) },
                supportingText = if (outcome is FormulaParseOutcome.Error) {
                    { Text(outcome.message) }
                } else null,
                isError = outcome is FormulaParseOutcome.Error,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { preset ->
                    ExpressiveFilterChip(
                        selected = formulaInput.trim() == preset,
                        onClick = { onFormulaChange(preset) },
                        label = { Text(preset) },
                    )
                }
            }

            when (outcome) {
                FormulaParseOutcome.Empty -> {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.ps_enter_formula_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is FormulaParseOutcome.Error -> {
                    // The message is shown as supporting text on the formula
                    // field above, attached to the input that caused it.
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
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
                    val res = outcome.result
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(stringResource(R.string.ps_total_molar_mass), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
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

                    // Stacked composition bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        res.components.forEach { comp ->
                            val barColor = PeriodicElementPalette.categoryAccent(comp.element.category, isDark)
                            Box(
                                modifier = Modifier
                                    .weight(comp.massPercent.toFloat().coerceAtLeast(0f))
                                    .fillMaxHeight()
                                    .background(barColor),
                            )
                        }
                    }

                    Text(stringResource(R.string.ps_composition_by_mass), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    res.components.forEach { comp ->
                        val colors = PeriodicElementPalette.categoryTileColors(comp.element.category, isDark)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClickLabel = "View ${comp.element.name}") { onOpenElement(comp.element.atomicNumber) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(shape = RoundedCornerShape(10.dp), color = colors.container, modifier = Modifier.size(40.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(comp.element.symbol, fontWeight = FontWeight.Black, color = colors.content)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${comp.element.name} × ${comp.count}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = String.format(locale, "%.4f g/mol contribution", comp.massContribution),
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
    onSelectTopic: (QuizTopic) -> Unit,
    onSelectPool: (QuizPool) -> Unit,
    onToggleFlashcardMode: (Boolean) -> Unit,
    onStartRound: () -> Unit,
    onAnswerOption: (Int) -> Unit,
    onNextQuestion: () -> Unit,
    onResetRound: () -> Unit,
    onFlipCard: () -> Unit,
    onStepCard: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    val poolElements = remember(allElements, quizState.pool, bookmarks) {
        PeriodicQuizEngine.buildPool(allElements, quizState.pool, bookmarks)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(scrollState, top = 12.dp, bottom = 28.dp),
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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

            // Best stats (honest persisted local values)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.ps_best_score), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("$bestScore", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Black)
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.ps_best_streak), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("$bestStreak", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Black)
                    }
                }
            }

            if (quizState.flashcardMode) {
                Text(stringResource(R.string.ps_element_pool), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuizPool.entries.forEach { pool ->
                        ExpressiveFilterChip(selected = quizState.pool == pool, onClick = { onSelectPool(pool) }, label = { Text(pool.labelRes()) })
                    }
                }
                if (poolElements.isEmpty()) {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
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
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = colors.container,
                        border = BorderStroke(1.5.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 210.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .clickable(onClickLabel = stringResource(R.string.ps_flip_card_desc), onClick = onFlipCard),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AnimatedContent(
                                targetState = quizState.flashcardFlipped,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "flashcardFace",
                            ) { flipped ->
                            if (!flipped) {
                                Text(stringResource(R.string.ps_z_fmt, el.atomicNumber), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = colors.content.copy(alpha = 0.8f))
                                Text(el.symbol, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Black, color = colors.content)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.ps_tap_card_reveal), style = MaterialTheme.typography.labelSmall, color = colors.content.copy(alpha = 0.88f))
                            } else {
                                Text(el.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = colors.content)
                                Text(el.category, style = MaterialTheme.typography.labelMedium, color = colors.content.copy(alpha = 0.85f))
                                Spacer(Modifier.height(8.dp))
                                Text(el.everydaySummary, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = colors.content)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.ps_config_mass_fmt, el.electronConfig, el.standardAtomicWeightDisplay), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = colors.content.copy(alpha = 0.85f))
                            }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        ToolzTonalExpressiveButton(onClick = { onStepCard(-1, poolElements.size) }, enabled = poolElements.size > 1) { Text(stringResource(R.string.ps_previous_button)) }
                        Text("${idx + 1} / ${poolElements.size}", style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                        ToolzTonalExpressiveButton(onClick = { onStepCard(1, poolElements.size) }, enabled = poolElements.size > 1) { Text(stringResource(R.string.ps_next_button)) }
                    }
                }
            } else if (quizState.questions.isEmpty()) {
                Text(stringResource(R.string.ps_topic_label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuizTopic.entries.forEach { topic ->
                        ExpressiveFilterChip(selected = quizState.topic == topic, onClick = { onSelectTopic(topic) }, label = { Text(topic.labelRes()) })
                    }
                }
                Text(stringResource(R.string.ps_element_pool), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuizPool.entries.forEach { pool ->
                        ExpressiveFilterChip(selected = quizState.pool == pool, onClick = { onSelectPool(pool) }, label = { Text(pool.labelRes()) })
                    }
                }
                if (poolElements.size < PeriodicQuizEngine.MIN_POOL_SIZE) {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.ps_saved_pool_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else if (quizState.error != null) {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(quizState.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(14.dp))
                    }
                }
                ToolzExpressiveButton(onClick = onStartRound, modifier = Modifier.fillMaxWidth()) {
                    val count = minOf(8, poolElements.size)
                    Text(if (count == 8) stringResource(R.string.ps_start_8) else stringResource(R.string.ps_start_n_fmt, count))
                }
            } else if (quizState.finished) {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.ps_round_complete), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${quizState.score} / ${quizState.questions.size}", style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(stringResource(R.string.ps_best_streak_round_fmt, quizState.bestStreakInRound), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ToolzTonalExpressiveButton(onClick = onResetRound, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.ps_change_topic)) }
                    ToolzExpressiveButton(onClick = onStartRound, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.ps_play_again)) }
                }
            } else {
                val q = quizState.questions.getOrNull(quizState.currentIndex)
                    ?: quizState.questions.first()
                val answered = quizState.selectedOptionIndex != null
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.ps_question_of, quizState.currentIndex + 1, quizState.questions.size), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                    Text(stringResource(R.string.ps_score_streak, quizState.score, quizState.streak), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
                }
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                text = q.badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Text(q.prompt, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                q.options.forEachIndexed { idx, opt ->
                    val isSelected = quizState.selectedOptionIndex == idx
                    val isCorrect = idx == q.correctIndex
                    val bg = when {
                        !answered -> MaterialTheme.colorScheme.surfaceContainerHigh
                        isCorrect -> MaterialTheme.colorScheme.secondaryContainer
                        isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val fg = when {
                        !answered -> MaterialTheme.colorScheme.onSurface
                        isCorrect -> MaterialTheme.colorScheme.onSecondaryContainer
                        isSelected && !isCorrect -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = bg,
                        border = if (isSelected || (answered && isCorrect)) BorderStroke(1.5.dp, fg.copy(alpha = 0.4f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = !answered) { onAnswerOption(idx) },
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(opt, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = fg)
                            if (answered && isCorrect) Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.ps_correct_desc), tint = fg, modifier = Modifier.size(18.dp))
                            if (answered && isSelected && !isCorrect) Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.ps_incorrect_desc), tint = fg, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (answered) {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LegendAndBeyond118Sheet(
    dataset: PeriodicDataset,
    overlayMode: TableOverlayMode,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(scrollState, top = 12.dp, bottom = 28.dp),
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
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
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (overlayMode) {
                    TableOverlayMode.CATEGORY -> PeriodicElementPalette.ALL_CATEGORIES.forEach { cat ->
                        val c = PeriodicElementPalette.categoryTileColors(cat, isDark)
                        LegendPill(cat, c.container, c.content)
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
                        LegendPill(stringResource(R.string.ps_low_value), PeriodicElementPalette.sequentialTileColors(0.1f, isDark, warmRamp = true).container, PeriodicElementPalette.sequentialTileColors(0.1f, isDark, warmRamp = true).content)
                        LegendPill(stringResource(R.string.ps_mid_value), PeriodicElementPalette.sequentialTileColors(0.55f, isDark, warmRamp = true).container, PeriodicElementPalette.sequentialTileColors(0.55f, isDark, warmRamp = true).content)
                        LegendPill(stringResource(R.string.ps_high_value), PeriodicElementPalette.sequentialTileColors(1.0f, isDark, warmRamp = true).container, PeriodicElementPalette.sequentialTileColors(1.0f, isDark, warmRamp = true).content)
                        LegendPill(stringResource(R.string.ps_unknown_na), PeriodicElementPalette.sequentialTileColors(null, isDark).container, PeriodicElementPalette.sequentialTileColors(null, isDark).content)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.ps_dataset_notes_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.ps_source_fmt, dataset.sourceVersion, dataset.lastUpdated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ps_interval_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ps_bracket_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ps_group3_note_fmt, dataset.group3Note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (dataset.beyond118.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Text(stringResource(R.string.ps_beyond118_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                dataset.beyond118.forEach { ext ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${ext.atomicNumber} ${ext.temporaryName} (${ext.temporarySymbol})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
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
    onSelectTempUnit: (TempUnit) -> Unit,
    onSelectMassMode: (MassDisplayMode) -> Unit,
    onSelectAudienceDepth: (AudienceDepth) -> Unit,
    onSelectTileMetric: (TileMetric) -> Unit,
    onDismiss: () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(scrollState, top = 12.dp, bottom = 28.dp),
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.ps_display_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)

            SettingGroup(stringResource(R.string.ps_temp_unit_group)) {
                TempUnit.entries.forEach { unit ->
                    ExpressiveFilterChip(selected = tempUnit == unit, onClick = { onSelectTempUnit(unit) }, label = { Text(unit.labelRes()) })
                }
            }
            SettingGroup(stringResource(R.string.ps_mass_notation_group)) {
                MassDisplayMode.entries.forEach { mode ->
                    ExpressiveFilterChip(selected = massMode == mode, onClick = { onSelectMassMode(mode) }, label = { Text(mode.labelRes()) })
                }
            }
            SettingGroup(stringResource(R.string.ps_depth_group)) {
                AudienceDepth.entries.forEach { depth ->
                    ExpressiveFilterChip(selected = audienceDepth == depth, onClick = { onSelectAudienceDepth(depth) }, label = { Text(depth.labelRes()) })
                }
            }
            SettingGroup(stringResource(R.string.ps_tile_readout_group)) {
                TileMetric.entries.forEach { metric ->
                    ExpressiveFilterChip(selected = tileMetric == metric, onClick = { onSelectTileMetric(metric) }, label = { Text(metric.labelRes()) })
                }
            }

            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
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
    savedCount: Int,
    matchCount: Int,
    tempDescription: String,
    onUpdateFilters: ((ElementFilters) -> ElementFilters) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .then(
                    if (performanceMode) Modifier
                    else Modifier.fadingEdges(scrollState, top = 12.dp, bottom = 28.dp),
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ps_filter_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                ToolzExpressiveTextButton(onClick = onReset) { Text(stringResource(R.string.ps_reset_all)) }
            }

            SettingGroup(stringResource(R.string.ps_category_group)) {
                PeriodicElementPalette.ALL_CATEGORIES.forEach { cat ->
                    val active = cat in filters.categories
                    ExpressiveFilterChip(
                        selected = active,
                        onClick = {
                            onUpdateFilters { f ->
                                f.copy(categories = if (active) f.categories - cat else f.categories + cat)
                            }
                        },
                        label = { Text(cat) },
                    )
                }
            }

            SettingGroup(stringResource(R.string.ps_block_group)) {
                PeriodicElementPalette.ALL_BLOCKS.forEach { block ->
                    val active = block in filters.blocks
                    ExpressiveFilterChip(
                        selected = active,
                        onClick = {
                            onUpdateFilters { f ->
                                f.copy(blocks = if (active) f.blocks - block else f.blocks + block)
                            }
                        },
                        label = { Text(stringResource(R.string.ps_block_fmt, block)) },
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
                    ExpressiveFilterChip(
                        selected = active,
                        onClick = {
                            onUpdateFilters { f ->
                                f.copy(phases = if (active) f.phases - phase else f.phases + phase)
                            }
                        },
                        label = { Text(phaseLabelRes(phase)) },
                    )
                }
            }

            SettingGroup(stringResource(R.string.ps_special_properties)) {
                ExpressiveFilterChip(
                    selected = filters.radioactiveOnly,
                    onClick = { onUpdateFilters { it.copy(radioactiveOnly = !it.radioactiveOnly) } },
                    label = { Text(stringResource(R.string.ps_radioactive_only)) },
                )
                ExpressiveFilterChip(
                    selected = filters.naturalOnly,
                    onClick = { onUpdateFilters { it.copy(naturalOnly = !it.naturalOnly, syntheticOnly = false) } },
                    label = { Text(stringResource(R.string.ps_natural_only)) },
                )
                ExpressiveFilterChip(
                    selected = filters.syntheticOnly,
                    onClick = { onUpdateFilters { it.copy(syntheticOnly = !it.syntheticOnly, naturalOnly = false) } },
                    label = { Text(stringResource(R.string.ps_synthetic_only)) },
                )
                ExpressiveFilterChip(
                    selected = filters.savedOnly,
                    onClick = { onUpdateFilters { it.copy(savedOnly = !it.savedOnly) } },
                    label = { Text(stringResource(R.string.ps_saved_count_fmt, savedCount)) },
                )
            }

            Text(
                text = if (matchCount == 1) stringResource(R.string.ps_elements_match_one) else stringResource(R.string.ps_elements_match_many, matchCount),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (matchCount == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ToolzExpressiveButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ps_done_button))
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
    Surface(shape = RoundedCornerShape(10.dp), color = container) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
