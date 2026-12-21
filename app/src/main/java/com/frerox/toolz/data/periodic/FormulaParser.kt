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

@Immutable
data class FormulaComponent(
    val element: ChemicalElement,
    val count: Int,
    val massContribution: Double,
    val massPercent: Double,
)

@Immutable
data class FormulaResult(
    val normalizedFormula: String,
    val molarMassGPerMol: Double,
    val totalAtoms: Int,
    val empiricalFormula: String,
    val components: List<FormulaComponent>,
)

sealed interface FormulaParseOutcome {
    data class Success(val result: FormulaResult) : FormulaParseOutcome
    data class Error(val message: String) : FormulaParseOutcome
    data object Empty : FormulaParseOutcome
}

/**
 * Pure Kotlin chemical formula parser supporting nested parentheses/brackets
 * (such as Ca(OH)2, K4[Fe(CN)6]) and hydrates using middle dots or periods
 * (such as CuSO4·5H2O or CuSO4.5H2O).
 */
object FormulaParser {
    private val dotSeparators = setOf('·', '•', '⋅', '.', '*')

    const val MAX_INPUT_LENGTH = 200
    const val MAX_DEPTH = 32
    const val MAX_COUNT = 100_000
    const val MAX_TOTAL_ATOMS = 1_000_000

    fun parse(rawInput: String, elementsBySymbol: Map<String, ChemicalElement>): FormulaParseOutcome {
        val cleaned = rawInput.trim().replace(" ", "")
        if (cleaned.isEmpty()) return FormulaParseOutcome.Empty
        if (cleaned.length > MAX_INPUT_LENGTH) {
            return FormulaParseOutcome.Error("Formula is too long. Keep it under $MAX_INPUT_LENGTH characters.")
        }

        val segments = cleaned.split { it in dotSeparators }
        if (segments.any { it.isEmpty() }) {
            return FormulaParseOutcome.Error("Remove empty hydrate dot segment (example: CuSO4·5H2O).")
        }

        val totalCounts = linkedMapOf<String, Int>()
        for (segment in segments) {
            val (coefficient, body) = extractLeadingCoefficient(segment)
                ?: return FormulaParseOutcome.Error("Invalid coefficient at the start of \"$segment\". Use a whole number from 1 to 1000.")
            if (body.isEmpty()) {
                return FormulaParseOutcome.Error("Expected an element symbol after coefficient $coefficient.")
            }
            val parser = SegmentParser(body)
            val parsed = parser.parseGroup(closing = null)
            if (parsed is SegmentResult.Err) {
                return FormulaParseOutcome.Error(parsed.message)
            }
            val counts = (parsed as SegmentResult.Ok).counts
            for ((symbol, count) in counts) {
                if (!elementsBySymbol.containsKey(symbol)) {
                    return FormulaParseOutcome.Error("Unknown element symbol \"$symbol\". Check capitalization (example: Fe, Na, Cl).")
                }
                val scaled = count.toLong() * coefficient.toLong()
                val merged = (totalCounts[symbol] ?: 0).toLong() + scaled
                if (scaled > MAX_TOTAL_ATOMS || merged > MAX_TOTAL_ATOMS) {
                    return FormulaParseOutcome.Error("Atom count is too large to calculate safely.")
                }
                totalCounts[symbol] = merged.toInt()
            }
        }

        if (totalCounts.isEmpty()) return FormulaParseOutcome.Empty

        val totalMass = totalCounts.entries.sumOf { (symbol, count) ->
            elementsBySymbol.getValue(symbol).atomicMassValue * count
        }
        val totalAtoms = totalCounts.values.sum()
        val components = totalCounts.entries.map { (symbol, count) ->
            val el = elementsBySymbol.getValue(symbol)
            val mass = el.atomicMassValue * count
            val pct = if (totalMass > 0.0) (mass / totalMass) * 100.0 else 0.0
            FormulaComponent(
                element = el,
                count = count,
                massContribution = mass,
                massPercent = pct,
            )
        }.sortedByDescending { it.massPercent }

        val g = totalCounts.values.reduce { acc, v -> gcd(acc, v) }.coerceAtLeast(1)
        // Hill order (carbon, then hydrogen, then alphabetical), so equivalent
        // formulas typed in different orders produce the same empirical formula.
        val hillRank = { symbol: String ->
            when (symbol) {
                "C" -> 0
                "H" -> 1
                else -> 2
            }
        }
        val empirical = totalCounts.entries
            .sortedWith(compareBy({ hillRank(it.key) }, { it.key }))
            .joinToString("") { (symbol, count) ->
                val reduced = count / g
                if (reduced == 1) symbol else "$symbol$reduced"
            }

        return FormulaParseOutcome.Success(
            FormulaResult(
                normalizedFormula = cleaned,
                molarMassGPerMol = totalMass,
                totalAtoms = totalAtoms,
                empiricalFormula = empirical,
                components = components,
            ),
        )
    }

