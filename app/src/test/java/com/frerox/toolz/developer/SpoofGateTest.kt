/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.developer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.developer.SpoofGate
import com.frerox.toolz.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoofGateTest {

    /** DataStore fake whose first snapshot lands after [firstDelayMs] (virtual time). */
    private class FakeDataStore(
        initial: Preferences,
        private val firstDelayMs: Long = 0L,
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)

        override val data: Flow<Preferences> = flow {
            if (firstDelayMs > 0) kotlinx.coroutines.delay(firstDelayMs)
            emitAll(state)
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private fun sandboxedPrefs(master: Boolean, vararg tools: DevToolId): Preferences =
        preferencesOf(
            booleanPreferencesKey("developer_mode_enabled") to master,
            *tools.map { booleanPreferencesKey(it.prefKey) to true }.toTypedArray(),
        )

    @Test
    fun `cold gate is not ready until first snapshot then reports sandbox`() = runTest {
        val repo = SettingsRepository(
            FakeDataStore(sandboxedPrefs(master = true, DevToolId.BATTERY), firstDelayMs = 1_000),
        )
        // Explicit scope on the test scheduler: runTest's backgroundScope runs
        // on its own scheduler, which advanceUntilIdle()/runCurrent() do not
        // drive, so its collectors would never run and ready would stay false.
        val gateJob = SupervisorJob()
        val gate = SpoofGate(repo, CoroutineScope(gateJob + StandardTestDispatcher(testScheduler)))

        // The documented race window: hot flows still hold placeholder values.
        runCurrent()
        assertFalse(gate.ready.value)
        assertFalse(gate.sandboxed(DevToolId.BATTERY))

        advanceUntilIdle()

        assertTrue(gate.ready.value)
        assertTrue(gate.sandboxed(DevToolId.BATTERY))
        assertFalse(gate.sandboxed(DevToolId.MUSIC))
        assertTrue(gate.awaitSandboxed(DevToolId.BATTERY, timeoutMillis = 0))
        assertFalse(gate.awaitSandboxed(DevToolId.MUSIC, timeoutMillis = 0))
        gateJob.cancel()
    }

    @Test
    fun `master off keeps every tool live even with flags set`() = runTest {
        val repo = SettingsRepository(
            FakeDataStore(sandboxedPrefs(master = false, DevToolId.BATTERY)),
        )
        val gateJob = SupervisorJob()
        val gate = SpoofGate(repo, CoroutineScope(gateJob + StandardTestDispatcher(testScheduler)))

        advanceUntilIdle()

        assertTrue(gate.ready.value)
        assertFalse(gate.awaitSandboxed(DevToolId.BATTERY, timeoutMillis = 0))
        gateJob.cancel()
    }

    @Test
    fun `awaitReady times out instead of hanging on a silent store`() = runTest {
        val silent = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { awaitCancellation() }
            override suspend fun updateData(
                transform: suspend (Preferences) -> Preferences,
            ): Preferences = transform(preferencesOf())
        }
        val gateJob = SupervisorJob()
        val gate = SpoofGate(
            SettingsRepository(silent),
            CoroutineScope(gateJob + StandardTestDispatcher(testScheduler)),
        )

        assertFalse(gate.awaitReady(timeoutMillis = 500))
        assertFalse(gate.ready.value)
        gateJob.cancel()
    }
}
