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
import androidx.room.Upsert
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

    @Query("SELECT * FROM dashboard_homes WHERE id = :homeId LIMIT 1")
    suspend fun getHomeById(homeId: String): DashboardHomeEntity?

    @Upsert
    suspend fun upsertHome(home: DashboardHomeEntity)

    @Upsert
    suspend fun upsertHomes(homes: List<DashboardHomeEntity>)

    @Query("DELETE FROM dashboard_homes WHERE id = :homeId")
    suspend fun deleteHome(homeId: String)

    @Query("DELETE FROM dashboard_homes")
    suspend fun deleteAllHomes()

    @Transaction
    suspend fun reorderHomes(orderedIds: List<String>) {
        val allHomes = getHomesOnce()
        if (allHomes.isEmpty()) return
        val byId = allHomes.associateBy { it.id }
        val seen = HashSet<String>(allHomes.size)
        val ordered = mutableListOf<DashboardHomeEntity>()
        for (id in orderedIds) {
            val home = byId[id]
            if (home != null && seen.add(id)) {
                ordered += home
            }
        }
        for (home in allHomes) {
            if (seen.add(home.id)) {
                ordered += home
            }
        }
        val reindexed = ordered.mapIndexed { idx, home -> home.copy(sortOrder = idx) }
        upsertHomes(reindexed)
    }

    // ── Sections ──────────────────────────────────────────────────────────────

    @Query("SELECT * FROM dashboard_sections ORDER BY homeId ASC, sortOrder ASC, createdAt ASC")
    fun observeSections(): Flow<List<DashboardSectionEntity>>

    @Query("SELECT * FROM dashboard_sections WHERE homeId = :homeId ORDER BY sortOrder ASC, createdAt ASC")
    fun observeSectionsForHome(homeId: String): Flow<List<DashboardSectionEntity>>

    @Query("SELECT * FROM dashboard_sections ORDER BY homeId ASC, sortOrder ASC, createdAt ASC")
    suspend fun getSectionsOnce(): List<DashboardSectionEntity>

    @Query("SELECT * FROM dashboard_sections WHERE homeId = :homeId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getSectionsForHomeOnce(homeId: String): List<DashboardSectionEntity>

    @Upsert
    suspend fun upsertSection(section: DashboardSectionEntity)

    @Upsert
    suspend fun upsertSections(sections: List<DashboardSectionEntity>)

    @Query("DELETE FROM dashboard_sections WHERE id = :sectionId")
    suspend fun deleteSection(sectionId: String)

    @Query("DELETE FROM dashboard_sections")
    suspend fun deleteAllSections()

    @Query("DELETE FROM dashboard_grid_items WHERE sectionId = :sectionId")
    suspend fun deleteGridItemsBySection(sectionId: String)

    @Transaction
    suspend fun deleteSectionWithItems(sectionId: String) {
        deleteGridItemsBySection(sectionId)
        deleteSection(sectionId)
    }

    @Transaction
    suspend fun restoreSectionSnapshot(section: DashboardSectionEntity, items: List<DashboardGridItemEntity>) {
        upsertSection(section)
        if (items.isNotEmpty()) {
            upsertGridItems(items)
        }
    }

    // ── Grid Items ────────────────────────────────────────────────────────────

    @Query("SELECT * FROM dashboard_grid_items ORDER BY homeId ASC, sortOrder ASC")
    fun observeAllGridItems(): Flow<List<DashboardGridItemEntity>>

    @Query("SELECT * FROM dashboard_grid_items WHERE homeId = :homeId ORDER BY sortOrder ASC")
    fun observeGridItemsForHome(homeId: String): Flow<List<DashboardGridItemEntity>>

    @Query("SELECT * FROM dashboard_grid_items ORDER BY homeId ASC, sortOrder ASC")
    suspend fun getAllGridItemsOnce(): List<DashboardGridItemEntity>

    @Query("SELECT * FROM dashboard_grid_items WHERE id = :itemId LIMIT 1")
    suspend fun getById(itemId: String): DashboardGridItemEntity?

    @Query("SELECT * FROM dashboard_grid_items WHERE homeId = :homeId ORDER BY sortOrder ASC")
    suspend fun getForHome(homeId: String): List<DashboardGridItemEntity>

    @Upsert
    suspend fun upsertGridItem(item: DashboardGridItemEntity)

    @Upsert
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

    /**
     * Atomic drag-drop commit (see DashboardLayoutRepository.commitDragDrop).
     * All reads, the target-section resolution, and the diff-only upserts run
     * in this single transaction, mirroring [restoreBackupPayload]. Returns
     * false without writing when the moved item or the target home is gone,
     * or when a non-null [targetSectionId] does not belong to the target
     * home (an explicit section drop is never silently retargeted with its
     * index reinterpreted in another section; only a null section falls
     * back to General/first).
     */
    @Transaction
    suspend fun commitDragDropTx(
        itemId: String,
        targetHomeId: String,
        targetSectionId: String?,
        targetIndex: Int?,
        originHomeId: String,
        originOrderedItemIds: List<String>?,
        generalTitle: String = "General",
    ): Boolean {
        val movedItem = getById(itemId) ?: return false
        getHomeById(targetHomeId) ?: return false

        val effectiveOriginHomeId = movedItem.homeId
        val sameHome = effectiveOriginHomeId == targetHomeId

        var targetSections = getSectionsForHomeOnce(targetHomeId)
        val resolvedTargetSectionId = resolveDragDropTargetSectionId(targetSections, targetSectionId)
            ?: if (targetSectionId != null) {
                return false
            } else {
                DashboardSectionEntity(
                    id = "sec_${targetHomeId}_general",
                    homeId = targetHomeId,
                    title = generalTitle,
                    sortOrder = 0,
                ).also { created ->
                    upsertSection(created)
                    targetSections = targetSections + created
                }.id
            }
        val resolvedTargetSection = targetSections.first { it.id == resolvedTargetSectionId }

        val originItems = getForHome(effectiveOriginHomeId)
        val targetItems = if (sameHome) originItems else getForHome(targetHomeId)
        val originSections = if (sameHome) targetSections else getSectionsForHomeOnce(effectiveOriginHomeId)

        val updates = planCommitDragDrop(
            movedItem = movedItem,
            originHomeId = originHomeId,
            targetHomeId = targetHomeId,
            resolvedTargetSectionId = resolvedTargetSection.id,
            targetIndex = targetIndex,
            originOrderedItemIds = originOrderedItemIds,
            originItems = originItems,
            originSections = originSections,
            targetItems = targetItems,
            targetSections = targetSections,
        )
        if (updates.isNotEmpty()) {
            upsertGridItems(updates)
        }
        return true
    }

    // ── Custom Actions ────────────────────────────────────────────────────────

    // Explicit studio order first; createdAt/id keep pre-sortOrder rows
    // (all zero after the v76 migration) in stable creation order instead
    // of runCount order reshuffling lists under the user after each run.
    @Query("SELECT * FROM custom_actions ORDER BY sortOrder ASC, createdAt ASC, id ASC")
    fun observeCustomActions(): Flow<List<CustomActionEntity>>

    // Stable sortOrder+creation order, NOT runCount: executor bumps runCount
    // on every run, so runCount ordering reshuffled pill pager pages under
    // the user after each tap.
    // LIMIT mirrors PillPageId.MAX_PINNED_ACTIONS (SQL cannot reference the const).
    @Query("SELECT * FROM custom_actions WHERE pinToPill = 1 ORDER BY sortOrder ASC, createdAt ASC, id ASC LIMIT 6")
    fun observePillCustomActions(): Flow<List<CustomActionEntity>>

    @Query("SELECT * FROM custom_actions ORDER BY sortOrder ASC, createdAt ASC, id ASC")
    suspend fun getCustomActionsOnce(): List<CustomActionEntity>

    @Query("SELECT * FROM custom_actions WHERE id = :actionId LIMIT 1")
    suspend fun getCustomActionById(actionId: String): CustomActionEntity?

    @Upsert
    suspend fun upsertCustomAction(action: CustomActionEntity)

    @Upsert
    suspend fun upsertCustomActions(actions: List<CustomActionEntity>)

    @Query("UPDATE custom_actions SET runCount = runCount + 1, lastRunAt = :timestamp WHERE id = :actionId")
    suspend fun recordActionRun(actionId: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_actions WHERE id = :actionId")
    suspend fun deleteCustomAction(actionId: String)

    @Query("DELETE FROM custom_actions")
    suspend fun deleteAllCustomActions()

    /**
     * Atomically deletes an action and every grid tile referencing it, so a
     * crash or failure between the two deletes can never strand dead tiles
     * (or a live action whose tiles vanished).
     */
    @Transaction
    suspend fun deleteCustomActionWithTiles(actionId: String) {
        deleteGridItemsForAction(actionId)
        deleteCustomAction(actionId)
    }

    /**
     * Edit-into-duplicate cleanup (see DashboardLayoutRepository.saveCustomAction):
     * repoints the source action's tiles to the survivor and deletes the
     * source row, atomically. Tiles are dropped instead of repointed when
     * the survivor already has an action tile on the same home — plan
     * computed fresh from live rows via [planMergeSourceCleanup], so the
     * repoint/delete/upsert sequence can never strand half-moved tiles.
     * Note this deletes ONLY the source row (plain [deleteCustomAction]):
     * its tiles have already been repointed or dropped by the plan.
     */
    @Transaction
    suspend fun mergeCustomActionSourceCleanup(sourceId: String, survivorId: String) {
        if (sourceId == survivorId) return
        val plan = planMergeSourceCleanup(sourceId, survivorId, getAllGridItemsOnce())
        if (plan.tilesToRepoint.isNotEmpty()) {
            upsertGridItems(plan.tilesToRepoint)
        }
        plan.tileIdsToDrop.forEach { deleteGridItem(it) }
        deleteCustomAction(sourceId)
    }

    /**
     * Atomically restores a deleted action snapshot (undo). Tiles whose home
     * no longer exists are dropped; tiles whose section is gone (or belongs
     * to another home) are reassigned to their home's General/first section
     * — creating General when the home somehow has none — so a restore can
     * never throw a foreign-key error.
     */
    @Transaction
    suspend fun restoreCustomActionSnapshot(
        action: CustomActionEntity,
        tiles: List<DashboardGridItemEntity>,
        generalTitle: String = "General",
    ) {
        upsertCustomAction(action)
        if (tiles.isEmpty()) return
        val validHomeIds = getHomesOnce().mapTo(HashSet()) { it.id }
        val sectionIdsByHome = getSectionsOnce().groupBy { it.homeId }
        val generalIdByHome = mutableMapOf<String, String>()
        suspend fun generalIdFor(homeId: String): String {
            generalIdByHome[homeId]?.let { return it }
            val homeSections = sectionIdsByHome[homeId].orEmpty()
            val existing = homeSections.firstOrNull { it.isSeededGeneral() }?.id
                ?: homeSections.firstOrNull { it.title.equals("General", ignoreCase = true) }?.id
                ?: homeSections
                    .sortedWith(compareBy({ it.sortOrder }, { it.createdAt }, { it.id }))
                    .firstOrNull()?.id
            val resolved = if (existing != null) {
                existing
            } else {
                val created = DashboardSectionEntity(
                    id = "sec_${homeId}_general",
                    homeId = homeId,
                    title = generalTitle,
                    sortOrder = 0,
                )
                upsertSection(created)
                created.id
            }
            generalIdByHome[homeId] = resolved
            return resolved
        }
        val restoredTiles = tiles
            .filter { it.homeId in validHomeIds }
            .map { tile ->
                val tileSectionValid = tile.sectionId != null &&
                    sectionIdsByHome[tile.homeId].orEmpty().any { it.id == tile.sectionId }
                if (tileSectionValid) tile else tile.copy(sectionId = generalIdFor(tile.homeId))
            }
        if (restoredTiles.isNotEmpty()) {
            upsertGridItems(restoredTiles)
        }
    }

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
    suspend fun restoreBackupPayload(payload: DashboardBackupPayload, generalTitle: String = "General"): Boolean {
        // Empty-payload guard (E1): a backup with no homes/sections/items/
        // actions is far more likely a truncated or hand-edited file than an
        // intentional blank dashboard. If the live dashboard has any of
        // those rows, abort before the deletes below instead of wiping it.
        // Checked inside the transaction, before any delete runs.
        val payloadIsEmpty = payload.gridItems.isEmpty() && payload.homes.isEmpty() &&
            payload.sections.isEmpty() && payload.customActions.isEmpty()
        if (payloadIsEmpty) {
            val currentHasData = getHomeCount() > 0 ||
                getSectionsOnce().isNotEmpty() ||
                getAllGridItemsOnce().isNotEmpty() ||
                getCustomActionsOnce().isNotEmpty() ||
                getRecentUsageEventsOnce(limit = 1).isNotEmpty() ||
                getRecommendationFeedbackOnce().isNotEmpty()
            if (currentHasData) {
                android.util.Log.w(
                    "DashboardDao",
                    "restoreBackupPayload aborted: payload is empty but the current dashboard has data; refusing to wipe it",
                )
                return false
            }
        }
        deleteAllGridItems()
        deleteAllSections()
        deleteAllHomes()
        deleteAllCustomActions()
        deleteAllUsageEvents()
        deleteAllFeedback()

        if (payload.homes.isNotEmpty()) upsertHomes(payload.homes)

        val sectionsToRestore = if (payload.sections.isNotEmpty()) {
            payload.sections
        } else {
            payload.homes.mapIndexed { idx, home ->
                DashboardSectionEntity(
                    id = "sec_${home.id}_general",
                    homeId = home.id,
                    title = generalTitle,
                    sortOrder = 0,
                    isEnabled = true,
                    isCollapsed = false,
                )
            }
        }
        if (sectionsToRestore.isNotEmpty()) upsertSections(sectionsToRestore)

        val generalByHome = sectionsToRestore.groupBy { it.homeId }
            .mapValues { (_, list) -> list.first().id }
        val validSectionIds = sectionsToRestore.mapTo(HashSet()) { it.id }

        val itemsToRestore = payload.gridItems
            .filter { it.itemType != GridItemType.SECTION_HEADER }
            .map { item ->
                val resolvedSection = item.sectionId?.takeIf { it in validSectionIds }
                    ?: generalByHome[item.homeId]
                item.copy(sectionId = resolvedSection)
            }
        if (itemsToRestore.isNotEmpty()) upsertGridItems(itemsToRestore)
        // A hand-edited/merged backup can carry duplicate or blank action
        // ids; upserting those collides on the PK and can abort the restore.
        val actionsToRestore = payload.customActions
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
        if (actionsToRestore.isNotEmpty()) upsertCustomActions(actionsToRestore)
        if (payload.usageEvents.isNotEmpty()) insertUsageEvents(payload.usageEvents)
        if (payload.recommendationFeedback.isNotEmpty()) upsertFeedbackList(payload.recommendationFeedback)
        return true
    }
}
