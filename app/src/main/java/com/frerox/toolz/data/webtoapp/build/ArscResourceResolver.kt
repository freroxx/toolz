/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Parses compiled `resources.arsc` to resolve resource keys (e.g. `ic_launcher`,
 * `ic_launcher_round`, `ic_launcher_background`, `ic_launcher_foreground`,
 * `splash_logo`) to their actual ZIP entry paths inside `webtoapp_template.apk`,
 * even when AGP resource optimization shortens `res/...` filenames.
 */
object ArscResourceResolver {

    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201
    private const val TYPE_STRING = 0x03
    private const val FLAG_COMPLEX = 0x0001

    data class ResolvedEntry(
        val keyName: String,
        val density: Int,
        val zipPath: String,
    )

    fun resolveResourcePaths(
        arscBytes: ByteArray,
        targetKeys: Set<String>,
    ): List<ResolvedEntry> {
        val buf = ByteBuffer.wrap(arscBytes).order(ByteOrder.LITTLE_ENDIAN)
        val type = buf.short.toInt() and 0xFFFF
        val headerSize = buf.short.toInt() and 0xFFFF
        val totalSize = buf.int
        if (type != RES_TABLE_TYPE) return emptyList()
        @Suppress("UNUSED_VARIABLE")
        val packageCount = buf.int
        buf.position(headerSize)

        var globalStrings: List<String> = emptyList()
        val results = mutableListOf<ResolvedEntry>()

        while (buf.position() < totalSize && buf.remaining() >= 8) {
            val cPos = buf.position()
            val cType = buf.short.toInt() and 0xFFFF
            val cHeaderSize = buf.short.toInt() and 0xFFFF
            val cSize = buf.int
            if (cSize <= 0 || cPos + cSize > totalSize) break

            when (cType) {
                RES_STRING_POOL_TYPE -> {
                    globalStrings = readStringPool(arscBytes, cPos)
                }
                RES_TABLE_PACKAGE_TYPE -> {
                    val pkgEnd = cPos + cSize
                    buf.int // pkgId
                    buf.position(cPos + 12 + 256) // skip name[256] (char16_t[128])
                    val typeStringsRel = buf.int
                    buf.int // lastPublicType
                    val keyStringsRel = buf.int

                    val keyStrings = if (keyStringsRel > 0) {
                        readStringPool(arscBytes, cPos + keyStringsRel)
                    } else emptyList()

                    // Advance past header + typeStrings + keyStrings to sub-chunks
                    var subPos = cPos + cHeaderSize
                    if (typeStringsRel > 0 && typeStringsRel >= cHeaderSize) {
                        subPos = cPos + typeStringsRel
                    }
                    buf.position(subPos)
                    while (buf.position() < pkgEnd && buf.remaining() >= 8) {
                        val sPos = buf.position()
                        val sType = buf.short.toInt() and 0xFFFF
                        val sHeaderSize = buf.short.toInt() and 0xFFFF
                        val sSize = buf.int
                        if (sSize <= 0 || sPos + sSize > pkgEnd) break

                        if (sType == RES_TABLE_TYPE_TYPE) {
                            parseTypeChunk(
                                arscBytes = arscBytes,
                                chunkPos = sPos,
                                headerSize = sHeaderSize,
                                globalStrings = globalStrings,
                                keyStrings = keyStrings,
                                targetKeys = targetKeys,
                                out = results,
                            )
                        }
                        buf.position(sPos + sSize)
                    }
                }
            }
            buf.position(cPos + cSize)
        }
        return results
    }

    private fun parseTypeChunk(
        arscBytes: ByteArray,
        chunkPos: Int,
        headerSize: Int,
        globalStrings: List<String>,
        keyStrings: List<String>,
        targetKeys: Set<String>,
        out: MutableList<ResolvedEntry>,
    ) {
        val buf = ByteBuffer.wrap(arscBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(chunkPos + 8)
        buf.get() // typeId
        buf.get() // res0
        buf.short // res1
        val entryCount = buf.int
        val entriesStart = buf.int

        // ResTable_config starts at chunkPos + 20; density (uint16) is at offset 14 inside ResTable_config
        val configPos = chunkPos + 20
        val density = if (headerSize >= 36) {
            buf.position(configPos + 14)
            buf.short.toInt() and 0xFFFF
        } else 0

        val offsetsPos = chunkPos + headerSize
        val entriesBase = chunkPos + entriesStart
        buf.position(offsetsPos)
        val entryOffsets = IntArray(entryCount) { buf.int }

        for (i in 0 until entryCount) {
            val relOff = entryOffsets[i]
            if (relOff == -1) continue
            val ePos = entriesBase + relOff
            if (ePos + 8 > arscBytes.size) continue

            buf.position(ePos)
            val entrySize = buf.short.toInt() and 0xFFFF
            val flags = buf.short.toInt() and 0xFFFF
            val keyIdx = buf.int
            if ((flags and FLAG_COMPLEX) != 0) continue

            val keyName = keyStrings.getOrNull(keyIdx) ?: continue
            if (keyName !in targetKeys) continue

            val valPos = ePos + entrySize
            if (valPos + 8 > arscBytes.size) continue
            buf.position(valPos)
            buf.short // valueSize
            buf.get() // res0
            val dataType = buf.get().toInt() and 0xFF
            val data = buf.int
            if (dataType == TYPE_STRING) {
                val path = globalStrings.getOrNull(data) ?: continue
                if (path.startsWith("res/") && !path.endsWith(".xml")) {
                    out.add(ResolvedEntry(keyName, density, path))
                }
            }
        }
    }

    private fun readStringPool(data: ByteArray, pos: Int): List<String> {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(pos)
        val type = buf.short.toInt() and 0xFFFF
        buf.short // headerSize
        buf.int // chunkSize
        if (type != RES_STRING_POOL_TYPE) return emptyList()

        val stringCount = buf.int
        buf.int // styleCount
        val flags = buf.int
        val stringsStart = buf.int
        buf.int // stylesStart
        val isUtf8 = (flags and 0x100) != 0
        val offsets = IntArray(stringCount) { buf.int }
        val base = pos + stringsStart

        return List(stringCount) { i ->
            var p = base + offsets[i]
            if (isUtf8) {
                if ((data[p++].toInt() and 0x80) != 0) p++
                var bLen = data[p++].toInt() and 0xFF
                if ((bLen and 0x80) != 0) {
                    bLen = ((bLen and 0x7F) shl 8) or (data[p++].toInt() and 0xFF)
                }
                String(data, p, bLen, StandardCharsets.UTF_8)
            } else {
                var cLen = ((data[p + 1].toInt() and 0xFF) shl 8) or (data[p].toInt() and 0xFF)
                p += 2
                if ((cLen and 0x8000) != 0) {
                    val lo = ((data[p + 1].toInt() and 0xFF) shl 8) or (data[p].toInt() and 0xFF)
                    p += 2
                    cLen = ((cLen and 0x7FFF) shl 16) or lo
                }
                String(data, p, cLen * 2, StandardCharsets.UTF_16LE)
            }
        }
    }
}
