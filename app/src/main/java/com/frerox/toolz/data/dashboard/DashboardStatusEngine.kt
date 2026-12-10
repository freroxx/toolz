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

enum class StatusAccent {
    PRIMARY,
    SECONDARY,
    TERTIARY,
    ERROR,
    SUCCESS,
}

enum class StatusIconKey {
    SUN,
    MOON,
    MUSIC,
    TIMER,
    POMODORO,
    STOPWATCH,
    MIC,
    BATTERY,
    STORAGE,
    OFFLINE,
    UPDATE,
    NEWS,
    TASKS,
    STEPS,
    SPARK,
    PRIVILEGED,
}

enum class StatusTier {
    URGENT,
    ACTIVITY,
    AMBIENT,
}

data class StatusEvidenceContext(
    val userName: String = "",
    val hourOfDay: Int = 12,
    val dayOfWeek: Int = 1,
    val nowMs: Long = System.currentTimeMillis(),
    val activeHomeTitle: String = "",
    val isMusicPlaying: Boolean = false,
    val musicTitle: String? = null,
    val musicArtist: String? = null,
    val isTimerRunning: Boolean = false,
    val isTimerRinging: Boolean = false,
    val timerRemainingMs: Long = 0L,
    val isPomodoroRunning: Boolean = false,
    val pomodoroPhase: String? = null,
    val pomodoroRemainingMs: Long = 0L,
    val isStopwatchRunning: Boolean = false,
    val stopwatchElapsedMs: Long = 0L,
    val isRecording: Boolean = false,
    val stepsToday: Int = 0,
    val batteryLevel: Int = 100,
    val isBatteryCharging: Boolean = false,
    val storageUsedPct: Float = 0f,
    val storageAvailableGb: Double = 0.0,
    val isOffline: Boolean = false,
    val manualOffline: Boolean = false,
    val updateAvailable: Boolean = false,
    val unreadNewsCount: Int = 0,
    val dueTasksCount: Int = 0,
    val recentToolTitle: String? = null,
    val privilegedMasterEnabled: Boolean = true,
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuAuthorized: Boolean = false,
    val isSui: Boolean = false,
    val rootSuAvailable: Boolean = false,
    // Additive evidence (defaults keep every existing construction valid):
    // overdue subset of [dueTasksCount] (due before today, still open),
    // the user's step goal, battery temperature, recording clock/paused.
    val overdueTasksCount: Int = 0,
    val stepsGoal: Int = 0,
    val batteryTemperatureC: Float? = null,
    val recordingDurationMs: Long = 0L,
    val isRecordingPaused: Boolean = false,
) {
    /**
     * Stable hash of every field that can change the candidate pool or a
     * headline within it. Ticking values are bucketed (timer/pomodoro/
     * stopwatch/recording clocks and step counts by the minute / 100
     * steps, battery level by 5, storage by its displayed precision) so a
     * live clock ticking every second does not reshuffle the rotation,
     * while each discrete threshold that gates a candidate (low battery,
     * critical storage, hot battery, full battery) is included exactly.
     *
     * Excluded on purpose: [dayOfWeek], [activeHomeTitle] and [nowMs] —
     * no candidate reads them, and the engine no longer seeds selection
     * from wall-clock time, so including them would only force needless
     * resets when they change.
     */
    fun stateSignature(): Int {
        var h = 17
        h = 31 * h + userName.hashCode()
        h = 31 * h + hourOfDay
        h = 31 * h + (if (isMusicPlaying) 1 else 0)
        h = 31 * h + (musicTitle?.hashCode() ?: 0)
        h = 31 * h + (musicArtist?.hashCode() ?: 0)
        h = 31 * h + (if (isTimerRunning) 1 else 0)
        h = 31 * h + (if (isTimerRinging) 1 else 0)
        h = 31 * h + (timerRemainingMs / 60_000L).toInt()
        h = 31 * h + (if (isPomodoroRunning) 1 else 0)
        h = 31 * h + (pomodoroPhase?.hashCode() ?: 0)
        h = 31 * h + (pomodoroRemainingMs / 60_000L).toInt()
        h = 31 * h + (if (isStopwatchRunning) 1 else 0)
        h = 31 * h + (stopwatchElapsedMs / 60_000L).toInt()
        h = 31 * h + (if (isRecording) 1 else 0)
        h = 31 * h + (if (isRecordingPaused) 1 else 0)
        h = 31 * h + (recordingDurationMs / 60_000L).toInt()
        h = 31 * h + (stepsToday / 100)
        h = 31 * h + stepsGoal
        h = 31 * h + (batteryLevel / 5)
        h = 31 * h + (if (batteryLevel in 1..15 && !isBatteryCharging) 1 else 0)
        h = 31 * h + (if (isBatteryCharging) 1 else 0)
        h = 31 * h + (if (isBatteryCharging && batteryLevel >= 100) 1 else 0)
        h = 31 * h + (batteryTemperatureC?.toInt() ?: -1)
        h = 31 * h + (if ((batteryTemperatureC ?: 0f) >= HOT_BATTERY_THRESHOLD_C) 1 else 0)
        h = 31 * h + (storageUsedPct * 100f).toInt()
        h = 31 * h + (if (storageUsedPct >= 0.92f) 1 else 0)
        h = 31 * h + (storageAvailableGb.coerceAtLeast(0.0) * 10.0).toInt()
        h = 31 * h + (if (isOffline) 1 else 0)
        h = 31 * h + (if (manualOffline) 1 else 0)
        h = 31 * h + (if (updateAvailable) 1 else 0)
        h = 31 * h + unreadNewsCount
        h = 31 * h + dueTasksCount
        h = 31 * h + overdueTasksCount
        h = 31 * h + (recentToolTitle?.hashCode() ?: 0)
        h = 31 * h + (if (privilegedMasterEnabled) 1 else 0)
        h = 31 * h + (if (shizukuInstalled) 1 else 0)
        h = 31 * h + (if (shizukuRunning) 1 else 0)
        h = 31 * h + (if (shizukuAuthorized) 1 else 0)
        h = 31 * h + (if (isSui) 1 else 0)
        h = 31 * h + (if (rootSuAvailable) 1 else 0)
        return h
    }

    companion object {
        /** Battery temperature at/above which the hot-battery urgent fires. */
        const val HOT_BATTERY_THRESHOLD_C: Float = 45f
    }
}

