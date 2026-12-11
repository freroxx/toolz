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

package com.frerox.toolz.data.dashboard

import com.frerox.toolz.shortcuts.ToolShortcutDefinitions
import com.frerox.toolz.ui.navigation.Screen
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

sealed class ActionParamSpec {
    abstract val key: String
    abstract val label: String

    data class DurationMinutes(
        override val key: String = "minutes",
        override val label: String = "Duration (minutes)",
        val defaultMinutes: Int = 5,
        val minMinutes: Int = 1,
        val maxMinutes: Int = 180,
        val presets: List<Int> = listOf(1, 5, 10, 15, 25, 45),
    ) : ActionParamSpec()

    data class TextValue(
        override val key: String,
        override val label: String,
        val placeholder: String = "",
        val defaultValue: String = "",
    ) : ActionParamSpec()

    data class IntRangeValue(
        override val key: String,
        override val label: String,
        val min: Int,
        val max: Int,
        val defaultValue: Int,
    ) : ActionParamSpec()
}

data class ToolActionTemplate(
    val id: String,
    val toolRoute: String,
    val toolName: String,
    val title: String,
    val description: String,
    val iconName: String,
    val defaultColorHex: Long,
    val params: List<ActionParamSpec> = emptyList(),
    val supportsSilentExecution: Boolean = true,
)

@Serializable
data class ActionParamsPayload(
    val intValues: Map<String, Int> = emptyMap(),
    val stringValues: Map<String, String> = emptyMap(),
) {
    fun toJson(): String = Json.encodeToString(this)

    /** Stored int coerced into [min]..[max]; missing values use [default] (also coerced). */
    fun coercedInt(key: String, default: Int, min: Int, max: Int): Int =
        (intValues[key] ?: default).coerceIn(min, maxOf(min, max))

    companion object {
        private val parser = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        fun fromJson(raw: String): ActionParamsPayload = runCatching {
            if (raw.isBlank()) ActionParamsPayload() else parser.decodeFromString<ActionParamsPayload>(raw)
        }.recoverCatching { salvage(raw) }.getOrDefault(ActionParamsPayload())

        // One corrupt entry (e.g. a string where an int belongs, from a
        // hand-edited or future-version backup) must not discard every
        // other param: salvage entry-by-entry instead of all-or-nothing.
        private fun salvage(raw: String): ActionParamsPayload {
            val root = parser.parseToJsonElement(raw) as? JsonObject ?: return ActionParamsPayload()
            val ints = (root["intValues"] as? JsonObject).orEmpty().mapNotNull { (key, value) ->
                val prim = value as? JsonPrimitive ?: return@mapNotNull null
                (prim.intOrNull ?: prim.content.toIntOrNull())?.let { key to it }
            }.toMap()
            val strings = (root["stringValues"] as? JsonObject).orEmpty().mapNotNull { (key, value) ->
                (value as? JsonPrimitive)?.let { key to it.content }
            }.toMap()
            return ActionParamsPayload(intValues = ints, stringValues = strings)
        }
    }
}

/**
 * Central catalog of all Toolz tool actions, grouped by tool.
 */
object ToolActionRegistry {

