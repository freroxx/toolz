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

package com.frerox.toolz.service

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.frerox.toolz.data.clipboard.ClipboardCaptureProcessor
import com.frerox.toolz.data.clipboard.ClipboardCaptureState
import com.frerox.toolz.data.clipboard.ClipboardHashing
import com.frerox.toolz.data.clipboard.ClipboardSelfCopyGuard
import com.frerox.toolz.data.clipboard.ClipboardSource
import com.frerox.toolz.data.clipboard.readSystemClipboardPayload
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.ui.components.ClipboardPopup
import com.frerox.toolz.ui.theme.ToolzTheme
import com.frerox.toolz.util.VibrationManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Transparent host for the quick clipboard switcher. Uses [AppCompatActivity]
 * so locked clips can show a BiometricPrompt.
 */
@AndroidEntryPoint
class ClipboardPopupActivity : AppCompatActivity() {

    @Inject lateinit var clipboardCaptureProcessor: ClipboardCaptureProcessor
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var fontRepository: com.frerox.toolz.data.skin.FontRepository
    @Inject lateinit var vibrationManager: VibrationManager

    private var clipboardFocusJob: Job? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        com.frerox.toolz.ToolzForegroundTracker.onWindowFocusChanged(hasFocus)
        clipboardFocusJob?.cancel()
        if (hasFocus) {
            captureClipboardOnFocus()
        }
    }

    private fun captureClipboardOnFocus() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboardFocusJob = lifecycleScope.launch {
            val monitoring = withContext(Dispatchers.IO) {
                runCatching { settingsRepository.clipboardMonitoringEnabled.first() }.getOrDefault(false)
            }
            if (!monitoring) return@launch
            for (delayMs in longArrayOf(0L, 160L, 380L)) {
                if (delayMs > 0L) delay(delayMs)
                if (!hasWindowFocus()) return@launch
                val payload = readSystemClipboardPayload(
                    context = this@ClipboardPopupActivity,
                    manager = cm,
                    source = ClipboardSource.TILE,
                ) ?: continue
                val fingerprint = ClipboardHashing.payloadFingerprint(payload)
                if (ClipboardSelfCopyGuard.consume(payload)) {
                    ClipboardCaptureState.markHandled(payload.clipTimestamp, fingerprint)
                    return@launch
                }
                if (ClipboardCaptureState.isAlreadyHandled(payload.clipTimestamp, fingerprint)) {
                    return@launch
                }
                val exclude = withContext(Dispatchers.IO) {
                    runCatching { settingsRepository.clipboardExcludeSensitive.first() }.getOrDefault(false)
                }
                val result = withContext(Dispatchers.IO) {
                    clipboardCaptureProcessor.process(payload, exclude)
                }
                if (result.outcome != ClipboardCaptureProcessor.Outcome.FAILED) {
                    ClipboardCaptureState.markHandled(payload.clipTimestamp, fingerprint)
                }
                return@launch
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.setDimAmount(0f)

        setContent {
            val hapticEnabled by settingsRepository.hapticFeedback.collectAsState(initial = true)
            val adaptiveTextFonts by settingsRepository.adaptiveTextFonts.collectAsState(initial = true)
            val appFontFamily = com.frerox.toolz.data.skin.rememberAppFontFamily(fontRepository)
            ToolzTheme(
                hapticEnabled = hapticEnabled,
                adaptiveTextFonts = adaptiveTextFonts,
                appFontFamily = appFontFamily,
                vibrationManager = vibrationManager
            ) {
                ClipboardPopup(
                    onDismiss = { finish() },
                    onManageHistory = { finish() },
                )
            }
        }
    }

    companion object {
        const val EXTRA_SOURCE = "extra_source"
    }
}
