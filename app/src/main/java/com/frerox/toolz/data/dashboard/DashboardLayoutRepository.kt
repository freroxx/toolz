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

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.frerox.toolz.R
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.screens.dashboard.ToolCategory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Curated icon lookup for Homes and Custom Actions so icon names persist cleanly in Room.
 */
object DashboardIconCatalog {
    val homeIcons: List<Pair<String, ImageVector>> = listOf(
        "home" to Icons.Rounded.Home,
        "schedule" to Icons.Rounded.Schedule,
        "music" to Icons.Rounded.LibraryMusic,
        "construction" to Icons.Rounded.Construction,
        "system" to Icons.Rounded.SettingsInputComponent,
        "work" to Icons.Rounded.Work,
        "star" to Icons.Rounded.AutoAwesome,
        "bolt" to Icons.Rounded.Bolt,
        "fitness" to Icons.Rounded.FitnessCenter,
        "school" to Icons.Rounded.School,
        "palette" to Icons.Rounded.Palette,
        "security" to Icons.Rounded.Security,
        "explore" to Icons.Rounded.Explore,
        "bookmark" to Icons.Rounded.Bookmark,
        "folder" to Icons.Rounded.Folder,
        "camera" to Icons.Rounded.PhotoCamera,
        "code" to Icons.Rounded.Code,
        "coffee" to Icons.Rounded.Coffee,
    )

    val actionIcons: List<Pair<String, ImageVector>> = listOf(
        "bolt" to Icons.Rounded.Bolt,
        "timer" to Icons.Rounded.Timer,
        "play" to Icons.Rounded.PlayArrow,
        "mic" to Icons.Rounded.Mic,
        "flashlight" to Icons.Rounded.FlashlightOn,
        "note" to Icons.Rounded.EditNote,
        "task" to Icons.Rounded.TaskAlt,
        "coffee" to Icons.Rounded.Coffee,
        "pomodoro" to Icons.Rounded.AvTimer,
        "qr" to Icons.Rounded.QrCodeScanner,
        "music" to Icons.Rounded.MusicNote,
        "key" to Icons.Rounded.Key,
        "cleaning" to Icons.Rounded.CleaningServices,
        "ai" to Icons.Rounded.AutoAwesome,
        "compass" to Icons.Rounded.Explore,
        "calculate" to Icons.Rounded.Calculate,
        "download" to Icons.Rounded.CloudDownload,
        "speed" to Icons.Rounded.Speed,
    )

    private val allMap: Map<String, ImageVector> = (homeIcons + actionIcons).toMap()

    fun resolve(name: String?, fallback: ImageVector = Icons.Rounded.Home): ImageVector {
        return allMap[name] ?: fallback
    }
}

