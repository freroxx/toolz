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

package com.frerox.toolz.data.browser

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TabManager @Inject constructor(
    private val sessionStore: BrowserSessionStore,
) {
    private val _tabs = MutableStateFlow(sessionStore.restore())
    val tabs: StateFlow<List<TabEntry>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(sessionStore.restoreActiveTabId())
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    init {
        if (_activeTabId.value !in _tabs.value.map { it.id }) _activeTabId.value = _tabs.value.lastOrNull()?.id
    }

    fun addTab(url: String, title: String = "New Tab", isPrivate: Boolean = false): TabEntry {
        val newTab = TabEntry(url = url, title = title, isPrivate = isPrivate)
        _tabs.value = _tabs.value + newTab
        _activeTabId.value = newTab.id
        persist()
        return newTab
    }

    fun removeTab(tabId: String) {
        val currentTabs = _tabs.value
        if (currentTabs.size <= 1 && currentTabs.any { it.id == tabId }) {
            // Last tab closed — clear session; caller (WebViewScreen) navigates to search home.
            _tabs.value = emptyList()
            _activeTabId.value = null
            persist()
            return
        }
        
        val newTabs = currentTabs.filter { it.id != tabId }
        _tabs.value = newTabs
        
        if (_activeTabId.value == tabId) {
            _activeTabId.value = newTabs.lastOrNull()?.id
        }
        persist()
    }

    fun switchTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            // Update last accessed
            _tabs.value = _tabs.value.map {
                if (it.id == tabId) it.copy(lastAccessed = System.currentTimeMillis()) else it
            }
            persist()
        }
    }

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingPersist: Job? = null

    fun updateTab(tabId: String, url: String? = null, title: String? = null, faviconUrl: String? = null, previewPath: String? = null, isDesktopMode: Boolean? = null) {
        var changed = false
        _tabs.value = _tabs.value.map {
            if (it.id == tabId) {
                val updated = it.copy(
                    url = url ?: it.url,
                    title = title ?: it.title,
                    faviconUrl = faviconUrl ?: it.faviconUrl,
                    previewPath = previewPath ?: it.previewPath,
                    // Every preview write bumps the version even when the
                    // path string is unchanged, so TabCard's remember key
                    // changes and the fresh bitmap is actually decoded.
                    previewVersion = if (previewPath != null) System.currentTimeMillis() else it.previewVersion,
                    isDesktopMode = isDesktopMode ?: it.isDesktopMode
                )
                if (updated != it) changed = true
                updated
            } else it
        }
        // Title/URL writes fire repeatedly on SPA-heavy pages. No-op writes
        // skip entirely; real changes persist conflated on IO after 300ms
        // instead of re-serializing the whole session on the main thread.
        if (changed) persistDebounced()
    }

    private fun persistDebounced() {
        pendingPersist?.cancel()
        pendingPersist = persistScope.launch {
            delay(300)
            persist()
        }
    }

    fun removeTabs(tabIds: Set<String>) {
        val currentTabs = _tabs.value
        val keptTabs = currentTabs.filter { it.id !in tabIds }
        val newTabs = if (keptTabs.isEmpty()) emptyList() else keptTabs
        _tabs.value = newTabs
        
        if (_activeTabId.value in tabIds || _activeTabId.value !in newTabs.map { it.id }) {
            _activeTabId.value = newTabs.lastOrNull()?.id
        }
        persist()
    }

    fun clearPrivateTabs() = removeTabs(_tabs.value.filter { it.isPrivate }.mapTo(linkedSetOf()) { it.id })

    private fun persist() = sessionStore.save(_tabs.value, _activeTabId.value)
}
