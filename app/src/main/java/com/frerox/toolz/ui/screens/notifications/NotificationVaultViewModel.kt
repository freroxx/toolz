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

package com.frerox.toolz.ui.screens.notifications

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.FakeNotificationSandbox
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.notifications.NotificationEntry
import com.frerox.toolz.data.notifications.NotificationGate
import com.frerox.toolz.data.notifications.NotificationRepository
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.NotificationVaultService
import com.frerox.toolz.util.shizuku.ShizukuHelper
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import com.squareup.moshi.Moshi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

enum class NotificationDateGroup { PINNED, TODAY, YESTERDAY, OLDER }

enum class NotificationQuickFilter { ALL, TODAY, YESTERDAY, WEEK, SPAM }

data class NotificationGroup(
    val group: NotificationDateGroup,
    val entries: List<NotificationEntry>,
)

data class AppDetails(
    val appName: String,
    val packageName: String,
    val totalNotifications: Int,
    val lastNotification: NotificationEntry?,
)

data class NotificationSettings(
    val vaultEnabled: Boolean = true,
    val privilegedEnabled: Boolean = true,
    val retentionDays: Int = 30,
)

data class NotificationGateInfo(
    val status: NotificationGate.Status = NotificationGate.Status.SETUP_REQUIRED,
    val capabilities: NotificationGate.Capabilities = NotificationGate.Capabilities(),
)

data class NotificationUiState(
    val entries: List<NotificationEntry> = emptyList(),
    val spamEntries: List<NotificationEntry> = emptyList(),
    val trashed: List<NotificationEntry> = emptyList(),
    val visibleEntries: List<NotificationEntry> = emptyList(),
    val quickFilter: NotificationQuickFilter = NotificationQuickFilter.ALL,
    val selectedCategory: String = "All",
    val categories: List<String> = listOf("All", "Social", "Finance", "Work", "General"),
    val quickFilterCounts: Map<NotificationQuickFilter, Int> = emptyMap(),
    val categoryCounts: Map<String, Int> = emptyMap(),
    val hiddenApps: Set<String> = emptySet(),
    val appMappings: Map<String, String> = emptyMap(),
    val distinctPackages: List<String> = emptyList(),
    val query: String = "",
    val showTrash: Boolean = false,
    val selection: Set<Long> = emptySet(),
    val busy: Boolean = false,
    val gate: NotificationGateInfo = NotificationGateInfo(),
    val settings: NotificationSettings = NotificationSettings(),
    val sandboxActive: Boolean = false,
    val loaded: Boolean = false,
) {
    val isSelectionMode: Boolean get() = selection.isNotEmpty()
    val showSetupBanner: Boolean
        get() = loaded && settings.vaultEnabled && !gate.capabilities.listenerEnabled
}

enum class NotificationMessage {
    COPIED,
    SELECTION_COPIED,
    PINNED,
    UNPINNED,
    DELETED,
    DELETED_FOREVER,
    RESTORED,
    TRASH_EMPTY,
    CLEARED,
    SYNCED,
    SYNC_EMPTY,
    LISTENER_GRANTED,
    LISTENER_FAILED,
    SHIZUKU_GRANTED,
    SHIZUKU_DENIED,
    SHIZUKU_NOT_RUNNING,
    ALREADY_AUTHORIZED,
    APP_HIDDEN,
    APP_UNHIDDEN,
    CATEGORY_UPDATED,
    DISMISSED_ACTIVE,
    EXPORTED,
    EXPORT_FAILED,
    SANDBOX,
}

sealed interface NotificationEvent {
    data class Message(
        val type: NotificationMessage,
        val count: Int = 0,
        val detail: String? = null,
        val entryId: Long? = null,
    ) : NotificationEvent
}

