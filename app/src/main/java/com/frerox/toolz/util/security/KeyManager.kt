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

package com.frerox.toolz.util.security

import android.content.Context
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

object KeyManager {
    private const val TAG = "KeyManager"
    private const val PREFS_NAME = "toolz_vault_prefs"
    // Phase 1 of the security-crypto migration: v2 values live here as
    // VaultKeyWrapper ciphertext. The legacy encrypted prefs above are read as
    // a fallback and still dual-written, so a downgrade install keeps working.
    // Phase 2 (a later release) stops legacy writes and drops the dependency.
    private const val PREFS_NAME_V2 = "toolz_vault_prefs_v2"
    private const val KEY_PASSPHRASE = "vault_passphrase"
    private const val KEY_PASSPHRASE_PREV = "vault_passphrase_prev"
    private const val KEY_PASSPHRASE_PENDING = "vault_passphrase_pending"
    private const val HEX_LENGTH = 64
    // Same name DatabaseModule builds the main database under. Only used to
    // refuse minting a fresh key over an existing vault (see below).
    private const val MAIN_DB_NAME = "toolz_db"

    @Synchronized
    fun getOrCreateMasterKey(context: Context): ByteArray {
        return getOrCreateMasterKeyString(context).toByteArray(StandardCharsets.UTF_8)
    }

    /**
     * Fail-closed: if the Keystore/EncryptedSharedPreferences stack is broken,
     * throw instead of returning a hardcoded passphrase shared by every device.
     */
    @Synchronized
    fun getOrCreateMasterKeyString(context: Context): String {
        val existing = readSlot(context, KEY_PASSPHRASE)
        if (existing != null) {
            require(isValidPassphrase(existing)) { "Stored vault passphrase has invalid format" }
            return existing
        }
        // Fail closed: prefs empty but a non-empty main database exists means
        // the vault key was lost/cleared, not a fresh install. Minting a new
        // key here would make the existing vault unreadable forever (and the
        // next launch would quarantine+rebuild it empty). Crash visibly so
        // the loss is diagnosable; a pre-existing previous-slot key does not
        // change this (restore writes it back to current before leaving).
        val dbFile = context.applicationContext.getDatabasePath(MAIN_DB_NAME)
        if (dbFile.exists() && dbFile.length() > 0L) {
            throw IllegalStateException("passphrase missing but database exists")
        }
        val passphrase = newRandomPassphrase()
        writeSlot(context, KEY_PASSPHRASE, passphrase)
        return passphrase
    }

    fun restoreMasterKey(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        writeSlot(context, KEY_PASSPHRASE, passphrase.trim())
    }

    /** Writes [passphrase] as the current vault key (backup-restore commit step). */
    @Synchronized
    fun storePassphrase(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        writeSlot(context, KEY_PASSPHRASE, passphrase.trim())
    }

    /** Saves the pre-rekey key so a failed backup restore can roll back. */
    @Synchronized
    fun storePreviousPassphrase(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        writeSlot(context, KEY_PASSPHRASE_PREV, passphrase.trim())
    }

    /** The pre-rekey key saved by [storePreviousPassphrase], or null if none valid. */
    @Synchronized
    fun getPreviousPassphrase(context: Context): String? {
        return readSlot(context, KEY_PASSPHRASE_PREV)
    }

    @Synchronized
    fun clearPreviousPassphrase(context: Context) {
        removeSlot(context, KEY_PASSPHRASE_PREV)
    }

    /** Copies the previous-slot key back to current. Returns false if none stored. */
    @Synchronized
    fun restoreCurrentFromPrevious(context: Context): Boolean {
        val previous = getPreviousPassphrase(context) ?: return false
        return try {
            writeSlot(context, KEY_PASSPHRASE, previous)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Could not restore vault passphrase from previous slot: ${e.message}")
            false
        }
    }

