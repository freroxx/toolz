package com.frerox.toolz.data.periodic

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PeriodicRepositoryTest {
    private val bySymbol: Map<String, ChemicalElement> by lazy {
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
    fun measuredElementPhasesFollowMeltAndBoil() {
        val fe = bySymbol.getValue("Fe")
        assertEquals(ElementPhase.SOLID, PeriodicTableRepository.phaseAtTemperature(fe, 298.15))
        assertEquals(ElementPhase.SOLID, PeriodicTableRepository.phaseAtTemperature(fe, 1600.0))
        assertEquals(ElementPhase.LIQUID, PeriodicTableRepository.phaseAtTemperature(fe, 2000.0))
        assertEquals(ElementPhase.GAS, PeriodicTableRepository.phaseAtTemperature(fe, 4000.0))
    }

    @Test
    fun predictedMeltWithoutBoilStaysUnknownAboveMelt() {
        // Fm and Og carry predicted melting points and no boiling point, so
        // claiming a liquid range above the melt would fabricate data.
        val fm = bySymbol.getValue("Fm")
        assertEquals(true, fm.isThermalPredicted)
        assertEquals(ElementPhase.SOLID, PeriodicTableRepository.phaseAtTemperature(fm, 1000.0))
        assertEquals(ElementPhase.UNKNOWN, PeriodicTableRepository.phaseAtTemperature(fm, 4000.0))

        val og = bySymbol.getValue("Og")
        assertEquals(ElementPhase.SOLID, PeriodicTableRepository.phaseAtTemperature(og, 298.15))
        // Og also carries a predicted boiling point (450 K), so its predicted
        // liquid range and gas above it follow the predicted data as stored.
        assertEquals(ElementPhase.LIQUID, PeriodicTableRepository.phaseAtTemperature(og, 400.0))
        assertEquals(ElementPhase.GAS, PeriodicTableRepository.phaseAtTemperature(og, 1000.0))
    }

    @Test
    fun temperatureConversionAndWeightFormatting() {
        assertEquals(0.0, PeriodicTableRepository.convertFromKelvin(273.15, TempUnit.CELSIUS), 1e-9)
        assertEquals(100.0, PeriodicTableRepository.convertFromKelvin(373.15, TempUnit.CELSIUS), 1e-9)
        assertEquals(212.0, PeriodicTableRepository.convertFromKelvin(373.15, TempUnit.FAHRENHEIT), 1e-9)
        assertEquals(373.15, PeriodicTableRepository.convertFromKelvin(373.15, TempUnit.KELVIN), 1e-9)

        val pb = bySymbol.getValue("Pb")
        assertEquals("[206.14, 207.94]", PeriodicTableRepository.formatWeight(pb, MassDisplayMode.STANDARD_CIAAW))
        assertEquals("207.20", PeriodicTableRepository.formatWeight(pb, MassDisplayMode.SIMPLIFIED_2DP))
        assertEquals("Unknown", PeriodicTableRepository.formatTemperature(null, TempUnit.CELSIUS))
        assertEquals("Negligible", PeriodicTableRepository.formatPpm(0.0))
    }
}
