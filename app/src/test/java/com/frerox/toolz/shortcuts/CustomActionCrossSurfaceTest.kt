/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.shortcuts

import com.frerox.toolz.data.backup.sanitizeDashboardBackupPayloadForRestore
import com.frerox.toolz.data.dashboard.ActionParamSpec
import com.frerox.toolz.data.dashboard.ActionParamsPayload
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardBackupPayload
import com.frerox.toolz.data.dashboard.DashboardGridItemEntity
import com.frerox.toolz.data.dashboard.GridItemType
import com.frerox.toolz.data.dashboard.ToolActionRegistry
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomActionCrossSurfaceTest {

    private fun action(
        id: String = "act_1a2b3c4d",
        toolRoute: String = "timer",
        actionTypeId: String = "timer_start_preset",
        title: String = "Start 5m timer",
        paramsJson: String = "{}",
    ) = CustomActionEntity(
        id = id,
        toolRoute = toolRoute,
        actionTypeId = actionTypeId,
        title = title,
        subtitle = "Timer",
        iconName = "timer",
        colorHex = 0xFF43A047,
        paramsJson = paramsJson,
        // Fixed: the default is currentTimeMillis(), which encodeDefaults=false
        // omits at encode time and re-stamps at decode, breaking round-trips.
        createdAt = 1_700_000_000_000L,
    )

    // ── Shortcut id mapping (ToolShortcutManager) ─────────────────────────

    @Test
    fun `custom action shortcut id round-trips`() {
        val shortcutId = ToolShortcutManager.customActionShortcutId("act_1a2b3c4d")
        assertEquals("toolz_action_act_1a2b3c4d", shortcutId)
        assertEquals("act_1a2b3c4d", ToolShortcutManager.actionIdFromCustomActionShortcutId(shortcutId))
    }

    @Test
    fun `custom action shortcut id rejects unusable ids`() {
        assertNull(ToolShortcutManager.customActionShortcutId(null))
        assertNull(ToolShortcutManager.customActionShortcutId(""))
        assertNull(ToolShortcutManager.customActionShortcutId("   "))
        assertNull(ToolShortcutManager.customActionShortcutId("has space"))
        assertNull(ToolShortcutManager.customActionShortcutId("bad/id"))
        assertNull(ToolShortcutManager.customActionShortcutId("x".repeat(65)))
        // Unrelated/tool/preset shortcuts are never read as action pins.
        assertNull(ToolShortcutManager.actionIdFromCustomActionShortcutId("shortcut_timer"))
        assertNull(ToolShortcutManager.actionIdFromCustomActionShortcutId("toolz_tile_grape_haze"))
        assertNull(ToolShortcutManager.actionIdFromCustomActionShortcutId("toolz_action_"))
        assertNull(ToolShortcutManager.actionIdFromCustomActionShortcutId(null))
    }

    @Test
    fun `custom action id validation trims and bounds length`() {
        assertTrue(ToolShortcutManager.isValidCustomActionId("act_ABC-123"))
        assertTrue(ToolShortcutManager.isValidCustomActionId(" act_1 "))
        assertTrue(ToolShortcutManager.isValidCustomActionId("x".repeat(64)))
        assertFalse(ToolShortcutManager.isValidCustomActionId("x".repeat(65)))
        assertFalse(ToolShortcutManager.isValidCustomActionId(""))
        assertFalse(ToolShortcutManager.isValidCustomActionId(null))
        assertFalse(ToolShortcutManager.isValidCustomActionId("a/b"))
        assertFalse(ToolShortcutManager.isValidCustomActionId("a.b"))
    }

    // ── Registry invariants ───────────────────────────────────────────────

    @Test
    fun `registry template ids are unique and routes non-blank`() {
        val templates = ToolActionRegistry.templates
        assertTrue(templates.isNotEmpty())
        assertEquals(templates.size, templates.map { it.id }.distinct().size)
        templates.forEach { tpl ->
            assertTrue("blank route for ${tpl.id}", tpl.toolRoute.isNotBlank())
            assertTrue("whitespace in route for ${tpl.id}", tpl.toolRoute.none { it.isWhitespace() })
            assertTrue("blank title for ${tpl.id}", tpl.titleRes != 0)
            assertTrue("blank icon for ${tpl.id}", tpl.iconName.isNotBlank())
        }
    }

    @Test
    fun `registry param specs are self-consistent`() {
        ToolActionRegistry.templates.forEach { tpl ->
            tpl.params.forEach { spec ->
                assertTrue("blank param key in ${tpl.id}", spec.key.isNotBlank())
                when (spec) {
                    is ActionParamSpec.DurationMinutes ->
                        assertTrue(
                            "default ${spec.defaultMinutes} not in presets for ${tpl.id}",
                            spec.defaultMinutes in spec.presets,
                        )
                    is ActionParamSpec.IntRangeValue -> {
                        assertTrue("min >= max in ${tpl.id}", spec.min < spec.max)
                        assertTrue(
                            "default out of range in ${tpl.id}",
                            spec.defaultValue in spec.min..spec.max,
                        )
                    }
                    is ActionParamSpec.TextValue -> Unit
                }
            }
        }
    }

    @Test
    fun `registry lookup misses unknown ids and groups by tool name`() {
        assertNull(ToolActionRegistry.findById("nope_not_a_template"))
        assertNull(ToolActionRegistry.findById(""))
        val grouped = ToolActionRegistry.groupedByTool()
        assertEquals(
            ToolActionRegistry.templates.map { it.toolNameRes }.toSet(),
            grouped.keys,
        )
        assertEquals(
            ToolActionRegistry.templates.size,
            grouped.values.sumOf { it.size },
        )
    }

    // ── Params payload ────────────────────────────────────────────────────

    @Test
    fun `params payload round-trips and tolerates junk`() {
        val payload = ActionParamsPayload(
            intValues = mapOf("minutes" to 25, "length" to 20),
            stringValues = mapOf("note_title" to "Standup"),
        )
        val decoded = ActionParamsPayload.fromJson(payload.toJson())
        assertEquals(payload, decoded)

        // Malformed / blank / unknown-key payloads degrade to empty params
        // (executor then applies its own defaults) instead of throwing.
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson(""))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson("   "))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson("{not json"))
        assertEquals(ActionParamsPayload(), ActionParamsPayload.fromJson("""{"nope":1}"""))
    }

    // ── Backup payload restore sanitization ───────────────────────────────

    @Test
    fun `backup payload round-trips through kotlinx serialization`() {
        val payload = DashboardBackupPayload(
            version = 2,
            customActions = listOf(
                action(paramsJson = ActionParamsPayload(mapOf("minutes" to 10)).toJson()),
            ),
            gridItems = listOf(
                DashboardGridItemEntity(
                    id = "item1",
                    homeId = "home_main",
                    itemType = GridItemType.ACTION_BUTTON,
                    refId = "act_1a2b3c4d",
                    sortOrder = 0,
                ),
            ),
        )
        val json = Json.encodeToString(DashboardBackupPayload.serializer(), payload)
        val decoded = Json { ignoreUnknownKeys = true }
            .decodeFromString(DashboardBackupPayload.serializer(), json)
        assertEquals(payload, decoded)
    }

    @Test
    fun `restore sanitizer drops invalid actions and dangling action tiles`() {
        val payload = DashboardBackupPayload(
            version = 2,
            customActions = listOf(
                action(id = "act_good"),
                action(id = ""),                                     // blank id
                action(id = "act_blank_title", title = "  "),       // blank title
                action(id = "act_bad_route", toolRoute = "a b"),    // whitespace route
                action(id = "act_good"),                            // duplicate id
                action(id = "bad/id"),                              // illegal charset
            ),
            gridItems = listOf(
                DashboardGridItemEntity("i1", "h", GridItemType.ACTION_BUTTON, "act_good", 0),
                DashboardGridItemEntity("i2", "h", GridItemType.ACTION_WIDGET, "act_gone", 1),
                DashboardGridItemEntity("i3", "h", GridItemType.TOOL, "timer", 2),
            ),
        )

        val sanitized = sanitizeDashboardBackupPayloadForRestore(payload)

        assertEquals(listOf("act_good"), sanitized.customActions.map { it.id })
        // Action tiles keep only surviving refs; unrelated tiles untouched.
        assertEquals(listOf("i1", "i3"), sanitized.gridItems.map { it.id })
    }

    @Test
    fun `restore sanitizer bounds text and resets oversized params`() {
        val payload = DashboardBackupPayload(
            customActions = listOf(
                action(
                    id = "act_big",
                    title = "t".repeat(500),
                    paramsJson = "x".repeat(20_000),
                ),
            ),
        )
        val sanitized = sanitizeDashboardBackupPayloadForRestore(payload)
        assertEquals(1, sanitized.customActions.size)
        assertEquals(120, sanitized.customActions.single().title.length)
        assertEquals("{}", sanitized.customActions.single().paramsJson)
    }

    @Test
    fun `restore sanitizer keeps a clean payload unchanged`() {
        val payload = DashboardBackupPayload(
            version = 2,
            customActions = listOf(action()),
            gridItems = listOf(
                DashboardGridItemEntity("i1", "h", GridItemType.ACTION_BUTTON, "act_1a2b3c4d", 0),
            ),
        )
        assertEquals(payload, sanitizeDashboardBackupPayloadForRestore(payload))
    }
}
