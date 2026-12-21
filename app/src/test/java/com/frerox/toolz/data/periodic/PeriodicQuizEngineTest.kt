package com.frerox.toolz.data.periodic

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PeriodicQuizEngineTest {
    private val elements: List<ChemicalElement> by lazy {
        val file = listOf(
            File("src/main/assets/elements.json"),
            File("app/src/main/assets/elements.json"),
        ).first { it.exists() }
        Json { ignoreUnknownKeys = true }
            .decodeFromString<PeriodicDataset>(file.readText(Charsets.UTF_8))
            .elements
    }

    @Test
    fun generatesUniqueOptionsAndExplanationsForAllTopics() {
        for (topic in QuizTopic.entries) {
            val result = PeriodicQuizEngine.generateRound(
                elements = elements,
                topic = topic,
                pool = QuizPool.INTERMEDIATE,
                bookmarks = emptySet(),
                questionCount = 8,
                seed = 42,
            )
            assertNull("Unexpected error for $topic: ${result.error}", result.error)
            assertEquals(8, result.questions.size)
            for (q in result.questions) {
                assertEquals("Options must be unique for $topic", q.options.size, q.options.toSet().size)
                assertTrue("correctIndex in bounds", q.correctIndex in q.options.indices)
                assertTrue("Explanation non-empty", q.explanation.isNotBlank())
                assertTrue("Never leak beyond 118", q.targetElement.atomicNumber in 1..118)
            }
        }
    }

    @Test
    fun markedAnswersAreCorrectAndUnambiguous() {
        val bySymbol = elements.associateBy { it.symbol }
        val byName = elements.associateBy { it.name }
        for (seed in 1..12) {
            val symbols = PeriodicQuizEngine.generateRound(
                elements, QuizTopic.SYMBOLS_AND_NAMES, QuizPool.INTERMEDIATE, emptySet(), 8, seed,
            ).questions
            for (q in symbols) {
                val correct = q.options[q.correctIndex]
                if (q.prompt.startsWith("Which symbol belongs to")) {
                    assertEquals(q.targetElement.symbol, correct)
                } else {
                    assertEquals(q.targetElement.name, correct)
                }
            }

            val numbers = PeriodicQuizEngine.generateRound(
                elements, QuizTopic.ATOMIC_NUMBERS, QuizPool.INTERMEDIATE, emptySet(), 8, seed,
            ).questions
            for (q in numbers) {
                assertEquals(q.targetElement.atomicNumber.toString(), q.options[q.correctIndex])
            }

            val categories = PeriodicQuizEngine.generateRound(
                elements, QuizTopic.CATEGORIES, QuizPool.INTERMEDIATE, emptySet(), 8, seed,
            ).questions
            for (q in categories) {
                assertEquals(q.targetElement.category, q.options[q.correctIndex])
            }

            val properties = PeriodicQuizEngine.generateRound(
                elements, QuizTopic.PROPERTIES, QuizPool.FULL, emptySet(), 8, seed,
            ).questions
            for (q in properties) {
                if (q.prompt.contains("highest Pauling electronegativity")) {
                    val ens = q.options.map { opt ->
                        val sym = opt.substringAfter('(').trimEnd(')')
                        bySymbol.getValue(sym).electronegativityPauling
                    }
                    val max = ens.filterNotNull().max()
                    assertEquals("Electronegativity max must be unique", 1, ens.count { it == max })
                    assertEquals(max, ens[q.correctIndex])
                }
            }

            val uses = PeriodicQuizEngine.generateRound(
                elements, QuizTopic.EVERYDAY_USES, QuizPool.FULL, emptySet(), 8, seed,
            ).questions
            for (q in uses) {
                val clue = q.prompt.substringAfter("commonly used in: ").trimEnd('?')
                q.options.forEachIndexed { idx, opt ->
                    val el = byName[opt] ?: return@forEachIndexed
                    val sharesClue = el.everydayUses.any { it.equals(clue, ignoreCase = true) } ||
                        el.keyFact.equals(clue, ignoreCase = true)
                    if (idx == q.correctIndex) {
                        assertTrue("Correct option must match the clue", sharesClue)
                    } else {
                        assertTrue("Distractor ${el.symbol} must not share the clue", !sharesClue)
                    }
                }
            }
        }
    }

    @Test
    fun savedPoolRequiresFourBookmarks() {
        val tooFew = PeriodicQuizEngine.generateRound(
            elements = elements,
            topic = QuizTopic.SYMBOLS_AND_NAMES,
            pool = QuizPool.SAVED,
            bookmarks = setOf(1, 6, 8),
            seed = 7,
        )
        assertTrue(tooFew.questions.isEmpty())
        assertNotNull(tooFew.error)

        val enough = PeriodicQuizEngine.generateRound(
            elements = elements,
            topic = QuizTopic.SYMBOLS_AND_NAMES,
            pool = QuizPool.SAVED,
            bookmarks = setOf(1, 6, 7, 8),
            questionCount = 8,
            seed = 7,
        )
        assertNull(enough.error)
        assertEquals(4, enough.questions.size)
    }
}
