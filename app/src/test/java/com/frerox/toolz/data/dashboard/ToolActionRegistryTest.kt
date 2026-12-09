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
    )

    @Test
    fun `template ids are unique and routes are navigable`() {
        val ids = ToolActionRegistry.templates.map { it.id }
        assertEquals(ids.toSet().size, ids.size)
        assertTrue(ids.all { it.isNotBlank() })
        assertTrue(ToolActionRegistry.templates.all { ToolActionRegistry.isValidRoute(it.toolRoute) })
        assertTrue(ToolActionRegistry.templates.all { it.title.isNotBlank() && it.toolName.isNotBlank() })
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
