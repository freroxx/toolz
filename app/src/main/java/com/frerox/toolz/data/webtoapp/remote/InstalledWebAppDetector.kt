/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.remote

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class DetectedWebApp(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val projectId: String,
    val remoteEnabled: Boolean,
    val jsInjectionEnabled: Boolean,
    val icon: Drawable?,
)

/**
 * Detects installed Web-to-App APKs using a targeted `<queries>` intent
 * (`com.frerox.toolz.ACTION_WEB_TO_APP_HOST`) without relying on `QUERY_ALL_PACKAGES`.
 */
@Singleton
class InstalledWebAppDetector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        const val ACTION_WEB_TO_APP_HOST = "com.frerox.toolz.ACTION_WEB_TO_APP_HOST"
    }

    suspend fun detectInstalledApps(): List<DetectedWebApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(ACTION_WEB_TO_APP_HOST)
        val flags = PackageManager.MATCH_DEFAULT_ONLY or PackageManager.GET_META_DATA

        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, flags)
        }

        resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            try {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_META_DATA)
                }
                val meta = pkgInfo.applicationInfo?.metaData
                val marker = meta?.getString("com.frerox.toolz.WEB_TO_APP")
                    ?: meta?.getInt("com.frerox.toolz.WEB_TO_APP", 0)?.toString()
                if (marker != "1") return@mapNotNull null

                val appLabel = pkgInfo.applicationInfo?.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
                val icon = runCatching { pkgInfo.applicationInfo?.loadIcon(pm) }.getOrNull()

                DetectedWebApp(
                    packageName = pkg,
                    appName = appLabel,
                    versionName = pkgInfo.versionName ?: "1.0.0",
                    versionCode = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pkgInfo),
                    projectId = meta?.getString("com.frerox.toolz.WEB_TO_APP_ID").orEmpty(),
                    remoteEnabled = meta?.getString("com.frerox.toolz.WEB_TO_APP_REMOTE") == "true",
                    jsInjectionEnabled = meta?.getString("com.frerox.toolz.WEB_TO_APP_JS_INJECT") == "true",
                    icon = icon,
                )
            } catch (_: Exception) {
                null
            }
        }.distinctBy { it.packageName }
    }
}
