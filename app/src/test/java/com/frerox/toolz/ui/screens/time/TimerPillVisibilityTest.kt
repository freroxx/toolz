/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can distributed under the terms of the GNU General Public License as published by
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

package com.frerox.toolz.ui.screens.time

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerPillVisibilityTest {

    @Test
    fun `zero timer never shows pill`() {
        assertFalse(TimerState(remainingTime = 0L, initialTime = 0L).isPillVisible)
    }

    @Test
    fun `staged but never started timer does not show pill`() {
        val staged = TimerState(
            remainingTime = 300_000L,
            initialTime = 300_000L,
            isStarted = true,
            isPaused = true,
            hasRun = false,
        )
        assertFalse(staged.isPillVisible)
    }

    @Test
    fun `running ringing and paused-after-run timers show pill`() {
        assertTrue(
            TimerState(remainingTime = 300_000L, initialTime = 300_000L, isRunning = true, hasRun = true)
                .isPillVisible,
        )
        assertTrue(
            TimerState(remainingTime = 0L, isRinging = true, hasRun = true).isPillVisible,
        )
        assertTrue(
            TimerState(remainingTime = 120_000L, initialTime = 300_000L, isPaused = true, hasRun = true)
                .isPillVisible,
        )
        // Session restored mid-countdown before hasRun is restored.
        assertTrue(
            TimerState(remainingTime = 120_000L, initialTime = 300_000L, isPaused = true, hasRun = false)
                .isPillVisible,
        )
    }
}