    private val handwrittenTemplates: List<ToolActionTemplate> = listOf(
        // ── Time & Productivity ───────────────────────────────────────────────
        ToolActionTemplate(
            id = "timer_start_preset",
            toolRoute = Screen.Timer.route,
            toolName = "Timer",
            title = "Start preset timer",
            description = "Immediately starts a countdown for a chosen duration.",
            iconName = "timer",
            defaultColorHex = 0xFF43A047,
            params = listOf(ActionParamSpec.DurationMinutes(defaultMinutes = 5)),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "timer_toggle",
            toolRoute = Screen.Timer.route,
            toolName = "Timer",
            title = "Pause or resume timer",
            description = "Toggles the currently active timer.",
            iconName = "timer",
            defaultColorHex = 0xFF43A047,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "pomodoro_start",
            toolRoute = Screen.Pomodoro.route,
            toolName = "Pomodoro",
            title = "Start focus session",
            description = "Begins or resumes your Pomodoro focus cycle.",
            iconName = "pomodoro",
            defaultColorHex = 0xFFFF5252,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "stopwatch_toggle",
            toolRoute = Screen.Stopwatch.route,
            toolName = "Stopwatch",
            title = "Start or pause stopwatch",
            description = "Toggles the stopwatch without leaving the dashboard.",
            iconName = "bolt",
            defaultColorHex = 0xFFFB8C00,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "stopwatch_lap",
            toolRoute = Screen.Stopwatch.route,
            toolName = "Stopwatch",
            title = "Record stopwatch lap",
            description = "Marks a lap on the running stopwatch.",
            iconName = "bolt",
            defaultColorHex = 0xFFFB8C00,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "caffeinate_toggle",
            toolRoute = Screen.Caffeinate.route,
            toolName = "Caffeinate",
            title = "Toggle keep screen awake",
            description = "Turns Caffeinate on or off in one tap.",
            iconName = "coffee",
            defaultColorHex = 0xFF6F4E37,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "todo_open",
            toolRoute = Screen.Todo.route,
            toolName = "Todo List",
            title = "Open tasks",
            description = "Jump directly to your active task list.",
            iconName = "task",
            defaultColorHex = 0xFF43A047,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "notepad_new",
            toolRoute = Screen.Notepad.route,
            toolName = "Notepad",
            title = "Create quick note",
            description = "Creates a new note with an optional title.",
            iconName = "note",
            defaultColorHex = 0xFFFDD835,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "note_title",
                    label = "Default note title (optional)",
                    placeholder = "Quick thought",
                )
            ),
            supportsSilentExecution = false,
        ),

        // ── Media & Audio ─────────────────────────────────────────────────────
        ToolActionTemplate(
            id = "music_most_played",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolName = "Music Player",
            title = "Play most played song",
            description = "Plays your top-listened track from your local library.",
            iconName = "music",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "music_toggle",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolName = "Music Player",
            title = "Play or pause music",
            description = "Toggles playback on your current queue.",
            iconName = "play",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "music_shuffle",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolName = "Music Player",
            title = "Shuffle music library",
            description = "Shuffles your remaining music queue.",
            iconName = "music",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "recorder_start",
            toolRoute = Screen.VoiceRecorder.route,
            toolName = "Voice Recorder",
            title = "Open and start recording",
            description = "Opens Voice Recorder and begins capturing audio immediately.",
            iconName = "mic",
            defaultColorHex = 0xFFE53935,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "downloader_open",
            toolRoute = Screen.MediaDownloader.homeRoute,
            toolName = "Media Downloader",
            title = "Open downloader",
            description = "Launches Media Downloader ready for your link.",
            iconName = "download",
            defaultColorHex = 0xFF00ACC1,
            supportsSilentExecution = false,
        ),

        // ── Light, Sensors & Optics ───────────────────────────────────────────
        ToolActionTemplate(
            id = "flashlight_toggle",
            toolRoute = Screen.Flashlight.route,
            toolName = "Flashlight",
            title = "Toggle flashlight",
            description = "Switches the flashlight on or off.",
            iconName = "flashlight",
            defaultColorHex = 0xFFFFD600,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "scanner_open",
            toolRoute = Screen.Scanner.createRoute(),
            toolName = "QR Scanner",
            title = "Scan QR or barcode",
            description = "Opens the camera scanner immediately.",
            iconName = "qr",
            defaultColorHex = 0xFF546E7A,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "compass_open",
            toolRoute = Screen.Compass.route,
            toolName = "Compass",
            title = "Open compass",
            description = "Launch compass bearing view.",
            iconName = "compass",
            defaultColorHex = 0xFF00897B,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "speedometer_open",
            toolRoute = Screen.Speedometer.route,
            toolName = "Speedometer",
            title = "Open speedometer",
            description = "Launch GPS speed & trip tracker.",
            iconName = "speed",
            defaultColorHex = 0xFF1976D2,
            supportsSilentExecution = false,
        ),

        // ── Utilities, AI & System ────────────────────────────────────────────
        ToolActionTemplate(
            id = "passgen_copy",
            toolRoute = Screen.PasswordGenerator.route,
            toolName = "Password Generator",
            title = "Generate and copy password",
            description = "Creates a strong random password and copies it to clipboard.",
            iconName = "key",
            defaultColorHex = 0xFF455A64,
            params = listOf(
                ActionParamSpec.IntRangeValue(
                    key = "length",
                    label = "Password length",
                    min = 8,
                    max = 32,
                    defaultValue = 16,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "calc_open",
            toolRoute = Screen.Calculator.route,
            toolName = "Calculator",
            title = "Open calculator",
            description = "Quick launch scientific calculator.",
            iconName = "calculate",
            defaultColorHex = 0xFF00ACC1,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "cleaner_open",
            toolRoute = Screen.FileCleaner.route,
            toolName = "File Cleaner",
            title = "Open file cleaner",
            description = "Jump straight to storage cleanup.",
            iconName = "cleaning",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "ai_prompt",
            toolRoute = Screen.AiAssistant.createRoute(),
            toolName = "AI Assistant",
            title = "Open AI Assistant",
            description = "Start a fresh AI conversation.",
            iconName = "ai",
            defaultColorHex = 0xFF8E24AA,
            // No "prompt" param: the AI destination has no starter-prompt
            // argument, so a collected prompt was silently discarded.
            // Stored prompts on existing actions are ignored (open-only).
            supportsSilentExecution = false,
        ),
    )

    /**
     * Every catalogue route ([ToolShortcutDefinitions.all]) not already
     * covered by a handwritten template gets a generated open-only template,
     * so no tool is missing from the action studio. Locked/vault tools are
     * included: opening their lock screen is the correct degradation.
     * Routes failing [isValidRoute] are skipped (none today).
     */
    val templates: List<ToolActionTemplate> =
        handwrittenTemplates + generatedOpenOnlyTemplates(handwrittenTemplates)

    private fun generatedOpenOnlyTemplates(
        handwritten: List<ToolActionTemplate>,
    ): List<ToolActionTemplate> {
        val coveredRoutes = handwritten.map { it.toolRoute }.toMutableSet()
        val usedIds = handwritten.map { it.id }.toMutableSet()
        return ToolShortcutDefinitions.all.mapNotNull { def ->
            val route = def.route
            if (route in coveredRoutes || !isValidRoute(route)) return@mapNotNull null
            coveredRoutes += route
            val baseId = "open_" + routeSlug(route)
            var id = baseId
            var suffix = 2
            while (id in usedIds) {
                id = "${baseId}_$suffix"
                suffix++
            }
            usedIds += id
            // ToolShortcutDef carries string-resource ids, not literals, and
            // there is no Context here to resolve them; derive the display
            // name from the definition id instead.
            val toolName = prettifyName(def.id.removePrefix("shortcut_"))
                .ifBlank { prettifyName(routeSlug(route)) }
            ToolActionTemplate(
                id = id,
                toolRoute = route,
                toolName = toolName,
                title = "Open $toolName",
                description = "",
                iconName = "bolt",
                defaultColorHex = 0xFF455A64,
                params = emptyList(),
                supportsSilentExecution = false,
            )
        }
    }

    /** Lowercase alnum/underscore slug of [route] for generated template ids. */
    private fun routeSlug(route: String): String =
        route.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    private fun prettifyName(slug: String): String =
        slug.split('_').filter { it.isNotBlank() }.joinToString(" ") { word ->
            when (word.lowercase()) {
                "ai" -> "AI"
                "qr" -> "QR"
                "bmi" -> "BMI"
                "pdf" -> "PDF"
                else -> word.replaceFirstChar { it.uppercase() }
            }
        }

    fun groupedByTool(): Map<String, List<ToolActionTemplate>> =
        templates.groupBy { it.toolName }

    fun findById(id: String): ToolActionTemplate? =
        templates.find { it.id == id }

    /** Alias for [findById] (studio callers use this name). */
    fun templateById(id: String): ToolActionTemplate? = findById(id)

    /** All templates navigating to exactly [route] (handwritten + generated). */
    fun templatesForRoute(route: String): List<ToolActionTemplate> =
        templates.filter { it.toolRoute == route }

    /** Alias for [templatesForRoute]. */
    fun templatesByRoute(route: String): List<ToolActionTemplate> = templatesForRoute(route)

    /**
     * Route to navigate to for an action. Known templates are authoritative
     * (a route renamed since the action was saved/restored must not strand
     * it on a dead route); unknown ids keep their persisted route so a
     * future-version action degrades to plain navigation.
     */
    fun resolveRoute(actionTypeId: String, persistedRoute: String): String =
        findById(actionTypeId)?.toolRoute ?: persistedRoute

    /**
     * Blank, whitespace-bearing, or still-templated (`…{arg}…`) routes can
     * never navigate. Whitespace rejection mirrors the backup restore
     * sanitizer (`route.any { it.isWhitespace() }`).
     */
    fun isValidRoute(route: String): Boolean =
        route.isNotBlank() && '{' !in route && '}' !in route &&
            route.none { it.isWhitespace() }
}
