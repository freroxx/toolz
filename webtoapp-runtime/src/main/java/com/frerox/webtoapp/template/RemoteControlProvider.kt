/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.webtoapp.template

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import java.io.File

/**
 * Certificate-pinned & pairing-gated ContentProvider for Toolz Remote Control (API 28+).
 */
class RemoteControlProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context ?: throw SecurityException("No context")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            throw SecurityException("Remote Control requires Android 9 (API 28)+")
        }

        val config = WebAppConfig.load(ctx)
        if (!config.remoteControlEnabled) {
            throw SecurityException("Remote Control is disabled for this app")
        }

        val caller = callingPackage
        if (!PinnedToolzCertificates.verifyToolzCaller(ctx, caller, config)) {
            throw SecurityException("Caller certificate verification failed")
        }

        val isPaired = PairingStore.isPaired(ctx, caller)

        if (method == "ping") {
            return Bundle().apply {
                putBoolean("ok", true)
                putBoolean("paired", isPaired)
                putBoolean("remoteEnabled", config.remoteControlEnabled)
                putBoolean("jsInjectionEnabled", config.remoteJsInjectionEnabled)
                if (isPaired) {
                    putBoolean("running", RemoteControlBus.isRunning)
                    putString("currentUrl", RemoteControlBus.currentUrl)
                    putString("pageTitle", RemoteControlBus.pageTitle)
                    putLong("cacheBytes", directorySize(ctx.cacheDir))
                }
            }
        }

        if (!isPaired) {
            throw SecurityException("Toolz is not paired with this app")
        }

        when (method) {
            "revoke_pairing" -> {
                PairingStore.revoke(ctx)
            }
            "reload" -> RemoteControlBus.dispatch(RemoteCommand.Reload)
            "clear_cache" -> RemoteControlBus.dispatch(RemoteCommand.ClearCache)
            "clear_cookies" -> RemoteControlBus.dispatch(RemoteCommand.ClearCookies)
            "navigate" -> {
                val url = arg?.trim().orEmpty()
                if (!isAllowedRemoteNavigateUrl(url, config)) {
                    throw SecurityException("Blocked navigate URL: only https:// on allowed hosts is permitted")
                }
                RemoteControlBus.dispatch(RemoteCommand.Navigate(url))
            }
            "inject_js" -> {
                if (!config.remoteJsInjectionEnabled) {
                    throw SecurityException("Remote JS injection is disabled for this app")
                }
                val script = arg ?: ""
                RemoteControlBus.dispatch(RemoteCommand.InjectJs(script))
            }
            "inject_css" -> {
                if (!config.remoteJsInjectionEnabled) {
                    throw SecurityException("Remote CSS injection is disabled for this app")
                }
                val css = arg ?: ""
                RemoteControlBus.dispatch(RemoteCommand.InjectCss(css))
            }
            "push_file" -> {
                if (!config.remoteJsInjectionEnabled) {
                    throw SecurityException("Live file override requires Live JS/CSS injection opt-in")
                }
                val relPath = arg?.trim()?.trimStart('/') ?: throw IllegalArgumentException("Missing file path")
                if (relPath.isBlank() || relPath.contains("..") || relPath.contains('\u0000')) {
                    throw SecurityException("Invalid file path")
                }
                val bytes = extras?.getByteArray("bytes")
                    ?: extras?.getString("text")?.toByteArray(Charsets.UTF_8)
                    ?: throw IllegalArgumentException("Missing file content")
                val liveRoot = File(ctx.filesDir, "www_live").apply { mkdirs() }
                val target = File(liveRoot, relPath).canonicalFile
                if (!target.path.startsWith(liveRoot.canonicalFile.path + File.separator)) {
                    throw SecurityException("Path escapes live workspace")
                }
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
                RemoteControlBus.dispatch(RemoteCommand.Reload)
            }
            "clear_live_files" -> {
                File(ctx.filesDir, "www_live").deleteRecursively()
                RemoteControlBus.dispatch(RemoteCommand.Reload)
            }
            "update_flags" -> {
                val ptr = if (extras?.containsKey("pullToRefresh") == true) extras.getBoolean("pullToRefresh") else null
                val zoom = if (extras?.containsKey("zoomEnabled") == true) extras.getBoolean("zoomEnabled") else null
                val js = if (extras?.containsKey("jsEnabled") == true) extras.getBoolean("jsEnabled") else null
                RemoteControlBus.dispatch(RemoteCommand.UpdateFlags(ptr, zoom, js))
            }
            else -> throw IllegalArgumentException("Unknown remote method: $method")
        }

        return Bundle().apply { putBoolean("ok", true) }
    }

    private fun isAllowedRemoteNavigateUrl(url: String, config: WebAppConfig): Boolean {
        val uri = try { Uri.parse(url) } catch (_: Exception) { return false }
        val scheme = uri.scheme?.lowercase() ?: return false
        // Explicitly reject dangerous schemes so navigate cannot bypass JS injection opt-in
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false

        if (config.sourceMode != "URL" && host == "appassets.androidplatform.net") {
            return true
        }

        val primaryHost = try { Uri.parse(config.sourceUrl).host?.lowercase() } catch (_: Exception) { null }
        val allowed = buildSet {
            primaryHost?.let(::add)
            config.allowedHosts.forEach { add(it.lowercase().trim()) }
        }
        return allowed.any { rule ->
            host == rule || host.endsWith(".$rule")
        }
    }

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
