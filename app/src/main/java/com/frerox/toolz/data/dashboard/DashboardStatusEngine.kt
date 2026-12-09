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
) {
    fun stateSignature(): Int {
        var h = 17
        h = 31 * h + (if (isMusicPlaying) 1 else 0)
        h = 31 * h + (musicTitle?.hashCode() ?: 0)
        h = 31 * h + (if (isTimerRunning) 1 else 0)
        h = 31 * h + (if (isTimerRinging) 1 else 0)
        h = 31 * h + (if (isPomodoroRunning) 1 else 0)
        h = 31 * h + (if (isStopwatchRunning) 1 else 0)
        h = 31 * h + (if (isRecording) 1 else 0)
        h = 31 * h + (batteryLevel / 5)
        h = 31 * h + (if (isBatteryCharging) 1 else 0)
        h = 31 * h + (if (isOffline) 1 else 0)
        h = 31 * h + (if (updateAvailable) 1 else 0)
        h = 31 * h + unreadNewsCount
        h = 31 * h + dueTasksCount
        h = 31 * h + (if (privilegedMasterEnabled) 1 else 0)
        h = 31 * h + (if (shizukuInstalled) 1 else 0)
        h = 31 * h + (if (shizukuRunning) 1 else 0)
        h = 31 * h + (if (shizukuAuthorized) 1 else 0)
        h = 31 * h + (if (isSui) 1 else 0)
        h = 31 * h + (if (rootSuAvailable) 1 else 0)
        return h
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

        // ── Urgent tier (at most 1 chosen in curated pool) ────────────────────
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
        urgent.maxByOrNull { it.weight }?.let { result += it }

        // ── Activity tier (at most 1 chosen in curated pool) ──────────────────
        val activities = mutableListOf<StatusCandidate>()
        if (ctx.isRecording) {
            activities += StatusCandidate(
                id = "recording",
                eyebrow = "Voice memo",
                headline = "Recording in progress",
                icon = StatusIconKey.MIC,
                accent = StatusAccent.ERROR,
                tier = StatusTier.ACTIVITY,
                weight = 9,
                evidence = "recording=true",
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
        activities.maxByOrNull { it.weight }?.let { result += it }

        // ── Ambient & truthful context tier ───────────────────────────────────
        result += StatusCandidate(
            id = "greeting_primary",
            eyebrow = greeting,
            headline = displayName,
            icon = if (ctx.hourOfDay in 6..16) StatusIconKey.SUN else StatusIconKey.MOON,
            accent = StatusAccent.PRIMARY,
            tier = StatusTier.AMBIENT,
            weight = 6,
            evidence = "hour=${ctx.hourOfDay}",
        )

        if (ctx.dueTasksCount > 0) {
            val taskWord = if (ctx.dueTasksCount == 1) "task" else "tasks"
            result += StatusCandidate(
                id = "due_tasks",
                eyebrow = greeting,
                headline = "${ctx.dueTasksCount} $taskWord ready today",
                icon = StatusIconKey.TASKS,
                accent = StatusAccent.PRIMARY,
                tier = StatusTier.AMBIENT,
                weight = 4,
                evidence = "dueTasks=${ctx.dueTasksCount}",
            )
        }

        if (ctx.isBatteryCharging) {
            result += StatusCandidate(
                id = "battery_charging",
                eyebrow = "Charging",
                headline = "Battery at ${ctx.batteryLevel.coerceIn(0, 100)}%",
                icon = StatusIconKey.BATTERY,
                accent = StatusAccent.SUCCESS,
                tier = StatusTier.AMBIENT,
                weight = 3,
                evidence = "charging=${ctx.batteryLevel}",
            )
        }

        if (ctx.isOffline) {
            result += StatusCandidate(
                id = "offline",
                eyebrow = if (ctx.manualOffline) "Offline mode" else "No connection",
                headline = "Local tools ready",
                icon = StatusIconKey.OFFLINE,
                accent = StatusAccent.SECONDARY,
                tier = StatusTier.AMBIENT,
                weight = 4,
                evidence = "offline=true",
            )
        }

        if (ctx.updateAvailable) {
            result += StatusCandidate(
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
            result += StatusCandidate(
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
            result += StatusCandidate(
                id = "steps_today",
                eyebrow = "Movement",
                headline = "${ctx.stepsToday} steps today",
                icon = StatusIconKey.STEPS,
                accent = StatusAccent.SUCCESS,
                tier = StatusTier.AMBIENT,
                weight = 3,
                evidence = "steps=${ctx.stepsToday}",
            )
        }

        privilegedSetupCandidate(ctx)?.let { result += it }

        if (!ctx.recentToolTitle.isNullOrBlank()) {
            result += StatusCandidate(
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
     * Deterministic pick: a weighted start index is seeded by the 10-minute
     * bucket + evidence signature (so recomposition never flickers within a
     * bucket), then each [rotationStep] advances one candidate, cycling the
     * whole pool. An urgent candidate owns every even step and the ambient
     * pool cycles on odd steps, so a tap or scheduled rotation always moves
     * to a different candidate instead of landing back on the same one.
     */
    fun pick(ctx: StatusEvidenceContext, rotationStep: Int = 0): StatusCandidate {
        val pool = candidates(ctx)
        if (pool.size == 1) return pool.first()

        val step = rotationStep.coerceAtLeast(0)
        val urgent = pool.firstOrNull { it.tier == StatusTier.URGENT }
        if (urgent != null && step % 2 == 0) return urgent

        val subPool = if (urgent != null) pool.filter { it.tier != StatusTier.URGENT } else pool
        if (subPool.isEmpty()) return urgent ?: pool.first()

        val bucket = ctx.nowMs / (10 * 60 * 1000L)
        val seed = bucket * 31L + ctx.stateSignature().toLong()
        val totalWeight = subPool.sumOf { it.weight.coerceAtLeast(1) }.toLong()
        var cursor = Math.floorMod(seed, totalWeight)
        var startIndex = 0
        for ((index, candidate) in subPool.withIndex()) {
            cursor -= candidate.weight.coerceAtLeast(1)
            if (cursor < 0) {
                startIndex = index
                break
            }
        }

        val advance = if (urgent != null) step / 2 else step
        return subPool[(startIndex + advance) % subPool.size]
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format(java.util.Locale.US, "%d:%02d", m, s)
    }
}
