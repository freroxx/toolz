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

package com.frerox.toolz.data.notifications

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notifications",
    indices = [
        Index("timestamp"),
        Index("deletedAt"),
        Index("isPinned"),
        Index("packageName"),
        Index("category"),
    ],
)
data class NotificationEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val title: String?,
    val text: String?,
    val timestamp: Long,
    val category: String,
    val isSpam: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false,
    val deletedAt: Long? = null,
    val subText: String? = null,
    val bigText: String? = null,
    val channelName: String? = null,
    val notificationKey: String? = null,
    @ColumnInfo(defaultValue = "0") val isRemoved: Boolean = false,
) {
    val displayBody: String
        get() = bigText?.takeIf { it.isNotBlank() } ?: text.orEmpty()

    val isTrashed: Boolean
        get() = deletedAt != null
}
