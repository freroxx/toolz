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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import com.frerox.toolz.data.dashboard.ActionParamsPayload
import com.frerox.toolz.data.dashboard.DashboardDao
import com.frerox.toolz.data.dashboard.DashboardGridItemEntity
import com.frerox.toolz.data.dashboard.GridItemType
import com.frerox.toolz.data.dashboard.GridSpanLimits
import com.frerox.toolz.data.dashboard.DashboardWidgetRef
import com.frerox.toolz.data.dashboard.LocalRecommendationEngine
import com.frerox.toolz.data.dashboard.RecommendationContext
import com.frerox.toolz.data.dashboard.ToolActionRegistry
import com.frerox.toolz.data.dashboard.ToolRecommendationFeedbackEntity
import com.frerox.toolz.data.dashboard.ToolUsageEventEntity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.frerox.toolz.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.Calendar

class DashboardOverhaulTest {

    private fun dummyDao(): DashboardDao = Proxy.newProxyInstance(
        DashboardDao::class.java.classLoader,
        arrayOf(DashboardDao::class.java),
    ) { _, _, _ -> null } as DashboardDao

    private fun sampleTools(): List<ToolItem> = listOf(
        ToolItem(0, Icons.Rounded.Timer, Screen.Timer.route, 0),
        ToolItem(0, Icons.Rounded.MusicNote, Screen.MusicPlayer.createRoute(0), 0),
        ToolItem(0, Icons.Rounded.BatteryChargingFull, Screen.BatteryInfo.route, 0),
        ToolItem(0, Icons.Rounded.CleaningServices, Screen.FileCleaner.route, 0),
        ToolItem(0, Icons.Rounded.Search, Screen.Search.homeRoute, 0),
        ToolItem(0, Icons.Rounded.Build, Screen.Calculator.route, 0),
    )

    @Test
    fun `recommendation engine filters online tools when offline and boosts low battery`() {
        val engine = LocalRecommendationEngine(dummyDao())
        val tools = sampleTools()
        val ctx = RecommendationContext(
            nowMillis = 1_700_000_000_000L,
            hourOfDay = 14,
            dayOfWeek = Calendar.WEDNESDAY,
            isOffline = true,
            batteryLevel = 12,
            isCharging = false,
        )

        val ranked = engine.rankTools(
            allTools = tools,
            events = emptyList(),
            feedbackList = emptyList(),
            context = ctx,
            limit = 5,
            explorationRate = 0f,
        )

        assertFalse(ranked.any { it.tool.route == Screen.Search.homeRoute })
        assertEquals(Screen.BatteryInfo.route, ranked.first().tool.route)
        assertEquals("Your battery is at 12%.", ranked.first().reason)
    }

    @Test
    fun `recommendation engine respects circadian habits and dismissal cooldown`() {
        val engine = LocalRecommendationEngine(dummyDao())
        val tools = sampleTools()
        val now = 1_700_000_000_000L
        val events = List(5) { idx ->
            ToolUsageEventEntity(
                route = Screen.Timer.route,
                timestamp = now - idx * 60_000L,
                hourOfDay = 8,
                dayOfWeek = Calendar.MONDAY,
            )
        }
        val feedback = listOf(
            ToolRecommendationFeedbackEntity(
                route = Screen.Calculator.route,
                dismissedUntil = now + 100_000L,
            )
        )
        val ctx = RecommendationContext(
            nowMillis = now,
            hourOfDay = 8,
            dayOfWeek = Calendar.MONDAY,
        )

        val ranked = engine.rankTools(
            allTools = tools,
            events = events,
            feedbackList = feedback,
            context = ctx,
            limit = 5,
            explorationRate = 0f,
        )

        assertEquals(Screen.Timer.route, ranked.first().tool.route)
        assertFalse(ranked.any { it.tool.route == Screen.Calculator.route })
    }

