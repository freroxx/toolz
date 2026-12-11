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

import com.frerox.toolz.data.developer.DevToolId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Executor tests avoid constructing the executor (it needs a Context, DAOs,
 * a torch repository and six concrete ViewModels); the sandbox gate and the
 * pomodoro/music receipt mappings are pure functions and are tested here.
 */
class ToolActionExecutorTest {

    private fun template(id: String): ToolActionTemplate =
        checkNotNull(ToolActionRegistry.findById(id)) { "missing template $id" }

    // ── Sandbox gate ────────────────────────────────────────────────────

    @Test
    fun `sandbox gate blocks silent templates for sandboxed tools only`() {
        val timer = template("timer_start_preset")
        assertTrue(sandboxBlocked(timer, "timer", setOf(DevToolId.TIMERS)))
        assertFalse(sandboxBlocked(timer, "timer", emptySet()))
        assertFalse(sandboxBlocked(timer, "timer", setOf(DevToolId.MUSIC)))
        // Flashlight/most-played are the classic bypass branches (hardware
        // torch and the real music library, no ViewModel involved).
        assertTrue(sandboxBlocked(template("flashlight_toggle"), "flashlight", setOf(DevToolId.SYSTEM)))
        assertTrue(
            sandboxBlocked(
                template("music_most_played"), "music_player?tab=0", setOf(DevToolId.MUSIC),
            ),
        )
    }

    @Test
    fun `sandbox gate covers side-effecting open-only templates but not pure navigation`() {
        // notepad_new is flagged open-only (it also navigates) yet inserts
        // into the real notes DB; recorder_start starts the real mic.
        assertTrue(sandboxBlocked(template("notepad_new"), "notepad", setOf(DevToolId.TASKS)))
        assertTrue(
            sandboxBlocked(template("recorder_start"), "voice_recorder", setOf(DevToolId.RECORDER)),
        )
        // Pure navigation templates must stay openable in the sandbox.
        assertFalse(sandboxBlocked(template("todo_open"), "todo", setOf(DevToolId.TASKS)))
        assertFalse(sandboxBlocked(template("calc_open"), "calculator", DevToolId.entries.toSet()))
    }

    @Test
    fun `sandbox gate ignores unknown templates, null routes and unmapped routes`() {
        assertFalse(sandboxBlocked(null, "timer", setOf(DevToolId.TIMERS)))
        assertFalse(sandboxBlocked(template("timer_start_preset"), null, setOf(DevToolId.TIMERS)))
        assertFalse(
            sandboxBlocked(template("passgen_copy"), "password_generator", DevToolId.entries.toSet()),
        )
    }

    @Test
    fun `sandbox blocked result navigates without claiming success`() {
        val result = sandboxBlockedResult("Demo mode: open Timer to preview", "timer")
        assertFalse(result.success)
        assertEquals(ActionReceiptKind.SandboxBlocked, result.receiptKind)
        assertEquals("timer", result.navigateRoute)
        assertEquals("Demo mode: open Timer to preview", result.feedbackMessage)

        val fallback = sandboxBlockedResult("Demo mode: open this tool to preview", "timer")
        assertEquals("Demo mode: open this tool to preview", fallback.feedbackMessage)
    }

    // ── Receipt defaults ────────────────────────────────────────────────

    @Test
    fun `receipt kind defaults from success and can be overridden`() {
        assertEquals(
            ActionReceiptKind.RanSilent,
            ActionExecutionResult(success = true, feedbackMessage = "ran").receiptKind,
        )
        assertEquals(
            ActionReceiptKind.Failed,
            ActionExecutionResult(success = false, feedbackMessage = "nope").receiptKind,
        )
        assertEquals(
            ActionReceiptKind.OpenedTool,
            ActionExecutionResult(
                success = true, feedbackMessage = "Opened X",
                receiptKind = ActionReceiptKind.OpenedTool,
            ).receiptKind,
        )
    }

    // ── Pomodoro already-running ────────────────────────────────────────

    @Test
    fun `pomodoro already running is not a successful run`() {
        val result = pomodoroStartResult(
            viewModelPresent = true, alreadyRunning = true,
            openToolAfterRun = false, route = "pomodoro",
            openMessage = "Open Pomodoro to run this action",
            alreadyRunningMessage = "Pomodoro already running",
            startedMessage = "Pomodoro started",
        )
        assertFalse(result.success)
        assertEquals(ActionReceiptKind.AlreadyRunning, result.receiptKind)
        assertEquals("Pomodoro already running", result.feedbackMessage)
        assertEquals(null, result.navigateRoute)
    }

    @Test
    fun `pomodoro already running still honours open-after-run navigation`() {
        val result = pomodoroStartResult(
            viewModelPresent = true, alreadyRunning = true,
            openToolAfterRun = true, route = "pomodoro",
            openMessage = "Open Pomodoro to run this action",
            alreadyRunningMessage = "Pomodoro already running",
            startedMessage = "Pomodoro started",
        )
        assertFalse(result.success)
        assertEquals(ActionReceiptKind.AlreadyRunning, result.receiptKind)
        assertEquals("pomodoro", result.navigateRoute)
    }

