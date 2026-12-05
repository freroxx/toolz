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
import android.util.Log
import com.frerox.toolz.data.purgeshot.PurgeShotHandler
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Receives the delete intent of the PurgeShot prompt notification.
 *
 * In strict mode swiping the notification away is not a decision, so this
 * re-surfaces the prompt. [PurgeShotHandler.scheduleStrictReshow] re-checks
 * strict mode and the persisted pending queue, so this is a no-op when strict
 * mode is off or the screenshot was already resolved.
 */
@AndroidEntryPoint
class PurgeShotPromptDismissReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "com.frerox.toolz.PURGESHOT_PROMPT_DISMISSED"
        private const val TAG = "PurgeShotPromptDismiss"
    }

    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        Log.i(TAG, "Prompt notification dismissed without a choice")
        PurgeShotHandler.scheduleStrictReshow(
            context = context,
            settingsRepository = settingsRepository,
            reason = "prompt notification dismissed",
        )
    }
}
