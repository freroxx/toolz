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

package com.frerox.toolz.ui.screens.livingframes

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.util.NotificationHelper
import com.frerox.toolz.widget.livingframes.LivingFramesImportCancelReceiver

/**
 * Process-local cancel flag for the notification action. The import runs in
 * the same process as the UI, and the importer reports progress per frame, so
 * the callback observes this quickly without exposing the ViewModel to a
 * broadcast receiver.
 */
object LivingFramesImportCancellation {
    @Volatile private var requested = false

    fun request() {
        requested = true
    }

    fun reset() {
        requested = false
    }

    /** Non-consuming peek at the flag. */
    fun peek(): Boolean = requested

    /** Returns true once, then clears the flag. */
    fun consume(): Boolean {
        if (!requested) return false
        requested = false
        return true
    }
}

/**
 * Ongoing progress notification for Living Widget imports. The dialog can be
 * hidden so the user can keep customizing; this keeps progress visible and
 * gives them a cancel action from outside the app.
 */
object LivingFramesImportNotifications {

    fun contentIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0x1F1,
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_NAVIGATE_TO, Screen.LivingWidgets.route)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun cancelIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0x1F2,
            Intent(context, LivingFramesImportCancelReceiver::class.java).apply {
                action = LivingFramesImportCancelReceiver.ACTION_CANCEL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /**
     * The ongoing progress notification (content intent + Cancel action)
     * for the import worker's foreground service.
     */
    fun progressNotification(context: Context, label: String, pct: Int): android.app.Notification {
        try {
            NotificationHelper.createAllChannels(context)
        } catch (_: Exception) {
        }
        return NotificationHelper.progressBuilder(
            context,
            NotificationHelper.CHANNEL_LIVING_FRAMES_IMPORT,
            context.getString(R.string.lw_notification_title),
            label,
            pct.coerceIn(0, 100)
        )
            .setOngoing(true)
            .setContentIntent(contentIntent(context))
            .addAction(
                0,
                context.getString(R.string.lw_notification_cancel),
                cancelIntent(context)
            )
            .build()
    }
}
