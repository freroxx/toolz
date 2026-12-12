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

package com.frerox.toolz

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Regression guard for the dashboard crash (UnknownFormatConversionException
 * "End of String" in StatsRow): several locales carried "%1$d%%%" — a format
 * specifier, an escaped %%, and a lone trailing % — which java.util.Formatter
 * rejects whenever the string is formatted with arguments.
 *
 * Every locale value of a string that the default (English) resource formats
 * cleanly must also format cleanly with the same arguments.
 */
class StringFormatResourcesTest {

    @Test
    fun localizedFormatStringsFormatCleanly() {
        val root = resolveRepoRoot()
        val resDir = File(root, "app/src/main/res")
        val defaults = loadStrings(File(resDir, "values/strings.xml"))

        // Names whose English value is a well-formed format string, with the
        // dummy arguments its specifiers need. English values that fail to
        // format (lone "%" in prose like "100% privacy") are never formatted
        // with arguments, so they are out of scope.
        val formattedDefaults = HashMap<String, Array<Any>>()
        for ((name, value) in defaults) {
            val args = dummyArgsFor(value) ?: continue
            runCatching { String.format(Locale.ROOT, value, *args) }
                .onSuccess { formattedDefaults[name] = args }
        }
        assertTrue("No format strings found in default resources", formattedDefaults.isNotEmpty())

        val failures = mutableListOf<String>()
        val localeDirs = resDir.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }
            ?.sortedBy { it.name }.orEmpty()
        for (dir in localeDirs) {
            val file = File(dir, "strings.xml")
            if (!file.exists()) continue
            for ((name, value) in loadStrings(file)) {
                val args = formattedDefaults[name] ?: continue
                try {
                    String.format(Locale.ROOT, value, *args)
                } catch (e: Exception) {
                    failures += "${dir.name}/$name: ${e.javaClass.simpleName}: ${e.message} :: $value"
                }
            }
        }
        assertTrue(
            "Locale format strings that crash java.util.Formatter:\n" +
                failures.take(25).joinToString("\n"),
            failures.isEmpty()
        )
    }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(".").canonicalFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        return File(".").canonicalFile
    }

    private fun loadStrings(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val out = HashMap<String, String>(nodes.length)
        for (i in 0 until nodes.length) {
            val el = nodes.item(i)
            val name = el.attributes?.getNamedItem("name")?.nodeValue ?: continue
            out[name] = el.textContent
                .replace("\\'", "'")
                .replace("\\\"", "\"")
        }
        return out
    }

    private val indexedSpec = Regex("%(\\d+)\\$[-+ 0,(]*\\d*(\\.\\d+)?([a-zA-Z])")
    private val sequentialSpec = Regex("%[-+ 0,(]*\\d*(\\.\\d+)?([a-zA-Z])")

    /** Dummy arguments for [value]'s specifiers, or null if it has none. */
    private fun dummyArgsFor(value: String): Array<Any>? {
        val conversionsByIndex = HashMap<Int, Char>()
        val sequential = mutableListOf<Char>()
        var i = 0
        while (i < value.length) {
            if (value[i] != '%') {
                i++
                continue
            }
            if (i + 1 < value.length && value[i + 1] == '%') {
                i += 2
                continue
            }
            val rest = value.substring(i)
            val indexed = indexedSpec.find(rest)
            if (indexed != null && indexed.range.first == 0) {
                conversionsByIndex[indexed.groupValues[1].toInt()] = indexed.groupValues[3][0]
                i += indexed.value.length
                continue
            }
            val plain = sequentialSpec.find(rest)
            if (plain != null && plain.range.first == 0) {
                sequential += plain.groupValues[2][0]
                i += plain.value.length
                continue
            }
            return null // lone/invalid %: not a formatted string
        }
        if (conversionsByIndex.isEmpty() && sequential.isEmpty()) return null
        if (sequential.isNotEmpty()) return Array(sequential.size) { dummyFor(sequential[it]) }
        val max = conversionsByIndex.keys.max()
        return Array(max) { dummyFor(conversionsByIndex[it + 1] ?: 's') }
    }

    private fun dummyFor(conversion: Char): Any = when (conversion) {
        'd', 'i', 'o', 'x', 'X' -> 1
        'f', 'F', 'e', 'E', 'g', 'G', 'a', 'A' -> 1.5
        'c', 'C' -> 'x'
        't', 'T' -> java.util.Date()
        else -> "x"
    }
}
