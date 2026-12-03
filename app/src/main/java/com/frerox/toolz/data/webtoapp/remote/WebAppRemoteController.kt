/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.remote

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class RemoteAppStatus(
    val ok: Boolean,
    val paired: Boolean,
    val remoteEnabled: Boolean,
    val jsInjectionEnabled: Boolean,
    val running: Boolean,
    val currentUrl: String,
    val pageTitle: String,
    val cacheBytes: Long,
    val error: String? = null,
)

@Singleton
class WebAppRemoteController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun isSupportedOnDevice(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    fun createPairingIntent(packageName: String, revoke: Boolean = false): Intent {
        return Intent().apply {
            component = ComponentName(packageName, "com.frerox.webtoapp.template.PairingActivity")
            if (revoke) putExtra("com.frerox.toolz.EXTRA_REVOKE", true)
        }
    }

    suspend fun ping(packageName: String): RemoteAppStatus = withContext(Dispatchers.IO) {
        if (!isSupportedOnDevice()) {
            return@withContext RemoteAppStatus(
                ok = false, paired = false, remoteEnabled = false,
                jsInjectionEnabled = false, running = false,
                currentUrl = "", pageTitle = "", cacheBytes = 0L,
                error = "Remote Control requires Android 9 (API 28)+",
            )
        }
        try {
            val res = context.contentResolver.call(authorityUri(packageName), "ping", null, null)
                ?: return@withContext RemoteAppStatus(
                    ok = false, paired = false, remoteEnabled = false,
                    jsInjectionEnabled = false, running = false,
                    currentUrl = "", pageTitle = "", cacheBytes = 0L,
                    error = "No response from provider",
                )
            RemoteAppStatus(
                ok = res.getBoolean("ok", false),
                paired = res.getBoolean("paired", false),
                remoteEnabled = res.getBoolean("remoteEnabled", false),
                jsInjectionEnabled = res.getBoolean("jsInjectionEnabled", false),
                running = res.getBoolean("running", false),
                currentUrl = res.getString("currentUrl", ""),
                pageTitle = res.getString("pageTitle", ""),
                cacheBytes = res.getLong("cacheBytes", 0L),
            )
        } catch (t: Throwable) {
            RemoteAppStatus(
                ok = false, paired = false, remoteEnabled = false,
                jsInjectionEnabled = false, running = false,
                currentUrl = "", pageTitle = "", cacheBytes = 0L,
                error = t.message ?: "Remote ping failed",
            )
        }
    }

    suspend fun sendCommand(
        packageName: String,
        method: String,
        arg: String? = null,
        extras: Bundle? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isSupportedOnDevice()) {
            return@withContext Result.failure(IllegalStateException("Requires Android 9+"))
        }
        runCatching {
            val res = context.contentResolver.call(authorityUri(packageName), method, arg, extras)
            if (res?.getBoolean("ok", false) != true) {
                error("Command '$method' was not acknowledged")
            }
        }
    }

    private fun authorityUri(packageName: String): Uri =
        Uri.parse("content://$packageName.toolzremote")
}
