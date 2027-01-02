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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.AudienceDepth
import com.frerox.toolz.data.periodic.ChemicalElement
import com.frerox.toolz.data.periodic.MassDisplayMode
import com.frerox.toolz.data.periodic.PeriodicElementPalette
import com.frerox.toolz.data.periodic.PeriodicTableRepository
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ElementDetailSheet(
    element: ChemicalElement,
    prevElement: ChemicalElement?,
    nextElement: ChemicalElement?,
    isBookmarked: Boolean,
    audienceDepth: AudienceDepth,
    massMode: MassDisplayMode,
    tempUnit: TempUnit,
    currentTempK: Double,
    showBack: Boolean,
    onDepthSelected: (AudienceDepth) -> Unit,
    onToggleBookmark: () -> Unit,
    onCompare: () -> Unit,
    onStepElement: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val noMotion = rememberPeriodicNoMotion()
    val scrollState = remember(element.atomicNumber, audienceDepth) { ScrollState(0) }
    val localizedCategory = categoryLabelRes(element.category)
    val bookmarkPop = remember { Animatable(1f) }
    LaunchedEffect(isBookmarked) {
        if (!noMotion) {
            bookmarkPop.snapTo(1.26f)
            bookmarkPop.animateTo(1f, PeriodicMotion.bouncySpatialSpring())
        }
    }

    val shareSummary = buildString {
        appendLine(stringResource(R.string.ps_share_name_line, element.name, element.symbol, element.atomicNumber))
        appendLine(stringResource(R.string.ps_share_category, localizedCategory))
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

            // Directional AnimatedContent when stepping between elements (< Prev / Next >)
            AnimatedContent(
                targetState = element,
                transitionSpec = {
                    if (noMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        val forward = targetState.atomicNumber >= initialState.atomicNumber
                        (fadeIn(PeriodicMotion.effectsSpring()) +
                            slideInHorizontally(PeriodicMotion.intOffsetSpring()) { w -> if (forward) w / 4 else -w / 4 } +
                            scaleIn(initialScale = 0.96f, animationSpec = PeriodicMotion.spatialSpring())) togetherWith
                            (fadeOut(PeriodicMotion.effectsSpring()) +
                                slideOutHorizontally(PeriodicMotion.intOffsetSpring()) { w -> if (forward) -w / 5 else w / 5 } +
                                scaleOut(targetScale = 0.97f, animationSpec = PeriodicMotion.spatialSpring()))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = "detailElementStep",
            ) { current ->
                val tileColors = PeriodicElementPalette.categoryTileColors(current.category, isDark)
                val accent = PeriodicElementPalette.categoryAccent(current.category, isDark)
                val phaseAtTemp = PeriodicTableRepository.phaseAtTemperature(current, currentTempK)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Hero header
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        val heroShape = RoundedCornerShape(28.dp)
                        ExpressiveSurface(
                            shape = heroShape,
                            color = if (liquidGlass) Color.Transparent else tileColors.container,
                            border = if (liquidGlass) null else BorderStroke(1.5.dp, tileColors.border),
                            modifier = Modifier
                                .size(92.dp)
                                .then(
                                    if (liquidGlass) {
                                        Modifier.liquidGlassTile(
                                            shape = heroShape,
                                            tint = tileColors.container.copy(alpha = 0.80f),
                                            rimColor = tileColors.content.copy(alpha = 0.36f),
                                            shadowRadius = null,
                                        )
                                    } else Modifier,
                                ),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = current.atomicNumber.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = tileColors.content.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = current.symbol,
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Black,
                                    color = tileColors.content,
                                )
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = current.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            current.latinName?.let { latin ->
                                Text(
                                    text = stringResource(R.string.ps_latin_fmt, latin),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                InfoPill(
                                    text = categoryLabelRes(current.category),
                                    container = tileColors.container,
                                    content = tileColors.content,
                                )
                                InfoPill(
                                    text = phaseLabelRes(phaseAtTemp) + if (current.isPhasePredicted) stringResource(R.string.ps_est_suffix) else "",
                                    container = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (current.radioactive) {
                                    InfoPill(
                                        text = stringResource(R.string.ps_radioactive_pill),
                                        container = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                        content = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                            val coord = current.group?.let { group ->
                                stringResource(R.string.ps_coord_group_fmt, current.period, group, current.block)
                            } ?: stringResource(R.string.ps_coord_fblock_fmt, current.period, current.block)
                            Text(
                                text = stringResource(
                                    R.string.ps_coord_mass_fmt,
                                    coord,
                                    PeriodicTableRepository.formatWeight(current, massMode),
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Action strip: neighbor symbol stepping + animated bookmark, compare, share
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NeighborStepButton(
                            symbol = prevElement?.symbol,
                            isPrevious = true,
                            enabled = prevElement != null,
                            contentDesc = stringResource(R.string.ps_prev_element_desc),
                            onClick = { onStepElement(-1) },
                        )
                        NeighborStepButton(
                            symbol = nextElement?.symbol,
                            isPrevious = false,
                            enabled = nextElement != null,
                            contentDesc = stringResource(R.string.ps_next_element_desc),
                            onClick = { onStepElement(1) },
                        )
                        Spacer(Modifier.weight(1f))
                        ToolzTonalExpressiveIconButton(onClick = onToggleBookmark) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (isBookmarked) {
                                    stringResource(R.string.ps_remove_bookmark_desc)
                                } else {
                                    stringResource(R.string.ps_save_element_desc)
                                },
                                modifier = Modifier.graphicsLayer {
                                    scaleX = bookmarkPop.value
                                    scaleY = bookmarkPop.value
                                },
                            )
                        }
                        ToolzTonalExpressiveIconButton(onClick = onCompare) {
                            Icon(
                                Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = stringResource(R.string.ps_compare_element_desc),
                            )
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${current.name} (${current.symbol})")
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
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                val forward = targetState.ordinal >= initialState.ordinal
                                (fadeIn(PeriodicMotion.effectsSpring()) +
                                    slideInVertically(PeriodicMotion.intOffsetSpring()) { h -> if (forward) h / 10 else -h / 10 }) togetherWith
                                    (fadeOut(PeriodicMotion.effectsSpring()) +
                                        slideOutVertically(PeriodicMotion.intOffsetSpring()) { h -> if (forward) -h / 12 else h / 12 })
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = "detailDepth",
                    ) { depth ->
                        when (depth) {
                            AudienceDepth.EVERYDAY -> EverydaySection(
                                element = current,
                                accent = accent,
                                tintedContainer = tileColors.container,
                                tintedContent = tileColors.content,
                                onOpenStudent = { onDepthSelected(AudienceDepth.STUDENT) },
                            )
                            AudienceDepth.STUDENT -> StudentSection(
                                element = current,
                                accent = accent,
                                currentTempK = currentTempK,
                                tempUnit = tempUnit,
                                massMode = massMode,
                                onOpenResearch = { onDepthSelected(AudienceDepth.RESEARCH) },
                            )
                            AudienceDepth.RESEARCH -> ResearchSection(
                                element = current,
                                accent = accent,
                                tempUnit = tempUnit,
                                onOpenEveryday = { onDepthSelected(AudienceDepth.EVERYDAY) },
                            )
                        }
                    }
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
    onOpenStudent: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Open editorial lead summary
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = element.everydaySummary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.ps_appearance_fmt, element.appearance),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Single standout tinted callout for verified fact
        ExpressiveSurface(
            shape = RoundedCornerShape(22.dp),
            color = tintedContainer,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = tintedContent, modifier = Modifier.size(20.dp))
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

        if (element.everydayUses.isNotEmpty()) {
            SectionBlock(title = stringResource(R.string.ps_where_you_meet_it), icon = Icons.Rounded.Public, accent = accent) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    element.everydayUses.forEach { use ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                        ) {
                            Text(
                                text = use,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        ReferenceTable(title = stringResource(R.string.ps_origin_discovery), icon = Icons.Rounded.Public, accent = accent) {
            ReferenceRow(
                stringResource(R.string.ps_discovered_label),
                stringResource(R.string.ps_discovered_fmt, element.discoveryYearDisplay, element.discoveredBy),
            )
            ReferenceRow(stringResource(R.string.ps_named_after_label), element.namedAfter)
            ReferenceRow(stringResource(R.string.ps_etymology_label), element.etymology)
            ReferenceRow(stringResource(R.string.ps_series_label), element.series)
            ReferenceRow(stringResource(R.string.ps_found_in_nature), occurrenceLabelRes(element.occurrence), showDivider = false)
        }

        ExpressiveSurface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.ps_safety_note_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = element.safetyTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        ToolzTonalExpressiveButton(onClick = onOpenStudent, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ps_see_student_cta))
        }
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
    onOpenResearch: () -> Unit,
) {
    val locale = Locale.US

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = element.studentSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        // Open interactive Bohr canvas framed gently
        ExpressiveSurface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                BohrAtomCanvas(element = element, accentColor = accent)
            }
        }

        // Clean 2x3 core atomic metrics
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    stringResource(R.string.ps_standard_mass_label),
                    "${PeriodicTableRepository.formatWeight(element, massMode)} u",
                    Modifier.weight(1f),
                )
                MetricTile(
                    stringResource(R.string.ps_valence_electrons),
                    element.valenceElectrons.toString(),
                    Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    stringResource(R.string.ps_electronegativity_label),
                    element.electronegativityPauling?.let { String.format(locale, "%.2f Pauling", it) } ?: "N/A",
                    Modifier.weight(1f),
                )
                MetricTile(
                    stringResource(R.string.ps_first_ionization),
                    element.ionizationEnergiesKjMol.firstOrNull()?.let { String.format(locale, "%.1f kJ/mol", it) }
                        ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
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

        ReferenceTable(
            title = stringResource(R.string.ps_electron_configuration),
            icon = Icons.Rounded.Science,
            accent = accent,
        ) {
            ReferenceRow(stringResource(R.string.ps_condensed_label), element.electronConfig)
            ReferenceRow(stringResource(R.string.ps_full_label), element.electronConfigFull, showDivider = false)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.ps_oxidation_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            if (element.oxidationStates.isEmpty()) {
                Text(
                    text = stringResource(R.string.ps_no_oxidation_data),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    element.oxidationStates.forEach { state ->
                        val isCommon = state in element.commonOxidationStates
                        val sign = if (state > 0) "+$state" else "$state"
                        val oxDesc = stringResource(R.string.ps_oxidation_desc_fmt, sign) +
                            if (isCommon) stringResource(R.string.ps_common_suffix) else ""
                        ExpressiveSurface(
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
        }

        ExpressiveSurface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                ThermalPhaseBar(element = element, currentTempK = currentTempK, tempUnit = tempUnit)
            }
        }

        if (element.commonCompounds.isNotEmpty()) {
            SectionBlock(title = stringResource(R.string.ps_common_compounds_title), icon = Icons.Rounded.Science, accent = accent) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    element.commonCompounds.forEach { compound ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                        ) {
                            Text(
                                text = compound,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        ToolzTonalExpressiveButton(onClick = onOpenResearch, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ps_see_research_cta))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResearchSection(
    element: ChemicalElement,
    accent: Color,
    tempUnit: TempUnit,
    onOpenEveryday: () -> Unit,
) {
    val locale = Locale.US

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ReferenceTable(title = stringResource(R.string.ps_ciaaw_registry_title), icon = Icons.Rounded.Science, accent = accent) {
            ReferenceRow(stringResource(R.string.ps_cas_number_label), element.casNumber)
            ReferenceRow(stringResource(R.string.ps_standard_weight_label), "${element.standardAtomicWeightDisplay} u")
            if (element.weightIntervalMin != null && element.weightIntervalMax != null) {
                ReferenceRow(
                    stringResource(R.string.ps_interval_range_label),
                    stringResource(
                        R.string.ps_interval_value_fmt,
                        element.weightIntervalMin.toString(),
                        element.weightIntervalMax.toString(),
                        element.atomicMassValue.toString(),
                    ),
                )
            }
            if (element.weightNotes.isNotBlank()) {
                ReferenceRow(stringResource(R.string.ps_ciaaw_notes_label), element.weightNotes)
            }
            ReferenceRow(stringResource(R.string.ps_notation_label), element.weightNotation.replace('_', ' '))
            element.halfLifeDisplay?.let {
                ReferenceRow(stringResource(R.string.ps_longest_isotope_label), it)
            }
            ReferenceRow(stringResource(R.string.ps_full_config_label), element.electronConfigFull)
            ReferenceRow(stringResource(R.string.ps_note_label), element.scienceNote, showDivider = false)
        }

        ReferenceTable(title = stringResource(R.string.ps_physical_thermal_title), icon = Icons.Rounded.Science, accent = accent) {
            ReferenceRow(
                stringResource(R.string.ps_melting_point_label),
                PeriodicTableRepository.formatTemperature(element.meltingPointK, tempUnit, element.isThermalPredicted),
            )
            ReferenceRow(
                stringResource(R.string.ps_boiling_sublimation_label),
                PeriodicTableRepository.formatTemperature(element.boilingPointK, tempUnit, element.isThermalPredicted),
            )
            ReferenceRow(
                stringResource(R.string.ps_density_stp_label),
                element.densityGcm3?.let { String.format(locale, "%.5g g/cm³", it) }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_electron_affinity_label),
                element.electronAffinityKjMol?.let { String.format(locale, "%.1f kJ/mol", it) }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_molar_heat_capacity),
                element.molarHeatCapacityJ?.let { String.format(locale, "%.3f J/(mol·K)", it) }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_heat_fusion),
                element.heatOfFusionKjMol?.let { String.format(locale, "%.3f kJ/mol", it) }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_heat_vaporization),
                element.heatOfVaporizationKjMol?.let { String.format(locale, "%.2f kJ/mol", it) }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_thermal_conductivity),
                element.thermalConductivityWmK?.let { String.format(locale, "%.4g W/(m·K)", it) }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_electrical_resistivity),
                PeriodicTableRepository.formatScientific(element.electricalResistivityOhmM, "Ω·m"),
            )
            ReferenceRow(
                stringResource(R.string.ps_crystal_structure),
                element.crystalStructure ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_magnetic_ordering),
                element.magneticOrdering ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_mohs_hardness),
                element.mohsHardness?.toString() ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_van_der_waals_radius),
                element.vanDerWaalsRadiusPm?.let { "$it pm" } ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
                showDivider = false,
            )
        }

        if (element.ionizationEnergiesKjMol.isNotEmpty()) {
            ExpressiveSurface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    IonizationMiniChart(energiesKjMol = element.ionizationEnergiesKjMol, accentColor = accent)
                }
            }
        }

        ExpressiveSurface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                EmissionSpectrumBar(element = element)
            }
        }

        ReferenceTable(title = stringResource(R.string.ps_abundance_supply_title), icon = Icons.Rounded.Public, accent = accent) {
            ReferenceRow(stringResource(R.string.ps_universe_label), PeriodicTableRepository.formatPpm(element.abundanceUniversePpm))
            ReferenceRow(stringResource(R.string.ps_earth_crust_label), PeriodicTableRepository.formatPpm(element.abundanceCrustPpm))
            ReferenceRow(
                stringResource(R.string.ps_seawater_label),
                element.abundanceOceanMgL?.let { PeriodicTableRepository.formatScientific(it, "mg/L") }
                    ?: stringResource(R.string.st_PeriodicTableScreen_unknown),
            )
            ReferenceRow(
                stringResource(R.string.ps_human_body_label),
                element.abundanceHumanPct?.let { String.format(locale, "%.4g%%", it) }
                    ?: stringResource(R.string.ps_trace_none_label),
            )
            ReferenceRow(
                stringResource(R.string.ps_supply_risk_label),
                supplyRiskLabelRes(element.supplyRisk),
                showDivider = false,
            )
        }

        if (element.keyIsotopes.isNotEmpty()) {
            SectionBlock(title = stringResource(R.string.ps_key_isotopes_title), icon = Icons.Rounded.Biotech, accent = accent) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    element.keyIsotopes.forEach { iso ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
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

        ExpressiveSurface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.34f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.ps_biology_toxicity_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = stringResource(R.string.ps_hazards_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ReferenceRow(stringResource(R.string.ps_biological_role_label), element.biologicalRole)
                ReferenceRow(stringResource(R.string.ps_toxicity_label), element.toxicityNote)
                ReferenceRow(stringResource(R.string.ps_ghs_summary_label), element.ghsSummary, showDivider = false)
                val pictograms = element.ghsPictograms.filter { it.isNotBlank() && !it.equals("None", ignoreCase = true) }
                if (pictograms.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pictograms.forEach { pic ->
                            InfoPill(
                                text = pic,
                                container = MaterialTheme.colorScheme.errorContainer,
                                content = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        ToolzExpressiveTextButton(onClick = onOpenEveryday, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.ps_see_everyday_cta))
        }
    }
}

@Composable
private fun NeighborStepButton(
    symbol: String?,
    isPrevious: Boolean,
    enabled: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val noMotion = rememberPeriodicNoMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (isPressed && enabled) 10.dp else 18.dp,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "neighborCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !noMotion) 0.92f else 1f,
        animationSpec = if (noMotion) tween(0) else PeriodicMotion.bouncySpatialSpring(),
        label = "neighborScale",
    )
    val shape = RoundedCornerShape(corner)
    val bg = if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow
    ExpressiveSurface(
        shape = shape,
        color = if (liquidGlass) Color.Transparent else bg,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (liquidGlass) {
                    Modifier.liquidGlassTile(
                        shape = shape,
                        tint = bg.copy(alpha = if (enabled) 0.72f else 0.45f),
                        rimColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.62f),
                        shadowRadius = null,
                    )
                } else Modifier,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) { contentDescription = contentDesc },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
            if (isPrevious) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Text(
                    text = symbol ?: "",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                )
            } else {
                Text(
                    text = symbol ?: "",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                )
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SectionBlock(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
private fun ReferenceTable(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 2.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun ReferenceRow(
    label: String,
    value: String,
    showDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.42f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(0.58f),
            )
        }
        if (showDivider) {
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f))
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    val isDark = LocalIsDarkTheme.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val shape = RoundedCornerShape(16.dp)
    val bg = MaterialTheme.colorScheme.surfaceContainerLow
    ExpressiveSurface(
        modifier = modifier.then(
            if (liquidGlass) {
                Modifier.liquidGlassTile(
                    shape = shape,
                    tint = bg.copy(alpha = 0.68f),
                    rimColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.58f),
                    shadowRadius = null,
                )
            } else Modifier,
        ),
        shape = shape,
        color = if (liquidGlass) Color.Transparent else bg,
        border = if (liquidGlass) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)),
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
private fun InfoPill(text: String, container: Color, content: Color) {
    ExpressiveSurface(shape = RoundedCornerShape(10.dp), color = container) {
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
