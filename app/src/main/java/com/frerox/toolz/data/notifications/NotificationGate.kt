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

package com.frerox.toolz.data.notifications

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.frerox.toolz.service.NotificationVaultService
import com.frerox.toolz.util.shizuku.ShizukuHelper

/**
 * Single source of truth for Notification Vault capture readiness.
 *
 * Standard Android NotificationListenerService works out of the box once the
 * user grants Notification Access. When Shizuku, Sui, or Root is available and
 * enabled in Privileged Access settings, Toolz can also grant the listener
 * automatically without leaving the app and sync/dismiss active notifications.
 */
object NotificationGate {

    enum class Status {
        /** User paused Notification Vault capture in Toolz. */
        PAUSED,
        /** Listener enabled and privileged backend (Shizuku/Sui/Root) ready. */
        ACTIVE_PRIVILEGED,
        /** Listener enabled in standard unprivileged mode. */
        ACTIVE_STANDARD,
        /** Notification Access permission not granted yet. */
        SETUP_REQUIRED,
    }

    data class Capabilities(
        val privilegedMasterEnabled: Boolean = true,
        val privilegedNotificationsEnabled: Boolean = true,
        val shizukuInstalled: Boolean = false,
        val shizukuRunning: Boolean = false,
        val shizukuAuthorized: Boolean = false,
        val isSui: Boolean = false,
        val isRootMode: Boolean = false,
        val rootSuAvailable: Boolean = false,
        val backendMode: ShizukuHelper.BackendMode = ShizukuHelper.BackendMode.NONE,
        val listenerEnabled: Boolean = false,
        val serviceConnected: Boolean = false,
    ) {
        val hasPrivilegedBackend: Boolean
            get() = privilegedMasterEnabled &&
                privilegedNotificationsEnabled &&
                (shizukuAuthorized || rootSuAvailable)
    }

    fun capabilities(
        context: Context,
        privilegedNotificationsEnabled: Boolean = true,
    ): Capabilities {
        ShizukuHelper.init(context)
        val installed = ShizukuHelper.isInstalled(context)
        val running = ShizukuHelper.isRunning()
        val authorized = running && ShizukuHelper.isAuthorized()
        return Capabilities(
            privilegedMasterEnabled = ShizukuHelper.masterEnabled,
            privilegedNotificationsEnabled = privilegedNotificationsEnabled,
            shizukuInstalled = installed,
            shizukuRunning = running,
            shizukuAuthorized = authorized,
            isSui = running && ShizukuHelper.isSui(),
            isRootMode = running && ShizukuHelper.isRootMode(),
            rootSuAvailable = ShizukuHelper.isRootBinaryAvailable(),
            backendMode = ShizukuHelper.backendMode(),
            listenerEnabled = isListenerEnabled(context),
            serviceConnected = NotificationVaultService.isConnected.value,
        )
    }

    fun evaluate(
        context: Context,
        vaultEnabled: Boolean,
        privilegedNotificationsEnabled: Boolean = true,
    ): Status {
        if (!vaultEnabled) return Status.PAUSED
        val caps = capabilities(context, privilegedNotificationsEnabled)
        return when {
            !caps.listenerEnabled -> Status.SETUP_REQUIRED
            caps.hasPrivilegedBackend -> Status.ACTIVE_PRIVILEGED
            else -> Status.ACTIVE_STANDARD
        }
    }

    fun isListenerEnabled(context: Context): Boolean {
        return try {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            if (enabledPackages.contains(context.packageName)) return true
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            val component = ComponentName(context, NotificationVaultService::class.java)
            flat.contains(component.flattenToString()) || flat.contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun listenerSettingsIntent(): Intent = Intent(
        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun shizukuInstallIntent(): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://shizuku.rikka.app/download/"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appDetailsIntent(context: Context): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun allowListenerCommand(context: Context): String {
        val component = ComponentName(context, NotificationVaultService::class.java)
        return "cmd notification allow_listener ${component.flattenToString()}"
    }

    fun disallowListenerCommand(context: Context): String {
        val component = ComponentName(context, NotificationVaultService::class.java)
        return "cmd notification disallow_listener ${component.flattenToString()}"
    }
}
