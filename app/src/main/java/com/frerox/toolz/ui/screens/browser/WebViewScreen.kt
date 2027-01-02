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

package com.frerox.toolz.ui.screens.browser

import com.frerox.toolz.data.browser.autofill.AutofillJsBridge
import com.frerox.toolz.data.browser.TabEntry
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.ViewGroup
import android.view.View
import android.webkit.*
import android.net.http.SslError
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import com.frerox.toolz.data.browser.AdBlockList
import com.frerox.toolz.data.browser.BrowserAddressResolver
import com.frerox.toolz.data.browser.BrowserReaderArticle
import com.frerox.toolz.data.browser.BrowserReaderExtractor
import com.frerox.toolz.data.browser.BrowserSitePermission
import com.frerox.toolz.data.password.PasswordEntity
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.screens.browser.components.AutofillBottomSheet
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.ui.screens.browser.components.AutofillSuccessOverlay
import com.frerox.toolz.ui.screens.developer.components.rememberSandboxActive
import com.frerox.toolz.ui.screens.browser.components.DownloadsSheet
import com.frerox.toolz.ui.screens.browser.components.ManualPasswordBottomSheet
import com.frerox.toolz.ui.screens.browser.components.ReaderViewSheet
import com.frerox.toolz.ui.screens.browser.components.BrowserStartPage
import com.frerox.toolz.ui.screens.search.components.PrivacyFaviconImage
import com.frerox.toolz.ui.screens.search.components.SearchPill
import com.frerox.toolz.ui.screens.search.components.safeHostFromUrl
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.util.network.AdBlockWebViewClient
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File

// ══════════════════════════════════════════════════════════
//  WebViewScreen
// ══════════════════════════════════════════════════════════

