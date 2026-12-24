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

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A single "from -> to" pair the user used or starred, with the values it was used with. */
data class ConversionHistoryEntry(
    val type: ConversionType,
    val fromUnit: String,
    val toUnit: String,
    val inputValue: String = "",
    val outputValue: String = "",
    val lastUsedAt: Long = 0L,
    val timesUsed: Int = 1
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
    val isIncompleteInput: Boolean = false,
    val editingOutput: Boolean = false,
    val allResults: List<ConvertedUnit> = emptyList(),
    val favorites: Map<ConversionType, List<ConversionHistoryEntry>> = emptyMap(),
    val precision: ConversionPrecision = ConversionPrecision.AUTO,
    val allUnitsQuery: String = "",
    val recentCategories: List<ConversionType> = listOf(ConversionType.LENGTH),
    val lastPairByType: Map<ConversionType, Pair<String, String>> = emptyMap(),
    val lastInputByType: Map<ConversionType, String> = emptyMap()
)

@HiltViewModel
class UnitConverterViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    constructor() : this(SavedStateHandle())

    private val _uiState = MutableStateFlow(UnitConverterState())
    val uiState: StateFlow<UnitConverterState> = _uiState.asStateFlow()

    init {
        val restored = restoreFromSavedState()
        val def = UnitCatalog.category(restored.type)
        _uiState.update {
            computeAfterEdit(
                restored.copy(
                    availableUnits = orderedNames(restored.type, restored.pinnedUnits[restored.type].orEmpty())
                        .ifEmpty { def.units.map { unit -> unit.name } }
                ),
                fromInput = true
            )
        }
        // IO dispatcher: state saving has no UI work, and plain JVM tests
        // constructing this viewmodel have no Main dispatcher installed.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.collect { state -> saveToState(state) }
        }
    }

    private fun restoreFromSavedState(): UnitConverterState {
        fun string(key: String): String? = savedStateHandle[key]
        val type = string(KEY_TYPE)?.let { runCatching { ConversionType.valueOf(it) }.getOrNull() }
            ?: ConversionType.LENGTH
        val def = UnitCatalog.category(type)
        val names = UnitCatalog.units(type).map { it.name }
        val from = string(KEY_FROM)?.takeIf { it in names } ?: def.defaultFrom
        val to = string(KEY_TO)?.takeIf { it in names } ?: def.defaultTo
        val input = string(KEY_INPUT) ?: "1"
        val precision = string(KEY_PRECISION)
            ?.let { runCatching { ConversionPrecision.valueOf(it) }.getOrNull() }
            ?: ConversionPrecision.AUTO
        return UnitConverterState(
            type = type,
            inputValue = input,
            fromUnit = from,
            toUnit = to,
            pinnedUnits = decodePinned(string(KEY_PINNED)),
            history = decodeEntries(string(KEY_HISTORY)),
            favorites = decodeFavorites(string(KEY_FAVORITES)),
            isApproximate = def.approximate,
            precision = precision,
            recentCategories = decodeRecent(string(KEY_RECENT)) ?: listOf(type),
            lastPairByType = decodePairs(string(KEY_LAST_PAIRS)),
            lastInputByType = decodeInputs(string(KEY_LAST_INPUTS)),
            editingOutput = string(KEY_EDITING_OUTPUT) == "true"
        )
    }

    private fun saveToState(state: UnitConverterState) {
        savedStateHandle[KEY_TYPE] = state.type.name
        savedStateHandle[KEY_INPUT] = state.inputValue
        savedStateHandle[KEY_FROM] = state.fromUnit
        savedStateHandle[KEY_TO] = state.toUnit
        savedStateHandle[KEY_PINNED] = encodePinned(state.pinnedUnits)
        savedStateHandle[KEY_HISTORY] = encodeEntries(state.history)
        savedStateHandle[KEY_FAVORITES] = encodeFavorites(state.favorites)
        savedStateHandle[KEY_PRECISION] = state.precision.name
        savedStateHandle[KEY_RECENT] = state.recentCategories.joinToString(",") { it.name }
        savedStateHandle[KEY_LAST_PAIRS] = encodePairs(state.lastPairByType)
        savedStateHandle[KEY_LAST_INPUTS] = encodeInputs(state.lastInputByType)
        savedStateHandle[KEY_EDITING_OUTPUT] = state.editingOutput.toString()
    }

    private fun encodeEntry(entry: ConversionHistoryEntry): String =
        listOf(
            entry.type.name, entry.fromUnit, entry.toUnit, entry.inputValue, entry.outputValue,
            entry.lastUsedAt.toString(), entry.timesUsed.toString()
        ).joinToString("|")

    private fun decodeEntry(raw: String): ConversionHistoryEntry? {
        val parts = raw.split("|")
        if (parts.size < 3) return null
        val type = runCatching { ConversionType.valueOf(parts[0]) }.getOrNull() ?: return null
        return ConversionHistoryEntry(
            type = type,
            fromUnit = parts[1],
            toUnit = parts[2],
            inputValue = parts.getOrElse(3) { "" },
            outputValue = parts.getOrElse(4) { "" },
            lastUsedAt = parts.getOrElse(5) { "0" }.toLongOrNull() ?: 0L,
            timesUsed = parts.getOrElse(6) { "1" }.toIntOrNull() ?: 1
        )
    }

    private fun encodeEntries(entries: List<ConversionHistoryEntry>): String =
        entries.joinToString(";") { encodeEntry(it) }

    private fun decodeEntries(raw: String?): List<ConversionHistoryEntry> =
        raw?.split(";")?.mapNotNull { decodeEntry(it) } ?: emptyList()

    private fun encodeFavorites(favorites: Map<ConversionType, List<ConversionHistoryEntry>>): String =
        favorites.entries.joinToString(";") { (type, entries) ->
            type.name + "=" + entries.joinToString(",") { encodeEntry(it) }
        }

    private fun decodeFavorites(raw: String?): Map<ConversionType, List<ConversionHistoryEntry>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { chunk ->
            val sep = chunk.indexOf('=')
            if (sep < 0) return@mapNotNull null
            val type = runCatching { ConversionType.valueOf(chunk.substring(0, sep)) }.getOrNull()
                ?: return@mapNotNull null
            val entries = chunk.substring(sep + 1).split(",").mapNotNull { decodeEntry(it) }
            type to entries
        }.toMap()
    }

    private fun encodePinned(pinned: Map<ConversionType, Set<String>>): String =
        pinned.entries.joinToString(";") { (type, units) -> type.name + "=" + units.joinToString(",") }

    private fun decodePinned(raw: String?): Map<ConversionType, Set<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { chunk ->
            val sep = chunk.indexOf('=')
            if (sep < 0) return@mapNotNull null
            val type = runCatching { ConversionType.valueOf(chunk.substring(0, sep)) }.getOrNull()
                ?: return@mapNotNull null
            type to chunk.substring(sep + 1).split(",").filter { it.isNotBlank() }.toSet()
        }.toMap()
    }

    private fun encodePairs(pairs: Map<ConversionType, Pair<String, String>>): String =
        pairs.entries.joinToString(";") { (type, pair) -> "${type.name}=${pair.first}|${pair.second}" }

    private fun decodePairs(raw: String?): Map<ConversionType, Pair<String, String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { chunk ->
            val sep = chunk.indexOf('=')
            if (sep < 0) return@mapNotNull null
            val type = runCatching { ConversionType.valueOf(chunk.substring(0, sep)) }.getOrNull()
                ?: return@mapNotNull null
            val parts = chunk.substring(sep + 1).split("|")
            if (parts.size < 2) return@mapNotNull null
            val valid = UnitCatalog.units(type).map { it.name }
            if (parts[0] !in valid || parts[1] !in valid) return@mapNotNull null
            type to (parts[0] to parts[1])
        }.toMap()
    }

    private fun encodeInputs(inputs: Map<ConversionType, String>): String =
        inputs.entries.joinToString(";") { (type, value) -> "${type.name}=$value" }

    private fun decodeInputs(raw: String?): Map<ConversionType, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { chunk ->
            val sep = chunk.indexOf('=')
            if (sep < 0) return@mapNotNull null
            val type = runCatching { ConversionType.valueOf(chunk.substring(0, sep)) }.getOrNull()
                ?: return@mapNotNull null
            type to chunk.substring(sep + 1)
        }.toMap()
    }

    private fun decodeRecent(raw: String?): List<ConversionType>? {
        if (raw.isNullOrBlank()) return null
        val parsed = raw.split(",").mapNotNull {
            runCatching { ConversionType.valueOf(it) }.getOrNull()
        }
        return parsed.ifEmpty { null }
    }

    /** Unit names for [type]. Saved automation actions match against this list. */
    fun unitsFor(type: ConversionType): List<String> =
        UnitCatalog.units(type).map { it.name }

    fun onTypeChange(type: ConversionType) {
        val def = UnitCatalog.category(type)
        _uiState.update { state ->
            val anchor = if (state.editingOutput) state.outputValue else state.inputValue
            val recent = (listOf(type) + state.recentCategories.filterNot { it == type }).take(8)
            val remembered = state.lastPairByType[type]
            val restoredInput = state.lastInputByType[type]
            val computed = computeAfterEdit(
                state.copy(
                    type = type,
                    availableUnits = orderedNames(type, state.pinnedUnits[type].orEmpty()),
                    fromUnit = remembered?.first ?: def.defaultFrom,
                    toUnit = remembered?.second ?: def.defaultTo,
                    inputValue = restoredInput ?: anchor,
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
        _uiState.update {
            val computed = computeAfterEdit(it.copy(inputValue = sanitizeNumericInput(value)), fromInput = true)
            refreshSnapshots(computed).copy(
                lastInputByType = runningLastInputs(it, computed)
            )
        }
    }

    /** Editing the result field converts back, so both fields stay usable. */
    fun onOutputValueChange(value: String) {
        _uiState.update {
            val computed = computeAfterEdit(it.copy(outputValue = sanitizeNumericInput(value)), fromInput = false)
            refreshSnapshots(computed).copy(
                lastInputByType = runningLastInputs(it, computed)
            )
        }
    }

    private fun runningLastInputs(
        previous: UnitConverterState,
        computed: UnitConverterState
    ): Map<ConversionType, String> =
        previous.lastInputByType + (computed.type to computed.inputValue)

    /** Keeps stored favorite/history snapshots showing the values last used for their pair. */
    private fun refreshSnapshots(state: UnitConverterState): UnitConverterState {
        val now = System.currentTimeMillis()
        val refreshedHistory = state.history.map { entry ->
            if (entry.type == state.type && entry.fromUnit == state.fromUnit && entry.toUnit == state.toUnit) {
                entry.copy(
                    inputValue = state.inputValue,
                    outputValue = state.outputValue,
                    lastUsedAt = now,
                    timesUsed = entry.timesUsed + 1
                )
            } else {
                entry
            }
        }
        val refreshedFavorites = state.favorites.mapValues { (type, entries) ->
            if (type != state.type) return@mapValues entries
            entries.map { entry ->
                if (entry.fromUnit == state.fromUnit && entry.toUnit == state.toUnit) {
                    entry.copy(
                        inputValue = state.inputValue,
                        outputValue = state.outputValue,
                        lastUsedAt = now,
                        timesUsed = entry.timesUsed + 1
                    )
                } else {
                    entry
                }
            }
        }
        return state.copy(history = refreshedHistory, favorites = refreshedFavorites)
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

    fun restoreHistory(entries: List<ConversionHistoryEntry>) {
        _uiState.update { it.copy(history = entries) }
    }

    fun addFavoriteEntry(entry: ConversionHistoryEntry) {
        _uiState.update { state ->
            val current = state.favorites[entry.type].orEmpty()
            if (current.any { it.fromUnit == entry.fromUnit && it.toUnit == entry.toUnit }) {
                state
            } else {
                state.copy(favorites = state.favorites + (entry.type to (listOf(entry) + current).take(12)))
            }
        }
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

    private fun entryFrom(
        s: UnitConverterState,
        lastUsedAt: Long = System.currentTimeMillis(),
        timesUsed: Int = 1
    ): ConversionHistoryEntry =
        ConversionHistoryEntry(
            s.type, s.fromUnit, s.toUnit, s.inputValue, s.outputValue, lastUsedAt, timesUsed
        )

    private fun withHistory(state: UnitConverterState): UnitConverterState {
        val paired = state.copy(
            lastPairByType = state.lastPairByType + (state.type to (state.fromUnit to state.toUnit)),
            lastInputByType = state.lastInputByType + (state.type to state.inputValue)
        )
        val input = state.inputValue.toDoubleOrNull()
        val output = state.outputValue.toDoubleOrNull()
        if (input == null || output == null || !input.isFinite() || !output.isFinite()) return paired
        val now = System.currentTimeMillis()
        val existing = paired.history.firstOrNull { h ->
            h.type == state.type && h.fromUnit == state.fromUnit && h.toUnit == state.toUnit
        }
        val entry = entryFrom(state, now, (existing?.timesUsed ?: 0) + 1)
        val withoutDupe = paired.history.filterNot { h ->
            h.type == entry.type && h.fromUnit == entry.fromUnit && h.toUnit == entry.toUnit
        }
        return paired.copy(history = (listOf(entry) + withoutDupe).take(12))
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
        val incomplete = edited == null && editedRaw.isNotBlank() && isIncompleteNumberPrefix(editedRaw)
        val parseFailed = editedRaw.isNotBlank() && edited == null && !incomplete

        // While typing an incomplete prefix ("-", "1e"), keep showing the last
        // valid opposite value instead of blanking it.
        val staleCanonical: Double? = if (incomplete) {
            val oppositeRaw = if (fromInput) state.outputValue else state.inputValue
            val opposite = oppositeRaw.toDoubleOrNull()?.takeIf { it.isFinite() }
            opposite?.let {
                if (fromInput) UnitCatalog.convert(state.type, it, state.toUnit, state.fromUnit) else it
            }?.takeIf { it.isFinite() }
        } else {
            null
        }

        val canonicalFromValue: Double? = if (incomplete) {
            staleCanonical
        } else if (fromInput) {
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
        if (incomplete) {
            inputText = state.inputValue
            outputText = state.outputValue
        } else if (fromInput) {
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
            hasValidValue = canonicalFromValue != null && !incomplete,
            hasUndefinedResult = undefined,
            isIncompleteInput = incomplete,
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

    companion object {
        const val KEY_TYPE = "uc_type"
        const val KEY_INPUT = "uc_input"
        const val KEY_FROM = "uc_from"
        const val KEY_TO = "uc_to"
        const val KEY_PINNED = "uc_pinned"
        const val KEY_HISTORY = "uc_history"
        const val KEY_FAVORITES = "uc_favorites"
        const val KEY_PRECISION = "uc_precision"
        const val KEY_RECENT = "uc_recent_categories"
        const val KEY_LAST_PAIRS = "uc_last_pairs"
        const val KEY_LAST_INPUTS = "uc_last_inputs"
        const val KEY_EDITING_OUTPUT = "uc_editing_output"
    }
}
