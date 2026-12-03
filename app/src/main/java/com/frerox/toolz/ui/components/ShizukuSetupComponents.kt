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

package com.frerox.toolz.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.util.shizuku.ShizukuHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuSetupBottomSheet(
    onDismiss: () -> Unit,
    onAuthorized: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val binderAlive by ShizukuHelper.binderAlive.collectAsStateWithLifecycle()
    val authorizedFlow by ShizukuHelper.authorizedState.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner, context) {
        ShizukuHelper.init(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ShizukuHelper.refreshStates()
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val installed = remember(refreshTick, binderAlive) { ShizukuHelper.isInstalled(context) }
    val running = remember(refreshTick, binderAlive) { binderAlive || ShizukuHelper.isRunning() }
    val authorized = remember(refreshTick, authorizedFlow) { authorizedFlow || ShizukuHelper.isAuthorized() }
    val isSui = remember(refreshTick, binderAlive) { ShizukuHelper.isSui() }
    val isRoot = remember(refreshTick, binderAlive) { ShizukuHelper.isRootBinaryAvailable() }
    val backendMode = remember(refreshTick, binderAlive, authorized) { ShizukuHelper.backendMode() }
    var denied by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = ExtraLargeExpressiveShape
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fadingEdges(scrollState, top = 8.dp, bottom = 16.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(
                        if (isSui || isRoot) Icons.Rounded.AdminPanelSettings else Icons.Rounded.Security,
                        contentDescription = null,
                        modifier = Modifier.padding(10.dp).size(22.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (isSui) "Sui & Shizuku Setup" else "Shizuku & Sui Setup",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = when (backendMode) {
                            ShizukuHelper.BackendMode.SUI -> "Sui module active (Root • UID 0)"
                            ShizukuHelper.BackendMode.SHIZUKU_ROOT -> "Shizuku active (Root • UID 0)"
                            ShizukuHelper.BackendMode.SHIZUKU_ADB -> "Shizuku active (Wireless ADB • UID 2000)"
                            ShizukuHelper.BackendMode.ROOT_SU -> "Rooted device detected (su available)"
                            ShizukuHelper.BackendMode.NONE -> "Unrooted & rooted privileged bridge"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (!installed && !running) {
                ShizukuNotInstalledView(context, isRoot = isRoot)
            } else if (!running) {
                ShizukuNotRunningView(context, isRoot = isRoot)
            } else if (!authorized) {
                ShizukuAllowView(
                    context = context,
                    isSui = isSui,
                    denied = denied,
                    onGrant = {
                        ShizukuHelper.requestAuthorization { granted ->
                            refreshTick++
                            if (granted) {
                                denied = false
                                onAuthorized()
                            } else {
                                denied = true
                            }
                        }
                    }
                )
            } else {
                ShizukuDoneView(backendMode = backendMode)
            }

            Spacer(Modifier.height(24.dp))

            ToolzExpressiveButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = BouncyShape
            ) {
                Text(if (authorized) "Done" else "Close")
            }
        }
    }
}

@Composable
private fun ShizukuNotInstalledView(context: Context, isRoot: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (isRoot) {
                "Root access was detected on this device. Install Sui (Magisk/KernelSU/APatch module) for seamless zero-app integration, or install Shizuku."
            } else {
                "Install Shizuku to unlock background clipboard capture, cache trimming, and deep cleanup without root."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (isRoot) {
            ToolzExpressiveButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Sui/releases"))
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MediumExpressiveShape
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                Spacer(Modifier.width(10.dp))
                Text("Get Sui Module (Root)")
            }
        }

        ToolzExpressiveButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=moe.shizuku.privileged.api"))
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MediumExpressiveShape
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
            Spacer(Modifier.width(10.dp))
            Text("Get Shizuku on Play Store")
        }

        ToolzOutlinedExpressiveButton(
            onClick = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MediumExpressiveShape
        ) {
            Text("Download Shizuku APK")
        }
    }
}

@Composable
private fun ShizukuNotRunningView(context: Context, isRoot: Boolean) {
    Column {
        Text(
            if (isRoot) {
                "Shizuku is installed but not running. Start it with Root in the Shizuku app, or use the Sui module."
            } else {
                "Shizuku is installed but the service is not running. Start it via Wireless Debugging:"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))

        val steps = if (isRoot) {
            listOf(
                "Open the Shizuku app" to Icons.Rounded.Launch,
                "Tap 'Start' under 'Start (for rooted devices)'" to Icons.Rounded.AdminPanelSettings,
                "Grant root permission when prompted" to Icons.Rounded.VerifiedUser,
            )
        } else {
            listOf(
                "Open the Shizuku app" to Icons.Rounded.Launch,
                "Enable Wireless Debugging in Developer Options" to Icons.Rounded.SettingsEthernet,
                "Pair device (first time only)" to Icons.Rounded.Link,
                "Tap 'Start' in Shizuku" to Icons.Rounded.PlayArrow,
            )
        }

        steps.forEachIndexed { index, (text, icon) ->
            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "${index + 1}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(18.dp))

        ToolzOutlinedExpressiveButton(
            onClick = {
                val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                if (intent != null) {
                    runCatching { context.startActivity(intent) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MediumExpressiveShape
        ) {
            Text("Open Shizuku")
        }
    }
}

@Composable
private fun ShizukuAllowView(
    context: Context,
    isSui: Boolean,
    denied: Boolean,
    onGrant: () -> Unit
) {
    Column {
        Text(
            if (isSui) {
                "Sui is active on this rooted device. Authorize Toolz to use Sui's privileged API."
            } else {
                "Shizuku is running — allow Toolz to use it for background clipboard, cache trimming, and leftover scans."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(20.dp))

        ToolzExpressiveButton(
            onClick = onGrant,
            modifier = Modifier.fillMaxWidth(),
            shape = MediumExpressiveShape
        ) {
            Text(if (isSui) "Allow Sui" else "Allow Shizuku")
        }

        if (denied) {
            Spacer(Modifier.height(14.dp))
            Text(
                if (isSui) {
                    "Denied — open your root manager's Sui interface (or Magisk/KernelSU module UI) and allow Toolz."
                } else {
                    "Denied — enable Toolz manually inside the Shizuku app."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            if (!isSui) {
                Spacer(Modifier.height(12.dp))
                ToolzOutlinedExpressiveButton(
                    onClick = {
                        val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                        if (intent != null) {
                            runCatching { context.startActivity(intent) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MediumExpressiveShape
                ) {
                    Text("Manage in Shizuku")
                }
            }
        }
    }
}

@Composable
private fun ShizukuDoneView(backendMode: ShizukuHelper.BackendMode) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            Icons.Rounded.VerifiedUser,
            null,
            modifier = Modifier.size(60.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        Text(
            when (backendMode) {
                ShizukuHelper.BackendMode.SUI -> "Sui Authorized!"
                ShizukuHelper.BackendMode.SHIZUKU_ROOT -> "Shizuku (Root) Authorized!"
                else -> "Shizuku Authorized!"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Toolz has full privileged access for clipboard, cache cleanup, and automation.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