    @Test
    fun `grid span limits clamp and placeItemsOn2DGrid packs 4-column grid cleanly`() {
        val limits = GridSpanLimits.forItem(GridItemType.ACTION_BUTTON, "act_1")
        assertEquals(2 to 1, limits.clamp(4, 2, maxCols = 4))

        val items = listOf(
            DashboardGridItemEntity("1", "h", GridItemType.TOOL, "a", 0, spanX = 2, spanY = 2),
            DashboardGridItemEntity("2", "h", GridItemType.TOOL, "b", 1, spanX = 1, spanY = 1),
            DashboardGridItemEntity("3", "h", GridItemType.TOOL, "c", 2, spanX = 1, spanY = 1),
            DashboardGridItemEntity("4", "h", GridItemType.TOOL, "d", 3, spanX = 2, spanY = 1),
        )
        val result = placeItemsOn2DGrid(items, maxCols = 4)
        assertEquals(2, result.totalRows)
        // Item 1 at (0,0), Items 2 & 3 at (2,0) & (3,0), Item 4 packs into (2,1) next to Item 1!
        assertEquals(0 to 0, result.placed[0].gridX to result.placed[0].gridY)
        assertEquals(2 to 0, result.placed[1].gridX to result.placed[1].gridY)
        assertEquals(3 to 0, result.placed[2].gridX to result.placed[2].gridY)
        assertEquals(2 to 1, result.placed[3].gridX to result.placed[3].gridY)
    }

    @Test
    fun `recent tools widget placement grows with configured rows`() {
        val recent = DashboardGridItemEntity(
            "r", "h", GridItemType.WIDGET, DashboardWidgetRef.RECENT_TOOLS, 0,
            spanX = 4, spanY = 1,
        )
        val oneRow = placeItemsOn2DGrid(listOf(recent), maxCols = 4, recentToolsRows = 1)
        assertEquals(1, oneRow.placed[0].spanY)

        val twoRows = placeItemsOn2DGrid(listOf(recent), maxCols = 4, recentToolsRows = 2)
        assertEquals(2, twoRows.placed[0].spanY)
        assertEquals(2, twoRows.totalRows)
    }

    @Test
    fun `drag finish ignores stale section from origin home`() {
        val drops = mutableListOf<String>()
        val coordinator = HomeDragCoordinator(
            canSwitchHome = { true },
            switchHome = {},
            dropOnHome = { id, home -> drops += "home:$id->$home" },
            dropOnSection = { id, sec -> drops += "section:$id->$sec" },
            titleOf = { it },
            sectionHomeOf = { sec -> if (sec == "secB") "homeB" else "homeA" },
        )
        val item = DashboardGridItemEntity(
            "t1", "homeA", GridItemType.TOOL, "timer", 0, spanX = 1, spanY = 1, sectionId = "secA",
        )
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        // Page already switched (optimistic hover), but the recorded section
        // is still the origin home's: dropping must go to the home, not back
        // into the origin section.
        coordinator.hoverHomeId = "homeB"
        coordinator.hoverSectionId = "secA"
        assertTrue(coordinator.finish("t1"))
        assertEquals(listOf("home:t1->homeB"), drops)
    }

    @Test
    fun `drag finish prefers valid target section across homes`() {
        val drops = mutableListOf<String>()
        val coordinator = HomeDragCoordinator(
            canSwitchHome = { true },
            switchHome = {},
            dropOnHome = { id, home -> drops += "home:$id->$home" },
            dropOnSection = { id, sec -> drops += "section:$id->$sec" },
            titleOf = { it },
            sectionHomeOf = { sec -> if (sec == "secB") "homeB" else "homeA" },
        )
        val item = DashboardGridItemEntity(
            "t1", "homeA", GridItemType.TOOL, "timer", 0, spanX = 1, spanY = 1, sectionId = "secA",
        )
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        coordinator.hoverHomeId = "homeB"
        coordinator.hoverSectionId = "secB"
        assertTrue(coordinator.finish("t1"))
        assertEquals(listOf("section:t1->secB"), drops)
    }

    @Test
    fun `drag cancel clears held item without dropping`() {
        val drops = mutableListOf<String>()
        val coordinator = HomeDragCoordinator(
            canSwitchHome = { true },
            switchHome = {},
            dropOnHome = { id, home -> drops += "home:$id->$home" },
            dropOnSection = { id, sec -> drops += "section:$id->$sec" },
            titleOf = { it },
        )
        val item = DashboardGridItemEntity(
            "t1", "homeA", GridItemType.TOOL, "timer", 0, spanX = 1, spanY = 1, sectionId = "secA",
        )
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        coordinator.hoverHomeId = "homeB"
        coordinator.cancel()
        assertFalse(coordinator.isDragging)
        assertFalse(coordinator.finish("t1"))
        assertTrue(drops.isEmpty())
    }

