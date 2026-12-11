package com.frerox.toolz.shortcuts

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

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

        return ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(title)
            .setLongLabel(action.subtitle?.trim()?.takeIf { it.isNotEmpty() } ?: title)
            .setIcon(customActionIcon(context, action))
            .setIntent(intent)
            .setLongLived(true)
            .build()
    }

    /**
     * Launcher icon for a custom action: the action's glyph rendered white
     * (dark ink on light accents) on its accent color, falling back to the
     * tool's drawable when the vector cannot be rasterized. Launchers render
     * pinned shortcut icons from this bitmap, so a resource icon would lose
     * both the chosen glyph and the accent.
     */
    private fun customActionIcon(context: Context, action: CustomActionEntity): IconCompat {
        val bitmap = renderCustomActionBitmap(action)
        if (bitmap != null) return IconCompat.createWithBitmap(bitmap)
        val iconRes = ToolShortcutDefinitions.findByRoute(action.toolRoute)?.iconRes
            ?: android.R.drawable.sym_def_app_icon
        return IconCompat.createWithResource(context, iconRes)
    }

    private fun renderCustomActionBitmap(action: CustomActionEntity): Bitmap? = try {
        val accent = if (action.colorHex != 0L) Color(action.colorHex) else Color(0xFF6750A4)
        val ink = if (accent.luminance() > 0.20f) Color(0xFF1B1408) else Color.White
        val vector = DashboardIconCatalog.resolve(action.iconName, Icons.Rounded.Bolt)
        val sizePx = 192
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(accent.toArgb())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink.toArgb()
            style = Paint.Style.FILL
        }
        val vw = vector.viewportWidth.takeIf { it > 0f } ?: 24f
        val vh = vector.viewportHeight.takeIf { it > 0f } ?: 24f
        val scale = (sizePx * 0.6f) / max(vw, vh)
        canvas.save()
        canvas.translate((sizePx - vw * scale) / 2f, (sizePx - vh * scale) / 2f)
        canvas.scale(scale, scale)
        drawVectorNode(canvas, vector.root, paint)
        canvas.restore()
        bitmap
    } catch (_: Exception) {
        null
    }

    private fun drawVectorNode(canvas: Canvas, node: VectorNode, paint: Paint) {
        when (node) {
            is VectorGroup -> {
                val saved = canvas.save()
                canvas.translate(node.translationX, node.translationY)
                canvas.rotate(node.rotation, node.pivotX, node.pivotY)
                canvas.scale(node.scaleX, node.scaleY, node.pivotX, node.pivotY)
                node.forEach { drawVectorNode(canvas, it, paint) }
                canvas.restoreToCount(saved)
            }
            is VectorPath -> {
                if (node.fill == null && node.stroke == null) return
                val path = android.graphics.Path().apply {
                    if (node.pathFillType == PathFillType.EvenOdd) {
                        fillType = android.graphics.Path.FillType.EVEN_ODD
                    }
                    appendPathData(node.pathData)
                }
                val savedAlpha = paint.alpha
                paint.alpha = (node.fillAlpha.coerceIn(0f, 1f) * 255f).toInt()
                canvas.drawPath(path, paint)
                paint.alpha = savedAlpha
            }
        }
    }

    /**
     * Convert Compose [PathNode] commands to an [android.graphics.Path].
     * Axis-aligned elliptical arcs are converted endpoint→center; a rotated
     * arc (or anything unexpected) throws so the caller falls back to the
     * resource icon instead of drawing a wrong glyph.
     */
    private fun android.graphics.Path.appendPathData(nodes: List<PathNode>) {
        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f
        var prevCurveCp2X = 0f
        var prevCurveCp2Y = 0f
        var hasPrevCurve = false
        var prevQuadCpX = 0f
        var prevQuadCpY = 0f
        var hasPrevQuad = false

        fun resetReflective() {
            hasPrevCurve = false
            hasPrevQuad = false
        }

        fun moveAndTrack(x: Float, y: Float) {
            moveTo(x, y)
            curX = x
            curY = y
            startX = x
            startY = y
            resetReflective()
        }

        fun lineAndTrack(x: Float, y: Float) {
            lineTo(x, y)
            curX = x
            curY = y
            resetReflective()
        }

        fun curveAndTrack(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            cubicTo(x1, y1, x2, y2, x3, y3)
            prevCurveCp2X = x2
            prevCurveCp2Y = y2
            hasPrevCurve = true
            hasPrevQuad = false
            curX = x3
            curY = y3
        }

        fun quadAndTrack(x1: Float, y1: Float, x2: Float, y2: Float) {
            quadTo(x1, y1, x2, y2)
            prevQuadCpX = x1
            prevQuadCpY = y1
            hasPrevQuad = true
            hasPrevCurve = false
            curX = x2
            curY = y2
        }

        fun arcAndTrack(
            rxIn: Float, ryIn: Float, theta: Float,
            largeArc: Boolean, sweep: Boolean, endX: Float, endY: Float,
        ) {
            if (theta != 0f) throw IllegalArgumentException("rotated arc unsupported")
            if (curX == endX && curY == endY) return
            var rx = abs(rxIn)
            var ry = abs(ryIn)
            if (rx == 0f || ry == 0f) {
                lineAndTrack(endX, endY)
                return
            }
            val dx = (curX - endX) / 2f
            val dy = (curY - endY) / 2f
            val lambda = dx * dx / (rx * rx) + dy * dy / (ry * ry)
            if (lambda > 1f) {
                val s = sqrt(lambda)
                rx *= s
                ry *= s
            }
            val num = rx * rx * ry * ry - rx * rx * dy * dy - ry * ry * dx * dx
            val den = rx * rx * dy * dy + ry * ry * dx * dx
            val co = if (den == 0f) 0f
                else (if (largeArc != sweep) 1f else -1f) * sqrt(max(num / den, 0f))
            val cx = co * rx * dy / ry + (curX + endX) / 2f
            val cy = co * (-ry * dx / rx) + (curY + endY) / 2f
            fun angleOf(px: Float, py: Float): Float =
                (atan2((py - cy) / ry, (px - cx) / rx) * 180f / PI.toFloat())
            val startDeg = angleOf(curX, curY)
            var sweepDeg = angleOf(endX, endY) - startDeg
            if (sweep) {
                while (sweepDeg <= 0f) sweepDeg += 360f
            } else {
                while (sweepDeg >= 0f) sweepDeg -= 360f
            }
            arcTo(android.graphics.RectF(cx - rx, cy - ry, cx + rx, cy + ry), startDeg, sweepDeg)
            curX = endX
            curY = endY
            resetReflective()
        }

        for (node in nodes) {
            when (node) {
                is PathNode.MoveTo -> moveAndTrack(node.x, node.y)
                is PathNode.RelativeMoveTo -> moveAndTrack(curX + node.dx, curY + node.dy)
                is PathNode.LineTo -> lineAndTrack(node.x, node.y)
                is PathNode.RelativeLineTo -> lineAndTrack(curX + node.dx, curY + node.dy)
                is PathNode.HorizontalTo -> lineAndTrack(node.x, curY)
                is PathNode.RelativeHorizontalTo -> lineAndTrack(curX + node.dx, curY)
                is PathNode.VerticalTo -> lineAndTrack(curX, node.y)
                is PathNode.RelativeVerticalTo -> lineAndTrack(curX, curY + node.dy)
                is PathNode.CurveTo ->
                    curveAndTrack(node.x1, node.y1, node.x2, node.y2, node.x3, node.y3)
                is PathNode.RelativeCurveTo -> curveAndTrack(
                    curX + node.dx1, curY + node.dy1,
                    curX + node.dx2, curY + node.dy2,
                    curX + node.dx3, curY + node.dy3,
                )
                is PathNode.ReflectiveCurveTo -> {
                    val rx = if (hasPrevCurve) 2f * curX - prevCurveCp2X else curX
                    val ry = if (hasPrevCurve) 2f * curY - prevCurveCp2Y else curY
                    curveAndTrack(rx, ry, node.x1, node.y1, node.x2, node.y2)
                }
                is PathNode.RelativeReflectiveCurveTo -> {
                    val rx = if (hasPrevCurve) 2f * curX - prevCurveCp2X else curX
                    val ry = if (hasPrevCurve) 2f * curY - prevCurveCp2Y else curY
                    curveAndTrack(
                        rx, ry,
                        curX + node.dx1, curY + node.dy1,
                        curX + node.dx2, curY + node.dy2,
                    )
                }
                is PathNode.QuadTo -> quadAndTrack(node.x1, node.y1, node.x2, node.y2)
                is PathNode.RelativeQuadTo -> quadAndTrack(
                    curX + node.dx1, curY + node.dy1,
                    curX + node.dx2, curY + node.dy2,
                )
                is PathNode.ReflectiveQuadTo -> {
                    val rx = if (hasPrevQuad) 2f * curX - prevQuadCpX else curX
                    val ry = if (hasPrevQuad) 2f * curY - prevQuadCpY else curY
                    quadAndTrack(rx, ry, node.x, node.y)
                }
                is PathNode.RelativeReflectiveQuadTo -> {
                    val rx = if (hasPrevQuad) 2f * curX - prevQuadCpX else curX
                    val ry = if (hasPrevQuad) 2f * curY - prevQuadCpY else curY
                    quadAndTrack(rx, ry, curX + node.dx, curY + node.dy)
                }
                is PathNode.ArcTo -> arcAndTrack(
                    node.horizontalEllipseRadius, node.verticalEllipseRadius, node.theta,
                    node.isMoreThanHalf, node.isPositiveArc, node.arcStartX, node.arcStartY,
                )
                is PathNode.RelativeArcTo -> arcAndTrack(
                    node.horizontalEllipseRadius, node.verticalEllipseRadius, node.theta,
                    node.isMoreThanHalf, node.isPositiveArc,
                    curX + node.arcStartDx, curY + node.arcStartDy,
                )
                is PathNode.Close -> {
                    close()
                    curX = startX
                    curY = startY
                    resetReflective()
                }
            }
        }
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
            manager.disableShortcuts(listOf(shortcutId), context.getString(R.string.st_Actions_NoLongerExists))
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
