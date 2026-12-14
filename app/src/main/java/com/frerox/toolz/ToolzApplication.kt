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

package com.frerox.toolz

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.NetworkType
import com.frerox.toolz.worker.WhisperLocalCleanupWorker
import com.frerox.toolz.worker.WhisperDeliveryWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import java.util.concurrent.TimeUnit
import com.frerox.toolz.util.network.AdBlockManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class ToolzApplication : Application(), Configuration.Provider {

    companion object {
        private val _isFocused = MutableStateFlow(false)
        val isFocused: StateFlow<Boolean> = _isFocused

        fun setFocused(focused: Boolean) {
            _isFocused.value = focused
        }
    }

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var adBlockManager: AdBlockManager

    @Inject
    lateinit var dohClientFactory: com.frerox.toolz.data.search.dns.DohClientFactory

    @Inject
    lateinit var musicRepository: com.frerox.toolz.data.music.MusicRepository

    @Inject
    lateinit var settingsRepository: com.frerox.toolz.data.settings.SettingsRepository

    @Inject
    lateinit var purgeShotRepository: com.frerox.toolz.data.purgeshot.PurgeShotRepository

    @Inject
    lateinit var shizukuWatcher: com.frerox.toolz.service.PurgeShotShizukuWatcher

    @Inject
    lateinit var aiCatalogRepository: com.frerox.toolz.data.ai.AiCatalogRepository

    @Inject
    lateinit var launcherIconManager: com.frerox.toolz.data.skin.LauncherIconManager

    @Inject
    lateinit var shizukuShellExecutor: com.frerox.toolz.util.shizuku.ShizukuShellExecutor

    // App-scoped Whisper realtime/notification lanes. Starting here keeps
    // notifications alive even when no Whisper screen is composed.
    @Inject
    lateinit var whisperNotificationMonitor: com.frerox.toolz.data.whisper.WhisperNotificationMonitor

    private val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Always-on crash capture: independent of Developer Mode, installed
        // before any other startup work so even early failures are recorded.
        com.frerox.toolz.data.developer.FastReportStore.installCrashHandler(this)
        // Initialize Sui (Magisk/KernelSU/APatch Shizuku-in-system_server) early
        // so Shizuku.pingBinder() works on rooted Sui devices without the manager APK.
        com.frerox.toolz.util.shizuku.ShizukuHelper.init(this)
        // The new standard for SQLCipher 4.6.1+ is a direct native load
        System.loadLibrary("sqlcipher")
        // Reliable foreground tracking (replaces single-Activity focus flag).
        ToolzForegroundTracker.register(this)
        // P0-09: ensure live observer unregisters on low memory to avoid leak
        registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
                    runCatching { musicRepository.stopLiveObserver() }
                }
            }
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
            override fun onLowMemory() { runCatching { musicRepository.stopLiveObserver() } }
        })
        runCatching {
            val youtubeDl = Class.forName("com.yausername.youtubedl_android.YoutubeDL")
                .getMethod("getInstance")
                .invoke(null)
            youtubeDl.javaClass.getMethod("init", android.content.Context::class.java)
                .invoke(youtubeDl, this)
        }.onFailure {
            android.util.Log.w("ToolzApplication", "yt-dlp initialization failed; extractor fallback remains available", it)
        }
        scheduleWhisperLocalCleanup()
        scheduleWhisperDelivery()
        scheduleHealthConnectSync()
        // Idempotent: the hub also calls start(), so notifications survive a
        // screen teardown without ever double-subscribing the inbox channel.
        whisperNotificationMonitor.start()
        schedulePurgeShotReschedule()
        scheduleBatterySamples()
        runCatching { com.frerox.toolz.worker.LivingFramesWatchdogWorker.scheduleReconcile(this) }
        com.frerox.toolz.worker.ClipboardCleanupWorker.schedule(this)
        // Keep ShizukuHelper.masterEnabled synced with Settings → Shizuku, Sui & Root.
        appScope.launch {
            settingsRepository.privilegedMasterEnabled.collect { master ->
                com.frerox.toolz.util.shizuku.ShizukuHelper.masterEnabled = master
                if (!master) {
                    try { shizukuWatcher.stop() } catch (_: Exception) {}
                } else {
                    try {
                        if (settingsRepository.purgeShotEnabled.first()) {
                            shizukuWatcher.start()
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        // Start ClipboardService on app launch whenever monitoring is enabled
        // and Shizuku is authorized. Shizuku is required for background
        // capture: it is the only path that reads as the shell user.
        appScope.launch {
            try {
                val monitoring = settingsRepository.clipboardMonitoringEnabled.first()
                if (monitoring &&
                    com.frerox.toolz.data.clipboard.ClipboardGate.canCaptureInBackground(this@ToolzApplication)
                ) {
                    com.frerox.toolz.service.ClipboardService.startIfNeeded(this@ToolzApplication)
                }
            } catch (_: Exception) {}
        }
        appScope.launch {
            com.frerox.toolz.util.shizuku.ShizukuHelper.authorizedState.collect { authorized ->
                if (authorized) {
                    try {
                        val monitoring = settingsRepository.clipboardMonitoringEnabled.first()
                        if (monitoring) {
                            com.frerox.toolz.service.ClipboardService.startIfNeeded(this@ToolzApplication)
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        // Re-assert the persisted launcher icon (survives reboot + app update,
        // which reset component enabled states). Liquid Glass uses its own
        // launcher alias and must win over the in-app preset so the icon applied
        // before a restart survives the restart.
        appScope.launch {
            try {
                val liquidGlass = try { settingsRepository.liquidGlassModeEnabled.first() } catch (_: Exception) { false }
                val preset = if (liquidGlass) com.frerox.toolz.data.skin.IconCatalog.LIQUID_GLASS_ID
                    else settingsRepository.appIconPresetId.first()
                val shape = try { settingsRepository.appIconShape.first() } catch (_: Exception) { null }
                // A custom photo has no manifest alias: routing it through
                // ensureApplied resolved it to the default preset and overwrote
                // the toolz_icon mirror, so photo art vanished after one restart.
                if (!liquidGlass && preset == com.frerox.toolz.data.skin.IconCatalog.CUSTOM_ID) {
                    launcherIconManager.applyCustomPhoto(shape)
                } else {
                    launcherIconManager.ensureApplied(preset, shape)
                }
            } catch (_: Exception) { }
        }
        // Widget generated previews (API 35+, rate-limited, non-fatal).
        // App-level publish covers cold starts where MainActivity never runs
        // before the user opens the widget picker (reboot, update, restore).
        appScope.launch {
            try {
                com.frerox.toolz.widget.ui.WidgetPreviewsPublisher.publishAll(this@ToolzApplication)
            } catch (_: Exception) { }
        }
        // Screen Time widget removed — no periodic widget work. Any orphaned
        // ScreenTimeWidgetRefresh work from older installs is cancelled once.
        try {
            androidx.work.WorkManager.getInstance(this)
                .cancelUniqueWork("ScreenTimeWidgetRefresh")
        } catch (_: Exception) {}
        // Warm the search DNS client at startup so the user's first search doesn't pay the
        // DoH bootstrap cost (blocking InetAddress bootstrap + DataStore reads) mid-query.
        appScope.launch {
            try { dohClientFactory.getClient() } catch (e: Exception) {
                android.util.Log.w("ToolzApplication", "DoH warmup failed; first search will build it lazily", e)
            }
        }
        // AI model catalog: install last cached payload instantly, refresh
        // from the server when stale. Offline/first-launch falls back to
        // the bundled tables in AiSettingsHelper — identical behavior.
        appScope.launch {
            try { aiCatalogRepository.warmup() } catch (e: Exception) {
                android.util.Log.w("ToolzApplication", "AI catalog warmup failed; bundled tables apply", e)
            }
        }
        // PurgeShot: ensure it works outside Toolz — start observer service + JobScheduler trigger + Shizuku watcher
        appScope.launch {
            try {
                purgeShotRepository.ensureRestoredAndRescheduled()
                val enabled = settingsRepository.purgeShotEnabled.first()
                if (enabled) {
                    val svc = android.content.Intent(this@ToolzApplication, com.frerox.toolz.service.PurgeShotService::class.java).apply {
                        action = com.frerox.toolz.service.PurgeShotService.ACTION_START
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
                    com.frerox.toolz.service.PurgeShotObserverJobService.schedule(this@ToolzApplication)
                    // Shizuku privileged watcher — survives even when app process observer dies
                    try { shizukuWatcher.start() } catch (_: Exception) {}
                } else {
                    com.frerox.toolz.service.PurgeShotObserverJobService.cancel(this@ToolzApplication)
                    try { shizukuWatcher.stop() } catch (_: Exception) {}
                    // Also cancel periodic maintenance workers if disabled
                    WorkManager.getInstance(this@ToolzApplication).cancelUniqueWork("PurgeShotReschedule")
                    WorkManager.getInstance(this@ToolzApplication).cancelUniqueWork("PurgeShotDetect")
                }
            } catch (e: Exception) {
                android.util.Log.w("ToolzApplication", "PurgeShot init failed", e)
            }
        }
        // Keep PurgeShot observer alive: react to enabled toggle (also handled in MainActivity, but app-level is authoritative outside)
        appScope.launch {
            settingsRepository.purgeShotEnabled.collect { enabled ->
                if (enabled) {
                    val svc = android.content.Intent(this@ToolzApplication, com.frerox.toolz.service.PurgeShotService::class.java).apply {
                        action = com.frerox.toolz.service.PurgeShotService.ACTION_START
                    }
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) startForegroundService(svc) else startService(svc)
                    } catch (_: Exception) {}
                    com.frerox.toolz.service.PurgeShotObserverJobService.schedule(this@ToolzApplication)
                    try { shizukuWatcher.start() } catch (_: Exception) {}
                } else {
                    try {
                        val svc = android.content.Intent(this@ToolzApplication, com.frerox.toolz.service.PurgeShotService::class.java).apply {
                            action = com.frerox.toolz.service.PurgeShotService.ACTION_STOP
                        }
                        startService(svc)
                    } catch (_: Exception) {}
                    com.frerox.toolz.service.PurgeShotObserverJobService.cancel(this@ToolzApplication)
                    try { shizukuWatcher.stop() } catch (_: Exception) {}
                    WorkManager.getInstance(this@ToolzApplication).cancelUniqueWork("PurgeShotReschedule")
                    WorkManager.getInstance(this@ToolzApplication).cancelUniqueWork("PurgeShotDetect")
                }
            }
        }
    }

    private fun scheduleWhisperLocalCleanup() {
        val request = PeriodicWorkRequestBuilder<WhisperLocalCleanupWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "WhisperLocalCleanup",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private fun scheduleWhisperDelivery() {
        val request = PeriodicWorkRequestBuilder<WhisperDeliveryWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "WhisperEncryptedDelivery",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private fun schedulePurgeShotReschedule() {
        val request = PeriodicWorkRequestBuilder<com.frerox.toolz.worker.PurgeShotRescheduleWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "PurgeShotReschedule",
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
        // Poll for missed screenshots every 15 min — backup for OEMs where JobScheduler / observer dies outside Toolz
        // UPDATE ensures the periodic work survives app updates and policy changes; KEEP would silently retain stale interval.
        val detect = PeriodicWorkRequestBuilder<com.frerox.toolz.worker.PurgeShotDetectWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "PurgeShotDetect",
            ExistingPeriodicWorkPolicy.UPDATE,
            detect,
        )
    }

    private fun scheduleHealthConnectSync() {
        // Daily completed-days sync; the worker itself no-ops unless the user
        // enabled Health Connect sync in Step Counter settings.
        val request = PeriodicWorkRequestBuilder<com.frerox.toolz.worker.HealthConnectSyncWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "HealthConnectStepsSync",
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    private fun scheduleBatterySamples() {
        val request = PeriodicWorkRequestBuilder<com.frerox.toolz.worker.BatterySampleWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "BatterySamples",
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