    @Test
    fun `edge direction uses hysteresis so boundary jitter does not reset dwell`() {
        // width 1080px, 30dp zone at 3x = 90px, 18dp hysteresis = 54px.
        fun dir(x: Float, prev: Int) = edgeDirForTileCenter(x, 1080, 90f, 54f, prev)
        assertEquals(0, dir(500f, 0))
        assertEquals(1, dir(1000f, 0))
        // Jitter back inside the enter zone but within hysteresis: still dwelling.
        assertEquals(1, dir(985f, 1))
        assertEquals(1, dir(945f, 1))
        // Genuine exit past the hysteresis band clears.
        assertEquals(0, dir(930f, 1))
        assertEquals(-1, dir(80f, 0))
        assertEquals(-1, dir(120f, -1))
        assertEquals(0, dir(150f, -1))
        // Straight jump across into the opposite zone switches immediately.
        assertEquals(-1, dir(50f, 1))
        assertEquals(1, dir(1030f, -1))
        // Rightmost column centre of a 4-col phone grid sits ~56dp from the
        // edge: safely outside the 30dp enter zone, so no phantom switch.
        assertEquals(0, dir(1080f - 168f, 0))
        assertEquals(0, dir(500f, 0))
    }

    @Test
    fun `edge scroll intensity ramps quadratically and saturates`() {
        // height 2400px, top zone 504px, bottom zone 720px.
        fun intensity(y: Float) = edgeScrollIntensity(y, 2400f, 504f, 720f)
        assertEquals(0f, intensity(1200f), 0.001f)
        assertEquals(0f, intensity(504f), 0.001f)
        assertEquals(-0.25f, intensity(252f), 0.001f)
        assertEquals(-1f, intensity(0f), 0.001f)
        assertEquals(-1f, intensity(-300f), 0.001f)
        assertEquals(0.25f, intensity(2040f), 0.001f)
        assertEquals(1f, intensity(2400f), 0.001f)
        assertEquals(1f, intensity(3000f), 0.001f)
        assertEquals(0f, edgeScrollIntensity(100f, 0f, 504f, 720f), 0.001f)
    }

    @Test
    fun `drag finish with unknown section falls back instead of dropping into it`() {
        val drops = mutableListOf<String>()
        val coordinator = HomeDragCoordinator(
            canSwitchHome = { true },
            switchHome = {},
            dropOnHome = { id, home -> drops += "home:$id->$home" },
            dropOnSection = { id, sec -> drops += "section:$id->$sec" },
            titleOf = { it },
            sectionHomeOf = { null },
        )
        val item = DashboardGridItemEntity(
            "t1", "homeA", GridItemType.TOOL, "timer", 0, spanX = 1, spanY = 1, sectionId = "secA",
        )
        // Same home, hovered section no longer resolvable (deleted mid-drag):
        // not a cross-section drop at all, tile simply lands in place.
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        coordinator.hoverSectionId = "secGone"
        assertFalse(coordinator.finish("t1"))
        assertTrue(drops.isEmpty())

        // Cross-home with unresolvable section: falls back to the home drop
        // rather than calling dropOnSection with a dead section id.
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        coordinator.hoverHomeId = "homeB"
        coordinator.hoverSectionId = "secGone"
        assertTrue(coordinator.finish("t1"))
        assertEquals(listOf("home:t1->homeB"), drops)
    }

    @Test
    fun `drag cancel clears busy state and advances cancel and session counters`() {
        val coordinator = HomeDragCoordinator(
            canSwitchHome = { true },
            switchHome = {},
            dropOnHome = { _, _ -> },
            titleOf = { it },
        )
        val item = DashboardGridItemEntity(
            "t1", "homeA", GridItemType.TOOL, "timer", 0, spanX = 1, spanY = 1, sectionId = "secA",
        )
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        val sessionAfterFirstBegin = coordinator.dragSession
        coordinator.pageBusy = true
        coordinator.edge = 1
        coordinator.dwell = 0.5f
        coordinator.cancel()
        assertFalse(coordinator.pageBusy)
        assertEquals(0, coordinator.edge)
        assertEquals(0f, coordinator.dwell, 0.001f)
        assertEquals(1, coordinator.cancelEpoch)
        // Re-grabbing the same tile is a new session for overlay animations.
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        assertEquals(sessionAfterFirstBegin + 1, coordinator.dragSession)
    }