data class StatusCandidate(
    val id: String,
    val eyebrow: String,
    val headline: String,
    val icon: StatusIconKey,
    val accent: StatusAccent,
    val tier: StatusTier,
    val weight: Int,
    val evidence: String,
)

/**
 * Pure-Kotlin intelligent status generator. Only emits candidates whose
 * underlying evidence is actually present in [StatusEvidenceContext].
 */
object DashboardStatusEngine {

    fun greetingForHour(hourOfDay: Int): String = when (hourOfDay) {
        in 0..4 -> "Late night"
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }

    fun candidates(ctx: StatusEvidenceContext): List<StatusCandidate> {
        val displayName = ctx.userName.trim().ifBlank { "Welcome back" }
        val greeting = greetingForHour(ctx.hourOfDay)
        val result = mutableListOf<StatusCandidate>()

        // ── Urgent tier: every evidence-backed urgent stays in the pool.
        // [pick] pins selection to this tier (rotating fairly inside it)
        // until its evidence clears; nothing below it can crowd it out.
        val urgent = mutableListOf<StatusCandidate>()
        if (ctx.isTimerRinging) {
            urgent += StatusCandidate(
                id = "timer_ringing",
                eyebrow = "Timer finished",
                headline = "Time's up",
                icon = StatusIconKey.TIMER,
                accent = StatusAccent.ERROR,
                tier = StatusTier.URGENT,
                weight = 10,
                evidence = "timer_ringing",
            )
        }
        if (ctx.batteryLevel in 1..15 && !ctx.isBatteryCharging) {
            urgent += StatusCandidate(
                id = "battery_low",
                eyebrow = "Battery ${ctx.batteryLevel}%",
                headline = "Plug in soon",
                icon = StatusIconKey.BATTERY,
                accent = StatusAccent.ERROR,
                tier = StatusTier.URGENT,
                weight = 7,
                evidence = "battery=${ctx.batteryLevel}",
            )
        }
        if (ctx.storageUsedPct >= 0.92f) {
            val avail = String.format(java.util.Locale.US, "%.1f GB free", ctx.storageAvailableGb)
            urgent += StatusCandidate(
                id = "storage_critical",
                eyebrow = "Storage low",
                headline = avail,
                icon = StatusIconKey.STORAGE,
                accent = StatusAccent.ERROR,
                tier = StatusTier.URGENT,
                weight = 6,
                evidence = "storagePct=${ctx.storageUsedPct}",
            )
        }
        // 40°C is a warm phone under load; 45°C is genuine overheating.
        // Only the overheating threshold earns an urgent slot.
        val batteryTempC = ctx.batteryTemperatureC
        if (batteryTempC != null &&
            batteryTempC >= StatusEvidenceContext.HOT_BATTERY_THRESHOLD_C
        ) {
            val temp = String.format(java.util.Locale.US, "%.1f", batteryTempC)
            urgent += StatusCandidate(
                id = "battery_hot",
                eyebrow = "Battery hot",
                headline = "$temp°C battery temperature",
                icon = StatusIconKey.BATTERY,
                accent = StatusAccent.ERROR,
                tier = StatusTier.URGENT,
                weight = 5,
                evidence = "batteryTempC=$batteryTempC",
            )
        }
        // Highest weight first, stable for ties: step 0 (e.g. after a
        // signature reset) lands on the most important urgent.
        result += urgent.sortedByDescending { it.weight }

        // ── Activity tier: every live/actionable activity stays in the pool ──
        val activities = mutableListOf<StatusCandidate>()
        if (ctx.isRecording) {
            val headline = when {
                ctx.isRecordingPaused && ctx.recordingDurationMs > 0L ->
                    "Recording paused at ${formatMmSs(ctx.recordingDurationMs)}"
                ctx.isRecordingPaused -> "Recording paused"
                ctx.recordingDurationMs > 0L ->
                    "${formatMmSs(ctx.recordingDurationMs)} elapsed"
                else -> "Recording in progress"
            }
            activities += StatusCandidate(
                id = "recording",
                eyebrow = "Voice memo",
                headline = headline,
                icon = StatusIconKey.MIC,
                accent = StatusAccent.ERROR,
                tier = StatusTier.ACTIVITY,
                weight = 9,
                evidence = "recording=true,paused=${ctx.isRecordingPaused}," +
                    "durationMs=${ctx.recordingDurationMs}",
            )
        }
        if (ctx.isPomodoroRunning && ctx.pomodoroRemainingMs > 0L) {
            // Unknown phase stays neutral: claiming "Focus" while on a break
            // would be fabricated evidence.
            val phase = ctx.pomodoroPhase?.takeIf { it.isNotBlank() } ?: "Pomodoro"
            activities += StatusCandidate(
                id = "pomodoro",
                eyebrow = phase,
                headline = "${formatMmSs(ctx.pomodoroRemainingMs)} left",
                icon = StatusIconKey.POMODORO,
                accent = StatusAccent.TERTIARY,
                tier = StatusTier.ACTIVITY,
                weight = 8,
                evidence = "pomodoro=${ctx.pomodoroRemainingMs}",
            )
        }
        if (ctx.isTimerRunning && ctx.timerRemainingMs > 0L) {
            activities += StatusCandidate(
                id = "timer_running",
                eyebrow = "Timer",
                headline = "${formatMmSs(ctx.timerRemainingMs)} remaining",
                icon = StatusIconKey.TIMER,
                accent = StatusAccent.PRIMARY,
                tier = StatusTier.ACTIVITY,
                weight = 7,
                evidence = "timer=${ctx.timerRemainingMs}",
            )
        }
        if (ctx.isMusicPlaying && !ctx.musicTitle.isNullOrBlank()) {
            val artist = ctx.musicArtist?.takeIf { it.isNotBlank() }
            activities += StatusCandidate(
                id = "music_playing",
                eyebrow = artist?.let { "Listening to $it" } ?: "Now playing",
                headline = ctx.musicTitle,
                icon = StatusIconKey.MUSIC,
                accent = StatusAccent.SECONDARY,
                tier = StatusTier.ACTIVITY,
                weight = 8,
                evidence = "music=${ctx.musicTitle}",
            )
        }
        // Overdue (due before today, still open) is actionable, unlike
        // due-today tasks below: it rotates with the live activities
        // instead of waiting for a quiet ambient slot that music may
        // never leave free. [dueTasksCount] still includes it, so the
        // ambient due-today count subtracts it to avoid double-counting.
        if (ctx.overdueTasksCount > 0) {
            val taskWord = if (ctx.overdueTasksCount == 1) "task" else "tasks"
            activities += StatusCandidate(
                id = "overdue_tasks",
                eyebrow = "Overdue tasks",
                headline = "${ctx.overdueTasksCount} $taskWord overdue",
                icon = StatusIconKey.TASKS,
                accent = StatusAccent.ERROR,
                tier = StatusTier.ACTIVITY,
                weight = 6,
                evidence = "overdueTasks=${ctx.overdueTasksCount}",
            )
        }
        if (ctx.isStopwatchRunning) {
            activities += StatusCandidate(
                id = "stopwatch",
                eyebrow = "Stopwatch",
                headline = "${formatMmSs(ctx.stopwatchElapsedMs)} elapsed",
                icon = StatusIconKey.STOPWATCH,
                accent = StatusAccent.PRIMARY,
                tier = StatusTier.ACTIVITY,
                weight = 5,
                evidence = "stopwatch=${ctx.stopwatchElapsedMs}",
            )
        }
        // Highest weight first, stable for ties (pomodoro stays ahead of
        // music at equal weight, matching the pre-existing tie-break).
        result += activities.sortedByDescending { it.weight }

        // ── Ambient & truthful context tier ───────────────────────────────────
        // Shown only when no urgent or activity evidence exists (see pick).
        val ambient = mutableListOf<StatusCandidate>()
        ambient += StatusCandidate(
            id = "greeting_primary",
            eyebrow = greeting,
            headline = displayName,
            icon = if (ctx.hourOfDay in 6..16) StatusIconKey.SUN else StatusIconKey.MOON,
            accent = StatusAccent.PRIMARY,
            tier = StatusTier.AMBIENT,
            weight = 6,
            evidence = "hour=${ctx.hourOfDay}",
        )

        // Due-today excluding the overdue subset already reported above.
        // Coerced so an inconsistent context (overdue > due) reports the
        // overdue candidate only, never a negative count.
        val dueTodayCount = (ctx.dueTasksCount - ctx.overdueTasksCount).coerceAtLeast(0)
        if (dueTodayCount > 0) {
            val taskWord = if (dueTodayCount == 1) "task" else "tasks"
            ambient += StatusCandidate(
                id = "due_tasks",
                eyebrow = greeting,
                headline = "$dueTodayCount $taskWord ready today",
                icon = StatusIconKey.TASKS,
                accent = StatusAccent.PRIMARY,
                tier = StatusTier.AMBIENT,
                weight = 4,
                evidence = "dueTasks=$dueTodayCount",
            )
        }

        if (ctx.isBatteryCharging) {
            // Same id at 100% (full is part of the charging lifecycle, and
            // the hero keys its charging icon off this id): only the copy
            // changes, so no second battery line can ever enter the pool.
            val level = ctx.batteryLevel.coerceIn(0, 100)
            ambient += StatusCandidate(
                id = "battery_charging",
                eyebrow = "Charging",
                headline = if (level >= 100) "Battery fully charged" else "Battery at $level%",
                icon = StatusIconKey.BATTERY,
                accent = StatusAccent.SUCCESS,
                tier = StatusTier.AMBIENT,
                weight = 3,
                evidence = "charging=${ctx.batteryLevel},full=${level >= 100}",
            )
        }

        // Manual offline mode is evidence on its own: the derived offline
        // state can lag the user's switch, and the eyebrow already
        // distinguishes the two cases without claiming a lost connection.
        if (ctx.isOffline || ctx.manualOffline) {
            ambient += StatusCandidate(
                id = "offline",
                eyebrow = if (ctx.manualOffline) "Offline mode" else "No connection",
                headline = "Local tools ready",
                icon = StatusIconKey.OFFLINE,
                accent = StatusAccent.SECONDARY,
                tier = StatusTier.AMBIENT,
                weight = 4,
                evidence = "offline=${ctx.isOffline},manual=${ctx.manualOffline}",
            )
        }

        if (ctx.updateAvailable) {
            ambient += StatusCandidate(
                id = "update_available",
                eyebrow = "Update ready",
                headline = "A newer Toolz build is available",
                icon = StatusIconKey.UPDATE,
                accent = StatusAccent.TERTIARY,
                tier = StatusTier.AMBIENT,
                weight = 4,
                evidence = "update=true",
            )
        }

        if (ctx.unreadNewsCount > 0) {
            val itemWord = if (ctx.unreadNewsCount == 1) "story" else "stories"
            ambient += StatusCandidate(
                id = "unread_news",
                eyebrow = "Briefing",
                headline = "${ctx.unreadNewsCount} unread $itemWord",
                icon = StatusIconKey.NEWS,
                accent = StatusAccent.SECONDARY,
                tier = StatusTier.AMBIENT,
                weight = 3,
                evidence = "news=${ctx.unreadNewsCount}",
            )
        }

        if (ctx.stepsToday >= 1000) {
            // Goal-aware only when a real goal is in evidence; a
            // non-positive goal keeps the legacy steps-only headline.
            val headline = when {
                ctx.stepsGoal > 0 && ctx.stepsToday >= ctx.stepsGoal ->
                    "${ctx.stepsToday} steps today, goal reached"
                ctx.stepsGoal > 0 ->
                    "${ctx.stepsToday} steps today, ${ctx.stepsGoal - ctx.stepsToday} to goal"
                else -> "${ctx.stepsToday} steps today"
            }
            ambient += StatusCandidate(
                id = "steps_today",
                eyebrow = "Movement",
                headline = headline,
                icon = StatusIconKey.STEPS,
                accent = StatusAccent.SUCCESS,
                tier = StatusTier.AMBIENT,
                weight = 3,
                evidence = "steps=${ctx.stepsToday},goal=${ctx.stepsGoal}",
            )
        }

        privilegedSetupCandidate(ctx)?.let { ambient += it }

        if (!ctx.recentToolTitle.isNullOrBlank()) {
            ambient += StatusCandidate(
                id = "recent_tool",
                eyebrow = "Jump back in",
                headline = ctx.recentToolTitle,
                icon = StatusIconKey.SPARK,
                accent = StatusAccent.PRIMARY,
                tier = StatusTier.AMBIENT,
                weight = 2,
                evidence = "recent=${ctx.recentToolTitle}",
            )
        }

        // Highest weight first, stable for ties. [pick] cycles inside
        // the top tier only, so ambient weight never outvotes an
        // activity — it only orders the ambient pool itself.
        result += ambient.sortedByDescending { it.weight }
        return result
    }

