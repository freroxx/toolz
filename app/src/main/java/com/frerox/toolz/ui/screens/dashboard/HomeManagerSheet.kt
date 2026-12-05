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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.dashboard.DashboardHomeEntity
import com.frerox.toolz.data.dashboard.DashboardIconCatalog
import androidx.compose.foundation.lazy.rememberLazyListState
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager

private val homeAccentPalette: List<Long> = listOf(
    0xFF1E88E5, // Blue
    0xFF43A047, // Green
    0xFF8E24AA, // Purple
    0xFFE53935, // Red
    0xFFFB8C00, // Orange
    0xFF00ACC1, // Teal
    0xFFD81B60, // Pink
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeManagerSheet(
    homes: List<DashboardHomeEntity>,
    selectedHomeId: String,
    onDismiss: () -> Unit,
    onSelectHome: (String) -> Unit,
    onCreateHome: (title: String, iconName: String, accentColorHex: Long?) -> Unit,
    onUpdateHome: (DashboardHomeEntity) -> Unit,
    onReorderHomes: (List<String>) -> Unit,
    onDeleteHome: (String) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    var showCreateForm by remember { mutableStateOf(false) }
    var editingHome by remember { mutableStateOf<DashboardHomeEntity?>(null) }

    var draftTitle by remember { mutableStateOf("") }
    var draftIcon by remember { mutableStateOf("star") }
    var draftAccent by remember { mutableStateOf<Long?>(homeAccentPalette.first()) }

    fun openEditor(home: DashboardHomeEntity?) {
        editingHome = home
        draftTitle = home?.title ?: ""
        draftIcon = home?.iconName ?: "star"
        draftAccent = home?.accentColorHex ?: homeAccentPalette.first()
        showCreateForm = true
    }

    ModalBottomSheet(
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
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Manage Homes",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Organize your workspace like app pages",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = {
                        vibrationManager?.vibrateClick()
                        openEditor(null)
                    },
                    shape = DashShape.Tile,
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Home")
                }
            }

            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(
                visible = showCreateForm,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
            ) {
                Surface(
                    shape = DashShape.Card,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (editingHome == null) "Create a Home" else "Edit ${editingHome?.title}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it },
                            label = { Text("Home name") },
                            placeholder = { Text("Work, Morning, Focus…") },
                            singleLine = true,
                            shape = DashShape.Tile,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Icon",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DashboardIconCatalog.homeIcons.forEach { (key, icon) ->
                                val selected = draftIcon == key
                                val tint = draftAccent?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                                Surface(
                                    shape = DashShape.Tile,
                                    color = if (selected) tint.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(DashShape.Tile)
                                        .clickable {
                                            vibrationManager?.vibrateTick()
                                            draftIcon = key
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            icon,
                                            contentDescription = key,
                                            tint = if (selected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Accent color",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            homeAccentPalette.forEach { hex ->
                                val selected = draftAccent == hex
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            else Modifier
                                        )
                                        .clickable {
                                            vibrationManager?.vibrateTick()
                                            draftAccent = hex
                                        }
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { showCreateForm = false }) {
                                Text("Cancel")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    vibrationManager?.vibrateClick()
                                    val target = editingHome
                                    if (target == null) {
                                        onCreateHome(draftTitle, draftIcon, draftAccent)
                                    } else {
                                        onUpdateHome(
                                            target.copy(
                                                title = draftTitle.trim().ifEmpty { target.title },
                                                iconName = draftIcon,
                                                accentColorHex = draftAccent,
                                            )
                                        )
                                    }
                                    showCreateForm = false
                                },
                                shape = DashShape.Tile,
                            ) {
                                Text(if (editingHome == null) "Create Home" else "Save changes")
                            }
                        }
                    }
                }
            }

            val listState = rememberLazyListState()
            val performanceMode = LocalPerformanceMode.current
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(DashSpace.M),
                contentPadding = PaddingValues(vertical = DashSpace.Xs),
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .let {
                        if (performanceMode) it
                        else it.fadingEdges(listState, top = DashSpace.S, bottom = DashSpace.L)
                    },
            ) {
                itemsIndexed(homes, key = { _, h -> h.id }) { index, home ->
                    val isSelected = home.id == selectedHomeId
                    val accent = home.accentColorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                    Surface(
                        shape = DashShape.Card,
                        color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClick {
                                vibrationManager?.vibrateTick()
                                onSelectHome(home.id)
                                onDismiss()
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = DashShape.Tile,
                                color = accent.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        DashboardIconCatalog.resolve(home.iconName),
                                        null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = home.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (isSelected) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                    )
                                }
                            }

                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    vibrationManager?.vibrateTick()
                                    val ids = homes.map { it.id }.toMutableList()
                                    ids.removeAt(index)
                                    ids.add(index - 1, home.id)
                                    onReorderHomes(ids)
                                },
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, "Move up")
                            }
                            IconButton(
                                enabled = index < homes.lastIndex,
                                onClick = {
                                    vibrationManager?.vibrateTick()
                                    val ids = homes.map { it.id }.toMutableList()
                                    ids.removeAt(index)
                                    ids.add(index + 1, home.id)
                                    onReorderHomes(ids)
                                },
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "Move down")
                            }
                            IconButton(
                                onClick = {
                                    vibrationManager?.vibrateTick()
                                    openEditor(home)
                                },
                            ) {
                                Icon(Icons.Rounded.Edit, "Edit")
                            }
                            if (homes.size > 1) {
                                IconButton(
                                    onClick = {
                                        vibrationManager?.vibrateClick()
                                        onDeleteHome(home.id)
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        vibrationManager?.vibrateClick()
                        onResetDefaults()
                    },
                ) {
                    Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset layout")
                }
                Button(
                    onClick = onDismiss,
                    shape = DashShape.Card,
                ) {
                    Text("Done")
                }
            }
        }
    }
}
