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

import android.content.Context
import androidx.annotation.StringRes
import com.frerox.toolz.R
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
    @get:StringRes abstract val labelRes: Int

    data class DurationMinutes(
        override val key: String = "minutes",
        @StringRes override val labelRes: Int = R.string.st_Actions_DurationLabel,
        val defaultMinutes: Int = 5,
        val minMinutes: Int = 1,
        val maxMinutes: Int = 180,
        val presets: List<Int> = listOf(1, 5, 10, 15, 25, 45),
    ) : ActionParamSpec()

    data class TextValue(
        override val key: String,
        @StringRes override val labelRes: Int,
        @StringRes val placeholderRes: Int = 0,
        val defaultValue: String = "",
        val multiline: Boolean = false,
    ) : ActionParamSpec()

    data class IntRangeValue(
        override val key: String,
        @StringRes override val labelRes: Int,
        val min: Int,
        val max: Int,
        val defaultValue: Int,
    ) : ActionParamSpec()
}

data class ToolActionTemplate(
    val id: String,
    val toolRoute: String,
    @StringRes val toolNameRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val iconName: String,
    val defaultColorHex: Long,
    val params: List<ActionParamSpec> = emptyList(),
    val supportsSilentExecution: Boolean = true,
    val titleUsesToolName: Boolean = false,
)