/** UA applied when the per-tab desktop-site toggle is on. */
private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WebViewScreen(
    url: String,
    onBack: () -> Unit,
    onManageTabs: () -> Unit,
    onNavigateToPdf: (String, String) -> Unit = { _, _ -> },
    onNavigateToMusic: (Int) -> Unit = { _ -> },
    onNavigateToSearch: (String) -> Unit = { _ -> onBack() },
    viewModel: WebViewViewModel = hiltViewModel(),
) {
    val activity    = LocalContext.current as AppCompatActivity
    val context     = LocalContext.current
    val scope       = rememberCoroutineScope()
    val haptic      = rememberToolzHapticFeedback()

    // WebView state
    var webView: WebView? by remember { mutableStateOf(null) }
    var defaultUserAgent by remember { mutableStateOf<String?>(null) }
    var lastAppliedDesktopMode by remember { mutableStateOf<Boolean?>(null) }
    var renderedUaTarget by remember { mutableStateOf("") }
    var progress     by remember { mutableFloatStateOf(0f) }
    var isLoading    by remember { mutableStateOf(true) }
    var currentUrl   by remember(url) { mutableStateOf(url) }
    var renderedTabId by remember { mutableStateOf<String?>(null) }
    // tabId+url -> last preview capture ms, throttles page-finished captures.
    val lastPreviewCaptureAt = remember { mutableMapOf<String, Long>() }
    var pageTitle    by remember { mutableStateOf("") }
    var canGoBack    by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var blockedRequests by remember { mutableIntStateOf(0) }
    // Main-frame load failure (offline, DNS, refused): drives the error card
    // with retry. Null while a page is loading or loaded fine.
    var pageError    by remember { mutableStateOf<String?>(null) }
    var pageErrorUrl by remember { mutableStateOf<String?>(null) }
    var pageErrorCode by remember { mutableIntStateOf(0) }
    // Certificate problems never auto-proceed: the handler is parked here
    // until the user explicitly chooses Proceed or Go back in the dialog.
    var pendingSslError   by remember { mutableStateOf<SslError?>(null) }
    var pendingSslHandler by remember { mutableStateOf<SslErrorHandler?>(null) }
    var findMatchText     by remember { mutableStateOf("") }
    var networkSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }

    // DEV-SPOOF: the SEARCH sandbox is BLOCK_ALL. While it is on, no
    // navigation loads: tab switches, popup targets, and the initial URL
    // all route through loadDestination, which refuses to touch the network.
    val searchSandboxActive = rememberSandboxActive(DevToolId.SEARCH)
    // Factory-captured callbacks (WebChromeClient, download listener, popup
    // client) freeze the value from first composition; rememberUpdatedState
    // always reads the latest sandbox state even for late toggles.
    val currentSearchSandboxActive by rememberUpdatedState(searchSandboxActive)
    fun loadDestination(destination: String) {
        if (!currentSearchSandboxActive) webView?.loadUrl(destination)
    }

    // UI state
    var showFindInPage by remember { mutableStateOf(false) }
    var findQuery      by remember { mutableStateOf("") }
    var isDockVisible  by remember { mutableStateOf(true) }
    var editingOmnibox by remember { mutableStateOf(false) }
    // Plain arrays mutated from WebView callbacks: no snapshot writes, no
    // recomposition churn during scroll/touch handling.
    val scrollAccum = remember { floatArrayOf(0f, 0f) }
    val pullStart = remember { floatArrayOf(-1f) }
    val blockedAtomic = remember { java.util.concurrent.atomic.AtomicInteger(0) }
    var omniboxValue by remember { mutableStateOf(TextFieldValue("")) }
    val omniboxFocusRequester = remember { FocusRequester() }
    val findFocusRequester = remember { FocusRequester() }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var optionsScrollToSite by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showPasswordsSheet by remember { mutableStateOf(false) }
    var readerArticle by remember { mutableStateOf<BrowserReaderArticle?>(null) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var pendingFileSelection by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingWebPermission by remember { mutableStateOf<PermissionRequest?>(null) }
    var pendingWebPermissionOrigin by remember { mutableStateOf<String?>(null) }
    var fullscreenContent by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var permVersion by remember { mutableIntStateOf(0) }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingFileSelection?.onReceiveValue(uris.toTypedArray())
        pendingFileSelection = null
    }
    var pendingGeolocationOrigin by remember { mutableStateOf<String?>(null) }
    var pendingGeolocationCallback by remember { mutableStateOf<android.webkit.GeolocationPermissions.Callback?>(null) }

    val webPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val request = pendingWebPermission
        if (request != null) {
            val approved = request.resources.filter { resource ->
                when (resource) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> grants[Manifest.permission.CAMERA] == true
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> grants[Manifest.permission.RECORD_AUDIO] == true
                    else -> false
                }
            }.toTypedArray()
            if (approved.isNotEmpty()) request.grant(approved) else request.deny()
            // Persist per-type decisions
            val origin = pendingWebPermissionOrigin.orEmpty()
            request.resources.forEach { res ->
                val type = when (res) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE
                    else -> null
                }
                if (type != null) {
                    val granted = when (type) {
                        com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA -> grants[Manifest.permission.CAMERA] == true
                        com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE -> grants[Manifest.permission.RECORD_AUDIO] == true
                        else -> false
                    }
                    viewModel.setSitePermission(origin, type, if (granted) BrowserSitePermission.ALLOW else BrowserSitePermission.DENY)
                }
            }
            if (approved.isEmpty()) {
                // If none approved, keep as DENY for asked types
                request.resources.forEach { res ->
                    val type = when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE
                        else -> null
                    }
                    if (type != null) viewModel.setSitePermission(origin, type, BrowserSitePermission.DENY)
                }
            }
            permVersion++
        }
        pendingWebPermission = null
        pendingWebPermissionOrigin = null
    }

    val geolocationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val origin = pendingGeolocationOrigin
        val callback = pendingGeolocationCallback
        if (origin != null && callback != null) {
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            callback.invoke(origin, granted, false)
            viewModel.setSitePermission(origin, com.frerox.toolz.data.browser.BrowserPermissionType.GEOLOCATION, if (granted) BrowserSitePermission.ALLOW else BrowserSitePermission.DENY)
            permVersion++
        }
        pendingGeolocationOrigin = null
        pendingGeolocationCallback = null
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val origin = pendingGeolocationOrigin // reuse for notification? Actually separate
        if (origin != null) {
            viewModel.setSitePermission(origin, com.frerox.toolz.data.browser.BrowserPermissionType.NOTIFICATION, if (granted) BrowserSitePermission.ALLOW else BrowserSitePermission.DENY)
            permVersion++
        }
        pendingGeolocationOrigin = null
    }

    var isRefreshing by remember { mutableStateOf(false) }

    // ViewModel state
    val isBookmarked   by viewModel.isBookmarked.collectAsState()
    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState(initial = true)
    val adScriptEnabled by viewModel.adScriptEnabled.collectAsState(initial = false)
    val floatingToolbarVisible by viewModel.floatingToolbarVisible.collectAsState(initial = true)
    val tabs           by viewModel.tabs.collectAsState(initial = emptyList())
    val activeTabId    by viewModel.activeTabId.collectAsState(initial = null)
    val activeTab = tabs.find { it.id == activeTabId }
    val isDesktopMode = activeTab?.isDesktopMode ?: false
    val downloads by viewModel.downloads.collectAsState()
    val browserHistory by viewModel.browserHistory.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState(initial = emptyList())
    val readingList by viewModel.readingList.collectAsState()
    val autofillSuggestions by viewModel.autofillSuggestions.collectAsState()
    val autofillSuccess by viewModel.autofillSuccess.collectAsState()
    val isSavedForLater by viewModel.isSavedForLater.collectAsState()
    
    val currentAdBlockEnabled by rememberUpdatedState(adBlockEnabled)
    val currentAdScriptEnabled by rememberUpdatedState(adScriptEnabled)
    val currentTabIsPrivate by rememberUpdatedState(activeTab?.isPrivate == true)
    val currentActiveTabId by rememberUpdatedState(activeTabId)


    val keyboardController = LocalSoftwareKeyboardController.current

    fun cancelOmniboxEdit() {
        editingOmnibox = false
        keyboardController?.hide()
        omniboxValue = TextFieldValue("")
    }

    fun openOmniboxEdit() {
        val initial = if (currentUrl == "about:blank") "" else currentUrl
        omniboxValue = TextFieldValue(initial, selection = TextRange(0, initial.length))
        editingOmnibox = true
    }

    fun loadOmniboxTarget(target: String) {
        editingOmnibox = false
        keyboardController?.hide()
        omniboxValue = TextFieldValue("")
        viewModel.navigateActiveTab(target)
        currentUrl = target
        pageError = null
        pageErrorUrl = null
        loadDestination(target)
    }

    fun commitOmniboxEdit() {
        val q = omniboxValue.text.trim()
        if (q.isEmpty()) {
            cancelOmniboxEdit()
            return
        }
        viewModel.resolveAddress(q) { target -> loadOmniboxTarget(target) }
    }

    fun selectOmniboxSuggestion(suggestion: OmniboxSuggestion) {
        viewModel.resolveAddress(suggestion.url) { target -> loadOmniboxTarget(target) }
    }

    val sharePage: () -> Unit = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, currentUrl)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
    val copyPageUrl: () -> Unit = {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("URL", currentUrl))
    }
    val openPageExternal: () -> Unit = {
        if (!searchSandboxActive) runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
        }
    }
    val openReader: () -> Unit = {
        webView?.evaluateJavascript(BrowserReaderExtractor.script) { raw ->
            readerArticle = BrowserReaderExtractor.parseJavascriptResult(raw)
        }
    }
    val activeDownloadFraction: Float = downloads.firstOrNull {
        it.status == android.app.DownloadManager.STATUS_RUNNING ||
            it.status == android.app.DownloadManager.STATUS_PENDING
    }?.progress ?: -1f

    LaunchedEffect(editingOmnibox) {
        if (editingOmnibox) {
            delay(80)
            runCatching { omniboxFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }
    LaunchedEffect(showFindInPage) {
        if (showFindInPage) {
            delay(60)
            runCatching { findFocusRequester.requestFocus() }
        }
    }

    // Suggestions: local matches first (up to 4), network fills the rest.
    val omniboxQueryText = omniboxValue.text.trim()
    LaunchedEffect(omniboxQueryText, editingOmnibox) {
        val q = omniboxQueryText
        if (!editingOmnibox || q.length < 2 || BrowserAddressResolver.isAddress(q)) {
            networkSuggestions = emptyList()
        } else {
            delay(300)
            networkSuggestions = runCatching { viewModel.fetchSuggestions(q) }.getOrDefault(emptyList())
        }
    }
    val omniboxSuggestions = remember(omniboxQueryText, bookmarks, browserHistory, networkSuggestions) {
        val needle = omniboxQueryText.lowercase()
        val locals = buildList {
            bookmarks.forEach { bookmark ->
                if (needle.isBlank() || bookmark.title.contains(needle, true) || bookmark.url.contains(needle, true)) {
                    add(OmniboxSuggestion(bookmark.title, bookmark.url, Icons.Rounded.Bookmark, "Saved site"))
                }
            }
            browserHistory.forEach { visit ->
                if (needle.isBlank() || visit.title.contains(needle, true) || visit.url.contains(needle, true)) {
                    add(OmniboxSuggestion(visit.title, visit.url, Icons.Rounded.History, "Recent"))
                }
            }
        }.distinctBy { it.url }.take(4)
        val network = networkSuggestions
            .filter { !it.equals(omniboxQueryText, ignoreCase = true) }
            .distinct()
            .take((5 - locals.size).coerceAtLeast(0))
            .map { OmniboxSuggestion(it, it, Icons.Rounded.Search, "Suggestion") }
        locals + network
    }
    val omniboxFirstRowLabel = when {
        omniboxQueryText.isBlank() -> "Search the web or enter an address"
        BrowserAddressResolver.isAddress(omniboxQueryText) ->
            "Go to ${BrowserAddressResolver.displayHost(omniboxQueryText)}"
        else -> "Search \"${omniboxQueryText}\""
    }

    LaunchedEffect(url) {
        currentUrl = url
        viewModel.ensureTabExists(url)
    }

    // Back closes the innermost chrome first (fullscreen, find, search
    // overlay, sheets), then walks web history, then leaves the browser.
    BackHandler {
        when {
            showOptionsSheet -> showOptionsSheet = false
            fullscreenContent != null -> {
                fullscreenCallback?.onCustomViewHidden()
                fullscreenContent = null
                fullscreenCallback = null
            }
            showFindInPage -> {
                showFindInPage = false
                webView?.clearMatches()
                findQuery = ""
            }
            editingOmnibox -> cancelOmniboxEdit()
            showDownloadsSheet -> showDownloadsSheet = false
            showPasswordsSheet -> {
                showPasswordsSheet = false
                viewModel.clearManualPasswords()
            }
            readerArticle != null -> readerArticle = null
            pendingSslError != null -> {
                pendingSslHandler?.cancel()
                pendingSslError = null
                pendingSslHandler = null
            }
            !currentSearchSandboxActive && webView?.canGoBack() == true -> webView?.goBack()
            else -> onBack()
        }
    }

    // WebView lifecycle: pause timers/media with the screen, destroy on exit.
    // Without this the page kept running (and holding memory) after leaving.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, webView) {
        val wv = webView
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    // Capture history state as we leave (not per page finish).
                    val captureId = currentActiveTabId
                    if (captureId != null && wv != null && !currentSearchSandboxActive) {
                        viewModel.captureTabState(captureId, wv)
                    }
                    wv?.onPause()
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> wv?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            wv?.stopLoading()
            wv?.destroy()
            if (webView === wv) webView = null
        }
    }

    // Liquid glass over the live page: the dock samples this backdrop layer.
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val webBackdrop: GlassScope? = LocalLiquidGlassBackdrop.current
    val isDarkUi = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Small, rect-clipped, downscaled preview of the WebView surface itself
    // (the old code PixelCopied the whole window at full width per load and
    // could save another tab's pixels under the wrong id). The reliable
    // capture point is onPageFinished while the page is visible; the
    // switch-away capture runs before the load below replaces the content.
    fun captureTabPreview(
        wv: WebView,
        tabId: String,
        isPrivateTab: Boolean,
        allowWindowCopy: Boolean = true,
        onDone: (() -> Unit)? = null,
    ) {
        val doneOnce = java.util.concurrent.atomic.AtomicBoolean(false)
        fun finish() {
            if (onDone != null && doneOnce.compareAndSet(false, true)) onDone.invoke()
        }
        if (isPrivateTab) { finish(); return }
        val w = wv.width
        val h = wv.height
        if (w < 1 || h < 1) { finish(); return }
        // Crop the bottom strip so the floating pill does not appear in the thumbnail.
        val cropH = (h - (76f * wv.resources.displayMetrics.density).toInt()).coerceIn(h / 2, h)
        val thumbW = 360
        val thumbH = (360f * cropH / w).toInt().coerceAtLeast(1)
        fun saveScaled(source: Bitmap) {
            val scaled = Bitmap.createScaledBitmap(source, thumbW, thumbH, true)
            if (scaled !== source) source.recycle()
            viewModel.saveTabPreview(tabId, scaled)
        }
        // A capture is only useful if it contains the page. Sample a dense
        // grid: a flat single-colour result must not overwrite a good
        // preview, and sparse dark pages must not read as flat when the
        // sample points miss their text/thumbnails.
        fun looksBlank(bmp: Bitmap): Boolean {
            if (bmp.width < 4 || bmp.height < 4) return true
            val seen = HashSet<Int>()
            val stepX = (bmp.width / 10).coerceAtLeast(1)
            val stepY = (bmp.height / 10).coerceAtLeast(1)
            var x = 0
            while (x < bmp.width) {
                var y = 0
                while (y < bmp.height) {
                    seen += bmp.getPixel(x, y)
                    if (seen.size > 1) return false
                    y += stepY
                }
                x += stepX
            }
            return seen.size <= 1
        }
        fun softwareDrawNow(): Boolean = try {
            wv.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
            val bmp = Bitmap.createBitmap(w, cropH, Bitmap.Config.ARGB_8888)
            wv.draw(android.graphics.Canvas(bmp))
            wv.setLayerType(android.view.View.LAYER_TYPE_NONE, null)
            if (looksBlank(bmp)) { bmp.recycle(); false } else { saveScaled(bmp); true }
        } catch (_: Exception) {
            runCatching { wv.setLayerType(android.view.View.LAYER_TYPE_NONE, null) }
            false
        }
        // Deferred one frame: toggling to a software layer and drawing in the
        // same stack captures the not-yet-re-rendered (blank) layer.
        fun softwareDrawDeferred() {
            wv.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
            wv.invalidate()
            wv.post {
                val bmp = try {
                    Bitmap.createBitmap(w, cropH, Bitmap.Config.ARGB_8888)
                        .also { wv.draw(android.graphics.Canvas(it)) }
                } catch (_: Exception) { null }
                runCatching { wv.setLayerType(android.view.View.LAYER_TYPE_NONE, null) }
                if (bmp == null || looksBlank(bmp)) bmp?.recycle() else saveScaled(bmp)
                finish()
            }
        }
        // Switch-away capture must stay synchronous (the load below replaces
        // the content next frame) and must not PixelCopy: by callback time
        // the tabs grid covers this rect and would capture itself.
        if (!allowWindowCopy) { softwareDrawNow(); finish(); return }
        // Window PixelCopy first while the page is visible: it reads the
        // composited frame, unlike View.draw on a hardware-accelerated
        // WebView. The AndroidView context is a themed wrapper, so unwrap
        // to the Activity before taking its window (a direct cast silently
        // failed here and previews were never saved). The rect overload
        // needs API 28+; older devices use the software draw only.
        var activityCtx: android.content.Context? = wv.context
        while (activityCtx is android.content.ContextWrapper && activityCtx !is android.app.Activity) {
            activityCtx = activityCtx.baseContext
        }
        val window = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            (activityCtx as? android.app.Activity)?.window
        } else null
        if (window == null) { softwareDrawDeferred(); return }
        val loc = IntArray(2)
        wv.getLocationInWindow(loc)
        val full = Bitmap.createBitmap(w, cropH, Bitmap.Config.ARGB_8888)
        try {
            val srcRect = android.graphics.Rect(loc[0], loc[1], loc[0] + w, loc[1] + cropH)
            android.view.PixelCopy.request(
                window, srcRect, full,
                { result ->
                    if (result == android.view.PixelCopy.SUCCESS && !looksBlank(full)) {
                        saveScaled(full); finish()
                    } else { full.recycle(); softwareDrawDeferred() }
                },
                android.os.Handler(android.os.Looper.getMainLooper()),
            )
        } catch (_: Throwable) { full.recycle(); softwareDrawDeferred() }
    }

    // Single owner for per-tab WebView setup: UA, cache mode, restore-or-load.
    // The AndroidView update block is side-effect free; it used to race this
    // effect and double-load the old page on every tab switch.
    var prevDesktopMode by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(activeTabId, webView) {
        activeTab?.let { tab ->
            // Bail before marking the tab rendered so the load below still
            // fires once the WebView attaches (factory-load removed as it
            // raced the sandbox state read on first composition).
            val attachedWebView = webView ?: return@let
            val oldTabId = renderedTabId
            if (!currentSearchSandboxActive && oldTabId != null && oldTabId != tab.id) {
                viewModel.captureTabState(oldTabId, attachedWebView)
                captureTabPreview(
                    attachedWebView, oldTabId,
                    tabs.find { it.id == oldTabId }?.isPrivate == true,
                    allowWindowCopy = false,
                )
            }
            renderedTabId = tab.id
            prevDesktopMode = tab.isDesktopMode
            // Apply the tab's desktop-mode UA BEFORE any load/restore so the new tab's
            // first request is never issued with the previous tab's user agent.
            val defaultUa = defaultUserAgent ?: android.webkit.WebSettings.getDefaultUserAgent(attachedWebView.context)
            attachedWebView.settings.userAgentString = if (tab.isDesktopMode) DESKTOP_USER_AGENT else defaultUa
            attachedWebView.settings.cacheMode = if (tab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            pageError = null
            pageErrorUrl = null
            // restoreState reloads the saved page — never while sandboxed.
            val restored = if (currentSearchSandboxActive) false
                else viewModel.restoreTabState(tab.id, attachedWebView)
            if (restored) {
                currentUrl = attachedWebView.url ?: tab.url
                pageTitle = attachedWebView.title.orEmpty()
                // Restored tabs fire no onPageFinished, so schedule the same
                // visible-page capture the load path gets from its callback.
                if (!tab.isPrivate && !currentSearchSandboxActive) {
                    attachedWebView.postDelayed({
                        captureTabPreview(attachedWebView, tab.id, false)
                    }, 350L)
                }
            } else if (oldTabId != tab.id) {
                // Load unconditionally on an actual tab switch: a URL equality check
                // silently skipped loading when two tabs shared the same URL (e.g. the
                // new-tab page), leaving the previous tab's content on screen.
                loadDestination(tab.url)
            }
        }
    }

    // Desktop-mode toggle: apply the UA and reload exactly once per toggle.
    // (Viewport stays wide+overview from the factory; no meta-viewport JS or
    // zoomOut() hack, which popped layout 900ms after load.)
    LaunchedEffect(activeTab?.isDesktopMode, webView) {
        val wv = webView ?: return@LaunchedEffect
        val mode = activeTab?.isDesktopMode ?: return@LaunchedEffect
        val prev = prevDesktopMode
        if (prev != null && prev != mode) {
            val defaultUa = defaultUserAgent ?: android.webkit.WebSettings.getDefaultUserAgent(wv.context)
            wv.settings.userAgentString = if (mode) DESKTOP_USER_AGENT else defaultUa
            if (!currentSearchSandboxActive) wv.reload()
        }
        prevDesktopMode = mode
    }

    // Late toggle: stop any in-flight load and blank the real page so its
    // content/JS cannot keep running behind the sandbox banner.
    LaunchedEffect(searchSandboxActive) {
        if (searchSandboxActive) {
            webView?.stopLoading()
            webView?.loadUrl("about:blank")
            isLoading = false
        }
    }

    LaunchedEffect(currentUrl) {
        viewModel.checkBookmark(currentUrl)
        viewModel.checkReadingList(currentUrl)
    }

    // Dynamic Desktop Mode toggle handler
    // Desktop mode is handled in AndroidView update block to avoid double-reload race

    // ── Root layout ───────────────────────────────────────────────────────────
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.key == Key.Escape -> when {
                        showOptionsSheet -> { showOptionsSheet = false; true }
                        showFindInPage -> {
                            showFindInPage = false
                            webView?.clearMatches()
                            findQuery = ""
                            true
                        }
                        editingOmnibox -> { cancelOmniboxEdit(); true }
                        else -> false
                    }
                    event.isCtrlPressed && event.key == Key.L -> { openOmniboxEdit(); true }
                    event.isCtrlPressed && event.key == Key.F -> { showFindInPage = true; true }
                    event.isCtrlPressed && event.key == Key.T -> {
                        viewModel.addTab("about:blank"); true
                    }
                    event.isCtrlPressed && event.key == Key.W -> {
                        activeTabId?.let { viewModel.closeTab(it) }; true
                    }
                    event.isCtrlPressed && event.key == Key.Tab -> {
                        val idx = tabs.indexOfFirst { it.id == activeTabId }
                        if (tabs.size > 1 && idx >= 0) {
                            val delta = if (event.isShiftPressed) -1 else 1
                            val next = ((idx + delta) % tabs.size + tabs.size) % tabs.size
                            viewModel.switchTab(tabs[next].id)
                        }
                        true
                    }
                    event.isCtrlPressed && event.key == Key.R -> {
                        if (!searchSandboxActive) webView?.reload()
                        true
                    }
                    event.isAltPressed && event.key == Key.DirectionLeft -> {
                        webView?.goBack(); true
                    }
                    event.isAltPressed && event.key == Key.DirectionRight -> {
                        webView?.goForward(); true
                    }
                    else -> false
                }
            }
    ) {
        val expanded = maxWidth >= 600.dp

        Column(modifier = Modifier.fillMaxSize()) {

            if (expanded) {
                ExpandedTopChrome(
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    isBookmarked = isBookmarked,
                    isLoading = isLoading,
                    pageProgress = progress,
                    downloadFraction = activeDownloadFraction,
                    title = pageTitle,
                    currentUrl = currentUrl,
                    isPrivate = activeTab?.isPrivate == true,
                    blockedCount = blockedRequests,
                    editing = editingOmnibox,
                    query = omniboxValue,
                    onQueryChange = { omniboxValue = it },
                    omniboxFocusRequester = omniboxFocusRequester,
                    onCommit = { commitOmniboxEdit() },
                    onCancelEditing = { cancelOmniboxEdit() },
                    onOpenEditing = { openOmniboxEdit() },
                    onSiteControls = { optionsScrollToSite = true; showOptionsSheet = true },
                    onBack = { if (canGoBack && !searchSandboxActive) webView?.goBack() else onBack() },
                    onForward = { if (!searchSandboxActive) webView?.goForward() },
                    onReloadOrStop = {
                        if (isLoading) webView?.stopLoading()
                        else if (!searchSandboxActive) webView?.reload()
                    },
                    onBookmarkToggle = { haptic.longClick(); viewModel.toggleBookmark(pageTitle, currentUrl) },
                    onShare = sharePage,
                    onMenu = { optionsScrollToSite = false; showOptionsSheet = true },
                    modifier = Modifier.statusBarsPadding(),
                )
                ExpandedTabStrip(
                    tabs = tabs,
                    activeTabId = activeTabId,
                    onSwitchTab = { id -> viewModel.switchTab(id) },
                    onCloseTab = { id -> viewModel.closeTab(id) },
                    onNewTab = { viewModel.addTab("about:blank") },
                )
            }

            // Collapsed layout has no top chrome: pad the page box by the
            // status bar inset so web content never renders under it.
            // Expanded mode already pads its top chrome (no double pad).
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .then(if (!expanded) Modifier.statusBarsPadding() else Modifier)
            ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                    factory  = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            settings.apply {
                                javaScriptEnabled      = true
                                domStorageEnabled       = true
                                loadWithOverviewMode    = true
                                useWideViewPort         = true
                                // Desktop pages must load fully zoomed out (entire site width
                                // visible, like every browser). scale 0 = auto overview fit.
                                @Suppress("DEPRECATION")
                                setInitialScale(0)
                                builtInZoomControls     = true
                                displayZoomControls     = false
                                setSupportZoom(true)
                                cacheMode               = WebSettings.LOAD_DEFAULT
                                // A browser should never silently downgrade an HTTPS page by
                                // allowing insecure subresources.
                                mixedContentMode        = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                allowContentAccess      = true
                                allowFileAccess         = false
                                databaseEnabled         = true
                                setGeolocationEnabled(true)
                                // Convert target=_blank/pop-up navigation into Toolz tabs.
                                setSupportMultipleWindows(true)
                                javaScriptCanOpenWindowsAutomatically = false
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                    safeBrowsingEnabled = true
                                }
                            }

                            // Direction-based chrome hide. No timers and no
                            // coroutines in the scroll path: accumulate deltas,
                            // hide after >48dp net downward travel, show on
                            // >16dp up travel, at the top, or while editing/finding.
                            val densityPx = ctx.resources.displayMetrics.density
                            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                                val dy = scrollY - oldScrollY
                                if (scrollY == 0) {
                                    scrollAccum[0] = 0f
                                    scrollAccum[1] = 0f
                                    isDockVisible = true
                                    return@setOnScrollChangeListener
                                }
                                if (dy > 0) {
                                    scrollAccum[0] += dy
                                    scrollAccum[1] = 0f
                                    if (scrollAccum[0] > 48 * densityPx && !showFindInPage && !editingOmnibox) {
                                        isDockVisible = false
                                    }
                                } else if (dy < 0) {
                                    scrollAccum[1] += -dy
                                    scrollAccum[0] = 0f
                                    if (scrollAccum[1] > 16 * densityPx) isDockVisible = true
                                }
                            }
                            // Pull-to-reload: downward drag starting at scrollY==0
                            // past threshold reloads. Never consumes touches.
                            setOnTouchListener { v, event ->
                                when (event.actionMasked) {
                                    android.view.MotionEvent.ACTION_DOWN -> {
                                        pullStart[0] = if (!v.canScrollVertically(-1)) event.y else -1f
                                    }
                                    android.view.MotionEvent.ACTION_MOVE -> {
                                        if (pullStart[0] >= 0f && event.y - pullStart[0] > 160 * densityPx) {
                                            pullStart[0] = -1f
                                            if (!currentSearchSandboxActive) {
                                                isRefreshing = true
                                                v.post { webView?.reload() }
                                            }
                                        }
                                    }
                                    android.view.MotionEvent.ACTION_UP,
                                    android.view.MotionEvent.ACTION_CANCEL -> pullStart[0] = -1f
                                }
                                false
                            }

                            // No forced darkening: pages keep their own
                            // color-scheme. Algorithmic darkening washed out
                            // media and double-darkened dark-aware sites.
                            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                                findMatchText = if (numberOfMatches == 0) "" else "${activeMatchOrdinal + 1}/$numberOfMatches"
                            }
                            // Autofill JS bridge — enables MutationObserver callback for dynamic SPA forms.
                            // Origin guard: only the current main-frame page may
                            // trigger credential lookups, never a subframe or a
                            // stale page after navigation moved on.
                            addJavascriptInterface(object {
                                @android.webkit.JavascriptInterface
                                fun onAuthFieldsDetected() {
                                    val pageUrl = this@apply.url?.toString().orEmpty()
                                    if (pageUrl.isBlank() || pageUrl == "about:blank") return
                                    scope.launch { viewModel.findAutofillSuggestions(pageUrl, force = true) }
                                }
                            }, "AndroidAutofill")

                            setDownloadListener { d_url, userAgent, contentDisposition, mimetype, _ ->
                                if (currentSearchSandboxActive) {
                                    android.util.Log.w("DevSpoof", "Blocked WebView download (search sandbox)")
                                } else {
                                    viewModel.startDownload(d_url, userAgent, contentDisposition, mimetype, currentTabIsPrivate)
                                    showDownloadsSheet = true
                                }
                            }

                            webViewClient = object : AdBlockWebViewClient(
                                adBlockEnabled = { currentAdBlockEnabled },
                                sandboxed = { currentSearchSandboxActive },
                                onPageStarted = { u ->
                                    isLoading = true
                                    progress = 0f
                                    pageError = null
                                    pageErrorUrl = null
                                    blockedRequests = 0
                                    blockedAtomic.set(0)
                                    u?.let { currentUrl = it; viewModel.updateTab(url = it) }
                                },
                                onBlockedRequest = { blockedAtomic.incrementAndGet(); Unit },
                                onPageFinished = { u ->
                                    isLoading    = false
                                    isRefreshing = false
                                    blockedRequests = blockedAtomic.get()
                                    if (u != null && (pageErrorUrl == null || pageErrorUrl == u)) {
                                        pageError = null
                                        pageErrorUrl = null
                                    }
                                    canGoBack    = canGoBack()
                                    canGoForward = canGoForward()
                                    title?.let { t ->
                                        pageTitle = t
                                        viewModel.updateTab(title = t)
                                    }
                                    u?.let { viewModel.recordPageVisit(it, pageTitle) }
                                    // Keep the tab preview fresh while the page is
                                    // VISIBLE (throttled per tab+url). This is the
                                    // reliable capture point: switch-away and
                                    // tabs-open captures race navigation/destruction.
                                    if (u != null && u.startsWith("http") && !currentTabIsPrivate && !currentSearchSandboxActive) {
                                        val captureTabId = renderedTabId ?: currentActiveTabId
                                        if (captureTabId != null) {
                                            val key = captureTabId + "|" + u
                                            val now = System.currentTimeMillis()
                                            val last = lastPreviewCaptureAt[key] ?: 0L
                                            if (now - last > 4_000L) {
                                                lastPreviewCaptureAt[key] = now
                                                postDelayed({
                                                    captureTabPreview(this@apply, captureTabId, currentTabIsPrivate)
                                                }, 350L)
                                            }
                                        }
                                    }
                                    // Cheap autofill probe: one selector query, visibility
                                    // via offsetParent (no getComputedStyle recalc), and no
                                    // permanent MutationObserver competing with page JS.
                                    u?.let { finishedUrl ->
                                        scope.launch {
                                            delay(700)
                                            evaluateJavascript(
                                                "(function(){var i=document.querySelector('input[type=password],input[autocomplete*=password]');return !!(i&&i.offsetParent!==null&&!i.disabled);})();"
                                            ) { result ->
                                                if (result == "true") {
                                                    viewModel.findAutofillSuggestions(finishedUrl, force = true)
                                                }
                                            }
                                        }
                                    }
                                },
                                shouldOverrideUrl = { reqUrl ->
                                    if (reqUrl != null) {
                                        when {
                                            reqUrl.startsWith("tel:") ||
                                                    reqUrl.startsWith("mailto:") ||
                                                    reqUrl.startsWith("sms:") ||
                                                    reqUrl.startsWith("smsto:") ||
                                                    reqUrl.startsWith("market:") ||
                                                    reqUrl.startsWith("geo:") -> {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(reqUrl))
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                                true
                                            }
                                            // Blob navigations have no document to show
                                            // in the WebView; the download listener gets
                                            // real downloads. Swallow instead of blanking.
                                            reqUrl.startsWith("blob:") -> true
                                            reqUrl.startsWith("intent:") -> {
                                                val intent = runCatching {
                                                    Intent.parseUri(reqUrl, Intent.URI_INTENT_SCHEME)
                                                }.getOrNull()
                                                val fallback = intent?.getStringExtra("browser_fallback_url")
                                                if (fallback != null) {
                                                    loadDestination(fallback)
                                                } else if (intent != null) {
                                                    runCatching {
                                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        context.startActivity(intent)
                                                    }
                                                }
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            ) {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    // Only handle main frame errors: subresource
                                    // failures must not blank a working page.
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        isRefreshing = false
                                        pageError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                            ?: "The connection failed"
                                        pageErrorUrl = request.url?.toString() ?: currentUrl
                                        pageErrorCode = error?.errorCode ?: 0
                                    }
                                    super.onReceivedError(view, request, error)
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?,
                                ) {
                                    if (error == null || handler == null) {
                                        handler?.cancel()
                                        return
                                    }
                                    // Park the load until the user decides in the
                                    // dialog. Never blanket-proceed on bad certs.
                                    pendingSslError = error
                                    pendingSslHandler = handler
                                    isLoading = false
                                    isRefreshing = false
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    if (view == null) return
                                    fullscreenContent = view
                                    fullscreenCallback = callback
                                }

                                override fun onHideCustomView() {
                                    fullscreenContent = null
                                    fullscreenCallback = null
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    if (currentSearchSandboxActive) { request?.deny(); return }
                                    val supported = request?.resources?.filter {
                                        it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                                            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                    }.orEmpty()
                                    val origin = request?.origin?.toString().orEmpty()
                                    if (request == null || supported.isEmpty()) {
                                        request?.deny()
                                    } else {
                                        // Check per-type stored permission
                                        val anyDenied = supported.any { res ->
                                            val type = if (res == PermissionRequest.RESOURCE_VIDEO_CAPTURE) com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA else com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE
                                            viewModel.sitePermission(origin, type) == BrowserSitePermission.DENY
                                        }
                                        if (anyDenied) {
                                            request.deny()
                                            return
                                        }
                                        val allAllowedAndGranted = supported.all { resource ->
                                            val type = if (resource == PermissionRequest.RESOURCE_VIDEO_CAPTURE) com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA else com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE
                                            val stored = viewModel.sitePermission(origin, type)
                                            val androidGranted = ContextCompat.checkSelfPermission(context, if (resource == PermissionRequest.RESOURCE_VIDEO_CAPTURE) Manifest.permission.CAMERA else Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            stored == BrowserSitePermission.ALLOW && androidGranted
                                        }
                                        if (allAllowedAndGranted) {
                                            request.grant(supported.toTypedArray())
                                        } else {
                                            pendingWebPermission = request
                                            pendingWebPermissionOrigin = origin
                                        }
                                    }
                                }

                                override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                                    if (pendingWebPermission == request) pendingWebPermission = null
                                    pendingWebPermissionOrigin = null
                                }

                                override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: android.webkit.GeolocationPermissions.Callback?) {
                                    if (origin == null || callback == null) return
                                    if (currentSearchSandboxActive) { callback.invoke(origin, false, false); return }
                                    val stored = viewModel.sitePermission(origin, com.frerox.toolz.data.browser.BrowserPermissionType.GEOLOCATION)
                                    when (stored) {
                                        BrowserSitePermission.ALLOW -> {
                                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                            if (granted) callback.invoke(origin, true, false) else {
                                                pendingGeolocationOrigin = origin
                                                pendingGeolocationCallback = callback
                                                geolocationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                            }
                                        }
                                        BrowserSitePermission.DENY -> callback.invoke(origin, false, false)
                                        BrowserSitePermission.ASK -> {
                                            pendingGeolocationOrigin = origin
                                            pendingGeolocationCallback = callback
                                            // Show dialog via state: we reuse pendingWebPermission dialog? Instead trigger via UI state below
                                            // For now, directly show system permission request if needed, else show custom dialog via pendingGeolocation
                                            // We'll rely on UI dialog for geolocation handled below in the pendingGeolocation UI
                                            // To trigger UI, we keep callback pending and show dialog
                                            // If Android permission not granted, request it first
                                            val needsAndroid = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                                            if (needsAndroid) {
                                                geolocationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                            } else {
                                                // Keep pending for UI dialog — will be handled in composable state
                                            }
                                        }
                                    }
                                }

                                override fun onGeolocationPermissionsHidePrompt() {
                                    pendingGeolocationOrigin = null
                                    pendingGeolocationCallback = null
                                }

                                override fun onShowFileChooser(
                                    view: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: WebChromeClient.FileChooserParams?,
                                ): Boolean {
                                    pendingFileSelection?.onReceiveValue(null)
                                    pendingFileSelection = filePathCallback
                                    val acceptedTypes = fileChooserParams?.acceptTypes
                                        ?.filter { it.isNotBlank() }
                                        ?.toTypedArray()
                                        ?.takeIf { it.isNotEmpty() }
                                        ?: arrayOf("*/*")
                                    documentPicker.launch(acceptedTypes)
                                    return true
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: android.os.Message?,
                                ): Boolean {
                                    // A popup WebView starts loading its target as soon as the
                                    // transport is handed over — never create one while sandboxed.
                                    if (currentSearchSandboxActive) return false
                                    if (!isUserGesture || resultMsg == null) return false
                                    val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                                    val popup = WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        // Popup tabs must inherit the ad-block client too —
                                        // a bare WebViewClient here silently bypassed blocking
                                        // for every target=_blank navigation.
                                        webViewClient = object : AdBlockWebViewClient(
                                            adBlockEnabled = { currentAdBlockEnabled },
                                            sandboxed = { currentSearchSandboxActive },
                                        ) {
                                            override fun onPageStarted(popupView: WebView?, popupUrl: String?, favicon: Bitmap?) {
                                                val destination = popupUrl?.takeIf { it.startsWith("http") } ?: return
                                                val newTab = viewModel.addTab(destination, isPrivate = currentTabIsPrivate)
                                                // The screen owns one rendering WebView; the temporary popup
                                                // only resolves the destination, then hands it to the new tab.
                                                loadDestination(destination)
                                                currentUrl = destination
                                                viewModel.updateTab(url = destination)
                                                popupView?.stopLoading()
                                                popupView?.destroy()
                                                viewModel.switchTab(newTab.id)
                                            }
                                        }
                                    }
                                    transport.webView = popup
                                    resultMsg.sendToTarget()
                                    return true
                                }

                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress / 100f
                                }
                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    pageTitle = title ?: ""
                                    viewModel.updateTab(title = title)
                                }
                                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                                    super.onReceivedIcon(view, icon)
                                    if (icon != null && view?.url != null) {
                                        com.frerox.toolz.data.browser.FaviconResolver.cacheIcon(view.url.orEmpty(), icon)
                                    }
                                }
                            }

                            // No loadUrl here: the tab-change effect loads via
                            // loadDestination once the sandbox state has settled,
                            // so a preset sandbox is never raced by first-frame load.
                            webView = this
                            if (defaultUserAgent == null) {
                                defaultUserAgent = settings.userAgentString
                            }
                        }
                    },
                )

                // Internal start page for blank tabs. The WebView behind it
                // only ever loads about:blank, so nothing here can leak
                // history or previews; private start pages hide saved rows.
                if (currentUrl == "about:blank" && !searchSandboxActive) {
                    BrowserStartPage(
                        isPrivate = activeTab?.isPrivate == true,
                        bookmarks = bookmarks,
                        history = browserHistory,
                        readingList = readingList,
                        onFocusAddress = { openOmniboxEdit() },
                        onOpenUrl = { openUrl ->
                            viewModel.navigateActiveTab(openUrl)
                            currentUrl = openUrl
                            pageError = null
                            loadDestination(openUrl)
                        },
                        onNewPrivateTab = { viewModel.addTab("about:blank", isPrivate = true) },
                    )
                }

                // Main-frame load failure (offline, DNS, refused connection).
                // Subresource failures never reach this card.
                if (pageError != null && currentUrl != "about:blank" && !searchSandboxActive) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveSurface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 3.dp,
                            modifier = Modifier.padding(horizontal = 28.dp).fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ExpressiveSurface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.CloudOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                                Text(
                                    safeHostFromUrl(pageErrorUrl ?: currentUrl),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.semantics {
                                        heading()
                                        liveRegion = LiveRegionMode.Polite
                                    },
                                )
                                Text(
                                    pageErrorReason(pageErrorCode, pageError.orEmpty()),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    com.frerox.toolz.ui.components.ToolzExpressiveButton(
                                        onClick = {
                                            val target = pageErrorUrl ?: currentUrl
                                            pageError = null
                                            pageErrorUrl = null
                                            currentUrl = target
                                            loadDestination(target)
                                        },
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Try again")
                                    }
                                    com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                                        onClick = {
                                            pageError = null
                                            pageErrorUrl = null
                                            pageTitle = ""
                                            viewModel.navigateActiveTab("about:blank")
                                            currentUrl = "about:blank"
                                            loadDestination("about:blank")
                                        },
                                    ) { Text("Start page") }
                                }
                            }
                        }
                    }
                }
                if (expanded && editingOmnibox) {
                    OmniboxSuggestionsPanel(
                        suggestions = omniboxSuggestions,
                        firstRowLabel = omniboxFirstRowLabel,
                        onFirstRow = { commitOmniboxEdit() },
                        onSelect = { selectOmniboxSuggestion(it) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (expanded && showFindInPage) {
                    BrowserFindBar(
                        query = findQuery,
                        onQueryChange = { q ->
                            findQuery = q
                            if (q.isEmpty()) {
                                webView?.clearMatches()
                                findMatchText = ""
                            } else {
                                webView?.findNext(false)
                                webView?.findAllAsync(q)
                            }
                        },
                        matchText = findMatchText,
                        focusRequester = findFocusRequester,
                        onNext = { webView?.findNext(true) },
                        onPrev = { webView?.findNext(false) },
                        onClose = {
                            showFindInPage = false
                            webView?.clearMatches()
                            findQuery = ""
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .widthIn(max = 520.dp),
                    )
                }
                if (isRefreshing) {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                "Refreshing",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            } // Box frame outer
        } // Column

        // Drawn after the column so it overlays the page frame instead of
        // sitting underneath it (it was effectively invisible before).
        if (searchSandboxActive) {
            ExpressiveSurface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
            ) {
                Text(
                    text = "Search sandbox is on.\nNetwork loading is disabled; this screen shows fixture state only.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        // Last tab closed: stay in the browser on a fresh start tab instead
        // of bouncing out to the Search screen after a delay.
        LaunchedEffect(tabs.isEmpty(), activeTabId) {
            // Read the flows directly: the compose snapshot can lag one frame
            // behind ensureTabExists(), which raced this effect into creating
            // a stray blank tab next to the deep-linked one.
            if (viewModel.tabs.value.isEmpty() && viewModel.activeTabId.value == null) {
                viewModel.addTab("about:blank")
            }
        }

        // Compact chrome: suggestions and find float above the bottom pill.
        // The pill hides on downward scroll and returns on up-scroll, at the
        // top of the page, while editing, or while find is open. No timers.
        if (!expanded) {
            val showPill = floatingToolbarVisible && (isDockVisible || editingOmnibox || showFindInPage)
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            val bottomPad = if (editingOmnibox) maxOf(navBottom, imeBottom) else navBottom
            AnimatedVisibility(
                visible = showPill,
                enter = fadeIn(androidx.compose.animation.core.tween(180)),
                exit = fadeOut(androidx.compose.animation.core.tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = bottomPad + 12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editingOmnibox) {
                        OmniboxSuggestionsPanel(
                            suggestions = omniboxSuggestions,
                            firstRowLabel = omniboxFirstRowLabel,
                            onFirstRow = { commitOmniboxEdit() },
                            onSelect = { selectOmniboxSuggestion(it) },
                        )
                    }
                    if (showFindInPage) {
                        BrowserFindBar(
                            query = findQuery,
                            onQueryChange = { q ->
                                findQuery = q
                                if (q.isEmpty()) {
                                    webView?.clearMatches()
                                    findMatchText = ""
                                } else {
                                    webView?.findAllAsync(q)
                                }
                            },
                            matchText = findMatchText,
                            focusRequester = findFocusRequester,
                            onNext = { webView?.findNext(true) },
                            onPrev = { webView?.findNext(false) },
                            onClose = {
                                showFindInPage = false
                                webView?.clearMatches()
                                findQuery = ""
                            },
                        )
                    }
                    BrowserBottomPill(
                        canGoBack = canGoBack,
                        tabCount = tabs.size,
                        isLoading = isLoading,
                        pageProgress = progress,
                        downloadFraction = activeDownloadFraction,
                        title = pageTitle,
                        currentUrl = currentUrl,
                        isPrivate = activeTab?.isPrivate == true,
                        blockedCount = blockedRequests,
                        editing = editingOmnibox,
                        query = omniboxValue,
                        onQueryChange = { omniboxValue = it },
                        onCommit = { commitOmniboxEdit() },
                        onCancelEditing = { cancelOmniboxEdit() },
                        onOpenEditing = { openOmniboxEdit() },
                        onSiteControls = { optionsScrollToSite = true; showOptionsSheet = true },
                        omniboxFocusRequester = omniboxFocusRequester,
                        onBack = { if (canGoBack && !searchSandboxActive) webView?.goBack() else onBack() },
                        onForward = { if (!searchSandboxActive) webView?.goForward() },
                        onTabs = {
                            val wv = webView
                            val id = renderedTabId
                            val navigated = java.util.concurrent.atomic.AtomicBoolean(false)
                            val go = {
                                if (navigated.compareAndSet(false, true)) onManageTabs()
                            }
                            if (wv != null && id != null) {
                                // Navigate only after the capture lands: an
                                // async window copy issued then navigation
                                // would capture the tabs grid covering this
                                // rect. The 400ms guard navigates anyway if
                                // the callback never fires.
                                captureTabPreview(
                                    wv, id,
                                    tabs.find { it.id == id }?.isPrivate == true,
                                    onDone = go,
                                )
                                wv.postDelayed({ go() }, 400L)
                            } else go()
                        },
                        onMenu = { optionsScrollToSite = false; showOptionsSheet = true },
                        onStop = { webView?.stopLoading() },
                        glassBackdrop = if (liquidGlassEnabled) webBackdrop else null,
                    )
                }
            }
        }

        if (showOptionsSheet) {
            BrowserOptionsSheet(
                currentUrl = currentUrl,
                isBookmarked = isBookmarked,
                isSavedForLater = isSavedForLater,
                isPrivate = activeTab?.isPrivate == true,
                isDesktopMode = isDesktopMode,
                adBlockEnabled = adBlockEnabled,
                adScriptEnabled = adScriptEnabled,
                blockedRequests = blockedRequests,
                downloads = downloads,
                sitePermissions = remember(currentUrl, permVersion) { viewModel.getPermissionsForOrigin(currentUrl) },
                scrollToSiteSection = optionsScrollToSite,
                onDismiss = { showOptionsSheet = false },
                onBookmarkToggle = { haptic.longClick(); viewModel.toggleBookmark(pageTitle, currentUrl) },
                onReadingListToggle = { viewModel.toggleReadingList(pageTitle, currentUrl) },
                onToggleFind = { showFindInPage = true },
                onShare = sharePage,
                onCopy = copyPageUrl,
                onOpenExternal = openPageExternal,
                onToggleDesktop = { viewModel.toggleDesktopMode() },
                onToggleAdBlock = { viewModel.setAdBlockEnabled(!adBlockEnabled) },
                onToggleAdScriptBlock = { viewModel.setAdScriptBlockEnabled(!adScriptEnabled) },
                onShowDownloads = { showDownloadsSheet = true },
                onShowPasswords = {
                    viewModel.verifyBiometric(activity) {
                        viewModel.findManualPasswords(currentUrl)
                        showPasswordsSheet = true
                    }
                },
                onNewPrivateTab = { viewModel.addTab("about:blank", isPrivate = true) },
                onClosePrivateTabs = { viewModel.clearPrivateTabs() },
                onOpenReader = openReader,
                onClearBrowsingData = { showClearDataDialog = true },
                onResetSitePermissions = { viewModel.resetSitePermission(safeHostFromUrl(currentUrl)); permVersion++ },
                onRevokePermission = { type -> viewModel.setSitePermission(currentUrl, type, BrowserSitePermission.ASK); permVersion++ },
            )
        }

        if (showDownloadsSheet) {
            DownloadsSheet(
                downloads = downloads,
                onDismiss = { showDownloadsSheet = false },
                onOpenFile = { item ->
                    // FileProvider URI: public-storage file:// URIs throw
                    // FileUriExposedException on modern Android.
                    val uri = runCatching {
                        FileProvider.getUriForFile(context, "com.frerox.toolz.fileprovider", File(item.filePath))
                    }.getOrNull()
                    if (uri != null) {
                        if (item.mimeType?.contains("pdf") == true) {
                            onNavigateToPdf(uri.toString(), item.fileName)
                        } else {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, item.mimeType ?: "application/octet-stream")
                                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            runCatching { context.startActivity(intent) }
                        }
                    }
                    showDownloadsSheet = false
                },
                onShareFile = { item ->
                    val uri = runCatching {
                        FileProvider.getUriForFile(context, "com.frerox.toolz.fileprovider", File(item.filePath))
                    }.getOrNull()
                    if (uri != null) {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = item.mimeType ?: "application/octet-stream"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Share File")) }
                    }
                },
                onDeleteFile = { item ->
                    viewModel.deleteDownload(item)
                }
            )
        }

        readerArticle?.let { article ->
            ReaderViewSheet(
                article = article,
                onDismiss = { readerArticle = null },
                onLinkClick = { linkUrl ->
                    readerArticle = null
                    viewModel.navigateActiveTab(linkUrl)
                    currentUrl = linkUrl
                    pageError = null
                    loadDestination(linkUrl)
                },
            )
        }

        if (showClearDataDialog) {
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = { showClearDataDialog = false },
                icon = { Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.error) },
                title = { Text("Clear browsing data?") },
                text = { Text("This clears visited pages, cookies, cached files, form data, and the current tab's back/forward history.") },
                confirmButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveButton(
                        onClick = {
                            webView?.let { viewModel.clearBrowsingData(it) }
                            showClearDataDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("Clear data") }
                },
                dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showClearDataDialog = false }) { Text("Cancel") } },
            )
        }

        // Certificate problem: the WebView load is parked until the user
        // picks. Proceeding is an explicit, per-incident choice.
        pendingSslError?.let { sslErr ->
            val sslHost = safeHostFromUrl(sslErr.url ?: currentUrl)
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = {
                    pendingSslHandler?.cancel()
                    pendingSslError = null
                    pendingSslHandler = null
                },
                icon = { Icon(Icons.Rounded.LockOpen, null, tint = MaterialTheme.colorScheme.error) },
                title = { Text("Connection is not private") },
                text = {
                    Text(
                        "$sslHost: ${sslErrorReason(sslErr.primaryError)}. " +
                            "Continuing could expose what you send and receive on this page to an attacker. " +
                            "Only proceed if you expected this warning at this exact site."
                    )
                },
                confirmButton = {
                    // Safe action is primary and takes initial focus; a stray
                    // Enter cancels instead of proceeding past a bad cert.
                    val goBackFocusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { goBackFocusRequester.requestFocus() } }
                    com.frerox.toolz.ui.components.ToolzExpressiveButton(
                        onClick = {
                            pendingSslHandler?.cancel()
                            pendingSslError = null
                            pendingSslHandler = null
                        },
                        modifier = Modifier.focusRequester(goBackFocusRequester),
                    ) { Text("Go back") }
                },
                dismissButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                        pendingSslHandler?.proceed()
                        pendingSslError = null
                        pendingSslHandler = null
                    }) { Text("Proceed anyway") }
                },
            )
        }

        fullscreenContent?.let { content ->
            AndroidView(
                factory = { content },
                modifier = Modifier.fillMaxSize().background(Color.Black),
            )
        }

        pendingWebPermission?.let { request ->
            val needsCamera = PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources
            val needsMic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = {
                    // Dismissing (outside tap or Back) denies this one request
                    // only. It must not persist a permanent DENY decision;
                    // the explicit "Block site" button below does that.
                    request.deny()
                    pendingWebPermission = null
                    pendingWebPermissionOrigin = null
                },
                icon = { Icon(Icons.Rounded.Videocam, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Allow site access?") },
                text = {
                    Text(buildString {
                        append(safeHostFromUrl(pendingWebPermissionOrigin?.takeIf { it.isNotBlank() } ?: currentUrl))
                        append(" wants to use your ")
                        append(listOfNotNull(if (needsCamera) "camera" else null, if (needsMic) "microphone" else null).joinToString(" and "))
                        append(".")
                    })
                },
                confirmButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = {
                        val androidPermissions = buildList {
                            if (needsCamera && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.CAMERA)
                            if (needsMic && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) add(Manifest.permission.RECORD_AUDIO)
                        }
                        if (androidPermissions.isEmpty()) {
                            request.grant(request.resources.filter {
                                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                            }.toTypedArray())
                            val origin = pendingWebPermissionOrigin.orEmpty()
                            request.resources.forEach { res ->
                                val type = when (res) {
                                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA
                                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE
                                    else -> null
                                }
                                if (type != null) viewModel.setSitePermission(origin, type, BrowserSitePermission.ALLOW)
                            }
                            permVersion++
                            pendingWebPermission = null
                            pendingWebPermissionOrigin = null
                        } else {
                            webPermissionLauncher.launch(androidPermissions.toTypedArray())
                        }
                    }) { Text("Allow") }
                },
                dismissButton = { com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    request.deny()
                    val origin = pendingWebPermissionOrigin.orEmpty()
                    request.resources.forEach { res ->
                        val type = when (res) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.CAMERA
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> com.frerox.toolz.data.browser.BrowserPermissionType.MICROPHONE
                            else -> null
                        }
                        if (type != null) viewModel.setSitePermission(origin, type, BrowserSitePermission.DENY)
                    }
                    permVersion++
                    pendingWebPermission = null
                    pendingWebPermissionOrigin = null
                }) { Text("Block site") } },
            )
        }

        pendingGeolocationCallback?.let { callback ->
            val origin = pendingGeolocationOrigin.orEmpty()
            com.frerox.toolz.ui.components.ExpressiveAlertDialog(
                onDismissRequest = {
                    // Dismissal denies this prompt once; only the explicit
                    // Block button persists a DENY decision.
                    callback.invoke(origin, false, false)
                    pendingGeolocationCallback = null
                    pendingGeolocationOrigin = null
                },
                icon = { Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.primary) },
                title = { Text("Allow location access?") },
                text = { Text("${safeHostFromUrl(origin.ifBlank { currentUrl })} wants to know your location.") },
                confirmButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = {
                        val needsAndroid = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                        if (needsAndroid) {
                            geolocationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        } else {
                            callback.invoke(origin, true, false)
                            viewModel.setSitePermission(origin, com.frerox.toolz.data.browser.BrowserPermissionType.GEOLOCATION, BrowserSitePermission.ALLOW)
                            permVersion++
                            pendingGeolocationCallback = null
                            pendingGeolocationOrigin = null
                        }
                    }) { Text("Allow") }
                },
                dismissButton = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                        callback.invoke(origin, false, false)
                        viewModel.setSitePermission(origin, com.frerox.toolz.data.browser.BrowserPermissionType.GEOLOCATION, BrowserSitePermission.DENY)
                        permVersion++
                        pendingGeolocationCallback = null
                        pendingGeolocationOrigin = null
                    }) { Text("Block") }
                }
            )
        }

        if (autofillSuggestions.isNotEmpty()) {
            AutofillBottomSheet(
                passwords = autofillSuggestions,
                onDismiss = { viewModel.clearAutofillSuggestions() },
                onSelect = { pwd ->
                    viewModel.onCredentialSelected(activity, pwd) { user, pass ->
                        webView?.evaluateJavascript(AutofillJsBridge.fillJs(user, pass), null)
                    }
                }
            )
        }

        if (autofillSuccess) {
            AutofillSuccessOverlay()
            LaunchedEffect(Unit) {
                delay(2000)
                viewModel.clearAutofillSuccess()
            }
        }

        val manualPasswords by viewModel.manualPasswords.collectAsState()
        if (showPasswordsSheet) {
            ManualPasswordBottomSheet(
                passwords = manualPasswords,
                onDismiss = {
                    showPasswordsSheet = false
                    viewModel.clearManualPasswords()
                },
                onFill = { pwd ->
                    webView?.evaluateJavascript(AutofillJsBridge.fillJs(pwd.username, pwd.password), null)
                }
            )
        }
    }
}

// ── Components ───────────────────────────────────────────────────────────────


private fun pageErrorReason(code: Int, description: String): String = when (code) {
    WebViewClient.ERROR_HOST_LOOKUP -> "Site not found. Check the address and try again."
    WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_IO ->
        "No internet connection. Check your network and try again."
    WebViewClient.ERROR_TIMEOUT -> "The site took too long to respond."
    WebViewClient.ERROR_UNSUPPORTED_SCHEME -> "This link type cannot be opened in the browser."
    WebViewClient.ERROR_BAD_URL -> "That address is not valid."
    else -> description.ifBlank { "This page could not be loaded." }
}

private fun sslErrorReason(code: Int): String = when (code) {
    SslError.SSL_EXPIRED -> "the certificate has expired"
    SslError.SSL_IDMISMATCH -> "the certificate is for a different site than the address"
    SslError.SSL_UNTRUSTED -> "the certificate issuer is not trusted"
    SslError.SSL_DATE_INVALID -> "the certificate date is invalid"
    else -> "the certificate is invalid"
}

