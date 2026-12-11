/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-Keystore-protected multi-account session store for Whisper.
 *
 * Stores up to [MAX_ACCOUNTS] connected accounts so the user can switch
 * accounts from the Profile tab without losing sessions or typing credentials
 * each time. Each account's Supabase [UserSession] is serialized and wrapped
 * with [WhisperCrypto.wrapWithKeystoreAes] before touching SharedPreferences.
 */
@Singleton
class WhisperAccountStore @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val crypto: WhisperCrypto,
) {
    companion object {
        const val MAX_ACCOUNTS = 5
        private const val PREFS_NAME = "whisper_saved_accounts"
        private const val KEY_ACCOUNTS_JSON = "accounts_v1"
        // Metadata-only ids of every account ever signed in on this install.
        // Survives removeAccount (sign-out) so same-install exemptions keep
        // working after re-login; cleared only by clearAll (account deletion).
        private const val KEY_LOCAL_IDS = "local_account_ids_v1"
    }

    /** UI-safe account summary (never exposes tokens). */
    data class SavedAccount(
        val userId: String,
        val username: String,
        val displayName: String,
        val avatarUrl: String?,
        val isTokenAccount: Boolean,
        val addedAtMs: Long,
        val lastActiveAtMs: Long,
        val needsReauth: Boolean = false,
    ) {
        val effectiveName: String
            get() = displayName.ifBlank { username.ifBlank { "Whisper user" } }
    }

    @Serializable
    private data class StoredRecord(
        val userId: String,
        val username: String,
        val displayName: String,
        val avatarUrl: String? = null,
        val isTokenAccount: Boolean = false,
        val addedAtMs: Long,
        val lastActiveAtMs: Long,
        val needsReauth: Boolean = false,
        val sessionWrapped: String,
    ) {
        fun toPublic(): SavedAccount = SavedAccount(
            userId = userId,
            username = username,
            displayName = displayName,
            avatarUrl = avatarUrl,
            isTokenAccount = isTokenAccount,
            addedAtMs = addedAtMs,
            lastActiveAtMs = lastActiveAtMs,
            needsReauth = needsReauth,
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val lock = Any()

    private val _accounts = MutableStateFlow(loadRecords().map { it.toPublic() })
    val accounts: StateFlow<List<SavedAccount>> = _accounts.asStateFlow()

    fun canAddAccount(userId: String): Boolean = synchronized(lock) {
        val records = loadRecords()
        records.any { it.userId == userId } || records.size < MAX_ACCOUNTS
    }

    fun count(): Int = synchronized(lock) { loadRecords().size }

    /**
     * Saves or updates an account's session & profile metadata.
     * Returns false if the store is already at [MAX_ACCOUNTS] for a new user.
     */
    fun saveAccount(
        userId: String,
        username: String,
        displayName: String,
        avatarUrl: String?,
        isTokenAccount: Boolean,
        session: UserSession,
        touchActiveTime: Boolean = true,
    ): Boolean = synchronized(lock) {
        if (userId.isBlank()) return@synchronized false
        val records = loadRecords().toMutableList()
        val existingIdx = records.indexOfFirst { it.userId == userId }
        if (existingIdx < 0 && records.size >= MAX_ACCOUNTS) return@synchronized false

        val sessionBytes = json.encodeToString(UserSession.serializer(), session).toByteArray(Charsets.UTF_8)
        val wrapped = crypto.wrapWithKeystoreAes(sessionBytes) ?: return@synchronized false
        val now = System.currentTimeMillis()
        val previous = records.getOrNull(existingIdx)

        val updated = StoredRecord(
            userId = userId,
            username = username.ifBlank { previous?.username.orEmpty() },
            displayName = displayName.ifBlank { previous?.displayName.orEmpty() },
            avatarUrl = avatarUrl ?: previous?.avatarUrl,
            isTokenAccount = isTokenAccount,
            addedAtMs = previous?.addedAtMs ?: now,
            lastActiveAtMs = if (touchActiveTime || previous == null) now else previous.lastActiveAtMs,
            needsReauth = false,
            sessionWrapped = wrapped,
        )
        if (existingIdx >= 0) {
            records[existingIdx] = updated
        } else {
            records.add(updated)
        }
        persistRecords(records)
        // Record the id in the metadata-only local set (audit F2): exemption
        // checks use this, not the credential-bearing records list.
        val localIds = prefs.getStringSet(KEY_LOCAL_IDS, emptySet()).orEmpty() + userId
        prefs.edit().putStringSet(KEY_LOCAL_IDS, localIds).apply()
        true
    }

    /** Ids of every account ever signed in on this install (metadata only). */
    fun localAccountIds(): Set<String> = synchronized(lock) {
        val fromSet = prefs.getStringSet(KEY_LOCAL_IDS, emptySet()).orEmpty()
        fromSet + loadRecords().map { it.userId }
    }

    fun loadSession(userId: String): UserSession? = synchronized(lock) {
        val rec = loadRecords().firstOrNull { it.userId == userId } ?: return@synchronized null
        val bytes = crypto.unwrapWithKeystoreAes(rec.sessionWrapped) ?: return@synchronized null
        runCatching {
            json.decodeFromString(UserSession.serializer(), bytes.decodeToString())
        }.getOrNull()
    }

    fun markNeedsReauth(userId: String) = synchronized(lock) {
        val records = loadRecords().toMutableList()
        val idx = records.indexOfFirst { it.userId == userId }
        if (idx >= 0) {
            records[idx] = records[idx].copy(needsReauth = true)
            persistRecords(records)
        }
    }

    fun removeAccount(userId: String) = synchronized(lock) {
        val records = loadRecords().filterNot { it.userId == userId }
        persistRecords(records)
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().remove(KEY_ACCOUNTS_JSON).remove(KEY_LOCAL_IDS).apply()
        _accounts.value = emptyList()
    }

    private fun loadRecords(): List<StoredRecord> {
        val raw = prefs.getString(KEY_ACCOUNTS_JSON, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<StoredRecord>>(raw)
                .sortedByDescending { it.lastActiveAtMs }
        }.getOrDefault(emptyList())
    }

    private fun persistRecords(records: List<StoredRecord>) {
        val sorted = records.sortedByDescending { it.lastActiveAtMs }
        val encoded = json.encodeToString(sorted)
        prefs.edit().putString(KEY_ACCOUNTS_JSON, encoded).apply()
        _accounts.value = sorted.map { it.toPublic() }
    }
}
