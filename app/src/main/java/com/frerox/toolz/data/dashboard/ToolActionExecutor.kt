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

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.frerox.toolz.data.calendar.EventDao
import com.frerox.toolz.data.calendar.EventEntry
import com.frerox.toolz.data.clipboard.ClipboardDao
import com.frerox.toolz.data.music.MusicDao
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.repository.FlashlightRepository
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.todo.TaskDao
import com.frerox.toolz.data.todo.TaskEntry
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.screens.developer.components.routeToDevTool
import com.frerox.toolz.ui.screens.focus.CaffeinateViewModel
import com.frerox.toolz.ui.screens.math.AngleUnit
import com.frerox.toolz.ui.screens.math.CalcFmt
import com.frerox.toolz.ui.screens.math.ConversionType
import com.frerox.toolz.ui.screens.math.Engine
import com.frerox.toolz.ui.screens.math.FormatKind
import com.frerox.toolz.ui.screens.math.UnitConverterViewModel
import com.frerox.toolz.ui.screens.math.Value
import com.frerox.toolz.ui.screens.media.MusicPlayerViewModel
import com.frerox.toolz.ui.screens.sensors.VoiceRecorderViewModel
import com.frerox.toolz.ui.screens.time.PomodoroViewModel
import com.frerox.toolz.ui.screens.time.StopwatchViewModel
import com.frerox.toolz.ui.screens.time.TimerViewModel
import com.frerox.toolz.ui.screens.time.WorldClockZones
import com.frerox.toolz.util.CryptoManager
import com.frerox.toolz.util.QREngine
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What an execution actually did, so surfaces can word feedback honestly:
 * a silent run, a plain navigation the user may read as "opened", an
 * already-running no-op, a sandbox block, or a failure. [success] keeps its
 * historical meaning (usage telemetry records a run) and stays compatible:
 * RanSilent and OpenedTool both report success, the rest do not.
 */
enum class ActionReceiptKind { RanSilent, OpenedTool, AlreadyRunning, SandboxBlocked, Failed }

data class ActionExecutionResult(
    val success: Boolean,
    val feedbackMessage: String,
    val navigateRoute: String? = null,
    val receiptKind: ActionReceiptKind =
        if (success) ActionReceiptKind.RanSilent else ActionReceiptKind.Failed,
)

/**
 * Templates flagged open-only (they also navigate) whose executor branch
 * still performs a real-world side effect: `notepad_new` inserts into the
 * real notes DB and `recorder_start` starts the real microphone. The
 * sandbox gate must cover them too; purely navigational templates (the
 * executor's else branch) must not be blocked — opening the fixture tool
 * is exactly right there.
 */
private val sandboxSideEffectTemplateIds = setOf("notepad_new", "recorder_start")

/** Pure sandbox-gate predicate (see [ToolActionExecutor.execute]). */
internal fun sandboxBlocked(
    template: ToolActionTemplate?,
    route: String?,
    sandboxed: Set<DevToolId>,
): Boolean {
    if (template == null || route == null || sandboxed.isEmpty()) return false
    val devTool = routeToDevTool(route) ?: return false
    if (devTool !in sandboxed) return false
    return template.supportsSilentExecution || template.id in sandboxSideEffectTemplateIds
}

/** Pure result for a sandbox-blocked action: no side effect, just navigate. */
internal fun sandboxBlockedResult(
    feedbackMessage: String,
    route: String?,
): ActionExecutionResult = ActionExecutionResult(
    success = false,
    feedbackMessage = feedbackMessage,
    navigateRoute = route,
    receiptKind = ActionReceiptKind.SandboxBlocked,
)

/**
 * Pure receipt mapping for `pomodoro_start`: an already-running session is
 * not a run (its toggle would pause it, so the branch never calls it).
 */
internal fun pomodoroStartResult(
    viewModelPresent: Boolean,
    alreadyRunning: Boolean,
    openToolAfterRun: Boolean,
    route: String?,
    openMessage: String,
    alreadyRunningMessage: String,
    startedMessage: String,
): ActionExecutionResult = when {
    !viewModelPresent -> ActionExecutionResult(
        success = false,
        feedbackMessage = openMessage,
        navigateRoute = route,
        receiptKind = ActionReceiptKind.Failed,
    )
    alreadyRunning -> ActionExecutionResult(
        success = false,
        feedbackMessage = alreadyRunningMessage,
        navigateRoute = if (openToolAfterRun) route else null,
        receiptKind = ActionReceiptKind.AlreadyRunning,
    )
    else -> ActionExecutionResult(
        success = true,
        feedbackMessage = startedMessage,
        navigateRoute = if (openToolAfterRun) route else null,
        receiptKind = ActionReceiptKind.RanSilent,
    )
}

/**
 * "Most played" is only claimed when the selected track has listen history
 * (the selector ranks by totalListenMs); a never-played library picks the
 * first track, and the feedback must not pretend otherwise.
 */
internal fun musicMostPlayedFeedback(
    hasListenHistory: Boolean,
    mostPlayedMessage: String,
    playingMessage: String,
): String = if (hasListenHistory) mostPlayedMessage else playingMessage

