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

package com.frerox.toolz.service

import org.junit.Assert.*
import org.junit.Test

/**
 * Pins the *current* StrictEngine contract:
 * - a recent GPS fix is mandatory (the service calls [StrictEngine.setGpsReady]),
 * - two clean peaks must confirm before tracking starts,
 * - intervals outside 280..1100ms are filtered as shakes/slow tilts,
 * - external suspension (vehicle / driving speed) suppresses everything,
 * - a quiet sample after the idle timeout drops back to IDLE.
 */
class StrictEngineTest {

    private val rest = floatArrayOf(0f, 0f, 9.8f)
    private val spike = floatArrayOf(0f, 0f, 15f)
    private val settle = floatArrayOf(0f, 0f, 5f)

    /** Emits one clean vertical step at [timeMs]; the confirmed peak lands at +40ms. */
    private fun StrictEngine.step(timeMs: Long) {
        processAccelerometer(rest, timeMs)
        processAccelerometer(spike, timeMs + 20)
        processAccelerometer(settle, timeMs + 40)
    }

    @Test
    fun `no GPS fix holds the engine in SEARCHING and emits nothing`() {
        var emitted = 0
        val engine = StrictEngine(onStepEmitted = { emitted += it })

        engine.step(1_000_000L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)

        engine.step(1_000_500L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)
    }

    @Test
    fun `two clean peaks after a GPS fix confirm and start tracking`() {
        var emitted = 0
        val engine = StrictEngine(onStepEmitted = { emitted += it })
        engine.setGpsReady(true)

        engine.step(1_000_000L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)

        engine.step(1_000_500L)
        assertEquals(EngineState.TRACKING, engine.state)
        assertEquals("both buffered steps are emitted once tracking confirms", 2, emitted)

        engine.step(1_001_000L)
        assertEquals(EngineState.TRACKING, engine.state)
        assertEquals(3, emitted)
    }

    @Test
    fun `too-fast peaks are rejected without emitting`() {
        var emitted = 0
        val engine = StrictEngine(onStepEmitted = { emitted += it })
        engine.setGpsReady(true)

        engine.step(1_000_000L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)

        // 200ms < MIN_STEP_DELAY_MS (280ms): treated as a shake, not a step.
        engine.step(1_000_200L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)
    }

    @Test
    fun `too-slow peaks are rejected without emitting`() {
        var emitted = 0
        val engine = StrictEngine(onStepEmitted = { emitted += it })
        engine.setGpsReady(true)

        engine.step(1_000_000L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)

        // 1200ms > MAX_STEP_DELAY_MS (1100ms): too slow to be a walking step.
        engine.step(1_001_200L)
        assertEquals(EngineState.SEARCHING, engine.state)
        assertEquals(0, emitted)
    }

    @Test
    fun `tracking survives invalid peaks until the idle timeout`() {
        var emitted = 0
        val engine = StrictEngine(onStepEmitted = { emitted += it })
        engine.setGpsReady(true)

        engine.step(1_000_000L)
        engine.step(1_000_500L)
        assertEquals(EngineState.TRACKING, engine.state)
        assertEquals(2, emitted)

        // An invalid (too slow) peak keeps the confirmed gait alive.
        engine.step(1_001_700L)
        assertEquals(EngineState.TRACKING, engine.state)
        assertEquals(2, emitted)

        // A quiet sample after IDLE_TIMEOUT_MS (1800ms) drops back to IDLE.
        engine.processAccelerometer(rest, 1_001_700L + 40 + 1_900L)
        assertEquals(EngineState.IDLE, engine.state)
        assertEquals(2, emitted)
    }

    @Test
    fun `external suspension suppresses steps until resumed`() {
        var emitted = 0
        val engine = StrictEngine(onStepEmitted = { emitted += it })
        engine.setGpsReady(true)

        engine.forceSuspend(true)
        assertEquals(EngineState.SUSPENDED, engine.state)

        engine.step(1_000_000L)
        engine.step(1_000_500L)
        assertEquals(EngineState.SUSPENDED, engine.state)
        assertEquals(0, emitted)

        engine.forceSuspend(false)
        assertEquals(EngineState.IDLE, engine.state)

        engine.step(1_001_000L)
        engine.step(1_001_500L)
        assertEquals(EngineState.TRACKING, engine.state)
        assertEquals(2, emitted)
    }

    @Test
    fun `global idle timeout resets a searching engine`() {
        val engine = StrictEngine(onStepEmitted = {})
        engine.setGpsReady(true)

        engine.step(1_000_000L)
        assertEquals(EngineState.SEARCHING, engine.state)

        engine.processAccelerometer(rest, 1_000_040L + 1_900L)
        assertEquals(EngineState.IDLE, engine.state)
    }
}
