/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin binary Android XML (AXML) rewriter for patching the compiled
 * `:webtoapp-runtime` AndroidManifest.xml on-device.
 *
 * Guarantees:
 * - Rewrites `package`, `versionCode`, `versionName`, `label`, `usesCleartextTraffic`,
 *   `screenOrientation`, `<meta-data>` values, all package-prefixed provider `authorities`,
 *   and package-derived permissions (e.g. `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`).
 * - Preserves fully-qualified component `android:name` class names under
 *   `com.frerox.webtoapp.template.*` so renaming `package` never breaks class loading.
 * - Strips unrequested `<uses-permission>` nodes so generated apps request minimal permissions.
 */
object BinaryAxmlPatcher {

    private const val TEMPLATE_PKG = "com.frerox.webtoapp.template"

    private const val CHUNK_AXML_FILE = 0x00080003
    private const val CHUNK_STRING_POOL = 0x001C0001
    private const val CHUNK_RESOURCE_MAP = 0x00080180
    private const val CHUNK_XML_START_NS = 0x00100100
    private const val CHUNK_XML_END_NS = 0x00100101
    private const val CHUNK_XML_START_TAG = 0x00100102
    private const val CHUNK_XML_END_TAG = 0x00100103
    private const val CHUNK_XML_TEXT = 0x00100104

    private const val TYPE_STRING = 0x03
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_BOOL = 0x12

    data class ManifestPatchConfig(
        val projectId: String,
        val appName: String,
        val packageId: String,
        val versionName: String,
        val versionCode: Int,
        val allowHttp: Boolean,
        val orientation: String, // AUTO | PORTRAIT | LANDSCAPE
        val remoteControlEnabled: Boolean,
        val remoteJsInjectionEnabled: Boolean,
        val allowedPermissions: Set<String>,
        val minSdkVersion: Int = 26,
        val targetSdkVersion: Int = 36,
    )

    private data class AxmlAttr(
        var nsIdx: Int,
        var nameIdx: Int,
        var rawValueIdx: Int,
        var valueType: Int,
        var valueData: Int,
    )

    private sealed interface XmlChunk {
        val rawType: Int
    }

    private data class GenericChunk(
        override val rawType: Int,
        val bytes: ByteArray,
    ) : XmlChunk

    private data class StartTagChunk(
        override val rawType: Int = CHUNK_XML_START_TAG,
        val lineNumber: Int,
        val commentIdx: Int,
        val nsIdx: Int,
        val nameIdx: Int,
        val attrStart: Int,
        val attrSize: Int,
        val idIndex: Int,
        val classIndex: Int,
        val styleIndex: Int,
        val attrs: MutableList<AxmlAttr>,
    ) : XmlChunk

    private data class EndTagChunk(
        override val rawType: Int = CHUNK_XML_END_TAG,
        val lineNumber: Int,
        val commentIdx: Int,
        val nsIdx: Int,
        val nameIdx: Int,
    ) : XmlChunk