/**
 * Pure gate shared by `timer_toggle`/`timer_add_time`/`timer_cancel`: nothing
 * is staged or live when the timer is not running or ringing, no time
 * remains, and every wheel reads zero (mirrors TimerViewModel's own guards).
 */
internal fun timerNothingToToggle(
    isRunning: Boolean,
    isRinging: Boolean,
    remainingTime: Long,
    selectedHours: Int,
    selectedMinutes: Int,
    selectedSeconds: Int,
): Boolean = !isRunning && !isRinging && remainingTime <= 0L &&
    selectedHours == 0 && selectedMinutes == 0 && selectedSeconds == 0

/** Pure gate for `pomodoro_cancel`: a live or partly-elapsed session exists. */
internal fun pomodoroCancellable(
    isRunning: Boolean,
    remainingTime: Long,
    totalTime: Long,
): Boolean = isRunning || remainingTime < totalTime

/**
 * Pure gate for `music_next`, mirroring the skip-next tails in
 * PlaybackTransport / the music sandbox: the queue must be non-empty and
 * there must be a next item, shuffle, or repeat-all to wrap to.
 */
internal fun musicNextReady(
    queueEmpty: Boolean,
    hasNext: Boolean,
    isShuffleOn: Boolean,
    isRepeatAll: Boolean,
): Boolean = !queueEmpty && (hasNext || isShuffleOn || isRepeatAll)

/**
 * Executes [CustomActionEntity] instances either silently in the background
 * (returning user-facing feedback) or via deep-link navigation.
 */
