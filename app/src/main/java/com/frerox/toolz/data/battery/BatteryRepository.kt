/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.data.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofParams
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private val Context.batteryLearnedDataStore by preferencesDataStore(name = "battery_learned")

@Singleton
class BatteryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val batterySampleDao: BatterySampleDao,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _state = MutableStateFlow<BatterySnapshot?>(null)
    val state: StateFlow<BatterySnapshot?> = _state.asStateFlow()

    private val _isSandboxed = MutableStateFlow(false)
    val isSandboxed: StateFlow<Boolean> = _isSandboxed.asStateFlow()

    private val learnedCapacity = MutableStateFlow<Int?>(null)
    val learnedCapacityMah: StateFlow<Int?> = learnedCapacity.asStateFlow()

    @Volatile
    private var sandboxActive = false

    private var receiverRegistered = false
    private var pollJob: Job? = null

    // Guards _state writes so a real reading can never land after a sandbox
    // fixture was published (check-then-assign must be atomic w.r.t. the flag).
    private val stateLock = Any()
    private val capacityLock = Any()
    private val recordMutex = Mutex()

    private val batteryManager: BatteryManager? by lazy {
        context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    }

    @Volatile private var cachedCapacityMah: Int? = null
    @Volatile private var lastCapacityTryMs: Long = 0L

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (sandboxActive) return
            if (intent == null) return
            // Binder reads + reflection stay off the main thread.
            appScope.launch(Dispatchers.IO) { doRefresh(intent) }
        }
    }

    init {
        appScope.launch {
            try {
                val stored = context.batteryLearnedDataStore.data.first()[LEARNED_CAPACITY_KEY]
                if (stored != null && stored > 0) {
                    synchronized(stateLock) {
                        val current = learnedCapacity.value
                        if (current == null || stored > current) learnedCapacity.value = stored
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load learned battery capacity", e)
            }
        }

        try {
            if (!receiverRegistered) {
                context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                receiverRegistered = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Battery receiver registration failed", e)
        }

        appScope.launch {
            // Restart-on-failure: one transient DataStore/binder error must not
            // silently disable the sandbox gate for the process lifetime.
            var prevSandboxed: Boolean? = null
            while (isActive) {
                try {
                    combine(
                        settingsRepository.developerModeEnabled,
                        settingsRepository.spoofFlag(BATTERY_SPOOF_KEY),
                        settingsRepository.spoofParamsJson,
                    ) { master, flag, json -> Triple(master && flag, flag, json) }
                        .collect { (sandboxed, _, paramsJson) ->
                            if (sandboxed) {
                                synchronized(stateLock) {
                                    sandboxActive = true
                                    _isSandboxed.value = true
                                    val params = try {
                                        SpoofParams.parse(paramsJson)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        SpoofParams()
                                    }
                                    _state.value = fixtureSnapshot(params)
                                }
                                prevSandboxed = true
                            } else {
                                sandboxActive = false
                                _isSandboxed.value = false
                                if (prevSandboxed == null || prevSandboxed == true) {
                                    refreshFromSystem()
                                    startPoll()
                                }
                                prevSandboxed = false
                            }
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Battery sandbox listener stopped; restarting", e)
                    sandboxActive = false
                    _isSandboxed.value = false
                    refreshFromSystem()
                    startPoll()
                    prevSandboxed = null
                    delay(1_000)
                }
            }
        }
    }

    suspend fun snapshotNow(): BatterySnapshot? {
        if (sandboxActive) return _state.value
        withContext(Dispatchers.IO) { doRefresh(null) }
        return _state.value
    }

    suspend fun recordSample(force: Boolean = false) {
        val snapshot = _state.value ?: snapshotNow() ?: return
        if (snapshot.sandbox) return
        recordMutex.withLock { recordSampleLocked(snapshot, force) }
    }

    private suspend fun recordSampleLocked(snapshot: BatterySnapshot, force: Boolean) {
        try {
            val now = System.currentTimeMillis()
            if (!force) {
                val last = batterySampleDao.latest(1).firstOrNull()
                if (last != null &&
                    now - last.timestampMs < SAMPLE_DEDUPE_WINDOW_MS &&
                    last.level.takeIf { it >= 0 } == snapshot.level &&
                    last.isCharging == snapshot.isCharging
                ) {
                    return
                }
            }
            batterySampleDao.insert(snapshot.toSampleEntity())
            batterySampleDao.deleteOlderThan(now - RETENTION_MS)
            batterySampleDao.pruneToLatest(MAX_SAMPLES)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to record battery sample", e)
        }
    }

    fun observeSamples(sinceMs: Long): Flow<List<BatterySnapshot>> =
        batterySampleDao.observeSince(sinceMs).map { entities -> entities.map { it.toSnapshot() } }

    suspend fun samplesSince(sinceMs: Long): List<BatterySnapshot> =
        batterySampleDao.samplesSince(sinceMs).map { it.toSnapshot() }

    fun refreshFromSystem() {
        if (sandboxActive) return
        appScope.launch(Dispatchers.IO) { doRefresh(null) }
    }

    private fun doRefresh(intent: Intent?) {
        if (sandboxActive) return
        val source = intent ?: runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        if (source == null) {
            Log.w(TAG, "Sticky battery intent unavailable")
            return
        }
        val raw = readRawInput(source)
        val snapshot = BatteryStateMapper.fromRaw(raw, System.currentTimeMillis())
        applySnapshot(snapshot)
    }

    private fun applySnapshot(snapshot: BatterySnapshot) {
        synchronized(stateLock) {
            // Re-check under the lock: a sandbox turn-on may have raced the read.
            if (sandboxActive && !snapshot.sandbox) return

            // Learn true full-charge capacity from 100% readings: the charge
            // counter at 100% may still creep (trickle), so keep the max seen.
            if (!snapshot.sandbox) {
                val level = snapshot.level
                val counterUah = snapshot.chargeCounterUah
                if (level != null && level >= 100 && counterUah != null) {
                    val candidateMah = (counterUah / 1000L).toInt()
                    val current = learnedCapacity.value
                    if (candidateMah > 0 && (current == null || candidateMah > current)) {
                        learnedCapacity.value = candidateMah
                        appScope.launch {
                            try {
                                context.batteryLearnedDataStore.edit {
                                    it[LEARNED_CAPACITY_KEY] = candidateMah
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed to persist learned battery capacity", e)
                            }
                        }
                    }
                }
            }

            val stamped = snapshot.copy(
                learnedCapacityMah = if (snapshot.sandbox) null else learnedCapacity.value,
            )
            val previous = _state.value
            _state.value = if (stamped.capacityMah == null && previous?.capacityMah != null) {
                stamped.copy(capacityMah = previous.capacityMah)
            } else {
                stamped
            }
        }
    }

    private fun startPoll() {
        if (pollJob?.isActive == true) return
        pollJob = appScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                if (!sandboxActive) {
                    try {
                        withContext(Dispatchers.IO) { doRefresh(null) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Battery poll iteration failed; continuing", e)
                    }
                }
            }
        }
    }

    private fun fixtureSnapshot(params: SpoofParams): BatterySnapshot {
        val pluggedMask = if (params.batteryCharging) 1 else 0
        return BatterySnapshot(
            level = params.batteryLevel.coerceIn(0, 100),
            status = if (params.batteryCharging) BatteryStatus.CHARGING else BatteryStatus.DISCHARGING,
            health = if (params.batteryTempC >= 45f) BatteryHealth.OVERHEAT else BatteryHealth.GOOD,
            pluggedMask = pluggedMask,
            powerSource = BatteryStateMapper.powerSourceForMask(pluggedMask),
            temperatureTenths = (params.batteryTempC * 10).roundToInt(),
            voltageMv = 3420,
            technology = "Li-Po (fixture)",
            currentNowUa = if (params.batteryCharging) 1_800_000 else -1_250_000,
            currentAverageUa = null,
            chargeCounterUah = 2_100_000L,
            energyCounterNwh = null,
            capacityMah = 5000,
            learnedCapacityMah = null,
            timestampMs = System.currentTimeMillis(),
            sandbox = true,
        )
    }

    private fun readRawInput(intent: Intent?): BatteryRawInput {
        val manager = batteryManager
        return BatteryRawInput(
            levelRaw = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, Int.MIN_VALUE) ?: Int.MIN_VALUE,
            scaleRaw = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, Int.MIN_VALUE) ?: Int.MIN_VALUE,
            statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, Int.MIN_VALUE) ?: Int.MIN_VALUE,
            healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, Int.MIN_VALUE) ?: Int.MIN_VALUE,
            pluggedMask = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0,
            temperatureTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                ?: Int.MIN_VALUE,
            voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, Int.MIN_VALUE) ?: Int.MIN_VALUE,
            technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY),
            currentNowUaRaw = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                ?: Int.MIN_VALUE,
            currentAverageUaRaw = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
                ?: Int.MIN_VALUE,
            chargeCounterUahRaw = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
                ?: Int.MIN_VALUE,
            energyCounterNwhRaw = manager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
                ?: Long.MIN_VALUE,
            capacityMah = resolveCapacity(),
        )
    }

    private fun resolveCapacity(): Int? = synchronized(capacityLock) { resolveCapacityLocked() }

    private fun resolveCapacityLocked(): Int? {
        cachedCapacityMah?.let { if (it > 0) return it }

        val now = System.currentTimeMillis()
        if (lastCapacityTryMs != 0L && now - lastCapacityTryMs < CAPACITY_RETRY_THROTTLE_MS) {
            return cachedCapacityMah
        }
        lastCapacityTryMs = now

        return try {
            val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
            val profile = powerProfileClass
                .getConstructor(Context::class.java)
                .newInstance(context)
            val result = powerProfileClass
                .getMethod("getBatteryCapacity")
                .invoke(profile)
            val capacityMah = (result as? Number)?.toDouble()?.toInt()
            if (capacityMah != null && capacityMah > 0) {
                cachedCapacityMah = capacityMah
                capacityMah
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Battery capacity lookup failed", e)
            null
        }
    }

    private companion object {
        const val TAG = "BatteryRepository"
        val BATTERY_SPOOF_KEY = DevToolId.BATTERY.prefKey
        val LEARNED_CAPACITY_KEY = intPreferencesKey("learned_capacity_mah")
        const val POLL_INTERVAL_MS = 20_000L
        const val SAMPLE_DEDUPE_WINDOW_MS = 5L * 60L * 1000L
        const val RETENTION_MS = 90L * 24L * 60L * 60L * 1000L
        const val MAX_SAMPLES = 6000
        const val CAPACITY_RETRY_THROTTLE_MS = 5L * 60L * 1000L
    }
}
