/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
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

    /** Enable the alias for [presetId] + [shape], immediately disabling every other alias. Verified. */
    suspend fun apply(presetId: String, shape: String? = null): Boolean =
        applyInternal(presetId, shape, executor = null)

    /** Re-assert the persisted preset + shape (boot, update, cold start). */
    suspend fun ensureApplied(presetId: String, shape: String? = null): Boolean =
        apply(presetId, shape)

    /**
     * Force-apply the launcher icon, with a privileged fallback.
     *
     * The in-process PackageManager toggle is tried first and the result is
     * verified by reading component state back. Only when that cannot be
     * verified does the Shizuku user-service binder toggle run (shell user,
     * still `DONT_KILL_APP`). The old shell variant ran `pm enable` /
     * `pm disable` plus `am force-stop <launcher>`: disabling the alias
     * hosting the foreground activity killed the task, and an interrupted
     * disable list left a duplicate icon. This path never kills the process,
     * never force-stops anything, and reports failure honestly instead of
     * the previous unconditional success.
     */
    suspend fun forceApplyWithPrivileged(
        presetId: String,
        shape: String? = null,
        executor: ShizukuShellExecutor? = null,
    ): Boolean = applyInternal(presetId, shape, executor)

    private suspend fun applyInternal(
        presetId: String,
        shape: String?,
        executor: ShizukuShellExecutor?,
    ): Boolean = withContext(Dispatchers.IO) {
        val spec = IconCatalog.find(presetId)
        try {
            context.getSharedPreferences("toolz_icon", Context.MODE_PRIVATE).edit()
                .putString("preset_id", spec.id)
                .putString("shape", if (isCircleShape(shape)) "CIRCLE" else "OCTAGON")
                .putInt("body_argb", spec.bodyStart.toInt())
                .apply()
        } catch (_: Exception) { }

        val ok = applyTargetAlias(aliasName(presetId, shape), executor)
        if (ok) {
            try { com.frerox.toolz.util.IconChangeBus.notifyChanged() } catch (_: Exception) { }
        }
        ok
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

        val ok = applyTargetAlias(aliasName(fallback, shape), executor = null)
        if (ok) {
            try { com.frerox.toolz.util.IconChangeBus.notifyChanged() } catch (_: Exception) { }
        }
        ok
    }

    /**
     * Swap the enabled alias with verification at both steps.
     *
     * Step 1 enables the target and reads state back. If the target cannot
     * be enabled, nothing else is touched: the currently enabled alias stays
     * enabled (or, when none is, the manifest default is rescued). This is
     * the case that used to strand the app with zero launcher icons, which
     * reads exactly like wiped data. Step 2 disables every other alias and
     * verifies each one. Returns true only when exactly the target is on.
     */
    private suspend fun applyTargetAlias(
        target: String,
        executor: ShizukuShellExecutor?,
    ): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val all = allAliasNames()

        fun setViaPm(alias: String, enabled: Boolean) {
            try {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, pkg + alias),
                    if (enabled) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP,
                )
            } catch (_: Exception) { }
        }

        suspend fun setViaPrivileged(alias: String, enabled: Boolean): Boolean {
            val exec = executor ?: return false
            val flat = ComponentName(pkg, pkg + alias).flattenToShortString()
            return exec.setComponentEnabledSetting(flat, enabled)
        }

        if (!isEffectivelyEnabled(pm, pkg, target)) {
            setViaPm(target, enabled = true)
            if (!isEffectivelyEnabled(pm, pkg, target)) {
                setViaPrivileged(target, enabled = true)
            }
        }
        if (!isEffectivelyEnabled(pm, pkg, target)) {
            val anyEnabled = all.any { isEffectivelyEnabled(pm, pkg, it) }
            if (!anyEnabled) {
                setViaPm(DEFAULT_ALIAS, enabled = true)
                if (!isEffectivelyEnabled(pm, pkg, DEFAULT_ALIAS)) {
                    setViaPrivileged(DEFAULT_ALIAS, enabled = true)
                }
            }
            return false
        }

        for (alias in all) {
            if (alias == target || isEffectivelyDisabled(pm, pkg, alias)) continue
            setViaPm(alias, enabled = false)
            if (!isEffectivelyDisabled(pm, pkg, alias)) {
                setViaPrivileged(alias, enabled = false)
            }
        }

        return isEffectivelyEnabled(pm, pkg, target) &&
            all.filter { it != target }.all { isEffectivelyDisabled(pm, pkg, it) }
    }
}
