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

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.compose.ui.tooling.preview.Preview
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.DashboardDensity
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onNavigateToUpdate: () -> Unit,
    onNavigateToNews: () -> Unit = {},
    onNavigateToBackupRestore: () -> Unit,
    onNavigateToToolShortcuts: () -> Unit = {},
    onNavigateToAppSkin: () -> Unit = {},
    onNavigateToDeveloperMode: () -> Unit = {},
    onNavigateToPrivilegedAccess: () -> Unit = {},
    onResetOnboarding: () -> Unit,
    newsViewModel: com.frerox.toolz.ui.screens.news.NewsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val vibrationManager = LocalVibrationManager.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val stepGoal by viewModel.stepGoal.collectAsState(initial = 10000)
    val skinPresetId by viewModel.appIconPresetId.collectAsState(initial = "grape-haze")
    val pdfAiToolsEnabled by viewModel.pdfAiToolsEnabled.collectAsState(initial = true)
    val notepadAiToolsEnabled by viewModel.notepadAiToolsEnabled.collectAsState(initial = true)

    val dashboardView by viewModel.dashboardView.collectAsState(initial = "DEFAULT")

    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState(initial = true)
    val notificationVaultEnabled by viewModel.notificationVaultEnabled.collectAsState(initial = true)
    val backgroundNotificationsEnabled by viewModel.backgroundNotificationsEnabled.collectAsState(initial = true)
    val whisperNotificationsEnabled by viewModel.whisperNotificationsEnabled.collectAsState(initial = true)
    val offlinePopupEnabled by viewModel.offlinePopupEnabled.collectAsState(initial = true)
    val stepNotifications by viewModel.stepNotifications.collectAsState(initial = true)
    val timerNotifications by viewModel.timerNotifications.collectAsState(initial = true)
    val voiceRecordNotifications by viewModel.voiceRecordNotifications.collectAsState(initial = true)
    val musicNotifications by viewModel.musicNotifications.collectAsState(initial = true)
    val fileConversionNotifications by viewModel.fileConversionNotifications.collectAsState(initial = true)
    val appUpdateNotifications by viewModel.appUpdateNotifications.collectAsState(initial = true)
    val taskReminderNotifications by viewModel.taskReminderNotifications.collectAsState(initial = true)
    val eventReminderNotifications by viewModel.eventReminderNotifications.collectAsState(initial = true)
    val pomodoroNotifications by viewModel.pomodoroNotifications.collectAsState(initial = true)
    val backupNotifications by viewModel.backupNotifications.collectAsState(initial = true)
    val notificationRetentionDays by viewModel.notificationRetentionDays.collectAsState(initial = 30)
    val flashlightNotificationsEnabled by viewModel.flashlightNotificationsEnabled.collectAsState(initial = false)
    val caffeinateNotificationsEnabled by viewModel.caffeinateNotificationsEnabled.collectAsState(initial = true)
    val purgeShotNotifications by viewModel.purgeShotNotifications.collectAsState(initial = true)

    val newsEnabled by newsViewModel.newsEnabled.collectAsState(initial = true)
    val newsNotificationsEnabled by newsViewModel.newsNotificationsEnabled.collectAsState(initial = true)
    val newsUnread by newsViewModel.unreadCount.collectAsState(initial = 0)
    var showCriticalNewsInfo by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { newsViewModel.refreshUnread() }

    val widgetBgColor by viewModel.widgetBackgroundColor.collectAsState(initial = 0xFFFFFFFF.toInt())
    val widgetAccentColor by viewModel.widgetAccentColor.collectAsState(initial = 0xFF4CAF50.toInt())
    val appWidgetsEnabled by viewModel.appWidgetsEnabled.collectAsState(initial = true)
    val widgetFollowDynamic by viewModel.widgetFollowDynamic.collectAsState(initial = true)
    val widgetShowArt by viewModel.widgetShowArt.collectAsState(initial = true)
    val widgetShowQueue by viewModel.widgetShowQueue.collectAsState(initial = true)
    val widgetScreenGoalMins by viewModel.widgetScreenGoalMins.collectAsState(initial = 240)
    val widgetHaptics by viewModel.widgetHaptics.collectAsState(initial = true)
    val widgetToolbarSlots by viewModel.widgetToolbarSlots.collectAsState(initial = setOf("mic", "flashlight", "qr"))

    val hapticFeedback by viewModel.hapticFeedback.collectAsState(initial = true)
    val hapticIntensity by viewModel.hapticIntensity.collectAsState(initial = 0.5f)
    val stepCounterEnabled by viewModel.stepCounterEnabled.collectAsState(initial = true)
    val showToolzPill by viewModel.showToolzPill.collectAsState(initial = true)
    val fillThePillEnabled by viewModel.fillThePillEnabled.collectAsState(initial = false)
    val pillTodoEnabled by viewModel.pillTodoEnabled.collectAsState(initial = true)
    val pillFocusEnabled by viewModel.pillFocusEnabled.collectAsState(initial = false)
    val pillMusicEnabled by viewModel.pillMusicEnabled.collectAsState(initial = true)
    val pillTimerEnabled by viewModel.pillTimerEnabled.collectAsState(initial = true)
    val pillStopwatchEnabled by viewModel.pillStopwatchEnabled.collectAsState(initial = true)
    val pillPomodoroEnabled by viewModel.pillPomodoroEnabled.collectAsState(initial = true)
    val pillStepsEnabled by viewModel.pillStepsEnabled.collectAsState(initial = true)
    val pillRecorderEnabled by viewModel.pillRecorderEnabled.collectAsState(initial = true)
    val pillCaffeinateEnabled by viewModel.pillCaffeinateEnabled.collectAsState(initial = true)
    val pillFlashlightEnabled by viewModel.pillFlashlightEnabled.collectAsState(initial = true)
    val pillCatalogDownloadEnabled by viewModel.pillCatalogDownloadEnabled.collectAsState(initial = true)
    val pillLiquidGlassEnabled by viewModel.pillLiquidGlassEnabled.collectAsState(initial = true)
    val pillBatteryEnabled by viewModel.pillBatteryEnabled.collectAsState(initial = true)
    val pillActionsEnabled by viewModel.pillActionsEnabled.collectAsState(initial = true)
    val dashboardDensity by viewModel.dashboardDensity.collectAsState(initial = DashboardDensity.MIXED)
    val dashboardShowToolLabels by viewModel.dashboardShowToolLabels.collectAsState(initial = false)
    val dashboardStatusVisible by viewModel.dashboardStatusVisible.collectAsState(initial = true)
    val dashboardControlBarItems by viewModel.dashboardControlBarItems.collectAsState(
        initial = com.frerox.toolz.data.settings.SettingsRepository.DEFAULT_CONTROL_BAR_IDS
    )
    val dashboardHomes by viewModel.dashboardHomes.collectAsState(initial = emptyList())
    val dashboardSections by viewModel.dashboardSections.collectAsState(initial = emptyList())
    var showControlBarEditorInSettings by remember { mutableStateOf(false) }
    val featuredEngineEnabled by viewModel.featuredEngineEnabled.collectAsState(initial = true)
    val featuredShowReasons by viewModel.featuredShowReasons.collectAsState(initial = true)

    val showDashboardStats by viewModel.showDashboardStats.collectAsState(initial = true)
    val showRecentTools by viewModel.showRecentTools.collectAsState(initial = true)
    val showQuickNotes by viewModel.showQuickNotes.collectAsState(initial = true)
    val recentToolsRows by viewModel.recentToolsRows.collectAsState(initial = 1)
    val appLanguage by viewModel.appLanguage.collectAsState(initial = "en")

    var showPillTweaksPopup by remember { mutableStateOf(false) }

    val userName by viewModel.userName.collectAsState(initial = "")
    var userNameInput by remember { mutableStateOf("") }
    
    LaunchedEffect(userName) {
        if (userNameInput != userName) {
            userNameInput = userName
        }
    }

    LaunchedEffect(userNameInput) {
        if (userNameInput != userName) {
            delay(500)
            viewModel.setUserName(userNameInput)
        }
    }


    val autoUpdateEnabled by viewModel.autoUpdateEnabled.collectAsState(initial = false)
    val aiSearchEnabled by viewModel.aiSearchEnabled.collectAsState(initial = false)
    val aiSearchChatEnabled by viewModel.aiSearchChatEnabled.collectAsState(initial = false)
    val offlineModeEnabled by viewModel.offlineModeEnabled.collectAsState(initial = false)
    val autoOfflineEnabled by viewModel.autoOfflineEnabled.collectAsState(initial = true)

    val musicShakeToSkip by viewModel.musicShakeToSkip.collectAsState(initial = false)
    val musicShakeSensitivity by viewModel.musicShakeSensitivity.collectAsState(initial = 0.3f)
    val musicAudioFocus by viewModel.musicAudioFocus.collectAsState(initial = true)
    val musicAudioFocusDucking by viewModel.musicAudioFocusDucking.collectAsState(initial = false)
    val musicAiEnabled by viewModel.musicAiEnabled.collectAsState(initial = true)
    val musicKeepScreenOnLyrics by viewModel.musicKeepScreenOnLyrics.collectAsState(initial = true)
    val karaokeEnabled by viewModel.karaokeEnabled.collectAsState(initial = true)


    val converterCustomPath by viewModel.converterCustomOutputPath.collectAsState(initial = null)

    var showResetDialog by remember { mutableStateOf(false) }
    val searchQuery by viewModel.searchQuery.collectAsState(initial = "")

    val developerModeEnabled by viewModel.developerModeEnabled.collectAsState(initial = false)
    val privilegedMasterEnabled by viewModel.privilegedMasterEnabled.collectAsState(initial = true)
    val allSpoofFlags by viewModel.allSpoofFlags.collectAsState(initial = emptyMap())
    var showDevWarningDialog by remember { mutableStateOf(false) }
    val devActiveSpoofs = if (developerModeEnabled) allSpoofFlags.values.count { it } else 0

    var expandedSection by remember { mutableStateOf<String?>(null) }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            // Take persistable permission
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            viewModel.setConverterCustomOutputPath(it.toString())
        }
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {}
            viewModel.setCustomRingtoneUri(it.toString())
        }
    }


    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.st_SettingsScreen_i9j0), fontWeight = FontWeight.Black, letterSpacing = 1.sp) },
            text = { Text(stringResource(R.string.st_SettingsScreen_k1l2)) },
            confirmButton = {
                Button(
                    onClick = {
                        vibrationManager?.vibrateLongClick()
                        viewModel.resetOnboarding()
                        showResetDialog = false
                        onResetOnboarding()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(stringResource(R.string.st_SettingsScreen_m3n4), fontWeight = FontWeight.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    vibrationManager?.vibrateClick()
                    showResetDialog = false
                }) {
                    Text(stringResource(R.string.st_SettingsScreen_o5p6), fontWeight = FontWeight.Bold)
                }
            },
            shape = RoundedCornerShape(40.dp),
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showPillTweaksPopup) {
        PillStudioSheet(
            viewModel = viewModel,
            onDismiss = { showPillTweaksPopup = false }
        )
    }

    if (showDevWarningDialog) {
        AlertDialog(
            onDismissRequest = { showDevWarningDialog = false },
            title = { Text("Enable Developer Mode?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "• Opens a local sandbox console with fixture data, diagnostics and logcat.\n" +
                        "• Sandboxes never write to your real tools, network, files or sensors.\n" +
                        "• Crash tests can close the app; database maintenance can delete rows.\n" +
                        "• Sandboxes switch off automatically after every app update."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vibrationManager?.vibrateLongClick()
                        showDevWarningDialog = false
                        viewModel.setDeveloperModeEnabled(true) { success ->
                            if (success) {
                                onNavigateToDeveloperMode()
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Could not enable Developer Mode")
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Turn on", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    vibrationManager?.vibrateClick()
                    showDevWarningDialog = false
                }) {
                    Text("Cancel", fontWeight = FontWeight.Medium)
                }
            },
            shape = RoundedCornerShape(40.dp),
            containerColor = MaterialTheme.colorScheme.surface
        )
    }


    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_SettingsScreen_q7r8),
                subtitle = stringResource(R.string.st_SettingsScreen_s9t0),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            onBack()
                        },
                        modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.st_SettingsScreen_u1v2))
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            showResetDialog = true
                        },
                        modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f))
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.st_SettingsScreen_w3x4), tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                largeFlexible = true,
                modifier = Modifier.statusBarsPadding()
            )
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().toolzBackground().padding(top = padding.calculateTopPadding())) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                SearchField(
                    query = searchQuery,
                    onQueryChange = { viewModel.onSearchQueryChange(it) }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fadingEdges(top = 16.dp, bottom = 16.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(Modifier.height(8.dp))

                    // Search gates mirror each section's row keywords so a
                    // query never leaves behind an empty section header.
                    // 1. Section: MY ACCOUNT
                    if (
                        matches(
                            searchQuery,
                            "profile", "name", "explorer", "identity",
                        )
                    ) StaggeredEntrance(index = 0) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_SettingsScreen_c9d0),
                            icon = Icons.Rounded.AccountCircle,
                            isExpanded = expandedSection == "ACCOUNT" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "ACCOUNT") null else "ACCOUNT" }
                        ) {
                            if (matches(searchQuery, "profile", "name", "explorer", "identity")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_SettingsScreen_e1f2),
                                    subtitle = "Name: ${userName.ifBlank { "Explorer" }}",
                                    icon = Icons.Rounded.Badge
                                ) {
                                    OutlinedTextField(
                                        value = userNameInput,
                                        onValueChange = { userNameInput = it },
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                        placeholder = { Text(stringResource(R.string.st_SettingsScreen_g3h4)) },
                                        shape = RoundedCornerShape(20.dp),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            unfocusedBorderColor = Color.Transparent,
                                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // 2. Visuals & theme now lives in App Skin below — one home for every visual.

                    // 2. Section: APP SKIN (all visuals live here now)
                    if (
                        matches(
                            searchQuery,
                            "skin", "app skin", "icon", "icons", "catalog", "appearance", "theme pack",
                            "preset", "look", "visual", "visuals", "theme", "dark", "light", "mode", "dynamic",
                            "color", "material", "wallpaper", "palette", "accent", "gradient", "background",
                            "performance", "animations", "blur", "top bar", "description",
                        )
                    ) StaggeredEntrance(index = 1) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_AppSkin_section_title),
                            icon = Icons.Rounded.Palette,
                            isExpanded = expandedSection == "APPSKIN" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "APPSKIN") null else "APPSKIN" }
                        ) {
                            if (matches(searchQuery, "skin", "app skin", "icon", "icons", "catalog", "appearance", "theme pack", "preset", "look", "visual", "visuals", "theme", "dark", "light", "mode", "dynamic", "color", "material", "wallpaper", "palette", "accent", "gradient", "background", "performance", "animations", "blur", "top bar", "description")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_AppSkin_open_title),
                                    subtitle = stringResource(R.string.st_AppSkin_open_subtitle),
                                    icon = Icons.Rounded.Palette,
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        onNavigateToAppSkin()
                                    }
                                ) {
                                    // Live strip: the active icon first, then a peek at the catalog.
                                    val active = com.frerox.toolz.data.skin.IconCatalog.find(skinPresetId)
                                    val peek = remember(skinPresetId) {
                                        listOf(active) +
                                            com.frerox.toolz.data.skin.IconCatalog.BUILT_IN.filter { it.id != active.id }.take(4)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                                            .horizontalFadingEdges(left = 8.dp, right = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        peek.forEachIndexed { index, spec ->
                                            key(spec.id) {
                                                Surface(
                                                    shape = RoundedCornerShape(if (index == 0) 18.dp else 14.dp),
                                                    color = if (index == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                    border = BorderStroke(
                                                        if (index == 0) 2.dp else 1.dp,
                                                        if (index == 0) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                                    ),
                                                    modifier = Modifier.size(if (index == 0) 56.dp else 44.dp),
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier.padding(if (index == 0) 7.dp else 6.dp),
                                                    ) {
                                                        com.frerox.toolz.ui.components.ToolzMark(
                                                            presetId = spec.id,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Section: INTELLIGENCE & AI
                    if (
                        matches(
                            searchQuery,
                            "offline", "local", "internet", "network", "privacy", "auto", "automatic",
                            "connection", "ai", "search", "conversational", "smart", "chat", "clipboard",
                            "monitoring", "summarize", "pdf", "tools", "extract", "notepad", "notes", "style",
                            "now playing", "lyrics", "meaning",
                        )
                    ) StaggeredEntrance(index = 2) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_SettingsScreen_k3l5),
                            icon = Icons.Rounded.AutoAwesome,
                            isExpanded = expandedSection == "INTELLIGENCE" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "INTELLIGENCE") null else "INTELLIGENCE" }
                        ) {
                            if (matches(searchQuery, "offline", "local", "internet", "network", "privacy")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_m5n7),
                                    subtitle = stringResource(R.string.st_SettingsScreen_o7p9),
                                    icon = Icons.Rounded.CloudOff,
                                    checked = offlineModeEnabled,
                                    onCheckedChange = { viewModel.setOfflineModeEnabled(it) }
                                )
                            }
                            if (matches(searchQuery, "auto", "offline", "automatic", "network", "connection")) {
                                SettingsToggleItem(
                                    title = "Auto-offline mode",
                                    subtitle = "Switch to offline automatically when connection is lost. Off = only manual Offline Mode switches state.",
                                    icon = Icons.Rounded.Sync,
                                    checked = autoOfflineEnabled,
                                    onCheckedChange = { viewModel.setAutoOfflineEnabled(it) }
                                )
                            }
                            if (!offlineModeEnabled) {
                                if (matches(searchQuery, "ai", "search", "conversational", "smart", "chat")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_q9r1),
                                        subtitle = stringResource(R.string.st_SettingsScreen_s1t3),
                                        icon = Icons.Rounded.AutoAwesome,
                                        checked = aiSearchChatEnabled,
                                        onCheckedChange = { viewModel.setAiSearchChatEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "ai", "clipboard", "monitoring", "summarize", "smart")) {
                                    val aiMonitoring by viewModel.aiClipboardMonitoringEnabled.collectAsState(initial = false)
                                    val clipboardAi by viewModel.clipboardAiEnabled.collectAsState(initial = true)
                                    SettingsToggleItem(
                                        title = "Clipboard AI",
                                        subtitle = "Show Summarize, AI badges and semantic search in Clipboard. Turn off to hide all clipboard AI.",
                                        icon = Icons.Rounded.ContentPaste,
                                        checked = clipboardAi,
                                        onCheckedChange = { viewModel.setClipboardAiEnabled(it) },
                                        enabled = !offlineModeEnabled
                                    )
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_u3v5),
                                        subtitle = stringResource(R.string.st_SettingsScreen_w5x7),
                                        icon = Icons.Rounded.AutoAwesome,
                                        checked = aiMonitoring,
                                        onCheckedChange = { viewModel.setAiClipboardMonitoringEnabled(it) },
                                        enabled = !offlineModeEnabled && clipboardAi
                                    )
                                }
                                if (matches(searchQuery, "pdf", "ai", "tools", "summarize", "smart", "extract")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_y7z9),
                                        subtitle = stringResource(R.string.st_SettingsScreen_a9b1),
                                        icon = Icons.Rounded.DocumentScanner,
                                        checked = pdfAiToolsEnabled,
                                        onCheckedChange = { viewModel.setPdfAiToolsEnabled(it) },
                                        enabled = !offlineModeEnabled
                                    )
                                }
                                if (matches(searchQuery, "notepad", "notes", "ai", "tools", "summarize", "smart", "style")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_n2p4),
                                        subtitle = stringResource(R.string.st_SettingsScreen_p4q6),
                                        icon = Icons.Rounded.EditNote,
                                        checked = notepadAiToolsEnabled,
                                        onCheckedChange = { viewModel.setNotepadAiToolsEnabled(it) },
                                        enabled = !offlineModeEnabled
                                    )
                                }
                                if (matches(searchQuery, "now playing", "lyrics", "meaning", "smart", "ai")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_c1d3),
                                        subtitle = stringResource(R.string.st_SettingsScreen_e3f5),
                                        icon = Icons.Rounded.MusicNote,
                                        checked = musicAiEnabled,
                                        onCheckedChange = { viewModel.setMusicAiEnabled(it) },
                                        enabled = !offlineModeEnabled
                                    )
                                }
                            }
                        }
                    }

                    // 4. Section: INTERACTION & HUD — Home layout, pill, feedback & popups
                    if (
                        matches(
                            searchQuery,
                            "home", "layout", "view", "dashboard", "style", "grid", "list", "recent",
                            "quick notes", "sections", "visibility", "pill", "smart", "overlay", "todo",
                            "focus", "fill", "hud", "tools", "rows", "interaction", "stats", "battery",
                            "storage", "info", "vibration", "haptic", "intensity", "feedback", "tuner",
                            "offline", "online", "popup", "transition", "banner",
                        )
                    ) StaggeredEntrance(index = 3) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_SettingsScreen_g5h7),
                            icon = Icons.Rounded.SmartButton,
                            isExpanded = expandedSection == "INTERACTION" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "INTERACTION") null else "INTERACTION" }
                        ) {
                            // ── Home & Grid ──
                            if (matches(searchQuery, "home", "layout", "view", "dashboard", "style", "grid", "density", "tools", "names", "labels", "recent", "quick notes", "rows", "stats", "battery", "storage", "info")) {
                                HudGroupHeader("HOME & GRID")
                            }

                            if (matches(searchQuery, "home", "layout", "view", "dashboard", "style", "grid", "density", "tools", "names", "labels")) {
                                SettingsItem(
                                    title = "Grid density",
                                    subtitle = "Dense: 1×1 app tiles · Mixed: balanced · Large: 2×2 tiles",
                                    icon = Icons.Rounded.GridView
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        DashboardDensity.options.forEach { density ->
                                            val isSelected = dashboardDensity == density
                                            Surface(
                                                onClick = {
                                                    vibrationManager?.vibrateClick()
                                                    viewModel.setDashboardDensity(density)
                                                },
                                                modifier = Modifier.weight(1f).height(44.dp),
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                                )
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = DashboardDensity.label(density),
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                SettingsToggleItem(
                                    title = "Tool names on small tiles",
                                    subtitle = "Show labels under 1×1 tools. Long names scroll.",
                                    icon = Icons.Rounded.TextFields,
                                    checked = dashboardShowToolLabels,
                                    onCheckedChange = { viewModel.setDashboardShowToolLabels(it) }
                                )
                            }

                            if (matches(searchQuery, "recent", "quick notes", "home", "dashboard", "sections", "visibility", "rows", "tools")) {
                                SettingsToggleItem(
                                    title = "Recent tools",
                                    subtitle = "Show recently used tools on Home",
                                    icon = Icons.Rounded.History,
                                    checked = showRecentTools,
                                    onCheckedChange = { viewModel.setShowRecentTools(it) }
                                )
                                if (showRecentTools) {
                                    SettingsItem(
                                        title = "Recent tools rows",
                                        subtitle = "Display $recentToolsRows ${if (recentToolsRows == 1) "row" else "rows"} in Home & Grid mode",
                                        icon = Icons.Rounded.ViewAgenda
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            (1..4).forEach { rows ->
                                                val isSelected = recentToolsRows == rows
                                                Surface(
                                                    onClick = {
                                                        vibrationManager?.vibrateClick()
                                                        viewModel.setRecentToolsRows(rows)
                                                    },
                                                    modifier = Modifier.weight(1f).height(42.dp),
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                                    )
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = "$rows ${if (rows == 1) "Row" else "Rows"}",
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                SettingsToggleItem(
                                    title = "Quick notes",
                                    subtitle = "Show quick notes on Home",
                                    icon = Icons.AutoMirrored.Rounded.StickyNote2,
                                    checked = showQuickNotes,
                                    onCheckedChange = { viewModel.setShowQuickNotes(it) }
                                )
                            }

                            if (matches(searchQuery, "dashboard", "stats", "battery", "storage", "info")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_u9v1),
                                    subtitle = stringResource(R.string.st_SettingsScreen_w1x3),
                                    icon = Icons.Rounded.BarChart,
                                    checked = showDashboardStats,
                                    onCheckedChange = { viewModel.setShowDashboardStats(it) }
                                )
                            }

                            // ── Smart Pill & Recommendations ──
                            if (matches(searchQuery, "pill", "smart", "overlay", "todo", "focus", "fill", "hud", "featured", "for you", "recommendations")) {
                                HudGroupHeader("SMART PILL & FOR YOU")
                            }

                            if (matches(searchQuery, "pill", "smart", "overlay", "todo", "focus", "fill", "hud")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_i7j9),
                                    subtitle = stringResource(R.string.st_SettingsScreen_k9l1),
                                    icon = Icons.Rounded.SmartButton,
                                    checked = showToolzPill,
                                    onCheckedChange = { viewModel.setShowToolzPill(it) }
                                )

                                if (showToolzPill) {
                                    val pillIntegrationCount = listOf(
                                        pillMusicEnabled, pillTimerEnabled, pillStopwatchEnabled,
                                        pillPomodoroEnabled, pillRecorderEnabled, pillCatalogDownloadEnabled,
                                        pillTodoEnabled, pillStepsEnabled, pillBatteryEnabled,
                                        pillCaffeinateEnabled, pillFlashlightEnabled, pillFocusEnabled,
                                        pillActionsEnabled,
                                    ).count { it }
                                    SettingsItem(
                                        title = "Pill Studio",
                                        subtitle = "$pillIntegrationCount of 13 live modules active",
                                        icon = Icons.Rounded.Tune,
                                        onClick = {
                                            vibrationManager?.vibrateClick()
                                            showPillTweaksPopup = true
                                        }
                                    )
                                }
                            }

                            if (matches(searchQuery, "featured", "for you", "recommendations", "homes")) {
                                SettingsToggleItem(
                                    title = "Featured (For You)",
                                    subtitle = "On-device routine engine that suggests timely tools",
                                    icon = Icons.Rounded.AutoAwesome,
                                    checked = featuredEngineEnabled,
                                    onCheckedChange = { viewModel.setFeaturedEngineEnabled(it) }
                                )
                                if (featuredEngineEnabled) {
                                    SettingsToggleItem(
                                        title = "Show suggestion reasons",
                                        subtitle = "Display why a tool is featured",
                                        icon = Icons.Rounded.Info,
                                        checked = featuredShowReasons,
                                        onCheckedChange = { viewModel.setFeaturedShowReasons(it) }
                                    )
                                    SettingsItem(
                                        title = "Reset learned habits",
                                        subtitle = "Clear local usage history used by Featured",
                                        icon = Icons.Rounded.RestartAlt,
                                        onClick = {
                                            vibrationManager?.vibrateClick()
                                            viewModel.clearFeaturedLearningHistory()
                                        }
                                    )
                                }
                            }

                            // ── Chrome, Sections & Popups ──
                            if (matches(searchQuery, "status", "greeting", "hero", "dashboard", "control", "bar", "sections", "offline", "online", "popup", "overlay", "transition", "banner", "hud")) {
                                HudGroupHeader("CHROME, SECTIONS & POPUPS")
                            }

                            if (matches(searchQuery, "status", "greeting", "hero", "dashboard", "control", "bar", "sections")) {
                                SettingsToggleItem(
                                    title = "Status bar",
                                    subtitle = "Live activity & greeting above the control bar on Home",
                                    icon = Icons.Rounded.AutoAwesome,
                                    checked = dashboardStatusVisible,
                                    onCheckedChange = { viewModel.setDashboardStatusVisible(it) },
                                )
                                SettingsItem(
                                    title = "Control bar",
                                    subtitle = "${dashboardControlBarItems.size} of 6 buttons · " +
                                        dashboardControlBarItems.joinToString(", ") { id ->
                                            com.frerox.toolz.ui.screens.dashboard.ControlBarAction.fromId(id)?.label ?: id
                                        },
                                    icon = Icons.Rounded.Tune,
                                    onClick = { showControlBarEditorInSettings = true },
                                )
                                if (dashboardSections.isNotEmpty()) {
                                    SettingsItem(
                                        title = "Dashboard sections",
                                        subtitle = "Show or hide sections without removing their tools",
                                        icon = Icons.Rounded.ViewAgenda,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(top = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            val homeNames = remember(dashboardHomes) {
                                                dashboardHomes.associate { it.id to it.title }
                                            }
                                            dashboardSections.forEach { sec ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = sec.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                        homeNames[sec.homeId]?.let { hName ->
                                                            Text(
                                                                text = hName,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                    Switch(
                                                        checked = sec.isEnabled,
                                                        onCheckedChange = { viewModel.setSectionEnabled(sec.id, it) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (matches(searchQuery, "offline", "online", "popup", "overlay", "transition", "banner", "hud")) {
                                SettingsToggleItem(
                                    title = "Offline / Online popup",
                                    subtitle = "Show the transition banner when connection changes",
                                    icon = Icons.Rounded.CloudOff,
                                    checked = offlinePopupEnabled,
                                    onCheckedChange = { viewModel.setOfflinePopupEnabled(it) }
                                )
                            }

                            // ── Haptics & Feedback ──
                            if (matches(searchQuery, "vibration", "haptic", "intensity", "feedback", "tuner")) {
                                HudGroupHeader("HAPTICS & FEEDBACK")
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_y3z5),
                                    subtitle = stringResource(R.string.st_SettingsScreen_a5b7),
                                    icon = Icons.Rounded.Vibration,
                                    checked = hapticFeedback,
                                    onCheckedChange = { viewModel.setHapticFeedback(it) }
                                )

                                if (hapticFeedback) {
                                    SettingsItem(
                                        title = stringResource(R.string.st_SettingsScreen_c7d9),
                                        subtitle = "Fine-tune vibration strength & feel",
                                        icon = Icons.Rounded.Tune
                                    ) {
                                        Column(modifier = Modifier.padding(top = 12.dp)) {
                                            HapticTuner(
                                                intensity = hapticIntensity,
                                                onIntensityChange = { viewModel.setHapticIntensity(it) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Section: MEDIA & AUDIO
                    if (
                        matches(
                            searchQuery,
                            "shake", "skip", "audio", "sensitivity", "gesture", "lyrics", "screen", "sleep",
                            "awake", "visibility", "focus", "pause", "smart", "ducking", "allow", "duck",
                            "volume", "lower", "karaoke", "mic", "sing", "ringtone", "sound", "custom",
                            "timer", "pomodoro",
                        )
                    ) StaggeredEntrance(index = 4) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_SettingsScreen_m7n9),
                            icon = Icons.Rounded.MusicNote,
                            isExpanded = expandedSection == "MEDIA" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "MEDIA") null else "MEDIA" }
                        ) {
                            if (matches(searchQuery, "shake", "skip", "audio", "sensitivity", "gesture")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_o9p1),
                                    subtitle = stringResource(R.string.st_SettingsScreen_q1r3),
                                    icon = Icons.Rounded.PhonelinkRing,
                                    checked = musicShakeToSkip,
                                    onCheckedChange = { viewModel.setMusicShakeToSkip(it) }
                                )
                                
                                if (musicShakeToSkip) {
                                    SettingsItem(
                                        title = stringResource(R.string.st_SettingsScreen_s3t5),
                                        subtitle = "Intensity: ${(musicShakeSensitivity * 100).toInt()}%",
                                        icon = Icons.Rounded.GraphicEq
                                    ) {
                                        ExpressiveSlider(
                                            value = musicShakeSensitivity,
                                            onValueChange = { viewModel.setMusicShakeSensitivity(it) },
                                            valueRange = 0.1f..1f,
                                            modifier = Modifier.padding(top = 8.dp),
                                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }

                            if (matches(searchQuery, "lyrics", "screen", "sleep", "awake", "visibility")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_u5v7),
                                    subtitle = stringResource(R.string.st_SettingsScreen_w7x9),
                                    icon = Icons.Rounded.Visibility,
                                    checked = musicKeepScreenOnLyrics,
                                    onCheckedChange = { viewModel.setMusicKeepScreenOnLyrics(it) }
                                )
                            }

                            if (matches(searchQuery, "audio", "focus", "pause", "smart", "ducking", "allow", "duck", "volume", "lower")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_y9z1),
                                    subtitle = stringResource(R.string.st_SettingsScreen_a1b4),
                                    icon = Icons.Rounded.Hearing,
                                    checked = musicAudioFocus,
                                    onCheckedChange = { viewModel.setMusicAudioFocus(it) }
                                )
                                AnimatedVisibility(
                                    visible = musicAudioFocus,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_c3d6),
                                        subtitle = stringResource(R.string.st_SettingsScreen_e5f8),
                                        icon = Icons.AutoMirrored.Rounded.VolumeDown,
                                        checked = musicAudioFocusDucking,
                                        onCheckedChange = { viewModel.setMusicAudioFocusDucking(it) }
                                    )
                                }
                            }

                            if (matches(searchQuery, "karaoke", "mic", "sing", "audio")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_g7h1),
                                    subtitle = stringResource(R.string.st_SettingsScreen_i9j2),
                                    icon = Icons.Rounded.Mic,
                                    checked = karaokeEnabled,
                                    onCheckedChange = { viewModel.setKaraokeEnabled(it) }
                                )
                            }

                            if (matches(searchQuery, "ringtone", "sound", "custom", "audio", "timer", "pomodoro")) {
                                val customRingtoneEnabled by viewModel.customRingtoneEnabled.collectAsState(initial = false)
                                val customRingtoneUri by viewModel.customRingtoneUri.collectAsState(initial = null)
                                
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_k1l3),
                                    subtitle = stringResource(R.string.st_SettingsScreen_m3n5),
                                    icon = Icons.Rounded.MusicNote,
                                    checked = customRingtoneEnabled,
                                    onCheckedChange = { viewModel.setCustomRingtoneEnabled(it) }
                                )

                                AnimatedVisibility(
                                    visible = customRingtoneEnabled,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Column(modifier = Modifier.padding(top = 8.dp)) {
                                        ToolzExpressiveButton(
                                            onClick = { 
                                                vibrationManager?.vibrateClick()
                                                ringtoneLauncher.launch(arrayOf("audio/*"))
                                            },
                                            modifier = Modifier.fillMaxWidth().height(56.dp),
                                            shape = ExtraLargeExpressiveShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                contentColor = MaterialTheme.colorScheme.primary
                                            )
                                        ) {
                                            Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                if (customRingtoneUri != null) stringResource(R.string.st_SettingsScreen_o5p7) else stringResource(R.string.st_SettingsScreen_q7r9),
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                        
                                        if (customRingtoneUri != null) {
                                            Row(
                                                modifier = Modifier.padding(top = 8.dp, start = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                Text(
                                                    stringResource(R.string.st_SettingsScreen_s9t1),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(Modifier.weight(1f))
                                                TextButton(onClick = { viewModel.setCustomRingtoneUri(null) }) {
                                                    Text(stringResource(R.string.st_SettingsScreen_u1v3), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                        }
                    }

                    // 6. Section: HEALTH & ACTIVITY
                    if (
                        matches(
                            searchQuery,
                            "step", "goal", "health", "tracker", "walking",
                        )
                    ) StaggeredEntrance(index = 5) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_SettingsScreen_w3x5),
                            icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                            isExpanded = expandedSection == "HEALTH" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "HEALTH") null else "HEALTH" }
                        ) {
                            if (matches(searchQuery, "step", "goal", "health", "tracker", "walking")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_y5z7),
                                    subtitle = stringResource(R.string.st_SettingsScreen_a7b9),
                                    icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                    checked = stepCounterEnabled,
                                    onCheckedChange = { viewModel.setStepCounterEnabled(it) }
                                )

                                if (stepCounterEnabled) {
                                    SettingsItem(
                                        title = stringResource(R.string.st_SettingsScreen_c9d1),
                                        subtitle = "Target: $stepGoal steps",
                                        icon = Icons.Rounded.EmojiEvents
                                    ) {
                                        ExpressiveSlider(
                                            value = stepGoal.divideToFloat(),
                                            onValueChange = { viewModel.setStepGoal(it.toInt()) },
                                            valueRange = 1000f..30000f,
                                            modifier = Modifier.padding(top = 8.dp),
                                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }

                        }
                    }

                    // 7. Section: WIDGETS SETTINGS
                    if (
                        matches(
                            searchQuery,
                            "widget", "home screen", "music", "pomodoro", "enable", "disable", "app widgets",
                            "screen time", "toolbar", "appearance", "transparency", "accent", "color",
                            "custom", "art", "cover", "album", "queue", "up next", "list", "haptic",
                            "vibration", "feedback", "touch", "shortcut", "slot", "quick action", "search bar",
                        )
                    ) StaggeredEntrance(index = 6) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_Settings_Section_Widgets),
                            icon = Icons.Rounded.Widgets,
                            isExpanded = expandedSection == "WIDGETS" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "WIDGETS") null else "WIDGETS" }
                        ) {
                            if (matches(searchQuery, "widget", "home screen", "music", "pomodoro", "enable", "disable", "app widgets")) {
                                SettingsToggleItem(
                                    title = "App widgets",
                                    subtitle = if (appWidgetsEnabled) "Music, Pomodoro, Toolbar & Stopwatch on home screen" else "App widgets off — Living Frames keep working",
                                    icon = Icons.Rounded.Widgets,
                                    checked = appWidgetsEnabled,
                                    onCheckedChange = { viewModel.setAppWidgetsEnabled(it) }
                                )
                            }
                            if (!appWidgetsEnabled) return@SettingsExpandableSection
                            if (matches(searchQuery, "widget", "home screen", "music", "pomodoro", "screen time", "toolbar", "appearance", "transparency", "accent")) {
                                SettingsToggleItem(
                                    title = "Follow dynamic color",
                                    subtitle = "Use wallpaper colors, fallback to custom accent",
                                    icon = Icons.Rounded.ColorLens,
                                    checked = widgetFollowDynamic,
                                    onCheckedChange = { viewModel.setWidgetFollowDynamic(it) }
                                )
                            }
                            if (!widgetFollowDynamic && matches(searchQuery, "widget", "accent", "color", "custom")) {
                                SettingsItem(
                                    title = "Widget accent",
                                    subtitle = "Used when dynamic color is off",
                                    icon = Icons.Rounded.FormatColorFill
                                ) {
                                    ColorPickerRow(
                                        selectedColor = widgetAccentColor,
                                        onColorSelected = {
                                            vibrationManager?.vibrateClick()
                                            viewModel.setWidgetAccentColor(it)
                                        }
                                    )
                                }
                            }
                            if (matches(searchQuery, "widget", "music", "art", "cover", "album")) {
                                SettingsToggleItem(
                                    title = "Show album art",
                                    subtitle = "Display covers in the Music widget",
                                    icon = Icons.Rounded.Album,
                                    checked = widgetShowArt,
                                    onCheckedChange = { viewModel.setWidgetShowArt(it) }
                                )
                            }
                            if (matches(searchQuery, "widget", "music", "queue", "up next", "list")) {
                                SettingsToggleItem(
                                    title = "Show Up Next queue",
                                    subtitle = "Queue preview in expanded Music widget",
                                    icon = Icons.Rounded.QueueMusic,
                                    checked = widgetShowQueue,
                                    onCheckedChange = { viewModel.setWidgetShowQueue(it) }
                                )
                            }
                            if (matches(searchQuery, "widget", "haptic", "vibration", "feedback", "touch")) {
                                SettingsToggleItem(
                                    title = "Widget haptics",
                                    subtitle = "Vibrate on widget button taps",
                                    icon = Icons.Rounded.Vibration,
                                    checked = widgetHaptics,
                                    onCheckedChange = { viewModel.setWidgetHaptics(it) }
                                )
                            }
                            if (matches(searchQuery, "widget", "toolbar", "shortcut", "slot", "quick action", "search bar")) {
                                SettingsItem(
                                    title = "Toolbar shortcuts",
                                    subtitle = "Pick up to 3 slots for the Quick Actions bar",
                                    icon = Icons.Rounded.DashboardCustomize
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val allSlots = listOf(
                                            "mic" to "Mic",
                                            "flashlight" to "Flashlight",
                                            "qr" to "QR",
                                            "pomodoro" to "Pomodoro",
                                            "stopwatch" to "Stopwatch"
                                        )
                                        allSlots.chunked(3).forEach { row ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                row.forEach { (id, label) ->
                                                    val isSelected = widgetToolbarSlots.contains(id)
                                                    Surface(
                                                        onClick = {
                                                            vibrationManager?.vibrateClick()
                                                            val next = widgetToolbarSlots.toMutableSet()
                                                            if (isSelected) {
                                                                if (next.size > 1) next.remove(id)
                                                            } else {
                                                                next.add(id)
                                                            }
                                                            viewModel.setWidgetToolbarSlots(next)
                                                        },
                                                        modifier = Modifier.weight(1f).height(44.dp).bouncyClick {},
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                                        border = if (!isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)) else null
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(
                                                                label,
                                                                fontWeight = FontWeight.Black,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                                repeat(3 - row.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8. Section: NOTIFICATIONS — Master, background & per-tool alerts
                    if (
                        matches(
                            searchQuery,
                            "notification", "master", "switch", "alerts", "all", "enable", "background",
                            "ongoing", "persistent", "running", "purgeshot active", "caffeinate active",
                            "toolz is running", "whisper", "chat", "message", "friend", "push", "vault",
                            "history", "save", "retention", "days", "keep", "cleanup", "step", "goal", "alert",
                            "counter", "activity", "timer", "task", "countdown", "alarm", "pomodoro", "focus",
                            "session", "break", "voice", "recorder", "recording", "audio", "mic", "music",
                            "playback", "media", "player", "conversion", "file", "progress", "converter",
                            "reminder", "deadline", "todo", "event", "calendar", "update", "app", "version",
                            "upgrade", "backup", "restore", "export", "flashlight", "light", "torch",
                            "caffeinate", "awake", "screen", "coffee", "purgeshot", "screenshot", "delete",
                            "scheduled", "auto",
                        )
                    ) StaggeredEntrance(index = 7) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_SettingsScreen_e1f3),
                            icon = Icons.Rounded.Notifications,
                            isExpanded = expandedSection == "NOTIFICATIONS" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "NOTIFICATIONS") null else "NOTIFICATIONS" }
                        ) {
                            // ── Master ──
                            if (matches(searchQuery, "notification", "master", "switch", "alerts", "all", "enable")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_SettingsScreen_g3h5),
                                    subtitle = stringResource(R.string.st_SettingsScreen_i5j7),
                                    icon = Icons.Rounded.NotificationsActive,
                                    checked = notificationsEnabled,
                                    onCheckedChange = { viewModel.setNotificationsEnabled(it) }
                                )
                            }

                            if (notificationsEnabled) {
                                // ── General ──
                                if (matches(searchQuery, "background", "ongoing", "persistent", "running", "purgeshot active", "caffeinate active", "toolz is running")) {
                                    SettingsToggleItem(
                                        title = "Background notifications",
                                        subtitle = "Ongoing status like Toolz running, PurgeShot, Caffeinate",
                                        icon = Icons.Rounded.NotificationsOff,
                                        checked = backgroundNotificationsEnabled,
                                        onCheckedChange = { viewModel.setBackgroundNotificationsEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "whisper", "chat", "message", "friend", "push")) {
                                    SettingsToggleItem(
                                        title = "Whisper notifications",
                                        subtitle = "New messages and friend requests",
                                        icon = Icons.Rounded.Forum,
                                        checked = whisperNotificationsEnabled,
                                        onCheckedChange = { viewModel.setWhisperNotificationsEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "vault", "history", "save")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_m9n1),
                                        subtitle = stringResource(R.string.st_SettingsScreen_o1p3),
                                        icon = Icons.Rounded.History,
                                        checked = notificationVaultEnabled,
                                        onCheckedChange = { viewModel.setNotificationVaultEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "retention", "history", "days", "keep", "vault", "cleanup")) {
                                    SettingsItem(
                                        title = "History retention",
                                        subtitle = "Keep notification history for $notificationRetentionDays days",
                                        icon = Icons.Rounded.Schedule
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(7, 30, 90).forEach { days ->
                                                val isSelected = notificationRetentionDays == days
                                                Surface(
                                                    onClick = {
                                                        vibrationManager?.vibrateClick()
                                                        viewModel.setNotificationRetentionDays(days)
                                                    },
                                                    modifier = Modifier.weight(1f).height(44.dp).bouncyClick {},
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                                    border = if (!isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)) else null
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = "$days days",
                                                            fontWeight = FontWeight.Black,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // ── Activity & timers ──
                                if (matches(searchQuery, "step", "goal", "alert", "counter", "activity")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_q3r5),
                                        subtitle = stringResource(R.string.st_SettingsScreen_s5t7),
                                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                        checked = stepNotifications,
                                        onCheckedChange = { viewModel.setStepNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "timer", "alert", "task", "countdown", "alarm")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_u7v9),
                                        subtitle = stringResource(R.string.st_SettingsScreen_w9x1),
                                        icon = Icons.Rounded.Timer,
                                        checked = timerNotifications,
                                        onCheckedChange = { viewModel.setTimerNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "pomodoro", "focus", "timer", "session", "break")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_o7p1),
                                        subtitle = stringResource(R.string.st_SettingsScreen_q9r2),
                                        icon = Icons.Rounded.AvTimer,
                                        checked = pomodoroNotifications,
                                        onCheckedChange = { viewModel.setPomodoroNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "voice", "recorder", "recording", "audio", "mic")) {
                                    SettingsToggleItem(
                                        title = "Voice recorder",
                                        subtitle = "Ongoing recording notification",
                                        icon = Icons.Rounded.Mic,
                                        checked = voiceRecordNotifications,
                                        onCheckedChange = { viewModel.setVoiceRecordNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "music", "playback", "media", "player")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_y1z3),
                                        subtitle = stringResource(R.string.st_SettingsScreen_a3b6),
                                        icon = Icons.Rounded.MusicNote,
                                        checked = musicNotifications,
                                        onCheckedChange = { viewModel.setMusicNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "conversion", "file", "progress", "converter")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_c5d8),
                                        subtitle = stringResource(R.string.st_SettingsScreen_e7f1),
                                        icon = Icons.Rounded.Transform,
                                        checked = fileConversionNotifications,
                                        onCheckedChange = { viewModel.setFileConversionNotifications(it) }
                                    )
                                }

                                // ── Reminders & system ──
                                if (matches(searchQuery, "task", "reminder", "deadline", "todo")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_g9h2),
                                        subtitle = stringResource(R.string.st_SettingsScreen_i1j4),
                                        icon = Icons.Rounded.TaskAlt,
                                        checked = taskReminderNotifications,
                                        onCheckedChange = { viewModel.setTaskReminderNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "event", "calendar", "reminder")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_k3l6),
                                        subtitle = stringResource(R.string.st_SettingsScreen_m5n8),
                                        icon = Icons.Rounded.Event,
                                        checked = eventReminderNotifications,
                                        onCheckedChange = { viewModel.setEventReminderNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "update", "app", "version", "upgrade")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_w5x8),
                                        subtitle = stringResource(R.string.st_SettingsScreen_y7z1),
                                        icon = Icons.Rounded.SystemUpdate,
                                        checked = appUpdateNotifications,
                                        onCheckedChange = { viewModel.setAppUpdateNotifications(it) }
                                    )
                                }
                                if (matches(searchQuery, "backup", "restore", "save", "export")) {
                                    SettingsToggleItem(
                                        title = "Backup alerts",
                                        subtitle = "Success and failure reports for backups",
                                        icon = Icons.Rounded.Backup,
                                        checked = backupNotifications,
                                        onCheckedChange = { viewModel.setBackupNotifications(it) }
                                    )
                                }

                                // ── Tools running in background ──
                                if (matches(searchQuery, "flashlight", "light", "torch", "notification")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_SettingsScreen_s1t4),
                                        subtitle = stringResource(R.string.st_SettingsScreen_u3v6),
                                        icon = Icons.Rounded.FlashlightOn,
                                        checked = flashlightNotificationsEnabled,
                                        onCheckedChange = { viewModel.setFlashlightNotificationsEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "caffeinate", "awake", "screen", "reminder", "coffee")) {
                                    SettingsToggleItem(
                                        title = "Caffeinate Notifications",
                                        subtitle = "Reminders and stop alerts (status follows Background toggle)",
                                        icon = Icons.Rounded.Coffee,
                                        checked = caffeinateNotificationsEnabled,
                                        onCheckedChange = { viewModel.setCaffeinateNotificationsEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "purgeshot", "screenshot", "delete", "scheduled", "auto")) {
                                    SettingsToggleItem(
                                        title = "PurgeShot",
                                        subtitle = "Show notification when screenshot deletion is scheduled",
                                        icon = Icons.Rounded.ScreenshotMonitor,
                                        checked = purgeShotNotifications,
                                        onCheckedChange = { viewModel.setPurgeShotNotifications(it) }
                                    )
                                }
                            }

                        }
                    }

                    // 8. Section: SYSTEM & DATA
                    if (
                        matches(
                            searchQuery,
                            "backup", "restore", "data", "save", "export", "import", "shortcut", "pin",
                            "home screen", "tool shortcut", "launcher", "converter", "output", "path",
                            "folder", "storage", "device", "info", "cache", "reset", "specs", "market",
                        )
                    ) StaggeredEntrance(index = 7) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_Settings_Section_System),
                            icon = Icons.Rounded.SettingsInputComponent,
                            isExpanded = expandedSection == "SYSTEM" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "SYSTEM") null else "SYSTEM" }
                        ) {
                            if (matches(searchQuery, "backup", "restore", "data", "save", "export", "import")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_Backup_Title),
                                    subtitle = stringResource(R.string.st_Backup_Subtitle),
                                    icon = Icons.Rounded.Backup,
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        onNavigateToBackupRestore()
                                    }
                                )
                            }

                            if (matches(searchQuery, "shortcut", "pin", "home screen", "tool shortcut", "launcher")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_Shortcut_Manage_Title),
                                    subtitle = stringResource(R.string.st_Shortcut_Manage_Desc),
                                    icon = Icons.Rounded.AddToHomeScreen,
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        onNavigateToToolShortcuts()
                                    }
                                )
                            }

                            if (matches(searchQuery, "converter", "output", "path", "folder", "save", "storage")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_Settings_OutputFolder),
                                    subtitle = if (converterCustomPath == null) stringResource(R.string.st_Settings_OutputFolder_Default) else stringResource(R.string.st_Settings_OutputFolder_Custom),
                                    icon = Icons.Rounded.FolderSpecial,
                                    onClick = { folderLauncher.launch(null) }
                                ) {
                                    if (converterCustomPath != null) {
                                        Row(
                                            modifier = Modifier.padding(top = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            @Suppress("DEPRECATION")
                                            Text(
                                                stringResource(R.string.st_Settings_OutputFolder_CustomPath),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            TextButton(
                                                onClick = { viewModel.setConverterCustomOutputPath(null) },
                                                modifier = Modifier.height(32.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp)
                                            ) {
                                                @Suppress("DEPRECATION")
                                                Text("RESET", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            if (matches(searchQuery, "device", "info", "cache", "reset", "specs", "market")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_Settings_ResetDeviceInfo),
                                    subtitle = stringResource(R.string.st_Settings_ResetDeviceInfo_Desc),
                                    icon = Icons.Rounded.RestartAlt,
                                    onClick = {
                                        vibrationManager?.vibrateSuccess()
                                        viewModel.clearDeviceInfoCache()
                                        android.widget.Toast.makeText(context, context.getString(R.string.st_Settings_DeviceInfo_Cleared), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }

                    // 9. Section: LANGUAGES
                    if (
                        matches(
                            searchQuery,
                            "English", "en", "Português (Brasil)", "pt-BR", "Español", "es", "Français", "fr",
                        )
                    ) StaggeredEntrance(index = 8) {
                        SettingsExpandableSection(
                            title = "LANGUAGES",
                            icon = Icons.Rounded.Language,
                            isExpanded = expandedSection == "LANGUAGES" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "LANGUAGES") null else "LANGUAGES" }
                        ) {
                            val languages = listOf(
                                Triple("English", "en", "🇺🇸"),
                                Triple("Português (Brasil)", "pt-BR", "🇧🇷"),
                                Triple("Español", "es", "🇪🇸"),
                                Triple("Français", "fr", "🇫🇷")
                            )

                            languages.forEach { (name, code, flag) ->
                                if (matches(searchQuery, name, code)) {
                                    val isSelected = appLanguage == code
                                    SettingsItem(
                                        title = name,
                                        subtitle = if (isSelected) "Active" else "Switch to $name",
                                        icon = Icons.Rounded.Language
                                    ) {
                                        Surface(
                                            onClick = {
                                                vibrationManager?.vibrateSuccess()
                                                viewModel.setAppLanguage(code)
                                                val appLocale: LocaleListCompat = LocaleListCompat.forLanguageTags(code)
                                                AppCompatDelegate.setApplicationLocales(appLocale)
                                            },
                                            modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp).bouncyClick {},
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            border = if (!isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)) else null
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(flag, fontSize = 20.sp)
                                                    Spacer(Modifier.width(12.dp))
                                                    Text(
                                                        name,
                                                        fontWeight = FontWeight.Black,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (isSelected) {
                                                    Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                        }
                    }

                    // 10. Section: UPDATE
                    if (
                        !offlineModeEnabled &&
                        matches(
                            searchQuery,
                            "update", "auto", "patch", "background", "check", "version", "new",
                        )
                    ) {
                        StaggeredEntrance(index = 9) {
                            SettingsExpandableSection(
                                title = stringResource(R.string.st_Update_Title),
                                icon = Icons.Rounded.SystemUpdate,
                                isExpanded = expandedSection == "UPDATE" || searchQuery.isNotEmpty(),
                                onExpandToggle = {
                                    expandedSection = if (expandedSection == "UPDATE") null else "UPDATE"
                                }
                            ) {
                                if (matches(searchQuery, "update", "auto", "patch", "background")) {
                                    SettingsToggleItem(
                                        title = stringResource(R.string.st_Update_AutoTitle),
                                        subtitle = stringResource(R.string.st_Update_SettingsAutoBody),
                                        icon = Icons.Rounded.AutoFixHigh,
                                        checked = autoUpdateEnabled,
                                        onCheckedChange = { viewModel.setAutoUpdateEnabled(it) }
                                    )
                                }
                                if (matches(searchQuery, "update", "check", "version", "new")) {
                                    SettingsItem(
                                        title = stringResource(R.string.st_Update_SettingsCheck),
                                        subtitle = stringResource(R.string.st_Update_SettingsCheckBody),
                                        icon = Icons.Rounded.Update,
                                        onClick = onNavigateToUpdate
                                    )
                                }
                            }
                        }
                    }

                    // 10b. Section: TOOLZ NEWS
                    if (
                        matches(
                            searchQuery,
                            "news", "announcement", "changelog", "notification", "critical", "info", "check",
                            "sync", "refresh",
                        )
                    ) StaggeredEntrance(index = 10) {
                        SettingsExpandableSection(
                            title = stringResource(R.string.st_News_settings_section),
                            icon = Icons.Rounded.Newspaper,
                            isExpanded = expandedSection == "NEWS" || searchQuery.isNotEmpty(),
                            onExpandToggle = {
                                expandedSection = if (expandedSection == "NEWS") null else "NEWS"
                            }
                        ) {
                            if (matches(searchQuery, "news", "announcement", "changelog")) {
                                SettingsItem(
                                    title = if (newsUnread > 0) stringResource(R.string.st_News_settings_history_with_new, newsUnread)
                                            else stringResource(R.string.st_News_settings_history),
                                    subtitle = stringResource(R.string.st_News_settings_history_sub),
                                    icon = Icons.Rounded.Newspaper,
                                    onClick = onNavigateToNews
                                )
                            }
                            if (matches(searchQuery, "news", "announcement")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_News_settings_history),
                                    subtitle = stringResource(R.string.st_News_settings_popup_sub),
                                    icon = Icons.Rounded.Campaign,
                                    checked = newsEnabled,
                                    onCheckedChange = { newsViewModel.toggleNews(it) }
                                )
                            }
                            if (matches(searchQuery, "news", "notification", "announcement")) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_News_settings_notif_title),
                                    subtitle = stringResource(R.string.st_News_settings_notif_sub),
                                    icon = Icons.Rounded.Notifications,
                                    checked = newsNotificationsEnabled,
                                    onCheckedChange = { newsViewModel.toggleNotifications(it) }
                                )
                            }
                            if (matches(searchQuery, "news", "critical", "info")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_News_settings_critical_title),
                                    subtitle = stringResource(R.string.st_News_settings_critical_sub),
                                    icon = Icons.Rounded.Info,
                                    onClick = { showCriticalNewsInfo = true }
                                )
                            }
                            if (matches(searchQuery, "news", "check", "sync", "refresh")) {
                                SettingsItem(
                                    title = stringResource(R.string.st_News_refresh),
                                    subtitle = stringResource(R.string.st_News_settings_check_sub),
                                    icon = Icons.Rounded.Refresh,
                                    onClick = { newsViewModel.syncNow() }
                                )
                            }
                        }
                    }

                    if (showCriticalNewsInfo) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showCriticalNewsInfo = false },
                            title = { androidx.compose.material3.Text(stringResource(R.string.st_News_settings_dialog_title)) },
                            text = {
                                androidx.compose.material3.Text(
                                    stringResource(R.string.st_News_settings_dialog_body)
                                )
                            },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = { showCriticalNewsInfo = false }) {
                                    androidx.compose.material3.Text(stringResource(R.string.st_News_popup_got_it))
                                }
                            }
                        )
                    }

                    // 11. Section: DEVELOPER MODE (visible toggle + warning popup + own screen)
                    if (
                        matches(
                            searchQuery,
                            "developer", "dev", "debug", "fixture", "test", "sandbox", "console", "logcat",
                        )
                    ) StaggeredEntrance(index = 11) {
                        SettingsExpandableSection(
                            title = "DEVELOPER",
                            icon = Icons.Rounded.BugReport,
                            isExpanded = expandedSection == "DEVELOPER" || searchQuery.isNotEmpty(),
                            onExpandToggle = { expandedSection = if (expandedSection == "DEVELOPER") null else "DEVELOPER" }
                        ) {
                            if (matches(searchQuery, "developer", "dev", "debug", "fixture", "test", "sandbox", "console", "logcat")) {
                                SettingsToggleItem(
                                    title = "Developer Mode",
                                    subtitle = if (developerModeEnabled) {
                                        if (devActiveSpoofs == 0) {
                                            "On · console unlocked"
                                        } else {
                                            val suffix = if (devActiveSpoofs == 1) "sandbox" else "sandboxes"
                                            "On · $devActiveSpoofs $suffix active · console unlocked"
                                        }
                                    } else {
                                        "Off · local console locked"
                                    },
                                    icon = Icons.Rounded.BugReport,
                                    checked = developerModeEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) {
                                            showDevWarningDialog = true
                                        } else {
                                            vibrationManager?.vibrateClick()
                                            viewModel.setDeveloperModeEnabled(false) { success ->
                                                if (!success) {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Could not turn off Developer Mode")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                )
                                if (developerModeEnabled) {
                                    SettingsItem(
                                        title = "Developer console",
                                        subtitle = "Sandboxes, diagnostics, logcat, screen launcher — local only",
                                        icon = Icons.Rounded.Terminal,
                                        onClick = {
                                            vibrationManager?.vibrateClick()
                                            onNavigateToDeveloperMode()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 10b. Section: SHIZUKU, SUI & ROOT (PRIVILEGED ACCESS)
                    if (matches(searchQuery, "shizuku", "sui", "root", "su", "privileged", "adb", "appops", "clipboard", "purgeshot", "cleaner", "network", "notifications")) {
                        StaggeredEntrance(index = 10) {
                            val privBackend = remember {
                                com.frerox.toolz.util.shizuku.ShizukuHelper.init(context)
                                com.frerox.toolz.util.shizuku.ShizukuHelper.backendMode()
                            }
                            val privSubtitle = when {
                                !privilegedMasterEnabled ->
                                    stringResource(R.string.st_Privileged_Sub_Disabled)
                                privBackend == com.frerox.toolz.util.shizuku.ShizukuHelper.BackendMode.SUI ->
                                    stringResource(R.string.st_Privileged_Sub_Sui)
                                privBackend == com.frerox.toolz.util.shizuku.ShizukuHelper.BackendMode.SHIZUKU_ROOT ->
                                    stringResource(R.string.st_Privileged_Sub_ShizukuRoot)
                                privBackend == com.frerox.toolz.util.shizuku.ShizukuHelper.BackendMode.SHIZUKU_ADB ->
                                    stringResource(R.string.st_Privileged_Sub_ShizukuAdb)
                                privBackend == com.frerox.toolz.util.shizuku.ShizukuHelper.BackendMode.ROOT_SU ->
                                    stringResource(R.string.st_Privileged_Sub_RootSu)
                                else ->
                                    stringResource(R.string.st_Privileged_Sub_None)
                            }
                            SettingsExpandableSection(
                                title = stringResource(R.string.st_Settings_Section_Privileged),
                                icon = Icons.Rounded.AdminPanelSettings,
                                isExpanded = expandedSection == "PRIVILEGED" || searchQuery.isNotEmpty(),
                                onExpandToggle = {
                                    expandedSection = if (expandedSection == "PRIVILEGED") null else "PRIVILEGED"
                                }
                            ) {
                                SettingsToggleItem(
                                    title = stringResource(R.string.st_Privileged_Master_Title),
                                    subtitle = stringResource(R.string.st_Privileged_Master_Subtitle),
                                    icon = Icons.Rounded.AdminPanelSettings,
                                    checked = privilegedMasterEnabled,
                                    onCheckedChange = { enabled ->
                                        vibrationManager?.vibrateTick()
                                        viewModel.setPrivilegedMasterEnabled(enabled)
                                    },
                                )
                                SettingsItem(
                                    title = stringResource(R.string.st_Privileged_Open_Title),
                                    subtitle = privSubtitle,
                                    icon = Icons.Rounded.Security,
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        onNavigateToPrivilegedAccess()
                                    }
                                )
                            }
                        }
                    }

                    // 12. Section: ABOUT
                    if (matches(searchQuery)) StaggeredEntrance(index = 12) {
                        AboutSection(
                            onCheckUpdate = onNavigateToUpdate,
                            onNewsClick = onNavigateToNews,
                            // Mirrors the console state: "V1.2.0 · Sandboxes · Developer Mode".
                            statusSuffix = buildString {
                                if (developerModeEnabled && devActiveSpoofs > 0) append(" · Sandboxes")
                                if (developerModeEnabled) append(" · Developer Mode")
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }
        if (showControlBarEditorInSettings) {
            com.frerox.toolz.ui.screens.dashboard.ControlBarEditorSheet(
                visible = true,
                currentIds = dashboardControlBarItems,
                onUpdateIds = viewModel::setDashboardControlBarItems,
                onResetDefaults = viewModel::resetDashboardControlBarItems,
                onDismiss = { showControlBarEditorInSettings = false },
            )
        }
    }
}

fun Int.divideToFloat(): Float = this.toFloat()

@Composable
fun AdvancedThemeDialog(
    currentPrimary: Int,
    currentSecondary: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    var primaryHex by remember { mutableStateOf(String.format("#%06X", 0xFFFFFF and currentPrimary)) }
    var secondaryHex by remember { mutableStateOf(String.format("#%06X", 0xFFFFFF and currentSecondary)) }

    val vibrationManager = LocalVibrationManager.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .wrapContentHeight()
                .padding(16.dp),
            shape = RoundedCornerShape(48.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                }

                Text(
                    "ADVANCED THEME",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ThemeHexInput(
                        label = "PRIMARY COLOR",
                        value = primaryHex,
                        onValueChange = { primaryHex = it },
                        accentColor = parseHexSafe(primaryHex, Color(currentPrimary))
                    )

                    ThemeHexInput(
                        label = "SECONDARY COLOR",
                        value = secondaryHex,
                        onValueChange = { secondaryHex = it },
                        accentColor = parseHexSafe(secondaryHex, Color(currentSecondary))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text("CANCEL", fontWeight = FontWeight.Black)
                    }

                    Button(
                        onClick = {
                            vibrationManager?.vibrateSuccess()
                            val p = parseHexSafe(primaryHex, Color(currentPrimary)).toArgb()
                            val s = parseHexSafe(secondaryHex, Color(currentSecondary)).toArgb()
                            onSave(p, s)
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("APPLY", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
fun ThemeHexInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        @Suppress("DEPRECATION")
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            letterSpacing = 2.sp
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor)
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            )

            OutlinedTextField(
                value = value,
                onValueChange = {
                    if (it.length <= 7) onValueChange(it.uppercase())
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    focusedBorderColor = accentColor
                )
            )
        }
    }
}

private fun parseHexSafe(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
    } catch (e: Exception) {
        fallback
    }
}

internal fun matches(query: String, vararg keywords: String): Boolean {
    if (query.isEmpty()) return true
    return keywords.any { it.contains(query, ignoreCase = true) }
}

@Composable
fun SettingsExpandableSection(
    title: String,
    icon: ImageVector,
    isExpanded: Boolean,
    onExpandToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val vibrationManager = LocalVibrationManager.current
    val rotation by animateFloatAsState(if (isExpanded) 180f else 0f, label = "arrowRotation")
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null) {
        GlassCard(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            vibrationManager?.vibrateTick()
                            onExpandToggle()
                        }
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    @Suppress("DEPRECATION")
                    Text(
                        text = title.uppercase(),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        null,
                        modifier = Modifier.rotate(rotation).size(24.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            vibrationManager?.vibrateTick()
                            onExpandToggle()
                        }
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    @Suppress("DEPRECATION")
                    Text(
                        text = title.uppercase(),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        null,
                        modifier = Modifier.rotate(rotation).size(24.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val isGlass = LocalLiquidGlassEnabled.current
    ExpressiveSearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = {
            Text(
                stringResource(R.string.st_SettingsScreen_y5z6),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .then(
                if (isGlass) Modifier else Modifier.shadow(
                    elevation = 20.dp,
                    shape = RoundedCornerShape(28.dp),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                )
            ),
        leadingIcon = {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.st_SettingsScreen_a7b8), modifier = Modifier.size(20.dp))
                }
            }
        }
    )
}

@Composable
fun AboutSection(
    onCheckUpdate: () -> Unit,
    onNewsClick: () -> Unit = {},
    statusSuffix: String = "",
) {
    val context = LocalContext.current
    val vibrationManager = LocalVibrationManager.current
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null) {
        GlassCard(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(40.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    shadowElevation = 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        com.frerox.toolz.ui.components.CurrentToolzMark(
                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(stringResource(R.string.st_About_Toolz), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                @Suppress("DEPRECATION")
                Text(
                    "V${BuildConfig.VERSION_NAME}$statusSuffix",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp,
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    stringResource(R.string.st_About_Credits),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolzExpressiveButton(
                        onClick = onCheckUpdate,
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        @Suppress("DEPRECATION")
                        Text(stringResource(R.string.st_About_Updates), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                    }

                    ToolzExpressiveButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            val intent = Intent(Intent.ACTION_VIEW, "https://discord.gg/aAswRUerwh".toUri())
                            context.startActivity(intent)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5865F2).copy(alpha = 0.15f), contentColor = Color(0xFF5865F2))
                    ) {
                        Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        @Suppress("DEPRECATION")
                        Text(stringResource(R.string.st_About_Discord), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                ToolzExpressiveButton(
                    onClick = onNewsClick,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f), contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                ) {
                    Icon(Icons.Rounded.Newspaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.st_News_settings_history), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(40.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 12.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        com.frerox.toolz.ui.components.CurrentToolzMark(
                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(stringResource(R.string.st_About_Toolz), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                @Suppress("DEPRECATION")
                Text(
                    "V${BuildConfig.VERSION_NAME}$statusSuffix",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp,
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    stringResource(R.string.st_About_Credits),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolzExpressiveButton(
                        onClick = onCheckUpdate,
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        @Suppress("DEPRECATION")
                        Text(stringResource(R.string.st_About_Updates), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                    }

                    ToolzExpressiveButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            val intent = Intent(Intent.ACTION_VIEW, "https://discord.gg/aAswRUerwh".toUri())
                            context.startActivity(intent)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5865F2).copy(alpha = 0.1f), contentColor = Color(0xFF5865F2))
                    ) {
                        Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        @Suppress("DEPRECATION")
                        Text(stringResource(R.string.st_About_Discord), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                ToolzExpressiveButton(
                    onClick = onNewsClick,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f), contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                ) {
                    Icon(Icons.Rounded.Newspaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.st_News_settings_history), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// HAPTIC TUNER
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun HudGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Black,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
fun HapticTuner(
    intensity: Float,
    onIntensityChange: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val vibrationManager = LocalVibrationManager.current
    val haptic = rememberToolzHapticFeedback()
    var sliderValue by remember(intensity) { mutableStateOf(intensity.coerceIn(0.1f, 1f)) }
    var lastDetent by remember { mutableIntStateOf((intensity * 10f).toInt()) }
    var pulseTrigger by remember { mutableIntStateOf(0) }

    val pulseScale by animateFloatAsState(
        targetValue = if (pulseTrigger % 2 == 1) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 480f),
        label = "hapticPulse",
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Live intensity header + waveform meter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                @Suppress("DEPRECATION")
                Text(
                    stringResource(R.string.st_Haptic_Intensity),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    color = cs.onSurfaceVariant,
                    letterSpacing = 1.sp,
                )
                Text(
                    "${(sliderValue * 100).toInt()}%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = cs.primary,
                )
            }

            // 10-bar tactile strength meter
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .height(28.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                    },
            ) {
                val activeBars = ((sliderValue - 0.05f) / 0.95f * 10f).toInt().coerceIn(1, 10)
                for (bar in 1..10) {
                    val active = bar <= activeBars
                    val barHeight = (8 + bar * 2).dp
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(barHeight)
                            .clip(CircleShape)
                            .background(
                                if (active) cs.primary
                                else cs.outlineVariant.copy(alpha = 0.28f),
                            ),
                    )
                }
            }
        }

        ExpressiveSlider(
            value = sliderValue,
            onValueChange = { next ->
                sliderValue = next
                val detent = (next * 10f).toInt()
                if (detent != lastDetent) {
                    lastDetent = detent
                    vibrationManager?.vibrateTick()
                }
            },
            onValueChangeFinished = {
                onIntensityChange(sliderValue)
                pulseTrigger++
                haptic.click()
            },
            valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = cs.primary,
                activeTrackColor = cs.primary,
                inactiveTrackColor = cs.surfaceVariant,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                R.string.st_Haptic_Soft to 0.2f,
                R.string.st_Haptic_Crisp to 0.5f,
                R.string.st_Haptic_Strong to 1.0f,
            ).forEach { (labelRes, target) ->
                val isSelected = kotlin.math.abs(sliderValue - target) < 0.14f
                Surface(
                    onClick = {
                        sliderValue = target
                        lastDetent = (target * 10f).toInt()
                        onIntensityChange(target)
                        pulseTrigger++
                        vibrationManager?.vibrateClick()
                    },
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) cs.primaryContainer else cs.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) cs.primary.copy(alpha = 0.45f)
                        else cs.outlineVariant.copy(alpha = 0.2f),
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        @Suppress("DEPRECATION")
                        Text(
                            stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = {
                    pulseTrigger++
                    vibrationManager?.vibrateClick() ?: haptic.click()
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(40.dp),
            ) {
                Icon(Icons.Rounded.Vibration, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Test", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SettingsScreenPreview() {
    MaterialTheme {
        Surface(color = Color(0xFF121212)) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                SettingsExpandableSection(
                    title = "App Skin",
                    icon = Icons.Rounded.Palette,
                    isExpanded = true,
                    onExpandToggle = {}
                ) {
                    SettingsToggleItem(
                        title = "Performance Mode",
                        subtitle = "Disable blur and high-frequency animations",
                        icon = Icons.Rounded.Speed,
                        checked = true,
                        onCheckedChange = {}
                    )
                    SettingsItem(
                        title = "Appearance Mode",
                        subtitle = "Current: system",
                        icon = Icons.Rounded.DarkMode
                    )
                    SettingsItem(
                        title = "Widget Styling",
                        subtitle = "Customize home screen widgets",
                        icon = Icons.Rounded.SettingsSuggest
                    )
                }
            }
        }
    }
}

@Composable
fun ColorPickerRow(selectedColor: Int, onColorSelected: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalFadingEdges(left = 12.dp, right = 12.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val colors = listOf(
            Color(0xFF2962FF), Color(0xFF00BFA5), Color(0xFFFF6D00),
            Color(0xFFD50000), Color(0xFFAA00FF), Color(0xFF00C853),
            Color(0xFFE91E63), Color(0xFF673AB7), Color(0xFF03A9F4),
            Color(0xFFFFAB00), Color(0xFF76FF03), Color(0xFF18FFFF),
            Color(0xFFFF6E40), Color(0xFFEA80FC), Color(0xFFB2FF59),
            Color(0xFF8D6E63), Color(0xFF78909C), Color(0xFF5C6BC0),
            Color(0xFF26A69A), Color(0xFFFFCA28), Color(0xFFEF5350),
            Color(0xFFAB47BC), Color.White, Color.Black
        )
        colors.forEach { color ->
            val argb = color.toArgb()
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (selectedColor == argb) 3.dp else 1.dp,
                        color = if (selectedColor == argb) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.2f),
                        shape = CircleShape
                    )
                    .clickable { onColorSelected(argb) }
            ) {
                if (selectedColor == argb) {
                    Icon(
                        Icons.Rounded.Check,
                        null,
                        tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                        modifier = Modifier.align(Alignment.Center).size(20.dp)
                    )
                }
            }
        }
    }
}

private fun Color.luminance(): Float {
    return 0.299f * red + 0.587f * green + 0.114f * blue
}

@Composable
fun SettingsItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: (() -> Unit)? = null,
    extraContent: @Composable (ColumnScope.() -> Unit)? = null
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null) {
        com.frerox.toolz.ui.liquidglass.GlassCard(
            backdrop = backdrop,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        @Suppress("DEPRECATION")
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        @Suppress("DEPRECATION")
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), fontWeight = FontWeight.Medium)
                    }
                    if (onClick != null) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                    }
                }
                extraContent?.let {
                    Spacer(Modifier.height(4.dp))
                    it()
                }
            }
        }
    } else {
        Surface(
            onClick = { onClick?.invoke() },
            modifier = Modifier.fillMaxWidth(),
            enabled = onClick != null,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        @Suppress("DEPRECATION")
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        @Suppress("DEPRECATION")
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), fontWeight = FontWeight.Medium)
                    }
                    if (onClick != null) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
                    }
                }
                extraContent?.let {
                    Spacer(Modifier.height(4.dp))
                    it()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsToggleItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val backdrop = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop.current

    if (liquidGlassEnabled && backdrop != null) {
        com.frerox.toolz.ui.liquidglass.GlassCard(
            backdrop = backdrop,
            shape = RoundedCornerShape(20.dp),
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.6f)
                .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), fontWeight = FontWeight.Medium)
                    }
                }
                ExpressiveSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
            }
        }
    } else {
        Surface(
            onClick = { if (enabled) onCheckedChange(!checked) },
            modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.6f),
            enabled = enabled,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), fontWeight = FontWeight.Medium)
                    }
                }
                ExpressiveSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
            }
        }
    }
}

