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

package com.frerox.toolz.ui.screens.focus

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.focus.CaffeinateRepository
import com.frerox.toolz.data.focus.InstalledAppInfo
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.CaffeinateAccessibilityService
import com.frerox.toolz.service.CaffeinateService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CaffeinateViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: CaffeinateRepository,
    private val settingsRepository: SettingsRepository,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {

    // DEV-SPOOF: fake running flag while the SYSTEM sandbox is on. The real
    // service (and its wakelock) must stay off; entering the sandbox stops it.
    private var sandboxRunning = false

    private val _isServiceRunning = MutableStateFlow(CaffeinateService.isRunning)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    val isAutoRunning: StateFlow<Boolean> = CaffeinateService.isAutoRunningFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val elapsedTime: StateFlow<Long> = CaffeinateService.elapsedTimeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _isAccessibilityEnabled = MutableStateFlow(false)
    val isAccessibilityEnabled: StateFlow<Boolean> = _isAccessibilityEnabled.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(true)
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    val caffeinateNotificationsEnabled: StateFlow<Boolean> = settingsRepository.caffeinateNotificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val reminderEnabled: StateFlow<Boolean> = settingsRepository.caffeinateReminderEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val reminderMins: StateFlow<Int> = settingsRepository.caffeinateReminderMins
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)

    val autoStopEnabled: StateFlow<Boolean> = settingsRepository.caffeinateAutoStopEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val autoStopMins: StateFlow<Int> = settingsRepository.caffeinateAutoStopMins
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 60)

    val caffeinateEverything: StateFlow<Boolean> = settingsRepository.caffeinateEverything
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val autoPkgs: StateFlow<Set<String>> = settingsRepository.caffeinateAutoPkgs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val autoEnabledAppsCount: StateFlow<Int> = autoPkgs
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    init {
        checkServiceStatus()
        refreshAccessibilityStatus()
        // Reactive sync: tile / auto-stop / accessibility can change the service
        // behind the UI's back. Collect the service flow so the screen never drifts.
        viewModelScope.launch {
            CaffeinateService.isRunningFlow.collect { running ->
                // DEV-SPOOF: real service state must not override the fake toggle.
                if (!gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) {
                    _isServiceRunning.value = running
                }
            }
        }
        viewModelScope.launch {
            gate.active(com.frerox.toolz.data.developer.DevToolId.SYSTEM).collect { spoofed ->
                if (spoofed) {
                    sandboxRunning = false
                    _isServiceRunning.value = false
                    try {
                        context.startService(Intent(context, CaffeinateService::class.java).apply {
                            action = CaffeinateService.ACTION_STOP
                        })
                    } catch (_: Exception) { }
                    android.util.Log.w("DevSpoof", "Caffeinate sandbox active — real wakelock service stopped")
                }
            }
        }
        // Sync Room apps to DataStore on first launch if DataStore autoPkgs is empty but Room has items
        viewModelScope.launch {
            val currentPkgs = autoPkgs.first()
            if (currentPkgs.isEmpty()) {
                val roomPkgs = repository.getAutoEnabledPackages()
                if (roomPkgs.isNotEmpty()) {
                    settingsRepository.setCaffeinateAutoPkgs(roomPkgs)
                }
            }
        }
    }

    fun checkServiceStatus() {
        // DEV-SPOOF: never overwrite the fake toggle with real service state.
        _isServiceRunning.value = if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) {
            sandboxRunning
        } else {
            CaffeinateService.isRunning
        }
        checkNotificationPermission()
        refreshAccessibilityStatus()
    }

    fun refreshAccessibilityStatus() {
        val enabled = isAccessibilityServiceEnabled(context)
        _isAccessibilityEnabled.value = enabled
        if (enabled) {
            viewModelScope.launch {
                settingsRepository.setAccessibilityBridgeWasActive(true)
            }
        }
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val serviceName = CaffeinateAccessibilityService::class.java.name
        return try {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabled = manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)?.any {
                it.resolveInfo.serviceInfo.packageName == context.packageName &&
                    it.resolveInfo.serviceInfo.name == serviceName
            } == true
            if (enabled) return true
            // Fallback to secure settings: AccessibilityManager can lag right
            // after the user flips the toggle and returns to the app.
            val expected = "${context.packageName}/$serviceName"
            android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )?.contains(expected) == true
        } catch (e: Exception) {
            false
        }
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            _hasNotificationPermission.value = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            _hasNotificationPermission.value = true
        }
    }

    fun toggleService() {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) {
            sandboxRunning = !sandboxRunning
            _isServiceRunning.value = sandboxRunning
            android.util.Log.w("DevSpoof", "Caffeinate sandbox active — fake ${if (sandboxRunning) "ON" else "OFF"}, service untouched")
            return
        }
        if (CaffeinateService.isRunning) {
            stopCaffeinate()
        } else {
            startInfinite()
        }
    }

    fun startInfinite() {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) {
            sandboxRunning = true
            _isServiceRunning.value = true
            return
        }
        val intent = Intent(context, CaffeinateService::class.java).apply {
            action = CaffeinateService.ACTION_START_INFINITE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(150)
            _isServiceRunning.value = CaffeinateService.isRunning
        }
    }

    /** Starts Caffeinate with auto-stop after [minutes]; updates auto-stop config first. */
    suspend fun startTimed(minutes: Int) {
        val mins = minutes.coerceAtLeast(1)
        // Await the single atomic edit (enabled+mins together) so the service
        // started below reads the new config, not the pre-edit pair.
        settingsRepository.setCaffeinateAutoStop(enabled = true, mins = mins)
        notifyServiceConfigChanged()
        startInfinite()
    }

    fun stopCaffeinate() {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) {
            sandboxRunning = false
            _isServiceRunning.value = false
            return
        }
        val intent = Intent(context, CaffeinateService::class.java).apply {
            action = CaffeinateService.ACTION_STOP
        }
        context.startService(intent)
        viewModelScope.launch {
            kotlinx.coroutines.delay(150)
            _isServiceRunning.value = CaffeinateService.isRunning
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCaffeinateReminderEnabled(enabled)
            notifyServiceConfigChanged()
        }
    }

    fun setReminderMins(mins: Int) {
        viewModelScope.launch {
            settingsRepository.setCaffeinateReminderMins(mins)
            notifyServiceConfigChanged()
        }
    }

    fun setAutoStopEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCaffeinateAutoStopEnabled(enabled)
            notifyServiceConfigChanged()
        }
    }

    fun setAutoStopMins(mins: Int) {
        viewModelScope.launch {
            settingsRepository.setCaffeinateAutoStopMins(mins)
            notifyServiceConfigChanged()
        }
    }

    /** Pushes live config to a running session so sliders apply without restart. */
    private fun notifyServiceConfigChanged() {
        // DEV-SPOOF: config pushes must not reach a real service while sandboxed.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) return
        if (!CaffeinateService.isRunning) return
        try {
            val intent = Intent(context, CaffeinateService::class.java).apply {
                action = CaffeinateService.ACTION_UPDATE_CONFIG
            }
            context.startService(intent)
        } catch (_: Exception) {}
    }

    fun toggleEverything() {
        viewModelScope.launch {
            settingsRepository.setCaffeinateEverything(!caffeinateEverything.value)
        }
    }

    fun toggleApp(packageName: String) {
        viewModelScope.launch {
            val current = autoPkgs.value.toMutableSet()
            if (current.contains(packageName)) {
                current.remove(packageName)
                repository.updateAppAutoEnable(packageName, false)
            } else {
                current.add(packageName)
                repository.updateAppAutoEnable(packageName, true)
            }
            settingsRepository.setCaffeinateAutoPkgs(current)
        }
    }

    fun saveAutoPkgs(pkgs: Set<String>) {
        viewModelScope.launch {
            settingsRepository.setCaffeinateAutoPkgs(pkgs)
            repository.syncAutoPkgsToRoom(pkgs)
        }
    }

    fun loadInstalledApps() {
        if (_installedApps.value.isNotEmpty() || _isLoadingApps.value) return
        viewModelScope.launch {
            _isLoadingApps.value = true
            try {
                val apps = repository.getInstalledUserApps()
                _installedApps.value = apps
            } catch (_: Exception) {
            } finally {
                _isLoadingApps.value = false
            }
        }
    }
}
