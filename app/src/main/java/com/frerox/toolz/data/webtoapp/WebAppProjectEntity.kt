/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "web_app_projects")
data class WebAppProjectEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val appName: String,
    val packageId: String,
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val sourceMode: String = "URL", // URL | HTML_FILE | HTML_ZIP
    val sourceUrl: String = "",
    val localBundlePath: String = "",
    val entryFile: String = "index.html",
    val allowHttp: Boolean = false,
    val iconPath: String = "",
    val iconBgColorHex: String = "#2563EB",
    val primaryColorHex: String = "#2563EB",
    val splashColorHex: String = "#FFFFFF",
    val statusBarColorHex: String = "#2563EB",
    val navBarColorHex: String = "#FFFFFF",
    val lightStatusBar: Boolean = false,
    val showSplash: Boolean = true,
    val splashDurationMs: Long = 900L,
    val orientation: String = "AUTO", // AUTO | PORTRAIT | LANDSCAPE
    val immersiveMode: Boolean = false,
    val webViewConfigJson: String = "{}",
    val nativeFeaturesJson: String = "{}",
    val linkRulesJson: String = "{}",
    val remoteControlEnabled: Boolean = false,
    val remoteJsInjectionEnabled: Boolean = false,
    val lastBuiltApkPath: String = "",
    val lastBuiltApkSizeBytes: Long = 0L,
    val lastBuiltAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
