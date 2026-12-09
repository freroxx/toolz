/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.data.skin.SkinDto
import com.frerox.toolz.ui.components.ExtraLargeExpressiveShape
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzMarkThemed
import com.frerox.toolz.ui.liquidglass.LiquidGlassDialogContainer
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.MainActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Localized theme-mode word for skin summaries ("system", "light", "dark"). */
@Composable
internal fun themeModeLabel(mode: String): String = when (mode.uppercase()) {
    "LIGHT" -> stringResource(R.string.st_AppSkin_theme_light)
    "DARK" -> stringResource(R.string.st_AppSkin_theme_dark)
    else -> stringResource(R.string.st_AppSkin_theme_system)
}

/** Localized "dynamic" / "custom" word for skin summaries. */
@Composable
internal fun dynamicWord(dynamic: Boolean): String = stringResource(
    if (dynamic) R.string.st_AppSkin_mode_dynamic else R.string.st_AppSkin_mode_custom
)

/** Localized icon-frame name ("Octagon" / "Circle"). */
@Composable
internal fun iconShapeLabel(shape: String): String = when (
    com.frerox.toolz.data.skin.IconShape.parse(shape)
) {
    com.frerox.toolz.data.skin.IconShape.CIRCLE -> stringResource(R.string.st_AppSkin_shape_circle)
    else -> stringResource(R.string.st_AppSkin_shape_octagon)
}

/** Localized icon-catalog tag ("Vivid", "Dark", …). Unknown tags render as-is. */
@Composable
internal fun iconTagLabel(tag: String): String = when (tag) {
    "Adaptive" -> stringResource(R.string.st_AppSkin_tag_adaptive)
    "Vivid" -> stringResource(R.string.st_AppSkin_tag_vivid)
    "Dark" -> stringResource(R.string.st_AppSkin_tag_dark)
    "Light" -> stringResource(R.string.st_AppSkin_tag_light)
    "Mono" -> stringResource(R.string.st_AppSkin_tag_mono)
    "Legacy" -> stringResource(R.string.st_AppSkin_tag_legacy)
    "All" -> stringResource(R.string.st_AppSkin_tag_all)
    else -> tag
}

/**
 * Shared skin rows/cards: community banner ("made by …") + optional review status.
 * Used by App Skin, Skins Catalog and onboarding so they never drift apart.
 */

@Composable
fun SubmissionStatusChip(status: String?) {
    val labelRes = when (status) {
        "published" -> R.string.st_AppSkin_status_live
        "archived", "removed" -> R.string.st_AppSkin_status_rejected
        else -> R.string.st_AppSkin_status_pending
    }
    val (container, content) = when (status) {
        "published" -> Color(0xFF0C7E78).copy(alpha = 0.15f) to Color(0xFF0C7E78)
        "archived", "removed" -> Color.Gray.copy(alpha = 0.15f) to Color.Gray
        else -> Color(0xFFFF8A3D).copy(alpha = 0.15f) to Color(0xFFCC5A17)
    }
    Surface(shape = RoundedCornerShape(10.dp), color = container) {
        Text(
            stringResource(labelRes),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Black,
            color = content,
        )
    }
}

@Composable
fun SkinRowCard(
    skin: SkinDto,
    selected: Boolean,
    isDark: Boolean,
    dynamicColor: Boolean,
    schemePrimary: Color,
    schemeSecondary: Color,
    reviewStatus: String? = null,
    showStatus: Boolean = false,
    iconGradient: Boolean = true,
    onApply: () -> Unit,
) {
    Surface(
        onClick = onApply,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolzMarkThemed(
                    presetId = skin.iconPresetId,
                    isDark = isDark,
                    dynamicColor = skin.dynamicColor,
                    scheme = MaterialTheme.colorScheme,
                    shape = skin.iconShape,
                    adaptToTheme = skin.iconAdaptTheme,
                    followDynamic = skin.iconFollowDynamic,
                    // Preview the skin's own look, not the caller's current
                    // settings: [iconGradient] stays for source compatibility.
                    bgOverride = skin.iconBg?.toInt(),
                    fgOverride = skin.iconFg?.toInt(),
                    strokeOverride = skin.iconStroke?.toInt(),
                    iconGradient = skin.iconGradient,
                    modifier = Modifier.size(54.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(skin.name, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
                        if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        "${themeModeLabel(skin.themeMode)} · ${dynamicWord(skin.dynamicColor)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                    // Community banner.
                    Text(
                        stringResource(R.string.st_AppSkin_made_by, skin.author?.takeIf { it.isNotBlank() } ?: "Toolz"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val dotPrimary = skin.primary?.let { Color(it.toInt()) } ?: schemePrimary
                        val dotSecondary = skin.secondary?.let { Color(it.toInt()) } ?: schemeSecondary
                        Box(Modifier.size(18.dp).clip(CircleShape).background(dotPrimary))
                        Box(Modifier.size(18.dp).clip(CircleShape).background(dotSecondary))
                    }
                    if (showStatus) SubmissionStatusChip(reviewStatus)
                }
            }
        }
    }
}

/**
 * Waits until [flow] reports [target] (bounded), so a restart issued from a
 * dialog cannot exit the process before the ViewModel's persisted preset
 * write lands — the fresh process would otherwise re-assert the old icon.
 */
suspend fun awaitIconPresetPersisted(flow: Flow<String>, target: String) {
    withTimeoutOrNull(3_000) {
        flow.first { it == target }
    }
}

fun restartToolzApp(context: Context) {
    // getLaunchIntentForPackage resolves through the enabled alias; if no
    // alias is enabled it returns null. Fall back to MainActivity directly
    // so the user is never stranded by a dead launcher entry. Never clears
    // app data: NEW_TASK/CLEAR_TASK only resets this app's task stack.
    val launchIntent = try {
        context.packageManager.getLaunchIntentForPackage(context.packageName)
    } catch (_: Exception) { null } ?: Intent().apply {
        setClassName(context, MainActivity::class.java.name)
    }
    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    try {
        context.startActivity(launchIntent)
    } catch (_: Exception) {
        return
    }
    if (context is Activity) {
        context.finishAffinity()
    }
    Runtime.getRuntime().exit(0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconChangeRestartDialog(
    title: String = "App icon changed",
    message: String = "Restart Toolz so your launcher updates the home screen icon.",
    confirmLabel: String = "Restart app",
    cancelLabel: String = "Undo",
    onConfirmRestart: () -> Unit,
    onCancelUndo: () -> Unit,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            ToolzExpressiveButton(
                onClick = onConfirmRestart,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
            TextButton(
                onClick = onCancelUndo,
                modifier = Modifier.padding(top = 6.dp),
            ) {
                Text(cancelLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
            }
        }
    }

    BasicAlertDialog(onDismissRequest = onCancelUndo) {
        if (liquidGlass) {
            LiquidGlassDialogContainer(
                backdrop = backdrop,
                shape = ExtraLargeExpressiveShape,
                content = body,
            )
        } else {
            Surface(
                shape = ExtraLargeExpressiveShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = { Column(content = body) },
            )
        }
    }
}
