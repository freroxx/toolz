/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.shizuku.ShizukuShellExecutor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * Every swap is serialized on [swapMutex] and the effective icon is resolved
 * from persisted settings inside the lock, so a cold-start re-assert that
 * captured a stale preset can never overwrite a newer user pick, and two
 * rapid picks cannot interleave enables/disables. The `toolz_icon` prefs
 * mirror (read by notifications) is written only after the swap is verified,
 * and a swap that cannot reach exactly-one-enabled rolls back to the
 * previously enabled alias instead of stranding duplicates or zero icons.
 */
@Singleton
class LauncherIconManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val homeShortcutPinner: HomeShortcutPinner,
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

        fun isCircleAlias(alias: String?): Boolean =
            alias?.endsWith("_circle") == true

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
            // Accept both ".Icon_x" and flattened "pkg/.Icon_x" forms.
            val bare = (alias ?: "").substringAfterLast('/')
            val san = bare.removePrefix(".Icon_").removeSuffix("_circle")
            val id = san.replace('_', '-')
            return IconCatalog.find(id).id.takeIf { it == id } ?: DEFAULT_PRESET_ID
        }
    }

    private val swapMutex = Mutex()

    /** The icon a swap must actually produce, resolved from persisted settings. */
    private data class EffectiveIcon(
        val mirrorPresetId: String,
        val aliasPresetId: String,
        val circle: Boolean,
        val customPhoto: Boolean,
    )

    private data class SwapResult(val ok: Boolean, val keeperAlias: String?, val changed: Boolean)

    /**
     * Resolve inside [swapMutex]: persisted preset/shape/glass win over the
     * caller's snapshot (every caller persists before calling, so they agree;
     * the persisted values are the ones a racing cold-start re-assert may not
     * have seen yet). Liquid Glass owns the launcher tile while enabled —
     * the same rule the cold-start re-assert uses — and a custom photo whose
     * file is gone (e.g. a settings-only backup restore) heals back to the
     * default preset instead of pretending the photo is still there.
     */
    private suspend fun resolveEffective(requestedPresetId: String, requestedShape: String?): EffectiveIcon {
        val glass = try { settingsRepository.liquidGlassModeEnabled.first() } catch (_: Exception) { false }
        val storedPreset = try { settingsRepository.appIconPresetId.first() } catch (_: Exception) { null }
        val storedShape = try { settingsRepository.appIconShape.first() } catch (_: Exception) { null }
        val basePreset = storedPreset?.takeIf { it.isNotBlank() } ?: requestedPresetId
        val circle = isCircleShape(storedShape ?: requestedShape)
        if (glass) {
            return EffectiveIcon(IconCatalog.LIQUID_GLASS_ID, IconCatalog.LIQUID_GLASS_ID, circle, customPhoto = false)
        }
        if (basePreset == IconCatalog.CUSTOM_ID) {
            if (CustomIconManager.exists(context)) {
                return EffectiveIcon(IconCatalog.CUSTOM_ID, DEFAULT_PRESET_ID, circle, customPhoto = true)
            }
            try { settingsRepository.setAppIconPresetId(DEFAULT_PRESET_ID) } catch (_: Exception) { }
            try { settingsRepository.setAppIconCustomPath(null) } catch (_: Exception) { }
            return EffectiveIcon(DEFAULT_PRESET_ID, DEFAULT_PRESET_ID, circle, customPhoto = false)
        }
        val canonical = IconCatalog.find(basePreset).id
        return EffectiveIcon(canonical, canonical, circle, customPhoto = false)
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
        swapMutex.withLock {
            val effective = resolveEffective(presetId, shape)
            val target = aliasName(effective.aliasPresetId, if (effective.circle) "CIRCLE" else "OCTAGON")
            val result = applyTargetAlias(target, executor)
            result.keeperAlias?.let { keeper ->
                writeMirrorFor(effective, keeper)
            }
            if (result.changed) {
                try { com.frerox.toolz.util.IconChangeBus.notifyChanged() } catch (_: Exception) { }
            }
            result.ok
        }
    }

    /**
     * Mirror the *verified* keeper alias into `toolz_icon` prefs (read by
     * notifications). Custom photo keeps its CUSTOM_ID marker so in-app
     * surfaces can still distinguish it; the keeper alias is the fallback tile.
     */
    private fun writeMirrorFor(effective: EffectiveIcon, keeperAlias: String) {
        val mirrorPreset = if (effective.customPhoto) {
            IconCatalog.CUSTOM_ID
        } else {
            presetIdForAlias(keeperAlias)
        }
        val body = if (effective.customPhoto) {
            IconCatalog.find(DEFAULT_PRESET_ID).bodyStart
        } else {
            IconCatalog.find(mirrorPreset).bodyStart
        }
        try {
            context.getSharedPreferences("toolz_icon", Context.MODE_PRIVATE).edit()
                .putString("preset_id", mirrorPreset)
                .putString("shape", if (isCircleAlias(keeperAlias)) "CIRCLE" else "OCTAGON")
                .putInt("body_argb", body.toInt())
                .commit()
        } catch (_: Exception) { }
    }

    /**
     * Custom device photo: there is no manifest alias for it, so the launcher
     * keeps the nearest built-in alias enabled while every in-app surface
     * (marks, widgets, notification art via the mirrored prefs below) renders
     * the photo. Returns false when no photo file exists (caller falls back).
     */
    suspend fun applyCustomPhoto(shape: String? = null): Boolean = withContext(Dispatchers.IO) {
        if (!CustomIconManager.exists(context)) return@withContext false
        swapMutex.withLock {
            val effective = resolveEffective(IconCatalog.CUSTOM_ID, shape)
            val target = aliasName(effective.aliasPresetId, if (effective.circle) "CIRCLE" else "OCTAGON")
            val result = applyTargetAlias(target, executor = null)
            result.keeperAlias?.let { keeper -> writeMirrorFor(effective, keeper) }
            if (result.changed) {
                try { com.frerox.toolz.util.IconChangeBus.notifyChanged() } catch (_: Exception) { }
            }
            // A replaced photo must re-render an already-pinned custom tile.
            try { homeShortcutPinner.refreshCustomPhotoPin() } catch (_: Exception) { }
            result.ok
        }
    }

    /**
     * Swap the enabled alias with verification at both steps.
     *
     * Step 1 enables the target and reads state back. If the target cannot
     * be enabled, nothing else is touched: the currently enabled alias stays
     * enabled (or, when none is, the manifest default is rescued). This is
     * the case that used to strand the app with zero launcher icons, which
     * reads exactly like wiped data. Step 2 disables every other alias and
     * verifies each one. If any other alias cannot be disabled, the swap
     * rolls back (target disabled again, first other kept) so the launcher
     * still shows exactly one icon. Returns the verified keeper alias —
     * the target on success, the rollback/rescue alias on failure.
     */
    private suspend fun applyTargetAlias(
        target: String,
        executor: ShizukuShellExecutor?,
    ): SwapResult {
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

        suspend fun enableAlias(alias: String) {
            if (isEffectivelyEnabled(pm, pkg, alias)) return
            setViaPm(alias, enabled = true)
            if (!isEffectivelyEnabled(pm, pkg, alias)) {
                // Verification is the read-back after this; a binder `true`
                // alone never counts as proof.
                setViaPrivileged(alias, enabled = true)
            }
        }

        fun disableAliasVerified(alias: String): Boolean {
            if (isEffectivelyDisabled(pm, pkg, alias)) return true
            setViaPm(alias, enabled = false)
            return isEffectivelyDisabled(pm, pkg, alias)
        }

        suspend fun disableAlias(alias: String) {
            if (disableAliasVerified(alias)) return
            setViaPrivileged(alias, enabled = false)
        }

        fun enabledNow(): List<String> = all.filter { isEffectivelyEnabled(pm, pkg, it) }

        val initialKeeper = enabledNow().firstOrNull()

        enableAlias(target)
        if (!isEffectivelyEnabled(pm, pkg, target)) {
            val current = enabledNow()
            if (current.isEmpty()) {
                enableAlias(DEFAULT_ALIAS)
                val keeper = enabledNow().firstOrNull()
                return SwapResult(ok = false, keeperAlias = keeper, changed = keeper != null && keeper != initialKeeper)
            }
            val keeper = current.first()
            return SwapResult(ok = false, keeperAlias = keeper, changed = keeper != initialKeeper)
        }

        for (alias in all) {
            if (alias == target || isEffectivelyDisabled(pm, pkg, alias)) continue
            disableAlias(alias)
        }

        val remaining = enabledNow()
        if (remaining.size == 1 && remaining.first() == target) {
            return SwapResult(ok = true, keeperAlias = target, changed = target != initialKeeper)
        }
        if (remaining.isEmpty()) {
            enableAlias(DEFAULT_ALIAS)
            val keeper = enabledNow().firstOrNull()
            return SwapResult(ok = false, keeperAlias = keeper, changed = keeper != null && keeper != initialKeeper)
        }

        // Duplicates survived (or an external toggle left extras): roll back
        // to the first non-target alias so exactly one tile remains.
        val keeperOther = remaining.firstOrNull { it != target }
        if (keeperOther != null) {
            disableAlias(target)
            for (alias in remaining) {
                if (alias != target && alias != keeperOther) disableAlias(alias)
            }
            val after = enabledNow()
            val keeper = after.singleOrNull() ?: after.firstOrNull()
            return SwapResult(ok = false, keeperAlias = keeper, changed = keeper != null && keeper != initialKeeper)
        }
        return SwapResult(ok = false, keeperAlias = remaining.firstOrNull(), changed = remaining.firstOrNull() != initialKeeper)
    }
}
