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

package com.frerox.toolz.ui.screens.utils

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.battery.BatteryHealth
import com.frerox.toolz.data.battery.BatterySnapshot
import com.frerox.toolz.data.battery.BatteryStatus
import com.frerox.toolz.data.battery.PowerSource
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.developer.SpoofParams
import com.frerox.toolz.data.device.CameraFacing
import com.frerox.toolz.data.device.CameraLensInfo
import com.frerox.toolz.data.device.DeviceModelQuery
import com.frerox.toolz.data.device.DeviceSpecExporter
import com.frerox.toolz.data.device.DeviceSpecMapper
import com.frerox.toolz.data.device.DeviceSpecResponse
import com.frerox.toolz.data.device.DeviceSpecUiModel
import com.frerox.toolz.data.device.DeviceSpecsRepository
import com.frerox.toolz.data.device.IndexDeviceEntry
import com.frerox.toolz.data.device.LocalDeviceInfo
import com.frerox.toolz.data.device.LocalDeviceInfoCollector
import com.frerox.toolz.data.device.SpecExportFormat
import com.frerox.toolz.data.device.SpecLookup
import com.frerox.toolz.data.device.SpecSuggestion
import com.frerox.toolz.data.settings.DeviceExportQuota
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import org.json.JSONObject
import javax.inject.Inject

enum class DeviceInfoTab { MY_DEVICE, CATALOG }

enum class EnrichState { NOT_LOADED, LOADING, FAILED }

sealed interface CatalogRow {
    val stableKey: String
    data class Enriched(val payload: DeviceSpecResponse, override val stableKey: String = "e:" + deviceIdentity(payload)) : CatalogRow
    data class Index(val entry: IndexDeviceEntry, val enrichState: EnrichState = EnrichState.NOT_LOADED, override val stableKey: String = "i:" + entry.devId) : CatalogRow
}

data class DeviceInfoUiState(
    val tab: DeviceInfoTab = DeviceInfoTab.MY_DEVICE,
    val local: LocalDeviceInfo? = null,
    val isLocalLoading: Boolean = true,
    val ownSpec: DeviceSpecUiModel? = null,
    val ownSpecResponse: DeviceSpecResponse? = null,
    val ownSpecLoading: Boolean = false,
    val ownSpecError: String? = null,
    val query: String = "",
    val brand: String = "All",
    val invalidQuery: Boolean = false,
    val rows: List<CatalogRow> = emptyList(),
    val totalInRedis: Int = 0,
    val indexTotal: Int? = null,
    val matchingTotal: Int = 0,
    val isCatalogLoading: Boolean = false,
    val catalogError: String? = null,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = true,
    val detailPayload: DeviceSpecResponse? = null,
    val detailEntry: IndexDeviceEntry? = null,
    val detailSuggestions: List<SpecSuggestion> = emptyList(),
    val detailError: String? = null,
    val compare: List<DeviceSpecResponse> = emptyList(),
    val showCompare: Boolean = false,
    val compareQuery: String = "",
    val compareResults: List<DeviceSpecResponse> = emptyList(),
    val isSandboxed: Boolean = false,
    val sensorsExpanded: Boolean = false,
    val compareDifferencesOnly: Boolean = false,
    val compareSearchExpanded: Boolean = false,
    val isCompareSearching: Boolean = false,
    val highlightedSection: String? = null,
    val autoCacheEnabled: Boolean = true,
    val contributedCount: Int = 0,
    val cachedCount: Int = 0,
    val exportQuota: DeviceExportQuota = DeviceExportQuota(),
    val showDbInfoDialog: Boolean = false,
    val actionSheetVisible: Boolean = false,
    val actionSheetPayload: DeviceSpecResponse? = null,
    val actionSheetEntry: IndexDeviceEntry? = null,
    val actionSheetLoading: Boolean = false,
    val actionSheetBusy: Boolean = false,
    val actionSheetError: String? = null,
    val actionSheetCached: Boolean = false,
    val actionFeedback: String? = null,
)

/** Trailing numeric GSMArena id of a payload's source page, if present. */
internal fun payloadDevId(payload: DeviceSpecResponse): String? {
    val segment = payload.sourceUrl.trim()
        .substringBefore('?').substringBefore('#')
        .trimEnd('/')
        .substringAfterLast('/')
    val slug = if (segment.endsWith(".php", ignoreCase = true)) {
        segment.dropLast(4)
    } else {
        segment
    }
    return Regex("""\d+$""").find(slug)?.value
}

/** Stable identity shared by catalog de-duplication and the compare tray. */
internal fun deviceIdentity(payload: DeviceSpecResponse): String {
    val name = payload.matchedDevice.trim().lowercase(java.util.Locale.ROOT)
    val url = payload.sourceUrl.trim().trimEnd('/').lowercase(java.util.Locale.ROOT)
    return if (name.isEmpty() && url.isEmpty()) {
        "q:" + payload.searchQuery.trim().lowercase(java.util.Locale.ROOT)
    } else {
        "$name|$url"
    }
}

