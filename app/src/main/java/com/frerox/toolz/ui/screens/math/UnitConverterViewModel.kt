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

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** A single "from -> to" pair the user used or starred. */
data class ConversionHistoryEntry(
    val type: ConversionType,
    val fromUnit: String,
    val toUnit: String
)

/** One row of the "every unit in this category" list. Null value means no valid input yet. */
data class ConvertedUnit(
    val name: String,
    val symbol: String,
    val value: Double?
)

data class UnitConverterState(
    val type: ConversionType = ConversionType.LENGTH,
    val inputValue: String = "1",
    val outputValue: String = "",
    val fromUnit: String = "Meter",
    val toUnit: String = "Kilometer",
    val availableUnits: List<String> = emptyList(),
    val pinnedUnits: Map<ConversionType, Set<String>> = emptyMap(),
    val history: List<ConversionHistoryEntry> = emptyList(),
    val formulaHint: String = "",
    val isApproximate: Boolean = false,
    val hasInputError: Boolean = false,
    val allResults: List<ConvertedUnit> = emptyList(),
    val favorites: Map<ConversionType, List<ConversionHistoryEntry>> = emptyMap()
)

@HiltViewModel
class UnitConverterViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(UnitConverterState())
    val uiState: StateFlow<UnitConverterState> = _uiState.asStateFlow()

    init {
        val def = UnitCatalog.category(ConversionType.LENGTH)
        _uiState.update {
            it.copy(
                availableUnits = def.units.map { unit -> unit.name },
                fromUnit = def.defaultFrom,
                toUnit = def.defaultTo
            )
        }
        recompute(fromInput = true)
    }

    /** Unit names for [type]. Saved automation actions match against this list. */
    fun unitsFor(type: ConversionType): List<String> =
        UnitCatalog.units(type).map { it.name }

    fun onTypeChange(type: ConversionType) {
        val def = UnitCatalog.category(type)
        _uiState.update {
            it.copy(
                type = type,
                availableUnits = orderedNames(type, it.pinnedUnits[type].orEmpty()),
                fromUnit = def.defaultFrom,
                toUnit = def.defaultTo,
                isApproximate = def.approximate
            )
        }
        recompute(fromInput = true)
        recordHistory()
    }

    fun onInputValueChange(value: String) {
        _uiState.update { it.copy(inputValue = sanitizeNumericInput(value)) }
        recompute(fromInput = true)
    }

    /** Editing the result field converts back, so both fields stay usable. */
    fun onOutputValueChange(value: String) {
        _uiState.update { it.copy(outputValue = sanitizeNumericInput(value)) }
        recompute(fromInput = false)
    }

    fun onFromUnitChange(unit: String) {
        if (unit !in unitsFor(_uiState.value.type)) return
        _uiState.update { it.copy(fromUnit = unit) }
        recompute(fromInput = true)
        recordHistory()
    }

    fun onToUnitChange(unit: String) {
        if (unit !in unitsFor(_uiState.value.type)) return
        _uiState.update { it.copy(toUnit = unit) }
        recompute(fromInput = true)
        recordHistory()
    }

    fun swapUnits() {
        _uiState.update { it.copy(fromUnit = it.toUnit, toUnit = it.fromUnit) }
        recompute(fromInput = true)
        recordHistory()
    }

    /** Plus and minus buttons next to the value field. */
    fun nudgeInput(direction: Int) {
        val current = _uiState.value.inputValue.toDoubleOrNull() ?: 0.0
        val next = current + nudgeStep(current) * direction.coerceIn(-1, 1)
        onInputValueChange(formatConversionValue(next))
    }

    fun togglePinned(type: ConversionType, unit: String) {
        _uiState.update { state ->
            val current = state.pinnedUnits[type].orEmpty()
            val updated = if (unit in current) current - unit else current + unit
            state.copy(
                pinnedUnits = state.pinnedUnits + (type to updated),
                availableUnits = if (state.type == type) orderedNames(type, updated) else state.availableUnits
            )
        }
    }

    fun toggleFavorite() {
        val s = _uiState.value
        val entry = ConversionHistoryEntry(s.type, s.fromUnit, s.toUnit)
        _uiState.update {
            val current = it.favorites[it.type].orEmpty()
            val exists = current.any { f -> f.fromUnit == entry.fromUnit && f.toUnit == entry.toUnit }
            val updated = if (exists) {
                current.filterNot { f -> f.fromUnit == entry.fromUnit && f.toUnit == entry.toUnit }
            } else {
                (listOf(entry) + current).take(12)
            }
            it.copy(favorites = it.favorites + (it.type to updated))
        }
    }

    fun isCurrentFavorite(): Boolean {
        val s = _uiState.value
        return s.favorites[s.type].orEmpty().any { it.fromUnit == s.fromUnit && it.toUnit == s.toUnit }
    }

    fun applyHistory(entry: ConversionHistoryEntry) {
        _uiState.update {
            it.copy(
                type = entry.type,
                availableUnits = orderedNames(entry.type, it.pinnedUnits[entry.type].orEmpty()),
                fromUnit = entry.fromUnit,
                toUnit = entry.toUnit,
                isApproximate = UnitCatalog.category(entry.type).approximate
            )
        }
        recompute(fromInput = true)
    }

    private fun orderedNames(type: ConversionType, pinned: Set<String>): List<String> {
        val base = unitsFor(type)
        if (pinned.isEmpty()) return base
        return base.sortedBy { if (it in pinned) 0 else 1 }
    }

    private fun recordHistory() {
        val s = _uiState.value
        val entry = ConversionHistoryEntry(s.type, s.fromUnit, s.toUnit)
        _uiState.update {
            val withoutDupe = it.history.filterNot { h ->
                h.type == entry.type && h.fromUnit == entry.fromUnit && h.toUnit == entry.toUnit
            }
            it.copy(history = (listOf(entry) + withoutDupe).take(8))
        }
    }

    /**
     * Recomputes the opposite field, the formula hint, and every row of the
     * all-units list. [fromInput] says which field the user just edited, so
     * the field under the cursor is never rewritten while typing.
     */
    private fun recompute(fromInput: Boolean) {
        val s = _uiState.value
        val editedRaw = if (fromInput) s.inputValue else s.outputValue
        val edited = editedRaw.toDoubleOrNull()
        val hasError = editedRaw.isNotBlank() && edited == null

        val canonicalFromValue: Double? = if (fromInput) {
            edited
        } else {
            edited?.let { UnitCatalog.convert(s.type, it, s.toUnit, s.fromUnit) }?.takeIf { it.isFinite() }
        }

        val rows = UnitCatalog.units(s.type).map { def ->
            val converted = canonicalFromValue?.let {
                UnitCatalog.convert(s.type, it, s.fromUnit, def.name)
            }?.takeIf { it.isFinite() }
            ConvertedUnit(name = def.name, symbol = def.symbol, value = converted)
        }

        val outputText: String
        val inputText: String
        if (fromInput) {
            inputText = s.inputValue
            outputText = edited?.let {
                UnitCatalog.convert(s.type, it, s.fromUnit, s.toUnit)
            }?.let { formatConversionValue(it) } ?: ""
        } else {
            outputText = s.outputValue
            inputText = canonicalFromValue?.let { formatConversionValue(it) } ?: ""
        }

        _uiState.update {
            it.copy(
                inputValue = inputText,
                outputValue = outputText,
                hasInputError = hasError,
                formulaHint = formulaHint(s.type, s.fromUnit, s.toUnit),
                allResults = rows
            )
        }
    }

    private fun formulaHint(type: ConversionType, from: String, to: String): String {
        if (from == to) return "Same unit"
        val def = UnitCatalog.category(type)
        return when (def.kind) {
            ConversionKind.TEMPERATURE -> when {
                from == "Celsius" && to == "Fahrenheit" -> "(C x 9/5) + 32"
                from == "Fahrenheit" && to == "Celsius" -> "(F - 32) x 5/9"
                from == "Celsius" && to == "Kelvin" -> "C + 273.15"
                from == "Kelvin" && to == "Celsius" -> "K - 273.15"
                from == "Fahrenheit" && to == "Kelvin" -> "(F - 32) x 5/9 + 273.15"
                from == "Kelvin" && to == "Fahrenheit" -> "(K - 273.15) x 9/5 + 32"
                from == "Celsius" && to == "Rankine" -> "C x 9/5 + 491.67"
                from == "Rankine" && to == "Celsius" -> "(R - 491.67) x 5/9"
                from == "Celsius" && to == "Reaumur" -> "C x 4/5"
                from == "Reaumur" && to == "Celsius" -> "Re x 5/4"
                else -> "Converted through Celsius"
            }
            ConversionKind.FUEL_ECONOMY -> "Distance per fuel and fuel per distance invert each other"
            ConversionKind.LINEAR -> {
                val multiplier = UnitCatalog.multiplier(type, from, to) ?: return ""
                "1 $from = ${formatConversionValue(multiplier)} $to"
            }
        }
    }
}