    /**
     * One brief setup warning when no privileged backend can serve Toolz.
     * Null when Shizuku (or Sui, which reports through the same authorized
     * state) is authorized with the master switch on. Root `su` alone does
     * not clear the warning: background clipboard needs Shizuku.
     */
    fun privilegedSetupCandidate(ctx: StatusEvidenceContext): StatusCandidate? {
        if (ctx.privilegedMasterEnabled && ctx.shizukuAuthorized) return null
        val (eyebrow, headline) = when {
            !ctx.privilegedMasterEnabled ->
                "Privileged access" to "Master switch is off"
            ctx.isSui && ctx.shizukuRunning ->
                "Setup needed" to "Sui runs, but Toolz is not allowed"
            ctx.shizukuInstalled && !ctx.shizukuRunning ->
                "Setup needed" to "Shizuku is installed, not running"
            ctx.isSui ->
                // Sui detected but the branch above missed it: it is not
                // running, so the else-branch "no Sui detected" would lie.
                "Setup needed" to "Sui is installed, not running"
            ctx.shizukuRunning ->
                "Setup needed" to "Allow Toolz in the Shizuku app"
            ctx.rootSuAvailable ->
                "Setup needed" to "Root found, Shizuku still missing"
            else ->
                "Setup needed" to "No Shizuku, Sui or root detected"
        }
        return StatusCandidate(
            id = "privileged_setup",
            eyebrow = eyebrow,
            headline = headline,
            icon = StatusIconKey.PRIVILEGED,
            accent = StatusAccent.TERTIARY,
            tier = StatusTier.AMBIENT,
            weight = 5,
            evidence = "privMaster=${ctx.privilegedMasterEnabled},installed=${ctx.shizukuInstalled}," +
                "running=${ctx.shizukuRunning},authorized=${ctx.shizukuAuthorized}," +
                "sui=${ctx.isSui},root=${ctx.rootSuAvailable}",
        )
    }

