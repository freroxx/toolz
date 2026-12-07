/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.webtoapp.template

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

class WebAppActivity : AppCompatActivity() {

    private lateinit var config: WebAppConfig
    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var rootContainer: FrameLayout
    private var splashView: FrameLayout? = null
    private var loadingOverlay: View? = null
    private var loadingAnimator: ValueAnimator? = null
    private val consoleLogs = mutableListOf<String>()
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        filePathCallback = null
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        pendingWebPermissionRequest?.let { req ->
            val allowedResources = mutableListOf<String>()
            if (Manifest.permission.CAMERA in grants && grants[Manifest.permission.CAMERA] == true &&
                PermissionRequest.RESOURCE_VIDEO_CAPTURE in req.resources
            ) {
                allowedResources.add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
            }
            if (Manifest.permission.RECORD_AUDIO in grants && grants[Manifest.permission.RECORD_AUDIO] == true &&
                PermissionRequest.RESOURCE_AUDIO_CAPTURE in req.resources
            ) {
                allowedResources.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            }
            if (allowedResources.isNotEmpty()) {
                req.grant(allowedResources.toTypedArray())
            } else {
                req.deny()
            }
            pendingWebPermissionRequest = null
        }

        pendingGeoCallback?.let { cb ->
            val origin = pendingGeoOrigin
            val fine = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
            val coarse = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            cb.invoke(origin, fine || coarse, false)
            pendingGeoCallback = null
            pendingGeoOrigin = null
        }
    }

    private val remoteListener: (RemoteCommand) -> Unit = { cmd ->
        handleRemoteCommand(cmd)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        config = WebAppConfig.load(this)
        delegate.localNightMode = when (config.themeMode.uppercase()) {
            "LIGHT" -> AppCompatDelegate.MODE_NIGHT_NO
            "DARK" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        super.onCreate(savedInstanceState)
        applyOrientationAndSystemBars()

        rootContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        swipeRefresh = SwipeRefreshLayout(this).apply {
            isEnabled = config.pullToRefresh
            setColorSchemeColors(parseColorSafe(config.primaryColorHex, Color.BLUE))
            setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 }
            setOnRefreshListener { webView.reload() }
        }

        webView = WebView(this)
        setupWebView()
        swipeRefresh.addView(
            webView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        rootContainer.addView(swipeRefresh)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = if (config.showLoadingBar && config.loadingStyle == "PROGRESS_BAR") View.VISIBLE else View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (3 * resources.displayMetrics.density).toInt(),
                Gravity.TOP,
            )
        }
        rootContainer.addView(progressBar)

        if (config.loadingStyle != "PROGRESS_BAR") {
            setupLoadingOverlay()
        }

        if (config.showSplash) {
            setupSplashOverlay()
        }

        if (config.enableJsConsole || config.enableInAppCacheMenu) {
            setupDevToolsButton()
        }

        setContentView(rootContainer)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    customViewCallback?.onCustomViewHidden()
                    return
                }
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        RemoteControlBus.isRunning = true
        RemoteControlBus.register(remoteListener)

        loadInitialEntry()
    }

    override fun onPause() {
        if (config.cookiesEnabled) {
            runCatching { CookieManager.getInstance().flush() }
        }
        super.onPause()
    }

    override fun onDestroy() {
        loadingAnimator?.cancel()
        if (config.cookiesEnabled) {
            runCatching { CookieManager.getInstance().flush() }
        }
        RemoteControlBus.isRunning = false
        RemoteControlBus.unregister(remoteListener)
        webView.destroy()
        super.onDestroy()
    }

    private fun applyOrientationAndSystemBars() {
        requestedOrientation = when (config.orientation.uppercase()) {
            "PORTRAIT" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            "LANDSCAPE" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        @Suppress("DEPRECATION")
        window.statusBarColor = parseColorSafe(config.statusBarColorHex, Color.BLACK)
        @Suppress("DEPRECATION")
        window.navigationBarColor = parseColorSafe(config.navBarColorHex, Color.BLACK)

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = config.lightStatusBar
        if (config.immersiveMode || config.pwaDisplayMode.equals("fullscreen", ignoreCase = true)) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun setupSplashOverlay() {
        val dp = resources.displayMetrics.density
        val splashBg = parseColorSafe(config.splashColorHex, Color.WHITE)
        val accent = parseColorSafe(config.primaryColorHex, Color.BLUE)
        val inkColor = if (ColorUtils.calculateLuminance(splashBg) > 0.45) {
            Color.parseColor("#0F172A")
        } else {
            Color.WHITE
        }

        val splash = FrameLayout(this).apply {
            setBackgroundColor(splashBg)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        val centerStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            )
            alpha = 0.7f
            scaleX = 0.92f
            scaleY = 0.92f
        }

        val iconFrame = FrameLayout(this).apply {
            val boxPx = (88 * dp).toInt()
            layoutParams = LinearLayout.LayoutParams(boxPx, boxPx)
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 22 * dp
            }
            clipToOutline = true
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.splash_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val padPx = (14 * dp).toInt()
            setPadding(padPx, padPx, padPx, padPx)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        iconFrame.addView(logo)

        val titleView = TextView(this).apply {
            text = config.appName
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(inkColor)
            setPadding(0, (16 * dp).toInt(), 0, (12 * dp).toInt())
        }

        val accentPill = View(this).apply {
            layoutParams = LinearLayout.LayoutParams((40 * dp).toInt(), (4 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 4 * dp
            }
        }

        centerStack.addView(iconFrame)
        centerStack.addView(titleView)
        centerStack.addView(accentPill)
        splash.addView(centerStack)
        rootContainer.addView(splash)
        splashView = splash

        centerStack.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(240L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        splash.postDelayed({ dismissSplash() }, config.splashDurationMs.coerceIn(300L, 4000L))
    }

    private fun dismissSplash() {
        val splash = splashView ?: return
        splashView = null
        splash.animate()
            .alpha(0f)
            .setDuration(260L)
            .withEndAction { rootContainer.removeView(splash) }
            .start()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = config.jsEnabled
            domStorageEnabled = config.domStorageEnabled
            databaseEnabled = config.domStorageEnabled
            setSupportZoom(config.zoomEnabled)
            builtInZoomControls = config.zoomEnabled
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = if (config.allowHttp) {
                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            } else {
                WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            if (config.customUserAgent.isNotBlank()) {
                userAgentString = config.customUserAgent
            }
            cacheMode = when (config.cachePolicy.uppercase()) {
                "PREFER_CACHE" -> WebSettings.LOAD_CACHE_ELSE_NETWORK
                "OFFLINE_FALLBACK" -> if (isNetworkAvailable()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ONLY
                else -> WebSettings.LOAD_DEFAULT
            }
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            val isDark = when (config.themeMode.uppercase()) {
                "DARK" -> true
                "LIGHT" -> false
                else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, isDark)
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(config.cookiesEnabled)
        cookieManager.setAcceptThirdPartyCookies(webView, config.cookiesEnabled)

        val liveDir = java.io.File(filesDir, "www_live")
        val liveLoader by lazy {
            WebViewAssetLoader.Builder()
                .addPathHandler("/assets/www/", WebViewAssetLoader.InternalStoragePathHandler(this, liveDir))
                .build()
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val url = request?.url ?: return null
                if (url.host != "appassets.androidplatform.net") return null
                val path = url.path.orEmpty()
                if (path.startsWith("/assets/www/") && liveDir.isDirectory) {
                    val rel = path.removePrefix("/assets/www/").trimStart('/')
                    if (rel.isNotBlank() && !rel.contains("..") && java.io.File(liveDir, rel).isFile) {
                        liveLoader.shouldInterceptRequest(url)?.let { return it }
                    }
                }
                return assetLoader.shouldInterceptRequest(url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false

                if (scheme == "tel" || scheme == "mailto" || scheme == "sms") {
                    if (config.handleTelMailtoDeepLinks) {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }
                    return true
                }

                if (scheme == "intent") {
                    if (config.handleTelMailtoDeepLinks) {
                        runCatching {
                            val parsed = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                            startActivity(parsed)
                        }
                    }
                    return true
                }

                if (scheme == "http" && !config.allowHttp) {
                    val httpsUri = uri.buildUpon().scheme("https").build()
                    view?.loadUrl(httpsUri.toString())
                    return true
                }

                if (scheme != "http" && scheme != "https") {
                    return true
                }

                if (isHostAllowedInApp(uri.host?.lowercase())) {
                    return false
                }

                runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                RemoteControlBus.currentUrl = url.orEmpty()
                if (config.showLoadingBar && config.loadingStyle == "PROGRESS_BAR") {
                    progressBar.visibility = View.VISIBLE
                }
                loadingOverlay?.let { overlay ->
                    overlay.visibility = View.VISIBLE
                    if (loadingAnimator?.isStarted == false) loadingAnimator?.start()
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                dismissSplash()
                loadingOverlay?.visibility = View.GONE
                loadingAnimator?.cancel()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                swipeRefresh.isRefreshing = false
                progressBar.visibility = View.GONE
                loadingOverlay?.visibility = View.GONE
                loadingAnimator?.cancel()
                RemoteControlBus.currentUrl = url.orEmpty()
                RemoteControlBus.pageTitle = view?.title.orEmpty()
                dismissSplash()

                if (config.injectedCss.isNotBlank()) {
                    injectCss(config.injectedCss)
                }
                if (config.jsEnabled && config.injectedJs.isNotBlank()) {
                    view?.evaluateJavascript(config.injectedJs, null)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame != true) return
                swipeRefresh.isRefreshing = false
                progressBar.visibility = View.GONE
                loadingOverlay?.visibility = View.GONE
                loadingAnimator?.cancel()
                val html = if (!isNetworkAvailable() && config.offlineHtml.isNotBlank()) {
                    config.offlineHtml
                } else if (config.errorHtml.isNotBlank()) {
                    config.errorHtml
                } else {
                    defaultErrorHtml(error?.description?.toString() ?: "Unable to load page")
                }
                view?.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    val entry = "[${consoleMessage.messageLevel()}] ${consoleMessage.message()} (L${consoleMessage.lineNumber()})"
                    if (consoleLogs.size >= 200) consoleLogs.removeAt(0)
                    consoleLogs.add(entry)
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                if (newProgress >= 100) progressBar.visibility = View.GONE
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                RemoteControlBus.pageTitle = title.orEmpty()
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?,
            ): Boolean {
                if (!config.allowFileUploads) {
                    filePathCallback?.onReceiveValue(null)
                    return false
                }
                this@WebAppActivity.filePathCallback?.onReceiveValue(null)
                this@WebAppActivity.filePathCallback = filePathCallback
                return try {
                    val intent = fileChooserParams?.createIntent()
                        ?: Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    this@WebAppActivity.filePathCallback = null
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val neededPerms = mutableListOf<String>()
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources && config.allowCamera) {
                    neededPerms.add(Manifest.permission.CAMERA)
                }
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources && config.allowMicrophone) {
                    neededPerms.add(Manifest.permission.RECORD_AUDIO)
                }
                if (neededPerms.isEmpty()) {
                    request.deny()
                    return
                }
                val missing = neededPerms.filter {
                    ContextCompat.checkSelfPermission(this@WebAppActivity, it) != PackageManager.PERMISSION_GRANTED
                }
                if (missing.isEmpty()) {
                    val grantedRes = mutableListOf<String>()
                    if (Manifest.permission.CAMERA in neededPerms) grantedRes.add(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    if (Manifest.permission.RECORD_AUDIO in neededPerms) grantedRes.add(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    request.grant(grantedRes.toTypedArray())
                } else {
                    pendingWebPermissionRequest = request
                    permissionLauncher.launch(missing.toTypedArray())
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?,
            ) {
                if (!config.allowLocation || callback == null) {
                    callback?.invoke(origin, false, false)
                    return
                }
                val hasFine = ContextCompat.checkSelfPermission(
                    this@WebAppActivity,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasFine) {
                    callback.invoke(origin, true, false)
                } else {
                    pendingGeoCallback = callback
                    pendingGeoOrigin = origin
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (!config.allowFullscreenVideo || view == null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                rootContainer.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }

            override fun onHideCustomView() {
                customView?.let { rootContainer.removeView(it) }
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }

        if (config.allowDownloads) {
            webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                runCatching {
                    val req = DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(mimetype)
                        addRequestHeader("User-Agent", userAgent)
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    dm.enqueue(req)
                    Toast.makeText(this, "Downloading…", Toast.LENGTH_SHORT).show()
                }
            }
        }

        setupOriginIsolatedJsBridge()
    }

    private fun setupOriginIsolatedJsBridge() {
        if (!config.jsBridgeEnabled) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return

        val allowedOrigins = buildSet {
            if (config.sourceMode != "URL") {
                add("https://appassets.androidplatform.net")
            }
            config.bridgeAllowedOrigins
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "*" && !it.contains("*") }
                .forEach(::add)
        }
        if (allowedOrigins.isEmpty()) return

        WebViewCompat.addWebMessageListener(
            webView,
            "ToolzBridge",
            allowedOrigins,
        ) { _, message, _, isMainFrame, replyProxy ->
            if (!isMainFrame) return@addWebMessageListener
            val payload = message.data ?: return@addWebMessageListener
            handleBridgeMessage(payload, replyProxy)
        }
    }

    private fun handleBridgeMessage(payload: String, replyProxy: androidx.webkit.JavaScriptReplyProxy) {
        runCatching {
            val json = JSONObject(payload)
            when (json.optString("action")) {
                "toast" -> {
                    val msg = json.optString("message")
                    if (msg.isNotBlank()) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                }
                "share" -> {
                    val title = json.optString("title", config.appName)
                    val text = json.optString("text", "")
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, title)
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    startActivity(Intent.createChooser(shareIntent, title))
                }
                "copy" -> {
                    val text = json.optString("text", "")
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText(config.appName, text))
                }
                "vibrate" -> {
                    val ms = json.optLong("durationMs", 40L).coerceIn(10L, 500L)
                    val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                    } else {
                        @Suppress("DEPRECATION")
                        getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    }
                    vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                "notify" -> {
                    if (!config.allowNotifications) return@runCatching
                    val title = json.optString("title", config.appName)
                    val body = json.optString("body", "")
                    postLocalNotification(title, body)
                }
                "deviceInfo" -> {
                    val info = JSONObject().apply {
                        put("sdk", Build.VERSION.SDK_INT)
                        put("model", Build.MODEL)
                        put("appName", config.appName)
                    }
                    replyProxy.postMessage(info.toString())
                }
            }
        }
    }

    private fun postLocalNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "webtoapp_general"
        val channel = NotificationChannel(channelId, config.appName, NotificationManager.IMPORTANCE_DEFAULT)
        nm.createNotificationChannel(channel)
        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notif)
    }

    private fun loadInitialEntry() {
        if (config.sourceMode == "URL") {
            val url = if (!config.allowHttp && config.sourceUrl.startsWith("http://")) {
                "https://" + config.sourceUrl.removePrefix("http://")
            } else {
                config.sourceUrl
            }
            webView.loadUrl(url)
        } else {
            val cleanEntry = config.entryFile.trimStart('/')
            webView.loadUrl("https://appassets.androidplatform.net/assets/www/$cleanEntry")
        }
    }

    private fun isHostAllowedInApp(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        if (host == "appassets.androidplatform.net") return true
        if (config.linkMode == "ALL_IN_APP") return true
        val primary = try { Uri.parse(config.sourceUrl).host?.lowercase() } catch (_: Exception) { null }
        val allowed = buildSet {
            primary?.let(::add)
            config.allowedHosts.forEach { add(it.lowercase().trim()) }
        }
        return when (config.linkMode) {
            "SUBDOMAINS", "ALLOWLIST" -> allowed.any { host == it || host.endsWith(".$it") }
            else -> allowed.any { host == it }
        }
    }

    private fun handleRemoteCommand(cmd: RemoteCommand) {
        when (cmd) {
            RemoteCommand.Reload -> webView.reload()
            is RemoteCommand.Navigate -> webView.loadUrl(cmd.url)
            RemoteCommand.ClearCache -> webView.clearCache(true)
            RemoteCommand.ClearCookies -> {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
            is RemoteCommand.InjectJs -> webView.evaluateJavascript(cmd.script, null)
            is RemoteCommand.InjectCss -> injectCss(cmd.css)
            is RemoteCommand.UpdateFlags -> {
                cmd.pullToRefresh?.let { swipeRefresh.isEnabled = it }
                cmd.zoomEnabled?.let {
                    webView.settings.setSupportZoom(it)
                    webView.settings.builtInZoomControls = it
                }
                cmd.jsEnabled?.let { webView.settings.javaScriptEnabled = it }
            }
        }
    }

    private fun injectCss(css: String) {
        val escaped = JSONObject.quote(css)
        val js = "(function(){var s=document.createElement('style');s.textContent=$escaped;document.head.appendChild(s);})();"
        webView.evaluateJavascript(js, null)
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun setupLoadingOverlay() {
        val dp = resources.displayMetrics.density
        val bg = parseColorSafe(config.loadingBgColorHex, Color.WHITE)
        val accent = parseColorSafe(config.loadingAccentColorHex, parseColorSafe(config.primaryColorHex, Color.BLUE))
        val inkColor = if (ColorUtils.calculateLuminance(bg) > 0.45) {
            Color.parseColor("#0F172A")
        } else {
            Color.WHITE
        }

        val overlay: View = when {
            config.loadingStyle == "CUSTOM_HTML" && config.loadingCustomHtml.isNotBlank() -> {
                WebView(this).apply {
                    settings.javaScriptEnabled = false
                    setBackgroundColor(bg)
                    loadDataWithBaseURL(null, config.loadingCustomHtml, "text/html", "UTF-8", null)
                }
            }

            config.loadingStyle == "SKELETON_SHIMMER" -> {
                val skeletonBlocks = mutableListOf<View>()
                fun shimmerBlock(heightDp: Int, widthFraction: Float = 1f, radiusDp: Float = 14f, bottomMarginDp: Int = 14): View {
                    val v = View(this).apply {
                        background = GradientDrawable().apply {
                            setColor(ColorUtils.setAlphaComponent(accent, 44))
                            cornerRadius = radiusDp * dp
                        }
                        val lp = LinearLayout.LayoutParams(
                            if (widthFraction >= 0.99f) ViewGroup.LayoutParams.MATCH_PARENT
                            else (resources.displayMetrics.widthPixels * widthFraction).toInt(),
                            (heightDp * dp).toInt(),
                        )
                        lp.bottomMargin = (bottomMarginDp * dp).toInt()
                        layoutParams = lp
                    }
                    skeletonBlocks.add(v)
                    return v
                }

                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(bg)
                    setPadding((20 * dp).toInt(), (36 * dp).toInt(), (20 * dp).toInt(), (20 * dp).toInt())
                    addView(shimmerBlock(24, 0.48f, 12f, 20))
                    addView(shimmerBlock(168, 1f, 20f, 22))
                    addView(shimmerBlock(18, 0.85f, 9f, 12))
                    addView(shimmerBlock(18, 0.72f, 9f, 12))
                    addView(shimmerBlock(18, 0.54f, 9f, 24))
                    addView(shimmerBlock(96, 1f, 18f, 14))
                    addView(shimmerBlock(96, 1f, 18f, 0))
                }.also {
                    loadingAnimator = ValueAnimator.ofFloat(0.45f, 1f).apply {
                        duration = 820L
                        repeatMode = ValueAnimator.REVERSE
                        repeatCount = ValueAnimator.INFINITE
                        addUpdateListener { anim ->
                            val a = anim.animatedValue as Float
                            skeletonBlocks.forEach { block -> block.alpha = a }
                        }
                    }
                }
            }

            else -> {
                FrameLayout(this).apply {
                    setBackgroundColor(bg)
                    val card = LinearLayout(this@WebAppActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding((28 * dp).toInt(), (22 * dp).toInt(), (28 * dp).toInt(), (22 * dp).toInt())
                        background = GradientDrawable().apply {
                            setColor(ColorUtils.setAlphaComponent(accent, 20))
                            cornerRadius = 24 * dp
                        }
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER,
                        )
                    }
                    val spinner = ProgressBar(this@WebAppActivity).apply {
                        indeterminateTintList = android.content.res.ColorStateList.valueOf(accent)
                    }
                    val label = TextView(this@WebAppActivity).apply {
                        text = config.loadingTitle.ifBlank { "Loading..." }
                        textSize = 14f
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                        setPadding(0, (12 * dp).toInt(), 0, 0)
                        setTextColor(inkColor)
                    }
                    card.addView(spinner)
                    card.addView(label)
                    addView(card)
                }
            }
        }
        overlay.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        overlay.visibility = View.GONE
        rootContainer.addView(overlay)
        loadingOverlay = overlay
    }

    private fun setupDevToolsButton() {
        val dp = resources.displayMetrics.density
        val pill = TextView(this).apply {
            text = "DEV"
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(0xCC0F172A.toInt())
                cornerRadius = 20 * dp
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END,
            ).apply {
                setMargins(0, 0, (14 * dp).toInt(), (18 * dp).toInt())
            }
            setOnClickListener { showInAppToolsDialog() }
        }
        rootContainer.addView(pill)
    }

    private fun showInAppToolsDialog() {
        val dp = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        }
        if (config.enableInAppCacheMenu) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val clearCacheBtn = android.widget.Button(this).apply {
                text = "Clear Cache"
                setOnClickListener {
                    webView.clearCache(true)
                    Toast.makeText(this@WebAppActivity, "Cache cleared", Toast.LENGTH_SHORT).show()
                }
            }
            val clearCookiesBtn = android.widget.Button(this).apply {
                text = "Clear Cookies"
                setOnClickListener {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    Toast.makeText(this@WebAppActivity, "Cookies cleared", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(clearCacheBtn)
            row.addView(clearCookiesBtn)
            container.addView(row)
        }
        if (config.enableJsConsole) {
            val logView = TextView(this).apply {
                text = if (consoleLogs.isEmpty()) "(No console logs yet)" else consoleLogs.takeLast(60).joinToString("\n")
                textSize = 11f
                typeface = android.graphics.Typeface.MONOSPACE
            }
            val scroll = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (200 * dp).toInt(),
                )
                addView(logView)
            }
            container.addView(scroll)

            val evalInput = EditText(this).apply {
                hint = "Run JS (e.g. document.title)"
                textSize = 13f
            }
            container.addView(evalInput)
            AlertDialog.Builder(this)
                .setTitle("Developer Tools")
                .setView(container)
                .setPositiveButton("Run JS") { _, _ ->
                    val code = evalInput.text.toString()
                    if (code.isNotBlank()) {
                        webView.evaluateJavascript(code) { res ->
                            consoleLogs.add("[EVAL] $code -> $res")
                            Toast.makeText(this, res ?: "null", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .setNeutralButton("Clear Logs") { _, _ -> consoleLogs.clear() }
                .setNegativeButton("Close", null)
                .show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Storage & Cache")
                .setView(container)
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int {
        return try { Color.parseColor(hex) } catch (_: Exception) { fallback }
    }

    private fun defaultErrorHtml(reason: String): String = """
        <!DOCTYPE html><html><body style="font-family:sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh;margin:0;padding:24px;text-align:center;background:#0f172a;color:#e2e8f0;">
        <h2 style="margin-bottom:8px;">Connection Interrupted</h2>
        <p style="opacity:0.75;max-width:320px;">${reason.replace("<", "&lt;")}</p>
        <button onclick="location.reload()" style="margin-top:16px;padding:10px 20px;border-radius:999px;border:none;background:#2563eb;color:white;font-weight:600;">Retry</button>
        </body></html>
    """.trimIndent()
}
