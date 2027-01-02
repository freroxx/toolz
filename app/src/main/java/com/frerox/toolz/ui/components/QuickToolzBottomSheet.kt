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

package com.frerox.toolz.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.dashboard.CustomActionEntity
import com.frerox.toolz.ui.screens.dashboard.DashboardViewModel
import com.frerox.toolz.ui.screens.dashboard.ToolItem
import com.frerox.toolz.ui.screens.dashboard.tintedWellGlyph

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickToolzBottomSheet(
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
    onExecuteAction: ((CustomActionEntity) -> Unit)? = null,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val categories by viewModel.categories.collectAsState(initial = emptyList())
    val pinnedTools by viewModel.pinnedTools.collectAsState(initial = emptySet())
    val recentTools by viewModel.recentTools.collectAsState(initial = emptyList())
    val customActions by viewModel.customActions.collectAsState(initial = emptyList())
    val context = LocalContext.current

    // Custom actions never run VM-less from this sheet: handing the id to
    // MainActivity is the only execution path (DB-resolved at tap time,
    // executor receipt toasted there). The route extra mirrors the pinned
    // shortcut builder as the fallback landing spot for a deleted action.
    fun runActionViaMainActivity(action: CustomActionEntity) {
        val callback = onExecuteAction
        if (callback != null) {
            callback(action)
            return
        }
        context.startActivity(Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_NAVIGATE_TO, action.toolRoute)
            putExtra(MainActivity.EXTRA_EXECUTE_ACTION_ID, action.id)
            putExtra(MainActivity.EXTRA_FROM_SHORTCUT, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        })
        onDismiss()
    }

    val liquidGlassEnabled = com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current
    val containerColor = if (liquidGlassEnabled) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp),
        containerColor = containerColor,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp, bottom = 8.dp)
                    .size(48.dp, 6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp)
        ) {
            Text(
                text = stringResource(R.string.st_QuickAccess_Title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1).sp
            )
            
            Spacer(modifier = Modifier.height(24.dp))

            if (pinnedTools.isNotEmpty()) {
                ExpressiveStatePill(
                    text = stringResource(R.string.st_QuickAccess_Pinned),
                    icon = Icons.Rounded.PushPin,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(items = pinnedTools.toList()) { index, route ->
                        val tool = categories.flatMap { it.items }.find { it.route == route }
                        if (tool != null) {
                            StaggeredEntrance(index = index) {
                                QuickToolItem(tool, onNavigate)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }

            if (recentTools.isNotEmpty()) {
                ExpressiveStatePill(
                    text = stringResource(R.string.st_QuickAccess_Recent),
                    icon = Icons.Rounded.History,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(items = recentTools.take(6)) { index, route ->
                        val tool = categories.flatMap { it.items }.find { it.route == route }
                        if (tool != null) {
                            StaggeredEntrance(index = index + 3) {
                                QuickToolItem(tool, onNavigate)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }

            if (customActions.isNotEmpty()) {
                ExpressiveStatePill(
                    text = stringResource(R.string.st_QuickAccess_Actions),
                    icon = Icons.Rounded.Bolt,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(items = customActions.distinctBy { it.id }.take(10)) { index, action ->
                        StaggeredEntrance(index = index + 6) {
                            QuickActionItem(action, onRun = {
                                runActionViaMainActivity(action)
                            })
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }

            ExpressiveCard(
                onClick = {},
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.st_QuickAccess_Hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
fun QuickActionItem(
    action: com.frerox.toolz.data.dashboard.CustomActionEntity,
    onRun: () -> Unit,
) {
    val haptic = rememberToolzHapticFeedback()
    // colorHex 0 is the unset accent (transparent): fall back to primary,
    // matching the dashboard action tile.
    val accent = if (action.colorHex != 0L) Color(action.colorHex)
        else MaterialTheme.colorScheme.primary

    ExpressiveCard(
        onClick = {
            haptic.click()
            onRun()
        },
        modifier = Modifier.size(width = 110.dp, height = 120.dp),
        containerColor = accent.copy(alpha = 0.08f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.15f)),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.12f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = com.frerox.toolz.data.dashboard.DashboardIconCatalog.resolve(
                            action.iconName, Icons.Rounded.Bolt,
                        ),
                        contentDescription = null,
                        tint = tintedWellGlyph(accent, MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = action.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = action.subtitle?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.st_Grid_RunActionMenu),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun QuickToolItem(tool: ToolItem, onNavigate: (String) -> Unit) {
    val haptic = rememberToolzHapticFeedback()
    
    ExpressiveCard(
        onClick = {
            haptic.click()
            onNavigate(tool.route)
        },
        modifier = Modifier.size(width = 110.dp, height = 120.dp),
        containerColor = tool.color.copy(alpha = 0.08f),
        border = androidx.compose.foundation.BorderStroke(1.dp, tool.color.copy(alpha = 0.15f)),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(16.dp),
                color = tool.color.copy(alpha = 0.12f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        tint = tool.color,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(tool.titleRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
