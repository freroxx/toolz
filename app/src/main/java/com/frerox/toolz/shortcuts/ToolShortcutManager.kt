package com.frerox.toolz.shortcuts

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.CustomActionEntity

/**
 * Manages Tool Shortcuts – 49 tools pinnable to home screen.
 *
 * Static shortcuts (res/xml/shortcuts.xml) cover 4 most-used tools and appear on long-press of launcher.
 * This manager enables the remaining 45 (and all 49) as **pinned shortcuts** – uncapped by OS,
 * user explicitly pins via "Add to Home Screen" in the app. Each pinned shortcut deep-links directly
 * to the tool via MainActivity.EXTRA_NAVIGATE_TO + EXTRA_FROM_SHORTCUT (triggers exit confirmation).
 */
object ToolShortcutManager {

    /** Prefix for pinned/dynamic shortcuts that EXECUTE a [CustomActionEntity] by id. */
    const val CUSTOM_ACTION_PREFIX = "toolz_action_"

    /** Max accepted custom-action id length (mirrors restore sanitization). */
    const val MAX_CUSTOM_ACTION_ID_LENGTH = 64

    /**
     * A custom-action id is only ever honored from a shortcut intent when it
     * has this shape. Ids are issued as `act_<uuid-prefix>` by the studio, but
     * restored backups may carry other safe ids, so validate by charset/length
     * rather than by prefix.
     */
    fun isValidCustomActionId(actionId: String?): Boolean {
        val id = actionId?.trim().orEmpty()
        return id.isNotEmpty() && id.length <= MAX_CUSTOM_ACTION_ID_LENGTH &&
            id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    /** Stable shortcut id for [actionId]; null when the id can never be honored. */
    fun customActionShortcutId(actionId: String?): String? {
        if (!isValidCustomActionId(actionId)) return null
        return CUSTOM_ACTION_PREFIX + actionId!!.trim()
    }

    /** Inverse of [customActionShortcutId]; null for tool/preset/unrelated ids. */
    fun actionIdFromCustomActionShortcutId(shortcutId: String?): String? {
        if (shortcutId == null || !shortcutId.startsWith(CUSTOM_ACTION_PREFIX)) return null
        val actionId = shortcutId.removePrefix(CUSTOM_ACTION_PREFIX)
        return actionId.takeIf { isValidCustomActionId(it) }
    }

    /**
     * Build a ShortcutInfoCompat for a tool definition.
     */
    fun buildShortcutInfo(context: Context, def: ToolShortcutDef): ShortcutInfoCompat {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(MainActivity.EXTRA_NAVIGATE_TO, def.route)
            putExtra(ToolShortcutDefinitions.EXTRA_FROM_SHORTCUT, true)
            putExtra(ToolShortcutDefinitions.EXTRA_SHORTCUT_ID, def.id)
            // Ensures shortcut launch creates a fresh task that skips dashboard history
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

        val label = context.getString(def.labelRes)
        val longLabel = try {
            context.getString(def.descriptionRes)
        } catch (_: Exception) {
            label
        }

        return ShortcutInfoCompat.Builder(context, def.id)
            .setShortLabel(label)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(context, def.iconRes))
            .setIntent(intent)
            .setRank(def.rank)
            .build()
    }

    /**
     * Check if the launcher supports pinned shortcuts (Android 8+ and launcher implements it).
     */
    fun isPinnedSupported(context: Context): Boolean =
        ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /**
     * Request to pin a tool shortcut to the home screen.
     * Shows system pin dialog. Calls [onResult] with true if user confirmed (when callback invoked).
     * Note: Some launchers don't invoke callback – we optimistically show toast.
     */
    fun requestPinShortcut(
        context: Context,
        def: ToolShortcutDef,
        onResult: ((Boolean) -> Unit)? = null
    ): Boolean = requestPinInfo(context, buildShortcutInfo(context, def), context.getString(def.labelRes), onResult)

