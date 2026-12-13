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
import com.frerox.toolz.data.webtoapp.BuildLogEntry
import com.frerox.toolz.data.webtoapp.BuildLogLevel
import com.frerox.toolz.data.webtoapp.LinkRulesConfig
import com.frerox.toolz.data.webtoapp.NativeFeaturesConfig
import com.frerox.toolz.data.webtoapp.PackageIdValidator
import com.frerox.toolz.data.webtoapp.WebAppPresetMode
import com.frerox.toolz.data.webtoapp.WebAppProjectDao
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebToAppBuildSettings
import com.frerox.toolz.data.webtoapp.WebViewBehaviorConfig
import com.frerox.toolz.data.webtoapp.WebsiteCompatibilityReport
import com.frerox.toolz.data.webtoapp.WebsiteDiagnostics
import com.frerox.toolz.data.webtoapp.build.ApkBuildEvent
import com.frerox.toolz.data.webtoapp.build.ApkBuilderEngine
import com.frerox.toolz.data.webtoapp.build.ApkSignerService
import com.frerox.toolz.data.webtoapp.build.StudioProjectExporter
import com.frerox.toolz.data.webtoapp.remote.DetectedWebApp
import com.frerox.toolz.data.webtoapp.remote.InstalledWebAppDetector
import com.frerox.toolz.data.webtoapp.remote.PrivilegedAccessStatus
import com.frerox.toolz.data.webtoapp.remote.RemoteAppStatus
import com.frerox.toolz.data.webtoapp.remote.WebAppPrivilegedManager
import com.frerox.toolz.data.webtoapp.remote.WebAppRemoteController
import com.frerox.toolz.data.webtoapp.workspace.WebFrameworkStarter
import com.frerox.toolz.data.webtoapp.workspace.WebWorkspaceManager
import com.frerox.toolz.data.webtoapp.workspace.WorkspaceFileItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    private val privilegedManager: WebAppPrivilegedManager,
    private val workspaceManager: WebWorkspaceManager,
    private val okHttpClient: OkHttpClient,
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val projects: StateFlow<List<WebAppProjectEntity>> = projectDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    init {
        viewModelScope.launch {
            projectDao.observeAll().first()
            _isLoaded.value = true
        }
    }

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

    private val _compatibilityReport = MutableStateFlow<WebsiteCompatibilityReport?>(null)
    val compatibilityReport: StateFlow<WebsiteCompatibilityReport?> = _compatibilityReport.asStateFlow()

    private val _isCheckingCompatibility = MutableStateFlow(false)
    val isCheckingCompatibility: StateFlow<Boolean> = _isCheckingCompatibility.asStateFlow()

    private val _buildLogs = MutableStateFlow<List<BuildLogEntry>>(emptyList())
    val buildLogs: StateFlow<List<BuildLogEntry>> = _buildLogs.asStateFlow()

    private val _dismissedUpdateIds = MutableStateFlow<Set<String>>(emptySet())
    val dismissedUpdateIds: StateFlow<Set<String>> = _dismissedUpdateIds.asStateFlow()

    fun dismissUpdatePrompt(projectId: String) {
        _dismissedUpdateIds.value = _dismissedUpdateIds.value + projectId
    }

    private val buildPrefs by lazy {
        context.getSharedPreferences("webtoapp_build_settings", Context.MODE_PRIVATE)
    }

    private val _buildSettings = MutableStateFlow(loadBuildSettings())
    val buildSettings: StateFlow<WebToAppBuildSettings> = _buildSettings.asStateFlow()

    private fun loadBuildSettings(): WebToAppBuildSettings {
        val raw = buildPrefs.getString("settings_json", null) ?: return WebToAppBuildSettings()
        return runCatching { json.decodeFromString<WebToAppBuildSettings>(raw) }
            .getOrElse { WebToAppBuildSettings() }
    }

    fun updateBuildSettings(transform: (WebToAppBuildSettings) -> WebToAppBuildSettings) {
        val updated = transform(_buildSettings.value).validated()
        _buildSettings.value = updated
        buildPrefs.edit().putString("settings_json", json.encodeToString(updated)).apply()
    }

    fun clearBuildLogs() {
        _buildLogs.value = emptyList()
    }

    private val _workspaceFiles = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
    val workspaceFiles: StateFlow<List<WorkspaceFileItem>> = _workspaceFiles.asStateFlow()

    private val _editorFilePath = MutableStateFlow<String?>(null)
    val editorFilePath: StateFlow<String?> = _editorFilePath.asStateFlow()

    private val _editorContent = MutableStateFlow("")
    val editorContent: StateFlow<String> = _editorContent.asStateFlow()

    private val _privilegedStatus = MutableStateFlow(privilegedManager.getStatus())
    val privilegedStatus: StateFlow<PrivilegedAccessStatus> = _privilegedStatus.asStateFlow()

    private var saveJob: Job? = null

    val isRemoteSupported: Boolean
        get() = remoteController.isSupportedOnDevice()

    // Session-scoped release password cache (in-memory only, never persisted)
    var sessionReleasePassword: String = ""
    var sessionReleaseAlias: String = ""

    private val _hasReleaseKeystore = MutableStateFlow(signerService.hasEncryptedReleaseKeystore())
    val hasReleaseKeystoreFlow: StateFlow<Boolean> = _hasReleaseKeystore.asStateFlow()

    fun hasReleaseKeystore(): Boolean = signerService.hasEncryptedReleaseKeystore()

    fun deleteReleaseKeystore() {
        signerService.deleteReleaseKeystore()
        sessionReleasePassword = ""
        sessionReleaseAlias = ""
        _hasReleaseKeystore.value = false
        _statusMessage.value = "Release keystore removed"
    }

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
                _hasReleaseKeystore.value = true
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

    fun refreshPrivilegedStatus() {
        _privilegedStatus.value = privilegedManager.getStatus()
    }

    fun requestShizukuPermission() {
        privilegedManager.requestShizukuPermission()
        refreshPrivilegedStatus()
    }

    fun installApkPrivileged(apkFile: File) {
        viewModelScope.launch {
            _statusMessage.value = "Installing silently…"
            privilegedManager.installApkPrivileged(apkFile)
                .onSuccess {
                    _statusMessage.value = it
                    refreshDetectedApps()
                }
                .onFailure {
                    _statusMessage.value = "Silent install failed: ${it.message}"
                }
        }
    }

    fun uninstallPrivileged(packageName: String) {
        viewModelScope.launch {
            privilegedManager.uninstallAppPrivileged(packageName)
                .onSuccess {
                    _statusMessage.value = it
                    refreshDetectedApps()
                }
                .onFailure { _statusMessage.value = it.message ?: "Silent uninstall failed" }
        }
    }

    fun forceStopApp(packageName: String) {
        viewModelScope.launch {
            privilegedManager.forceStopApp(packageName)
                .onSuccess { _statusMessage.value = it; pingRemoteApp(packageName) }
                .onFailure { _statusMessage.value = it.message ?: "Force-stop failed" }
        }
    }

    fun clearAppDataPrivileged(packageName: String) {
        viewModelScope.launch {
            privilegedManager.clearAppData(packageName)
                .onSuccess { _statusMessage.value = it; pingRemoteApp(packageName) }
                .onFailure { _statusMessage.value = it.message ?: "Clear data failed" }
        }
    }

    fun setAppPermissionPrivileged(packageName: String, permission: String, grant: Boolean) {
        viewModelScope.launch {
            privilegedManager.setPermission(packageName, permission, grant)
                .onSuccess { _statusMessage.value = it }
                .onFailure { _statusMessage.value = it.message ?: "Permission update failed" }
        }
    }

    fun getAppPermissionStates(packageName: String): Map<String, Boolean> =
        privilegedManager.getPermissionStates(packageName)

    val manageablePermissions: List<Pair<String, String>>
        get() = privilegedManager.manageablePermissions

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
            remoteControlEnabled = true,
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
        refreshWorkspaceFiles(project.id)
    }

    fun closeWizard() {
        _activeProject.value = null
        _buildEvent.value = null
        _editorFilePath.value = null
        _workspaceFiles.value = emptyList()
    }

    fun updateActiveProject(transform: (WebAppProjectEntity) -> WebAppProjectEntity) {
        val current = _activeProject.value ?: return
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        _activeProject.value = updated
        _dismissedUpdateIds.value = _dismissedUpdateIds.value - updated.id
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(300L)
            projectDao.upsert(updated)
        }
    }

    fun refreshWorkspaceFiles(projectId: String? = _activeProject.value?.id) {
        val id = projectId ?: return
        viewModelScope.launch {
            _workspaceFiles.value = workspaceManager.listFiles(id)
        }
    }

    fun workspaceDirFor(projectId: String): File = workspaceManager.workspaceDir(projectId)

    fun initFrameworkStarter(starter: WebFrameworkStarter) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val entry = workspaceManager.initializeFrameworkStarter(project.id, project.appName, starter)
            val dir = workspaceManager.workspaceDir(project.id)
            updateActiveProject {
                it.copy(
                    sourceMode = "HTML_ZIP",
                    localBundlePath = dir.absolutePath,
                    entryFile = entry,
                )
            }
            refreshWorkspaceFiles(project.id)
            _statusMessage.value = "Initialized ${starter.title} workspace"
        }
    }

    fun openFileInEditor(relativePath: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            _editorContent.value = workspaceManager.readFileText(project.id, relativePath)
            _editorFilePath.value = relativePath
        }
    }

    fun closeEditor() {
        _editorFilePath.value = null
    }

    fun saveEditorFile(relativePath: String, content: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            workspaceManager.writeFileText(project.id, relativePath, content)
            _editorContent.value = content
            refreshWorkspaceFiles(project.id)
            _statusMessage.value = "Saved $relativePath"
        }
    }

    fun createWorkspaceFile(relativePath: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                workspaceManager.createFile(project.id, relativePath)
            }.onSuccess {
                val dir = workspaceManager.workspaceDir(project.id)
                updateActiveProject { it.copy(sourceMode = "HTML_ZIP", localBundlePath = dir.absolutePath) }
                refreshWorkspaceFiles(project.id)
                openFileInEditor(relativePath.trim().trimStart('/'))
            }.onFailure {
                _statusMessage.value = it.message ?: "Failed to create file"
            }
        }
    }

    fun deleteWorkspaceFile(relativePath: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            workspaceManager.deleteFile(project.id, relativePath)
            if (_editorFilePath.value == relativePath) _editorFilePath.value = null
            val remaining = workspaceManager.listFiles(project.id)
            _workspaceFiles.value = remaining
            if (project.entryFile == relativePath) {
                val fallbackEntry = remaining
                    .firstOrNull { it.name.lowercase().endsWith(".html") || it.name.lowercase().endsWith(".htm") }
                    ?.relativePath ?: "index.html"
                updateActiveProject { it.copy(entryFile = fallbackEntry) }
            }
        }
    }

    fun pushFileToPairedApp(packageName: String, relativePath: String, content: String) {
        val extras = Bundle().apply { putString("text", content) }
        sendRemoteCommand(packageName, "push_file", relativePath, extras)
    }

    fun clearLiveFilesOnPairedApp(packageName: String) {
        sendRemoteCommand(packageName, "clear_live_files", null, null)
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            val existing = projectDao.getById(id)
            projectDao.deleteById(id)
            File(context.filesDir, "webtoapp/bundles/$id").deleteRecursively()
            File(context.filesDir, "webtoapp/icons/$id.png").delete()
            existing?.lastBuiltApkPath?.takeIf { it.isNotBlank() }?.let { File(it).delete() }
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
        val projectId = _activeProject.value?.id ?: "default"
        viewModelScope.launch {
            _isFetchingMeta.value = true
            try {
                val iconCacheDir = File(context.filesDir, "webtoapp_icons")
                val meta = withContext(Dispatchers.IO) {
                    WebsiteDiagnostics.fetchMetadataAndManifest(
                        client = okHttpClient,
                        rawUrl = rawUrl,
                        iconCacheDir = iconCacheDir,
                        projectId = projectId,
                    )
                }
                updateActiveProject { p ->
                    val newName = meta.title?.take(32) ?: p.appName
                    val currentBehavior = runCatching {
                        json.decodeFromString<WebViewBehaviorConfig>(p.webViewConfigJson)
                    }.getOrElse { WebViewBehaviorConfig() }
                    val updatedBehavior = if (meta.pwaDisplayMode != null) {
                        currentBehavior.copy(pwaDisplayMode = meta.pwaDisplayMode)
                    } else {
                        currentBehavior
                    }
                    p.copy(
                        sourceUrl = meta.normalizedUrl,
                        appName = newName,
                        packageId = PackageIdValidator.deriveFromAppName(newName),
                        iconPath = if ((p.iconPath.isBlank() || p.iconPath.contains("webtoapp_icons")) && !meta.savedIconPath.isNullOrBlank()) {
                            meta.savedIconPath
                        } else {
                            p.iconPath
                        },
                        primaryColorHex = meta.themeColorHex ?: p.primaryColorHex,
                        statusBarColorHex = meta.themeColorHex ?: p.statusBarColorHex,
                        splashColorHex = meta.splashColorHex ?: p.splashColorHex,
                        webViewConfigJson = encodeWebViewConfig(updatedBehavior),
                    )
                }
                val iconNote = if (meta.savedIconPath != null) " + favicon" else ""
                val pwaNote = if (meta.hasPwaManifest) " + PWA manifest" else ""
                _statusMessage.value = "Detected metadata$iconNote$pwaNote"
            } catch (t: Throwable) {
                _statusMessage.value = "Could not fetch site metadata: ${t.message}"
            } finally {
                _isFetchingMeta.value = false
            }
        }
    }

    fun checkWebsiteCompatibility(rawUrl: String) {
        if (rawUrl.isBlank()) return
        viewModelScope.launch {
            _isCheckingCompatibility.value = true
            try {
                val report = withContext(Dispatchers.IO) {
                    WebsiteDiagnostics.inspectCompatibility(okHttpClient, rawUrl)
                }
                _compatibilityReport.value = report
            } catch (t: Throwable) {
                _statusMessage.value = "Compatibility check failed: ${t.message}"
            } finally {
                _isCheckingCompatibility.value = false
            }
        }
    }

    fun dismissCompatibilityReport() {
        _compatibilityReport.value = null
    }

    fun importLocalBundle(uri: Uri, replaceAll: Boolean = true) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            try {
                val entry = workspaceManager.importIntoWorkspace(project.id, uri, replaceAll)
                val dir = workspaceManager.workspaceDir(project.id)
                updateActiveProject {
                    it.copy(
                        sourceMode = "HTML_ZIP",
                        localBundlePath = dir.absolutePath,
                        entryFile = if (replaceAll) entry else it.entryFile,
                    )
                }
                refreshWorkspaceFiles(project.id)
                _statusMessage.value = "Imported into workspace"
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
                val tmp = File(context.cacheDir, "icon_raw_${project.id}")
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Unable to open icon")

                    val rawBmp = android.graphics.BitmapFactory.decodeFile(tmp.absolutePath)
                        ?: error("Unsupported image format")
                    val orientation = runCatching {
                        androidx.exifinterface.media.ExifInterface(tmp.absolutePath).getAttributeInt(
                            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL,
                        )
                    }.getOrDefault(androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL)

                    val matrix = android.graphics.Matrix()
                    when (orientation) {
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
                    }
                    val upright = if (!matrix.isIdentity) {
                        android.graphics.Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                    } else rawBmp

                    val maxDim = 512
                    val finalBmp = if (upright.width > maxDim || upright.height > maxDim) {
                        val scale = minOf(maxDim.toFloat() / upright.width, maxDim.toFloat() / upright.height)
                        android.graphics.Bitmap.createScaledBitmap(
                            upright,
                            (upright.width * scale).toInt().coerceAtLeast(1),
                            (upright.height * scale).toInt().coerceAtLeast(1),
                            true,
                        )
                    } else upright

                    dest.outputStream().use { out ->
                        finalBmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                    }
                    tmp.delete()
                }
                // Reset any previous manual rotation/flip when importing a new icon
                val wv = parseWebViewConfig(project).copy(iconRotationDeg = 0, iconFlipH = false)
                updateActiveProject {
                    it.copy(
                        iconPath = dest.absolutePath,
                        webViewConfigJson = encodeWebViewConfig(wv),
                    )
                }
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
                _hasReleaseKeystore.value = true
                _statusMessage.value = "Release keystore encrypted (${aliases.joinToString()})"
            }.onFailure {
                _statusMessage.value = "Release keystore error: ${it.message}"
            }
        }
    }

    fun exportReleaseKeystore(destUri: Uri, password: String, alias: String?) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        signerService.exportReleaseKeystore(out, password, alias)
                    } ?: error("Cannot open destination")
                }
            }.onSuccess {
                _statusMessage.value = "Release keystore (.p12) exported"
            }.onFailure {
                _statusMessage.value = "Export failed: ${it.message}"
            }
        }
    }

    fun buildApk(useReleaseKey: Boolean, releasePassword: String, releaseAlias: String?) {
        val initialProject = _activeProject.value ?: return
        val settings = _buildSettings.value
        val project = if (settings.autoBumpVersionCodeOnRebuild && initialProject.lastBuiltAt > 0L) {
            initialProject.copy(versionCode = initialProject.versionCode + 1)
        } else {
            initialProject
        }
        if (project != initialProject) {
            _activeProject.value = project
        }
        _buildLogs.value = emptyList()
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
                val msg = t.message ?: "Unable to unlock keystore"
                _buildLogs.value = _buildLogs.value + BuildLogEntry(
                    level = BuildLogLevel.ERROR,
                    stage = "KEYSTORE",
                    message = msg,
                )
                _buildEvent.value = ApkBuildEvent.Failed(msg)
                return@launch
            }

            builderEngine.buildApk(
                project = project,
                signingMaterial = material,
                minSdkVersion = settings.minSdk,
                targetSdkVersion = settings.targetSdk,
            ).collect { ev ->
                if (ev is ApkBuildEvent.Log) {
                    _buildLogs.value = _buildLogs.value + ev.entry
                    return@collect
                }
                _buildEvent.value = ev
                if (ev is ApkBuildEvent.Completed) {
                    updateActiveProject {
                        it.copy(
                            lastBuiltApkPath = ev.apkFile.absolutePath,
                            lastBuiltApkSizeBytes = ev.sizeBytes,
                            lastBuiltAt = System.currentTimeMillis(),
                        )
                    }
                    refreshDetectedApps()
                    if (settings.autoInstallAfterBuild) {
                        if (_privilegedStatus.value.isPrivilegedReady) {
                            installApkPrivileged(ev.apkFile)
                        } else {
                            installApk(ev.apkFile)
                        }
                    }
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

    fun shareApk(apkFile: File) {
        runCatching {
            if (!apkFile.exists()) {
                _statusMessage.value = "APK file not found; please rebuild"
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share ${apkFile.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure { t ->
            _statusMessage.value = "Share failed: ${t.message}"
        }
    }

    fun copyApkPath(apkFile: File) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("APK Path", apkFile.absolutePath))
        _statusMessage.value = "Copied path: ${apkFile.absolutePath}"
    }

    fun openApkInFileManager(apkFile: File) {
        viewModelScope.launch {
            runCatching {
                if (!apkFile.exists()) error("APK file not found; please rebuild")
                withContext(Dispatchers.IO) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        val values = android.content.ContentValues().apply {
                            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, apkFile.name)
                            put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                            put(
                                android.provider.MediaStore.Downloads.RELATIVE_PATH,
                                "${android.os.Environment.DIRECTORY_DOWNLOADS}/Toolz/WebToApp",
                            )
                        }
                        val resolver = context.contentResolver
                        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: error("Unable to save to Downloads")
                        resolver.openOutputStream(uri)?.use { out ->
                            apkFile.inputStream().use { input -> input.copyTo(out) }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val downloadsDir = java.io.File(
                            android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_DOWNLOADS,
                            ),
                            "Toolz/WebToApp",
                        )
                        downloadsDir.mkdirs()
                        val dest = java.io.File(downloadsDir, apkFile.name)
                        apkFile.copyTo(dest, overwrite = true)
                    }
                }
                val viewDownloads = Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewDownloads)
                _statusMessage.value = "Saved to Downloads/Toolz/WebToApp/${apkFile.name}"
            }.onFailure { t ->
                _statusMessage.value = "Unable to open Files: ${t.message}"
            }
        }
    }

    fun exportStudioZip(destUri: Uri) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    studioExporter.exportProjectZip(project, out, _buildSettings.value)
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
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            _statusMessage.value = "App is not installed or has no launcher activity"
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { _statusMessage.value = "Unable to launch app: ${it.message}" }
    }

    fun uninstallInstalledApp(packageName: String) {
        val deleteIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(deleteIntent)
        }.onFailure {
            val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(detailsIntent) }
                .onFailure { err -> _statusMessage.value = "Unable to open uninstaller: ${err.message}" }
        }
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }
}
