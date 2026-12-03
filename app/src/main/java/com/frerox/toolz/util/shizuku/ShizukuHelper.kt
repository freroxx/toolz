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

package com.frerox.toolz.util.shizuku

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import rikka.sui.Sui
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object ShizukuHelper {

    enum class BackendMode {
        /** Sui Magisk/KernelSU/APatch module running inside system_server (UID 0). */
        SUI,
        /** Shizuku daemon running with root privileges (UID 0). */
        SHIZUKU_ROOT,
        /** Shizuku daemon running via ADB / Wireless Debugging (UID 2000). */
        SHIZUKU_ADB,
        /** Device is rooted with `su` binary available, without Sui/Shizuku active. */
        ROOT_SU,
        /** Neither Shizuku, Sui, nor root is available. */
        NONE,
    }

    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE_AUTH = 4646

    private val initialized = AtomicBoolean(false)

    /**
     * Global kill-switch controlled from Settings → Shizuku, Sui & Root.
     * When false, all privileged access APIs report unavailable/unauthorized
     * so every compatible tool cleanly falls back to unprivileged mode.
     */
    @Volatile
    var masterEnabled: Boolean = true
        set(value) {
            field = value
            refreshStates()
        }

    private val _binderAlive = MutableStateFlow(false)
    val binderAlive: StateFlow<Boolean> = _binderAlive.asStateFlow()

    private val _authorizedState = MutableStateFlow(false)
    val authorizedState: StateFlow<Boolean> = _authorizedState.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStates()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _binderAlive.value = false
        _authorizedState.value = false
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            _binderAlive.value = isRunning()
            _authorizedState.value =
                grantResult == PackageManager.PERMISSION_GRANTED && isRunning()
        }

    /**
     * Initializes Sui (no-op on devices without Sui) and attaches sticky
     * binder/permission listeners. Safe to call multiple times.
     */
    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) {
            refreshStates()
            return
        }
        runCatching { Sui.init(context.applicationContext.packageName) }
        runCatching { Shizuku.addBinderReceivedListenerSticky(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(permissionResultListener) }
        refreshStates()
    }

    fun refreshStates() {
        val alive = masterEnabled && isRunningRaw()
        _binderAlive.value = alive
        _authorizedState.value = alive && checkPermissionSafe()
    }

    private fun checkPermissionSafe(): Boolean = try {
        !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    /** Raw diagnostics ignoring [masterEnabled], for Settings UI display. */
    fun isSuiRaw(): Boolean = try {
        Sui.isSui()
    } catch (_: Throwable) {
        false
    }

    fun isRootModeRaw(): Boolean = try {
        isRunningRaw() && Shizuku.getUid() == 0
    } catch (_: Throwable) {
        false
    }

    fun isRootBinaryAvailableRaw(): Boolean = try {
        val suPaths = arrayOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/vendor/bin/su",
            "/su/bin/su",
            "/data/adb/magisk/magisk",
            "/data/adb/ksu/bin/ksud",
            "/data/adb/ap/bin/apd",
        )
        suPaths.any { File(it).exists() }
    } catch (_: Throwable) {
        false
    }

    fun isRunningRaw(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun isAuthorizedRaw(): Boolean = isRunningRaw() && checkPermissionSafe()

    fun isInstalledRaw(context: Context): Boolean {
        if (isSuiRaw() || isRunningRaw()) return true
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun backendModeRaw(): BackendMode = when {
        isRunningRaw() && isSuiRaw() -> BackendMode.SUI
        isRunningRaw() && isRootModeRaw() -> BackendMode.SHIZUKU_ROOT
        isRunningRaw() -> BackendMode.SHIZUKU_ADB
        isRootBinaryAvailableRaw() -> BackendMode.ROOT_SU
        else -> BackendMode.NONE
    }

    /** True when the device is running the Sui Magisk/KernelSU/APatch module. */
    fun isSui(): Boolean = masterEnabled && isSuiRaw()

    /** True when Shizuku or Sui binder is alive and running as root (UID 0). */
    fun isRootMode(): Boolean = masterEnabled && isRootModeRaw()

    /** Fast non-blocking check for common `su` / root manager paths. */
    fun isRootBinaryAvailable(): Boolean = masterEnabled && isRootBinaryAvailableRaw()

    fun backendMode(): BackendMode = if (!masterEnabled) BackendMode.NONE else backendModeRaw()

    fun isAvailable(): Boolean = isRunning()

    fun isInstalled(context: Context): Boolean = isInstalledRaw(context)

    fun isRunning(): Boolean = masterEnabled && isRunningRaw()

    fun isAuthorized(): Boolean = masterEnabled && isAuthorizedRaw()

    fun shouldShowRationale(): Boolean = try {
        isRunning() && Shizuku.shouldShowRequestPermissionRationale()
    } catch (_: Throwable) {
        false
    }

    fun requestPermission(requestCode: Int) {
        if (isRunning()) {
            runCatching { Shizuku.requestPermission(requestCode) }
        }
    }

    fun requestAuthorization(onResult: (Boolean) -> Unit) {
        if (!isRunning()) {
            onResult(false)
            return
        }
        if (isAuthorized()) {
            refreshStates()
            onResult(true)
            return
        }
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode == REQUEST_CODE_AUTH) {
                    runCatching { Shizuku.removeRequestPermissionResultListener(this) }
                    val granted = grantResult == PackageManager.PERMISSION_GRANTED
                    refreshStates()
                    onResult(granted)
                }
            }
        }
        try {
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(REQUEST_CODE_AUTH)
        } catch (_: Throwable) {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
            onResult(false)
        }
    }
}
