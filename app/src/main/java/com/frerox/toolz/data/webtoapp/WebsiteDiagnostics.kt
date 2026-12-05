/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.io.FileOutputStream
import java.net.URI

enum class DiagnosticStatus {
    PASS,
    WARN,
    FAIL,
}

data class DiagnosticCheck(
    val title: String,
    val detail: String,
    val status: DiagnosticStatus,
)

data class WebsiteCompatibilityReport(
    val url: String,
    val checks: List<DiagnosticCheck>,
    val summary: String,
)

data class UrlMetadataResult(
    val normalizedUrl: String,
    val title: String? = null,
    val themeColorHex: String? = null,
    val splashColorHex: String? = null,
    val pwaDisplayMode: String? = null,
    val savedIconPath: String? = null,
    val hasPwaManifest: Boolean = false,
)

object WebsiteDiagnostics {

    fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun fetchMetadataAndManifest(
        client: OkHttpClient,
        rawUrl: String,
        iconCacheDir: File,
        projectId: String,
    ): UrlMetadataResult {
        val normalized = normalizeUrl(rawUrl)
        val req = Request.Builder().url(normalized).header("User-Agent", "Mozilla/5.0").build()
        val (finalUrl, html) = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return UrlMetadataResult(normalizedUrl = normalized)
            }
            resp.request.url.toString() to resp.body?.string().orEmpty()
        }

        val doc = Jsoup.parse(html, finalUrl)
        var title = doc.title().trim().takeIf { it.isNotBlank() }
        var themeColor = normalizeHexColor(doc.selectFirst("meta[name=theme-color]")?.attr("content"))
        var splashColor: String? = null
        var pwaDisplay: String? = null
        var hasManifest = false

        val iconCandidates = mutableListOf<String>()

        // 1. Parse PWA manifest if present
        val manifestHref = doc.selectFirst("link[rel=manifest]")?.absUrl("href").orEmpty()
        if (manifestHref.isNotBlank()) {
            runCatching {
                val mReq = Request.Builder().url(manifestHref).header("User-Agent", "Mozilla/5.0").build()
                client.newCall(mReq).execute().use { mResp ->
                    if (mResp.isSuccessful) {
                        val mJson = JSONObject(mResp.body?.string().orEmpty())
                        hasManifest = true
                        val shortName = mJson.optString("short_name").trim()
                        val fullName = mJson.optString("name").trim()
                        if (shortName.isNotBlank()) title = shortName
                        else if (fullName.isNotBlank() && title == null) title = fullName

                        normalizeHexColor(mJson.optString("theme_color"))?.let { themeColor = it }
                        normalizeHexColor(mJson.optString("background_color"))?.let { splashColor = it }
                        mJson.optString("display").trim().takeIf { it.isNotBlank() }?.let { pwaDisplay = it }

                        val iconsArr = mJson.optJSONArray("icons")
                        if (iconsArr != null) {
                            val ranked = (0 until iconsArr.length()).mapNotNull { idx ->
                                val item = iconsArr.optJSONObject(idx) ?: return@mapNotNull null
                                val src = item.optString("src").trim()
                                if (src.isBlank()) return@mapNotNull null
                                val sizes = item.optString("sizes")
                                val maxDim = sizes.split(" ")
                                    .mapNotNull { it.substringBefore("x").toIntOrNull() }
                                    .maxOrNull() ?: 0
                                resolveAbsoluteUrl(manifestHref, src) to maxDim
                            }.sortedByDescending { it.second }
                            ranked.forEach { (url, _) -> iconCandidates.add(url) }
                        }
                    }
                }
            }
        }

        // 2. HTML <link> icons
        doc.select("link[rel~=apple-touch-icon], link[rel~=icon], link[rel='shortcut icon']")
            .mapNotNull { it.absUrl("href").takeIf { u -> u.isNotBlank() } }
            .forEach { iconCandidates.add(it) }

        // 3. Fallback /favicon.ico
        runCatching {
            val uri = URI(finalUrl)
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                iconCandidates.add("${uri.scheme}://${uri.host}$portPart/favicon.ico")
            }
        }

        // Download first valid raster icon
        var savedIconPath: String? = null
        iconCacheDir.mkdirs()
        for (candidate in iconCandidates.distinct()) {
            if (candidate.endsWith(".svg", ignoreCase = true)) continue
            val saved = runCatching {
                val iReq = Request.Builder().url(candidate).header("User-Agent", "Mozilla/5.0").build()
                client.newCall(iReq).execute().use { iResp ->
                    if (!iResp.isSuccessful) return@use null
                    val bytes = iResp.body?.bytes() ?: return@use null
                    if (bytes.size > 4 * 1024 * 1024) return@use null
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                    val outFile = File(iconCacheDir, "${projectId}_favicon.png")
                    FileOutputStream(outFile).use { fos ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    bmp.recycle()
                    outFile.absolutePath
                }
            }.getOrNull()
            if (saved != null) {
                savedIconPath = saved
                break
            }
        }

        return UrlMetadataResult(
            normalizedUrl = finalUrl,
            title = title,
            themeColorHex = themeColor,
            splashColorHex = splashColor,
            pwaDisplayMode = pwaDisplay,
            savedIconPath = savedIconPath,
            hasPwaManifest = hasManifest,
        )
    }

    fun inspectCompatibility(
        client: OkHttpClient,
        rawUrl: String,
    ): WebsiteCompatibilityReport {
        val normalized = normalizeUrl(rawUrl)
        val checks = mutableListOf<DiagnosticCheck>()

        if (normalized.startsWith("https://", ignoreCase = true)) {
            checks += DiagnosticCheck("HTTPS Transport", "Encrypted HTTPS connection", DiagnosticStatus.PASS)
        } else {
            checks += DiagnosticCheck(
                "Cleartext HTTP",
                "Site uses HTTP; enable 'Allow Cleartext HTTP' in Forge Wizard or upgrade to HTTPS",
                DiagnosticStatus.WARN,
            )
        }

        val req = Request.Builder().url(normalized).header("User-Agent", "Mozilla/5.0").build()
        val responseData = runCatching {
            client.newCall(req).execute().use { resp ->
                val code = resp.code
                val headers = resp.headers
                val body = resp.body?.string().orEmpty()
                Triple(code, headers, body to resp.request.url.toString())
            }
        }.getOrElse { err ->
            checks += DiagnosticCheck(
                "Reachability",
                "Failed to connect: ${err.message ?: "Network error"}",
                DiagnosticStatus.FAIL,
            )
            return WebsiteCompatibilityReport(
                url = normalized,
                checks = checks,
                summary = "Unreachable (${checks.count { it.status == DiagnosticStatus.FAIL }} error)",
            )
        }

        val (code, headers, bodyAndUrl) = responseData
        val (html, finalUrl) = bodyAndUrl

        checks += if (code in 200..299) {
            DiagnosticCheck("HTTP Status", "Responded with HTTP $code", DiagnosticStatus.PASS)
        } else {
            DiagnosticCheck("HTTP Status", "Responded with HTTP $code", DiagnosticStatus.WARN)
        }

        val xfo = headers["X-Frame-Options"].orEmpty()
        val csp = headers["Content-Security-Policy"].orEmpty()
        if (xfo.isNotBlank() || csp.contains("frame-ancestors", ignoreCase = true)) {
            checks += DiagnosticCheck(
                "Embed Headers",
                "X-Frame-Options / frame-ancestors detected (fine in standalone WebView, may block iframe preview)",
                DiagnosticStatus.PASS,
            )
        }

        val doc = Jsoup.parse(html, finalUrl)
        val viewport = doc.selectFirst("meta[name=viewport]")?.attr("content").orEmpty()
        checks += if (viewport.isNotBlank()) {
            DiagnosticCheck("Mobile Viewport", "Responsive viewport meta tag present", DiagnosticStatus.PASS)
        } else {
            DiagnosticCheck(
                "Mobile Viewport",
                "Missing <meta name=\"viewport\"> — consider enabling Pinch Zoom in WebView settings",
                DiagnosticStatus.WARN,
            )
        }

        val hasManifest = doc.selectFirst("link[rel=manifest]") != null
        checks += if (hasManifest) {
            DiagnosticCheck("PWA Manifest", "Web App Manifest detected", DiagnosticStatus.PASS)
        } else {
            DiagnosticCheck("PWA Manifest", "No manifest.json linked (standard web app mode)", DiagnosticStatus.WARN)
        }

        if (finalUrl.startsWith("https://", ignoreCase = true)) {
            val insecureAssets = doc.select("img[src^=http://], script[src^=http://], link[href^=http://]").size
            checks += if (insecureAssets == 0) {
                DiagnosticCheck("Mixed Content", "No insecure http:// subresources detected", DiagnosticStatus.PASS)
            } else {
                DiagnosticCheck(
                    "Mixed Content",
                    "$insecureAssets http:// asset(s) found on HTTPS page; enable Allow HTTP if assets fail to load",
                    DiagnosticStatus.WARN,
                )
            }
        }

        val failCount = checks.count { it.status == DiagnosticStatus.FAIL }
        val warnCount = checks.count { it.status == DiagnosticStatus.WARN }
        val summary = when {
            failCount > 0 -> "$failCount error(s), $warnCount warning(s)"
            warnCount > 0 -> "Ready with $warnCount warning(s)"
            else -> "Fully compatible"
        }
        return WebsiteCompatibilityReport(url = finalUrl, checks = checks, summary = summary)
    }

    internal fun normalizeHexColor(raw: String?): String? {
        val c = raw?.trim().orEmpty()
        if (!c.startsWith("#")) return null
        return when (c.length) {
            4 -> {
                val r = c[1]
                val g = c[2]
                val b = c[3]
                "#$r$r$g$g$b$b".uppercase()
            }
            7 -> if (c.drop(1).all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) c.uppercase() else null
            else -> null
        }
    }

    internal fun resolveAbsoluteUrl(baseUrl: String, relative: String): String {
        return try {
            URI(baseUrl).resolve(relative).toString()
        } catch (_: Exception) {
            relative
        }
    }
}
