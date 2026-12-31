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

package com.frerox.toolz.data.focus

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.frerox.toolz.service.FocusFlowAccessibilityService

/**
 * Reliable permission and accessibility checks that handle short (`pkg/.svc`) and full
 * (`pkg/pkg.svc`) flattened component names as well as OEM AccessibilityManager lag.
 */
object FocusPermissionChecks {

    fun isAccessibilityServiceEnabled(
        context: Context,
        serviceClass: Class<out AccessibilityService>,
    ): Boolean {
        val targetPackage = context.packageName
        val targetClassName = serviceClass.name

        try {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabledList = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            if (enabledList?.any { info ->
                    val si = info.resolveInfo?.serviceInfo
                    si != null && si.packageName == targetPackage && si.name == targetClassName
                } == true
            ) {
                return true
            }
        } catch (_: Exception) {
        }

        return try {
            val raw = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            if (raw.isBlank()) return false

            val expectedFull = "$targetPackage/$targetClassName"
            val expectedShort = if (targetClassName.startsWith("$targetPackage.")) {
                "$targetPackage/${targetClassName.removePrefix(targetPackage)}"
            } else {
                expectedFull
            }

            raw.split(':').any { entry ->
                val trimmed = entry.trim()
                if (trimmed.isEmpty()) return@any false
                if (trimmed.equals(expectedFull, ignoreCase = true) ||
                    trimmed.equals(expectedShort, ignoreCase = true)
                ) {
                    return@any true
                }
                val parsed = ComponentName.unflattenFromString(trimmed) ?: return@any false
                parsed.packageName == targetPackage && parsed.className == targetClassName
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isFocusAccessibilityEnabled(context: Context): Boolean {
        if (FocusEnforcementState.isAccessibilityServiceConnected) return true
        return isAccessibilityServiceEnabled(context, FocusFlowAccessibilityService::class.java)
    }

    fun canDrawOverlaysSafe(context: Context): Boolean = try {
        Settings.canDrawOverlays(context)
    } catch (_: Exception) {
        false
    }

    fun hasUsageStatsPermissionSafe(context: Context): Boolean = try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
}
