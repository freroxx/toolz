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

package com.frerox.toolz.data.periodic

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlin.math.pow

@Immutable
@Serializable
data class PeriodicDataset(
    val sourceVersion: String,
    val lastUpdated: String,
    val group3Note: String,
    val elements: List<ChemicalElement>,
    val beyond118: List<Beyond118Element> = emptyList(),
)

@Immutable
@Serializable
data class ChemicalElement(
    val atomicNumber: Int,
    val symbol: String,
    val name: String,
    val latinName: String? = null,
    val casNumber: String,
    val period: Int,
    val group: Int? = null,
    val block: String,
    val category: String,
    val series: String,
    val gridRow: Int,
    val gridCol: Int,
    val standardAtomicWeightDisplay: String,
    val atomicMassValue: Double,
    val weightNotation: String,
    val weightIntervalMin: Double? = null,
    val weightIntervalMax: Double? = null,
    val weightNotes: String = "",
    val radioactive: Boolean = false,
    val halfLifeDisplay: String? = null,
    val keyIsotopes: List<IsotopeEntry> = emptyList(),
    val shells: List<Int>,
    val electronConfig: String,
    val electronConfigFull: String,
    val valenceElectrons: Int,
    val oxidationStates: List<Int> = emptyList(),
    val commonOxidationStates: List<Int> = emptyList(),
    val electronegativityPauling: Double? = null,
    val electronAffinityKjMol: Double? = null,
    val ionizationEnergiesKjMol: List<Double> = emptyList(),
    val atomicRadiusPm: Int? = null,
    val covalentRadiusPm: Int? = null,
    val vanDerWaalsRadiusPm: Int? = null,
    val phaseStp: String,
    val isPhasePredicted: Boolean = false,
    val meltingPointK: Double? = null,
    val boilingPointK: Double? = null,
    val isThermalPredicted: Boolean = false,
    val densityGcm3: Double? = null,
    val molarHeatCapacityJ: Double? = null,
    val heatOfFusionKjMol: Double? = null,
    val heatOfVaporizationKjMol: Double? = null,
    val thermalConductivityWmK: Double? = null,
    val electricalResistivityOhmM: Double? = null,
    val crystalStructure: String? = null,
    val magneticOrdering: String? = null,
    val mohsHardness: Double? = null,
    val appearance: String,
    val spectralLinesNm: List<SpectralLine> = emptyList(),
    val abundanceUniversePpm: Double? = null,
    val abundanceCrustPpm: Double? = null,
    val abundanceOceanMgL: Double? = null,
    val abundanceHumanPct: Double? = null,
    val occurrence: String,
    val biologicalRole: String,
    val toxicityNote: String,
    val ghsPictograms: List<String> = emptyList(),
    val ghsSummary: String,
    val supplyRisk: String,
    val discoveryYear: Int? = null,
    val discoveryYearDisplay: String,
    val discoveredBy: String,
    val namedAfter: String,
    val etymology: String,
    val everydaySummary: String,
    val studentSummary: String,
    val everydayUses: List<String> = emptyList(),
    val commonCompounds: List<String> = emptyList(),
    val keyFact: String,
    val scienceNote: String,
    val safetyTip: String,
)

@Immutable
@Serializable
data class IsotopeEntry(
    val massNumber: Int,
    val label: String,
    val stable: Boolean,
    val abundanceOrHalfLife: String,
    val decayMode: String,
)

@Immutable
@Serializable
data class SpectralLine(
    val wavelengthNm: Int,
    val relativeIntensity: Float = 1f,
)

@Immutable
@Serializable
data class Beyond118Element(
    val atomicNumber: Int,
    val temporarySymbol: String,
    val temporaryName: String,
    val systematicNameMeaning: String,
    val expectedPeriod: Int,
    val expectedGroup: Int,
    val expectedBlock: String,
    val theoretical: Boolean = true,
    val status: String,
    val synthesisNotes: String,
    val predictedProperties: String,
)

enum class TableViewMode(val label: String) {
    INDEX("Index"),
    TABLE("Table"),
    TRENDS("Trends"),
}

