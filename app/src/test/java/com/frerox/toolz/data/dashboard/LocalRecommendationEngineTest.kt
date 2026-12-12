package com.frerox.toolz.data.dashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.Color
import com.frerox.toolz.R
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.dashboard.DashboardViewModel
import com.frerox.toolz.ui.screens.dashboard.ToolItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.Calendar

class LocalRecommendationEngineTest {

    private fun dummyDao(): DashboardDao = Proxy.newProxyInstance(
        DashboardDao::class.java.classLoader,
        arrayOf(DashboardDao::class.java),
    ) { _, _, _ -> null } as DashboardDao

    private val engine = LocalRecommendationEngine(dummyDao())

    private fun tool(
        route: String,
        requiresNetwork: Boolean = false,
        color: Color = Color.Red,
    ): ToolItem = ToolItem(
        titleRes = 0,
        icon = Icons.Rounded.Timer,
        route = route,
        descriptionRes = 0,
        color = color,
        requiresNetwork = requiresNetwork,
    )

    private fun event(
        route: String,
        timestamp: Long,
        hourOfDay: Int = 8,
        dayOfWeek: Int = Calendar.MONDAY,
        previousRoute: String? = null,
    ): ToolUsageEventEntity = ToolUsageEventEntity(
        route = route,
        timestamp = timestamp,
        hourOfDay = hourOfDay,
        dayOfWeek = dayOfWeek,
        previousRoute = previousRoute,
    )

    private fun history(route: String, count: Int, hourOfDay: Int = 8): List<ToolUsageEventEntity> =
        List(count) { idx -> event(route, NOW - idx * 3_600_000L, hourOfDay = hourOfDay) }

    private fun context(
        hourOfDay: Int = 8,
        dayOfWeek: Int = Calendar.MONDAY,
        isOffline: Boolean = false,
        batteryLevel: Int = 100,
        isCharging: Boolean = false,
        storageUsedPct: Float = 0f,
    ): RecommendationContext = RecommendationContext(
        nowMillis = NOW,
        hourOfDay = hourOfDay,
        dayOfWeek = dayOfWeek,
        isOffline = isOffline,
        batteryLevel = batteryLevel,
        isCharging = isCharging,
        storageUsedPct = storageUsedPct,
    )

    @Test
    fun `cold start returns deterministic starter picks independent of input order`() {
        // Same colour on every tool: colour must not drive ordering/diversity.
        val tools = listOf(
            tool(Screen.Todo.route),
            tool(Screen.Calendar.route),
            tool(Screen.Timer.route),
            tool(Screen.Notepad.route),
            tool(Screen.Calculator.route),
            tool(Screen.MusicPlayer.createRoute(0)),
            tool(Screen.Flashlight.route),
            tool(Screen.FileCleaner.route),
        )
        val ctx = context(hourOfDay = 8)

        val ranked = engine.rankTools(
            allTools = tools,
            events = emptyList(),
            feedbackList = emptyList(),
            context = ctx,
            limit = 4,
            explorationRate = 0.2f,
        )
        val shuffled = engine.rankTools(
            allTools = tools.reversed(),
            events = emptyList(),
            feedbackList = emptyList(),
            context = ctx,
            limit = 4,
            explorationRate = 0.2f,
        )

        assertEquals(4, ranked.size)
        assertEquals(
            listOf(
                Screen.Todo.route,
                Screen.Calendar.route,
                Screen.Timer.route,
                Screen.Notepad.route,
            ),
            ranked.map { it.tool.route },
        )
        assertEquals(ranked.map { it.tool.route }, shuffled.map { it.tool.route })
        assertEquals(R.string.st_ForYouReason_SensibleMorning, ranked.first().reason.resId)
        assertEquals(0, ranked.first().reason.pluralResId)
        assertFalse(ranked.any { it.isExploration })
        assertTrue(ranked.all { it.reason.resId != 0 || it.reason.pluralResId != 0 })
    }

    @Test
    fun `equal scores break ties by route regardless of input order`() {
        val tools = listOf(tool("zeta"), tool("alpha"), tool("mid"))
        val ctx = context(hourOfDay = 14)

        val forward = engine.rankTools(tools, emptyList(), emptyList(), ctx, limit = 3, explorationRate = 0f)
        val reverse = engine.rankTools(tools.reversed(), emptyList(), emptyList(), ctx, limit = 3, explorationRate = 0f)

        assertEquals(listOf("alpha", "mid", "zeta"), forward.map { it.tool.route })
        assertEquals(forward.map { it.tool.route }, reverse.map { it.tool.route })
        assertEquals(R.string.st_ForYouReason_WorksWithoutInternet, forward.first().reason.resId)
    }

