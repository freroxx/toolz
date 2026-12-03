/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.webtoapp.template

import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/**
 * Exported pairing activity launched by Toolz via startActivityForResult.
 * Verifies caller identity & signing certificate on API 28+ before prompting the user.
 */
class PairingActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_REVOKE = "com.frerox.toolz.EXTRA_REVOKE"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val config = WebAppConfig.load(this)
        val caller = callingPackage

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
            !config.remoteControlEnabled ||
            !PinnedToolzCertificates.verifyToolzCaller(this, caller, config)
        ) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        if (intent?.getBooleanExtra(EXTRA_REVOKE, false) == true) {
            PairingStore.revoke(this)
            setResult(RESULT_OK)
            finish()
            return
        }

        if (PairingStore.isPaired(this, caller)) {
            setResult(RESULT_OK)
            finish()
            return
        }

        val jsWarning = if (config.remoteJsInjectionEnabled) {
            "\n\nNote: Live JS/CSS injection is enabled on this app, which allows Toolz to inspect or modify loaded pages."
        } else {
            ""
        }

        AlertDialog.Builder(this)
            .setTitle("Allow Toolz Remote Control?")
            .setMessage("Allow Toolz to inspect status, reload, navigate allowed pages, and clear cache for ${config.appName}?$jsWarning")
            .setCancelable(false)
            .setPositiveButton("Allow") { _, _ ->
                PairingStore.approve(this, caller!!)
                setResult(RESULT_OK)
                finish()
            }
            .setNegativeButton("Deny") { _, _ ->
                setResult(RESULT_CANCELED)
                finish()
            }
            .setOnCancelListener {
                setResult(RESULT_CANCELED)
                finish()
            }
            .show()
    }
}
