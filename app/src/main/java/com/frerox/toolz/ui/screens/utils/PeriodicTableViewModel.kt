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

package com.frerox.toolz.ui.screens.utils

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.periodic.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
sealed interface PeriodicDataState {
    data object Loading : PeriodicDataState
    data class Ready(val dataset: PeriodicDataset) : PeriodicDataState
    data class Error(val message: String) : PeriodicDataState
}

@Immutable
data class ElementFilters(
    val categories: Set<String> = emptySet(),
    val blocks: Set<String> = emptySet(),
    val phases: Set<ElementPhase> = emptySet(),
    val radioactiveOnly: Boolean = false,
    val naturalOnly: Boolean = false,
    val syntheticOnly: Boolean = false,
    val savedOnly: Boolean = false,
) {
    val activeCount: Int
        get() = categories.size + blocks.size + phases.size +
            (if (radioactiveOnly) 1 else 0) +
            (if (naturalOnly) 1 else 0) +
            (if (syntheticOnly) 1 else 0) +
            (if (savedOnly) 1 else 0)
}

@Immutable
data class QuizSessionState(
    val topic: QuizTopic = QuizTopic.SYMBOLS_AND_NAMES,
    val pool: QuizPool = QuizPool.BEGINNER,
    val flashcardMode: Boolean = false,
    val questions: List<QuizQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreakInRound: Int = 0,
    val missedQuestions: List<QuizQuestion> = emptyList(),
    val finished: Boolean = false,
    val error: String? = null,
    val flashcardIndex: Int = 0,
    val flashcardDirection: Int = 1,
    val flashcardFlipped: Boolean = false,
)

@Immutable
data class PeriodicTableUiState(
    val dataState: PeriodicDataState = PeriodicDataState.Loading,
    val prefs: PeriodicPrefsState = PeriodicPrefsState(),
    val viewMode: TableViewMode = TableViewMode.INDEX,
    val overlayMode: TableOverlayMode = TableOverlayMode.CATEGORY,
    val searchQuery: String = "",
    val filters: ElementFilters = ElementFilters(),
    val sortOption: ElementSortOption = ElementSortOption.ATOMIC_NUMBER,
    val sortAscending: Boolean = true,
    val indexAsCompactList: Boolean = false,
    val temperatureK: Double = PeriodicTableRepository.STP_KELVIN,
    val trendProperty: TrendProperty = TrendProperty.IONIZATION_ENERGY,
    val trendPeriodFilter: Int? = null,
    val trendGroupFilter: Int? = null,
    val trendLogScale: Boolean = false,
    val selectedTrendZ: Int? = null,
    val selectedElementZ: Int? = null,
    val compareMode: Boolean = false,
    val compareFirstZ: Int? = null,
    val compareSecondZ: Int? = null,
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val sheetStack: List<PeriodicSheetRoute> = emptyList(),
    val searchExpanded: Boolean = false,
    val formulaInput: String = "C6H12O6",
    val formulaOutcome: FormulaParseOutcome = FormulaParseOutcome.Empty,
    val quiz: QuizSessionState = QuizSessionState(),
)

