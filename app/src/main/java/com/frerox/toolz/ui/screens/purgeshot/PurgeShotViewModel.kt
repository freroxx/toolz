/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.ui.screens.purgeshot

import android.content.Context
import kotlinx.coroutines.flow.asStateFlow
import com.frerox.toolz.R
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.purgeshot.PurgeShotEntity
import com.frerox.toolz.data.purgeshot.PurgeShotPermissionHelper
import com.frerox.toolz.data.purgeshot.PurgeShotPreset
import com.frerox.toolz.data.purgeshot.PurgeShotRepository
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.purgeshot.PurgeShotUtils
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.service.PurgeShotService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

@HiltViewModel
class PurgeShotViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PurgeShotRepository,
    private val settingsRepository: SettingsRepository,
    private val dao: com.frerox.toolz.data.purgeshot.PurgeShotDao,
    private val shizukuExecutor: com.frerox.toolz.util.shizuku.ShizukuShellExecutor,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {

    private val _shizukuAuthorized = MutableStateFlow(com.frerox.toolz.util.shizuku.ShizukuHelper.isAuthorized())
    val shizukuAuthorized: StateFlow<Boolean> = _shizukuAuthorized

    // DEV-SPOOF: the SYSTEM sandbox reads as off and stops the real service.
    // PurgeShot deletes files, so the sandbox must never arm it for real.
    val enabled = combine(
        settingsRepository.purgeShotEnabled,
        gate.active(com.frerox.toolz.data.developer.DevToolId.SYSTEM),
    ) { real, spoofed -> real && !spoofed }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        viewModelScope.launch {
            gate.active(com.frerox.toolz.data.developer.DevToolId.SYSTEM).collect { spoofed ->
                if (spoofed) {
                    stopService()
                    android.util.Log.w("DevSpoof", "PurgeShot sandbox active — real service stopped, deletion disarmed")
                }
            }
        }
    }
    val smartAuto = settingsRepository.purgeShotSmartAuto.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val autoDurationMs = settingsRepository.purgeShotAutoDuration.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 15 * 60_000L)
    val notificationsEnabled = settingsRepository.purgeShotNotificationsEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val strictMode = settingsRepository.purgeShotStrictMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val pendingCount = repository.pendingCountFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingQueue: StateFlow<List<PurgeShotEntity>> = repository.pendingFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allQueue: StateFlow<List<PurgeShotEntity>> = repository.allFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Custom presets — Auto sentinel resolved to live autoDuration (so Auto button always reflects setting)
    val activePresets: StateFlow<List<PurgeShotPreset>> = combine(
        settingsRepository.purgeShotCustomPresets,
        autoDurationMs
    ) { json, autoDur ->
        val base = parsePresetsJson(json) ?: PurgeShotPreset.defaults()
        base.take(6).map { p ->
            if (p.label.equals("Auto", ignoreCase = true) || p.durationMillis == PurgeShotPreset.AUTO_SENTINEL) {
                p.copy(durationMillis = autoDur, iconName = "auto_awesome")
            } else p
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PurgeShotPreset.defaults().map {
        if (it.label == "Auto") it.copy(durationMillis = 15 * 60_000L) else it
    })

    val allOptions: List<PurgeShotPreset> = PurgeShotPreset.allOptions()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _startError = MutableStateFlow<String?>(null)
    val startError: StateFlow<String?> = _startError.asStateFlow()

    fun consumeStartError() {
        _startError.value = null
    }

    // Polished stats — computed from queues (10x: storage saved, next purge, deleted count).
    // EXPIRED rows are files that are gone (deleted outside Toolz or already
    // missing), so they count toward "cleaned" too.
    val totalDeleted: StateFlow<Int> = allQueue.map { list ->
        list.count { it.status == PurgeShotEntity.STATUS_DELETED || it.status == PurgeShotEntity.STATUS_EXPIRED }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val nextPurgeEntity: StateFlow<PurgeShotEntity?> = pendingQueue.map { it.minByOrNull { e -> e.scheduledDeleteAtMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Approximate storage (avg 2.8 MB per screenshot) + live size query for accuracy when possible
    // Fixed: run MediaStore query on IO dispatcher, not Main (was blocking UI via WhileSubscribed map)
    val estimatedPendingBytes: StateFlow<Long> = pendingQueue.map { list ->
        var sum = 0L
        for (e in list) {
            val sz = queryMediaSize(e.fileUriString) ?: 2_800_000L
            sum += sz
        }
        sum
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val estimatedSavedBytes: StateFlow<Long> = allQueue.map { list ->
        val deleted = list.filter {
            it.status == PurgeShotEntity.STATUS_DELETED || it.status == PurgeShotEntity.STATUS_EXPIRED
        }
        var sum = 0L
        for (e in deleted) {
            val sz = queryMediaSize(e.fileUriString) ?: 2_800_000L
            sum += sz
        }
        sum
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    // Undo stack — last cancelled item within 5s window
    private var lastUndone: PurgeShotEntity? = null
    private val _undoAvailable = MutableStateFlow<PurgeShotEntity?>(null)
    val undoAvailable: StateFlow<PurgeShotEntity?> = _undoAvailable

    /** Number of queued screenshots found already deleted, shown once as a snackbar. */
    private val _reconciledMissing = MutableStateFlow(0)
    val reconciledMissing: StateFlow<Int> = _reconciledMissing

    // DEV-SPOOF: while sandboxed every mutating/deleting entry point below is
    // blocked. PurgeShot deletes real files and arms WorkManager/Alarm jobs
    // straight from the repository, so stopping the service alone is not enough.
    private fun systemSandboxed(): Boolean = gate.sandboxed(DevToolId.SYSTEM)

    private fun blockedBySandbox(op: String): Boolean {
        if (!systemSandboxed()) return false
        android.util.Log.w("DevSpoof", "PurgeShot sandbox active — $op ignored, nothing deleted/armed")
        return true
    }

    init {
        viewModelScope.launch {
            // DEV-SPOOF: restore/reschedule/reconcile write real DB + re-arm
            // deletion work — skip while sandboxed.
            if (!systemSandboxed()) {
                repository.ensureRestoredAndRescheduled()
                val missing = repository.reconcilePending()
                if (missing > 0) _reconciledMissing.value = missing
            }
        }
        // If Shizuku is authorized on start, automatically force all permissions
        if (!systemSandboxed() && com.frerox.toolz.util.shizuku.ShizukuHelper.isAuthorized()) {
            forceGrantAllPermissionsViaShizuku()
        }
        // Auto-start/stop service based on enabled
        viewModelScope.launch {
            enabled.collect { isEnabled ->
                if (isEnabled) {
                    if (com.frerox.toolz.util.shizuku.ShizukuHelper.isAuthorized()) {
                        forceGrantAllPermissionsViaShizuku()
                    }
                    startService()
                } else stopService()
            }
        }
    }

    fun refreshShizukuStatus(onComplete: (Boolean) -> Unit = {}) {
        val authorized = com.frerox.toolz.util.shizuku.ShizukuHelper.isAuthorized()
        _shizukuAuthorized.value = authorized
        if (systemSandboxed()) {
            android.util.Log.w("DevSpoof", "PurgeShot sandbox active — Shizuku grant skipped")
            onComplete(false)
            return
        }
        if (authorized) {
            forceGrantAllPermissionsViaShizuku(onComplete)
        } else {
            onComplete(false)
        }
    }

    fun forceGrantAllPermissionsViaShizuku(onResult: (Boolean) -> Unit = {}) {
        if (blockedBySandbox("forceGrantAllPermissionsViaShizuku")) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val ok = PurgeShotPermissionHelper.forceAllPermissionsViaShizuku(context, shizukuExecutor)
            _shizukuAuthorized.value = com.frerox.toolz.util.shizuku.ShizukuHelper.isAuthorized()
            onResult(ok)
        }
    }

    fun hasAllFilesAccess(): Boolean = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        android.os.Environment.isExternalStorageManager()
    } else true

    fun setEnabled(value: Boolean) {
        if (value && gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SYSTEM)) {
            android.util.Log.w("DevSpoof", "PurgeShot sandbox active — enable ignored, nothing armed")
            return
        }
        viewModelScope.launch {
            settingsRepository.setPurgeShotEnabled(value)
            if (value) {
                if (com.frerox.toolz.util.shizuku.ShizukuHelper.isAuthorized()) {
                    forceGrantAllPermissionsViaShizuku()
                }
                startService()
            } else stopService()
        }
    }

    fun setSmartAuto(value: Boolean) {
        viewModelScope.launch { settingsRepository.setPurgeShotSmartAuto(value) }
    }

    fun setAutoDuration(duration: Long) {
        viewModelScope.launch { settingsRepository.setPurgeShotAutoDuration(duration) }
    }

    fun saveCustomPresets(presets: List<PurgeShotPreset>) {
        val capped = presets.take(6)
        viewModelScope.launch {
            val json = presetsToJson(capped)
            settingsRepository.setPurgeShotCustomPresets(json)
        }
    }

    fun cancelEntry(id: Long) {
        if (blockedBySandbox("cancelEntry")) return
        viewModelScope.launch {
            val entity = dao.getById(id)
            lastUndone = entity
            _undoAvailable.value = entity
            repository.cancel(id)
            // Auto-clear undo after 5s
            kotlinx.coroutines.delay(5000)
            if (_undoAvailable.value?.id == id) _undoAvailable.value = null
        }
    }

    fun undoCancel() {
        if (blockedBySandbox("undoCancel")) return
        val e = _undoAvailable.value ?: lastUndone ?: return
        viewModelScope.launch {
            _undoAvailable.value = null
            // Re-enqueue with same duration but new schedule (fresh timer)
            val uri = android.net.Uri.parse(e.fileUriString)
            repository.enqueue(uri, e.displayName, e.durationMillis, e.durationLabel, e.filePath)
        }
    }

    fun deleteNow(id: Long) {
        if (blockedBySandbox("deleteNow")) return
        viewModelScope.launch { repository.deleteNow(id) }
    }

    fun clearAllPending() {
        if (blockedBySandbox("clearAllPending")) return
        viewModelScope.launch { repository.clearPending() }
    }

    fun extendEntry(id: Long, extraMillis: Long) {
        if (blockedBySandbox("extendEntry")) return
        viewModelScope.launch {
            val e = dao.getById(id) ?: return@launch
            val newDelay = (e.scheduledDeleteAtMs - System.currentTimeMillis()) + extraMillis
            if (newDelay <= 0) return@launch
            // Cancel and re-enqueue with extended duration
            repository.cancel(id)
            val uri = android.net.Uri.parse(e.fileUriString)
            val newDuration = e.durationMillis + extraMillis
            val label = formatDurationLabel(newDuration)
            repository.enqueue(uri, e.displayName, newDuration.coerceAtMost(30L * 24 * 60 * 60 * 1000L), label, e.filePath)
        }
    }

    fun setNotificationsEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.setPurgeShotNotificationsEnabled(value) }
    }

    fun setStrictMode(value: Boolean) {
        viewModelScope.launch { settingsRepository.setPurgeShotStrictMode(value) }
    }

    /**
     * Re-checks queued files against the filesystem. Called when the screen
     * resumes so deleting a screenshot from the gallery immediately updates the
     * queue instead of leaving a countdown for a missing file.
     */
    fun reconcileNow() {
        if (blockedBySandbox("reconcileNow")) return
        viewModelScope.launch {
            val missing = repository.reconcilePending()
            if (missing > 0) _reconciledMissing.value = missing
        }
    }

    /** Consumes the "already deleted outside Toolz" notice after showing it. */
    fun acknowledgeReconciledMissing() {
        _reconciledMissing.value = 0
    }

    fun enqueueForPopup(uriStr: String?, displayName: String, path: String?, duration: Long, label: String) {
        if (blockedBySandbox("enqueueForPopup")) return
        if (uriStr == null) return
        viewModelScope.launch {
            val uri = Uri.parse(uriStr)
            repository.enqueue(uri, displayName, duration, label, path)
        }
    }

    fun enqueueMultiple(
        uris: List<String>,
        names: List<String>,
        paths: List<String?>,
        duration: Long,
        label: String,
        onComplete: ((List<PurgeShotEntity>) -> Unit)? = null
    ) {
        if (blockedBySandbox("enqueueMultiple")) {
            onComplete?.invoke(emptyList())
            return
        }
        val items = uris.mapIndexed { idx, uriStr ->
            Triple(Uri.parse(uriStr), names.getOrElse(idx) { "Screenshot_${idx + 1}" }, paths.getOrNull(idx))
        }
        repository.enqueueMultipleAsync(items, duration, label, onComplete)
    }

    fun deleteUriNow(uriStr: String, path: String? = null) {
        if (blockedBySandbox("deleteUriNow")) return
        val items = listOf(Pair(Uri.parse(uriStr), path))
        repository.deleteMultipleFilesAsync(items)
    }

    fun deleteMultiple(
        uris: List<String>,
        paths: List<String?>,
        onComplete: ((Int) -> Unit)? = null
    ) {
        if (blockedBySandbox("deleteMultiple")) {
            onComplete?.invoke(0)
            return
        }
        val items = uris.mapIndexed { idx, uriStr ->
            Pair(Uri.parse(uriStr), paths.getOrNull(idx))
        }
        repository.deleteMultipleFilesAsync(items, onComplete)
    }

    // Debug only — gated behind BuildConfig.DEBUG to avoid leaking dummy queue entries in release
    fun debugEnqueueDummy() {
        if (!com.frerox.toolz.BuildConfig.DEBUG) return
        if (blockedBySandbox("debugEnqueueDummy")) return
        viewModelScope.launch {
            val uri = Uri.parse("content://media/external/images/media/999999")
            repository.enqueue(uri, "Screenshot_debug_${System.currentTimeMillis()}.jpg", 60_000L, "1 min", null)
        }
    }

    private fun startService() {
        if (blockedBySandbox("startService")) return
        try {
            val svc = Intent(context, PurgeShotService::class.java).apply { action = PurgeShotService.ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(svc) else context.startService(svc)
            _startError.value = null
        } catch (e: Exception) {
            android.util.Log.e("PurgeShotVM", "startService failed", e)
            _startError.value = context.getString(R.string.st_PurgeShot_service_failed)
        }
    }

    private fun stopService() {
        try {
            val svc = Intent(context, PurgeShotService::class.java).apply { action = PurgeShotService.ACTION_STOP }
            context.startService(svc)
        } catch (_: Exception) {}
    }

    private fun queryMediaSize(uriStr: String): Long? = try {
        val uri = android.net.Uri.parse(uriStr)
        context.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(android.provider.MediaStore.MediaColumns.SIZE)
                if (idx != -1) c.getLong(idx).takeIf { it > 0 } else null
            } else null
        }
    } catch (_: Exception) { null }

    private fun formatDurationLabel(millis: Long): String = PurgeShotUtils.formatDurationLabel(millis)

    // --- JSON helpers for presets (max 6 buttons, entirely customizable) ---
    private fun presetsToJson(presets: List<PurgeShotPreset>): String {
        val arr = JSONArray()
        for (p in presets) {
            val o = JSONObject()
            o.put("label", p.label)
            o.put("duration", p.durationMillis)
            o.put("icon", p.iconName)
            arr.put(o)
        }
        return arr.toString()
    }

    private fun parsePresetsJson(json: String?): List<PurgeShotPreset>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<PurgeShotPreset>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    PurgeShotPreset(
                        label = o.getString("label"),
                        durationMillis = o.getLong("duration"),
                        iconName = o.optString("icon", "timer")
                    )
                )
            }
            if (list.isEmpty()) null else list.take(6)
        } catch (_: Exception) { null }
    }
}
