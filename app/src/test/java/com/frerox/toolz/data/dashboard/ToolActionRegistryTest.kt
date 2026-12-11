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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolActionRegistryTest {

    // Ids with an explicit branch in ToolActionExecutor's when(...). A
    // silent template without one would degrade to plain navigation even
    // when the user turned "open tool after running" off.
    private val executorHandledIds = setOf(
        "timer_start_preset", "timer_toggle", "pomodoro_start",
        "stopwatch_toggle", "stopwatch_lap", "caffeinate_toggle",
        "music_most_played", "music_toggle", "music_shuffle",
        "recorder_start", "flashlight_toggle", "notepad_new", "passgen_copy",
        // Phase 2 slice E3 useful actions.
        "timer_add_time", "timer_cancel", "pomodoro_cancel", "stopwatch_reset",
        "caffeinate_timed", "todo_add", "calendar_add_event", "worldclock_add_zone",
        "music_next", "recorder_stop", "recorder_pause",
        "clipboard_copy_text", "clipboard_copy_latest", "crypto_sha256",
        "calculator_eval_copy", "unit_convert_copy", "qr_generate_save",
        "search_query", "downloader_url",
    )

    @Test
    fun `template ids are unique and routes are navigable`() {
        val ids = ToolActionRegistry.templates.map { it.id }
        assertEquals(ids.toSet().size, ids.size)
        assertTrue(ids.all { it.isNotBlank() })
        assertTrue(ToolActionRegistry.templates.all { ToolActionRegistry.isValidRoute(it.toolRoute) })
        assertTrue(ToolActionRegistry.templates.all { it.titleRes != 0 && it.toolNameRes != 0 })
    }

    @Test
    fun `every silent template has an explicit executor branch`() {
        val silent = ToolActionRegistry.templates.filter { it.supportsSilentExecution }
        assertTrue(silent.isNotEmpty())
        val unhandled = silent.map { it.id }.filter { it !in executorHandledIds }
        assertTrue("silent templates without executor handling: $unhandled", unhandled.isEmpty())
        // ...and every handled id is still a registered template.
        val registered = ToolActionRegistry.templates.map { it.id }.toSet()
        assertTrue(registered.containsAll(executorHandledIds))
    }

    @Test
    fun `findById and resolveRoute prefer the template route for known ids`() {
        assertEquals(null, ToolActionRegistry.findById("no_such_action"))
        // Stale persisted route (saved before a rename, or from a backup)
        // must not strand a known action on a dead route.
        assertEquals(
            ToolActionRegistry.findById("timer_start_preset")!!.toolRoute,
            ToolActionRegistry.resolveRoute("timer_start_preset", "legacy_dead_route"),
        )
        // Unknown ids (e.g. restored from a newer backup) keep their route.
        assertEquals("future_route", ToolActionRegistry.resolveRoute("future_action", "future_route"))
    }

    @Test
    fun `isValidRoute rejects blank and unfilled template routes`() {
        assertTrue(ToolActionRegistry.isValidRoute("timer"))
        assertTrue(ToolActionRegistry.isValidRoute("music_player?tab=0"))
        assertFalse(ToolActionRegistry.isValidRoute(""))
        assertFalse(ToolActionRegistry.isValidRoute("  "))
        assertFalse(ToolActionRegistry.isValidRoute("music_player?tab={tab}"))
        assertFalse(ToolActionRegistry.isValidRoute("ai_assistant?chatId={chatId}&isCoachMode={isCoachMode}"))
    }

    @Test
    fun `isValidRoute rejects any whitespace anywhere in the route`() {
        assertFalse(ToolActionRegistry.isValidRoute(" timer"))
        assertFalse(ToolActionRegistry.isValidRoute("timer "))
        assertFalse(ToolActionRegistry.isValidRoute("my timer"))
        assertFalse(ToolActionRegistry.isValidRoute("timer\tpreset"))
        assertFalse(ToolActionRegistry.isValidRoute("timer\npreset"))
        assertFalse(ToolActionRegistry.isValidRoute("music_player?tab=0 "))
    }

    @Test
    fun `every catalogue route is covered by a handwritten or generated template`() {
        val templateRoutes = ToolActionRegistry.templates.map { it.toolRoute }.toSet()
        val uncovered = ToolShortcutDefinitions.all
            .map { it.route }
            .filter { ToolActionRegistry.isValidRoute(it) && it !in templateRoutes }
        assertEquals("catalogue routes with no template: $uncovered", emptyList<String>(), uncovered)
    }

    @Test
    fun `generated open-only templates have unique valid ids and no params`() {
        val generated = ToolActionRegistry.templates.filter { it.id.startsWith("open_") }
        assertTrue("expected generated templates", generated.isNotEmpty())
        assertEquals(generated.size, generated.map { it.id }.distinct().size)
        val handwrittenIds = ToolActionRegistry.templates.filterNot { it.id.startsWith("open_") }
            .map { it.id }.toSet()
        generated.forEach { tpl ->
            assertTrue("${tpl.id} is not a lowercase slug id", tpl.id.matches(Regex("[a-z0-9_]+")))
            assertFalse("${tpl.id} collides with a handwritten id", tpl.id in handwrittenIds)
            assertFalse("${tpl.id} must be open-only", tpl.supportsSilentExecution)
            assertTrue("${tpl.id} must have no params", tpl.params.isEmpty())
            assertTrue("${tpl.id} route must be valid", ToolActionRegistry.isValidRoute(tpl.toolRoute))
            assertTrue("${tpl.id} title/toolName/icon must be non-blank",
                tpl.titleRes != 0 && tpl.toolNameRes != 0 && tpl.iconName.isNotBlank())
        }
        // Generated count = catalogue routes not covered by any handwritten route.
        val handwrittenRoutes = handwrittenIds
            .mapNotNull { ToolActionRegistry.findById(it)?.toolRoute }.toSet()
        val expectedGenerated = ToolShortcutDefinitions.all
            .map { it.route }.distinct()
            .count { it !in handwrittenRoutes && ToolActionRegistry.isValidRoute(it) }
        assertEquals(expectedGenerated, generated.size)
    }

    @Test
    fun `duration spec carries bounds with sane defaults and presets`() {
        val spec = ToolActionRegistry.findById("timer_start_preset")!!.params
            .filterIsInstance<ActionParamSpec.DurationMinutes>().single()
        assertEquals(1, spec.minMinutes)
        assertEquals(180, spec.maxMinutes)
        assertTrue(spec.defaultMinutes in spec.minMinutes..spec.maxMinutes)
        assertTrue(spec.presets.all { it in spec.minMinutes..spec.maxMinutes })
        val defaults = ActionParamSpec.DurationMinutes()
        assertEquals(1, defaults.minMinutes)
        assertEquals(180, defaults.maxMinutes)
    }

    @Test
    fun `templatesForRoute and templateById mirror the registry`() {
        assertEquals(
            ToolActionRegistry.findById("timer_start_preset"),
            ToolActionRegistry.templateById("timer_start_preset"),
        )
        assertEquals(null, ToolActionRegistry.templateById("no_such_action"))
        assertEquals(
            setOf("timer_start_preset", "timer_toggle", "timer_add_time", "timer_cancel"),
            ToolActionRegistry.templatesForRoute("timer").map { it.id }.toSet(),
        )
        assertEquals(
            ToolActionRegistry.templatesForRoute("timer"),
            ToolActionRegistry.templatesByRoute("timer"),
        )
        // A generated route resolves to its single open-only template.
        val whisper = ToolActionRegistry.templatesForRoute("whisper")
        assertEquals(listOf("open_whisper"), whisper.map { it.id })
        assertFalse(whisper.single().supportsSilentExecution)
        assertTrue(ToolActionRegistry.templatesForRoute("no_such_route").isEmpty())
    }

    @Test
    fun `phase2 useful-action templates carry expected params routes and silent flags`() {
        // id -> (param keys, supportsSilentExecution, expected base route or null)
        val expected = mapOf(
            "todo_add" to Triple(listOf("task_title"), true, "todo"),
            "clipboard_copy_text" to Triple(listOf("text"), true, "clipboard"),
            "search_query" to Triple(listOf("query"), false, "search"),
            "downloader_url" to Triple(listOf("url"), false, "media_downloader"),
            "timer_add_time" to Triple(listOf("minutes"), true, "timer"),
            "timer_cancel" to Triple(emptyList<String>(), true, "timer"),
            "calendar_add_event" to Triple(listOf("event_title", "minutes"), true, "calendar"),
            "music_next" to Triple(emptyList<String>(), true, "music_player?tab=0"),
            "recorder_stop" to Triple(emptyList<String>(), true, "voice_recorder"),
            "pomodoro_cancel" to Triple(emptyList<String>(), true, "pomodoro"),
            "crypto_sha256" to Triple(listOf("text"), true, "smart_encrypter"),
            "unit_convert_copy" to Triple(
                listOf("value", "from_unit", "to_unit", "type"), true, "unit_converter",
            ),
            "clipboard_copy_latest" to Triple(emptyList<String>(), true, "clipboard"),
            "qr_generate_save" to Triple(listOf("payload"), true, "qr_generator"),
            "recorder_pause" to Triple(emptyList<String>(), true, "voice_recorder"),
            "stopwatch_reset" to Triple(emptyList<String>(), true, "stopwatch"),
            "calculator_eval_copy" to Triple(listOf("expression"), true, "calculator"),
            "caffeinate_timed" to Triple(listOf("minutes"), true, "caffeinate"),
            "worldclock_add_zone" to Triple(listOf("zone_id"), true, "world_clock"),
            // Existing template upgraded with a body param.
            "notepad_new" to Triple(listOf("note_title", "note_body"), false, "notepad"),
        )
        expected.forEach { (id, spec) ->
            val tpl = checkNotNull(ToolActionRegistry.findById(id)) { "missing template $id" }
            assertEquals("$id param keys", spec.first, tpl.params.map { it.key })
            assertEquals("$id silent flag", spec.second, tpl.supportsSilentExecution)
            assertEquals("$id base route", spec.third, tpl.toolRoute)
            assertTrue("$id route valid", ToolActionRegistry.isValidRoute(tpl.toolRoute))
            assertTrue("$id title/icon non-blank", tpl.titleRes != 0 && tpl.iconName.isNotBlank())
        }
        // Duration defaults: event starts in 60m, caffeinate runs 30m.
        val calendarSpec = ToolActionRegistry.findById("calendar_add_event")!!.params
            .filterIsInstance<ActionParamSpec.DurationMinutes>().single()
        assertEquals(60, calendarSpec.defaultMinutes)
        val caffeinateSpec = ToolActionRegistry.findById("caffeinate_timed")!!.params
            .filterIsInstance<ActionParamSpec.DurationMinutes>().single()
        assertEquals(30, caffeinateSpec.defaultMinutes)
        assertTrue(caffeinateSpec.presets.all { it in caffeinateSpec.minMinutes..caffeinateSpec.maxMinutes })
    }

    @Test
    fun `payload round-trips and tolerates blank or empty input`() {
        val payload = ActionParamsPayload(
            intValues = mapOf("minutes" to 25, "length" to 20),
            stringValues = mapOf("note_title" to "Ideas"),
        )
        assertEquals(payload, ActionParamsPayload.fromJson(payload.toJson()))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson(""))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson("{}"))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson("not json at all"))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson("[]"))
    }

    @Test
    fun `payload null maps coerce to empty instead of failing`() {
        val decoded = ActionParamsPayload.fromJson("""{"intValues":null,"stringValues":null}""")
        assertEquals(ActionParamsPayload(), decoded)
    }

    @Test
    fun `payload salvage keeps valid entries when one entry is corrupt`() {
        val decoded = ActionParamsPayload.fromJson(
            """{"intValues":{"minutes":"7","bad":"x","ok":3},"stringValues":{"note_title":"Hi","n":42}}"""
        )
        assertEquals(mapOf("minutes" to 7, "ok" to 3), decoded.intValues)
        assertEquals(mapOf("note_title" to "Hi", "n" to "42"), decoded.stringValues)
    }

    @Test
    fun `coercedInt applies defaults and clamps without throwing`() {
        val payload = ActionParamsPayload(intValues = mapOf("low" to 0, "high" to 999))
        assertEquals(5, payload.coercedInt("missing", default = 5, min = 1, max = 180))
        assertEquals(1, payload.coercedInt("low", default = 5, min = 1, max = 180))
        assertEquals(180, payload.coercedInt("high", default = 5, min = 1, max = 180))
        assertEquals(16, payload.coercedInt("missing", default = 16, min = 8, max = 32))
        // Inverted range must not throw (coerceIn requires min <= max).
        assertEquals(10, payload.coercedInt("missing", default = 5, min = 10, max = 3))
    }

    @Test
    fun `custom action survives backup payload serialization round-trip`() {
        val action = CustomActionEntity(
            id = "act_test1",
            toolRoute = "timer",
            actionTypeId = "timer_start_preset",
            title = "Start 15m timer",
            subtitle = "Timer",
            iconName = "timer",
            colorHex = 0xFF43A047,
            paramsJson = ActionParamsPayload(intValues = mapOf("minutes" to 15)).toJson(),
            openToolAfterRun = true,
            pinToPill = true,
            runCount = 3,
            lastRunAt = 123L,
            createdAt = 456L,
        )
        val payload = DashboardBackupPayload(customActions = listOf(action))
        val json = Json.encodeToString(DashboardBackupPayload.serializer(), payload)
        val decoded = Json { ignoreUnknownKeys = true }
            .decodeFromString(DashboardBackupPayload.serializer(), json)
        assertEquals(payload, decoded)
        assertEquals(15, ActionParamsPayload.fromJson(decoded.customActions.single().paramsJson).intValues["minutes"])
    }
}