@HiltViewModel
class DeviceInfoViewModel @Inject constructor(
    private val localCollector: LocalDeviceInfoCollector,
    private val specsRepository: DeviceSpecsRepository,
    private val settingsRepository: SettingsRepository,
    // Exact mechanism the previous DeviceInfoViewModel used: SpoofGate wraps
    // SettingsRepository.developerModeEnabled + per-tool spoof flags
    // (allSpoofFlags / isSandboxNow) behind sandboxed()/active()/params.
    private val gate: SpoofGate,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeviceInfoUiState())
    val uiState: StateFlow<DeviceInfoUiState> = _uiState.asStateFlow()

    private var lastRealLocal: LocalDeviceInfo? = null

    private var catalogJob: Job? = null
    private var queryDebounceJob: Job? = null
    private var compareDebounceJob: Job? = null
    private var ownSpecsJob: Job? = null
    private var actionSheetJob: Job? = null
    private var deepLinkJob: Job? = null

    // Catalog paging bookkeeping (mirrors the website's staged phases).
    private var catalogLoadedOnce = false
    private var devicesOffset = 0
    private var indexOffset = 0
    private var indexMode = false
    private val enrichedKeys = mutableSetOf<String>()
    private val enrichedDevIds = mutableSetOf<String>()
    private val indexKeys = mutableSetOf<String>()

    // On-demand enrichment.
    private val enrichSemaphore = Semaphore(2)
    private val inFlightEnrich = mutableSetOf<String>()
    private val enrichJobs = mutableSetOf<Job>()
    private var enrichPausedUntilMs = 0L

    init {
        // DEV-SPOOF: live switch — sandbox replaces local + remote specs with
        // fixtures and blocks every network call, exactly like the old VM.
        viewModelScope.launch {
            combine(
                gate.active(DevToolId.DEVICE),
                gate.params,
            ) { sandboxed, _ -> sandboxed }.collect { sandboxed ->
                if (sandboxed) {
                    emitSpoof()
                } else if (_uiState.value.isSandboxed) {
                    exitSandbox()
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.deviceSpecsAutoCache.collect { enabled ->
                _uiState.update { it.copy(autoCacheEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            settingsRepository.deviceSpecsContributedCount.collect { count ->
                _uiState.update { it.copy(contributedCount = count) }
            }
        }
        viewModelScope.launch {
            specsRepository.cachedCountFlow().collect { count ->
                _uiState.update { it.copy(cachedCount = count) }
            }
        }
        viewModelScope.launch {
            settingsRepository.deviceExportQuota.collect { quota ->
                _uiState.update { it.copy(exportQuota = quota) }
            }
        }
        viewModelScope.launch {
            gate.awaitReady()
            if (gate.sandboxed(DevToolId.DEVICE)) {
                emitSpoof()
            } else {
                val info = collectLocal()
                if (info != null && !isSandboxedNow()) loadOwnSpecs()
            }
        }
    }

    // ------------------------------------------------------------------
    // Sandbox (preserved from the previous DeviceInfoViewModel)
    // ------------------------------------------------------------------

    private fun isSandboxedNow(): Boolean =
        _uiState.value.isSandboxed || gate.sandboxed(DevToolId.DEVICE)

    private suspend fun emitSpoof() {
        catalogJob?.cancel()
        ownSpecsJob?.cancel()
        compareDebounceJob?.cancel()
        enrichJobs.forEach { it.cancel() }
        enrichJobs.clear()
        inFlightEnrich.clear()
        val real = lastRealLocal ?: try {
            localCollector.collect().also { lastRealLocal = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (!currentCoroutineContext().isActive) return
        // Sandbox may have turned off while collecting — let the watcher
        // handle the transition instead of publishing a stale fixture.
        if (!gate.sandboxed(DevToolId.DEVICE) && _uiState.value.isSandboxed) return
        resetPaging()
        _uiState.update {
            it.copy(
                local = real?.let { fixtureOf(it, gate.params.value) } ?: it.local,
                isLocalLoading = false,
                isSandboxed = true,
                ownSpec = null,
                ownSpecResponse = null,
                ownSpecLoading = false,
                ownSpecError = null,
                rows = emptyList(),
                totalInRedis = 0,
                indexTotal = null,
                matchingTotal = 0,
                isCatalogLoading = false,
                catalogError = null,
                isLoadingMore = false,
                endReached = true,
                detailPayload = null,
                detailEntry = null,
                detailSuggestions = emptyList(),
                detailError = null,
                compare = emptyList(),
                compareResults = emptyList(),
                compareQuery = "",
                showCompare = false,
                sensorsExpanded = false,
                compareDifferencesOnly = false,
                compareSearchExpanded = false,
                isCompareSearching = false,
                highlightedSection = null,
            )
        }
        android.util.Log.w("DevSpoof", "Device sandbox active — spec API skipped")
    }

    private suspend fun exitSandbox() {
        _uiState.update { it.copy(isSandboxed = false, isLocalLoading = true) }
        val info = collectLocal()
        if (info != null && !isSandboxedNow()) loadOwnSpecs()
    }

    private fun fixtureOf(base: LocalDeviceInfo, p: SpoofParams): LocalDeviceInfo {
        val totalStorage = 512L * 1024 * 1024 * 1024
        val battery = base.battery?.copy(
            level = p.batteryLevel,
            status = if (p.batteryCharging) BatteryStatus.CHARGING else base.battery.status,
            health = if (p.batteryTempC >= 45f) BatteryHealth.OVERHEAT else BatteryHealth.GOOD,
            technology = "Li-Po (fixture)",
            temperatureTenths = (p.batteryTempC * 10).toInt(),
            voltageMv = 3900,
            capacityMah = 5000,
            timestampMs = System.currentTimeMillis(),
            sandbox = true,
        ) ?: BatterySnapshot(
            level = p.batteryLevel,
            status = BatteryStatus.DISCHARGING,
            health = if (p.batteryTempC >= 45f) BatteryHealth.OVERHEAT else BatteryHealth.GOOD,
            pluggedMask = 0,
            powerSource = PowerSource.BATTERY,
            temperatureTenths = (p.batteryTempC * 10).toInt(),
            voltageMv = 3900,
            technology = "Li-Po (fixture)",
            currentNowUa = null,
            currentAverageUa = null,
            chargeCounterUah = null,
            energyCounterNwh = null,
            capacityMah = 5000,
            timestampMs = System.currentTimeMillis(),
            sandbox = true,
        )
        return base.copy(
            brand = "Google (fixture)",
            model = p.deviceModel,
            device = "fixture_panther",
            hardware = "fixture_qcom",
            soc = "Snapdragon 8 Gen 4 (fixture)",
            totalRamBytes = 16L * 1024 * 1024 * 1024,
            availRamBytes = 214L * 1024 * 1024,
            totalStorageBytes = totalStorage,
            availStorageBytes = totalStorage * (100 - p.storageFullPct).coerceIn(0, 100) / 100,
            wifiIp = "192.0.2.44",
            isRooted = true,
            battery = battery,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            screenDensityDpi = 420,
            screenSizeInches = 6.1,
            refreshRateHz = 120,
            cameras = listOf(
                CameraLensInfo(CameraFacing.BACK, 50f, listOf(24f), listOf(1.8f)),
                CameraLensInfo(CameraFacing.FRONT, 12f, listOf(24f), listOf(2.2f)),
            ),
            cpuCores = 8,
            cpuFreqMhz = 3200,
        )
    }

    // ------------------------------------------------------------------
    // Local collection + own-device specs
    // ------------------------------------------------------------------

    private suspend fun collectLocal(finishLoading: Boolean = true): LocalDeviceInfo? {
        _uiState.update { it.copy(isLocalLoading = true) }
        val info = try {
            localCollector.collect()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (finishLoading) {
                _uiState.update { if (it.isSandboxed) it else it.copy(isLocalLoading = false) }
            }
            return lastRealLocal
        }
        lastRealLocal = info
        if (isSandboxedNow()) {
            emitSpoof()
            return info
        }
        _uiState.update {
            it.copy(local = info, isLocalLoading = if (finishLoading) false else true)
        }
        return info
    }

    fun loadOwnSpecs(force: Boolean = false) {
        if (isSandboxedNow()) return
        ownSpecsJob?.cancel()
        ownSpecsJob = viewModelScope.launch {
            val info = _uiState.value.local ?: lastRealLocal ?: collectLocal()
            if (info == null || isSandboxedNow()) return@launch
            _uiState.update { it.copy(ownSpecLoading = true, ownSpecError = null) }
            val query = DeviceModelQuery.bestQuery(info.brand, info.model, info.device)
            val result = specsRepository.getDeviceSpecs(
                model = query,
                forceRefresh = force,
                persistCache = _uiState.value.autoCacheEnabled,
            )
            // Sandbox turned on mid-flight: drop the real specs, show fixture.
            if (isSandboxedNow()) {
                emitSpoof()
                return@launch
            }
            result.onSuccess { (payload, isCached) ->
                if (!isCached && payload.cached == false) {
                    settingsRepository.recordDeviceSpecContribution()
                }
                _uiState.update {
                    it.copy(
                        ownSpecResponse = payload,
                        ownSpec = DeviceSpecMapper.mapResponse(payload, isCached),
                        ownSpecLoading = false,
                        ownSpecError = null,
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(ownSpecLoading = false, ownSpecError = errorMessage(e))
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Tabs + refresh
    // ------------------------------------------------------------------

    fun setTab(tab: DeviceInfoTab) {
        _uiState.update { it.copy(tab = tab) }
        if (tab == DeviceInfoTab.CATALOG && !catalogLoadedOnce && !isSandboxedNow()) {
            loadCatalog(reset = true)
        }
    }

    fun refresh() {
        when (_uiState.value.tab) {
            DeviceInfoTab.MY_DEVICE -> {
                if (isSandboxedNow()) {
                    viewModelScope.launch { emitSpoof() }
                } else {
                    _uiState.update { it.copy(isLocalLoading = true) }
                    viewModelScope.launch {
                        collectLocal(finishLoading = false)
                        if (!isSandboxedNow()) {
                            loadOwnSpecs(force = true)
                            ownSpecsJob?.join()
                        }
                        _uiState.update { it.copy(isLocalLoading = false) }
                    }
                }
            }
            DeviceInfoTab.CATALOG -> {
                val state = _uiState.value
                if (state.detailPayload == null && state.detailEntry == null && !state.showCompare) {
                    loadCatalog(reset = true)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Catalog: search, brand, staged paging
    // ------------------------------------------------------------------

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        queryDebounceJob?.cancel()
        queryDebounceJob = viewModelScope.launch {
            delay(400)
            if (isInvalidQuery(_uiState.value.query)) {
                applyInvalidQuery()
            } else {
                loadCatalog(reset = true)
            }
        }
    }

    fun submitQuery() {
        queryDebounceJob?.cancel()
        if (isInvalidQuery(_uiState.value.query)) {
            applyInvalidQuery()
        } else {
            loadCatalog(reset = true)
        }
    }

    private fun applyInvalidQuery() {
        catalogJob?.cancel()
        resetPaging()
        _uiState.update {
            it.copy(
                invalidQuery = true,
                rows = emptyList(),
                isCatalogLoading = false,
                isLoadingMore = false,
                catalogError = null,
                endReached = true,
            )
        }
    }

    fun setSensorsExpanded(expanded: Boolean) {
        _uiState.update { it.copy(sensorsExpanded = expanded) }
    }

    fun setCompareDifferencesOnly(only: Boolean) {
        _uiState.update { it.copy(compareDifferencesOnly = only) }
    }

    fun setHighlightedSection(section: String?) {
        _uiState.update { it.copy(highlightedSection = section) }
    }

    fun setCompareSearchExpanded(expanded: Boolean) {
        if (!expanded) {
            compareDebounceJob?.cancel()
            _uiState.update {
                it.copy(
                    compareSearchExpanded = false,
                    compareQuery = "",
                    compareResults = emptyList(),
                    isCompareSearching = false,
                )
            }
        } else {
            _uiState.update { it.copy(compareSearchExpanded = true) }
        }
    }

    fun clearQuery() {
        queryDebounceJob?.cancel()
        _uiState.update { it.copy(query = "", invalidQuery = false) }
        loadCatalog(reset = true)
    }

    fun setBrand(brand: String) {
        _uiState.update { it.copy(brand = brand) }
        loadCatalog(reset = true)
    }

    fun retryCatalog() {
        loadCatalog(reset = true)
    }

    /** Resume paging at the current offset after a page failure. */
    fun retryLoadMore() {
        if (isSandboxedNow()) return
        _uiState.update { it.copy(endReached = false, catalogError = null) }
        loadMore()
    }

    private fun isInvalidQuery(query: String): Boolean =
        query.length > 80 || query.contains("://") ||
            query.any { it == '<' || it == '>' || it == '"' || it == '\'' || it == '`' || it == '\\' }

    private fun resetPaging() {
        devicesOffset = 0
        indexOffset = 0
        indexMode = false
        enrichedKeys.clear()
        enrichedDevIds.clear()
        indexKeys.clear()
    }

    private fun loadCatalog(reset: Boolean) {
        if (isSandboxedNow()) {
            _uiState.update {
                it.copy(
                    isSandboxed = true,
                    rows = emptyList(),
                    isCatalogLoading = false,
                    isLoadingMore = false,
                    endReached = true,
                )
            }
            return
        }
        val snapshot = _uiState.value
        val query = snapshot.query
        val brand = snapshot.brand
        if (isInvalidQuery(query)) {
            applyInvalidQuery()
            return
        }
        catalogJob?.cancel()
        catalogLoadedOnce = true
        resetPaging()
        _uiState.update {
            it.copy(
                invalidQuery = false,
                isCatalogLoading = true,
                isLoadingMore = false,
                catalogError = null,
                rows = it.rows,
                endReached = false,
                totalInRedis = 0,
                indexTotal = null,
                matchingTotal = 0,
            )
        }
        catalogJob = viewModelScope.launch {
            val result = specsRepository.getCatalogPage(
                query = query.takeIf { it.isNotBlank() },
                brand = brand,
                offset = 0,
                limit = 60,
                indexOffset = 0,
                indexLimit = 0,
                persistCache = _uiState.value.autoCacheEnabled,
            )
            if (isSandboxedNow()) {
                emitSpoof()
                return@launch
            }
            result.onSuccess { resp ->
                val rows = mutableListOf<CatalogRow>()
                resp.devices.forEach { payload ->
                    if (enrichedKeys.add(deviceIdentity(payload))) {
                        payloadDevId(payload)?.let(enrichedDevIds::add)
                        rows.add(CatalogRow.Enriched(payload))
                    }
                }
                resp.indexDevices.forEach { entry ->
                    if (entry.devId.isNotBlank() && entry.devId !in enrichedDevIds && indexKeys.add(entry.devId)) {
                        rows.add(CatalogRow.Index(entry))
                    }
                }
                devicesOffset = resp.devices.size
                indexOffset = resp.indexDevices.size
                indexMode = devicesOffset >= resp.total
                _uiState.update {
                    it.copy(
                        rows = rows,
                        isCatalogLoading = false,
                        catalogError = null,
                        totalInRedis = resp.totalInRedis,
                        indexTotal = resp.indexTotal,
                        matchingTotal = resp.total,
                        endReached = computeEndReached(resp.indexTotal),
                    )
                }
                // Zero enriched rows but a known index: pull the first index
                // page instead of showing an empty-result state.
                if (rows.isEmpty() && (resp.indexTotal ?: 0) > 0) {
                    _uiState.update { it.copy(endReached = false) }
                    loadMore()
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        isCatalogLoading = false,
                        catalogError = errorMessage(e),
                        endReached = true,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (isSandboxedNow() || state.isCatalogLoading || state.isLoadingMore ||
            state.endReached || !catalogLoadedOnce || state.invalidQuery
        ) {
            return
        }
        val query = state.query
        val brand = state.brand
        val fromIndex = indexMode
        val devicesFrom = devicesOffset
        val indexFrom = indexOffset
        _uiState.update { it.copy(isLoadingMore = true) }
        catalogJob = viewModelScope.launch {
            try {
                if (!fromIndex) {
                    val result = specsRepository.getCatalogPage(
                        query = query.takeIf { it.isNotBlank() },
                        brand = brand,
                        offset = devicesFrom,
                        limit = 60,
                        indexOffset = null,
                        indexLimit = null,
                        persistCache = _uiState.value.autoCacheEnabled,
                    )
                    if (isSandboxedNow()) {
                        emitSpoof()
                        return@launch
                    }
                    result.onSuccess { resp ->
                        val appended = resp.devices
                            .filter {
                                val added = enrichedKeys.add(deviceIdentity(it))
                                if (added) payloadDevId(it)?.let(enrichedDevIds::add)
                                added
                            }
                            .map { CatalogRow.Enriched(it) }
                        devicesOffset += resp.devices.size
                        if (devicesOffset >= resp.total) indexMode = true
                        // An empty devices page must advance to the index phase
                        // (reached check below), never re-request the same offset.
                        val resolvedIndexTotal = resp.indexTotal ?: _uiState.value.indexTotal
                        _uiState.update {
                            it.copy(
                                rows = it.rows + appended,
                                totalInRedis = resp.totalInRedis,
                                indexTotal = resolvedIndexTotal,
                                matchingTotal = resp.total,
                                endReached = computeEndReached(resolvedIndexTotal),
                            )
                        }
                    }.onFailure { e ->
                        // Terminal for this scroll position: stop the sentinel
                        // loop; the footer Retry (retryLoadMore) resumes here.
                        _uiState.update {
                            it.copy(catalogError = errorMessage(e), endReached = true)
                        }
                    }
                } else {
                    val result = specsRepository.getCatalogPage(
                        query = query.takeIf { it.isNotBlank() },
                        brand = brand,
                        offset = devicesFrom,
                        limit = 60,
                        indexOffset = indexFrom,
                        indexLimit = 120,
                        persistCache = _uiState.value.autoCacheEnabled,
                    )
                    if (isSandboxedNow()) {
                        emitSpoof()
                        return@launch
                    }
                    result.onSuccess { resp ->
                        // Drop index entries whose sheet already loaded as
                        // an enriched row in the specs phase (same device,
                        // two lists). Without this the row count inflates
                        // past the catalog total and duplicates linger
                        // because enriched rows skip auto-enrichment.
                        val appended = resp.indexDevices
                            .filter { it.devId.isNotBlank() && it.devId !in enrichedDevIds && indexKeys.add(it.devId) }
                            .map { CatalogRow.Index(it) }
                        indexOffset += resp.indexDevices.size
                        val resolvedIndexTotal = resp.indexTotal ?: _uiState.value.indexTotal
                        val emptyPage = resp.indexDevices.isEmpty()
                        _uiState.update {
                            it.copy(
                                rows = it.rows + appended,
                                totalInRedis = resp.totalInRedis,
                                indexTotal = resolvedIndexTotal,
                                matchingTotal = resp.total,
                                // An empty index slice with a larger claimed
                                // total would loop forever — stop paging here.
                                endReached = emptyPage ||
                                    (resp.indexTotal == null && resolvedIndexTotal == null) ||
                                    computeEndReached(resolvedIndexTotal),
                            )
                        }
                    }.onFailure { e ->
                        _uiState.update {
                            it.copy(catalogError = errorMessage(e), endReached = true)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (currentCoroutineContext().isActive) {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    private fun computeEndReached(resolvedIndexTotal: Int?): Boolean =
        if (indexMode) {
            resolvedIndexTotal == null || indexOffset >= resolvedIndexTotal
        } else {
            false
        }

    // ------------------------------------------------------------------
    // On-demand enrichment of index rows
    // ------------------------------------------------------------------

    fun enrichRow(devId: String) {
        // Auto-enrichment only (tap-to-open goes through enrichRowInternal
        // directly): rows the server already reports as enriched have a
        // sheet in Redis, so the background fetch would repeat on every
        // tool re-entry for zero benefit.
        val row = _uiState.value.rows.firstOrNull {
            it is CatalogRow.Index && it.entry.devId == devId
        } as? CatalogRow.Index
        if (row?.entry?.enriched == true) return
        enrichRowInternal(devId)
    }

    /** Returns true when an enrichment attempt was actually started. */
    private fun enrichRowInternal(devId: String): Boolean {
        if (isSandboxedNow()) return false
        if (devId in inFlightEnrich) return false
        if (System.currentTimeMillis() < enrichPausedUntilMs) return false
        val state = _uiState.value
        val row = state.rows.firstOrNull {
            it is CatalogRow.Index && it.entry.devId == devId
        } as? CatalogRow.Index
        val forDetail = state.detailEntry?.devId == devId
        if (row == null && !forDetail) return false
        if (row?.enrichState == EnrichState.LOADING) return false
        inFlightEnrich.add(devId)
        setRowEnrichState(devId, EnrichState.LOADING)
        lateinit var job: Job
        job = viewModelScope.launch {
            try {
                // Permit is held only across the network attempt — never
                // across the retry delay or the suggestion-fallback lookup.
                val error = enrichOnce(devId)
                if (error != null) {
                    handleEnrichFailure(devId, error)
                }
            } finally {
                inFlightEnrich.remove(devId)
                enrichJobs.remove(job)
            }
        }
        enrichJobs.add(job)
        return true
    }

    /**
     * A fresh server-side sheet write (cached == false) grows the indexed
     * totals right away, instead of waiting for the next page fetch.
     * Page responses assign the server counts, so they absorb this
     * increment rather than double-counting it. [bumpMatching] is only
     * for rows from the current filtered catalog.
     */
    private suspend fun noteFreshIndexedSheet(payload: DeviceSpecResponse, bumpMatching: Boolean) {
        if (payload.cached == false) {
            settingsRepository.recordDeviceSpecContribution()
            _uiState.update {
                it.copy(
                    totalInRedis = it.totalInRedis + 1,
                    matchingTotal = if (bumpMatching && it.matchingTotal > 0) {
                        it.matchingTotal + 1
                    } else {
                        it.matchingTotal
                    },
                )
            }
        }
    }

    /** One by-id attempt under the semaphore. Returns null on success. */
    private suspend fun enrichOnce(devId: String): Throwable? =
        enrichSemaphore.withPermit {
            val result = specsRepository.getById(devId, persistCache = _uiState.value.autoCacheEnabled)
            var failure: Throwable? = null
            result.onSuccess { payload ->
                if (!isSandboxedNow()) {
                    enrichedKeys.add(deviceIdentity(payload))
                    payloadDevId(payload)?.let(enrichedDevIds::add)
                    noteFreshIndexedSheet(payload, bumpMatching = true)
                    replaceIndexRow(devId, payload)
                    if (_uiState.value.detailEntry?.devId == devId) {
                        openDetail(payload)
                    }
                }
            }.onFailure { e ->
                failure = e
            }
            failure
        }

    private suspend fun handleEnrichFailure(devId: String, error: Throwable) {
        if (error is CancellationException) throw error
        if (isSandboxedNow()) return
        val httpCode = (error as? HttpException)?.code()
        val forDetail = _uiState.value.detailEntry?.devId == devId
        when {
            httpCode == 404 -> {
                setRowEnrichState(devId, EnrichState.FAILED)
                if (forDetail) {
                    val entry = _uiState.value.detailEntry
                    val fallbackQuery = entry?.model?.ifBlank { entry.name } ?: devId
                    suggestionFallback(fallbackQuery, devId)
                }
            }
            httpCode == 429 -> {
                enrichPausedUntilMs = System.currentTimeMillis() + 30_000
                setRowEnrichState(devId, EnrichState.FAILED)
                if (forDetail) {
                    _uiState.update { it.copy(detailError = "429") }
                }
            }
            else -> {
                delay(6_000)
                val stillLoading = (_uiState.value.rows.firstOrNull {
                    it is CatalogRow.Index && it.entry.devId == devId
                } as? CatalogRow.Index)?.enrichState == EnrichState.LOADING ||
                    _uiState.value.detailEntry?.devId == devId
                if (!stillLoading || isSandboxedNow()) return
                val retryError = enrichOnce(devId)
                if (retryError != null && !isSandboxedNow()) {
                    val retryCode = (retryError as? HttpException)?.code()
                    setRowEnrichState(devId, EnrichState.FAILED)
                    if (retryCode == 429) {
                        enrichPausedUntilMs = System.currentTimeMillis() + 30_000
                    }
                    if (_uiState.value.detailEntry?.devId == devId) {
                        _uiState.update { it.copy(detailError = detailErrorCode(retryError)) }
                    }
                }
            }
        }
    }

    /** Maps a lookup failure to a UI sentinel ("429"/"404") or raw message. */
    private fun detailErrorCode(error: Throwable): String =
        when ((error as? HttpException)?.code()) {
            429 -> "429"
            404 -> "404"
            else -> errorMessage(error)
        }

    private fun setRowEnrichState(devId: String, enrichState: EnrichState) {
        _uiState.update { state ->
            state.copy(
                rows = state.rows.map { row ->
                    if (row is CatalogRow.Index && row.entry.devId == devId) {
                        row.copy(enrichState = enrichState)
                    } else {
                        row
                    }
                },
            )
        }
    }

    private fun replaceIndexRow(devId: String, payload: DeviceSpecResponse) {
        _uiState.update { state ->
            val identity = deviceIdentity(payload)
            val alreadyEnriched = state.rows.any {
                it is CatalogRow.Enriched && deviceIdentity(it.payload) == identity
            }
            val index = state.rows.indexOfFirst {
                it is CatalogRow.Index && it.entry.devId == devId
            }
            when {
                index < 0 -> state
                // Same device already present as an enriched row: drop the
                // index row instead of creating a duplicate LazyColumn key.
                alreadyEnriched -> state.copy(
                    rows = state.rows.filterIndexed { i, _ -> i != index },
                )
                else -> state.copy(
                    rows = state.rows.toMutableList().apply {
                        set(index, CatalogRow.Enriched(payload, stableKey = (state.rows[index] as CatalogRow.Index).stableKey))
                    },
                )
            }
        }
    }

    // ------------------------------------------------------------------
    // Detail open/close + suggestion fallback
    // ------------------------------------------------------------------

    fun openDetail(payload: DeviceSpecResponse) {
        _uiState.update {
            it.copy(
                detailPayload = payload,
                detailEntry = null,
                detailSuggestions = emptyList(),
                detailError = null,
                highlightedSection = null,
            )
        }
    }

    fun openOwnDetail() {
        _uiState.value.ownSpecResponse?.let { openDetail(it) }
    }

    fun openIndexRow(entry: IndexDeviceEntry) {
        if (isSandboxedNow()) return
        _uiState.update {
            it.copy(
                detailEntry = entry,
                detailPayload = null,
                detailSuggestions = emptyList(),
                detailError = null,
                highlightedSection = null,
            )
        }
        if (!enrichRowInternal(entry.devId)) {
            if (System.currentTimeMillis() < enrichPausedUntilMs) {
                _uiState.update { it.copy(detailError = "429") }
            }
        }
    }

    /** Tap on a "no exact match" suggestion row in the detail placeholder. */
    fun openSuggestion(suggestion: SpecSuggestion) {
        if (isSandboxedNow()) return
        viewModelScope.launch {
            suggestionFallback(
                suggestion.model.ifBlank { suggestion.name },
                devId = null,
            )
        }
    }

    private suspend fun suggestionFallback(query: String, devId: String?) {
        if (isSandboxedNow()) return
        when (val lookup = specsRepository.lookupWithSuggestions(query, persistCache = _uiState.value.autoCacheEnabled)) {
            is SpecLookup.Found -> {
                if (isSandboxedNow()) return
                if (devId != null) {
                    enrichedKeys.add(deviceIdentity(lookup.payload))
                    payloadDevId(lookup.payload)?.let(enrichedDevIds::add)
                    noteFreshIndexedSheet(lookup.payload, bumpMatching = true)
                    replaceIndexRow(devId, lookup.payload)
                }
                openDetail(lookup.payload)
            }
            is SpecLookup.Suggestions -> {
                if (isSandboxedNow()) return
                _uiState.update {
                    it.copy(detailSuggestions = lookup.items, detailError = null)
                }
            }
            is SpecLookup.Failed -> {
                if (isSandboxedNow()) return
                val code = when (lookup.message) {
                    null, "Empty response" -> "404"
                    "Too many requests", "HTTP 429" -> "429"
                    else -> lookup.message
                }
                _uiState.update { it.copy(detailError = code) }
            }
        }
    }

    fun closeDetail() {
        _uiState.update {
            it.copy(
                detailPayload = null,
                detailEntry = null,
                detailSuggestions = emptyList(),
                detailError = null,
                highlightedSection = null,
            )
        }
    }

    // ------------------------------------------------------------------
    // Compare (max 3)
    // ------------------------------------------------------------------

    fun toggleCompare(payload: DeviceSpecResponse) {
        val identity = deviceIdentity(payload)
        _uiState.update { state ->
            val existing = state.compare.firstOrNull { deviceIdentity(it) == identity }
            state.copy(
                compare = when {
                    existing != null -> state.compare.filterNot { deviceIdentity(it) == identity }
                    state.compare.size < 3 -> state.compare + payload
                    else -> state.compare
                },
            )
        }
    }

    fun removeFromCompare(payload: DeviceSpecResponse) {
        val identity = deviceIdentity(payload)
        _uiState.update { state ->
            state.copy(compare = state.compare.filterNot { deviceIdentity(it) == identity })
        }
    }

    fun clearCompare() {
        _uiState.update { it.copy(compare = emptyList()) }
    }

    fun setShowCompare(show: Boolean) {
        _uiState.update {
            if (show) {
                it.copy(
                    showCompare = true,
                    compareDifferencesOnly = false,
                    compareSearchExpanded = (it.compare.size < 2),
                )
            } else {
                it.copy(showCompare = false)
            }
        }
    }

    fun onCompareQueryChange(query: String) {
        _uiState.update { it.copy(compareQuery = query) }
        compareDebounceJob?.cancel()
        compareDebounceJob = viewModelScope.launch {
            delay(250)
            if (_uiState.value.compareQuery != query) return@launch
            if (query.isBlank() || isSandboxedNow()) {
                _uiState.update { it.copy(compareResults = emptyList(), isCompareSearching = false) }
                return@launch
            }
            _uiState.update { it.copy(isCompareSearching = true) }
            val result = specsRepository.getCatalogPage(
                query = query,
                brand = null,
                offset = 0,
                limit = 12,
                indexOffset = 0,
                indexLimit = 0,
            )
            if (_uiState.value.compareQuery != query) return@launch
            if (isSandboxedNow()) return@launch
            _uiState.update {
                it.copy(
                    compareResults = result.getOrNull()?.devices ?: emptyList(),
                    isCompareSearching = false,
                )
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun errorMessage(error: Throwable): String {
        if (error is HttpException) {
            val body = try {
                error.response()?.errorBody()?.string()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!body.isNullOrBlank()) {
                try {
                    JSONObject(body).optString("error").takeIf { it.isNotBlank() }?.let { return it }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Fall through to the code-based message.
                }
            }
            return if (error.code() == 404) {
                "Device profile not available in database."
            } else {
                "HTTP ${error.code()}"
            }
        }
        return error.message?.takeIf { it.isNotBlank() }
            ?: "Could not load specifications right now."
    }

    // ------------------------------------------------------------------
    // Database info, long-press actions, offline export, and deep links
    // ------------------------------------------------------------------

    fun setShowDbInfoDialog(show: Boolean) {
        _uiState.update { it.copy(showDbInfoDialog = show) }
    }

    fun setAutoCacheEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setDeviceSpecsAutoCache(enabled)
        }
    }

    fun clearActionFeedback() {
        _uiState.update { it.copy(actionFeedback = null) }
    }

    fun onLongPressPayload(payload: DeviceSpecResponse) {
        actionSheetJob?.cancel()
        _uiState.update {
            it.copy(
                actionSheetVisible = true,
                actionSheetPayload = payload,
                actionSheetEntry = null,
                actionSheetLoading = false,
                actionSheetBusy = false,
                actionSheetError = null,
                actionSheetCached = false,
            )
        }
        actionSheetJob = viewModelScope.launch {
            val devId = DeviceSpecExporter.extractDevId(payload.sourceUrl)
            val cached = specsRepository.findCachedByDevIdOrQuery(devId, payload.matchedDevice)
            _uiState.update { it.copy(actionSheetCached = cached != null) }
        }
    }

    fun onLongPressIndex(entry: IndexDeviceEntry) {
        actionSheetJob?.cancel()
        _uiState.update {
            it.copy(
                actionSheetVisible = true,
                actionSheetPayload = null,
                actionSheetEntry = entry,
                actionSheetLoading = true,
                actionSheetBusy = false,
                actionSheetError = null,
                actionSheetCached = false,
            )
        }
        actionSheetJob = viewModelScope.launch {
            val cached = specsRepository.findCachedByDevIdOrQuery(entry.devId, entry.name.ifBlank { entry.model })
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        actionSheetPayload = cached,
                        actionSheetLoading = false,
                        actionSheetCached = true,
                    )
                }
                return@launch
            }
            if (isSandboxedNow()) {
                _uiState.update {
                    it.copy(actionSheetLoading = false, actionSheetError = "Developer sandbox active.")
                }
                return@launch
            }
            val result = if (entry.devId.isNotBlank()) {
                specsRepository.getById(entry.devId, persistCache = _uiState.value.autoCacheEnabled)
            } else {
                val query = entry.model.ifBlank { entry.name }
                when (val lookup = specsRepository.lookupWithSuggestions(query, persistCache = _uiState.value.autoCacheEnabled)) {
                    is SpecLookup.Found -> Result.success(lookup.payload)
                    is SpecLookup.Suggestions -> Result.failure(IllegalStateException("No exact match found."))
                    is SpecLookup.Failed -> Result.failure(IllegalStateException(lookup.message ?: "Lookup failed."))
                }
            }
            result.onSuccess { payload ->
                if (payload.cached == false) {
                    noteFreshIndexedSheet(payload, bumpMatching = true)
                }
                if (entry.devId.isNotBlank()) {
                    replaceIndexRow(entry.devId, payload)
                }
                _uiState.update {
                    it.copy(
                        actionSheetPayload = payload,
                        actionSheetLoading = false,
                        actionSheetError = null,
                        actionSheetCached = it.autoCacheEnabled,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(actionSheetLoading = false, actionSheetError = errorMessage(err))
                }
            }
        }
    }

    fun dismissActionSheet() {
        actionSheetJob?.cancel()
        _uiState.update {
            it.copy(
                actionSheetVisible = false,
                actionSheetPayload = null,
                actionSheetEntry = null,
                actionSheetLoading = false,
                actionSheetBusy = false,
                actionSheetError = null,
                actionSheetCached = false,
            )
        }
    }

    fun saveCurrentActionOffline() {
        val payload = _uiState.value.actionSheetPayload ?: return
        viewModelScope.launch {
            specsRepository.saveOffline(payload)
            _uiState.update {
                it.copy(
                    actionSheetCached = true,
                    actionFeedback = "Saved for offline viewing.",
                )
            }
        }
    }

    fun exportSpec(context: Context, payload: DeviceSpecResponse, format: SpecExportFormat) {
        if (_uiState.value.actionSheetBusy) return
        if (_uiState.value.exportQuota.isExhausted) {
            _uiState.update { it.copy(actionSheetError = "Daily export limit reached.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(actionSheetBusy = true, actionSheetError = null) }
            val result = DeviceSpecExporter.saveSpecDocument(context, payload, format)
            result.onSuccess {
                val quota = settingsRepository.consumeDeviceExportQuota() ?: _uiState.value.exportQuota
                _uiState.update {
                    it.copy(
                        actionSheetBusy = false,
                        exportQuota = quota,
                        actionFeedback = "Saved .${format.extension} to Downloads/Toolz.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        actionSheetBusy = false,
                        actionSheetError = err.message ?: "Export failed.",
                    )
                }
            }
        }
    }

    fun downloadDeviceImage(context: Context, payload: DeviceSpecResponse) {
        if (_uiState.value.actionSheetBusy) return
        if (_uiState.value.exportQuota.isExhausted) {
            _uiState.update { it.copy(actionSheetError = "Daily export limit reached.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(actionSheetBusy = true, actionSheetError = null) }
            val result = DeviceSpecExporter.saveDeviceImage(context, payload)
            result.onSuccess {
                val quota = settingsRepository.consumeDeviceExportQuota() ?: _uiState.value.exportQuota
                _uiState.update {
                    it.copy(
                        actionSheetBusy = false,
                        exportQuota = quota,
                        actionFeedback = "Saved image to Pictures/Toolz.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        actionSheetBusy = false,
                        actionSheetError = err.message ?: "Image download failed.",
                    )
                }
            }
        }
    }

    fun shareDevice(context: Context, payload: DeviceSpecResponse) {
        DeviceSpecExporter.shareDevice(context, payload)
    }

    fun openSharedDevice(devId: String?, query: String?) {
        val cleanId = devId?.trim()?.takeIf { it.isNotBlank() }
        val cleanQuery = query?.trim()?.takeIf { it.isNotBlank() }
        if (cleanId == null && cleanQuery == null) return
        deepLinkJob?.cancel()
        deepLinkJob = viewModelScope.launch {
            val cached = specsRepository.findCachedByDevIdOrQuery(cleanId, cleanQuery)
            if (cached != null) {
                openDetail(cached)
                return@launch
            }
            if (isSandboxedNow()) return@launch
            val placeholder = IndexDeviceEntry(
                devId = cleanId.orEmpty(),
                name = cleanQuery ?: "Device ${cleanId.orEmpty()}",
                model = cleanQuery ?: cleanId.orEmpty(),
            )
            _uiState.update {
                it.copy(
                    detailEntry = placeholder,
                    detailPayload = null,
                    detailSuggestions = emptyList(),
                    detailError = null,
                    highlightedSection = null,
                )
            }
            if (cleanId != null && cleanId.matches(Regex("""^\d{1,10}$"""))) {
                val res = specsRepository.getById(cleanId, persistCache = _uiState.value.autoCacheEnabled)
                res.onSuccess { payload ->
                    noteFreshIndexedSheet(payload, bumpMatching = false)
                    openDetail(payload)
                    return@launch
                }.onFailure { err ->
                    if (cleanQuery == null) {
                        _uiState.update { it.copy(detailError = detailErrorCode(err)) }
                        return@launch
                    }
                }
            }
            if (cleanQuery != null) {
                suggestionFallback(cleanQuery, devId = null)
            }
        }
    }
}
