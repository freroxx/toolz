/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * App-wide spoof gate. Caches master flag, per-tool flags and structured
 * params as hot StateFlows so tool ViewModels can check sandbox state
 * synchronously (no runBlocking, no per-VM boilerplate):
 *
 *   if (gate.sandboxed(DevToolId.SENSORS)) { emitFixture(gate.params.value); return }
 *
 * Cold-start caveat: the hot flows start at false/empty/default until the
 * first DataStore snapshot lands, so entry-only synchronous checks should
 * await [ready] (or use the suspend [isActive]) instead of trusting the
 * very first [sandboxed] read. Reactive collectors via [active] catch up
 * automatically.
 */

package com.frerox.toolz.data.developer

import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.di.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpoofGate @Inject constructor(
    private val repository: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    val devMode: StateFlow<Boolean> = repository.developerModeEnabled
        .stateIn(scope, SharingStarted.Eagerly, false)

    val spoofs: StateFlow<Map<String, Boolean>> = repository.allSpoofFlags
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val params: StateFlow<SpoofParams> = repository.spoofParamsJson
        .map { SpoofParams.parse(it) }
        .stateIn(scope, SharingStarted.Eagerly, SpoofParams())

    private val _ready = MutableStateFlow(false)

    /**
     * True once the first DataStore snapshot has been delivered to all three
     * hot flows above. Until then their initial values (false / emptyMap /
     * default params) are placeholders, so a synchronous [sandboxed] check
     * can false-negative on a cold start. Reactive consumers of [active]
     * catch up on their own; one-shot entry checks should await this first
     * (see [awaitReady] / [awaitSandboxed]) or use [isActive], which reads
     * the repository directly and never races.
     */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        scope.launch {
            try {
                combine(
                    repository.developerModeEnabled,
                    repository.allSpoofFlags,
                    repository.spoofParamsJson,
                ) { _, _, _ -> Unit }.first()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // DataStore read failed: the hot flows stay at their safe
                // defaults (real data). Still unblock awaiters instead of
                // suspending them forever.
            }
            _ready.value = true
        }
    }

    /**
     * Suspends until [ready] (bounded by [timeoutMillis]); returns whether
     * the gate warmed up in time. Returns false on timeout — callers then
     * see the same defaults a cold synchronous check would see.
     */
    suspend fun awaitReady(timeoutMillis: Long = READY_TIMEOUT_MS): Boolean {
        if (ready.value) return true
        return withTimeoutOrNull(timeoutMillis) { ready.first { it } } != null
    }

    /**
     * Race-free one-shot sandbox check against the hot flows: waits for the
     * first snapshot, then reads [sandboxed]. Prefer [isActive] when only
     * the boolean matters; prefer this when the caller also needs
     * [params] to hold real fixture values at entry.
     */
    suspend fun awaitSandboxed(tool: DevToolId, timeoutMillis: Long = READY_TIMEOUT_MS): Boolean {
        awaitReady(timeoutMillis)
        return sandboxed(tool)
    }

    /** Synchronous sandbox check for non-suspend entry points. */
    fun sandboxed(tool: DevToolId): Boolean =
        devMode.value && spoofs.value[tool.prefKey] == true

    /** Reactive sandbox check for collectors. */
    fun active(tool: DevToolId): Flow<Boolean> =
        combine(devMode, spoofs) { master, flags ->
            master && flags[tool.prefKey] == true
        }

    suspend fun isActive(tool: DevToolId): Boolean =
        repository.isSandboxNow(tool.prefKey)

    companion object {
        const val READY_TIMEOUT_MS = 3_000L
    }
}