@HiltViewModel
class NotificationVaultViewModel @Inject constructor(
    private val application: Application,
    private val repository: NotificationRepository,
    private val settingsRepository: SettingsRepository,
    private val moshi: Moshi,
    private val shizukuExecutor: ShizukuShellExecutor,
    private val gate: SpoofGate,
) : AndroidViewModel(application) {

    private val toolId = DevToolId.NOTIFICATIONS
    private val gateActive = gate.active(toolId)

    private val _gateInfo = MutableStateFlow(NotificationGateInfo())
    private val _events = Channel<NotificationEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var lastDeletedIds: List<Long> = emptyList()

    private data class Extras(
        val query: String = "",
        val quickFilter: NotificationQuickFilter = NotificationQuickFilter.ALL,
        val selectedCategory: String = "All",
        val showTrash: Boolean = false,
        val selection: Set<Long> = emptySet(),
        val busy: Boolean = false,
        val loaded: Boolean = false,
    )

    private val _extras = MutableStateFlow(Extras())

    private val settingsFlow: Flow<NotificationSettings> = combine(
        settingsRepository.notificationVaultEnabled,
        settingsRepository.privilegedNotificationsEnabled,
        settingsRepository.notificationRetentionDays,
    ) { vaultEnabled, privEnabled, retentionDays ->
        NotificationSettings(
            vaultEnabled = vaultEnabled,
            privilegedEnabled = privEnabled,
            retentionDays = retentionDays,
        )
    }

    private val hiddenAppsFlow: Flow<Set<String>> = combine(
        settingsRepository.hiddenNotificationApps,
        gateActive,
        FakeNotificationSandbox.fixtureHidden,
    ) { real, demo, fakeHidden ->
        if (demo) fakeHidden else real
    }

    private val appMappingsFlow: Flow<Map<String, String>> = settingsRepository.appCategoryMappings

    private val categoriesFlow: Flow<List<String>> = combine(
        settingsRepository.customNotificationCategories,
        appMappingsFlow,
    ) { custom, mappings ->
        val mapped = mappings.values.toSet()
        (custom + mapped + listOf("Social", "Finance", "Work", "General"))
            .filter { it.isNotBlank() && it != "All" }
            .distinct()
            .sorted()
            .let { listOf("All") + it }
    }

    private data class DataSnapshot(
        val active: List<NotificationEntry>,
        val spam: List<NotificationEntry>,
        val trashed: List<NotificationEntry>,
        val distinctPackages: List<String>,
        val hiddenApps: Set<String>,
        val appMappings: Map<String, String>,
        val categories: List<String>,
    )

    private val activeFlow: Flow<List<NotificationEntry>> = combine(
        repository.allNotifications,
        FakeNotificationSandbox.fixtureNotifications,
        gateActive,
    ) { real, fake, demo ->
        if (demo) fake.filter { !it.isSpam && it.deletedAt == null } else real
    }

    private val spamFlow: Flow<List<NotificationEntry>> = combine(
        repository.spamNotifications,
        FakeNotificationSandbox.fixtureNotifications,
        gateActive,
    ) { real, fake, demo ->
        if (demo) fake.filter { it.isSpam && it.deletedAt == null } else real
    }

    private val trashedFlow: Flow<List<NotificationEntry>> = combine(
        repository.trashedNotifications,
        FakeNotificationSandbox.fixtureNotifications,
        gateActive,
    ) { real, fake, demo ->
        if (demo) fake.filter { it.deletedAt != null } else real
    }

    private val distinctPackagesFlow: Flow<List<String>> = combine(
        repository.getDistinctPackages(),
        FakeNotificationSandbox.fixtureNotifications,
        gateActive,
    ) { real, fake, demo ->
        if (demo) fake.distinctBy { it.packageName }.map { it.packageName } else real
    }

    private val dataSnapshot: Flow<DataSnapshot> = combine(
        combine(activeFlow, spamFlow, trashedFlow, distinctPackagesFlow) { a, s, t, p ->
            arrayOf(a, s, t, p)
        },
        combine(hiddenAppsFlow, appMappingsFlow, categoriesFlow) { h, m, c ->
            Triple(h, m, c)
        },
    ) { lists, meta ->
        @Suppress("UNCHECKED_CAST")
        DataSnapshot(
            active = lists[0] as List<NotificationEntry>,
            spam = lists[1] as List<NotificationEntry>,
            trashed = lists[2] as List<NotificationEntry>,
            distinctPackages = lists[3] as List<String>,
            hiddenApps = meta.first,
            appMappings = meta.second,
            categories = meta.third,
        )
    }

    val uiState: StateFlow<NotificationUiState> = combine(
        dataSnapshot,
        settingsFlow,
        _gateInfo,
        _extras,
        gateActive,
    ) { data, settings, gateInfo, extras, sandboxed ->
        val nonHiddenActive = data.active.filter { !data.hiddenApps.contains(it.packageName) }
        val nonHiddenSpam = data.spam.filter { !data.hiddenApps.contains(it.packageName) }

        val baseList = when {
            extras.showTrash -> data.trashed
            extras.quickFilter == NotificationQuickFilter.SPAM -> nonHiddenSpam
            else -> nonHiddenActive
        }

        val visibleIds = baseList.mapTo(HashSet()) { it.id }
        val selection = extras.selection intersect visibleIds

        val filtered = filterEntries(
            list = baseList,
            query = extras.query,
            quickFilter = if (extras.showTrash) NotificationQuickFilter.ALL else extras.quickFilter,
            category = if (extras.showTrash) "All" else extras.selectedCategory,
        )

        val quickCounts = if (extras.showTrash) {
            emptyMap()
        } else {
            val todayStart = startOfTodayMs()
            val yesterdayStart = todayStart - DAY_MS
            val weekStart = todayStart - 6 * DAY_MS
            mapOf(
                NotificationQuickFilter.ALL to nonHiddenActive.size,
                NotificationQuickFilter.TODAY to nonHiddenActive.count { it.timestamp >= todayStart },
                NotificationQuickFilter.YESTERDAY to nonHiddenActive.count { it.timestamp in yesterdayStart until todayStart },
                NotificationQuickFilter.WEEK to nonHiddenActive.count { it.timestamp >= weekStart },
                NotificationQuickFilter.SPAM to nonHiddenSpam.size,
            )
        }

        val catSource = if (extras.quickFilter == NotificationQuickFilter.SPAM) nonHiddenSpam else nonHiddenActive
        val categoryCounts = data.categories.associateWith { cat ->
            if (cat == "All") catSource.size
            else catSource.count { it.category.equals(cat, ignoreCase = true) }
        }

        NotificationUiState(
            entries = nonHiddenActive,
            spamEntries = nonHiddenSpam,
            trashed = data.trashed,
            visibleEntries = filtered,
            quickFilter = extras.quickFilter,
            selectedCategory = extras.selectedCategory,
            categories = data.categories,
            quickFilterCounts = quickCounts,
            categoryCounts = categoryCounts,
            hiddenApps = data.hiddenApps,
            appMappings = data.appMappings,
            distinctPackages = data.distinctPackages,
            query = extras.query,
            showTrash = extras.showTrash,
            selection = selection,
            busy = extras.busy,
            gate = gateInfo,
            settings = settings,
            sandboxActive = sandboxed,
            loaded = extras.loaded,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        NotificationUiState(),
    )

    init {
        viewModelScope.launch {
            FakeNotificationSandbox.reset()
            gateActive.collect { demo ->
                if (demo) {
                    FakeNotificationSandbox.arm()
                } else {
                    FakeNotificationSandbox.reset()
                }
                refreshGate()
            }
        }
        viewModelScope.launch {
            settingsFlow.collect { settings ->
                syncGate(settings)
                autoGrantIfPrivileged(settings)
            }
        }
        viewModelScope.launch {
            NotificationVaultService.isConnected.collect {
                syncGate(settingsFlow.first())
            }
        }
        viewModelScope.launch {
            try {
                settingsFlow.first()
                dataSnapshot.first()
            } catch (_: Exception) {
            } finally {
                _extras.update { it.copy(loaded = true) }
            }
        }
    }

    fun refreshGate() {
        viewModelScope.launch {
            val settings = settingsFlow.first()
            syncGate(settings)
            autoGrantIfPrivileged(settings)
        }
    }

    private fun syncGate(settings: NotificationSettings) {
        if (gate.sandboxed(toolId)) {
            _gateInfo.value = NotificationGateInfo(
                status = NotificationGate.Status.ACTIVE_PRIVILEGED,
                capabilities = NotificationGate.Capabilities(
                    shizukuInstalled = true,
                    shizukuRunning = true,
                    shizukuAuthorized = true,
                    listenerEnabled = true,
                    serviceConnected = true,
                ),
            )
            return
        }
        val status = NotificationGate.evaluate(
            context = application,
            vaultEnabled = settings.vaultEnabled,
            privilegedNotificationsEnabled = settings.privilegedEnabled,
        )
        val caps = NotificationGate.capabilities(
            context = application,
            privilegedNotificationsEnabled = settings.privilegedEnabled,
        )
        _gateInfo.value = NotificationGateInfo(status = status, capabilities = caps)
    }

    private suspend fun autoGrantIfPrivileged(settings: NotificationSettings) {
        if (gate.sandboxed(toolId)) return
        if (!settings.vaultEnabled || !settings.privilegedEnabled) return
        if (NotificationGate.isListenerEnabled(application)) return
        val caps = NotificationGate.capabilities(application, settings.privilegedEnabled)
        if (!caps.hasPrivilegedBackend) return
        val result = shizukuExecutor.executeForResult(NotificationGate.allowListenerCommand(application))
        if (result.isSuccess || NotificationGate.isListenerEnabled(application)) {
            syncGate(settings)
        }
    }

    fun grantListenerViaPrivileged() {
        viewModelScope.launch {
            if (gate.sandboxed(toolId)) {
                emit(NotificationMessage.SANDBOX)
                return@launch
            }
            val caps = NotificationGate.capabilities(application, settingsFlow.first().privilegedEnabled)
            if (!caps.hasPrivilegedBackend) {
                emit(NotificationMessage.LISTENER_FAILED)
                return@launch
            }
            val result = shizukuExecutor.executeForResult(NotificationGate.allowListenerCommand(application))
            val enabled = NotificationGate.isListenerEnabled(application)
            syncGate(settingsFlow.first())
            emit(
                if (result.isSuccess || enabled) NotificationMessage.LISTENER_GRANTED
                else NotificationMessage.LISTENER_FAILED,
                detail = result.combinedOutput.takeIf { it.isNotBlank() && !enabled },
            )
        }
    }

    fun requestShizukuAuthorization() {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        if (ShizukuHelper.isAuthorized()) {
            viewModelScope.launch {
                emit(NotificationMessage.ALREADY_AUTHORIZED)
                grantListenerViaPrivileged()
            }
            return
        }
        if (!ShizukuHelper.isRunning()) {
            viewModelScope.launch { emit(NotificationMessage.SHIZUKU_NOT_RUNNING) }
            return
        }
        ShizukuHelper.requestAuthorization { granted ->
            viewModelScope.launch {
                emit(if (granted) NotificationMessage.SHIZUKU_GRANTED else NotificationMessage.SHIZUKU_DENIED)
                if (granted) grantListenerViaPrivileged()
                refreshGate()
            }
        }
    }

    fun syncActiveNotifications(notify: Boolean = true) {
        viewModelScope.launch {
            if (gate.sandboxed(toolId)) {
                if (notify) emit(NotificationMessage.SANDBOX)
                return@launch
            }
            _extras.update { it.copy(busy = true) }
            try {
                val count = NotificationVaultService.syncActiveNotifications()
                refreshGate()
                if (notify) {
                    emit(
                        if (count > 0) NotificationMessage.SYNCED else NotificationMessage.SYNC_EMPTY,
                        count = count,
                    )
                }
            } finally {
                _extras.update { it.copy(busy = false) }
            }
        }
    }

    fun onScreenResumed() {
        refreshGate()
        syncActiveNotifications(notify = false)
    }

    // ── Search / filters / selection ──────────────────────────────────────

    fun onSearchQueryChanged(query: String) {
        _extras.update { it.copy(query = query) }
    }

    fun setQuickFilter(filter: NotificationQuickFilter) {
        _extras.update { it.copy(quickFilter = filter) }
    }

    fun setCategory(category: String) {
        _extras.update { it.copy(selectedCategory = category) }
    }

    fun setShowTrash(show: Boolean) {
        _extras.update {
            it.copy(
                showTrash = show,
                query = "",
                quickFilter = NotificationQuickFilter.ALL,
                selectedCategory = "All",
                selection = emptySet(),
            )
        }
    }

    fun toggleSelection(id: Long) {
        _extras.update { current ->
            val next = if (id in current.selection) current.selection - id else current.selection + id
            current.copy(selection = next)
        }
    }

    fun selectAllVisible() {
        val visible = uiState.value.visibleEntries.map { it.id }.toSet()
        _extras.update { it.copy(selection = visible) }
    }

    fun clearSelection() {
        _extras.update { it.copy(selection = emptySet()) }
    }

    // ── Entry actions ─────────────────────────────────────────────────────

    fun copyEntry(entry: NotificationEntry) {
        val text = buildString {
            if (!entry.title.isNullOrBlank()) append(entry.title)
            val body = entry.displayBody
            if (body.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(body)
            }
        }.ifBlank { entry.appName }

        val cm = application.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(entry.appName, text))
        viewModelScope.launch {
            emit(NotificationMessage.COPIED, entryId = entry.id)
        }
    }

    fun copySelected() {
        val state = uiState.value
        val selected = state.visibleEntries.filter { it.id in state.selection }
        if (selected.isEmpty()) return
        val combined = selected.joinToString("\n\n") { entry ->
            val head = listOfNotNull(entry.appName, entry.title?.takeIf { it.isNotBlank() })
                .joinToString(" - ")
            val body = entry.displayBody
            if (body.isNotBlank()) "$head\n$body" else head
        }
        val cm = application.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Notifications", combined))
        clearSelection()
        viewModelScope.launch {
            emit(NotificationMessage.SELECTION_COPIED, count = selected.size)
        }
    }

    fun togglePin(entry: NotificationEntry) {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.togglePin(entry.id)
            val pinned = FakeNotificationSandbox.fixtureNotifications.value
                .firstOrNull { it.id == entry.id }?.isPinned == true
            viewModelScope.launch {
                emit(if (pinned) NotificationMessage.PINNED else NotificationMessage.UNPINNED)
            }
            return
        }
        viewModelScope.launch {
            repository.togglePin(entry.id)
            emit(if (!entry.isPinned) NotificationMessage.PINNED else NotificationMessage.UNPINNED)
        }
    }

    fun pinSelected() {
        val state = uiState.value
        val ids = state.selection.toList()
        if (ids.isEmpty()) return
        val targetPinned = state.visibleEntries.filter { it.id in state.selection }.any { !it.isPinned }
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.setPinned(ids, targetPinned)
            clearSelection()
            viewModelScope.launch {
                emit(if (targetPinned) NotificationMessage.PINNED else NotificationMessage.UNPINNED)
            }
            return
        }
        viewModelScope.launch {
            ids.forEach { repository.setPinned(it, targetPinned) }
            clearSelection()
            emit(if (targetPinned) NotificationMessage.PINNED else NotificationMessage.UNPINNED)
        }
    }

    fun deleteEntry(entry: NotificationEntry) {
        if (gate.sandboxed(toolId)) {
            lastDeletedIds = listOf(entry.id)
            FakeNotificationSandbox.softDelete(entry.id)
            viewModelScope.launch { emit(NotificationMessage.DELETED, count = 1) }
            return
        }
        viewModelScope.launch {
            lastDeletedIds = listOf(entry.id)
            repository.softDelete(entry.id)
            emit(NotificationMessage.DELETED, count = 1)
        }
    }

    fun deleteSelected() {
        val ids = uiState.value.selection.toList()
        if (ids.isEmpty()) return
        if (gate.sandboxed(toolId)) {
            lastDeletedIds = ids
            ids.forEach { FakeNotificationSandbox.softDelete(it) }
            clearSelection()
            viewModelScope.launch { emit(NotificationMessage.DELETED, count = ids.size) }
            return
        }
        viewModelScope.launch {
            lastDeletedIds = ids
            repository.softDeleteMany(ids)
            clearSelection()
            emit(NotificationMessage.DELETED, count = ids.size)
        }
    }

    fun undoLastDelete() {
        val ids = lastDeletedIds
        if (ids.isEmpty()) return
        lastDeletedIds = emptyList()
        if (gate.sandboxed(toolId)) {
            ids.forEach { FakeNotificationSandbox.restore(it) }
            viewModelScope.launch { emit(NotificationMessage.RESTORED, count = ids.size) }
            return
        }
        viewModelScope.launch {
            repository.restoreMany(ids)
            emit(NotificationMessage.RESTORED, count = ids.size)
        }
    }

    fun restoreEntry(entry: NotificationEntry) {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.restore(entry.id)
            viewModelScope.launch { emit(NotificationMessage.RESTORED, count = 1) }
            return
        }
        viewModelScope.launch {
            repository.restore(entry.id)
            emit(NotificationMessage.RESTORED, count = 1)
        }
    }

    fun restoreSelected() {
        val ids = uiState.value.selection.toList()
        if (ids.isEmpty()) return
        if (gate.sandboxed(toolId)) {
            ids.forEach { FakeNotificationSandbox.restore(it) }
            clearSelection()
            viewModelScope.launch { emit(NotificationMessage.RESTORED, count = ids.size) }
            return
        }
        viewModelScope.launch {
            repository.restoreMany(ids)
            clearSelection()
            emit(NotificationMessage.RESTORED, count = ids.size)
        }
    }

    fun deleteForever(entry: NotificationEntry) {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.delete(entry.id)
            return
        }
        viewModelScope.launch {
            repository.deleteById(entry.id)
            emit(NotificationMessage.DELETED_FOREVER, count = 1)
        }
    }

    fun deleteSelectedForever() {
        val ids = uiState.value.selection.toList()
        if (ids.isEmpty()) return
        if (gate.sandboxed(toolId)) {
            ids.forEach { FakeNotificationSandbox.delete(it) }
            clearSelection()
            return
        }
        viewModelScope.launch {
            repository.deleteMany(ids)
            clearSelection()
            emit(NotificationMessage.DELETED_FOREVER, count = ids.size)
        }
    }

    fun emptyTrash() {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.emptyTrash()
            viewModelScope.launch { emit(NotificationMessage.TRASH_EMPTY) }
            return
        }
        viewModelScope.launch {
            repository.emptyTrash()
            emit(NotificationMessage.TRASH_EMPTY)
        }
    }

    fun clearAll() {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.clearAll()
            viewModelScope.launch { emit(NotificationMessage.CLEARED) }
            return
        }
        viewModelScope.launch {
            repository.softDeleteAllUnpinned()
            emit(NotificationMessage.CLEARED)
        }
    }

    fun dismissFromShade(entry: NotificationEntry) {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        val ok = NotificationVaultService.dismissActiveNotification(entry.notificationKey)
        if (ok) {
            viewModelScope.launch {
                repository.markRemovedByKey(entry.notificationKey.orEmpty())
                emit(NotificationMessage.DISMISSED_ACTIVE)
            }
        }
    }

    // ── App / category / settings actions ─────────────────────────────────

    fun hideApp(packageName: String) {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.hideApp(packageName)
            return
        }
        viewModelScope.launch {
            settingsRepository.addHiddenNotificationApp(packageName)
            emit(NotificationMessage.APP_HIDDEN)
        }
    }

    fun unhideApp(packageName: String) {
        if (gate.sandboxed(toolId)) {
            FakeNotificationSandbox.unhideApp(packageName)
            return
        }
        viewModelScope.launch {
            settingsRepository.removeHiddenNotificationApp(packageName)
            emit(NotificationMessage.APP_UNHIDDEN)
        }
    }

    fun updateAppCategory(packageName: String, category: String) {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        viewModelScope.launch {
            settingsRepository.setAppCategoryMapping(packageName, category)
            emit(NotificationMessage.CATEGORY_UPDATED)
        }
    }

    fun addCustomCategory(category: String) {
        val trimmed = category.trim()
        if (trimmed.isBlank() || trimmed.equals("All", ignoreCase = true)) return
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        viewModelScope.launch {
            val current = settingsRepository.customNotificationCategories.first()
            settingsRepository.setNotificationCategories(current + trimmed)
        }
    }

    fun removeCustomCategory(category: String) {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        viewModelScope.launch {
            val current = settingsRepository.customNotificationCategories.first()
            settingsRepository.setNotificationCategories(current - category)
        }
    }

    fun setVaultEnabled(enabled: Boolean) {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        viewModelScope.launch {
            settingsRepository.setNotificationVaultEnabled(enabled)
            refreshGate()
        }
    }

    fun setPrivilegedEnabled(enabled: Boolean) {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        viewModelScope.launch {
            settingsRepository.setPrivilegedNotificationsEnabled(enabled)
            refreshGate()
        }
    }

    fun setRetentionDays(days: Int) {
        if (gate.sandboxed(toolId)) {
            viewModelScope.launch { emit(NotificationMessage.SANDBOX) }
            return
        }
        viewModelScope.launch {
            settingsRepository.setNotificationRetentionDays(days)
            if (days > 0) {
                repository.clearOldNotifications(days)
            }
        }
    }

    suspend fun getAppDetails(packageName: String): AppDetails {
        if (gate.sandboxed(toolId)) {
            val last = FakeNotificationSandbox.lastForPackage(packageName)
            return AppDetails(
                appName = last?.appName ?: packageName,
                packageName = packageName,
                totalNotifications = FakeNotificationSandbox.countForPackage(packageName),
                lastNotification = last,
            )
        }
        val count = repository.getNotificationCountForPackage(packageName)
        val last = repository.getLastNotificationForPackage(packageName)
        return AppDetails(
            appName = last?.appName ?: packageName,
            packageName = packageName,
            totalNotifications = count,
            lastNotification = last,
        )
    }

    fun exportHistory(onComplete: (String?) -> Unit) {
        viewModelScope.launch {
            val list = uiState.value.entries
            val path = withContext(Dispatchers.IO) {
                try {
                    val adapter = moshi.adapter<List<NotificationEntry>>(
                        com.squareup.moshi.Types.newParameterizedType(
                            List::class.java,
                            NotificationEntry::class.java,
                        ),
                    )
                    val json = adapter.toJson(list)
                    val exportDir = File(application.getExternalFilesDir(null), "Exports").apply { mkdirs() }
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val file = File(exportDir, "notification_history_$timestamp.json")
                    file.writeText(json)
                    file.absolutePath
                } catch (_: Exception) {
                    null
                }
            }
            if (path != null) {
                emit(NotificationMessage.EXPORTED, detail = path)
            } else {
                emit(NotificationMessage.EXPORT_FAILED)
            }
            onComplete(path)
        }
    }

    fun listenerSettingsIntent(): Intent = NotificationGate.listenerSettingsIntent()
    fun shizukuInstallIntent(): Intent = NotificationGate.shizukuInstallIntent()
    fun appDetailsIntent(): Intent = NotificationGate.appDetailsIntent(application)

    fun groupedEntries(entries: List<NotificationEntry>): List<NotificationGroup> {
        if (entries.isEmpty()) return emptyList()
        val todayStart = startOfTodayMs()
        val yesterdayStart = todayStart - DAY_MS
        val pinned = mutableListOf<NotificationEntry>()
        val today = mutableListOf<NotificationEntry>()
        val yesterday = mutableListOf<NotificationEntry>()
        val older = mutableListOf<NotificationEntry>()
        for (entry in entries) {
            when {
                entry.isPinned -> pinned.add(entry)
                entry.timestamp >= todayStart -> today.add(entry)
                entry.timestamp >= yesterdayStart -> yesterday.add(entry)
                else -> older.add(entry)
            }
        }
        return buildList {
            if (pinned.isNotEmpty()) add(NotificationGroup(NotificationDateGroup.PINNED, pinned))
            if (today.isNotEmpty()) add(NotificationGroup(NotificationDateGroup.TODAY, today))
            if (yesterday.isNotEmpty()) add(NotificationGroup(NotificationDateGroup.YESTERDAY, yesterday))
            if (older.isNotEmpty()) add(NotificationGroup(NotificationDateGroup.OLDER, older))
        }
    }

    private fun filterEntries(
        list: List<NotificationEntry>,
        query: String,
        quickFilter: NotificationQuickFilter,
        category: String,
    ): List<NotificationEntry> {
        val todayStart = startOfTodayMs()
        val yesterdayStart = todayStart - DAY_MS
        val weekStart = todayStart - 6 * DAY_MS
        return list.filter { entry ->
            val matchesQuick = when (quickFilter) {
                NotificationQuickFilter.ALL, NotificationQuickFilter.SPAM -> true
                NotificationQuickFilter.TODAY -> entry.timestamp >= todayStart
                NotificationQuickFilter.YESTERDAY -> entry.timestamp in yesterdayStart until todayStart
                NotificationQuickFilter.WEEK -> entry.timestamp >= weekStart
            }
            val matchesCat = category == "All" || entry.category.equals(category, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                entry.appName.contains(query, ignoreCase = true) ||
                entry.packageName.contains(query, ignoreCase = true) ||
                (entry.title?.contains(query, ignoreCase = true) == true) ||
                (entry.text?.contains(query, ignoreCase = true) == true) ||
                (entry.bigText?.contains(query, ignoreCase = true) == true)
            matchesQuick && matchesCat && matchesQuery
        }
    }

    private fun startOfTodayMs(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private suspend fun emit(
        type: NotificationMessage,
        count: Int = 0,
        detail: String? = null,
        entryId: Long? = null,
    ) {
        _events.send(NotificationEvent.Message(type = type, count = count, detail = detail, entryId = entryId))
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