@Composable
fun PillTweaksPopup(
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val vibrationManager = LocalVibrationManager.current

    val pillMusicEnabled by viewModel.pillMusicEnabled.collectAsState(initial = true)
    val pillTimerEnabled by viewModel.pillTimerEnabled.collectAsState(initial = true)
    val pillStopwatchEnabled by viewModel.pillStopwatchEnabled.collectAsState(initial = true)
    val pillPomodoroEnabled by viewModel.pillPomodoroEnabled.collectAsState(initial = true)
    val pillStepsEnabled by viewModel.pillStepsEnabled.collectAsState(initial = true)
    val pillRecorderEnabled by viewModel.pillRecorderEnabled.collectAsState(initial = true)
    val pillTodoEnabled by viewModel.pillTodoEnabled.collectAsState(initial = true)
    val pillCaffeinateEnabled by viewModel.pillCaffeinateEnabled.collectAsState(initial = true)
    val pillFlashlightEnabled by viewModel.pillFlashlightEnabled.collectAsState(initial = true)
    val pillFocusEnabled by viewModel.pillFocusEnabled.collectAsState(initial = true)
    val pillCatalogDownloadEnabled by viewModel.pillCatalogDownloadEnabled.collectAsState(initial = true)
    val pillLiquidGlassEnabled by viewModel.pillLiquidGlassEnabled.collectAsState(initial = true)
    val pillBatteryEnabled by viewModel.pillBatteryEnabled.collectAsState(initial = true)
    val pillActionsEnabled by viewModel.pillActionsEnabled.collectAsState(initial = true)
    val featuredEngineEnabled by viewModel.featuredEngineEnabled.collectAsState(initial = true)
    val featuredShowReasons by viewModel.featuredShowReasons.collectAsState(initial = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f)
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(48.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            stringResource(R.string.st_PillTweaks_Title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                        @Suppress("DEPRECATION")
                        Text(
                            stringResource(R.string.st_PillTweaks_Subtitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            onDismiss()
                        },
                        modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Rounded.Close, null)
                    }
                }

                Spacer(Modifier.height(24.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_MusicPlayer),
                        subtitle = stringResource(R.string.st_PillTweaks_Music_Desc),
                        icon = Icons.Rounded.MusicNote,
                        checked = pillMusicEnabled,
                        onCheckedChange = { viewModel.setPillMusicEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_Timer),
                        subtitle = stringResource(R.string.st_PillTweaks_Timer_Desc),
                        icon = Icons.Rounded.Timer,
                        checked = pillTimerEnabled,
                        onCheckedChange = { viewModel.setPillTimerEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_Stopwatch),
                        subtitle = stringResource(R.string.st_PillTweaks_Stopwatch_Desc),
                        icon = Icons.Rounded.AvTimer,
                        checked = pillStopwatchEnabled,
                        onCheckedChange = { viewModel.setPillStopwatchEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_Pomodoro),
                        subtitle = stringResource(R.string.st_PillTweaks_Pomodoro_Desc),
                        icon = Icons.Rounded.AvTimer,
                        checked = pillPomodoroEnabled,
                        onCheckedChange = { viewModel.setPillPomodoroEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_StepCounter),
                        subtitle = stringResource(R.string.st_PillTweaks_Steps_Desc),
                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                        checked = pillStepsEnabled,
                        onCheckedChange = { viewModel.setPillStepsEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_VoiceRecorder),
                        subtitle = stringResource(R.string.st_PillTweaks_Recorder_Desc),
                        icon = Icons.Rounded.Mic,
                        checked = pillRecorderEnabled,
                        onCheckedChange = { viewModel.setPillRecorderEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_PillTweaks_Todo),
                        subtitle = stringResource(R.string.st_PillTweaks_Todo_Desc),
                        icon = Icons.Rounded.TaskAlt,
                        checked = pillTodoEnabled,
                        onCheckedChange = { viewModel.setPillTodoEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_PillTweaks_Focus),
                        subtitle = stringResource(R.string.st_PillTweaks_Focus_Desc),
                        icon = Icons.Rounded.Toll,
                        checked = pillFocusEnabled,
                        onCheckedChange = { viewModel.setPillFocusEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_Caffeinate),
                        subtitle = stringResource(R.string.st_PillTweaks_Caffeinate_Desc),
                        icon = Icons.Rounded.Coffee,
                        checked = pillCaffeinateEnabled,
                        onCheckedChange = { viewModel.setPillCaffeinateEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_Tool_Flashlight),
                        subtitle = stringResource(R.string.st_PillTweaks_Flashlight_Desc),
                        icon = Icons.Rounded.FlashlightOn,
                        checked = pillFlashlightEnabled,
                        onCheckedChange = { viewModel.setPillFlashlightEnabled(it) }
                    )
                    SettingsToggleItem(
                        title = stringResource(R.string.st_PillTweaks_Downloads),
                        subtitle = stringResource(R.string.st_PillTweaks_Downloads_Desc),
                        icon = Icons.Rounded.Download,
                        checked = pillCatalogDownloadEnabled,
                        onCheckedChange = { viewModel.setPillCatalogDownloadEnabled(it) }
                    )
                }

                Spacer(Modifier.height(24.dp))

                ToolzExpressiveButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = ExtraLargeExpressiveShape
                ) {
                    @Suppress("DEPRECATION")
                    Text(stringResource(R.string.st_PillTweaks_Done), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
