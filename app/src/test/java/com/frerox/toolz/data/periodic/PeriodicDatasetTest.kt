package com.frerox.toolz.data.periodic

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PeriodicDatasetTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun loadDataset(): PeriodicDataset {
        val candidates = listOf(
            File("src/main/assets/elements.json"),
            File("app/src/main/assets/elements.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate elements.json from ${File(".").absolutePath}")
        val raw = file.readText(Charsets.UTF_8)
        assertFalse("elements.json must not contain em dashes", raw.contains('—'))
        return json.decodeFromString<PeriodicDataset>(raw)
    }

    @Test
    fun dataset_hasAll118ValidElementsAndNoDuplicates() {
        val dataset = loadDataset()
        val elements = dataset.elements
        assertEquals(118, elements.size)
        assertEquals((1..118).toList(), elements.map { it.atomicNumber })
        assertEquals(118, elements.map { it.symbol }.toSet().size)
        assertEquals(118, elements.map { it.name }.toSet().size)
        assertEquals(118, elements.map { it.casNumber }.toSet().size)
        assertEquals(118, elements.map { it.gridRow to it.gridCol }.toSet().size)
    }

    @Test
    fun dataset_satisfiesPhysicsChemistryAndCasInvariants() {
        val casRegex = Regex("^\\d{2,7}-\\d{2}-\\d$")
        val sublimationExceptions = setOf("As")
        val dataset = loadDataset()

        for (el in dataset.elements) {
            assertEquals("Shell sum mismatch for ${el.symbol}", el.atomicNumber, el.shells.sum())
            assertTrue("Invalid CAS for ${el.symbol}: ${el.casNumber}", casRegex.matches(el.casNumber))
            assertTrue("Period out of range for ${el.symbol}", el.period in 1..7)
            assertTrue("Grid col out of range for ${el.symbol}", el.gridCol in 1..18)
            assertTrue("Atomic mass must be positive for ${el.symbol}", el.atomicMassValue > 0.0)

            val mp = el.meltingPointK
            val bp = el.boilingPointK
            if (mp != null) assertTrue("mp <= 0 for ${el.symbol}", mp > 0.0)
            if (bp != null) assertTrue("bp <= 0 for ${el.symbol}", bp > 0.0)
            if (mp != null && bp != null && el.symbol !in sublimationExceptions) {
                assertTrue("Expected mp < bp for ${el.symbol}: mp=$mp bp=$bp", mp < bp)
            }
            el.densityGcm3?.let { assertTrue("Density <= 0 for ${el.symbol}", it > 0.0) }
            assertTrue(
                "commonOxidationStates must be subset of oxidationStates for ${el.symbol}",
                el.oxidationStates.containsAll(el.commonOxidationStates),
            )
            assertTrue("Everyday uses should not be empty for ${el.symbol}", el.everydayUses.isNotEmpty())
        }
    }

    @Test
    fun dataset_fieldsUseAllowedValuesAndNonBlankCopy() {
        val allowedCategories = PeriodicElementPalette.ALL_CATEGORIES.toSet()
        val allowedBlocks = PeriodicElementPalette.ALL_BLOCKS.toSet()
        val allowedPhases = setOf("Solid", "Liquid", "Gas")
        val allowedOccurrences = setOf("primordial", "decay", "synthetic")
        val allowedSupplyRisks = setOf("low", "moderate", "elevated", "critical", "synthetic_lab")
        for (el in loadDataset().elements) {
            assertTrue("Unknown category ${el.category} for ${el.symbol}", el.category in allowedCategories)
            assertTrue("Unknown block ${el.block} for ${el.symbol}", el.block in allowedBlocks)
            assertTrue("Unknown phase ${el.phaseStp} for ${el.symbol}", el.phaseStp in allowedPhases)
            assertTrue("Unknown occurrence ${el.occurrence} for ${el.symbol}", el.occurrence in allowedOccurrences)
            assertTrue("Unknown supply risk ${el.supplyRisk} for ${el.symbol}", el.supplyRisk in allowedSupplyRisks)
            assertTrue("Blank electron config for ${el.symbol}", el.electronConfig.isNotBlank())
            assertTrue("Blank appearance for ${el.symbol}", el.appearance.isNotBlank())
            assertTrue("Blank everyday summary for ${el.symbol}", el.everydaySummary.isNotBlank())
            assertTrue("Blank student summary for ${el.symbol}", el.studentSummary.isNotBlank())
            assertTrue("Blank key fact for ${el.symbol}", el.keyFact.isNotBlank())
            assertTrue("Blank safety tip for ${el.symbol}", el.safetyTip.isNotBlank())
            assertTrue("Blank etymology for ${el.symbol}", el.etymology.isNotBlank())
        }
    }

    @Test
    fun dataset_includesRecentCiaawAndRelativisticFixes() {
        val bySym = loadDataset().elements.associateBy { it.symbol }
        assertEquals("91.222(3)", bySym.getValue("Zr").standardAtomicWeightDisplay)
        assertEquals("157.249(2)", bySym.getValue("Gd").standardAtomicWeightDisplay)
        assertEquals("174.96669(5)", bySym.getValue("Lu").standardAtomicWeightDisplay)
        assertEquals("[206.14, 207.94]", bySym.getValue("Pb").standardAtomicWeightDisplay)
        assertEquals("interval", bySym.getValue("Pb").weightNotation)
        assertEquals(14, bySym.values.count { it.weightNotation == "interval" })

        val lr = bySym.getValue("Lr")
        assertEquals("[Rn] 5f¹⁴ 7s² 7p¹", lr.electronConfig)
        assertEquals("[266]", lr.standardAtomicWeightDisplay)

        val og = bySym.getValue("Og")
        assertEquals("Solid", og.phaseStp)
        assertTrue(og.isPhasePredicted)
        assertTrue(og.isThermalPredicted)
        assertNotNull(og.meltingPointK)
    }

    @Test
    fun beyond118Entries_areTheoreticalAndIsolated() {
        val dataset = loadDataset()
        assertTrue(dataset.beyond118.isNotEmpty())
        for (ext in dataset.beyond118) {
            assertTrue(ext.atomicNumber > 118)
            assertTrue(ext.theoretical)
        }
        assertTrue(dataset.elements.none { it.atomicNumber > 118 })
    }

    @Test
    fun bondingClassifier_handlesMetalsNobleGasesAndSpectrum() {
        val bySym = loadDataset().elements.associateBy { it.symbol }
        val (feCuLabel, _, _) = PeriodicTableRepository.classifyBonding(bySym.getValue("Fe"), bySym.getValue("Cu"))
        assertTrue("Expected metallic bonding for Fe+Cu, got $feCuLabel", feCuLabel.contains("Metallic"))

        val (heOLabel, _, _) = PeriodicTableRepository.classifyBonding(bySym.getValue("He"), bySym.getValue("O"))
        assertTrue("Expected noble non-bonding label for He+O, got $heOLabel", heOLabel.contains("non-bonding"))

        val (naClLabel, _, deltaNaCl) = PeriodicTableRepository.classifyBonding(bySym.getValue("Na"), bySym.getValue("Cl"))
        assertTrue(naClLabel.contains("ionic"))
        assertNotNull(deltaNaCl)
    }

    @Test
    fun allTilePalettes_meetWcagAAContrast() {
        for (isDark in listOf(false, true)) {
            for (cat in PeriodicElementPalette.ALL_CATEGORIES) {
                val c = PeriodicElementPalette.categoryTileColors(cat, isDark)
                val ratio = PeriodicElementPalette.contrastRatio(c.container, c.content)
                assertTrue("Category $cat dark=$isDark contrast=$ratio < 4.5", ratio >= 4.5f)
            }
            for (block in PeriodicElementPalette.ALL_BLOCKS) {
                val c = PeriodicElementPalette.blockTileColors(block, isDark)
                val ratio = PeriodicElementPalette.contrastRatio(c.container, c.content)
                assertTrue("Block $block dark=$isDark contrast=$ratio < 4.5", ratio >= 4.5f)
            }
            for (phase in ElementPhase.entries) {
                val c = PeriodicElementPalette.phaseTileColors(phase, isDark)
                val ratio = PeriodicElementPalette.contrastRatio(c.container, c.content)
                assertTrue("Phase $phase dark=$isDark contrast=$ratio < 4.5", ratio >= 4.5f)
            }
            for (t in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val warm = PeriodicElementPalette.sequentialTileColors(t, isDark, warmRamp = true)
                val cool = PeriodicElementPalette.sequentialTileColors(t, isDark, warmRamp = false)
                assertTrue(PeriodicElementPalette.contrastRatio(warm.container, warm.content) >= 4.5f)
                assertTrue(PeriodicElementPalette.contrastRatio(cool.container, cool.content) >= 4.5f)
            }
            for (radioactive in listOf(false, true)) {
                val c = PeriodicElementPalette.radioactivityTileColors(radioactive, isDark)
                assertTrue(
                    "Radioactivity $radioactive dark=$isDark contrast < 4.5",
                    PeriodicElementPalette.contrastRatio(c.container, c.content) >= 4.5f,
                )
            }
            for (risk in listOf("low", "moderate", "elevated", "critical", "synthetic_lab")) {
                val c = PeriodicElementPalette.supplyRiskTileColors(risk, isDark)
                assertTrue(
                    "Supply risk $risk dark=$isDark contrast < 4.5",
                    PeriodicElementPalette.contrastRatio(c.container, c.content) >= 4.5f,
                )
            }
            for (year in listOf(1500, 1750, 1850, 1925, 2000)) {
                val c = PeriodicElementPalette.discoveryEraTileColors(year, isDark)
                assertTrue(
                    "Discovery era $year dark=$isDark contrast < 4.5",
                    PeriodicElementPalette.contrastRatio(c.container, c.content) >= 4.5f,
                )
            }
        }
    }
}
