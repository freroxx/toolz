package com.frerox.toolz.data.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardDragDropTest {

    private fun item(
        id: String,
        homeId: String = "h1",
        sectionId: String? = "s1",
        sortOrder: Int,
    ) = DashboardGridItemEntity(
        id = id,
        homeId = homeId,
        itemType = GridItemType.TOOL,
        refId = id,
        sortOrder = sortOrder,
        sectionId = sectionId,
    )

    private fun section(
        id: String,
        homeId: String = "h1",
        sortOrder: Int,
        createdAt: Long = sortOrder.toLong(),
    ) = DashboardSectionEntity(
        id = id,
        homeId = homeId,
        title = id,
        sortOrder = sortOrder,
        createdAt = createdAt,
    )

    /** Applies [updates] over [items] and returns ids in final sortOrder. */
    private fun finalOrder(
        items: List<DashboardGridItemEntity>,
        updates: List<DashboardGridItemEntity>,
    ): List<String> {
        val ids = items.map { it.id }.toSet()
        val byId = (items.associateBy { it.id } + updates.filter { it.id in ids }.associateBy { it.id }).values
        return byId.sortedBy { it.sortOrder }.map { it.id }
    }

    private fun finalById(
        items: List<DashboardGridItemEntity>,
        updates: List<DashboardGridItemEntity>,
    ): Map<String, DashboardGridItemEntity> =
        items.associateBy { it.id } + updates.associateBy { it.id }

    // ── mergeAnchoredOrder ────────────────────────────────────────────────────

    @Test
    fun `mergeAnchoredOrder applies a full reorder`() {
        assertEquals(
            listOf("c", "a", "b"),
            mergeAnchoredOrder(listOf("a", "b", "c"), listOf("c", "a", "b")),
        )
    }

    @Test
    fun `mergeAnchoredOrder keeps excluded item at its relative slot`() {
        // "hidden" is not in the caller list (e.g. offline-hidden): it must
        // stay first while the listed items reorder around it.
        assertEquals(
            listOf("hidden", "d", "c", "b"),
            mergeAnchoredOrder(listOf("hidden", "b", "c", "d"), listOf("d", "c", "b")),
        )
        // Excluded middle item keeps its slot between the reordered pair.
        assertEquals(
            listOf("c", "b", "a"),
            mergeAnchoredOrder(listOf("a", "b", "c"), listOf("c", "a")),
        )
    }

    @Test
    fun `mergeAnchoredOrder with empty ordered returns current unchanged`() {
        assertEquals(
            listOf("a", "b", "c"),
            mergeAnchoredOrder(listOf("a", "b", "c"), emptyList()),
        )
        assertEquals(emptyList<String>(), mergeAnchoredOrder(emptyList(), emptyList()))
    }

    @Test
    fun `mergeAnchoredOrder never duplicates ids`() {
        val result = mergeAnchoredOrder(
            current = listOf("a", "b", "b", "c"),
            ordered = listOf("c", "c", "a", "a", "b"),
        )
        assertEquals(result.distinct(), result)
        assertEquals(listOf("c", "a", "b"), result)
    }

    @Test
    fun `mergeAnchoredOrder appends unknown ordered ids as leftovers`() {
        assertEquals(
            listOf("b", "a", "x"),
            mergeAnchoredOrder(listOf("a", "b"), listOf("b", "a", "x")),
        )
    }

    // ── insertItemAtIndex: targetIndex excludes the moved item ───────────────

    @Test
    fun `insertItemAtIndex inserts at start middle and end`() {
        val ids = listOf("a", "b", "c", "d")
        assertEquals(listOf("x", "a", "b", "c", "d"), insertItemAtIndex(ids, "x", 0))
        assertEquals(listOf("a", "x", "b", "c", "d"), insertItemAtIndex(ids, "x", 1))
        assertEquals(listOf("a", "b", "c", "d", "x"), insertItemAtIndex(ids, "x", 4))
    }

    @Test
    fun `insertItemAtIndex null appends and out-of-range indexes coerce`() {
        val ids = listOf("a", "b", "c")
        assertEquals(listOf("a", "b", "c", "x"), insertItemAtIndex(ids, "x", null))
        assertEquals(listOf("a", "b", "c", "x"), insertItemAtIndex(ids, "x", 99))
        assertEquals(listOf("x", "a", "b", "c"), insertItemAtIndex(ids, "x", -5))
    }

    @Test
    fun `insertItemAtIndex same-section reorder uses excluding-moved indexing`() {
        val ids = listOf("a", "b", "c", "d")
        // Moving b to index 2 of the list without b ([a,c,d]) lands it third.
        assertEquals(listOf("a", "c", "b", "d"), insertItemAtIndex(ids, "b", 2))
        assertEquals(listOf("b", "a", "c", "d"), insertItemAtIndex(ids, "b", 0))
        assertEquals(listOf("a", "c", "d", "b"), insertItemAtIndex(ids, "b", null))
        // Dropping back at its own excluding-index is a no-op.
        assertEquals(ids, insertItemAtIndex(ids, "b", 1))
    }

    // ── sectionStepSwap ───────────────────────────────────────────────────────

    @Test
    fun `sectionStepSwap swaps sortOrders with the adjacent section neighbour only`() {
        // Interleaved home-global sortOrders across two sections: stepping b
        // within s1 must touch only b and its s1 neighbour c, never s2 rows.
        val homeItems = listOf(
            item("a", sectionId = "s1", sortOrder = 0),
            item("x", sectionId = "s2", sortOrder = 1),
            item("b", sectionId = "s1", sortOrder = 2),
            item("y", sectionId = "s2", sortOrder = 3),
            item("c", sectionId = "s1", sortOrder = 5),
        )
        val sectionItems = homeItems.filter { it.sectionId == "s1" }

        val forward = sectionStepSwap(sectionItems, "b", 1)
        assertEquals(setOf("b", "c"), forward.map { it.id }.toSet())
        assertEquals(5, forward.first { it.id == "b" }.sortOrder)
        assertEquals(2, forward.first { it.id == "c" }.sortOrder)
        // All other fields ride along unchanged on the copied rows.
        assertTrue(forward.all { it.homeId == "h1" && it.sectionId == "s1" && it.refId == it.id })
        assertEquals(listOf("a", "c", "b"), finalOrder(sectionItems, forward))

        val backward = sectionStepSwap(sectionItems, "b", -1)
        assertEquals(setOf("a", "b"), backward.map { it.id }.toSet())
        assertEquals(listOf("b", "a", "c"), finalOrder(sectionItems, backward))

        // Only the sign of delta matters: a large delta is still one step.
        assertEquals(forward, sectionStepSwap(sectionItems, "b", 99))
        assertEquals(backward, sectionStepSwap(sectionItems, "b", -99))
    }

    @Test
    fun `sectionStepSwap is a no-op at section boundaries and for missing ids`() {
        val sectionItems = listOf(
            item("a", sortOrder = 0),
            item("b", sortOrder = 1),
            item("c", sortOrder = 2),
        )
        assertTrue(sectionStepSwap(sectionItems, "a", -1).isEmpty())
        assertTrue(sectionStepSwap(sectionItems, "c", 1).isEmpty())
        assertTrue(sectionStepSwap(sectionItems, "missing", 1).isEmpty())
        assertTrue(sectionStepSwap(sectionItems, "b", 0).isEmpty())
        assertTrue(sectionStepSwap(emptyList(), "b", 1).isEmpty())
    }

    // ── resolveDragDropTargetSectionId ────────────────────────────────────────

    @Test
    fun `resolveDragDropTargetSectionId accepts only sections of the target home`() {
        val sections = listOf(
            section("t1", homeId = "h2", sortOrder = 0),
            section("t2", homeId = "h2", sortOrder = 1),
        )
        assertEquals("t2", resolveDragDropTargetSectionId(sections, "t2"))
        // A section of another home (or a stale id) resolves to null, which
        // the DAO tx turns into a write-free rejection.
        assertEquals(null, resolveDragDropTargetSectionId(sections, "s1"))
        assertEquals(null, resolveDragDropTargetSectionId(sections, "deleted"))
    }

    @Test
    fun `resolveDragDropTargetSectionId null falls back to General then first`() {
        val withGeneral = listOf(
            section("t1", homeId = "h2", sortOrder = 0),
            DashboardSectionEntity(
                id = "gen", homeId = "h2", title = "General", sortOrder = 2, createdAt = 2,
            ),
        )
        assertEquals("gen", resolveDragDropTargetSectionId(withGeneral, null))

        // DAO lists arrive ordered by (sortOrder, createdAt); first wins.
        val noGeneral = listOf(
            section("t1", homeId = "h2", sortOrder = 0),
            section("t2", homeId = "h2", sortOrder = 1),
        )
        assertEquals("t1", resolveDragDropTargetSectionId(noGeneral, null))
        // No sections yet: null signals the caller to create General.
        assertEquals(null, resolveDragDropTargetSectionId(emptyList(), null))
    }

    // ── sectionMajorItemIds ───────────────────────────────────────────────────

    @Test
    fun `sectionMajorItemIds groups by section order then sortOrder`() {
        val sections = listOf(section("s1", sortOrder = 1), section("s2", sortOrder = 0))
        val items = listOf(
            item("a", sectionId = "s1", sortOrder = 10),
            item("b", sectionId = "s2", sortOrder = 0),
            item("c", sectionId = "s1", sortOrder = 2),
            item("d", sectionId = null, sortOrder = 1),
            item("e", sectionId = "s2", sortOrder = 3),
        )
        assertEquals(listOf("b", "e", "c", "a", "d"), sectionMajorItemIds(items, sections))
    }

    // ── planCommitDragDrop ────────────────────────────────────────────────────

    @Test
    fun `plan cross-home densifies origin and inserts into target section diff-only`() {
        val originSections = listOf(section("s1", sortOrder = 0), section("s2", sortOrder = 1))
        val originItems = listOf(
            item("a", sectionId = "s1", sortOrder = 0),
            item("m", sectionId = "s1", sortOrder = 1),
            item("b", sectionId = "s1", sortOrder = 2),
            item("c", sectionId = "s2", sortOrder = 3),
        )
        val targetSections = listOf(
            section("t1", homeId = "h2", sortOrder = 0),
            section("t2", homeId = "h2", sortOrder = 1),
        )
        val targetItems = listOf(
            item("x", homeId = "h2", sectionId = "t1", sortOrder = 0),
            item("y", homeId = "h2", sectionId = "t1", sortOrder = 1),
            item("z", homeId = "h2", sectionId = "t2", sortOrder = 2),
        )
        val updates = planCommitDragDrop(
            movedItem = originItems.first { it.id == "m" },
            originHomeId = "h1",
            targetHomeId = "h2",
            resolvedTargetSectionId = "t1",
            targetIndex = 1,
            // Includes the moved id and a stale id; both must be ignored.
            originOrderedItemIds = listOf("m", "stale", "b", "a"),
            originItems = originItems,
            originSections = originSections,
            targetItems = targetItems,
            targetSections = targetSections,
        )

        // Origin: anchored merge ([b,m,a,c]) minus moved, densified.
        assertEquals(listOf("b", "a", "c"), finalOrder(originItems.filter { it.id != "m" }, updates))
        // Target: section-major with m inserted at index 1 of t1.
        val targetFinal = finalById(targetItems + originItems.filter { it.id == "m" }, updates)
            .values.filter { it.homeId == "h2" }.sortedBy { it.sortOrder }
        assertEquals(listOf("x", "m", "y", "z"), targetFinal.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), targetFinal.map { it.sortOrder })
        assertEquals("t1", targetFinal.first { it.id == "m" }.sectionId)

        // Diff-only: x keeps sortOrder 0 in t1 and must not be rewritten.
        assertTrue(updates.none { it.id == "x" })
        assertEquals(updates.map { it.id }.distinct(), updates.map { it.id })
    }

    @Test
    fun `plan cross-home null targetIndex appends at end of section not home`() {
        val originItems = listOf(item("m", sectionId = "s1", sortOrder = 0))
        val targetSections = listOf(
            section("t1", homeId = "h2", sortOrder = 0),
            section("t2", homeId = "h2", sortOrder = 1),
        )
        val targetItems = listOf(
            item("x", homeId = "h2", sectionId = "t1", sortOrder = 0),
            item("y", homeId = "h2", sectionId = "t1", sortOrder = 1),
            item("z", homeId = "h2", sectionId = "t2", sortOrder = 2),
        )
        val updates = planCommitDragDrop(
            movedItem = originItems.single(),
            originHomeId = "h1",
            targetHomeId = "h2",
            resolvedTargetSectionId = "t1",
            targetIndex = null,
            originOrderedItemIds = null,
            originItems = originItems,
            originSections = listOf(section("s1", sortOrder = 0)),
            targetItems = targetItems,
            targetSections = targetSections,
        )
        val moved = finalById(originItems, updates).getValue("m")
        // End of t1 in section-major space (before t2's z), not home-global end.
        assertEquals(2, moved.sortOrder)
        assertEquals("t1", moved.sectionId)
    }

    @Test
    fun `plan same-section reorder respects origin order and excluding index`() {
        val sections = listOf(section("s1", sortOrder = 0))
        val items = listOf(
            item("a", sortOrder = 0),
            item("b", sortOrder = 1),
            item("c", sortOrder = 2),
            item("d", sortOrder = 3),
        )
        val updates = planCommitDragDrop(
            movedItem = items.first { it.id == "b" },
            originHomeId = "h1",
            targetHomeId = "h1",
            resolvedTargetSectionId = "s1",
            targetIndex = 2,
            originOrderedItemIds = listOf("a", "c", "d"),
            originItems = items,
            originSections = sections,
            targetItems = items,
            targetSections = sections,
        )
        assertEquals(listOf("a", "c", "b", "d"), finalOrder(items, updates))
        // a and d keep their sortOrders: diff-only plan rewrites just b and c.
        assertEquals(setOf("b", "c"), updates.map { it.id }.toSet())
    }

    @Test
    fun `plan same-home cross-section move renumbers section-major uniquely`() {
        val sections = listOf(section("s1", sortOrder = 0), section("s2", sortOrder = 1))
        val items = listOf(
            item("a", sectionId = "s1", sortOrder = 0),
            item("b", sectionId = "s1", sortOrder = 1),
            item("c", sectionId = "s1", sortOrder = 2),
            item("d", sectionId = "s2", sortOrder = 3),
            item("e", sectionId = "s2", sortOrder = 4),
        )
        val updates = planCommitDragDrop(
            movedItem = items.first { it.id == "b" },
            originHomeId = "h1",
            targetHomeId = "h1",
            resolvedTargetSectionId = "s2",
            targetIndex = 1,
            originOrderedItemIds = null,
            originItems = items,
            originSections = sections,
            targetItems = items,
            targetSections = sections,
        )
        assertEquals(listOf("a", "c", "d", "b", "e"), finalOrder(items, updates))
        val final = finalById(items, updates).values.sortedBy { it.sortOrder }
        assertEquals(listOf(0, 1, 2, 3, 4), final.map { it.sortOrder })
        assertEquals("s2", final.first { it.id == "b" }.sectionId)
    }

    @Test
    fun `plan drop back at the same position produces no updates`() {
        val sections = listOf(section("s1", sortOrder = 0))
        val items = listOf(
            item("a", sortOrder = 0),
            item("b", sortOrder = 1),
            item("c", sortOrder = 2),
        )
        val updates = planCommitDragDrop(
            movedItem = items.first { it.id == "b" },
            originHomeId = "h1",
            targetHomeId = "h1",
            resolvedTargetSectionId = "s1",
            targetIndex = 1,
            originOrderedItemIds = listOf("a", "c"),
            originItems = items,
            originSections = sections,
            targetItems = items,
            targetSections = sections,
        )
        assertTrue(updates.isEmpty())
    }
}