    /**
     * Build a pinned-shortcut info that EXECUTES [action] on tap.
     *
     * The intent carries both the tool route (fallback landing spot, and the
     * target when the action was deleted or needs a ViewModel) and
     * [MainActivity.EXTRA_EXECUTE_ACTION_ID]. MainActivity resolves the id
     * against the DB at tap time, so a pin left behind after the action is
     * deleted or the dashboard is restored can never execute a stale snapshot.
     */
    fun buildCustomActionShortcutInfo(context: Context, action: CustomActionEntity): ShortcutInfoCompat? {
        val shortcutId = customActionShortcutId(action.id) ?: return null
        val title = action.title.trim()
        if (title.isEmpty() || action.toolRoute.isBlank()) return null

        val intent = Intent(context, MainActivity::class.java).apply {
            this.action = Intent.ACTION_VIEW
            putExtra(MainActivity.EXTRA_NAVIGATE_TO, action.toolRoute)
            putExtra(MainActivity.EXTRA_EXECUTE_ACTION_ID, action.id.trim())
            putExtra(ToolShortcutDefinitions.EXTRA_FROM_SHORTCUT, true)
            putExtra(ToolShortcutDefinitions.EXTRA_SHORTCUT_ID, shortcutId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }

        val iconRes = ToolShortcutDefinitions.findByRoute(action.toolRoute)?.iconRes
            ?: android.R.drawable.sym_def_app_icon

        return ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(title)
            .setLongLabel(action.subtitle?.trim()?.takeIf { it.isNotEmpty() } ?: title)
            .setIcon(IconCompat.createWithResource(context, iconRes))
            .setIntent(intent)
            .build()
    }

    /**
     * Request to pin [action] to the home screen. Re-pinning the same action
     * updates the existing pin (stable id) instead of stacking a duplicate.
     * Returns false for an unhonorable action (blank title/route or invalid id).
     */
    fun requestPinCustomAction(
        context: Context,
        action: CustomActionEntity,
        onResult: ((Boolean) -> Unit)? = null
    ): Boolean {
        val info = buildCustomActionShortcutInfo(context, action)
        if (info == null) {
            onResult?.invoke(false)
            return false
        }
        return requestPinInfo(context, info, action.title.trim(), onResult)
    }

    /**
     * Disable the home-screen pin for a deleted action so it renders greyed
     * out instead of silently opening dead. Pinned shortcuts cannot be
     * removed programmatically; disabling is the supported lifecycle exit.
     * Callers must invoke this when a custom action is deleted.
     */
    fun disableCustomActionShortcut(context: Context, actionId: String): Boolean {
        val shortcutId = customActionShortcutId(actionId) ?: return false
        return try {
            val manager = context.getSystemService(android.content.pm.ShortcutManager::class.java)
                ?: return false
            manager.disableShortcuts(listOf(shortcutId), "Action no longer exists")
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun requestPinInfo(
        context: Context,
        info: ShortcutInfoCompat,
        label: String,
        onResult: ((Boolean) -> Unit)? = null
    ): Boolean {
        if (!isPinnedSupported(context)) {
            Toast.makeText(
                context,
                context.getString(R.string.st_Shortcut_NotSupported),
                Toast.LENGTH_SHORT
            ).show()
            onResult?.invoke(false)
            return false
        }

        // Use ShortcutManagerCompat – system shows confirmation dialog
        val success = ShortcutManagerCompat.requestPinShortcut(context, info, null)
        if (!success) {
            // Launcher may have silently denied – still inform
            Toast.makeText(
                context,
                context.getString(R.string.st_Shortcut_PinFailed),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            // Optimistic feedback; actual pin may be pending user confirmation in launcher
            Toast.makeText(
                context,
                context.getString(R.string.st_Shortcut_Pinning, label),
                Toast.LENGTH_SHORT
            ).show()
        }
        onResult?.invoke(success)
        return success
    }

    /**
     * Request pin by route string. Returns false if route not found.
     */
    fun requestPinByRoute(context: Context, route: String): Boolean {
        val def = ToolShortcutDefinitions.findByRoute(route)
            ?: return false
        return requestPinShortcut(context, def)
    }

    /**
     * Helper to publish dynamic shortcuts (optional) – not needed for pinned shortcuts,
     * but can keep top-4 recent as dynamic if desired.
     */
    fun publishDynamicShortcuts(context: Context, recentRoutes: List<String> = emptyList()) {
        // For now we keep static shortcuts only; dynamic publishing is optional.
        // This could be called with user's recentTools to update launcher dynamic list.
        // Ensure we don't exceed OS limit (5).
        val recentDefs = recentRoutes.mapNotNull { ToolShortcutDefinitions.findByRoute(it) }
            .take(2)
        val static = ToolShortcutDefinitions.staticShortcuts.take(3)
        val combined = (recentDefs + static).distinctBy { it.id }.take(4)
        val infos = combined.map { buildShortcutInfo(context, it) }
        try {
            ShortcutManagerCompat.setDynamicShortcuts(context, infos)
        } catch (_: Exception) {
            // Ignore – launcher may not support or limit exceeded
        }
    }
}
