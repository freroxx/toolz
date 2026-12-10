package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardAdaptiveTest {

    @Test
    fun `size class boundaries at 600 and 840`() {
        assertEquals(DashboardSizeClass.COMPACT, DashboardAdaptive.sizeClass(0.dp))
        assertEquals(DashboardSizeClass.COMPACT, DashboardAdaptive.sizeClass(599.dp))
        assertEquals(DashboardSizeClass.MEDIUM, DashboardAdaptive.sizeClass(600.dp))
        assertEquals(DashboardSizeClass.MEDIUM, DashboardAdaptive.sizeClass(839.dp))
        assertEquals(DashboardSizeClass.EXPANDED, DashboardAdaptive.sizeClass(840.dp))
        assertEquals(DashboardSizeClass.EXPANDED, DashboardAdaptive.sizeClass(1600.dp))
    }

    @Test
    fun `pure adaptiveColumns yields 4 at phone widths 360 and 412`() {
        // Direct available widths.
        assertEquals(4, DashboardAdaptive.adaptiveColumns(360.dp, 80.dp, maxCols = 12))
        assertEquals(4, DashboardAdaptive.adaptiveColumns(412.dp, 80.dp, maxCols = 12))
        assertEquals(4, DashboardAdaptive.adaptiveColumns(430.dp, 80.dp, maxCols = 12))
        // Available widths inside the 20dp page padding of 360/412dp windows.
        assertEquals(3, DashboardAdaptive.adaptiveColumns(320.dp, 80.dp, maxCols = 12))
        assertEquals(4, DashboardAdaptive.adaptiveColumns(372.dp, 80.dp, maxCols = 12))
    }

    @Test
    fun `pure adaptiveColumns scales with width and respects the cap`() {
        assertEquals(6, DashboardAdaptive.adaptiveColumns(600.dp, 80.dp, maxCols = 12))
        assertEquals(8, DashboardAdaptive.adaptiveColumns(800.dp, 80.dp, maxCols = 12))
        assertEquals(9, DashboardAdaptive.adaptiveColumns(880.dp, 80.dp, maxCols = 12))
        assertEquals(12, DashboardAdaptive.adaptiveColumns(1200.dp, 80.dp, maxCols = 12))
        assertEquals(12, DashboardAdaptive.adaptiveColumns(1600.dp, 80.dp, maxCols = 12))
        assertEquals(1, DashboardAdaptive.adaptiveColumns(0.dp, 80.dp, maxCols = 12))
        assertEquals(2, DashboardAdaptive.adaptiveColumns(360.dp, 160.dp, maxCols = 6))
    }

    @Test
    fun `main grid keeps exact phone column counts below 600`() {
        // Available widths inside the 20dp page padding: 360/412/430dp windows.
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(320.dp, preferredColumns = 4))
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(372.dp, preferredColumns = 4))
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(390.dp, preferredColumns = 4))
        // Historical compact mapping was preferred.coerceIn(3, 4) for every preference.
        assertEquals(3, DashboardAdaptive.dashboardGridColumns(320.dp, preferredColumns = 3))
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(320.dp, preferredColumns = 6))
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(599.dp, preferredColumns = 4))
        // Direct phone widths are compact too.
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(360.dp, preferredColumns = 4))
        assertEquals(4, DashboardAdaptive.dashboardGridColumns(412.dp, preferredColumns = 4))
    }

    @Test
    fun `main grid scales at and above 600`() {
        assertEquals(6, DashboardAdaptive.dashboardGridColumns(600.dp, preferredColumns = 4))
        // 800dp landscape phone window -> 760dp available.
        assertEquals(8, DashboardAdaptive.dashboardGridColumns(760.dp, preferredColumns = 4))
        assertEquals(8, DashboardAdaptive.dashboardGridColumns(800.dp, preferredColumns = 4))
        // ~880dp unfolded foldable window -> 840dp available.
        assertEquals(9, DashboardAdaptive.dashboardGridColumns(840.dp, preferredColumns = 4))
        assertEquals(9, DashboardAdaptive.dashboardGridColumns(880.dp, preferredColumns = 4))
        // 1200dp tablet window -> 1160dp available; 1600dp stays capped.
        assertEquals(12, DashboardAdaptive.dashboardGridColumns(1160.dp, preferredColumns = 4))
        assertEquals(12, DashboardAdaptive.dashboardGridColumns(1200.dp, preferredColumns = 4))
        assertEquals(12, DashboardAdaptive.dashboardGridColumns(1600.dp, preferredColumns = 4))
    }

    @Test
    fun `main grid cells stay at least the minimum cell size when scaled`() {
        listOf(600.dp, 700.dp, 760.dp, 840.dp, 1160.dp).forEach { available ->
            val cols = DashboardAdaptive.dashboardGridColumns(available, preferredColumns = 4)
            val cell = DashboardAdaptive.cellSizeDp(available, cols, gapDp = 12.dp)
            assertTrue("$available/$cols -> $cell", cell >= DashboardAdaptive.MainGridMinCellDp)
        }
    }

    @Test
    fun `cellSizeDp matches the historical phone cell sizes`() {
        assertEquals(71.dp, DashboardAdaptive.cellSizeDp(320.dp, cols = 4, gapDp = 12.dp))
        assertEquals(84.dp, DashboardAdaptive.cellSizeDp(372.dp, cols = 4, gapDp = 12.dp))
        assertEquals(84.5.dp, DashboardAdaptive.cellSizeDp(760.dp, cols = 8, gapDp = 12.dp))
        assertEquals(320.dp, DashboardAdaptive.cellSizeDp(320.dp, cols = 0, gapDp = 12.dp))
    }

    @Test
    fun `tool grid keeps 2 phone columns then scales from 3`() {
        assertEquals(2, DashboardAdaptive.toolGridColumns(320.dp))
        assertEquals(2, DashboardAdaptive.toolGridColumns(390.dp))
        assertEquals(2, DashboardAdaptive.toolGridColumns(599.dp))
        assertEquals(3, DashboardAdaptive.toolGridColumns(600.dp))
        assertEquals(4, DashboardAdaptive.toolGridColumns(840.dp))
        assertEquals(6, DashboardAdaptive.toolGridColumns(1160.dp))
        assertEquals(6, DashboardAdaptive.toolGridColumns(1600.dp))
    }

    @Test
    fun `contentMaxWidth is uncapped on compact and capped above`() {
        assertEquals(360.dp, DashboardAdaptive.contentMaxWidth(360.dp))
        assertEquals(412.dp, DashboardAdaptive.contentMaxWidth(412.dp))
        assertEquals(599.dp, DashboardAdaptive.contentMaxWidth(599.dp))
        assertEquals(600.dp, DashboardAdaptive.contentMaxWidth(600.dp))
        assertEquals(640.dp, DashboardAdaptive.contentMaxWidth(700.dp))
        assertEquals(640.dp, DashboardAdaptive.contentMaxWidth(839.dp))
        assertEquals(840.dp, DashboardAdaptive.contentMaxWidth(840.dp))
        assertEquals(880.dp, DashboardAdaptive.contentMaxWidth(880.dp))
        assertEquals(1200.dp, DashboardAdaptive.contentMaxWidth(1200.dp))
        assertEquals(1200.dp, DashboardAdaptive.contentMaxWidth(1600.dp))
    }

    @Test
    fun `contentMaxWidth caps to the first pane across a separating vertical hinge`() {
        assertEquals(440.dp, DashboardAdaptive.contentMaxWidth(880.dp, verticalHingeLeftDp = 440.dp))
        assertEquals(800.dp, DashboardAdaptive.contentMaxWidth(1600.dp, verticalHingeLeftDp = 800.dp))
        assertEquals(500.dp, DashboardAdaptive.contentMaxWidth(700.dp, verticalHingeLeftDp = 500.dp))
        // Hinge beyond the normal cap or outside the window changes nothing.
        assertEquals(640.dp, DashboardAdaptive.contentMaxWidth(700.dp, verticalHingeLeftDp = 660.dp))
        assertEquals(880.dp, DashboardAdaptive.contentMaxWidth(880.dp, verticalHingeLeftDp = null))
        assertEquals(880.dp, DashboardAdaptive.contentMaxWidth(880.dp, verticalHingeLeftDp = 900.dp))
        assertEquals(880.dp, DashboardAdaptive.contentMaxWidth(880.dp, verticalHingeLeftDp = 0.dp))
    }
}
