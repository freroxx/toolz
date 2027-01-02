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

package com.frerox.toolz.ui.screens.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.frerox.toolz.MainActivity
import com.frerox.toolz.R
import com.frerox.toolz.data.focus.FocusEnforcementState
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.theme.ToolzTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Single blocking screen launched by [com.frerox.toolz.service.FocusFlowAccessibilityService].
 * Runs as a singleInstance Activity so system navigation, gestures, notification shade,
 * lock screen, and power menu remain responsive at all times.
 *
 * Safety invariant: turning off the screen and reopening the phone automatically dismisses
 * this screen so a user can never be stuck after locking/unlocking the device.
 */
class FocusLockActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_locked_package"
        const val EXTRA_APP_NAME = "extra_locked_app_name"
        const val EXTRA_IS_SESSION_BLOCK = "extra_is_session_block"
        const val EXTRA_IS_MANUAL_BLOCK = "extra_is_manual_block"
        const val EXTRA_USED_MILLIS = "extra_used_millis"
        const val EXTRA_LIMIT_MILLIS = "extra_limit_millis"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String,
            isSessionBlock: Boolean,
            isManualBlock: Boolean = false,
            usedMillis: Long = 0L,
            limitMillis: Long = 0L,
        ): Intent = Intent(context, FocusLockActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_IS_SESSION_BLOCK, isSessionBlock)
            putExtra(EXTRA_IS_MANUAL_BLOCK, isManualBlock)
            putExtra(EXTRA_USED_MILLIS, usedMillis)
            putExtra(EXTRA_LIMIT_MILLIS, limitMillis)
        }
    }

    private var lockedPackage by mutableStateOf("")
    private var appName by mutableStateOf("")
    private var isSessionBlock by mutableStateOf(false)
    private var isManualBlock by mutableStateOf(false)
    private var usedMillis by mutableStateOf(0L)
    private var limitMillis by mutableStateOf(0L)
    private var screenEventReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableTransitionAnimation()
        enableEdgeToEdge()
        readExtras(intent)
        registerScreenToggleReceiver()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exitToHome()
            }
        })

        setContent {
            ToolzTheme {
                LaunchedEffect(lockedPackage, isSessionBlock) {
                    if (shouldDismissNow()) {
                        dismissSilently()
                    }
                }
                FocusLockScreen(
                    packageName = lockedPackage,
                    appName = appName.ifBlank { lockedPackage },
                    isSessionBlock = isSessionBlock,
                    isManualBlock = isManualBlock,
                    usedMillis = usedMillis,
                    limitMillis = limitMillis,
                    onExitToHome = { exitToHome() },
                    onOpenFocusFlow = { openFocusFlow() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        FocusEnforcementState.isLockActivityVisible = true
        if (shouldDismissNow()) {
            dismissSilently()
        }
    }

    override fun onPause() {
        super.onPause()
        FocusEnforcementState.isLockActivityVisible = false
    }

    override fun onDestroy() {
        FocusEnforcementState.isLockActivityVisible = false
        screenEventReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
            screenEventReceiver = null
        }
        super.onDestroy()
    }

    private fun shouldDismissNow(): Boolean {
        if (lockedPackage.isNotBlank() && FocusEnforcementState.isSnoozed(lockedPackage)) {
            return true
        }
        if (isSessionBlock && !isManualBlock && !FocusEnforcementState.isFocusSessionActive) {
            return true
        }
        return false
    }

    private fun registerScreenToggleReceiver() {
        if (screenEventReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> {
                        dismissSilently()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
            screenEventReceiver = receiver
        } catch (_: Exception) {
        }
    }

    private fun disableTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun readExtras(intent: Intent?) {
        if (intent == null) return
        lockedPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
        isSessionBlock = intent.getBooleanExtra(EXTRA_IS_SESSION_BLOCK, false)
        isManualBlock = intent.getBooleanExtra(EXTRA_IS_MANUAL_BLOCK, false)
        usedMillis = intent.getLongExtra(EXTRA_USED_MILLIS, 0L)
        limitMillis = intent.getLongExtra(EXTRA_LIMIT_MILLIS, 0L)
    }

    private fun dismissSilently() {
        FocusEnforcementState.isLockActivityVisible = false
        if (lockedPackage.isNotBlank()) {
            FocusEnforcementState.markDismissed(lockedPackage)
        } else {
            FocusEnforcementState.bumpEpoch()
        }
        try {
            finishAndRemoveTask()
        } catch (_: Exception) {
            finish()
        }
        disableTransitionAnimation()
    }

    private fun exitToHome() {
        FocusEnforcementState.isLockActivityVisible = false
        if (lockedPackage.isNotBlank()) {
            FocusEnforcementState.markDismissed(lockedPackage)
        } else {
            FocusEnforcementState.bumpEpoch()
        }
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
        } catch (_: Exception) {
        }
        try {
            finishAndRemoveTask()
        } catch (_: Exception) {
            finish()
        }
        disableTransitionAnimation()
    }

    private fun openFocusFlow() {
        FocusEnforcementState.isLockActivityVisible = false
        if (lockedPackage.isNotBlank()) {
            FocusEnforcementState.markDismissed(lockedPackage)
        } else {
            FocusEnforcementState.bumpEpoch()
        }
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                putExtra(MainActivity.EXTRA_NAVIGATE_TO, Screen.FocusFlow.route)
            }
            startActivity(intent)
        } catch (_: Exception) {
            exitToHome()
            return
        }
        try {
            finishAndRemoveTask()
        } catch (_: Exception) {
            finish()
        }
        disableTransitionAnimation()
    }
}

