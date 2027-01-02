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

package com.frerox.toolz.ui.screens.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.util.OfflineState
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveListItem
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

enum class ControlBarAction(
    val id: String,
    @androidx.annotation.StringRes val labelRes: Int,
    @androidx.annotation.StringRes val shortLabelRes: Int,
    val icon: ImageVector,
    val activeIcon: ImageVector? = null,
) {
    OFFLINE("OFFLINE", R.string.st_CtrlBar_Offline, R.string.st_CtrlBar_Offline, Icons.Rounded.Cloud, Icons.Rounded.CloudOff),
    PERFORMANCE("PERFORMANCE", R.string.st_CtrlBar_Performance, R.string.st_CtrlBar_PerformanceShort, Icons.Rounded.AutoAwesome, Icons.Rounded.Speed),
    ACTIONS("ACTIONS", R.string.st_CtrlBar_Actions, R.string.st_CtrlBar_Actions, Icons.Rounded.Bolt),
    NEWS("NEWS", R.string.st_CtrlBar_News, R.string.st_CtrlBar_News, Icons.Rounded.Newspaper),
    EDIT("EDIT", R.string.st_CtrlBar_EditGrid, R.string.st_CtrlBar_Edit, Icons.Rounded.Edit, Icons.Rounded.Check),
    UPDATER("UPDATER", R.string.st_CtrlBar_Updater, R.string.st_CtrlBar_Update, Icons.Rounded.SystemUpdate),
    BACKUP_RESTORE("BACKUP_RESTORE", R.string.st_CtrlBar_Backup, R.string.st_CtrlBar_Backup, Icons.Rounded.Backup),
    TOOL_SHORTCUTS("TOOL_SHORTCUTS", R.string.st_CtrlBar_Shortcuts, R.string.st_CtrlBar_Shortcuts, Icons.Rounded.Shortcut),
    DEVELOPER("DEVELOPER", R.string.st_CtrlBar_Developer, R.string.st_CtrlBar_DeveloperShort, Icons.Rounded.Code),
    SETTINGS("SETTINGS", R.string.st_CtrlBar_Settings, R.string.st_CtrlBar_Settings, Icons.Rounded.Settings);

    companion object {
        fun fromId(id: String): ControlBarAction? = entries.firstOrNull { it.id == id }
    }
}

