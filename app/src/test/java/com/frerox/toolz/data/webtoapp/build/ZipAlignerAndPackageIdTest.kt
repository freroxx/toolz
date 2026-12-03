/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import com.frerox.toolz.data.webtoapp.PackageIdValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class ZipAlignerAndPackageIdTest {

    @Test
    fun `packageId validator rejects template and toolz ids`() {
        assertFalse(PackageIdValidator.isValid("com.frerox.webtoapp.template"))
        assertFalse(PackageIdValidator.isValid("com.frerox.toolz"))
        assertFalse(PackageIdValidator.isValid("invalid"))
        assertTrue(PackageIdValidator.isValid("com.example.myapp"))
        assertEquals("com.toolz.webapp.myportal", PackageIdValidator.deriveFromAppName("My Portal!"))
    }

    @Test
    fun `zipAligner keeps resources arsc stored and 4-byte aligned`() {
        val tmp = File.createTempFile("aligned_test", ".apk")
        try {
            val entries = listOf(
                ApkEntryData("AndroidManifest.xml", ByteArray(111) { 1 }, stored = false),
                ApkEntryData("resources.arsc", ByteArray(256) { 2 }, stored = true),
                ApkEntryData("assets/webtoapp_config.json", "{}".toByteArray(), stored = true),
            )
            ZipAligner.writeAlignedApk(tmp, entries)

            ZipFile(tmp).use { zf ->
                val arsc = zf.getEntry("resources.arsc")
                assertEquals(ZipEntry.STORED, arsc.method)
            }

            // Locate local file header for resources.arsc and verify data start % 4 == 0
            val bytes = tmp.readBytes()
            val marker = "resources.arsc".toByteArray()
            val idx = findBytes(bytes, marker)
            assertTrue("resources.arsc header not found", idx > 30)
            val lfhOffset = idx - 30
            val buf = ByteBuffer.wrap(bytes, lfhOffset, 30).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(0x04034B50, buf.int)
            buf.position(lfhOffset + 26)
            val nameLen = buf.short.toInt() and 0xFFFF
            val extraLen = buf.short.toInt() and 0xFFFF
            val dataStart = lfhOffset + 30 + nameLen + extraLen
            assertEquals("resources.arsc data must be 4-byte aligned", 0, dataStart % 4)
        } finally {
            tmp.delete()
        }
    }

    private fun findBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
