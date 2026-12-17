package com.frerox.toolz.ui.screens.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitConverterTest {

    @Test
    fun catalogCoversEveryCategory() {
        assertEquals(ConversionType.entries.size, UnitCatalog.categories.size)
        ConversionType.entries.forEach { type ->
            assertTrue("$type has units", UnitCatalog.units(type).isNotEmpty())
            val def = UnitCatalog.category(type)
            assertTrue("$type defaultFrom exists", UnitCatalog.unit(type, def.defaultFrom) != null)
            assertTrue("$type defaultTo exists", UnitCatalog.unit(type, def.defaultTo) != null)
        }
    }

    @Test
    fun legacyUnitNamesStillExist() {
        val legacy = mapOf(
            ConversionType.LENGTH to listOf("Millimeter", "Centimeter", "Meter", "Kilometer", "Inch", "Foot", "Yard", "Mile"),
            ConversionType.WEIGHT to listOf("Milligram", "Gram", "Kilogram", "Ounce", "Pound", "Stone", "Ton"),
            ConversionType.TEMPERATURE to listOf("Celsius", "Fahrenheit", "Kelvin"),
            ConversionType.AREA to listOf("Sq Meter", "Sq Kilometer", "Sq Foot", "Sq Mile", "Acre", "Hectare"),
            ConversionType.VOLUME to listOf("Milliliter", "Liter", "Cubic Meter", "Gallon", "Quart", "Pint", "Cup"),
            ConversionType.SPEED to listOf("Meters/sec", "Km/h", "Miles/h", "Knot", "Mach"),
            ConversionType.TIME to listOf("Second", "Minute", "Hour", "Day", "Week", "Month", "Year"),
            ConversionType.DIGITAL_STORAGE to listOf("Bit", "Byte", "Kilobyte", "Megabyte", "Gigabyte", "Terabyte", "Petabyte"),
            ConversionType.ENERGY to listOf("Joule", "Kilojoule", "Calorie", "Kilocalorie", "Watt-hour", "Kilowatt-hour", "Electronvolt"),
            ConversionType.FORCE to listOf("Newton", "Kilonewton", "Dyne", "Pound-force", "Gram-force", "Kilogram-force"),
            ConversionType.PRESSURE to listOf("Pascal", "Kilopascal", "Bar", "Millibar", "PSI", "Atmosphere", "Torr"),
            ConversionType.POWER to listOf("Watt", "Kilowatt", "Megawatt", "Horsepower", "Foot-pound/min", "BTU/hour"),
            ConversionType.CURRENCY to listOf("USD", "EUR", "GBP", "JPY")
        )
        legacy.forEach { (type, names) ->
            val available = UnitCatalog.units(type).map { it.name }
            names.forEach { name -> assertTrue("$type missing $name", name in available) }
        }
    }

    @Test
    fun lengthConversions() {
        assertEquals(1000.0, UnitCatalog.convert(ConversionType.LENGTH, 1.0, "Meter", "Millimeter"), 1e-9)
        assertEquals(1609.344, UnitCatalog.convert(ConversionType.LENGTH, 1.0, "Mile", "Meter"), 1e-9)
        assertEquals(2.54, UnitCatalog.convert(ConversionType.LENGTH, 1.0, "Inch", "Centimeter"), 1e-9)
    }

    @Test
    fun temperatureConversions() {
        assertEquals(212.0, UnitCatalog.convert(ConversionType.TEMPERATURE, 100.0, "Celsius", "Fahrenheit"), 1e-9)
        assertEquals(0.0, UnitCatalog.convert(ConversionType.TEMPERATURE, 32.0, "Fahrenheit", "Celsius"), 1e-9)
        assertEquals(-273.15, UnitCatalog.convert(ConversionType.TEMPERATURE, 0.0, "Kelvin", "Celsius"), 1e-9)
        assertEquals(0.0, UnitCatalog.convert(ConversionType.TEMPERATURE, 491.67, "Rankine", "Celsius"), 1e-9)
        assertEquals(80.0, UnitCatalog.convert(ConversionType.TEMPERATURE, 100.0, "Celsius", "Reaumur"), 1e-9)
        assertEquals(-40.0, UnitCatalog.convert(ConversionType.TEMPERATURE, -40.0, "Celsius", "Fahrenheit"), 1e-9)
    }

    @Test
    fun fuelEconomyInverts() {
        assertEquals(12.5, UnitCatalog.convert(ConversionType.FUEL_ECONOMY, 8.0, "Liters/100km", "Kilometers/Liter"), 1e-9)
        assertEquals(8.0, UnitCatalog.convert(ConversionType.FUEL_ECONOMY, 12.5, "Kilometers/Liter", "Liters/100km"), 1e-9)
        val mpg = UnitCatalog.convert(ConversionType.FUEL_ECONOMY, 10.0, "Kilometers/Liter", "Miles/Gallon")
        assertEquals(23.5214583, mpg, 1e-6)
    }

    @Test
    fun currencyAndDigitalConversions() {
        assertEquals(150.0, UnitCatalog.convert(ConversionType.CURRENCY, 1.0, "USD", "JPY"), 1e-9)
        assertEquals(1024.0, UnitCatalog.convert(ConversionType.DIGITAL_STORAGE, 1.0, "Kilobyte", "Byte"), 1e-9)
        assertEquals(8000.0, UnitCatalog.convert(ConversionType.DIGITAL_STORAGE, 1.0, "Decimal Kilobyte", "Bit"), 1e-9)
    }

    @Test
    fun searchMatchesNameSymbolAndAlias() {
        assertTrue(UnitCatalog.search(ConversionType.LENGTH, "meter").any { it.name == "Meter" })
        assertTrue(UnitCatalog.search(ConversionType.SPEED, "km/h").any { it.name == "Km/h" })
        assertTrue(UnitCatalog.search(ConversionType.TEMPERATURE, "reaumur").any { it.name == "Reaumur" })
        assertTrue(UnitCatalog.search(ConversionType.LENGTH, "zzz").isEmpty())
    }

    @Test
    fun formattingKeepsSmallValuesReadable() {
        assertEquals("2.5", formatConversionValue(2.5))
        assertEquals("1000", formatConversionValue(1000.0))
        assertEquals("0", formatConversionValue(0.0))
        val tiny = formatConversionValue(1e-7)
        assertTrue("tiny value should not round to 0: $tiny", tiny != "0" && tiny.contains("e"))
        assertEquals("", formatConversionValue(Double.POSITIVE_INFINITY))
    }

    @Test
    fun sanitizeKeepsMinusDotAndDigits() {
        assertEquals("-12.53", sanitizeNumericInput("-12.5.3a"))
        assertEquals("", sanitizeNumericInput("abc"))
        assertEquals("12", sanitizeNumericInput("1-2"))
        assertEquals("-40", sanitizeNumericInput("-40"))
        assertEquals("1.5", sanitizeNumericInput("1,5"))
        assertEquals("1e3", sanitizeNumericInput("1e3"))
        assertEquals("1e-07", sanitizeNumericInput("1e-07"))
        assertEquals("1.234568e+17", sanitizeNumericInput("1.234568e+17"))
        assertEquals("1e-07", sanitizeNumericInput(formatConversionValue(1e-7)))
    }

    @Test
    fun cubicMillimeterIsNotMilliliter() {
        assertEquals(1e-6, UnitCatalog.convert(ConversionType.VOLUME, 1.0, "Cubic Millimeter", "Liter"), 1e-12)
        assertEquals(1000000.0, UnitCatalog.convert(ConversionType.VOLUME, 1.0, "Liter", "Cubic Millimeter"), 1e-6)
    }

    @Test
    fun viewModelConvertsBothWays() {
        val vm = UnitConverterViewModel()
        assertEquals("Meter", vm.uiState.value.fromUnit)
        assertEquals("Kilometer", vm.uiState.value.toUnit)
        assertEquals("0.001", vm.uiState.value.outputValue)

        vm.onInputValueChange("2.5")
        assertEquals("0.0025", vm.uiState.value.outputValue)

        vm.onOutputValueChange("1")
        assertEquals("1000", vm.uiState.value.inputValue)
    }

    @Test
    fun viewModelNegativeTemperature() {
        val vm = UnitConverterViewModel()
        vm.onTypeChange(ConversionType.TEMPERATURE)
        vm.onInputValueChange("-40")
        assertEquals("-40", vm.uiState.value.inputValue)
        assertEquals("-40", vm.uiState.value.outputValue)
    }

    @Test
    fun viewModelMatchesAutomationContract() {
        val vm = UnitConverterViewModel()
        vm.onTypeChange(ConversionType.LENGTH)
        vm.onFromUnitChange("Meter")
        vm.onToUnitChange("Mile")
        vm.onInputValueChange("2.5")
        val state = vm.uiState.value
        assertEquals(2.5, state.inputValue.toDoubleOrNull() ?: -1.0, 0.0)
        val parsed = state.outputValue.toDoubleOrNull()
        assertTrue("output must stay parseable: ${state.outputValue}", parsed != null && parsed.isFinite())
        assertEquals(2.5 / 1609.344, parsed ?: 0.0, 1e-9)
    }

    @Test
    fun viewModelAllResultsCoverCategory() {
        val vm = UnitConverterViewModel()
        val rows = vm.uiState.value.allResults
        assertEquals(UnitCatalog.units(ConversionType.LENGTH).size, rows.size)
        val km = rows.first { it.name == "Kilometer" }
        assertEquals("0.001", km.valueText)
    }

    @Test
    fun nudgeSteps() {
        val vm = UnitConverterViewModel()
        vm.onInputValueChange("10")
        vm.nudgeInput(1)
        assertEquals("11", vm.uiState.value.inputValue)
        vm.nudgeInput(-1)
        assertEquals("10", vm.uiState.value.inputValue)
    }

    @Test
    fun invalidInputIsFlaggedNotConverted() {
        val vm = UnitConverterViewModel()
        vm.onInputValueChange("-")
        assertTrue(vm.uiState.value.inputError)
        assertEquals(false, vm.uiState.value.outputError)
        assertEquals("", vm.uiState.value.outputValue)
        assertTrue(vm.uiState.value.allResults.all { it.valueText == null })
    }

    @Test
    fun invalidOutputInputIsFlaggedOnOutputField() {
        val vm = UnitConverterViewModel()
        vm.onOutputValueChange("-")
        assertTrue(vm.uiState.value.outputError)
        assertEquals(false, vm.uiState.value.inputError)
    }

    @Test
    fun zeroFuelConsumptionIsUndefinedNotBlank() {
        val vm = UnitConverterViewModel()
        vm.onTypeChange(ConversionType.FUEL_ECONOMY)
        vm.onInputValueChange("0")
        val state = vm.uiState.value
        assertTrue(state.hasUndefinedResult)
        assertEquals("", state.outputValue)
        assertEquals("0", state.allResults.first { it.name == "Kilometers/Liter" }.valueText)
        assertEquals(null, state.allResults.first { it.name == "Liters/100km" }.valueText)
    }
}
