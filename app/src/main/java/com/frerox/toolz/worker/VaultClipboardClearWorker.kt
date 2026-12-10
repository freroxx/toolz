/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.worker

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Clears a vault secret from the system clipboard after a timeout.
 * Only clears when the clipboard still holds the exact copied value,
 * so user copies made afterwards are never destroyed.
 */
@HiltWorker
class VaultClipboardClearWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        // Only a SHA-256 hash of the copied secret is persisted (inputData
        // lands in WorkManager's database). The plaintext itself must never
        // be stored there.
        val expectedHash = inputData.getString(KEY_VALUE_HASH) ?: return Result.success()
        if (expectedHash.isEmpty()) return Result.success()
        withContext(Dispatchers.Main) {
            val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@withContext
            val current = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (current != null && hashValue(current) == expectedHash) {
                clipboard.setPrimaryClip(ClipData.newPlainText(null, ""))
            }
        }
        return Result.success()
    }

    companion object {
        const val KEY_VALUE_HASH = "vault_clip_value_sha256"
        private const val UNIQUE_PREFIX = "vault_clip_clear_"

        fun schedule(context: Context, copiedValue: String, timeoutSeconds: Long = 30) {
            if (copiedValue.isEmpty()) return
            val request = OneTimeWorkRequestBuilder<VaultClipboardClearWorker>()
                .setInitialDelay(timeoutSeconds.coerceIn(10, 300), TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_VALUE_HASH to hashValue(copiedValue)))
                .addTag(UNIQUE_PREFIX + copiedValue.hashCode())
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }

        private fun hashValue(value: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
