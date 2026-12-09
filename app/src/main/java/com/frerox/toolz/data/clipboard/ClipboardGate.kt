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

package com.frerox.toolz.data.clipboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.frerox.toolz.util.shizuku.ShizukuHelper

/**
 * Single source of truth for clipboard capture readiness.
 *
 * Android 10+ blocks background clipboard reads: `getPrimaryClip()` returns
 * real data only to the foreground app or the default IME. The clipboard
 * service checks the calling UID, so the `android:read_clipboard` app-op
 * granted to Toolz's own UID does not unlock background reads. The only
 * background path is Shizuku's user service, which calls `IClipboard`
 * directly as the shell user (UID 2000). Shizuku authorization is therefore
 * required for background capture. Accessibility services do NOT grant
 * clipboard access and are not offered as a capture path. Without Shizuku
 * the tool still works while Toolz is in the foreground, plus manual paste,
 * share target, ACTION_PROCESS_TEXT and the QS popup.
 */
object ClipboardGate {

    enum class Status {
        /** User paused monitoring in Toolz settings. */
        PAUSED,
        /** Background capture through Shizuku's user service (shell UID). */
        ACTIVE_SHIZUKU,
        /** No background capability; foreground/manual/share capture still works. */
        FOREGROUND_ONLY,
        /** First run: onboarding has not been completed yet. */
        SETUP_REQUIRED,
    }

    enum class CaptureMode { BACKGROUND_SHIZUKU, FOREGROUND }

    data class Capabilities(
        val privilegedMasterEnabled: Boolean = true,
        val shizukuInstalled: Boolean = false,
        val shizukuRunning: Boolean = false,
        val shizukuAuthorized: Boolean = false,
        val isSui: Boolean = false,
        val isRootMode: Boolean = false,
        val rootSuAvailable: Boolean = false,
        val backendMode: ShizukuHelper.BackendMode = ShizukuHelper.BackendMode.NONE,
        val onboardingSeen: Boolean = false,
    ) {
        val backgroundCapable: Boolean get() = shizukuAuthorized
        val preferredMode: CaptureMode
            get() = if (shizukuAuthorized) CaptureMode.BACKGROUND_SHIZUKU else CaptureMode.FOREGROUND
    }

    fun capabilities(context: Context, onboardingSeen: Boolean): Capabilities {
        ShizukuHelper.init(context)
        val installed = ShizukuHelper.isInstalled(context)
        val running = ShizukuHelper.isRunning()
        val authorized = running && ShizukuHelper.isAuthorized()
        return Capabilities(
            privilegedMasterEnabled = ShizukuHelper.masterEnabled,
            shizukuInstalled = installed,
            shizukuRunning = running,
            shizukuAuthorized = authorized,
            isSui = running && ShizukuHelper.isSui(),
            isRootMode = running && ShizukuHelper.isRootMode(),
            rootSuAvailable = ShizukuHelper.isRootBinaryAvailable(),
            backendMode = ShizukuHelper.backendMode(),
            onboardingSeen = onboardingSeen,
        )
    }

    fun evaluate(
        context: Context,
        monitoringEnabled: Boolean,
        onboardingSeen: Boolean = true,
    ): Status {
        if (!monitoringEnabled) return Status.PAUSED
        val caps = capabilities(context, onboardingSeen)
        return when {
            caps.shizukuAuthorized -> Status.ACTIVE_SHIZUKU
            !caps.onboardingSeen -> Status.SETUP_REQUIRED
            else -> Status.FOREGROUND_ONLY
        }
    }

    /**
     * True when Toolz can read the clipboard without being the focused app.
     * Only Shizuku authorization qualifies: it is the sole path that calls
     * the clipboard service as the shell user instead of Toolz's own UID.
     */
    @Suppress("UNUSED_PARAMETER")
    fun canCaptureInBackground(context: Context): Boolean = ShizukuHelper.isAuthorized()

    fun shizukuInstallIntent(): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://shizuku.rikka.app/download/"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun appDetailsIntent(context: Context): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
