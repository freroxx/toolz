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

package com.frerox.toolz.ui.screens.browser.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.browser.DownloadItem
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.screens.browser.BrowserSheetHandle
import com.frerox.toolz.ui.screens.browser.browserGlassEnabled
import com.frerox.toolz.ui.screens.browser.browserGlassSheet
import com.frerox.toolz.ui.screens.dashboard.DashShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSheet(
    downloads: List<DownloadItem>,
    onDismiss: () -> Unit,
    onOpenFile: (DownloadItem) -> Unit,
    onShareFile: (DownloadItem) -> Unit,
    onDeleteFile: (DownloadItem) -> Unit,
    glassBackdrop: GlassScope? = null
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.browserGlassSheet(glassBackdrop),
        dragHandle = { BrowserSheetHandle() },
        shape = DashShape.Sheet,
        containerColor = if (browserGlassEnabled(glassBackdrop)) Color.Transparent
        else MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                "Downloads",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp).semantics { heading() }
            )

            if (downloads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No downloads yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(downloads) { item ->
                        DownloadItemRow(
                            item = item,
                            onClick = if (item.status == android.app.DownloadManager.STATUS_RUNNING ||
                                item.status == android.app.DownloadManager.STATUS_PENDING
                            ) {
                                null
                            } else {
                                { onOpenFile(item) }
                            },
                            onShare = { onShareFile(item) },
                            onDelete = { onDeleteFile(item) }
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
fun DownloadItemRow(
    item: DownloadItem,
    onClick: (() -> Unit)?,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val isDownloading = item.status == android.app.DownloadManager.STATUS_RUNNING ||
        item.status == android.app.DownloadManager.STATUS_PENDING
    ExpressiveSurface(
        shape = DashShape.Tile,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .liquidGlassTile(
                shape = DashShape.Tile,
                tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.22f),
            )
            .semantics {
            stateDescription = when {
                isDownloading -> "Downloading, ${(item.progress * 100).toInt()}%"
                item.status == android.app.DownloadManager.STATUS_SUCCESSFUL -> "Download complete"
                else -> "Download failed"
            }
        }
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = when {
                    item.mimeType?.contains("pdf") == true -> Icons.Rounded.Description
                    item.mimeType?.contains("audio") == true -> Icons.Rounded.MusicNote
                    item.mimeType?.contains("video") == true -> Icons.Rounded.Movie
                    item.mimeType?.contains("image") == true -> Icons.Rounded.Image
                    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isDownloading) "Downloading \u00B7 ${(item.progress * 100).toInt()}% of ${formatSize(item.totalSize)}"
                    else formatSize(item.totalSize),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.progress < 1f) {
                    Spacer(Modifier.height(4.dp))
                    com.frerox.toolz.ui.components.ExpressiveLinearProgressIndicator(
                        progress = { item.progress },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                }
            }

            ExpressiveIconButton(
                onClick = onShare,
                enabled = item.status == android.app.DownloadManager.STATUS_SUCCESSFUL,
            ) {
                Icon(Icons.Rounded.Share, "Share ${item.fileName}", modifier = Modifier.size(20.dp))
            }
            ExpressiveIconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, "Delete ${item.fileName}", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun formatSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format(Locale.US, "%.1f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}
