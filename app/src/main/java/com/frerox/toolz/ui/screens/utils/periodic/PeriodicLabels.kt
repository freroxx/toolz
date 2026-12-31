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

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.data.periodic.AudienceDepth
import com.frerox.toolz.data.periodic.ElementPhase
import com.frerox.toolz.data.periodic.ElementSortOption
import com.frerox.toolz.data.periodic.MassDisplayMode
import com.frerox.toolz.data.periodic.QuizPool
import com.frerox.toolz.data.periodic.QuizTopic
import com.frerox.toolz.data.periodic.TableOverlayMode
import com.frerox.toolz.data.periodic.TableViewMode
import com.frerox.toolz.data.periodic.TempUnit
import com.frerox.toolz.data.periodic.TileMetric
import com.frerox.toolz.data.periodic.TrendProperty

/**
 * Localized display labels for periodic-table enums. The data layer keeps
 * stable English/code values; every user-visible label resolves here so the
 * UI follows the app locale.
 */
@Composable
fun TableOverlayMode.labelRes(): String = stringResource(
    when (this) {
        TableOverlayMode.CATEGORY -> R.string.ps_overlay_category
        TableOverlayMode.PHASE_AT_TEMP -> R.string.ps_overlay_phase
        TableOverlayMode.BLOCK -> R.string.ps_overlay_block
        TableOverlayMode.ELECTRONEGATIVITY -> R.string.ps_overlay_eneg
        TableOverlayMode.ATOMIC_RADIUS -> R.string.ps_overlay_radius
        TableOverlayMode.IONIZATION_ENERGY -> R.string.ps_overlay_ion
        TableOverlayMode.DENSITY -> R.string.ps_overlay_density
        TableOverlayMode.MELTING_POINT -> R.string.ps_overlay_melt
        TableOverlayMode.DISCOVERY_ERA -> R.string.ps_overlay_discovery
        TableOverlayMode.ABUNDANCE_CRUST -> R.string.ps_overlay_abundance
        TableOverlayMode.RADIOACTIVITY -> R.string.ps_overlay_radioact
        TableOverlayMode.SUPPLY_RISK -> R.string.ps_overlay_supply
    },
)

@Composable
fun ElementSortOption.labelRes(): String = stringResource(
    when (this) {
        ElementSortOption.ATOMIC_NUMBER -> R.string.ps_sort_number
        ElementSortOption.NAME -> R.string.ps_sort_name
        ElementSortOption.ATOMIC_MASS -> R.string.ps_sort_mass
        ElementSortOption.ELECTRONEGATIVITY -> R.string.ps_sort_eneg
        ElementSortOption.ATOMIC_RADIUS -> R.string.ps_sort_radius
        ElementSortOption.IONIZATION_ENERGY -> R.string.ps_sort_ion
        ElementSortOption.DENSITY -> R.string.ps_sort_density
        ElementSortOption.MELTING_POINT -> R.string.ps_sort_melt
        ElementSortOption.BOILING_POINT -> R.string.ps_sort_boil
        ElementSortOption.DISCOVERY_YEAR -> R.string.ps_sort_year
    },
)

@Composable
fun TempUnit.labelRes(): String = stringResource(
    when (this) {
        TempUnit.CELSIUS -> R.string.ps_unit_celsius
        TempUnit.KELVIN -> R.string.ps_unit_kelvin
        TempUnit.FAHRENHEIT -> R.string.ps_unit_fahrenheit
    },
)

@Composable
fun MassDisplayMode.labelRes(): String = stringResource(
    when (this) {
        MassDisplayMode.STANDARD_CIAAW -> R.string.ps_mass_standard
        MassDisplayMode.SIMPLIFIED_2DP -> R.string.ps_mass_simple
    },
)

@Composable
fun AudienceDepth.labelRes(): String = stringResource(
    when (this) {
        AudienceDepth.EVERYDAY -> R.string.ps_depth_everyday
        AudienceDepth.STUDENT -> R.string.ps_depth_student
        AudienceDepth.RESEARCH -> R.string.ps_depth_research
    },
)

@Composable
fun TileMetric.labelRes(): String = stringResource(
    when (this) {
        TileMetric.NAME -> R.string.ps_tile_name
        TileMetric.ATOMIC_MASS -> R.string.ps_tile_mass
        TileMetric.ELECTRONEGATIVITY -> R.string.ps_tile_eneg
        TileMetric.MELTING_POINT -> R.string.ps_tile_melt
        TileMetric.PHASE -> R.string.ps_tile_phase
    },
)

@Composable
fun QuizTopic.labelRes(): String = stringResource(
    when (this) {
        QuizTopic.SYMBOLS_AND_NAMES -> R.string.ps_qtopic_symbols
        QuizTopic.CATEGORIES -> R.string.ps_qtopic_categories
        QuizTopic.ATOMIC_NUMBERS -> R.string.ps_qtopic_numbers
        QuizTopic.PROPERTIES -> R.string.ps_qtopic_properties
        QuizTopic.EVERYDAY_USES -> R.string.ps_qtopic_uses
    },
)