@Singleton
class ToolActionExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dashboardDao: DashboardDao,
    private val musicDao: MusicDao,
    private val noteDao: NoteDao,
    private val taskDao: TaskDao,
    private val eventDao: EventDao,
    private val clipboardDao: ClipboardDao,
    private val settingsRepository: SettingsRepository,
    private val flashlightRepository: FlashlightRepository,
    // Dagger cannot bind a Kotlin Function0<Set<DevToolId>> (wildcard
    // mismatch), so the gate itself is injected.
    private val spoofGate: SpoofGate,
) {
    suspend fun execute(
        action: CustomActionEntity,
        timerViewModel: TimerViewModel? = null,
        stopwatchViewModel: StopwatchViewModel? = null,
        pomodoroViewModel: PomodoroViewModel? = null,
        musicViewModel: MusicPlayerViewModel? = null,
        recorderViewModel: VoiceRecorderViewModel? = null,
        caffeinateViewModel: CaffeinateViewModel? = null,
    ): ActionExecutionResult {
        val params = ActionParamsPayload.fromJson(action.paramsJson)
        // Known templates own their route (ToolActionRegistry.resolveRoute):
        // the persisted copy can predate a route rename (or come from a
        // backup), and a blank/unfilled-template route can never navigate.
        val resolvedRoute: String? = ToolActionRegistry.resolveRoute(action.actionTypeId, action.toolRoute)
            .takeIf { ToolActionRegistry.isValidRoute(it) }
        // Route-only parameterized templates: the template route is the base
        // route (valid on its own); the executor builds the full route from
        // the stored params so the destination receives the value.
        val route: String? = when (action.actionTypeId) {
            "search_query" -> Screen.Search.createRoute(params.stringValues["query"])
            "downloader_url" -> Screen.MediaDownloader.createRoute(
                params.stringValues["url"]?.trim(),
            )
            else -> resolvedRoute
        }

        // Sandbox gate, before any branch can touch real state: a sandboxed
        // tool must never run silently against real data/hardware (DAO
        // insert, torch, mic, real music library, …). Opening the fixture
        // tool instead is harmless. VM-routed branches gated inside their
        // VMs stay gated — this is a second, uniform line of defence.
        val template = ToolActionRegistry.findById(action.actionTypeId)
        // Race-free check: SpoofGate.sandboxed() reads hot flows that start
        // empty on cold start, so a shortcut tap beating the first snapshot
        // would false-negative. isActive() reads the repository directly.
        val devTool = route?.let { routeToDevTool(it) }
        if (template != null && devTool != null &&
            (template.supportsSilentExecution || template.id in sandboxSideEffectTemplateIds) &&
            spoofGate.isActive(devTool)
        ) {
            val toolName = template?.let { context.getString(it.toolNameRes) }
                ?: context.getString(com.frerox.toolz.R.string.st_Exec_ThisTool)
            return sandboxBlockedResult(
                context.getString(com.frerox.toolz.R.string.st_Exec_DemoModeOpen, toolName),
                route,
            )
        }

        val result: ActionExecutionResult = when (action.actionTypeId) {
            "timer_start_preset" -> {
                val mins = durationMinutes(params)
                val durationMs = mins * 60_000L
                timerViewModel?.startPresetDuration(durationMs)
                ActionExecutionResult(
                    success = timerViewModel != null,
                    feedbackMessage = if (timerViewModel != null) {
                        context.getString(com.frerox.toolz.R.string.st_Exec_StartedTimer, mins)
                    } else {
                        context.getString(com.frerox.toolz.R.string.st_Exec_OpenTimerStart, mins)
                    },
                    navigateRoute = if (timerViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "timer_toggle" -> {
                // TimerViewModel.toggleStartStop() with no duration staged is
                // a silent no-op (it only posts a message the dashboard never
                // shows); don't claim a toggle that did not happen.
                val state = timerViewModel?.uiState?.value
                val nothingToToggle = state != null && timerNothingToToggle(
                    state.isRunning, state.isRinging, state.remainingTime,
                    state.selectedHours, state.selectedMinutes, state.selectedSeconds,
                )
                if (timerViewModel != null && !nothingToToggle) timerViewModel.toggleStartStop()
                ActionExecutionResult(
                    success = timerViewModel != null && !nothingToToggle,
                    feedbackMessage = when {
                        timerViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenTimerRun)
                        nothingToToggle -> context.getString(com.frerox.toolz.R.string.st_Exec_SetTimerFirst)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_ToggledTimer)
                    },
                    navigateRoute = if (timerViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "timer_add_time" -> {
                // addTime() silently refuses when nothing is staged or live
                // (base <= 0 and not running); mirror the timer_toggle gate.
                val mins = durationMinutes(params, "timer_add_time")
                val state = timerViewModel?.uiState?.value
                val nothing = state != null && timerNothingToToggle(
                    state.isRunning, state.isRinging, state.remainingTime,
                    state.selectedHours, state.selectedMinutes, state.selectedSeconds,
                )
                // While ringing, addTime() silently refuses (base <= 0 and not
                // running) — never claim time was added; send them to the timer.
                val ringing = state?.isRinging == true
                if (timerViewModel != null && !nothing && !ringing) {
                    timerViewModel.addTime(mins * 60_000L)
                }
                ActionExecutionResult(
                    success = timerViewModel != null && !nothing && !ringing,
                    feedbackMessage = when {
                        timerViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenTimerRun)
                        ringing -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenTimerRun)
                        nothing -> context.getString(com.frerox.toolz.R.string.st_Exec_SetTimerFirst)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_TimerTimeAdded, mins)
                    },
                    navigateRoute = if (timerViewModel == null || nothing || ringing || action.openToolAfterRun) route else null,
                )
            }
            "timer_cancel" -> {
                val state = timerViewModel?.uiState?.value
                val nothing = state != null && timerNothingToToggle(
                    state.isRunning, state.isRinging, state.remainingTime,
                    state.selectedHours, state.selectedMinutes, state.selectedSeconds,
                )
                if (timerViewModel != null && !nothing) timerViewModel.reset()
                ActionExecutionResult(
                    success = timerViewModel != null && !nothing,
                    feedbackMessage = when {
                        timerViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenTimerRun)
                        nothing -> context.getString(com.frerox.toolz.R.string.st_Exec_SetTimerFirst)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_TimerCancelled)
                    },
                    navigateRoute = if (timerViewModel == null || nothing || action.openToolAfterRun) route else null,
                )
            }
            "pomodoro_start" -> {
                // This action promises "Start focus session": never let its
                // toggle call PAUSE an already-running session. An already-
                // running session is not a run either: success=false +
                // AlreadyRunning receipt (no phantom usage count).
                val alreadyRunning = pomodoroViewModel?.uiState?.value?.isRunning == true
                if (pomodoroViewModel != null && !alreadyRunning) pomodoroViewModel.toggleStartStop()
                pomodoroStartResult(
                    viewModelPresent = pomodoroViewModel != null,
                    alreadyRunning = alreadyRunning,
                    openToolAfterRun = action.openToolAfterRun,
                    route = route,
                    openMessage = context.getString(com.frerox.toolz.R.string.st_Exec_OpenPomodoroRun),
                    alreadyRunningMessage = context.getString(com.frerox.toolz.R.string.st_Exec_PomodoroAlreadyRunning),
                    startedMessage = context.getString(com.frerox.toolz.R.string.st_Exec_PomodoroStarted),
                )
            }
            "pomodoro_cancel" -> {
                val state = pomodoroViewModel?.uiState?.value
                val cancellable = state != null && pomodoroCancellable(
                    state.isRunning, state.remainingTime, state.totalTime,
                )
                if (pomodoroViewModel != null && cancellable) pomodoroViewModel.reset()
                ActionExecutionResult(
                    success = pomodoroViewModel != null && cancellable,
                    feedbackMessage = when {
                        pomodoroViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenPomodoroRun)
                        !cancellable -> context.getString(com.frerox.toolz.R.string.st_Exec_PomodoroNothingToCancel)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_PomodoroCancelled)
                    },
                    navigateRoute = if (pomodoroViewModel == null || !cancellable || action.openToolAfterRun) route else null,
                )
            }
            "stopwatch_toggle" -> {
                stopwatchViewModel?.toggleStartStop()
                ActionExecutionResult(
                    success = stopwatchViewModel != null,
                    feedbackMessage = if (stopwatchViewModel != null) {
                        context.getString(com.frerox.toolz.R.string.st_Exec_ToggledStopwatch)
                    } else {
                        context.getString(com.frerox.toolz.R.string.st_Exec_OpenStopwatchRun)
                    },
                    navigateRoute = if (stopwatchViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "stopwatch_lap" -> {
                // lap() silently rejects laps while paused/stopped (or at
                // zero elapsed); mirror that gate so feedback stays honest.
                val swState = stopwatchViewModel?.uiState?.value
                val lapReady = swState != null && swState.isRunning && swState.elapsedTime > 0L
                if (lapReady) stopwatchViewModel?.lap()
                ActionExecutionResult(
                    success = lapReady,
                    feedbackMessage = when {
                        stopwatchViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenStopwatchRun)
                        !lapReady -> context.getString(com.frerox.toolz.R.string.st_Exec_StopwatchNotRunning)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_LapRecorded)
                    },
                    navigateRoute = if (stopwatchViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "stopwatch_reset" -> {
                val state = stopwatchViewModel?.uiState?.value
                val resettable = state != null &&
                    (state.elapsedTime > 0L || state.isRunning || state.laps.isNotEmpty())
                if (stopwatchViewModel != null && resettable) stopwatchViewModel.reset()
                ActionExecutionResult(
                    success = stopwatchViewModel != null && resettable,
                    feedbackMessage = when {
                        stopwatchViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenStopwatchRun)
                        !resettable -> context.getString(com.frerox.toolz.R.string.st_Exec_StopwatchNothingToReset)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_StopwatchReset)
                    },
                    navigateRoute = if (stopwatchViewModel == null || !resettable || action.openToolAfterRun) route else null,
                )
            }
            "caffeinate_toggle" -> {
                caffeinateViewModel?.toggleService()
                ActionExecutionResult(
                    success = caffeinateViewModel != null,
                    feedbackMessage = if (caffeinateViewModel != null) {
                        context.getString(com.frerox.toolz.R.string.st_Exec_ToggledCaffeinate)
                    } else {
                        context.getString(com.frerox.toolz.R.string.st_Exec_OpenCaffeinateRun)
                    },
                    navigateRoute = if (caffeinateViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "caffeinate_timed" -> {
                val mins = durationMinutes(params, "caffeinate_timed")
                caffeinateViewModel?.startTimed(mins)
                ActionExecutionResult(
                    success = caffeinateViewModel != null,
                    feedbackMessage = if (caffeinateViewModel != null) {
                        context.getString(com.frerox.toolz.R.string.st_Exec_CaffeinateTimed, mins)
                    } else {
                        context.getString(com.frerox.toolz.R.string.st_Exec_OpenCaffeinateRun)
                    },
                    navigateRoute = if (caffeinateViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "music_most_played" -> {
                // Ranked query (totalListenMs DESC, history only) is the
                // queue; a never-played library falls back to the full
                // library so the first track still plays (unclaimed as
                // "most played" by the feedback below).
                val ranked = musicDao.getMostPlayed().first()
                val tracks = ranked.ifEmpty { musicDao.getAllTracks().first() }
                val top = tracks.firstOrNull()
                when {
                    top == null -> ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_NoTracks),
                        navigateRoute = route,
                    )
                    musicViewModel == null -> ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_OpenMusicPlayerRun),
                        navigateRoute = route,
                    )
                    else -> {
                        musicViewModel.playTrack(top, tracks)
                        ActionExecutionResult(
                            success = true,
                            // Selector ranks by totalListenMs; only claim
                            // "most played" when some track actually has
                            // listen history (all-zero falls back to first).
                            feedbackMessage = musicMostPlayedFeedback(
                                hasListenHistory = top.totalListenMs > 0L,
                                mostPlayedMessage = context.getString(
                                    com.frerox.toolz.R.string.st_Exec_PlayingMostPlayed, top.title,
                                ),
                                playingMessage = context.getString(
                                    com.frerox.toolz.R.string.st_Exec_PlayingTrack, top.title,
                                ),
                            ),
                            navigateRoute = if (action.openToolAfterRun) route else null,
                        )
                    }
                }
            }
            "music_toggle" -> {
                // With no library, queue, or current track the transport has
                // nothing to rebuild or toggle — it would no-op silently.
                val musicState = musicViewModel?.uiState?.value
                val libraryEmpty = musicState != null && musicState.currentTrack == null &&
                    musicState.queue.isEmpty() && musicState.tracks.isEmpty()
                if (musicViewModel != null && !libraryEmpty) musicViewModel.togglePlayPause()
                ActionExecutionResult(
                    success = musicViewModel != null && !libraryEmpty,
                    feedbackMessage = when {
                        musicViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenMusicPlayerRun)
                        libraryEmpty -> context.getString(com.frerox.toolz.R.string.st_Exec_NoTracks)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_ToggledMusic)
                    },
                    navigateRoute = if (musicViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "music_shuffle" -> {
                // QueueManager.shuffleRemaining() no-ops unless more than two
                // items remain from the current position; mirror that gate.
                val musicState = musicViewModel?.uiState?.value
                val nothingToShuffle = musicState != null &&
                    musicState.queue.size <= musicState.currentQueueIndex + 2
                if (musicViewModel != null && !nothingToShuffle) musicViewModel.shuffleRemaining()
                ActionExecutionResult(
                    success = musicViewModel != null && !nothingToShuffle,
                    feedbackMessage = when {
                        musicViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenMusicPlayerRun)
                        nothingToShuffle -> context.getString(com.frerox.toolz.R.string.st_Exec_NothingToShuffle)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_ShuffledQueue)
                    },
                    navigateRoute = if (musicViewModel == null || action.openToolAfterRun) route else null,
                )
            }
            "music_next" -> {
                // skipNext() at the tail (repeat off, shuffle off) stays put;
                // mirror that gate so feedback never claims a skip that
                // did not happen.
                val musicState = musicViewModel?.uiState?.value
                val queueEmpty = musicState?.queue?.isEmpty() ?: true
                val hasNext = musicState != null && musicState.queue.isNotEmpty() &&
                    musicState.currentQueueIndex < musicState.queue.lastIndex
                val ready = musicState != null && musicNextReady(
                    queueEmpty = queueEmpty,
                    hasNext = hasNext,
                    isShuffleOn = musicState.isShuffleOn,
                    isRepeatAll = musicState.repeatMode == Player.REPEAT_MODE_ALL,
                )
                if (musicViewModel != null && ready) musicViewModel.skipNext()
                ActionExecutionResult(
                    success = musicViewModel != null && ready,
                    feedbackMessage = when {
                        musicViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenMusicPlayerRun)
                        queueEmpty -> context.getString(com.frerox.toolz.R.string.st_Exec_NoTracks)
                        !ready -> context.getString(com.frerox.toolz.R.string.st_Exec_NoNextTrack)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_SkippedNext)
                    },
                    navigateRoute = if (musicViewModel == null || !ready || action.openToolAfterRun) route else null,
                )
            }
            "recorder_start" -> {
                // Without RECORD_AUDIO the service's start fails silently
                // (exception swallowed there); never claim a recording that
                // did not start. The recorder screen is where permission
                // can be granted, so still navigate there.
                val micGranted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                val recState = recorderViewModel?.uiState?.value
                val alreadyRecording = recState != null && recState.isRecording && !recState.isPaused
                if (recorderViewModel != null && micGranted && !alreadyRecording) {
                    recorderViewModel.startRecording()
                }
                val alreadyRunning =
                    recorderViewModel != null && micGranted && alreadyRecording
                ActionExecutionResult(
                    // Already recording is not a new run: don't count it.
                    success = recorderViewModel != null && micGranted && !alreadyRecording,
                    feedbackMessage = when {
                        recorderViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenRecorderStart)
                        !micGranted -> context.getString(com.frerox.toolz.R.string.st_Exec_MicPermissionNeeded)
                        alreadyRecording -> context.getString(com.frerox.toolz.R.string.st_Exec_AlreadyRecording)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_RecordingStarted)
                    },
                    navigateRoute = route,
                    receiptKind = if (alreadyRunning) {
                        ActionReceiptKind.AlreadyRunning
                    } else if (recorderViewModel != null && micGranted) {
                        ActionReceiptKind.RanSilent
                    } else {
                        ActionReceiptKind.Failed
                    },
                )
            }
            "recorder_stop" -> {
                val recState = recorderViewModel?.uiState?.value
                val recording = recState?.isRecording == true
                if (recorderViewModel != null && recording) recorderViewModel.stopRecording()
                ActionExecutionResult(
                    success = recorderViewModel != null && recording,
                    feedbackMessage = when {
                        recorderViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenRecorderStart)
                        !recording -> context.getString(com.frerox.toolz.R.string.st_Exec_NotRecording)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_RecordingStopped)
                    },
                    navigateRoute = if (recorderViewModel == null || !recording || action.openToolAfterRun) route else null,
                )
            }
            "recorder_pause" -> {
                val recState = recorderViewModel?.uiState?.value
                val recording = recState?.isRecording == true
                val paused = recState?.isPaused == true
                if (recorderViewModel != null && recording) {
                    if (paused) recorderViewModel.resumeRecording() else recorderViewModel.pauseRecording()
                }
                ActionExecutionResult(
                    success = recorderViewModel != null && recording,
                    feedbackMessage = when {
                        recorderViewModel == null -> context.getString(com.frerox.toolz.R.string.st_Exec_OpenRecorderStart)
                        !recording -> context.getString(com.frerox.toolz.R.string.st_Exec_NotRecording)
                        paused -> context.getString(com.frerox.toolz.R.string.st_Exec_RecordingResumed)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_RecordingPaused)
                    },
                    navigateRoute = if (recorderViewModel == null || !recording || action.openToolAfterRun) route else null,
                )
            }
            "flashlight_toggle" -> {
                val next = !flashlightRepository.isOn.value
                val toggled = toggleHardwareTorch(next)
                if (toggled) flashlightRepository.setOn(next)
                ActionExecutionResult(
                    success = toggled,
                    feedbackMessage = when {
                        !toggled -> context.getString(com.frerox.toolz.R.string.st_Exec_CouldntToggleFlashlight)
                        next -> context.getString(com.frerox.toolz.R.string.st_Exec_FlashlightOn)
                        else -> context.getString(com.frerox.toolz.R.string.st_Exec_FlashlightOff)
                    },
                    navigateRoute = if (action.openToolAfterRun) route else null,
                )
            }
            "notepad_new" -> {
                val title = params.stringValues["note_title"]?.trim().orEmpty()
                    .ifEmpty { context.getString(com.frerox.toolz.R.string.st_Exec_QuickNote) }
                noteDao.insertNote(
                    Note(
                        title = title,
                        content = params.stringValues["note_body"] ?: "",
                        color = 0xFFFFF59D.toInt(),
                        timestamp = System.currentTimeMillis(),
                    )
                )
                ActionExecutionResult(
                    success = true,
                    feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CreatedNote, title),
                    navigateRoute = route,
                )
            }
            "passgen_copy" -> {
                val len = passwordLength(params)
                val pw = generateStrongPassword(len)
                // Sensitive clip + timed auto-clear, same as vault copies.
                val copied = runCatching {
                    com.frerox.toolz.util.password.VaultClipboard.copySecret(
                        context, pw,
                        context.getString(com.frerox.toolz.R.string.st_Exec_ClipboardLabel),
                    )
                    true
                }.getOrDefault(false)
                ActionExecutionResult(
                    success = copied,
                    feedbackMessage = if (copied) {
                        context.getString(com.frerox.toolz.R.string.st_Exec_CopiedPassword, len)
                    } else {
                        context.getString(com.frerox.toolz.R.string.st_Exec_CouldntCopyPassword)
                    },
                    navigateRoute = if (action.openToolAfterRun) route else null,
                )
            }
            "todo_add" -> {
                val title = params.stringValues["task_title"]?.trim().orEmpty()
                if (title.isBlank()) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_TaskTitleNeeded),
                        navigateRoute = route,
                    )
                } else {
                    val rowId = try {
                        taskDao.insertTask(TaskEntry(title = title))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        -1L
                    }
                    if (rowId > 0L) {
                        ActionExecutionResult(
                            success = true,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_TaskAdded, title),
                            navigateRoute = if (action.openToolAfterRun) route else null,
                        )
                    } else {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_TaskAddFailed),
                            navigateRoute = route,
                        )
                    }
                }
            }
            "calendar_add_event" -> {
                val title = params.stringValues["event_title"]?.trim().orEmpty()
                if (title.isBlank()) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_EventTitleNeeded),
                        navigateRoute = route,
                    )
                } else {
                    val mins = durationMinutes(params, "calendar_add_event")
                    val start = System.currentTimeMillis() + mins * 60_000L
                    val rowId = try {
                        eventDao.insertEvent(
                            EventEntry(
                                title = title,
                                timestamp = start,
                                endTimestamp = start + 60 * 60_000L,
                                durationMinutes = 60,
                                remindersEnabled = false,
                            ),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        -1L
                    }
                    if (rowId > 0L) {
                        ActionExecutionResult(
                            success = true,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_EventAdded, title),
                            navigateRoute = if (action.openToolAfterRun) route else null,
                        )
                    } else {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_EventAddFailed),
                            navigateRoute = route,
                        )
                    }
                }
            }
            "clipboard_copy_text" -> {
                val text = params.stringValues["text"] ?: ""
                if (text.isBlank()) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_TextNeeded),
                        navigateRoute = route,
                    )
                } else if (copyTextVerifying(text)) {
                    ActionExecutionResult(
                        success = true,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_TextCopied),
                        navigateRoute = if (action.openToolAfterRun) route else null,
                    )
                } else {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntCopy),
                        navigateRoute = route,
                    )
                }
            }
            "clipboard_copy_latest" -> {
                val entry = try {
                    clipboardDao.getLatestEntry()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (entry == null || entry.content.isBlank() || !entry.isTextLike ||
                    entry.isSensitive || entry.isLocked
                ) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_NoCopyableClip),
                        navigateRoute = route,
                    )
                } else if (copyTextVerifying(entry.content)) {
                    ActionExecutionResult(
                        success = true,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_LatestClipCopied),
                        navigateRoute = if (action.openToolAfterRun) route else null,
                    )
                } else {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntCopy),
                        navigateRoute = route,
                    )
                }
            }
            "crypto_sha256" -> {
                val text = params.stringValues["text"] ?: ""
                if (text.isBlank()) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_TextNeeded),
                        navigateRoute = route,
                    )
                } else if (copyTextVerifying(CryptoManager.hashSha256(text))) {
                    ActionExecutionResult(
                        success = true,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_HashCopied),
                        navigateRoute = if (action.openToolAfterRun) route else null,
                    )
                } else {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntCopy),
                        navigateRoute = route,
                    )
                }
            }
            "unit_convert_copy" -> {
                val value = params.stringValues["value"]?.trim().orEmpty()
                val fromUnit = params.stringValues["from_unit"]?.trim().orEmpty()
                val toUnit = params.stringValues["to_unit"]?.trim().orEmpty()
                val typeText = params.stringValues["type"]?.trim().orEmpty()
                val type = runCatching {
                    ConversionType.valueOf(typeText.uppercase())
                }.getOrNull()
                val requestedValue = value.toDoubleOrNull()?.takeIf { it.isFinite() }
                if (type == null || requestedValue == null) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_UnitInvalid),
                        navigateRoute = route,
                    )
                } else {
                    val converter = UnitConverterViewModel()
                    if (fromUnit !in converter.unitsFor(type) || toUnit !in converter.unitsFor(type)) {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_UnitInvalid),
                            navigateRoute = route,
                        )
                    } else {
                        converter.onTypeChange(type)
                        converter.onFromUnitChange(fromUnit)
                        converter.onToUnitChange(toUnit)
                        converter.onInputValueChange(value)
                        val convState = converter.uiState.value
                        // The converter's input filter silently drops '-',
                        // 'e' and letters, so what was typed may not be what
                        // got converted. Read back and require the parsed
                        // value to match the request exactly (finite in and
                        // out) instead of copying a mangled conversion.
                        val readBackValue = convState.inputValue.toDoubleOrNull()
                        val parsedOutput = convState.outputValue.toDoubleOrNull()
                        if (readBackValue == null || !readBackValue.isFinite() ||
                            readBackValue != requestedValue ||
                            parsedOutput == null || !parsedOutput.isFinite()
                        ) {
                            ActionExecutionResult(
                                success = false,
                                feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_UnitInvalid),
                                navigateRoute = route,
                            )
                        } else if (copyTextVerifying(
                                "${convState.inputValue} $fromUnit = ${convState.outputValue} $toUnit",
                            )
                        ) {
                            ActionExecutionResult(
                                success = true,
                                feedbackMessage = context.getString(
                                    if (convState.isApproximate) {
                                        com.frerox.toolz.R.string.st_Exec_UnitCopiedApprox
                                    } else {
                                        com.frerox.toolz.R.string.st_Exec_UnitCopied
                                    },
                                ),
                                navigateRoute = if (action.openToolAfterRun) route else null,
                            )
                        } else {
                            ActionExecutionResult(
                                success = false,
                                feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntCopy),
                                navigateRoute = route,
                            )
                        }
                    }
                }
            }
            "qr_generate_save" -> {
                val payload = params.stringValues["payload"] ?: ""
                if (payload.isBlank()) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_QrPayloadNeeded),
                        navigateRoute = route,
                    )
                } else {
                    val saved = try {
                        saveQrCodeImage(payload)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    if (saved) {
                        ActionExecutionResult(
                            success = true,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_QrSaved),
                            navigateRoute = if (action.openToolAfterRun) route else null,
                        )
                    } else {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_QrSaveFailed),
                            navigateRoute = route,
                        )
                    }
                }
            }
            "calculator_eval_copy" -> {
                // No CalculatorViewModel reaches the executor (dashboard
                // passes six VMs), so evaluate directly with the engine:
                // fresh-state defaults (DEG, no variables, NORM format).
                val expression = params.stringValues["expression"]?.trim().orEmpty()
                if (expression.isBlank()) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_ExpressionNeeded),
                        navigateRoute = route,
                    )
                } else {
                    val result = evaluateExpressionDirect(expression)
                    if (result == null) {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntEvaluate),
                            navigateRoute = route,
                        )
                    } else if (copyTextVerifying(result)) {
                        ActionExecutionResult(
                            success = true,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_ResultCopied, result),
                            navigateRoute = if (action.openToolAfterRun) route else null,
                        )
                    } else {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntCopy),
                            navigateRoute = route,
                        )
                    }
                }
            }
            "worldclock_add_zone" -> {
                val rawZone = params.stringValues["zone_id"]?.trim().orEmpty()
                val canonical = rawZone.takeIf { it.isNotBlank() }?.let {
                    WorldClockZones.canonicalZoneId(it)
                }
                // Single-component ids (UTC/GMT/Z) canonicalize fine but the
                // repository silently drops them — fail honestly up front.
                if (canonical == null || !canonical.contains('/')) {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_ZoneInvalid, rawZone),
                        navigateRoute = route,
                    )
                } else {
                    try {
                        settingsRepository.addWorldClockZone(canonical)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // The postcondition read below stays the verdict.
                    }
                    val zones = try {
                        settingsRepository.worldClockZones.first()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptySet()
                    }
                    if (canonical in zones) {
                        ActionExecutionResult(
                            success = true,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_ZoneAdded, canonical),
                            navigateRoute = if (action.openToolAfterRun) route else null,
                        )
                    } else {
                        ActionExecutionResult(
                            success = false,
                            feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_ZoneAddFailed, canonical),
                            navigateRoute = route,
                        )
                    }
                }
            }
            "search_query" -> ActionExecutionResult(
                success = true,
                feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_OpenedAction, action.title),
                navigateRoute = route,
                receiptKind = ActionReceiptKind.OpenedTool,
            )
            "downloader_url" -> {
                val url = params.stringValues["url"]?.trim().orEmpty()
                ActionExecutionResult(
                    success = true,
                    feedbackMessage = if (url.isNotBlank()) {
                        context.getString(com.frerox.toolz.R.string.st_Exec_DownloaderOpened)
                    } else {
                        context.getString(com.frerox.toolz.R.string.st_Exec_OpenedAction, action.title)
                    },
                    navigateRoute = route,
                    receiptKind = ActionReceiptKind.OpenedTool,
                )
            }
            else -> {
                // Navigation-only templates (todo_open, scanner_open, …) and
                // unknown ids restored from newer backups land here. Never
                // claim success for a route that cannot navigate anywhere;
                // the fallback itself (open the tool) stays the degradation.
                if (route != null) {
                    ActionExecutionResult(
                        success = true,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_OpenedAction, action.title),
                        navigateRoute = route,
                        // Kept success=true for telemetry compat, but the
                        // receipt says honestly that nothing ran silently.
                        receiptKind = ActionReceiptKind.OpenedTool,
                    )
                } else {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = context.getString(com.frerox.toolz.R.string.st_Exec_CouldntOpenAction, action.title),
                        navigateRoute = null,
                    )
                }
            }
        }
        // Count only runs that actually did something, and never let the
        // bookkeeping write fail an action that already succeeded.
        if (result.success) {
            try {
                dashboardDao.recordActionRun(action.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort telemetry; the action itself already ran.
            }
        }
        return result
    }

    // Defaults/ranges come from the registry spec (single source of truth)
    // so a template change cannot leave the executor coercing to stale values.
    private fun durationMinutes(
        params: ActionParamsPayload,
        templateId: String = "timer_start_preset",
    ): Int {
        val spec = ToolActionRegistry.findById(templateId)?.params
            ?.filterIsInstance<ActionParamSpec.DurationMinutes>()?.firstOrNull()
        return params.coercedInt(
            spec?.key ?: "minutes", spec?.defaultMinutes ?: 5,
            min = spec?.minMinutes ?: 1, max = spec?.maxMinutes ?: 180,
        )
    }

    private fun passwordLength(params: ActionParamsPayload): Int {
        val spec = ToolActionRegistry.findById("passgen_copy")?.params
            ?.filterIsInstance<ActionParamSpec.IntRangeValue>()?.firstOrNull()
        return params.coercedInt(
            spec?.key ?: "length", spec?.defaultValue ?: 16,
            min = spec?.min ?: 8, max = spec?.max ?: 32,
        )
    }

    /**
     * Copies [text], then verifies by reading the primary clip back.
     *
     * The clipboard read cache can lag the set, so a single immediate read
     * false-negatives ("Couldn't copy" right after a successful set): poll
     * up to 3 retries × 50ms before judging. After retries, a non-null but
     * different read is an honest failure, while a null read (background
     * restriction makes the clip unreadable) trusts the throw-free set —
     * matching the passgen precedent.
     */
    private suspend fun copyTextVerifying(text: String): Boolean {
        val clipboard = runCatching {
            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        }.getOrNull() ?: return false
        val setOk = runCatching {
            clipboard.setPrimaryClip(
                ClipData.newPlainText(
                    context.getString(com.frerox.toolz.R.string.st_Exec_ClipboardTextLabel),
                    text,
                ),
            )
        }.isSuccess
        if (!setOk) return false

        fun readBack(): String? = runCatching {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()

        var read = readBack()
        var retries = 0
        while (read != text && retries < 3) {
            delay(50L)
            retries++
            read = readBack()
        }
        return read == null || read == text
    }

    /**
     * Direct engine evaluation with fresh calculator defaults (DEG, empty
     * variables, NORM/4-digit format — the CalculatorState defaults), for
     * headless calls where no CalculatorViewModel is passed in. Returns the
     * clipboard-ready result text, or null when the expression is invalid.
     */
    private fun evaluateExpressionDirect(expression: String): String? {
        val text = expression.trim()
        if (text.isBlank()) return null
        val open = text.count { it == '(' }
        val close = text.count { it == ')' }
        val balanced = text + ")".repeat(maxOf(0, open - close))
        return try {
            val value = Engine.evaluate(balanced, AngleUnit.DEG, mutableMapOf<String, Value>())
            CalcFmt.toClipboard(
                CalcFmt.display(value, FormatKind.NORM, 4, true).plain,
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Generates a QR bitmap and saves it to MediaStore, mirroring QRViewModel.saveQrCode. */
    private suspend fun saveQrCodeImage(payload: String): Boolean = withContext(Dispatchers.IO) {
        val bitmap = QREngine.generate(payload) ?: return@withContext false
        val filename = "QR_${System.currentTimeMillis()}.png"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Toolz")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: return@withContext false
        val streamed = runCatching {
            resolver.openOutputStream(uri).use { stream ->
                stream?.let { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }.getOrNull() ?: false
        if (!streamed) {
            // Don't orphan the pending MediaStore row on a failed write.
            runCatching { resolver.delete(uri, null, null) }
            return@withContext false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
            val updatedRows = resolver.update(uri, contentValues, null, null)
            if (updatedRows != 1) {
                runCatching { resolver.delete(uri, null, null) }
                return@withContext false
            }
        }
        true
    }

    private fun toggleHardwareTorch(enable: Boolean): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(cameraId, enable)
            true
        }.getOrDefault(false)
    }

    private fun generateStrongPassword(length: Int): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*"
        val rng = SecureRandom()
        return buildString(length) {
            repeat(length) {
                append(chars[rng.nextInt(chars.length)])
            }
        }
    }
}
