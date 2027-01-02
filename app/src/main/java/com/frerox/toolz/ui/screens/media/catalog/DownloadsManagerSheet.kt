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

package com.frerox.toolz.ui.screens.media.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.catalog.DownloadStage
import com.frerox.toolz.data.catalog.MusicDownloadTask
import com.frerox.toolz.ui.components.AlbumArtImage
import com.frerox.toolz.ui.components.ExpressiveAlertDialog
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveSectionHeader
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsManagerSheet(
    tasks: List<MusicDownloadTask>,
    onCancel: (String) -> Unit,
    onCancelAll: () -> Unit,
    onRetry: (String) -> Unit,
    onClearFinished: () -> Unit,
    onPlayCompleted: (MusicDownloadTask) -> Unit,
    onDismiss: () -> Unit
) {
    val active = tasks.filter { it.stage.isActive }
    val failed = tasks.filter { it.stage == DownloadStage.FAILED }
    val completed = tasks.filter { it.stage == DownloadStage.COMPLETED }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(36.dp, 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "Downloads",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (active.isNotEmpty()) "${active.size} active (max 3 at a time)"
                        else "Up to 3 downloads at once",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    if (active.isNotEmpty()) {
                        ToolzExpressiveTextButton(onClick = onCancelAll) {
                            Text("Cancel all", color = MaterialTheme.colorScheme.error)
                        }
                    } else if (completed.isNotEmpty() || failed.isNotEmpty()) {
                        ToolzExpressiveTextButton(onClick = onClearFinished) {
                            Text("Clear")
                        }
                    }
                }
            }

            if (tasks.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                    Text("No downloads yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Songs you download from Catalog show progress here",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (active.isNotEmpty()) {
                        item { SectionLabel("Active") }
                        items(active, key = { "a_${it.track.id}" }) { task ->
                            DownloadTaskRow(
                                task = task,
                                onPrimaryAction = { onCancel(task.track.id) }
                            )
                        }
                    }
                    if (failed.isNotEmpty()) {
                        item { SectionLabel("Failed") }
                        items(failed, key = { "f_${it.track.id}" }) { task ->
                            DownloadTaskRow(
                                task = task,
                                onPrimaryAction = { onRetry(task.track.id) }
                            )
                        }
                    }
                    if (completed.isNotEmpty()) {
                        item { SectionLabel("Completed") }
                        items(completed, key = { "c_${it.track.id}" }) { task ->
                            DownloadTaskRow(
                                task = task,
                                onPrimaryAction = { onPlayCompleted(task) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    ExpressiveSectionHeader(
        title = text,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun DownloadTaskRow(
    task: MusicDownloadTask,
    onPrimaryAction: () -> Unit
) {
    ExpressiveCard(
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        compactGlass = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressiveSurface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    AlbumArtImage(
                        url = task.track.thumbnailUrl,
                        seed = task.track.id,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        iconSize = 20.dp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        task.track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        statusLine(task),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (task.stage == DownloadStage.FAILED) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ToolzExpressiveIconButton(
                    onClick = onPrimaryAction,
                    modifier = Modifier.size(38.dp)
                ) {
                    when (task.stage) {
                        DownloadStage.COMPLETED -> Icon(Icons.Rounded.PlayArrow, "Play downloaded song", tint = MaterialTheme.colorScheme.primary)
                        DownloadStage.FAILED -> Icon(Icons.Rounded.Refresh, "Retry download", tint = MaterialTheme.colorScheme.primary)
                        else -> Icon(Icons.Rounded.Close, "Cancel download", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (task.stage.isActive) {
                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 1f) String.format(Locale.US, "%.1f MB", mb)
    else "${bytes / 1024L} KB"
}

private fun statusLine(task: MusicDownloadTask): String {
    val fmt = "${task.format} · ${task.quality.lowercase().replaceFirstChar { it.uppercase() }}"
    return when (task.stage) {
        DownloadStage.QUEUED -> "$fmt · Queued"
        DownloadStage.RESOLVING -> "$fmt · Resolving stream"
        DownloadStage.DOWNLOADING -> {
            val pct = (task.progress * 100).toInt().coerceIn(0, 100)
            val sizePart = when {
                task.bytesDownloaded > 0L && task.totalBytes > 0L ->
                    " · ${formatBytes(task.bytesDownloaded)}/${formatBytes(task.totalBytes)}"
                task.bytesDownloaded > 0L -> " · ${formatBytes(task.bytesDownloaded)}"
                else -> ""
            }
            val speed = if (task.speedBytesPerSec > 0L) {
                " · ${formatBytes(task.speedBytesPerSec)}/s"
            } else ""
            "$fmt · $pct%$sizePart$speed"
        }
        DownloadStage.CONVERTING -> "$fmt · Converting"
        DownloadStage.TAGGING -> "$fmt · Saving tags"
        DownloadStage.COMPLETED -> "$fmt · Saved offline"
        DownloadStage.FAILED -> task.error ?: "Download failed"
        DownloadStage.CANCELLED -> "Cancelled"
    }
}

@Composable
fun DownloadLimitDialog(
    maxConcurrent: Int = 3,
    onOpenDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Download limit reached") },
        text = {
            Text(
                "Up to $maxConcurrent songs can download at the same time to keep speeds fast and reliable. " +
                    "Wait for one to finish or cancel an active download first."
            )
        },
        confirmButton = {
            ToolzExpressiveButton(onClick = { onDismiss(); onOpenDownloads() }) {
                Text("View downloads")
            }
        },
        dismissButton = {
            ToolzExpressiveTextButton(onClick = onDismiss) {
                Text("OK")
            }
        },
    )
}
