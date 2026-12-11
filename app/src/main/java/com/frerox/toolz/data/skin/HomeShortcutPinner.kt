/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.skin

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import androidx.core.content.pm.ShortcutManagerCompat
import com.frerox.toolz.MainActivity
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.shortcuts.ToolShortcutManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of a Home-screen pin request, so the UI can say what happened. */
sealed interface PinResult {
    object Pinned : PinResult
    object Updated : PinResult
    object Unsupported : PinResult
    object Failed : PinResult
}

/**
 * Pins a preset (or the custom photo) to the Home screen as a shortcut whose
 * icon is the real Toolz art.
 *
 * Launcher icon packs win against manifest `activity-alias` tiles, but launchers
 * render pinned shortcut icons from the app-supplied bitmap, so this is the only
 * way to show a chosen Toolz icon while a pack is active.
 *
 * Shortcut ids are stable per preset + shape, so long-pressing the same icon
 * again updates the existing pin instead of stacking a duplicate. The intent
 * targets [MainActivity] directly — never the enabled alias — because the alias
 * is disabled as soon as the user picks another preset, which would leave the
 * pin opening a dead component.
 */
@Singleton
class HomeShortcutPinner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        const val PREFIX = "toolz_tile_"
        const val CUSTOM_PHOTO_ID = "toolz_custom_photo"

        /** `grape-haze` + OCTAGON -> `toolz_tile_grape_haze`; CIRCLE adds `_circle`. */
        fun shortcutId(presetId: String, shape: String?): String {
            val san = IconCatalog.find(presetId).id.replace('-', '_')
            return PREFIX + san + if (LauncherIconManager.isCircleShape(shape)) "_circle" else ""
        }

        fun isPresetShortcut(id: String?): Boolean = id?.startsWith(PREFIX) == true

        /** Inverse of [shortcutId]; null when the id is not a known preset pin. */
        fun presetIdFromShortcut(id: String?): String? {
            if (!isPresetShortcut(id)) return null
            val san = id!!.removePrefix(PREFIX).removeSuffix("_circle")
            if (san.isEmpty()) return null
            val candidate = san.replace('_', '-')
            return IconCatalog.BUILT_IN.firstOrNull { it.id == candidate }?.id
        }

        /**
         * Enable/update the home-screen pin for [action] (save/undo path).
         * When a pin already exists it is updated in place — re-enabling it
         * first when it was disabled by an earlier delete — instead of
         * stacking a duplicate (stable shortcut id). When no pin exists a
         * fresh pin is requested. Returns false for an unhonorable action,
         * an unsupported launcher, or a launcher refusal.
         */
        suspend fun syncCustomActionShortcut(
            context: Context,
            action: CustomActionEntity,
            requestIfMissing: Boolean = true,
        ): Boolean =
            withContext(Dispatchers.IO) {
                val info = ToolShortcutManager.buildCustomActionShortcutInfo(context, action)
                    ?: return@withContext false
                val existing = try {
                    ShortcutManagerCompat.getShortcuts(
                        context,
                        ShortcutManagerCompat.FLAG_MATCH_PINNED or
                            ShortcutManagerCompat.FLAG_MATCH_DYNAMIC,
                    ).firstOrNull { it.id == info.id }
                } catch (_: Exception) {
                    null
                }
                try {
                    when {
                        existing == null ->
                            // Save/undo sync passes requestIfMissing=false: an
                            // existing pin gets refreshed, but saving an action
                            // must never unexpectedly pop the pin dialog.
                            if (requestIfMissing) {
                                ShortcutManagerCompat.requestPinShortcut(context, info, null)
                            } else {
                                true
                            }
                        existing.isEnabled ->
                            ShortcutManagerCompat.updateShortcuts(context, listOf(info))
                        else -> {
                            ShortcutManagerCompat.enableShortcuts(context, listOf(info))
                            ShortcutManagerCompat.updateShortcuts(context, listOf(info))
                        }
                    }
                } catch (_: Exception) {
                    false
                }
            }

        /**
         * Disable the pin for a deleted action so the launcher greys it out
         * instead of leaving a dead shortcut. Separate from
         * [syncCustomActionShortcut] because a deleted action's entity (and
         * therefore its id) is gone by the time sync would run — callers
         * keep the id from their delete snapshot and pass it here.
         */
        suspend fun disableCustomActionShortcutById(context: Context, actionId: String): Boolean =
            withContext(Dispatchers.IO) {
                ToolShortcutManager.disableCustomActionShortcut(context, actionId)
            }
    }

    suspend fun pinPreset(presetId: String, shape: String? = null): PinResult {
        val spec = IconCatalog.find(presetId)
        val bitmap = PresetTileRenderer.render(context, spec.id, shape) ?: return PinResult.Failed
        val icon = Icon.createWithAdaptiveBitmap(bitmap)
        val label = "${spec.name} · Toolz"
        // One pin per preset: a shape change re-renders the existing pin's art
        // under its original id, so long-pressing again under the new shape
        // must update that pin instead of stacking a second shortcut.
        val existingId = try {
            context.getSystemService(ShortcutManager::class.java)
                ?.pinnedShortcuts
                ?.firstOrNull { presetIdFromShortcut(it.id) == spec.id }
                ?.id
        } catch (_: Exception) { null }
        if (existingId != null) {
            val updated = try {
                context.getSystemService(ShortcutManager::class.java)
                    ?.updateShortcuts(listOf(buildInfo(existingId, label, icon))) == true
            } catch (_: Exception) { false }
            return if (updated) PinResult.Updated else PinResult.Failed
        }
        return publish(
            id = shortcutId(spec.id, shape),
            label = label,
            icon = icon,
        )
    }

    /** Re-renders the custom-photo pin after the photo is replaced. Update-only: never creates a pin. */
    suspend fun refreshCustomPhotoPin(): Boolean = withContext(Dispatchers.IO) {
        try {
            val sm = context.getSystemService(ShortcutManager::class.java) ?: return@withContext false
            val pinned = try { sm.pinnedShortcuts.any { it.id == CUSTOM_PHOTO_ID } } catch (_: Exception) { false }
            if (!pinned) return@withContext false
            val file = CustomIconManager.fileFor(context)
            if (!CustomIconManager.exists(context)) return@withContext false
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                ?: return@withContext false
            try {
                sm.updateShortcuts(
                    listOf(buildInfo(CUSTOM_PHOTO_ID, "Toolz", Icon.createWithAdaptiveBitmap(bitmap)))
                )
            } catch (_: Exception) { false }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun pinCustomPhoto(): PinResult = withContext(Dispatchers.IO) {
        try {
            val file = CustomIconManager.fileFor(context)
            if (!CustomIconManager.exists(context)) return@withContext PinResult.Failed
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                ?: return@withContext PinResult.Failed
            publish(CUSTOM_PHOTO_ID, "Toolz", Icon.createWithAdaptiveBitmap(bitmap))
        } catch (_: Exception) {
            PinResult.Failed
        }
    }

    /**
     * Pin a custom action to the Home screen. Unlike the preset/photo pins
     * above (bare ACTION_MAIN, opens the app), an action pin carries the
     * action id so MainActivity EXECUTES it on tap and falls back to opening
     * its tool. Delegates to [ToolShortcutManager] — the canonical
     * custom-action pin path — so shortcut ids/intents stay single-sourced.
     */
    fun pinCustomAction(action: CustomActionEntity): PinResult =
        if (ToolShortcutManager.requestPinCustomAction(context, action)) {
            PinResult.Pinned
        } else {
            PinResult.Failed
        }

    /** Grey out a deleted action's pin instead of leaving a dead shortcut. */
    fun disableCustomActionPin(actionId: String): Boolean =
        ToolShortcutManager.disableCustomActionShortcut(context, actionId)

    /** Instance convenience for [syncCustomActionShortcut] with the injected context. */
    suspend fun syncCustomActionShortcut(
        action: CustomActionEntity,
        requestIfMissing: Boolean = true,
    ): Boolean =
        syncCustomActionShortcut(context, action, requestIfMissing)

    /** Instance convenience for [disableCustomActionShortcutById] with the injected context. */
    suspend fun disableCustomActionShortcutById(actionId: String): Boolean =
        disableCustomActionShortcutById(context, actionId)

    /** Re-render every already-pinned preset with [shape] (circle/octagon rescale). */
    suspend fun refreshPinnedPresets(shape: String? = null) = withContext(Dispatchers.IO) {
        try {
            val sm = context.getSystemService(ShortcutManager::class.java) ?: return@withContext
            val pinned = try { sm.pinnedShortcuts } catch (_: Exception) { return@withContext }
            val updates = pinned.mapNotNull { info ->
                val presetId = presetIdFromShortcut(info.id) ?: return@mapNotNull null
                val bitmap = PresetTileRenderer.render(context, presetId, shape)
                    ?: return@mapNotNull null
                buildInfo(
                    id = info.id,
                    label = "${IconCatalog.find(presetId).name} · Toolz",
                    icon = Icon.createWithAdaptiveBitmap(bitmap),
                )
            }
            if (updates.isNotEmpty()) {
                try { sm.updateShortcuts(updates) } catch (_: Exception) { }
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun publish(id: String, label: String, icon: Icon): PinResult =
        withContext(Dispatchers.IO) {
            try {
                val sm = context.getSystemService(ShortcutManager::class.java)
                    ?: return@withContext PinResult.Failed
                if (!sm.isRequestPinShortcutSupported) return@withContext PinResult.Unsupported
                val info = buildInfo(id, label, icon)
                val alreadyPinned = try {
                    sm.pinnedShortcuts.any { it.id == id }
                } catch (_: Exception) {
                    false
                }
                if (alreadyPinned) {
                    if (try { sm.updateShortcuts(listOf(info)) } catch (_: Exception) { false }) {
                        PinResult.Updated
                    } else {
                        PinResult.Failed
                    }
                } else {
                    if (sm.requestPinShortcut(info, null)) PinResult.Pinned else PinResult.Failed
                }
            } catch (_: Exception) {
                PinResult.Failed
            }
        }

    private fun buildInfo(id: String, label: String, icon: Icon): ShortcutInfo {
        val launch = Intent(Intent.ACTION_MAIN).apply {
            setClassName(context, MainActivity::class.java.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return ShortcutInfo.Builder(context, id)
            .setShortLabel("Toolz")
            .setLongLabel(label)
            .setIcon(icon)
            .setIntent(launch)
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    setLongLived(true)
                }
            }
            .build()
    }
}