@Composable
private fun FocusLockScreen(
    packageName: String,
    appName: String,
    isSessionBlock: Boolean,
    isManualBlock: Boolean,
    usedMillis: Long,
    limitMillis: Long,
    onExitToHome: () -> Unit,
    onOpenFocusFlow: () -> Unit,
) {
    val context = LocalContext.current
    val appIcon by produceState<android.graphics.Bitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(packageName).toBitmap(width = 160, height = 160)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    val accentColor = if (isSessionBlock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val containerColor = if (isSessionBlock) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val onContainerColor = if (isSessionBlock) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer

    ExpressiveSurface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        val lockScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .fadingEdges(scrollState = lockScrollState, top = 16.dp, bottom = 24.dp)
                .verticalScroll(lockScrollState)
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(28.dp),
                    color = containerColor,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val iconBitmap = appIcon
                        if (iconBitmap != null) {
                            Image(
                                bitmap = iconBitmap.asImageBitmap(),
                                contentDescription = appName,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            )
                        } else {
                            Icon(
                                imageVector = if (isSessionBlock) Icons.Rounded.HourglassTop else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = onContainerColor,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }
                }
                ExpressiveSurface(
                    shape = CircleShape,
                    color = accentColor,
                    border = BorderStroke(3.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.BottomEnd),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (isSessionBlock) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            Text(
                text = when {
                    isManualBlock -> "$appName is blocked"
                    isSessionBlock -> stringResource(R.string.st_FocusLock_MessageSession, appName)
                    else -> stringResource(R.string.st_FocusLock_MessageLimit, appName)
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = when {
                    isManualBlock -> "This app is blocked manually. Open Focus Flow to unblock it."
                    isSessionBlock -> stringResource(R.string.focus_lock_session_subtitle)
                    else -> stringResource(R.string.st_FocusLock_Subtitle)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (!isSessionBlock && !isManualBlock && limitMillis > 0L) {
                Spacer(Modifier.height(24.dp))
                ExpressiveSurface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.focus_lock_used_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${formatDurationShort(usedMillis)} / ${formatDurationShort(limitMillis)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                            progress = { (usedMillis.toFloat() / limitMillis.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.error,
                            trackColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(36.dp))

            com.frerox.toolz.ui.components.ToolzExpressiveButton(
                onClick = onExitToHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.focus_lock_btn_home),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(Modifier.height(12.dp))

            com.frerox.toolz.ui.components.ToolzTonalExpressiveButton(
                onClick = onOpenFocusFlow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = CircleShape,
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.focus_lock_btn_open_focus_flow),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private fun formatDurationShort(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return when {
        h > 0L && m > 0L -> "${h}h ${m}m"
        h > 0L -> "${h}h"
        else -> "${m}m"
    }
}
