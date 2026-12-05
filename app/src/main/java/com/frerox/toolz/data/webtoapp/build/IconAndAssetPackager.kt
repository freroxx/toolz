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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import androidx.exifinterface.media.ExifInterface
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
        val wv = runCatching { json.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }
        val sourceBitmap = applyIconTransforms(
            loadOrGenerateSourceBitmap(project),
            rotationDeg = wv.iconRotationDeg,
            flipH = wv.iconFlipH,
        )
        val padFrac = (wv.iconPaddingPct.coerceIn(0, 35)) / 100f
        val bgColor = parseColorSafe(project.iconBgColorHex, Color.parseColor("#2563EB"))
        val out = mutableMapOf<String, ByteArray>()

        val squareByDpi = mutableMapOf<Int, ByteArray>()
        val roundByDpi = mutableMapOf<Int, ByteArray>()
        val dpiToPx = mapOf(160 to 48, 240 to 72, 320 to 96, 480 to 144, 640 to 192)

        for ((dpi, size) in MIPMAP_SIZES) {
            val squarePng = renderSquareIcon(sourceBitmap, bgColor, size, round = false, padFrac = padFrac, fitCenter = wv.iconFitCenter)
            val roundPng = renderSquareIcon(sourceBitmap, bgColor, size, round = true, padFrac = padFrac, fitCenter = wv.iconFitCenter)
            out["res/mipmap-$dpi/ic_launcher.png"] = squarePng
            out["res/mipmap-$dpi-v4/ic_launcher.png"] = squarePng
            out["res/mipmap-$dpi/ic_launcher_round.png"] = roundPng
            out["res/mipmap-$dpi-v4/ic_launcher_round.png"] = roundPng
        }
        for ((density, px) in dpiToPx) {
            squareByDpi[density] = renderSquareIcon(sourceBitmap, bgColor, px, round = false, padFrac = padFrac, fitCenter = wv.iconFitCenter)
            roundByDpi[density] = renderSquareIcon(sourceBitmap, bgColor, px, round = true, padFrac = padFrac, fitCenter = wv.iconFitCenter)
        }

        val adaptiveBg = renderSolidPng(108, bgColor)
        val adaptiveFg = renderAdaptiveForeground(sourceBitmap, 108, padFrac = (padFrac + 0.04f).coerceAtMost(0.38f), fitCenter = wv.iconFitCenter)
        val splashPng = renderSplashLogo(sourceBitmap, 192, fitCenter = wv.iconFitCenter)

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
            put("themeMode", wv.themeMode.name)
            put("cachePolicy", wv.cachePolicy.name)
            put("loadingStyle", wv.loadingScreen.style.name)
            put("loadingTitle", wv.loadingScreen.title)
            put("loadingCustomHtml", wv.loadingScreen.customHtml)
            put("loadingBgColorHex", wv.loadingScreen.backgroundColorHex)
            put("loadingAccentColorHex", wv.loadingScreen.accentColorHex)
            put("enableJsConsole", wv.enableJsConsole)
            put("enableInAppCacheMenu", wv.enableInAppCacheMenu)
            put("pwaDisplayMode", wv.pwaDisplayMode)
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
                BitmapFactory.decodeFile(f.absolutePath)?.let { raw ->
                    return applyExifOrientation(raw, f)
                }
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

    private fun applyExifOrientation(bitmap: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        if (orientation == ExifInterface.ORIENTATION_NORMAL || orientation == ExifInterface.ORIENTATION_UNDEFINED) {
            return bitmap
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun applyIconTransforms(bitmap: Bitmap, rotationDeg: Int, flipH: Boolean): Bitmap {
        val rot = ((rotationDeg % 360) + 360) % 360
        if (rot == 0 && !flipH) return bitmap
        val m = Matrix()
        if (flipH) m.postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
        if (rot != 0) m.postRotate(rot.toFloat())
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun drawIntoTarget(src: Bitmap, targetSize: Int, padFrac: Float, fitCenter: Boolean): Bitmap {
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val pad = targetSize * padFrac
        val avail = (targetSize - pad * 2f).coerceAtLeast(1f)
        val srcW = src.width.toFloat().coerceAtLeast(1f)
        val srcH = src.height.toFloat().coerceAtLeast(1f)
        val scale = if (fitCenter) minOf(avail / srcW, avail / srcH) else maxOf(avail / srcW, avail / srcH)
        val drawW = srcW * scale
        val drawH = srcH * scale
        val left = (targetSize - drawW) / 2f
        val top = (targetSize - drawH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.save()
        canvas.clipRect(pad, pad, targetSize - pad, targetSize - pad)
        canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), paint)
        canvas.restore()
        return out
    }

    private fun renderSquareIcon(
        src: Bitmap,
        bgColor: Int,
        size: Int,
        round: Boolean,
        padFrac: Float,
        fitCenter: Boolean,
    ): ByteArray {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (round) {
            val path = Path().apply {
                addOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), Path.Direction.CW)
            }
            canvas.clipPath(path)
        }
        canvas.drawColor(bgColor)
        val iconLayer = drawIntoTarget(src, size, padFrac, fitCenter)
        canvas.drawBitmap(iconLayer, 0f, 0f, null)
        return bitmapToPng(out)
    }

    private fun renderAdaptiveForeground(src: Bitmap, size: Int, padFrac: Float, fitCenter: Boolean): ByteArray {
        return bitmapToPng(drawIntoTarget(src, size, padFrac, fitCenter))
    }

    private fun renderSplashLogo(src: Bitmap, size: Int, fitCenter: Boolean): ByteArray {
        return bitmapToPng(drawIntoTarget(src, size, padFrac = 0f, fitCenter = fitCenter || src.width != src.height))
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