enum class TableOverlayMode(val label: String) {
    CATEGORY("Category"),
    PHASE_AT_TEMP("Phase at T"),
    BLOCK("Block"),
    ELECTRONEGATIVITY("Electronegativity"),
    ATOMIC_RADIUS("Atomic radius"),
    IONIZATION_ENERGY("Ionization energy"),
    DENSITY("Density"),
    MELTING_POINT("Melting point"),
    DISCOVERY_ERA("Discovery era"),
    ABUNDANCE_CRUST("Crust abundance"),
    RADIOACTIVITY("Radioactivity"),
    SUPPLY_RISK("Supply risk"),
}

enum class TempUnit(val symbol: String, val label: String) {
    CELSIUS("°C", "Celsius (°C)"),
    KELVIN("K", "Kelvin (K)"),
    FAHRENHEIT("°F", "Fahrenheit (°F)"),
}

enum class AudienceDepth(val label: String) {
    EVERYDAY("Everyday"),
    STUDENT("Student"),
    RESEARCH("Research"),
}

enum class MassDisplayMode(val label: String) {
    STANDARD_CIAAW("Standard IUPAC"),
    SIMPLIFIED_2DP("Simplified (2 decimals)"),
}

enum class TileMetric(val label: String) {
    NAME("Name"),
    ATOMIC_MASS("Mass"),
    ELECTRONEGATIVITY("EN"),
    MELTING_POINT("Melt"),
    PHASE("Phase"),
}

enum class ElementSortOption(val label: String) {
    ATOMIC_NUMBER("Atomic number"),
    NAME("Name"),
    ATOMIC_MASS("Atomic mass"),
    ELECTRONEGATIVITY("Electronegativity"),
    ATOMIC_RADIUS("Atomic radius"),
    IONIZATION_ENERGY("Ionization energy"),
    DENSITY("Density"),
    MELTING_POINT("Melting point"),
    BOILING_POINT("Boiling point"),
    DISCOVERY_YEAR("Discovery year"),
}

enum class TrendProperty(
    val label: String,
    val unit: String,
    val question: String,
    val explanation: String,
    val supportsLog: Boolean = false,
) {
    ATOMIC_RADIUS(
        label = "Atomic radius",
        unit = "pm",
        question = "How does atomic radius shift across elements?",
        explanation = "Radius shrinks left to right as nuclear charge pulls electrons closer, and expands down each group as new shells are added.",
    ),
    ELECTRONEGATIVITY(
        label = "Electronegativity",
        unit = "Pauling",
        question = "Which elements pull bonding electrons most strongly?",
        explanation = "Electronegativity climbs toward fluorine because small atoms with high effective nuclear charge attract shared electrons tightly.",
    ),
    IONIZATION_ENERGY(
        label = "1st ionization energy",
        unit = "kJ/mol",
        question = "How much energy removes the outermost electron?",
        explanation = "Filled shells create sharp peaks at noble gases, while alkali metals drop to low values with a single loosely held outer electron.",
    ),
    ELECTRON_AFFINITY(
        label = "Electron affinity",
        unit = "kJ/mol",
        question = "How strongly do neutral atoms gain an extra electron?",
        explanation = "Halogens release the most energy when gaining an electron because adding one completes a stable noble-gas shell.",
    ),
    MELTING_POINT(
        label = "Melting point",
        unit = "K",
        question = "Where do melting points peak across the table?",
        explanation = "Carbon and mid d-block metals such as tungsten peak highest due to dense covalent networks or strong metallic d-bonding.",
        supportsLog = true,
    ),
    BOILING_POINT(
        label = "Boiling point",
        unit = "K",
        question = "How do boiling points vary across groups and periods?",
        explanation = "Boiling points follow cohesive bonding strength, with noble gases lowest and refractory transition metals highest.",
        supportsLog = true,
    ),
    DENSITY(
        label = "Density",
        unit = "g/cm³",
        question = "Which elements pack the most mass into a cubic centimeter?",
        explanation = "Osmium and iridium top measured density near 22.6 g/cm³ because lanthanide contraction packs heavy nuclei tightly.",
        supportsLog = true,
    ),
    ATOMIC_MASS(
        label = "Standard mass",
        unit = "u",
        question = "How does atomic mass scale with atomic number?",
        explanation = "Mass rises faster than atomic number because heavier nuclei require an increasing ratio of neutrons to balance proton repulsion.",
    ),
}

