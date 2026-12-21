package com.frerox.toolz.data.periodic

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FormulaParserTest {
    private val elementsBySymbol: Map<String, ChemicalElement> by lazy {
        val file = listOf(
            File("src/main/assets/elements.json"),
            File("app/src/main/assets/elements.json"),
        ).first { it.exists() }
        Json { ignoreUnknownKeys = true }
            .decodeFromString<PeriodicDataset>(file.readText(Charsets.UTF_8))
            .elements
            .associateBy { it.symbol }
    }

    @Test
    fun parsesSimpleNestedAndHydrateFormulas() {
        val water = FormulaParser.parse("H2O", elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals(18.015, water.result.molarMassGPerMol, 0.02)
        assertEquals(3, water.result.totalAtoms)
        assertEquals(100.0, water.result.components.sumOf { it.massPercent }, 0.01)

        val slakedLime = FormulaParser.parse("Ca(OH)2", elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals(74.093, slakedLime.result.molarMassGPerMol, 0.05)
        assertEquals(5, slakedLime.result.totalAtoms)

        val ferrocyanide = FormulaParser.parse("K4[Fe(CN)6]", elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals(368.34, ferrocyanide.result.molarMassGPerMol, 0.15)
        assertEquals(17, ferrocyanide.result.totalAtoms)

        val hydrate = FormulaParser.parse("CuSO4·5H2O", elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals(249.68, hydrate.result.molarMassGPerMol, 0.15)
        assertEquals(21, hydrate.result.totalAtoms)
        assertEquals(100.0, hydrate.result.components.sumOf { it.massPercent }, 0.01)

        val glucose = FormulaParser.parse("C6H12O6", elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals("CH2O", glucose.result.empiricalFormula)
    }

    @Test
    fun reportsClearErrorsForInvalidInput() {
        assertTrue(FormulaParser.parse("   ", elementsBySymbol) is FormulaParseOutcome.Empty)
        assertTrue(FormulaParser.parse("Qx2", elementsBySymbol) is FormulaParseOutcome.Error)
        assertTrue(FormulaParser.parse("Ca(OH2", elementsBySymbol) is FormulaParseOutcome.Error)
        assertTrue(FormulaParser.parse("CuSO4·", elementsBySymbol) is FormulaParseOutcome.Error)
    }

    @Test
    fun rejectsZeroHugeAndOverflowingCounts() {
        assertTrue(FormulaParser.parse("H0O", elementsBySymbol) is FormulaParseOutcome.Error)
        assertTrue(FormulaParser.parse("H9999999999", elementsBySymbol) is FormulaParseOutcome.Error)
        assertTrue(FormulaParser.parse("(H3)999999999", elementsBySymbol) is FormulaParseOutcome.Error)
        assertTrue(FormulaParser.parse("(H99999)99999", elementsBySymbol) is FormulaParseOutcome.Error)
        assertTrue(FormulaParser.parse("0H2O", elementsBySymbol) is FormulaParseOutcome.Error)
    }

    @Test
    fun rejectsDeepNestingAndOverlongInput() {
        val deep = "(".repeat(50) + "H" + ")".repeat(50)
        assertTrue(FormulaParser.parse(deep, elementsBySymbol) is FormulaParseOutcome.Error)
        val long = "H2O" + "C".repeat(250)
        assertTrue(FormulaParser.parse(long, elementsBySymbol) is FormulaParseOutcome.Error)
    }

    @Test
    fun empiricalFormulaUsesCanonicalHillOrder() {
        val shuffled = FormulaParser.parse("O6H12C6", elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals("CH2O", shuffled.result.empiricalFormula)
        val water = FormulaParser.parse("O H2".replace(" ", ""), elementsBySymbol) as FormulaParseOutcome.Success
        assertEquals("H2O", water.result.empiricalFormula)
    }
}
