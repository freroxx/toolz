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

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class ConversionType {
    LENGTH, WEIGHT, TEMPERATURE, AREA, VOLUME, SPEED, TIME, DIGITAL_STORAGE,
    ENERGY, FORCE, PRESSURE, POWER, CURRENCY, ANGLE, FREQUENCY, TORQUE,
    DENSITY, DATA_RATE, FUEL_ECONOMY, VOLTAGE, ELECTRIC_CURRENT, RESISTANCE,
    ACCELERATION
}

enum class ConversionKind { LINEAR, TEMPERATURE, FUEL_ECONOMY }

data class ConverterUnitDef(
    val name: String,
    val symbol: String,
    val factorToBase: Double,
    val aliases: List<String> = emptyList()
)

data class CategoryDef(
    val type: ConversionType,
    val defaultFrom: String,
    val defaultTo: String,
    val units: List<ConverterUnitDef>,
    val kind: ConversionKind = ConversionKind.LINEAR,
    val approximate: Boolean = false
)

private fun u(name: String, symbol: String, factor: Double, vararg aliases: String) =
    ConverterUnitDef(name, symbol, factor, aliases.toList())

/**
 * Every category and unit the converter offers, with conversion factors to a
 * single base unit per category. Names that existed before this catalog keep
 * their spelling and meaning, because saved automation actions refer to
 * units by those names (for example "Meter" or "Km/h").
 */
object UnitCatalog {