enum class ElementPhase {
    SOLID,
    LIQUID,
    GAS,
    UNKNOWN,
}

@Immutable
sealed interface PeriodicSheetRoute {
    data class Detail(val atomicNumber: Int) : PeriodicSheetRoute
    data class Compare(val firstZ: Int, val secondZ: Int) : PeriodicSheetRoute
    data object ToolsHub : PeriodicSheetRoute
    data object MolarMass : PeriodicSheetRoute
    data object Quiz : PeriodicSheetRoute
    data object Legend : PeriodicSheetRoute
    data object Settings : PeriodicSheetRoute
    data object Filters : PeriodicSheetRoute
}

enum class ActiveSheet {
    NONE,
    COMPARE,
    MOLAR_MASS,
    QUIZ,
    LEGEND,
    SETTINGS,
    FILTERS,
}

@Immutable
data class TileColors(
    val container: Color,
    val content: Color,
    val accent: Color,
    val border: Color,
)

/**
 * Semantic, WCAG AA contrast-verified color mapping for element data encoding.
 * UI chrome stays anchored to MaterialTheme.colorScheme; these tones appear
 * strictly inside element cells, legends, and chart series.
 */
object PeriodicElementPalette {
    val ALL_CATEGORIES = listOf(
        "Alkali Metal",
        "Alkaline Earth Metal",
        "Transition Metal",
        "Post-Transition Metal",
        "Metalloid",
        "Reactive Nonmetal",
        "Halogen",
        "Noble Gas",
        "Lanthanide",
        "Actinide",
    )

    val ALL_BLOCKS = listOf("s", "p", "d", "f")

    fun categoryAccent(category: String, isDark: Boolean): Color = if (isDark) {
        when (category) {
            "Alkali Metal" -> Color(0xFFFF8A78)
            "Alkaline Earth Metal" -> Color(0xFFFFBA6B)
            "Transition Metal" -> Color(0xFF8AB4F8)
            "Post-Transition Metal" -> Color(0xFF9EC0CF)
            "Metalloid" -> Color(0xFFD7A88C)
            "Reactive Nonmetal" -> Color(0xFF7FD99B)
            "Halogen" -> Color(0xFF6DD8CE)
            "Noble Gas" -> Color(0xFFCFA0FF)
            "Lanthanide" -> Color(0xFFE5B293)
            "Actinide" -> Color(0xFFFF8BB6)
            else -> Color(0xFFB5C0CA)
        }
    } else {
        when (category) {
            "Alkali Metal" -> Color(0xFFB3261E)
            "Alkaline Earth Metal" -> Color(0xFFA25200)
            "Transition Metal" -> Color(0xFF1F54B0)
            "Post-Transition Metal" -> Color(0xFF3A5A6B)
            "Metalloid" -> Color(0xFF6E472D)
            "Reactive Nonmetal" -> Color(0xFF1D6B39)
            "Halogen" -> Color(0xFF006B65)
            "Noble Gas" -> Color(0xFF6B3FA0)
            "Lanthanide" -> Color(0xFF7B4A2E)
            "Actinide" -> Color(0xFFA3245B)
            else -> Color(0xFF455A64)
        }
    }

    fun categoryTileColors(category: String, isDark: Boolean): TileColors {
        val accent = categoryAccent(category, isDark)
        val container = if (isDark) {
            blend(Color(0xFF1C1715), accent, 0.16f)
        } else {
            blend(Color(0xFFFEFCFB), accent, 0.11f)
        }
        val content = readableOn(container, preferred = accent, toward = if (isDark) Color.White else Color.Black)
        return TileColors(
            container = container,
            content = content,
            accent = content,
            border = accent.copy(alpha = if (isDark) 0.42f else 0.30f),
        )
    }

