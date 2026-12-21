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
import kotlin.random.Random

enum class QuizTopic(val label: String) {
    SYMBOLS_AND_NAMES("Symbols and names"),
    CATEGORIES("Categories"),
    ATOMIC_NUMBERS("Atomic numbers"),
    PROPERTIES("Properties"),
    EVERYDAY_USES("Everyday uses"),
}

enum class QuizPool(val label: String) {
    BEGINNER("Elements 1 to 20"),
    INTERMEDIATE("Elements 1 to 54"),
    FULL("All 118 elements"),
    SAVED("Saved elements"),
}

@Immutable
data class QuizQuestion(
    val prompt: String,
    val badgeText: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val targetElement: ChemicalElement,
)

@Immutable
data class QuizRoundResult(
    val questions: List<QuizQuestion>,
    val error: String? = null,
)

object PeriodicQuizEngine {
    const val MIN_POOL_SIZE = 4

    fun buildPool(
        elements: List<ChemicalElement>,
        pool: QuizPool,
        bookmarks: Set<Int>,
    ): List<ChemicalElement> = when (pool) {
        QuizPool.BEGINNER -> elements.filter { it.atomicNumber <= 20 }
        QuizPool.INTERMEDIATE -> elements.filter { it.atomicNumber <= 54 }
        QuizPool.FULL -> elements
        QuizPool.SAVED -> elements.filter { it.atomicNumber in bookmarks }
    }

