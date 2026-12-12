package com.frerox.toolz.data.browser

import android.os.Bundle
import android.webkit.WebView
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps WebView's opaque navigation state keyed by browser tab. This is
 * intentionally memory-only: process restoration falls back to durable URLs,
 * while normal tab switches retain each tab's back/forward stack.
 */
@Singleton
class BrowserTabStateStore @Inject constructor() {
    // Bounded LRU: unbounded bundles retained a full history stack per tab
    // for the process lifetime (100 tabs = 100 retained stacks).
    private val states = object : LinkedHashMap<String, Bundle>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bundle>?): Boolean =
            size > MAX_RETAINED
    }

    private companion object {
        const val MAX_RETAINED = 5
    }

    fun capture(tabId: String, webView: WebView) {
        states[tabId] = Bundle().also(webView::saveState)
    }

    fun restore(tabId: String, webView: WebView): Boolean {
        val state = states[tabId] ?: return false
        return webView.restoreState(Bundle(state)) != null
    }

    fun remove(tabId: String) { states.remove(tabId) }
    fun removeAll(tabIds: Set<String>) { tabIds.forEach(states::remove) }
    fun clear() { states.clear() }
}
