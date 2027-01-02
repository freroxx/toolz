/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.data.device

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class SpecExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    PLAIN_TEXT("txt", "text/plain"),
}

object DeviceSpecExporter {
    const val SHARE_BASE_URL = "https://toolz-app.vercel.app/specs"
    private const val GSMARENA_REFERER = "https://www.gsmarena.com/"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val imageClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun extractDevId(sourceUrl: String): String? {
        val raw = sourceUrl.trim().substringBefore('?').substringBefore('#')
        val slug = raw.substringAfterLast('/').removeSuffix(".php")
        return Regex("""(\d{1,10})$""").find(slug)?.groupValues?.get(1)
    }

    fun displayName(payload: DeviceSpecResponse): String =
        payload.matchedDevice.trim()
            .ifBlank { payload.searchName.trim() }
            .ifBlank { payload.searchQuery.trim() }
            .ifBlank { "Device" }

    fun sanitizeFileStem(name: String): String =
        name.trim()
            .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
            .trim('_', '.', '-')
            .take(64)
            .ifBlank { "device_specs" }

    fun buildShareUrl(payload: DeviceSpecResponse): String {
        val name = displayName(payload)
        val devId = extractDevId(payload.sourceUrl)
        val encodedName = URLEncoder.encode(name, "UTF-8")
        return if (!devId.isNullOrBlank()) {
            "$SHARE_BASE_URL?device=$devId&name=$encodedName"
        } else {
            "$SHARE_BASE_URL?q=$encodedName"
        }
    }

    fun shareDevice(context: Context, payload: DeviceSpecResponse) {
        val name = displayName(payload)
        val url = buildShareUrl(payload)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$name specifications")
            putExtra(Intent.EXTRA_TEXT, "$name specifications\n$url")
        }
        val chooser = Intent.createChooser(sendIntent, "Share $name").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun formatMarkdown(payload: DeviceSpecResponse): String {
        val name = displayName(payload)
        val sb = StringBuilder()
        sb.appendLine("# $name")
        sb.appendLine()
        val source = payload.sourceUrl.trim()
        if (source.isNotBlank()) {
            sb.appendLine("Source: $source")
        }
        sb.appendLine("Share: ${buildShareUrl(payload)}")
        sb.appendLine()

        val keyFacts = DeviceSpecMapper.keyFacts(payload.specifications)
        if (keyFacts.isNotEmpty()) {
            sb.appendLine("## Highlights")
            sb.appendLine()
            for (fact in keyFacts) {
                val label = when (fact.kind) {
                    DeviceSpecMapper.KeyFactKind.DISPLAY -> "Display"
                    DeviceSpecMapper.KeyFactKind.CHIPSET -> "Chipset"
                    DeviceSpecMapper.KeyFactKind.BATTERY -> "Battery"
                }
                sb.appendLine("- **$label:** ${fact.value}")
            }
            sb.appendLine()
        }

        for ((section, items) in payload.specifications) {
            if (items.isEmpty()) continue
            sb.appendLine("## ${section.trim()}")
            sb.appendLine()
            sb.appendLine("| Specification | Value |")
            sb.appendLine("| --- | --- |")
            for ((rawKey, rawValue) in items) {
                val key = DeviceSpecMapper.sanitizeLabel(rawKey).replace("|", "\\|")
                val value = DeviceSpecMapper.sanitizeValue(rawValue)
                    .replace("\n", "; ")
                    .replace("|", "\\|")
                sb.appendLine("| $key | $value |")
            }
            sb.appendLine()
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun formatPlainText(payload: DeviceSpecResponse): String {
        val name = displayName(payload)
        val sb = StringBuilder()
        sb.appendLine(name)
        sb.appendLine("=".repeat(name.length.coerceAtMost(64)))
        val source = payload.sourceUrl.trim()
        if (source.isNotBlank()) {
            sb.appendLine("Source: $source")
        }
        sb.appendLine("Share: ${buildShareUrl(payload)}")
        sb.appendLine()

        for ((section, items) in payload.specifications) {
            if (items.isEmpty()) continue
            sb.appendLine("[${section.trim()}]")
            for ((rawKey, rawValue) in items) {
                val key = DeviceSpecMapper.sanitizeLabel(rawKey)
                val value = DeviceSpecMapper.sanitizeValue(rawValue).replace("\n", "; ")
                sb.appendLine("$key: $value")
            }
            sb.appendLine()
        }
        return sb.toString().trimEnd() + "\n"
    }

    suspend fun saveSpecDocument(
        context: Context,
        payload: DeviceSpecResponse,
        format: SpecExportFormat,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val stem = sanitizeFileStem(displayName(payload))
            val fileName = "${stem}_specs.${format.extension}"
            val content = when (format) {
                SpecExportFormat.MARKDOWN -> formatMarkdown(payload)
                SpecExportFormat.PLAIN_TEXT -> formatPlainText(payload)
            }.toByteArray(Charsets.UTF_8)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Toolz")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create download entry"))
                try {
                    resolver.openOutputStream(uri)?.use { it.write(content) }
                        ?: return@withContext Result.failure(IllegalStateException("Could not open download stream"))
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                Result.success(uri)
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                    "Toolz",
                ).apply { mkdirs() }
                val target = File(dir, fileName)
                target.writeBytes(content)
                Result.success(Uri.fromFile(target))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveDeviceImage(
        context: Context,
        payload: DeviceSpecResponse,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val rawUrl = DeviceSpecMapper.sanitizeImageUrl(payload.image.ifBlank { payload.img })
        if (rawUrl.isBlank() || (!rawUrl.startsWith("https://") && !rawUrl.startsWith("http://"))) {
            return@withContext Result.failure(IllegalArgumentException("No device image available"))
        }
        try {
            val request = Request.Builder()
                .url(rawUrl)
                .header("Referer", GSMARENA_REFERER)
                .header("User-Agent", USER_AGENT)
                .build()
            val (bytes, mimeType) = imageClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Image download failed (HTTP ${resp.code})"),
                    )
                }
                val ct = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                val resolvedMime = when (ct) {
                    "image/png", "image/webp", "image/jpeg", "image/jpg" ->
                        if (ct == "image/jpg") "image/jpeg" else ct
                    else -> if (rawUrl.lowercase().endsWith(".png")) "image/png" else "image/jpeg"
                }
                val data = resp.body.bytes()
                data to resolvedMime
            }
            val ext = when (mimeType) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val fileName = "${sanitizeFileStem(displayName(payload))}.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Toolz")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create image entry"))
                try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: return@withContext Result.failure(IllegalStateException("Could not open image stream"))
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                Result.success(uri)
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                    "Toolz",
                ).apply { mkdirs() }
                val target = File(dir, fileName)
                target.writeBytes(bytes)
                Result.success(Uri.fromFile(target))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