    fun generateRound(
        elements: List<ChemicalElement>,
        topic: QuizTopic,
        pool: QuizPool,
        bookmarks: Set<Int>,
        questionCount: Int = 8,
        seed: Int? = null,
    ): QuizRoundResult {
        val eligible = buildPool(elements, pool, bookmarks)
        if (eligible.size < MIN_POOL_SIZE) {
            return QuizRoundResult(
                questions = emptyList(),
                error = "Save at least 4 elements to quiz from your saved list, or switch to Elements 1 to 20.",
            )
        }
        val rng = if (seed != null) Random(seed) else Random.Default
        val pickedTargets = eligible.shuffled(rng).take(questionCount.coerceAtMost(eligible.size))

        val questions = pickedTargets.map { target ->
            when (topic) {
                QuizTopic.SYMBOLS_AND_NAMES -> {
                    val askSymbol = rng.nextBoolean()
                    if (askSymbol) {
                        val distractors = pickDistinctValues(
                            pool = eligible,
                            exclude = target.symbol,
                            selector = { it.symbol },
                            rng = rng,
                        )
                        val (opts, correctIdx) = shuffledOptions(target.symbol, distractors, rng)
                        QuizQuestion(
                            prompt = "Which symbol belongs to ${target.name}?",
                            badgeText = "Symbol",
                            options = opts,
                            correctIndex = correctIdx,
                            explanation = "${target.name} (atomic number ${target.atomicNumber}) uses symbol ${target.symbol}. ${target.etymology}",
                            targetElement = target,
                        )
                    } else {
                        val distractors = pickDistinctValues(
                            pool = eligible,
                            exclude = target.name,
                            selector = { it.name },
                            rng = rng,
                        )
                        val (opts, correctIdx) = shuffledOptions(target.name, distractors, rng)
                        QuizQuestion(
                            prompt = "Which element has the symbol ${target.symbol}?",
                            badgeText = target.symbol,
                            options = opts,
                            correctIndex = correctIdx,
                            explanation = "${target.symbol} stands for ${target.name} (${target.atomicNumber}). ${target.everydaySummary}",
                            targetElement = target,
                        )
                    }
                }
                QuizTopic.CATEGORIES -> {
                    val allCats = PeriodicElementPalette.ALL_CATEGORIES
                    val distractors = allCats.filter { it != target.category }.shuffled(rng).take(3)
                    val (opts, correctIdx) = shuffledOptions(target.category, distractors, rng)
                    QuizQuestion(
                        prompt = "Which chemical family includes ${target.name} (${target.symbol})?",
                        badgeText = "Z = ${target.atomicNumber}",
                        options = opts,
                        correctIndex = correctIdx,
                        explanation = "${target.name} sits in period ${target.period}, ${target.block}-block, classified as ${target.category}.",
                        targetElement = target,
                    )
                }
                QuizTopic.ATOMIC_NUMBERS -> {
                    val correct = target.atomicNumber.toString()
                    val nearby = eligible
                        .map { it.atomicNumber }
                        .filter { it != target.atomicNumber }
                        .sortedBy { kotlin.math.abs(it - target.atomicNumber) }
                        .take(10)
                        .shuffled(rng)
                        .take(3)
                        .map { it.toString() }
                    val (opts, correctIdx) = shuffledOptions(correct, nearby, rng)
                    QuizQuestion(
                        prompt = "What is the atomic number (proton count) of ${target.name}?",
                        badgeText = target.symbol,
                        options = opts,
                        correctIndex = correctIdx,
                        explanation = "${target.name} has ${target.atomicNumber} protons in period ${target.period} and electron configuration ${target.electronConfig}.",
                        targetElement = target,
                    )
                }
                QuizTopic.PROPERTIES -> {
                    val distractors = pickDistinctValues(
                        pool = eligible,
                        exclude = target.phaseStp,
                        selector = { it.name },
                        rng = rng,
                        excludeElement = target,
                    )
                    if (target.electronegativityPauling != null && rng.nextBoolean()) {
                        // The strongest element must beat every distractor
                        // strictly, otherwise two options would both be right.
                        val maxEn = eligible.mapNotNull { it.electronegativityPauling }.maxOrNull()
                        val strongestPool = eligible.filter { it.electronegativityPauling != null && it.electronegativityPauling == maxEn }
                        val weaker = eligible.filter {
                            val en = it.electronegativityPauling
                            en != null && maxEn != null && en < maxEn && it.atomicNumber != target.atomicNumber
                        }
                        if (maxEn != null && strongestPool.size == 1 && weaker.size >= 3) {
                            val strongest = strongestPool.single()
                            val group = weaker.shuffled(rng).take(3) + strongest
                            val opts = group.shuffled(rng).map { "${it.name} (${it.symbol})" }
                            val correctIdx = opts.indexOf("${strongest.name} (${strongest.symbol})")
                            return@map QuizQuestion(
                                prompt = "Which of these elements has the highest Pauling electronegativity?",
                                badgeText = "Trend",
                                options = opts,
                                correctIndex = correctIdx,
                                explanation = "${strongest.name} leads this set at ${strongest.electronegativityPauling} on the Pauling scale.",
                                targetElement = strongest,
                            )
                        }
                    }
                    val (opts, correctIdx) = shuffledOptions(target.name, distractors, rng)
                    QuizQuestion(
                        prompt = "Which element is a ${target.phaseStp.lowercase()} at room temperature with symbol ${target.symbol}?",
                        badgeText = target.phaseStp,
                        options = opts,
                        correctIndex = correctIdx,
                        explanation = "${target.name} (${target.symbol}) is ${target.phaseStp.lowercase()} at STP (298.15 K) with atomic mass ${target.standardAtomicWeightDisplay}.",
                        targetElement = target,
                    )
                }
                QuizTopic.EVERYDAY_USES -> {
                    val useClue = target.everydayUses.firstOrNull() ?: target.keyFact
                    // Distractors must not share the clue use, or their option
                    // would be correct too.
                    val distractorPool = eligible.filter { el ->
                        el.atomicNumber != target.atomicNumber &&
                            el.everydayUses.none { it.equals(useClue, ignoreCase = true) } &&
                            !el.keyFact.equals(useClue, ignoreCase = true)
                    }
                    val distractors = pickDistinctValues(
                        pool = distractorPool,
                        exclude = target.name,
                        selector = { it.name },
                        rng = rng,
                    )
                    val (opts, correctIdx) = shuffledOptions(target.name, distractors, rng)
                    QuizQuestion(
                        prompt = "Which element is commonly used in: $useClue?",
                        badgeText = "Real world",
                        options = opts,
                        correctIndex = correctIdx,
                        explanation = "${target.name} (${target.symbol}): ${target.keyFact}",
                        targetElement = target,
                    )
                }
            }
        }
        return QuizRoundResult(questions = questions)
    }

    private fun pickDistinctValues(
        pool: List<ChemicalElement>,
        exclude: String,
        selector: (ChemicalElement) -> String,
        rng: Random,
        excludeElement: ChemicalElement? = null,
    ): List<String> = pool
        .filter { (excludeElement == null || it.atomicNumber != excludeElement.atomicNumber) && selector(it) != exclude }
        .map(selector)
        .distinct()
        .shuffled(rng)
        .take(3)

    private fun shuffledOptions(correct: String, distractors: List<String>, rng: Random): Pair<List<String>, Int> {
        val opts = (listOf(correct) + distractors).distinct().shuffled(rng)
        return opts to opts.indexOf(correct)
    }
}
