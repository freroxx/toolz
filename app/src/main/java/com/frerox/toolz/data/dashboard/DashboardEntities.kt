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

package com.frerox.toolz.data.dashboard

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Type of item placed on a Dashboard Home grid.
 */
object GridItemType {
    const val TOOL = "TOOL"
    const val WIDGET = "WIDGET"
    const val ACTION_BUTTON = "ACTION_BUTTON"
    const val ACTION_WIDGET = "ACTION_WIDGET"
    const val SECTION_HEADER = "SECTION_HEADER"
}

/**
 * Built-in widget reference IDs for [GridItemType.WIDGET].
 */
object DashboardWidgetRef {
    const val FEATURED = "widget_featured"
    const val STATS = "widget_stats"
    const val RECENT_TOOLS = "widget_recent_tools"
    const val QUICK_NOTES = "widget_quick_notes"
    const val CALENDAR_UPCOMING = "widget_calendar_upcoming"
}

/**
 * What a grid item is allowed to do in edit mode. Fixed-size / fixed-position
 * surfaces (status bar, control bar) are chrome and never become grid items,
 * but stats and notes are grid items that must not be resized.
 */
data class GridItemCapabilities(
    val canMove: Boolean = true,
    val canResize: Boolean = true,
    val canRemove: Boolean = true,
) {
    companion object {
        fun forItem(itemType: String, refId: String): GridItemCapabilities = when {
            itemType == GridItemType.WIDGET && refId == DashboardWidgetRef.STATS ->
                GridItemCapabilities(canMove = true, canResize = false, canRemove = true)
            itemType == GridItemType.WIDGET && refId == DashboardWidgetRef.QUICK_NOTES ->
                GridItemCapabilities(canMove = true, canResize = false, canRemove = true)
            itemType == GridItemType.SECTION_HEADER ->
                GridItemCapabilities(canMove = false, canResize = false, canRemove = true)
            else -> GridItemCapabilities()
        }
    }
}

/**
 * Span limits for a grid item, enforced during resize and edit mode.
 */