    val categories: Map<ConversionType, CategoryDef> = listOf(

        CategoryDef(
            type = ConversionType.LENGTH, defaultFrom = "Meter", defaultTo = "Kilometer",
            units = listOf(
                u("Nanometer", "nm", 1e-9, "nanometre"),
                u("Micrometer", "um", 1e-6, "micrometre", "micron"),
                u("Millimeter", "mm", 0.001, "millimetre"),
                u("Centimeter", "cm", 0.01, "centimetre"),
                u("Decimeter", "dm", 0.1, "decimetre"),
                u("Meter", "m", 1.0, "metre"),
                u("Kilometer", "km", 1000.0, "kilometre"),
                u("Inch", "in", 0.0254),
                u("Foot", "ft", 0.3048, "feet"),
                u("Yard", "yd", 0.9144),
                u("Mile", "mi", 1609.344),
                u("Nautical Mile", "nmi", 1852.0),
                u("Hand", "hh", 0.1016),
                u("Link", "li", 0.201168),
                u("Rod", "rd", 5.0292),
                u("Chain", "ch", 20.1168),
                u("Furlong", "fur", 201.168),
                u("League", "lea", 4828.032),
                u("Fathom", "ftm", 1.8288),
                u("Angstrom", "A", 1e-10, "angstrom"),
                u("Point", "pt", 0.0003527777778),
                u("Pica", "pica", 0.0042333333333),
                u("Astronomical Unit", "au", 149597870700.0),
                u("Light Year", "ly", 9460730472580800.0),
                u("Parsec", "pc", 30856775814913673.0)
            )
        ),

        CategoryDef(
            type = ConversionType.WEIGHT, defaultFrom = "Kilogram", defaultTo = "Pound",
            units = listOf(
                u("Microgram", "ug", 1e-9),
                u("Milligram", "mg", 1e-6),
                u("Gram", "g", 0.001),
                u("Kilogram", "kg", 1.0),
                u("Ton", "t", 1000.0, "tonne", "metric ton"),
                u("Ounce", "oz", 0.028349523125, "ounce avoirdupois"),
                u("Pound", "lb", 0.45359237),
                u("Stone", "st", 6.35029318),
                u("Short Ton", "ton", 907.18474, "us ton"),
                u("Long Ton", "lt", 1016.0469088, "imperial ton"),
                u("Carat", "ct", 0.0002),
                u("Grain", "gr", 0.00006479891),
                u("Dram", "dr", 0.0017718451953125, "avoirdupois dram"),
                u("Pennyweight", "dwt", 0.00155517384),
                u("Troy Ounce", "ozt", 0.0311034768),
                u("Troy Pound", "lbt", 0.3732417216),
                u("Quintal", "q", 100.0),
                u("Slug", "slug", 14.5939029372)
            )
        ),

        CategoryDef(
            type = ConversionType.TEMPERATURE, defaultFrom = "Celsius", defaultTo = "Fahrenheit",
            kind = ConversionKind.TEMPERATURE,
            units = listOf(
                u("Celsius", "C", 1.0, "centigrade"),
                u("Fahrenheit", "F", 1.0),
                u("Kelvin", "K", 1.0),
                u("Rankine", "R", 1.0),
                u("Reaumur", "Re", 1.0, "réaumur")
            )
        ),

        CategoryDef(
            type = ConversionType.AREA, defaultFrom = "Sq Meter", defaultTo = "Sq Foot",
            units = listOf(
                u("Sq Millimeter", "mm2", 1e-6, "square millimeter"),
                u("Sq Centimeter", "cm2", 1e-4, "square centimeter"),
                u("Sq Meter", "m2", 1.0, "square meter"),
                u("Sq Kilometer", "km2", 1e6, "square kilometer"),
                u("Sq Inch", "in2", 0.00064516, "square inch"),
                u("Sq Foot", "ft2", 0.09290304, "square foot"),
                u("Sq Yard", "yd2", 0.83612736, "square yard"),
                u("Sq Mile", "mi2", 2589988.110336, "square mile"),
                u("Acre", "ac", 4046.8564224),
                u("Hectare", "ha", 10000.0),
                u("Are", "a", 100.0),
                u("Rood", "ro", 1011.7141056),
                u("Homestead", "hm", 647497.0272),
                u("Township", "twp", 93239571.972096, "survey township")
            )
        ),

        CategoryDef(
            type = ConversionType.VOLUME, defaultFrom = "Liter", defaultTo = "Milliliter",
            units = listOf(
                u("Cubic Millimeter", "mm3", 1e-6, "cu mm"),
                u("Milliliter", "ml", 0.001, "millilitre", "cc"),
                u("Cubic Centimeter", "cm3", 0.001, "cu cm"),
                u("Centiliter", "cl", 0.01),
                u("Deciliter", "dl", 0.1),
                u("Liter", "l", 1.0, "litre"),
                u("Kiloliter", "kl", 1000.0),
                u("Cubic Meter", "m3", 1000.0, "cu m"),
                u("Cubic Inch", "in3", 0.016387064, "cu in"),
                u("Cubic Foot", "ft3", 28.316846592, "cu ft"),
                u("Cubic Yard", "yd3", 764.554857984, "cu yd"),
                u("Gallon", "gal", 3.785411784, "us gallon"),
                u("Quart", "qt", 0.946352946, "us quart"),
                u("Pint", "pt", 0.473176473, "us pint"),
                u("Cup", "cup", 0.2365882365, "us cup"),
                u("Fluid Ounce", "fl oz", 0.0295735295625, "us fluid ounce"),
                u("Tablespoon", "tbsp", 0.0147867647825, "us tablespoon"),
                u("Teaspoon", "tsp", 0.00492892159375, "us teaspoon"),
                u("Metric Tablespoon", "tbsp (metric)", 0.015),
                u("Metric Teaspoon", "tsp (metric)", 0.005),
                u("Imperial Gill", "gi", 0.1420653125),
                u("Petroleum Barrel", "bbl", 158.987294928, "oil barrel"),
                u("Imperial Gallon", "gal (Imp)", 4.54609),
                u("Imperial Quart", "qt (Imp)", 1.1365225),
                u("Imperial Pint", "pt (Imp)", 0.56826125),
                u("Imperial Fluid Ounce", "fl oz (Imp)", 0.0284130625)
            )
        ),

        CategoryDef(
            type = ConversionType.SPEED, defaultFrom = "Km/h", defaultTo = "Miles/h",
            units = listOf(
                u("Millimeters/sec", "mm/s", 0.001),
                u("Centimeters/sec", "cm/s", 0.01),
                u("Meters/sec", "m/s", 1.0),
                u("Kilometers/sec", "km/s", 1000.0),
                u("Km/h", "km/h", 0.2777777778, "kilometers per hour"),
                u("Miles/h", "mph", 0.44704, "miles per hour"),
                u("Foot/sec", "ft/s", 0.3048),
                u("Foot/min", "ft/min", 0.00508),
                u("Inch/sec", "in/s", 0.0254),
                u("Knot", "kn", 0.5144444444, "nautical mile per hour"),
                u("Mach", "Ma", 343.0, "speed of sound at 20 degrees sea level")
            )
        ),

        CategoryDef(
            type = ConversionType.TIME, defaultFrom = "Hour", defaultTo = "Minute",
            units = listOf(
                u("Nanosecond", "ns", 1e-9),
                u("Microsecond", "us", 1e-6),
                u("Millisecond", "ms", 0.001),
                u("Second", "s", 1.0),
                u("Minute", "min", 60.0),
                u("Hour", "h", 3600.0),
                u("Day", "d", 86400.0),
                u("Week", "wk", 604800.0),
                u("Fortnight", "fn", 1209600.0),
                u("Month", "mo", 2629800.0, "average month"),
                u("Year", "y", 31557600.0, "average year"),
                u("Decade", "dec", 315576000.0),
                u("Century", "c", 3155760000.0),
                u("Millennium", "ka", 31557600000.0)
            )
        ),

        CategoryDef(
            type = ConversionType.DIGITAL_STORAGE, defaultFrom = "Megabyte", defaultTo = "Kilobyte",
            units = listOf(
                u("Bit", "bit", 1.0),
                u("Nibble", "nibble", 4.0),
                u("Byte", "B", 8.0),
                u("Kilobyte", "KiB", 8192.0, "kibibyte", "1024 bytes"),
                u("Megabyte", "MiB", 8388608.0, "mebibyte", "1024 based megabyte"),
                u("Gigabyte", "GiB", 8589934592.0, "gibibyte", "1024 based gigabyte"),
                u("Terabyte", "TiB", 8796093022208.0, "tebibyte", "1024 based terabyte"),
                u("Petabyte", "PiB", 9007199254740992.0, "pebibyte", "1024 based petabyte"),
                u("Exabyte", "EiB", 9223372036854775808.0, "exbibyte", "1024 based exabyte"),
                u("Decimal Kilobyte", "kB", 8000.0, "1000 bytes"),
                u("Decimal Megabyte", "MB", 8000000.0, "1000 based megabyte"),
                u("Decimal Gigabyte", "GB", 8000000000.0, "1000 based gigabyte"),
                u("Decimal Terabyte", "TB", 8000000000000.0, "1000 based terabyte")
            )
        ),

        CategoryDef(
            type = ConversionType.ENERGY, defaultFrom = "Kilowatt-hour", defaultTo = "Megajoule",
            units = listOf(
                u("Erg", "erg", 1e-7),
                u("Electronvolt", "eV", 1.602176634e-19),
                u("Joule", "J", 1.0),
                u("Kilojoule", "kJ", 1000.0),
                u("Megajoule", "MJ", 1e6),
                u("Gigajoule", "GJ", 1e9),
                u("Calorie", "cal", 4.184),
                u("Kilocalorie", "kcal", 4184.0),
                u("Watt-hour", "Wh", 3600.0),
                u("Kilowatt-hour", "kWh", 3600000.0),
                u("Megawatt-hour", "MWh", 3.6e9),
                u("BTU", "Btu", 1055.05585262, "british thermal unit"),
                u("Therm", "th", 105505585.262, "therm"),
                u("Foot-pound", "ftlb", 1.3558179483314004)
            )
        ),

        CategoryDef(
            type = ConversionType.FORCE, defaultFrom = "Newton", defaultTo = "Pound-force",
            units = listOf(
                u("Dyne", "dyn", 1e-5),
                u("Newton", "N", 1.0),
                u("Kilonewton", "kN", 1000.0),
                u("Meganewton", "MN", 1e6),
                u("Millinewton", "mN", 0.001),
                u("Micronewton", "uN", 1e-6),
                u("Gram-force", "gf", 0.00980665),
                u("Kilogram-force", "kgf", 9.80665),
                u("Pound-force", "lbf", 4.4482216152605),
                u("Poundal", "pdl", 0.138254954376),
                u("Kip", "kip", 4448.2216152605)
            )
        ),

        CategoryDef(
            type = ConversionType.PRESSURE, defaultFrom = "Pascal", defaultTo = "PSI",
            units = listOf(
                u("Pascal", "Pa", 1.0),
                u("Kilopascal", "kPa", 1000.0),
                u("Megapascal", "MPa", 1e6),
                u("Bar", "bar", 100000.0),
                u("Millibar", "mbar", 100.0),
                u("PSI", "psi", 6894.757293168, "pound per square inch"),
                u("Atmosphere", "atm", 101325.0),
                u("Torr", "Torr", 133.32236842105262, "mmhg"),
                u("Inch of Mercury", "inHg", 3386.389),
                u("Centimeter of Water", "cmH2O", 98.0665),
                u("Kilogram-force/cm2", "kgf/cm2", 98066.5),
                u("Foot of Water", "ftH2O", 2989.0669)
            )
        ),

        CategoryDef(
            type = ConversionType.POWER, defaultFrom = "Watt", defaultTo = "Horsepower",
            units = listOf(
                u("Erg/sec", "erg/s", 1e-7),
                u("Watt", "W", 1.0),
                u("Kilowatt", "kW", 1000.0),
                u("Megawatt", "MW", 1e6),
                u("Gigawatt", "GW", 1e9),
                u("Horsepower", "hp", 745.699872, "mechanical horsepower"),
                u("Metric Horsepower", "PS", 735.49875, "ps"),
                u("Foot-pound/min", "ftlb/min", 0.0225969658),
                u("BTU/hour", "Btu/h", 0.293071070172),
                u("Calorie/sec", "cal/s", 4.184),
                u("Kilocalorie/hour", "kcal/h", 1.1622222222)
            )
        ),

        CategoryDef(
            type = ConversionType.ANGLE, defaultFrom = "Degree", defaultTo = "Radian",
            units = listOf(
                u("Arcsecond", "arcsec", 1.0 / 3600.0),
                u("Arcminute", "arcmin", 1.0 / 60.0),
                u("Degree", "deg", 1.0),
                u("Milliradian", "mrad", 0.05729577951308232),
                u("Radian", "rad", 57.29577951308232),
                u("Gradius", "gon", 0.9, "gradian"),
                u("Sign", "sign", 30.0),
                u("Octant", "oct", 45.0),
                u("Sextant", "sext", 60.0),
                u("Quadrant", "quad", 90.0),
                u("Turn", "turn", 360.0, "revolution")
            )
        ),

        CategoryDef(
            type = ConversionType.FREQUENCY, defaultFrom = "Hertz", defaultTo = "Kilohertz",
            units = listOf(
                u("Millihertz", "mHz", 0.001),
                u("Hertz", "Hz", 1.0),
                u("Kilohertz", "kHz", 1000.0),
                u("Megahertz", "MHz", 1e6),
                u("Gigahertz", "GHz", 1e9),
                u("Terahertz", "THz", 1e12),
                u("RPM", "rpm", 1.0 / 60.0, "revolutions per minute")
            )
        ),

        CategoryDef(
            type = ConversionType.TORQUE, defaultFrom = "Newton Meter", defaultTo = "Pound-force Foot",
            units = listOf(
                u("Dyne Centimeter", "dyn cm", 1e-7),
                u("Newton Centimeter", "N cm", 0.01),
                u("Newton Meter", "N m", 1.0),
                u("Kilonewton Meter", "kN m", 1000.0),
                u("Kilogram-force Centimeter", "kgf cm", 0.0980665),
                u("Kilogram-force Meter", "kgf m", 9.80665),
                u("Pound-force Inch", "lbf in", 0.112984829027616),
                u("Pound-force Foot", "lbf ft", 1.3558179483314004),
                u("Ounce-force Inch", "ozf in", 0.007061551814226)
            )
        ),

        CategoryDef(
            type = ConversionType.DENSITY, defaultFrom = "Kilogram/Cubic Meter", defaultTo = "Gram/Cubic Centimeter",
            units = listOf(
                u("Gram/Cubic Meter", "g/m3", 0.001),
                u("Kilogram/Cubic Meter", "kg/m3", 1.0),
                u("Gram/Liter", "g/l", 1.0),
                u("Kilogram/Liter", "kg/l", 1000.0),
                u("Gram/Cubic Centimeter", "g/cm3", 1000.0),
                u("Pound/Cubic Foot", "lb/ft3", 16.01846337),
                u("Ounce/Cubic Inch", "oz/in3", 1729.994044),
                u("Pound/Cubic Inch", "lb/in3", 27679.9047),
                u("Slug/Cubic Foot", "slug/ft3", 515.3788187),
                u("Ton/Cubic Meter", "t/m3", 1000.0)
            )
        ),

        CategoryDef(
            type = ConversionType.DATA_RATE, defaultFrom = "Megabit/sec", defaultTo = "Megabyte/sec",
            units = listOf(
                u("Bit/sec", "bps", 1.0),
                u("Byte/sec", "B/s", 8.0),
                u("Kilobit/sec", "kbps", 1000.0),
                u("Megabit/sec", "Mbps", 1e6),
                u("Gigabit/sec", "Gbps", 1e9),
                u("Terabit/sec", "Tbps", 1e12),
                u("Kilobyte/sec", "kB/s", 8000.0),
                u("Megabyte/sec", "MB/s", 8e6),
                u("Gigabyte/sec", "GB/s", 8e9),
                u("Kibibit/sec", "Kibps", 1024.0),
                u("Mebibit/sec", "Mibps", 1048576.0),
                u("Gibibit/sec", "Gibps", 1073741824.0)
            )
        ),

        CategoryDef(
            type = ConversionType.FUEL_ECONOMY, defaultFrom = "Kilometers/Liter", defaultTo = "Liters/100km",
            kind = ConversionKind.FUEL_ECONOMY,
            units = listOf(
                u("Miles/Gallon", "mpg (US)", 0.4251437074, "mpg"),
                u("Miles/Gallon Imperial", "mpg (Imp)", 0.354006189934647),
                u("Kilometers/Liter", "km/l", 1.0, "km per liter"),
                u("Kilometers/Gallon (US)", "km/gal", 1.609344 / 3.785411784),
                u("Liters/100km", "l/100km", 1.0, "liters per 100 kilometers"),
                u("Liters/Kilometer", "l/km", 1.0, "liters per kilometer")
            )
        ),

        CategoryDef(
            type = ConversionType.VOLTAGE, defaultFrom = "Volt", defaultTo = "Millivolt",
            units = listOf(
                u("Nanovolt", "nV", 1e-9),
                u("Microvolt", "uV", 1e-6),
                u("Millivolt", "mV", 0.001),
                u("Volt", "V", 1.0),
                u("Kilovolt", "kV", 1000.0),
                u("Megavolt", "MV", 1e6),
                u("Abvolt", "abV", 1e-8),
                u("Statvolt", "statV", 299.792458)
            )
        ),

        CategoryDef(
            type = ConversionType.ELECTRIC_CURRENT, defaultFrom = "Ampere", defaultTo = "Milliampere",
            units = listOf(
                u("Nanoampere", "nA", 1e-9),
                u("Microampere", "uA", 1e-6),
                u("Milliampere", "mA", 0.001),
                u("Ampere", "A", 1.0, "amp"),
                u("Kiloampere", "kA", 1000.0),
                u("Abampere", "abA", 10.0),
                u("Statampere", "statA", 3.3356409519815204e-10)
            )
        ),

        CategoryDef(
            type = ConversionType.RESISTANCE, defaultFrom = "Ohm", defaultTo = "Kilohm",
            units = listOf(
                u("Microohm", "uohm", 1e-6),
                u("Milliohm", "mohm", 0.001),
                u("Ohm", "ohm", 1.0),
                u("Kilohm", "kohm", 1000.0, "kiloohm"),
                u("Megaohm", "Mohm", 1e6, "megohm"),
                u("Gigaohm", "Gohm", 1e9, "gigaohm")
            )
        ),

        CategoryDef(
            type = ConversionType.ACCELERATION, defaultFrom = "Meter/Sq Second", defaultTo = "Standard Gravity",
            units = listOf(
                u("Millimeter/Sq Second", "mm/s2", 0.001),
                u("Centimeter/Sq Second", "cm/s2", 0.01),
                u("Meter/Sq Second", "m/s2", 1.0),
                u("Kilometer/Sq Hour", "km/h2", 1.0 / 12960.0),
                u("Inch/Sq Second", "in/s2", 0.0254),
                u("Foot/Sq Second", "ft/s2", 0.3048),
                u("Mile/Sq Hour", "mi/h2", 1609.344 / 12960000.0),
                u("Galileo", "Gal", 0.01, "centimeter per second squared"),
                u("Standard Gravity", "g", 9.80665, "g0")
            )
        ),

        currencyCategory()
    ).associateBy { it.type }

