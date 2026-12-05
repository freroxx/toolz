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

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DashboardDao {

    // ── Homes ─────────────────────────────────────────────────────────────────

    @Query("SELECT * FROM dashboard_homes ORDER BY sortOrder ASC, createdAt ASC")
    fun observeHomes(): Flow<List<DashboardHomeEntity>>

    @Query("SELECT * FROM dashboard_homes ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getHomesOnce(): List<DashboardHomeEntity>

    @Query("SELECT COUNT(*) FROM dashboard_homes")
    suspend fun getHomeCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHome(home: DashboardHomeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHomes(homes: List<DashboardHomeEntity>)

    @Query("DELETE FROM dashboard_homes WHERE id = :homeId")
    suspend fun deleteHome(homeId: String)

    @Query("DELETE FROM dashboard_homes")
    suspend fun deleteAllHomes()

    // ── Grid Items ────────────────────────────────────────────────────────────

    @Query("SELECT * FROM dashboard_grid_items ORDER BY homeId ASC, sortOrder ASC")
    fun observeAllGridItems(): Flow<List<DashboardGridItemEntity>>

    @Query("SELECT * FROM dashboard_grid_items WHERE homeId = :homeId ORDER BY sortOrder ASC")
    fun observeGridItemsForHome(homeId: String): Flow<List<DashboardGridItemEntity>>

    @Query("SELECT * FROM dashboard_grid_items ORDER BY homeId ASC, sortOrder ASC")
    suspend fun getAllGridItemsOnce(): List<DashboardGridItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGridItem(item: DashboardGridItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGridItems(items: List<DashboardGridItemEntity>)

    @Query("DELETE FROM dashboard_grid_items WHERE id = :itemId")
    suspend fun deleteGridItem(itemId: String)

    @Query("DELETE FROM dashboard_grid_items WHERE itemType IN ('ACTION_BUTTON', 'ACTION_WIDGET') AND refId = :actionId")
    suspend fun deleteGridItemsForAction(actionId: String)

    @Query("DELETE FROM dashboard_grid_items")
    suspend fun deleteAllGridItems()

    @Transaction
    suspend fun replaceHomeItems(homeId: String, items: List<DashboardGridItemEntity>) {
        // Re-index sortOrder sequentially before saving
        val ordered = items.mapIndexed { index, item -> item.copy(homeId = homeId, sortOrder = index) }
        upsertGridItems(ordered)
    }

    // ── Custom Actions ────────────────────────────────────────────────────────

    @Query("SELECT * FROM custom_actions ORDER BY runCount DESC, createdAt DESC")
    fun observeCustomActions(): Flow<List<CustomActionEntity>>

    @Query("SELECT * FROM custom_actions WHERE pinToPill = 1 ORDER BY runCount DESC, createdAt DESC")
    fun observePillCustomActions(): Flow<List<CustomActionEntity>>

    @Query("SELECT * FROM custom_actions ORDER BY runCount DESC, createdAt DESC")
    suspend fun getCustomActionsOnce(): List<CustomActionEntity>

    @Query("SELECT * FROM custom_actions WHERE id = :actionId LIMIT 1")
    suspend fun getCustomActionById(actionId: String): CustomActionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomAction(action: CustomActionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomActions(actions: List<CustomActionEntity>)

    @Query("UPDATE custom_actions SET runCount = runCount + 1, lastRunAt = :timestamp WHERE id = :actionId")
    suspend fun recordActionRun(actionId: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_actions WHERE id = :actionId")
    suspend fun deleteCustomAction(actionId: String)

    @Query("DELETE FROM custom_actions")
    suspend fun deleteAllCustomActions()

    // ── Usage Events (Offline Featured Engine) ────────────────────────────────

    @Query("SELECT * FROM tool_usage_events ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentUsageEvents(limit: Int = 2000): Flow<List<ToolUsageEventEntity>>

    @Query("SELECT * FROM tool_usage_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentUsageEventsOnce(limit: Int = 2000): List<ToolUsageEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsageEvent(event: ToolUsageEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsageEvents(events: List<ToolUsageEventEntity>)

    @Query("DELETE FROM tool_usage_events WHERE timestamp < :cutoffMillis")
    suspend fun pruneOldUsageEvents(cutoffMillis: Long)

    @Query("DELETE FROM tool_usage_events")
    suspend fun deleteAllUsageEvents()

    // ── Recommendation Feedback ───────────────────────────────────────────────

    @Query("SELECT * FROM tool_recommendation_feedback")
    fun observeRecommendationFeedback(): Flow<List<ToolRecommendationFeedbackEntity>>

    @Query("SELECT * FROM tool_recommendation_feedback")
    suspend fun getRecommendationFeedbackOnce(): List<ToolRecommendationFeedbackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeedback(feedback: ToolRecommendationFeedbackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeedbackList(list: List<ToolRecommendationFeedbackEntity>)

    @Query("DELETE FROM tool_recommendation_feedback")
    suspend fun deleteAllFeedback()

    // ── Atomic Backup Restore ─────────────────────────────────────────────────

    @Transaction
    suspend fun restoreBackupPayload(payload: DashboardBackupPayload) {
        deleteAllGridItems()
        deleteAllHomes()
        deleteAllCustomActions()
        deleteAllUsageEvents()
        deleteAllFeedback()

        if (payload.homes.isNotEmpty()) upsertHomes(payload.homes)
        if (payload.gridItems.isNotEmpty()) upsertGridItems(payload.gridItems)
        if (payload.customActions.isNotEmpty()) upsertCustomActions(payload.customActions)
        if (payload.usageEvents.isNotEmpty()) insertUsageEvents(payload.usageEvents)
        if (payload.recommendationFeedback.isNotEmpty()) upsertFeedbackList(payload.recommendationFeedback)
    }
}
