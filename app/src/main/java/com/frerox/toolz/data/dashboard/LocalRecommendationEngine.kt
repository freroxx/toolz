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

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.frerox.toolz.R
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.dashboard.ToolItem
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt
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
    /** Notes created/updated in the last 7 days. Callers must filter by recency; a lifetime total would make "recent notes" reasons false. */
    val recentNoteCount: Int = 0,
    val lastUsedRoute: String? = null,
) {
    val isWeekend: Boolean
        get() = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
}

/**
 * Localisable "why this tool" text, resolved by the display layer
 * (stringResource/pluralStringResource). When [pluralResId] != 0 the
 * plural resource is used with [pluralCount] and [args]; otherwise
 * [resId] is used with [args]. Plural reasons carry resId 0.
 */
data class ReasonText(
    @StringRes val resId: Int,
    val args: List<Any> = emptyList(),
    @PluralsRes val pluralResId: Int = 0,
    val pluralCount: Int = 0,
)

data class FeaturedSuggestion(
    val tool: ToolItem,
    val score: Float,
    val reason: ReasonText,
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
        categoryByRoute: Map<String, String> = emptyMap(),
    ): List<FeaturedSuggestion> {
        if (allTools.isEmpty() || limit <= 0) return emptyList()

        val feedbackByRoute = feedbackList.associateBy { it.route }
        val networkOnlyRoutes = setOf(
            Screen.AiAssistant.createRoute(),
            Screen.AiAssistant.route,
            Screen.Search.homeRoute,
            Screen.Whisper.route,
        )

        // distinctBy route: a duplicated catalog row must never surface twice.
        val candidates = allTools.distinctBy { it.route }.filter { tool ->
            // requiresNetwork is the catalog's own declaration; the route set
            // above only covers legacy/variant spellings of the same tools.
            // (The old set alone let Media Downloader / WebToApp be featured
            // while offline, so they appeared and then failed to load.)
            if (context.isOffline && (tool.requiresNetwork || tool.route in networkOnlyRoutes)) return@filter false
            val fb = feedbackByRoute[tool.route]
            fb == null || fb.dismissedUntil <= context.nowMillis
        }
        if (candidates.isEmpty()) return emptyList()

        val eventsByRoute = events.groupBy { it.route }
        val totalEvents = events.size.coerceAtLeast(1)
        val effectiveLastRoute = context.lastUsedRoute ?: events.maxByOrNull { it.timestamp }?.route

        // Markov 1-step transition counts from effectiveLastRoute
        val transitionCounts = if (effectiveLastRoute != null) {
            events.filter { it.previousRoute == effectiveLastRoute && it.route != effectiveLastRoute }
                .groupingBy { it.route }
                .eachCount()
        } else {
            emptyMap()
        }
        val totalTransitions = transitionCounts.values.sum().coerceAtLeast(1)

        // 30-minute session co-occurrence counts around effectiveLastRoute
        val sessionCoCounts = if (effectiveLastRoute != null) {
            val anchorTimes = events.filter { it.route == effectiveLastRoute }.map { it.timestamp }
            if (anchorTimes.isNotEmpty()) {
                val counts = mutableMapOf<String, Int>()
                for (ev in events) {
                    if (ev.route == effectiveLastRoute) continue
                    val inSession = anchorTimes.any { anchor -> abs(ev.timestamp - anchor) in 1L..1_800_000L }
                    if (inSession) counts[ev.route] = (counts[ev.route] ?: 0) + 1
                }
                counts
            } else emptyMap()
        } else emptyMap()
        val maxSessionCo = sessionCoCounts.values.maxOrNull()?.coerceAtLeast(1) ?: 1

        val scored = candidates.map { tool ->
            val toolEvents = eventsByRoute[tool.route].orEmpty()

            // 1. Recency-decayed frequency (EWMA) + circadian Gaussian kernel + weekend affinity
            var ewmaScore = 0f
            var circadianScore = 0f
            var weekendMatchScore = 0f
            var latestEventTs = 0L

            for (ev in toolEvents) {
                if (ev.timestamp > latestEventTs) latestEventTs = ev.timestamp
                val ageDays = ((context.nowMillis - ev.timestamp).coerceAtLeast(0L) / 86_400_000.0).toFloat()
                val recencyWeight = exp(-0.08f * ageDays)
                ewmaScore += recencyWeight

                // Circular Gaussian kernel on hourOfDay (sigma = 2.5h)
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
                (ln(1f + circadianScore) * 1.50f) +
                (ln(1f + weekendMatchScore) * 0.50f)

            // 2. Markov transition + session co-occurrence affinity
            val transCount = transitionCounts[tool.route] ?: 0
            val transitionScore = if (transCount > 0) {
                (transCount.toFloat() / totalTransitions.toFloat()) * 3.4f
            } else 0f
            val sessionScore = ((sessionCoCounts[tool.route] ?: 0).toFloat() / maxSessionCo.toFloat()) * 1.15f

            // 3. Recency fatigue: avoid immediately echoing a tool just opened in the last 10 min
            val minutesSinceUse = if (latestEventTs > 0L) (context.nowMillis - latestEventTs) / 60_000L else Long.MAX_VALUE
            val fatiguePenalty = if (
                eventsByRoute.size >= 4 &&
                minutesSinceUse in 0L..10L &&
                transitionScore < 1.0f
            ) 1.25f else 0f

            // 4. Contextual & cold-start signals
            val (contextScore, contextReason) = computeContextSignal(tool.route, context)
            val priorScore = if (events.size < 15) computeColdStartPrior(tool.route, context.hourOfDay) else 0f

            val feedbackBoost = feedbackByRoute[tool.route]?.boostScore ?: 0f
            val totalScore = (habitScore + transitionScore + sessionScore + contextScore + priorScore + feedbackBoost - fatiguePenalty)
                .coerceAtLeast(0f)

            val reason = pickBestReason(
                toolEvents = toolEvents,
                transitionCount = transCount,
                sessionCount = sessionCoCounts[tool.route] ?: 0,
                contextScore = contextScore,
                contextReason = contextReason,
                priorScore = priorScore,
                hourOfDay = context.hourOfDay,
                isWeekend = context.isWeekend,
                requiresNetwork = tool.requiresNetwork,
            )

            FeaturedSuggestion(
                tool = tool,
                score = totalScore,
                reason = reason,
                isExploration = false,
            )
        }.sortedWith(
            compareByDescending<FeaturedSuggestion> { it.score }.thenBy { it.tool.route }
        )

        // Exploration slots follow the caller's rate instead of the old
        // "any rate > 0 forces exactly one slot" behaviour (0.01 and 0.5
        // used to behave identically). Slots never reach half the list, so
        // proven picks always keep the majority, and a cold start (no
        // events at all) gets starter picks only — there is nothing to
        // "rediscover" and no proven pick to explore around.
        val explorationSlots = when {
            limit <= 1 || explorationRate <= 0f || events.isEmpty() -> 0
            else -> (limit * explorationRate).roundToInt()
                .coerceIn(0, minOf(limit - 1, limit / 2))
        }
        val primaryTarget = minOf(limit - explorationSlots, scored.size)

        // Diversity by real category, not tile colour: the catalog reuses
        // colours across categories (e.g. 0xFF43A047 is Todo, Timer and
        // StepCounter) while tools inside one category mostly have distinct
        // colours, so colour buckets never stopped a same-category pile-up
        // and wrongly penalised unrelated tools sharing a colour.
        val bucketCap = maxOf(1, (limit + 1) / 2)
        fun bucketOf(route: String): String {
            val base = route.substringBefore("?")
            return categoryByRoute[route]
                ?: categoryByRoute[base]
                ?: builtInCategoryByRoute[base]
                ?: route
        }

        val result = mutableListOf<FeaturedSuggestion>()
        val chosenRoutes = mutableSetOf<String>()
        val bucketCounts = mutableMapOf<String, Int>()

        // Pass 1: score order (route tie-break already applied), at most
        // bucketCap picks per category.
        for (item in scored) {
            if (result.size >= primaryTarget) break
            val bucket = bucketOf(item.tool.route)
            if ((bucketCounts[bucket] ?: 0) >= bucketCap) continue
            result += item
            chosenRoutes += item.tool.route
            bucketCounts[bucket] = (bucketCounts[bucket] ?: 0) + 1
        }
        // Pass 2: the catalog has fewer categories than slots — fill with
        // the best remaining picks rather than returning a short list.
        if (result.size < primaryTarget) {
            for (item in scored) {
                if (result.size >= primaryTarget) break
                if (item.tool.route in chosenRoutes) continue
                result += item
                chosenRoutes += item.tool.route
                val bucket = bucketOf(item.tool.route)
                bucketCounts[bucket] = (bucketCounts[bucket] ?: 0) + 1
            }
        }

        if (explorationSlots > 0) {
            // Exploration means rarely/never used. The old UCB pick could
            // select a heavily used tool whose prior/context bonus outweighed
            // its low UCB bonus; restricting to <= 1 prior use keeps the slot
            // honest, and its reason states the counted uses.
            val rankedExploration = scored
                .filter { item ->
                    item.tool.route !in chosenRoutes &&
                        (eventsByRoute[item.tool.route]?.size ?: 0) <= 1
                }
                .map { item ->
                    val count = eventsByRoute[item.tool.route]?.size ?: 0
                    val ucbBonus = sqrt(2.0 * ln(totalEvents.toDouble() + 1.0) / (count + 1.0)).toFloat()
                    val (_, ctxReason) = computeContextSignal(item.tool.route, context)
                    val prior = computeColdStartPrior(item.tool.route, context.hourOfDay)
                    val key = (ucbBonus * explorationRate * 4f) + prior + (if (ctxReason != null) 0.6f else 0f)
                    item to key
                }
                .sortedWith(
                    compareByDescending<Pair<FeaturedSuggestion, Float>> { it.second }
                        .thenBy { it.first.tool.route }
                )

            for ((item, _) in rankedExploration) {
                if (result.count { it.isExploration } >= explorationSlots) break
                val bucket = bucketOf(item.tool.route)
                if ((bucketCounts[bucket] ?: 0) >= bucketCap) continue
                val useCount = eventsByRoute[item.tool.route]?.size ?: 0
                result += item.copy(
                    reason = explorationReason(useCount),
                    isExploration = true,
                )
                chosenRoutes += item.tool.route
                bucketCounts[bucket] = (bucketCounts[bucket] ?: 0) + 1
            }
        }

        // Slots left unfilled by exploration (no low-use candidate, or every
        // low-use candidate would breach the category cap) fall back to the
        // next proven picks instead of padding with junk.
        if (result.size < limit) {
            for (item in scored) {
                if (result.size >= limit) break
                if (item.tool.route in chosenRoutes) continue
                result += item
                chosenRoutes += item.tool.route
            }
        }

        return result.take(limit).distinctBy { it.tool.route }
    }

    /**
     * Base-route -> catalog category, mirroring DefaultToolCatalog. Used for
     * diversity bucketing when the caller does not pass [categoryByRoute];
     * DashboardViewModel passes the live catalog mapping, so a future
     * recategorised tool stays correct there even before this table updates.
     */
    private val builtInCategoryByRoute: Map<String, String> = mapOf(
        "ai_assistant" to "smart_flow", "whisper" to "smart_flow", "search" to "smart_flow",
        "focus_flow" to "smart_flow", "todo" to "smart_flow", "notepad" to "smart_flow",
        "calendar" to "time", "timer" to "time", "stopwatch" to "time",
        "pomodoro" to "time", "world_clock" to "time",
        "music_player" to "media", "media_downloader" to "media", "voice_recorder" to "media",
        "file_converter" to "media", "sound_meter" to "media", "background_remover" to "media",
        "living_widgets" to "media", "living_frames" to "media",
        "calculator" to "utilities", "unit_converter" to "utilities", "smart_encrypter" to "utilities",
        "equation_solver" to "utilities", "pdf_reader" to "utilities", "tip_calculator" to "utilities",
        "clipboard" to "utilities", "ruler" to "utilities", "web_to_app" to "utilities",
        "scanner" to "sensors", "qr_generator" to "sensors", "flashlight" to "sensors",
        "screen_light" to "sensors", "magnifier" to "sensors", "compass" to "sensors",
        "bubble_level" to "sensors", "light_meter" to "sensors", "speedometer" to "sensors",
        "altimeter" to "sensors", "color_picker" to "sensors",
        "password_vault" to "system", "wifi_tweaks" to "system", "password_generator" to "system",
        "device_info" to "system", "battery_info" to "system", "file_cleaner" to "system",
        "step_counter" to "system", "notification_vault" to "system", "bmi_calculator" to "system",
        "periodic_table" to "system", "caffeinate" to "system", "flip_coin" to "system",
        "purge_shot" to "system",
    )

    private fun computeContextSignal(route: String, ctx: RecommendationContext): Pair<Float, ReasonText?> {
        if (!ctx.isCharging && ctx.batteryLevel in 1..20 && route == Screen.BatteryInfo.route) {
            return 4.5f to ReasonText(
                resId = R.string.st_ForYouReason_BatteryLow,
                args = listOf(ctx.batteryLevel),
            )
        }
        if (ctx.storageUsedPct >= 0.80f && (route == Screen.FileCleaner.route || route == Screen.PurgeShot.route)) {
            return 3.4f to ReasonText(
                resId = R.string.st_ForYouReason_StorageFull,
                args = listOf((ctx.storageUsedPct * 100).toInt()),
            )
        }
        if (ctx.activeTaskCount > 0 && (route == Screen.Todo.route || route == Screen.FocusFlow.route)) {
            return 1.8f to ReasonText(
                resId = 0,
                args = listOf(ctx.activeTaskCount),
                pluralResId = R.plurals.st_ForYouReason_PendingTasks,
                pluralCount = ctx.activeTaskCount,
            )
        }
        if (ctx.recentNoteCount > 0 && route == Screen.Notepad.route) {
            return 0.9f to ReasonText(
                resId = 0,
                args = listOf(ctx.recentNoteCount),
                pluralResId = R.plurals.st_ForYouReason_RecentNotes,
                pluralCount = ctx.recentNoteCount,
            )
        }
        if (ctx.isCharging && (ctx.hourOfDay >= 21 || ctx.hourOfDay <= 5) &&
            (route == Screen.ScreenLight.route || route == Screen.Caffeinate.route)
        ) {
            return 1.1f to ReasonText(resId = R.string.st_ForYouReason_ChargingAtNight)
        }
        if (ctx.isOffline && (route == Screen.Notepad.route || route == Screen.Calculator.route ||
                route == Screen.UnitConverter.route || route == Screen.PdfReader.route || route == Screen.Flashlight.route)
        ) {
            return 1.0f to ReasonText(resId = R.string.st_ForYouReason_WorksOffline)
        }
        return 0f to null
    }

    /**
     * Starter prior for sparse/no history. Tiers are distinct (not one shared
     * 1.6/0.2 split) so a cold start ranks by a deliberate order instead of
     * catalog position among dozens of tied 0.2 tools. Bands match
     * [timeBandName] so the reason text and the boost agree on the time of day.
     */
    private fun computeColdStartPrior(route: String, hourOfDay: Int): Float {
        val base = route.substringBefore("?")
        return when (timeBandName(hourOfDay)) {
            "morning" -> when (base) {
                Screen.Todo.route -> 1.8f
                Screen.Calendar.route -> 1.7f
                Screen.Timer.route -> 1.6f
                Screen.Notepad.route -> 1.5f
                Screen.Calculator.route -> 1.4f
                Screen.StepCounter.route -> 1.3f
                Screen.FocusFlow.route -> 1.2f
                Screen.Pomodoro.route -> 1.1f
                Screen.Flashlight.route -> 1.0f
                else -> 0.2f
            }
            "afternoon" -> when (base) {
                Screen.Calculator.route -> 1.8f
                Screen.UnitConverter.route -> 1.7f
                Screen.Timer.route -> 1.6f
                Screen.Notepad.route -> 1.5f
                Screen.Pomodoro.route -> 1.4f
                Screen.Todo.route -> 1.3f
                "ai_assistant" -> 1.2f
                "file_converter" -> 1.1f
                Screen.EquationSolver.route -> 1.0f
                else -> 0.2f
            }
            "evening" -> when (base) {
                "music_player" -> 1.8f
                Screen.VoiceRecorder.route -> 1.7f
                Screen.FileCleaner.route -> 1.6f
                Screen.Calculator.route -> 1.5f
                Screen.Notepad.route -> 1.4f
                Screen.Timer.route -> 1.3f
                else -> 0.2f
            }
            else -> when (base) {
                Screen.Notepad.route -> 1.8f
                Screen.Flashlight.route -> 1.7f
                Screen.Calculator.route -> 1.6f
                Screen.ScreenLight.route -> 1.5f
                Screen.Caffeinate.route -> 1.4f
                Screen.Todo.route -> 1.3f
                Screen.Timer.route -> 1.2f
                else -> 0.2f
            }
        }
    }

    private fun timeBandName(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "morning"
        in 12..17 -> "afternoon"
        in 18..21 -> "evening"
        else -> "night"
    }

    private fun explorationReason(useCount: Int): ReasonText = when (useCount) {
        0 -> ReasonText(resId = R.string.st_ForYouReason_NotTriedYet)
        1 -> ReasonText(resId = R.string.st_ForYouReason_ExplorationOpenedOnce)
        else -> ReasonText(
            resId = 0,
            args = listOf(useCount),
            pluralResId = R.plurals.st_ForYouReason_ExplorationOpenedTimes,
            pluralCount = useCount,
        )
    }

    /**
     * Plain-sentence reason backed by the signal that actually boosted the
     * pick. Frequency claims carry their real counts and only use "usually"
     * for a majority of at least 3 recorded uses, so a single co-occurrence
     * can no longer be presented as a habit (the old normalised-score
     * thresholds let one sample pass as a recurring pattern).
     */
    private fun pickBestReason(
        toolEvents: List<ToolUsageEventEntity>,
        transitionCount: Int,
        sessionCount: Int,
        contextScore: Float,
        contextReason: ReasonText?,
        priorScore: Float,
        hourOfDay: Int,
        isWeekend: Boolean,
        requiresNetwork: Boolean,
    ): ReasonText {
        if (contextReason != null && contextScore >= 1.5f) return contextReason
        if (transitionCount >= 2) {
            return ReasonText(
                resId = 0,
                args = listOf(transitionCount),
                pluralResId = R.plurals.st_ForYouReason_AfterRecentTool,
                pluralCount = transitionCount,
            )
        }
        if (sessionCount >= 2) {
            return ReasonText(
                resId = 0,
                args = listOf(sessionCount),
                pluralResId = R.plurals.st_ForYouReason_Within30MinOfRecent,
                pluralCount = sessionCount,
            )
        }
        if (toolEvents.size >= 3) {
            val band = timeBandName(hourOfDay)
            val inBand = toolEvents.count { timeBandName(it.hourOfDay) == band }
            if (inBand >= 3 && inBand * 2 >= toolEvents.size) {
                return when (band) {
                    "morning" -> ReasonText(resId = R.string.st_ForYouReason_UsuallyMorning)
                    "afternoon" -> ReasonText(resId = R.string.st_ForYouReason_UsuallyAfternoon)
                    "evening" -> ReasonText(resId = R.string.st_ForYouReason_UsuallyEvening)
                    else -> ReasonText(resId = R.string.st_ForYouReason_UsuallyAtNight)
                }
            }
            val weekendCount = toolEvents.count {
                it.dayOfWeek == Calendar.SATURDAY || it.dayOfWeek == Calendar.SUNDAY
            }
            if (isWeekend && weekendCount >= 3 && weekendCount * 2 >= toolEvents.size) {
                return ReasonText(resId = R.string.st_ForYouReason_UsuallyWeekends)
            }
            if (!isWeekend && toolEvents.size - weekendCount >= 3 &&
                (toolEvents.size - weekendCount) * 2 >= toolEvents.size
            ) {
                return ReasonText(resId = R.string.st_ForYouReason_UsuallyWeekdays)
            }
        }
        if (toolEvents.size == 1) return ReasonText(resId = R.string.st_ForYouReason_OpenedOnce)
        if (toolEvents.size >= 2) {
            return ReasonText(
                resId = 0,
                args = listOf(toolEvents.size),
                pluralResId = R.plurals.st_ForYouReason_OpenedTimes,
                pluralCount = toolEvents.size,
            )
        }
        if (contextReason != null) return contextReason
        if (priorScore >= 1.0f) {
            return when (timeBandName(hourOfDay)) {
                "morning" -> ReasonText(resId = R.string.st_ForYouReason_SensibleMorning)
                "afternoon" -> ReasonText(resId = R.string.st_ForYouReason_SensibleAfternoon)
                "evening" -> ReasonText(resId = R.string.st_ForYouReason_SensibleEvening)
                else -> ReasonText(resId = R.string.st_ForYouReason_SensibleNight)
            }
        }
        return if (requiresNetwork) {
            ReasonText(resId = R.string.st_ForYouReason_StandardTool)
        } else {
            ReasonText(resId = R.string.st_ForYouReason_WorksWithoutInternet)
        }
    }
}