    private fun currencyCategory(): CategoryDef {
        // Fixed demonstration rates, expressed as units per 1 USD. The
        // converter labels these as approximate everywhere they appear.
        val perUsd = linkedMapOf(
            "USD" to 1.0, "EUR" to 0.92, "GBP" to 0.79, "JPY" to 150.0,
            "AUD" to 1.52, "CAD" to 1.35, "CHF" to 0.88, "CNY" to 7.19,
            "INR" to 82.90, "BRL" to 4.97, "RUB" to 92.50, "KRW" to 1330.0,
            "SGD" to 1.34, "NZD" to 1.63, "MXN" to 17.10, "HKD" to 7.82,
            "IDR" to 15600.0, "TRY" to 31.00, "SAR" to 3.75, "AED" to 3.67,
            "SEK" to 10.50, "NOK" to 10.70, "DKK" to 6.87, "PLN" to 3.99,
            "CZK" to 23.20, "HUF" to 355.0, "ZAR" to 18.20, "ILS" to 3.65,
            "PHP" to 56.0, "THB" to 35.50, "MYR" to 4.68, "TWD" to 31.40,
            "CLP" to 950.0, "COP" to 3900.0, "PEN" to 3.75, "ARS" to 860.0,
            "EGP" to 48.0, "NGN" to 1550.0, "KES" to 129.0, "QAR" to 3.64,
            "KWD" to 0.308, "OMR" to 0.385, "BHD" to 0.376, "JOD" to 0.709
        )
        return CategoryDef(
            type = ConversionType.CURRENCY, defaultFrom = "USD", defaultTo = "EUR",
            approximate = true,
            units = perUsd.entries.map { (code, rate) -> u(code, code, 1.0 / rate) }
        )
    }

