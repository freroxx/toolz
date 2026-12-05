/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp.components

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebViewBehaviorConfig
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import kotlinx.serialization.json.Json
import java.io.File

@Composable
fun LiveDevicePreview(
    project: WebAppProjectEntity,
    workspaceDir: File? = null,
    modifier: Modifier = Modifier,
) {
    var showFullscreenWeb by remember { mutableStateOf(false) }
    var splashReplayNonce by remember { mutableIntStateOf(0) }
    val splashScale = remember { Animatable(1f) }

    LaunchedEffect(splashReplayNonce) {
        if (splashReplayNonce > 0) {
            splashScale.snapTo(0.78f)
            splashScale.animateTo(1f, animationSpec = tween(360))
        }
    }

    val primaryColor = remember(project.primaryColorHex) { parseComposeColor(project.primaryColorHex, Color(0xFF2563EB)) }
    val statusColor = remember(project.statusBarColorHex) { parseComposeColor(project.statusBarColorHex, primaryColor) }
    val navColor = remember(project.navBarColorHex) { parseComposeColor(project.navBarColorHex, Color.White) }
    val splashColor = remember(project.splashColorHex) { parseComposeColor(project.splashColorHex, Color.White) }
    val iconBg = remember(project.iconBgColorHex) { parseComposeColor(project.iconBgColorHex, primaryColor) }

    val wvCfg = remember(project.webViewConfigJson) {
        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }
    }
    val iconBitmap = remember(project.iconPath) {
        if (project.iconPath.isNotBlank() && File(project.iconPath).exists()) {
            BitmapFactory.decodeFile(project.iconPath)?.asImageBitmap()
        } else null
    }

    ExpressiveCard(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.appName.ifBlank { "Untitled App" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${project.packageId} · v${project.versionName} (${project.versionCode})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (project.showSplash) {
                        IconButton(
                            onClick = { splashReplayNonce++ },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Replay Splash",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    ExpressiveFilterChip(
                        selected = showFullscreenWeb,
                        onClick = { showFullscreenWeb = true },
                        label = { Text("Live Preview") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }

            // Compact Phone Shell Frame
            val isLandscape = project.orientation == "LANDSCAPE"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 150.dp else 188.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                    .background(splashColor),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!project.immersiveMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .background(statusColor)
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val barInk = if (project.lightStatusBar) Color(0xFF0F172A) else Color.White
                            Text("9:41", style = MaterialTheme.typography.labelSmall, color = barInk)
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(barInk.copy(alpha = 0.85f)),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(splashColor)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .graphicsLayer {
                                    scaleX = splashScale.value
                                    scaleY = splashScale.value
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(iconBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (iconBitmap != null) {
                                val padDp = (56 * (wvCfg.iconPaddingPct.coerceIn(0, 35) / 100f)).dp
                                Image(
                                    bitmap = iconBitmap,
                                    contentDescription = null,
                                    contentScale = if (wvCfg.iconFitCenter) ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(padDp)
                                        .graphicsLayer {
                                            rotationZ = wvCfg.iconRotationDeg.toFloat()
                                            scaleX = if (wvCfg.iconFlipH) -1f else 1f
                                        },
                                )
                            } else {
                                Text(
                                    text = project.appName.trim().firstOrNull()?.uppercase() ?: "W",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Language,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (project.sourceMode == "URL") {
                                    project.sourceUrl.removePrefix("https://").removePrefix("http://").ifBlank { "example.com" }
                                } else {
                                    "Offline bundle · ${project.entryFile}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!project.immersiveMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .background(navColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF94A3B8)),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullscreenWeb) {
        FullscreenLivePreviewDialog(
            project = project,
            workspaceDir = workspaceDir,
            statusColor = statusColor,
            navColor = navColor,
            onDismiss = { showFullscreenWeb = false },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FullscreenLivePreviewDialog(
    project: WebAppProjectEntity,
    workspaceDir: File?,
    statusColor: Color = parseComposeColor(project.statusBarColorHex, Color(0xFF2563EB)),
    navColor: Color = parseComposeColor(project.navBarColorHex, Color.White),
    onDismiss: () -> Unit,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(project.sourceUrl) }
    var desktopMode by remember { mutableStateOf(false) }
    var showConsole by remember { mutableStateOf(false) }
    var consoleFilter by remember { mutableStateOf("ALL") }
    var jsEvalInput by remember { mutableStateOf("") }
    val consoleLogs = remember { mutableStateListOf<Pair<String, String>>() } // (level, text)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(statusColor)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val barInk = if (project.lightStatusBar) Color(0xFF0F172A) else Color.White
                    IconButton(onClick = { webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = barInk)
                    }
                    IconButton(onClick = { webViewRef?.goForward() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward", tint = barInk)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = project.appName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = barInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentUrl.ifBlank { "Offline preview" },
                            style = MaterialTheme.typography.labelSmall,
                            color = barInk.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { showConsole = !showConsole }) {
                        Icon(
                            Icons.Rounded.Terminal,
                            contentDescription = "JS Console",
                            tint = if (showConsole) Color(0xFF38BDF8) else barInk,
                        )
                    }
                    IconButton(onClick = {
                        desktopMode = !desktopMode
                        webViewRef?.apply {
                            settings.userAgentString = if (desktopMode) {
                                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36"
                            } else null
                            settings.useWideViewPort = desktopMode
                            settings.loadWithOverviewMode = desktopMode
                            reload()
                        }
                    }) {
                        Icon(
                            if (desktopMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopWindows,
                            "Toggle Viewport",
                            tint = barInk,
                        )
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, "Reload", tint = barInk)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = barInk)
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val canLoadUrl = project.sourceMode == "URL" &&
                        (project.sourceUrl.startsWith("https://") ||
                            (project.allowHttp && project.sourceUrl.startsWith("http://")))
                    val canLoadOffline = project.sourceMode != "URL" &&
                        workspaceDir != null &&
                        workspaceDir.exists() &&
                        File(workspaceDir, project.entryFile.trimStart('/')).isFile

                    if (canLoadUrl || canLoadOffline) {
                        val targetUrl = if (canLoadUrl) {
                            project.sourceUrl
                        } else {
                            "https://appassets.androidplatform.net/assets/www/${project.entryFile.trimStart('/')}"
                        }
                        AndroidView(
                            factory = { ctx ->
                                val loader = if (canLoadOffline && workspaceDir != null) {
                                    WebViewAssetLoader.Builder()
                                        .addPathHandler(
                                            "/assets/www/",
                                            WebViewAssetLoader.InternalStoragePathHandler(ctx, workspaceDir),
                                        )
                                        .build()
                                } else null

                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldInterceptRequest(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): WebResourceResponse? {
                                            val u = request?.url ?: return null
                                            return if (u.host == "appassets.androidplatform.net" && loader != null) {
                                                loader.shouldInterceptRequest(u)
                                            } else null
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            currentUrl = url.orEmpty()
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            progress = newProgress
                                        }

                                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                            if (consoleMessage != null) {
                                                val lvl = when (consoleMessage.messageLevel()) {
                                                    ConsoleMessage.MessageLevel.ERROR -> "ERROR"
                                                    ConsoleMessage.MessageLevel.WARNING -> "WARN"
                                                    else -> "LOG"
                                                }
                                                if (consoleLogs.size >= 250) consoleLogs.removeAt(0)
                                                consoleLogs.add(lvl to "${consoleMessage.message()} (L${consoleMessage.lineNumber()})")
                                            }
                                            return super.onConsoleMessage(consoleMessage)
                                        }
                                    }
                                    loadUrl(targetUrl)
                                    webViewRef = this
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = if (project.sourceMode == "URL") {
                                    "Enter a valid https:// URL to preview it live."
                                } else {
                                    "Pick a framework starter or import an HTML/ZIP bundle to preview it live."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (showConsole) {
                    Surface(
                        color = Color(0xFF0F172A),
                        contentColor = Color(0xFFE2E8F0),
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "JS Console",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                )
                                listOf("ALL", "LOG", "WARN", "ERROR").forEach { lvl ->
                                    FilterChip(
                                        selected = consoleFilter == lvl,
                                        onClick = { consoleFilter = lvl },
                                        label = { Text(lvl, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = { consoleLogs.clear() },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteSweep, "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                }
                            }
                            val visibleLogs = consoleLogs.filter { consoleFilter == "ALL" || it.first == consoleFilter }
                            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                items(visibleLogs) { (lvl, msg) ->
                                    val c = when (lvl) {
                                        "ERROR" -> Color(0xFFFCA5A5)
                                        "WARN" -> Color(0xFFFDE047)
                                        else -> Color(0xFFCBD5E1)
                                    }
                                    Text(
                                        text = "[$lvl] $msg",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = c,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OutlinedTextField(
                                    value = jsEvalInput,
                                    onValueChange = { jsEvalInput = it },
                                    placeholder = { Text("Run JS expression...", style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = {
                                    val code = jsEvalInput.trim()
                                    if (code.isNotEmpty()) {
                                        consoleLogs.add("LOG" to "> $code")
                                        webViewRef?.evaluateJavascript(code) { res ->
                                            consoleLogs.add("LOG" to "< ${res ?: "undefined"}")
                                        }
                                        jsEvalInput = ""
                                    }
                                }) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, "Eval JS", tint = Color(0xFF38BDF8))
                                }
                            }
                        }
                    }
                }

                if (!project.immersiveMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                            .background(navColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF94A3B8)),
                        )
                    }
                }
            }
        }
    }
}

private fun parseComposeColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