    fun blockTileColors(block: String, isDark: Boolean): TileColors {
        val accent = if (isDark) {
            when (block) {
                "s" -> Color(0xFFFFB785)
                "p" -> Color(0xFF87D5CD)
                "d" -> Color(0xFFA9C8FF)
                "f" -> Color(0xFFE5B293)
                else -> Color(0xFFB5C0CA)
            }
        } else {
            when (block) {
                "s" -> Color(0xFFB24A0B)
                "p" -> Color(0xFF006963)
                "d" -> Color(0xFF1F56B0)
                "f" -> Color(0xFF7A4929)
                else -> Color(0xFF455A64)
            }
        }
        val container = if (isDark) blend(Color(0xFF1C1715), accent, 0.18f) else blend(Color(0xFFFEFCFB), accent, 0.13f)
        val content = readableOn(container, preferred = accent, toward = if (isDark) Color.White else Color.Black)
        return TileColors(container, content, content, accent.copy(alpha = 0.38f))
    }

    fun phaseTileColors(phase: ElementPhase, isDark: Boolean): TileColors {
        val accent = if (isDark) {
            when (phase) {
                ElementPhase.SOLID -> Color(0xFFB9C6D2)
                ElementPhase.LIQUID -> Color(0xFF7DC3FF)
                ElementPhase.GAS -> Color(0xFFFFBE82)
                ElementPhase.UNKNOWN -> Color(0xFF9C938E)
            }
        } else {
            when (phase) {
                ElementPhase.SOLID -> Color(0xFF394D5D)
                ElementPhase.LIQUID -> Color(0xFF0F5FA8)
                ElementPhase.GAS -> Color(0xFFA84C00)
                ElementPhase.UNKNOWN -> Color(0xFF5D5652)
            }
        }
        val container = if (isDark) blend(Color(0xFF1A1614), accent, 0.22f) else blend(Color(0xFFFEFCFB), accent, 0.14f)
        val content = readableOn(container, preferred = accent, toward = if (isDark) Color.White else Color.Black)
        return TileColors(container, content, content, accent.copy(alpha = 0.42f))
    }

    /**
     * Single-hue sequential ramp anchored to Toolz's ocean and citrus accents.
     * Avoids rainbow gradients while maintaining 4.5:1 label readability at all steps.
     */
    fun sequentialTileColors(normalized: Float?, isDark: Boolean, warmRamp: Boolean = false): TileColors {
        if (normalized == null || normalized.isNaN()) {
            val neutral = if (isDark) Color(0xFF26201E) else Color(0xFFECE7E3)
            val ink = if (isDark) Color(0xFFC8BFB8) else Color(0xFF4F4843)
            return TileColors(neutral, ink, ink, ink.copy(alpha = 0.2f))
        }
        val t = normalized.coerceIn(0f, 1f)
        val container = if (isDark) {
            if (warmRamp) blend(Color(0xFF241D1A), Color(0xFFCC5A17), 0.15f + 0.70f * t)
            else blend(Color(0xFF1A1F21), Color(0xFF0C7E78), 0.15f + 0.72f * t)
        } else {
            if (warmRamp) blend(Color(0xFFFBF5F1), Color(0xFFCC5A17), 0.08f + 0.72f * t)
            else blend(Color(0xFFF2F9F8), Color(0xFF0C7E78), 0.08f + 0.74f * t)
        }
        val ink = if (contrastRatio(container, Color.White) >= contrastRatio(container, Color(0xFF181412))) {
            Color.White
        } else {
            Color(0xFF181412)
        }
        return TileColors(
            container = container,
            content = ink,
            accent = ink,
            border = ink.copy(alpha = 0.24f),
        )
    }

