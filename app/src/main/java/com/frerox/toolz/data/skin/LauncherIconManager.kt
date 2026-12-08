/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
 *
 * To prevent Android's ActivityManager from closing the foreground app when
 * its active LAUNCHER alias is disabled, we enable the new alias immediately
 * and defer disabling old aliases until the process moves to background
 * (`ON_STOP`).
 */
@Singleton
class LauncherIconManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pendingCleanupTarget: String? = null

    @Volatile
    private var lifecycleObserverRegistered = false

    private val backgroundCleanupObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            val target = pendingCleanupTarget ?: return
            pendingCleanupTarget = null
            scope.launch {
                disableNonTargetAliases(target)
            }
        }
    }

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

    /** Enable the alias for [presetId] + [shape], deferring old alias removal if foregrounded. */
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

    private suspend fun applyTargetAlias(target: String) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val all = allAliasNames()

            val alreadyClean = isEffectivelyEnabled(pm, pkg, target) &&
                all.all { it == target || isEffectivelyDisabled(pm, pkg, it) }
            if (alreadyClean) {
                pendingCleanupTarget = null
                return
            }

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

            // Check if any non-target alias still needs to be disabled.
            val needsDisable = all.any { it != target && !isEffectivelyDisabled(pm, pkg, it) }
            if (!needsDisable) {
                pendingCleanupTarget = null
                return
            }

            val isForeground = withContext(Dispatchers.Main.immediate) {
                runCatching {
                    ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                }.getOrDefault(true)
            }

            if (isForeground) {
                // Defer disabling the old launcher alias until the user leaves the app,
                // preventing ActivityManager from closing the active task mid-session.
                pendingCleanupTarget = target
                ensureLifecycleObserverRegistered()
            } else {
                pendingCleanupTarget = null
                disableNonTargetAliases(target)
            }
        } catch (_: Exception) { }
    }

    private suspend fun ensureLifecycleObserverRegistered() {
        if (lifecycleObserverRegistered) return
        withContext(Dispatchers.Main.immediate) {
            if (!lifecycleObserverRegistered) {
                try {
                    ProcessLifecycleOwner.get().lifecycle.addObserver(backgroundCleanupObserver)
                    lifecycleObserverRegistered = true
                } catch (_: Exception) { }
            }
        }
    }

    private fun disableNonTargetAliases(target: String) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            for (alias in allAliasNames()) {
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
