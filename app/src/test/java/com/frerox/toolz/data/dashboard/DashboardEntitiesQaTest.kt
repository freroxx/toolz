package com.frerox.toolz.data.dashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardEntitiesQaTest {

    @Test
    fun `span limits table is pinned for every item kind`() {
        assertEquals(GridSpanLimits(1, 1, 4, 2), GridSpanLimits.forItem(GridItemType.TOOL, "timer"))
        assertEquals(GridSpanLimits(1, 1, 2, 1), GridSpanLimits.forItem(GridItemType.ACTION_BUTTON, "act"))
        assertEquals(GridSpanLimits(2, 1, 4, 2), GridSpanLimits.forItem(GridItemType.ACTION_WIDGET, "act"))
        assertEquals(GridSpanLimits(4, 1, 4, 1), GridSpanLimits.forItem(GridItemType.SECTION_HEADER, "Tools"))
        assertEquals(GridSpanLimits(2, 1, 4, 2), GridSpanLimits.forItem(GridItemType.WIDGET, DashboardWidgetRef.STATS))
        assertEquals(GridSpanLimits(4, 1, 4, 2), GridSpanLimits.forItem(GridItemType.WIDGET, DashboardWidgetRef.FEATURED))
        assertEquals(GridSpanLimits(2, 2, 4, 2), GridSpanLimits.forItem(GridItemType.WIDGET, DashboardWidgetRef.QUICK_NOTES))
        assertEquals(GridSpanLimits(4, 1, 4, 2), GridSpanLimits.forItem(GridItemType.WIDGET, DashboardWidgetRef.RECENT_TOOLS))
        assertEquals(GridSpanLimits(2, 1, 4, 2), GridSpanLimits.forItem(GridItemType.WIDGET, DashboardWidgetRef.CALENDAR_UPCOMING))
        assertEquals(GridSpanLimits(2, 1, 4, 2), GridSpanLimits.forItem(GridItemType.WIDGET, "widget_unknown"))
        assertEquals(GridSpanLimits(1, 1, 4, 2), GridSpanLimits.forItem("UNKNOWN_TYPE", "timer"))
    }

    @Test
    fun `clamp honours minimums maximums and column count`() {
        val tool = GridSpanLimits.forItem(GridItemType.TOOL, "timer")
        assertEquals(4 to 2, tool.clamp(99, 99))
        assertEquals(1 to 1, tool.clamp(0, 0))
        assertEquals(2 to 1, tool.clamp(3, 1, maxCols = 2))

        val button = GridSpanLimits.forItem(GridItemType.ACTION_BUTTON, "act")
        assertEquals(2 to 1, button.clamp(4, 2))
    }

    @Test
    fun `clamp never throws when the minimum is wider than the grid`() {
        val header = GridSpanLimits.forItem(GridItemType.SECTION_HEADER, "Tools")
        // Minimum wins over the column count instead of crashing in coerceIn.
        assertEquals(4 to 1, header.clamp(1, 5, maxCols = 3))

        val inverted = GridSpanLimits(minSpanX = 3, minSpanY = 2, maxSpanX = 1, maxSpanY = 1)
        assertEquals(3 to 2, inverted.clamp(0, 0))
    }

    @Test
    fun `capabilities lock every documented dimension`() {
        val header = GridItemCapabilities.forItem(GridItemType.SECTION_HEADER, "Tools")
        assertFalse(header.canMove)
        assertFalse(header.canResize)
        assertTrue(header.canRemove)

        val featured = GridItemCapabilities.forItem(GridItemType.WIDGET, DashboardWidgetRef.FEATURED)
        assertTrue(featured.canMove)
        assertTrue(featured.canResize)
        assertTrue(featured.canRemove)

        val unknownWidget = GridItemCapabilities.forItem(GridItemType.WIDGET, "widget_unknown")
        assertEquals(GridItemCapabilities(), unknownWidget)

        // The widget ref only locks resize for widget items, not a tool route.
        val toolNamedStats = GridItemCapabilities.forItem(GridItemType.TOOL, DashboardWidgetRef.STATS)
        assertTrue(toolNamedStats.canResize)
    }

    @Test
    fun `density sanitize is case sensitive and falls back to mixed`() {
        assertEquals(DashboardDensity.MIXED, DashboardDensity.sanitize(null))
        assertEquals(DashboardDensity.MIXED, DashboardDensity.sanitize(""))
        assertEquals(DashboardDensity.MIXED, DashboardDensity.sanitize("dense"))
        assertEquals(DashboardDensity.DENSE, DashboardDensity.sanitize("DENSE"))
        assertEquals(DashboardDensity.LARGE, DashboardDensity.sanitize("LARGE"))
        assertEquals("Mixed", DashboardDensity.label("anything"))
        assertEquals("Dense", DashboardDensity.label(DashboardDensity.DENSE))
        assertEquals("Large", DashboardDensity.label(DashboardDensity.LARGE))
    }

    @Test
    fun `density spans for unknown and header kinds clamp to full width`() {
        assertEquals(4 to 1, DashboardDensity.spanFor("UNKNOWN_TYPE", "x", DashboardDensity.DENSE))
        assertEquals(4 to 1, DashboardDensity.spanFor("UNKNOWN_TYPE", "x", DashboardDensity.LARGE))
        assertEquals(
            4 to 1,
            DashboardDensity.spanFor(GridItemType.SECTION_HEADER, "Tools", DashboardDensity.LARGE),
        )
        assertEquals(
            2 to 2,
            DashboardDensity.spanFor(GridItemType.WIDGET, DashboardWidgetRef.STATS, DashboardDensity.DENSE),
        )
        assertEquals(
            2 to 2,
            DashboardDensity.spanFor(GridItemType.ACTION_WIDGET, "act", DashboardDensity.DENSE),
        )
    }

    @Test
    fun `home limits pin the maximum home count`() {
        assertEquals(6, DashboardLayoutRepository.MAX_HOMES)
        val ids = listOf(
            DashboardLayoutRepository.HOME_ID_MAIN,
            DashboardLayoutRepository.HOME_ID_TIME,
            DashboardLayoutRepository.HOME_ID_MEDIA,
            DashboardLayoutRepository.HOME_ID_UTILITIES,
            DashboardLayoutRepository.HOME_ID_SYSTEM,
        )
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(ids.all { it.isNotBlank() })
    }

    @Test
    fun `icon catalog keys are unique within each list`() {
        val homeKeys = DashboardIconCatalog.homeIcons.map { it.first }
        val actionKeys = DashboardIconCatalog.actionIcons.map { it.first }
        assertEquals(homeKeys.size, homeKeys.distinct().size)
        assertEquals(actionKeys.size, actionKeys.distinct().size)
        assertTrue((homeKeys + actionKeys).all { it == it.lowercase() })
    }

    @Test
    fun `icon catalog resolves known names and falls back cleanly`() {
        assertEquals(Icons.Rounded.Home, DashboardIconCatalog.resolve("home"))
        assertEquals(Icons.Rounded.Schedule, DashboardIconCatalog.resolve("schedule"))
        assertEquals(Icons.Rounded.Timer, DashboardIconCatalog.resolve("timer"))
        assertEquals(Icons.Rounded.Home, DashboardIconCatalog.resolve(null))
        assertEquals(Icons.Rounded.Home, DashboardIconCatalog.resolve("no-such-icon"))
        assertEquals(
            Icons.Rounded.Bolt,
            DashboardIconCatalog.resolve("no-such-icon", fallback = Icons.Rounded.Bolt),
        )
    }

    @Test
    fun `icon catalog action icons win merged key collisions`() {
        // Current merge order is (homeIcons + actionIcons).toMap(), so the
        // action "music" (MusicNote) shadows the home "music" (LibraryMusic).
        // Pinned so a future merge-order fix shows up here deliberately.
        val homeMusic = DashboardIconCatalog.homeIcons.single { it.first == "music" }.second
        assertEquals(Icons.Rounded.LibraryMusic, homeMusic)
        assertEquals(Icons.Rounded.MusicNote, DashboardIconCatalog.resolve("music"))
    }
}