/** Formats [ToolActionTemplate.titleRes], passing the tool name when the title is templated with it. */
fun ToolActionTemplate.resolveTitle(context: Context): String =
    if (titleUsesToolName) {
        context.getString(titleRes, context.getString(toolNameRes))
    } else {
        context.getString(titleRes)
    }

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
            toolNameRes = R.string.st_Tool_Timer,
            titleRes = R.string.st_ActionTpl_TimerStartPreset_Title,
            descriptionRes = R.string.st_ActionTpl_TimerStartPreset_Desc,
            iconName = "timer",
            defaultColorHex = 0xFF43A047,
            params = listOf(ActionParamSpec.DurationMinutes(defaultMinutes = 5)),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "timer_toggle",
            toolRoute = Screen.Timer.route,
            toolNameRes = R.string.st_Tool_Timer,
            titleRes = R.string.st_ActionTpl_TimerToggle_Title,
            descriptionRes = R.string.st_ActionTpl_TimerToggle_Desc,
            iconName = "timer",
            defaultColorHex = 0xFF43A047,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "timer_add_time",
            toolRoute = Screen.Timer.route,
            toolNameRes = R.string.st_Tool_Timer,
            titleRes = R.string.st_ActionTpl_TimerAddTime_Title,
            descriptionRes = R.string.st_ActionTpl_TimerAddTime_Desc,
            iconName = "timer",
            defaultColorHex = 0xFF43A047,
            params = listOf(ActionParamSpec.DurationMinutes(defaultMinutes = 5)),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "timer_cancel",
            toolRoute = Screen.Timer.route,
            toolNameRes = R.string.st_Tool_Timer,
            titleRes = R.string.st_ActionTpl_TimerCancel_Title,
            descriptionRes = R.string.st_ActionTpl_TimerCancel_Desc,
            iconName = "timer",
            defaultColorHex = 0xFF43A047,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "pomodoro_start",
            toolRoute = Screen.Pomodoro.route,
            toolNameRes = R.string.st_Tool_Pomodoro,
            titleRes = R.string.st_ActionTpl_PomodoroStart_Title,
            descriptionRes = R.string.st_ActionTpl_PomodoroStart_Desc,
            iconName = "pomodoro",
            defaultColorHex = 0xFFFF5252,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "pomodoro_cancel",
            toolRoute = Screen.Pomodoro.route,
            toolNameRes = R.string.st_Tool_Pomodoro,
            titleRes = R.string.st_ActionTpl_PomodoroCancel_Title,
            descriptionRes = R.string.st_ActionTpl_PomodoroCancel_Desc,
            iconName = "pomodoro",
            defaultColorHex = 0xFFFF5252,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "stopwatch_toggle",
            toolRoute = Screen.Stopwatch.route,
            toolNameRes = R.string.st_Tool_Stopwatch,
            titleRes = R.string.st_ActionTpl_StopwatchToggle_Title,
            descriptionRes = R.string.st_ActionTpl_StopwatchToggle_Desc,
            iconName = "bolt",
            defaultColorHex = 0xFFFB8C00,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "stopwatch_lap",
            toolRoute = Screen.Stopwatch.route,
            toolNameRes = R.string.st_Tool_Stopwatch,
            titleRes = R.string.st_ActionTpl_StopwatchLap_Title,
            descriptionRes = R.string.st_ActionTpl_StopwatchLap_Desc,
            iconName = "bolt",
            defaultColorHex = 0xFFFB8C00,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "stopwatch_reset",
            toolRoute = Screen.Stopwatch.route,
            toolNameRes = R.string.st_Tool_Stopwatch,
            titleRes = R.string.st_ActionTpl_StopwatchReset_Title,
            descriptionRes = R.string.st_ActionTpl_StopwatchReset_Desc,
            iconName = "bolt",
            defaultColorHex = 0xFFFB8C00,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "caffeinate_toggle",
            toolRoute = Screen.Caffeinate.route,
            toolNameRes = R.string.st_Tool_Caffeinate,
            titleRes = R.string.st_ActionTpl_CaffeinateToggle_Title,
            descriptionRes = R.string.st_ActionTpl_CaffeinateToggle_Desc,
            iconName = "coffee",
            defaultColorHex = 0xFF6F4E37,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "caffeinate_timed",
            toolRoute = Screen.Caffeinate.route,
            toolNameRes = R.string.st_Tool_Caffeinate,
            titleRes = R.string.st_ActionTpl_CaffeinateTimed_Title,
            descriptionRes = R.string.st_ActionTpl_CaffeinateTimed_Desc,
            iconName = "coffee",
            defaultColorHex = 0xFF6F4E37,
            params = listOf(
                ActionParamSpec.DurationMinutes(
                    defaultMinutes = 30,
                    presets = listOf(15, 30, 60, 120),
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "todo_open",
            toolRoute = Screen.Todo.route,
            toolNameRes = R.string.st_Tool_TodoList,
            titleRes = R.string.st_ActionTpl_TodoOpen_Title,
            descriptionRes = R.string.st_ActionTpl_TodoOpen_Desc,
            iconName = "task",
            defaultColorHex = 0xFF43A047,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "todo_add",
            toolRoute = Screen.Todo.route,
            toolNameRes = R.string.st_Tool_TodoList,
            titleRes = R.string.st_ActionTpl_TodoAdd_Title,
            descriptionRes = R.string.st_ActionTpl_TodoAdd_Desc,
            iconName = "task",
            defaultColorHex = 0xFF43A047,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "task_title",
                    labelRes = R.string.st_Actions_TaskTitleLabel,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "calendar_add_event",
            toolRoute = Screen.Calendar.route,
            toolNameRes = R.string.st_Tool_Calendar,
            titleRes = R.string.st_ActionTpl_CalendarAddEvent_Title,
            descriptionRes = R.string.st_ActionTpl_CalendarAddEvent_Desc,
            iconName = "schedule",
            defaultColorHex = 0xFF6200EE,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "event_title",
                    labelRes = R.string.st_Actions_EventTitleLabel,
                ),
                ActionParamSpec.DurationMinutes(
                    labelRes = R.string.st_Actions_EventStartLabel,
                    defaultMinutes = 60,
                    presets = listOf(15, 30, 60, 120),
                ),
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "worldclock_add_zone",
            toolRoute = Screen.WorldClock.route,
            toolNameRes = R.string.st_Tool_WorldClock,
            titleRes = R.string.st_ActionTpl_WorldClockAddZone_Title,
            descriptionRes = R.string.st_ActionTpl_WorldClockAddZone_Desc,
            iconName = "schedule",
            defaultColorHex = 0xFF00897B,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "zone_id",
                    labelRes = R.string.st_Actions_ZoneIdLabel,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "notepad_new",
            toolRoute = Screen.Notepad.route,
            toolNameRes = R.string.st_Tool_Notepad,
            titleRes = R.string.st_ActionTpl_NoteNew_Title,
            descriptionRes = R.string.st_ActionTpl_NoteNew_Desc,
            iconName = "note",
            defaultColorHex = 0xFFFDD835,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "note_title",
                    labelRes = R.string.st_Actions_NoteTitleLabel,
                    placeholderRes = R.string.st_Actions_NoteTitleHint,
                ),
                ActionParamSpec.TextValue(
                    key = "note_body",
                    labelRes = R.string.st_Actions_NoteBodyLabel,
                    multiline = true,
                ),
            ),
            supportsSilentExecution = false,
        ),

        // ── Media & Audio ─────────────────────────────────────────────────────
        ToolActionTemplate(
            id = "music_most_played",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolNameRes = R.string.st_Tool_MusicPlayer,
            titleRes = R.string.st_ActionTpl_MusicMostPlayed_Title,
            descriptionRes = R.string.st_ActionTpl_MusicMostPlayed_Desc,
            iconName = "music",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "music_toggle",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolNameRes = R.string.st_Tool_MusicPlayer,
            titleRes = R.string.st_ActionTpl_MusicToggle_Title,
            descriptionRes = R.string.st_ActionTpl_MusicToggle_Desc,
            iconName = "play",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "music_shuffle",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolNameRes = R.string.st_Tool_MusicPlayer,
            titleRes = R.string.st_ActionTpl_MusicShuffle_Title,
            descriptionRes = R.string.st_ActionTpl_MusicShuffle_Desc,
            iconName = "music",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "music_next",
            toolRoute = Screen.MusicPlayer.createRoute(0),
            toolNameRes = R.string.st_Tool_MusicPlayer,
            titleRes = R.string.st_ActionTpl_MusicNext_Title,
            descriptionRes = R.string.st_ActionTpl_MusicNext_Desc,
            iconName = "music",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "recorder_start",
            toolRoute = Screen.VoiceRecorder.route,
            toolNameRes = R.string.st_Tool_VoiceRecorder,
            titleRes = R.string.st_ActionTpl_RecorderStart_Title,
            descriptionRes = R.string.st_ActionTpl_RecorderStart_Desc,
            iconName = "mic",
            defaultColorHex = 0xFFE53935,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "recorder_stop",
            toolRoute = Screen.VoiceRecorder.route,
            toolNameRes = R.string.st_Tool_VoiceRecorder,
            titleRes = R.string.st_ActionTpl_RecorderStop_Title,
            descriptionRes = R.string.st_ActionTpl_RecorderStop_Desc,
            iconName = "mic",
            defaultColorHex = 0xFFE53935,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "recorder_pause",
            toolRoute = Screen.VoiceRecorder.route,
            toolNameRes = R.string.st_Tool_VoiceRecorder,
            titleRes = R.string.st_ActionTpl_RecorderPause_Title,
            descriptionRes = R.string.st_ActionTpl_RecorderPause_Desc,
            iconName = "mic",
            defaultColorHex = 0xFFE53935,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "downloader_open",
            toolRoute = Screen.MediaDownloader.homeRoute,
            toolNameRes = R.string.st_Tool_MediaDownloader,
            titleRes = R.string.st_ActionTpl_DownloaderOpen_Title,
            descriptionRes = R.string.st_ActionTpl_DownloaderOpen_Desc,
            iconName = "download",
            defaultColorHex = 0xFF00ACC1,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "downloader_url",
            toolRoute = Screen.MediaDownloader.homeRoute,
            toolNameRes = R.string.st_Tool_MediaDownloader,
            titleRes = R.string.st_ActionTpl_DownloaderUrl_Title,
            descriptionRes = R.string.st_ActionTpl_DownloaderUrl_Desc,
            iconName = "download",
            defaultColorHex = 0xFF00ACC1,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "url",
                    labelRes = R.string.st_Actions_DownloadUrlLabel,
                )
            ),
            supportsSilentExecution = false,
        ),

        // ── Light, Sensors & Optics ───────────────────────────────────────────
        ToolActionTemplate(
            id = "flashlight_toggle",
            toolRoute = Screen.Flashlight.route,
            toolNameRes = R.string.st_Tool_Flashlight,
            titleRes = R.string.st_ActionTpl_FlashlightToggle_Title,
            descriptionRes = R.string.st_ActionTpl_FlashlightToggle_Desc,
            iconName = "flashlight",
            defaultColorHex = 0xFFFFD600,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "scanner_open",
            toolRoute = Screen.Scanner.createRoute(),
            toolNameRes = R.string.st_Tool_QRScanner,
            titleRes = R.string.st_ActionTpl_ScannerOpen_Title,
            descriptionRes = R.string.st_ActionTpl_ScannerOpen_Desc,
            iconName = "qr",
            defaultColorHex = 0xFF546E7A,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "qr_generate_save",
            toolRoute = Screen.QrGenerator.route,
            toolNameRes = R.string.st_Tool_QrGenerator,
            titleRes = R.string.st_ActionTpl_QrGenerateSave_Title,
            descriptionRes = R.string.st_ActionTpl_QrGenerateSave_Desc,
            iconName = "qr",
            defaultColorHex = 0xFF546E7A,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "payload",
                    labelRes = R.string.st_Actions_QrPayloadLabel,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "compass_open",
            toolRoute = Screen.Compass.route,
            toolNameRes = R.string.st_Tool_Compass,
            titleRes = R.string.st_ActionTpl_CompassOpen_Title,
            descriptionRes = R.string.st_ActionTpl_CompassOpen_Desc,
            iconName = "compass",
            defaultColorHex = 0xFF00897B,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "speedometer_open",
            toolRoute = Screen.Speedometer.route,
            toolNameRes = R.string.st_Tool_Speedometer,
            titleRes = R.string.st_ActionTpl_SpeedometerOpen_Title,
            descriptionRes = R.string.st_ActionTpl_SpeedometerOpen_Desc,
            iconName = "speed",
            defaultColorHex = 0xFF1976D2,
            supportsSilentExecution = false,
        ),

        // ── Utilities, AI & System ────────────────────────────────────────────
        ToolActionTemplate(
            id = "passgen_copy",
            toolRoute = Screen.PasswordGenerator.route,
            toolNameRes = R.string.st_Tool_PasswordGenerator,
            titleRes = R.string.st_ActionTpl_PassgenCopy_Title,
            descriptionRes = R.string.st_ActionTpl_PassgenCopy_Desc,
            iconName = "key",
            defaultColorHex = 0xFF455A64,
            params = listOf(
                ActionParamSpec.IntRangeValue(
                    key = "length",
                    labelRes = R.string.st_Actions_PasswordLengthLabel,
                    min = 8,
                    max = 32,
                    defaultValue = 16,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "clipboard_copy_text",
            toolRoute = Screen.Clipboard.route,
            toolNameRes = R.string.st_Tool_Clipboard,
            titleRes = R.string.st_ActionTpl_ClipboardCopyText_Title,
            descriptionRes = R.string.st_ActionTpl_ClipboardCopyText_Desc,
            iconName = "bolt",
            defaultColorHex = 0xFF455A64,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "text",
                    labelRes = R.string.st_Actions_CopyTextLabel,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "clipboard_copy_latest",
            toolRoute = Screen.Clipboard.route,
            toolNameRes = R.string.st_Tool_Clipboard,
            titleRes = R.string.st_ActionTpl_ClipboardCopyLatest_Title,
            descriptionRes = R.string.st_ActionTpl_ClipboardCopyLatest_Desc,
            iconName = "note",
            defaultColorHex = 0xFF455A64,
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "crypto_sha256",
            toolRoute = Screen.SmartEncrypter.createRoute(),
            toolNameRes = R.string.st_Tool_Encrypter,
            titleRes = R.string.st_ActionTpl_CryptoSha256_Title,
            descriptionRes = R.string.st_ActionTpl_CryptoSha256_Desc,
            iconName = "key",
            defaultColorHex = 0xFF455A64,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "text",
                    labelRes = R.string.st_Actions_HashTextLabel,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "calc_open",
            toolRoute = Screen.Calculator.route,
            toolNameRes = R.string.st_Tool_Calculator,
            titleRes = R.string.st_ActionTpl_CalcOpen_Title,
            descriptionRes = R.string.st_ActionTpl_CalcOpen_Desc,
            iconName = "calculate",
            defaultColorHex = 0xFF00ACC1,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "calculator_eval_copy",
            toolRoute = Screen.Calculator.route,
            toolNameRes = R.string.st_Tool_Calculator,
            titleRes = R.string.st_ActionTpl_CalculatorEvalCopy_Title,
            descriptionRes = R.string.st_ActionTpl_CalculatorEvalCopy_Desc,
            iconName = "calculate",
            defaultColorHex = 0xFF00ACC1,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "expression",
                    labelRes = R.string.st_Actions_ExpressionLabel,
                )
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "unit_convert_copy",
            toolRoute = Screen.UnitConverter.route,
            toolNameRes = R.string.st_Tool_UnitConverter,
            titleRes = R.string.st_ActionTpl_UnitConvertCopy_Title,
            descriptionRes = R.string.st_ActionTpl_UnitConvertCopy_Desc,
            iconName = "calculate",
            defaultColorHex = 0xFF00ACC1,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "value",
                    labelRes = R.string.st_Actions_UnitValueLabel,
                ),
                ActionParamSpec.TextValue(
                    key = "from_unit",
                    labelRes = R.string.st_Actions_UnitFromLabel,
                ),
                ActionParamSpec.TextValue(
                    key = "to_unit",
                    labelRes = R.string.st_Actions_UnitToLabel,
                ),
                ActionParamSpec.TextValue(
                    key = "type",
                    labelRes = R.string.st_Actions_UnitTypeLabel,
                ),
            ),
            supportsSilentExecution = true,
        ),
        ToolActionTemplate(
            id = "cleaner_open",
            toolRoute = Screen.FileCleaner.route,
            toolNameRes = R.string.st_Tool_FileCleaner,
            titleRes = R.string.st_ActionTpl_CleanerOpen_Title,
            descriptionRes = R.string.st_ActionTpl_CleanerOpen_Desc,
            iconName = "cleaning",
            defaultColorHex = 0xFFD81B60,
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "ai_prompt",
            toolRoute = Screen.AiAssistant.createRoute(),
            toolNameRes = R.string.st_Tool_AiAssistant,
            titleRes = R.string.st_ActionTpl_AiOpen_Title,
            descriptionRes = R.string.st_ActionTpl_AiOpen_Desc,
            iconName = "ai",
            defaultColorHex = 0xFF8E24AA,
            // No "prompt" param: the AI destination has no starter-prompt
            // argument, so a collected prompt was silently discarded.
            // Stored prompts on existing actions are ignored (open-only).
            supportsSilentExecution = false,
        ),
        ToolActionTemplate(
            id = "search_query",
            toolRoute = Screen.Search.homeRoute,
            toolNameRes = R.string.st_Tool_Search,
            titleRes = R.string.st_ActionTpl_SearchQuery_Title,
            descriptionRes = R.string.st_ActionTpl_SearchQuery_Desc,
            iconName = "compass",
            defaultColorHex = 0xFF455A64,
            params = listOf(
                ActionParamSpec.TextValue(
                    key = "query",
                    labelRes = R.string.st_Actions_SearchQueryLabel,
                )
            ),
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
            ToolActionTemplate(
                id = id,
                toolRoute = route,
                toolNameRes = def.labelRes,
                titleRes = R.string.st_Actions_OpenTool,
                descriptionRes = def.descriptionRes,
                iconName = "bolt",
                defaultColorHex = 0xFF455A64,
                params = emptyList(),
                supportsSilentExecution = false,
                titleUsesToolName = true,
            )
        }
    }

    /** Lowercase alnum/underscore slug of [route] for generated template ids. */
    private fun routeSlug(route: String): String =
        route.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    fun groupedByTool(): Map<Int, List<ToolActionTemplate>> =
        templates.groupBy { it.toolNameRes }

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
