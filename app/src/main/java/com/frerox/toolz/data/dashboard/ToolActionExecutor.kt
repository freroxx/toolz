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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import com.frerox.toolz.data.music.MusicDao
import com.frerox.toolz.data.notepad.Note
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.repository.FlashlightRepository
import com.frerox.toolz.ui.screens.focus.CaffeinateViewModel
import com.frerox.toolz.ui.screens.media.MusicPlayerViewModel
import com.frerox.toolz.ui.screens.sensors.VoiceRecorderViewModel
import com.frerox.toolz.ui.screens.time.PomodoroViewModel
import com.frerox.toolz.ui.screens.time.StopwatchViewModel
import com.frerox.toolz.ui.screens.time.TimerViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

data class ActionExecutionResult(
    val success: Boolean,
    val feedbackMessage: String,
    val navigateRoute: String? = null,
)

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
        dashboardDao.recordActionRun(action.id)
        val params = ActionParamsPayload.fromJson(action.paramsJson)

        val result: ActionExecutionResult = when (action.actionTypeId) {
            "timer_start_preset" -> {
                val mins = (params.intValues["minutes"] ?: 5).coerceIn(1, 180)
                val durationMs = mins * 60_000L
                timerViewModel?.startPresetDuration(durationMs)
                ActionExecutionResult(
                    success = timerViewModel != null,
                    feedbackMessage = "Started ${mins}m timer",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "timer_toggle" -> {
                timerViewModel?.toggleStartStop()
                ActionExecutionResult(
                    success = timerViewModel != null,
                    feedbackMessage = "Toggled timer",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "pomodoro_start" -> {
                pomodoroViewModel?.toggleStartStop()
                ActionExecutionResult(
                    success = pomodoroViewModel != null,
                    feedbackMessage = "Pomodoro updated",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "stopwatch_toggle" -> {
                stopwatchViewModel?.toggleStartStop()
                ActionExecutionResult(
                    success = stopwatchViewModel != null,
                    feedbackMessage = "Toggled stopwatch",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "stopwatch_lap" -> {
                stopwatchViewModel?.lap()
                ActionExecutionResult(
                    success = stopwatchViewModel != null,
                    feedbackMessage = "Recorded lap",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "caffeinate_toggle" -> {
                caffeinateViewModel?.toggleService()
                ActionExecutionResult(
                    success = caffeinateViewModel != null,
                    feedbackMessage = "Toggled Caffeinate",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "music_most_played" -> {
                val tracks = musicDao.getAllTracks().first()
                val top = tracks.maxByOrNull { it.totalListenMs } ?: tracks.firstOrNull()
                if (top != null && musicViewModel != null) {
                    musicViewModel.playTrack(top, tracks)
                    ActionExecutionResult(
                        success = true,
                        feedbackMessage = "Playing ${top.title}",
                        navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                    )
                } else {
                    ActionExecutionResult(
                        success = false,
                        feedbackMessage = "No tracks in library",
                        navigateRoute = action.toolRoute,
                    )
                }
            }
            "music_toggle" -> {
                musicViewModel?.togglePlayPause()
                ActionExecutionResult(
                    success = musicViewModel != null,
                    feedbackMessage = "Toggled music playback",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "music_shuffle" -> {
                musicViewModel?.shuffleRemaining()
                ActionExecutionResult(
                    success = musicViewModel != null,
                    feedbackMessage = "Shuffled queue",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "recorder_start" -> {
                recorderViewModel?.startRecording()
                ActionExecutionResult(
                    success = true,
                    feedbackMessage = "Recording started",
                    navigateRoute = action.toolRoute,
                )
            }
            "flashlight_toggle" -> {
                val next = !flashlightRepository.isOn.value
                val toggled = toggleHardwareTorch(next)
                if (toggled) flashlightRepository.setOn(next)
                ActionExecutionResult(
                    success = toggled,
                    feedbackMessage = if (next) "Flashlight on" else "Flashlight off",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            "notepad_new" -> {
                val title = params.stringValues["note_title"]?.trim().orEmpty().ifEmpty { "Quick Note" }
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
                    feedbackMessage = "Created \"$title\"",
                    navigateRoute = action.toolRoute,
                )
            }
            "passgen_copy" -> {
                val len = (params.intValues["length"] ?: 16).coerceIn(8, 32)
                val pw = generateStrongPassword(len)
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Toolz Password", pw))
                ActionExecutionResult(
                    success = true,
                    feedbackMessage = "Copied ${len}-char password",
                    navigateRoute = if (action.openToolAfterRun) action.toolRoute else null,
                )
            }
            else -> {
                ActionExecutionResult(
                    success = true,
                    feedbackMessage = "Opened ${action.title}",
                    navigateRoute = action.toolRoute,
                )
            }
        }
        return result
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
