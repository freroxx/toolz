/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.util.password

import android.content.Context
import com.frerox.toolz.util.SensitiveClipboard
import com.frerox.toolz.worker.VaultClipboardClearWorker

object VaultClipboard {
    const val CLEAR_TIMEOUT_SECONDS = 30L

    /**
     * Copy a vault secret using the system clipboard with auto-clear.
     * Delegates the sensitive-clip flagging to [SensitiveClipboard] (which
     * assigns a fresh PersistableBundle — mutating `description.extras`
     * when it is null silently drops the flag), and schedules
     * [VaultClipboardClearWorker] to wipe it after the timeout. The worker
     * receives only a SHA-256 hash of the value, never the secret itself.
     * The 30s clear is best-effort under Doze/OEM battery killers.
     */
    fun copySecret(context: Context, value: String, label: String = "Toolz secret") {
        if (value.isEmpty()) return
        SensitiveClipboard.copy(context, value, label)
        runCatching { VaultClipboardClearWorker.schedule(context, value, CLEAR_TIMEOUT_SECONDS) }
    }
}
