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

package com.frerox.toolz.data.catalog

import kotlinx.serialization.Serializable

@Serializable
enum class DownloadStage {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    CONVERTING,
    TAGGING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == RESOLVING || this == DOWNLOADING || this == CONVERTING || this == TAGGING

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

@Serializable
data class MusicDownloadTask(
    val track: CatalogTrack,
    val format: String = "M4A",
    val quality: String = "HIGH",
    val stage: DownloadStage = DownloadStage.QUEUED,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val error: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val outputUri: String? = null,
    val workId: String? = null
)

data class DownloadQualitySpec(
    val key: String,
    val label: String,
    val bitrateLabel: String,
    val approxMbPerMin: String,
    val description: String
) {
    companion object {
        fun forFormat(format: String): List<DownloadQualitySpec> = when (format.uppercase()) {
            "MP3" -> listOf(
                DownloadQualitySpec("HIGH", "High", "320 kbps", "~2.4 MB/min", "Maximum MP3 fidelity & broad compatibility"),
                DownloadQualitySpec("MEDIUM", "Medium", "192 kbps", "~1.4 MB/min", "Balanced quality and file size"),
                DownloadQualitySpec("LOW", "Low", "128 kbps", "~0.9 MB/min", "Compact size for storage saving")
            )
            "OPUS" -> listOf(
                DownloadQualitySpec("HIGH", "High", "160 kbps", "~1.2 MB/min", "Near-transparent Opus audio"),
                DownloadQualitySpec("MEDIUM", "Medium", "128 kbps", "~0.9 MB/min", "Efficient everyday listening"),
                DownloadQualitySpec("LOW", "Low", "64 kbps", "~0.5 MB/min", "Smallest download footprint")
            )
            else -> listOf(
                DownloadQualitySpec("HIGH", "High", "256 kbps", "~1.9 MB/min", "Fastest save, preserves native AAC when possible"),
                DownloadQualitySpec("MEDIUM", "Medium", "160 kbps", "~1.2 MB/min", "Balanced quality and size"),
                DownloadQualitySpec("LOW", "Low", "96 kbps", "~0.7 MB/min", "Compact download size")
            )
        }
    }
}

sealed class EnqueueDownloadResult {
    data object Enqueued : EnqueueDownloadResult()
    data object AlreadyActive : EnqueueDownloadResult()
    data class LimitReached(val maxConcurrent: Int, val activeCount: Int) : EnqueueDownloadResult()
}
