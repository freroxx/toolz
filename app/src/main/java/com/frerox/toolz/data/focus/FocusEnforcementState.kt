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

package com.frerox.toolz.data.focus

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared process-wide enforcement coordination between [FocusFlowAccessibilityService],
 * [com.frerox.toolz.ui.screens.focus.FocusLockActivity], notification action receivers,
 * and [com.frerox.toolz.ui.screens.focus.FocusFlowViewModel].
 */
object FocusEnforcementState {
    const val DEFAULT_GRACE_PERIOD_MS = 8_000L
    const val DEFAULT_SNOOZE_DURATION_MS = 5 * 60_000L

    /** Monotonic counter incremented on every user-initiated dismiss, snooze, or stop. */
    val dismissEpoch = AtomicLong(0L)

    private val dismissedAtMs = ConcurrentHashMap<String, Long>()
    private val snoozedUntilMs = ConcurrentHashMap<String, Long>()

    @Volatile
    private var globalSnoozeUntilMs: Long = 0L

    private val _snoozeSnapshot = MutableStateFlow<Map<String, Long>>(emptyMap())
    val snoozeSnapshot: StateFlow<Map<String, Long>> = _snoozeSnapshot.asStateFlow()

    private val _globalSnoozeUntil = MutableStateFlow(0L)
    val globalSnoozeUntil: StateFlow<Long> = _globalSnoozeUntil.asStateFlow()

    @Volatile
    var currentLockedPackage: String? = null

    @Volatile
    var currentLockIsSession: Boolean = false

    @Volatile
    var isFocusSessionActive: Boolean = false

    @Volatile
    var isLockActivityVisible: Boolean = false

    @Volatile
    var isAccessibilityServiceConnected: Boolean = false
        private set

    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    fun setAccessibilityConnected(connected: Boolean) {
        isAccessibilityServiceConnected = connected
        _accessibilityConnected.value = connected
    }

    fun setSessionActive(active: Boolean) {
        isFocusSessionActive = active
        if (!active) {
            currentLockIsSession = false
            dismissEpoch.incrementAndGet()
        }
    }

    fun markDismissed(packageName: String, nowMs: Long = System.currentTimeMillis()): Long {
        dismissedAtMs[packageName] = nowMs
        if (currentLockedPackage == packageName) {
            currentLockedPackage = null
            currentLockIsSession = false
        }
        return dismissEpoch.incrementAndGet()
    }

    fun bumpEpoch(): Long = dismissEpoch.incrementAndGet()

    fun isInGrace(
        packageName: String,
        nowMs: Long = System.currentTimeMillis(),
        gracePeriodMs: Long = DEFAULT_GRACE_PERIOD_MS,
    ): Boolean {
        val last = dismissedAtMs[packageName] ?: return false
        val elapsed = nowMs - last
        if (elapsed >= gracePeriodMs) {
            dismissedAtMs.remove(packageName, last)
            return false
        }
        return elapsed >= 0L
    }

    fun snoozePackage(
        packageName: String,
        durationMs: Long = DEFAULT_SNOOZE_DURATION_MS,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val until = nowMs + durationMs.coerceAtLeast(1_000L)
        snoozedUntilMs[packageName] = until
        dismissedAtMs[packageName] = nowMs
        if (currentLockedPackage == packageName) {
            currentLockedPackage = null
            currentLockIsSession = false
        }
        publishSnoozes(nowMs)
        return dismissEpoch.incrementAndGet()
    }

    fun clearSnooze(packageName: String, nowMs: Long = System.currentTimeMillis()) {
        snoozedUntilMs.remove(packageName)
        publishSnoozes(nowMs)
    }

    fun snoozeAll(
        durationMs: Long = DEFAULT_SNOOZE_DURATION_MS,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val until = nowMs + durationMs.coerceAtLeast(1_000L)
        globalSnoozeUntilMs = until
        _globalSnoozeUntil.value = until
        currentLockedPackage = null
        currentLockIsSession = false
        return dismissEpoch.incrementAndGet()
    }

    fun clearGlobalSnooze() {
        globalSnoozeUntilMs = 0L
        _globalSnoozeUntil.value = 0L
    }

    fun isGloballySnoozed(nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = globalSnoozeUntilMs
        if (until <= 0L) return false
        if (nowMs >= until) {
            globalSnoozeUntilMs = 0L
            _globalSnoozeUntil.value = 0L
            return false
        }
        return true
    }

    fun isSnoozed(packageName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isGloballySnoozed(nowMs)) return true
        val until = snoozedUntilMs[packageName] ?: return false
        if (nowMs >= until) {
            snoozedUntilMs.remove(packageName, until)
            publishSnoozes(nowMs)
            return false
        }
        return true
    }

    fun getSnoozeRemainingMs(packageName: String, nowMs: Long = System.currentTimeMillis()): Long {
        val pkgRemaining = ((snoozedUntilMs[packageName] ?: 0L) - nowMs).coerceAtLeast(0L)
        val globalRemaining = (globalSnoozeUntilMs - nowMs).coerceAtLeast(0L)
        return maxOf(pkgRemaining, globalRemaining)
    }

    fun clearAll() {
        dismissedAtMs.clear()
        snoozedUntilMs.clear()
        globalSnoozeUntilMs = 0L
        _globalSnoozeUntil.value = 0L
        _snoozeSnapshot.value = emptyMap()
        currentLockedPackage = null
        currentLockIsSession = false
        isFocusSessionActive = false
        isLockActivityVisible = false
        dismissEpoch.incrementAndGet()
    }

    private fun publishSnoozes(nowMs: Long) {
        val active = snoozedUntilMs.filterValues { it > nowMs }
        _snoozeSnapshot.value = active
    }
}
