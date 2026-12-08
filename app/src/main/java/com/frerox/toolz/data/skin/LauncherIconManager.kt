/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Switches the launcher icon by enabling exactly one `.Icon_*`
 * activity-alias and disabling the rest (PackageManager component toggle).
 * MainActivity itself carries no LAUNCHER filter — the aliases are the
 * only home-screen entry points, so there is never a duplicate icon.
 *
 * Each preset ships two baked tiles: the octagon mark (`.Icon_<san>`) and the
 * circle mark (`.Icon_<san>_circle`). [shape] picks the variant, so Circle
 * genuinely reshapes the home-screen tile instead of being in-app only.
 */
@Singleton
class LauncherIconManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shizukuExecutor: Lazy<ShizukuShellExecutor>,
) {
    companion object {
        const val DEFAULT_PRESET_ID = IconCatalog.DEFAULT_ID
        private val DEFAULT_ALIAS = ".Icon_${DEFAULT_PRESET_ID.replace('-', '_')}"

        /** Alias suffix per preset id (mirrors the manifest `.Icon_<san>` names). */
        fun aliasSuffix(presetId: String): String =
            IconCatalog.find(presetId).id.replace('-', '_')

        fun isCircleShape(shape: String?): Boolean =
            IconShape.parse(shape) == IconShape.CIRCLE

        fun aliasName(presetId: String, shape: String? = null): String =
            ".Icon_${aliasSuffix(presetId)}${if (isCircleShape(shape)) "_circle" else ""}"

        fun allAliasNames(): List<String> =
            IconCatalog.BUILT_IN.flatMap {
                val san = it.id.replace('-', '_')
                listOf(".Icon_$san", ".Icon_${san}_circle")
            }.distinct()

        private fun isEffectivelyEnabled(pm: PackageManager, pkg: String, alias: String): Boolean {
            val state = try {
                pm.getComponentEnabledSetting(ComponentName(pkg, pkg + alias))
            } catch (_: Exception) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && alias == DEFAULT_ALIAS)
        }

        private fun isEffectivelyDisabled(pm: PackageManager, pkg: String, alias: String): Boolean {
            val state = try {
                pm.getComponentEnabledSetting(ComponentName(pkg, pkg + alias))
            } catch (_: Exception) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
            return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && alias != DEFAULT_ALIAS)
        }

        /** Ground truth for notifications: which tile alias is currently enabled. */
        fun enabledAlias(context: Context): String? = try {
            val pm = context.packageManager
            val pkg = context.packageName
            allAliasNames().firstOrNull { isEffectivelyEnabled(pm, pkg, it) }
        } catch (_: Exception) { null }

        /** Preset id behind an alias name (`.Icon_grape_haze_circle` -> `grape-haze`). */
        fun presetIdForAlias(alias: String?): String {
            val san = (alias ?: "").removePrefix(".Icon_").removeSuffix("_circle")
            val id = san.replace('_', '-')
            return IconCatalog.find(id).id.takeIf { it == id } ?: DEFAULT_PRESET_ID
        }
    }

    /** Enable the alias for [presetId] + [shape], immediately disabling every other alias. */
    suspend fun apply(presetId: String, shape: String? = null) = withContext(Dispatchers.IO) {
        val spec = IconCatalog.find(presetId)
        try {
            context.getSharedPreferences("toolz_icon", Context.MODE_PRIVATE).edit()
                .putString("preset_id", spec.id)
                .putString("shape", if (isCircleShape(shape)) "CIRCLE" else "OCTAGON")
                .putInt("body_argb", spec.bodyStart.toInt())
                .apply()
        } catch (_: Exception) { }

        applyTargetAlias(aliasName(presetId, shape))
        try { com.frerox.toolz.util.IconChangeBus.notifyChanged() } catch (_: Exception) { }
    }

    /** Re-assert the persisted preset + shape (boot, update, cold start). */
    suspend fun ensureApplied(presetId: String, shape: String? = null) = apply(presetId, shape)

    /**
     * Force-apply the launcher icon using Shizuku / Sui / Root shell (`pm enable`,
     * `pm disable`, and restarting the default launcher to flush icon-pack caches).
     */
    suspend fun forceApplyWithPrivileged(presetId: String, shape: String? = null): Boolean = withContext(Dispatchers.IO) {
        apply(presetId, shape)
        val exec = shizukuExecutor.get()
        if (!exec.ensureService()) return@withContext false

        val pkg = context.packageName
        val target = aliasName(presetId, shape)
        val all = allAliasNames()

        val enableRes = exec.executeForResult("pm enable $pkg/$pkg$target")
        val disableCmds = all
            .filter { it != target }
            .joinToString(" ; ") { "pm disable $pkg/$pkg$it" }
        if (disableCmds.isNotEmpty()) {
            exec.executeForResult(disableCmds, timeoutMs = 12_000)
        }

        // Flush default launcher cache so icon-pack overrides / stale tiles update immediately.
        val launcherPkg = try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        } catch (_: Exception) { null }
        if (!launcherPkg.isNullOrBlank() && launcherPkg != pkg) {
            exec.executeForResult("am force-stop $launcherPkg")
        }

        enableRes.isSuccess
    }

    /**
     * Custom device photo: there is no manifest alias for it, so the launcher
     * keeps the nearest built-in alias enabled while every in-app surface
     * (marks, widgets, notification art via the mirrored prefs below) renders
     * the photo. Returns false when no photo file exists (caller falls back).
     */
    suspend fun applyCustomPhoto(shape: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (!CustomIconManager.exists(context)) return@withContext false
        val fallback = DEFAULT_PRESET_ID
        try {
            context.getSharedPreferences("toolz_icon", Context.MODE_PRIVATE).edit()
                .putString("preset_id", IconCatalog.CUSTOM_ID)
                .putString("shape", if (isCircleShape(shape)) "CIRCLE" else "OCTAGON")
                .putInt("body_argb", IconCatalog.find(fallback).bodyStart.toInt())
                .apply()
        } catch (_: Exception) { }

        applyTargetAlias(aliasName(fallback, shape))
        try { com.frerox.toolz.util.IconChangeBus.notifyChanged() } catch (_: Exception) { }
        true
    }

    private fun applyTargetAlias(target: String) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val all = allAliasNames()

            // Always enable the new target alias FIRST so at least one LAUNCHER entry exists.
            if (!isEffectivelyEnabled(pm, pkg, target)) {
                try {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, pkg + target),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                } catch (_: Exception) { }
            }

            // Immediately disable every other alias so two launcher icons NEVER coexist.
            for (alias in all) {
                if (alias != target && !isEffectivelyDisabled(pm, pkg, alias)) {
                    try {
                        pm.setComponentEnabledSetting(
                            ComponentName(pkg, pkg + alias),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    } catch (_: Exception) { }
                }
            }
        } catch (_: Exception) { }
    }
}
