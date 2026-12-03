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
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.frerox.toolz.data.webtoapp.WebAppPresetMode
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.build.ApkBuildEvent
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveSlider
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.screens.webtoapp.WebToAppViewModel
import java.io.File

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
    modifier: Modifier = Modifier,
) {
    var step by remember { mutableIntStateOf(0) }
    val stepTitles = listOf("Source", "Identity", "WebView", "Build")

    var useReleaseKey by remember { mutableStateOf(false) }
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

    val bundlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importLocalBundle(it) }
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
    val releaseCreateSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        pendingCreateBackupUri = uri
        showCreateReleaseDialog = true
    }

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
        LiveDevicePreview(project = project)

        // Step selector chips + Reset button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stepTitles.forEachIndexed { idx, label ->
                    ExpressiveFilterChip(
                        selected = step == idx,
                        onClick = { step = idx },
                        label = { Text("${idx + 1}. $label") },
                    )
                }
            }
            IconButton(onClick = { showResetDialog = true }) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset to Defaults")
            }
        }

        when (step) {
            0 -> {
                // Step 1: Source & Mode
                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Default Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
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

                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Input Source", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveFilterChip(
                                selected = project.sourceMode == "URL",
                                onClick = { viewModel.updateActiveProject { it.copy(sourceMode = "URL") } },
                                label = { Text("Live URL") },
                            )
                            ExpressiveFilterChip(
                                selected = project.sourceMode != "URL",
                                onClick = { viewModel.updateActiveProject { it.copy(sourceMode = "HTML_ZIP") } },
                                label = { Text("Local HTML / ZIP") },
                            )
                        }

                        if (project.sourceMode == "URL") {
                            OutlinedTextField(
                                value = project.sourceUrl,
                                onValueChange = { url -> viewModel.updateActiveProject { it.copy(sourceUrl = url) } },
                                label = { Text("Website URL (https://)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            )
                            ToolzOutlinedExpressiveButton(
                                onClick = { viewModel.fetchUrlMetadata(project.sourceUrl) },
                                enabled = !isFetchingMeta && project.sourceUrl.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isFetchingMeta) "Fetching title…" else "Auto-fill App Name from URL")
                            }
                            ToggleRow(
                                title = "Allow cleartext HTTP",
                                subtitle = "Off by default. HTTPS is strongly recommended.",
                                checked = project.allowHttp,
                                onCheckedChange = { c -> viewModel.updateActiveProject { it.copy(allowHttp = c) } },
                            )
                        } else {
                            ToolzExpressiveButton(
                                onClick = { bundlePicker.launch(arrayOf("text/html", "application/zip", "*/*")) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.UploadFile, null)
                                Text("Pick HTML or ZIP Bundle", modifier = Modifier.padding(start = 8.dp))
                            }
                            if (project.localBundlePath.isNotBlank()) {
                                Text(
                                    text = "Bundled: ${File(project.localBundlePath).name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            OutlinedTextField(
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
                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("App Identity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = project.appName,
                            onValueChange = { name -> viewModel.updateActiveProject { it.copy(appName = name) } },
                            label = { Text("App Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        )
                        val pkgValid = PackageIdValidator.isValid(project.packageId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = project.packageId,
                                onValueChange = { pkg -> viewModel.updateActiveProject { it.copy(packageId = pkg) } },
                                label = { Text("Package ID (e.g. com.example.app)") },
                                isError = !pkgValid,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            ToolzOutlinedExpressiveButton(
                                onClick = {
                                    viewModel.updateActiveProject {
                                        it.copy(packageId = PackageIdValidator.deriveFromAppName(it.appName))
                                    }
                                },
                            ) {
                                Text("Auto")
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = project.versionName,
                                onValueChange = { vn -> viewModel.updateActiveProject { it.copy(versionName = vn) } },
                                label = { Text("Version") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            OutlinedTextField(
                                value = project.versionCode.toString(),
                                onValueChange = { vc ->
                                    val num = vc.filter { it.isDigit() }.toIntOrNull() ?: 1
                                    viewModel.updateActiveProject { it.copy(versionCode = num) }
                                },
                                label = { Text("Code") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            ToolzOutlinedExpressiveButton(
                                onClick = { viewModel.updateActiveProject { it.copy(versionCode = it.versionCode + 1) } },
                            ) {
                                Text("+1")
                            }
                        }
                    }
                }

                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Icon, Colors & Display", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolzOutlinedExpressiveButton(
                                onClick = { iconPicker.launch("image/*") },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Image, null)
                                Text("Pick Icon", modifier = Modifier.padding(start = 6.dp))
                            }
                            if (project.iconPath.isNotBlank()) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = { viewModel.updateActiveProject { it.copy(iconPath = "") } },
                                ) {
                                    Text("Use Monogram")
                                }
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
                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("WebView Behavior", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ToggleRow("JavaScript", "Required for most modern web apps", wvCfg.jsEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(jsEnabled = c))) }
                        }
                        ToggleRow("DOM Storage & Cookies", "Persist login sessions and local storage", wvCfg.domStorageEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(domStorageEnabled = c, cookiesEnabled = c))) }
                        }
                        ToggleRow("Pull to Refresh", "Swipe down to reload page", wvCfg.pullToRefresh) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(pullToRefresh = c))) }
                        }
                        ToggleRow("Loading Progress Bar", "Show top progress bar while loading", wvCfg.showLoadingBar) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(showLoadingBar = c))) }
                        }
                        ToggleRow("Pinch Zoom", "Allow zoom gestures", wvCfg.zoomEnabled) { c ->
                            viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(zoomEnabled = c))) }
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
                                OutlinedTextField(
                                    value = wvCfg.customUserAgent,
                                    onValueChange = { ua -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(customUserAgent = ua))) } },
                                    label = { Text("Custom User-Agent (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                OutlinedTextField(
                                    value = wvCfg.injectedCss,
                                    onValueChange = { css -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(injectedCss = css))) } },
                                    label = { Text("Injected CSS (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                OutlinedTextField(
                                    value = wvCfg.injectedJs,
                                    onValueChange = { js -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(injectedJs = js))) } },
                                    label = { Text("Injected JavaScript (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                OutlinedTextField(
                                    value = wvCfg.offlineHtml,
                                    onValueChange = { html -> viewModel.updateActiveProject { it.copy(webViewConfigJson = viewModel.encodeWebViewConfig(wvCfg.copy(offlineHtml = html))) } },
                                    label = { Text("Custom Offline HTML (optional)") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                OutlinedTextField(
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

                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Link Routing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                            OutlinedTextField(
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

                ExpressiveCard(onClick = {}, compactGlass = true) {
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
                            OutlinedTextField(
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
                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Remote Control (Optional)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ToggleRow(
                            "Enable Toolz Remote Control",
                            "Off by default. API 28+ certificate-pinned + in-app pairing prompt.",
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
                                "Allow Live JS / CSS Injection",
                                "Separate opt-in. Can read logged-in page content.",
                                project.remoteJsInjectionEnabled,
                            ) { c ->
                                viewModel.updateActiveProject { it.copy(remoteJsInjectionEnabled = c) }
                            }
                        }
                    }
                }

                ExpressiveCard(onClick = {}, compactGlass = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("APK Signing (.p12 / PKCS#12)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveFilterChip(
                                selected = !useReleaseKey,
                                onClick = { useReleaseKey = false },
                                label = { Text("Debug Key") },
                            )
                            ExpressiveFilterChip(
                                selected = useReleaseKey,
                                onClick = { useReleaseKey = true },
                                label = { Text("Release .p12") },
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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ToolzOutlinedExpressiveButton(
                                    onClick = { releaseCreateSaver.launch("${project.packageId.substringAfterLast('.')}-release.p12") },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.AddCircleOutline, null)
                                    Text("Generate .p12", modifier = Modifier.padding(start = 4.dp))
                                }
                                ToolzOutlinedExpressiveButton(
                                    onClick = { releaseImportPicker.launch(arrayOf("*/*")) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Key, null)
                                    Text("Import .p12", modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                            if (viewModel.hasReleaseKeystore()) {
                                OutlinedTextField(
                                    value = releasePassword,
                                    onValueChange = {
                                        releasePassword = it
                                        viewModel.sessionReleasePassword = it
                                    },
                                    label = { Text("Session Keystore Password") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                OutlinedTextField(
                                    value = releaseAlias,
                                    onValueChange = {
                                        releaseAlias = it
                                        viewModel.sessionReleaseAlias = it
                                    },
                                    label = { Text("Key Alias (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                )
                            }
                        }
                    }
                }

                ExpressiveCard(
                    onClick = {},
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
                        ExpressiveCard(onClick = {}, compactGlass = true) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(buildEvent.stage.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                LinearProgressIndicator(
                                    progress = { buildEvent.stage.progress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                )
                            }
                        }
                    }
                    is ApkBuildEvent.Completed -> {
                        ExpressiveCard(onClick = {}, compactGlass = true) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF10B981))
                                    Text(
                                        "Built ${buildEvent.apkFile.name} (${buildEvent.sizeBytes / 1024} KB)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                ToolzExpressiveButton(
                                    onClick = { viewModel.installApk(buildEvent.apkFile) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Install APK") }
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
                    null -> Unit
                }

                ToolzExpressiveButton(
                    onClick = { viewModel.buildApk(useReleaseKey, releasePassword, releaseAlias.ifBlank { null }) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Build, null)
                    Text("Build & Sign APK", modifier = Modifier.padding(start = 8.dp))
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

        // Bottom step navigation footer for effortless progression
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step > 0) {
                ToolzOutlinedExpressiveButton(
                    onClick = { step-- },
                    modifier = Modifier.weight(1f),
                ) { Text("Back") }
            }
            if (step < stepTitles.lastIndex) {
                ToolzExpressiveButton(
                    onClick = { step++ },
                    modifier = Modifier.weight(1f),
                ) { Text("Next: ${stepTitles[step + 1]}") }
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    if (showResetDialog) {
        AlertDialog(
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
                TextButton(onClick = {
                    viewModel.applyPresetMode(selectedResetMode)
                    showResetDialog = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCreateReleaseDialog) {
        AlertDialog(
            onDismissRequest = { showCreateReleaseDialog = false; pendingCreateBackupUri = null },
            title = { Text("Generate Release Keystore (.p12)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newKeyCn, onValueChange = { newKeyCn = it }, label = { Text("App / Author Name (CN)") }, singleLine = true)
                    OutlinedTextField(value = newKeyOrg, onValueChange = { newKeyOrg = it }, label = { Text("Organization (O)") }, singleLine = true)
                    OutlinedTextField(
                        value = newKeyPassword,
                        onValueChange = { newKeyPassword = it },
                        label = { Text("Password (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.generateReleaseKeystore(newKeyCn, newKeyOrg, newKeyPassword, pendingCreateBackupUri)
                    releasePassword = newKeyPassword
                    releaseAlias = "release"
                    newKeyPassword = ""
                    showCreateReleaseDialog = false
                    pendingCreateBackupUri = null
                }) { Text("Generate") }
            },
            dismissButton = { TextButton(onClick = { showCreateReleaseDialog = false; pendingCreateBackupUri = null }) { Text("Cancel") } },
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
        AlertDialog(
            onDismissRequest = { showReleaseImportDialog = false; pendingReleaseImportUri = null },
            title = { Text("Import Release Keystore (.p12)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("The .p12 file will be encrypted with Android Keystore AES-GCM. Password is never persisted.")
                    OutlinedTextField(
                        value = releaseImportPassword,
                        onValueChange = { releaseImportPassword = it },
                        label = { Text("Keystore Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = releaseImportAlias,
                        onValueChange = { releaseImportAlias = it },
                        label = { Text("Key Alias (optional)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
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
                TextButton(onClick = { showReleaseImportDialog = false; pendingReleaseImportUri = null }) { Text("Cancel") }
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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = "${selectedHex.uppercase()} (Edit)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    customHex = selectedHex
                    showHexDialog = true
                },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            COLOR_SWATCHES.forEach { hex ->
                val color = Color(android.graphics.Color.parseColor(hex))
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(30.dp)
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
        AlertDialog(
            onDismissRequest = { showHexDialog = false },
            title = { Text("Custom Hex Color") },
            text = {
                OutlinedTextField(
                    value = customHex,
                    onValueChange = { customHex = it },
                    label = { Text("#RRGGBB") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val normalized = if (customHex.startsWith("#")) customHex else "#$customHex"
                    if (runCatching { android.graphics.Color.parseColor(normalized) }.isSuccess) {
                        onSelect(normalized.uppercase())
                    }
                    showHexDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showHexDialog = false }) { Text("Cancel") } },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
