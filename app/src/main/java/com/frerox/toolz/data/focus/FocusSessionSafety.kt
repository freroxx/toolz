/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * Pure, Android-free helpers backing the Focus Flow safe-revamp (Steps 0-5).
 * No Context, no IPC — safe to unit-test on the JVM.
 */

package com.frerox.toolz.data.focus

/** Accepted focus-session length in minutes. Picker offers 15/25/45/60. */
const val FOCUS_MIN_MINUTES = 1
const val FOCUS_MAX_MINUTES = 480

/** Returns the minutes when in range, null otherwise. No clamping — caller shows an error. */
fun validateFocusMinutes(minutes: Int): Int? =
    if (minutes in FOCUS_MIN_MINUTES..FOCUS_MAX_MINUTES) minutes else null

/**
 * Current production productivity-score formula, pinned by tests.
 * toolzMs = productive millis, distrMs = distraction millis (OTHER excluded, historical behavior).
 * Empty -> 50, otherwise percentage clamped to 5..98 (historical behavior).
 */
fun productivityScore(toolzMs: Long, distrMs: Long): Int {
    val total = toolzMs + distrMs
    if (total <= 0L) return 50
    return ((toolzMs.toDouble() / total * 100).toInt()).coerceIn(5, 98)
}

/**
 * Legacy suggestion formula (pinned): next 15-min step above current use, 15..120.
 * Kept for regression tests — do NOT use for new UI (it suggests < used when used > 105m).
 */
fun legacySuggestLimitMinutes(usedMs: Long): Long {
    val usedMinutes = usedMs / 60_000L
    return (((usedMinutes / 15) + 1) * 15).coerceIn(15L, 120L)
}

/**
 * Fixed suggestion formula: at least 15m above current use, rounded UP to 15m, 15..240.
 * used=0 -> 15, used=10 -> 30, used=120 -> 135.
 */
fun suggestLimitMinutes(usedMs: Long): Long {
    val usedMinutes = (usedMs / 60_000L).coerceAtLeast(0L)
    val target = usedMinutes + 15L
    val roundedUp = ((target + 14L) / 15L) * 15L
    return roundedUp.coerceIn(15L, 240L)
}

/** Sums all buckets for a package (queryUsageStats can return several rows per pkg). */
fun sumPackageUsage(entries: List<Pair<String, Long>>, packageName: String): Long =
    entries.filter { it.first == packageName }.sumOf { it.second }

/** Global locks for SharedPrefs files shared between VM and workers (same process). */
object FocusPrefsLocks {
    val usageCacheLock = Any()
    val aiCacheLock = Any()
}

/**
 * Returns only enabled limits with a strictly positive duration.
 * Disabled limits must never lock apps.
 */
fun activeLimitsMap(limits: List<AppLimit>): Map<String, Long> =
    limits
        .filter { it.isEnabled && it.limitMillis > 0L }
        .associate { it.packageName to it.limitMillis }

/**
 * Pure enforcement decision helper so lock conditions stay deterministic and unit-testable.
 */
fun isPackageBlockedNow(
    isFocusSessionActive: Boolean,
    isDistraction: Boolean,
    usageTodayMs: Long,
    activeLimitMs: Long?,
    isInGrace: Boolean,
    isSnoozed: Boolean,
    isGlobalSnoozeActive: Boolean,
): Boolean {
    if (isGlobalSnoozeActive || isSnoozed || isInGrace) return false
    if (isFocusSessionActive && isDistraction) return true
    if (activeLimitMs != null && activeLimitMs > 0L && usageTodayMs >= activeLimitMs) return true
    return false
}

/** Real weekly summary metrics computed strictly from measured durations. */
data class WeekSummaryMetrics(
    val totalMs: Long,
    val dailyAvgMs: Long,
    val peakDayIndex: Int,
    /** Null when previous week has no recorded usage (avoids fabricated deltas). */
    val deltaPercent: Int?,
)

fun computeWeekSummary(
    currentDaysMs: List<Long>,
    previousWeekTotalMs: Long,
): WeekSummaryMetrics {
    val total = currentDaysMs.sumOf { it.coerceAtLeast(0L) }
    val activeDays = currentDaysMs.count { it > 0L }.coerceAtLeast(1)
    val avg = if (total > 0L) total / activeDays else 0L
    val peakIdx = if (currentDaysMs.isEmpty()) -1 else {
        currentDaysMs.indices.maxByOrNull { currentDaysMs[it] } ?: -1
    }
    val delta = if (previousWeekTotalMs > 0L && total >= 0L) {
        (((total - previousWeekTotalMs).toDouble() / previousWeekTotalMs.toDouble()) * 100.0).toInt()
    } else {
        null
    }
    return WeekSummaryMetrics(
        totalMs = total,
        dailyAvgMs = avg,
        peakDayIndex = peakIdx,
        deltaPercent = delta,
    )
}

/**
 * Counts consecutive trailing days ending at the most recent day with real tracked usage
 * where focus time is at least 50% of (focus + distraction).
 */
fun computeFocusStreakDays(dailyFocusAndDistraction: List<Pair<Long, Long>>): Int {
    var streak = 0
    for (i in dailyFocusAndDistraction.indices.reversed()) {
        val (focusMs, distrMs) = dailyFocusAndDistraction[i]
        val total = focusMs + distrMs
        if (total <= 0L) {
            // Skip today if no classified usage yet; stop on earlier empty days.
            if (i == dailyFocusAndDistraction.lastIndex) continue
            break
        }
        if (focusMs >= distrMs) {
            streak++
        } else {
            break
        }
    }
    return streak
}
