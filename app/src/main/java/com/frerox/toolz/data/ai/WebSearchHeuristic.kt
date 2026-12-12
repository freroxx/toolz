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

package com.frerox.toolz.data.ai

import java.util.Locale

/**
 * Cheap local gate deciding whether a chat prompt should trigger live web
 * search. Pure and object-scoped so the rules are unit-testable without
 * constructing the whole AI repository.
 */
object WebSearchHeuristic {

    fun shouldSearch(prompt: String): Boolean {
        val p = prompt.trim().lowercase(Locale.ROOT)
        if (p.length < 4) return false

        val greetings = listOf(
            "hi", "hello", "hey", "thanks", "thank you", "bye", "good morning",
            "good afternoon", "good evening", "how are you", "who are you",
        )
        if (greetings.any { p == it || p.startsWith("$it ") || p.startsWith("$it?") || p.startsWith("$it!") }) {
            return false
        }

        // Explicit freshness intent wins over the code blocklist, so
        // "python latest release" still searches while "write python code" does not.
        if (p.contains("search") || p.contains("latest") || p.contains("today") ||
            p.contains("news") || p.contains("price") || p.contains("score") ||
            p.contains("weather") || p.contains("who won") || p.contains("release")
        ) {
            return true
        }

        val codeHints = listOf(
            "write code", "write a function", "debug", "explain code",
            "regex", "sql query", "python", "kotlin", "java ", "javascript",
        )
        if (codeHints.any { p.contains(it) }) return false

        val words = p.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (p.endsWith("?") && words.size >= 4) return true
        if (words.size >= 6) return true
        return false
    }
}
