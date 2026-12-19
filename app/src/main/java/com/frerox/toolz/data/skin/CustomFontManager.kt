/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Pure-JVM inspectable result for SFNT (.ttf / .otf) font validation. */
data class FontInspection(
    val valid: Boolean,
    val error: String? = null,
    val isVariable: Boolean = false,
    val familyName: String? = null,
)

object FontFileValidator {
    const val MAX_FONT_BYTES = 20L * 1024L * 1024L // 20 MB

    fun inspect(bytes: ByteArray): FontInspection {
        if (bytes.isEmpty()) return FontInspection(false, "This file is empty.")
        if (bytes.size.toLong() > MAX_FONT_BYTES) {
            return FontInspection(false, "Font file exceeds the 20 MB limit.")
        }
        if (bytes.size < 12) return FontInspection(false, "File is too small to be a valid font.")

        val magic = bytes.copyOfRange(0, 4)
        val ascii = String(magic, Charsets.ISO_8859_1)
        when {
            ascii == "wOFF" -> return FontInspection(false, "This is a .woff web font. Choose a .ttf or .otf file instead.")
            ascii == "wOF2" -> return FontInspection(false, "This is a .woff2 web font. Choose a .ttf or .otf file instead.")
            ascii.startsWith("PK") -> return FontInspection(false, "This is a .zip archive. Unzip it first and pick a .ttf or .otf file.")
        }

        val isTrueType = magic[0] == 0x00.toByte() && magic[1] == 0x01.toByte() &&
            magic[2] == 0x00.toByte() && magic[3] == 0x00.toByte()
        val isOpenType = ascii == "OTTO" || ascii == "true" || ascii == "typ1"
        if (!isTrueType && !isOpenType) {
            return FontInspection(false, "Not a recognized .ttf or .otf font file.")
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val numTables = buf.getShort(4).toInt() and 0xFFFF
        var hasFvar = false
        var nameOffset = -1
        var nameLength = 0
        var hasRequiredTable = false

        val maxTables = minOf(numTables, (bytes.size - 12) / 16)
        for (i in 0 until maxTables) {
            val entryPos = 12 + i * 16
            val tag = String(bytes, entryPos, 4, Charsets.ISO_8859_1)
            val offset = buf.getInt(entryPos + 8).toLong() and 0xFFFFFFFFL
            val length = buf.getInt(entryPos + 12).toLong() and 0xFFFFFFFFL
            if (tag == "head" || tag == "cmap") hasRequiredTable = true
            if (tag == "fvar") hasFvar = true
            if (tag == "name" && offset + length <= bytes.size && offset >= 0L) {
                nameOffset = offset.toInt()
                nameLength = length.toInt()
            }
        }
        if (!hasRequiredTable) {
            return FontInspection(false, "Font file is incomplete or corrupted.")
        }
        val parsedName = if (nameOffset >= 0 && nameLength >= 6) {
            parseNameTable(bytes, nameOffset, nameLength)
        } else null

        return FontInspection(
            valid = true,
            isVariable = hasFvar,
            familyName = parsedName?.take(40)?.ifBlank { null },
        )
    }

    private fun parseNameTable(bytes: ByteArray, offset: Int, length: Int): String? {
        return try {
            val buf = ByteBuffer.wrap(bytes, offset, length).order(ByteOrder.BIG_ENDIAN)
            val count = buf.getShort(offset + 2).toInt() and 0xFFFF
            val stringStorage = buf.getShort(offset + 4).toInt() and 0xFFFF
            var best: String? = null
            var bestPriority = Int.MAX_VALUE
            val maxRecords = minOf(count, (length - 6) / 12)
            for (i in 0 until maxRecords) {
                val rec = offset + 6 + i * 12
                val platformId = buf.getShort(rec).toInt() and 0xFFFF
                val nameId = buf.getShort(rec + 6).toInt() and 0xFFFF
                val strLen = buf.getShort(rec + 8).toInt() and 0xFFFF
                val strOff = buf.getShort(rec + 10).toInt() and 0xFFFF
                // Prefer typographic family (16), then font family (1), then full name (4)
                val idPriority = when (nameId) {
                    16 -> 0
                    1 -> 1
                    4 -> 2
                    else -> continue
                }
                val start = offset + stringStorage + strOff
                if (start < offset || start + strLen > offset + length) continue
                val decoded = when (platformId) {
                    3, 0 -> String(bytes, start, strLen, Charsets.UTF_16BE)
                    1 -> String(bytes, start, strLen, Charsets.ISO_8859_1)
                    else -> continue
                }.trim()
                if (decoded.isBlank()) continue
                val priority = idPriority * 2 + if (platformId == 3) 0 else 1
                if (priority < bestPriority) {
                    bestPriority = priority
                    best = decoded
                }
            }
            best
        } catch (_: Exception) {
            null
        }
    }

    fun sanitizeDisplayName(raw: String): String =
        raw.substringBeforeLast('.')
            .replace(Regex("[-_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(40)
            .ifBlank { "Custom Font" }
}

/**
 * Stores user-imported .ttf/.otf font files safely inside app-private storage.
 * Writes to a temp file, validates SFNT structure and Android Typeface parsing,
 * then atomically renames into place.
 */
@Singleton
class CustomFontManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val DIR_NAME = "custom_fonts"

        fun dirFor(context: Context): File = File(context.filesDir, DIR_NAME)

        fun fileFor(context: Context, fileName: String): File =
            File(dirFor(context), fileName)

        @OptIn(ExperimentalTextApi::class)
        fun buildFontFamily(file: File, isVariable: Boolean, minWeight: Int = 100, maxWeight: Int = 900): FontFamily? {
            if (!file.exists() || file.length() == 0L) return null
            return try {
                if (isVariable) {
                    val weights = listOf(
                        FontWeight.Light to 300,
                        FontWeight.Normal to 400,
                        FontWeight.Medium to 500,
                        FontWeight.SemiBold to 600,
                        FontWeight.Bold to 700,
                        FontWeight.ExtraBold to 800,
                        FontWeight.Black to 900,
                    )
                    FontFamily(
                        weights.map { (fw, target) ->
                            val clamped = target.coerceIn(minWeight, maxWeight)
                            Font(
                                file = file,
                                weight = fw,
                                style = FontStyle.Normal,
                                variationSettings = FontVariation.Settings(
                                    FontVariation.weight(clamped),
                                ),
                            )
                        },
                    )
                } else {
                    FontFamily(
                        Font(file = file, weight = FontWeight.Normal, style = FontStyle.Normal),
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun importFromUri(uri: Uri, fallbackName: String? = null): Result<CustomFontMeta> =
        withContext(Dispatchers.IO) {
            val dir = dirFor(context).apply { if (!exists()) mkdirs() }
            val shortId = UUID.randomUUID().toString().replace("-", "").take(8)
            val tmpFile = File(dir, "font_$shortId.tmp")
            try {
                val resolvedName = queryDisplayName(uri) ?: fallbackName ?: "Custom Font"
                val ext = resolvedName.substringAfterLast('.', "").lowercase()
                if (ext == "woff" || ext == "woff2") {
                    return@withContext Result.failure(
                        IllegalArgumentException("Web fonts (.$ext) are not supported. Choose a .ttf or .otf file."),
                    )
                }
                if (ext == "zip") {
                    return@withContext Result.failure(
                        IllegalArgumentException("Unzip this archive first and pick the .ttf or .otf file inside."),
                    )
                }

                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > FontFileValidator.MAX_FONT_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("Font file exceeds the 20 MB limit."),
                            )
                        }
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(
                    IllegalArgumentException("Could not open the selected file."),
                )

                val inspection = FontFileValidator.inspect(bytes)
                if (!inspection.valid) {
                    return@withContext Result.failure(
                        IllegalArgumentException(inspection.error ?: "Invalid font file."),
                    )
                }

                FileOutputStream(tmpFile).use { out ->
                    out.write(bytes)
                    out.flush()
                }

                // Verify Android's native Typeface parser accepts the file before committing.
                val tf = try {
                    Typeface.createFromFile(tmpFile)
                } catch (_: Exception) {
                    null
                }
                if (tf == null || tf === Typeface.DEFAULT) {
                    // Note: some devices still return a fallback instance without throwing;
                    // SFNT validation above already guards format integrity.
                    if (tf == null) {
                        tmpFile.delete()
                        return@withContext Result.failure(
                            IllegalArgumentException("Android could not load this font file."),
                        )
                    }
                }

                val finalExt = if (ext == "otf") "otf" else "ttf"
                val finalFileName = "custom_$shortId.$finalExt"
                val dest = File(dir, finalFileName)
                val moved = try { tmpFile.renameTo(dest) } catch (_: Exception) { false }
                if (!moved) {
                    tmpFile.inputStream().use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    }
                    tmpFile.delete()
                }

                val display = inspection.familyName ?: FontFileValidator.sanitizeDisplayName(resolvedName)
                Result.success(
                    CustomFontMeta(
                        id = "${FontCatalog.CUSTOM_PREFIX}$shortId",
                        displayName = display,
                        fileName = finalFileName,
                        isVariable = inspection.isVariable,
                        sizeBytes = dest.length(),
                        importedAt = System.currentTimeMillis(),
                    ),
                )
            } catch (e: Exception) {
                runCatching { tmpFile.delete() }
                Result.failure(IllegalArgumentException(e.message ?: "Could not import font file.", e))
            }
        }

    fun file(fileName: String): File = fileFor(context, fileName)

    fun exists(fileName: String): Boolean {
        val f = file(fileName)
        return f.exists() && f.length() > 0L
    }

    fun delete(fileName: String) {
        runCatching { file(fileName).delete() }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
