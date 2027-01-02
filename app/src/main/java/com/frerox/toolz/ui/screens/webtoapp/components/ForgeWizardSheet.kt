/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.webtoapp.PackageIdValidator
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.webtoapp.AppThemeMode
import com.frerox.toolz.data.webtoapp.BuildLogLevel
import com.frerox.toolz.data.webtoapp.CachePolicy
import com.frerox.toolz.data.webtoapp.LoadingScreenStyle
import com.frerox.toolz.data.webtoapp.WebAppPresetMode
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.build.ApkBuildEvent
import com.frerox.toolz.data.webtoapp.remote.DetectedWebApp
import com.frerox.toolz.data.webtoapp.workspace.WebFrameworkStarter
import com.frerox.toolz.data.webtoapp.workspace.WorkspaceFileItem
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveSlider
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.screens.webtoapp.WebToAppViewModel
import java.io.File
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

private val COLOR_SWATCHES = listOf(
    "#2563EB", "#06B6D4", "#10B981", "#7C3AED",
    "#EC4899", "#F59E0B", "#EF4444", "#4F46E5",
    "#0D9488", "#334155", "#0F172A", "#FFFFFF",
)

@Composable
fun ForgeWizardContent(
    project: WebAppProjectEntity,
    viewModel: WebToAppViewModel,
    buildEvent: ApkBuildEvent?,
    isFetchingMeta: Boolean,
    workspaceFiles: List<WorkspaceFileItem>,
    detectedApps: List<DetectedWebApp>,
    privilegedReady: Boolean,
    step: Int,
    onStepChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stepTitles = listOf(
        stringResource(R.string.w2a_step_source),
        stringResource(R.string.w2a_step_identity),
        stringResource(R.string.w2a_step_webview),
        stringResource(R.string.w2a_step_build),
    )
    val buildLogs by viewModel.buildLogs.collectAsStateWithLifecycle()
    val buildSettings by viewModel.buildSettings.collectAsStateWithLifecycle()
    val isCheckingCompatibility by viewModel.isCheckingCompatibility.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var useReleaseKey by remember(buildSettings.defaultFlavor) {
        mutableStateOf(buildSettings.defaultFlavor == "RELEASE" && viewModel.hasReleaseKeystore())
    }
    var showBuildLogs by remember { mutableStateOf(false) }
    var releasePassword by remember { mutableStateOf(viewModel.sessionReleasePassword) }
    var releaseAlias by remember { mutableStateOf(viewModel.sessionReleaseAlias) }
    var showAdvancedWebView by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var selectedResetMode by remember { mutableStateOf(WebAppPresetMode.STANDARD) }

    var showDebugExportDialog by remember { mutableStateOf(false) }
    var debugExportPassword by remember { mutableStateOf("") }
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }

    var showDebugImportDialog by remember { mutableStateOf(false) }
    var debugImportPassword by remember { mutableStateOf("") }
    var pendingDebugImportUri by remember { mutableStateOf<Uri?>(null) }

    var showReleaseImportDialog by remember { mutableStateOf(false) }
    var releaseImportPassword by remember { mutableStateOf("") }
    var releaseImportAlias by remember { mutableStateOf("") }
    var pendingReleaseImportUri by remember { mutableStateOf<Uri?>(null) }

    var showCreateReleaseDialog by remember { mutableStateOf(false) }
    var newKeyCn by remember { mutableStateOf(project.appName) }
    var newKeyOrg by remember { mutableStateOf("Toolz") }
    var newKeyPassword by remember { mutableStateOf("") }
    var pendingCreateBackupUri by remember { mutableStateOf<Uri?>(null) }

    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("script.js") }

    val bundlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importLocalBundle(it, replaceAll = true) }
    }
    val assetAddPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importLocalBundle(it, replaceAll = false) }
    }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.importIcon(it) }
    }
    val studioZipSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { viewModel.exportStudioZip(it) }
    }
    val debugExportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        if (uri != null) {
            pendingExportUri = uri
            showDebugExportDialog = true
        }
    }
    val debugImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingDebugImportUri = uri
            showDebugImportDialog = true
        }
    }
    val releaseImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingReleaseImportUri = uri
            showReleaseImportDialog = true
        }
    }
    val releaseBackupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        if (uri != null) {
            viewModel.exportReleaseKeystore(uri, releasePassword, releaseAlias.ifBlank { null })
        }
    }
    val hasReleaseKs by viewModel.hasReleaseKeystoreFlow.collectAsStateWithLifecycle()

    val wvCfg = remember(project.webViewConfigJson) { viewModel.parseWebViewConfig(project) }
    val nfCfg = remember(project.nativeFeaturesJson) { viewModel.parseNativeConfig(project) }
    val lrCfg = remember(project.linkRulesJson) { viewModel.parseLinkRules(project) }
    val wizardScroll = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .fadingEdges(wizardScroll, top = 10.dp, bottom = 24.dp)
            .verticalScroll(wizardScroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LiveDevicePreview(
            project = project,
            workspaceDir = viewModel.workspaceDirFor(project.id),
        )

        // Step selector chips + Reset button
        val stepScroll = rememberScrollState()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalFadingEdges(stepScroll)
                    .horizontalScroll(stepScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stepTitles.forEachIndexed { idx, label ->
                    ExpressiveFilterChip(
                        selected = step == idx,
                        onClick = { onStepChange(idx) },
                        label = { Text("${idx + 1}. $label") },
                    )
                }
            }
            ExpressiveIconButton(onClick = { showResetDialog = true }) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset to Defaults")
            }
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally(tween(220)) { it / 8 } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(tween(180)) { -it / 8 } + fadeOut(tween(120)))
                } else {
                    (slideInHorizontally(tween(220)) { -it / 8 } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(tween(180)) { it / 8 } + fadeOut(tween(120)))
                }
            },
            label = "wizard_step_transition",
        ) { currentStep ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        when (currentStep) {
            0 -> {
                // Step 1: Source & Mode
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    val modeScroll = rememberScrollState()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.w2a_default_mode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalFadingEdges(modeScroll)
                                .horizontalScroll(modeScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WebAppPresetMode.entries.forEach { mode ->
                                ExpressiveFilterChip(
                                    selected = false,
                                    onClick = { viewModel.applyPresetMode(mode) },
                                    label = { Text(mode.title) },
                                )
                            }
                        }
                    }
                }

                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.w2a_input_source), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveFilterChip(
                                selected = project.sourceMode == "URL",
                                onClick = { viewModel.updateActiveProject { it.copy(sourceMode = "URL") } },
                                label = { Text(stringResource(R.string.w2a_source_live_url)) },
                            )
                            ExpressiveFilterChip(
                                selected = project.sourceMode != "URL",
                                onClick = { viewModel.updateActiveProject { it.copy(sourceMode = "HTML_ZIP") } },
                                label = { Text(stringResource(R.string.w2a_source_files)) },
                            )
                        }

                        if (project.sourceMode == "URL") {
                            ExpressiveOutlinedTextField(
                                value = project.sourceUrl,
                                onValueChange = { url -> viewModel.updateActiveProject { it.copy(sourceUrl = url) } },
                                label = { Text("Website URL (https://)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = { viewModel.fetchUrlMetadata(project.sourceUrl) },
                                    enabled = !isFetchingMeta && project.sourceUrl.isNotBlank(),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(if (isFetchingMeta) R.string.w2a_fetching else R.string.w2a_autofill_meta))
                                }
                                ToolzOutlinedExpressiveButton(
                                    onClick = { viewModel.checkWebsiteCompatibility(project.sourceUrl) },
                                    enabled = !isCheckingCompatibility && project.sourceUrl.isNotBlank(),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (isCheckingCompatibility) "Checking…" else "Check Site")
                                }
                            }
                            ToggleRow(
                                title = "Allow cleartext HTTP",
                                subtitle = "Off by default. HTTPS is strongly recommended.",
                                checked = project.allowHttp,
                                onCheckedChange = { c -> viewModel.updateActiveProject { it.copy(allowHttp = c) } },
                            )
                        } else {
                            // Framework Starters
                            Text(stringResource(R.string.w2a_framework_starters), style = MaterialTheme.typography.labelLarge)
                            val starterScroll = rememberScrollState()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalFadingEdges(starterScroll)
                                    .horizontalScroll(starterScroll),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                WebFrameworkStarter.entries.forEach { starter ->
                                    ExpressiveFilterChip(
                                        selected = false,
                                        onClick = { viewModel.initFrameworkStarter(starter) },
                                        label = { Text(starter.title) },
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ToolzExpressiveButton(
                                    onClick = { bundlePicker.launch(arrayOf("text/html", "application/zip", "*/*")) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.UploadFile, null)
                                    Text(stringResource(R.string.w2a_import_bundle), modifier = Modifier.padding(start = 6.dp))
                                }
                                ToolzOutlinedExpressiveButton(
                                    onClick = { showNewFileDialog = true },
                                ) {
                                    Icon(Icons.Rounded.Add, null)
                                    Text(stringResource(R.string.w2a_new_file), modifier = Modifier.padding(start = 4.dp))
                                }
                            }

                            if (workspaceFiles.isEmpty()) {
                                ExpressiveSurface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.w2a_workspace_empty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            } else {
                                val entryMissing = workspaceFiles.none { it.relativePath == project.entryFile }
                                val firstHtml = workspaceFiles.firstOrNull {
                                    it.name.lowercase().endsWith(".html") || it.name.lowercase().endsWith(".htm")
                                }
                                if (entryMissing) {
                                    ExpressiveSurface(
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "Entry '${project.entryFile}' not found in workspace.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (firstHtml != null) {
                                                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                                    onClick = { viewModel.updateActiveProject { it.copy(entryFile = firstHtml.relativePath) } },
                                                ) { Text("Use ${firstHtml.name}") }
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        stringResource(R.string.w2a_workspace_files_count, workspaceFiles.size),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    Text(
                                        stringResource(R.string.w2a_add_asset),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable { assetAddPicker.launch(arrayOf("*/*")) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                }

                                workspaceFiles.forEach { item ->
                                    val isEntry = item.relativePath == project.entryFile
                                    ExpressiveCard(
                                        onClick = {
                                            if (item.isEditableText) viewModel.openFileInEditor(item.relativePath)
                                        },
                                        compactGlass = true,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Code,
                                                null,
                                                tint = if (isEntry) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.relativePath + if (isEntry) " (Entry)" else "",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isEntry) FontWeight.Bold else FontWeight.Normal,
                                                )
                                                Text(
                                                    text = "${(item.sizeBytes / 1024.0).let { if (it < 1) "${item.sizeBytes} B" else "%.1f KB".format(it) }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (!isEntry && item.name.lowercase().endsWith(".html")) {
                                                Text(
                                                    text = "Set Entry",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .clickable {
                                                            viewModel.updateActiveProject { it.copy(entryFile = item.relativePath) }
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                                )
                                            }
                                            ExpressiveIconButton(
                                                onClick = { viewModel.deleteWorkspaceFile(item.relativePath) },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, "Delete", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            ExpressiveOutlinedTextField(
                                value = project.entryFile,
                                onValueChange = { entry -> viewModel.updateActiveProject { it.copy(entryFile = entry) } },
                                label = { Text("Entry HTML file") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                }
            }

            1 -> {
                // Step 2: Identity & Look
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.w2a_app_identity), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ExpressiveOutlinedTextField(
                            value = project.appName,
                            onValueChange = { name -> viewModel.updateActiveProject { it.copy(appName = name) } },
                            label = { Text("App Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        )
                        val pkgValid = PackageIdValidator.isValid(project.packageId)
                        ExpressiveOutlinedTextField(
                            value = project.packageId,
                            onValueChange = { pkg -> viewModel.updateActiveProject { it.copy(packageId = pkg) } },
                            label = { Text("Package ID (e.g. com.example.app)") },
                            isError = !pkgValid,
                            singleLine = true,
                            trailingIcon = {
                                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                                    viewModel.updateActiveProject {
                                        it.copy(packageId = PackageIdValidator.deriveFromAppName(it.appName))
                                    }
                                }) { Text("Auto") }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExpressiveOutlinedTextField(
                                value = project.versionName,
                                onValueChange = { vn -> viewModel.updateActiveProject { it.copy(versionName = vn) } },
                                label = { Text("Version Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            ExpressiveOutlinedTextField(
                                value = project.versionCode.toString(),
                                onValueChange = { vc ->
                                    val num = vc.filter { it.isDigit() }.toIntOrNull() ?: 1
                                    viewModel.updateActiveProject { it.copy(versionCode = num) }
                                },
                                label = { Text("Code") },
                                singleLine = true,
                                trailingIcon = {
                                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                                        viewModel.updateActiveProject { it.copy(versionCode = it.versionCode + 1) }
                                    }) { Text("+1") }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                }

                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.w2a_icon_colors_display), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolzOutlinedExpressiveButton(
                                onClick = { iconPicker.launch("image/*") },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Image, null)
                                Text(stringResource(R.string.w2a_pick_icon), modifier = Modifier.padding(start = 6.dp))
                            }
                            if (project.iconPath.isNotBlank()) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = { viewModel.updateActiveProject { it.copy(iconPath = "") } },
                                ) {
                                    Text(stringResource(R.string.w2a_use_monogram))
                                }
                            }
                        }

                        if (project.iconPath.isNotBlank()) {
                            val iconCtrlScroll = rememberScrollState()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalFadingEdges(iconCtrlScroll)
                                    .horizontalScroll(iconCtrlScroll),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = {
                                        val nextRot = (wvCfg.iconRotationDeg + 90) % 360
                                        viewModel.updateActiveProject {
                                            it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(iconRotationDeg = nextRot)))
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.RotateRight, null)
                                    Text("Rotate 90°", modifier = Modifier.padding(start = 6.dp))
                                }
                                ToolzOutlinedExpressiveButton(
                                    onClick = {
                                        viewModel.updateActiveProject {
                                            it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(iconFlipH = !wvCfg.iconFlipH)))
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.Flip, null)
                                    Text(if (wvCfg.iconFlipH) "Flipped" else "Flip H", modifier = Modifier.padding(start = 6.dp))
                                }
                                ExpressiveFilterChip(
                                    selected = wvCfg.iconFitCenter,
                                    onClick = {
                                        viewModel.updateActiveProject {
                                            it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(iconFitCenter = !wvCfg.iconFitCenter)))
                                        }
                                    },
                                    label = { Text(if (wvCfg.iconFitCenter) "Fit Inside" else "Center Crop") },
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Icon Padding: ${wvCfg.iconPaddingPct}%", style = MaterialTheme.typography.labelLarge)
                                ExpressiveSlider(
                                    value = wvCfg.iconPaddingPct.toFloat(),
                                    onValueChange = { v ->
                                        viewModel.updateActiveProject {
                                            it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(iconPaddingPct = v.toInt())))
                                        }
                                    },
                                    valueRange = 0f..35f,
                                )
                            }
                        }

                        ColorSwatchRow("Icon & Primary", project.primaryColorHex) { hex ->
                            viewModel.updateActiveProject {
                                it.copy(primaryColorHex = hex, iconBgColorHex = hex, statusBarColorHex = hex)
                            }
                        }
                        ColorSwatchRow("Status Bar", project.statusBarColorHex) { hex ->
                            viewModel.updateActiveProject { it.copy(statusBarColorHex = hex) }
                        }
                        ColorSwatchRow("Navigation Bar", project.navBarColorHex) { hex ->
                            viewModel.updateActiveProject { it.copy(navBarColorHex = hex) }
                        }
                        ColorSwatchRow("Splash Background", project.splashColorHex) { hex ->
                            viewModel.updateActiveProject { it.copy(splashColorHex = hex) }
                        }
                        ToggleRow(
                            title = "Dark Status Bar Icons",
                            subtitle = "Enable when using a light status bar color",
                            checked = project.lightStatusBar,
                            onCheckedChange = { c -> viewModel.updateActiveProject { it.copy(lightStatusBar = c) } },
                        )

                        Text("Orientation", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("AUTO", "PORTRAIT", "LANDSCAPE").forEach { ori ->
                                ExpressiveFilterChip(
                                    selected = project.orientation == ori,
                                    onClick = { viewModel.updateActiveProject { it.copy(orientation = ori) } },
                                    label = { Text(ori.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }

                        Text("App Theme", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppThemeMode.entries.forEach { mode ->
                                ExpressiveFilterChip(
                                    selected = wvCfg.themeMode == mode,
                                    onClick = {
                                        viewModel.updateActiveProject {
                                            it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(themeMode = mode)))
                                        }
                                    },
                                    label = { Text(mode.label) },
                                )
                            }
                        }

                        Text("Loading Screen", style = MaterialTheme.typography.labelLarge)
                        val loadingScroll = rememberScrollState()
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalFadingEdges(loadingScroll).horizontalScroll(loadingScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LoadingScreenStyle.entries.forEach { style ->
                                ExpressiveFilterChip(
                                    selected = wvCfg.loadingScreen.style == style,
                                    onClick = {
                                        viewModel.updateActiveProject {
                                            it.copy(
                                                webViewConfigJson = viewModel.encodeWebViewConfig(
                                                    wvCfg.copy(loadingScreen = wvCfg.loadingScreen.copy(style = style))
                                                )
                                            )
                                        }
                                    },
                                    label = { Text(style.label) },
                                )
                            }
                        }
                        Text(
                            text = when (wvCfg.loadingScreen.style) {
                                LoadingScreenStyle.PROGRESS_BAR -> "Thin progress bar along the top edge while pages load."
                                LoadingScreenStyle.SPINNER_OVERLAY -> "Centered spinner card over the page until content paints."
                                LoadingScreenStyle.SKELETON_SHIMMER -> "Animated placeholder layout while pages load."
                                LoadingScreenStyle.CUSTOM_HTML -> "Render your own offline HTML markup while loading."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (wvCfg.loadingScreen.style == LoadingScreenStyle.SPINNER_OVERLAY) {
                            ExpressiveOutlinedTextField(
                                value = wvCfg.loadingScreen.title,
                                onValueChange = { t ->
                                    viewModel.updateActiveProject {
                                        it.copy(
                                            webViewConfigJson = viewModel.encodeWebViewConfig(
                                                wvCfg.copy(loadingScreen = wvCfg.loadingScreen.copy(title = t))
                                            )
                                        )
                                    }
                                },
                                label = { Text("Loading Message") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                        if (wvCfg.loadingScreen.style == LoadingScreenStyle.SPINNER_OVERLAY ||
                            wvCfg.loadingScreen.style == LoadingScreenStyle.SKELETON_SHIMMER
                        ) {
                            ColorSwatchRow("Loading Background", wvCfg.loadingScreen.backgroundColorHex) { hex ->
                                viewModel.updateActiveProject {
                                    it.copy(
                                        webViewConfigJson = viewModel.encodeWebViewConfig(
                                            wvCfg.copy(loadingScreen = wvCfg.loadingScreen.copy(backgroundColorHex = hex))
                                        )
                                    )
                                }
                            }
                            ColorSwatchRow("Loading Accent", wvCfg.loadingScreen.accentColorHex) { hex ->
                                viewModel.updateActiveProject {
                                    it.copy(
                                        webViewConfigJson = viewModel.encodeWebViewConfig(
                                            wvCfg.copy(loadingScreen = wvCfg.loadingScreen.copy(accentColorHex = hex))
                                        )
                                    )
                                }
                            }
                        }
                        if (wvCfg.loadingScreen.style == LoadingScreenStyle.CUSTOM_HTML) {
                            ExpressiveOutlinedTextField(
                                value = wvCfg.loadingScreen.customHtml,
                                onValueChange = { html ->
                                    viewModel.updateActiveProject {
                                        it.copy(
                                            webViewConfigJson = viewModel.encodeWebViewConfig(
                                                wvCfg.copy(loadingScreen = wvCfg.loadingScreen.copy(customHtml = html))
                                            )
                                        )
                                    }
                                },
                                label = { Text("Custom Loading HTML") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }

                        ToggleRow(
                            title = "Show Splash Screen",
                            subtitle = "Displays app icon on launch until content paints",
                            checked = project.showSplash,
                            onCheckedChange = { c -> viewModel.updateActiveProject { it.copy(showSplash = c) } },
                        )
                        if (project.showSplash) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Splash Duration: ${project.splashDurationMs} ms", style = MaterialTheme.typography.labelLarge)
                                ExpressiveSlider(
                                    value = project.splashDurationMs.toFloat(),
                                    onValueChange = { v -> viewModel.updateActiveProject { it.copy(splashDurationMs = v.toLong()) } },
                                    valueRange = 300f..2500f,
                                )
                            }
                        }
                        ToggleRow(
                            title = "Fullscreen Immersive Mode",
                            subtitle = "Hides system status and navigation bars",
                            checked = project.immersiveMode,
                            onCheckedChange = { c -> viewModel.updateActiveProject { it.copy(immersiveMode = c) } },
                        )
                    }
                }
            }

            2 -> {
                // Step 3: WebView, Link Routing & Native
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.w2a_webview_behavior), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ToggleRow(stringResource(R.string.w2a_js_enabled), stringResource(R.string.w2a_js_enabled_desc), wvCfg.jsEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(jsEnabled = c))) }
                        }
                        ToggleRow(stringResource(R.string.w2a_dom_storage), stringResource(R.string.w2a_dom_storage_desc), wvCfg.domStorageEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(domStorageEnabled = c))) }
                        }
                        ToggleRow(stringResource(R.string.w2a_cookies), stringResource(R.string.w2a_cookies_desc), wvCfg.cookiesEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(cookiesEnabled = c))) }
                        }
                        ToggleRow(stringResource(R.string.w2a_pull_to_refresh), stringResource(R.string.w2a_pull_to_refresh_desc), wvCfg.pullToRefresh) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(pullToRefresh = c))) }
                        }
                        ToggleRow(stringResource(R.string.w2a_loading_bar), stringResource(R.string.w2a_loading_bar_desc), wvCfg.showLoadingBar) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(showLoadingBar = c))) }
                        }
                        ToggleRow(stringResource(R.string.w2a_pinch_zoom), stringResource(R.string.w2a_pinch_zoom_desc), wvCfg.zoomEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(zoomEnabled = c))) }
                        }

                        Text("Offline Resource Caching", style = MaterialTheme.typography.labelLarge)
                        val cacheScroll = rememberScrollState()
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalFadingEdges(cacheScroll).horizontalScroll(cacheScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CachePolicy.entries.forEach { policy ->
                                ExpressiveFilterChip(
                                    selected = wvCfg.cachePolicy == policy,
                                    onClick = {
                                        viewModel.updateActiveProject {
                                            it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(cachePolicy = policy)))
                                        }
                                    },
                                    label = { Text(policy.label) },
                                )
                            }
                        }
                        ToggleRow("In-App Cache & Cookie Menu", "Show DEV button to clear cache & cookies inside app", wvCfg.enableInAppCacheMenu) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(enableInAppCacheMenu = c))) }
                        }
                        ToggleRow("In-App JS Console", "Capture console.log & allow JS eval inside app", wvCfg.enableJsConsole) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(enableJsConsole = c))) }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAdvancedWebView = !showAdvancedWebView }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Advanced (User-Agent, CSS/JS, Error HTML)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Icon(if (showAdvancedWebView) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
                        }

                        AnimatedVisibility(visible = showAdvancedWebView) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ExpressiveOutlinedTextField(
                                    value = wvCfg.customUserAgent,
                                    onValueChange = { ua -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(customUserAgent = ua))) } },
                                    label = { Text("Custom User-Agent (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                ExpressiveOutlinedTextField(
                                    value = wvCfg.injectedCss,
                                    onValueChange = { css -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(injectedCss = css))) } },
                                    label = { Text("Injected CSS (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                ExpressiveOutlinedTextField(
                                    value = wvCfg.injectedJs,
                                    onValueChange = { js -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(injectedJs = js))) } },
                                    label = { Text("Injected JavaScript (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                ExpressiveOutlinedTextField(
                                    value = wvCfg.offlineHtml,
                                    onValueChange = { html -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(offlineHtml = html))) } },
                                    label = { Text("Custom Offline HTML (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                ExpressiveOutlinedTextField(
                                    value = wvCfg.errorHtml,
                                    onValueChange = { html -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(errorHtml = html))) } },
                                    label = { Text("Custom Error HTML (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                            }
                        }
                    }
                }

                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    val linkScroll = rememberScrollState()
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Link Routing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalFadingEdges(linkScroll)
                                .horizontalScroll(linkScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                "SAME_HOST" to "Same Host",
                                "SUBDOMAINS" to "Subdomains",
                                "ALLOWLIST" to "Allowlist",
                                "ALL_IN_APP" to "All In-App",
                            ).forEach { (id, label) ->
                                ExpressiveFilterChip(
                                    selected = lrCfg.linkMode == id,
                                    onClick = { viewModel.updateActiveProject { it.copy(linkRulesJson = viewModel.encodeLinkRules(lrCfg.copy(linkMode = id))) } },
                                    label = { Text(label) },
                                )
                            }
                        }
                        if (lrCfg.linkMode == "SUBDOMAINS" || lrCfg.linkMode == "ALLOWLIST") {
                            ExpressiveOutlinedTextField(
                                value = lrCfg.allowedHosts.joinToString(", "),
                                onValueChange = { raw ->
                                    val hosts = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    viewModel.updateActiveProject { it.copy(linkRulesJson = viewModel.encodeLinkRules(lrCfg.copy(allowedHosts = hosts))) }
                                },
                                label = { Text("Additional In-App Domains (comma-separated)") },
                                placeholder = { Text("auth.example.com, cdn.example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                        ToggleRow("tel:, mailto: & Deep Links", "Open native dialer, email, or external apps", lrCfg.handleTelMailtoDeepLinks) { c ->
                            viewModel.updateActiveProject { it.copy(linkRulesJson = viewModel.encodeLinkRules(lrCfg.copy(handleTelMailtoDeepLinks = c))) }
                        }
                    }
                }

                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Native Features & Bridge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ToggleRow("File Uploads & Downloads", "Native file picker and DownloadManager", nfCfg.allowFileUploads) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(allowFileUploads = c, allowDownloads = c))) }
                        }
                        ToggleRow("Fullscreen Video", "Support HTML5 fullscreen video playback", nfCfg.allowFullscreenVideo) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(allowFullscreenVideo = c))) }
                        }
                        ToggleRow("Camera Access", "Prompted only when web page requests it", nfCfg.allowCamera) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(allowCamera = c))) }
                        }
                        ToggleRow("Microphone Access", "Prompted only when web page requests it", nfCfg.allowMicrophone) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(allowMicrophone = c))) }
                        }
                        ToggleRow("Location Access", "Prompted only when web page requests it", nfCfg.allowLocation) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(allowLocation = c))) }
                        }
                        ToggleRow("Notifications", "Local notification bridge & POST_NOTIFICATIONS", nfCfg.allowNotifications) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(allowNotifications = c))) }
                        }
                        ToggleRow("Origin-Isolated JS Bridge", "Uses WebMessageListener (main-frame & exact origins only)", nfCfg.jsBridgeEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(jsBridgeEnabled = c))) }
                        }
                        if (nfCfg.jsBridgeEnabled) {
                            ExpressiveOutlinedTextField(
                                value = nfCfg.bridgeAllowedOrigins.joinToString(", "),
                                onValueChange = { raw ->
                                    val origins = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() && it != "*" && !it.contains("*") }
                                    viewModel.updateActiveProject { it.copy(nativeFeaturesJson = viewModel.encodeNativeConfig(nfCfg.copy(bridgeAllowedOrigins = origins))) }
                                },
                                label = { Text("Allowed Origins (no * wildcards)") },
                                placeholder = { Text("https://example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                }
            }

            3 -> {
                // Step 4: Sign & Build
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.w2a_remote_control_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ToggleRow(
                            stringResource(R.string.w2a_remote_control_toggle),
                            stringResource(R.string.w2a_remote_control_desc),
                            project.remoteControlEnabled,
                        ) { c ->
                            viewModel.updateActiveProject {
                                it.copy(
                                    remoteControlEnabled = c,
                                    remoteJsInjectionEnabled = if (c) it.remoteJsInjectionEnabled else false,
                                )
                            }
                        }
                        if (project.remoteControlEnabled) {
                            ToggleRow(
                                stringResource(R.string.w2a_remote_js_toggle),
                                stringResource(R.string.w2a_remote_js_desc),
                                project.remoteJsInjectionEnabled,
                            ) { c ->
                                viewModel.updateActiveProject { it.copy(remoteJsInjectionEnabled = c) }
                            }
                        }
                    }
                }

                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.w2a_apk_signing), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveFilterChip(
                                selected = !useReleaseKey,
                                onClick = { useReleaseKey = false },
                                label = { Text(stringResource(R.string.w2a_debug_key)) },
                            )
                            ExpressiveFilterChip(
                                selected = useReleaseKey,
                                onClick = { useReleaseKey = true },
                                label = { Text(stringResource(R.string.w2a_release_key)) },
                            )
                        }

                        if (!useReleaseKey) {
                            val fp = remember { viewModel.getDebugCertFingerprint() }
                            Text(
                                text = "Auto-managed local debug key${if (fp.isNotBlank()) " · SHA-256: $fp" else ""}. Back it up so you can always update installed apps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = { debugExportSaver.launch("toolz-debug-keystore.p12") },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Backup .p12") }
                                ToolzOutlinedExpressiveButton(
                                    onClick = { debugImportPicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Restore .p12") }
                            }
                        } else {
                            if (hasReleaseKs) {
                                ExpressiveSurface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.w2a_release_ready),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                            onClick = {
                                                if (releasePassword.isBlank()) {
                                                    viewModel.buildApk(true, releasePassword, releaseAlias.ifBlank { null })
                                                } else {
                                                    releaseBackupSaver.launch("${project.packageId.substringAfterLast('.')}-release.p12")
                                                }
                                            },
                                        ) { Text(stringResource(R.string.w2a_backup)) }
                                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                                            onClick = {
                                                releasePassword = ""
                                                releaseAlias = ""
                                                viewModel.deleteReleaseKeystore()
                                            },
                                        ) { Text(stringResource(R.string.w2a_reset)) }
                                    }
                                }
                                ExpressiveOutlinedTextField(
                                    value = releasePassword,
                                    onValueChange = {
                                        releasePassword = it
                                        viewModel.sessionReleasePassword = it
                                    },
                                    label = { Text(stringResource(R.string.w2a_session_password)) },
                                    supportingText = if (releasePassword.isBlank()) {
                                        { Text(stringResource(R.string.w2a_session_password_hint)) }
                                    } else null,
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                ExpressiveOutlinedTextField(
                                    value = releaseAlias,
                                    onValueChange = {
                                        releaseAlias = it
                                        viewModel.sessionReleaseAlias = it
                                    },
                                    label = { Text(stringResource(R.string.w2a_key_alias_opt)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                            } else {
                                Text(
                                    text = "Generate a new on-device release signing key or import an existing .p12 / .bks keystore.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ToolzExpressiveButton(
                                        onClick = { showCreateReleaseDialog = true },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.AddCircleOutline, null)
                                        Text("Generate Key", modifier = Modifier.padding(start = 4.dp))
                                    }
                                    ToolzOutlinedExpressiveButton(
                                        onClick = { releaseImportPicker.launch(arrayOf("*/*")) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.Key, null)
                                        Text("Import .p12", modifier = Modifier.padding(start = 4.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                ExpressiveCard(
                    onClick = {},
                    enabled = false,
                    compactGlass = true,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = Color(0xFFF59E0B))
                        Text(
                            text = "On-device APKs are for direct sideloading and testing. Unregistered apps face Android Developer Verification checks in participating stores and on certified devices from 2027 (requiring registration or Android's advanced install flow). For Google Play publishing, export the Android Studio project and build a targetSdk 36 AAB.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                when (buildEvent) {
                    is ApkBuildEvent.Progress -> {
                        ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(buildEvent.stage.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                                    progress = { buildEvent.stage.progress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                )
                            }
                        }
                    }
                    is ApkBuildEvent.Completed -> {
                        ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF10B981))
                                    Text(
                                        "Built ${buildEvent.apkFile.name} (${buildEvent.sizeBytes / 1024} KB)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ToolzExpressiveButton(
                                        onClick = { viewModel.installApk(buildEvent.apkFile) },
                                        modifier = Modifier.weight(1f),
                                    ) { Text("Install APK") }
                                    if (privilegedReady) {
                                        ToolzOutlinedExpressiveButton(
                                            onClick = { viewModel.installApkPrivileged(buildEvent.apkFile) },
                                            modifier = Modifier.weight(1f),
                                        ) { Text("Silent Install") }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ToolzOutlinedExpressiveButton(
                                        onClick = { viewModel.shareApk(buildEvent.apkFile) },
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                                    }
                                    ToolzOutlinedExpressiveButton(
                                        onClick = { viewModel.copyApkPath(buildEvent.apkFile) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                                        Text("Path", modifier = Modifier.padding(start = 4.dp))
                                    }
                                    ToolzOutlinedExpressiveButton(
                                        onClick = { viewModel.openApkInFileManager(buildEvent.apkFile) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                                        Text("Files", modifier = Modifier.padding(start = 4.dp))
                                    }
                                }
                            }
                        }
                    }
                    is ApkBuildEvent.Failed -> {
                        Text(
                            text = "Build error: ${buildEvent.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    is ApkBuildEvent.Log, null -> Unit
                }

                if (buildLogs.isNotEmpty()) {
                    ExpressiveCard(onClick = { showBuildLogs = !showBuildLogs }, compactGlass = true) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Build Logs (${buildLogs.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ExpressiveIconButton(
                                        onClick = {
                                            val text = buildLogs.joinToString("\n") { "[${it.level}] [${it.stage}] ${it.message}" }
                                            clipboard.setText(AnnotatedString(text))
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, "Copy Build Logs", modifier = Modifier.size(16.dp))
                                    }
                                    Icon(
                                        if (showBuildLogs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                    )
                                }
                            }
                            AnimatedVisibility(visible = showBuildLogs) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    buildLogs.forEach { entry ->
                                        val tint = when (entry.level) {
                                            BuildLogLevel.ERROR -> MaterialTheme.colorScheme.error
                                            BuildLogLevel.WARN -> Color(0xFFD97706)
                                            BuildLogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Text(
                                            text = "[${entry.stage}] ${entry.message}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = tint,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val installedMatch = remember(detectedApps, project.packageId) {
                    detectedApps.firstOrNull { it.packageName == project.packageId }
                }
                if (installedMatch != null) {
                    ExpressiveCard(
                        onClick = {},
                        enabled = false,
                        compactGlass = true,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Installed: v${installedMatch.versionName} (code ${installedMatch.versionCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (project.versionCode <= installedMatch.versionCode) {
                                        "Bump version code above ${installedMatch.versionCode} to update cleanly."
                                    } else {
                                        "Ready to update to v${project.versionName} (code ${project.versionCode})."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (project.versionCode <= installedMatch.versionCode) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = {
                                        viewModel.updateActiveProject {
                                            it.copy(versionCode = installedMatch.versionCode.toInt() + 1)
                                        }
                                    },
                                ) { Text("Bump +1") }
                            }
                        }
                    }
                }

                ToolzExpressiveButton(
                    onClick = { viewModel.buildApk(useReleaseKey, releasePassword, releaseAlias.ifBlank { null }) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Build, null)
                    Text(
                        if (installedMatch != null) "Build & Update App" else "Build & Sign APK",
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                ToolzOutlinedExpressiveButton(
                    onClick = {
                        val safeName = project.appName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "webapp" }
                        studioZipSaver.launch("$safeName-android-studio.zip")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.FolderZip, null)
                    Text("Export Android Studio Project (.zip)", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        }
        }

        // Bottom step navigation footer for effortless progression
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step > 0) {
                ToolzOutlinedExpressiveButton(
                    onClick = { onStepChange(step - 1) },
                    modifier = Modifier.weight(1f),
                ) { Text("Back") }
            }
            if (step < stepTitles.lastIndex) {
                ToolzExpressiveButton(
                    onClick = { onStepChange(step + 1) },
                    modifier = Modifier.weight(1f),
                ) { Text("Next: ${stepTitles[step + 1]}") }
            }
        }

        Spacer(Modifier.height(48.dp))
    }

    if (showNewFileDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create Workspace File") },
            text = {
                ExpressiveOutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("Relative path (e.g. app.js, css/theme.css)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    viewModel.createWorkspaceFile(newFileName)
                    showNewFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") } },
        )
    }

    if (showResetDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset to Defaults") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose a default profile to reset customization & WebView settings:", style = MaterialTheme.typography.bodySmall)
                    WebAppPresetMode.entries.forEach { mode ->
                        ExpressiveFilterChip(
                            selected = selectedResetMode == mode,
                            onClick = { selectedResetMode = mode },
                            label = { Text(mode.title) },
                        )
                    }
                }
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    viewModel.applyPresetMode(selectedResetMode)
                    showResetDialog = false
                }) { Text("Reset") }
            },
            dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showResetDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCreateReleaseDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showCreateReleaseDialog = false; pendingCreateBackupUri = null },
            title = { Text("Generate Release Keystore (.p12)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpressiveOutlinedTextField(value = newKeyCn, onValueChange = { newKeyCn = it }, label = { Text("App / Author Name (CN)") }, singleLine = true)
                    ExpressiveOutlinedTextField(value = newKeyOrg, onValueChange = { newKeyOrg = it }, label = { Text("Organization (O)") }, singleLine = true)
                    ExpressiveOutlinedTextField(
                        value = newKeyPassword,
                        onValueChange = { newKeyPassword = it },
                        label = { Text("Password (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    viewModel.generateReleaseKeystore(newKeyCn, newKeyOrg, newKeyPassword, pendingCreateBackupUri)
                    releasePassword = newKeyPassword
                    releaseAlias = "release"
                    newKeyPassword = ""
                    showCreateReleaseDialog = false
                    pendingCreateBackupUri = null
                }) { Text("Generate") }
            },
            dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showCreateReleaseDialog = false; pendingCreateBackupUri = null }) { Text("Cancel") } },
        )
    }

    if (showDebugExportDialog && pendingExportUri != null) {
        PasswordPromptDialog(
            title = "Set Backup Password",
            subtitle = "Protect your exported debug .p12 keystore with a password (min 6 chars).",
            password = debugExportPassword,
            onPasswordChange = { debugExportPassword = it },
            onDismiss = { showDebugExportDialog = false; pendingExportUri = null },
            onConfirm = {
                viewModel.exportDebugKeystore(pendingExportUri!!, debugExportPassword)
                debugExportPassword = ""
                showDebugExportDialog = false
                pendingExportUri = null
            },
        )
    }

    if (showDebugImportDialog && pendingDebugImportUri != null) {
        PasswordPromptDialog(
            title = "Unlock Debug Keystore",
            subtitle = "Enter the password for the .p12 debug keystore.",
            password = debugImportPassword,
            onPasswordChange = { debugImportPassword = it },
            onDismiss = { showDebugImportDialog = false; pendingDebugImportUri = null },
            onConfirm = {
                viewModel.importDebugKeystore(pendingDebugImportUri!!, debugImportPassword)
                debugImportPassword = ""
                showDebugImportDialog = false
                pendingDebugImportUri = null
            },
        )
    }

    if (showReleaseImportDialog && pendingReleaseImportUri != null) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showReleaseImportDialog = false; pendingReleaseImportUri = null },
            title = { Text("Import Release Keystore (.p12)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The .p12 file will be encrypted with Android Keystore AES-GCM. Password is never persisted.")
                    ExpressiveOutlinedTextField(
                        value = releaseImportPassword,
                        onValueChange = { releaseImportPassword = it },
                        label = { Text("Keystore Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    ExpressiveOutlinedTextField(
                        value = releaseImportAlias,
                        onValueChange = { releaseImportAlias = it },
                        label = { Text("Key Alias (optional)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    viewModel.importReleaseKeystore(pendingReleaseImportUri!!, releaseImportPassword, releaseImportAlias.ifBlank { null })
                    releasePassword = releaseImportPassword
                    releaseAlias = releaseImportAlias
                    viewModel.sessionReleasePassword = releaseImportPassword
                    viewModel.sessionReleaseAlias = releaseImportAlias
                    releaseImportPassword = ""
                    releaseImportAlias = ""
                    showReleaseImportDialog = false
                    pendingReleaseImportUri = null
                }) { Text("Import") }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showReleaseImportDialog = false; pendingReleaseImportUri = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedHex: String,
    onSelect: (String) -> Unit,
) {
    var showHexDialog by remember { mutableStateOf(false) }
    var customHex by remember(selectedHex) { mutableStateOf(selectedHex) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val currentColor = runCatching { Color(android.graphics.Color.parseColor(selectedHex)) }
            .getOrElse { MaterialTheme.colorScheme.primary }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        customHex = selectedHex
                        showHexDialog = true
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(currentColor)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Text(
                    text = selectedHex.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        val swatchScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalFadingEdges(swatchScroll)
                .horizontalScroll(swatchScroll),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            COLOR_SWATCHES.forEach { hex ->
                val color = Color(android.graphics.Color.parseColor(hex))
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(hex) },
                )
            }
        }
    }

    if (showHexDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showHexDialog = false },
            title = { Text("Custom Hex Color") },
            text = {
                ExpressiveOutlinedTextField(
                    value = customHex,
                    onValueChange = { customHex = it },
                    label = { Text("#RRGGBB") },
                    singleLine = true,
                )
            },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    val normalized = if (customHex.startsWith("#")) customHex else "#$customHex"
                    if (runCatching { android.graphics.Color.parseColor(normalized) }.isSuccess) {
                        onSelect(normalized.uppercase())
                    }
                    showHexDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showHexDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PasswordPromptDialog(
    title: String,
    subtitle: String,
    password: String,
    onPasswordChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    com.frerox.toolz.ui.components.ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                ExpressiveOutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
            }
        },
        confirmButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onConfirm) { Text("Confirm") } },
        dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