@Singleton
class DashboardLayoutRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: DashboardDao,
    private val settingsRepository: SettingsRepository,
) {
    private val initMutex = Mutex()

    val homes: Flow<List<DashboardHomeEntity>> = dao.observeHomes()
    val allGridItems: Flow<List<DashboardGridItemEntity>> = dao.observeAllGridItems()
    val customActions: Flow<List<CustomActionEntity>> = dao.observeCustomActions()
    val pillCustomActions: Flow<List<CustomActionEntity>> = dao.observePillCustomActions()

    /**
     * Idempotently seeds default Homes and migrates legacy pinned tools on first launch.
     */
    suspend fun ensureInitialized(categories: List<ToolCategory>) {
        initMutex.withLock {
            if (dao.getHomeCount() > 0) {
                if (!settingsRepository.dashboardMigratedV2.first()) {
                    settingsRepository.setDashboardMigratedV2(true)
                }
                return
            }
            seedDefaultLayout(categories)
            settingsRepository.setDashboardMigratedV2(true)
        }
    }

    suspend fun resetToDefaults(categories: List<ToolCategory>) {
        initMutex.withLock {
            dao.deleteAllGridItems()
            dao.deleteAllHomes()
            seedDefaultLayout(categories)
        }
    }

    /**
     * Re-applies a density preset to the default Home only. Custom Homes keep
     * their hand-tuned layout; the default page is the shared "canvas" whose
     * density the setting describes.
     */
    suspend fun applyDensityToDefaultHome(density: String) {
        initMutex.withLock {
            val defaultHome = dao.getHomesOnce().firstOrNull { it.isDefault } ?: return
            val items = dao.getAllGridItemsOnce().filter { it.homeId == defaultHome.id }
            if (items.isEmpty()) return
            val resized = items.map { item ->
                val (spanX, spanY) = DashboardDensity.spanFor(item.itemType, item.refId, density)
                item.copy(spanX = spanX, spanY = spanY)
            }
            dao.upsertGridItems(resized)
        }
    }

    private suspend fun seedDefaultLayout(categories: List<ToolCategory>) {
        val density = settingsRepository.dashboardDensity.first()
        val defaultHomes = listOf(
            DashboardHomeEntity(
                id = HOME_ID_MAIN,
                title = context.getString(R.string.st_Dashboard_Tab_Home),
                iconName = "home",
                sortOrder = 0,
                isDefault = true,
            ),
            DashboardHomeEntity(
                id = HOME_ID_TIME,
                title = context.getString(R.string.st_Dashboard_Tab_Time),
                iconName = "schedule",
                sortOrder = 1,
            ),
            DashboardHomeEntity(
                id = HOME_ID_MEDIA,
                title = context.getString(R.string.st_Dashboard_Tab_Media),
                iconName = "music",
                sortOrder = 2,
            ),
            DashboardHomeEntity(
                id = HOME_ID_UTILITIES,
                title = context.getString(R.string.st_Dashboard_Tab_Utilities),
                iconName = "construction",
                sortOrder = 3,
            ),
            DashboardHomeEntity(
                id = HOME_ID_SYSTEM,
                title = context.getString(R.string.st_Dashboard_Tab_System),
                iconName = "system",
                sortOrder = 4,
            ),
        )
        dao.upsertHomes(defaultHomes)

        val pinned = settingsRepository.pinnedTools.first()
        val items = mutableListOf<DashboardGridItemEntity>()
        var mainOrder = 0

        // Main Home: Stats + Featured (For You) + Recent + Quick Notes + Pinned tools + Smart Flow tools
        if (settingsRepository.showDashboardStats.first()) {
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.WIDGET,
                refId = DashboardWidgetRef.STATS,
                sortOrder = mainOrder++,
                spanX = 4,
                spanY = 1,
            )
        }

        items += newGridItem(
            homeId = HOME_ID_MAIN,
            itemType = GridItemType.WIDGET,
            refId = DashboardWidgetRef.FEATURED,
            sortOrder = mainOrder++,
            spanX = 4,
            spanY = 2,
        )

        if (pinned.isNotEmpty()) {
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.SECTION_HEADER,
                refId = "Pinned",
                sortOrder = mainOrder++,
                spanX = 4,
                spanY = 1,
                customLabel = "Pinned",
            )
            pinned.forEach { route ->
                val (spanX, spanY) = DashboardDensity.spanFor(GridItemType.TOOL, route, density)
                items += newGridItem(
                    homeId = HOME_ID_MAIN,
                    itemType = GridItemType.TOOL,
                    refId = route,
                    sortOrder = mainOrder++,
                    spanX = spanX,
                    spanY = spanY,
                )
            }
        }

        if (settingsRepository.showRecentTools.first()) {
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.WIDGET,
                refId = DashboardWidgetRef.RECENT_TOOLS,
                sortOrder = mainOrder++,
                spanX = 4,
                spanY = 1,
            )
        }

        if (settingsRepository.showQuickNotes.first()) {
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.WIDGET,
                refId = DashboardWidgetRef.QUICK_NOTES,
                sortOrder = mainOrder++,
                spanX = 4,
                spanY = 2,
            )
        }

        // Remaining categories mapped to their Homes
        categories.forEach { cat ->
            val targetHomeId = when (cat.titleRes) {
                R.string.st_Dashboard_Cat_SmartFlow -> HOME_ID_MAIN
                R.string.st_Dashboard_Cat_Time -> HOME_ID_TIME
                R.string.st_Dashboard_Cat_Media -> HOME_ID_MEDIA
                R.string.st_Dashboard_Cat_Utilities, R.string.st_Dashboard_Cat_Sensors -> HOME_ID_UTILITIES
                R.string.st_Dashboard_Cat_System -> HOME_ID_SYSTEM
                else -> HOME_ID_MAIN
            }
            if (targetHomeId == HOME_ID_MAIN) {
                items += newGridItem(
                    homeId = HOME_ID_MAIN,
                    itemType = GridItemType.SECTION_HEADER,
                    refId = "Smart Flow",
                    sortOrder = mainOrder++,
                    spanX = 4,
                    spanY = 1,
                    customLabel = context.getString(cat.titleRes),
                )
            } else if (cat.titleRes == R.string.st_Dashboard_Cat_Sensors) {
                val existingCount = items.count { it.homeId == targetHomeId }
                items += newGridItem(
                    homeId = targetHomeId,
                    itemType = GridItemType.SECTION_HEADER,
                    refId = "Sensors",
                    sortOrder = existingCount,
                    spanX = 4,
                    spanY = 1,
                    customLabel = context.getString(cat.titleRes),
                )
            }

            cat.items.forEach { tool ->
                val order = if (targetHomeId == HOME_ID_MAIN) {
                    mainOrder++
                } else {
                    items.count { it.homeId == targetHomeId }
                }
                val (spanX, spanY) = DashboardDensity.spanFor(GridItemType.TOOL, tool.route, density)
                items += newGridItem(
                    homeId = targetHomeId,
                    itemType = GridItemType.TOOL,
                    refId = tool.route,
                    sortOrder = order,
                    spanX = spanX,
                    spanY = spanY,
                )
            }
        }

        dao.upsertGridItems(items)
    }

    fun newGridItem(
        homeId: String,
        itemType: String,
        refId: String,
        sortOrder: Int,
        spanX: Int,
        spanY: Int,
        customLabel: String? = null,
        customColorHex: Long? = null,
    ): DashboardGridItemEntity {
        val limits = GridSpanLimits.forItem(itemType, refId)
        val (cx, cy) = limits.clamp(spanX, spanY)
        return DashboardGridItemEntity(
            id = UUID.randomUUID().toString(),
            homeId = homeId,
            itemType = itemType,
            refId = refId,
            sortOrder = sortOrder,
            spanX = cx,
            spanY = cy,
            minSpanX = limits.minSpanX,
            minSpanY = limits.minSpanY,
            maxSpanX = limits.maxSpanX,
            maxSpanY = limits.maxSpanY,
            customLabel = customLabel,
            customColorHex = customColorHex,
        )
    }

    // ── Home Mutations ────────────────────────────────────────────────────────

    suspend fun createHome(title: String, iconName: String, accentColorHex: Long? = null): DashboardHomeEntity {
        val existing = dao.getHomesOnce()
        val home = DashboardHomeEntity(
            id = "home_${UUID.randomUUID().toString().take(8)}",
            title = title.trim().ifEmpty { "Home ${existing.size + 1}" },
            iconName = iconName,
            accentColorHex = accentColorHex,
            sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            isDefault = false,
        )
        dao.upsertHome(home)
        return home
    }

    suspend fun updateHome(home: DashboardHomeEntity) {
        dao.upsertHome(home)
    }

    suspend fun reorderHomes(orderedIds: List<String>) {
        val existing = dao.getHomesOnce().associateBy { it.id }
        val updated = orderedIds.mapIndexedNotNull { idx, id ->
            existing[id]?.copy(sortOrder = idx)
        }
        if (updated.isNotEmpty()) {
            dao.upsertHomes(updated)
        }
    }

    suspend fun deleteHome(homeId: String): Boolean {
        val homes = dao.getHomesOnce()
        if (homes.size <= 1) return false
        dao.deleteHome(homeId)
        val remaining = dao.getHomesOnce().mapIndexed { index, h -> h.copy(sortOrder = index) }
        dao.upsertHomes(remaining)
        return true
    }

    // ── Grid Item Mutations ───────────────────────────────────────────────────

    suspend fun addItemToHome(
        homeId: String,
        itemType: String,
        refId: String,
        spanX: Int = 2,
        spanY: Int = 2,
        customLabel: String? = null,
    ) {
        val current = dao.getAllGridItemsOnce().filter { it.homeId == homeId }
        val nextOrder = (current.maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.upsertGridItem(
            newGridItem(
                homeId = homeId,
                itemType = itemType,
                refId = refId,
                sortOrder = nextOrder,
                spanX = spanX,
                spanY = spanY,
                customLabel = customLabel,
            )
        )
    }

    suspend fun resizeGridItem(itemId: String, newSpanX: Int, newSpanY: Int, maxCols: Int = 4) {
        val item = dao.getAllGridItemsOnce().find { it.id == itemId } ?: return
        val limits = GridSpanLimits(item.minSpanX, item.minSpanY, item.maxSpanX, item.maxSpanY)
        val (cx, cy) = limits.clamp(newSpanX, newSpanY, maxCols)
        dao.upsertGridItem(item.copy(spanX = cx, spanY = cy))
    }

    suspend fun moveItemToHome(itemId: String, targetHomeId: String) {
        val all = dao.getAllGridItemsOnce()
        val item = all.find { it.id == itemId } ?: return
        if (item.homeId == targetHomeId) return
        val targetOrder = (all.filter { it.homeId == targetHomeId }.maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.upsertGridItem(item.copy(homeId = targetHomeId, sortOrder = targetOrder))
    }

    suspend fun reorderItemsInHome(homeId: String, orderedItemIds: List<String>) {
        val homeItems = dao.getAllGridItemsOnce().filter { it.homeId == homeId }.associateBy { it.id }
        val updated = orderedItemIds.mapIndexedNotNull { idx, id ->
            homeItems[id]?.copy(sortOrder = idx)
        }
        if (updated.isNotEmpty()) {
            dao.upsertGridItems(updated)
        }
    }

    suspend fun swapItemsInHome(homeId: String, firstId: String, secondId: String) {
        if (firstId == secondId) return
        val ordered = dao.getAllGridItemsOnce()
            .filter { it.homeId == homeId }
            .sortedBy { it.sortOrder }
            .toMutableList()
        val idxA = ordered.indexOfFirst { it.id == firstId }
        val idxB = ordered.indexOfFirst { it.id == secondId }
        if (idxA == -1 || idxB == -1) return
        val itemA = ordered[idxA]
        val itemB = ordered[idxB]
        ordered[idxA] = itemB
        ordered[idxB] = itemA
        val reindexed = ordered.mapIndexed { index, entity -> entity.copy(sortOrder = index) }
        dao.upsertGridItems(reindexed)
    }

    suspend fun removeGridItem(itemId: String) {
        dao.deleteGridItem(itemId)
    }

    companion object {
        const val HOME_ID_MAIN = "home_main"
        const val HOME_ID_TIME = "home_time"
        const val HOME_ID_MEDIA = "home_media"
        const val HOME_ID_UTILITIES = "home_utilities"
        const val HOME_ID_SYSTEM = "home_system"
    }
}
