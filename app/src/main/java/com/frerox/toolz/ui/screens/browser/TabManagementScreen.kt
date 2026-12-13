/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.browser

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.frerox.toolz.R
import com.frerox.toolz.data.browser.BrowserAddressResolver
import com.frerox.toolz.data.browser.TabEntry
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.screens.search.components.PrivacyFaviconImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabManagementScreen(
    onBack: () -> Unit,
    onTabClick: (id: String, url: String) -> Unit,
    viewModel: WebViewViewModel = hiltViewModel(),
) {
    val tabs        by viewModel.tabs.collectAsState(initial = emptyList())
    val activeTabId by viewModel.activeTabId.collectAsState(initial = null)
    val haptic = rememberToolzHapticFeedback()

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showPrivateTabs by remember { mutableStateOf(false) }
    var showCloseAllDialog by remember { mutableStateOf(false) }
    val isMultiSelect by remember { derivedStateOf { selectedIds.isNotEmpty() } }

    val visibleTabs = remember(tabs, showPrivateTabs) {
        tabs.filter { it.isPrivate == showPrivateTabs }
    }
    val normalCount = remember(tabs) { tabs.count { !it.isPrivate } }
    val privateCount = remember(tabs) { tabs.count { it.isPrivate } }

    val openNewTab = {
        val tab = viewModel.addTab("about:blank", isPrivate = showPrivateTabs)
        onTabClick(tab.id, tab.url)
    }

    if (showCloseAllDialog) {
        AlertDialog(
            onDismissRequest = { showCloseAllDialog = false },
            title = { Text("Close all ${if (showPrivateTabs) "private " else ""}tabs?") },
            text = { Text("This will close all ${visibleTabs.size} open tabs.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCloseAllDialog = false
                        val idsToClose = visibleTabs.map { it.id }.toSet()
                        viewModel.closeTabs(idsToClose)
                    }
                ) {
                    Text("Close all", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            // Matches the web search home screen: rounded expressive header surface
            // wrapping the bar + segmented control, instead of a flat TopAppBar.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
                color = if (isMultiSelect) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = if (isMultiSelect) { { selectedIds = emptySet() } } else onBack) {
                            Icon(
                                if (isMultiSelect) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (isMultiSelect) "Cancel selection" else "Back"
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        if (isMultiSelect) {
                            Text(
                                "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open Tabs", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, modifier = Modifier.semantics { heading() })
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        "${tabs.size}",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        if (isMultiSelect) {
                            IconButton(onClick = { selectedIds = if (selectedIds.size == visibleTabs.size) emptySet() else visibleTabs.map { it.id }.toSet() }) {
                                Icon(Icons.Rounded.DoneAll, "Select all", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { viewModel.closeTabs(selectedIds); selectedIds = emptySet() }) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete selected", tint = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            if (visibleTabs.isNotEmpty()) {
                                IconButton(onClick = { showCloseAllDialog = true }) {
                                    Icon(Icons.Rounded.DeleteSweep, "Close all tabs", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = openNewTab) {
                                Icon(Icons.Rounded.Add, "New tab", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    // Normal / Private Segmented Control
                    if (!isMultiSelect) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(modifier = Modifier.fillMaxSize().height(48.dp).padding(3.dp)) {
                                    Surface(
                                        onClick = { showPrivateTabs = false },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                            .semantics {
                                                role = Role.Tab
                                                selected = !showPrivateTabs
                                                contentDescription = "Tabs, $normalCount tabs"
                                            },
                                        shape = RoundedCornerShape(19.dp),
                                        color = if (!showPrivateTabs) MaterialTheme.colorScheme.surface else Color.Transparent,
                                        shadowElevation = if (!showPrivateTabs) 1.dp else 0.dp
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                Icons.Rounded.Public,
                                                null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (!showPrivateTabs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "Tabs ($normalCount)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (!showPrivateTabs) FontWeight.Bold else FontWeight.Medium,
                                                color = if (!showPrivateTabs) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { showPrivateTabs = true },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                            .semantics {
                                                role = Role.Tab
                                                selected = showPrivateTabs
                                                contentDescription = "Private tabs, $privateCount tabs"
                                            },
                                        shape = RoundedCornerShape(19.dp),
                                        color = if (showPrivateTabs) MaterialTheme.colorScheme.surface else Color.Transparent,
                                        shadowElevation = if (showPrivateTabs) 1.dp else 0.dp
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                Icons.Rounded.VisibilityOff,
                                                null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (showPrivateTabs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "Private ($privateCount)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (showPrivateTabs) FontWeight.Bold else FontWeight.Medium,
                                                color = if (showPrivateTabs) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) { padding ->
        if (visibleTabs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (showPrivateTabs) Icons.Rounded.VisibilityOff else Icons.Rounded.Tab,
                                null,
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        if (showPrivateTabs) "No private tabs" else "No open tabs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = openNewTab,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (showPrivateTabs) "Open Private Tab" else "Open New Tab")
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 16.dp,
                    bottom = padding.calculateBottomPadding() + 88.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleTabs, key = { it.id }) { tab ->
                    val isSelected = selectedIds.contains(tab.id)
                    val isActive = tab.id == activeTabId

                    TabCard(
                        tab = tab,
                        isSelected = isSelected,
                        isActive = isActive,
                        isMultiSelect = isMultiSelect,
                        onClick = {
                            if (isMultiSelect) {
                                selectedIds = if (isSelected) selectedIds - tab.id else selectedIds + tab.id
                            } else {
                                viewModel.switchTab(tab.id)
                                onTabClick(tab.id, tab.url)
                            }
                        },
                        onLongClick = {
                            haptic.longClick()
                            if (!isMultiSelect) selectedIds = setOf(tab.id)
                        },
                        onClose = {
                            haptic.tick()
                            viewModel.closeTab(tab.id)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabCard(
    tab: TabEntry,
    isSelected: Boolean,
    isActive: Boolean,
    isMultiSelect: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onClose: () -> Unit,
) {
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        isActive -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    ExpressiveCard(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = RoundedCornerShape(20.dp),
        containerColor = containerColor,
        border = BorderStroke(if (isActive || isSelected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .semantics {
                selected = isSelected
                stateDescription = when {
                    isSelected -> "Selected"
                    isActive -> "Active tab"
                    tab.isPrivate -> "Private tab"
                    else -> ""
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        ) {
            // Header Row: Favicon, Domain, Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrivacyFaviconImage(url = tab.url, size = 18.dp)
                Text(
                    text = BrowserAddressResolver.displayHost(tab.url),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (tab.isPrivate) {
                    Icon(
                        Icons.Rounded.VisibilityOff,
                        contentDescription = "Private",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (!isMultiSelect) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close ${tab.title.ifBlank { BrowserAddressResolver.displayHost(tab.url) }}",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Body Area: Thumbnail preview or title card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                    .padding(8.dp),
                contentAlignment = Alignment.TopStart
            ) {
                // Direct BitmapFactory decode keyed by (path, version): Coil
                // caches by path string, and preview_<id>.jpg never changes
                // name, so refreshed previews never replaced the stale frame.
                val previewBmp = remember(tab.previewPath, tab.previewVersion) {
                    tab.previewPath?.let { path ->
                        runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()
                    }
                }
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = tab.title.ifBlank { "New Tab" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Bottom active indicator
            if (isActive) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    // No visible "Active" label (dot only, per user request).
                }
            }
        }
    }
}
