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

package com.frerox.toolz.data.livingframes

import java.io.InputStream

/**
 * Pure-JVM animated-image duration reader (GIF / animated WebP).
 *
 * AnimatedImageDrawable exposes no duration, so the importer samples a
 * fixed window unless it can learn the real loop length here. The input
 * is a user-picked GIF/WebP, typically well under 100 MB, so reading it
 * fully is acceptable; any failure yields null and the caller falls back
 * to its default sampling window.
 */
object AnimatedImageDuration {

    fun readDurationMs(input: InputStream?): Long? {
        val bytes = runCatching { input?.use { it.readBytes() } }.getOrNull() ?: return null
        if (bytes.size < 12) return null
        return when {
            startsWith(bytes, 0, "GIF87a") || startsWith(bytes, 0, "GIF89a") -> parseGif(bytes)
            startsWith(bytes, 0, "RIFF") && startsWith(bytes, 8, "WEBP") -> parseWebp(bytes)
            else -> null
        }
    }

    private fun parseGif(bytes: ByteArray): Long? {
        // Header (6) + Logical Screen Descriptor (7).
        var pos = 13
        val packed = bytes[10].toInt() and 0xFF
        if (packed and 0x80 != 0) {
            pos += 3 * (1 shl ((packed and 0x07) + 1))
        }
        var totalMs = 0L
        while (pos < bytes.size) {
            val marker = bytes[pos].toInt() and 0xFF
            when (marker) {
                0x3B -> break // trailer
                0x21 -> {
                    // Extension introducer, then a label, then sub-blocks.
                    if (pos + 1 >= bytes.size) break
                    val label = bytes[pos + 1].toInt() and 0xFF
                    val blockStart = pos + 2 // first sub-block size byte
                    if (label == 0xF9) {
                        // Graphic Control Extension: size byte (4), then
                        // packed, delay u16le, transparent-index, terminator.
                        // Delay (centiseconds) starts two bytes after the
                        // size byte (past the packed field); browsers floor
                        // delays under 2cs.
                        if (blockStart < bytes.size &&
                            (bytes[blockStart].toInt() and 0xFF) == 4 &&
                            blockStart + 3 < bytes.size
                        ) {
                            val delayCs = u16Le(bytes, blockStart + 2)
                            totalMs += maxOf(delayCs, 2) * 10L
                        }
                    }
                    pos = skipSubBlocks(bytes, blockStart)
                    if (pos < 0) break
                }
                0x2C -> {
                    // Image Descriptor: 9 bytes follow the marker
                    // (left/top/width/height u16le each, then packed).
                    if (pos + 9 >= bytes.size) break
                    val imagePacked = bytes[pos + 9].toInt() and 0xFF
                    pos += 10
                    if (imagePacked and 0x80 != 0) {
                        pos += 3 * (1 shl ((imagePacked and 0x07) + 1))
                    }
                    if (pos >= bytes.size) break
                    pos++ // LZW minimum code size
                    pos = skipSubBlocks(bytes, pos)
                    if (pos < 0) break
                }
                else -> break
            }
        }
        return totalMs.takeIf { it > 0L }
    }

    private fun parseWebp(bytes: ByteArray): Long? {
        var pos = 12 // after "RIFF" + size + "WEBP"
        var totalMs = 0L
        while (pos + 8 <= bytes.size) {
            val fourcc = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = u32Le(bytes, pos + 4)
            val payloadStart = pos + 8
            if (fourcc == "ANMF" && chunkSize >= 16L && payloadStart + 14 < bytes.size) {
                // Frame header (16 bytes): X(3) Y(3) Width-1(3) Height-1(3)
                // Duration(3) Flags(1); duration is 24-bit LE at +12.
                val durationMs = (bytes[payloadStart + 12].toInt() and 0xFF) or
                    ((bytes[payloadStart + 13].toInt() and 0xFF) shl 8) or
                    ((bytes[payloadStart + 14].toInt() and 0xFF) shl 16)
                totalMs += durationMs.toLong()
            }
            // "ANIM" and every other chunk are skipped by size; chunks are
            // padded to an even boundary.
            val next = payloadStart.toLong() + chunkSize + (chunkSize and 1L)
            if (next > Int.MAX_VALUE) break
            pos = next.toInt()
        }
        return totalMs.takeIf { it > 0L }
    }

    /** Skips a sub-block chain; returns the position past the terminator, or -1. */
    private fun skipSubBlocks(bytes: ByteArray, start: Int): Int {
        var pos = start
        while (pos < bytes.size) {
            val size = bytes[pos].toInt() and 0xFF
            pos++
            if (size == 0) return pos
            pos += size
            if (pos > bytes.size) return -1
        }
        return -1
    }

    private fun startsWith(bytes: ByteArray, offset: Int, prefix: String): Boolean {
        if (offset + prefix.length > bytes.size) return false
        for (i in prefix.indices) {
            if (bytes[offset + i] != prefix[i].code.toByte()) return false
        }
        return true
    }

    private fun u16Le(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32Le(bytes: ByteArray, offset: Int): Long =
        (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
}
