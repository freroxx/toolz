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

import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.dashboard.ToolItem
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

data class RecommendationContext(
    val nowMillis: Long = System.currentTimeMillis(),
    val hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    val dayOfWeek: Int = Calendar.getInstance().get(Calendar.DAY_OF_WEEK),
    val isOffline: Boolean = false,
    val batteryLevel: Int = 100,
    val isCharging: Boolean = false,
    val storageUsedPct: Float = 0f,
    val activeTaskCount: Int = 0,
    val recentNoteCount: Int = 0,
    val lastUsedRoute: String? = null,
) {
    val isWeekend: Boolean
        get() = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
}

data class FeaturedSuggestion(
    val tool: ToolItem,
    val score: Float,
    val reason: String,
    val isExploration: Boolean = false,
)

/**
 * 100% offline, privacy-first local recommendation engine for the "Featured" (For You) section.
 *
 * Combines:
 * 1. Recency-decayed usage frequency (EWMA)
 * 2. Circadian & day-of-week Gaussian kernel affinity
 * 3. Markov transition probability from the previously used tool
 * 4. Live device & app context signals (battery, storage, offline, tasks, notes)
 * 5. UCB-style exploration slot for under-discovered tools
 */
@Singleton
class LocalRecommendationEngine @Inject constructor(
    private val dao: DashboardDao,
) {
    suspend fun recordUsage(
        route: String,
        actionId: String? = null,
        previousRoute: String? = null,
        wasOffline: Boolean = false,
        batteryLevel: Int = 100,
        durationMs: Long = 0L,
    ) {
        val cal = Calendar.getInstance()
        dao.insertUsageEvent(
            ToolUsageEventEntity(
                route = route,
                actionId = actionId,
                timestamp = cal.timeInMillis,
                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
                previousRoute = previousRoute,
                wasOffline = wasOffline,
                batteryLevel = batteryLevel,
                durationMs = durationMs,
            )
        )
        // Keep history bounded to 90 days so scoring stays sub-millisecond
        val cutoff = cal.timeInMillis - 90L * 24 * 60 * 60 * 1000L
        dao.pruneOldUsageEvents(cutoff)
    }

    suspend fun dismissSuggestion(route: String, cooldownHours: Int = 48) {
        val until = System.currentTimeMillis() + cooldownHours * 60L * 60 * 1000L
        dao.upsertFeedback(ToolRecommendationFeedbackEntity(route = route, dismissedUntil = until, boostScore = -0.5f))
    }

    suspend fun clearLearningHistory() {
        dao.deleteAllUsageEvents()
        dao.deleteAllFeedback()
    }

    fun rankTools(
        allTools: List<ToolItem>,
        events: List<ToolUsageEventEntity>,
        feedbackList: List<ToolRecommendationFeedbackEntity>,
        context: RecommendationContext,
        limit: Int = 6,
        explorationRate: Float = 0.2f,
    ): List<FeaturedSuggestion> {
        if (allTools.isEmpty()) return emptyList()

        val feedbackByRoute = feedbackList.associateBy { it.route }
        val networkOnlyRoutes = setOf(
            Screen.AiAssistant.createRoute(),
            Screen.AiAssistant.route,
            Screen.Search.homeRoute,
            Screen.Whisper.route,
        )

        val candidates = allTools.filter { tool ->
            if (context.isOffline && tool.route in networkOnlyRoutes) return@filter false
            val fb = feedbackByRoute[tool.route]
            fb == null || fb.dismissedUntil <= context.nowMillis
        }
        if (candidates.isEmpty()) return emptyList()

        val eventsByRoute = events.groupBy { it.route }
        val totalEvents = events.size.coerceAtLeast(1)

        // Markov transition counts from lastUsedRoute
        val transitionCounts = if (context.lastUsedRoute != null) {
            events.filter { it.previousRoute == context.lastUsedRoute }
                .groupingBy { it.route }
                .eachCount()
        } else {
            emptyMap()
        }
        val totalTransitions = transitionCounts.values.sum().coerceAtLeast(1)

        val scored = candidates.map { tool ->
            val toolEvents = eventsByRoute[tool.route].orEmpty()

            // 1. Recency-decayed frequency (EWMA)
            var ewmaScore = 0f
            var circadianScore = 0f
            var weekendMatchScore = 0f

            for (ev in toolEvents) {
                val ageDays = ((context.nowMillis - ev.timestamp).coerceAtLeast(0L) / 86_400_000.0).toFloat()
                val recencyWeight = exp(-0.08f * ageDays)
                ewmaScore += recencyWeight

                // 2. Circular Gaussian kernel on hourOfDay (sigma = 2.5h)
                val rawDiff = abs(context.hourOfDay - ev.hourOfDay)
                val hourDist = min(rawDiff, 24 - rawDiff).toFloat()
                val hourKernel = exp(-(hourDist * hourDist) / (2f * 2.5f * 2.5f))
                circadianScore += recencyWeight * hourKernel

                val evWeekend = ev.dayOfWeek == Calendar.SATURDAY || ev.dayOfWeek == Calendar.SUNDAY
                if (evWeekend == context.isWeekend) {
                    weekendMatchScore += recencyWeight * 0.35f
                }
            }

            // Normalize habit scores smoothly
            val habitScore = (ln(1f + ewmaScore) * 1.15f) +
                (ln(1f + circadianScore) * 1.45f) +
                (ln(1f + weekendMatchScore) * 0.5f)

            // 3. Markov transition affinity
            val transCount = transitionCounts[tool.route] ?: 0
            val transitionScore = if (transCount > 0) {
                (transCount.toFloat() / totalTransitions.toFloat()) * 3.2f
            } else 0f

            // 4. Contextual & cold-start signals
            val (contextScore, contextReason) = computeContextSignal(tool.route, context)

            // 5. Cold-start circadian priors when user has very little history
            val priorScore = if (events.size < 15) computeColdStartPrior(tool.route, context.hourOfDay) else 0f

            val feedbackBoost = feedbackByRoute[tool.route]?.boostScore ?: 0f
            val totalScore = habitScore + transitionScore + contextScore + priorScore + feedbackBoost

            val reason = pickBestReason(
                toolEvents = toolEvents,
                circadianScore = circadianScore,
                transitionScore = transitionScore,
                contextScore = contextScore,
                contextReason = contextReason,
                priorScore = priorScore,
                hourOfDay = context.hourOfDay,
            )

            FeaturedSuggestion(
                tool = tool,
                score = totalScore,
                reason = reason,
                isExploration = false,
            )
        }.sortedByDescending { it.score }

        if (limit <= 1 || explorationRate <= 0f || candidates.size <= limit) {
            return scored.take(limit)
        }

        // Reserve up to 1 exploration slot for an under-tried tool (UCB-style novelty)
        val topPrimary = scored.take(limit - 1).toMutableList()
        val chosenRoutes = topPrimary.map { it.tool.route }.toSet()

        val explorationCandidate = candidates
            .filter { it.route !in chosenRoutes }
            .maxByOrNull { tool ->
                val count = eventsByRoute[tool.route]?.size ?: 0
                val ucbBonus = sqrt(2.0 * ln(totalEvents.toDouble() + 1.0) / (count + 1.0)).toFloat()
                val (_, ctx) = computeContextSignal(tool.route, context)
                val prior = computeColdStartPrior(tool.route, context.hourOfDay)
                (ucbBonus * explorationRate * 4f) + prior + (if (ctx != null) 0.6f else 0f)
            }

        if (explorationCandidate != null) {
            val expScore = scored.find { it.tool.route == explorationCandidate.route }?.score ?: 0.5f
            topPrimary += FeaturedSuggestion(
                tool = explorationCandidate,
                score = expScore,
                reason = "Worth trying",
                isExploration = true,
            )
        }

        return topPrimary.take(limit)
    }

    private fun computeContextSignal(route: String, ctx: RecommendationContext): Pair<Float, String?> {
        if (!ctx.isCharging && ctx.batteryLevel in 1..19 && route == Screen.BatteryInfo.route) {
            return 4.5f to "Low battery"
        }
        if (ctx.storageUsedPct >= 0.85f && (route == Screen.FileCleaner.route || route == Screen.PurgeShot.route)) {
            return 3.4f to "Storage ${(ctx.storageUsedPct * 100).toInt()}% full"
        }
        if (ctx.activeTaskCount > 0 && (route == Screen.Todo.route || route == Screen.Calendar.route)) {
            return 1.6f to "${ctx.activeTaskCount} active tasks"
        }
        if (ctx.recentNoteCount > 0 && route == Screen.Notepad.route) {
            return 0.9f to "Recent notes"
        }
        if (ctx.isOffline && (route == Screen.Notepad.route || route == Screen.Calculator.route || route == Screen.PdfReader.route)) {
            return 1.0f to "Works offline"
        }
        return 0f to null
    }

    private fun computeColdStartPrior(route: String, hourOfDay: Int): Float = when {
        hourOfDay in 6..10 -> when (route) {
            Screen.Todo.route, Screen.Calendar.route, Screen.StepCounter.route -> 1.8f
            Screen.FocusFlow.route, Screen.Pomodoro.route -> 1.2f
            else -> 0.2f
        }
        hourOfDay in 11..17 -> when (route) {
            Screen.Pomodoro.route, Screen.Calculator.route, Screen.UnitConverter.route, Screen.Notepad.route -> 1.6f
            Screen.AiAssistant.createRoute(), Screen.Timer.route -> 1.3f
            else -> 0.2f
        }
        hourOfDay in 18..21 -> when (route) {
            Screen.MusicPlayer.createRoute(0), Screen.VoiceRecorder.route, Screen.FileCleaner.route -> 1.6f
            else -> 0.2f
        }
        else -> when (route) {
            Screen.Notepad.route, Screen.Flashlight.route, Screen.ScreenLight.route, Screen.Caffeinate.route -> 1.6f
            else -> 0.2f
        }
    }

    private fun pickBestReason(
        toolEvents: List<ToolUsageEventEntity>,
        circadianScore: Float,
        transitionScore: Float,
        contextScore: Float,
        contextReason: String?,
        priorScore: Float,
        hourOfDay: Int,
    ): String {
        if (contextReason != null && contextScore >= 1.5f) return contextReason
        if (transitionScore >= 1.0f) return "Often next"
        if (circadianScore >= 1.2f) {
            return when (hourOfDay) {
                in 5..11 -> "Morning routine"
                in 12..17 -> "Afternoon staple"
                in 18..21 -> "Evening pick"
                else -> "Late-night pick"
            }
        }
        if (toolEvents.size >= 3) return "Frequently used"
        if (contextReason != null) return contextReason
        if (priorScore >= 1.0f) {
            return when (hourOfDay) {
                in 5..11 -> "Great for morning"
                in 12..17 -> "Handy right now"
                else -> "Evening utility"
            }
        }
        return "Suggested for you"
    }
}
