package com.frerox.toolz.data.dashboard

import com.frerox.toolz.R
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
        assertEquals(StatusText.of(R.string.st_StatusHero_GreetingLateNight), DashboardStatusEngine.greetingForHour(0))
        assertEquals(StatusText.of(R.string.st_StatusHero_GreetingLateNight), DashboardStatusEngine.greetingForHour(4))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_morning), DashboardStatusEngine.greetingForHour(5))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_morning), DashboardStatusEngine.greetingForHour(11))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_afternoon), DashboardStatusEngine.greetingForHour(12))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_afternoon), DashboardStatusEngine.greetingForHour(16))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_evening), DashboardStatusEngine.greetingForHour(17))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_evening), DashboardStatusEngine.greetingForHour(20))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_night), DashboardStatusEngine.greetingForHour(21))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_night), DashboardStatusEngine.greetingForHour(23))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_night), DashboardStatusEngine.greetingForHour(24))
        assertEquals(StatusText.of(R.string.st_SearchScreen_greeting_night), DashboardStatusEngine.greetingForHour(-1))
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
        assertEquals(StatusText.of(R.string.st_StatusHero_WelcomeBack), blank.single { it.id == "greeting_primary" }.headline)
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
        assertEquals(StatusText.of(R.string.st_StatusHero_NowPlaying), playing.single { it.id == "music_playing" }.eyebrow)
    }

    @Test
    fun `activity tier keeps every live activity ordered by weight`() {
        val recording = ready().copy(
            isRecording = true,
            isMusicPlaying = true,
            musicTitle = "Track",
            isPomodoroRunning = true,
            pomodoroRemainingMs = 60_000L,
        )
        val fromRecording = DashboardStatusEngine.candidates(recording)
            .filter { it.tier == StatusTier.ACTIVITY }
        // All three stay reachable via rotation; recording leads the bag.
        assertEquals(listOf("recording", "pomodoro", "music_playing"), fromRecording.map { it.id })

        val pomodoroVsMusic = ready().copy(
            isMusicPlaying = true,
            musicTitle = "Track",
            isPomodoroRunning = true,
            pomodoroRemainingMs = 60_000L,
        )
        val tied = DashboardStatusEngine.candidates(pomodoroVsMusic)
            .filter { it.tier == StatusTier.ACTIVITY }
        // Equal weight: pomodoro keeps the pre-existing tie-break lead.
        assertEquals(listOf("pomodoro", "music_playing"), tied.map { it.id })
    }

    @Test
    fun `live clock headlines format as minutes and seconds`() {
        val timer = DashboardStatusEngine.candidates(
            ready().copy(isTimerRunning = true, timerRemainingMs = 65_000L),
        ).single { it.id == "timer_running" }
        assertEquals(StatusText.of(R.string.st_StatusHero_Remaining, "1:05"), timer.headline)

        val stopwatch = DashboardStatusEngine.candidates(
            ready().copy(isStopwatchRunning = true, stopwatchElapsedMs = 0L),
        ).single { it.id == "stopwatch" }
        assertEquals(StatusText.of(R.string.st_StatusHero_Elapsed, "0:00"), stopwatch.headline)

        val pomodoro = DashboardStatusEngine.candidates(
            ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 600_000L),
        ).single { it.id == "pomodoro" }
        assertEquals(StatusText.of(R.string.st_Update_TimeLeft, "10:00"), pomodoro.headline)
        assertEquals(StatusText.of(R.string.st_StatusHero_PomodoroPhase, "Pomodoro"), pomodoro.eyebrow)
    }

    @Test
    fun `pomodoro phase is used when present and stays neutral when absent`() {
        val onBreak = DashboardStatusEngine.candidates(
            ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 60_000L, pomodoroPhase = "Break"),
        ).single { it.id == "pomodoro" }
        assertEquals(StatusText.of(R.string.st_StatusHero_PomodoroPhase, "Break"), onBreak.eyebrow)

        val blank = DashboardStatusEngine.candidates(
            ready().copy(isPomodoroRunning = true, pomodoroRemainingMs = 60_000L, pomodoroPhase = "  "),
        ).single { it.id == "pomodoro" }
        assertEquals(StatusText.of(R.string.st_StatusHero_PomodoroPhase, "Pomodoro"), blank.eyebrow)
    }

    @Test
    fun `ambient counts use singular and plural wording`() {
        val one = DashboardStatusEngine.candidates(
            ready().copy(dueTasksCount = 1, unreadNewsCount = 1),
        )
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_DueTasksCount, 1), one.single { it.id == "due_tasks" }.headline)
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_UnreadNewsCount, 1), one.single { it.id == "unread_news" }.headline)

        val many = DashboardStatusEngine.candidates(
            ready().copy(dueTasksCount = 2, unreadNewsCount = 7),
        )
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_DueTasksCount, 2), many.single { it.id == "due_tasks" }.headline)
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_UnreadNewsCount, 7), many.single { it.id == "unread_news" }.headline)

        assertFalse(ids(ready()).contains("due_tasks"))
        assertFalse(ids(ready()).contains("unread_news"))
    }

    @Test
    fun `steps candidate fires at 1000 steps`() {
        assertFalse(ids(ready().copy(stepsToday = 999)).contains("steps_today"))
        val at = DashboardStatusEngine.candidates(ready().copy(stepsToday = 1000))
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_StepsTodayCount, 1000), at.single { it.id == "steps_today" }.headline)
    }

    @Test
    fun `charging headline is exact below full and says fully charged at full`() {
        val charging = DashboardStatusEngine.candidates(
            ready().copy(isBatteryCharging = true, batteryLevel = 85),
        ).single { it.id == "battery_charging" }
        assertEquals(StatusText.of(R.string.st_StatusHero_BatteryAt, 85), charging.headline)

        // Out-of-range levels clamp into the percent range before the
        // full check, so 140 reads as fully charged, never "140%".
        val full = DashboardStatusEngine.candidates(
            ready().copy(isBatteryCharging = true, batteryLevel = 140),
        ).single { it.id == "battery_charging" }
        assertEquals(StatusText.of(R.string.st_StatusHero_BatteryFullyCharged), full.headline)

        val at99 = DashboardStatusEngine.candidates(
            ready().copy(isBatteryCharging = true, batteryLevel = 99),
        ).single { it.id == "battery_charging" }
        assertEquals(StatusText.of(R.string.st_StatusHero_BatteryAt, 99), at99.headline)
    }

    @Test
    fun `offline eyebrow distinguishes manual offline mode`() {
        val manual = DashboardStatusEngine.candidates(
            ready().copy(isOffline = true, manualOffline = true),
        ).single { it.id == "offline" }
        assertEquals(StatusText.of(R.string.st_StatusHero_OfflineMode), manual.eyebrow)

        val auto = DashboardStatusEngine.candidates(
            ready().copy(isOffline = true, manualOffline = false),
        ).single { it.id == "offline" }
        assertEquals(StatusText.of(R.string.st_StatusHero_NoConnection), auto.eyebrow)
    }

    @Test
    fun `sui installed but not running gets its own setup headline`() {
        val ctx = StatusEvidenceContext(userName = "Alex", isSui = true)
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivSuiNotRunning),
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
    fun `pick pins a sole urgent on every step until its evidence clears`() {
        val ctx = ready().copy(isTimerRinging = true, dueTasksCount = 1)
        for (step in 0..5) {
            assertEquals("timer_ringing", DashboardStatusEngine.pick(ctx, rotationStep = step).id)
        }
        // Evidence clears: the same steps now fall through to ambient.
        val cleared = ctx.copy(isTimerRinging = false)
        assertEquals("greeting_primary", DashboardStatusEngine.pick(cleared, rotationStep = 0).id)
        assertEquals("due_tasks", DashboardStatusEngine.pick(cleared, rotationStep = 1).id)
    }

    @Test
    fun `pick treats negative rotation steps as zero`() {
        val ctx = ready().copy(dueTasksCount = 2)
        assertEquals(
            DashboardStatusEngine.pick(ctx, rotationStep = 0),
            DashboardStatusEngine.pick(ctx, rotationStep = -5),
        )
    }

    @Test
    fun `pick rotates fairly inside the urgent tier until the bag is exhausted`() {
        val ctx = ready().copy(
            isTimerRinging = true,
            batteryLevel = 8,
            storageUsedPct = 0.96f,
        )
        val picks = (0..5).map { DashboardStatusEngine.pick(ctx, rotationStep = it) }
        assertEquals(
            listOf("timer_ringing", "battery_low", "storage_critical"),
            picks.subList(0, 3).map { it.id },
        )
        assertEquals(picks[0], picks[3])
        assertTrue(picks.all { it.tier == StatusTier.URGENT })
    }

    @Test
    fun `pick keeps activity ahead of ambient and rotates activities fairly`() {
        val ctx = ready().copy(
            isMusicPlaying = true,
            musicTitle = "Track",
            isPomodoroRunning = true,
            pomodoroRemainingMs = 60_000L,
            dueTasksCount = 2,
            unreadNewsCount = 3,
        )
        val picks = (0..3).map { DashboardStatusEngine.pick(ctx, rotationStep = it) }
        assertEquals(listOf("pomodoro", "music_playing"), picks.map { it.id }.distinct())
        assertEquals(picks[0], picks[2])
        assertTrue(picks.all { it.tier == StatusTier.ACTIVITY })
    }

    @Test
    fun `pick exhausts the ambient pool before any repeat`() {
        val ctx = ready().copy(
            dueTasksCount = 2,
            unreadNewsCount = 7,
            updateAvailable = true,
            stepsToday = 5_000,
        )
        val ambientIds = DashboardStatusEngine.candidates(ctx)
            .filter { it.tier == StatusTier.AMBIENT }.map { it.id }
        val picks = ambientIds.indices.map { DashboardStatusEngine.pick(ctx, rotationStep = it) }
        assertEquals(ambientIds.toSet(), picks.map { it.id }.toSet())
        assertEquals(picks.size, picks.map { it.id }.distinct().size)
        assertEquals(picks.first(), DashboardStatusEngine.pick(ctx, rotationStep = ambientIds.size))
        assertTrue(picks.all { it.tier == StatusTier.AMBIENT })
    }

    @Test
    fun `pick is not reseeded by the wall clock`() {
        val ctx = ready().copy(dueTasksCount = 2)
        val later = ctx.copy(nowMs = ctx.nowMs + 10 * 60 * 1000L)
        val muchLater = ctx.copy(nowMs = ctx.nowMs + 24 * 60 * 60 * 1000L)
        assertEquals(
            DashboardStatusEngine.pick(ctx, rotationStep = 1),
            DashboardStatusEngine.pick(later, rotationStep = 1),
        )
        assertEquals(
            DashboardStatusEngine.pick(ctx, rotationStep = 0),
            DashboardStatusEngine.pick(muchLater, rotationStep = 0),
        )
    }

    @Test
    fun `urgent candidates clear when their evidence clears`() {
        val low = ready().copy(batteryLevel = 8)
        assertEquals("battery_low", DashboardStatusEngine.pick(low, rotationStep = 0).id)
        val chargingLow = low.copy(isBatteryCharging = true)
        assertFalse(ids(chargingLow).contains("battery_low"))
        assertEquals("greeting_primary", DashboardStatusEngine.pick(chargingLow, rotationStep = 0).id)

        val fullStorage = ready().copy(storageUsedPct = 0.96f)
        assertEquals("storage_critical", DashboardStatusEngine.pick(fullStorage, rotationStep = 0).id)
        val relieved = fullStorage.copy(storageUsedPct = 0.5f)
        assertFalse(ids(relieved).contains("storage_critical"))
        assertEquals("greeting_primary", DashboardStatusEngine.pick(relieved, rotationStep = 0).id)
    }

    @Test
    fun `recording headline needs a live recording and uses its clock`() {
        assertFalse(ids(ready().copy(recordingDurationMs = 65_000L)).contains("recording"))
        assertFalse(ids(ready().copy(isRecordingPaused = true)).contains("recording"))

        val started = DashboardStatusEngine.candidates(ready().copy(isRecording = true))
            .single { it.id == "recording" }
        assertEquals(StatusText.of(R.string.st_StatusHero_RecordingInProgress), started.headline)

        val active = DashboardStatusEngine.candidates(
            ready().copy(isRecording = true, recordingDurationMs = 65_000L),
        ).single { it.id == "recording" }
        assertEquals(StatusText.of(R.string.st_StatusHero_Elapsed, "1:05"), active.headline)

        val paused = DashboardStatusEngine.candidates(
            ready().copy(isRecording = true, isRecordingPaused = true, recordingDurationMs = 65_000L),
        ).single { it.id == "recording" }
        assertEquals(StatusText.of(R.string.st_StatusHero_RecordingPausedAt, "1:05"), paused.headline)

        val pausedNoClock = DashboardStatusEngine.candidates(
            ready().copy(isRecording = true, isRecordingPaused = true),
        ).single { it.id == "recording" }
        assertEquals(StatusText.of(R.string.st_Exec_RecordingPaused), pausedNoClock.headline)
    }

    @Test
    fun `overdue tasks split out of the due today ambient count`() {
        val split = DashboardStatusEngine.candidates(
            ready().copy(dueTasksCount = 5, overdueTasksCount = 2),
        )
        val overdue = split.single { it.id == "overdue_tasks" }
        assertEquals(StatusTier.ACTIVITY, overdue.tier)
        assertEquals(StatusText.of(R.string.st_StatusHero_OverdueTasks), overdue.eyebrow)
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_OverdueTasksCount, 2), overdue.headline)
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_DueTasksCount, 3), split.single { it.id == "due_tasks" }.headline)

        val singular = DashboardStatusEngine.candidates(
            ready().copy(dueTasksCount = 2, overdueTasksCount = 1),
        )
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_OverdueTasksCount, 1), singular.single { it.id == "overdue_tasks" }.headline)
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_DueTasksCount, 1), singular.single { it.id == "due_tasks" }.headline)

        // Overdue evidence alone still reports; due-today never goes negative.
        val overdueOnly = ready().copy(dueTasksCount = 1, overdueTasksCount = 3)
        assertTrue(ids(overdueOnly).contains("overdue_tasks"))
        assertFalse(ids(overdueOnly).contains("due_tasks"))
        assertFalse(ids(ready()).contains("overdue_tasks"))
    }

    @Test
    fun `steps headline uses the goal only when a goal is in evidence`() {
        fun stepsHeadline(steps: Int, goal: Int): StatusText =
            DashboardStatusEngine.candidates(ready().copy(stepsToday = steps, stepsGoal = goal))
                .single { it.id == "steps_today" }.headline

        assertEquals(StatusText.plural(R.plurals.st_StatusHero_StepsTodayToGoal, 8_000, 2_000), stepsHeadline(8_000, 10_000))
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_StepsTodayGoalReached, 10_000), stepsHeadline(10_000, 10_000))
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_StepsTodayGoalReached, 12_000), stepsHeadline(12_000, 10_000))
        assertEquals(StatusText.plural(R.plurals.st_StatusHero_StepsTodayCount, 5_000), stepsHeadline(5_000, 0))
        assertFalse(ids(ready().copy(stepsToday = 999, stepsGoal = 10_000)).contains("steps_today"))
    }

    @Test
    fun `hot battery urgent fires only at the overheating threshold`() {
        assertFalse(ids(ready()).contains("battery_hot"))
        assertFalse(ids(ready().copy(batteryTemperatureC = 44.9f)).contains("battery_hot"))

        val hot = ready().copy(batteryTemperatureC = 45f)
        val candidate = DashboardStatusEngine.candidates(hot).single { it.id == "battery_hot" }
        assertEquals(StatusTier.URGENT, candidate.tier)
        assertEquals(StatusText.of(R.string.st_StatusHero_BatteryHot), candidate.eyebrow)
        assertEquals(StatusText.of(R.string.st_StatusHero_BatteryTemperature, 45f), candidate.headline)

        // Sole urgent pins even over a live activity, on every step.
        val hotAndPlaying = hot.copy(isMusicPlaying = true, musicTitle = "Track")
        for (step in 0..3) {
            assertEquals("battery_hot", DashboardStatusEngine.pick(hotAndPlaying, rotationStep = step).id)
        }
    }

    @Test
    fun `manual offline mode alone is offline evidence`() {
        assertFalse(ids(ready()).contains("offline"))
        val manual = DashboardStatusEngine.candidates(ready().copy(manualOffline = true))
            .single { it.id == "offline" }
        assertEquals(StatusText.of(R.string.st_StatusHero_OfflineMode), manual.eyebrow)
    }

    @Test
    fun `state signature covers fields that affect candidates`() {
        val base = ready()
        val changed = listOf(
            base.copy(userName = "Sam"),
            base.copy(hourOfDay = 10),
            base.copy(musicArtist = "M83"),
            base.copy(manualOffline = true),
            base.copy(recentToolTitle = "Timer"),
            base.copy(pomodoroPhase = "Break"),
            base.copy(timerRemainingMs = 60_000L),
            base.copy(pomodoroRemainingMs = 60_000L),
            base.copy(stopwatchElapsedMs = 60_000L),
            base.copy(recordingDurationMs = 60_000L),
            base.copy(isRecordingPaused = true),
            base.copy(stepsToday = 1_000),
            base.copy(stepsGoal = 5_000),
            base.copy(overdueTasksCount = 2),
            base.copy(batteryTemperatureC = 45f),
            base.copy(storageUsedPct = 0.96f),
            base.copy(storageAvailableGb = 2.0),
        )
        for (variant in changed) {
            assertNotEquals("signature ignored $variant", base.stateSignature(), variant.stateSignature())
        }
    }

    @Test
    fun `state signature stays stable inside ticking buckets`() {
        val base = ready()
        assertEquals(base.stateSignature(), base.copy(timerRemainingMs = 30_000L).stateSignature())
        assertEquals(base.stateSignature(), base.copy(stopwatchElapsedMs = 59_000L).stateSignature())
        assertEquals(base.stateSignature(), base.copy(recordingDurationMs = 30_000L).stateSignature())
        assertEquals(base.stateSignature(), base.copy(stepsToday = 50).stateSignature())
        assertEquals(
            base.copy(batteryTemperatureC = 36.2f).stateSignature(),
            base.copy(batteryTemperatureC = 36.8f).stateSignature(),
        )
    }
}