    fun radioactivityTileColors(radioactive: Boolean, isDark: Boolean): TileColors {
        val accent = if (radioactive) {
            if (isDark) Color(0xFFFFB74D) else Color(0xFF9C4D00)
        } else {
            if (isDark) Color(0xFF87D5CD) else Color(0xFF0A6661)
        }
        val container = if (isDark) blend(Color(0xFF1B1715), accent, if (radioactive) 0.24f else 0.12f)
        else blend(Color(0xFFFEFCFB), accent, if (radioactive) 0.16f else 0.08f)
        val content = readableOn(container, preferred = accent, toward = if (isDark) Color.White else Color.Black)
        return TileColors(container, content, content, accent.copy(alpha = 0.42f))
    }

    fun supplyRiskTileColors(risk: String, isDark: Boolean): TileColors {
        val accent = if (isDark) {
            when (risk) {
                "low" -> Color(0xFF7FD99B)
                "moderate" -> Color(0xFF8AB4F8)
                "elevated" -> Color(0xFFFFCC75)
                "critical" -> Color(0xFFFF8A78)
                "synthetic_lab" -> Color(0xFFC9B6FF)
                else -> Color(0xFFB5C0CA)
            }
        } else {
            when (risk) {
                "low" -> Color(0xFF1D6B39)
                "moderate" -> Color(0xFF1F54B0)
                "elevated" -> Color(0xFF8D5500)
                "critical" -> Color(0xFFB3261E)
                "synthetic_lab" -> Color(0xFF5C3E9B)
                else -> Color(0xFF455A64)
            }
        }
        val container = if (isDark) blend(Color(0xFF1A1614), accent, 0.20f) else blend(Color(0xFFFEFCFB), accent, 0.13f)
        val content = readableOn(container, preferred = accent, toward = if (isDark) Color.White else Color.Black)
        return TileColors(container, content, content, accent.copy(alpha = 0.36f))
    }

    fun discoveryEraTileColors(year: Int?, isDark: Boolean): TileColors {
        val t = when {
            year == null || year < 0 -> 0.0f
            year < 1700 -> 0.18f
            year < 1800 -> 0.36f
            year < 1900 -> 0.56f
            year < 1950 -> 0.78f
            else -> 1.0f
        }
        return sequentialTileColors(t, isDark, warmRamp = true)
    }

    fun wavelengthToColor(wavelengthNm: Int): Color {
        val w = wavelengthNm.toDouble().coerceIn(380.0, 740.0)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        when {
            w < 440 -> { r = -(w - 440) / 60; b = 1.0 }
            w < 490 -> { g = (w - 440) / 50; b = 1.0 }
            w < 510 -> { g = 1.0; b = -(w - 510) / 20 }
            w < 580 -> { r = (w - 510) / 70; g = 1.0 }
            w < 645 -> { r = 1.0; g = -(w - 645) / 65 }
            else -> { r = 1.0 }
        }
        val factor = when {
            w < 420 -> 0.3 + 0.7 * (w - 380) / 40
            w > 700 -> 0.3 + 0.7 * (740 - w) / 40
            else -> 1.0
        }
        val gamma = 0.8
        fun adj(c: Double): Float = if (c <= 0.0) 0f else (c * factor).pow(gamma).toFloat().coerceIn(0f, 1f)
        return Color(red = adj(r), green = adj(g), blue = adj(b), alpha = 1f)
    }

    fun relativeLuminance(color: Color): Float {
        fun lin(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * lin(color.red) + 0.7152f * lin(color.green) + 0.0722f * lin(color.blue)
    }

    fun contrastRatio(a: Color, b: Color): Float {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }

    private fun blend(base: Color, overlay: Color, fraction: Float): Color {
        val f = fraction.coerceIn(0f, 1f)
        return Color(
            red = base.red + (overlay.red - base.red) * f,
            green = base.green + (overlay.green - base.green) * f,
            blue = base.blue + (overlay.blue - base.blue) * f,
            alpha = 1f,
        )
    }

    private fun readableOn(background: Color, preferred: Color, toward: Color): Color {
        if (contrastRatio(background, preferred) >= 4.5f) return preferred
        for (i in 1..20) {
            val candidate = blend(preferred, toward, i / 20f)
            if (contrastRatio(background, candidate) >= 4.5f) return candidate
        }
        return toward
    }
}
