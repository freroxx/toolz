/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.ui.liquidglass.LiquidGlassDefaults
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

class PurgeShotThemeSnapshotTest {

    // Mirrors the FakeDataStore pattern in SettingsHapticTest.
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
    fun `empty preferences resolve to the documented defaults`() = runTest {
        val repo = SettingsRepository(FakeDataStore(preferencesOf()))

        val snapshot = repo.purgeShotThemeSnapshot.first()

        assertEquals("SYSTEM", snapshot.themeMode)
        assertTrue(snapshot.dynamicColor)
        assertEquals(null, snapshot.customPrimary)
        assertEquals(null, snapshot.customSecondary)
        assertEquals(IconCatalog.DEFAULT_ID, snapshot.iconPresetId)
        assertTrue(snapshot.iconAdaptTheme)
        assertEquals(LiquidGlassDefaults.BLUR_DP, snapshot.liquidGlassBlurRadiusDp, 0f)
        assertEquals(LiquidGlassDefaults.TINT_ALPHA, snapshot.liquidGlassTintAlpha, 0f)
        assertEquals(LiquidGlassDefaults.REFRACTION_DP, snapshot.liquidGlassRefractionDp, 0f)
        assertFalse(snapshot.liquidGlassModeEnabled)
    }

    @Test
    fun `snapshot carries the skin and glass values the popup needs`() = runTest {
        val repo = SettingsRepository(FakeDataStore(preferencesOf()))

        repo.setThemeMode("DARK")
        repo.setDynamicColor(false)
        repo.setCustomPrimaryColor(0xFF112233.toInt())
        repo.setAppIconPresetId("lagoon")
        repo.setAppIconAdaptTheme(false)
        repo.setLiquidGlassModeEnabled(true)
        repo.setLiquidGlassBlurRadius(11f)
        repo.setLiquidGlassTintAlpha(0.5f)
        repo.setLiquidGlassRefraction(24f)

        val snapshot = repo.purgeShotThemeSnapshot.first()

        assertEquals("DARK", snapshot.themeMode)
        assertFalse(snapshot.dynamicColor)
        assertEquals(0xFF112233.toInt(), snapshot.customPrimary)
        assertEquals("lagoon", snapshot.iconPresetId)
        assertFalse(snapshot.iconAdaptTheme)
        assertTrue(snapshot.liquidGlassModeEnabled)
        assertEquals(11f, snapshot.liquidGlassBlurRadiusDp, 0f)
        assertEquals(0.5f, snapshot.liquidGlassTintAlpha, 0f)
        assertEquals(24f, snapshot.liquidGlassRefractionDp, 0f)
    }

    @Test
    fun `glass sliders are clamped in the snapshot like in the flows`() = runTest {
        val repo = SettingsRepository(FakeDataStore(preferencesOf()))

        repo.setLiquidGlassBlurRadius(999f)
        repo.setLiquidGlassTintAlpha(999f)
        repo.setLiquidGlassRefraction(0.5f)

        val snapshot = repo.purgeShotThemeSnapshot.first()

        assertEquals(LiquidGlassDefaults.BLUR_MAX_DP, snapshot.liquidGlassBlurRadiusDp, 0f)
        assertEquals(LiquidGlassDefaults.TINT_MAX, snapshot.liquidGlassTintAlpha, 0f)
        assertEquals(LiquidGlassDefaults.REFRACTION_MIN_DP, snapshot.liquidGlassRefractionDp, 0f)
        // The snapshot and the individual flows must never disagree.
        assertEquals(repo.liquidGlassBlurRadius.first(), snapshot.liquidGlassBlurRadiusDp, 0f)
        assertEquals(repo.liquidGlassTintAlpha.first(), snapshot.liquidGlassTintAlpha, 0f)
        assertEquals(repo.liquidGlassRefraction.first(), snapshot.liquidGlassRefractionDp, 0f)
    }
}
