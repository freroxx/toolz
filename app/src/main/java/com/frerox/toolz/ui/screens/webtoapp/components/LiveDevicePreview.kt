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
import android.content.Intent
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import com.frerox.toolz.R
import com.frerox.toolz.data.webtoapp.AppThemeMode
import com.frerox.toolz.data.webtoapp.CachePolicy
import com.frerox.toolz.data.webtoapp.LinkRulesConfig
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebViewBehaviorConfig
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

private val previewJson = Json { ignoreUnknownKeys = true }

@Composable
fun LiveDevicePreview(
    project: WebAppProjectEntity,
    workspaceDir: File? = null,
    modifier: Modifier = Modifier,
) {
    var showFullscreenWeb by remember { mutableStateOf(false) }
    var splashReplayNonce by remember { mutableIntStateOf(0) }
    val iconScale = remember { Animatable(1f) }

    LaunchedEffect(splashReplayNonce) {
        if (splashReplayNonce > 0) {
            iconScale.snapTo(0.82f)
            iconScale.animateTo(1f, animationSpec = tween(280, easing = FastOutSlowInEasing))
        }
    }

    val primaryColor = remember(project.primaryColorHex) { parseComposeColor(project.primaryColorHex, Color(0xFF2563EB)) }
    val statusColor = remember(project.statusBarColorHex) { parseComposeColor(project.statusBarColorHex, primaryColor) }
    val navColor = remember(project.navBarColorHex) { parseComposeColor(project.navBarColorHex, Color.White) }
    val splashColor = remember(project.splashColorHex) { parseComposeColor(project.splashColorHex, Color.White) }
    val iconBg = remember(project.iconBgColorHex) { parseComposeColor(project.iconBgColorHex, primaryColor) }

    val wvCfg = remember(project.webViewConfigJson) {
        runCatching { previewJson.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }
    }
    val iconBitmap = remember(project.iconPath) {
        if (project.iconPath.isNotBlank() && File(project.iconPath).exists()) {
            BitmapFactory.decodeFile(project.iconPath)?.asImageBitmap()
        } else null
    }

    val sourceSummary = if (project.sourceMode == "URL") {
        project.sourceUrl.removePrefix("https://").removePrefix("http://").ifBlank { "No URL set" }
    } else {
        project.entryFile.ifBlank { "index.html" }
    }

    ExpressiveSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = iconScale.value
                            scaleY = iconScale.value
                        }
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            if (project.showSplash) splashReplayNonce++ else showFullscreenWeb = true
                        },
                ) {
                    AppIconBadge(
                        appName = project.appName,
                        iconBitmap = iconBitmap,
                        iconBg = iconBg,
                        wvCfg = wvCfg,
                        size = 56.dp,
                        cornerRadius = 18.dp,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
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
                    Text(
                        text = sourceSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                    onClick = { showFullscreenWeb = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.w2a_preview), style = MaterialTheme.typography.labelLarge)
                }
            }

            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(primaryColor, statusColor, navColor, splashColor).forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    val orientationLabel = project.orientation.lowercase().replaceFirstChar { it.uppercase() }
                    val modeSuffix = if (project.immersiveMode) " · Fullscreen" else ""
                    Text(
                        text = "${wvCfg.themeMode.label} · $orientationLabel$modeSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = wvCfg.loadingScreen.style.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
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
    val context = LocalContext.current
    val wvCfg = remember(project.webViewConfigJson) {
        runCatching { previewJson.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }
    }
    val linkRules = remember(project.linkRulesJson) {
        runCatching { previewJson.decodeFromString<LinkRulesConfig>(project.linkRulesJson) }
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

        ExpressiveSurface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val barInk = if (project.lightStatusBar) Color(0xFF0F172A) else Color.White
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(statusColor)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveIconButton(onClick = { webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.w2a_back), tint = barInk)
                    }
                    ExpressiveIconButton(onClick = { webViewRef?.goForward() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.w2a_forward), tint = barInk)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = project.appName.ifBlank { stringResource(R.string.w2a_preview) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = barInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentUrl.ifBlank { stringResource(R.string.w2a_preview) },
                            style = MaterialTheme.typography.labelSmall,
                            color = barInk.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ExpressiveIconButton(onClick = { showConsole = !showConsole }) {
                        Icon(
                            Icons.Rounded.Terminal,
                            contentDescription = stringResource(R.string.w2a_js_console),
                            tint = if (showConsole) Color(0xFF38BDF8) else barInk,
                        )
                    }
                    ExpressiveIconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.w2a_reload), tint = barInk)
                    }
                    ExpressiveIconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.w2a_close), tint = barInk)
                    }
                }

                if (wvCfg.showLoadingBar && progress in 1..99) {
                    com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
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

                                    WebView(ctx).apply {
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
                                                if (scheme != "http" && scheme != "https") {
                                                    if (linkRules.handleTelMailtoDeepLinks) {
                                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                                    }
                                                    return true
                                                }
                                                val host = uri.host?.lowercase() ?: return false
                                                if (host == "appassets.androidplatform.net") return false
                                                if (linkRules.linkMode == "ALL_IN_APP") return false
                                                val initialHost = runCatching {
                                                    android.net.Uri.parse(project.sourceUrl).host?.lowercase()
                                                }.getOrNull()
                                                val allowed = when (linkRules.linkMode) {
                                                    "SAME_HOST" -> initialHost == null || host == initialHost
                                                    "SUBDOMAINS" -> initialHost == null || host == initialHost || host.endsWith(".$initialHost")
                                                    "ALLOWLIST" -> {
                                                        val list = linkRules.allowedHosts.map { it.trim().lowercase() }.filter { it.isNotBlank() }
                                                        (initialHost != null && (host == initialHost || host.endsWith(".$initialHost"))) ||
                                                            list.any { host == it || host.endsWith(".$it") }
                                                    }
                                                    else -> true
                                                }
                                                if (allowed) return false
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                                return true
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
                    ExpressiveSurface(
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
                                    stringResource(R.string.w2a_js_console),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8),
                                )
                                listOf("ALL", "LOG", "WARN", "ERROR").forEach { lvl ->
                                    com.frerox.toolz.ui.components.ExpressiveFilterChip(
                                        selected = consoleFilter == lvl,
                                        onClick = { consoleFilter = lvl },
                                        label = { Text(lvl, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                ExpressiveIconButton(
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
                                ExpressiveOutlinedTextField(
                                    value = jsEvalInput,
                                    onValueChange = { jsEvalInput = it },
                                    placeholder = { Text(stringResource(R.string.w2a_run_js_placeholder), style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                ExpressiveIconButton(onClick = {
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
        setSupportZoom(wvCfg.zoomEnabled)
        builtInZoomControls = wvCfg.zoomEnabled
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        cacheMode = when (wvCfg.cachePolicy) {
            CachePolicy.PREFER_CACHE -> WebSettings.LOAD_CACHE_ELSE_NETWORK
            CachePolicy.DEFAULT, CachePolicy.OFFLINE_FALLBACK -> WebSettings.LOAD_DEFAULT
        }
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
