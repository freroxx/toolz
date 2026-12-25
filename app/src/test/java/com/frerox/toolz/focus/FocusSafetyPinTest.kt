/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * Step 0 — safety pins. Pure-JVM, no Android framework.
 * Failing here means a refactor drifted from the contracted behavior.
 */

package com.frerox.toolz.focus

import com.frerox.toolz.data.focus.AppLimit
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.data.focus.activeLimitsMap
import com.frerox.toolz.data.focus.computeFocusStreakDays
import com.frerox.toolz.data.focus.computeWeekSummary
import com.frerox.toolz.data.focus.isPackageBlockedNow
import com.frerox.toolz.data.focus.legacySuggestLimitMinutes
import com.frerox.toolz.data.focus.productivityScore
import com.frerox.toolz.data.focus.suggestLimitMinutes
import com.frerox.toolz.data.focus.sumPackageUsage
import com.frerox.toolz.data.focus.validateFocusMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusSafetyPinTest {

    @Test
    fun score_empty_is_50() {
        assertEquals(50, productivityScore(0L, 0L))
    }

    @Test
    fun score_all_productive_clamped_98() {
        assertEquals(98, productivityScore(60_000L, 0L))
    }

    @Test
    fun score_all_distraction_clamped_5() {
        assertEquals(5, productivityScore(0L, 60_000L))
    }

    @Test
    fun score_half_is_50() {
        assertEquals(50, productivityScore(30_000L, 30_000L))
    }

    @Test
    fun legacy_suggestion_pinned() {
        // 0m used -> 15m; 10m used -> 15m; 120m used -> 120m (capped, instantly over-limit — known bug).
        assertEquals(15L, legacySuggestLimitMinutes(0L))
        assertEquals(15L, legacySuggestLimitMinutes(10 * 60_000L))
        assertEquals(120L, legacySuggestLimitMinutes(120 * 60_000L))
    }

    @Test
    fun fixed_suggestion_always_above_used() {
        assertEquals(15L, suggestLimitMinutes(0L))
        assertEquals(30L, suggestLimitMinutes(10 * 60_000L))
        assertEquals(135L, suggestLimitMinutes(120 * 60_000L))
        // Never suggests <= used.
        listOf(0L, 5L, 25L, 60L, 200L).forEach { mins ->
            val suggested = suggestLimitMinutes(mins * 60_000L)
            assert(suggested * 60_000L > mins * 60_000L) { "suggested $suggested <= used $mins" }
        }
    }

    @Test
    fun minutes_validation() {
        assertEquals(25, validateFocusMinutes(25))
        assertEquals(1, validateFocusMinutes(1))
        assertEquals(480, validateFocusMinutes(480))
        assertNull(validateFocusMinutes(0))
        assertNull(validateFocusMinutes(-5))
        assertNull(validateFocusMinutes(481))
    }

    @Test
    fun package_usage_sums_buckets_not_first() {
        val entries = listOf("a" to 10L, "a" to 20L, "b" to 5L)
        assertEquals(30L, sumPackageUsage(entries, "a"))
        assertEquals(5L, sumPackageUsage(entries, "b"))
        assertEquals(0L, sumPackageUsage(entries, "missing"))
    }

    @Test
    fun active_limits_filters_disabled_and_zero() {
        val limits = listOf(
            AppLimit("com.a", 60_000L, isEnabled = true),
            AppLimit("com.b", 120_000L, isEnabled = false),
            AppLimit("com.c", 0L, isEnabled = true),
        )
        val active = activeLimitsMap(limits)
        assertEquals(mapOf("com.a" to 60_000L), active)
    }

    @Test
    fun blocked_decision_respects_snooze_and_grace() {
        assertFalse(
            isPackageBlockedNow(
                isFocusSessionActive = true,
                isDistraction = true,
                usageTodayMs = 10_000L,
                activeLimitMs = 5_000L,
                isInGrace = false,
                isSnoozed = true,
                isGlobalSnoozeActive = false,
            )
        )
        assertFalse(
            isPackageBlockedNow(
                isFocusSessionActive = true,
                isDistraction = true,
                usageTodayMs = 10_000L,
                activeLimitMs = 5_000L,
                isInGrace = false,
                isSnoozed = false,
                isGlobalSnoozeActive = true,
            )
        )
        assertFalse(
            isPackageBlockedNow(
                isFocusSessionActive = false,
                isDistraction = true,
                usageTodayMs = 10_000L,
                activeLimitMs = 5_000L,
                isInGrace = true,
                isSnoozed = false,
                isGlobalSnoozeActive = false,
            )
        )
        assertTrue(
            isPackageBlockedNow(
                isFocusSessionActive = false,
                isDistraction = false,
                usageTodayMs = 5_000L,
                activeLimitMs = 5_000L,
                isInGrace = false,
                isSnoozed = false,
                isGlobalSnoozeActive = false,
            )
        )
        assertFalse(
            isPackageBlockedNow(
                isFocusSessionActive = false,
                isDistraction = false,
                usageTodayMs = 4_999L,
                activeLimitMs = 5_000L,
                isInGrace = false,
                isSnoozed = false,
                isGlobalSnoozeActive = false,
            )
        )
    }

    @Test
    fun enforcement_state_snooze_and_epoch_work() {
        FocusEnforcementState.clearAll()
        val now = 100_000L
        val e1 = FocusEnforcementState.snoozePackage("com.test.app", durationMs = 60_000L, nowMs = now)
        assertTrue(FocusEnforcementState.isSnoozed("com.test.app", nowMs = now + 30_000L))
        assertFalse(FocusEnforcementState.isSnoozed("com.test.app", nowMs = now + 61_000L))
        val e2 = FocusEnforcementState.markDismissed("com.other.app", nowMs = now)
        assertTrue(e2 > e1)
        assertTrue(FocusEnforcementState.isInGrace("com.other.app", nowMs = now + 5_000L))
        assertFalse(FocusEnforcementState.isInGrace("com.other.app", nowMs = now + 9_000L))
        FocusEnforcementState.clearAll()
    }

    @Test
    fun week_summary_computes_real_metrics_and_null_delta_when_empty() {
        val emptyPrev = computeWeekSummary(listOf(60L, 120L, 0L), previousWeekTotalMs = 0L)
        assertEquals(180L, emptyPrev.totalMs)
        assertEquals(90L, emptyPrev.dailyAvgMs)
        assertEquals(1, emptyPrev.peakDayIndex)
        assertNull(emptyPrev.deltaPercent)

        val decreased = computeWeekSummary(listOf(50L, 50L), previousWeekTotalMs = 200L)
        assertEquals(-50, decreased.deltaPercent)

        val increased = computeWeekSummary(listOf(150L, 150L), previousWeekTotalMs = 200L)
        assertEquals(50, increased.deltaPercent)
    }

    @Test
    fun focus_streak_skips_empty_today_and_stops_on_distraction_day() {
        val days = listOf(
            100L to 20L,  // focus
            20L to 100L,  // distraction
            60L to 40L,   // focus
            50L to 50L,   // focus (>=)
            0L to 0L,     // today empty -> skip
        )
        assertEquals(2, computeFocusStreakDays(days))
    }
}
