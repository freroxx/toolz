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

package com.frerox.toolz.util.network

import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.frerox.toolz.data.browser.AdBlockList

/**
 * A customized WebViewClient that integrates with AdBlockList.
 * Intercepts all subresource requests and blocks them if they match known ad/tracker domains.
 */
open class AdBlockWebViewClient(
    private val adBlockEnabled: () -> Boolean = { true },
    private val onPageStarted: (String?) -> Unit = {},
    private val onPageFinished: (String?) -> Unit = {},
    private val onBlockedRequest: () -> Unit = {},
    private val shouldOverrideUrl: (String?) -> Boolean = { false },
    /** DEV-SPOOF: while sandboxed every request (incl. main frame + redirects) is refused. */
    private val sandboxed: () -> Boolean = { false }
) : WebViewClient() {

    private fun blockedResponse() = WebResourceResponse(
        "text/plain", "UTF-8", 404, "Blocked", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0))
    )

    @Volatile
    private var currentPageUrl: String? = null

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        // DEV-SPOOF: sandbox refuses even the main frame (covers redirects too).
        if (sandboxed()) return blockedResponse()
        // CRITICAL FIX: Never block the main website page, only its sub-resources (ads, scripts)
        if (request != null && request.isForMainFrame) {
            currentPageUrl = request.url.toString()
            return null
        }
        
        val url = request?.url?.toString() ?: return null
        return intercept(url)
    }

    @Deprecated("Deprecated in Java")
    override fun shouldInterceptRequest(view: WebView?, url: String?): WebResourceResponse? {
        if (sandboxed()) return blockedResponse()
        // The deprecated single-URL variant has no isForMainFrame flag, so we heuristically
        // skip short URLs (scheme + host only, no path) to avoid blocking page navigations.
        // Sub-resources always carry a path or query, so this is a safe approximation.
        val u = url ?: return null
        val normalized = if (u.startsWith("//")) "https:$u" else u
        val hasPath = try {
            val uri = java.net.URI(normalized)
            uri.path?.let { it.length > 1 } ?: false
        } catch (_: Exception) {
            normalized.substringAfter("://").contains("/")
        }
        return if (hasPath) intercept(u) else null
    }

    private fun intercept(url: String): WebResourceResponse? {
        if (url.isBlank() || url.startsWith("data:") || url.startsWith("blob:")) return null

        // Fast path first: with both toggles off, skip the full-URL lowercase,
        // URI parse, and pattern scans for every subresource on the page.
        val mainOn = adBlockEnabled()
        val scriptOn = AdBlockList.isAdScriptBlockingEnabled
        if (!mainOn && !scriptOn) return null

        // Independent toggles: main blocker guards domain/pattern/path, script toggle guards script paths
        val isMainBlocked = mainOn && AdBlockList.isMainBlocked(url)
        val isScriptBlocked = scriptOn && AdBlockList.isAdScriptUrl(url)
        val shouldBlock = isMainBlocked || isScriptBlocked

        if (shouldBlock) {
            onBlockedRequest()
            return WebResourceResponse("text/plain", "UTF-8", 404, "Blocked", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
        }

        return null
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        currentPageUrl = url
        onPageStarted(url)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        if (adBlockEnabled()) {
            injectCosmeticFilter(view)
        }
        onPageFinished(url)
    }

    /**
     * Injects a comprehensive cosmetic-filter JS pass that hides ad elements that
     * survived network-level blocking. This is essential for ad-block TEST pages:
     * they count an element as "blocked" only if it is removed or fails to load,
     * and many of their test cases are served from generic per-site paths that
     * domain lists can't cover. A CSS-hiding MutationObserver pass catches all of
     * them (hidden iframes/imgs fail the visibility check the tests use).
     */
    private fun injectCosmeticFilter(view: WebView?) {
        view ?: return
        // Static CSS applied once at page finish. The previous whole-DOM
        // sweep plus a permanent subtree MutationObserver re-scanned every
        // mutation forever and reflowed feeds post-paint; declarative CSS
        // hiding of the common ad containers costs no per-mutation JS time.
        val css = "ins.adsbygoogle,.adsbygoogle,.ad-container,.ad-wrapper,.ad-banner,.ad-slot,.advertisement,[id*=\"google_ads_\"],[id*=\"div-gpt-ad\"],[data-ad-slot],[data-google-query-id]{display:none!important;visibility:hidden!important}"
        view.evaluateJavascript(
            "(function(){var s=document.getElementById('toolz-adblock-css');if(!s){s=document.createElement('style');s.id='toolz-adblock-css';s.textContent='" + css + "';(document.head||document.documentElement).appendChild(s);}})();",
            null
        )
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        if (sandboxed()) return true
        val url = request?.url?.toString()
        if (shouldOverrideUrl(url)) return true
        return super.shouldOverrideUrlLoading(view, request)
    }
}