    fun category(type: ConversionType): CategoryDef = categories.getValue(type)

    fun units(type: ConversionType): List<ConverterUnitDef> = category(type).units

    fun unit(type: ConversionType, name: String): ConverterUnitDef? =
        units(type).firstOrNull { it.name == name }

    fun convert(type: ConversionType, value: Double, from: String, to: String): Double {
        if (from == to) return value
        val def = category(type)
        return when (def.kind) {
            ConversionKind.TEMPERATURE -> fromCelsius(toCelsius(from, value), to)
            ConversionKind.FUEL_ECONOMY -> fuelFromBase(to, fuelToBase(from, value))
            ConversionKind.LINEAR -> {
                val fromFactor = unit(type, from)?.factorToBase ?: return value
                val toFactor = unit(type, to)?.factorToBase ?: return value
                value * fromFactor / toFactor
            }
        }
    }

    /** Multiplier for a linear category, or null for temperature and fuel categories. */
    fun multiplier(type: ConversionType, from: String, to: String): Double? {
        if (category(type).kind != ConversionKind.LINEAR) return null
        val result = convert(type, 1.0, from, to)
        return result.takeIf { it.isFinite() }
    }

    fun search(type: ConversionType, query: String): List<ConverterUnitDef> {
        val q = normalize(query).trim()
        if (q.isEmpty()) return units(type)
        return units(type).filter { def ->
            normalize(def.name).contains(q) ||
                normalize(def.symbol).contains(q) ||
                def.aliases.any { normalize(it).contains(q) }
        }
    }

