/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.util

import android.os.Build

data class SdkFeatureRequirement(
    val featureName: String,
    val minSdk: Int,
    val minAndroidLabel: String,
    val reason: String,
)

object SdkCompatibility {
    fun requirementForRoute(
        route: String,
        currentSdk: Int = Build.VERSION.SDK_INT,
    ): SdkFeatureRequirement? {
        val req = when {
            route.startsWith("whisper") -> SdkFeatureRequirement(
                featureName = "Whisper",
                minSdk = Build.VERSION_CODES.Q,
                minAndroidLabel = "10",
                reason = "Whisper requires Android 10 or newer for hardware-backed Keystore P-256 keys, TLS 1.3 cipher guarantees, and secure background key storage.",
            )
            route.startsWith("living_") -> SdkFeatureRequirement(
                featureName = "Living Widgets",
                minSdk = Build.VERSION_CODES.P,
                minAndroidLabel = "9",
                reason = "Living Widgets require Android 9 or newer for animated image decoding and modern Glance widget updates.",
            )
            route.startsWith("network_") -> SdkFeatureRequirement(
                featureName = "Network Suite",
                minSdk = Build.VERSION_CODES.P,
                minAndroidLabel = "9",
                reason = "Network Suite requires Android 9 or newer for Private DNS and link-property diagnostics APIs.",
            )
            route.contains("bg_remover") || route.contains("background_remover") -> SdkFeatureRequirement(
                featureName = "Background Remover",
                minSdk = Build.VERSION_CODES.O_MR1,
                minAndroidLabel = "8.1",
                reason = "On-device Background Remover requires Android 8.1 or newer for NNAPI acceleration and hardware bitmap support.",
            )
            else -> null
        } ?: return null

        return if (currentSdk < req.minSdk) req else null
    }
}
