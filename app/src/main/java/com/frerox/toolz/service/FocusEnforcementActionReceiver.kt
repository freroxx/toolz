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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles safe escape actions from the Focus Flow enforcement notification so users can pause
 * blocking or stop a focus session from the notification shade at any time.
 */
@AndroidEntryPoint
class FocusEnforcementActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    companion object {
        const val ACTION_PAUSE_5M = "com.frerox.toolz.action.FOCUS_PAUSE_5M"
        const val ACTION_STOP_SESSION = "com.frerox.toolz.action.FOCUS_STOP_SESSION"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            ACTION_PAUSE_5M -> {
                FocusEnforcementState.snoozeAll(FocusEnforcementState.DEFAULT_SNOOZE_DURATION_MS)
            }
            ACTION_STOP_SESSION -> {
                FocusEnforcementState.setSessionActive(false)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
                    try {
                        settingsRepository.setFocusFlowSessionActive(false)
                    } catch (_: Exception) {
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
