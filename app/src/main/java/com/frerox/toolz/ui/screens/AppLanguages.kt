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

package com.frerox.toolz.ui.screens

/**
 * Languages the app ships translations for.
 *
 * [name] is the language's own name for itself (endonym), so the list stays
 * readable whatever language the app is currently showing. [flag] is the
 * country most associated with the language, shown as the row leading
 * visual at the owner's request.
 *
 * This is the single list behind both the onboarding language step and the
 * Settings language section. Add a language here and in res/values-<tag>.
 */
data class AppLanguage(
    val code: String,
    val name: String,
    val flag: String,
)

object AppLanguages {
    val all: List<AppLanguage> = listOf(
        AppLanguage("en", "English", "🇺🇸"),
        AppLanguage("pt-BR", "Português (Brasil)", "🇧🇷"),
        AppLanguage("es", "Español", "🇪🇸"),
        AppLanguage("fr", "Français", "🇫🇷"),
        AppLanguage("it", "Italiano", "🇮🇹"),
        AppLanguage("ko", "한국어", "🇰🇷"),
    )

    fun byCode(code: String): AppLanguage? = all.firstOrNull { it.code == code }
}
