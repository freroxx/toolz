/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.data.webtoapp.LinkRulesConfig
import com.frerox.toolz.data.webtoapp.NativeFeaturesConfig
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebViewBehaviorConfig
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object IconAndAssetPackager {

    private val json = Json { ignoreUnknownKeys = true }

    private val MIPMAP_SIZES = mapOf(
        "mdpi" to 48,
        "hdpi" to 72,
        "xhdpi" to 96,
        "xxhdpi" to 144,
        "xxxhdpi" to 192,
    )

    fun buildResourceReplacements(
        project: WebAppProjectEntity,
        arscBytes: ByteArray? = null,
    ): Map<String, ByteArray> {
        val sourceBitmap = loadOrGenerateSourceBitmap(project)
        val bgColor = parseColorSafe(project.iconBgColorHex, Color.parseColor("#2563EB"))
        val out = mutableMapOf<String, ByteArray>()

        val squareByDpi = mutableMapOf<Int, ByteArray>()
        val roundByDpi = mutableMapOf<Int, ByteArray>()
        val dpiToPx = mapOf(160 to 48, 240 to 72, 320 to 96, 480 to 144, 640 to 192)

        for ((dpi, size) in MIPMAP_SIZES) {
            val squarePng = renderSquareIcon(sourceBitmap, bgColor, size, round = false)
            val roundPng = renderSquareIcon(sourceBitmap, bgColor, size, round = true)
            out["res/mipmap-$dpi/ic_launcher.png"] = squarePng
            out["res/mipmap-$dpi-v4/ic_launcher.png"] = squarePng
            out["res/mipmap-$dpi/ic_launcher_round.png"] = roundPng
            out["res/mipmap-$dpi-v4/ic_launcher_round.png"] = roundPng
        }
        for ((density, px) in dpiToPx) {
            squareByDpi[density] = renderSquareIcon(sourceBitmap, bgColor, px, round = false)
            roundByDpi[density] = renderSquareIcon(sourceBitmap, bgColor, px, round = true)
        }

        val adaptiveBg = renderSolidPng(108, bgColor)
        val adaptiveFg = renderAdaptiveForeground(sourceBitmap, 108)
        val splashPng = renderSplashLogo(sourceBitmap, 192)

        out["res/drawable-nodpi/ic_launcher_background.png"] = adaptiveBg
        out["res/drawable-nodpi-v4/ic_launcher_background.png"] = adaptiveBg
        out["res/drawable-nodpi/ic_launcher_foreground.png"] = adaptiveFg
        out["res/drawable-nodpi-v4/ic_launcher_foreground.png"] = adaptiveFg
        out["res/drawable-nodpi/splash_logo.png"] = splashPng
        out["res/drawable-nodpi-v4/splash_logo.png"] = splashPng

        if (arscBytes != null) {
            val resolved = ArscResourceResolver.resolveResourcePaths(
                arscBytes,
                setOf(
                    "ic_launcher",
                    "ic_launcher_round",
                    "ic_launcher_background",
                    "ic_launcher_foreground",
                    "splash_logo",
                ),
            )
            for (entry in resolved) {
                val bytes = when (entry.keyName) {
                    "ic_launcher" -> squareByDpi[entry.density] ?: squareByDpi[480]!!
                    "ic_launcher_round" -> roundByDpi[entry.density] ?: roundByDpi[480]!!
                    "ic_launcher_background" -> adaptiveBg
                    "ic_launcher_foreground" -> adaptiveFg
                    "splash_logo" -> splashPng
                    else -> continue
                }
                out[entry.zipPath] = bytes
            }
        }

        return out
    }

    fun buildConfigJsonBytes(context: Context, project: WebAppProjectEntity): ByteArray {
        val wv = runCatching { json.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }
        val nf = runCatching { json.decodeFromString<NativeFeaturesConfig>(project.nativeFeaturesJson) }
            .getOrElse { NativeFeaturesConfig() }
        val lr = runCatching { json.decodeFromString<LinkRulesConfig>(project.linkRulesJson) }
            .getOrElse { LinkRulesConfig() }

        // Only debug builds of Toolz embed Toolz's own runtime signing certificate digest
        // so debug-built Web-to-App apps can be tested locally. Release Toolz builds NEVER embed it.
        val debugTrustedSha = if (BuildConfig.DEBUG) currentAppCertSha256(context) else ""

        val obj = JSONObject().apply {
            put("projectId", project.id)
            put("appName", project.appName)
            put("sourceMode", project.sourceMode)
            put("sourceUrl", project.sourceUrl)
            put("entryFile", project.entryFile)
            put("allowHttp", project.allowHttp)
            put("primaryColorHex", project.primaryColorHex)
            put("splashColorHex", project.splashColorHex)
            put("statusBarColorHex", project.statusBarColorHex)
            put("navBarColorHex", project.navBarColorHex)
            put("lightStatusBar", project.lightStatusBar)
            put("showSplash", project.showSplash)
            put("splashDurationMs", project.splashDurationMs)
            put("orientation", project.orientation)
            put("immersiveMode", project.immersiveMode)
            put("jsEnabled", wv.jsEnabled)
            put("domStorageEnabled", wv.domStorageEnabled)
            put("cookiesEnabled", wv.cookiesEnabled)
            put("pullToRefresh", wv.pullToRefresh)
            put("showLoadingBar", wv.showLoadingBar)
            put("zoomEnabled", wv.zoomEnabled)
            put("customUserAgent", wv.customUserAgent)
            put("injectedCss", wv.injectedCss)
            put("injectedJs", wv.injectedJs)
            put("offlineHtml", wv.offlineHtml)
            put("errorHtml", wv.errorHtml)
            put("linkMode", lr.linkMode)
            put("allowedHosts", JSONArray(lr.allowedHosts))
            put("handleTelMailtoDeepLinks", lr.handleTelMailtoDeepLinks)
            put("allowFileUploads", nf.allowFileUploads)
            put("allowDownloads", nf.allowDownloads)
            put("allowCamera", nf.allowCamera)
            put("allowMicrophone", nf.allowMicrophone)
            put("allowLocation", nf.allowLocation)
            put("allowNotifications", nf.allowNotifications)
            put("allowFullscreenVideo", nf.allowFullscreenVideo)
            put("jsBridgeEnabled", nf.jsBridgeEnabled)
            put("bridgeAllowedOrigins", JSONArray(nf.bridgeAllowedOrigins.filter { it.trim() != "*" && !it.contains("*") }))
            put("remoteControlEnabled", project.remoteControlEnabled)
            put("remoteJsInjectionEnabled", project.remoteJsInjectionEnabled)
            put("pinnedToolzCertSha256", BuildConfig.TOOLZ_PINNED_SIGNER_SHA256)
            put("debugTrustedCertSha256", debugTrustedSha)
        }
        return obj.toString(2).toByteArray(Charsets.UTF_8)
    }

    fun packageLocalWebAssets(project: WebAppProjectEntity): List<ApkEntryData> {
        if (project.sourceMode == "URL" || project.localBundlePath.isBlank()) return emptyList()
        val file = File(project.localBundlePath)
        if (!file.exists()) return emptyList()

        val result = mutableListOf<ApkEntryData>()
        if (project.sourceMode == "HTML_FILE" || file.extension.lowercase() in listOf("html", "htm")) {
            val targetName = project.entryFile.trimStart('/').ifBlank { "index.html" }
            result.add(ApkEntryData("assets/www/$targetName", file.readBytes()))
        } else if (file.isDirectory) {
            file.walkTopDown().filter { it.isFile }.forEach { child ->
                val rel = child.relativeTo(file).path.replace(File.separatorChar, '/')
                result.add(ApkEntryData("assets/www/$rel", child.readBytes()))
            }
        } else if (file.extension.lowercase() == "zip") {
            ZipInputStream(file.inputStream().buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val clean = entry.name.trimStart('/').replace("..", "")
                        if (clean.isNotBlank()) {
                            result.add(ApkEntryData("assets/www/$clean", zis.readBytes()))
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        return result
    }

    private fun currentAppCertSha256(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_SIGNING_CERTIFICATES,
            )
            val signer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners?.firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()
            } ?: return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(signer.toByteArray())
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
    }

    private fun loadOrGenerateSourceBitmap(project: WebAppProjectEntity): Bitmap {
        if (project.iconPath.isNotBlank()) {
            val f = File(project.iconPath)
            if (f.exists()) {
                BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
            }
        }
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 92f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val letter = project.appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        val yPos = (canvas.height / 2f) - ((paint.descent() + paint.ascent()) / 2f)
        canvas.drawText(letter, size / 2f, yPos, paint)
        return bmp
    }

    private fun renderSquareIcon(src: Bitmap, bgColor: Int, size: Int, round: Boolean): ByteArray {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (round) {
            val path = Path().apply {
                addOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), Path.Direction.CW)
            }
            canvas.clipPath(path)
        }
        canvas.drawColor(bgColor)
        val pad = (size * 0.14f).toInt()
        val scaled = Bitmap.createScaledBitmap(src, size - pad * 2, size - pad * 2, true)
        canvas.drawBitmap(scaled, pad.toFloat(), pad.toFloat(), null)
        return bitmapToPng(out)
    }

    private fun renderAdaptiveForeground(src: Bitmap, size: Int): ByteArray {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val inset = (size * 0.18f).toInt()
        val scaled = Bitmap.createScaledBitmap(src, size - inset * 2, size - inset * 2, true)
        canvas.drawBitmap(scaled, inset.toFloat(), inset.toFloat(), null)
        return bitmapToPng(out)
    }

    private fun renderSplashLogo(src: Bitmap, size: Int): ByteArray {
        val scaled = Bitmap.createScaledBitmap(src, size, size, true)
        return bitmapToPng(scaled)
    }

    private fun renderSolidPng(size: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return bitmapToPng(bmp)
    }

    private fun bitmapToPng(bmp: Bitmap): ByteArray {
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
        return baos.toByteArray()
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int {
        return try { Color.parseColor(hex) } catch (_: Exception) { fallback }
    }
}
