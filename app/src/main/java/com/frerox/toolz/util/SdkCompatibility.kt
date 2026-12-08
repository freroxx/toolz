/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.util

import android.content.Context
import android.os.Build

data class SdkFeatureRequirement(
    val featureName: String,
    val minSdk: Int,
    val minAndroidLabel: String,
    val reason: String,
)

object SdkCompatibility {
    private const val PREFS_NAME = "toolz_dev_sdk"
    private const val KEY_FAKE_SDK = "fake_sdk_int"

    /**
     * Reads the Developer Mode spoofed SDK level, strictly clamped to
     * [Build.VERSION_CODES.O, Build.VERSION.SDK_INT] so it can never spoof upward.
     * Returns null when using the real device SDK.
     */
    fun getSpoofedSdk(context: Context): Int? {
        val raw = try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_FAKE_SDK, -1)
        } catch (_: Exception) { -1 }
        if (raw < Build.VERSION_CODES.O || raw > Build.VERSION.SDK_INT) return null
        return raw
    }

    /**
     * Persists a spoofed Android SDK level (must be <= [Build.VERSION.SDK_INT]),
     * or clears it when [sdkInt] is null.
     */
    fun setSpoofedSdk(context: Context, sdkInt: Int?) {
        val prefs = try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Exception) { return }
        if (sdkInt == null) {
            prefs.edit().remove(KEY_FAKE_SDK).apply()
        } else {
            val clamped = sdkInt.coerceIn(Build.VERSION_CODES.O, Build.VERSION.SDK_INT)
            prefs.edit().putInt(KEY_FAKE_SDK, clamped).apply()
        }
    }

    fun effectiveSdk(context: Context): Int =
        getSpoofedSdk(context) ?: Build.VERSION.SDK_INT

    fun sdkLabel(sdkInt: Int): String = when (sdkInt) {
        26 -> "Android 8.0 (API 26)"
        27 -> "Android 8.1 (API 27)"
        28 -> "Android 9 (API 28)"
        29 -> "Android 10 (API 29)"
        30 -> "Android 11 (API 30)"
        31 -> "Android 12 (API 31)"
        32 -> "Android 12L (API 32)"
        33 -> "Android 13 (API 33)"
        34 -> "Android 14 (API 34)"
        35 -> "Android 15 (API 35)"
        36 -> "Android 16 (API 36)"
        else -> "API $sdkInt"
    }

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
