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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

enum class ConversionType {
    LENGTH, WEIGHT, TEMPERATURE, AREA, VOLUME, SPEED, TIME, DIGITAL_STORAGE,
    ENERGY, FORCE, PRESSURE, POWER, CURRENCY, ANGLE, FREQUENCY, TORQUE,
    DENSITY, DATA_RATE, FUEL_ECONOMY, VOLTAGE, ELECTRIC_CURRENT, RESISTANCE,
    ACCELERATION,
    CAPACITANCE, INDUCTANCE, ELECTRIC_CHARGE, CONDUCTANCE,
    MAGNETIC_FLUX, MAGNETIC_FIELD,
    ILLUMINANCE, LUMINANCE, RADIATION_DOSE, RADIOACTIVITY,
    DYNAMIC_VISCOSITY, KINEMATIC_VISCOSITY, FLOW_RATE, MASS_FLOW_RATE,
    CONCENTRATION, TYPOGRAPHY, ANGULAR_VELOCITY, THERMAL_CONDUCTIVITY,
    SPECIFIC_HEAT, SURFACE_TENSION, METRIC_PREFIX
}

enum class CategoryGroup {
    COMMON,
    MECHANICS,
    THERMAL_FLUIDS,
    ELECTRICITY_MAGNETISM,
    LIGHT_RADIATION,
    COMPUTING_TYPOGRAPHY,
    OTHER
}

enum class ConversionKind { LINEAR, TEMPERATURE, FUEL_ECONOMY }

