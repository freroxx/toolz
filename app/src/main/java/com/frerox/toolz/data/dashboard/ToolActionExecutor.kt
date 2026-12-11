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
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import com.frerox.toolz.data.music.MusicDao
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.repository.FlashlightRepository
import com.frerox.toolz.ui.screens.developer.components.routeToDevTool
import com.frerox.toolz.ui.screens.focus.CaffeinateViewModel
import com.frerox.toolz.ui.screens.media.MusicPlayerViewModel
import com.frerox.toolz.ui.screens.sensors.VoiceRecorderViewModel
import com.frerox.toolz.ui.screens.time.PomodoroViewModel
import com.frerox.toolz.ui.screens.time.StopwatchViewModel
import com.frerox.toolz.ui.screens.time.TimerViewModel
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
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
 * Executes [CustomActionEntity] instances either silently in the background
 * (returning user-facing feedback) or via deep-link navigation.
 */
@Singleton
class ToolActionExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dashboardDao: DashboardDao,
    private val musicDao: MusicDao,
    private val noteDao: NoteDao,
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
        val route: String? = ToolActionRegistry.resolveRoute(action.actionTypeId, action.toolRoute)
            .takeIf { ToolActionRegistry.isValidRoute(it) }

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
                val nothingToToggle = state != null && !state.isRunning && !state.isRinging &&
                    state.remainingTime <= 0L &&
                    state.selectedHours == 0 && state.selectedMinutes == 0 && state.selectedSeconds == 0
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
            "music_most_played" -> {
                val tracks = musicDao.getAllTracks().first()
                val top = tracks.maxByOrNull { it.totalListenMs } ?: tracks.firstOrNull()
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
                        content = "",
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
    private fun durationMinutes(params: ActionParamsPayload): Int {
        val spec = ToolActionRegistry.findById("timer_start_preset")?.params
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
