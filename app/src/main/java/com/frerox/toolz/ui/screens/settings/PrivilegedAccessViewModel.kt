/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.R
import com.frerox.toolz.data.clipboard.ClipboardGate
import com.frerox.toolz.data.purgeshot.PurgeShotPermissionHelper
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.LauncherIconManager
import com.frerox.toolz.service.ClipboardService
import com.frerox.toolz.service.PurgeShotShizukuWatcher
import com.frerox.toolz.util.shizuku.ShizukuHelper
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PrivilegedAccessUiState(
    val masterEnabled: Boolean = true,
    val backendMode: ShizukuHelper.BackendMode = ShizukuHelper.BackendMode.NONE,
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuAuthorized: Boolean = false,
    val isSui: Boolean = false,
    val isRootMode: Boolean = false,
    val rootSuAvailable: Boolean = false,
    val clipboardAppOpAllowed: Boolean = false,
    val clipboardMonitoring: Boolean = true,
    val purgeShotEnabled: Boolean = false,
    val privClipboard: Boolean = true,
    val privPurgeShot: Boolean = true,
    val privCleaner: Boolean = true,
    val privNotifications: Boolean = true,
    val privNetwork: Boolean = true,
    val privWebToApp: Boolean = true,
    val testingShell: Boolean = false,
    val shellTestResult: String? = null,
    val busyAction: String? = null,
    val actionFeedback: String? = null,
)