@Composable
fun QuizPool.labelRes(): String = stringResource(
    when (this) {
        QuizPool.BEGINNER -> R.string.ps_qpool_beginner
        QuizPool.INTERMEDIATE -> R.string.ps_qpool_intermediate
        QuizPool.FULL -> R.string.ps_qpool_full
        QuizPool.SAVED -> R.string.ps_qpool_saved
    },
)

@Composable
fun TrendProperty.labelRes(): String = stringResource(
    when (this) {
        TrendProperty.ATOMIC_RADIUS -> R.string.ps_trend_radius
        TrendProperty.ELECTRONEGATIVITY -> R.string.ps_trend_eneg
        TrendProperty.IONIZATION_ENERGY -> R.string.ps_trend_ion
        TrendProperty.ELECTRON_AFFINITY -> R.string.ps_trend_affinity
        TrendProperty.MELTING_POINT -> R.string.ps_trend_melt
        TrendProperty.BOILING_POINT -> R.string.ps_trend_boil
        TrendProperty.DENSITY -> R.string.ps_trend_density
        TrendProperty.ATOMIC_MASS -> R.string.ps_trend_mass
    },
)

@Composable
fun TableViewMode.labelRes(): String = stringResource(
    when (this) {
        TableViewMode.INDEX -> R.string.ps_view_index
        TableViewMode.TABLE -> R.string.ps_view_table
        TableViewMode.TRENDS -> R.string.ps_view_trends
    },
)

@Composable
fun TrendProperty.questionRes(): String = stringResource(
    when (this) {
        TrendProperty.ATOMIC_RADIUS -> R.string.ps_trend_radius_q
        TrendProperty.ELECTRONEGATIVITY -> R.string.ps_trend_eneg_q
        TrendProperty.IONIZATION_ENERGY -> R.string.ps_trend_ion_q
        TrendProperty.ELECTRON_AFFINITY -> R.string.ps_trend_affinity_q
        TrendProperty.MELTING_POINT -> R.string.ps_trend_melt_q
        TrendProperty.BOILING_POINT -> R.string.ps_trend_boil_q
        TrendProperty.DENSITY -> R.string.ps_trend_density_q
        TrendProperty.ATOMIC_MASS -> R.string.ps_trend_mass_q
    },
)

@Composable
fun TrendProperty.explanationRes(): String = stringResource(
    when (this) {
        TrendProperty.ATOMIC_RADIUS -> R.string.ps_trend_radius_e
        TrendProperty.ELECTRONEGATIVITY -> R.string.ps_trend_eneg_e
        TrendProperty.IONIZATION_ENERGY -> R.string.ps_trend_ion_e
        TrendProperty.ELECTRON_AFFINITY -> R.string.ps_trend_affinity_e
        TrendProperty.MELTING_POINT -> R.string.ps_trend_melt_e
        TrendProperty.BOILING_POINT -> R.string.ps_trend_boil_e
        TrendProperty.DENSITY -> R.string.ps_trend_density_e
        TrendProperty.ATOMIC_MASS -> R.string.ps_trend_mass_e
    },
)

@Composable
fun phaseLabelRes(phase: ElementPhase): String = stringResource(
    when (phase) {
        ElementPhase.SOLID -> R.string.ps_phase_solid
        ElementPhase.LIQUID -> R.string.ps_phase_liquid
        ElementPhase.GAS -> R.string.ps_phase_gas
        ElementPhase.UNKNOWN -> R.string.ps_phase_unknown
    },
)

@Composable
fun occurrenceLabelRes(occurrence: String): String = stringResource(
    when (occurrence) {
        "primordial" -> R.string.ps_occ_primordial
        "decay" -> R.string.ps_occ_decay
        "synthetic" -> R.string.ps_occ_synthetic
        else -> R.string.ps_phase_unknown
    },
)

@Composable
fun supplyRiskLabelRes(risk: String): String = stringResource(
    when (risk) {
        "low" -> R.string.ps_risk_low
        "moderate" -> R.string.ps_risk_moderate
        "elevated" -> R.string.ps_risk_elevated
        "critical" -> R.string.ps_risk_critical
        "synthetic_lab" -> R.string.ps_risk_lab
        else -> R.string.ps_phase_unknown
    },
)

@Composable
fun categoryLabelRes(category: String): String = stringResource(
    when (category) {
        "Alkali Metal" -> R.string.ps_cat_alkali
        "Alkaline Earth Metal" -> R.string.ps_cat_alkaline_earth
        "Transition Metal" -> R.string.ps_cat_transition
        "Post-Transition Metal" -> R.string.ps_cat_post_transition
        "Metalloid" -> R.string.ps_cat_metalloid
        "Reactive Nonmetal" -> R.string.ps_cat_nonmetal
        "Halogen" -> R.string.ps_cat_halogen
        "Noble Gas" -> R.string.ps_cat_noble_gas
        "Lanthanide" -> R.string.ps_cat_lanthanide
        "Actinide" -> R.string.ps_cat_actinide
        else -> R.string.ps_phase_unknown
    },
)