data class GridSpanLimits(
    val minSpanX: Int,
    val minSpanY: Int,
    val maxSpanX: Int,
    val maxSpanY: Int,
) {
    fun clamp(spanX: Int, spanY: Int, maxCols: Int = 4): Pair<Int, Int> {
        // coerceIn throws when min > max: a minSpanX wider than the grid
        // (e.g. a 4-wide widget on a 3-column setting) must not crash.
        val maxX = maxSpanX.coerceAtMost(maxCols).coerceAtLeast(minSpanX)
        val maxY = maxSpanY.coerceAtLeast(minSpanY)
        val clampedX = spanX.coerceIn(minSpanX, maxX)
        val clampedY = spanY.coerceIn(minSpanY, maxY)
        return clampedX to clampedY
    }

    companion object {
        fun forItem(itemType: String, refId: String): GridSpanLimits = when (itemType) {
            GridItemType.TOOL -> GridSpanLimits(minSpanX = 1, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
            GridItemType.ACTION_BUTTON -> GridSpanLimits(minSpanX = 1, minSpanY = 1, maxSpanX = 2, maxSpanY = 1)
            GridItemType.ACTION_WIDGET -> GridSpanLimits(minSpanX = 2, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
            GridItemType.SECTION_HEADER -> GridSpanLimits(minSpanX = 4, minSpanY = 1, maxSpanX = 4, maxSpanY = 1)
            GridItemType.WIDGET -> when (refId) {
                DashboardWidgetRef.STATS -> GridSpanLimits(minSpanX = 2, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
                DashboardWidgetRef.FEATURED -> GridSpanLimits(minSpanX = 4, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
                DashboardWidgetRef.QUICK_NOTES -> GridSpanLimits(minSpanX = 2, minSpanY = 2, maxSpanX = 4, maxSpanY = 2)
                DashboardWidgetRef.RECENT_TOOLS -> GridSpanLimits(minSpanX = 4, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
                DashboardWidgetRef.CALENDAR_UPCOMING -> GridSpanLimits(minSpanX = 2, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
                else -> GridSpanLimits(minSpanX = 2, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
            }
            else -> GridSpanLimits(minSpanX = 1, minSpanY = 1, maxSpanX = 4, maxSpanY = 2)
        }
    }
}

/**
 * A customizable Dashboard Home (replaces hardcoded DashboardTab enum).
 */
@Serializable
@Entity(tableName = "dashboard_homes")
data class DashboardHomeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val iconName: String,
    val accentColorHex: Long? = null,
    val sortOrder: Int,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * A named group of items on a Home. Sections own their tools: disabling a
 * section hides every item inside it, deleting one cascades its items. Every
 * item always belongs to exactly one section (a `General` fallback exists).
 */
@Serializable
@Entity(
    tableName = "dashboard_sections",
    foreignKeys = [
        ForeignKey(
            entity = DashboardHomeEntity::class,
            parentColumns = ["id"],
            childColumns = ["homeId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["homeId", "sortOrder"])],
)
data class DashboardSectionEntity(
    @PrimaryKey val id: String,
    val homeId: String,
    val title: String,
    val sortOrder: Int,
    val isEnabled: Boolean = true,
    val isCollapsed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * A single item placed on a [DashboardHomeEntity] grid.
 */
@Serializable
@Entity(
    tableName = "dashboard_grid_items",
    foreignKeys = [
        ForeignKey(
            entity = DashboardHomeEntity::class,
            parentColumns = ["id"],
            childColumns = ["homeId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = DashboardSectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["homeId", "sortOrder"]),
        Index(value = ["sectionId"]),
    ],
)
data class DashboardGridItemEntity(
    @PrimaryKey val id: String,
    val homeId: String,
    val itemType: String,
    val refId: String,
    val sortOrder: Int,
    val spanX: Int = 2,
    val spanY: Int = 2,
    val minSpanX: Int = 1,
    val minSpanY: Int = 1,
    val maxSpanX: Int = 4,
    val maxSpanY: Int = 2,
    val customLabel: String? = null,
    val customColorHex: Long? = null,
    /** Owning section. Null only exists transiently; the repo repairs it. */
    val sectionId: String? = null,
)

/**
 * A user-configured Custom Action targeting any Toolz tool.
 */
@Serializable
@Entity(
    tableName = "custom_actions",
    indices = [Index(value = ["toolRoute"])],
)
data class CustomActionEntity(
    @PrimaryKey val id: String,
    val toolRoute: String,
    val actionTypeId: String,
    val title: String,
    val subtitle: String? = null,
    val iconName: String,
    val colorHex: Long,
    val paramsJson: String = "{}",
    val openToolAfterRun: Boolean = false,
    val pinToPill: Boolean = false,
    val runCount: Int = 0,
    val lastRunAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * Explicit studio order (dashboard V4, DB v76). Appended last so fresh
     * installs and the ALTER-added column agree; pre-migration rows read 0
     * and fall back to createdAt ordering, preserving pill stability.
     */
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
)

/**
 * Lightweight local telemetry event powering the offline Featured ("For You") engine.
 * Never leaves the device.
 */
@Serializable
@Entity(
    tableName = "tool_usage_events",
    indices = [
        Index(value = ["route", "timestamp"]),
        Index(value = ["timestamp"]),
    ],
)
data class ToolUsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val route: String,
    val actionId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val hourOfDay: Int,
    val dayOfWeek: Int,
    val previousRoute: String? = null,
    val wasOffline: Boolean = false,
    val batteryLevel: Int = 100,
    val durationMs: Long = 0L,
)

/**
 * Explicit user feedback on Featured suggestions (dismiss cooldown / boost).
 */
@Serializable
@Entity(tableName = "tool_recommendation_feedback")
data class ToolRecommendationFeedbackEntity(
    @PrimaryKey val route: String,
    val dismissedUntil: Long = 0L,
    val boostScore: Float = 0f,
)

/**
 * Serializable bundle used by LocalBackupManager for `BackupItem.DASHBOARD_CUSTOMIZATION`.
 */
@Serializable
data class DashboardBackupPayload(
    val version: Int = 2,
    val homes: List<DashboardHomeEntity> = emptyList(),
    val sections: List<DashboardSectionEntity> = emptyList(),
    val gridItems: List<DashboardGridItemEntity> = emptyList(),
    val customActions: List<CustomActionEntity> = emptyList(),
    val usageEvents: List<ToolUsageEventEntity> = emptyList(),
    val recommendationFeedback: List<ToolRecommendationFeedbackEntity> = emptyList(),
    val recentToolEntries: List<String> = emptyList(),
    val recentToolsRows: Int? = null,
)