    @Test
    fun `exploration rate zero yields no exploration picks`() {
        val tools = listOf(
            tool(Screen.Timer.route),
            tool(Screen.Calculator.route),
            tool(Screen.Todo.route),
            tool(Screen.Notepad.route),
            tool(Screen.Flashlight.route),
            tool(Screen.Ruler.route),
        )
        val events = history(Screen.Timer.route, 20) +
            history(Screen.Calculator.route, 15) +
            history(Screen.Todo.route, 10) +
            history(Screen.Notepad.route, 8)

        val ranked = engine.rankTools(
            allTools = tools,
            events = events,
            feedbackList = emptyList(),
            context = context(),
            limit = 4,
            explorationRate = 0f,
        )

        assertEquals(4, ranked.size)
        assertFalse(ranked.any { it.isExploration })
        assertEquals(ranked.size, ranked.map { it.tool.route }.distinct().size)
    }

    @Test
    fun `exploration follows the rate and only picks rarely used tools`() {
        val tools = listOf(
            tool(Screen.Timer.route),
            tool(Screen.Calculator.route),
            tool(Screen.Todo.route),
            tool(Screen.Notepad.route),
            tool(Screen.Flashlight.route),
            tool(Screen.Ruler.route),
        )
        val events = history(Screen.Timer.route, 20) +
            history(Screen.Calculator.route, 15) +
            history(Screen.Todo.route, 10) +
            history(Screen.Notepad.route, 8)
        val useCounts = events.groupingBy { it.route }.eachCount()

        val one = engine.rankTools(
            allTools = tools,
            events = events,
            feedbackList = emptyList(),
            context = context(),
            limit = 4,
            explorationRate = 0.25f,
        )
        val exploration = one.filter { it.isExploration }
        assertEquals(1, exploration.size)
        assertTrue(one.last().isExploration)
        val expCount = useCounts[exploration.single().tool.route] ?: 0
        assertTrue("exploration pick was used $expCount times", expCount <= 1)
        assertEquals(
            if (expCount == 0) R.string.st_ForYouReason_NotTriedYet
            else R.string.st_ForYouReason_ExplorationOpenedOnce,
            exploration.single().reason.resId,
        )
        assertEquals(0, exploration.single().reason.pluralResId)

        val two = engine.rankTools(
            allTools = tools,
            events = events,
            feedbackList = emptyList(),
            context = context(),
            limit = 4,
            explorationRate = 0.5f,
        )
        assertEquals(2, two.count { it.isExploration })
        assertFalse(two.first().isExploration)
        assertFalse(two[1].isExploration)
        assertTrue(two.drop(2).all { it.isExploration })
    }

    @Test
    fun `duplicate routes are deduped and same-category pile-up is capped in top four`() {
        val timeRoutes = listOf(
            Screen.Timer.route,
            Screen.Stopwatch.route,
            Screen.Pomodoro.route,
            Screen.Calendar.route,
            Screen.WorldClock.route,
        )
        val tools = timeRoutes.map { tool(it) } + listOf(
            tool(Screen.Calculator.route),
            tool(Screen.Notepad.route),
            tool(Screen.Timer.route),
        )
        val events = history(Screen.Timer.route, 30) +
            history(Screen.Stopwatch.route, 25) +
            history(Screen.Pomodoro.route, 20) +
            history(Screen.Calendar.route, 15) +
            history(Screen.WorldClock.route, 10) +
            history(Screen.Calculator.route, 5) +
            history(Screen.Notepad.route, 4)

        val ranked = engine.rankTools(
            allTools = tools,
            events = events,
            feedbackList = emptyList(),
            context = context(),
            limit = 4,
            explorationRate = 0f,
        )

        assertEquals(4, ranked.size)
        assertEquals(ranked.size, ranked.map { it.tool.route }.distinct().size)
        assertTrue(
            "time-category pile-up: ${ranked.map { it.tool.route }}",
            ranked.count { it.tool.route in timeRoutes } <= 2,
        )
        assertTrue(ranked.any { it.tool.route == Screen.Calculator.route })
        assertTrue(ranked.any { it.tool.route == Screen.Notepad.route })
    }

