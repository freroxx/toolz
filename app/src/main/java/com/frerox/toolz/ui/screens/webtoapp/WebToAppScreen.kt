/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.webtoapp.remote.DetectedWebApp
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzLoadingIndicator
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.screens.webtoapp.components.BuildSettingsSheet
import com.frerox.toolz.ui.screens.webtoapp.components.CodeEditorDialog
import com.frerox.toolz.ui.screens.webtoapp.components.ForgeWizardContent
import com.frerox.toolz.ui.screens.webtoapp.components.FullscreenLivePreviewDialog
import com.frerox.toolz.ui.screens.webtoapp.components.PrivilegedStatusSheet
import com.frerox.toolz.ui.screens.webtoapp.components.RemoteControlSheet
import com.frerox.toolz.ui.screens.webtoapp.components.WebsiteCompatibilityDialog
import java.io.File
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebToAppScreen(
    onBack: () -> Unit,
    onOpenPrivilegedSettings: () -> Unit = {},
    viewModel: WebToAppViewModel = hiltViewModel(),
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
    val detectedApps by viewModel.detectedApps.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val buildEvent by viewModel.buildEvent.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val remoteStatus by viewModel.remoteStatus.collectAsStateWithLifecycle()
    val isFetchingMeta by viewModel.isFetchingMeta.collectAsStateWithLifecycle()
    val workspaceFiles by viewModel.workspaceFiles.collectAsStateWithLifecycle()
    val editorFilePath by viewModel.editorFilePath.collectAsStateWithLifecycle()
    val editorContent by viewModel.editorContent.collectAsStateWithLifecycle()
    val privilegedStatus by viewModel.privilegedStatus.collectAsStateWithLifecycle()
    val compatibilityReport by viewModel.compatibilityReport.collectAsStateWithLifecycle()
    val buildSettings by viewModel.buildSettings.collectAsStateWithLifecycle()
    val dismissedUpdateIds by viewModel.dismissedUpdateIds.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var wizardStep by remember { mutableIntStateOf(0) }
    var selectedRemoteApp by remember { mutableStateOf<DetectedWebApp?>(null) }
    var showEditorPreview by remember { mutableStateOf(false) }
    var showBuildSettingsSheet by remember { mutableStateOf(false) }
    var showPrivilegedSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Reset wizard step when opening/creating a project
    LaunchedEffect(activeProject?.id) {
        wizardStep = 0
    }

    // Real-time package install/update/uninstall detection
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                viewModel.refreshDetectedApps()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    // Refresh when returning from system installer / uninstaller / Privileged Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDetectedApps()
                viewModel.refreshPrivilegedStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Contextual back navigation: Modals/Sheets -> Studio Hub -> Toolz Dashboard
    BackHandler(
        enabled = showBuildSettingsSheet || showEditorPreview || showPrivilegedSheet || selectedRemoteApp != null || activeProject != null,
    ) {
        when {
            showEditorPreview -> showEditorPreview = false
            showBuildSettingsSheet -> showBuildSettingsSheet = false
            showPrivilegedSheet -> showPrivilegedSheet = false
            selectedRemoteApp != null -> selectedRemoteApp = null
            activeProject != null -> viewModel.closeWizard()
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ExpressiveTopAppBar(
                title = {
                    Text(
                        text = stringResource(if (activeProject != null) R.string.w2a_title_forge else R.string.w2a_title_hub),
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    ExpressiveIconButton(onClick = {
                        when {
                            showEditorPreview -> showEditorPreview = false
                            showBuildSettingsSheet -> showBuildSettingsSheet = false
                            showPrivilegedSheet -> showPrivilegedSheet = false
                            selectedRemoteApp != null -> selectedRemoteApp = null
                            activeProject != null -> viewModel.closeWizard()
                            else -> onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.w2a_back))
                    }
                },
                actions = {
                    ExpressiveIconButton(onClick = { showBuildSettingsSheet = true }) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.w2a_build_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ExpressiveIconButton(onClick = {
                        viewModel.refreshPrivilegedStatus()
                        showPrivilegedSheet = true
                    }) {
                        Icon(
                            Icons.Rounded.AdminPanelSettings,
                            contentDescription = stringResource(R.string.w2a_privileged_title),
                            tint = if (privilegedStatus.isPrivilegedReady) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (activeProject == null && selectedTab == 1) {
                        ExpressiveIconButton(onClick = { viewModel.refreshDetectedApps() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.w2a_rescan))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (activeProject == null) {
                com.frerox.toolz.ui.components.ToolzExpressiveFab(onClick = { viewModel.startNewProject() }) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.w2a_new_web_app))
                }
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = activeProject,
            transitionSpec = {
                if (targetState != null && initialState == null) {
                    (slideInHorizontally(tween(240)) { it / 6 } + fadeIn(tween(200)))
                        .togetherWith(fadeOut(tween(140)))
                } else if (targetState == null && initialState != null) {
                    (slideInHorizontally(tween(220)) { -it / 6 } + fadeIn(tween(200)))
                        .togetherWith(fadeOut(tween(140)))
                } else {
                    fadeIn(tween(160)).togetherWith(fadeOut(tween(120)))
                }
            },
            contentKey = { it?.id },
            label = "webtoapp_root_transition",
        ) { editing ->
        if (editing != null) {
            ForgeWizardContent(
                project = editing,
                viewModel = viewModel,
                buildEvent = buildEvent,
                isFetchingMeta = isFetchingMeta,
                workspaceFiles = workspaceFiles,
                detectedApps = detectedApps,
                privilegedReady = privilegedStatus.isPrivilegedReady,
                step = wizardStep,
                onStepChange = { wizardStep = it },
                modifier = Modifier.padding(padding),
            )
        } else {
            val pendingUpdateProject = remember(projects, detectedApps, dismissedUpdateIds) {
                projects.firstOrNull { proj ->
                    if (proj.id in dismissedUpdateIds) return@firstOrNull false
                    val installed = detectedApps.firstOrNull { it.packageName == proj.packageId } ?: return@firstOrNull false
                    (proj.lastBuiltAt > 0L && proj.updatedAt > proj.lastBuiltAt + 1_000L) ||
                        proj.versionCode > installed.versionCode
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressiveFilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("${stringResource(R.string.w2a_tab_projects)} (${projects.size})") },
                    )
                    ExpressiveFilterChip(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            viewModel.refreshDetectedApps()
                        },
                        label = { Text("${stringResource(R.string.w2a_tab_installed)} (${detectedApps.size})") },
                    )
                }

                if (selectedTab == 0) {
                    // Quick-start presets for 1-tap creation
                    val presetScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .horizontalFadingEdges(presetScroll)
                            .horizontalScroll(presetScroll),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExpressiveFilterChip(
                            selected = false,
                            onClick = { viewModel.startNewProject("News Reader", "https://news.ycombinator.com", "#F59E0B") },
                            label = { Text("+ News / Blog") },
                        )
                        ExpressiveFilterChip(
                            selected = false,
                            onClick = { viewModel.startNewProject("Web App", "https://", "#2563EB") },
                            label = { Text("+ Web App") },
                        )
                        ExpressiveFilterChip(
                            selected = false,
                            onClick = { viewModel.startNewProject("Offline Bundle", "", "#10B981", sourceMode = "HTML_ZIP") },
                            label = { Text("+ Offline HTML") },
                        )
                        ExpressiveFilterChip(
                            selected = false,
                            onClick = { viewModel.startNewProject("Fullscreen Kiosk", "https://", "#7C3AED", immersive = true) },
                            label = { Text("+ Immersive Kiosk") },
                        )
                    }

                    if (!isLoaded) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ToolzLoadingIndicator()
                        }
                    } else if (projects.isEmpty()) {
                        EmptyStudioCard(
                            title = stringResource(R.string.w2a_empty_projects_title),
                            subtitle = stringResource(R.string.w2a_empty_projects_desc),
                            actionLabel = stringResource(R.string.w2a_create_first_app),
                            onAction = { viewModel.startNewProject() },
                        )
                    } else {
                        val projectsListState = rememberLazyListState()
                        LazyColumn(
                            state = projectsListState,
                            modifier = Modifier.fillMaxSize().fadingEdges(projectsListState, top = 10.dp, bottom = 24.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(projects, key = { it.id }) { proj ->
                                val builtFile = remember(proj.lastBuiltApkPath) {
                                    proj.lastBuiltApkPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                                }
                                val installed = remember(detectedApps, proj.packageId) {
                                    detectedApps.firstOrNull { it.packageName == proj.packageId }
                                }
                                ExpressiveCard(
                                    onClick = { viewModel.openProject(proj) },
                                    compactGlass = true,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = proj.appName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = proj.packageId,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val sizeKb = (proj.lastBuiltApkSizeBytes.takeIf { it > 0L } ?: builtFile?.length() ?: 0L) / 1024
                                            val sizeBadge = if (sizeKb > 0L) " · ${sizeKb} KB" else ""
                                            val statusText = when {
                                                installed != null && proj.versionCode > installed.versionCode ->
                                                    "Installed v${installed.versionName} → Draft v${proj.versionName}$sizeBadge"
                                                installed != null ->
                                                    "Installed v${installed.versionName} (${installed.versionCode})$sizeBadge"
                                                builtFile != null -> "APK Built · v${proj.versionName}$sizeBadge"
                                                else -> "Draft · v${proj.versionName}"
                                            }
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (installed != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (installed != null) {
                                            ExpressiveIconButton(onClick = { viewModel.launchInstalledApp(installed.packageName) }) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open App", tint = Color(0xFF10B981))
                                            }
                                        } else if (builtFile != null) {
                                            ExpressiveIconButton(onClick = { viewModel.installApk(builtFile) }) {
                                                Icon(Icons.Rounded.InstallMobile, contentDescription = "Install APK", tint = Color(0xFF10B981))
                                            }
                                        }
                                        ExpressiveIconButton(onClick = { viewModel.duplicateProject(proj) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate")
                                        }
                                        ExpressiveIconButton(onClick = { viewModel.deleteProject(proj.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (detectedApps.isEmpty()) {
                        EmptyStudioCard(
                            title = "No installed Web-to-App builds found",
                            subtitle = "Apps you build and install with Toolz appear here automatically for quick launch and optional remote control.",
                            actionLabel = "Rescan Device",
                            onAction = { viewModel.refreshDetectedApps() },
                        )
                    } else {
                        val appsListState = rememberLazyListState()
                        LazyColumn(
                            state = appsListState,
                            modifier = Modifier.fillMaxSize().fadingEdges(appsListState, top = 10.dp, bottom = 24.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(detectedApps, key = { it.packageName }) { app ->
                                ExpressiveCard(
                                    onClick = { selectedRemoteApp = app },
                                    compactGlass = true,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        val bmp = remember(app.packageName) {
                                            runCatching { app.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)),
                                            )
                                        } else {
                                            Icon(Icons.Rounded.PhoneAndroid, null, modifier = Modifier.size(36.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(app.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${app.packageName} · v${app.versionName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(
                                            Icons.Rounded.SettingsRemote,
                                            contentDescription = "Controls",
                                            tint = if (app.remoteEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
                AnimatedVisibility(
                    visible = pendingUpdateProject != null,
                    enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(140)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 88.dp, bottom = 16.dp),
                ) {
                    pendingUpdateProject?.let { pending ->
                        ExpressiveSurface(
                            shape = RoundedCornerShape(22.dp),
                            tonalElevation = 6.dp,
                            shadowElevation = 6.dp,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.w2a_update_app_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Text(
                                        text = stringResource(R.string.w2a_update_app_subtitle, pending.appName),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                    onClick = { viewModel.dismissUpdatePrompt(pending.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(stringResource(R.string.w2a_later), maxLines = 1)
                                }
                                com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                                    onClick = {
                                        wizardStep = 3
                                        viewModel.openProject(pending)
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text(stringResource(R.string.w2a_update), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    selectedRemoteApp?.let { app ->
        RemoteControlSheet(
            app = app,
            status = remoteStatus,
            isRemoteSupported = viewModel.isRemoteSupported,
            privilegedReady = privilegedStatus.isPrivilegedReady,
            manageablePermissions = viewModel.manageablePermissions,
            permissionStates = viewModel.getAppPermissionStates(app.packageName),
            onDismiss = { selectedRemoteApp = null },
            onPing = { viewModel.pingRemoteApp(app.packageName) },
            onCreatePairingIntent = { revoke -> viewModel.createPairingIntent(app.packageName, revoke) },
            onSendCommand = { method, arg, extras -> viewModel.sendRemoteCommand(app.packageName, method, arg, extras) },
            onForceStop = { viewModel.forceStopApp(app.packageName) },
            onClearData = { viewModel.clearAppDataPrivileged(app.packageName) },
            onTogglePermission = { perm, grant -> viewModel.setAppPermissionPrivileged(app.packageName, perm, grant) },
            onSilentUninstall = {
                viewModel.uninstallPrivileged(app.packageName)
                selectedRemoteApp = null
            },
            onOpenPrivilegedStatus = {
                selectedRemoteApp = null
                viewModel.refreshPrivilegedStatus()
                showPrivilegedSheet = true
            },
            onLaunchApp = { viewModel.launchInstalledApp(app.packageName) },
            onUninstallApp = {
                viewModel.uninstallInstalledApp(app.packageName)
                selectedRemoteApp = null
            },
        )
    }

    if (showPrivilegedSheet) {
        PrivilegedStatusSheet(
            status = privilegedStatus,
            onDismiss = { showPrivilegedSheet = false },
            onRefresh = { viewModel.refreshPrivilegedStatus() },
            onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
            onOpenPrivilegedSettings = onOpenPrivilegedSettings,
        )
    }

    if (showBuildSettingsSheet) {
        BuildSettingsSheet(
            settings = buildSettings,
            hasReleaseKeystore = viewModel.hasReleaseKeystore(),
            onUpdateSettings = { viewModel.updateBuildSettings(it) },
            onDismiss = { showBuildSettingsSheet = false },
        )
    }

    compatibilityReport?.let { report ->
        WebsiteCompatibilityDialog(
            report = report,
            onDismiss = { viewModel.dismissCompatibilityReport() },
        )
    }

    val editingProject = activeProject
    val openFile = editorFilePath
    if (editingProject != null && openFile != null) {
        val pairedMatch = remember(detectedApps, editingProject.packageId) {
            detectedApps.firstOrNull { it.packageName == editingProject.packageId && it.remoteEnabled && it.jsInjectionEnabled }
        }
        CodeEditorDialog(
            filePath = openFile,
            initialContent = editorContent,
            allFiles = workspaceFiles,
            canPushLiveToPaired = pairedMatch != null,
            onSelectFile = { viewModel.openFileInEditor(it) },
            onSave = { path, content -> viewModel.saveEditorFile(path, content) },
            onPreviewLive = { showEditorPreview = true },
            onPushLive = { path, content ->
                pairedMatch?.let { viewModel.pushFileToPairedApp(it.packageName, path, content) }
            },
            onDismiss = { viewModel.closeEditor() },
        )
    }

    if (showEditorPreview && editingProject != null) {
        FullscreenLivePreviewDialog(
            project = editingProject,
            workspaceDir = viewModel.workspaceDirFor(editingProject.id),
            onDismiss = { showEditorPreview = false },
        )
    }
}

@Composable
private fun EmptyStudioCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    ExpressiveCard(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            ToolzExpressiveButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
