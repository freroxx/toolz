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

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface
import com.frerox.toolz.ui.components.ExpressiveAssistChip

private val homeAccentPalette: List<Long> = listOf(
    0xFF1E88E5, // Blue
    0xFF43A047, // Green
    0xFF8E24AA, // Purple
    0xFFE53935, // Red
    0xFFFB8C00, // Orange
    0xFF00ACC1, // Teal
    0xFFD81B60, // Pink
)

private const val MAX_TITLE_LENGTH = 24

// ─────────────────────────────────────────────────────────────────────────────
// Sheet
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeManagerSheet(
    homes: List<DashboardHomeEntity>,
    selectedHomeId: String,
    itemCountByHome: Map<String, Int> = emptyMap(),
    onDismiss: () -> Unit,
    onSelectHome: (String) -> Unit,
    onCreateHome: (title: String, iconName: String, accentColorHex: Long?) -> Unit,
    onUpdateHome: (DashboardHomeEntity) -> Unit,
    onReorderHomes: (List<String>) -> Unit,
    onDeleteHome: (String) -> Unit,
    onDeleteHomeWithMove: (homeId: String, moveItemsToHomeId: String?) -> Unit = { id, _ -> onDeleteHome(id) },
    onDuplicateHome: (String) -> Unit = {},
    onSetDefaultHome: (String) -> Unit = {},
    onResetHome: (String) -> Unit = {},
    onResetDefaults: () -> Unit,
) {
    val vibration = LocalVibrationManager.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val performanceMode = LocalPerformanceMode.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var formOpen by remember { mutableStateOf(false) }
    var editingHome by remember { mutableStateOf<DashboardHomeEntity?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftIcon by remember { mutableStateOf("star") }
    var draftAccent by remember { mutableStateOf(homeAccentPalette.first()) }
    var armedDeleteId by remember { mutableStateOf<String?>(null) }
    var deleteDialogHome by remember { mutableStateOf<DashboardHomeEntity?>(null) }
    var moveTargetHomeId by remember { mutableStateOf<String?>(null) }
    var pendingCommittedIds by remember { mutableStateOf<List<String>?>(null) }

    val listState = rememberLazyListState()

    // Order is edited locally while dragging; the DB is written once, on drop.
    val localHomes = remember { mutableStateListOf<DashboardHomeEntity>().apply { addAll(homes) } }

    val reorder = remember(listState) {
        LazyReorderState(
            listState = listState,
            scope = scope,
            edgePx = with(density) { 40.dp.toPx() },
            canSwapWith = { true },
            onSwap = { dragged, target ->
                val from = localHomes.indexOfFirst { it.id == dragged }
                val to = localHomes.indexOfFirst { it.id == target }
                if (from >= 0 && to >= 0) localHomes.add(to, localHomes.removeAt(from))
            },
            onTick = { vibration?.vibrateTick() },
        )
    }

    val commitOrder by rememberUpdatedState<() -> Unit> {
        val ids = localHomes.map { it.id }
        if (ids != homes.map { it.id }) {
            pendingCommittedIds = ids
            onReorderHomes(ids)
        }
    }

    LaunchedEffect(pendingCommittedIds) {
        if (pendingCommittedIds != null) {
            delay(800)
            pendingCommittedIds = null
        }
    }

    LaunchedEffect(homes) {
        val grew = homes.size > localHomes.size
        val incomingIds = homes.map { it.id }
        val membershipChanged = incomingIds.toSet() != localHomes.map { it.id }.toSet()
        val pending = pendingCommittedIds
        if (pending != null && !membershipChanged) {
            if (incomingIds == pending) {
                pendingCommittedIds = null
            } else {
                // Room hasn't emitted the new order yet; do not snap back.
                return@LaunchedEffect
            }
        } else {
            pendingCommittedIds = null
        }
        if (reorder.draggedKey == null) {
            localHomes.clear()
            localHomes.addAll(homes)
        }
        if (grew) {
            withFrameNanos { }
            listState.animateScrollToItem(homes.lastIndex)
        }
    }

    // A pending delete confirmation disarms itself.
    LaunchedEffect(armedDeleteId) {
        if (armedDeleteId != null) {
            delay(3_000)
            armedDeleteId = null
        }
    }

    fun openEditor(home: DashboardHomeEntity?) {
        editingHome = home
        draftTitle = home?.title ?: ""
        draftIcon = home?.iconName ?: "star"
        draftAccent = home?.accentColorHex ?: homeAccentPalette.first()
        formOpen = true
    }

    fun closeEditor() {
        formOpen = false
        focusManager.clearFocus()
    }

    fun submitEditor() {
        val title = draftTitle.trim()
        if (title.isEmpty()) return
        vibration?.vibrateClick()
        val target = editingHome
        if (target == null) {
            onCreateHome(title, draftIcon, draftAccent)
        } else {
            onUpdateHome(target.copy(title = title, iconName = draftIcon, accentColorHex = draftAccent))
        }
        closeEditor()
    }

    val listMaxHeight: Dp by animateDpAsState(
        targetValue = if (formOpen) 220.dp else 420.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "homeListHeight",
    )

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = DashShape.Sheet,
        containerColor = if (glassEnabled) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val atHomeLimit = localHomes.size >= com.frerox.toolz.data.dashboard.DashboardLayoutRepository.MAX_HOMES
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.st_Homes_Title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.st_Homes_CountHint, localHomes.size, com.frerox.toolz.data.dashboard.DashboardLayoutRepository.MAX_HOMES),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                    enabled = !atHomeLimit,
                    onClick = {
                        vibration?.vibrateClick()
                        openEditor(null)
                    },
                    shape = DashShape.Tile,
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (atHomeLimit) R.string.st_Homes_MaxBadge else R.string.st_Homes_New))
                }
            }

            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(
                visible = formOpen,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
            ) {
                Box(Modifier.padding(bottom = 16.dp)) {
                    HomeEditorCard(
                        heading = editingHome?.let { stringResource(R.string.st_Homes_EditHeading, it.title) } ?: stringResource(R.string.st_Homes_NewHeading),
                        isEditing = editingHome != null,
                        title = draftTitle,
                        onTitleChange = { draftTitle = it.take(MAX_TITLE_LENGTH) },
                        iconKey = draftIcon,
                        onIconChange = {
                            vibration?.vibrateTick()
                            draftIcon = it
                        },
                        accent = draftAccent,
                        onAccentChange = {
                            vibration?.vibrateTick()
                            draftAccent = it
                        },
                        onDuplicateCurrent = {
                            onDuplicateHome(selectedHomeId)
                            closeEditor()
                        },
                        onCancel = ::closeEditor,
                        onSubmit = ::submitEditor,
                    )
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(DashSpace.M),
                contentPadding = PaddingValues(vertical = DashSpace.S),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = listMaxHeight)
                    .let {
                        if (performanceMode) it
                        else it.fadingEdges(listState, top = DashSpace.S, bottom = DashSpace.L)
                    },
            ) {
                items(localHomes, key = { it.id }) { home ->
                    val lifted = reorder.isLifted(home.id)
                    HomeRow(
                        modifier = if (lifted) Modifier else Modifier.animateItem(
                            placementSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                        home = home,
                        itemCount = itemCountByHome[home.id] ?: 0,
                        selected = home.id == selectedHomeId,
                        lifted = lifted,
                        deletable = home.id != com.frerox.toolz.data.dashboard.DashboardLayoutRepository.HOME_ID_MAIN && localHomes.size > 1,
                        armedForDelete = armedDeleteId == home.id,
                        offsetY = { reorder.translationOf(home.id) },
                        onOpen = {
                            vibration?.vibrateTick()
                            onSelectHome(home.id)
                            onDismiss()
                        },
                        onEdit = {
                            vibration?.vibrateTick()
                            openEditor(home)
                        },
                        onDuplicate = {
                            vibration?.vibrateClick()
                            onDuplicateHome(home.id)
                        },
                        onSetDefault = {
                            vibration?.vibrateClick()
                            onSetDefaultHome(home.id)
                        },
                        onResetHome = {
                            vibration?.vibrateClick()
                            onResetHome(home.id)
                        },
                        onArmDelete = {
                            vibration?.vibrateTick()
                            val count = itemCountByHome[home.id] ?: 0
                            if (count > 0) {
                                moveTargetHomeId = localHomes.firstOrNull { it.id != home.id }?.id
                                deleteDialogHome = home
                            } else {
                                armedDeleteId = home.id
                            }
                        },
                        onDisarmDelete = { armedDeleteId = null },
                        onDelete = {
                            vibration?.vibrateClick()
                            armedDeleteId = null
                            onDeleteHomeWithMove(home.id, null)
                        },
                        onMove = { delta ->
                            val from = localHomes.indexOfFirst { it.id == home.id }
                            val to = (from + delta).coerceIn(0, localHomes.lastIndex)
                            if (from >= 0 && to != from) {
                                localHomes.add(to, localHomes.removeAt(from))
                                commitOrder()
                            }
                        },
                        dragHandle = Modifier.pointerInput(home.id, reorder) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                vibration?.vibrateClick()
                                armedDeleteId = null
                                reorder.start(home.id)
                                val completed = try {
                                    verticalDrag(down.id) { change ->
                                        val dy = change.position.y - change.previousPosition.y
                                        change.consume()
                                        reorder.drag(dy)
                                    }
                                } catch (_: Exception) {
                                    false
                                }
                                reorder.finish()
                                if (completed) {
                                    vibration?.vibrateTick()
                                    commitOrder()
                                }
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        vibration?.vibrateClick()
                        onResetDefaults()
                    },
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.st_Homes_ResetLayout))
                }
                com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = onDismiss, shape = DashShape.Card) {
                    Text(stringResource(R.string.lw_done))
                }
            }
        }
    }

    deleteDialogHome?.let { homeToDelete ->
        val count = itemCountByHome[homeToDelete.id] ?: 0
        val destinations = localHomes.filter { it.id != homeToDelete.id }
        val chosenTarget = moveTargetHomeId?.takeIf { id -> destinations.any { it.id == id } }
            ?: destinations.firstOrNull()?.id
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { deleteDialogHome = null },
            title = { Text(stringResource(R.string.st_Homes_DeleteQuestion, homeToDelete.title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pluralStringResource(R.plurals.st_Homes_DeleteBodyCount, count, count))
                    if (destinations.isNotEmpty()) {
                        val destTitle = destinations.firstOrNull { it.id == chosenTarget }?.title ?: stringResource(R.string.st_Homes_AnotherHome)
                        Text(
                            text = stringResource(R.string.st_Homes_MoveDestination, destTitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                if (chosenTarget != null) {
                    com.frerox.toolz.ui.components.ToolzExpressiveButton(
                        onClick = {
                            onDeleteHomeWithMove(homeToDelete.id, chosenTarget)
                            deleteDialogHome = null
                        },
                    ) { Text(stringResource(R.string.st_Homes_MoveItemsDelete)) }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { deleteDialogHome = null }) { Text(stringResource(R.string.st_Common_Cancel)) }
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = {
                            onDeleteHomeWithMove(homeToDelete.id, null)
                            deleteDialogHome = null
                        },
                    ) { Text(stringResource(R.string.st_Homes_DeleteAll), color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Row
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun HomeRow(
    home: DashboardHomeEntity,
    itemCount: Int = 0,
    selected: Boolean,
    lifted: Boolean,
    deletable: Boolean,
    armedForDelete: Boolean,
    offsetY: () -> Float,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit = {},
    onSetDefault: () -> Unit = {},
    onResetHome: () -> Unit = {},
    onArmDelete: () -> Unit,
    onDisarmDelete: () -> Unit,
    onDelete: () -> Unit,
    onMove: (delta: Int) -> Unit,
    dragHandle: Modifier,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val moveUpLabel = stringResource(R.string.st_Homes_MoveUp)
    val moveDownLabel = stringResource(R.string.st_Homes_MoveDown)
    val colors = MaterialTheme.colorScheme
    val accent = home.accentColorHex?.let { Color(it) } ?: colors.primary

    val lift by animateFloatAsState(
        targetValue = if (lifted) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "rowLift",
    )
    val container by animateColorAsState(
        targetValue = when {
            lifted -> colors.surfaceContainerHighest
            selected -> accent.copy(alpha = 0.14f)
            else -> colors.surfaceContainer
        },
        label = "rowContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected && !lifted) accent.copy(alpha = 0.5f) else Color.Transparent,
        label = "rowBorder",
    )

    ExpressiveSurface(
        shape = DashShape.Card,
        color = container,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (lifted) 1f else 0f)
            .graphicsLayer {
                translationY = offsetY()
                val s = 1f + 0.025f * lift
                scaleX = s
                scaleY = s
                shadowElevation = 16.dp.toPx() * lift
                shape = DashShape.Card
                clip = false
            }
            .bouncyClick { onOpen() }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(moveUpLabel) { onMove(-1); true },
                    CustomAccessibilityAction(moveDownLabel) { onMove(1); true },
                )
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveSurface(
                shape = DashShape.Tile,
                color = accent.copy(alpha = 0.18f),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        DashboardIconCatalog.resolve(home.iconName),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = home.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val defaultPrefix = stringResource(R.string.st_Homes_DefaultPrefix)
                val activePrefix = stringResource(R.string.st_Homes_ActivePrefix)
                val itemCountText = pluralStringResource(
                    R.plurals.st_Homes_ItemCount,
                    itemCount, itemCount
                )
                val meta = buildString {
                    if (home.isDefault) append(defaultPrefix)
                    if (selected) append(activePrefix)
                    append(itemCountText)
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) accent else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AnimatedContent(
                targetState = armedForDelete,
                transitionSpec = {
                    (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + scaleIn(initialScale = 0.92f)) togetherWith
                            fadeOut(spring(stiffness = Spring.StiffnessMedium))
                },
                label = "rowTrailing",
            ) { armed ->
                if (armed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDisarmDelete) { Text(stringResource(R.string.st_Common_Cancel)) }
                        com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                            onClick = onDelete,
                            shape = DashShape.Tile,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.errorContainer,
                                contentColor = colors.onErrorContainer,
                            ),
                        ) { Text(stringResource(R.string.lw_delete)) }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            ExpressiveIconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.MoreVert, stringResource(R.string.st_Homes_MoreActionsCd, home.title), modifier = Modifier.size(20.dp))
                            }
                            ExpressiveDropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.st_Homes_Edit)) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onEdit()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.st_Homes_Duplicate)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onDuplicate()
                                    },
                                )
                                if (!home.isDefault) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.st_Homes_SetDefault)) },
                                        leadingIcon = { Icon(Icons.Rounded.Star, null) },
                                        onClick = {
                                            menuExpanded = false
                                            onSetDefault()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.st_Homes_ResetThisHome)) },
                                    leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onResetHome()
                                    },
                                )
                                if (deletable) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.lw_delete), color = colors.error) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.error) },
                                        onClick = {
                                            menuExpanded = false
                                            onArmDelete()
                                        },
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .then(dragHandle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DragHandle,
                                contentDescription = stringResource(R.string.st_Homes_ReorderCd, home.title),
                                tint = if (lifted) accent else colors.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Editor
// ─────────────────────────────────────────────────────────────────────────────

private val HOME_ICON_NAMES: Map<String, Int> = mapOf(
    "home" to R.string.st_Homes_Icon_Home,
    "schedule" to R.string.st_Actions_IconSchedule,
    "music" to R.string.st_Actions_IconMusic,
    "construction" to R.string.st_Homes_Icon_Construction,
    "system" to R.string.st_Homes_Icon_System,
    "work" to R.string.st_Homes_Icon_Work,
    "star" to R.string.st_Homes_Icon_Star,
    "bolt" to R.string.st_Actions_IconBolt,
    "fitness" to R.string.st_Homes_Icon_Fitness,
    "school" to R.string.st_Homes_Icon_School,
    "palette" to R.string.st_Homes_Icon_Palette,
    "security" to R.string.st_Homes_Icon_Security,
    "explore" to R.string.st_Homes_Icon_Explore,
    "bookmark" to R.string.st_Homes_Icon_Bookmark,
    "folder" to R.string.st_Homes_Icon_Folder,
    "camera" to R.string.st_Homes_Icon_Camera,
    "code" to R.string.st_Homes_Icon_Code,
    "coffee" to R.string.st_Actions_IconCoffee,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeEditorCard(
    heading: String,
    isEditing: Boolean,
    title: String,
    onTitleChange: (String) -> Unit,
    iconKey: String,
    onIconChange: (String) -> Unit,
    accent: Long,
    onAccentChange: (Long) -> Unit,
    onDuplicateCurrent: () -> Unit = {},
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    val tint by animateColorAsState(Color(accent), label = "editorTint")
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    ExpressiveSurface(
        shape = DashShape.Card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isEditing) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val templates = listOf(
                        Triple(R.string.st_Homes_TemplateTime, "schedule", homeAccentPalette[0]),
                        Triple(R.string.st_Homes_TemplateMedia, "music", homeAccentPalette[2]),
                        Triple(R.string.st_Homes_TemplateUtilities, "construction", homeAccentPalette[4]),
                        Triple(R.string.st_Homes_TemplateSystem, "system", homeAccentPalette[5]),
                    )
                    templates.forEach { (tplTitleRes, tplIcon, tplColor) ->
                        val tplTitle = stringResource(tplTitleRes)
                        ExpressiveAssistChip(
                            onClick = {
                                onTitleChange(tplTitle)
                                onIconChange(tplIcon)
                                onAccentChange(tplColor)
                            },
                            label = { Text(tplTitle) },
                        )
                    }
                    ExpressiveAssistChip(
                        onClick = onDuplicateCurrent,
                        label = { Text(stringResource(R.string.st_Homes_CopyCurrent)) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ExpressiveOutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                label = { Text(stringResource(R.string.st_Homes_NameLabel)) },
                placeholder = { Text(stringResource(R.string.st_Homes_NamePlaceholder)) },
                leadingIcon = {
                    Icon(DashboardIconCatalog.resolve(iconKey), contentDescription = null, tint = tint)
                },
                singleLine = true,
                shape = DashShape.Tile,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.st_Homes_IconLabel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardIconCatalog.homeIcons.forEach { (key, icon) ->
                    val iconContentDescription = HOME_ICON_NAMES[key]?.let { stringResource(it) }
                    val selected = iconKey == key
                    val container by animateColorAsState(
                        targetValue = if (selected) tint.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        label = "iconContainer",
                    )
                    val content by animateColorAsState(
                        targetValue = if (selected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "iconContent",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                        label = "iconScale",
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(DashShape.Tile)
                            .background(container)
                            .clickable(role = Role.RadioButton) { onIconChange(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = iconContentDescription, tint = content, modifier = Modifier.size(22.dp))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.st_Homes_AccentColorLabel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                homeAccentPalette.forEach { hex ->
                    AccentSwatch(
                        color = Color(hex),
                        selected = accent == hex,
                        onClick = { onAccentChange(hex) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onCancel) { Text(stringResource(R.string.st_Common_Cancel)) }
                Spacer(Modifier.width(8.dp))
                com.frerox.toolz.ui.components.ToolzExpressiveButton(
                    onClick = onSubmit,
                    enabled = title.isNotBlank(),
                    shape = DashShape.Tile,
                ) {
                    Text(stringResource(if (isEditing) R.string.st_Actions_SaveChanges else R.string.st_Homes_CreateHome))
                }
            }
        }
    }
}

@Composable
private fun AccentSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.15f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "swatchScale",
    )
    Box(
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.st_Homes_Selected), tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Reorder engine (shared with PillStudioSheet)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Drag-to-reorder for a [LazyListState]-backed list.
 *
 * The dragged item is positioned from live layout info, so it stays glued to the
 * finger while neighbours swap and while the list autoscrolls. A swap is only
 * issued once the previous one has been laid out, which avoids double-swap
 * flicker. On release the item springs into its slot.
 *
 * Callers must not apply `Modifier.animateItem()` to a lifted item
 * ([isLifted]) and should apply [translationOf] as `translationY` in a
 * `graphicsLayer`.
 */
@Stable
internal class LazyReorderState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val edgePx: Float,
    private val canSwapWith: (key: Any) -> Boolean,
    private val onSwap: (dragged: Any, target: Any) -> Unit,
    private val onTick: () -> Unit,
) {
    var draggedKey by mutableStateOf<Any?>(null)
        private set
    private var settlingKey by mutableStateOf<Any?>(null)
    private var travel by mutableFloatStateOf(0f)
    private var anchor = 0f
    private var expectedIndex = -1
    private val settle = Animatable(0f)
    private var autoScrollJob: Job? = null
    private var settleJob: Job? = null

    fun isLifted(key: Any): Boolean = key == draggedKey || key == settlingKey

    /** Vertical offset to apply to [key] on top of its layout position. */
    fun translationOf(key: Any): Float = when (key) {
        draggedKey -> {
            val current = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset
            anchor + travel - (current ?: anchor.toInt())
        }
        settlingKey -> settle.value
        else -> 0f
    }

    fun start(key: Any) {
        val me = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        settleJob?.cancel()
        settlingKey = null
        anchor = me.offset.toFloat()
        travel = 0f
        expectedIndex = me.index
        draggedKey = key
        autoScrollJob?.cancel()
        autoScrollJob = scope.launch { autoScrollLoop() }
    }

    fun drag(dy: Float) {
        val key = draggedKey ?: return
        val layout = listState.layoutInfo
        val me = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        val lo = layout.viewportStartOffset - anchor
        val hi = maxOf(layout.viewportEndOffset - me.size - anchor, lo)
        travel = (travel + dy).coerceAtLeast(lo).coerceAtMost(hi)
        trySwap()
    }

    fun finish() {
        val key = draggedKey ?: return
        autoScrollJob?.cancel()
        val from = translationOf(key)
        settlingKey = key
        draggedKey = null
        settleJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            settle.snapTo(from)
            settle.animateTo(
                targetValue = 0f,
                animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium),
            )
            settlingKey = null
        }
    }

    private fun trySwap() {
        val key = draggedKey ?: return
        val infos = listState.layoutInfo.visibleItemsInfo
        val me = infos.firstOrNull { it.key == key } ?: return
        if (me.index != expectedIndex) return // previous swap still being laid out
        val center = anchor + travel + me.size / 2f
        val target = infos.firstOrNull {
            it.key != key && canSwapWith(it.key) && center >= it.offset && center < it.offset + it.size
        } ?: return
        expectedIndex = target.index
        onSwap(key, target.key)
        onTick()
    }

    private suspend fun autoScrollLoop() {
        var last = withFrameNanos { it }
        while (draggedKey != null) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now

            val layout = listState.layoutInfo
            val me = layout.visibleItemsInfo.firstOrNull { it.key == draggedKey } ?: continue
            val top = anchor + travel
            val bottom = top + me.size
            val startEdge = layout.viewportStartOffset + edgePx
            val endEdge = layout.viewportEndOffset - edgePx
            val speed = when {
                top < startEdge -> -((startEdge - top) / edgePx).coerceIn(0f, 1f) * MAX_SCROLL_PX_PER_SECOND
                bottom > endEdge -> ((bottom - endEdge) / edgePx).coerceIn(0f, 1f) * MAX_SCROLL_PX_PER_SECOND
                else -> 0f
            }
            if (speed != 0f) listState.scrollBy(speed * dt)
            trySwap()
        }
    }

    private companion object {
        const val MAX_SCROLL_PX_PER_SECOND = 1_400f
    }
}