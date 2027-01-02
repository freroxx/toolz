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

package com.frerox.toolz.ui.screens.media.sections

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.data.music.MusicPlayEvent
import com.frerox.toolz.data.music.MusicTrack
import com.frerox.toolz.data.music.Playlist
import com.frerox.toolz.ui.components.AlbumArtImage
import com.frerox.toolz.ui.screens.media.formatDuration
import com.frerox.toolz.ui.screens.media.rememberDynamicColors
import com.frerox.toolz.ui.theme.LocalIsDarkTheme
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Per-track stats bottom sheet styled dynamically with the track's album art
 * colors blended gently into the active Toolz theme surface.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrackStatsSheet(
    track: MusicTrack,
    playlists: List<Playlist>,
    playEvents: List<MusicPlayEvent> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val dynamicColors = rememberDynamicColors(track.thumbnailUri, isDark)
    val baseSurface = MaterialTheme.colorScheme.surface
    val tintedSheetColor = lerp(baseSurface, dynamicColors.primary, if (isDark) 0.10f else 0.05f)
    val tintedCardColor = lerp(MaterialTheme.colorScheme.surfaceContainerLow, dynamicColors.primary, if (isDark) 0.11f else 0.06f)
    val heroAccentBg = lerp(MaterialTheme.colorScheme.primaryContainer, dynamicColors.primary, if (isDark) 0.35f else 0.28f)
    val accent = lerp(MaterialTheme.colorScheme.primary, dynamicColors.primary, 0.55f)

    val containingPlaylists = remember(track.uri, playlists) {
        playlists.filter { it.trackUris.contains(track.uri) }
    }

    val folderName = remember(track.path, track.sourceUrl) {
        when {
            !track.path.isNullOrBlank() -> File(track.path).parentFile?.name ?: "Storage"
            !track.sourceUrl.isNullOrBlank() -> "Online Catalog"
            else -> "Unknown"
        }
    }

    val fileFormat = remember(track.path, track.sourceUrl) {
        when {
            !track.path.isNullOrBlank() -> File(track.path).extension.uppercase(Locale.US).ifBlank { "AUDIO" }
            !track.sourceUrl.isNullOrBlank() -> "STREAM"
            else -> "AUDIO"
        }
    }

    val sourceKind = remember(track.path, track.sourceUrl) {
        when {
            !track.path.isNullOrBlank() && !track.sourceUrl.isNullOrBlank() -> "Downloaded from Catalog"
            !track.path.isNullOrBlank() -> "Local file"
            !track.sourceUrl.isNullOrBlank() -> "Online stream"
            else -> "Library item"
        }
    }

    val avgCompletionPct = remember(track.totalListenMs, track.playCount, track.duration, playEvents) {
        if (playEvents.isNotEmpty()) {
            (playEvents.map { it.completionRatio }.average() * 100.0).toInt().coerceIn(0, 100)
        } else if (track.playCount > 0 && track.duration > 0L) {
            ((track.totalListenMs.toDouble() / (track.playCount.toDouble() * track.duration.toDouble())) * 100.0)
                .toInt()
                .coerceIn(0, 100)
        } else null
    }

    val karaokeEvents = remember(playEvents) {
        playEvents.filter { it.mode == "KARAOKE" || it.mode == "SING_CONFIDENTLY" }
    }
    val karaokeScores = remember(karaokeEvents) {
        karaokeEvents.mapNotNull { it.karaokeScore }
    }
    val totalKaraokeSessions = maxOf(track.karaokeSingCount, karaokeEvents.size)
    val totalKaraokeMs = maxOf(track.karaokeListenMs, karaokeEvents.sumOf { it.listenedMs })
    val peakHourLabel = remember(playEvents) {
        val h = playEvents.groupBy { it.hourOfDay }.maxByOrNull { it.value.size }?.key ?: return@remember null
        String.format(Locale.US, "%02d:00", h)
    }
    val topEqPreset = remember(playEvents) {
        playEvents.groupBy { it.equalizerPreset }.maxByOrNull { it.value.size }?.key
    }
    val topSpeed = remember(playEvents) {
        playEvents.groupBy { it.playbackSpeed }.maxByOrNull { it.value.size }?.key
    }
    val completedCount = remember(playEvents) { playEvents.count { it.wasCompleted } }
    val skippedCount = remember(playEvents) { playEvents.count { it.wasSkipped } }
    val offlineEventsMs = remember(playEvents) { playEvents.filter { it.isOffline }.sumOf { it.listenedMs } }
    val onlineEventsMs = remember(playEvents) { playEvents.filter { !it.isOffline }.sumOf { it.listenedMs } }

    val lyricsLabel = remember(track.aiLyrics, track.lrcOffsetMs) {
        val status = when {
            track.aiLyrics.isNullOrBlank() -> "None cached"
            Regex("\\[\\d{1,2}:\\d{2}[.:|]\\d{1,3}]").containsMatchIn(track.aiLyrics) -> "Synced (.lrc)"
            else -> "Plain text"
        }
        if (track.lrcOffsetMs != 0L) {
            val sign = if (track.lrcOffsetMs > 0) "+" else ""
            "$status · ${sign}${track.lrcOffsetMs}ms"
        } else status
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = tintedSheetColor,
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(36.dp, 4.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header with album cover + metadata + close button
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AlbumArtImage(
                    url = track.thumbnailUri,
                    seed = track.uri,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (track.isFavorite) {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = "Favorite",
                                tint = Color(0xFFE0555C),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(track.artist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist")
                            track.album?.takeIf { it.isNotBlank() && it != "<unknown>" }?.let {
                                append(" · ")
                                append(it)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$fileFormat · ${formatDuration(track.duration)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = accent,
                        fontWeight = FontWeight.Medium
                    )
                }
                ExpressiveIconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Hero stat pair
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    heroAccentBg.copy(alpha = 0.72f),
                                    tintedCardColor
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Listening time",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatStatsDuration(track.totalListenMs),
                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(tintedCardColor)
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Plays",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${track.playCount}",
                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Activity group
            StatsGroupCard(containerColor = tintedCardColor) {
                StatsRow(
                    icon = Icons.Rounded.History,
                    accent = accent,
                    label = "Last played",
                    value = formatStatsDate(track.lastPlayed, neverLabel = "Never played")
                )
                StatsDivider()
                StatsRow(
                    icon = Icons.Rounded.CalendarToday,
                    accent = accent,
                    label = "Date added",
                    value = formatStatsDate(track.dateAdded, neverLabel = "Unknown")
                )
                StatsDivider()
                StatsRow(
                    icon = Icons.Rounded.Mic,
                    accent = accent,
                    label = "Karaoke",
                    value = buildString {
                        append(if (totalKaraokeSessions == 1) "1 session" else "$totalKaraokeSessions sessions")
                        if (totalKaraokeMs > 0L) {
                            append(" · ")
                            append(formatStatsDuration(totalKaraokeMs))
                        }
                    }
                )
                if (karaokeScores.isNotEmpty()) {
                    StatsDivider()
                    StatsRow(
                        icon = Icons.Rounded.Mic,
                        accent = accent,
                        label = "Karaoke score",
                        value = "Best ${karaokeScores.max()}% · Avg ${karaokeScores.average().toInt()}%"
                    )
                }
                if (avgCompletionPct != null) {
                    StatsDivider()
                    StatsRow(
                        icon = Icons.Rounded.Percent,
                        accent = accent,
                        label = "Avg. completion",
                        value = "$avgCompletionPct%"
                    )
                }
                if (playEvents.isNotEmpty()) {
                    StatsDivider()
                    StatsRow(
                        icon = Icons.Rounded.History,
                        accent = accent,
                        label = "Play history",
                        value = "$completedCount finished · $skippedCount skipped"
                    )
                    if (peakHourLabel != null) {
                        StatsDivider()
                        StatsRow(
                            icon = Icons.Rounded.Timer,
                            accent = accent,
                            label = "Peak hour",
                            value = peakHourLabel
                        )
                    }
                    if (!topEqPreset.isNullOrBlank() || topSpeed != null) {
                        StatsDivider()
                        StatsRow(
                            icon = Icons.Rounded.Lyrics,
                            accent = accent,
                            label = "Preferred playback",
                            value = buildString {
                                append(topEqPreset ?: "Flat")
                                if (topSpeed != null) {
                                    append(" · ")
                                    append(String.format(Locale.US, "%.1fx", topSpeed))
                                }
                            }
                        )
                    }
                    if (offlineEventsMs > 0L || onlineEventsMs > 0L) {
                        StatsDivider()
                        StatsRow(
                            icon = Icons.Rounded.Storage,
                            accent = accent,
                            label = "Offline / online",
                            value = "${formatStatsDuration(offlineEventsMs)} / ${formatStatsDuration(onlineEventsMs)}"
                        )
                    }
                }
            }

            // Collection & File group
            StatsGroupCard(containerColor = tintedCardColor) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    StatsRowContent(
                        icon = Icons.Rounded.Folder,
                        accent = accent,
                        label = "Playlists",
                        value = when (containingPlaylists.size) {
                            0 -> "Not in any playlist"
                            1 -> "In 1 playlist"
                            else -> "In ${containingPlaylists.size} playlists"
                        }
                    )
                    if (containingPlaylists.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.padding(start = 34.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            containingPlaylists.forEach { playlist ->
                                ExpressiveSurface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = accent.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        playlist.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                StatsDivider()
                StatsRow(
                    icon = Icons.Rounded.Lyrics,
                    accent = accent,
                    label = "Lyrics",
                    value = lyricsLabel
                )
                StatsDivider()
                StatsRow(
                    icon = Icons.Rounded.Storage,
                    accent = accent,
                    label = "Source & size",
                    value = if (track.sizeBytes > 0L) "$sourceKind · ${formatFileSize(track.sizeBytes)}" else sourceKind
                )
                StatsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !track.path.isNullOrBlank() || !track.sourceUrl.isNullOrBlank()) {
                            val toCopy = track.path ?: track.sourceUrl ?: return@clickable
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Track location", toCopy))
                            Toast.makeText(context, "Location copied", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Location · $folderName",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = track.path ?: track.sourceUrl ?: "Unknown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!track.path.isNullOrBlank() || !track.sourceUrl.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy location",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsGroupCard(
    containerColor: Color,
    content: @Composable () -> Unit
) {
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun StatsDivider() {
    ExpressiveDivider(
        modifier = Modifier.padding(start = 50.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    )
}

@Composable
private fun StatsRow(
    icon: ImageVector,
    accent: Color,
    label: String,
    value: String
) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        StatsRowContent(icon = icon, accent = accent, label = label, value = value)
    }
}

@Composable
private fun StatsRowContent(
    icon: ImageVector,
    accent: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatStatsDuration(ms: Long): String {
    if (ms <= 0L) return "0m"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}

private fun formatStatsDate(timestampMs: Long, neverLabel: String): String {
    if (timestampMs <= 0L) return neverLabel
    val now = System.currentTimeMillis()
    val rel = if (now - timestampMs in 0L..(7 * DateUtils.DAY_IN_MILLIS)) {
        DateUtils.getRelativeTimeSpanString(timestampMs, now, DateUtils.MINUTE_IN_MILLIS).toString()
    } else {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestampMs))
    }
    return rel
}

private fun formatFileSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}
