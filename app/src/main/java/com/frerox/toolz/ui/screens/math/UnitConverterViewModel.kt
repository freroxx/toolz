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

/** A single "from -> to" pair the user used or starred, with the values it was used with. */
data class ConversionHistoryEntry(
    val type: ConversionType,
    val fromUnit: String,
    val toUnit: String,
    val inputValue: String = "",
    val outputValue: String = ""
)

/** One row of the "every unit in this category" list. Null text means no displayable value. */
data class ConvertedUnit(
    val name: String,
    val symbol: String,
    val valueText: String?,
    val isPinned: Boolean = false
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
    val inputError: Boolean = false,
    val outputError: Boolean = false,
    val hasValidValue: Boolean = false,
    val hasUndefinedResult: Boolean = false,
    val editingOutput: Boolean = false,
    val allResults: List<ConvertedUnit> = emptyList(),
    val favorites: Map<ConversionType, List<ConversionHistoryEntry>> = emptyMap(),
    val precision: ConversionPrecision = ConversionPrecision.AUTO,
    val allUnitsQuery: String = "",
    val recentCategories: List<ConversionType> = listOf(ConversionType.LENGTH)
)

@HiltViewModel
class UnitConverterViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(UnitConverterState())
    val uiState: StateFlow<UnitConverterState> = _uiState.asStateFlow()

    init {
        val def = UnitCatalog.category(ConversionType.LENGTH)
        _uiState.update {
            computeAfterEdit(
                it.copy(
                    availableUnits = def.units.map { unit -> unit.name },
                    fromUnit = def.defaultFrom,
                    toUnit = def.defaultTo
                ),
                fromInput = true
            )
        }
    }

    /** Unit names for [type]. Saved automation actions match against this list. */
    fun unitsFor(type: ConversionType): List<String> =
        UnitCatalog.units(type).map { it.name }

    fun onTypeChange(type: ConversionType) {
        val def = UnitCatalog.category(type)
        _uiState.update { state ->
            val anchor = if (state.editingOutput) state.outputValue else state.inputValue
            val recent = (listOf(type) + state.recentCategories.filterNot { it == type }).take(8)
            val computed = computeAfterEdit(
                state.copy(
                    type = type,
                    availableUnits = orderedNames(type, state.pinnedUnits[type].orEmpty()),
                    fromUnit = def.defaultFrom,
                    toUnit = def.defaultTo,
                    inputValue = anchor,
                    isApproximate = def.approximate,
                    allUnitsQuery = "",
                    recentCategories = recent
                ),
                fromInput = true
            )
            withHistory(computed)
        }
    }

    fun onInputValueChange(value: String) {
        _uiState.update { computeAfterEdit(it.copy(inputValue = sanitizeNumericInput(value)), fromInput = true) }
    }

    /** Editing the result field converts back, so both fields stay usable. */
    fun onOutputValueChange(value: String) {
        _uiState.update { computeAfterEdit(it.copy(outputValue = sanitizeNumericInput(value)), fromInput = false) }
    }

    fun onFromUnitChange(unit: String) {
        if (unit !in unitsFor(_uiState.value.type)) return
        _uiState.update { state ->
            withHistory(computeAfterEdit(state.copy(fromUnit = unit), fromInput = !state.editingOutput))
        }
    }

    fun onToUnitChange(unit: String) {
        if (unit !in unitsFor(_uiState.value.type)) return
        _uiState.update { state ->
            withHistory(computeAfterEdit(state.copy(toUnit = unit), fromInput = !state.editingOutput))
        }
    }

    fun swapUnits() {
        _uiState.update { state ->
            val anchor = if (state.editingOutput) state.outputValue else state.inputValue
            val carriedInput = if (anchor.toDoubleOrNull()?.isFinite() == true) anchor else state.inputValue
            withHistory(
                computeAfterEdit(
                    state.copy(fromUnit = state.toUnit, toUnit = state.fromUnit, inputValue = carriedInput),
                    fromInput = true
                )
            )
        }
    }

    /** Plus and minus buttons next to the value field. */
    fun nudgeInput(direction: Int) {
        val current = _uiState.value.inputValue.toDoubleOrNull() ?: 0.0
        val next = current + nudgeStep(current) * direction.coerceIn(-1, 1)
        onInputValueChange(formatConversionValue(next))
    }

    fun toggleSign() {
        val s = _uiState.value
        val raw = if (s.editingOutput) s.outputValue else s.inputValue
        val toggled = when {
            raw.isEmpty() -> "-"
            raw == "-" -> ""
            raw.startsWith("-") -> raw.drop(1)
            else -> "-$raw"
        }
        if (s.editingOutput) onOutputValueChange(toggled) else onInputValueChange(toggled)
    }

    fun applyQuickPreset(value: String) {
        onInputValueChange(value)
    }

    fun onPrecisionChange(precision: ConversionPrecision) {
        _uiState.update { state ->
            computeAfterEdit(state.copy(precision = precision), fromInput = !state.editingOutput)
        }
    }

    fun onAllUnitsQueryChange(query: String) {
        _uiState.update { state ->
            computeAfterEdit(state.copy(allUnitsQuery = query), fromInput = !state.editingOutput)
        }
    }

    fun togglePinned(type: ConversionType, unit: String) {
        _uiState.update { state ->
            val current = state.pinnedUnits[type].orEmpty()
            val updated = if (unit in current) current - unit else current + unit
            val nextState = state.copy(
                pinnedUnits = state.pinnedUnits + (type to updated),
                availableUnits = orderedNames(type, updated)
            )
            computeAfterEdit(nextState, fromInput = !nextState.editingOutput)
        }
    }

    fun toggleFavorite() {
        val s = _uiState.value
        val entry = entryFrom(s)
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

    fun removeFavorite(entry: ConversionHistoryEntry) {
        _uiState.update { state ->
            val current = state.favorites[entry.type].orEmpty()
            val updated = current.filterNot { it.fromUnit == entry.fromUnit && it.toUnit == entry.toUnit }
            state.copy(favorites = state.favorites + (entry.type to updated))
        }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList()) }
    }

    fun isCurrentFavorite(): Boolean {
        val s = _uiState.value
        return s.favorites[s.type].orEmpty().any { it.fromUnit == s.fromUnit && it.toUnit == s.toUnit }
    }

    fun applyHistory(entry: ConversionHistoryEntry) {
        _uiState.update { state ->
            val restoredInput = sanitizeNumericInput(entry.inputValue).ifBlank { state.inputValue }
            val recent = (listOf(entry.type) + state.recentCategories.filterNot { it == entry.type }).take(8)
            computeAfterEdit(
                state.copy(
                    type = entry.type,
                    availableUnits = orderedNames(entry.type, state.pinnedUnits[entry.type].orEmpty()),
                    fromUnit = entry.fromUnit,
                    toUnit = entry.toUnit,
                    inputValue = restoredInput,
                    isApproximate = UnitCatalog.category(entry.type).approximate,
                    allUnitsQuery = "",
                    recentCategories = recent
                ),
                fromInput = true
            )
        }
    }

    private fun orderedNames(type: ConversionType, pinned: Set<String>): List<String> {
        val base = unitsFor(type)
        if (pinned.isEmpty()) return base
        return base.sortedBy { if (it in pinned) 0 else 1 }
    }

    private fun entryFrom(s: UnitConverterState): ConversionHistoryEntry =
        ConversionHistoryEntry(s.type, s.fromUnit, s.toUnit, s.inputValue, s.outputValue)

    private fun withHistory(state: UnitConverterState): UnitConverterState {
        val input = state.inputValue.toDoubleOrNull()
        val output = state.outputValue.toDoubleOrNull()
        if (input == null || output == null || !input.isFinite() || !output.isFinite()) return state
        val entry = entryFrom(state)
        val withoutDupe = state.history.filterNot { h ->
            h.type == entry.type && h.fromUnit == entry.fromUnit && h.toUnit == entry.toUnit
        }
        return state.copy(history = (listOf(entry) + withoutDupe).take(12))
    }

    /**
     * Pure recomputation after an edit. [fromInput] says which field the user
     * just edited, so the field under the cursor is never rewritten while
     * typing. Produces the opposite field text, per-field error flags, the
     * undefined flag for non-finite results, and every all-units row.
     */
    private fun computeAfterEdit(state: UnitConverterState, fromInput: Boolean): UnitConverterState {
        val editedRaw = if (fromInput) state.inputValue else state.outputValue
        val edited = editedRaw.toDoubleOrNull()
        val parseFailed = editedRaw.isNotBlank() && edited == null && !isIncompleteNumberPrefix(editedRaw)

        val canonicalFromValue: Double? = if (fromInput) {
            edited?.takeIf { it.isFinite() }
        } else {
            edited?.let { UnitCatalog.convert(state.type, it, state.toUnit, state.fromUnit) }?.takeIf { it.isFinite() }
        }

        val mainTarget: Double? = edited?.let {
            if (fromInput) UnitCatalog.convert(state.type, it, state.fromUnit, state.toUnit)
            else UnitCatalog.convert(state.type, it, state.toUnit, state.fromUnit)
        }
        val undefined = edited != null && mainTarget != null && !mainTarget.isFinite()

        val pinned = state.pinnedUnits[state.type].orEmpty()
        val matchingUnits = if (state.allUnitsQuery.isBlank()) {
            UnitCatalog.units(state.type)
        } else {
            UnitCatalog.search(state.type, state.allUnitsQuery)
        }
        val orderedUnits = if (pinned.isEmpty()) matchingUnits else matchingUnits.sortedBy { if (it.name in pinned) 0 else 1 }

        val rows = orderedUnits.map { def ->
            val converted = canonicalFromValue?.let {
                UnitCatalog.convert(state.type, it, state.fromUnit, def.name)
            }?.takeIf { it.isFinite() }
            ConvertedUnit(
                name = def.name,
                symbol = def.symbol,
                valueText = converted?.let { formatConversionValue(it, state.precision) },
                isPinned = def.name in pinned
            )
        }

        val outputText: String
        val inputText: String
        if (fromInput) {
            inputText = state.inputValue
            outputText = mainTarget?.let { formatConversionValue(it, state.precision) } ?: ""
        } else {
            outputText = state.outputValue
            inputText = canonicalFromValue?.let { formatConversionValue(it, state.precision) } ?: ""
        }

        return state.copy(
            inputValue = inputText,
            outputValue = outputText,
            inputError = fromInput && parseFailed,
            outputError = !fromInput && parseFailed,
            hasValidValue = canonicalFromValue != null,
            hasUndefinedResult = undefined,
            editingOutput = !fromInput,
            formulaHint = formulaHint(state.type, state.fromUnit, state.toUnit, state.precision),
            allResults = rows
        )
    }

    private fun isIncompleteNumberPrefix(raw: String): Boolean {
        if (raw.isEmpty()) return false
        val mantissa = raw.substringBefore('e')
        if (mantissa == "-" || mantissa == "." || mantissa == "-." || mantissa.isEmpty()) return true
        val exponent = if ('e' in raw) raw.substringAfter('e') else return false
        return exponent.isEmpty() || exponent == "-" || exponent == "+"
    }

    private fun formulaHint(
        type: ConversionType,
        from: String,
        to: String,
        precision: ConversionPrecision
    ): String {
        if (from == to) return ""
        val def = UnitCatalog.category(type)
        return when (def.kind) {
            ConversionKind.TEMPERATURE -> when {
                from == "Celsius" && to == "Fahrenheit" -> "(°C × 9/5) + 32"
                from == "Fahrenheit" && to == "Celsius" -> "(°F − 32) × 5/9"
                from == "Celsius" && to == "Kelvin" -> "°C + 273.15"
                from == "Kelvin" && to == "Celsius" -> "K − 273.15"
                from == "Fahrenheit" && to == "Kelvin" -> "(°F − 32) × 5/9 + 273.15"
                from == "Kelvin" && to == "Fahrenheit" -> "(K − 273.15) × 9/5 + 32"
                from == "Celsius" && to == "Rankine" -> "°C × 9/5 + 491.67"
                from == "Rankine" && to == "Celsius" -> "(°R − 491.67) × 5/9"
                from == "Celsius" && to == "Reaumur" -> "°C × 4/5"
                from == "Reaumur" && to == "Celsius" -> "°Ré × 5/4"
                else -> ""
            }
            ConversionKind.FUEL_ECONOMY -> ""
            ConversionKind.LINEAR -> {
                val multiplier = UnitCatalog.multiplier(type, from, to) ?: return ""
                val fromSym = UnitCatalog.unit(type, from)?.symbol ?: from
                val toSym = UnitCatalog.unit(type, to)?.symbol ?: to
                "1 $fromSym = ${formatConversionValue(multiplier, precision)} $toSym"
            }
        }
    }
}