    fun patch(axmlBytes: ByteArray, config: ManifestPatchConfig): ByteArray {
        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileMagic = buf.int
        require(fileMagic == CHUNK_AXML_FILE) { "Invalid AXML header: 0x${fileMagic.toString(16)}" }
        @Suppress("UNUSED_VARIABLE")
        val totalSize = buf.int

        // Parse StringPool
        val spPos = buf.position()
        val spType = buf.int
        require(spType == CHUNK_STRING_POOL) { "Expected StringPool chunk" }
        val spSize = buf.int
        val stringCount = buf.int
        val styleCount = buf.int
        val spFlags = buf.int
        val stringsStart = buf.int
        val stylesStart = buf.int
        val isUtf8 = (spFlags and 0x100) != 0

        val stringOffsets = IntArray(stringCount) { buf.int }
        val styleOffsets = IntArray(styleCount) { buf.int }
        val stringsBase = spPos + stringsStart
        val strings = MutableList(stringCount) { idx ->
            readPoolString(axmlBytes, stringsBase + stringOffsets[idx], isUtf8)
        }
        val stylesBytes = if (styleCount > 0 && stylesStart > 0) {
            val start = spPos + stylesStart
            val end = spPos + spSize
            axmlBytes.copyOfRange(start, end)
        } else {
            ByteArray(0)
        }
        buf.position(spPos + spSize)

        // Parse remaining chunks
        var resourceMapBytes: ByteArray? = null
        val chunks = mutableListOf<XmlChunk>()
        while (buf.hasRemaining()) {
            val cPos = buf.position()
            val cType = buf.int
            val cSize = buf.int
            when (cType) {
                CHUNK_RESOURCE_MAP -> {
                    buf.position(cPos)
                    val raw = ByteArray(cSize)
                    buf.get(raw)
                    resourceMapBytes = raw
                }
                CHUNK_XML_START_TAG -> {
                    val line = buf.int
                    val comment = buf.int
                    val ns = buf.int
                    val name = buf.int
                    val attrStart = buf.short.toInt() and 0xFFFF
                    val attrSize = buf.short.toInt() and 0xFFFF
                    val attrCount = buf.short.toInt() and 0xFFFF
                    val idIndex = buf.short.toInt() and 0xFFFF
                    val classIndex = buf.short.toInt() and 0xFFFF
                    val styleIndex = buf.short.toInt() and 0xFFFF
                    val attrs = MutableList(attrCount) {
                        val aNs = buf.int
                        val aName = buf.int
                        val aRaw = buf.int
                        val sizeAndZero = buf.short.toInt() and 0xFFFF
                        @Suppress("UNUSED_VARIABLE")
                        val res0 = buf.get()
                        val vType = buf.get().toInt() and 0xFF
                        val vData = buf.int
                        AxmlAttr(aNs, aName, aRaw, vType, vData)
                    }
                    chunks.add(
                        StartTagChunk(
                            lineNumber = line,
                            commentIdx = comment,
                            nsIdx = ns,
                            nameIdx = name,
                            attrStart = attrStart,
                            attrSize = attrSize,
                            idIndex = idIndex,
                            classIndex = classIndex,
                            styleIndex = styleIndex,
                            attrs = attrs,
                        )
                    )
                    buf.position(cPos + cSize)
                }
                CHUNK_XML_END_TAG -> {
                    val line = buf.int
                    val comment = buf.int
                    val ns = buf.int
                    val name = buf.int
                    chunks.add(EndTagChunk(lineNumber = line, commentIdx = comment, nsIdx = ns, nameIdx = name))
                    buf.position(cPos + cSize)
                }
                else -> {
                    buf.position(cPos)
                    val raw = ByteArray(cSize)
                    buf.get(raw)
                    chunks.add(GenericChunk(cType, raw))
                }
            }
        }

        fun internString(value: String): Int {
            val existing = strings.indexOf(value)
            if (existing >= 0) return existing
            strings.add(value)
            return strings.lastIndex
        }

        fun setStringAttr(attr: AxmlAttr, value: String) {
            val idx = internString(value)
            attr.rawValueIdx = idx
            attr.valueType = TYPE_STRING
            attr.valueData = idx
        }

        fun attrName(attr: AxmlAttr): String = strings.getOrElse(attr.nameIdx) { "" }
        fun attrString(attr: AxmlAttr): String? = when {
            attr.rawValueIdx >= 0 -> strings.getOrNull(attr.rawValueIdx)
            attr.valueType == TYPE_STRING -> strings.getOrNull(attr.valueData)
            else -> null
        }

        // Apply surgical edits + mark stripped <uses-permission> blocks
        val filteredChunks = mutableListOf<XmlChunk>()
        var skipDepth = 0
        for (chunk in chunks) {
            if (skipDepth > 0) {
                if (chunk is StartTagChunk) skipDepth++
                else if (chunk is EndTagChunk) skipDepth--
                continue
            }

            if (chunk is StartTagChunk) {
                val tag = strings.getOrElse(chunk.nameIdx) { "" }
                when (tag) {
                    "manifest" -> {
                        chunk.attrs.forEach { attr ->
                            when (attrName(attr)) {
                                "package" -> setStringAttr(attr, config.packageId)
                                "versionCode" -> {
                                    attr.rawValueIdx = -1
                                    attr.valueType = TYPE_INT_DEC
                                    attr.valueData = config.versionCode
                                }
                                "versionName" -> setStringAttr(attr, config.versionName)
                            }
                        }
                    }
                    "uses-sdk" -> {
                        val safeTarget = config.targetSdkVersion.coerceIn(26, 37)
                        val safeMin = config.minSdkVersion.coerceIn(26, safeTarget)
                        chunk.attrs.forEach { attr ->
                            when (attrName(attr)) {
                                "minSdkVersion" -> {
                                    attr.rawValueIdx = -1
                                    attr.valueType = TYPE_INT_DEC
                                    attr.valueData = safeMin
                                }
                                "targetSdkVersion" -> {
                                    attr.rawValueIdx = -1
                                    attr.valueType = TYPE_INT_DEC
                                    attr.valueData = safeTarget
                                }
                            }
                        }
                    }
                    "application" -> {
                        chunk.attrs.forEach { attr ->
                            when (attrName(attr)) {
                                "label" -> setStringAttr(attr, config.appName)
                                "usesCleartextTraffic" -> {
                                    attr.rawValueIdx = -1
                                    attr.valueType = TYPE_INT_BOOL
                                    attr.valueData = if (config.allowHttp) -1 else 0
                                }
                            }
                        }
                    }
                    "activity" -> {
                        val compName = chunk.attrs.firstOrNull { attrName(it) == "name" }?.let(::attrString)
                        if (compName == "$TEMPLATE_PKG.WebAppActivity") {
                            val orientationVal = when (config.orientation.uppercase()) {
                                "LANDSCAPE" -> 0
                                "PORTRAIT" -> 1
                                else -> -1
                            }
                            chunk.attrs.firstOrNull { attrName(it) == "screenOrientation" }?.let { attr ->
                                attr.rawValueIdx = -1
                                attr.valueType = TYPE_INT_DEC
                                attr.valueData = orientationVal
                            }
                        }
                    }
                    "provider" -> {
                        val compName = chunk.attrs.firstOrNull { attrName(it) == "name" }?.let(::attrString)
                        chunk.attrs.forEach { attr ->
                            if (attrName(attr) == "authorities") {
                                val current = attrString(attr).orEmpty()
                                if (current.startsWith(TEMPLATE_PKG)) {
                                    setStringAttr(attr, config.packageId + current.removePrefix(TEMPLATE_PKG))
                                }
                            }
                            if (attrName(attr) == "enabled" && compName == "$TEMPLATE_PKG.RemoteControlProvider") {
                                attr.rawValueIdx = -1
                                attr.valueType = TYPE_INT_BOOL
                                attr.valueData = if (config.remoteControlEnabled) -1 else 0
                            }
                        }
                    }
                    "permission" -> {
                        chunk.attrs.firstOrNull { attrName(it) == "name" }?.let { attr ->
                            val current = attrString(attr).orEmpty()
                            if (current.startsWith("$TEMPLATE_PKG.")) {
                                setStringAttr(attr, config.packageId + current.removePrefix(TEMPLATE_PKG))
                            }
                        }
                    }
                    "uses-permission" -> {
                        val nameAttr = chunk.attrs.firstOrNull { attrName(it) == "name" }
                        val permName = nameAttr?.let(::attrString).orEmpty()
                        if (permName.startsWith("$TEMPLATE_PKG.")) {
                            setStringAttr(nameAttr!!, config.packageId + permName.removePrefix(TEMPLATE_PKG))
                        } else if (permName.startsWith("android.permission.") &&
                            permName !in config.allowedPermissions
                        ) {
                            skipDepth = 1
                            continue
                        }
                    }
                    "meta-data" -> {
                        val metaName = chunk.attrs.firstOrNull { attrName(it) == "name" }?.let(::attrString)
                        val valAttr = chunk.attrs.firstOrNull { attrName(it) == "value" }
                        if (valAttr != null) {
                            when (metaName) {
                                "com.frerox.toolz.WEB_TO_APP_ID" -> setStringAttr(valAttr, config.projectId)
                                "com.frerox.toolz.WEB_TO_APP_REMOTE" -> setStringAttr(valAttr, config.remoteControlEnabled.toString())
                                "com.frerox.toolz.WEB_TO_APP_JS_INJECT" -> setStringAttr(valAttr, config.remoteJsInjectionEnabled.toString())
                            }
                        }
                    }
                }
            }
            filteredChunks.add(chunk)
        }

        // Rebuild StringPool + Body
        val newStringPoolBytes = buildStringPool(strings, styleCount, spFlags, isUtf8, stylesBytes)
        val bodyStream = ByteArrayOutputStream()
        resourceMapBytes?.let { bodyStream.write(it) }
        for (chunk in filteredChunks) {
            bodyStream.write(serializeChunk(chunk))
        }
        val bodyBytes = bodyStream.toByteArray()

        val totalOutSize = 8 + newStringPoolBytes.size + bodyBytes.size
        val out = ByteBuffer.allocate(totalOutSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(CHUNK_AXML_FILE)
        out.putInt(totalOutSize)
        out.put(newStringPoolBytes)
        out.put(bodyBytes)
        return out.array()
    }

    private fun readPoolString(data: ByteArray, offset: Int, isUtf8: Boolean): String {
        var pos = offset
        if (isUtf8) {
            // UTF-16 char count (1 or 2 bytes)
            val c1 = data[pos++].toInt() and 0xFF
            if ((c1 and 0x80) != 0) pos++
            // UTF-8 byte length (1 or 2 bytes)
            var byteLen = data[pos++].toInt() and 0xFF
            if ((byteLen and 0x80) != 0) {
                val low = data[pos++].toInt() and 0xFF
                byteLen = ((byteLen and 0x7F) shl 8) or low
            }
            return String(data, pos, byteLen, StandardCharsets.UTF_8)
        } else {
            var charLen = ((data[pos + 1].toInt() and 0xFF) shl 8) or (data[pos].toInt() and 0xFF)
            pos += 2
            if ((charLen and 0x8000) != 0) {
                val low = ((data[pos + 1].toInt() and 0xFF) shl 8) or (data[pos].toInt() and 0xFF)
                pos += 2
                charLen = ((charLen and 0x7FFF) shl 16) or low
            }
            return String(data, pos, charLen * 2, StandardCharsets.UTF_16LE)
        }
    }

    private fun buildStringPool(
        strings: List<String>,
        styleCount: Int,
        flags: Int,
        isUtf8: Boolean,
        stylesBytes: ByteArray,
    ): ByteArray {
        val strData = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        for (i in strings.indices) {
            offsets[i] = strData.size()
            val s = strings[i]
            if (isUtf8) {
                val utf16Len = s.length
                val utf8 = s.toByteArray(StandardCharsets.UTF_8)
                writeVarLenUtf8(strData, utf16Len)
                writeVarLenUtf8(strData, utf8.size)
                strData.write(utf8)
                strData.write(0)
            } else {
                val utf16 = s.toByteArray(StandardCharsets.UTF_16LE)
                val len = s.length
                if (len > 0x7FFF) {
                    val hi = (len ushr 16) or 0x8000
                    val lo = len and 0xFFFF
                    strData.write(hi and 0xFF)
                    strData.write((hi ushr 8) and 0xFF)
                    strData.write(lo and 0xFF)
                    strData.write((lo ushr 8) and 0xFF)
                } else {
                    strData.write(len and 0xFF)
                    strData.write((len ushr 8) and 0xFF)
                }
                strData.write(utf16)
                strData.write(0)
                strData.write(0)
            }
        }
        while (strData.size() % 4 != 0) strData.write(0)
        val rawStrBytes = strData.toByteArray()

        val headerSize = 28
        val offsetsSize = strings.size * 4 + styleCount * 4
        val stringsStart = headerSize + offsetsSize
        val stylesStart = if (stylesBytes.isNotEmpty()) stringsStart + rawStrBytes.size else 0
        val chunkSize = headerSize + offsetsSize + rawStrBytes.size + stylesBytes.size

        val out = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(CHUNK_STRING_POOL)
        out.putInt(chunkSize)
        out.putInt(strings.size)
        out.putInt(styleCount)
        out.putInt(flags)
        out.putInt(stringsStart)
        out.putInt(stylesStart)
        for (off in offsets) out.putInt(off)
        out.put(rawStrBytes)
        if (stylesBytes.isNotEmpty()) out.put(stylesBytes)
        return out.array()
    }

    private fun writeVarLenUtf8(out: ByteArrayOutputStream, len: Int) {
        if (len >= 0x80) {
            out.write(((len ushr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len and 0x7F)
        }
    }

    private fun serializeChunk(chunk: XmlChunk): ByteArray = when (chunk) {
        is GenericChunk -> chunk.bytes
        is EndTagChunk -> {
            val size = 24
            ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(CHUNK_XML_END_TAG)
                putInt(size)
                putInt(chunk.lineNumber)
                putInt(chunk.commentIdx)
                putInt(chunk.nsIdx)
                putInt(chunk.nameIdx)
            }.array()
        }
        is StartTagChunk -> {
            val size = 36 + chunk.attrs.size * 20
            ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(CHUNK_XML_START_TAG)
                putInt(size)
                putInt(chunk.lineNumber)
                putInt(chunk.commentIdx)
                putInt(chunk.nsIdx)
                putInt(chunk.nameIdx)
                putShort(chunk.attrStart.toShort())
                putShort(chunk.attrSize.toShort())
                putShort(chunk.attrs.size.toShort())
                putShort(chunk.idIndex.toShort())
                putShort(chunk.classIndex.toShort())
                putShort(chunk.styleIndex.toShort())
                for (a in chunk.attrs) {
                    putInt(a.nsIdx)
                    putInt(a.nameIdx)
                    putInt(a.rawValueIdx)
                    putShort(8.toShort())
                    put(0.toByte())
                    put(a.valueType.toByte())
                    putInt(a.valueData)
                }
            }.array()
        }
    }
}