    internal fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        val stripped = decomposed.replace(Regex("\\p{Mn}+"), "")
        return stripped.lowercase(Locale.ROOT)
    }

    private fun toCelsius(from: String, value: Double): Double = when (from) {
        "Celsius" -> value
        "Fahrenheit" -> (value - 32.0) * 5.0 / 9.0
        "Kelvin" -> value - 273.15
        "Rankine" -> (value - 491.67) * 5.0 / 9.0
        "Reaumur" -> value * 5.0 / 4.0
        else -> value
    }

    private fun fromCelsius(celsius: Double, to: String): Double = when (to) {
        "Celsius" -> celsius
        "Fahrenheit" -> celsius * 9.0 / 5.0 + 32.0
        "Kelvin" -> celsius + 273.15
        "Rankine" -> celsius * 9.0 / 5.0 + 491.67
        "Reaumur" -> celsius * 4.0 / 5.0
        else -> celsius
    }

    // Fuel economy converts through kilometers per liter. Liters/100km and
    // Liters/Kilometer are consumption figures, so they invert the base.
    private fun fuelToBase(from: String, value: Double): Double = when (from) {
        "Liters/100km" -> if (value == 0.0) Double.POSITIVE_INFINITY else 100.0 / value
        "Liters/Kilometer" -> if (value == 0.0) Double.POSITIVE_INFINITY else 1.0 / value
        else -> value * (unit(ConversionType.FUEL_ECONOMY, from)?.factorToBase ?: 1.0)
    }

    private fun fuelFromBase(to: String, baseKmPerLiter: Double): Double = when (to) {
        "Liters/100km" -> if (baseKmPerLiter == 0.0) Double.POSITIVE_INFINITY else 100.0 / baseKmPerLiter
        "Liters/Kilometer" -> if (baseKmPerLiter == 0.0) Double.POSITIVE_INFINITY else 1.0 / baseKmPerLiter
        else -> baseKmPerLiter / (unit(ConversionType.FUEL_ECONOMY, to)?.factorToBase ?: 1.0)
    }
}

