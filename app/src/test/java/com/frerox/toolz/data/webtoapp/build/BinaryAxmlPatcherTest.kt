/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipFile

class BinaryAxmlPatcherTest {

    @Test
    fun `patches package, authorities, metadata, and strips unrequested permissions`() {
        val templateApk = File("../webtoapp-runtime/build/outputs/apk/release/webtoapp-runtime-release-unsigned.apk")
            .takeIf { it.exists() }
            ?: File("webtoapp-runtime/build/outputs/apk/release/webtoapp-runtime-release-unsigned.apk")
        if (!templateApk.exists()) {
            // Template APK is produced by :webtoapp-runtime:assembleRelease; skip if not built yet.
            return
        }

        val rawManifest = ZipFile(templateApk).use { zf ->
            zf.getInputStream(zf.getEntry("AndroidManifest.xml")).readBytes()
        }

        val patched = BinaryAxmlPatcher.patch(
            rawManifest,
            BinaryAxmlPatcher.ManifestPatchConfig(
                projectId = "proj-123",
                appName = "Demo Portal",
                packageId = "com.custom.demoportal",
                versionName = "2.1.0",
                versionCode = 42,
                allowHttp = false,
                orientation = "PORTRAIT",
                remoteControlEnabled = true,
                remoteJsInjectionEnabled = false,
                allowedPermissions = setOf(
                    "android.permission.INTERNET",
                    "android.permission.ACCESS_NETWORK_STATE",
                ),
            ),
        )

        val strings = extractStringPool(patched)
        assertTrue("Expected new package ID in string pool", "com.custom.demoportal" in strings)
        assertTrue("Expected new app name in string pool", "Demo Portal" in strings)
        assertTrue("Expected rewritten toolzremote authority", "com.custom.demoportal.toolzremote" in strings)
        assertTrue("Expected rewritten fileprovider authority", "com.custom.demoportal.fileprovider" in strings)
        assertTrue(
            "Expected fully-qualified WebAppActivity preserved",
            "com.frerox.webtoapp.template.WebAppActivity" in strings,
        )
        assertTrue(
            "Expected fully-qualified RemoteControlProvider preserved",
            "com.frerox.webtoapp.template.RemoteControlProvider" in strings,
        )
        assertFalse(
            "Expected unrequested CAMERA permission node stripped",
            hasStartTagWithAttrString(patched, "uses-permission", "android.permission.CAMERA"),
        )
    }

    private fun extractStringPool(axml: ByteArray): List<String> {
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        buf.int // magic
        buf.int // size
        val spPos = buf.position()
        buf.int // spType
        buf.int // spSize
        val count = buf.int
        buf.int // styleCount
        val flags = buf.int
        val stringsStart = buf.int
        buf.int // stylesStart
        val isUtf8 = (flags and 0x100) != 0
        val offsets = IntArray(count) { buf.int }
        val base = spPos + stringsStart
        return List(count) { i ->
            var p = base + offsets[i]
            if (isUtf8) {
                if ((axml[p++].toInt() and 0x80) != 0) p++
                var bLen = axml[p++].toInt() and 0xFF
                if ((bLen and 0x80) != 0) bLen = ((bLen and 0x7F) shl 8) or (axml[p++].toInt() and 0xFF)
                String(axml, p, bLen, StandardCharsets.UTF_8)
            } else {
                val cLen = ((axml[p + 1].toInt() and 0xFF) shl 8) or (axml[p].toInt() and 0xFF)
                String(axml, p + 2, cLen * 2, StandardCharsets.UTF_16LE)
            }
        }
    }

    private fun hasStartTagWithAttrString(axml: ByteArray, tag: String, attrVal: String): Boolean {
        val strings = extractStringPool(axml)
        val buf = ByteBuffer.wrap(axml).order(ByteOrder.LITTLE_ENDIAN)
        buf.int; buf.int
        buf.int; val spSize = buf.int
        buf.position(8 + spSize)
        while (buf.hasRemaining()) {
            val pos = buf.position()
            val type = buf.int
            val size = buf.int
            if (type == 0x00100102) {
                buf.int; buf.int; buf.int
                val nameIdx = buf.int
                buf.short; buf.short
                val attrCount = buf.short.toInt() and 0xFFFF
                buf.short; buf.short; buf.short
                if (strings.getOrNull(nameIdx) == tag) {
                    repeat(attrCount) {
                        buf.int; buf.int
                        val rawIdx = buf.int
                        buf.short; buf.get(); buf.get(); val data = buf.int
                        if (strings.getOrNull(rawIdx) == attrVal || strings.getOrNull(data) == attrVal) {
                            return true
                        }
                    }
                }
            }
            buf.position(pos + size)
        }
        return false
    }
}
