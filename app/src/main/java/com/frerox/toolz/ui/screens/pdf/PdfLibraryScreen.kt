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

package com.frerox.toolz.ui.screens.pdf

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.data.pdf.PdfFile
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.screens.pdf.components.PdfCover
import com.frerox.toolz.ui.screens.pdf.components.formatPdfDate
import com.frerox.toolz.ui.screens.pdf.components.formatPdfSize
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveListItem
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Document list: search field + plain rows. Nothing else.
 */
@Composable
fun PdfLibraryScreen(
    viewModel: PdfViewModel,
    listState: LazyListState = rememberLazyListState(),
    onOpen: (PdfFile) -> Unit,
    onDelete: (PdfFile) -> Unit,
    onRename: (PdfFile) -> Unit,
    onAttachToNote: ((PdfFile) -> Unit)? = null,
    onImport: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val files by viewModel.pdfFiles.collectAsStateWithLifecycle()
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = rememberToolzHapticFeedback()
    val resumeScope = androidx.compose.runtime.rememberCoroutineScope()

    // File access gate: without All-files access the OS blocks opening
    // other apps' PDFs, so covers (and the reader) can't load them.
    var hasAccess by remember { mutableStateOf(viewModel.hasAllFilesAccess()) }
    // Bumped when access is granted so failed covers re-render.
    var coverReload by remember { mutableIntStateOf(0) }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* ON_RESUME observer below picks up the new grant */ }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                val now = viewModel.hasAllFilesAccess()
                if (now && !hasAccess) {
                    viewModel.refresh()
                    coverReload++
                }
                hasAccess = now
                // Entering/opening the tool always starts the vault at the
                // top instead of a stale offset (covers re-entry onto a
                // retained destination, where fresh composition doesn't run).
                resumeScope.launch {
                    try {
                        listState.scrollToItem(0)
                    } catch (_: Exception) {
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // Decode the first covers ahead of the rows so thumbnails are
    // already cached when they scroll into view.
    LaunchedEffect(files) {
        if (files.isNotEmpty()) viewModel.warmThumbnails(files)
    }

    Column(modifier.fillMaxSize()) {
        if (!hasAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            AccessBanner(
                onAllow = {
                    haptic.click()
                    settingsLauncher.launch(
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                    )
                }
            )
        }
        ExpressiveOutlinedTextField(
            value = query,
            onValueChange = { viewModel.setSearchQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Search documents") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    ExpressiveIconButton(onClick = { viewModel.setSearchQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp)
        )

        when {
            files.isEmpty() && query.isNotBlank() -> {
                LibraryMessage(
                    title = "No results",
                    body = "Nothing matches \"$query\".",
                    actionLabel = null,
                    onAction = {}
                )
            }

            files.isEmpty() -> {
                LibraryMessage(
                    title = "No documents",
                    body = "Import a PDF to start reading. Files stay on your device.",
                    actionLabel = "Import PDF",
                    onAction = onImport
                )
            }

            else -> {
                val pinned = remember(files) { files.filter { it.isPinned } }
                val rest = remember(files) { files.filterNot { it.isPinned } }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .fadingEdges(top = 12.dp, bottom = 32.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pinned.isNotEmpty()) {
                        item(key = "pinned-header") {
                            SectionHeader(
                                label = "Pinned",
                                icon = Icons.Rounded.PushPin
                            )
                        }
                        items(pinned, key = { "pinned-" + it.uri.toString() }) { file ->
                            PdfRow(
                                file = file,
                                viewModel = viewModel,
                                onOpen = { onOpen(file) },
                                onPin = { viewModel.togglePin(file.uri.toString()) },
                                onRename = { onRename(file) },
                                onDelete = { onDelete(file) },
                                onAttach = onAttachToNote?.let { { it(file) } },
                                coverReload = coverReload
                            )
                            LaunchedEffect(file.uri) { viewModel.prefetchInfo(file) }
                        }
                    }
                    if (rest.isNotEmpty()) {
                        if (pinned.isNotEmpty()) {
                            item(key = "all-header") {
                                SectionHeader(
                                    label = "All documents",
                                    icon = Icons.Rounded.Description
                                )
                            }
                        }
                        items(rest, key = { it.uri.toString() }) { file ->
                            PdfRow(
                                file = file,
                                viewModel = viewModel,
                                onOpen = { onOpen(file) },
                                onPin = { viewModel.togglePin(file.uri.toString()) },
                                onRename = { onRename(file) },
                                onDelete = { onDelete(file) },
                                onAttach = onAttachToNote?.let { { it(file) } },
                                coverReload = coverReload
                            )
                            LaunchedEffect(file.uri) { viewModel.prefetchInfo(file) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessBanner(onAllow: () -> Unit) {
    ExpressiveSurface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            Icon(
                Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Allow file access",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    "Needed for thumbnails and opening your PDFs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
            Spacer(Modifier.size(12.dp))
            com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = onAllow) {
                Text("Allow")
            }
        }
    }
}

@Composable
private fun SectionHeader(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.size(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PdfRow(
    file: PdfFile,
    viewModel: PdfViewModel,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onAttach: (() -> Unit)?,
    coverReload: Any? = null
) {
    var menu by remember { mutableStateOf(false) }
    val haptic = rememberToolzHapticFeedback()

    ExpressiveSurface(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            ExpressiveListItem(
                headlineContent = {
                    Text(
                        file.displayTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = {
                    Text(
                        documentSubtitle(file),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingContent = {
                    PdfCover(
                        uri = file.uri,
                        renderEngine = viewModel.pdfRenderEngine,
                        modifier = Modifier.size(width = 56.dp, height = 72.dp),
                        shape = RoundedCornerShape(12.dp),
                        reloadKey = coverReload
                    )
                },
                trailingContent = {
                    Box {
                        ExpressiveIconButton(
                            onClick = {
                                haptic.tick()
                                menu = true
                            }
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Document options")
                        }
                        ExpressiveDropdownMenu(
                            expanded = menu,
                            onDismissRequest = { menu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (file.isPinned) "Unpin" else "Pin") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                                onClick = { menu = false; haptic.tick(); onPin() }
                            )
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                onClick = { menu = false; onRename() }
                            )
                            if (onAttach != null) {
                                DropdownMenuItem(
                                    text = { Text("Attach to note") },
                                    leadingIcon = { Icon(Icons.Rounded.AttachFile, null) },
                                    onClick = { menu = false; onAttach() }
                                )
                            }
                            ExpressiveDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Delete",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = { menu = false; onDelete() }
                            )
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
            if (file.progress > 0f && file.pageCount > 1) {
                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                    progress = { file.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

private fun documentSubtitle(file: PdfFile): String {
    val parts = mutableListOf<String>()
    if (file.pageCount > 0) {
        parts += if (file.pageCount == 1) "1 page" else "${file.pageCount} pages"
        if (file.progress > 0f) parts += "page ${file.lastPage + 1}"
    }
    val size = formatPdfSize(file.size)
    if (size.isNotBlank()) parts += size
    val date = formatPdfDate(
        if (file.lastAccessed > 0) file.lastAccessed / 1000 else file.lastModified
    )
    if (date.isNotBlank()) parts += date
    if (file.isPinned) parts += "Pinned"
    return parts.joinToString(" · ")
}

@Composable
private fun LibraryMessage(
    title: String,
    body: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                Icons.Outlined.Description,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(20.dp))
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onAction) {
                    Icon(Icons.Rounded.PictureAsPdf, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(actionLabel)
                }
            }
        }
    }
}