    private fun extractLeadingCoefficient(segment: String): Pair<Int, String>? {
        var idx = 0
        while (idx < segment.length && segment[idx].isDigit()) idx++
        if (idx == 0) return 1 to segment
        val coeff = segment.substring(0, idx).toIntOrNull() ?: return null
        if (coeff < 1 || coeff > 1000) return null
        return coeff to segment.substring(idx)
    }

    private fun String.split(predicate: (Char) -> Boolean): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        for (i in indices) {
            if (predicate(this[i])) {
                out.add(substring(start, i))
                start = i + 1
            }
        }
        out.add(substring(start))
        return out
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x
    }

    private sealed interface SegmentResult {
        data class Ok(val counts: Map<String, Int>) : SegmentResult
        data class Err(val message: String) : SegmentResult
    }

    private class SegmentParser(private val text: String) {
        private var pos = 0
        private var countError: String? = null

        fun parseGroup(closing: Char?, depth: Int = 0): SegmentResult {
            if (depth > MAX_DEPTH) {
                return SegmentResult.Err("Brackets are nested too deeply. Simplify the formula.")
            }
            val counts = linkedMapOf<String, Int>()
            while (pos < text.length) {
                val ch = text[pos]
                when {
                    ch == closing -> {
                        pos++
                        return SegmentResult.Ok(counts)
                    }
                    ch == '(' || ch == '[' -> {
                        val expectedClose = if (ch == '(') ')' else ']'
                        pos++
                        val inner = parseGroup(expectedClose, depth + 1)
                        if (inner is SegmentResult.Err) return inner
                        val innerCounts = (inner as SegmentResult.Ok).counts
                        if (innerCounts.isEmpty()) {
                            return SegmentResult.Err("Empty brackets \"$ch$expectedClose\" found.")
                        }
                        val mult = readNumber()
                        countError?.let { return SegmentResult.Err(it) }
                        for ((sym, c) in innerCounts) {
                            val merged = (counts[sym] ?: 0).toLong() + c.toLong() * mult.toLong()
                            if (merged > MAX_TOTAL_ATOMS) {
                                return SegmentResult.Err("Atom count is too large to calculate safely.")
                            }
                            counts[sym] = merged.toInt()
                        }
                    }
                    ch == ')' || ch == ']' -> {
                        return SegmentResult.Err("Unmatched closing bracket \"$ch\" at position ${pos + 1}.")
                    }
                    ch.isUpperCase() -> {
                        val start = pos
                        pos++
                        while (pos < text.length && text[pos].isLowerCase()) pos++
                        val sym = text.substring(start, pos)
                        val mult = readNumber()
                        countError?.let { return SegmentResult.Err(it) }
                        val merged = (counts[sym] ?: 0).toLong() + mult.toLong()
                        if (merged > MAX_TOTAL_ATOMS) {
                            return SegmentResult.Err("Atom count is too large to calculate safely.")
                        }
                        counts[sym] = merged.toInt()
                    }
                    ch.isLowerCase() -> {
                        return SegmentResult.Err("Unexpected lowercase letter \"$ch\" at position ${pos + 1}. Element symbols start with a capital letter.")
                    }
                    ch.isDigit() -> {
                        return SegmentResult.Err("Unexpected number \"$ch\" at position ${pos + 1}. Place counts after an element symbol or closing bracket.")
                    }
                    else -> {
                        return SegmentResult.Err("Unsupported character \"$ch\" at position ${pos + 1}.")
                    }
                }
            }
            if (closing != null) {
                return SegmentResult.Err("Missing closing bracket \"$closing\".")
            }
            return SegmentResult.Ok(counts)
        }

        private fun readNumber(): Int {
            val start = pos
            while (pos < text.length && text[pos].isDigit()) pos++
            if (start == pos) return 1
            val raw = text.substring(start, pos)
            val value = raw.toIntOrNull()
            if (value == null || value == 0 || value > MAX_COUNT) {
                countError = "Invalid count \"$raw\" at position ${start + 1}. Use a whole number from 1 to $MAX_COUNT."
                return 1
            }
            return value
        }
    }
}