/**
 * Plain, machine readable formatting for a conversion result. No grouping
 * separators, because callers may parse the string back as a number.
 * Small and large magnitudes use scientific notation so nothing rounds
 * to a misleading zero.
 */
internal fun formatConversionValue(value: Double): String {
    if (!value.isFinite()) return ""
    if (value == 0.0) return "0"
    val magnitude = abs(value)
    return if (magnitude in 0.0001..1e15) {
        if (value % 1.0 == 0.0 && magnitude < 1e15) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.10f", value).trimEnd('0').trimEnd('.')
        }
    } else {
        val text = String.format(Locale.US, "%.6e", value)
        val parts = text.split("e")
        val mantissa = parts[0].trimEnd('0').trimEnd('.')
        mantissa + "e" + parts.getOrNull(1)
    }
}

/**
 * Keeps ASCII digits, one decimal separator (dot or comma), a leading minus
 * sign, and one exponent part. Formatted output uses scientific notation for
 * extreme magnitudes, so exponent text must survive a round trip here.
 */
internal fun sanitizeNumericInput(raw: String): String {
    val out = StringBuilder()
    var seenDot = false
    var seenExponent = false
    for (ch in raw.trim()) {
        when {
            ch in '0'..'9' -> out.append(ch)
            (ch == '.' || ch == ',') && !seenDot && !seenExponent -> {
                out.append('.')
                seenDot = true
            }
            ch == '-' && (out.isEmpty() || out.last() == 'e') -> out.append(ch)
            ch == '+' && out.lastOrNull() == 'e' -> out.append(ch)
            (ch == 'e' || ch == 'E') && !seenExponent && out.any { it in '0'..'9' } -> {
                out.append('e')
                seenExponent = true
            }
        }
        if (out.length >= 24) break
    }
    return out.toString()
}

/** Step size for the plus and minus buttons: grows with the size of the current value. */
internal fun nudgeStep(value: Double): Double {
    val magnitude = abs(value)
    if (magnitude == 0.0) return 1.0
    val exponent = floor(log10(magnitude)).toInt()
    return 10.0.pow(maxOf(-1, exponent - 1).coerceAtMost(6))
}
