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

package com.frerox.toolz.ui.screens

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.frerox.toolz.data.ai.AiCatalogRepository
import com.frerox.toolz.data.device.DeviceSpecsRepository
import com.frerox.toolz.data.news.NewsRepository
import com.frerox.toolz.data.notepad.NoteDao
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.data.update.UpdateManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class LoadingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val updateManager: UpdateManager,
    private val specsRepository: DeviceSpecsRepository,
    private val newsRepository: NewsRepository,
    private val noteDao: NoteDao,
    private val aiCatalogRepository: AiCatalogRepository,
) : ViewModel() {

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized = _isInitialized.asStateFlow()

    private val _isVisible = MutableStateFlow(true)
    val isVisible = _isVisible.asStateFlow()

    private val _loadingMessage = MutableStateFlow("PREPARING WORKSPACE")
    val loadingMessage = _loadingMessage.asStateFlow()

    // Deterministic progress [0f → 1f] — wired to ExpressiveContainedLoadingIndicator
    private val _loadingProgress = MutableStateFlow(0f)
    val loadingProgress = _loadingProgress.asStateFlow()

    init {
        performInitialization()
    }

    fun skipLoading() {
        viewModelScope.launch {
            // Even on skip, wait for the real notes query so YOUR NOTES never pops in late.
            awaitNotesReady(timeoutMs = 3_000L)
            _loadingProgress.value = 1f
            _isInitialized.value = true
            _isVisible.value = false
        }
    }

    /**
     * Real gate for YOUR NOTES: suspends until Room emits its first list
     * (empty or not). No simulation — this is the actual DB query the
     * dashboard collector will then read from cache, so the notes section
     * is already composed when the loading overlay fades.
     */
    private suspend fun awaitNotesReady(timeoutMs: Long) {
        try {
            withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.IO) { noteDao.getAllNotes().first() }
            }
        } catch (_: Exception) { /* Non-fatal: never hang boot on notes */ }
    }

    private fun performInitialization() {
        viewModelScope.launch {
            val lastLoading = settingsRepository.lastLoadingTime.first()
            val currentTime = System.currentTimeMillis()
            val shouldSkipLoading = currentTime - lastLoading < 5 * 60 * 1000L // 5-minute threshold

            if (shouldSkipLoading) {
                // Fast-path: still await the real notes query (a few ms from
                // Room cache) so the dashboard doesn't pop notes in late.
                awaitNotesReady(timeoutMs = 3_000L)
                // Fire-and-forget news sync so the popup/data is fresh.
                launch { try { newsRepository.syncIfStale() } catch (_: Exception) { } }
                // Keep the live model catalog fresh even on the fast boot path
                // (respects the Advanced → Live model catalog updates toggle).
                launch { try { aiCatalogRepository.refreshLive() } catch (_: Exception) { } }
                _loadingProgress.value = 1f
                _isInitialized.value = true
                delay(100) // Minimal breather for Compose to render before hiding
                _isVisible.value = false
                return@launch
            }

            // ── Stage 1: Environment ready + real notes load ──────────────
            _loadingMessage.value = "PREPARING WORKSPACE"
            _loadingProgress.value = 0.10f

            // Real load, not staged: block progress here until Room emits.
            awaitNotesReady(timeoutMs = 5_000L)

            // ── Stage 2 + 3: Run update check ────
            _loadingMessage.value = "CHECKING FOR UPDATES"
            _loadingProgress.value = 0.30f

            try {
                val lastCheck = settingsRepository.lastUpdateCheck.first()
                if (currentTime - lastCheck > 24 * 60 * 60 * 1000L) {
                    // The manager persists any offer and stamps lastUpdateCheck.
                    updateManager.check(showNotification = false)
                }
            } catch (_: Exception) { /* Non-fatal */ }

            _loadingProgress.value = 0.50f

            // ── Stage 3.2: Toolz News sync (never blocks boot) ────
            _loadingMessage.value = "CHECKING FOR NEWS"
            try {
                withTimeoutOrNull(8_000L) { newsRepository.syncIfStale() }
            } catch (_: Exception) { /* Non-fatal: cached news still works */ }

            // ── Stage 3.3: Live AI model catalog (respects user toggle) ────
            _loadingMessage.value = "SYNCING AI MODELS"
            _loadingProgress.value = 0.65f
            try {
                withTimeoutOrNull(6_000L) { aiCatalogRepository.refreshLive() }
            } catch (_: Exception) { /* Non-fatal: cached/bundled models still work */ }

            // ── Stage 3.5: Prefetch Device Specs & Image ────
            try {
                _loadingMessage.value = "SYNCING DEVICE CATALOG"
                val query = com.frerox.toolz.data.device.DeviceModelQuery.bestQuery(Build.BRAND, Build.MODEL, Build.DEVICE)
                val result = specsRepository.getDeviceSpecs(query)
                result.onSuccess { (response, _) ->
                    if (response.image.isNotBlank()) {
                        val request = ImageRequest.Builder(context)
                            .data(response.image)
                            .httpHeaders(
                                NetworkHeaders.Builder()
                                    .set("Referer", "https://www.gsmarena.com/")
                                    .set("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Mobile Safari/537.36")
                                    .build()
                            )
                            .build()
                        context.imageLoader.enqueue(request)
                    }
                }
            } catch (_: Exception) { /* Non-fatal prefetch */ }

            _loadingProgress.value = 0.90f

            // ── Stage 4: Complete ─────────────────────────────────────────
            _loadingMessage.value = "READY"
            _loadingProgress.value = 1f
            settingsRepository.setLastLoadingTime(System.currentTimeMillis())

            _isInitialized.value = true
            delay(200) // Allow the dashboard to render behind the overlay
            _isVisible.value = false
        }
    }
}