    @Test
    fun `section drop validity requires resolvable section on effective home`() {
        // Same-home cross-section and cross-home into the hovered section pass.
        assertTrue(isValidSectionDrop("homeA", "homeA", "secB", "secA"))
        assertTrue(isValidSectionDrop("homeB", "homeB", "secB", "secA"))
        // Held tile with no section may drop into any valid section.
        assertTrue(isValidSectionDrop("homeA", "homeA", "secB", null))
        // Foreign-home sticky section (probes pause at edges after a switch).
        assertFalse(isValidSectionDrop("homeA", "homeB", "secA", "secC"))
        // Unknown/deleted section must not pass (finish falls back to home).
        assertFalse(isValidSectionDrop(null, "homeA", "secGone", "secA"))
        // Same section is not a cross-section move; nulls never pass.
        assertFalse(isValidSectionDrop("homeA", "homeA", "secA", "secA"))
        assertFalse(isValidSectionDrop("homeA", "homeA", null, "secA"))
        assertFalse(isValidSectionDrop("homeA", null, "secB", "secA"))
    }

    @Test
    fun `reorder probe gates on page busy edge and other-home hover`() {
        assertTrue(canProbeReorder(pageBusy = false, edge = 0, isOverOtherHome = false))
        assertFalse(canProbeReorder(pageBusy = true, edge = 0, isOverOtherHome = false))
        assertFalse(canProbeReorder(pageBusy = false, edge = 1, isOverOtherHome = false))
        assertFalse(canProbeReorder(pageBusy = false, edge = -1, isOverOtherHome = false))
        assertFalse(canProbeReorder(pageBusy = false, edge = 0, isOverOtherHome = true))
    }

    @Test
    fun `edge hysteresis fold needs genuine exit before a second switch`() {
        // Mirrors the overlay: previousDir advances once per collected
        // centre sample, then distinct dirs drive the dwell.
        fun dirsFor(samples: List<Float>): List<Int> {
            var previousDir = 0
            val out = mutableListOf<Int>()
            for (x in samples) {
                val dir = edgeDirForTileCenter(x, 1080, 90f, 54f, previousDir)
                previousDir = dir
                if (out.lastOrNull() != dir) out += dir
            }
            return out
        }
        // Jitter inside the hysteresis band does not re-trigger or cancel.
        assertEquals(
            listOf(0, 1),
            dirsFor(listOf(500f, 1000f, 945f, 1000f, 950f)),
        )
        // Genuine exit past the band, then band-only re-entry stays 0:
        // a second switch requires hitting the enter zone again.
        assertEquals(
            listOf(0, 1, 0, 1),
            dirsFor(listOf(500f, 1000f, 930f, 945f, 1000f)),
        )
        // Fast pass straight through the zone and back out within samples.
        assertEquals(
            listOf(0, 1, 0),
            dirsFor(listOf(500f, 1000f, 500f)),
        )
    }

    @Test
    fun `finish does not advance cancel epoch but cancel does`() {
        val coordinator = HomeDragCoordinator(
            canSwitchHome = { true },
            switchHome = {},
            dropOnHome = { _, _ -> },
            titleOf = { it },
        )
        val item = DashboardGridItemEntity(
            "t1", "homeA", GridItemType.TOOL, "timer", 0, spanX = 1, spanY = 1, sectionId = "secA",
        )
        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        assertEquals(0, coordinator.cancelEpoch)
        coordinator.finish("t1")
        // A normal lift must not look like an external cancel to cells.
        assertEquals(0, coordinator.cancelEpoch)

        coordinator.begin(item, IntSize(80, 80), Offset(90f, 90f), Offset(50f, 50f)) {}
        coordinator.cancel()
        assertEquals(1, coordinator.cancelEpoch)
        // BackHandler + system-cancel racing to cancel the same drag:
        // a second cancel is a harmless no-op beyond the epoch bump.
        coordinator.cancel()
        assertEquals(2, coordinator.cancelEpoch)
        assertFalse(coordinator.isDragging)
        assertFalse(coordinator.pageBusy)
        assertEquals(null, coordinator.hoverHomeId)
    }

    @Test
    fun `action registry and params payload round-trip`() {
        assertNotNull(ToolActionRegistry.findById("timer_start_preset"))
        assertNotNull(ToolActionRegistry.findById("music_most_played"))
        assertNotNull(ToolActionRegistry.findById("recorder_start"))

        val payload = ActionParamsPayload(
            intValues = mapOf("minutes" to 5),
            stringValues = mapOf("note_title" to "Standup"),
        )
        val decoded = ActionParamsPayload.fromJson(payload.toJson())
        assertEquals(5, decoded.intValues["minutes"])
        assertEquals("Standup", decoded.stringValues["note_title"])
    }
}
