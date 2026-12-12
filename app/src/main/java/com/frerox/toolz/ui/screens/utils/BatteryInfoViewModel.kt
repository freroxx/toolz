/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.utils

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.battery.BatteryRepository
import com.frerox.toolz.data.battery.BatterySnapshot
import com.frerox.toolz.data.battery.BatteryStats
import com.frerox.toolz.data.battery.BatteryStatsCalculator
import com.frerox.toolz.data.device.DeviceModelQuery
import com.frerox.toolz.data.device.DeviceSpecMapper
import com.frerox.toolz.data.device.DeviceSpecUiModel
import com.frerox.toolz.data.device.DeviceSpecsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class HistoryRange { LAST_24H, LAST_7_DAYS }

data class BatteryUiState(
    val snapshot: BatterySnapshot? = null,
    val stats: BatteryStats? = null,
    val samples24h: List<BatterySnapshot> = emptyList(),
    val samples7d: List<BatterySnapshot> = emptyList(),
    val historyRange: HistoryRange = HistoryRange.LAST_24H,
    val remoteSpec: DeviceSpecUiModel? = null,
    val isRemoteLoading: Boolean = false,
    val remoteError: String? = null,
    val isSandboxed: Boolean = false,
    val isRefreshing: Boolean = false,
    val readFailed: Boolean = false,
)

@HiltViewModel
class BatteryInfoViewModel @Inject constructor(
    private val batteryRepository: BatteryRepository,
    private val specsRepository: DeviceSpecsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BatteryUiState())
    val uiState: StateFlow<BatteryUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var remoteJob: Job? = null

    init {
        viewModelScope.launch {
            // Surface a terminal read failure instead of spinning forever when
            // both the receiver and the sticky intent are unavailable.
            val snap = try {
                batteryRepository.snapshotNow()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (snap == null && !batteryRepository.isSandboxed.value) {
                _uiState.update { it.copy(readFailed = true) }
            }
        }
        viewModelScope.launch {
            try {
                batteryRepository.recordSample()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sampling is best-effort; history simply stays empty.
            }
        }

        viewModelScope.launch {
            val sevenDaysAgoMs = System.currentTimeMillis() - SEVEN_DAYS_MS
            combine(
                batteryRepository.state,
                batteryRepository.isSandboxed,
                batteryRepository.observeSamples(sevenDaysAgoMs),
            ) { snapshot, sandboxed, samples ->
                Triple(snapshot, sandboxed, samples)
            }.collect { (snapshot, sandboxed, samples) ->
                val sorted = samples.sortedBy { it.timestampMs }
                val nowMs = System.currentTimeMillis()
                val stats = snapshot?.let { BatteryStatsCalculator.compute(it, sorted) }
                _uiState.update { current ->
                    current.copy(
                        snapshot = snapshot,
                        readFailed = if (snapshot != null) false else current.readFailed,
                        stats = stats,
                        samples24h = sorted.filter { it.timestampMs >= nowMs - DAY_MS },
                        samples7d = sorted,
                        isSandboxed = sandboxed,
                        remoteSpec = if (sandboxed) null else current.remoteSpec,
                        isRemoteLoading = if (sandboxed) false else current.isRemoteLoading,
                        remoteError = if (sandboxed) null else current.remoteError,
                    )
                }
            }
        }

        loadRemoteSpecs()
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                val snap = batteryRepository.snapshotNow()
                _uiState.update { it.copy(readFailed = snap == null) }
                batteryRepository.recordSample(force = true)
                loadRemoteSpecs(forceRefresh = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Refresh failures surface through the existing state flows.
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun onHistoryRangeSelected(range: HistoryRange) {
        _uiState.update { it.copy(historyRange = range) }
    }

    fun loadRemoteSpecs(forceRefresh: Boolean = false) {
        if (remoteJob?.isActive == true && !forceRefresh) return
        if (batteryRepository.isSandboxed.value || _uiState.value.isSandboxed) {
            _uiState.update {
                it.copy(remoteSpec = null, isRemoteLoading = false, remoteError = null)
            }
            return
        }
        if (_uiState.value.remoteSpec != null && !forceRefresh) return

        remoteJob?.cancel()
        remoteJob = viewModelScope.launch {
            // Sandbox may have turned on between the check above and launch.
            if (batteryRepository.isSandboxed.value || _uiState.value.isSandboxed) {
                _uiState.update {
                    it.copy(remoteSpec = null, isRemoteLoading = false, remoteError = null)
                }
                return@launch
            }
            _uiState.update { it.copy(isRemoteLoading = true, remoteError = null) }
            try {
                val query = DeviceModelQuery.bestQuery(
                    Build.BRAND,
                    Build.MODEL,
                    Build.DEVICE,
                )
                val result = withContext(Dispatchers.IO) {
                    specsRepository.getDeviceSpecs(query, forceRefresh = forceRefresh)
                }

                if (batteryRepository.isSandboxed.value || _uiState.value.isSandboxed) {
                    _uiState.update {
                        it.copy(remoteSpec = null, isRemoteLoading = false, remoteError = null)
                    }
                    return@launch
                }

                result
                    .map { (response, isCached) -> DeviceSpecMapper.mapResponse(response, isCached) }
                    .onSuccess { specs ->
                        _uiState.update {
                            it.copy(remoteSpec = specs, isRemoteLoading = false, remoteError = null)
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isRemoteLoading = false, remoteError = error.message)
                        }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isRemoteLoading = false, remoteError = e.message) }
            }
        }
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val SEVEN_DAYS_MS = 7L * DAY_MS
    }
}
