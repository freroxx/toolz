/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cross-device history transfer.
 *
 * The E2EE ratchet is forward secret, so a new install cannot re-open messages
 * that were addressed to the old device. This archive carries only plaintext
 * this account already read on the old device, line-delimited as JSON, and it
 * is written INSIDE the password-protected Toolz backup container — there is no
 * server-side copy and no new key material.
 *
 * On import each line is re-sealed with the NEW install's hardware-backed
 * Keystore key by [WhisperPlaintextVault] / [WhisperSelfReadStore], so the
 * archive password is only a transport secret and is never stored.
 */
@Singleton
class WhisperHistoryArchive @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabase: SupabaseClient,
    private val selfReadStore: WhisperSelfReadStore,
    private val vault: WhisperPlaintextVault,
    private val sealer: WhisperSelfReadSealer,
    private val accountStore: WhisperAccountStore,
    // Audit M9: tombstoned messages must never re-enter an exported archive.
    private val messageDao: WhisperMessageDao,
    private val deletedStore: WhisperDeletedMessagesStore,
) {
    companion object {
        /** Entry name inside the `.tzbk` zip for the active account. */
        const val ENTRY_PATH = "whisper/history.jsonl"

        /** Directory prefix inside the `.tzbk` zip for multi-account histories. */
        const val MULTI_ENTRY_PREFIX = "whisper/histories/"

        /** Restored while signed out (or for a secondary account); staged for replay. */
        const val IMPORT_DEFERRED = -1

        /** Archive belongs to another account; nothing was imported or deleted. */
        const val IMPORT_OWNER_MISMATCH = -2

        /** Archive header is missing/invalid; nothing was imported. */
        const val IMPORT_MALFORMED = -3

        private const val TAG = "WhisperHistory"

        /** Hard ceiling so a hostile archive cannot exhaust storage/time. */
        private const val MAX_IMPORT_LINES = 100_000

        /** 64 MB is far above any realistic text history; refuse larger files. */
        private const val MAX_PENDING_BYTES = 64L * 1024 * 1024

        private const val PENDING_FILE = "whisper_pending_history.sealed"
        private const val PENDING_FILE_PREFIX = "whisper_pending_history_"
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class HistoryHeader(
        val v: Int = 1,
        val owner: String,
    )

    @Serializable
    private data class HistoryLine(
        val id: String,
        /** "out" for the user's own messages, "in" for received ones. */
        val dir: String = "in",
        val hash: String = "",
        val text: String,
    )

    /** Returns all Whisper account IDs on this device (active + saved). */
    fun exportableOwnerIds(): List<String> = buildList {
        currentOwner()?.let { add(it) }
        accountStore.accounts.value.forEach { acc ->
            if (acc.userId.isNotBlank() && acc.userId !in this) add(acc.userId)
        }
    }

    /**
     * Writes every plaintext the active account can still open, newest first.
     * Returns the number of messages written (0 means nothing to transfer).
     */
    suspend fun exportTo(output: OutputStream): Int {
        val owner = currentOwner() ?: return 0
        return exportAccountTo(owner, output)
    }

    /**
     * Writes every plaintext [ownerId] can still open, newest first. Returns
     * the number of messages written (0 means nothing to transfer).
     */
    suspend fun exportAccountTo(ownerId: String, output: OutputStream): Int = withContext(Dispatchers.IO) {
        if (ownerId.isBlank()) return@withContext 0
        // Audit M9: exclude delete-for-me tombstones AND server tombstones
        // (delete-for-everyone rows still cached) from the exported archive.
        val excludeIds = deletedStore.deletedIds.value +
            runCatching { messageDao.tombstonedIds(ownerId) }.getOrDefault(emptyList()).toSet()
        val entries = vault.exportEntries(ownerId, excludeIds) +
            selfReadStore.exportEntries(ownerId, excludeIds)
        if (entries.isEmpty()) return@withContext 0

        val writer = output.bufferedWriter(Charsets.UTF_8)
        // The first line binds the archive to the account that produced it.
        writer.write(
            json.encodeToString(HistoryHeader.serializer(), HistoryHeader(owner = ownerId)),
        )
        writer.newLine()
        var written = 0
        for (entry in entries) {
            val line = HistoryLine(
                id = entry.messageId,
                dir = entry.direction,
                hash = entry.contentHash,
                text = entry.plaintext,
            )
            writer.write(json.encodeToString(HistoryLine.serializer(), line))
            writer.newLine()
            written++
        }
        writer.flush()
        written
    }

    /**
     * Re-seals archived plaintext under the current account. Entries whose id
     * is blank or whose direction is unknown are skipped, never trusted into
     * the wrong table.
     *
     * Returns the number imported, [IMPORT_DEFERRED] when nobody is signed in
     * yet (the archive is sealed into app-private storage and replayed by
     * [importPending] right after Whisper sign-in — the normal device-switch
     * order is restore-first, sign-in-second), [IMPORT_OWNER_MISMATCH] when the
     * archive belongs to another account, or [IMPORT_MALFORMED] when its header
     * is missing/invalid.
     */
    suspend fun importFrom(input: InputStream): Int = withContext(Dispatchers.IO) {
        val bytes = readBoundedBytes(input) ?: return@withContext 0
        val headerOwner = parseHeaderOwner(bytes)
        val owner = currentOwner()
        if (owner == null) {
            val target = if (!headerOwner.isNullOrBlank()) pendingFileFor(headerOwner) else pendingFile()
            return@withContext if (stagePendingBytes(bytes, target)) IMPORT_DEFERRED else 0
        }
        if (!headerOwner.isNullOrBlank() && headerOwner != owner) {
            // Secondary account history: stage under that account's id so switching
            // or signing into it replays its history automatically.
            return@withContext if (stagePendingBytes(bytes, pendingFileFor(headerOwner))) IMPORT_DEFERRED else IMPORT_OWNER_MISMATCH
        }
        importStream(bytes.inputStream(), owner)
    }

    /** Replays any archive staged while signed out or for another account. Safe to call on every login/switch. */
    suspend fun importPending(): Int = withContext(Dispatchers.IO) {
        val owner = currentOwner() ?: return@withContext 0
        var totalImported = 0
        val candidates = listOf(pendingFileFor(owner), pendingFile())
        for (file in candidates) {
            if (!file.exists()) continue
            if (file.length() > MAX_PENDING_BYTES * 2) {
                runCatching { file.delete() }
                continue
            }
            val sealed = runCatching { file.readText() }.getOrNull()
            if (sealed.isNullOrBlank()) {
                runCatching { file.delete() }
                continue
            }
            val plain = sealer.open(sealed)
            if (plain == null) {
                runCatching { file.delete() }
                continue
            }
            val imported = runCatching { importStream(plain.inputStream(), owner) }.getOrDefault(0)
            if (imported != IMPORT_OWNER_MISMATCH) {
                runCatching { file.delete() }
            }
            if (imported > 0) totalImported += imported
        }
        totalImported
    }

    private suspend fun importStream(input: InputStream, owner: String): Int {
        var imported = 0
        input.bufferedReader(Charsets.UTF_8).use { reader ->
            var headerSeen = false
            while (imported < MAX_IMPORT_LINES) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                if (!headerSeen) {
                    val header = runCatching {
                        json.decodeFromString(HistoryHeader.serializer(), line)
                    }.getOrNull()
                    if (header == null || header.v != 1 || header.owner.isBlank()) {
                        android.util.Log.w(TAG, "history archive has no valid owner header — refusing")
                        return IMPORT_MALFORMED
                    }
                    if (header.owner != owner) {
                        android.util.Log.w(TAG, "history archive belongs to another account — refusing")
                        return IMPORT_OWNER_MISMATCH
                    }
                    headerSeen = true
                    continue
                }
                val record = runCatching {
                    json.decodeFromString(HistoryLine.serializer(), line)
                }.getOrNull() ?: continue
                if (record.id.isBlank() || record.text.isBlank()) continue
                if (record.dir != "in" && record.dir != "out") continue
                // A hostile archive must not be able to bloat Room with an
                // unbounded id/hash/text row. Real ids are UUIDs or short client
                // ids; 100k characters is far above any rendered message.
                if (record.id.length > 200 || record.text.length > 100_000) continue
                val contentHash = record.hash.take(128)

                if (record.dir == "out") {
                    runCatching {
                        selfReadStore.importEntry(
                            ownerId = owner,
                            messageId = record.id,
                            contentHash = contentHash,
                            plaintext = record.text,
                        )
                    }
                } else {
                    runCatching {
                        vault.importEntry(
                            ownerId = owner,
                            messageId = record.id,
                            contentHash = contentHash,
                            plaintext = record.text,
                        )
                    }
                }
                imported++
            }
            if (!headerSeen) {
                android.util.Log.w(TAG, "history archive is empty or missing its header")
                return IMPORT_MALFORMED
            }
        }
        return imported
    }

    /** Drops all staged archives (account deletion / local wipe). */
    suspend fun clearPending() = withContext(Dispatchers.IO) {
        runCatching { pendingFile().delete() }
        runCatching {
            context.noBackupFilesDir.listFiles { f ->
                f.isFile && f.name.startsWith(PENDING_FILE_PREFIX) && f.name.endsWith(".sealed")
            }?.forEach { it.delete() }
        }
        Unit
    }

    private fun parseHeaderOwner(bytes: ByteArray): String? {
        val firstLine = bytes.inputStream().bufferedReader(Charsets.UTF_8).use { reader ->
            var line: String?
            do {
                line = reader.readLine()
            } while (line != null && line.isBlank())
            line
        } ?: return null
        val header = runCatching {
            json.decodeFromString(HistoryHeader.serializer(), firstLine)
        }.getOrNull() ?: return null
        if (header.v != 1 || header.owner.isBlank()) return null
        return header.owner
    }

    private fun readBoundedBytes(input: InputStream): ByteArray? = runCatching {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > MAX_PENDING_BYTES) return null
            buffer.write(chunk, 0, read)
        }
        buffer.toByteArray().takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun stagePendingBytes(bytes: ByteArray, targetFile: File): Boolean {
        if (bytes.isEmpty()) return false
        val sealed = sealer.seal(bytes) ?: return false
        return runCatching { targetFile.writeText(sealed) }.isSuccess
    }

    private fun pendingFile(): File = File(context.noBackupFilesDir, PENDING_FILE)

    private fun pendingFileFor(ownerId: String): File {
        val safeId = ownerId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.noBackupFilesDir, "$PENDING_FILE_PREFIX$safeId.sealed")
    }

    private fun currentOwner(): String? =
        supabase.auth.currentUserOrNull()?.id?.takeIf { it.isNotBlank() }
}
