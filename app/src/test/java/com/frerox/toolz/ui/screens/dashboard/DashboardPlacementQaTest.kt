package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.ui.graphics.Color
import com.frerox.toolz.data.dashboard.DashboardGridItemEntity
import com.frerox.toolz.data.dashboard.DashboardWidgetRef
import com.frerox.toolz.data.dashboard.GridItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardPlacementQaTest {

    private fun item(
        id: String,
        type: String = GridItemType.TOOL,
        ref: String = "timer",
        spanX: Int = 1,
        spanY: Int = 1,
        minSpanX: Int = 1,
        minSpanY: Int = 1,
        maxSpanX: Int = 4,
        maxSpanY: Int = 2,
    ) = DashboardGridItemEntity(
        id = id,
        homeId = "h",
        itemType = type,
        refId = ref,
        sortOrder = 0,
        spanX = spanX,
        spanY = spanY,
        minSpanX = minSpanX,
        minSpanY = minSpanY,
        maxSpanX = maxSpanX,
        maxSpanY = maxSpanY,
    )

    private fun assertNoOverlaps(result: GridPlacementResult, maxCols: Int) {
        result.placed.forEach { p ->
            assertTrue("x bound ${p.item.id}", p.gridX >= 0 && p.gridX + p.spanX <= maxCols)
            assertTrue("y bound ${p.item.id}", p.gridY >= 0)
        }
        for (i in result.placed.indices) {
            for (j in i + 1 until result.placed.size) {
                val a = result.placed[i]
                val b = result.placed[j]
                val overlap = a.gridX < b.gridX + b.spanX && b.gridX < a.gridX + a.spanX &&
                    a.gridY < b.gridY + b.spanY && b.gridY < a.gridY + a.spanY
                assertTrue("overlap ${a.item.id}/${b.item.id}", !overlap)
            }
        }
        assertEquals(
            result.placed.maxOfOrNull { it.gridY + it.spanY } ?: 0,
            result.totalRows,
        )
    }

    @Test
    fun `placement handles empty input and non-positive column counts`() {
        assertEquals(GridPlacementResult(emptyList(), 0), placeItemsOn2DGrid(emptyList(), maxCols = 4))
        assertEquals(
            GridPlacementResult(emptyList(), 0),
            placeItemsOn2DGrid(listOf(item("a")), maxCols = 0),
        )
        assertEquals(
            GridPlacementResult(emptyList(), 0),
            placeItemsOn2DGrid(listOf(item("a")), maxCols = -3),
        )
    }

    @Test
    fun `placement clamps spans into the grid`() {
        val wide = placeItemsOn2DGrid(listOf(item("a", spanX = 9, spanY = 1)), maxCols = 4)
        assertEquals(4, wide.placed.single().spanX)
        assertEquals(0 to 0, wide.placed.single().gridX to wide.placed.single().gridY)

        val hugeY = placeItemsOn2DGrid(listOf(item("a", spanX = 1, spanY = 99)), maxCols = 4)
        assertEquals(3, hugeY.placed.single().spanY)

        val zero = placeItemsOn2DGrid(listOf(item("a", spanX = 0, spanY = 0), item("b", spanX = -2, spanY = -5)), maxCols = 4)
        assertEquals(1 to 1, zero.placed[0].spanX to zero.placed[0].spanY)
        assertEquals(1 to 1, zero.placed[1].spanX to zero.placed[1].spanY)
    }

    @Test
    fun `recent tools widget grows with setting but stays capped`() {
        val recent = item("r", type = GridItemType.WIDGET, ref = DashboardWidgetRef.RECENT_TOOLS, spanX = 4, spanY = 1)

        val grown = placeItemsOn2DGrid(listOf(recent), maxCols = 4, recentToolsRows = 3)
        assertEquals(3, grown.placed.single().spanY)
        assertEquals(3, grown.totalRows)

        val capped = placeItemsOn2DGrid(listOf(recent), maxCols = 4, recentToolsRows = 99)
        assertEquals(4, capped.placed.single().spanY)

        val storedWins = placeItemsOn2DGrid(
            listOf(recent.copy(spanY = 2)),
            maxCols = 4,
            recentToolsRows = 0,
        )
        assertEquals(2, storedWins.placed.single().spanY)

        val negative = placeItemsOn2DGrid(listOf(recent), maxCols = 4, recentToolsRows = -1)
        assertEquals(1, negative.placed.single().spanY)
    }

    @Test
    fun `non-recent widgets do not inherit recent tools rows`() {
        val featured = item("f", type = GridItemType.WIDGET, ref = DashboardWidgetRef.FEATURED, spanX = 4, spanY = 1)
        val result = placeItemsOn2DGrid(listOf(featured), maxCols = 4, recentToolsRows = 4)
        assertEquals(1, result.placed.single().spanY)
    }

    @Test
    fun `full width item wraps to next row and later items backfill the gap`() {
        val items = listOf(
            item("a", spanX = 1, spanY = 1),
            item("b", spanX = 4, spanY = 1),
            item("c", spanX = 1, spanY = 1),
        )
        val result = placeItemsOn2DGrid(items, maxCols = 4)
        assertEquals(listOf("a", "b", "c"), result.placed.map { it.item.id })
        assertEquals(0 to 0, result.placed[0].gridX to result.placed[0].gridY)
        assertEquals(0 to 1, result.placed[1].gridX to result.placed[1].gridY)
        assertEquals(1 to 0, result.placed[2].gridX to result.placed[2].gridY)
        assertEquals(2, result.totalRows)
        assertNoOverlaps(result, maxCols = 4)
    }

    @Test
    fun `mixed spans pack without overlap and preserve input order`() {
        val items = listOf(
            item("a", spanX = 2, spanY = 2),
            item("b", spanX = 4, spanY = 2),
            item("c", spanX = 1, spanY = 1),
            item("d", spanX = 2, spanY = 1),
            item("e", spanX = 1, spanY = 3),
            item("f", spanX = 4, spanY = 1),
            item("g", spanX = 3, spanY = 2),
        )
        val result = placeItemsOn2DGrid(items, maxCols = 4)
        assertEquals(items.map { it.id }, result.placed.map { it.item.id })
        assertNoOverlaps(result, maxCols = 4)
        assertEquals(result, placeItemsOn2DGrid(items, maxCols = 4))
    }

    @Test
    fun `single column grid stacks every item`() {
        val items = listOf(item("a"), item("b", spanX = 4), item("c"))
        val result = placeItemsOn2DGrid(items, maxCols = 1)
        assertEquals(listOf(0, 1, 2), result.placed.map { it.gridY })
        assertTrue(result.placed.all { it.spanX == 1 })
        assertEquals(3, result.totalRows)
    }

    @Test
    fun `valid size presets respect entity limits and column count`() {
        val tool = item("t")
        assertEquals(
            listOf(1 to 1, 2 to 1, 2 to 2, 4 to 1, 4 to 2),
            validSizePresetsFor(tool, maxCols = 4),
        )
        assertEquals(
            listOf(1 to 1, 2 to 1, 2 to 2),
            validSizePresetsFor(tool, maxCols = 2),
        )
        assertEquals(emptyList<Pair<Int, Int>>(), validSizePresetsFor(tool, maxCols = 0))

        val notes = item(
            "n",
            type = GridItemType.WIDGET,
            ref = DashboardWidgetRef.QUICK_NOTES,
            minSpanX = 2,
            minSpanY = 2,
            maxSpanX = 4,
            maxSpanY = 2,
        )
        assertEquals(listOf(2 to 2, 4 to 2), validSizePresetsFor(notes, maxCols = 4))

        val actionButton = item("ab", maxSpanX = 2, maxSpanY = 1)
        assertEquals(listOf(1 to 1, 2 to 1), validSizePresetsFor(actionButton, maxCols = 4))
    }

    @Test
    fun `onAccent keeps dark ink on saturated mid-tone accents`() {
        // White ink on these tool accents measured < 3:1 contrast; the dark
        // ink is the readable choice (see DashboardDesignTokens.onAccent).
        val darkInk = Color(0xFF1B1408)
        assertEquals(darkInk, onAccent(Color(0xFFFF6D00)))
        assertEquals(darkInk, onAccent(Color(0xFF9BC53D)))
        assertEquals(darkInk, onAccent(Color(0xFF00BFA5)))
        assertEquals(darkInk, onAccent(Color.White))
    }

    @Test
    fun `onAccent keeps white ink on deep accents`() {
        assertEquals(Color.White, onAccent(Color(0xFF1E3A8A)))
        assertEquals(Color.White, onAccent(Color(0xFF8534CE)))
        assertEquals(Color.White, onAccent(Color.Black))
    }
}
