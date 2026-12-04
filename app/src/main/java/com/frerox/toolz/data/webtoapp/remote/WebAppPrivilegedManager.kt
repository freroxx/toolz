/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.remote

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.shizuku.ShizukuHelper
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PrivilegedAccessStatus(
    val masterEnabled: Boolean,
    val toolEnabled: Boolean,
    val backendMode: ShizukuHelper.BackendMode,
    val shizukuInstalled: Boolean,
    val shizukuRunning: Boolean,
    val shizukuAuthorized: Boolean,
    val rootAvailable: Boolean,
) {
    val isPrivilegedReady: Boolean
        get() = masterEnabled && toolEnabled && (shizukuAuthorized || backendMode == ShizukuHelper.BackendMode.ROOT_SU)

    val displayLabel: String
        get() = when {
            !masterEnabled -> "Disabled in Settings"
            !toolEnabled -> "Disabled for Web to App"
            backendMode == ShizukuHelper.BackendMode.SUI -> "Sui (Root)"
            backendMode == ShizukuHelper.BackendMode.SHIZUKU_ROOT -> "Shizuku (Root)"
            backendMode == ShizukuHelper.BackendMode.SHIZUKU_ADB && shizukuAuthorized -> "Shizuku (ADB)"
            backendMode == ShizukuHelper.BackendMode.SHIZUKU_ADB -> "Shizuku (Needs Permission)"
            backendMode == ShizukuHelper.BackendMode.ROOT_SU -> "Root (su)"
            else -> "Standard Mode"
        }
}

@Singleton
class WebAppPrivilegedManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shellExecutor: ShizukuShellExecutor,
    private val settingsRepository: SettingsRepository,
) {
    private val pkgRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

    val manageablePermissions = listOf(
        Manifest.permission.CAMERA to "Camera",
        Manifest.permission.RECORD_AUDIO to "Microphone",
        Manifest.permission.ACCESS_FINE_LOCATION to "Location",
        Manifest.permission.POST_NOTIFICATIONS to "Notifications",
    )

    fun getStatus(): PrivilegedAccessStatus {
        ShizukuHelper.init(context)
        ShizukuHelper.refreshStates()
        val master = ShizukuHelper.masterEnabled
        val toolOn = runBlocking { settingsRepository.privilegedWebToAppEnabled.first() }
        val running = ShizukuHelper.isRunningRaw()
        val auth = ShizukuHelper.isAuthorizedRaw()
        val installed = ShizukuHelper.isInstalledRaw(context)
        val rootAvail = ShizukuHelper.isRootBinaryAvailableRaw()
        val mode = ShizukuHelper.backendModeRaw()
        return PrivilegedAccessStatus(
            masterEnabled = master,
            toolEnabled = toolOn,
            backendMode = mode,
            shizukuInstalled = installed,
            shizukuRunning = running,
            shizukuAuthorized = auth,
            rootAvailable = rootAvail,
        )
    }

    fun requestShizukuPermission() {
        ShizukuHelper.requestPermission(4646)
    }

    suspend fun installApkPrivileged(apkFile: File): Result<String> = withContext(Dispatchers.IO) {
        if (!getStatus().isPrivilegedReady) {
            return@withContext Result.failure(IllegalStateException("Privileged access is not ready"))
        }
        if (!apkFile.exists()) {
            return@withContext Result.failure(IllegalArgumentException("APK file not found"))
        }
        // Stage in externalCacheDir so both UID 2000 (Shizuku ADB) and UID 0 (Root/Sui) can read it.
        val stageDir = context.externalCacheDir ?: context.cacheDir
        val staged = File(stageDir, "toolz_install_${System.currentTimeMillis()}.apk")
        try {
            apkFile.copyTo(staged, overwrite = true)
            val safePath = staged.absolutePath.replace("'", "'\\''")
            val res = shellExecutor.executeForResult("pm install -r -d '$safePath'", timeoutMs = 45_000L)
            if (res.isSuccess && res.stdout.contains("Success", ignoreCase = true)) {
                Result.success("Installed silently")
            } else {
                val msg = res.stderr.ifBlank { res.stdout }.ifBlank { "pm install failed (exit ${res.exitCode})" }
                Result.failure(IllegalStateException(msg))
            }
        } finally {
            staged.delete()
        }
    }

    suspend fun uninstallAppPrivileged(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        if (!pkgRegex.matches(packageName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
        }
        if (!getStatus().isPrivilegedReady) {
            return@withContext Result.failure(IllegalStateException("Privileged access is not ready"))
        }
        val res = shellExecutor.executeForResult("pm uninstall $packageName", timeoutMs = 20_000L)
        if (res.isSuccess) Result.success("Uninstalled $packageName")
        else Result.failure(IllegalStateException(res.stderr.ifBlank { res.stdout }.ifBlank { "Uninstall failed" }))
    }

    suspend fun forceStopApp(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        if (!pkgRegex.matches(packageName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
        }
        if (!getStatus().isPrivilegedReady) {
            return@withContext Result.failure(IllegalStateException("Privileged access is not ready"))
        }
        val res = shellExecutor.executeForResult("am force-stop $packageName")
        if (res.isSuccess) Result.success("Force-stopped $packageName")
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Force-stop failed" }))
    }

    suspend fun clearAppData(packageName: String): Result<String> = withContext(Dispatchers.IO) {
        if (!pkgRegex.matches(packageName)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
        }
        if (!getStatus().isPrivilegedReady) {
            return@withContext Result.failure(IllegalStateException("Privileged access is not ready"))
        }
        val res = shellExecutor.executeForResult("pm clear $packageName")
        if (res.isSuccess) Result.success("Cleared app data for $packageName")
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "Clear data failed" }))
    }

    suspend fun setPermission(packageName: String, permission: String, grant: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            if (!pkgRegex.matches(packageName)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
            }
            if (manageablePermissions.none { it.first == permission }) {
                return@withContext Result.failure(IllegalArgumentException("Unsupported permission"))
            }
            if (!getStatus().isPrivilegedReady) {
                return@withContext Result.failure(IllegalStateException("Privileged access is not ready"))
            }
            val verb = if (grant) "grant" else "revoke"
            val res = shellExecutor.executeForResult("pm $verb $packageName $permission")
            if (res.isSuccess) Result.success("${if (grant) "Granted" else "Revoked"} ${permission.substringAfterLast('.')}")
            else Result.failure(IllegalStateException(res.stderr.ifBlank { "Permission update failed" }))
        }

    fun getPermissionStates(packageName: String): Map<String, Boolean> {
        val pm = context.packageManager
        return manageablePermissions.associate { (perm, _) ->
            perm to (runCatching { pm.checkPermission(perm, packageName) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false))
        }
    }
}
