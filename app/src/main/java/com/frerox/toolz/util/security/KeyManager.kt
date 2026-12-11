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
        val sharedPreferences = openPrefs(context)
        val existing = sharedPreferences.getString(KEY_PASSPHRASE, null)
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
        val committed = sharedPreferences.edit().putString(KEY_PASSPHRASE, passphrase).commit()
        if (!committed) {
            Log.e(TAG, "Failed to persist vault passphrase")
            throw IllegalStateException("Could not persist vault passphrase")
        }
        return passphrase
    }

    fun restoreMasterKey(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        val committed = openPrefs(context).edit()
            .putString(KEY_PASSPHRASE, passphrase.trim())
            .commit()
        if (!committed) throw IllegalStateException("Could not restore vault passphrase")
    }

    /** Writes [passphrase] as the current vault key (backup-restore commit step). */
    @Synchronized
    fun storePassphrase(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        val committed = openPrefs(context).edit()
            .putString(KEY_PASSPHRASE, passphrase.trim())
            .commit()
        if (!committed) throw IllegalStateException("Could not store vault passphrase")
    }

    /** Saves the pre-rekey key so a failed backup restore can roll back. */
    @Synchronized
    fun storePreviousPassphrase(context: Context, passphrase: String) {
        require(isValidPassphrase(passphrase.trim())) { "SQLCipher passphrase must be 64 hex chars" }
        val committed = openPrefs(context).edit()
            .putString(KEY_PASSPHRASE_PREV, passphrase.trim())
            .commit()
        if (!committed) throw IllegalStateException("Could not store previous vault passphrase")
    }

    /** The pre-rekey key saved by [storePreviousPassphrase], or null if none valid. */
    @Synchronized
    fun getPreviousPassphrase(context: Context): String? {
        val previous = openPrefs(context).getString(KEY_PASSPHRASE_PREV, null)
        if (previous == null) return null
        if (!isValidPassphrase(previous)) {
            Log.w(TAG, "Stored previous vault passphrase has invalid format; ignoring")
            return null
        }
        return previous
    }

    @Synchronized
    fun clearPreviousPassphrase(context: Context) {
        val committed = openPrefs(context).edit().remove(KEY_PASSPHRASE_PREV).commit()
        if (!committed) throw IllegalStateException("Could not clear previous vault passphrase")
    }

    /** Copies the previous-slot key back to current. Returns false if none stored. */
    @Synchronized
    fun restoreCurrentFromPrevious(context: Context): Boolean {
        val previous = getPreviousPassphrase(context) ?: return false
        val committed = openPrefs(context).edit()
            .putString(KEY_PASSPHRASE, previous)
            .commit()
        if (!committed) {
            Log.e(TAG, "Could not restore vault passphrase from previous slot")
            return false
        }
        return true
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
        val committed = openPrefs(context).edit()
            .putString(KEY_PASSPHRASE, passphrase)
            .commit()
        if (!committed) {
            Log.e(TAG, "Failed to persist force-minted vault passphrase")
            throw IllegalStateException("Could not persist force-minted vault passphrase")
        }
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
        val committed = openPrefs(context).edit()
            .putString(KEY_PASSPHRASE_PENDING, passphrase.trim())
            .commit()
        if (!committed) throw IllegalStateException("Could not store pending vault passphrase")
    }

    /** The in-flight rekey target saved by [storePendingPassphrase], or null if none valid. */
    @Synchronized
    fun getPendingPassphrase(context: Context): String? {
        val pending = openPrefs(context).getString(KEY_PASSPHRASE_PENDING, null)
        if (pending == null) return null
        if (!isValidPassphrase(pending)) {
            Log.w(TAG, "Stored pending vault passphrase has invalid format; ignoring")
            return null
        }
        return pending
    }

    @Synchronized
    fun clearPendingPassphrase(context: Context) {
        val committed = openPrefs(context).edit().remove(KEY_PASSPHRASE_PENDING).commit()
        if (!committed) throw IllegalStateException("Could not clear pending vault passphrase")
    }

    private fun isValidPassphrase(value: String): Boolean {
        if (value.length != HEX_LENGTH) return false
        return value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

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
