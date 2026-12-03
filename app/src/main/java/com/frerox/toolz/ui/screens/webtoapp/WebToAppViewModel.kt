/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.webtoapp.LinkRulesConfig
import com.frerox.toolz.data.webtoapp.NativeFeaturesConfig
import com.frerox.toolz.data.webtoapp.PackageIdValidator
import com.frerox.toolz.data.webtoapp.WebAppPresetMode
import com.frerox.toolz.data.webtoapp.WebAppProjectDao
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebViewBehaviorConfig
import com.frerox.toolz.data.webtoapp.build.ApkBuildEvent
import com.frerox.toolz.data.webtoapp.build.ApkBuilderEngine
import com.frerox.toolz.data.webtoapp.build.ApkSignerService
import com.frerox.toolz.data.webtoapp.build.StudioProjectExporter
import com.frerox.toolz.data.webtoapp.remote.DetectedWebApp
import com.frerox.toolz.data.webtoapp.remote.InstalledWebAppDetector
import com.frerox.toolz.data.webtoapp.remote.RemoteAppStatus
import com.frerox.toolz.data.webtoapp.remote.WebAppRemoteController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class WebToAppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val projectDao: WebAppProjectDao,
    private val builderEngine: ApkBuilderEngine,
    private val signerService: ApkSignerService,
    private val studioExporter: StudioProjectExporter,
    private val appDetector: InstalledWebAppDetector,
    private val remoteController: WebAppRemoteController,
    private val okHttpClient: OkHttpClient,
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val projects: StateFlow<List<WebAppProjectEntity>> = projectDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _detectedApps = MutableStateFlow<List<DetectedWebApp>>(emptyList())
    val detectedApps: StateFlow<List<DetectedWebApp>> = _detectedApps.asStateFlow()

    private val _activeProject = MutableStateFlow<WebAppProjectEntity?>(null)
    val activeProject: StateFlow<WebAppProjectEntity?> = _activeProject.asStateFlow()

    private val _buildEvent = MutableStateFlow<ApkBuildEvent?>(null)
    val buildEvent: StateFlow<ApkBuildEvent?> = _buildEvent.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _remoteStatus = MutableStateFlow<RemoteAppStatus?>(null)
    val remoteStatus: StateFlow<RemoteAppStatus?> = _remoteStatus.asStateFlow()

    private val _isFetchingMeta = MutableStateFlow(false)
    val isFetchingMeta: StateFlow<Boolean> = _isFetchingMeta.asStateFlow()

    val isRemoteSupported: Boolean
        get() = remoteController.isSupportedOnDevice()

    // Session-scoped release password cache (in-memory only, never persisted)
    var sessionReleasePassword: String = ""
    var sessionReleaseAlias: String = ""

    fun hasReleaseKeystore(): Boolean = signerService.hasEncryptedReleaseKeystore()

    fun getDebugCertFingerprint(): String = signerService.getDebugCertSha256()

    fun applyPresetMode(mode: WebAppPresetMode) {
        updateActiveProject { p ->
            when (mode) {
                WebAppPresetMode.STANDARD -> p.copy(
                    allowHttp = false,
                    primaryColorHex = "#2563EB",
                    iconBgColorHex = "#2563EB",
                    statusBarColorHex = "#2563EB",
                    navBarColorHex = "#FFFFFF",
                    splashColorHex = "#FFFFFF",
                    lightStatusBar = false,
                    showSplash = true,
                    splashDurationMs = 900L,
                    orientation = "AUTO",
                    immersiveMode = false,
                    webViewConfigJson = encodeWebViewConfig(WebViewBehaviorConfig()),
                    nativeFeaturesJson = encodeNativeConfig(NativeFeaturesConfig()),
                    linkRulesJson = encodeLinkRules(LinkRulesConfig(linkMode = "SAME_HOST")),
                )
                WebAppPresetMode.KIOSK -> p.copy(
                    immersiveMode = true,
                    showSplash = true,
                    splashDurationMs = 600L,
                    webViewConfigJson = encodeWebViewConfig(
                        WebViewBehaviorConfig(pullToRefresh = false, showLoadingBar = false, zoomEnabled = false)
                    ),
                    linkRulesJson = encodeLinkRules(LinkRulesConfig(linkMode = "SAME_HOST", handleTelMailtoDeepLinks = false)),
                )
                WebAppPresetMode.OFFLINE_GAME -> p.copy(
                    sourceMode = if (p.sourceMode == "URL") "HTML_ZIP" else p.sourceMode,
                    immersiveMode = true,
                    webViewConfigJson = encodeWebViewConfig(
                        WebViewBehaviorConfig(pullToRefresh = false, showLoadingBar = false, zoomEnabled = false)
                    ),
                    nativeFeaturesJson = encodeNativeConfig(
                        NativeFeaturesConfig(allowFileUploads = false, allowDownloads = false, allowFullscreenVideo = true)
                    ),
                )
                WebAppPresetMode.PRIVACY_READER -> p.copy(
                    allowHttp = false,
                    immersiveMode = false,
                    webViewConfigJson = encodeWebViewConfig(
                        WebViewBehaviorConfig(cookiesEnabled = false, domStorageEnabled = false, zoomEnabled = true)
                    ),
                    nativeFeaturesJson = encodeNativeConfig(
                        NativeFeaturesConfig(allowCamera = false, allowMicrophone = false, allowLocation = false, jsBridgeEnabled = false)
                    ),
                    linkRulesJson = encodeLinkRules(LinkRulesConfig(linkMode = "SAME_HOST")),
                )
            }
        }
        _statusMessage.value = "Applied ${mode.title} defaults"
    }

    fun generateReleaseKeystore(
        commonName: String,
        organization: String,
        password: String,
        backupDestUri: Uri?,
    ) {
        viewModelScope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    signerService.generateAndStoreReleaseKeystore(commonName, organization, password)
                }
                if (backupDestUri != null) {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(backupDestUri)?.use { it.write(bytes) }
                    }
                }
                sessionReleasePassword = password
                sessionReleaseAlias = "release"
            }.onSuccess {
                _statusMessage.value = "Generated & encrypted new release .p12 keystore"
            }.onFailure {
                _statusMessage.value = "Keystore generation failed: ${it.message}"
            }
        }
    }

    init {
        refreshDetectedApps()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearBuildEvent() {
        _buildEvent.value = null
    }

    fun refreshDetectedApps() {
        viewModelScope.launch {
            _detectedApps.value = appDetector.detectInstalledApps()
        }
    }

    fun startNewProject(
        presetName: String = "My Web App",
        presetUrl: String = "https://",
        primaryHex: String = "#2563EB",
        immersive: Boolean = false,
        orientation: String = "AUTO",
        sourceMode: String = "URL",
    ) {
        _buildEvent.value = null
        _activeProject.value = WebAppProjectEntity(
            id = UUID.randomUUID().toString(),
            appName = presetName,
            packageId = PackageIdValidator.deriveFromAppName(presetName),
            sourceMode = sourceMode,
            sourceUrl = presetUrl,
            primaryColorHex = primaryHex,
            iconBgColorHex = primaryHex,
            statusBarColorHex = primaryHex,
            immersiveMode = immersive,
            orientation = orientation,
            webViewConfigJson = json.encodeToString(WebViewBehaviorConfig()),
            nativeFeaturesJson = json.encodeToString(NativeFeaturesConfig()),
            linkRulesJson = json.encodeToString(LinkRulesConfig()),
            remoteControlEnabled = false,
            remoteJsInjectionEnabled = false,
        )
    }

    fun duplicateProject(project: WebAppProjectEntity) {
        viewModelScope.launch {
            val copyName = "${project.appName} Copy"
            val copy = project.copy(
                id = UUID.randomUUID().toString(),
                appName = copyName,
                packageId = PackageIdValidator.deriveFromAppName(copyName),
                lastBuiltApkPath = "",
                lastBuiltAt = 0L,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            )
            projectDao.upsert(copy)
            _statusMessage.value = "Duplicated '${project.appName}'"
        }
    }

    fun openProject(project: WebAppProjectEntity) {
        _buildEvent.value = null
        _activeProject.value = project
    }

    fun closeWizard() {
        _activeProject.value = null
        _buildEvent.value = null
    }

    fun updateActiveProject(transform: (WebAppProjectEntity) -> WebAppProjectEntity) {
        val current = _activeProject.value ?: return
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        _activeProject.value = updated
        viewModelScope.launch { projectDao.upsert(updated) }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            projectDao.deleteById(id)
            File(context.filesDir, "webtoapp/bundles/$id").deleteRecursively()
        }
    }

    fun parseWebViewConfig(project: WebAppProjectEntity): WebViewBehaviorConfig =
        runCatching { json.decodeFromString<WebViewBehaviorConfig>(project.webViewConfigJson) }
            .getOrElse { WebViewBehaviorConfig() }

    fun parseNativeConfig(project: WebAppProjectEntity): NativeFeaturesConfig =
        runCatching { json.decodeFromString<NativeFeaturesConfig>(project.nativeFeaturesJson) }
            .getOrElse { NativeFeaturesConfig() }

    fun parseLinkRules(project: WebAppProjectEntity): LinkRulesConfig =
        runCatching { json.decodeFromString<LinkRulesConfig>(project.linkRulesJson) }
            .getOrElse { LinkRulesConfig() }

    fun encodeWebViewConfig(cfg: WebViewBehaviorConfig): String = json.encodeToString(cfg)
    fun encodeNativeConfig(cfg: NativeFeaturesConfig): String = json.encodeToString(cfg)
    fun encodeLinkRules(cfg: LinkRulesConfig): String = json.encodeToString(cfg)

    fun fetchUrlMetadata(rawUrl: String) {
        val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl.trim()
        } else {
            "https://${rawUrl.trim()}"
        }
        viewModelScope.launch {
            _isFetchingMeta.value = true
            try {
                val title = withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(normalized).header("User-Agent", "Mozilla/5.0").build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val html = resp.body?.string().orEmpty()
                        Jsoup.parse(html).title().trim().takeIf { it.isNotBlank() }
                    }
                }
                updateActiveProject { p ->
                    val newName = title?.take(32) ?: p.appName
                    p.copy(
                        sourceUrl = normalized,
                        appName = newName,
                        packageId = PackageIdValidator.deriveFromAppName(newName),
                    )
                }
            } catch (t: Throwable) {
                _statusMessage.value = "Could not fetch page title: ${t.message}"
            } finally {
                _isFetchingMeta.value = false
            }
        }
    }

    fun importLocalBundle(uri: Uri) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            try {
                val fileName = queryFileName(uri) ?: "bundle.html"
                val destDir = File(context.filesDir, "webtoapp/bundles/${project.id}").apply {
                    deleteRecursively()
                    mkdirs()
                }
                val destFile = File(destDir, fileName)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Unable to open selected file")
                }
                val isZip = fileName.lowercase().endsWith(".zip")
                updateActiveProject {
                    it.copy(
                        sourceMode = if (isZip) "HTML_ZIP" else "HTML_FILE",
                        localBundlePath = destFile.absolutePath,
                        entryFile = if (isZip) "index.html" else fileName,
                    )
                }
                _statusMessage.value = "Imported $fileName"
            } catch (t: Throwable) {
                _statusMessage.value = "Import failed: ${t.message}"
            }
        }
    }

    fun importIcon(uri: Uri) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            try {
                val iconsDir = File(context.filesDir, "webtoapp/icons").apply { mkdirs() }
                val dest = File(iconsDir, "${project.id}.png")
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Unable to open icon")
                }
                updateActiveProject { it.copy(iconPath = dest.absolutePath) }
            } catch (t: Throwable) {
                _statusMessage.value = "Icon import failed: ${t.message}"
            }
        }
    }

    fun exportDebugKeystore(destUri: Uri, password: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        signerService.exportDebugKeystore(out, password)
                    } ?: error("Cannot open destination")
                }
            }.onSuccess {
                _statusMessage.value = "Debug keystore (.p12) exported"
            }.onFailure {
                _statusMessage.value = "Export failed: ${it.message}"
            }
        }
    }

    fun importDebugKeystore(srcUri: Uri, password: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(srcUri)?.use { it.readBytes() }
                        ?: error("Cannot read keystore")
                    signerService.importDebugKeystore(bytes, password)
                }
            }.onSuccess {
                _statusMessage.value = "Debug keystore imported"
            }.onFailure {
                _statusMessage.value = "Import failed: ${it.message}"
            }
        }
    }

    fun importReleaseKeystore(srcUri: Uri, password: String, alias: String?) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(srcUri)?.use { it.readBytes() }
                        ?: error("Cannot read keystore")
                    signerService.importAndEncryptReleaseKeystore(bytes, password, alias)
                }
            }.onSuccess { aliases ->
                _statusMessage.value = "Release keystore encrypted (${aliases.joinToString()})"
            }.onFailure {
                _statusMessage.value = "Release keystore error: ${it.message}"
            }
        }
    }

    fun buildApk(useReleaseKey: Boolean, releasePassword: String, releaseAlias: String?) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            projectDao.upsert(project)
            val material = try {
                withContext(Dispatchers.IO) {
                    if (useReleaseKey) {
                        signerService.loadEncryptedReleaseSigningMaterial(releasePassword, releaseAlias)
                    } else {
                        signerService.getOrCreateDebugSigningMaterial()
                    }
                }
            } catch (t: Throwable) {
                _buildEvent.value = ApkBuildEvent.Failed(t.message ?: "Unable to unlock keystore")
                return@launch
            }

            builderEngine.buildApk(project, material).collect { ev ->
                _buildEvent.value = ev
                if (ev is ApkBuildEvent.Completed) {
                    updateActiveProject {
                        it.copy(
                            lastBuiltApkPath = ev.apkFile.absolutePath,
                            lastBuiltAt = System.currentTimeMillis(),
                        )
                    }
                    refreshDetectedApps()
                }
            }
        }
    }

    fun installApk(apkFile: File) {
        runCatching {
            if (!apkFile.exists()) {
                _statusMessage.value = "APK file not found; please rebuild"
                return
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }.onFailure { t ->
            _statusMessage.value = "Unable to launch installer: ${t.message}"
        }
    }

    fun exportStudioZip(destUri: Uri) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    studioExporter.exportProjectZip(project, out)
                } ?: error("Cannot open destination")
            }.onSuccess {
                _statusMessage.value = "Android Studio project exported (.zip)"
            }.onFailure {
                _statusMessage.value = "Export failed: ${it.message}"
            }
        }
    }

    fun pingRemoteApp(packageName: String) {
        viewModelScope.launch {
            _remoteStatus.value = remoteController.ping(packageName)
        }
    }

    fun createPairingIntent(packageName: String, revoke: Boolean = false): Intent =
        remoteController.createPairingIntent(packageName, revoke)

    fun sendRemoteCommand(packageName: String, method: String, arg: String? = null, extras: Bundle? = null) {
        viewModelScope.launch {
            remoteController.sendCommand(packageName, method, arg, extras)
                .onSuccess {
                    _statusMessage.value = "Sent '$method'"
                    pingRemoteApp(packageName)
                }
                .onFailure {
                    _statusMessage.value = it.message ?: "Remote command failed"
                }
        }
    }

    fun launchInstalledApp(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun uninstallInstalledApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }
}
