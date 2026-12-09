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
import com.frerox.toolz.ui.navigation.Screen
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

    /**
     * Serializes read-modify-write layout mutations (reorder, move, swap).
     * A drag commits its origin-home reorder and its cross-home/section
     * move as two launched writes; without this lock the second read can
     * race the first write and resurrect the tile in its old home.
     */
    private val layoutWriteMutex = Mutex()

    val homes: Flow<List<DashboardHomeEntity>> = dao.observeHomes()
    val sections: Flow<List<DashboardSectionEntity>> = dao.observeSections()
    val allGridItems: Flow<List<DashboardGridItemEntity>> = dao.observeAllGridItems()
    val customActions: Flow<List<CustomActionEntity>> = dao.observeCustomActions()
    val pillCustomActions: Flow<List<CustomActionEntity>> = dao.observePillCustomActions()

    /**
     * Idempotently seeds default Homes and migrates legacy pinned tools on first launch.
     */
    suspend fun ensureInitialized(categories: List<ToolCategory>) {
        initMutex.withLock {
            if (dao.getHomeCount() > 0) {
                repairSectionsInvariant()
                if (!settingsRepository.dashboardMigratedV2.first()) {
                    settingsRepository.setDashboardMigratedV2(true)
                }
                return
            }
            seedDefaultLayout(categories)
            settingsRepository.setDashboardMigratedV2(true)
        }
    }

    private suspend fun repairSectionsInvariant() {
        val allHomes = dao.getHomesOnce()
        if (allHomes.isEmpty()) return
        val existingSections = dao.getSectionsOnce()
        val sectionsByHome = existingSections.groupBy { it.homeId }
        val newSections = mutableListOf<DashboardSectionEntity>()
        val generalIdByHome = mutableMapOf<String, String>()

        for (home in allHomes) {
            val homeSections = sectionsByHome[home.id].orEmpty()
            val general = homeSections.firstOrNull { it.title.equals("General", ignoreCase = true) }
                ?: homeSections.firstOrNull()
            if (general != null) {
                generalIdByHome[home.id] = general.id
            } else {
                val gid = "sec_${home.id}_general"
                newSections += DashboardSectionEntity(
                    id = gid,
                    homeId = home.id,
                    title = "General",
                    sortOrder = 0,
                )
                generalIdByHome[home.id] = gid
            }
        }
        if (newSections.isNotEmpty()) {
            dao.upsertSections(newSections)
        }

        val validSectionIds = (existingSections + newSections).mapTo(HashSet()) { it.id }
        val allItems = dao.getAllGridItemsOnce()
        val itemsToFix = allItems.filter {
            it.itemType != GridItemType.SECTION_HEADER &&
                (it.sectionId == null || it.sectionId !in validSectionIds)
        }.mapNotNull { item ->
            val gid = generalIdByHome[item.homeId] ?: return@mapNotNull null
            item.copy(sectionId = gid)
        }
        if (itemsToFix.isNotEmpty()) {
            dao.upsertGridItems(itemsToFix)
        }
    }

    suspend fun resetToDefaults(categories: List<ToolCategory>) {
        initMutex.withLock {
            dao.deleteAllGridItems()
            dao.deleteAllSections()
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

        val sections = mutableListOf<DashboardSectionEntity>()
        val items = mutableListOf<DashboardGridItemEntity>()
        val homeOrderCounters = mutableMapOf<String, Int>()
        val sectionIds = mutableSetOf<String>()

        fun nextOrder(homeId: String): Int {
            val next = homeOrderCounters[homeId] ?: 0
            homeOrderCounters[homeId] = next + 1
            return next
        }

        fun ensureSection(homeId: String, id: String, title: String): String {
            if (sectionIds.add(id)) {
                val order = sections.count { it.homeId == homeId }
                sections += DashboardSectionEntity(
                    id = id,
                    homeId = homeId,
                    title = title,
                    sortOrder = order,
                )
            }
            return id
        }

        // Main Home — Overview: minimalist Stats + Recent Tools + Quick Notes right up front
        val mainOverviewSec = ensureSection(HOME_ID_MAIN, "sec_${HOME_ID_MAIN}_overview", "Overview")
        run {
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.WIDGET,
                refId = DashboardWidgetRef.STATS,
                sortOrder = nextOrder(HOME_ID_MAIN),
                spanX = 4,
                spanY = 1,
                sectionId = mainOverviewSec,
            )
        }
        run {
            val recentSec = ensureSection(HOME_ID_MAIN, "sec_${HOME_ID_MAIN}_recent", "Recently used")
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.WIDGET,
                refId = DashboardWidgetRef.RECENT_TOOLS,
                sortOrder = nextOrder(HOME_ID_MAIN),
                spanX = 4,
                spanY = 1,
                sectionId = recentSec,
            )
        }
        run {
            items += newGridItem(
                homeId = HOME_ID_MAIN,
                itemType = GridItemType.WIDGET,
                refId = DashboardWidgetRef.QUICK_NOTES,
                sortOrder = nextOrder(HOME_ID_MAIN),
                spanX = 4,
                spanY = 2,
                sectionId = mainOverviewSec,
            )
        }

        // Curated (homeId, sectionId, sectionTitle, routeOrder) placement per tool route
        // Ordered intentionally by everyday convenience; any unmapped tool falls back to its category home.
        data class CuratedSlot(
            val homeId: String,
            val sectionId: String,
            val sectionTitle: String,
            val priority: Int,
        )

        val curatedRoutes = buildMap<String, CuratedSlot> {
            fun group(homeId: String, secSuffix: String, title: String, vararg routes: String) {
                val secId = "sec_${homeId}_$secSuffix"
                routes.forEachIndexed { idx, route ->
                    put(route, CuratedSlot(homeId, secId, title, idx))
                }
            }

            // Home: Smart Flow
            group(
                HOME_ID_MAIN, "smartflow", context.getString(R.string.st_Dashboard_Cat_SmartFlow),
                Screen.Search.homeRoute,
                Screen.AiAssistant.createRoute(),
                Screen.Todo.route,
                Screen.FocusFlow.route,
                Screen.Notepad.route,
                Screen.Whisper.route,
            )

            // Time: Timers & Planning
            group(
                HOME_ID_TIME, "focus", "Timers & Focus",
                Screen.Timer.route,
                Screen.Pomodoro.route,
                Screen.Stopwatch.route,
            )
            group(
                HOME_ID_TIME, "planning", "Planning",
                Screen.Calendar.route,
                Screen.WorldClock.route,
            )

            // Media: Audio & Studio
            group(
                HOME_ID_MEDIA, "audio", "Audio",
                Screen.MusicPlayer.createRoute(0),
                Screen.VoiceRecorder.route,
                Screen.SoundMeter.route,
            )
            group(
                HOME_ID_MEDIA, "studio", "Studio & Files",
                Screen.MediaDownloader.homeRoute,
                Screen.FileConverter.createRoute(),
                Screen.BackgroundRemover.createRoute(),
                Screen.LivingWidgets.route,
            )

            // Utilities: Everyday, Camera & Light, Measure & Field, Web & Privacy
            group(
                HOME_ID_UTILITIES, "everyday", "Everyday",
                Screen.Calculator.route,
                Screen.UnitConverter.route,
                Screen.PdfReader.route,
                Screen.Clipboard.route,
                Screen.TipCalculator.route,
                Screen.EquationSolver.route,
            )
            group(
                HOME_ID_UTILITIES, "camera", "Camera & Light",
                Screen.Scanner.createRoute(),
                Screen.QrGenerator.route,
                Screen.Flashlight.route,
                Screen.ScreenLight.route,
                Screen.Magnifier.route,
                Screen.ColorPicker.route,
            )
            group(
                HOME_ID_UTILITIES, "measure", "Measure & Field",
                Screen.Ruler.route,
                Screen.Compass.route,
                Screen.BubbleLevel.route,
                Screen.LightMeter.route,
                Screen.Speedometer.route,
                Screen.Altimeter.route,
            )
            group(
                HOME_ID_UTILITIES, "privacy", "Web & Privacy",
                Screen.SmartEncrypter.createRoute(),
                Screen.WebToApp.route,
            )

            // System: Security, Device & Cleanup, Health & Quick
            group(
                HOME_ID_SYSTEM, "security", "Security & Vault",
                Screen.PasswordVault.route,
                Screen.PasswordGenerator.route,
                Screen.NotificationVault.route,
            )
            group(
                HOME_ID_SYSTEM, "device", "Device & Cleanup",
                Screen.BatteryInfo.route,
                Screen.DeviceInfo.route,
                Screen.WifiTweaks.route,
                Screen.FileCleaner.route,
                Screen.PurgeShot.route,
            )
            group(
                HOME_ID_SYSTEM, "quick", "Health & Quick",
                Screen.StepCounter.route,
                Screen.Caffeinate.route,
                Screen.BmiCalculator.route,
                Screen.PeriodicTable.route,
                Screen.FlipCoin.route,
            )
        }

        // Preserve deterministic section & item order across all Homes
        val allTools = categories.flatMap { cat ->
            val fallbackHome = when (cat.titleRes) {
                R.string.st_Dashboard_Cat_SmartFlow -> HOME_ID_MAIN
                R.string.st_Dashboard_Cat_Time -> HOME_ID_TIME
                R.string.st_Dashboard_Cat_Media -> HOME_ID_MEDIA
                R.string.st_Dashboard_Cat_Utilities, R.string.st_Dashboard_Cat_Sensors -> HOME_ID_UTILITIES
                R.string.st_Dashboard_Cat_System -> HOME_ID_SYSTEM
                else -> HOME_ID_MAIN
            }
            cat.items.map { tool -> tool to fallbackHome }
        }

        val placedSlots = allTools.map { (tool, fallbackHome) ->
            val slot = curatedRoutes[tool.route] ?: CuratedSlot(
                homeId = fallbackHome,
                sectionId = "sec_${fallbackHome}_general",
                sectionTitle = "General",
                priority = 1000,
            )
            Triple(tool, slot, curatedRoutes.keys.indexOf(tool.route).let { if (it >= 0) it else Int.MAX_VALUE })
        }.sortedWith(compareBy({ it.second.homeId }, { it.third }, { it.second.priority }))

        placedSlots.forEach { (tool, slot, _) ->
            val secId = ensureSection(slot.homeId, slot.sectionId, slot.sectionTitle)
            val (spanX, spanY) = DashboardDensity.spanFor(GridItemType.TOOL, tool.route, density)
            items += newGridItem(
                homeId = slot.homeId,
                itemType = GridItemType.TOOL,
                refId = tool.route,
                sortOrder = nextOrder(slot.homeId),
                spanX = spanX,
                spanY = spanY,
                sectionId = secId,
            )
        }

        // Main Home — For You discovery at the bottom, uncluttered
        val forYouSec = ensureSection(HOME_ID_MAIN, "sec_${HOME_ID_MAIN}_foryou", "For you")
        items += newGridItem(
            homeId = HOME_ID_MAIN,
            itemType = GridItemType.WIDGET,
            refId = DashboardWidgetRef.FEATURED,
            sortOrder = nextOrder(HOME_ID_MAIN),
            spanX = 4,
            spanY = 2,
            sectionId = forYouSec,
        )

        // Guarantee every default Home has at least a General section
        defaultHomes.forEach { home ->
            if (sections.none { it.homeId == home.id }) {
                ensureSection(home.id, "sec_${home.id}_general", "General")
            }
        }

        dao.upsertSections(sections)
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
        sectionId: String? = null,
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
            sectionId = sectionId,
        )
    }

    // ── Home Mutations ────────────────────────────────────────────────────────

    suspend fun createHome(title: String, iconName: String, accentColorHex: Long? = null): DashboardHomeEntity? {
        val existing = dao.getHomesOnce()
        if (existing.size >= MAX_HOMES) return null
        val home = DashboardHomeEntity(
            id = "home_${UUID.randomUUID().toString().take(8)}",
            title = title.trim().ifEmpty { "Home ${existing.size + 1}" },
            iconName = iconName,
            accentColorHex = accentColorHex,
            sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            isDefault = false,
        )
        dao.upsertHome(home)
        ensureGeneralSection(home.id)
        return home
    }

    suspend fun duplicateHome(sourceHomeId: String): DashboardHomeEntity? {
        val homes = dao.getHomesOnce()
        if (homes.size >= MAX_HOMES) return null
        val source = homes.firstOrNull { it.id == sourceHomeId } ?: return null
        val newHomeId = "home_${UUID.randomUUID().toString().take(8)}"
        val newHome = source.copy(
            id = newHomeId,
            title = "${source.title} (Copy)",
            sortOrder = (homes.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            isDefault = false,
            createdAt = System.currentTimeMillis(),
        )
        dao.upsertHome(newHome)

        val sourceSections = dao.getSectionsForHomeOnce(sourceHomeId)
        val sectionIdMap = mutableMapOf<String, String>()
        val copiedSections = sourceSections.map { sec ->
            val newSecId = "sec_${newHomeId}_${UUID.randomUUID().toString().take(6)}"
            sectionIdMap[sec.id] = newSecId
            sec.copy(id = newSecId, homeId = newHomeId, createdAt = System.currentTimeMillis())
        }
        if (copiedSections.isNotEmpty()) {
            dao.upsertSections(copiedSections)
        } else {
            val gid = ensureGeneralSection(newHomeId).id
            sectionIdMap["fallback"] = gid
        }

        val fallbackSecId = copiedSections.firstOrNull()?.id ?: sectionIdMap.values.first()
        val sourceItems = dao.getAllGridItemsOnce().filter { it.homeId == sourceHomeId }
        val copiedItems = sourceItems.map { item ->
            item.copy(
                id = UUID.randomUUID().toString(),
                homeId = newHomeId,
                sectionId = item.sectionId?.let { sectionIdMap[it] } ?: fallbackSecId,
            )
        }
        if (copiedItems.isNotEmpty()) {
            dao.upsertGridItems(copiedItems)
        }
        return newHome
    }

    suspend fun setDefaultHome(homeId: String) {
        val homes = dao.getHomesOnce()
        if (homes.none { it.id == homeId }) return
        val updated = homes.map { it.copy(isDefault = it.id == homeId) }
        dao.upsertHomes(updated)
    }

    suspend fun updateHome(home: DashboardHomeEntity) {
        dao.upsertHome(home)
    }

    suspend fun reorderHomes(orderedIds: List<String>) {
        dao.reorderHomes(orderedIds)
    }

    suspend fun deleteHome(homeId: String, moveItemsToHomeId: String? = null): Boolean {
        if (homeId == HOME_ID_MAIN) return false
        val homes = dao.getHomesOnce()
        if (homes.size <= 1) return false
        val target = homes.firstOrNull { it.id == homeId } ?: return false

        if (moveItemsToHomeId != null && moveItemsToHomeId != homeId && homes.any { it.id == moveItemsToHomeId }) {
            val destGeneral = ensureGeneralSection(moveItemsToHomeId)
            val destItems = dao.getAllGridItemsOnce().filter { it.homeId == moveItemsToHomeId }
            var nextOrder = (destItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val movedItems = dao.getAllGridItemsOnce()
                .filter { it.homeId == homeId && it.itemType != GridItemType.SECTION_HEADER }
                .sortedBy { it.sortOrder }
                .map { it.copy(homeId = moveItemsToHomeId, sectionId = destGeneral.id, sortOrder = nextOrder++) }
            if (movedItems.isNotEmpty()) {
                dao.upsertGridItems(movedItems)
            }
        }

        dao.deleteHome(homeId)
        val remaining = dao.getHomesOnce().sortedBy { it.sortOrder }
        val needsDefault = target.isDefault && remaining.none { it.isDefault }
        val normalized = remaining.mapIndexed { index, h ->
            h.copy(
                sortOrder = index,
                isDefault = if (needsDefault) index == 0 else h.isDefault,
            )
        }
        dao.upsertHomes(normalized)
        return true
    }

    suspend fun resetHome(homeId: String, categories: List<ToolCategory>) {
        val allHomes = dao.getHomesOnce()
        val home = allHomes.firstOrNull { it.id == homeId } ?: return
        val items = dao.getAllGridItemsOnce().filter { it.homeId == homeId }
        items.forEach { dao.deleteGridItem(it.id) }
        dao.getSectionsForHomeOnce(homeId).forEach { dao.deleteSection(it.id) }
        val general = ensureGeneralSection(home.id)

        // If it's one of the built-in template Homes, re-seed its default tools
        val catRes = when (homeId) {
            HOME_ID_TIME -> R.string.st_Dashboard_Cat_Time
            HOME_ID_MEDIA -> R.string.st_Dashboard_Cat_Media
            HOME_ID_SYSTEM -> R.string.st_Dashboard_Cat_System
            else -> null
        }
        if (catRes != null) {
            val density = settingsRepository.dashboardDensity.first()
            val cat = categories.firstOrNull { it.titleRes == catRes }
            if (cat != null) {
                val seeded = cat.items.mapIndexed { idx, tool ->
                    val (sx, sy) = DashboardDensity.spanFor(GridItemType.TOOL, tool.route, density)
                    newGridItem(homeId, GridItemType.TOOL, tool.route, idx, sx, sy, sectionId = general.id)
                }
                dao.upsertGridItems(seeded)
            }
        }
    }

    // ── Section Mutations ─────────────────────────────────────────────────────

    suspend fun ensureGeneralSection(homeId: String): DashboardSectionEntity {
        val existing = dao.getSectionsForHomeOnce(homeId)
        val general = existing.firstOrNull { it.title.equals("General", ignoreCase = true) }
            ?: existing.firstOrNull()
        if (general != null) return general
        val created = DashboardSectionEntity(
            id = "sec_${homeId}_general",
            homeId = homeId,
            title = "General",
            sortOrder = 0,
        )
        dao.upsertSection(created)
        return created
    }

    suspend fun createSection(homeId: String, title: String): DashboardSectionEntity {
        val existing = dao.getSectionsForHomeOnce(homeId)
        val section = DashboardSectionEntity(
            id = "sec_${homeId}_${UUID.randomUUID().toString().take(8)}",
            homeId = homeId,
            title = title.trim().ifEmpty { "Section ${existing.size + 1}" },
            sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
        )
        dao.upsertSection(section)
        return section
    }

    suspend fun renameSection(sectionId: String, title: String) {
        val sec = dao.getSectionsOnce().firstOrNull { it.id == sectionId } ?: return
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) {
            dao.upsertSection(sec.copy(title = trimmed))
        }
    }

    suspend fun setSectionEnabled(sectionId: String, enabled: Boolean) {
        val sec = dao.getSectionsOnce().firstOrNull { it.id == sectionId } ?: return
        dao.upsertSection(sec.copy(isEnabled = enabled))
    }

    suspend fun setSectionCollapsed(sectionId: String, collapsed: Boolean) {
        val sec = dao.getSectionsOnce().firstOrNull { it.id == sectionId } ?: return
        dao.upsertSection(sec.copy(isCollapsed = collapsed))
    }

    suspend fun reorderSections(homeId: String, orderedSectionIds: List<String>) {
        val existing = dao.getSectionsForHomeOnce(homeId).associateBy { it.id }
        val updated = orderedSectionIds.mapIndexedNotNull { idx, id ->
            existing[id]?.copy(sortOrder = idx)
        }
        if (updated.isNotEmpty()) {
            dao.upsertSections(updated)
        }
    }

    /**
     * Deletes [sectionId] and all items inside it, returning a snapshot for Undo.
     */
    suspend fun deleteSectionWithCascade(sectionId: String): Pair<DashboardSectionEntity, List<DashboardGridItemEntity>>? {
        val sec = dao.getSectionsOnce().firstOrNull { it.id == sectionId } ?: return null
        val items = dao.getAllGridItemsOnce().filter { it.sectionId == sectionId }
        dao.deleteSectionWithItems(sectionId)
        // Guarantee the Home still has at least one section
        val remaining = dao.getSectionsForHomeOnce(sec.homeId)
        if (remaining.isEmpty()) {
            ensureGeneralSection(sec.homeId)
        }
        return sec to items
    }

    suspend fun restoreSectionSnapshot(section: DashboardSectionEntity, items: List<DashboardGridItemEntity>) {
        dao.restoreSectionSnapshot(section, items)
    }

    // ── Grid Item Mutations ───────────────────────────────────────────────────

    suspend fun addItemToHome(
        homeId: String,
        itemType: String,
        refId: String,
        spanX: Int = 2,
        spanY: Int = 2,
        customLabel: String? = null,
        sectionId: String? = null,
    ) {
        layoutWriteMutex.withLock {
            val resolvedSectionId = sectionId ?: ensureGeneralSection(homeId).id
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
                    sectionId = resolvedSectionId,
                )
            )
        }
    }

    suspend fun resizeGridItem(itemId: String, newSpanX: Int, newSpanY: Int, maxCols: Int = 4) {
        // Whole-entity upsert under the same lock as reorder/move: unlocked, a
        // concurrent reorder resurrects the old span (or this resurrects the
        // old sortOrder) depending on write order.
        layoutWriteMutex.withLock {
            val item = dao.getAllGridItemsOnce().find { it.id == itemId } ?: return@withLock
            val limits = GridSpanLimits(item.minSpanX, item.minSpanY, item.maxSpanX, item.maxSpanY)
            val (cx, cy) = limits.clamp(newSpanX, newSpanY, maxCols)
            dao.upsertGridItem(item.copy(spanX = cx, spanY = cy))
        }
    }

    suspend fun moveItemToHome(itemId: String, targetHomeId: String, targetSectionId: String? = null) {
        layoutWriteMutex.withLock {
            val all = dao.getAllGridItemsOnce()
            val item = all.find { it.id == itemId } ?: return@withLock
            if (item.homeId == targetHomeId && targetSectionId == null) return@withLock
            val resolvedSectionId = targetSectionId ?: ensureGeneralSection(targetHomeId).id
            val targetOrder = (all.filter { it.homeId == targetHomeId }.maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.upsertGridItem(item.copy(homeId = targetHomeId, sectionId = resolvedSectionId, sortOrder = targetOrder))
        }
    }

    suspend fun moveItemToSection(itemId: String, targetSectionId: String) {
        layoutWriteMutex.withLock {
            val all = dao.getAllGridItemsOnce()
            val item = all.find { it.id == itemId } ?: return@withLock
            val targetSec = dao.getSectionsOnce().firstOrNull { it.id == targetSectionId } ?: return@withLock
            if (item.sectionId == targetSectionId && item.homeId == targetSec.homeId) return@withLock
            val nextOrder = (all.filter { it.homeId == targetSec.homeId && it.sectionId == targetSectionId }
                .maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.upsertGridItem(item.copy(homeId = targetSec.homeId, sectionId = targetSectionId, sortOrder = nextOrder))
        }
    }

    suspend fun reorderItemsInHome(homeId: String, orderedItemIds: List<String>) {
        layoutWriteMutex.withLock {
            val homeItems = dao.getAllGridItemsOnce().filter { it.homeId == homeId }.associateBy { it.id }
            val updated = orderedItemIds.mapIndexedNotNull { idx, id ->
                homeItems[id]?.copy(sortOrder = idx)
            }
            if (updated.isNotEmpty()) {
                dao.upsertGridItems(updated)
            }
        }
    }

    suspend fun swapItemsInHome(homeId: String, firstId: String, secondId: String) {
        layoutWriteMutex.withLock { swapItemsInHomeLocked(homeId, firstId, secondId) }
    }

    private suspend fun swapItemsInHomeLocked(homeId: String, firstId: String, secondId: String) {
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
        // Locked so a reorder that read the item just before the delete
        // cannot upsert it back into existence.
        layoutWriteMutex.withLock { dao.deleteGridItem(itemId) }
    }

    companion object {
        const val MAX_HOMES = 6
        const val HOME_ID_MAIN = "home_main"
        const val HOME_ID_TIME = "home_time"
        const val HOME_ID_MEDIA = "home_media"
        const val HOME_ID_UTILITIES = "home_utilities"
        const val HOME_ID_SYSTEM = "home_system"
    }
}
