/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.dashboard

import com.frerox.toolz.data.backup.clampPinnedCustomActions
import com.frerox.toolz.data.backup.sanitizeDashboardBackupPayloadForRestore
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomActionPersistenceTest {

    private fun action(
        id: String = "act_1",
        toolRoute: String = "timer",
        actionTypeId: String = "timer_start_preset",
        title: String = "Start timer",
        paramsJson: String = "{}",
        pinToPill: Boolean = false,
        sortOrder: Int = 0,
        createdAt: Long = 0L,
    ) = CustomActionEntity(
        id = id,
        toolRoute = toolRoute,
        actionTypeId = actionTypeId,
        title = title,
        subtitle = "Timer",
        iconName = "timer",
        colorHex = 0xFF43A047,
        paramsJson = paramsJson,
        pinToPill = pinToPill,
        sortOrder = sortOrder,
        createdAt = createdAt,
    )

    private fun finalOrder(
        actions: List<CustomActionEntity>,
        updates: List<CustomActionEntity>,
    ): List<String> {
        val byId = (actions.associateBy { it.id } + updates.associateBy { it.id }).values
        return byId.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }, { it.id })).map { it.id }
    }

    private fun tile(
        id: String,
        homeId: String,
        refId: String,
        type: String = GridItemType.ACTION_BUTTON,
        sortOrder: Int = 0,
    ) = DashboardGridItemEntity(
        id = id,
        homeId = homeId,
        itemType = type,
        refId = refId,
        sortOrder = sortOrder,
        sectionId = "sec_${homeId}_general",
    )

    // ── Save validation bounds ────────────────────────────────────────────

    @Test
    fun `save validation accepts title 1 to 48 and params up to 16384`() {
        assertTrue(isValidCustomActionForSave(action(title = "x")))
        assertTrue(isValidCustomActionForSave(action(title = "x".repeat(48))))
        assertTrue(isValidCustomActionForSave(action(title = "  padded  ")))
        assertTrue(isValidCustomActionForSave(action(paramsJson = "x".repeat(16_384))))
    }

    @Test
    fun `save validation rejects blank or overlong titles and oversized params`() {
        assertFalse(isValidCustomActionForSave(action(title = "")))
        assertFalse(isValidCustomActionForSave(action(title = "   ")))
        assertFalse(isValidCustomActionForSave(action(title = "x".repeat(49))))
        assertFalse(isValidCustomActionForSave(action(paramsJson = "x".repeat(16_385))))
    }

    // ── Canonical params (mirrors studio normalization) ───────────────────

    @Test
    fun `canonical params coerce known templates and drop unknown keys`() {
        // Out-of-range duration clamps to the studio's 1..180 window.
        val clamped = canonicalCustomActionParams(
            "timer_start_preset",
            """{"intValues":{"minutes":999,"junk":7},"stringValues":{"note_title":" x "}}""",
        )
        assertEquals(ActionParamsPayload(mapOf("minutes" to 180)).toJson(), clamped)

        // Missing values fill template defaults.
        assertEquals(
            ActionParamsPayload(mapOf("minutes" to 5)).toJson(),
            canonicalCustomActionParams("timer_start_preset", "{}"),
        )

        // Text params are trimmed; int ranges clamp to their spec.
        val notepad = canonicalCustomActionParams(
            "notepad_new",
            ActionParamsPayload(stringValues = mapOf("note_title" to "  hi  ")).toJson(),
        )
        // note_body is now a spec key (E3): its empty default fills in.
        assertEquals(
            ActionParamsPayload(stringValues = mapOf("note_title" to "hi", "note_body" to "")).toJson(),
            notepad,
        )
        val passgen = canonicalCustomActionParams(
            "passgen_copy",
            ActionParamsPayload(mapOf("length" to 999)).toJson(),
        )
        assertEquals(ActionParamsPayload(mapOf("length" to 32)).toJson(), passgen)
    }

    @Test
    fun `canonical params sort keys for unknown templates`() {
        val a = canonicalCustomActionParams(
            "future_action",
            """{"intValues":{"b":2,"a":1},"stringValues":{"y":"s","x":"t"}}""",
        )
        val b = canonicalCustomActionParams(
            "future_action",
            """{"stringValues":{"x":"t","y":"s"},"intValues":{"a":1,"b":2}}""",
        )
        assertEquals(a, b)
    }

    @Test
    fun `duplicate detection matches canonical params and case-insensitive title`() {
        // Legacy row saved with raw out-of-range params + junk key.
        val existing = action(
            id = "act_old",
            title = "My Timer",
            paramsJson = """{"intValues":{"minutes":999,"junk":1}}""",
        )
        val candidate = action(
            id = "act_new",
            title = "  my timer ",
            paramsJson = ActionParamsPayload(mapOf("minutes" to 180)).toJson(),
        )
        assertEquals(existing, findDuplicateCustomAction(listOf(existing), candidate))

        // Same id is an in-place edit, never a merge.
        assertNull(findDuplicateCustomAction(listOf(existing), existing.copy(id = "act_old")))

        // Different canonical params or title miss.
        val differentParams = candidate.copy(
            paramsJson = ActionParamsPayload(mapOf("minutes" to 10)).toJson(),
        )
        assertNull(findDuplicateCustomAction(listOf(existing), differentParams))
        assertNull(findDuplicateCustomAction(listOf(existing), candidate.copy(title = "Other")))
    }

    // ── Pill cap decision ─────────────────────────────────────────────────

    @Test
    fun `pin decision caps new pins at six but always allows unpin and re-pin`() {
        assertEquals(
            PinCustomActionResult.CapReached,
            resolvePinCustomActionResult(pinnedCount = 6, alreadyPinned = false, requested = true),
        )
        assertEquals(
            PinCustomActionResult.Done,
            resolvePinCustomActionResult(pinnedCount = 5, alreadyPinned = false, requested = true),
        )
        assertEquals(
            PinCustomActionResult.Done,
            resolvePinCustomActionResult(pinnedCount = 6, alreadyPinned = true, requested = true),
        )
        assertEquals(
            PinCustomActionResult.Done,
            resolvePinCustomActionResult(pinnedCount = 6, alreadyPinned = true, requested = false),
        )
        assertEquals(
            PinCustomActionResult.Done,
            resolvePinCustomActionResult(pinnedCount = 0, alreadyPinned = false, requested = false),
        )
    }

    // ── Reorder plan ──────────────────────────────────────────────────────

    @Test
    fun `reorder plan applies a full reorder with diff-only rows`() {
        val current = listOf(
            action(id = "a", sortOrder = 0, createdAt = 1),
            action(id = "b", sortOrder = 1, createdAt = 2),
            action(id = "c", sortOrder = 2, createdAt = 3),
        )
        val plan = planCustomActionReorder(current, listOf("c", "b", "a"))
        assertEquals(listOf("c", "b", "a"), finalOrder(current, plan))
        // b already sits at index 1 — no redundant upsert for it.
        assertEquals(setOf("a", "c"), plan.map { it.id }.toSet())
    }

    @Test
    fun `reorder plan anchors unlisted actions in their slots`() {
        val current = listOf(
            action(id = "a", sortOrder = 0, createdAt = 1),
            action(id = "b", sortOrder = 1, createdAt = 2),
            action(id = "c", sortOrder = 2, createdAt = 3),
        )
        // b is unlisted (e.g. hidden in the studio): it keeps the middle
        // slot while a and c swap around it.
        val plan = planCustomActionReorder(current, listOf("c", "a"))
        assertEquals(listOf("c", "b", "a"), finalOrder(current, plan))
    }

    @Test
    fun `reorder plan ignores unknown ids and is empty when already ordered`() {
        val current = listOf(
            action(id = "a", sortOrder = 0, createdAt = 1),
            action(id = "b", sortOrder = 1, createdAt = 2),
            action(id = "c", sortOrder = 2, createdAt = 3),
        )
        assertTrue(planCustomActionReorder(current, listOf("a", "b", "c")).isEmpty())
        assertEquals(
            listOf("c", "a", "b"),
            finalOrder(current, planCustomActionReorder(current, listOf("ghost", "c", "a", "b"))),
        )
    }

    @Test
    fun `reorder plan densifies legacy all-zero sortOrders by createdAt`() {
        val legacy = listOf(
            action(id = "c", sortOrder = 0, createdAt = 30),
            action(id = "a", sortOrder = 0, createdAt = 10),
            action(id = "b", sortOrder = 0, createdAt = 20),
        )
        val plan = planCustomActionReorder(legacy, emptyList())
        assertEquals(listOf("a", "b", "c"), finalOrder(legacy, plan))
        assertEquals(listOf(1, 2), plan.map { it.sortOrder }.sorted())
    }

    // ── Backup payload sortOrder round-trip ───────────────────────────────

    @Test
    fun `backup payload preserves sortOrder through serialization`() {
        val payload = DashboardBackupPayload(
            version = 2,
            customActions = listOf(
                action(id = "act_1", sortOrder = 7, pinToPill = true, createdAt = 42),
                action(id = "act_2", sortOrder = 3, createdAt = 41),
            ),
        )
        val json = Json.encodeToString(DashboardBackupPayload.serializer(), payload)
        val decoded = Json { ignoreUnknownKeys = true }
            .decodeFromString(DashboardBackupPayload.serializer(), json)
        assertEquals(payload, decoded)
        assertEquals(listOf(7, 3), decoded.customActions.map { it.sortOrder })
    }

    @Test
    fun `legacy backup JSON without sortOrder decodes to zero`() {
        val legacyJson = """{"customActions":[{"id":"act_1","toolRoute":"timer",""" +
            """"actionTypeId":"timer_start_preset","title":"Start","iconName":"timer","colorHex":123}]}"""
        val decoded = Json { ignoreUnknownKeys = true }
            .decodeFromString(DashboardBackupPayload.serializer(), legacyJson)
        assertEquals(0, decoded.customActions.single().sortOrder)
    }

    // ── Restore sanitizer: pin clamp + sortOrder preservation ─────────────

    @Test
    fun `restore sanitizer clamps pill pins to first six by sortOrder then createdAt`() {
        val pinned = listOf(
            action(id = "p1", pinToPill = true, sortOrder = 5, createdAt = 100),
            action(id = "p2", pinToPill = true, sortOrder = 1, createdAt = 900),
            action(id = "p3", pinToPill = true, sortOrder = 3, createdAt = 300),
            action(id = "p4", pinToPill = true, sortOrder = 2, createdAt = 200),
            action(id = "p5", pinToPill = true, sortOrder = 4, createdAt = 400),
            action(id = "p6", pinToPill = true, sortOrder = 0, createdAt = 999),
            action(id = "p7", pinToPill = true, sortOrder = 7, createdAt = 700),
            action(id = "p8", pinToPill = true, sortOrder = 6, createdAt = 600),
        )
        val sanitized = sanitizeDashboardBackupPayloadForRestore(
            DashboardBackupPayload(version = 2, customActions = pinned)
        )
        val stillPinned = sanitized.customActions.filter { it.pinToPill }.map { it.id }.toSet()
        assertEquals(setOf("p6", "p2", "p4", "p3", "p5", "p1"), stillPinned)
        // sortOrder survives sanitization untouched for every entry.
        assertEquals(
            pinned.associate { it.id to it.sortOrder },
            sanitized.customActions.associate { it.id to it.sortOrder },
        )
    }

    @Test
    fun `pin clamp breaks sortOrder ties by createdAt and leaves under-cap lists untouched`() {
        val tied = (0..4).map { i ->
            action(id = "t$i", pinToPill = true, sortOrder = i, createdAt = i.toLong())
        } + listOf(
            action(id = "t5", pinToPill = true, sortOrder = 5, createdAt = 500),
            action(id = "t6", pinToPill = true, sortOrder = 5, createdAt = 100),
        )
        val clamped = clampPinnedCustomActions(tied)
        // t6 (earlier createdAt) takes the last pill slot over t5.
        assertEquals(false, clamped.first { it.id == "t5" }.pinToPill)
        assertEquals(true, clamped.first { it.id == "t6" }.pinToPill)

        val underCap = tied.take(3)
        assertEquals(underCap, clampPinnedCustomActions(underCap))
    }

    @Test
    fun `restore sanitizer drops one bad entry without losing the rest`() {
        val payload = DashboardBackupPayload(
            customActions = listOf(
                action(id = "act_good_1", sortOrder = 2),
                action(id = "bad id!", sortOrder = 0),
                action(id = "act_good_2", sortOrder = 1),
            ),
        )
        val sanitized = sanitizeDashboardBackupPayloadForRestore(payload)
        assertEquals(listOf("act_good_1", "act_good_2"), sanitized.customActions.map { it.id })
        assertEquals(listOf(2, 1), sanitized.customActions.map { it.sortOrder })
    }

    // ── Edit-into-duplicate: source cleanup plan ──────────────────────────

    @Test
    fun `merge cleanup repoints source tiles except on homes the survivor already occupies`() {
        val allTiles = listOf(
            // Survivor already on home_1 (button) — source tile there drops.
            tile(id = "surv_h1", homeId = "home_1", refId = "act_survivor"),
            tile(id = "src_h1", homeId = "home_1", refId = "act_source"),
            tile(id = "src_h1_widget", homeId = "home_1", refId = "act_source", type = GridItemType.ACTION_WIDGET),
            // Survivor absent on home_2 — source widget repoints.
            tile(id = "src_h2", homeId = "home_2", refId = "act_source", type = GridItemType.ACTION_WIDGET),
            // Unrelated tiles are never touched.
            tile(id = "other", homeId = "home_2", refId = "act_other"),
            tile(id = "tool", homeId = "home_1", refId = "act_source", type = GridItemType.TOOL),
        )
        val plan = planMergeSourceCleanup("act_source", "act_survivor", allTiles)
        assertEquals(listOf("src_h2"), plan.tilesToRepoint.map { it.id })
        assertEquals("act_survivor", plan.tilesToRepoint.single().refId)
        assertEquals(listOf("src_h1", "src_h1_widget"), plan.tileIdsToDrop)
    }

    @Test
    fun `merge cleanup repoints everything when survivor has no tiles`() {
        val allTiles = listOf(
            tile(id = "src_h1", homeId = "home_1", refId = "act_source"),
            tile(id = "src_h2", homeId = "home_2", refId = "act_source", type = GridItemType.ACTION_WIDGET),
        )
        val plan = planMergeSourceCleanup("act_source", "act_survivor", allTiles)
        assertEquals(listOf("src_h1", "src_h2"), plan.tilesToRepoint.map { it.id })
        assertTrue(plan.tileIdsToDrop.isEmpty())
        assertTrue(plan.tilesToRepoint.all { it.refId == "act_survivor" })
    }

    @Test
    fun `merge cleanup claims a home on first repoint so a second source tile there drops`() {
        val allTiles = listOf(
            tile(id = "src_a", homeId = "home_1", refId = "act_source", sortOrder = 1),
            tile(id = "src_b", homeId = "home_1", refId = "act_source", sortOrder = 2),
        )
        val plan = planMergeSourceCleanup("act_source", "act_survivor", allTiles)
        assertEquals(listOf("src_a"), plan.tilesToRepoint.map { it.id })
        assertEquals(listOf("src_b"), plan.tileIdsToDrop)
    }

    @Test
    fun `merge cleanup is a no-op for identical source and survivor`() {
        val plan = planMergeSourceCleanup(
            "act_x",
            "act_x",
            listOf(tile(id = "t1", homeId = "home_1", refId = "act_x")),
        )
        assertTrue(plan.tilesToRepoint.isEmpty())
        assertTrue(plan.tileIdsToDrop.isEmpty())
    }

    // ── Save outcome: pinCapped decision ──────────────────────────────────

    @Test
    fun `save outcome pinCapped is true only when a requested pin hits the cap`() {
        // Mirrors the repo computation: pinCapped == decision == CapReached,
        // for every result kind (create target=null, update target=byId,
        // merge target=duplicate).
        fun pinCapped(pinnedCount: Int, targetPinned: Boolean?, requested: Boolean): Boolean =
            resolvePinCustomActionResult(
                pinnedCount = pinnedCount,
                alreadyPinned = targetPinned == true,
                requested = requested,
            ) == PinCustomActionResult.CapReached

        assertTrue(pinCapped(pinnedCount = 6, targetPinned = null, requested = true))   // create capped
        assertTrue(pinCapped(pinnedCount = 6, targetPinned = false, requested = true))  // update/merge capped
        assertFalse(pinCapped(pinnedCount = 6, targetPinned = true, requested = true))  // already pinned
        assertFalse(pinCapped(pinnedCount = 6, targetPinned = false, requested = false)) // unpin/edit-off
        assertFalse(pinCapped(pinnedCount = 5, targetPinned = null, requested = true))  // room left

        // Outcome shape: success carries the survivor id, rejection neither.
        val created = SaveCustomActionOutcome(SaveCustomActionResult.Created, "act_new", pinCapped = true)
        assertEquals("act_new", created.savedId)
        assertTrue(created.pinCapped)
        val rejected = SaveCustomActionOutcome(SaveCustomActionResult.Rejected, null, pinCapped = false)
        assertNull(rejected.savedId)
        assertFalse(rejected.pinCapped)
    }

    // ── Undo snapshot (compile-level: repo fun needs Room) ────────────────

    @Test
    fun `undo snapshot carries action and tiles`() {
        // deleteCustomActionWithUndoSnapshot itself reads/deletes via Room
        // under the layout lock, so it cannot run in a pure unit test; this
        // pins the snapshot shape the VM undo path consumes.
        val snapshot = CustomActionUndoSnapshot(
            action = action(id = "act_gone"),
            tiles = listOf(tile(id = "t1", homeId = "home_1", refId = "act_gone")),
        )
        assertEquals("act_gone", snapshot.action.id)
        assertEquals(listOf("t1"), snapshot.tiles.map { it.id })
    }
}