    /**
     * Deterministic, tier-strict pick. Pure function of the evidence pool
     * and [rotationStep] — no hidden state, no wall-clock seeding:
     *
     * 1. If any URGENT candidate exists, selection stays inside the
     *    urgent tier until that evidence clears (previously an urgent
     *    was rotated away every other step).
     * 2. Else if any ACTIVITY candidate exists, selection stays inside
     *    the activity tier; AMBIENT is shown only when nothing better
     *    exists (previously greeting/ambient diluted live activities
     *    to a 1-in-N chance per step).
     * 3. Else the ambient tier rotates.
     *
     * Within the chosen tier, candidates are ordered highest-weight
     * first by [candidates] and [rotationStep] cycles through that
     * order, so every block of `tierPool.size` consecutive steps shows
     * each candidate exactly once — a fair bag with no repeat until
     * the pool is exhausted and no immediate repeat across the bag
     * boundary. Step 0 therefore lands on the tier's most important
     * candidate, which is what a caller resetting the step on a
     * [StatusEvidenceContext.stateSignature] change wants. Weight
     * orders the bag; it does not weight frequencies inside it.
     *
     * Callers need no shown-history: least-recently-shown is implicit
     * in the cycle position derived from [rotationStep].
     */
    fun pick(ctx: StatusEvidenceContext, rotationStep: Int = 0): StatusCandidate {
        val pool = candidates(ctx)
        val topTier = when {
            pool.any { it.tier == StatusTier.URGENT } -> StatusTier.URGENT
            pool.any { it.tier == StatusTier.ACTIVITY } -> StatusTier.ACTIVITY
            else -> StatusTier.AMBIENT
        }
        val tierPool = pool.filter { it.tier == topTier }
        if (tierPool.size <= 1) return tierPool.firstOrNull() ?: pool.first()
        val step = rotationStep.coerceAtLeast(0)
        return tierPool[step % tierPool.size]
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format(java.util.Locale.US, "%d:%02d", m, s)
    }
}
