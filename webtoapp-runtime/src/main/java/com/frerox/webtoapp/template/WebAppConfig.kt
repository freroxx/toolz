/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.webtoapp.template

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class WebAppConfig(
    val projectId: String = "template-project",
    val appName: String = "WebApp",
    val sourceMode: String = "URL", // URL | HTML_FILE | HTML_ZIP
    val sourceUrl: String = "https://example.com",
    val entryFile: String = "index.html",
    val allowHttp: Boolean = false,
    val primaryColorHex: String = "#2563EB",
    val splashColorHex: String = "#FFFFFF",
    val statusBarColorHex: String = "#2563EB",
    val navBarColorHex: String = "#FFFFFF",
    val lightStatusBar: Boolean = false,
    val showSplash: Boolean = true,
    val splashDurationMs: Long = 900L,
    val orientation: String = "AUTO", // AUTO | PORTRAIT | LANDSCAPE
    val immersiveMode: Boolean = false,
    val jsEnabled: Boolean = true,
    val domStorageEnabled: Boolean = true,
    val cookiesEnabled: Boolean = true,
    val pullToRefresh: Boolean = true,
    val showLoadingBar: Boolean = true,
    val zoomEnabled: Boolean = false,
    val customUserAgent: String = "",
    val injectedCss: String = "",
    val injectedJs: String = "",
    val offlineHtml: String = "",
    val errorHtml: String = "",
    val linkMode: String = "SAME_HOST", // SAME_HOST | SUBDOMAINS | ALL_IN_APP | ALLOWLIST
    val allowedHosts: List<String> = emptyList(),
    val handleTelMailtoDeepLinks: Boolean = true,
    val allowFileUploads: Boolean = true,
    val allowDownloads: Boolean = true,
    val allowCamera: Boolean = false,
    val allowMicrophone: Boolean = false,
    val allowLocation: Boolean = false,
    val allowNotifications: Boolean = false,
    val allowFullscreenVideo: Boolean = true,
    val jsBridgeEnabled: Boolean = false,
    val bridgeAllowedOrigins: List<String> = emptyList(),
    val remoteControlEnabled: Boolean = false,
    val remoteJsInjectionEnabled: Boolean = false,
    val pinnedToolzCertSha256: String = "",
    val debugTrustedCertSha256: String = "",
    val themeMode: String = "SYSTEM", // SYSTEM | LIGHT | DARK
    val cachePolicy: String = "DEFAULT", // DEFAULT | PREFER_CACHE | OFFLINE_FALLBACK
    val loadingStyle: String = "PROGRESS_BAR", // PROGRESS_BAR | SPINNER_OVERLAY | CUSTOM_HTML
    val loadingTitle: String = "Loading...",
    val loadingCustomHtml: String = "",
    val loadingBgColorHex: String = "#FFFFFF",
    val loadingAccentColorHex: String = "#2563EB",
    val enableJsConsole: Boolean = false,
    val enableInAppCacheMenu: Boolean = false,
    val pwaDisplayMode: String = "standalone",
) {
    companion object {
        fun load(context: Context): WebAppConfig {
            return try {
                val raw = context.assets.open("webtoapp_config.json").bufferedReader().use { it.readText() }
                fromJson(JSONObject(raw))
            } catch (_: Exception) {
                WebAppConfig()
            }
        }

        fun fromJson(json: JSONObject): WebAppConfig {
            fun JSONArray?.toStringList(): List<String> {
                if (this == null) return emptyList()
                return (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
            }

            return WebAppConfig(
                projectId = json.optString("projectId", "template-project"),
                appName = json.optString("appName", "WebApp"),
                sourceMode = json.optString("sourceMode", "URL"),
                sourceUrl = json.optString("sourceUrl", "https://example.com"),
                entryFile = json.optString("entryFile", "index.html"),
                allowHttp = json.optBoolean("allowHttp", false),
                primaryColorHex = json.optString("primaryColorHex", "#2563EB"),
                splashColorHex = json.optString("splashColorHex", "#FFFFFF"),
                statusBarColorHex = json.optString("statusBarColorHex", "#2563EB"),
                navBarColorHex = json.optString("navBarColorHex", "#FFFFFF"),
                lightStatusBar = json.optBoolean("lightStatusBar", false),
                showSplash = json.optBoolean("showSplash", true),
                splashDurationMs = json.optLong("splashDurationMs", 900L),
                orientation = json.optString("orientation", "AUTO"),
                immersiveMode = json.optBoolean("immersiveMode", false),
                jsEnabled = json.optBoolean("jsEnabled", true),
                domStorageEnabled = json.optBoolean("domStorageEnabled", true),
                cookiesEnabled = json.optBoolean("cookiesEnabled", true),
                pullToRefresh = json.optBoolean("pullToRefresh", true),
                showLoadingBar = json.optBoolean("showLoadingBar", true),
                zoomEnabled = json.optBoolean("zoomEnabled", false),
                customUserAgent = json.optString("customUserAgent", ""),
                injectedCss = json.optString("injectedCss", ""),
                injectedJs = json.optString("injectedJs", ""),
                offlineHtml = json.optString("offlineHtml", ""),
                errorHtml = json.optString("errorHtml", ""),
                linkMode = json.optString("linkMode", "SAME_HOST"),
                allowedHosts = json.optJSONArray("allowedHosts").toStringList(),
                handleTelMailtoDeepLinks = json.optBoolean("handleTelMailtoDeepLinks", true),
                allowFileUploads = json.optBoolean("allowFileUploads", true),
                allowDownloads = json.optBoolean("allowDownloads", true),
                allowCamera = json.optBoolean("allowCamera", false),
                allowMicrophone = json.optBoolean("allowMicrophone", false),
                allowLocation = json.optBoolean("allowLocation", false),
                allowNotifications = json.optBoolean("allowNotifications", false),
                allowFullscreenVideo = json.optBoolean("allowFullscreenVideo", true),
                jsBridgeEnabled = json.optBoolean("jsBridgeEnabled", false),
                bridgeAllowedOrigins = json.optJSONArray("bridgeAllowedOrigins").toStringList(),
                remoteControlEnabled = json.optBoolean("remoteControlEnabled", false),
                remoteJsInjectionEnabled = json.optBoolean("remoteJsInjectionEnabled", false),
                pinnedToolzCertSha256 = json.optString("pinnedToolzCertSha256", ""),
                debugTrustedCertSha256 = json.optString("debugTrustedCertSha256", ""),
                themeMode = json.optString("themeMode", "SYSTEM"),
                cachePolicy = json.optString("cachePolicy", "DEFAULT"),
                loadingStyle = json.optString("loadingStyle", "PROGRESS_BAR"),
                loadingTitle = json.optString("loadingTitle", "Loading..."),
                loadingCustomHtml = json.optString("loadingCustomHtml", ""),
                loadingBgColorHex = json.optString("loadingBgColorHex", "#FFFFFF"),
                loadingAccentColorHex = json.optString("loadingAccentColorHex", "#2563EB"),
                enableJsConsole = json.optBoolean("enableJsConsole", false),
                enableInAppCacheMenu = json.optBoolean("enableInAppCacheMenu", false),
                pwaDisplayMode = json.optString("pwaDisplayMode", "standalone"),
            )
        }
    }
}