@Composable
fun DashboardControlBar(
    itemIds: List<String>,
    isEditMode: Boolean,
    offlineState: OfflineState,
    performanceMode: Boolean,
    newsUnread: Int,
    updateAvailable: Boolean,
    developerModeActive: Boolean,
    savedActionsCount: Int = 0,
    onActionClick: (ControlBarAction) -> Unit,
    onRemoveItem: (String) -> Unit,
    onOpenEditor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val vibrationManager = LocalVibrationManager.current
    val liquidGlass = LocalLiquidGlassEnabled.current
    val actions = remember(itemIds) {
        itemIds.mapNotNull { ControlBarAction.fromId(it) }.distinct()
            .take(SettingsRepository.CONTROL_BAR_MAX_ITEMS)
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // Scroll only when the buttons genuinely do not fit: the old fixed
    // <340dp screen-width threshold let 6 buttons overflow (clipped) on
    // 340-360dp screens. Rail width = screen - page padding (DashSpace.Xl
    // per side); each button is a fixed 48dp touch target.
    // The Add slot is reserved in both modes (see rail content), so the
    // scroll decision must count it identically in edit and normal mode.
    val addSlotCount = if (actions.size < SettingsRepository.CONTROL_BAR_MAX_ITEMS) 1 else 0
    val needsScroll = (actions.size + addSlotCount) * 48 + 16 > screenWidthDp - 40
    val railShape = CircleShape
    val railScrollState = rememberScrollState()

    val railContent: @Composable () -> Unit = {
        val rowMod = if (needsScroll) {
            Modifier
                .fillMaxWidth()
                .horizontalScroll(railScrollState)
                .horizontalFadingEdges(railScrollState, left = DashSpace.L, right = DashSpace.L)
                .padding(horizontal = DashSpace.S, vertical = DashSpace.Xs)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = DashSpace.S, vertical = DashSpace.Xs)
        }

        Row(
            modifier = rowMod,
            horizontalArrangement = if (needsScroll) {
                Arrangement.spacedBy(DashSpace.S)
            } else {
                Arrangement.SpaceEvenly
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { action ->
                val isActive = when (action) {
                    ControlBarAction.OFFLINE -> offlineState == OfflineState.OFFLINE
                    ControlBarAction.PERFORMANCE -> performanceMode
                    ControlBarAction.NEWS -> newsUnread > 0
                    ControlBarAction.EDIT -> isEditMode
                    ControlBarAction.UPDATER -> updateAvailable
                    ControlBarAction.DEVELOPER -> developerModeActive
                    else -> false
                }
                val hasBadge = when (action) {
                    ControlBarAction.NEWS -> newsUnread > 0
                    ControlBarAction.ACTIONS -> savedActionsCount > 0
                    ControlBarAction.UPDATER -> updateAvailable
                    ControlBarAction.DEVELOPER -> developerModeActive
                    else -> false
                }
                val label = stringResource(
                    if (action == ControlBarAction.EDIT && isEditMode) R.string.lw_done else action.labelRes
                )

                ControlBarButton(
                    icon = action.icon,
                    activeIcon = action.activeIcon,
                    label = label,
                    isActive = isActive,
                    hasBadge = hasBadge && !isEditMode,
                    badgeDescription = when (action) {
                        ControlBarAction.ACTIONS -> if (savedActionsCount > 0) {
                            pluralStringResource(R.plurals.st_CtrlBar_SavedActionsCount, savedActionsCount, savedActionsCount)
                        } else null
                        ControlBarAction.NEWS -> if (newsUnread > 0) {
                            pluralStringResource(
                                R.plurals.st_CtrlBar_NewsUnreadCount,
                                newsUnread, newsUnread
                            )
                        } else null
                        ControlBarAction.UPDATER -> if (updateAvailable) stringResource(R.string.st_CtrlBar_UpdateAvailable) else null
                        ControlBarAction.DEVELOPER -> if (developerModeActive) stringResource(R.string.st_CtrlBar_DeveloperActive) else null
                        else -> null
                    },
                    showRemoveBadge = isEditMode && action != ControlBarAction.EDIT && actions.size > 1,
                    onClick = {
                        vibrationManager?.vibrateTick()
                        if (isEditMode) {
                            if (action == ControlBarAction.EDIT) {
                                onActionClick(action)
                            } else {
                                onOpenEditor()
                            }
                        } else {
                            onActionClick(action)
                        }
                    },
                    onRemove = {
                        vibrationManager?.vibrateTick()
                        onRemoveItem(action.id)
                    },
                    onLongClick = {
                        vibrationManager?.vibrateLongClick()
                        onOpenEditor()
                    },
                )
            }

            if (actions.size < SettingsRepository.CONTROL_BAR_MAX_ITEMS) {
                // Constant 48dp slot in both modes: empty outside edit mode,
                // so toggling edit never redistributes the SpaceEvenly rail.
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isEditMode,
                        enter = fadeIn(tween(if (performanceMode) 0 else 180)),
                        exit = fadeOut(tween(if (performanceMode) 0 else 140)),
                    ) {
                        ExpressiveIconButton(
                            onClick = {
                                vibrationManager?.vibrateTick()
                                onOpenEditor()
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.st_CtrlBar_AddButton),
                                tint = cs.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DashSpace.Xl, vertical = DashSpace.S),
    ) {
        if (liquidGlass) {
            GlassCard(
                shape = railShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                railContent()
            }
        } else {
            ExpressiveSurface(
                shape = railShape,
                color = cs.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                railContent()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlBarButton(
    icon: ImageVector,
    activeIcon: ImageVector? = null,
    label: String,
    isActive: Boolean,
    hasBadge: Boolean,
    badgeDescription: String? = null,
    showRemoveBadge: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val perf = LocalPerformanceMode.current
    val editControlBarLabel = stringResource(R.string.st_CtrlBar_EditControlBar)
    val removeLabel = stringResource(R.string.st_CtrlBar_Remove, label)
    val labelWithBadge = if (badgeDescription != null) stringResource(R.string.st_CtrlBar_LabelWithBadge, label, badgeDescription) else label
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && !perf) 0.90f else 1f,
        animationSpec = if (perf) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "ctrlBtnScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isActive) cs.primaryContainer else Color.Transparent,
        animationSpec = tween(durationMillis = if (perf) 0 else 200),
        label = "ctrlBtnBg",
    )
    val tintColor by animateColorAsState(
        targetValue = if (isActive) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = tween(durationMillis = if (perf) 0 else 200),
        label = "ctrlBtnTint",
    )

    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(bgColor)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onLongClickLabel = editControlBarLabel,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .semantics {
                    contentDescription = if (hasBadge && badgeDescription != null) labelWithBadge else label
                },
            contentAlignment = Alignment.Center,
        ) {
            // No badge dot: every badged state (unread news, update, dev
            // mode) already turns the button's container primary, so a red
            // dot on top marked the same thing twice. The state is still
            // announced via the semantics contentDescription above.
            Box {
                if (activeIcon != null) {
                    Crossfade(
                        targetState = isActive,
                        animationSpec = tween(
                            durationMillis = if (perf) 0 else 180,
                            easing = FastOutSlowInEasing,
                        ),
                        label = "ctrlBtnIcon",
                    ) { active ->
                        Icon(
                            imageVector = if (active) activeIcon else icon,
                            contentDescription = null,
                            tint = tintColor,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tintColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showRemoveBadge,
            modifier = Modifier.align(Alignment.TopEnd),
            enter = if (perf) scaleIn(tween(0)) + fadeIn(tween(0))
            else scaleIn(DashMotion.fastSpatial()) + fadeIn(DashMotion.fastSpatial()),
            exit = if (perf) scaleOut(tween(0)) + fadeOut(tween(0))
            else scaleOut(DashMotion.fastSpatial()) + fadeOut(DashMotion.fastSpatial()),
        ) {
            // Visual badge stays small, but the touch target is the full
            // 32dp box with its own button semantics. Disabled while the
            // exit animation runs (showRemoveBadge already reads false on
            // recomposition) so a fading-out badge can't be tapped.
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable(enabled = showRemoveBadge, role = Role.Button, onClick = onRemove)
                    .semantics { contentDescription = removeLabel },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(cs.error),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = cs.onError,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlBarEditorSheet(
    visible: Boolean,
    currentIds: List<String>,
    onUpdateIds: (List<String>) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val cs = MaterialTheme.colorScheme
    val perf = LocalPerformanceMode.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    // Sanitize once so index-based moves always address the same list the
    // preview/counts are derived from (invalid or duplicate ids would drift).
    val sanitizedIds = remember(currentIds) { SettingsRepository.sanitizeControlBarItemsList(currentIds) }
    val activeActions = remember(sanitizedIds) { sanitizedIds.mapNotNull { ControlBarAction.fromId(it) } }
    val availableExtras = remember(sanitizedIds) { ControlBarAction.entries.filter { it.id !in sanitizedIds } }
    val isFull = activeActions.size >= SettingsRepository.CONTROL_BAR_MAX_ITEMS

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(max = 560.dp)
                .let {
                    if (perf) it
                    else it.fadingEdges(scrollState, top = 16.dp, bottom = 28.dp)
                }
                .verticalScroll(scrollState)
                .padding(horizontal = DashSpace.Xl, vertical = DashSpace.S),
            verticalArrangement = Arrangement.spacedBy(DashSpace.M),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.st_CtrlBar_Title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.st_CtrlBar_MaxButtons, activeActions.size, SettingsRepository.CONTROL_BAR_MAX_ITEMS),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFull) cs.primary else cs.onSurfaceVariant,
                    )
                }
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = onResetDefaults,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(DashSpace.Xs))
                    Text(stringResource(R.string.st_Settings_ResetDeviceInfo_Button))
                }
            }

            // Live preview strip
            ExpressiveSurface(
                shape = CircleShape,
                color = cs.surfaceContainerHigh,
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DashSpace.M, vertical = DashSpace.S),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    activeActions.forEach { action ->
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(cs.primaryContainer.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = action.icon,
                                // Decorative preview (not tappable): no label,
                                // so TalkBack does not stop on fake buttons.
                                contentDescription = null,
                                tint = cs.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.st_CtrlBar_ActiveButtons),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )

            ExpressiveSurface(
                shape = DashShape.Tile,
                color = cs.surfaceContainer,
            ) {
                Column {
                    activeActions.forEachIndexed { index, action ->
                        ExpressiveListItem(
                            headlineContent = {
                                Text(stringResource(action.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            leadingContent = {
                                Icon(action.icon, null, tint = cs.primary)
                            },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ExpressiveIconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val next = sanitizedIds.toMutableList()
                                                val moved = next.removeAt(index)
                                                next.add(index - 1, moved)
                                                onUpdateIds(next)
                                            }
                                        },
                                        enabled = index > 0,
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.st_CtrlBar_MoveUp, stringResource(action.labelRes)), modifier = Modifier.size(18.dp))
                                    }
                                    ExpressiveIconButton(
                                        onClick = {
                                            if (index < activeActions.lastIndex) {
                                                val next = sanitizedIds.toMutableList()
                                                val moved = next.removeAt(index)
                                                next.add(index + 1, moved)
                                                onUpdateIds(next)
                                            }
                                        },
                                        enabled = index < activeActions.lastIndex,
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.st_CtrlBar_MoveDown, stringResource(action.labelRes)), modifier = Modifier.size(18.dp))
                                    }
                                    ExpressiveIconButton(
                                        onClick = {
                                            if (activeActions.size > 1) {
                                                onUpdateIds(sanitizedIds.filterNot { it == action.id })
                                            }
                                        },
                                        enabled = activeActions.size > 1 && action != ControlBarAction.EDIT,
                                    ) {
                                        Icon(Icons.Rounded.Close, stringResource(R.string.st_CtrlBar_Remove, stringResource(action.labelRes)), modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        if (index < activeActions.lastIndex) {
                            ExpressiveDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
                        }
                    }
                }
            }

            if (availableExtras.isNotEmpty()) {
                Text(
                    text = if (isFull) stringResource(R.string.st_CtrlBar_RemoveButtonFull, SettingsRepository.CONTROL_BAR_MAX_ITEMS)
                        else stringResource(R.string.st_CtrlBar_AvailableToAdd),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isFull) cs.error else cs.onSurfaceVariant,
                )
                ExpressiveSurface(
                    shape = DashShape.Tile,
                    color = cs.surfaceContainer,
                ) {
                    Column {
                        availableExtras.forEachIndexed { idx, action ->
                            ExpressiveListItem(
                                headlineContent = { Text(stringResource(action.labelRes)) },
                                leadingContent = { Icon(action.icon, null, tint = cs.onSurfaceVariant) },
                                trailingContent = {
                                    ExpressiveIconButton(
                                        onClick = {
                                            if (!isFull) {
                                                onUpdateIds(sanitizedIds + action.id)
                                            }
                                        },
                                        enabled = !isFull,
                                    ) {
                                        Icon(Icons.Rounded.Add, stringResource(R.string.st_CtrlBar_Add, stringResource(action.labelRes)))
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable(enabled = !isFull) {
                                    onUpdateIds(sanitizedIds + action.id)
                                },
                            )
                            if (idx < availableExtras.lastIndex) {
                                ExpressiveDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(DashSpace.M))
        }
    }
}
