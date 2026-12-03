/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.data.webtoapp.remote.DetectedWebApp
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.screens.webtoapp.components.ForgeWizardContent
import com.frerox.toolz.ui.screens.webtoapp.components.RemoteControlSheet
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebToAppScreen(
    onBack: () -> Unit,
    viewModel: WebToAppViewModel = hiltViewModel(),
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val detectedApps by viewModel.detectedApps.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val buildEvent by viewModel.buildEvent.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val remoteStatus by viewModel.remoteStatus.collectAsStateWithLifecycle()
    val isFetchingMeta by viewModel.isFetchingMeta.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedRemoteApp by remember { mutableStateOf<DetectedWebApp?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
        topBar = {
            ExpressiveTopAppBar(
                title = {
                    Text(
                        text = if (activeProject != null) "App Forge" else "Web to App",
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeProject != null) viewModel.closeWizard() else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (activeProject == null && selectedTab == 1) {
                        IconButton(onClick = { viewModel.refreshDetectedApps() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (activeProject == null) {
                FloatingActionButton(onClick = { viewModel.startNewProject() }) {
                    Icon(Icons.Rounded.Add, contentDescription = "New Web App")
                }
            }
        },
    ) { padding ->
        val editing = activeProject
        if (editing != null) {
            ForgeWizardContent(
                project = editing,
                viewModel = viewModel,
                buildEvent = buildEvent,
                isFetchingMeta = isFetchingMeta,
                modifier = Modifier.padding(padding),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressiveFilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Projects (${projects.size})") },
                    )
                    ExpressiveFilterChip(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            viewModel.refreshDetectedApps()
                        },
                        label = { Text("My Apps (${detectedApps.size})") },
                    )
                }

                if (selectedTab == 0) {
                    // Quick-start presets for 1-tap creation
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .horizontalScroll(rememberScrollState()),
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

                    if (projects.isEmpty()) {
                        EmptyStudioCard(
                            title = "Turn any site into an Android app",
                            subtitle = "Wrap a live HTTPS URL or offline HTML/ZIP bundle into a signed APK or Android Studio project.",
                            actionLabel = "Create First App",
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
                                ExpressiveCard(
                                    onClick = { viewModel.openProject(proj) },
                                    compactGlass = true,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = proj.appName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${proj.packageId} · v${proj.versionName}" +
                                                    if (builtFile != null) " · Built" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (builtFile != null) {
                                            IconButton(onClick = { viewModel.installApk(builtFile) }) {
                                                Icon(Icons.Rounded.InstallMobile, contentDescription = "Install APK", tint = Color(0xFF10B981))
                                            }
                                        }
                                        IconButton(onClick = { viewModel.duplicateProject(proj) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate")
                                        }
                                        IconButton(onClick = { viewModel.deleteProject(proj.id) }) {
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
        }
    }

    selectedRemoteApp?.let { app ->
        RemoteControlSheet(
            app = app,
            status = remoteStatus,
            isRemoteSupported = viewModel.isRemoteSupported,
            onDismiss = { selectedRemoteApp = null },
            onPing = { viewModel.pingRemoteApp(app.packageName) },
            onCreatePairingIntent = { revoke -> viewModel.createPairingIntent(app.packageName, revoke) },
            onSendCommand = { method, arg, extras -> viewModel.sendRemoteCommand(app.packageName, method, arg, extras) },
            onLaunchApp = { viewModel.launchInstalledApp(app.packageName) },
            onUninstallApp = {
                viewModel.uninstallInstalledApp(app.packageName)
                selectedRemoteApp = null
            },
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
