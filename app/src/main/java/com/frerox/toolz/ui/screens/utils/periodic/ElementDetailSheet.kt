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
                            text = "Latin: ${element.latinName}",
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
                            text = "${PeriodicTableRepository.formatPhase(phaseAtTemp)}${if (element.isPhasePredicted) " (est.)" else ""}",
                            container = MaterialTheme.colorScheme.surfaceContainerHigh,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (element.radioactive) {
                            InfoPill(
                                text = "Radioactive",
                                container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                content = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    val coord = "Period ${element.period}, ${element.group?.let { "Group $it" } ?: "f-block"}, ${element.block}-block"
                    Text(
                        text = "$coord | ${PeriodicTableRepository.formatWeight(element, massMode)} u",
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
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous element")
                }
                ToolzExpressiveIconButton(
                    onClick = { onStepElement(1) },
                    enabled = element.atomicNumber < 118,
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next element")
                }
                Spacer(Modifier.weight(1f))
                ToolzTonalExpressiveIconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isBookmarked) "Remove bookmark" else "Save element",
                    )
                }
                ToolzTonalExpressiveIconButton(onClick = onCompare) {
                    Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = "Compare element")
                }
                ToolzTonalExpressiveIconButton(
                    onClick = {
                        val summary = buildShareSummary(element, massMode, tempUnit)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${element.name} (${element.symbol})")
                            putExtra(Intent.EXTRA_TEXT, summary)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share ${element.name}"))
                    },
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share element summary")
                }
            }

            // Audience depth selector
            ToolzConnectedButtonGroup(
                selectedIndex = AudienceDepth.entries.indexOf(audienceDepth),
                options = AudienceDepth.entries.map { it.label },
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
    PanelCard(title = "In plain words", icon = Icons.Rounded.Science, accent = accent) {
        Text(
            text = element.everydaySummary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Appearance: ${element.appearance}.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (element.everydayUses.isNotEmpty()) {
        PanelCard(title = "Where you meet it", icon = Icons.Rounded.Public, accent = accent) {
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
                    text = "Verified fact",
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

    PanelCard(title = "Origin and discovery", icon = Icons.Rounded.Public, accent = accent) {
        KeyValueRow("Discovered", "${element.discoveryYearDisplay} by ${element.discoveredBy}")
        KeyValueRow("Named after", element.namedAfter)
        KeyValueRow("Etymology", element.etymology)
        KeyValueRow("Found in nature", PeriodicTableRepository.formatOccurrence(element.occurrence))
    }

    PanelCard(title = "Safety note", icon = Icons.Rounded.WarningAmber, accent = MaterialTheme.colorScheme.error) {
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
            MetricTile("Standard mass", "${PeriodicTableRepository.formatWeight(element, massMode)} u", Modifier.weight(1f))
            MetricTile("Valence electrons", element.valenceElectrons.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                "Electronegativity",
                element.electronegativityPauling?.let { String.format(locale, "%.2f Pauling", it) } ?: "N/A",
                Modifier.weight(1f),
            )
            MetricTile(
                "1st ionization",
                element.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.1f kJ/mol", it) } ?: "Unknown",
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                "Atomic radius",
                element.atomicRadiusPm?.let { "$it pm" } ?: "Unknown",
                Modifier.weight(1f),
            )
            MetricTile(
                "Covalent radius",
                element.covalentRadiusPm?.let { "$it pm" } ?: "Unknown",
                Modifier.weight(1f),
            )
        }
    }

    PanelCard(title = "Electron configuration", icon = Icons.Rounded.Science, accent = accent) {
        KeyValueRow("Condensed", element.electronConfig)
        KeyValueRow("Full", element.electronConfigFull)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Oxidation states (common states highlighted)",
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
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCommon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Oxidation state $sign" + if (isCommon) ", common" else ""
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
        PanelCard(title = "Common compounds and species", icon = Icons.Rounded.Science, accent = accent) {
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

    PanelCard(title = "CIAAW and registry", icon = Icons.Rounded.Science, accent = accent) {
        KeyValueRow("CAS number", element.casNumber)
        KeyValueRow("Standard weight", "${element.standardAtomicWeightDisplay} u")
        if (element.weightIntervalMin != null && element.weightIntervalMax != null) {
            KeyValueRow("Interval range", "[${element.weightIntervalMin}, ${element.weightIntervalMax}] (conv. ${element.atomicMassValue})")
        }
        if (element.weightNotes.isNotBlank()) {
            KeyValueRow("CIAAW notes", element.weightNotes)
        }
        KeyValueRow("Notation", element.weightNotation.replace('_', ' '))
        if (element.halfLifeDisplay != null) {
            KeyValueRow("Longest isotope", element.halfLifeDisplay)
        }
        KeyValueRow("Full config", element.electronConfigFull)
        KeyValueRow("Note", element.scienceNote)
    }

    PanelCard(title = "Physical, thermal, and solid-state", icon = Icons.Rounded.Science, accent = accent) {
        KeyValueRow(
            "Melting point",
            PeriodicTableRepository.formatTemperature(element.meltingPointK, tempUnit, element.isThermalPredicted),
        )
        KeyValueRow(
            "Boiling / sublimation",
            PeriodicTableRepository.formatTemperature(element.boilingPointK, tempUnit, element.isThermalPredicted),
        )
        KeyValueRow(
            "Density (STP)",
            element.densityGcm3?.let { String.format(locale, "%.5g g/cm³", it) } ?: "Unknown",
        )
        KeyValueRow(
            "Electron affinity",
            element.electronAffinityKjMol?.let { String.format(locale, "%.1f kJ/mol", it) } ?: "Unknown",
        )
        KeyValueRow(
            "Molar heat capacity",
            element.molarHeatCapacityJ?.let { String.format(locale, "%.3f J/(mol·K)", it) } ?: "Unknown",
        )
        KeyValueRow(
            "Heat of fusion",
            element.heatOfFusionKjMol?.let { String.format(locale, "%.3f kJ/mol", it) } ?: "Unknown",
        )
        KeyValueRow(
            "Heat of vaporization",
            element.heatOfVaporizationKjMol?.let { String.format(locale, "%.2f kJ/mol", it) } ?: "Unknown",
        )
        KeyValueRow(
            "Thermal conductivity",
            element.thermalConductivityWmK?.let { String.format(locale, "%.4g W/(m·K)", it) } ?: "Unknown",
        )
        KeyValueRow(
            "Electrical resistivity",
            PeriodicTableRepository.formatScientific(element.electricalResistivityOhmM, "Ω·m"),
        )
        KeyValueRow("Crystal structure", element.crystalStructure ?: "Unknown")
        KeyValueRow("Magnetic ordering", element.magneticOrdering ?: "Unknown")
        KeyValueRow("Mohs hardness", element.mohsHardness?.toString() ?: "Unknown")
        KeyValueRow(
            "Van der Waals radius",
            element.vanDerWaalsRadiusPm?.let { "$it pm" } ?: "Unknown",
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

    PanelCard(title = "Abundance and supply", icon = Icons.Rounded.Public, accent = accent) {
        KeyValueRow("Universe", PeriodicTableRepository.formatPpm(element.abundanceUniversePpm))
        KeyValueRow("Earth crust", PeriodicTableRepository.formatPpm(element.abundanceCrustPpm))
        KeyValueRow(
            "Seawater",
            element.abundanceOceanMgL?.let { PeriodicTableRepository.formatScientific(it, "mg/L") } ?: "Unknown",
        )
        KeyValueRow(
            "Human body",
            element.abundanceHumanPct?.let { String.format(locale, "%.4g%%", it) } ?: "Trace / none",
        )
        KeyValueRow("Supply risk", PeriodicTableRepository.formatSupplyRisk(element.supplyRisk))
    }

    if (element.keyIsotopes.isNotEmpty()) {
        PanelCard(title = "Key isotopes", icon = Icons.Rounded.Biotech, accent = accent) {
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

    PanelCard(title = "Biology, toxicity, and GHS", icon = Icons.Rounded.WarningAmber, accent = MaterialTheme.colorScheme.error) {
        Text(
            text = "Hazards apply to the pure element in bulk form unless noted otherwise.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        KeyValueRow("Biological role", element.biologicalRole)
        KeyValueRow("Toxicity", element.toxicityNote)
        KeyValueRow("GHS summary", element.ghsSummary)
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

private fun buildShareSummary(
    element: ChemicalElement,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
): String = buildString {
    appendLine("${element.name} (${element.symbol}), Z = ${element.atomicNumber}")
    appendLine("Category: ${element.category}")
    appendLine("Standard mass: ${PeriodicTableRepository.formatWeight(element, massMode)} u")
    appendLine("Electron config: ${element.electronConfig}")
    appendLine("Phase at STP: ${element.phaseStp}${if (element.isPhasePredicted) " (predicted)" else ""}")
    appendLine("Melting point: ${PeriodicTableRepository.formatTemperature(element.meltingPointK, tempUnit, element.isThermalPredicted)}")
    appendLine("Boiling point: ${PeriodicTableRepository.formatTemperature(element.boilingPointK, tempUnit, element.isThermalPredicted)}")
    appendLine("Summary: ${element.everydaySummary}")
    appendLine("Key fact: ${element.keyFact}")
    append("CAS: ${element.casNumber}")
}
