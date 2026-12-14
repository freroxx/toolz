/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.util.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Phase-1 security-crypto migration proof for [KeyManager], exercised on the
 * previous-passphrase slot only, so the live vault key is never touched.
 * Verifies: legacy EncryptedSharedPreferences values migrate to v2 Keystore
 * ciphertext on read, writes dual-write both stores (downgrade safety), a
 * corrupt v2 value falls back to legacy and self-heals, clears hit both.
 */
@RunWith(AndroidJUnit4::class)
class KeyManagerMigrationInstrumentedTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val hexA = "0123456789abcdef".repeat(4)
    private val hexB = "fedcba9876543210".repeat(4)

    private fun legacyPrefs() = EncryptedSharedPreferences.create(
        context,
        "toolz_vault_prefs",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private fun v2Prefs() =
        context.getSharedPreferences("toolz_vault_prefs_v2", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        KeyManager.clearPreviousPassphrase(context)
    }

    @After
    fun tearDown() {
        KeyManager.clearPreviousPassphrase(context)
    }

    @Test
    fun legacyValueMigratesToV2OnReadAndLegacyIsRetained() {
        legacyPrefs().edit().putString("vault_passphrase_prev", hexA).commit()

        assertEquals(hexA, KeyManager.getPreviousPassphrase(context))

        val raw = v2Prefs().getString("vault_passphrase_prev", null)
        assertTrue("v2 value must be wrapped ciphertext", raw?.startsWith("v2:") == true)
        assertTrue("v2 value must not contain the plaintext", raw != null && !raw.contains(hexA))
        assertEquals(hexA, VaultKeyWrapper.decrypt(raw!!))
        assertEquals(hexA, legacyPrefs().getString("vault_passphrase_prev", null))
    }

    @Test
    fun storeDualWritesBothStores() {
        KeyManager.storePreviousPassphrase(context, hexB)

        assertEquals(hexB, KeyManager.getPreviousPassphrase(context))
        assertEquals(hexB, legacyPrefs().getString("vault_passphrase_prev", null))
        val raw = v2Prefs().getString("vault_passphrase_prev", null)!!
        assertEquals(hexB, VaultKeyWrapper.decrypt(raw))
    }

    @Test
    fun corruptV2FallsBackToLegacyAndSelfHeals() {
        KeyManager.storePreviousPassphrase(context, hexA)
        v2Prefs().edit().putString("vault_passphrase_prev", "v2:@@not-base64@@").commit()

        assertEquals(hexA, KeyManager.getPreviousPassphrase(context))

        val raw = v2Prefs().getString("vault_passphrase_prev", null)!!
        assertEquals(hexA, VaultKeyWrapper.decrypt(raw))
    }

    @Test
    fun clearRemovesBothStores() {
        KeyManager.storePreviousPassphrase(context, hexB)
        KeyManager.clearPreviousPassphrase(context)

        assertNull(KeyManager.getPreviousPassphrase(context))
        assertNull(v2Prefs().getString("vault_passphrase_prev", null))
        assertNull(legacyPrefs().getString("vault_passphrase_prev", null))
    }
}
