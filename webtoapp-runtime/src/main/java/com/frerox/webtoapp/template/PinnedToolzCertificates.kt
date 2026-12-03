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
import android.content.pm.PackageManager
import android.os.Build

/**
 * Verifies that an IPC caller (RemoteControlProvider / PairingActivity) is the
 * genuine Toolz application using API 28+ [PackageManager.hasSigningCertificate].
 */
object PinnedToolzCertificates {
    const val TOOLZ_PACKAGE = "com.frerox.toolz"

    // Default release / Play App Signing certificate SHA-256 can also be overridden
    // via config.pinnedToolzCertSha256 when Toolz ships with Play App Signing.
    private const val DEFAULT_RELEASE_SHA256 = ""

    fun verifyToolzCaller(
        context: Context,
        callingPackage: String?,
        config: WebAppConfig,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (callingPackage != TOOLZ_PACKAGE) return false

        val candidateDigests = buildList {
            config.pinnedToolzCertSha256.trim().takeIf { it.isNotEmpty() }?.let(::add)
            DEFAULT_RELEASE_SHA256.takeIf { it.isNotEmpty() }?.let(::add)
            // debugTrustedCertSha256 is ONLY populated by debug builds of Toolz.
            config.debugTrustedCertSha256.trim().takeIf { it.isNotEmpty() }?.let(::add)
        }
        if (candidateDigests.isEmpty()) return false

        val pm = context.packageManager
        return candidateDigests.any { hex ->
            val bytes = hexToBytes(hex) ?: return@any false
            try {
                pm.hasSigningCertificate(TOOLZ_PACKAGE, bytes, PackageManager.CERT_INPUT_SHA256)
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun hexToBytes(hex: String): ByteArray? {
        val clean = hex.replace(":", "").replace(" ", "").lowercase()
        if (clean.length != 64 || clean.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
        return ByteArray(32) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