    @Test
    fun `pomodoro start and missing-viewmodel mappings`() {
        val started = pomodoroStartResult(
            viewModelPresent = true, alreadyRunning = false,
            openToolAfterRun = false, route = "pomodoro",
            openMessage = "Open Pomodoro to run this action",
            alreadyRunningMessage = "Pomodoro already running",
            startedMessage = "Pomodoro started",
        )
        assertTrue(started.success)
        assertEquals(ActionReceiptKind.RanSilent, started.receiptKind)
        assertEquals("Pomodoro started", started.feedbackMessage)
        assertEquals(null, started.navigateRoute)

        val missing = pomodoroStartResult(
            viewModelPresent = false, alreadyRunning = false,
            openToolAfterRun = false, route = "pomodoro",
            openMessage = "Open Pomodoro to run this action",
            alreadyRunningMessage = "Pomodoro already running",
            startedMessage = "Pomodoro started",
        )
        assertFalse(missing.success)
        assertEquals(ActionReceiptKind.Failed, missing.receiptKind)
        assertEquals("Open Pomodoro to run this action", missing.feedbackMessage)
        assertEquals("pomodoro", missing.navigateRoute)
    }

    // ── Music most-played honesty ───────────────────────────────────────

    @Test
    fun `music feedback only claims most played with listen history`() {
        assertEquals(
            "Playing most played Song",
            musicMostPlayedFeedback(
                hasListenHistory = true,
                mostPlayedMessage = "Playing most played Song",
                playingMessage = "Playing Song",
            ),
        )
        assertEquals(
            "Playing Song",
            musicMostPlayedFeedback(
                hasListenHistory = false,
                mostPlayedMessage = "Playing most played Song",
                playingMessage = "Playing Song",
            ),
        )
    }

    // ── Phase 2 timer gate ──────────────────────────────────────────────

    @Test
    fun `timer gate requires something staged or live`() {
        assertTrue(timerNothingToToggle(false, false, 0L, 0, 0, 0))
        assertFalse(timerNothingToToggle(true, false, 0L, 0, 0, 0))
        assertFalse(timerNothingToToggle(false, true, 0L, 0, 0, 0))
        assertFalse(timerNothingToToggle(false, false, 1L, 0, 0, 0))
        assertFalse(timerNothingToToggle(false, false, 0L, 1, 0, 0))
        assertFalse(timerNothingToToggle(false, false, 0L, 0, 5, 0))
        assertFalse(timerNothingToToggle(false, false, 0L, 0, 0, 30))
    }

    @Test
    fun `pomodoro cancel gate needs a live or partly elapsed session`() {
        assertTrue(pomodoroCancellable(isRunning = true, remainingTime = 100L, totalTime = 100L))
        assertTrue(pomodoroCancellable(isRunning = false, remainingTime = 99L, totalTime = 100L))
        assertFalse(pomodoroCancellable(isRunning = false, remainingTime = 100L, totalTime = 100L))
        assertFalse(pomodoroCancellable(isRunning = false, remainingTime = 0L, totalTime = 0L))
    }

    @Test
    fun `music next gate mirrors transport tail logic`() {
        assertFalse(musicNextReady(queueEmpty = true, hasNext = false, isShuffleOn = true, isRepeatAll = true))
        assertFalse(musicNextReady(queueEmpty = false, hasNext = false, isShuffleOn = false, isRepeatAll = false))
        assertTrue(musicNextReady(queueEmpty = false, hasNext = true, isShuffleOn = false, isRepeatAll = false))
        assertTrue(musicNextReady(queueEmpty = false, hasNext = false, isShuffleOn = true, isRepeatAll = false))
        assertTrue(musicNextReady(queueEmpty = false, hasNext = false, isShuffleOn = false, isRepeatAll = true))
    }

    @Test
    fun `sandbox gate covers new silent side-effect templates but not route-only ones`() {
        assertTrue(sandboxBlocked(template("todo_add"), "todo", setOf(DevToolId.TASKS)))
        assertTrue(sandboxBlocked(template("calendar_add_event"), "calendar", setOf(DevToolId.TASKS)))
        assertTrue(sandboxBlocked(template("qr_generate_save"), "qr_generator", setOf(DevToolId.QR)))
        assertTrue(sandboxBlocked(template("clipboard_copy_text"), "clipboard", setOf(DevToolId.CLIPBOARD)))
        assertTrue(sandboxBlocked(template("crypto_sha256"), "smart_encrypter", setOf(DevToolId.FILES)))
        assertTrue(sandboxBlocked(template("recorder_stop"), "voice_recorder", setOf(DevToolId.RECORDER)))
        // Route-only templates only navigate: never sandbox-blocked.
        assertFalse(sandboxBlocked(template("search_query"), "search", DevToolId.entries.toSet()))
        assertFalse(sandboxBlocked(template("downloader_url"), "media_downloader", DevToolId.entries.toSet()))
    }
}
