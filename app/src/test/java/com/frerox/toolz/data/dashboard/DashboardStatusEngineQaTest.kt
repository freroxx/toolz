package com.frerox.toolz.data.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardStatusEngineQaTest {

    private fun ready(
        userName: String = "Alex",
        hourOfDay: Int = 9,
        nowMs: Long = 1_700_000_000_000L,
    ) = StatusEvidenceContext(
        userName = userName,
        hourOfDay = hourOfDay,
        nowMs = nowMs,
        // Authorized privileged backend keeps the pool free of the setup warning.
        shizukuInstalled = true,
        shizukuRunning = true,
        shizukuAuthorized = true,
    )

    private fun ids(ctx: StatusEvidenceContext): List<String> =
        DashboardStatusEngine.candidates(ctx).map { it.id }

    @Test
    fun `greeting boundaries follow the documented day parts`() {
        assertEquals("Late night", DashboardStatusEngine.greetingForHour(0))
        assertEquals("Late night", DashboardStatusEngine.greetingForHour(4))
        assertEquals("Good morning", DashboardStatusEngine.greetingForHour(5))
        assertEquals("Good morning", DashboardStatusEngine.greetingForHour(11))
        assertEquals("Good afternoon", DashboardStatusEngine.greetingForHour(12))
        assertEquals("Good afternoon", DashboardStatusEngine.greetingForHour(16))
        assertEquals("Good evening", DashboardStatusEngine.greetingForHour(17))
        assertEquals("Good evening", DashboardStatusEngine.greetingForHour(20))
        assertEquals("Good night", DashboardStatusEngine.greetingForHour(21))
        assertEquals("Good night", DashboardStatusEngine.greetingForHour(23))
        assertEquals("Good night", DashboardStatusEngine.greetingForHour(24))
        assertEquals("Good night", DashboardStatusEngine.greetingForHour(-1))
    }

    @Test
    fun `greeting icon is sun between 6 and 16 inclusive`() {
        fun iconAt(hour: Int): StatusIconKey =
            DashboardStatusEngine.candidates(ready(hourOfDay = hour))
                .single { it.id == "greeting_primary" }.icon

        assertEquals(StatusIconKey.MOON, iconAt(5))
        assertEquals(StatusIconKey.SUN, iconAt(6))
        assertEquals(StatusIconKey.SUN, iconAt(16))
        assertEquals(StatusIconKey.MOON, iconAt(17))
    }

    @Test
    fun `blank user name falls back to welcome back and greeting is always present`() {
        val blank = DashboardStatusEngine.candidates(ready(userName = "   "))
        assertEquals("Welcome back", blank.single { it.id == "greeting_primary" }.headline)
        assertTrue(blank.any { it.id == "greeting_primary" })

        val ringing = DashboardStatusEngine.candidates(ready().copy(isTimerRinging = true))
        assertTrue(ringing.any { it.id == "greeting_primary" })
        assertTrue(ringing.any { it.id == "timer_ringing" })
    }

    @Test
    fun `low battery urgent only fires discharged between 1 and 15 percent`() {
        assertFalse(ids(ready().copy(batteryLevel = 0)).contains("battery_low"))
        assertTrue(ids(ready().copy(batteryLevel = 1)).contains("battery_low"))
        assertTrue(ids(ready().copy(batteryLevel = 15)).contains("battery_low"))
        assertFalse(ids(ready().copy(batteryLevel = 16)).contains("battery_low"))
        assertFalse(
            ids(ready().copy(batteryLevel = 8, isBatteryCharging = true)).contains("battery_low"),
        )
    }

    @Test
    fun `storage urgent fires at 92 percent used`() {
        assertFalse(ids(ready().copy(storageUsedPct = 0.919f)).contains("storage_critical"))
        assertTrue(ids(ready().copy(storageUsedPct = 0.92f)).contains("storage_critical"))
    }

    @Test
    fun `activity candidates need positive remaining time`() {
        assertFalse(ids(ready().copy(isTimerRunning = true, timerRemainingMs = 0L)).contains("timer_running"))
        assertTrue(ids(ready().copy(isTimerRunning = true, timerRemainingMs = 1L)).contains("timer_running"))
        assertFalse(ids(ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 0L)).contains("pomodoro"))
        assertTrue(ids(ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 1L)).contains("pomodoro"))
    }

    @Test
    fun `music candidate needs a non-blank title`() {
        assertFalse(ids(ready().copy(isMusicPlaying = true, musicTitle = null)).contains("music_playing"))
        assertFalse(ids(ready().copy(isMusicPlaying = true, musicTitle = "  ")).contains("music_playing"))
        assertFalse(ids(ready().copy(isMusicPlaying = false, musicTitle = "Track")).contains("music_playing"))
        val playing = DashboardStatusEngine.candidates(
            ready().copy(isMusicPlaying = true, musicTitle = "Track"),
        )
        assertEquals("Now playing", playing.single { it.id == "music_playing" }.eyebrow)
    }

    @Test
    fun `activity tier keeps only the heaviest candidate`() {
        val recording = ready().copy(
            isRecording = true,
            isMusicPlaying = true,
            musicTitle = "Track",
            isPomodoroRunning = true,
            pomodoroRemainingMs = 60_000L,
        )
        val fromRecording = DashboardStatusEngine.candidates(recording)
            .filter { it.tier == StatusTier.ACTIVITY }
        assertEquals(listOf("recording"), fromRecording.map { it.id })

        val pomodoroVsMusic = ready().copy(
            isMusicPlaying = true,
            musicTitle = "Track",
            isPomodoroRunning = true,
            pomodoroRemainingMs = 60_000L,
        )
        val tied = DashboardStatusEngine.candidates(pomodoroVsMusic)
            .filter { it.tier == StatusTier.ACTIVITY }
        assertEquals(listOf("pomodoro"), tied.map { it.id })
    }

    @Test
    fun `live clock headlines format as minutes and seconds`() {
        val timer = DashboardStatusEngine.candidates(
            ready().copy(isTimerRunning = true, timerRemainingMs = 65_000L),
        ).single { it.id == "timer_running" }
        assertEquals("1:05 remaining", timer.headline)

        val stopwatch = DashboardStatusEngine.candidates(
            ready().copy(isStopwatchRunning = true, stopwatchElapsedMs = 0L),
        ).single { it.id == "stopwatch" }
        assertEquals("0:00 elapsed", stopwatch.headline)

        val pomodoro = DashboardStatusEngine.candidates(
            ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 600_000L),
        ).single { it.id == "pomodoro" }
        assertEquals("10:00 left", pomodoro.headline)
        assertEquals("Pomodoro", pomodoro.eyebrow)
    }

    @Test
    fun `pomodoro phase is used when present and stays neutral when absent`() {
        val onBreak = DashboardStatusEngine.candidates(
            ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 60_000L, pomodoroPhase = "Break"),
        ).single { it.id == "pomodoro" }
        assertEquals("Break", onBreak.eyebrow)

        val blank = DashboardStatusEngine.candidates(
            ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 60_000L, pomodoroPhase = "  "),
        ).single { it.id == "pomodoro" }
        assertEquals("Pomodoro", blank.eyebrow)
    }

    @Test
    fun `ambient counts use singular and plural wording`() {
        val one = DashboardStatusEngine.candidates(
            ready().copy(dueTasksCount = 1, unreadNewsCount = 1),
        )
        assertEquals("1 task ready today", one.single { it.id == "due_tasks" }.headline)
        assertEquals("1 unread story", one.single { it.id == "unread_news" }.headline)

        val many = DashboardStatusEngine.candidates(
            ready().copy(dueTasksCount = 2, unreadNewsCount = 7),
        )
        assertEquals("2 tasks ready today", many.single { it.id == "due_tasks" }.headline)
        assertEquals("7 unread stories", many.single { it.id == "unread_news" }.headline)

        assertFalse(ids(ready()).contains("due_tasks"))
        assertFalse(ids(ready()).contains("unread_news"))
    }

    @Test
    fun `steps candidate fires at 1000 steps`() {
        assertFalse(ids(ready().copy(stepsToday = 999)).contains("steps_today"))
        val at = DashboardStatusEngine.candidates(ready().copy(stepsToday = 1000))
        assertEquals("1000 steps today", at.single { it.id == "steps_today" }.headline)
    }

    @Test
    fun `charging headline clamps battery into percent range`() {
        val candidate = DashboardStatusEngine.candidates(
            ready().copy(isBatteryCharging = true, batteryLevel = 140),
        ).single { it.id == "battery_charging" }
        assertEquals("Battery at 100%", candidate.headline)
    }

    @Test
    fun `offline eyebrow distinguishes manual offline mode`() {
        val manual = DashboardStatusEngine.candidates(
            ready().copy(isOffline = true, manualOffline = true),
        ).single { it.id == "offline" }
        assertEquals("Offline mode", manual.eyebrow)

        val auto = DashboardStatusEngine.candidates(
            ready().copy(isOffline = true, manualOffline = false),
        ).single { it.id == "offline" }
        assertEquals("No connection", auto.eyebrow)
    }

    @Test
    fun `sui installed but not running gets its own setup headline`() {
        val ctx = StatusEvidenceContext(userName = "Alex", isSui = true)
        assertEquals(
            "Sui is installed, not running",
            DashboardStatusEngine.privilegedSetupCandidate(ctx)?.headline,
        )
    }

    @Test
    fun `state signature buckets battery by five and tracks included evidence`() {
        val base = ready()
        assertEquals(base.stateSignature(), base.copy(batteryLevel = 102).stateSignature())
        assertNotEquals(base.stateSignature(), base.copy(batteryLevel = 105).stateSignature())
        assertNotEquals(base.stateSignature(), base.copy(musicTitle = "Track").stateSignature())
        assertNotEquals(base.stateSignature(), base.copy(unreadNewsCount = 1).stateSignature())
        assertNotEquals(base.stateSignature(), base.copy(isOffline = true).stateSignature())
    }

    @Test
    fun `pick cycles candidates deterministically with rotation step`() {
        val ctx = ready().copy(dueTasksCount = 2)
        val step0 = DashboardStatusEngine.pick(ctx, rotationStep = 0)
        val step1 = DashboardStatusEngine.pick(ctx, rotationStep = 1)
        assertNotEquals(step0, step1)
        assertEquals(step0, DashboardStatusEngine.pick(ctx, rotationStep = 2))
        assertEquals(step1, DashboardStatusEngine.pick(ctx, rotationStep = 3))
        assertEquals(step0, DashboardStatusEngine.pick(ctx, rotationStep = 0))
    }

    @Test
    fun `pick keeps urgent on even steps and cycles the rest on odd steps`() {
        val ctx = ready().copy(isTimerRinging = true, dueTasksCount = 1)
        assertEquals("timer_ringing", DashboardStatusEngine.pick(ctx, rotationStep = 0).id)
        assertEquals("timer_ringing", DashboardStatusEngine.pick(ctx, rotationStep = 2).id)
        val odd1 = DashboardStatusEngine.pick(ctx, rotationStep = 1)
        val odd3 = DashboardStatusEngine.pick(ctx, rotationStep = 3)
        assertNotEquals("timer_ringing", odd1.id)
        assertNotEquals("timer_ringing", odd3.id)
        assertNotEquals(odd1, odd3)
    }

    @Test
    fun `pick treats negative rotation steps as zero`() {
        val ctx = ready().copy(dueTasksCount = 2)
        assertEquals(
            DashboardStatusEngine.pick(ctx, rotationStep = 0),
            DashboardStatusEngine.pick(ctx, rotationStep = -5),
        )
    }
}
