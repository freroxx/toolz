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
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import com.frerox.toolz.data.webtoapp.AppThemeMode
import com.frerox.toolz.data.webtoapp.LinkRulesConfig
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebViewBehaviorConfig
import com.frerox.toolz.ui.components.ExpressiveCard
import kotlinx.serialization.json.Json
import org.json.JSONObject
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
    val splashAlpha = remember { Animatable(1f) }

    LaunchedEffect(splashReplayNonce) {
        if (splashReplayNonce > 0) {
            splashScale.snapTo(0.84f)
            splashAlpha.snapTo(0.45f)
            splashAlpha.animateTo(1f, animationSpec = tween(220))
            splashScale.animateTo(1f, animationSpec = tween(300, easing = FastOutSlowInEasing))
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

    val splashInk = if (splashColor.luminance() > 0.45f) Color(0xFF0F172A) else Color.White
    val navInk = if (navColor.luminance() > 0.45f) Color(0xFF64748B) else Color(0xFFCBD5E1)
    val isLandscape = project.orientation == "LANDSCAPE"

    ExpressiveCard(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Identity + Action Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIconBadge(
                    appName = project.appName,
                    iconBitmap = iconBitmap,
                    iconBg = iconBg,
                    wvCfg = wvCfg,
                    size = 44.dp,
                    cornerRadius = 14.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.appName.ifBlank { "Untitled App" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${project.packageId} · v${project.versionName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (project.showSplash) {
                    FilledTonalIconButton(
                        onClick = { splashReplayNonce++ },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Replay Splash",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                FilledTonalButton(
                    onClick = { showFullscreenWeb = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        Icons.Rounded.OpenInFull,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Preview", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Interactive Device Frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 156.dp else 196.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(22.dp),
                    )
                    .background(splashColor)
                    .clickable { showFullscreenWeb = true },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!project.immersiveMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .background(statusColor)
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val barInk = if (project.lightStatusBar) Color(0xFF0F172A) else Color.White
                            Text(
                                "9:41",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = barInk,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(barInk.copy(alpha = 0.85f)),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(12.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(barInk.copy(alpha = 0.85f)),
                                )
                            }
                        }
                    }

                    // Simulated Splash / Viewport Body
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(splashColor)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer {
                                    scaleX = splashScale.value
                                    scaleY = splashScale.value
                                    alpha = splashAlpha.value
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppIconBadge(
                                appName = project.appName,
                                iconBitmap = iconBitmap,
                                iconBg = iconBg,
                                wvCfg = wvCfg,
                                size = 54.dp,
                                cornerRadius = 16.dp,
                            )
                            if (project.showSplash) {
                                Text(
                                    text = project.appName.ifBlank { "Untitled App" },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = splashInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(primaryColor),
                                )
                            }
                        }

                        // Compact source + display summary strip
                        Surface(
                            color = splashInk.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.BottomCenter),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                val sourceSummary = if (project.sourceMode == "URL") {
                                    project.sourceUrl.removePrefix("https://").removePrefix("http://").ifBlank { "No URL set" }
                                } else {
                                    project.entryFile.ifBlank { "index.html" }
                                }
                                Text(
                                    text = "$sourceSummary · ${wvCfg.themeMode.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = splashInk.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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
                                    .width(52.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(navInk),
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

@Composable
private fun AppIconBadge(
    appName: String,
    iconBitmap: ImageBitmap?,
    iconBg: Color,
    wvCfg: WebViewBehaviorConfig,
    size: Dp,
    cornerRadius: Dp,
) {
    val bgInk = if (iconBg.luminance() > 0.45f) Color(0xFF0F172A) else Color.White
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(iconBg),
        contentAlignment = Alignment.Center,
    ) {
        if (iconBitmap != null) {
            val padDp = (size.value * (wvCfg.iconPaddingPct.coerceIn(0, 35) / 100f)).dp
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
                text = appName.trim().firstOrNull()?.uppercase() ?: "W",
                style = if (size >= 50.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = bgInk,
            )
        }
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
    val wvCfg = remember(project.webViewConfigJson) {
        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }
    }
    val linkRules = remember(project.linkRulesJson) {
        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<LinkRulesConfig>(project.linkRulesJson) }
            .getOrElse { LinkRulesConfig() }
    }
    val isSystemDark = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(project.sourceUrl) }
    var showConsole by remember { mutableStateOf(false) }
    var consoleFilter by remember { mutableStateOf("ALL") }
    var jsEvalInput by remember { mutableStateOf("") }
    val consoleLogs = remember { mutableStateListOf<Pair<String, String>>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler(enabled = true) {
            when {
                showConsole -> showConsole = false
                webViewRef?.canGoBack() == true -> webViewRef?.goBack()
                else -> onDismiss()
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Toolbar
                val barInk = if (project.lightStatusBar) Color(0xFF0F172A) else Color.White
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(statusColor)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = barInk)
                    }
                    IconButton(onClick = { webViewRef?.goForward() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward", tint = barInk)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = project.appName.ifBlank { "Preview" },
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
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, "Reload", tint = barInk)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = barInk)
                    }
                }

                if (wvCfg.showLoadingBar && progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = parseComposeColor(project.primaryColorHex, MaterialTheme.colorScheme.primary),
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

                        key(project.sourceMode, targetUrl) {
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

                                    val wv = WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        applyPreviewSettings(this, wvCfg, project.allowHttp, isSystemDark)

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

                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): Boolean {
                                                val uri = request?.url ?: return false
                                                val scheme = uri.scheme?.lowercase() ?: return false
                                                if (scheme == "http" && !project.allowHttp) {
                                                    val httpsUri = uri.buildUpon().scheme("https").build()
                                                    view?.loadUrl(httpsUri.toString())
                                                    return true
                                                }
                                                if (scheme != "http" && scheme != "https") return true
                                                val host = uri.host?.lowercase() ?: return false
                                                if (host == "appassets.androidplatform.net") return false
                                                if (linkRules.linkMode == "ALL_IN_APP") return false
                                                val initialHost = runCatching { android.net.Uri.parse(project.sourceUrl).host?.lowercase() }.getOrNull()
                                                if (linkRules.linkMode == "ALLOWLIST") {
                                                    val allowed = linkRules.allowedHosts
                                                        .map { it.trim().lowercase() }.filter { it.isNotBlank() }
                                                    if (allowed.any { host == it || host.endsWith(".$it") }) return false
                                                }
                                                if (initialHost != null && (host == initialHost || host.endsWith(".$initialHost"))) {
                                                    return false
                                                }
                                                return false
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                currentUrl = url.orEmpty()
                                                if (wvCfg.injectedCss.isNotBlank()) {
                                                    val escaped = JSONObject.quote(wvCfg.injectedCss)
                                                    view?.evaluateJavascript(
                                                        "(function(){var s=document.createElement('style');s.textContent=$escaped;document.head.appendChild(s);})();",
                                                        null,
                                                    )
                                                }
                                                if (wvCfg.jsEnabled && wvCfg.injectedJs.isNotBlank()) {
                                                    view?.evaluateJavascript(wvCfg.injectedJs, null)
                                                }
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?,
                                            ) {
                                                if (request?.isForMainFrame != true) return
                                                val customHtml = wvCfg.errorHtml.ifBlank { wvCfg.offlineHtml }
                                                if (customHtml.isNotBlank()) {
                                                    view?.loadDataWithBaseURL(null, customHtml, "text/html", "UTF-8", null)
                                                }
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
                                    wv
                                },
                                update = { wv ->
                                    applyPreviewSettings(wv, wvCfg, project.allowHttp, isSystemDark)
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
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

                AnimatedVisibility(
                    visible = showConsole,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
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
                                        fontFamily = FontFamily.Monospace,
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
                    val navInk = if (navColor.luminance() > 0.45f) Color(0xFF64748B) else Color(0xFFCBD5E1)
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
                                .background(navInk),
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun applyPreviewSettings(
    webView: WebView,
    wvCfg: WebViewBehaviorConfig,
    allowHttp: Boolean,
    isSystemDark: Boolean,
) {
    webView.settings.apply {
        javaScriptEnabled = wvCfg.jsEnabled
        domStorageEnabled = wvCfg.domStorageEnabled
        databaseEnabled = wvCfg.domStorageEnabled
        setSupportZoom(wvCfg.zoomEnabled)
        builtInZoomControls = wvCfg.zoomEnabled
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        mixedContentMode = if (allowHttp) {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        } else {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        userAgentString = wvCfg.customUserAgent.ifBlank { null }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        val isDark = when (wvCfg.themeMode) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> isSystemDark
        }
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, isDark)
    }
    val cm = CookieManager.getInstance()
    cm.setAcceptCookie(wvCfg.cookiesEnabled)
    cm.setAcceptThirdPartyCookies(webView, wvCfg.cookiesEnabled)
}

private fun parseComposeColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
