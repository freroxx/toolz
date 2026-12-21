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

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class PeriodicTableRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    @Volatile
    private var cachedDataset: PeriodicDataset? = null

    suspend fun loadDataset(forceReload: Boolean = false): Result<PeriodicDataset> {
        if (!forceReload) {
            cachedDataset?.let { return Result.success(it) }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = json.decodeFromString<PeriodicDataset>(raw)
                cachedDataset = parsed
                parsed
            }
        }
    }

    companion object {
        const val ASSET_NAME = "elements.json"
        const val STP_KELVIN = 298.15
        const val ZERO_CELSIUS_K = 273.15

        /**
         * Determines the phase of [element] at [tempKelvin].
         * Falls back to STP classification when thermal data are unknown near STP.
         */
        fun phaseAtTemperature(element: ChemicalElement, tempKelvin: Double): ElementPhase {
            val mp = element.meltingPointK
            val bp = element.boilingPointK
            return when {
                // Sublimation at 1 atm (such as arsenic: triple point 1090 K > sublimation 887 K)
                mp != null && bp != null && bp < mp -> {
                    if (tempKelvin < bp) ElementPhase.SOLID else ElementPhase.GAS
                }
                mp != null && bp != null -> {
                    when {
                        tempKelvin < mp -> ElementPhase.SOLID
                        tempKelvin < bp -> ElementPhase.LIQUID
                        else -> ElementPhase.GAS
                    }
                }
                // Melting point only: solid below it. Above it the phase is
                // liquid only when the melting point is measured; predicted
                // melting points (superheavy elements) stay Unknown above,
                // since no boiling point bounds a liquid range.
                mp != null -> when {
                    tempKelvin < mp -> ElementPhase.SOLID
                    element.isThermalPredicted -> ElementPhase.UNKNOWN
                    else -> ElementPhase.LIQUID
                }
                // Boiling point only: gas above it, Unknown below (the
                // melting point is not known, so solid/liquid is a guess).
                bp != null -> if (tempKelvin >= bp) ElementPhase.GAS else ElementPhase.UNKNOWN
                abs(tempKelvin - STP_KELVIN) <= 2.0 -> when (element.phaseStp.lowercase(Locale.US)) {
                    "solid" -> ElementPhase.SOLID
                    "liquid" -> ElementPhase.LIQUID
                    "gas" -> ElementPhase.GAS
                    else -> ElementPhase.UNKNOWN
                }
                else -> ElementPhase.UNKNOWN
            }
        }

        fun formatPhase(phase: ElementPhase): String = when (phase) {
            ElementPhase.SOLID -> "Solid"
            ElementPhase.LIQUID -> "Liquid"
            ElementPhase.GAS -> "Gas"
            ElementPhase.UNKNOWN -> "Unknown"
        }

        fun convertFromKelvin(kelvin: Double, unit: TempUnit): Double = when (unit) {
            TempUnit.KELVIN -> kelvin
            TempUnit.CELSIUS -> kelvin - ZERO_CELSIUS_K
            TempUnit.FAHRENHEIT -> (kelvin - ZERO_CELSIUS_K) * 9.0 / 5.0 + 32.0
        }

        fun formatTemperature(kelvin: Double?, unit: TempUnit, predicted: Boolean = false): String {
            if (kelvin == null) return "Unknown"
            val converted = convertFromKelvin(kelvin, unit)
            val suffix = if (predicted) " (est.)" else ""
            return String.format(Locale.US, "%.1f %s%s", converted, unit.symbol, suffix)
        }

        fun formatWeight(element: ChemicalElement, mode: MassDisplayMode): String = when (mode) {
            MassDisplayMode.STANDARD_CIAAW -> element.standardAtomicWeightDisplay
            MassDisplayMode.SIMPLIFIED_2DP -> {
                if (element.weightNotation == "radioactive_longest") {
                    "[${element.atomicMassValue.toInt()}]"
                } else {
                    String.format(Locale.US, "%.2f", element.atomicMassValue)
                }
            }
        }

        fun formatPpm(ppm: Double?): String {
            if (ppm == null) return "Unknown"
            return when {
                ppm == 0.0 -> "Negligible"
                ppm >= 10000.0 -> String.format(Locale.US, "%.2f%%", ppm / 10000.0)
                ppm >= 10.0 -> String.format(Locale.US, "%.1f ppm", ppm)
                ppm >= 0.01 -> String.format(Locale.US, "%.3f ppm", ppm)
                else -> String.format(Locale.US, "%.2e ppm", ppm)
            }
        }

        fun formatScientific(value: Double?, unit: String): String {
            if (value == null) return "Unknown"
            return if (abs(value) >= 1e5 || (value != 0.0 && abs(value) < 1e-3)) {
                String.format(Locale.US, "%.2e %s", value, unit)
            } else {
                String.format(Locale.US, "%.3g %s", value, unit)
            }
        }

        fun formatSupplyRisk(risk: String): String = when (risk) {
            "low" -> "Low"
            "moderate" -> "Moderate"
            "elevated" -> "Elevated"
            "critical" -> "Critical"
            "synthetic_lab" -> "Lab-only (synthetic)"
            else -> "Unknown"
        }

        fun formatOccurrence(occurrence: String): String = when (occurrence) {
            "primordial" -> "Primordial (natural)"
            "decay" -> "Trace decay product"
            "synthetic" -> "Synthetic"
            else -> "Unknown"
        }

        private val NON_METAL_CATEGORIES = setOf("Reactive Nonmetal", "Halogen", "Noble Gas")
        private val METALLOID_CATEGORY = "Metalloid"

        /**
         * Estimates typical bonding character between [a] and [b].
         * Checks element classes before falling back to Pauling Δχ thresholds so
         * metal pairs are never mislabeled covalent and noble gases reflect STP inertness.
         */
        fun classifyBonding(a: ChemicalElement, b: ChemicalElement): Triple<String, String, Double?> {
            val chiA = a.electronegativityPauling
            val chiB = b.electronegativityPauling
            val delta = if (chiA != null && chiB != null) abs(chiA - chiB) else null

            val isNobleA = a.category == "Noble Gas"
            val isNobleB = b.category == "Noble Gas"
            if (isNobleA || isNobleB) {
                return if (a.atomicNumber == b.atomicNumber) {
                    Triple(
                        "Weak dispersion (monatomic)",
                        "Noble gases rarely form chemical bonds at STP. Only heavier species (Kr, Xe) form limited compounds with strong oxidizers like fluorine.",
                        delta,
                    )
                } else {
                    Triple(
                        "Typically non-bonding at STP",
                        "Closed valence shells resist normal bonding. Exceptions exist under extreme conditions (such as XeF2, XeF4, and KrF2).",
                        delta,
                    )
                }
            }

            val isMetalA = a.category !in NON_METAL_CATEGORIES && a.category != METALLOID_CATEGORY
            val isMetalB = b.category !in NON_METAL_CATEGORIES && b.category != METALLOID_CATEGORY
            if (isMetalA && isMetalB) {
                return Triple(
                    "Metallic / alloy bonding",
                    "Both elements are metals, so valence electrons delocalize across a shared lattice even when Δχ is small. Bonding is a spectrum across metallic, covalent, and ionic extremes.",
                    delta,
                )
            }

            if (delta == null) {
                return Triple(
                    "Undetermined",
                    "Pauling electronegativity is not measured for one or both elements, often because they are short-lived or noble.",
                    null,
                )
            }

            val (label, note) = formatBondType(delta)
            return Triple(
                label,
                "$note Bonding is a spectrum, not a sharp cutoff.",
                delta,
            )
        }

        fun formatBondType(deltaChi: Double): Pair<String, String> = when {
            deltaChi < 0.4 -> "Nonpolar covalent" to "Electrons are shared nearly equally between both atoms."
            deltaChi < 1.7 -> "Polar covalent" to "Shared electrons pull noticeably closer to the more electronegative atom."
            else -> "Predominantly ionic" to "Electron transfer dominates, forming positively and negatively charged ions."
        }

        fun trendValue(element: ChemicalElement, property: TrendProperty): Double? = when (property) {
            TrendProperty.ATOMIC_RADIUS -> element.atomicRadiusPm?.toDouble()
            TrendProperty.ELECTRONEGATIVITY -> element.electronegativityPauling
            TrendProperty.IONIZATION_ENERGY -> element.ionizationEnergiesKjMol.firstOrNull()
            TrendProperty.ELECTRON_AFFINITY -> element.electronAffinityKjMol
            TrendProperty.MELTING_POINT -> element.meltingPointK
            TrendProperty.BOILING_POINT -> element.boilingPointK
            TrendProperty.DENSITY -> element.densityGcm3
            TrendProperty.ATOMIC_MASS -> element.atomicMassValue
        }

        fun tileMetricText(
            element: ChemicalElement,
            metric: TileMetric,
            massMode: MassDisplayMode,
            tempUnit: TempUnit,
            currentTempK: Double,
        ): String = when (metric) {
            TileMetric.NAME -> element.name
            TileMetric.ATOMIC_MASS -> formatWeight(element, massMode)
            TileMetric.ELECTRONEGATIVITY -> element.electronegativityPauling?.let {
                String.format(Locale.US, "%.2f", it)
            } ?: "N/A"
            TileMetric.MELTING_POINT -> element.meltingPointK?.let {
                val v = convertFromKelvin(it, tempUnit)
                String.format(Locale.US, "%.0f%s", v, tempUnit.symbol)
            } ?: "N/A"
            TileMetric.PHASE -> formatPhase(phaseAtTemperature(element, currentTempK))
        }
    }
}