@HiltViewModel
class PrivilegedAccessViewModel @Inject constructor(
    private val application: Application,
    private val settingsRepository: SettingsRepository,
    private val shizukuExecutor: ShizukuShellExecutor,
    private val purgeShotWatcher: PurgeShotShizukuWatcher,
    private val launcherIconManager: LauncherIconManager,
) : AndroidViewModel(application) {

    private val _runtime = MutableStateFlow(readRuntimeSnapshot(PrivilegedAccessUiState()))

    private val toolFlagsFlow = combine(
        settingsRepository.privilegedMasterEnabled,
        settingsRepository.privilegedClipboardEnabled,
        settingsRepository.privilegedPurgeShotEnabled,
        settingsRepository.privilegedCleanerEnabled,
        settingsRepository.privilegedNotificationsEnabled,
        settingsRepository.privilegedNetworkEnabled,
        settingsRepository.privilegedWebToAppEnabled,
    ) { values ->
        values
    }

    val uiState: StateFlow<PrivilegedAccessUiState> = combine(
        _runtime,
        toolFlagsFlow,
        settingsRepository.clipboardMonitoringEnabled,
        settingsRepository.purgeShotEnabled,
        ShizukuHelper.authorizedState,
    ) { runtime, flags, clipMon, purgeEnabled, _ ->
        runtime.copy(
            masterEnabled = flags[0],
            clipboardMonitoring = clipMon,
            purgeShotEnabled = purgeEnabled,
            privClipboard = flags[1],
            privPurgeShot = flags[2],
            privCleaner = flags[3],
            privNotifications = flags[4],
            privNetwork = flags[5],
            privWebToApp = flags[6],
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        readRuntimeSnapshot(PrivilegedAccessUiState()),
    )

    init {
        ShizukuHelper.init(application)
        refresh()
    }

    private fun readRuntimeSnapshot(base: PrivilegedAccessUiState = _runtime.value): PrivilegedAccessUiState {
        val running = ShizukuHelper.isRunningRaw()
        val authorized = running && ShizukuHelper.isAuthorizedRaw()
        return base.copy(
            backendMode = ShizukuHelper.backendModeRaw(),
            shizukuInstalled = ShizukuHelper.isInstalledRaw(application),
            shizukuRunning = running,
            shizukuAuthorized = authorized,
            isSui = running && ShizukuHelper.isSuiRaw(),
            isRootMode = running && ShizukuHelper.isRootModeRaw(),
            rootSuAvailable = ShizukuHelper.isRootBinaryAvailableRaw(),
            clipboardAppOpAllowed = ClipboardGate.isClipboardAppOpAllowed(application),
        )
    }

    fun setMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedMasterEnabled(enabled)
            ShizukuHelper.masterEnabled = enabled
            if (!enabled) {
                runCatching { purgeShotWatcher.stop() }
            } else {
                if (ClipboardGate.canCaptureInBackground(application)) {
                    ClipboardService.startIfNeeded(application)
                }
                runCatching { purgeShotWatcher.start() }
            }
            refresh()
            _runtime.update {
                it.copy(
                    actionFeedback = application.getString(
                        if (enabled) R.string.st_Privileged_Msg_Enabled
                        else R.string.st_Privileged_Msg_Disabled,
                    ),
                )
            }
        }
    }

    fun refresh() {
        ShizukuHelper.refreshStates()
        _runtime.value = readRuntimeSnapshot()
    }

    fun requestAuthorization() {
        ShizukuHelper.requestAuthorization { granted ->
            refresh()
            _runtime.update {
                it.copy(
                    actionFeedback = application.getString(
                        if (granted) R.string.st_Privileged_Msg_AuthGranted
                        else R.string.st_Privileged_Msg_AuthDenied,
                    ),
                )
            }
        }
    }

    fun testPrivilegedShell() {
        viewModelScope.launch {
            _runtime.update { it.copy(testingShell = true, shellTestResult = null) }
            val result = withContext(Dispatchers.IO) {
                shizukuExecutor.executeForResult("id", timeoutMs = 5_000)
            }
            refresh()
            _runtime.update {
                it.copy(
                    testingShell = false,
                    shellTestResult = if (result.isSuccess) {
                        result.stdout.ifBlank { "OK (exit 0)" }
                    } else {
                        "Failed: ${result.combinedOutput}"
                    },
                )
            }
        }
    }

    fun setPrivilegedClipboard(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedClipboardEnabled(enabled)
            if (enabled && ClipboardGate.canCaptureInBackground(application)) {
                ClipboardService.startIfNeeded(application)
            }
            refresh()
        }
    }

    fun toggleClipboardAppOp() {
        viewModelScope.launch {
            _runtime.update { it.copy(busyAction = "clipboard_appop") }
            val currentlyAllowed = ClipboardGate.isClipboardAppOpAllowed(application)
            val result = withContext(Dispatchers.IO) {
                if (currentlyAllowed) shizukuExecutor.revokeClipboardAppOp()
                else shizukuExecutor.grantClipboardAppOp()
            }
            val nowAllowed = ClipboardGate.isClipboardAppOpAllowed(application)
            if (nowAllowed) {
                ClipboardService.startIfNeeded(application)
            }
            refresh()
            _runtime.update {
                it.copy(
                    busyAction = null,
                    actionFeedback = when {
                        !currentlyAllowed && nowAllowed -> application.getString(R.string.st_Privileged_Msg_AppOpGranted)
                        currentlyAllowed && !nowAllowed -> application.getString(R.string.st_Privileged_Msg_AppOpRevoked)
                        else -> result.combinedOutput.ifBlank { application.getString(R.string.st_Privileged_Msg_OpFailed) }
                    },
                )
            }
        }
    }

    fun setPrivilegedPurgeShot(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedPurgeShotEnabled(enabled)
            if (enabled) {
                runCatching { purgeShotWatcher.start() }
            } else {
                runCatching { purgeShotWatcher.stop() }
            }
            refresh()
        }
    }

    fun forceGrantPurgeShotPermissions() {
        viewModelScope.launch {
            _runtime.update { it.copy(busyAction = "purgeshot_perms") }
            val ok = withContext(Dispatchers.IO) {
                PurgeShotPermissionHelper.forceAllPermissionsViaShizuku(application, shizukuExecutor)
            }
            refresh()
            _runtime.update {
                it.copy(
                    busyAction = null,
                    actionFeedback = application.getString(
                        if (ok) R.string.st_Privileged_Msg_PurgeGranted
                        else R.string.st_Privileged_Msg_PurgeFailed,
                    ),
                )
            }
        }
    }

    fun setPrivilegedCleaner(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedCleanerEnabled(enabled)
        }
    }

    fun setPrivilegedNotifications(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedNotificationsEnabled(enabled)
        }
    }

    fun setPrivilegedNetwork(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedNetworkEnabled(enabled)
        }
    }

    fun setPrivilegedWebToApp(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPrivilegedWebToAppEnabled(enabled)
        }
    }

    fun forceApplyAppIcon() {
        viewModelScope.launch {
            _runtime.update { it.copy(busyAction = "force_icon") }
            val ok = withContext(Dispatchers.IO) {
                val liquidGlass = runCatching { settingsRepository.liquidGlassModeEnabled.first() }.getOrDefault(false)
                val preset = if (liquidGlass) IconCatalog.LIQUID_GLASS_ID
                else runCatching { settingsRepository.appIconPresetId.first() }.getOrDefault(IconCatalog.DEFAULT_ID)
                val shape = runCatching { settingsRepository.appIconShape.first() }.getOrNull()
                launcherIconManager.forceApplyWithPrivileged(preset, shape)
            }
            _runtime.update {
                it.copy(
                    busyAction = null,
                    actionFeedback = if (ok) "App icon force-applied and launcher cache refreshed."
                    else "Privileged shell unavailable for icon refresh.",
                )
            }
        }
    }

    fun clearFeedback() {
        _runtime.update { it.copy(actionFeedback = null) }
    }
}
