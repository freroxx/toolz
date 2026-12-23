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
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.periodic.AudienceDepth
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.MassDisplayMode
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ElementDetailSheet(
    element: ChemicalElement,
    isBookmarked: Boolean,
    audienceDepth: AudienceDepth,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    currentTempK: Double,
    onDepthSelected: (AudienceDepth) -> Unit,
    onToggleBookmark: () -> Unit,
    onCompare: () -> Unit,
    onStepElement: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val tileColors = PeriodicElementPalette.categoryTileColors(element.category, isDark)
    val accent = PeriodicElementPalette.categoryAccent(element.category, isDark)
    val phaseAtTemp = PeriodicTableRepository.phaseAtTemperature(element, currentTempK)
    // Keyed by element and depth: stepping to the next element (or switching
    // depth) starts at the top instead of keeping the previous scroll spot.
    val scrollState = remember(element.atomicNumber, audienceDepth) { ScrollState(0) }
    val performanceMode = LocalPerformanceMode.current
    val reducedMotion = rememberReducedMotionEnabled()
    val noMotion = performanceMode || reducedMotion
    // Localized share text is resolved here (composable context) because the
    // share button's click lambda is not one.
    val shareSummary = buildString {
        appendLine(stringResource(R.string.ps_share_name_line, element.name, element.symbol, element.atomicNumber))
        appendLine(stringResource(R.string.ps_share_category, element.category))
        appendLine(stringResource(R.string.ps_share_mass, PeriodicTableRepository.formatWeight(element, massMode)))
        appendLine(stringResource(R.string.ps_share_config, element.electronConfig))
        appendLine(
            stringResource(R.string.ps_share_phase, element.phaseStp) +
                if (element.isPhasePredicted) stringResource(R.string.ps_predicted_suffix) else "",
        )
        appendLine(stringResource(R.string.ps_share_melt, PeriodicTableRepository.formatTemperature(element.meltingPointK, tempUnit, element.isThermalPredicted)))
        appendLine(stringResource(R.string.ps_share_boil, PeriodicTableRepository.formatTemperature(element.boilingPointK, tempUnit, element.isThermalPredicted)))
        appendLine(stringResource(R.string.ps_share_summary, element.everydaySummary))
        appendLine(stringResource(R.string.ps_share_fact, element.keyFact))
        append(stringResource(R.string.ps_share_cas, element.casNumber))
    }
    val shareChooserTitle = stringResource(R.string.ps_share_chooser_fmt, element.name)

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
            // Hero header
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = tileColors.container,
                    border = BorderStroke(1.5.dp, tileColors.border),
                    modifier = Modifier.size(86.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = element.atomicNumber.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = tileColors.content.copy(alpha = 0.85f),
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = element.symbol,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Black,
                            color = tileColors.content,
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = element.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (element.latinName != null) {
                        Text(
                            text = stringResource(R.string.ps_latin_fmt, element.latinName ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InfoPill(
                            text = element.category,
                            container = tileColors.container,
                            content = tileColors.content,
                        )
                        InfoPill(
                            text = phaseLabelRes(phaseAtTemp) + if (element.isPhasePredicted) stringResource(R.string.ps_est_suffix) else "",
                            container = MaterialTheme.colorScheme.surfaceContainerHigh,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (element.radioactive) {
                            InfoPill(
                                text = stringResource(R.string.ps_radioactive_pill),
                                container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                content = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    val coord = element.group?.let { group ->
                        stringResource(R.string.ps_coord_group_fmt, element.period, group, element.block)
                    } ?: stringResource(R.string.ps_coord_fblock_fmt, element.period, element.block)
                    Text(
                        text = stringResource(
                            R.string.ps_coord_mass_fmt,
                            coord,
                            PeriodicTableRepository.formatWeight(element, massMode),
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Action strip: prev, next, bookmark, compare, share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolzExpressiveIconButton(
                    onClick = { onStepElement(-1) },
                    enabled = element.atomicNumber > 1,
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.ps_prev_element_desc))
                }
                ToolzExpressiveIconButton(
                    onClick = { onStepElement(1) },
                    enabled = element.atomicNumber < 118,
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.ps_next_element_desc))
                }
                Spacer(Modifier.weight(1f))
                ToolzTonalExpressiveIconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isBookmarked) stringResource(R.string.ps_remove_bookmark_desc) else stringResource(R.string.ps_save_element_desc),
                    )
                }
                ToolzTonalExpressiveIconButton(onClick = onCompare) {
                    Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = stringResource(R.string.ps_compare_element_desc))
                }
                ToolzTonalExpressiveIconButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${element.name} (${element.symbol})")
                            putExtra(Intent.EXTRA_TEXT, shareSummary)
                        }
                        context.startActivity(Intent.createChooser(intent, shareChooserTitle))
                    },
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.ps_share_element_desc))
                }
            }

            // Audience depth selector
            ToolzConnectedButtonGroup(
                selectedIndex = AudienceDepth.entries.indexOf(audienceDepth),
                options = AudienceDepth.entries.map { it.labelRes() },
                onOptionSelected = { onDepthSelected(AudienceDepth.entries[it]) },
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedContent(
                targetState = audienceDepth,
                transitionSpec = {
                    if (noMotion) {
                        fadeIn() togetherWith fadeOut()
                    } else {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val spec = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                        val intSpec = spring<androidx.compose.ui.unit.IntOffset>(
                            dampingRatio = 0.85f,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                        (fadeIn(spec) + slideInVertically(intSpec) { h -> if (forward) h / 6 else -h / 6 }) togetherWith
                            (fadeOut(spec) + slideOutVertically(intSpec) { h -> if (forward) -h / 6 else h / 6 })
                    }
                },
                label = "detailDepth",
            ) { depth ->
                when (depth) {
                    AudienceDepth.EVERYDAY -> EverydaySection(element, accent, tileColors.container, tileColors.content)
                    AudienceDepth.STUDENT -> StudentSection(element, accent, currentTempK, tempUnit, massMode)
                    AudienceDepth.RESEARCH -> ResearchSection(element, accent, massMode, tempUnit)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EverydaySection(
    element: ChemicalElement,
    accent: Color,
    tintedContainer: Color,
    tintedContent: Color,
) {
    PanelCard(title = stringResource(R.string.ps_in_plain_words), icon = Icons.Rounded.Science, accent = accent) {
        Text(
            text = element.everydaySummary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.ps_appearance_fmt, element.appearance),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (element.everydayUses.isNotEmpty()) {
        PanelCard(title = stringResource(R.string.ps_where_you_meet_it), icon = Icons.Rounded.Public, accent = accent) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                element.everydayUses.forEach { use ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = use,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = tintedContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = tintedContent, modifier = Modifier.size(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.ps_verified_fact),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tintedContent,
                )
                Text(
                    text = element.keyFact,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tintedContent,
                )
            }
        }
    }

    PanelCard(title = stringResource(R.string.ps_origin_discovery), icon = Icons.Rounded.Public, accent = accent) {
        KeyValueRow(stringResource(R.string.ps_discovered_label), stringResource(R.string.ps_discovered_fmt, element.discoveryYearDisplay, element.discoveredBy))
        KeyValueRow(stringResource(R.string.ps_named_after_label), element.namedAfter)
        KeyValueRow(stringResource(R.string.ps_etymology_label), element.etymology)
        KeyValueRow(stringResource(R.string.ps_found_in_nature), occurrenceLabelRes(element.occurrence))
    }

    PanelCard(title = stringResource(R.string.ps_safety_note_title), icon = Icons.Rounded.WarningAmber, accent = MaterialTheme.colorScheme.error) {
        Text(text = element.safetyTip, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentSection(
    element: ChemicalElement,
    accent: Color,
    currentTempK: Double,
    tempUnit: TempUnit,
    massMode: MassDisplayMode,
) {
    val locale = Locale.US

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = element.studentSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
            BohrAtomCanvas(element = element, accentColor = accent)
        }
    }

    // Core atomic metrics grid
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(stringResource(R.string.ps_standard_mass_label), "${PeriodicTableRepository.formatWeight(element, massMode)} u", Modifier.weight(1f))
            MetricTile(stringResource(R.string.ps_valence_electrons), element.valenceElectrons.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                stringResource(R.string.ps_electronegativity_label),
                element.electronegativityPauling?.let { String.format(locale, "%.2f Pauling", it) } ?: "N/A",
                Modifier.weight(1f),
            )
            MetricTile(
                stringResource(R.string.ps_first_ionization),
                element.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.1f kJ/mol", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                stringResource(R.string.ps_atomic_radius_label),
                element.atomicRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
                Modifier.weight(1f),
            )
            MetricTile(
                stringResource(R.string.ps_covalent_radius),
                element.covalentRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
                Modifier.weight(1f),
            )
        }
    }

    PanelCard(title = stringResource(R.string.ps_electron_configuration), icon = Icons.Rounded.Science, accent = accent) {
        KeyValueRow(stringResource(R.string.ps_condensed_label), element.electronConfig)
        KeyValueRow(stringResource(R.string.ps_full_label), element.electronConfigFull)
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.ps_oxidation_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            element.oxidationStates.forEach { state ->
                val isCommon = state in element.commonOxidationStates
                val sign = if (state > 0) "+$state" else "$state"
                val oxDesc = stringResource(R.string.ps_oxidation_desc_fmt, sign) +
                    if (isCommon) stringResource(R.string.ps_common_suffix) else ""
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCommon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = oxDesc
                    },
                ) {
                    Text(
                        text = sign,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (isCommon) FontWeight.Black else FontWeight.Medium,
                        color = if (isCommon) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ThermalPhaseBar(element = element, currentTempK = currentTempK, tempUnit = tempUnit)
        }
    }

    if (element.commonCompounds.isNotEmpty()) {
        PanelCard(title = stringResource(R.string.ps_common_compounds_title), icon = Icons.Rounded.Science, accent = accent) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                element.commonCompounds.forEach { compound ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = compound,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResearchSection(
    element: ChemicalElement,
    accent: Color,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
) {
    val locale = Locale.US

    PanelCard(title = stringResource(R.string.ps_ciaaw_registry_title), icon = Icons.Rounded.Science, accent = accent) {
        KeyValueRow(stringResource(R.string.ps_cas_number_label), element.casNumber)
        KeyValueRow(stringResource(R.string.ps_standard_weight_label), "${element.standardAtomicWeightDisplay} u")
        if (element.weightIntervalMin != null && element.weightIntervalMax != null) {
            KeyValueRow(stringResource(R.string.ps_interval_range_label), stringResource(R.string.ps_interval_value_fmt, element.weightIntervalMin.toString(), element.weightIntervalMax.toString(), element.atomicMassValue.toString()))
        }
        if (element.weightNotes.isNotBlank()) {
            KeyValueRow(stringResource(R.string.ps_ciaaw_notes_label), element.weightNotes)
        }
        KeyValueRow(stringResource(R.string.ps_notation_label), element.weightNotation.replace('_', ' '))
        if (element.halfLifeDisplay != null) {
            KeyValueRow(stringResource(R.string.ps_longest_isotope_label), element.halfLifeDisplay)
        }
        KeyValueRow(stringResource(R.string.ps_full_config_label), element.electronConfigFull)
        KeyValueRow(stringResource(R.string.ps_note_label), element.scienceNote)
    }

    PanelCard(title = stringResource(R.string.ps_physical_thermal_title), icon = Icons.Rounded.Science, accent = accent) {
        KeyValueRow(
            stringResource(R.string.ps_melting_point_label),
            PeriodicTableRepository.formatTemperature(element.meltingPointK, tempUnit, element.isThermalPredicted),
        )
        KeyValueRow(
            stringResource(R.string.ps_boiling_sublimation_label),
            PeriodicTableRepository.formatTemperature(element.boilingPointK, tempUnit, element.isThermalPredicted),
        )
        KeyValueRow(
            stringResource(R.string.ps_density_stp_label),
            element.densityGcm3?.let { String.format(locale, "%.5g g/cm³", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_electron_affinity_label),
            element.electronAffinityKjMol?.let { String.format(locale, "%.1f kJ/mol", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_molar_heat_capacity),
            element.molarHeatCapacityJ?.let { String.format(locale, "%.3f J/(mol·K)", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_heat_fusion),
            element.heatOfFusionKjMol?.let { String.format(locale, "%.3f kJ/mol", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_heat_vaporization),
            element.heatOfVaporizationKjMol?.let { String.format(locale, "%.2f kJ/mol", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_thermal_conductivity),
            element.thermalConductivityWmK?.let { String.format(locale, "%.4g W/(m·K)", it) } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_electrical_resistivity),
            PeriodicTableRepository.formatScientific(element.electricalResistivityOhmM, "Ω·m"),
        )
        KeyValueRow(stringResource(R.string.ps_crystal_structure), element.crystalStructure ?: stringResource(R.string.st_PeriodicTableScreen_unknown))
        KeyValueRow(stringResource(R.string.ps_magnetic_ordering), element.magneticOrdering ?: stringResource(R.string.st_PeriodicTableScreen_unknown))
        KeyValueRow(stringResource(R.string.ps_mohs_hardness), element.mohsHardness?.toString() ?: stringResource(R.string.st_PeriodicTableScreen_unknown))
        KeyValueRow(
            stringResource(R.string.ps_van_der_waals_radius),
            element.vanDerWaalsRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
    }

    if (element.ionizationEnergiesKjMol.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                IonizationMiniChart(energiesKjMol = element.ionizationEnergiesKjMol, accentColor = accent)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            EmissionSpectrumBar(element = element)
        }
    }

    PanelCard(title = stringResource(R.string.ps_abundance_supply_title), icon = Icons.Rounded.Public, accent = accent) {
        KeyValueRow(stringResource(R.string.ps_universe_label), PeriodicTableRepository.formatPpm(element.abundanceUniversePpm))
        KeyValueRow(stringResource(R.string.ps_earth_crust_label), PeriodicTableRepository.formatPpm(element.abundanceCrustPpm))
        KeyValueRow(
            stringResource(R.string.ps_seawater_label),
            element.abundanceOceanMgL?.let { PeriodicTableRepository.formatScientific(it, "mg/L") } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
        )
        KeyValueRow(
            stringResource(R.string.ps_human_body_label),
            element.abundanceHumanPct?.let { String.format(locale, "%.4g%%", it) } ?: stringResource(R.string.ps_trace_none_label),
        )
        KeyValueRow(stringResource(R.string.ps_supply_risk_label), supplyRiskLabelRes(element.supplyRisk))
    }

    if (element.keyIsotopes.isNotEmpty()) {
        PanelCard(title = stringResource(R.string.ps_key_isotopes_title), icon = Icons.Rounded.Biotech, accent = accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                element.keyIsotopes.forEach { iso ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(iso.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(iso.decayMode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = iso.abundanceOrHalfLife,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }

    PanelCard(title = stringResource(R.string.ps_biology_toxicity_title), icon = Icons.Rounded.WarningAmber, accent = MaterialTheme.colorScheme.error) {
        Text(
            text = stringResource(R.string.ps_hazards_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        KeyValueRow(stringResource(R.string.ps_biological_role_label), element.biologicalRole)
        KeyValueRow(stringResource(R.string.ps_toxicity_label), element.toxicityNote)
        KeyValueRow(stringResource(R.string.ps_ghs_summary_label), element.ghsSummary)
        val pictograms = element.ghsPictograms.filter { it.isNotBlank() && !it.equals("None", ignoreCase = true) }
        if (pictograms.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                pictograms.forEach { pic ->
                    InfoPill(
                        text = pic,
                        container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        content = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.40f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.60f),
        )
    }
}

@Composable
private fun InfoPill(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(10.dp), color = container) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}