    @Test
    fun `every suggestion carries a plain sentence reason in all contexts`() {
        val scenarios = listOf(
            engine.rankTools(
                allTools = listOf(tool(Screen.Todo.route), tool(Screen.Timer.route), tool(Screen.Calculator.route)),
                events = emptyList(),
                feedbackList = emptyList(),
                context = context(hourOfDay = 8),
                limit = 3,
                explorationRate = 0.2f,
            ),
            engine.rankTools(
                allTools = listOf(
                    tool(Screen.BatteryInfo.route),
                    tool(Screen.Calculator.route),
                    tool(Screen.Timer.route),
                ),
                events = emptyList(),
                feedbackList = emptyList(),
                context = context(hourOfDay = 14, batteryLevel = 12),
                limit = 3,
                explorationRate = 0f,
            ),
            engine.rankTools(
                allTools = listOf(tool(Screen.Timer.route), tool(Screen.Calculator.route), tool(Screen.Todo.route)),
                events = history(Screen.Timer.route, 5),
                feedbackList = emptyList(),
                context = context(hourOfDay = 8),
                limit = 3,
                explorationRate = 0f,
            ),
            engine.rankTools(
                allTools = listOf(
                    tool(Screen.FileCleaner.route),
                    tool(Screen.Calculator.route),
                    tool(Screen.Timer.route),
                ),
                events = emptyList(),
                feedbackList = emptyList(),
                context = context(hourOfDay = 19, storageUsedPct = 0.87f),
                limit = 3,
                explorationRate = 0f,
            ),
            engine.rankTools(
                allTools = listOf(
                    tool(Screen.Calculator.route),
                    tool(Screen.Notepad.route),
                    tool(Screen.Search.homeRoute),
                ),
                events = emptyList(),
                feedbackList = emptyList(),
                context = context(hourOfDay = 14, isOffline = true),
                limit = 3,
                explorationRate = 0f,
            ),
        )

        scenarios.flatten().forEach { suggestion ->
            assertTrue(
                "missing reason res for ${suggestion.tool.route}",
                suggestion.reason.resId != 0 || suggestion.reason.pluralResId != 0,
            )
        }
        assertEquals(R.string.st_ForYouReason_BatteryLow, scenarios[1].first().reason.resId)
        assertEquals(listOf(12), scenarios[1].first().reason.args)
        assertEquals(R.string.st_ForYouReason_UsuallyMorning, scenarios[2].first().reason.resId)
        assertEquals(R.string.st_ForYouReason_StorageFull, scenarios[3].first().reason.resId)
        assertEquals(listOf(87), scenarios[3].first().reason.args)
        assertTrue(scenarios[4].any { it.reason.resId == R.string.st_ForYouReason_WorksOffline })
    }

    @Test
    fun `offline filter honours the requiresNetwork catalog facet`() {
        val tools = listOf(
            tool(Screen.MediaDownloader.homeRoute, requiresNetwork = true),
            tool(Screen.WebToApp.route, requiresNetwork = true),
            tool(Screen.Calculator.route),
        )

        val ranked = engine.rankTools(
            allTools = tools,
            events = emptyList(),
            feedbackList = emptyList(),
            context = context(hourOfDay = 14, isOffline = true),
            limit = 4,
            explorationRate = 0f,
        )

        assertFalse(ranked.any { it.tool.requiresNetwork })
        assertTrue(ranked.any { it.tool.route == Screen.Calculator.route })
    }

    @Test
    fun `spotlight pick is deterministic and never duplicates featured routes`() {
        val tools = listOf(
            tool(Screen.Todo.route),
            tool(Screen.Timer.route),
            tool(Screen.Notepad.route),
            tool(Screen.Calculator.route),
            tool(Screen.Flashlight.route),
        )

        val morning = DashboardViewModel.pickSpotlightTool(tools, listOf(Screen.Todo.route), hourOfDay = 8)
        assertEquals(Screen.Timer.route, morning?.route)
        assertEquals(
            morning?.route,
            DashboardViewModel.pickSpotlightTool(tools, listOf(Screen.Todo.route), hourOfDay = 8)?.route,
        )
        assertEquals(
            Screen.Calculator.route,
            DashboardViewModel.pickSpotlightTool(
                tools,
                listOf(Screen.Notepad.route, Screen.Flashlight.route),
                hourOfDay = 23,
            )?.route,
        )
        assertEquals(
            Screen.Timer.route,
            DashboardViewModel.pickSpotlightTool(tools, emptyList(), hourOfDay = 14)?.route,
        )
        assertEquals(
            Screen.Flashlight.route,
            DashboardViewModel.pickSpotlightTool(
                tools,
                listOf(Screen.Todo.route, Screen.Timer.route, Screen.Notepad.route, Screen.Calculator.route),
                hourOfDay = 8,
            )?.route,
        )
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
