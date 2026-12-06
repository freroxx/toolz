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

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.ui.graphics.Color
import com.frerox.toolz.data.dashboard.DashboardDensity
import com.frerox.toolz.data.dashboard.DashboardWidgetRef
import com.frerox.toolz.data.dashboard.GridItemType
import com.frerox.toolz.data.settings.PillPageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardV2Test {

    @Test
    fun `density presets choose the right tool and action spans`() {
        assertEquals(1 to 1, DashboardDensity.spanFor(GridItemType.TOOL, "timer", DashboardDensity.DENSE))
        assertEquals(2 to 2, DashboardDensity.spanFor(GridItemType.TOOL, "timer", DashboardDensity.LARGE))
        assertEquals(1 to 1, DashboardDensity.spanFor(GridItemType.TOOL, "timer", DashboardDensity.MIXED))

        assertEquals(1 to 1, DashboardDensity.spanFor(GridItemType.ACTION_BUTTON, "act", DashboardDensity.DENSE))
        assertEquals(2 to 1, DashboardDensity.spanFor(GridItemType.ACTION_BUTTON, "act", DashboardDensity.LARGE))
        assertEquals(2 to 1, DashboardDensity.spanFor(GridItemType.ACTION_BUTTON, "act", DashboardDensity.MIXED))
    }

    @Test
    fun `density spans respect widget minimums`() {
        // Featured needs the full row, so LARGE tool-like 2×2 must clamp to 4×1/4×2.
        val featured = DashboardDensity.spanFor(
            GridItemType.WIDGET,
            DashboardWidgetRef.FEATURED,
            DashboardDensity.LARGE,
        )
        assertEquals(4, featured.first)
        assertTrue(featured.second in 1..2)

        val notes = DashboardDensity.spanFor(
            GridItemType.WIDGET,
            DashboardWidgetRef.QUICK_NOTES,
            DashboardDensity.DENSE,
        )
        assertEquals(2, notes.first)
        assertEquals(2, notes.second)
    }

    @Test
    fun `density sanitize falls back to mixed`() {
        assertEquals(DashboardDensity.MIXED, DashboardDensity.sanitize(null))
        assertEquals(DashboardDensity.MIXED, DashboardDensity.sanitize("NOPE"))
        assertEquals(DashboardDensity.DENSE, DashboardDensity.sanitize("DENSE"))
        assertEquals("Large", DashboardDensity.label("LARGE"))
    }

    @Test
    fun `pill order drops unknown ids and appends missing ones`() {
        val parsed = PillPageId.sanitizeOrder("timer,unknown,music,timer")
        assertEquals(listOf(PillPageId.TIMER, PillPageId.MUSIC), parsed.take(2))
        assertEquals(PillPageId.DEFAULT_ORDER.size, parsed.size)
        assertTrue(parsed.containsAll(PillPageId.DEFAULT_ORDER))
        assertFalse(parsed.contains("unknown"))
    }

    @Test
    fun `pill order default has next task before focus and every id once`() {
        val order = PillPageId.DEFAULT_ORDER
        assertEquals(order.size, order.distinct().size)
        assertTrue(order.indexOf(PillPageId.TODO) < order.indexOf(PillPageId.FOCUS))
    }

    @Test
    fun `onAccent picks a readable ink for light and dark accents`() {
        assertEquals(Color.White, onAccent(Color(0xFF1E3A8A)))
        assertEquals(Color(0xFF1B1408), onAccent(Color(0xFFFFE082)))
    }
}
