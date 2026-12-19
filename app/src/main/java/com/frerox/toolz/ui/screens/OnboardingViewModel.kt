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

package com.frerox.toolz.ui.screens

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.ai.AiSettingsManager
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.DeviceSpecHelper
import com.frerox.toolz.data.update.UpdateCheckResult
import com.frerox.toolz.data.update.UpdateManager
import com.frerox.toolz.util.shizuku.ShizukuHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val aiSettingsManager: AiSettingsManager,
    private val updateManager: UpdateManager,
    private val launcherIconManager: com.frerox.toolz.data.skin.LauncherIconManager,
    private val fontRepository: com.frerox.toolz.data.skin.FontRepository,
) : ViewModel() {

    data class OnboardingState(
        val name: String = "",
        val themeMode: String = "SYSTEM",
        val dynamicColor: Boolean = true,
        val backgroundGradient: Boolean = true,
        val liquidGlassEnabled: Boolean = false,
        val adaptiveTextFonts: Boolean = true,
        val performanceMode: Boolean = false,
        val groqApiKey: String = "",
        val notificationsEnabled: Boolean = true,
        val backgroundNotificationsEnabled: Boolean = true,
        val vaultEnabled: Boolean = true,
        val whisperNotificationsEnabled: Boolean = true,
        val shizukuAuthorized: Boolean = false,
        val deviceSpecs: DeviceSpecHelper.DeviceSpecs? = null,
        val updateState: UpdateCheckResult? = null,
        // Step 6 — Preferences (curated subset grouped into AI / Notifications /
        // Interface & HUD / News). Defaults mirror SettingsRepository.
        val offlineMode: Boolean = false,
        val autoOffline: Boolean = true,
        val offlinePopup: Boolean = true,
        val aiSearchChat: Boolean = true,
        val clipboardAi: Boolean = true,
        val aiClipboardMonitoring: Boolean = false,
        val pdfAiTools: Boolean = true,
        val notepadAiTools: Boolean = true,
        val musicAi: Boolean = true,
        val hapticFeedback: Boolean = true,
        val showToolzPill: Boolean = true,
        val newsEnabled: Boolean = true,
        val newsNotifications: Boolean = true,
        // Step 7 — Language (codes match locales_config + Settings).
        val appLanguage: String = "en",
        // App Skin step — icon + skin (defaults mirror SettingsRepository)
        val iconPresetId: String = "grape-haze",
        val iconShape: String = "HEXAGON",
        val iconAdaptTheme: Boolean = true,
        val iconFollowDynamic: Boolean = true,
        val activeSkinId: String? = null,
        val appFontId: String = com.frerox.toolz.data.skin.FontCatalog.DEFAULT_ID,
    )

    private val _uiState = MutableStateFlow(OnboardingState())
    val uiState = _uiState.asStateFlow()

    init {
        val specs = DeviceSpecHelper.getDeviceSpecs(context)
        _uiState.update { it.copy(
            deviceSpecs = specs,
            performanceMode = specs.recommendPerformanceMode,
            shizukuAuthorized = ShizukuHelper.isAuthorized()
        ) }
    }

    fun refreshShizukuStatus() {
        _uiState.update { it.copy(shizukuAuthorized = ShizukuHelper.isAuthorized()) }
    }

    fun updateName(name: String) = _uiState.update { it.copy(name = name) }
    fun updateTheme(mode: String) = _uiState.update { it.copy(themeMode = mode) }
    fun updateDynamicColor(enabled: Boolean) = _uiState.update {
        // Mirror the settings default: leaving Dynamic colors turns Adapt on,
        // so the picked icon's tuned theme applies unless the user opts out.
        if (enabled) it.copy(dynamicColor = true)
        else it.copy(dynamicColor = false, iconAdaptTheme = true)
    }
    fun updateGradient(enabled: Boolean) = _uiState.update { it.copy(backgroundGradient = enabled) }
    fun updateLiquidGlass(enabled: Boolean) = _uiState.update { it.copy(liquidGlassEnabled = enabled) }
    fun updateAdaptiveTextFonts(enabled: Boolean) {
        _uiState.update { it.copy(adaptiveTextFonts = enabled) }
        // Persist now, not only at finish: the toggle drives the live density
        // in MainActivity, and a kill before the last step must not lose it.
        viewModelScope.launch { settingsRepository.setAdaptiveTextFonts(enabled) }
    }
    fun updatePerformanceMode(enabled: Boolean) = _uiState.update { it.copy(performanceMode = enabled) }
    fun updateGroqKey(key: String) = _uiState.update { it.copy(groqApiKey = key) }
    fun updateNotifications(enabled: Boolean) = _uiState.update { it.copy(notificationsEnabled = enabled) }
    fun updateBackgroundNotifications(enabled: Boolean) = _uiState.update { it.copy(backgroundNotificationsEnabled = enabled) }
    fun updateVault(enabled: Boolean) = _uiState.update { it.copy(vaultEnabled = enabled) }
    fun updateWhisperNotifications(enabled: Boolean) = _uiState.update { it.copy(whisperNotificationsEnabled = enabled) }
    fun updateOfflineMode(enabled: Boolean) = _uiState.update { it.copy(offlineMode = enabled) }
    fun updateAutoOffline(enabled: Boolean) = _uiState.update { it.copy(autoOffline = enabled) }
    fun updateOfflinePopup(enabled: Boolean) = _uiState.update { it.copy(offlinePopup = enabled) }
    fun updateAiSearchChat(enabled: Boolean) = _uiState.update { it.copy(aiSearchChat = enabled) }
    fun updateClipboardAi(enabled: Boolean) = _uiState.update { it.copy(clipboardAi = enabled) }
    fun updateAiClipboardMonitoring(enabled: Boolean) = _uiState.update { it.copy(aiClipboardMonitoring = enabled) }
    fun updatePdfAiTools(enabled: Boolean) = _uiState.update { it.copy(pdfAiTools = enabled) }
    fun updateNotepadAiTools(enabled: Boolean) = _uiState.update { it.copy(notepadAiTools = enabled) }
    fun updateMusicAi(enabled: Boolean) = _uiState.update { it.copy(musicAi = enabled) }
    fun updateHapticFeedback(enabled: Boolean) = _uiState.update { it.copy(hapticFeedback = enabled) }
    fun updateShowToolzPill(enabled: Boolean) = _uiState.update { it.copy(showToolzPill = enabled) }
    fun updateNewsEnabled(enabled: Boolean) = _uiState.update { it.copy(newsEnabled = enabled) }
    fun updateNewsNotifications(enabled: Boolean) = _uiState.update { it.copy(newsNotifications = enabled) }
    fun updateAppLanguage(lang: String) = _uiState.update { it.copy(appLanguage = lang) }
    fun updateIconPreset(id: String) = _uiState.update { it.copy(iconPresetId = id, activeSkinId = null) }
    fun updateIconShape(shape: String) = _uiState.update { it.copy(iconShape = shape) }
    fun updateIconAdaptTheme(enabled: Boolean) = _uiState.update { it.copy(iconAdaptTheme = enabled) }
    fun updateIconFollowDynamic(enabled: Boolean) = _uiState.update { it.copy(iconFollowDynamic = enabled) }
    fun updateAppFont(fontId: String) {
        val clean = com.frerox.toolz.data.skin.FontCatalog.normalizeForSkin(fontId)
        _uiState.update { it.copy(appFontId = clean) }
        viewModelScope.launch { settingsRepository.setAppFontId(clean) }
    }
    fun resolveFontFamily(fontId: String): androidx.compose.ui.text.font.FontFamily =
        fontRepository.resolveFontFamily(fontId)
    fun applySkinPreset(skin: com.frerox.toolz.data.skin.SkinDto) = _uiState.update {
        val skinFont = com.frerox.toolz.data.skin.FontCatalog.normalizeForSkin(skin.fontId)
        it.copy(
            themeMode = skin.themeMode,
            dynamicColor = skin.dynamicColor,
            iconPresetId = skin.iconPresetId,
            iconShape = skin.iconShape,
            iconAdaptTheme = skin.iconAdaptTheme,
            iconFollowDynamic = skin.iconFollowDynamic,
            activeSkinId = skin.id,
            appFontId = skinFont,
        )
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _uiState.update { it.copy(updateState = null) }
            delay(1500) // Aesthetic delay for animation
            val result = updateManager.checkForResult(showNotification = false, force = true)
            _uiState.update { it.copy(updateState = result) }
        }
    }

    private var finishing = false

    fun finishOnboarding(onPersisted: (() -> Unit)? = null) {
        // One-shot: the Ready step can be tapped twice while settings are still
        // being written.
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            try {
                val s = uiState.value
                settingsRepository.setUserName(s.name)
                settingsRepository.setThemeMode(s.themeMode)
                settingsRepository.setDynamicColor(s.dynamicColor)
                settingsRepository.setBackgroundGradientEnabled(s.backgroundGradient)
                settingsRepository.setLiquidGlassModeEnabled(s.liquidGlassEnabled)
                settingsRepository.setAdaptiveTextFonts(s.adaptiveTextFonts)
                settingsRepository.setPerformanceMode(s.performanceMode)
                settingsRepository.setNotificationsEnabled(s.notificationsEnabled)
                settingsRepository.setBackgroundNotificationsEnabled(s.backgroundNotificationsEnabled)
                settingsRepository.setNotificationVaultEnabled(s.vaultEnabled)
                settingsRepository.setWhisperNotificationsEnabled(s.whisperNotificationsEnabled)
                // Preferences step
                settingsRepository.setOfflineModeEnabled(s.offlineMode)
                settingsRepository.setAutoOfflineEnabled(s.autoOffline)
                settingsRepository.setOfflinePopupEnabled(s.offlinePopup)
                settingsRepository.setAiSearchChatEnabled(s.aiSearchChat)
                settingsRepository.setClipboardAiEnabled(s.clipboardAi)
                settingsRepository.setAiClipboardMonitoringEnabled(s.aiClipboardMonitoring)
                settingsRepository.setPdfAiToolsEnabled(s.pdfAiTools)
                settingsRepository.setNotepadAiToolsEnabled(s.notepadAiTools)
                settingsRepository.setMusicAiEnabled(s.musicAi)
                settingsRepository.setHapticFeedback(s.hapticFeedback)
                settingsRepository.setShowToolzPill(s.showToolzPill)
                settingsRepository.setNewsEnabled(s.newsEnabled)
                settingsRepository.setNewsNotificationsEnabled(s.newsNotifications)
                // Language step — stored now, applied below once completion is
                // already persisted. Switching language mid-onboarding must not
                // recreate the Activity and lose pager progress.
                settingsRepository.setAppLanguage(s.appLanguage)
                // App Skin step
                settingsRepository.setAppIconPresetId(s.iconPresetId)
                settingsRepository.setAppIconShape(s.iconShape)
                settingsRepository.setAppIconAdaptTheme(s.iconAdaptTheme)
                settingsRepository.setAppIconFollowDynamic(s.iconFollowDynamic)
                settingsRepository.setActiveSkinId(s.activeSkinId)
                settingsRepository.setAppFontId(s.appFontId)
                // The launcher tile follows the picked icon — previously onboarding
                // saved the preset but never switched the alias, so the icon "did nothing".
                // Liquid Glass owns the launcher tile when it is enabled (same rule as
                // the cold-start re-assert and the privileged force-apply).
                val launcherPreset = if (s.liquidGlassEnabled) com.frerox.toolz.data.skin.IconCatalog.LIQUID_GLASS_ID
                    else s.iconPresetId
                try { launcherIconManager.apply(launcherPreset, s.iconShape) } catch (_: Exception) { }

                if (s.groqApiKey.isNotBlank()) {
                    aiSettingsManager.setApiKey(s.groqApiKey, "Groq")
                    aiSettingsManager.setAiProvider("Groq")
                }

                // Persist completion BEFORE applying the locale. setApplicationLocales
                // can recreate the Activity; the rebuilt NavHost must already see
                // completed=true, and MainActivity owns the navigation.
                settingsRepository.setOnboardingCompleted(true)

                try {
                    androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                        androidx.core.os.LocaleListCompat.forLanguageTags(s.appLanguage)
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Could not apply app locale", e)
                }
                onPersisted?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never let a DataStore/IO failure crash the process. Allow the
                // user to retry instead of leaving the button permanently inert.
                finishing = false
                Log.e(TAG, "Failed to finish onboarding", e)
            }
        }
    }

    fun skipOnboarding() {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            try {
                settingsRepository.setOnboardingCompleted(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finishing = false
                Log.e(TAG, "Failed to skip onboarding", e)
            }
        }
    }

    private companion object {
        const val TAG = "OnboardingViewModel"
    }
}