    /**
     * RECOVERY-ONLY: mints a brand-new random passphrase into the CURRENT
     * slot, overwriting whatever was there (usually nothing). Callers must
     * have already quarantined the existing database files — databases
     * encrypted under the lost key cannot be opened with the returned key
     * and are only salvageable from the quarantined copies. DatabaseModule
     * uses this solely from its missing-passphrase recovery path so a lost
     * prefs vault degrades to "fresh databases + preserved originals"
     * instead of a permanent crash loop.
     */
    @Synchronized
    fun forceMintPassphrase(context: Context): String {
        val passphrase = newRandomPassphrase()
        writeSlot(context, KEY_PASSPHRASE, passphrase)
        Log.e(TAG, "Force-minted a new vault passphrase (recovery path; prior databases were quarantined first)")
        return passphrase
    }

    private fun newRandomPassphrase(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Saves the backup key a restore is about to rekey to, before the first rekey. */
    @Synchronized
    fun storePendingPassphrase(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        writeSlot(context, KEY_PASSPHRASE_PENDING, passphrase.trim())
    }

    /** The in-flight rekey target saved by [storePendingPassphrase], or null if none valid. */
    @Synchronized
    fun getPendingPassphrase(context: Context): String? {
        return readSlot(context, KEY_PASSPHRASE_PENDING)
    }

    @Synchronized
    fun clearPendingPassphrase(context: Context) {
        removeSlot(context, KEY_PASSPHRASE_PENDING)
    }

    private fun isValidPassphrase(value: String): Boolean {
        if (value.length != HEX_LENGTH) return false
        return value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    /**
     * Reads a slot: v2 ciphertext first, then the legacy encrypted prefs.
     * A legacy hit is migrated into v2 opportunistically (best effort); the
     * legacy value is deliberately retained during phase 1 so downgrade
     * installs still find their key. Returns null only when no valid value
     * exists in either store. All slots in this file hold passphrases, so
     * format validation applies per source.
     */
    private fun readSlot(context: Context, key: String): String? {
        val v2raw = openV2Prefs(context).getString(key, null)
        if (v2raw != null) {
            try {
                val plain = VaultKeyWrapper.decrypt(v2raw)
                if (isValidPassphrase(plain)) return plain
                Log.w(TAG, "Stored v2 passphrase has invalid format; trying legacy")
            } catch (e: Exception) {
                Log.w(TAG, "v2 passphrase decrypt failed; trying legacy: ${e.message}")
            }
        }
        val legacy = try {
            openPrefs(context).getString(key, null)
        } catch (e: Exception) {
            Log.w(TAG, "Legacy prefs read failed: ${e.message}")
            null
        }
        if (legacy != null && isValidPassphrase(legacy)) {
            runCatching { writeV2(context, key, legacy) }
                .onFailure { Log.w(TAG, "v2 migration write failed (legacy retained): ${it.message}") }
            return legacy
        }
        if (legacy != null) Log.w(TAG, "Stored legacy passphrase has invalid format; ignoring")
        return null
    }

    /**
     * Writes the v2 slot (hard failure if it cannot persist — the vault key
     * must survive), then dual-writes to legacy best-effort for downgrade
     * safety during phase 1.
     */
    private fun writeSlot(context: Context, key: String, value: String) {
        writeV2(context, key, value)
        try {
            val committed = openPrefs(context).edit().putString(key, value).commit()
            if (!committed) Log.w(TAG, "Legacy dual-write did not commit for key $key")
        } catch (e: Exception) {
            Log.w(TAG, "Legacy dual-write failed for key $key: ${e.message}")
        }
    }

    private fun writeV2(context: Context, key: String, value: String) {
        val encoded = VaultKeyWrapper.encrypt(value)
        val committed = openV2Prefs(context).edit().putString(key, encoded).commit()
        if (!committed) throw IllegalStateException("Could not persist vault passphrase")
    }

    private fun removeSlot(context: Context, key: String) {
        if (!openV2Prefs(context).edit().remove(key).commit()) {
            throw IllegalStateException("Could not clear vault passphrase slot")
        }
        try {
            openPrefs(context).edit().remove(key).commit()
        } catch (e: Exception) {
            Log.w(TAG, "Legacy slot remove failed: ${e.message}")
        }
    }

    private fun openV2Prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME_V2, Context.MODE_PRIVATE)

    private fun openPrefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS_NAME,
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
}