enum class ConversionPrecision { AUTO, DECIMALS_2, DECIMALS_4, DECIMALS_6, SCIENTIFIC }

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
    val approximate: Boolean = false,
    val group: CategoryGroup = CategoryGroup.COMMON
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
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Femtometer", "fm", 1e-15, "fermi", "femtometre"),
                u("Picometer", "pm", 1e-12, "picometre"),
                u("Angstrom", "A", 1e-10, "angstrom", "Å"),
                u("Nanometer", "nm", 1e-9, "nanometre"),
                u("Micrometer", "um", 1e-6, "micrometre", "micron", "µm"),
                u("Mil", "mil", 0.0000254, "thou"),
                u("Millimeter", "mm", 0.001, "millimetre"),
                u("Centimeter", "cm", 0.01, "centimetre"),
                u("Decimeter", "dm", 0.1, "decimetre"),
                u("Meter", "m", 1.0, "metre"),
                u("Decameter", "dam", 10.0, "dekameter"),
                u("Hectometer", "hm", 100.0, "hectometre"),
                u("Kilometer", "km", 1000.0, "kilometre"),
                u("Megameter", "Mm", 1e6, "megametre"),
                u("Inch", "in", 0.0254),
                u("Hand", "hh", 0.1016),
                u("Link", "li", 0.201168),
                u("Foot", "ft", 0.3048, "feet"),
                u("US Survey Foot", "ft (US)", 1200.0 / 3937.0),
                u("Yard", "yd", 0.9144),
                u("Fathom", "ftm", 1.8288),
                u("Rod", "rd", 5.0292, "perch", "pole"),
                u("Chain", "ch", 20.1168),
                u("Cable", "cb", 185.2, "nautical cable"),
                u("Furlong", "fur", 201.168),
                u("Mile", "mi", 1609.344, "statute mile"),
                u("Nautical Mile", "nmi", 1852.0, "NM"),
                u("League", "lea", 4828.032),
                u("Point", "pt", 0.0003527777778),
                u("Pica", "pica", 0.0042333333333),
                u("Astronomical Unit", "au", 149597870700.0),
                u("Light Year", "ly", 9460730472580800.0),
                u("Parsec", "pc", 30856775814913673.0),
                u("Kiloparsec", "kpc", 3.0856775814913673e19),
                u("Megaparsec", "Mpc", 3.0856775814913673e22)
            )
        ),

        CategoryDef(
            type = ConversionType.WEIGHT, defaultFrom = "Kilogram", defaultTo = "Pound",
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Atomic Mass Unit", "u", 1.6605390666e-27, "dalton", "Da"),
                u("Picogram", "pg", 1e-15),
                u("Nanogram", "ng", 1e-12),
                u("Microgram", "ug", 1e-9, "µg"),
                u("Milligram", "mg", 1e-6),
                u("Grain", "gr", 0.00006479891),
                u("Carat", "ct", 0.0002),
                u("Gram", "g", 0.001),
                u("Pennyweight", "dwt", 0.00155517384),
                u("Dram", "dr", 0.0017718451953125, "avoirdupois dram"),
                u("Ounce", "oz", 0.028349523125, "ounce avoirdupois"),
                u("Troy Ounce", "ozt", 0.0311034768),
                u("Troy Pound", "lbt", 0.3732417216),
                u("Pound", "lb", 0.45359237, "lbs"),
                u("Kilogram", "kg", 1.0, "kilo"),
                u("Stone", "st", 6.35029318),
                u("Slug", "slug", 14.5939029372),
                u("US Hundredweight", "cwt (US)", 45.359237),
                u("Imperial Hundredweight", "cwt (UK)", 50.80234544),
                u("Quintal", "q", 100.0),
                u("Kip Mass", "kip", 453.59237),
                u("Short Ton", "ton", 907.18474, "us ton"),
                u("Ton", "t", 1000.0, "tonne", "metric ton"),
                u("Long Ton", "lt", 1016.0469088, "imperial ton"),
                u("Earth Mass", "M⊕", 5.9722e24),
                u("Solar Mass", "M☉", 1.98847e30)
            )
        ),

        CategoryDef(
            type = ConversionType.TEMPERATURE, defaultFrom = "Celsius", defaultTo = "Fahrenheit",
            kind = ConversionKind.TEMPERATURE,
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Celsius", "°C", 1.0, "centigrade", "C"),
                u("Fahrenheit", "°F", 1.0, "F"),
                u("Kelvin", "K", 1.0),
                u("Rankine", "°R", 1.0, "R"),
                u("Reaumur", "°Ré", 1.0, "réaumur", "Re"),
                u("Delisle", "°De", 1.0),
                u("Newton Scale", "°N", 1.0),
                u("Romer", "°Rø", 1.0, "rømer")
            )
        ),

        CategoryDef(
            type = ConversionType.AREA, defaultFrom = "Sq Meter", defaultTo = "Sq Foot",
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Barn", "b", 1e-28),
                u("Sq Nanometer", "nm2", 1e-18, "nm²"),
                u("Sq Micrometer", "um2", 1e-12, "µm²"),
                u("Circular Mil", "cmil", 5.06707479e-10),
                u("Sq Millimeter", "mm2", 1e-6, "square millimeter", "mm²"),
                u("Sq Centimeter", "cm2", 1e-4, "square centimeter", "cm²"),
                u("Sq Inch", "in2", 0.00064516, "square inch", "in²"),
                u("Sq Decimeter", "dm2", 0.01, "square decimeter", "dm²"),
                u("Sq Foot", "ft2", 0.09290304, "square foot", "ft²"),
                u("Sq Yard", "yd2", 0.83612736, "square yard", "yd²"),
                u("Sq Meter", "m2", 1.0, "square meter", "m²"),
                u("Tsubo", "tsubo", 3.305785124),
                u("Are", "a", 100.0),
                u("Dunam", "dunam", 1000.0),
                u("Rood", "ro", 1011.7141056),
                u("Acre", "ac", 4046.8564224),
                u("Hectare", "ha", 10000.0),
                u("Homestead", "hm", 647497.0272),
                u("Sq Kilometer", "km2", 1e6, "square kilometer", "km²"),
                u("Sq Mile", "mi2", 2589988.110336, "square mile", "mi²", "section"),
                u("Township", "twp", 93239571.972096, "survey township")
            )
        ),

        CategoryDef(
            type = ConversionType.VOLUME, defaultFrom = "Liter", defaultTo = "Milliliter",
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Nanoliter", "nL", 1e-9),
                u("Microliter", "uL", 1e-6, "µL"),
                u("Cubic Millimeter", "mm3", 1e-6, "cu mm", "mm³"),
                u("Drop", "gtt", 5e-5, "metric drop"),
                u("Milliliter", "ml", 0.001, "millilitre", "cc", "mL"),
                u("Cubic Centimeter", "cm3", 0.001, "cu cm", "cm³"),
                u("Fluid Dram", "fl dr", 0.003696691195),
                u("Teaspoon", "tsp", 0.00492892159375, "us teaspoon"),
                u("Metric Teaspoon", "tsp (metric)", 0.005),
                u("Centiliter", "cl", 0.01, "cL"),
                u("Tablespoon", "tbsp", 0.0147867647825, "us tablespoon"),
                u("Metric Tablespoon", "tbsp (metric)", 0.015),
                u("Cubic Inch", "in3", 0.016387064, "cu in", "in³"),
                u("Imperial Fluid Ounce", "fl oz (Imp)", 0.0284130625),
                u("Fluid Ounce", "fl oz", 0.0295735295625, "us fluid ounce"),
                u("Shot", "shot", 0.04436029434, "jigger"),
                u("Deciliter", "dl", 0.1, "dL"),
                u("Imperial Gill", "gi", 0.1420653125),
                u("Cup", "cup", 0.2365882365, "us cup"),
                u("Metric Cup", "cup (metric)", 0.25),
                u("Pint", "pt", 0.473176473, "us pint"),
                u("Imperial Pint", "pt (Imp)", 0.56826125),
                u("Quart", "qt", 0.946352946, "us quart"),
                u("Liter", "l", 1.0, "litre", "L"),
                u("Imperial Quart", "qt (Imp)", 1.1365225),
                u("Board Foot", "bd ft", 2.359737216),
                u("Gallon", "gal", 3.785411784, "us gallon"),
                u("Imperial Gallon", "gal (Imp)", 4.54609),
                u("Cubic Foot", "ft3", 28.316846592, "cu ft", "ft³"),
                u("Hectoliter", "hL", 100.0),
                u("Petroleum Barrel", "bbl", 158.987294928, "oil barrel"),
                u("Cubic Yard", "yd3", 764.554857984, "cu yd", "yd³"),
                u("Kiloliter", "kl", 1000.0, "kL"),
                u("Cubic Meter", "m3", 1000.0, "cu m", "m³"),
                u("Cord", "cord", 3624.556363776),
                u("Megaliter", "ML", 1e6),
                u("Acre-foot", "ac·ft", 1233481.83754752)
            )
        ),

        CategoryDef(
            type = ConversionType.SPEED, defaultFrom = "Km/h", defaultTo = "Miles/h",
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Millimeters/sec", "mm/s", 0.001),
                u("Meter/hour", "m/h", 1.0 / 3600.0),
                u("Foot/min", "ft/min", 0.00508),
                u("Centimeters/sec", "cm/s", 0.01),
                u("Meter/min", "m/min", 1.0 / 60.0),
                u("Inch/sec", "in/s", 0.0254),
                u("Km/h", "km/h", 0.2777777778, "kilometers per hour", "kph"),
                u("Foot/sec", "ft/s", 0.3048, "fps"),
                u("Miles/h", "mph", 0.44704, "miles per hour"),
                u("Knot", "kn", 0.5144444444, "nautical mile per hour", "kt"),
                u("Meters/sec", "m/s", 1.0),
                u("Kilometer/min", "km/min", 16.6666666667),
                u("Mile/min", "mi/min", 26.8224),
                u("Mach", "Ma", 343.0, "speed of sound at 20 degrees sea level"),
                u("Kilometers/sec", "km/s", 1000.0),
                u("Mile/sec", "mi/s", 1609.344),
                u("Speed of Light", "c", 299792458.0)
            )
        ),

        CategoryDef(
            type = ConversionType.TIME, defaultFrom = "Hour", defaultTo = "Minute",
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Attosecond", "as", 1e-18),
                u("Femtosecond", "fs", 1e-15),
                u("Picosecond", "ps", 1e-12),
                u("Nanosecond", "ns", 1e-9),
                u("Shake", "shake", 1e-8),
                u("Microsecond", "us", 1e-6, "µs"),
                u("Millisecond", "ms", 0.001),
                u("Second", "s", 1.0, "sec"),
                u("Minute", "min", 60.0),
                u("Hour", "h", 3600.0, "hr"),
                u("Sidereal Day", "d (sidereal)", 86164.0905),
                u("Day", "d", 86400.0),
                u("Week", "wk", 604800.0),
                u("Fortnight", "fn", 1209600.0),
                u("Lunar Month", "mo (lunar)", 2551442.89),
                u("Month", "mo", 2629800.0, "average month"),
                u("Tropical Year", "y (trop)", 31556925.19),
                u("Year", "y", 31557600.0, "julian year", "yr"),
                u("Sidereal Year", "y (sidereal)", 31558149.76),
                u("Leap Year", "y (leap)", 31622400.0),
                u("Decade", "dec", 315576000.0),
                u("Century", "c", 3155760000.0),
                u("Millennium", "ka", 31557600000.0)
            )
        ),

        CategoryDef(
            type = ConversionType.DIGITAL_STORAGE, defaultFrom = "Megabyte", defaultTo = "Kilobyte",
            group = CategoryGroup.COMPUTING_TYPOGRAPHY,
            units = listOf(
                u("Bit", "bit", 1.0, "b"),
                u("Nibble", "nibble", 4.0),
                u("Byte", "B", 8.0),
                u("Word (16-bit)", "word", 16.0),
                u("Double Word (32-bit)", "dword", 32.0),
                u("Quad Word (64-bit)", "qword", 64.0),
                u("Block (512 B)", "block", 4096.0),
                u("Decimal Kilobyte", "kB", 8000.0, "1000 bytes"),
                u("Kilobyte", "KiB", 8192.0, "kibibyte", "1024 bytes"),
                u("Sector (4 KiB)", "sector", 32768.0),
                u("Decimal Megabyte", "MB", 8e6, "1000 based megabyte"),
                u("Megabyte", "MiB", 8388608.0, "mebibyte", "1024 based megabyte"),
                u("Decimal Gigabyte", "GB", 8e9, "1000 based gigabyte"),
                u("Gigabyte", "GiB", 8589934592.0, "gibibyte", "1024 based gigabyte"),
                u("Decimal Terabyte", "TB", 8e12, "1000 based terabyte"),
                u("Terabyte", "TiB", 8796093022208.0, "tebibyte", "1024 based terabyte"),
                u("Decimal Petabyte", "PB", 8e15),
                u("Petabyte", "PiB", 9007199254740992.0, "pebibyte", "1024 based petabyte"),
                u("Decimal Exabyte", "EB", 8e18),
                u("Exabyte", "EiB", 9223372036854775808.0, "exbibyte", "1024 based exabyte"),
                u("Decimal Zettabyte", "ZB", 8e21),
                u("Zebibyte", "ZiB", 8.0 * 1024.0.pow(7)),
                u("Decimal Yottabyte", "YB", 8e24),
                u("Yobibyte", "YiB", 8.0 * 1024.0.pow(8))
            )
        ),

        CategoryDef(
            type = ConversionType.DATA_RATE, defaultFrom = "Megabit/sec", defaultTo = "Megabyte/sec",
            group = CategoryGroup.COMPUTING_TYPOGRAPHY,
            units = listOf(
                u("Bit/sec", "bps", 1.0, "baud", "Bd"),
                u("Byte/sec", "B/s", 8.0),
                u("Kilobit/sec", "kbps", 1000.0),
                u("Kibibit/sec", "Kibps", 1024.0),
                u("Kilobyte/sec", "kB/s", 8000.0),
                u("Kibibyte/sec", "KiB/s", 8192.0),
                u("Megabit/sec", "Mbps", 1e6),
                u("Mebibit/sec", "Mibps", 1048576.0),
                u("Megabyte/sec", "MB/s", 8e6),
                u("Mebibyte/sec", "MiB/s", 8388608.0),
                u("Gigabit/sec", "Gbps", 1e9),
                u("Gibibit/sec", "Gibps", 1073741824.0),
                u("Gigabyte/sec", "GB/s", 8e9),
                u("Gibibyte/sec", "GiB/s", 8589934592.0),
                u("Terabit/sec", "Tbps", 1e12),
                u("Tebibit/sec", "Tibps", 1099511627776.0),
                u("Terabyte/sec", "TB/s", 8e12),
                u("Tebibyte/sec", "TiB/s", 8796093022208.0)
            )
        ),

        CategoryDef(
            type = ConversionType.ENERGY, defaultFrom = "Kilowatt-hour", defaultTo = "Megajoule",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Electronvolt", "eV", 1.602176634e-19),
                u("Rydberg", "Ry", 2.1798723611e-18),
                u("Hartree", "Eh", 4.3597447222e-18),
                u("Megaelectronvolt", "MeV", 1.602176634e-13),
                u("Gigaelectronvolt", "GeV", 1.602176634e-10),
                u("Nanojoule", "nJ", 1e-9),
                u("Erg", "erg", 1e-7),
                u("Microjoule", "uJ", 1e-6, "µJ"),
                u("Millijoule", "mJ", 0.001),
                u("Joule", "J", 1.0),
                u("Foot-pound", "ft·lb", 1.3558179483314004, "ftlb"),
                u("Calorie", "cal", 4.184),
                u("Kilojoule", "kJ", 1000.0, "kWs"),
                u("BTU", "Btu", 1055.05585262, "british thermal unit"),
                u("Watt-hour", "Wh", 3600.0),
                u("Kilocalorie", "kcal", 4184.0, "Cal", "food calorie"),
                u("Megajoule", "MJ", 1e6),
                u("Kilowatt-hour", "kWh", 3600000.0),
                u("Therm", "th", 105505585.262),
                u("Gigajoule", "GJ", 1e9),
                u("Megawatt-hour", "MWh", 3.6e9),
                u("Ton of TNT", "tTNT", 4.184e9),
                u("Barrel of Oil Eq.", "BOE", 6.1178632e9),
                u("Terajoule", "TJ", 1e12),
                u("Kiloton of TNT", "ktTNT", 4.184e12),
                u("Megaton of TNT", "MtTNT", 4.184e15)
            )
        ),

        CategoryDef(
            type = ConversionType.FORCE, defaultFrom = "Newton", defaultTo = "Pound-force",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Piconewton", "pN", 1e-12),
                u("Nanonewton", "nN", 1e-9),
                u("Micronewton", "uN", 1e-6, "µN"),
                u("Dyne", "dyn", 1e-5),
                u("Millinewton", "mN", 0.001),
                u("Gram-force", "gf", 0.00980665),
                u("Poundal", "pdl", 0.138254954376),
                u("Ounce-force", "ozf", 0.27801385095378),
                u("Newton", "N", 1.0),
                u("Pound-force", "lbf", 4.4482216152605),
                u("Kilogram-force", "kgf", 9.80665, "kilopond", "kp"),
                u("Kilonewton", "kN", 1000.0),
                u("Sthene", "sn", 1000.0),
                u("Kip", "kip", 4448.2216152605),
                u("Short Ton-force", "tonf (US)", 8896.443230521),
                u("Metric Ton-force", "tf", 9806.65),
                u("Long Ton-force", "tonf (UK)", 9964.0164181835),
                u("Meganewton", "MN", 1e6),
                u("Giganewton", "GN", 1e9)
            )
        ),

        CategoryDef(
            type = ConversionType.PRESSURE, defaultFrom = "Pascal", defaultTo = "PSI",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Micropascal", "uPa", 1e-6, "µPa"),
                u("Millipascal", "mPa", 0.001),
                u("Barye", "Ba", 0.1, "dyn/cm2"),
                u("Pascal", "Pa", 1.0),
                u("Millimeter of Water", "mmH2O", 9.80665),
                u("Pound/Sq Foot", "psf", 47.88025898),
                u("Centimeter of Water", "cmH2O", 98.0665),
                u("Hectopascal", "hPa", 100.0),
                u("Millibar", "mbar", 100.0),
                u("Torr", "Torr", 133.32236842105262, "mmhg"),
                u("Kilopascal", "kPa", 1000.0),
                u("Foot of Water", "ftH2O", 2989.0669),
                u("Inch of Mercury", "inHg", 3386.389),
                u("PSI", "psi", 6894.757293168, "pound per square inch"),
                u("Meter of Water", "mH2O", 9806.65),
                u("Technical Atmosphere", "at", 98066.5),
                u("Kilogram-force/cm2", "kgf/cm2", 98066.5),
                u("Bar", "bar", 100000.0),
                u("Atmosphere", "atm", 101325.0),
                u("Megapascal", "MPa", 1e6),
                u("Kip/Sq Inch", "ksi", 6894757.293168),
                u("Gigapascal", "GPa", 1e9)
            )
        ),

        CategoryDef(
            type = ConversionType.POWER, defaultFrom = "Watt", defaultTo = "Horsepower",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Nanowatt", "nW", 1e-9),
                u("Microwatt", "uW", 1e-6, "µW"),
                u("Erg/sec", "erg/s", 1e-7),
                u("Milliwatt", "mW", 0.001),
                u("Foot-pound/min", "ftlb/min", 0.0225969658),
                u("BTU/hour", "Btu/h", 0.293071070172),
                u("Watt", "W", 1.0, "VA", "volt-ampere"),
                u("Kilocalorie/hour", "kcal/h", 1.1622222222),
                u("Calorie/sec", "cal/s", 4.184),
                u("Metric Horsepower", "PS", 735.49875, "ps"),
                u("Horsepower", "hp", 745.699872, "mechanical horsepower"),
                u("Electrical Horsepower", "hp (elec)", 746.0),
                u("Kilowatt", "kW", 1000.0, "kVA"),
                u("Ton of Refrigeration", "TR", 3516.852842),
                u("Boiler Horsepower", "hp (boiler)", 9809.5),
                u("Megawatt", "MW", 1e6),
                u("Gigawatt", "GW", 1e9),
                u("Terawatt", "TW", 1e12)
            )
        ),

        CategoryDef(
            type = ConversionType.ANGLE, defaultFrom = "Degree", defaultTo = "Radian",
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Microarcsecond", "uas", 1.0 / 3.6e9, "µas"),
                u("Milliarcsecond", "mas", 1.0 / 3.6e6),
                u("Arcsecond", "arcsec", 1.0 / 3600.0, "\""),
                u("Arcminute", "arcmin", 1.0 / 60.0, "'"),
                u("NATO Mil", "mil (NATO)", 360.0 / 6400.0),
                u("Milliradian", "mrad", 180.0 / (PI * 1000.0)),
                u("Gradius", "gon", 0.9, "gradian", "grad"),
                u("Degree", "deg", 1.0, "°"),
                u("Binary Degree", "brad", 360.0 / 256.0),
                u("Compass Point", "pt", 11.25),
                u("Sign", "sign", 30.0),
                u("Octant", "oct", 45.0),
                u("Radian", "rad", 180.0 / PI),
                u("Sextant", "sext", 60.0),
                u("Quadrant", "quad", 90.0),
                u("Turn", "turn", 360.0, "revolution", "circle", "rev")
            )
        ),

        CategoryDef(
            type = ConversionType.FREQUENCY, defaultFrom = "Hertz", defaultTo = "Kilohertz",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Nanohertz", "nHz", 1e-9),
                u("Microhertz", "uHz", 1e-6, "µHz"),
                u("Millihertz", "mHz", 0.001),
                u("Degree/sec", "deg/s", 1.0 / 360.0),
                u("RPM", "rpm", 1.0 / 60.0, "revolutions per minute", "BPM"),
                u("Radian/sec", "rad/s", 1.0 / (2.0 * PI)),
                u("Hertz", "Hz", 1.0),
                u("Kilohertz", "kHz", 1000.0),
                u("Megahertz", "MHz", 1e6),
                u("Gigahertz", "GHz", 1e9),
                u("Terahertz", "THz", 1e12)
            )
        ),

        CategoryDef(
            type = ConversionType.TORQUE, defaultFrom = "Newton Meter", defaultTo = "Pound-force Foot",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Dyne Centimeter", "dyn·cm", 1e-7),
                u("Micronewton Meter", "uN·m", 1e-6, "µN·m"),
                u("Millinewton Meter", "mN·m", 0.001),
                u("Ounce-force Inch", "ozf·in", 0.007061551814226),
                u("Newton Centimeter", "N·cm", 0.01),
                u("Poundal Foot", "pdl·ft", 0.04214011009),
                u("Kilogram-force Centimeter", "kgf·cm", 0.0980665),
                u("Pound-force Inch", "lbf·in", 0.112984829027616),
                u("Newton Meter", "N·m", 1.0),
                u("Pound-force Foot", "lbf·ft", 1.3558179483314004),
                u("Pound-force Yard", "lbf·yd", 4.0674538449942),
                u("Kilogram-force Meter", "kgf·m", 9.80665),
                u("Kilonewton Meter", "kN·m", 1000.0),
                u("Meganewton Meter", "MN·m", 1e6)
            )
        ),

        CategoryDef(
            type = ConversionType.DENSITY, defaultFrom = "Kilogram/Cubic Meter", defaultTo = "Gram/Cubic Centimeter",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Microgram/Liter", "ug/L", 1e-6, "µg/L"),
                u("Gram/Cubic Meter", "g/m3", 0.001),
                u("Milligram/Liter", "mg/L", 0.001),
                u("Grain/Gallon (US)", "gr/gal", 0.017118061),
                u("Pound/Cubic Yard", "lb/yd3", 0.593276421),
                u("Kilogram/Cubic Meter", "kg/m3", 1.0),
                u("Gram/Liter", "g/l", 1.0),
                u("Milligram/Milliliter", "mg/mL", 1.0),
                u("Pound/Cubic Foot", "lb/ft3", 16.01846337),
                u("Pound/Gallon (Imp)", "lb/gal (Imp)", 99.77637266),
                u("Pound/Gallon (US)", "lb/gal (US)", 119.8264273),
                u("Slug/Cubic Foot", "slug/ft3", 515.3788187),
                u("Kilogram/Liter", "kg/l", 1000.0),
                u("Gram/Cubic Centimeter", "g/cm3", 1000.0, "g/mL"),
                u("Ton/Cubic Meter", "t/m3", 1000.0),
                u("Ounce/Cubic Inch", "oz/in3", 1729.994044),
                u("Pound/Cubic Inch", "lb/in3", 27679.9047),
                u("Kilogram/Cubic Centimeter", "kg/cm3", 1e6)
            )
        ),

        CategoryDef(
            type = ConversionType.FUEL_ECONOMY, defaultFrom = "Kilometers/Liter", defaultTo = "Liters/100km",
            kind = ConversionKind.FUEL_ECONOMY,
            group = CategoryGroup.COMMON,
            units = listOf(
                u("Miles/Gallon", "mpg (US)", 0.4251437074, "mpg"),
                u("Miles/Gallon Imperial", "mpg (Imp)", 0.354006189934647),
                u("Kilometers/Liter", "km/l", 1.0, "km per liter"),
                u("Miles/Liter", "mi/L", 1.609344),
                u("Kilometers/Gallon (US)", "km/gal", 1.609344 / 3.785411784),
                u("Liters/100km", "l/100km", 1.0, "liters per 100 kilometers"),
                u("Liters/Kilometer", "l/km", 1.0, "liters per kilometer"),
                u("Gallons/100 Miles (US)", "gal/100mi", 1.0),
                u("Gallons/100 Miles (Imp)", "gal(Imp)/100mi", 1.0)
            )
        ),

        CategoryDef(
            type = ConversionType.ACCELERATION, defaultFrom = "Meter/Sq Second", defaultTo = "Standard Gravity",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Micrometer/Sq Second", "um/s2", 1e-6, "µm/s²"),
                u("Kilometer/Sq Hour", "km/h2", 1.0 / 12960.0),
                u("Mile/Sq Hour", "mi/h2", 1609.344 / 12960000.0),
                u("Meter/Hour-Second", "m/(h·s)", 1.0 / 3600.0),
                u("Millimeter/Sq Second", "mm/s2", 0.001),
                u("Centimeter/Sq Second", "cm/s2", 0.01),
                u("Galileo", "Gal", 0.01, "centimeter per second squared"),
                u("Inch/Sq Second", "in/s2", 0.0254),
                u("Foot/Sq Second", "ft/s2", 0.3048),
                u("Knot/Second", "kn/s", 0.5144444444),
                u("Yard/Sq Second", "yd/s2", 0.9144),
                u("Meter/Sq Second", "m/s2", 1.0),
                u("Standard Gravity", "g", 9.80665, "g0"),
                u("Kilometer/Sq Second", "km/s2", 1000.0)
            )
        ),

        CategoryDef(
            type = ConversionType.ANGULAR_VELOCITY, defaultFrom = "RPM", defaultTo = "Radian/sec",
            group = CategoryGroup.MECHANICS,
            units = listOf(
                u("Degree/min", "deg/min", PI / (180.0 * 60.0)),
                u("Radian/min", "rad/min", 1.0 / 60.0),
                u("Degree/sec", "deg/s", PI / 180.0),
                u("RPM", "rpm", 2.0 * PI / 60.0, "revolutions per minute"),
                u("Radian/sec", "rad/s", 1.0),
                u("RPS", "rps", 2.0 * PI, "revolutions per second")
            )
        ),

        // ── Electricity & Magnetism ─────────────────────────────────────────

        CategoryDef(
            type = ConversionType.VOLTAGE, defaultFrom = "Volt", defaultTo = "Millivolt",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Picovolt", "pV", 1e-12),
                u("Nanovolt", "nV", 1e-9),
                u("Abvolt", "abV", 1e-8),
                u("Microvolt", "uV", 1e-6, "µV"),
                u("Millivolt", "mV", 0.001),
                u("Volt", "V", 1.0),
                u("Statvolt", "statV", 299.792458),
                u("Kilovolt", "kV", 1000.0),
                u("Megavolt", "MV", 1e6),
                u("Gigavolt", "GV", 1e9)
            )
        ),

        CategoryDef(
            type = ConversionType.ELECTRIC_CURRENT, defaultFrom = "Ampere", defaultTo = "Milliampere",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Femtoampere", "fA", 1e-15),
                u("Picoampere", "pA", 1e-12),
                u("Statampere", "statA", 3.3356409519815204e-10),
                u("Nanoampere", "nA", 1e-9),
                u("Microampere", "uA", 1e-6, "µA"),
                u("Milliampere", "mA", 0.001),
                u("Ampere", "A", 1.0, "amp"),
                u("Abampere", "abA", 10.0, "biot", "Bi"),
                u("Kiloampere", "kA", 1000.0),
                u("Megaampere", "MA", 1e6)
            )
        ),

        CategoryDef(
            type = ConversionType.RESISTANCE, defaultFrom = "Ohm", defaultTo = "Kilohm",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Abohm", "abΩ", 1e-9),
                u("Nanoohm", "nΩ", 1e-9),
                u("Microohm", "uohm", 1e-6, "µΩ"),
                u("Milliohm", "mohm", 0.001, "mΩ"),
                u("Ohm", "ohm", 1.0, "Ω"),
                u("Kilohm", "kohm", 1000.0, "kiloohm", "kΩ"),
                u("Megaohm", "Mohm", 1e6, "megohm", "MΩ"),
                u("Gigaohm", "Gohm", 1e9, "gigaohm", "GΩ"),
                u("Statohm", "statΩ", 8.987551787e11),
                u("Teraohm", "TΩ", 1e12)
            )
        ),

        CategoryDef(
            type = ConversionType.CAPACITANCE, defaultFrom = "Microfarad", defaultTo = "Nanofarad",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Femtofarad", "fF", 1e-15),
                u("Picofarad", "pF", 1e-12),
                u("Statfarad", "statF", 1.112650056e-12),
                u("Nanofarad", "nF", 1e-9),
                u("Microfarad", "uF", 1e-6, "µF"),
                u("Millifarad", "mF", 0.001),
                u("Farad", "F", 1.0),
                u("Kilofarad", "kF", 1000.0),
                u("Abfarad", "abF", 1e9)
            )
        ),

        CategoryDef(
            type = ConversionType.INDUCTANCE, defaultFrom = "Millihenry", defaultTo = "Microhenry",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Abhenry", "abH", 1e-9),
                u("Nanohenry", "nH", 1e-9),
                u("Picohenry", "pH", 1e-12),
                u("Microhenry", "uH", 1e-6, "µH"),
                u("Millihenry", "mH", 0.001),
                u("Henry", "H", 1.0),
                u("Kilohenry", "kH", 1000.0),
                u("Stathenry", "statH", 8.987551787e11)
            )
        ),

        CategoryDef(
            type = ConversionType.ELECTRIC_CHARGE, defaultFrom = "Coulomb", defaultTo = "Milliampere-hour",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Elementary Charge", "e", 1.602176634e-19),
                u("Statcoulomb", "statC", 3.335640952e-10, "franklin", "Fr"),
                u("Picocoulomb", "pC", 1e-12),
                u("Nanocoulomb", "nC", 1e-9),
                u("Microcoulomb", "uC", 1e-6, "µC"),
                u("Millicoulomb", "mC", 0.001),
                u("Coulomb", "C", 1.0),
                u("Milliampere-hour", "mAh", 3.6),
                u("Abcoulomb", "abC", 10.0),
                u("Ampere-hour", "Ah", 3600.0),
                u("Faraday", "F (mol)", 96485.33212)
            )
        ),

        CategoryDef(
            type = ConversionType.CONDUCTANCE, defaultFrom = "Siemens", defaultTo = "Millisiemens",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Microsiemens", "uS", 1e-6, "µS"),
                u("Millisiemens", "mS", 0.001),
                u("Siemens", "S", 1.0, "mho", "℧"),
                u("Kilosiemens", "kS", 1000.0),
                u("Absiemens", "abS", 1e9)
            )
        ),

        CategoryDef(
            type = ConversionType.MAGNETIC_FLUX, defaultFrom = "Weber", defaultTo = "Maxwell",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Maxwell", "Mx", 1e-8),
                u("Nanoweber", "nWb", 1e-9),
                u("Microweber", "uWb", 1e-6, "µWb"),
                u("Unit Pole", "pole", 1.256637061e-7),
                u("Milliweber", "mWb", 0.001),
                u("Weber", "Wb", 1.0, "volt-second", "V·s")
            )
        ),

        CategoryDef(
            type = ConversionType.MAGNETIC_FIELD, defaultFrom = "Tesla", defaultTo = "Gauss",
            group = CategoryGroup.ELECTRICITY_MAGNETISM,
            units = listOf(
                u("Picotesla", "pT", 1e-12),
                u("Nanotesla", "nT", 1e-9, "gamma"),
                u("Microtesla", "uT", 1e-6, "µT"),
                u("Gauss", "G", 1e-4),
                u("Millitesla", "mT", 0.001),
                u("Tesla", "T", 1.0, "Wb/m²")
            )
        ),

        // ── Light & Radiation ───────────────────────────────────────────────

        CategoryDef(
            type = ConversionType.ILLUMINANCE, defaultFrom = "Lux", defaultTo = "Foot-candle",
            group = CategoryGroup.LIGHT_RADIATION,
            units = listOf(
                u("Nox", "nx", 0.001),
                u("Millilux", "mlx", 0.001),
                u("Lux", "lx", 1.0, "lumen per sq meter", "lm/m²"),
                u("Foot-candle", "fc", 10.763910417, "lm/ft²"),
                u("Kilolux", "klx", 1000.0),
                u("Phot", "ph", 10000.0, "lm/cm²")
            )
        ),

        CategoryDef(
            type = ConversionType.LUMINANCE, defaultFrom = "Candela/Sq Meter", defaultTo = "Foot-lambert",
            group = CategoryGroup.LIGHT_RADIATION,
            units = listOf(
                u("Apostilb", "asb", 1.0 / PI),
                u("Candela/Sq Meter", "cd/m2", 1.0, "nit", "nt"),
                u("Foot-lambert", "fL", 3.4262590996),
                u("Candela/Sq Foot", "cd/ft2", 10.763910417),
                u("Lambert", "L", 10000.0 / PI),
                u("Stilb", "sb", 10000.0, "cd/cm²")
            )
        ),

        CategoryDef(
            type = ConversionType.RADIATION_DOSE, defaultFrom = "Millisievert", defaultTo = "Microsievert",
            group = CategoryGroup.LIGHT_RADIATION,
            units = listOf(
                u("Microsievert", "uSv", 1e-6, "µSv"),
                u("Millirem", "mrem", 1e-5),
                u("Millisievert", "mSv", 0.001),
                u("Rad", "rad", 0.01),
                u("Rem", "rem", 0.01),
                u("Sievert", "Sv", 1.0, "Gray", "Gy")
            )
        ),

        CategoryDef(
            type = ConversionType.RADIOACTIVITY, defaultFrom = "Becquerel", defaultTo = "Curie",
            group = CategoryGroup.LIGHT_RADIATION,
            units = listOf(
                u("Becquerel", "Bq", 1.0),
                u("Kilobecquerel", "kBq", 1000.0),
                u("Microcurie", "uCi", 37000.0, "µCi"),
                u("Megabecquerel", "MBq", 1e6),
                u("Rutherford", "Rd", 1e6),
                u("Millicurie", "mCi", 3.7e7),
                u("Gigabecquerel", "GBq", 1e9),
                u("Curie", "Ci", 3.7e10)
            )
        ),

        // ── Thermal & Fluids ────────────────────────────────────────────────

        CategoryDef(
            type = ConversionType.DYNAMIC_VISCOSITY, defaultFrom = "Pascal-second", defaultTo = "Centipoise",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Millipascal-second", "mPa·s", 0.001),
                u("Centipoise", "cP", 0.001),
                u("Poise", "P", 0.1),
                u("Pascal-second", "Pa·s", 1.0),
                u("Pound/Foot-sec", "lb/(ft·s)", 1.4881639436),
                u("Pound-force sec/Sq Ft", "lbf·s/ft2", 47.88025898)
            )
        ),

        CategoryDef(
            type = ConversionType.KINEMATIC_VISCOSITY, defaultFrom = "Centistokes", defaultTo = "Sq Meter/sec",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Centistokes", "cSt", 1e-6, "mm²/s"),
                u("Stokes", "St", 1e-4, "cm²/s"),
                u("Sq Foot/sec", "ft2/s", 0.09290304),
                u("Sq Meter/sec", "m2/s", 1.0)
            )
        ),

        CategoryDef(
            type = ConversionType.FLOW_RATE, defaultFrom = "Liter/min", defaultTo = "Gallon/min",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Cubic Meter/hour", "m3/h", 1.0 / 3600.0),
                u("Milliliter/sec", "mL/s", 1e-6),
                u("Liter/hour", "L/h", 1.0 / 3.6e6),
                u("Gallon/hour (US)", "gph", 3.785411784e-3 / 3600.0),
                u("Liter/min", "L/min", 1.0 / 60000.0),
                u("Gallon/min", "gpm", 3.785411784e-3 / 60.0, "US gpm"),
                u("Cubic Foot/min", "CFM", 0.028316846592 / 60.0),
                u("Liter/sec", "L/s", 0.001),
                u("Cubic Foot/sec", "ft3/s", 0.028316846592),
                u("Cubic Meter/sec", "m3/s", 1.0)
            )
        ),

        CategoryDef(
            type = ConversionType.MASS_FLOW_RATE, defaultFrom = "Kilogram/sec", defaultTo = "Pound/hour",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Pound/hour", "lb/h", 0.45359237 / 3600.0),
                u("Kilogram/hour", "kg/h", 1.0 / 3600.0),
                u("Gram/sec", "g/s", 0.001),
                u("Pound/min", "lb/min", 0.45359237 / 60.0),
                u("Kilogram/min", "kg/min", 1.0 / 60.0),
                u("Ton/hour", "t/h", 1000.0 / 3600.0),
                u("Pound/sec", "lb/s", 0.45359237),
                u("Kilogram/sec", "kg/s", 1.0)
            )
        ),

        CategoryDef(
            type = ConversionType.CONCENTRATION, defaultFrom = "Mole/Liter", defaultTo = "Millimole/Liter",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Mole/Cubic Meter", "mol/m3", 1.0),
                u("Micromole/Liter", "umol/L", 0.001, "µM"),
                u("Millimole/Liter", "mmol/L", 1.0, "mM"),
                u("Mole/Liter", "mol/L", 1000.0, "M", "molar"),
                u("Kilomole/Cubic Meter", "kmol/m3", 1000.0)
            )
        ),

        CategoryDef(
            type = ConversionType.THERMAL_CONDUCTIVITY, defaultFrom = "Watt/Meter-Kelvin", defaultTo = "BTU/hour-ft-F",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Watt/Meter-Kelvin", "W/(m·K)", 1.0),
                u("BTU/hour-ft-F", "Btu/(h·ft·°F)", 1.730734666),
                u("Calorie/cm-sec-C", "cal/(cm·s·°C)", 418.4),
                u("Kilowatt/Meter-Kelvin", "kW/(m·K)", 1000.0)
            )
        ),

        CategoryDef(
            type = ConversionType.SPECIFIC_HEAT, defaultFrom = "Joule/Kg-Kelvin", defaultTo = "Calorie/Gram-C",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Joule/Kg-Kelvin", "J/(kg·K)", 1.0),
                u("Kilojoule/Kg-Kelvin", "kJ/(kg·K)", 1000.0),
                u("Calorie/Gram-C", "cal/(g·°C)", 4184.0),
                u("BTU/Pound-F", "Btu/(lb·°F)", 4186.8)
            )
        ),

        CategoryDef(
            type = ConversionType.SURFACE_TENSION, defaultFrom = "Newton/Meter", defaultTo = "Dyne/Centimeter",
            group = CategoryGroup.THERMAL_FLUIDS,
            units = listOf(
                u("Millinewton/Meter", "mN/m", 0.001),
                u("Dyne/Centimeter", "dyn/cm", 0.001),
                u("Newton/Meter", "N/m", 1.0),
                u("Pound-force/Inch", "lbf/in", 175.126835)
            )
        ),

        // ── Computing, Typography & Other ───────────────────────────────────

        CategoryDef(
            type = ConversionType.TYPOGRAPHY, defaultFrom = "Pixel (96 DPI)", defaultTo = "Point (DTP)",
            group = CategoryGroup.COMPUTING_TYPOGRAPHY,
            units = listOf(
                u("Twip", "twip", 1.0 / 1440.0),
                u("Pixel (96 DPI)", "px", 1.0 / 96.0, "CSS pixel"),
                u("Point (DTP)", "pt", 1.0 / 72.0, "PostScript point"),
                u("Didot Point", "dd", 0.0003759 / 0.0254),
                u("Millimeter", "mm", 1.0 / 25.4),
                u("Cicero", "cc", 0.0045108 / 0.0254),
                u("Pica (DTP)", "pc", 1.0 / 6.0),
                u("Em (16px)", "em", 16.0 / 96.0, "rem"),
                u("Centimeter", "cm", 1.0 / 2.54),
                u("Inch", "in", 1.0)
            )
        ),

        CategoryDef(
            type = ConversionType.METRIC_PREFIX, defaultFrom = "Kilo", defaultTo = "Milli",
            group = CategoryGroup.OTHER,
            units = listOf(
                u("Quecto", "q", 1e-30),
                u("Ronto", "r", 1e-27),
                u("Yocto", "y", 1e-24),
                u("Zepto", "z", 1e-21),
                u("Atto", "a", 1e-18),
                u("Femto", "f", 1e-15),
                u("Pico", "p", 1e-12),
                u("Nano", "n", 1e-9),
                u("Micro", "u", 1e-6, "µ"),
                u("Milli", "m", 1e-3),
                u("Centi", "c", 1e-2),
                u("Deci", "d", 1e-1),
                u("Base (1)", "1", 1.0, "unit"),
                u("Deca", "da", 1e1, "deka"),
                u("Hecto", "h", 1e2),
                u("Kilo", "k", 1e3),
                u("Mega", "M", 1e6),
                u("Giga", "G", 1e9),
                u("Tera", "T", 1e12),
                u("Peta", "P", 1e15),
                u("Exa", "E", 1e18),
                u("Zetta", "Z", 1e21),
                u("Yotta", "Y", 1e24),
                u("Ronna", "R", 1e27),
                u("Quetta", "Q", 1e30)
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
            "KWD" to 0.308, "OMR" to 0.385, "BHD" to 0.376, "JOD" to 0.709,
            "VND" to 25400.0, "PKR" to 278.0, "BDT" to 119.0, "UAH" to 41.2,
            "RON" to 4.58, "ISK" to 138.0, "MAD" to 9.85, "LKR" to 298.0
        )
        return CategoryDef(
            type = ConversionType.CURRENCY, defaultFrom = "USD", defaultTo = "EUR",
            approximate = true,
            group = CategoryGroup.OTHER,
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

    /**
     * Smart search. Tokens split on whitespace, punctuation, and camelCase.
     * Every token must match some field (AND), fields are name, symbol, and
     * aliases, and common word orderings like "kmh" or "miles per hour" work
     * because matching is per-token, not per-phrase. Results rank by match
     * quality: exact symbol, then prefix, then word-boundary, then substring,
     * then a one-edit typo match. Ranking is stable within a tier, so the
     * catalog order decides ties.
     */
    fun search(type: ConversionType, query: String): List<ConverterUnitDef> {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return units(type)
        val scored = units(type).mapNotNull { def ->
            val fields = listOf(normalize(def.name), normalize(def.symbol)) +
                def.aliases.map { normalize(it) }
            val fieldTokens = fields.flatMap { tokenizeFields(it) }.distinct()
            val symbolTokens = tokenizeFields(normalize(def.symbol))
            var total = 0
            for (token in tokens) {
                val best = bestMatch(token, fields, fieldTokens, symbolTokens) ?: return@mapNotNull null
                total += best
            }
            def to total
        }
        return scored.sortedByDescending { it.second }.map { it.first }
    }

    private fun tokenizeFields(normalized: String): List<String> =
        normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    private fun tokenize(query: String): List<String> {
        val normalized = normalize(query)
        val spaced = normalized.replace(Regex("([a-z])([A-Z])")) { "${it.groupValues[1]} ${it.groupValues[2]}" }
        return spaced.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    }

    private fun bestMatch(
        token: String,
        fields: List<String>,
        fieldTokens: List<String>,
        symbolTokens: List<String>
    ): Int? {
        // Concatenated symbol-token match: "kmh" against "Km/h" tokens
        // ("km", "h") joined without the separator.
        if (symbolTokens.size >= 2 && symbolTokens.joinToString("") == token) return 95
        var best: Int? = null
        for (field in fields) {
            val score = when {
                field == token -> 100
                field.startsWith(token) -> 80
                tokenizeFields(field).any { it.startsWith(token) } -> 70
                field.contains(token) -> 60
                else -> null
            }
            if (score != null && (best == null || score > best)) best = score
        }
        if (best != null) return best
        if (token.length >= 4) {
            for (fieldToken in fieldTokens) {
                if (editDistance(token, fieldToken) == 1) return 40
            }
        }
        return null
    }

    private fun editDistance(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                edits++
                if (edits > 1) return edits
                if (a.length > b.length) {
                    i++
                } else if (b.length > a.length) {
                    j++
                } else {
                    i++
                    j++
                }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits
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
        "Delisle" -> 100.0 - value * 2.0 / 3.0
        "Newton Scale" -> value * 100.0 / 33.0
        "Romer" -> (value - 7.5) * 40.0 / 21.0
        else -> value
    }

    private fun fromCelsius(celsius: Double, to: String): Double = when (to) {
        "Celsius" -> celsius
        "Fahrenheit" -> celsius * 9.0 / 5.0 + 32.0
        "Kelvin" -> celsius + 273.15
        "Rankine" -> celsius * 9.0 / 5.0 + 491.67
        "Reaumur" -> celsius * 4.0 / 5.0
        "Delisle" -> (100.0 - celsius) * 3.0 / 2.0
        "Newton Scale" -> celsius * 33.0 / 100.0
        "Romer" -> celsius * 21.0 / 40.0 + 7.5
        else -> celsius
    }

    // Fuel economy converts through kilometers per liter. Liters/100km,
    // Liters/Kilometer, and Gallons/100mi are consumption figures, so they invert the base.
    private val milesPerGallonUsKmPerLiter = 1.609344 / 3.785411784
    private val milesPerGallonImpKmPerLiter = 1.609344 / 4.54609

    private fun fuelToBase(from: String, value: Double): Double = when (from) {
        "Liters/100km" -> if (value == 0.0) Double.POSITIVE_INFINITY else 100.0 / value
        "Liters/Kilometer" -> if (value == 0.0) Double.POSITIVE_INFINITY else 1.0 / value
        "Gallons/100 Miles (US)" -> if (value == 0.0) Double.POSITIVE_INFINITY else (100.0 / value) * milesPerGallonUsKmPerLiter
        "Gallons/100 Miles (Imp)" -> if (value == 0.0) Double.POSITIVE_INFINITY else (100.0 / value) * milesPerGallonImpKmPerLiter
        else -> value * (unit(ConversionType.FUEL_ECONOMY, from)?.factorToBase ?: 1.0)
    }

    private fun fuelFromBase(to: String, baseKmPerLiter: Double): Double = when (to) {
        "Liters/100km" -> if (baseKmPerLiter == 0.0) Double.POSITIVE_INFINITY else 100.0 / baseKmPerLiter
        "Liters/Kilometer" -> if (baseKmPerLiter == 0.0) Double.POSITIVE_INFINITY else 1.0 / baseKmPerLiter
        "Gallons/100 Miles (US)" -> if (baseKmPerLiter == 0.0) Double.POSITIVE_INFINITY else 100.0 / (baseKmPerLiter / milesPerGallonUsKmPerLiter)
        "Gallons/100 Miles (Imp)" -> if (baseKmPerLiter == 0.0) Double.POSITIVE_INFINITY else 100.0 / (baseKmPerLiter / milesPerGallonImpKmPerLiter)
        else -> baseKmPerLiter / (unit(ConversionType.FUEL_ECONOMY, to)?.factorToBase ?: 1.0)
    }
}

/**
 * Plain, machine readable formatting for a conversion result. No grouping
 * separators, because callers may parse the string back as a number.
 * Small and large magnitudes use scientific notation so nothing rounds
 * to a misleading zero.
 */
internal fun formatConversionValue(
    value: Double,
    precision: ConversionPrecision = ConversionPrecision.AUTO
): String {
    if (!value.isFinite()) return ""
    if (value == 0.0) return "0"
    val magnitude = abs(value)
    if (precision == ConversionPrecision.SCIENTIFIC) {
        val text = String.format(Locale.US, "%.6e", value)
        val parts = text.split("e")
        val mantissa = parts[0].trimEnd('0').trimEnd('.')
        return mantissa + "e" + parts.getOrNull(1)
    }
    if (precision != ConversionPrecision.AUTO && magnitude in 0.000001..1e15) {
        val decimals = when (precision) {
            ConversionPrecision.DECIMALS_2 -> 2
            ConversionPrecision.DECIMALS_4 -> 4
            ConversionPrecision.DECIMALS_6 -> 6
            else -> 10
        }
        val raw = String.format(Locale.US, "%.${decimals}f", value)
        return if ('.' in raw) raw.trimEnd('0').trimEnd('.') else raw
    }
    return if (magnitude in 0.0001..1e15) {
        if (value % 1.0 == 0.0 && magnitude < 1e15) {
            value.toLong().toString()
        } else {
            val raw = String.format(Locale.US, "%.10g", value)
            val parts = raw.split("e", limit = 2)
            val mantissa = parts[0]
            val trimmed = if ('.' in mantissa) mantissa.trimEnd('0').trimEnd('.') else mantissa
            if (parts.size == 2) trimmed + "e" + parts[1] else trimmed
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
