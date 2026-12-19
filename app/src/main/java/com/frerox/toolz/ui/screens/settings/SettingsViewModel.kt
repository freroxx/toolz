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

package com.frerox.toolz.ui.screens.settings

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.frerox.toolz.data.device.DeviceSpecsRepository
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.skin.PinResult
import com.frerox.toolz.util.BackupWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val dashboardLayoutRepository: com.frerox.toolz.data.dashboard.DashboardLayoutRepository,
    private val database: com.frerox.toolz.data.AppDatabase,
    private val deviceSpecsRepository: DeviceSpecsRepository,
    private val widgetUpdateManager: com.frerox.toolz.widget.WidgetUpdateManager,
    private val skinRepository: com.frerox.toolz.data.skin.SkinRepository,
    private val launcherIconManager: com.frerox.toolz.data.skin.LauncherIconManager,
    private val customIconManager: com.frerox.toolz.data.skin.CustomIconManager,
    private val homeShortcutPinner: com.frerox.toolz.data.skin.HomeShortcutPinner,
    private val fontRepository: com.frerox.toolz.data.skin.FontRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private fun refreshWidgets() {
        viewModelScope.launch {
            try {
                widgetUpdateManager.refreshAllWidgets()
            } catch (_: Exception) { }
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    val stepGoal = repository.stepGoal
    val themeMode = repository.themeMode
    val dynamicColor = repository.dynamicColor
    val customPrimaryColor = repository.customPrimaryColor
    val customSecondaryColor = repository.customSecondaryColor
    val backgroundGradientEnabled = repository.backgroundGradientEnabled
    val worldClockZones = repository.worldClockZones
    
    val dashboardView = repository.dashboardView
    val recentToolsRows = repository.recentToolsRows

    val notificationsEnabled = repository.notificationsEnabled
    val notificationVaultEnabled = repository.notificationVaultEnabled
    val backgroundNotificationsEnabled = repository.backgroundNotificationsEnabled
    val whisperNotificationsEnabled = repository.whisperNotificationsEnabled
    val offlinePopupEnabled = repository.offlinePopupEnabled
    val stepNotifications = repository.stepNotifications
    val timerNotifications = repository.timerNotifications
    val voiceRecordNotifications = repository.voiceRecordNotifications
    val musicNotifications = repository.musicNotifications
    val fileConversionNotifications = repository.fileConversionNotifications
    val appUpdateNotifications = repository.appUpdateNotifications
    val taskReminderNotifications = repository.taskReminderNotifications
    val eventReminderNotifications = repository.eventReminderNotifications
    val pomodoroNotifications = repository.pomodoroNotifications
    val backupNotifications = repository.backupNotifications
    val flashlightNotificationsEnabled = repository.flashlightNotificationsEnabled
    val purgeShotNotifications = repository.purgeShotNotificationsEnabled

    val widgetBackgroundColor = repository.widgetBackgroundColor
    val widgetAccentColor = repository.widgetAccentColor
    val appWidgetsEnabled = repository.appWidgetsEnabled
    val widgetFollowDynamic = repository.widgetFollowDynamic
    val widgetShowArt = repository.widgetShowArt
    val widgetShowQueue = repository.widgetShowQueue
    val widgetScreenGoalMins = repository.widgetScreenGoalMins
    val widgetToolbarSlots = repository.widgetToolbarSlots
    val widgetTapAction = repository.widgetTapAction
    val widgetHaptics = repository.widgetHaptics

    val hapticFeedback = repository.hapticFeedback
    val hapticIntensity = repository.hapticIntensity
    val showQibla = repository.showQibla
    val stepCounterEnabled = repository.stepCounterEnabled
    val showToolzPill = repository.showToolzPill
    val fillThePillEnabled = repository.fillThePillEnabled
    val pillTodoEnabled = repository.pillTodoEnabled
    val pillFocusEnabled = repository.pillFocusEnabled
    val pillMusicEnabled = repository.pillMusicEnabled
    val pillTimerEnabled = repository.pillTimerEnabled
    val pillStopwatchEnabled = repository.pillStopwatchEnabled
    val pillPomodoroEnabled = repository.pillPomodoroEnabled
    val pillStepsEnabled = repository.pillStepsEnabled
    val pillRecorderEnabled = repository.pillRecorderEnabled
    val pillCaffeinateEnabled = repository.pillCaffeinateEnabled
    val pillFlashlightEnabled = repository.pillFlashlightEnabled
    val pillCatalogDownloadEnabled = repository.pillCatalogDownloadEnabled
    val pillLiquidGlassEnabled = repository.pillLiquidGlassEnabled
    val pillBatteryEnabled = repository.pillBatteryEnabled
    val pillActionsEnabled = repository.pillActionsEnabled
    val customActions = dashboardLayoutRepository.customActions

    /** Pin/unpin an existing saved action for the pill (cap enforced). */
    fun setCustomActionPinnedToPill(actionId: String, pinned: Boolean) {
        viewModelScope.launch {
            val dao = database.dashboardDao()
            val current = dao.getCustomActionById(actionId) ?: return@launch
            if (pinned && !current.pinToPill) {
                val pinnedCount = dao.getCustomActionsOnce().count { it.pinToPill }
                if (pinnedCount >= com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS) {
                    Toast.makeText(
                        context,
                        "Pill is full — unpin an action first (max ${com.frerox.toolz.data.settings.PillPageId.MAX_PINNED_ACTIONS})",
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@launch
                }
            }
            dao.upsertCustomAction(current.copy(pinToPill = pinned))
        }
    }
    val dashboardGridColumns = repository.dashboardGridColumns
    val dashboardDensity = repository.dashboardDensity
    val dashboardShowToolLabels = repository.dashboardShowToolLabels
    val dashboardStatusVisible = repository.dashboardStatusVisible
    val dashboardControlBarItems = repository.dashboardControlBarItems
    val dashboardHomes = dashboardLayoutRepository.homes
    val dashboardSections = dashboardLayoutRepository.sections
    val pillPageOrder = repository.pillPageOrder
    val featuredEngineEnabled = repository.featuredEngineEnabled
    val featuredShowReasons = repository.featuredShowReasons
    val caffeinateAutoSummaryNotification = repository.caffeinateAutoSummaryNotification
    val caffeinateNotificationsEnabled = repository.caffeinateNotificationsEnabled

    fun setCaffeinateAutoSummaryNotification(enabled: Boolean) {
        viewModelScope.launch { repository.setCaffeinateAutoSummaryNotification(enabled) }
    }

    fun setCaffeinateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setCaffeinateNotificationsEnabled(enabled) }
    }
    val backupFrequency = repository.backupFrequency
    val appLanguage = repository.appLanguage
    val userName = repository.userName
    val autoUpdateEnabled = repository.autoUpdateEnabled
    val offlineModeEnabled = repository.offlineModeEnabled
    val autoOfflineEnabled = repository.autoOfflineEnabled

    val musicAudioFocus = repository.musicAudioFocus
    val musicAudioFocusDucking = repository.musicAudioFocusDucking
    val musicShakeToSkip = repository.musicShakeToSkip
    val musicShakeSensitivity = repository.musicShakeSensitivity
    val musicPlaybackSpeed = repository.musicPlaybackSpeed
    val musicEqualizerPreset = repository.musicEqualizerPreset
    val showMusicVisualizer = repository.showMusicVisualizer
    val musicAiEnabled = repository.musicAiEnabled
    val clipboardAiEnabled = repository.clipboardAiEnabled
    val clipboardMonitoringEnabled = repository.clipboardMonitoringEnabled
    val clipboardRetentionDays = repository.clipboardRetentionDays
    val clipboardExcludeSensitive = repository.clipboardExcludeSensitive
    val musicKeepScreenOnLyrics = repository.musicKeepScreenOnLyrics
    val karaokeEnabled = repository.karaokeEnabled
    val aiClipboardMonitoringEnabled = repository.aiClipboardMonitoringEnabled
    val aiSearchEnabled = repository.aiSearchEnabled
    val aiSearchChatEnabled = repository.aiSearchChatEnabled

    val performanceMode = repository.performanceMode
    val showTopAppBarDescriptions = repository.showTopAppBarDescriptions

    val customRingtoneEnabled = repository.customRingtoneEnabled
    val customRingtoneUri = repository.customRingtoneUri

    val converterCustomOutputPath = repository.converterCustomOutputPath
    val pdfAiToolsEnabled = repository.pdfAiToolsEnabled
    val notepadAiToolsEnabled = repository.notepadAiToolsEnabled

    // ---- Developer Mode (master + sandboxes) ----
    val developerModeEnabled = repository.developerModeEnabled
    val privilegedMasterEnabled = repository.privilegedMasterEnabled

    fun setPrivilegedMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPrivilegedMasterEnabled(enabled)
            com.frerox.toolz.util.shizuku.ShizukuHelper.masterEnabled = enabled
        }
    }
    val allSpoofFlags = repository.allSpoofFlags

    fun setDeveloperModeEnabled(enabled: Boolean, onComplete: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val success = runCatching { repository.setDeveloperModeEnabled(enabled) }.isSuccess
        onComplete(success)
    }

    fun setStepGoal(goal: Int) = viewModelScope.launch { repository.setStepGoal(goal) }
    fun setThemeMode(mode: String) = viewModelScope.launch { repository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch {
        repository.setDynamicColor(enabled)
        // Adapt to theme defaults on when leaving Dynamic colors, so the icon's
        // tuned light/dark theme takes over accents immediately. The user can
        // still switch Adapt off afterwards; that choice is respected.
        if (!enabled) repository.setAppIconAdaptTheme(true)
    }
    fun setCustomPrimaryColor(color: Int?) = viewModelScope.launch { repository.setCustomPrimaryColor(color) }
    fun setCustomSecondaryColor(color: Int?) = viewModelScope.launch { repository.setCustomSecondaryColor(color) }
    fun setBackgroundGradientEnabled(enabled: Boolean) = viewModelScope.launch { repository.setBackgroundGradientEnabled(enabled) }
    
    fun setDashboardView(view: String) = viewModelScope.launch { repository.setDashboardView(view) }
    fun setRecentToolsRows(rows: Int) = viewModelScope.launch { repository.setRecentToolsRows(rows) }

    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setNotificationsEnabled(enabled) }
    fun setNotificationVaultEnabled(enabled: Boolean) = viewModelScope.launch { repository.setNotificationVaultEnabled(enabled) }
    fun setBackgroundNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setBackgroundNotificationsEnabled(enabled) }
    fun setWhisperNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setWhisperNotificationsEnabled(enabled) }
    fun setOfflinePopupEnabled(enabled: Boolean) = viewModelScope.launch { repository.setOfflinePopupEnabled(enabled) }
    fun setStepNotifications(enabled: Boolean) = viewModelScope.launch { repository.setStepNotifications(enabled) }
    fun setTimerNotifications(enabled: Boolean) = viewModelScope.launch { repository.setTimerNotifications(enabled) }
    fun setVoiceRecordNotifications(enabled: Boolean) = viewModelScope.launch { repository.setVoiceRecordNotifications(enabled) }
    fun setMusicNotifications(enabled: Boolean) = viewModelScope.launch { repository.setMusicNotifications(enabled) }
    fun setFileConversionNotifications(enabled: Boolean) = viewModelScope.launch { repository.setFileConversionNotifications(enabled) }
    fun setAppUpdateNotifications(enabled: Boolean) = viewModelScope.launch { repository.setAppUpdateNotifications(enabled) }
    fun setTaskReminderNotifications(enabled: Boolean) = viewModelScope.launch { repository.setTaskReminderNotifications(enabled) }
    fun setEventReminderNotifications(enabled: Boolean) = viewModelScope.launch { repository.setEventReminderNotifications(enabled) }
    fun setPomodoroNotifications(enabled: Boolean) = viewModelScope.launch { repository.setPomodoroNotifications(enabled) }
    fun setBackupNotifications(enabled: Boolean) = viewModelScope.launch { repository.setBackupNotifications(enabled) }
    fun setFlashlightNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setFlashlightNotificationsEnabled(enabled) }
    fun setPurgeShotNotifications(enabled: Boolean) = viewModelScope.launch { repository.setPurgeShotNotificationsEnabled(enabled) }

    fun setWidgetBackgroundColor(color: Int) = viewModelScope.launch { repository.setWidgetBackgroundColor(color); refreshWidgets() }
    fun setWidgetAccentColor(color: Int) = viewModelScope.launch { repository.setWidgetAccentColor(color); refreshWidgets() }
    fun setAppWidgetsEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setAppWidgetsEnabled(enabled)
        com.frerox.toolz.widget.livingframes.LivingFramesWidgetHelper.setAppWidgetsComponentEnabled(context, enabled)
        refreshWidgets()
    }
    fun setWidgetFollowDynamic(enabled: Boolean) = viewModelScope.launch { repository.setWidgetFollowDynamic(enabled); refreshWidgets() }
    fun setWidgetShowArt(enabled: Boolean) = viewModelScope.launch { repository.setWidgetShowArt(enabled); refreshWidgets() }
    fun setWidgetShowQueue(enabled: Boolean) = viewModelScope.launch { repository.setWidgetShowQueue(enabled); refreshWidgets() }
    fun setWidgetScreenGoalMins(mins: Int) = viewModelScope.launch { repository.setWidgetScreenGoalMins(mins); refreshWidgets() }
    fun setWidgetToolbarSlots(slots: Set<String>) = viewModelScope.launch { repository.setWidgetToolbarSlots(slots); refreshWidgets() }
    fun setWidgetTapAction(action: String) = viewModelScope.launch { repository.setWidgetTapAction(action); refreshWidgets() }
    fun setWidgetHaptics(enabled: Boolean) = viewModelScope.launch { repository.setWidgetHaptics(enabled); refreshWidgets() }

    fun setHapticFeedback(enabled: Boolean) = viewModelScope.launch { repository.setHapticFeedback(enabled) }
    fun setHapticIntensity(intensity: Float) = viewModelScope.launch { repository.setHapticIntensity(intensity) }
    fun setShowQibla(enabled: Boolean) = viewModelScope.launch { repository.setShowQibla(enabled) }
    fun setStepCounterEnabled(enabled: Boolean) = viewModelScope.launch { repository.setStepCounterEnabled(enabled) }
    fun setShowToolzPill(enabled: Boolean) = viewModelScope.launch { repository.setShowToolzPill(enabled) }
    fun setPillLiquidGlassEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillLiquidGlassEnabled(enabled) }
    fun setPillBatteryEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillBatteryEnabled(enabled) }
    fun setPillActionsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillActionsEnabled(enabled) }
    fun setDashboardGridColumns(columns: Int) = viewModelScope.launch { repository.setDashboardGridColumns(columns) }
    fun setDashboardDensity(density: String) = viewModelScope.launch {
        repository.setDashboardDensity(density)
        dashboardLayoutRepository.applyDensityToDefaultHome(density)
    }
    fun setDashboardShowToolLabels(show: Boolean) = viewModelScope.launch { repository.setDashboardShowToolLabels(show) }
    fun setDashboardStatusVisible(visible: Boolean) = viewModelScope.launch { repository.setDashboardStatusVisible(visible) }
    fun setDashboardControlBarItems(ids: List<String>) = viewModelScope.launch { repository.setDashboardControlBarItems(ids) }
    fun resetDashboardControlBarItems() = viewModelScope.launch { repository.resetDashboardControlBarItems() }
    fun setSectionEnabled(sectionId: String, enabled: Boolean) = viewModelScope.launch {
        dashboardLayoutRepository.setSectionEnabled(sectionId, enabled)
    }
    fun setPillPageOrder(order: List<String>) = viewModelScope.launch { repository.setPillPageOrder(order) }
    fun resetPillToDefaults() = viewModelScope.launch { repository.resetPillToDefaults() }
    fun setFeaturedEngineEnabled(enabled: Boolean) = viewModelScope.launch { repository.setFeaturedEngineEnabled(enabled) }
    fun setFeaturedShowReasons(show: Boolean) = viewModelScope.launch { repository.setFeaturedShowReasons(show) }
    fun clearFeaturedLearningHistory() = viewModelScope.launch {
        database.dashboardDao().deleteAllUsageEvents()
        database.dashboardDao().deleteAllFeedback()
    }
    fun setFillThePillEnabled(enabled: Boolean) = viewModelScope.launch { repository.setFillThePillEnabled(enabled) }
    fun setPillTodoEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillTodoEnabled(enabled) }
    fun setPillFocusEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillFocusEnabled(enabled) }
    fun setPillMusicEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillMusicEnabled(enabled) }
    fun setPillTimerEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillTimerEnabled(enabled) }
    fun setPillStopwatchEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillStopwatchEnabled(enabled) }
    fun setPillPomodoroEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillPomodoroEnabled(enabled) }
    fun setPillStepsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillStepsEnabled(enabled) }
    fun setPillRecorderEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillRecorderEnabled(enabled) }
    fun setPillCaffeinateEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillCaffeinateEnabled(enabled) }
    fun setPillFlashlightEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillFlashlightEnabled(enabled) }
    fun setPillCatalogDownloadEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPillCatalogDownloadEnabled(enabled) }
    fun setBackupFrequency(freq: String) = viewModelScope.launch { 
        repository.setBackupFrequency(freq)
        scheduleBackup(freq)
    }
    fun setUserName(name: String) = viewModelScope.launch { repository.setUserName(name) }
    fun setAppLanguage(lang: String) = viewModelScope.launch { repository.setAppLanguage(lang) }
    fun setAutoUpdateEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAutoUpdateEnabled(enabled) }
    fun setOfflineModeEnabled(enabled: Boolean) = viewModelScope.launch { repository.setOfflineModeEnabled(enabled) }
    fun setAutoOfflineEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAutoOfflineEnabled(enabled) }

    fun setMusicAudioFocus(enabled: Boolean) = viewModelScope.launch { repository.setMusicAudioFocus(enabled) }
    fun setMusicAudioFocusDucking(enabled: Boolean) = viewModelScope.launch { repository.setMusicAudioFocusDucking(enabled) }
    fun setMusicShakeToSkip(enabled: Boolean) = viewModelScope.launch { repository.setMusicShakeToSkip(enabled) }
    fun setMusicShakeSensitivity(sensitivity: Float) = viewModelScope.launch { repository.setMusicShakeSensitivity(sensitivity) }
    fun setMusicPlaybackSpeed(speed: Float) = viewModelScope.launch { repository.setMusicPlaybackSpeed(speed) }
    fun setShowMusicVisualizer(enabled: Boolean) = viewModelScope.launch { repository.setShowMusicVisualizer(enabled) }
    fun setMusicAiEnabled(enabled: Boolean) = viewModelScope.launch { repository.setMusicAiEnabled(enabled) }
    fun setMusicKeepScreenOnLyrics(enabled: Boolean) = viewModelScope.launch { repository.setMusicKeepScreenOnLyrics(enabled) }
    fun setKaraokeEnabled(enabled: Boolean) = viewModelScope.launch { repository.setKaraokeEnabled(enabled) }

    fun setPerformanceMode(enabled: Boolean) = viewModelScope.launch { repository.setPerformanceMode(enabled) }
    fun setShowTopAppBarDescriptions(enabled: Boolean) = viewModelScope.launch { repository.setShowTopAppBarDescriptions(enabled) }

    // ── Liquid Glass ────────────────────────────────────────────────────────
    val liquidGlassModeEnabled = repository.liquidGlassModeEnabled

    /**
     * Persist the mode only. Changing the launcher icon while the settings screen
     * is foreground made the launcher drop the task (the enabled alias is swapped
     * under it), which is why the app appeared to close with no prompt. The icon
     * is now re-asserted on the next cold start by [com.frerox.toolz.ToolzApplication]
     * — gated on this flag — and the UI shows the same restart dialog as normal
     * icon changes.
     */
    fun setLiquidGlassModeEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setLiquidGlassModeEnabled(enabled)
    }

    /** Await the persisted flag before restarting so the fresh process reads it. */
    suspend fun persistLiquidGlassMode(enabled: Boolean) {
        repository.setLiquidGlassModeEnabled(enabled)
    }
    val liquidGlassDisabledIconIds = repository.liquidGlassDisabledIconIds
    fun toggleLiquidGlassIcon(iconId: String) =
        viewModelScope.launch { repository.toggleLiquidGlassIcon(iconId) }

    val liquidGlassBlurRadius = repository.liquidGlassBlurRadius
    fun setLiquidGlassBlurRadius(radius: Float) =
        viewModelScope.launch { repository.setLiquidGlassBlurRadius(radius) }

    val liquidGlassTintAlpha = repository.liquidGlassTintAlpha
    fun setLiquidGlassTintAlpha(alpha: Float) =
        viewModelScope.launch { repository.setLiquidGlassTintAlpha(alpha) }

    val liquidGlassRefraction = repository.liquidGlassRefraction
    fun setLiquidGlassRefraction(refraction: Float) =
        viewModelScope.launch { repository.setLiquidGlassRefraction(refraction) }

    fun setCustomRingtoneEnabled(enabled: Boolean) = viewModelScope.launch { repository.setCustomRingtoneEnabled(enabled) }
    fun setCustomRingtoneUri(uri: String?) = viewModelScope.launch { repository.setCustomRingtoneUri(uri) }

    fun setConverterCustomOutputPath(path: String?) = viewModelScope.launch { repository.setConverterCustomOutputPath(path) }
    fun setAiSearchChatEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAiSearchChatEnabled(enabled) }
    fun setAiSearchEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAiSearchEnabled(enabled) }

    fun clearDeviceInfoCache() = viewModelScope.launch {
        deviceSpecsRepository.clearCache()
    }

    fun setPdfAiToolsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setPdfAiToolsEnabled(enabled) }
    fun setNotepadAiToolsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setNotepadAiToolsEnabled(enabled) }
    fun setAiClipboardMonitoringEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAiClipboardMonitoringEnabled(enabled) }
    fun setClipboardAiEnabled(enabled: Boolean) = viewModelScope.launch { repository.setClipboardAiEnabled(enabled) }
    fun setClipboardMonitoringEnabled(enabled: Boolean) = viewModelScope.launch { repository.setClipboardMonitoringEnabled(enabled) }
    fun setClipboardRetentionDays(days: Int) = viewModelScope.launch { repository.setClipboardRetentionDays(days) }
    fun setClipboardExcludeSensitive(enabled: Boolean) = viewModelScope.launch { repository.setClipboardExcludeSensitive(enabled) }

    fun scheduleBackup(frequency: String) {
        val workManager = WorkManager.getInstance(context)
        val repeatInterval = when(frequency) {
            "Daily" -> 1L
            "Weekly" -> 7L
            "Monthly" -> 30L
            else -> 0L
        }

        if (repeatInterval == 0L) {
            workManager.cancelUniqueWork("backup_work")
            return
        }

        val workRequest = PeriodicWorkRequestBuilder<BackupWorker>(repeatInterval, java.util.concurrent.TimeUnit.DAYS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            "backup_work",
            ExistingPeriodicWorkPolicy.UPDATE,
            workRequest
        )
    }

    fun resetOnboarding() = viewModelScope.launch {
        repository.resetOnboarding()
        repository.setUserName("")
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            database.clearAllTables()
        }
    }

    // ---- App Skin (icon + skins) ----
    val appIconPresetId = repository.appIconPresetId
    val appIconShape = repository.appIconShape
    val appIconCustomPath = repository.appIconCustomPath
    val appIconAdaptTheme = repository.appIconAdaptTheme
    val appIconFollowDynamic = repository.appIconFollowDynamic
    val appIconBgOverride = repository.appIconBgOverride
    val appIconFgOverride = repository.appIconFgOverride
    val appIconStrokeOverride = repository.appIconStrokeOverride
    val appIconGradientEnabled = repository.appIconGradientEnabled
    val activeSkinId = repository.activeSkinId
    val recentSkinIds = repository.recentSkinIds
    val skins = skinRepository.skins
    val skinsSyncing = skinRepository.syncing
    val mySubmissions = skinRepository.mySubmissions
    val submissionStatuses = skinRepository.submissionStatuses

    fun setAppIconPresetId(id: String) = viewModelScope.launch {
        repository.setAppIconPresetId(id)
        repository.setActiveSkinId(null)
        try {
            val shape = try { repository.appIconShape.first() } catch (_: Exception) { null }
            if (id == com.frerox.toolz.data.skin.IconCatalog.CUSTOM_ID) {
                if (!launcherIconManager.applyCustomPhoto(shape)) {
                    repository.setAppIconPresetId(com.frerox.toolz.data.skin.IconCatalog.DEFAULT_ID)
                    launcherIconManager.apply(com.frerox.toolz.data.skin.IconCatalog.DEFAULT_ID, shape)
                }
            } else {
                launcherIconManager.apply(id, shape)
            }
        } catch (_: Exception) { }
    }
    fun setAppIconShape(shape: String) = viewModelScope.launch {
        repository.setAppIconShape(shape)
        repository.setActiveSkinId(null)
        try {
            val preset = try { repository.appIconPresetId.first() } catch (_: Exception) { null }
            if (preset == com.frerox.toolz.data.skin.IconCatalog.CUSTOM_ID) {
                launcherIconManager.applyCustomPhoto(shape)
            } else {
                launcherIconManager.apply(preset ?: "grape-haze", shape)
            }
            // Pinned Home-screen tiles are shape-specific snapshots.
            homeShortcutPinner.refreshPinnedPresets(shape)
        } catch (_: Exception) { }
    }
    /** Pins this preset's real art to the Home screen — icon packs ignore alias tiles. */
    fun pinPresetToHome(presetId: String, onResult: (PinResult) -> Unit = {}) = viewModelScope.launch {
        val shape = try { repository.appIconShape.first() } catch (_: Exception) { null }
        onResult(homeShortcutPinner.pinPreset(presetId, shape))
    }
    fun pinCustomPhotoToHome(onResult: (PinResult) -> Unit = {}) = viewModelScope.launch {
        onResult(homeShortcutPinner.pinCustomPhoto())
    }
    /** Saves a device photo as the custom icon and applies it everywhere. Returns false on failure. */
    fun applyCustomPhoto(uri: android.net.Uri, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        try {
            val path = customIconManager.saveFromUri(uri)
            if (path == null) { onDone(false); return@launch }
            repository.setAppIconCustomPath(path)
            repository.setAppIconPresetId(com.frerox.toolz.data.skin.IconCatalog.CUSTOM_ID)
            repository.setActiveSkinId(null)
            val shape = try { repository.appIconShape.first() } catch (_: Exception) { null }
            launcherIconManager.applyCustomPhoto(shape)
            refreshWidgets()
            onDone(true)
        } catch (_: Exception) { onDone(false) }
    }
    fun clearCustomPhoto() = viewModelScope.launch {
        try { customIconManager.clear() } catch (_: Exception) { }
        repository.setAppIconCustomPath(null)
        setAppIconPresetId(com.frerox.toolz.data.skin.IconCatalog.DEFAULT_ID)
    }
    fun setAppIconAdaptTheme(enabled: Boolean) = viewModelScope.launch { repository.setAppIconAdaptTheme(enabled) }
    fun setAppIconFollowDynamic(enabled: Boolean) = viewModelScope.launch { repository.setAppIconFollowDynamic(enabled) }
    fun setAppIconBgOverride(color: Int?) = viewModelScope.launch { repository.setAppIconBgOverride(color) }
    fun setAppIconFgOverride(color: Int?) = viewModelScope.launch { repository.setAppIconFgOverride(color) }
    fun setAppIconStrokeOverride(color: Int?) = viewModelScope.launch { repository.setAppIconStrokeOverride(color) }
    fun setAppIconGradientEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAppIconGradientEnabled(enabled) }
    fun clearIconOverrides() = viewModelScope.launch {
        repository.setAppIconBgOverride(null)
        repository.setAppIconFgOverride(null)
        repository.setAppIconStrokeOverride(null)
    }
    fun refreshSkins(force: Boolean = false) = viewModelScope.launch {
        try {
            skinRepository.refreshMySubmissions()
            skinRepository.syncIfStale(force)
            skinRepository.refreshSubmissionStatuses()
        } catch (_: Exception) { }
    }
    fun applySkin(skin: com.frerox.toolz.data.skin.SkinDto) = viewModelScope.launch {
        try {
            skinRepository.apply(skin)
            launcherIconManager.apply(skin.iconPresetId, skin.iconShape)
            val normalizedFont = com.frerox.toolz.data.skin.FontCatalog.normalizeForSkin(skin.fontId)
            if (normalizedFont != com.frerox.toolz.data.skin.FontCatalog.DEFAULT_ID &&
                !fontRepository.isAvailableOffline(normalizedFont)
            ) {
                fontRepository.downloadFont(com.frerox.toolz.data.skin.FontCatalog.find(normalizedFont))
            }
        } catch (_: Exception) { }
    }

    // ---- Fonts ----
    val appFontId = fontRepository.activeFontId
    val customFonts = fontRepository.customFonts
    val downloadedFontIds = fontRepository.downloadedIds
    val downloadingFontId = fontRepository.downloadingId
    val fontDownloadError = fontRepository.downloadError

    fun resolveFontFamily(
        fontId: String,
        customList: List<com.frerox.toolz.data.skin.CustomFontMeta> = emptyList(),
    ): androidx.compose.ui.text.font.FontFamily =
        fontRepository.resolveFontFamily(fontId, customList)

    fun fontDisplayName(
        fontId: String?,
        customList: List<com.frerox.toolz.data.skin.CustomFontMeta> = emptyList(),
    ): String = fontRepository.displayNameFor(fontId, customList)

    fun isFontAvailableOffline(fontId: String): Boolean = fontRepository.isAvailableOffline(fontId)

    fun hasInternetForFonts(): Boolean = fontRepository.hasInternetConnection()

    fun selectFont(
        fontId: String,
        onOffline: ((String) -> Unit)? = null,
        onError: ((String) -> Unit)? = null,
    ) = viewModelScope.launch {
        val res = fontRepository.selectFont(fontId)
        res.onFailure { e ->
            if (e is com.frerox.toolz.data.skin.NoInternetFontException) {
                onOffline?.invoke(e.fontName)
            } else {
                onError?.invoke(e.message ?: "Could not load font.")
            }
        }
    }

    fun importCustomFont(
        uri: Uri,
        fallbackName: String? = null,
        onResult: (Result<com.frerox.toolz.data.skin.CustomFontMeta>) -> Unit,
    ) = viewModelScope.launch {
        onResult(fontRepository.importCustomFont(uri, fallbackName))
    }

    fun deleteCustomFont(id: String) = viewModelScope.launch {
        fontRepository.deleteCustomFont(id)
    }

    fun clearFontDownloadError() {
        fontRepository.clearDownloadError()
    }
    fun submitCurrentAsSkin(name: String, author: String, onResult: (Result<String>) -> Unit) = viewModelScope.launch {
        try {
            val snap = skinRepository.snapshotCurrent(name, author)
            val r = skinRepository.submit(name, author, snap)
            onResult(r)
        } catch (e: Exception) {
            onResult(Result.failure(e))
        }
    }

}