@HiltViewModel
class PeriodicTableViewModel @Inject constructor(
    private val repository: PeriodicTableRepository,
    private val preferences: PeriodicTablePreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PeriodicTableUiState())
    val uiState: StateFlow<PeriodicTableUiState> = _uiState.asStateFlow()

    private var elementsBySymbol: Map<String, ChemicalElement> = emptyMap()

    init {
        viewModelScope.launch {
            preferences.state.collect { prefs ->
                // Index is always the opening tab. A view mode saved by an
                // earlier session never overrides that default.
                _uiState.update { state -> state.copy(prefs = prefs) }
            }
        }
        loadElements()
    }

    fun loadElements(forceReload: Boolean = false) {
        _uiState.update { it.copy(dataState = PeriodicDataState.Loading) }
        viewModelScope.launch {
            val result = repository.loadDataset(forceReload)
            result.fold(
                onSuccess = { dataset ->
                    elementsBySymbol = dataset.elements.associateBy { it.symbol }
                    _uiState.update { state ->
                        val parsed = FormulaParser.parse(state.formulaInput, elementsBySymbol)
                        state.copy(
                            dataState = PeriodicDataState.Ready(dataset),
                            formulaOutcome = parsed,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            dataState = PeriodicDataState.Error(
                                error.message ?: "Could not load the periodic table dataset."
                            )
                        )
                    }
                },
            )
        }
    }

    fun setViewMode(mode: TableViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
        viewModelScope.launch { preferences.setLastViewMode(mode) }
    }

    fun setOverlayMode(mode: TableOverlayMode) {
        _uiState.update { it.copy(overlayMode = mode) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSearchExpanded(expanded: Boolean) {
        _uiState.update { state ->
            state.copy(
                searchExpanded = expanded,
                searchQuery = if (expanded) state.searchQuery else "",
            )
        }
    }

    fun setTemperatureK(tempK: Double) {
        _uiState.update { it.copy(temperatureK = tempK.coerceIn(0.0, 6000.0)) }
    }

    fun setSortOption(option: ElementSortOption) {
        _uiState.update { state ->
            if (state.sortOption == option) {
                state.copy(sortAscending = !state.sortAscending)
            } else {
                state.copy(sortOption = option, sortAscending = true)
            }
        }
    }

    fun toggleIndexLayout() {
        _uiState.update { it.copy(indexAsCompactList = !it.indexAsCompactList) }
    }

    fun updateFilters(transform: (ElementFilters) -> ElementFilters) {
        _uiState.update { it.copy(filters = transform(it.filters)) }
    }

    fun resetFilters() {
        _uiState.update { it.copy(searchQuery = "", filters = ElementFilters()) }
    }

    fun toggleSavedOnlyQuick() {
        _uiState.update { it.copy(filters = it.filters.copy(savedOnly = !it.filters.savedOnly)) }
    }

    fun selectElement(atomicNumber: Int?) {
        if (atomicNumber == null) {
            popSheet()
        } else {
            pushSheet(PeriodicSheetRoute.Detail(atomicNumber))
        }
    }

    fun stepSelectedElement(delta: Int) {
        _uiState.update { state ->
            val top = state.sheetStack.lastOrNull() as? PeriodicSheetRoute.Detail ?: return@update state
            val next = (top.atomicNumber + delta).coerceIn(1, 118)
            val updatedStack = state.sheetStack.dropLast(1) + PeriodicSheetRoute.Detail(next)
            state.copy(selectedElementZ = next, sheetStack = updatedStack)
        }
    }

    fun onTileTapped(atomicNumber: Int) {
        val state = _uiState.value
        if (!state.compareMode) {
            pushSheet(PeriodicSheetRoute.Detail(atomicNumber))
            return
        }
        val first = state.compareFirstZ
        val second = state.compareSecondZ
        when {
            first == atomicNumber -> _uiState.update { it.copy(compareFirstZ = null) }
            second == atomicNumber -> _uiState.update { it.copy(compareSecondZ = null) }
            first == null -> _uiState.update { it.copy(compareFirstZ = atomicNumber) }
            else -> _uiState.update {
                val route = PeriodicSheetRoute.Compare(first, atomicNumber)
                it.copy(
                    compareSecondZ = atomicNumber,
                    activeSheet = ActiveSheet.COMPARE,
                    sheetStack = it.sheetStack.pushUnique(route),
                )
            }
        }
    }

    fun toggleCompareMode(enabled: Boolean) {
        _uiState.update {
            it.copy(
                compareMode = enabled,
                compareFirstZ = if (enabled) it.compareFirstZ else null,
                compareSecondZ = if (enabled) it.compareSecondZ else null,
            )
        }
    }

    fun startComparisonWith(atomicNumber: Int) {
        _uiState.update {
            val partner = if (atomicNumber == 1) 8 else 1
            val route = PeriodicSheetRoute.Compare(atomicNumber, partner)
            it.copy(
                compareMode = true,
                compareFirstZ = atomicNumber,
                compareSecondZ = partner,
                activeSheet = ActiveSheet.COMPARE,
                sheetStack = it.sheetStack.pushUnique(route),
            )
        }
    }

    fun setComparisonElements(firstZ: Int, secondZ: Int) {
        if (firstZ == secondZ) return
        _uiState.update { state ->
            val top = state.sheetStack.lastOrNull()
            val updatedStack = if (top is PeriodicSheetRoute.Compare) {
                state.sheetStack.dropLast(1) + PeriodicSheetRoute.Compare(firstZ, secondZ)
            } else {
                state.sheetStack
            }
            state.copy(
                compareFirstZ = firstZ,
                compareSecondZ = secondZ,
                sheetStack = updatedStack,
            )
        }
    }

    fun swapComparisonElements() {
        _uiState.update { state ->
            val f = state.compareSecondZ
            val s = state.compareFirstZ
            val top = state.sheetStack.lastOrNull()
            val updatedStack = if (top is PeriodicSheetRoute.Compare && f != null && s != null) {
                state.sheetStack.dropLast(1) + PeriodicSheetRoute.Compare(f, s)
            } else {
                state.sheetStack
            }
            state.copy(compareFirstZ = f, compareSecondZ = s, sheetStack = updatedStack)
        }
    }

    fun pushSheet(route: PeriodicSheetRoute) {
        _uiState.update { state ->
            val stack = state.sheetStack.pushUnique(route)
            syncLegacySheetFields(state.copy(sheetStack = stack))
        }
    }

    fun popSheet() {
        _uiState.update { state ->
            val stack = if (state.sheetStack.isEmpty()) emptyList() else state.sheetStack.dropLast(1)
            syncLegacySheetFields(state.copy(sheetStack = stack))
        }
    }

    fun clearSheets() {
        _uiState.update { state ->
            syncLegacySheetFields(state.copy(sheetStack = emptyList()))
        }
    }

    fun openSheet(sheet: ActiveSheet) {
        when (sheet) {
            ActiveSheet.NONE -> clearSheets()
            ActiveSheet.COMPARE -> {
                val s = _uiState.value
                pushSheet(PeriodicSheetRoute.Compare(s.compareFirstZ ?: 1, s.compareSecondZ ?: 8))
            }
            ActiveSheet.MOLAR_MASS -> pushSheet(PeriodicSheetRoute.MolarMass)
            ActiveSheet.QUIZ -> pushSheet(PeriodicSheetRoute.Quiz)
            ActiveSheet.LEGEND -> pushSheet(PeriodicSheetRoute.Legend)
            ActiveSheet.SETTINGS -> pushSheet(PeriodicSheetRoute.Settings)
            ActiveSheet.FILTERS -> pushSheet(PeriodicSheetRoute.Filters)
        }
    }

    fun closeSheet() {
        popSheet()
    }

    private fun List<PeriodicSheetRoute>.pushUnique(route: PeriodicSheetRoute): List<PeriodicSheetRoute> {
        if (lastOrNull() == route) return this
        return (this + route).takeLast(6)
    }

    private fun syncLegacySheetFields(state: PeriodicTableUiState): PeriodicTableUiState {
        return when (val top = state.sheetStack.lastOrNull()) {
            is PeriodicSheetRoute.Detail -> state.copy(selectedElementZ = top.atomicNumber, activeSheet = ActiveSheet.NONE)
            is PeriodicSheetRoute.Compare -> state.copy(
                selectedElementZ = null,
                compareFirstZ = top.firstZ,
                compareSecondZ = top.secondZ,
                activeSheet = ActiveSheet.COMPARE,
            )
            PeriodicSheetRoute.ToolsHub -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.NONE)
            PeriodicSheetRoute.MolarMass -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.MOLAR_MASS)
            PeriodicSheetRoute.Quiz -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.QUIZ)
            PeriodicSheetRoute.Legend -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.LEGEND)
            PeriodicSheetRoute.Settings -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.SETTINGS)
            PeriodicSheetRoute.Filters -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.FILTERS)
            null -> state.copy(selectedElementZ = null, activeSheet = ActiveSheet.NONE)
        }
    }

    fun toggleBookmark(atomicNumber: Int) {
        viewModelScope.launch { preferences.toggleBookmark(atomicNumber) }
    }

    fun setTempUnit(unit: TempUnit) {
        viewModelScope.launch { preferences.setTempUnit(unit) }
    }

    fun setMassDisplayMode(mode: MassDisplayMode) {
        viewModelScope.launch { preferences.setMassDisplayMode(mode) }
    }

    fun setAudienceDepth(depth: AudienceDepth) {
        viewModelScope.launch { preferences.setAudienceDepth(depth) }
    }

    fun setTileMetric(metric: TileMetric) {
        viewModelScope.launch { preferences.setTileMetric(metric) }
    }

    fun setTrendProperty(property: TrendProperty) {
        _uiState.update {
            it.copy(
                trendProperty = property,
                trendLogScale = if (property.supportsLog) it.trendLogScale else false,
                selectedTrendZ = null,
            )
        }
    }

    fun setTrendPeriodFilter(period: Int?) {
        _uiState.update { it.copy(trendPeriodFilter = period, trendGroupFilter = null, selectedTrendZ = null) }
    }

    fun setTrendGroupFilter(group: Int?) {
        _uiState.update { it.copy(trendGroupFilter = group, trendPeriodFilter = null, selectedTrendZ = null) }
    }

    fun toggleTrendLogScale() {
        _uiState.update { it.copy(trendLogScale = !it.trendLogScale) }
    }

    fun selectTrendElement(atomicNumber: Int?) {
        _uiState.update { it.copy(selectedTrendZ = atomicNumber) }
    }

    fun updateFormulaInput(raw: String) {
        val outcome = FormulaParser.parse(raw, elementsBySymbol)
        _uiState.update { it.copy(formulaInput = raw, formulaOutcome = outcome) }
    }

    fun setQuizTopic(topic: QuizTopic) {
        _uiState.update { it.copy(quiz = it.quiz.copy(topic = topic, error = null)) }
    }

    fun setQuizPool(pool: QuizPool) {
        _uiState.update { it.copy(quiz = it.quiz.copy(pool = pool, error = null, flashcardIndex = 0, flashcardFlipped = false)) }
    }

    fun setFlashcardMode(enabled: Boolean) {
        _uiState.update { it.copy(quiz = it.quiz.copy(flashcardMode = enabled, error = null, flashcardFlipped = false)) }
    }

    fun flipFlashcard() {
        _uiState.update { it.copy(quiz = it.quiz.copy(flashcardFlipped = !it.quiz.flashcardFlipped)) }
    }

    fun stepFlashcard(delta: Int, poolSize: Int) {
        if (poolSize <= 0) return
        _uiState.update { state ->
            val next = ((state.quiz.flashcardIndex + delta) % poolSize + poolSize) % poolSize
            state.copy(
                quiz = state.quiz.copy(
                    flashcardIndex = next,
                    flashcardDirection = if (delta >= 0) 1 else -1,
                    flashcardFlipped = false,
                ),
            )
        }
    }

    fun shuffleFlashcard(poolSize: Int) {
        if (poolSize <= 1) return
        _uiState.update { state ->
            val current = state.quiz.flashcardIndex
            var next = kotlin.random.Random.nextInt(poolSize)
            if (next == current) next = (current + 1) % poolSize
            state.copy(
                quiz = state.quiz.copy(
                    flashcardIndex = next,
                    flashcardDirection = 1,
                    flashcardFlipped = false,
                ),
            )
        }
    }

    fun startQuizRound() {
        val ready = _uiState.value.dataState as? PeriodicDataState.Ready ?: return
        val state = _uiState.value
        val result = PeriodicQuizEngine.generateRound(
            elements = ready.dataset.elements,
            topic = state.quiz.topic,
            pool = state.quiz.pool,
            bookmarks = state.prefs.bookmarks,
            questionCount = 8,
        )
        _uiState.update {
            it.copy(
                quiz = it.quiz.copy(
                    questions = result.questions,
                    currentIndex = 0,
                    selectedOptionIndex = null,
                    score = 0,
                    streak = 0,
                    bestStreakInRound = 0,
                    missedQuestions = emptyList(),
                    finished = false,
                    error = result.error,
                ),
            )
        }
    }

    fun answerQuizOption(optionIndex: Int) {
        _uiState.update { state ->
            val q = state.quiz
            if (q.selectedOptionIndex != null || q.finished) return@update state
            val current = q.questions.getOrNull(q.currentIndex) ?: return@update state
            val isCorrect = optionIndex == current.correctIndex
            val newStreak = if (isCorrect) q.streak + 1 else 0
            val newMissed = if (isCorrect) q.missedQuestions else q.missedQuestions + current
            state.copy(
                quiz = q.copy(
                    selectedOptionIndex = optionIndex,
                    score = if (isCorrect) q.score + 1 else q.score,
                    streak = newStreak,
                    bestStreakInRound = maxOf(q.bestStreakInRound, newStreak),
                    missedQuestions = newMissed,
                ),
            )
        }
    }

    fun nextQuizQuestion() {
        val state = _uiState.value
        val q = state.quiz
        if (q.currentIndex + 1 >= q.questions.size) {
            _uiState.update { it.copy(quiz = it.quiz.copy(finished = true)) }
            viewModelScope.launch {
                preferences.recordQuizResult(q.score, q.bestStreakInRound)
            }
        } else {
            _uiState.update {
                it.copy(quiz = it.quiz.copy(currentIndex = q.currentIndex + 1, selectedOptionIndex = null))
            }
        }
    }

    fun resetQuizSession() {
        _uiState.update {
            it.copy(
                quiz = it.quiz.copy(
                    questions = emptyList(),
                    currentIndex = 0,
                    selectedOptionIndex = null,
                    score = 0,
                    streak = 0,
                    bestStreakInRound = 0,
                    missedQuestions = emptyList(),
                    finished = false,
                    error = null,
                ),
            )
        }
    }

    companion object {
        fun matchesSearchAndFilters(
            element: ChemicalElement,
            query: String,
            filters: ElementFilters,
            bookmarks: Set<Int>,
            tempKelvin: Double,
        ): Boolean {
            val trimmed = query.trim()
            val matchesQuery = if (trimmed.isEmpty()) true else {
                element.name.contains(trimmed, ignoreCase = true) ||
                    element.symbol.contains(trimmed, ignoreCase = true) ||
                    element.atomicNumber.toString() == trimmed ||
                    element.atomicNumber.toString().startsWith(trimmed) ||
                    element.casNumber.contains(trimmed, ignoreCase = true) ||
                    element.category.contains(trimmed, ignoreCase = true) ||
                    element.discoveredBy.contains(trimmed, ignoreCase = true) ||
                    element.etymology.contains(trimmed, ignoreCase = true) ||
                    element.everydayUses.any { it.contains(trimmed, ignoreCase = true) } ||
                    element.commonCompounds.any { it.contains(trimmed, ignoreCase = true) }
            }
            if (!matchesQuery) return false
            if (filters.categories.isNotEmpty() && element.category !in filters.categories) return false
            if (filters.blocks.isNotEmpty() && element.block !in filters.blocks) return false
            if (filters.phases.isNotEmpty()) {
                val phase = PeriodicTableRepository.phaseAtTemperature(element, tempKelvin)
                if (phase !in filters.phases) return false
            }
            if (filters.radioactiveOnly && !element.radioactive) return false
            if (filters.naturalOnly && element.occurrence == "synthetic") return false
            if (filters.syntheticOnly && element.occurrence != "synthetic") return false
            if (filters.savedOnly && element.atomicNumber !in bookmarks) return false
            return true
        }

        fun sortElements(
            elements: List<ChemicalElement>,
            option: ElementSortOption,
            ascending: Boolean,
        ): List<ChemicalElement> {
            val sorted = when (option) {
                ElementSortOption.ATOMIC_NUMBER -> elements.sortedBy { it.atomicNumber }
                ElementSortOption.NAME -> elements.sortedBy { it.name }
                ElementSortOption.ATOMIC_MASS -> elements.sortedBy { it.atomicMassValue }
                ElementSortOption.ELECTRONEGATIVITY -> elements.sortedBy { it.electronegativityPauling ?: Double.MAX_VALUE }
                ElementSortOption.ATOMIC_RADIUS -> elements.sortedBy { it.atomicRadiusPm ?: Int.MAX_VALUE }
                ElementSortOption.IONIZATION_ENERGY -> elements.sortedBy { it.ionizationEnergiesKjMol.firstOrNull() ?: Double.MAX_VALUE }
                ElementSortOption.DENSITY -> elements.sortedBy { it.densityGcm3 ?: Double.MAX_VALUE }
                ElementSortOption.MELTING_POINT -> elements.sortedBy { it.meltingPointK ?: Double.MAX_VALUE }
                ElementSortOption.BOILING_POINT -> elements.sortedBy { it.boilingPointK ?: Double.MAX_VALUE }
                ElementSortOption.DISCOVERY_YEAR -> elements.sortedBy { it.discoveryYear ?: Int.MAX_VALUE }
            }
            return if (ascending) sorted else sorted.reversed()
        }
    }
}
