/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ArscResourceResolverTest {

    @Test
    fun `resolves all launcher and splash icon paths from template resources arsc`() {
        val templateApk = File("../webtoapp-runtime/build/outputs/apk/release/webtoapp-runtime-release-unsigned.apk")
            .takeIf { it.exists() }
            ?: File("webtoapp-runtime/build/outputs/apk/release/webtoapp-runtime-release-unsigned.apk")
        if (!templateApk.exists()) return

        ZipFile(templateApk).use { zf ->
            val arsc = zf.getInputStream(zf.getEntry("resources.arsc")).readBytes()
            val resolved = ArscResourceResolver.resolveResourcePaths(
                arsc,
                setOf(
                    "ic_launcher",
                    "ic_launcher_round",
                    "ic_launcher_background",
                    "ic_launcher_foreground",
                    "splash_logo",
                ),
            )
            val keysFound = resolved.map { it.keyName }.toSet()
            assertTrue("Missing ic_launcher: $keysFound", "ic_launcher" in keysFound)
            assertTrue("Missing ic_launcher_round: $keysFound", "ic_launcher_round" in keysFound)
            assertTrue("Missing ic_launcher_background: $keysFound", "ic_launcher_background" in keysFound)
            assertTrue("Missing ic_launcher_foreground: $keysFound", "ic_launcher_foreground" in keysFound)
            assertTrue("Missing splash_logo: $keysFound", "splash_logo" in keysFound)
            resolved.forEach { entry ->
                assertTrue("Resolved path ${entry.zipPath} missing from APK", zf.getEntry(entry.zipPath) != null)
            }
        }
    }
}
