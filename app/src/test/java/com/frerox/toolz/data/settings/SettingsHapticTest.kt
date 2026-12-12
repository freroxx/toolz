/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHapticTest {

    // Mirrors the FakeDataStore pattern in SpoofGateTest.
    private class FakeDataStore(initial: Preferences) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)

        override val data: Flow<Preferences> = flow {
            emitAll(state)
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    @Test
    fun `setHapticIntensity clamps high and low values`() = runTest {
        val repo = SettingsRepository(FakeDataStore(preferencesOf()))

        repo.setHapticIntensity(5f)
        assertEquals(1.0f, repo.hapticIntensity.first(), 0.0f)

        repo.setHapticIntensity(0f)
        assertEquals(0.1f, repo.hapticIntensity.first(), 0.0f)
    }

    @Test
    fun `setHapticFeedback round trips`() = runTest {
        val repo = SettingsRepository(FakeDataStore(preferencesOf()))

        assertTrue(repo.hapticFeedback.first())
        repo.setHapticFeedback(false)
        assertFalse(repo.hapticFeedback.first())
    }
}
