/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp

import kotlinx.serialization.Serializable

@Serializable
data class WebViewBehaviorConfig(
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
    val iconPaddingPct: Int = 14,
    val iconRotationDeg: Int = 0,
    val iconFlipH: Boolean = false,
    val iconFitCenter: Boolean = false,
)

@Serializable
data class NativeFeaturesConfig(
    val allowFileUploads: Boolean = true,
    val allowDownloads: Boolean = true,
    val allowCamera: Boolean = false,
    val allowMicrophone: Boolean = false,
    val allowLocation: Boolean = false,
    val allowNotifications: Boolean = false,
    val allowFullscreenVideo: Boolean = true,
    val jsBridgeEnabled: Boolean = false,
    val bridgeAllowedOrigins: List<String> = emptyList(),
)

@Serializable
data class LinkRulesConfig(
    val linkMode: String = "SAME_HOST", // SAME_HOST | SUBDOMAINS | ALL_IN_APP | ALLOWLIST
    val allowedHosts: List<String> = emptyList(),
    val handleTelMailtoDeepLinks: Boolean = true,
)

enum class BuildStage(val label: String, val progress: Float) {
    PREPARING("Preparing workspace", 0.1f),
    PATCHING_MANIFEST("Patching manifest & permissions", 0.3f),
    PACKAGING_ASSETS("Packaging icons & web assets", 0.55f),
    ZIPALIGNING("Aligning resources", 0.75f),
    SIGNING("Signing APK (v1/v2/v3)", 0.9f),
    READY("APK ready", 1.0f),
}

enum class WebAppPresetMode(val title: String, val subtitle: String) {
    STANDARD("Standard App", "Balanced web app with pull-to-refresh & splash"),
    KIOSK("Immersive Kiosk", "Fullscreen bars hidden, no zoom or pull-to-refresh"),
    OFFLINE_GAME("Offline Bundle", "Bundled HTML/ZIP, fullscreen video, no refresh"),
    PRIVACY_READER("Privacy Reader", "No cookies, strict same-host links, pinch zoom"),
}

object PackageIdValidator {
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

    fun isValid(packageId: String): Boolean {
        val trimmed = packageId.trim()
        return trimmed.length in 5..120 &&
            PACKAGE_REGEX.matches(trimmed) &&
            trimmed != "com.frerox.webtoapp.template" &&
            trimmed != "com.frerox.toolz"
    }

    fun deriveFromAppName(appName: String): String {
        val slug = appName.lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .ifBlank { "webapp" }
            .take(24)
        val safe = if (slug.first().isDigit()) "app$slug" else slug
        return "com.toolz.webapp.$safe"
    }
}
