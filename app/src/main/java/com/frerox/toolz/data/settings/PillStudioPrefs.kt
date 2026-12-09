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

package com.frerox.toolz.data.settings

/**
 * Stable ids for Universal Pill pages. Persisted as a CSV priority list so the
 * Pill Studio can reorder pages without coupling the data layer to UI types.
 */
object PillPageId {
    const val MUSIC = "music"
    const val TIMER = "timer"
    const val STOPWATCH = "stopwatch"
    const val POMODORO = "pomodoro"
    const val RECORDER = "recorder"
    const val TODO = "todo"
    const val STEPS = "steps"
    const val CAFFEINATE = "caffeinate"
    const val FLASHLIGHT = "flashlight"
    const val BATTERY = "battery"
    const val DOWNLOADS = "downloads"
    const val ACTIONS = "actions"
    const val FOCUS = "focus"

    /** Max custom actions pinned to the pill; each pin is one pager page. */
    const val MAX_PINNED_ACTIONS = 6

    /** Sensible default priority: live + next task first, ambient last. */
    val DEFAULT_ORDER = listOf(
        MUSIC,
        TIMER,
        STOPWATCH,
        POMODORO,
        RECORDER,
        TODO,
        STEPS,
        CAFFEINATE,
        FLASHLIGHT,
        BATTERY,
        DOWNLOADS,
        ACTIONS,
        FOCUS,
    )

    val ALL = DEFAULT_ORDER.toSet()

    /**
     * Parses a persisted CSV priority list, drops unknown/duplicate ids, and
     * appends any missing ids so upgrades never lose a page.
     */
    fun sanitizeOrder(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return DEFAULT_ORDER
        val parsed = raw.split(',')
            .map { it.trim() }
            .filter { it in ALL }
            .distinct()
        return parsed + DEFAULT_ORDER.filter { it !in parsed }
    }

    fun encode(order: List<String>): String =
        order.map { it.trim() }.filter { it in ALL }.distinct().joinToString(",")
}
