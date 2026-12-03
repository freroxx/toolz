/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes APK ZIP entries with proper 4-byte alignment for uncompressed (`STORED`)
 * entries — especially `resources.arsc` as required by Android 11+ (API 30+).
 */
object ZipAligner {

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            bytesWritten += len
        }
    }

    fun writeAlignedApk(
        outputFile: File,
        entries: List<ApkEntryData>,
    ) {
        outputFile.parentFile?.mkdirs()
        CountingOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { counter ->
            ZipOutputStream(counter).use { zos ->
                zos.setLevel(Deflater.DEFAULT_COMPRESSION)
                for (item in entries) {
                    // Strip any previous signature entries; apksig will add fresh v1/v2/v3 signatures.
                    if (item.name.startsWith("META-INF/") &&
                        (item.name.endsWith(".SF") || item.name.endsWith(".RSA") ||
                            item.name.endsWith(".DSA") || item.name.endsWith(".EC") ||
                            item.name == "META-INF/MANIFEST.MF")
                    ) {
                        continue
                    }

                    val isStored = item.stored || item.name == "resources.arsc"
                    val entry = ZipEntry(item.name)
                    if (isStored) {
                        entry.method = ZipEntry.STORED
                        entry.size = item.bytes.size.toLong()
                        entry.compressedSize = item.bytes.size.toLong()
                        val crc = CRC32().apply { update(item.bytes) }.value
                        entry.crc = crc

                        val nameLen = item.name.toByteArray(StandardCharsets.UTF_8).size
                        // Local file header is 30 bytes + nameLen + extraLen
                        val dataOffsetWithoutExtra = counter.bytesWritten + 30L + nameLen
                        val pad = ((4L - (dataOffsetWithoutExtra % 4L)) % 4L).toInt()
                        if (pad > 0) {
                            entry.extra = ByteArray(pad)
                        }
                    } else {
                        entry.method = ZipEntry.DEFLATED
                    }

                    zos.putNextEntry(entry)
                    zos.write(item.bytes)
                    zos.closeEntry()
                }
            }
        }
    }
}

data class ApkEntryData(
    val name: String,
    val bytes: ByteArray,
    val stored: Boolean = false,
)
