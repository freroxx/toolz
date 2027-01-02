/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp.components

import android.app.Activity
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.webtoapp.remote.DetectedWebApp
import com.frerox.toolz.data.webtoapp.remote.RemoteAppStatus
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteControlSheet(
    app: DetectedWebApp,
    status: RemoteAppStatus?,
    isRemoteSupported: Boolean,
    privilegedReady: Boolean,
    manageablePermissions: List<Pair<String, String>>,
    permissionStates: Map<String, Boolean>,
    onDismiss: () -> Unit,
    onPing: () -> Unit,
    onCreatePairingIntent: (Boolean) -> android.content.Intent,
    onSendCommand: (method: String, arg: String?, extras: Bundle?) -> Unit,
    onForceStop: () -> Unit,
    onClearData: () -> Unit,
    onTogglePermission: (String, Boolean) -> Unit,
    onSilentUninstall: () -> Unit,
    onOpenPrivilegedStatus: () -> Unit,
    onLaunchApp: () -> Unit,
    onUninstallApp: () -> Unit,
) {
    var navigateUrl by remember { mutableStateOf("https://") }
    var jsSnippet by remember { mutableStateOf("") }

    val pairingLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            onPing()
        }
    }

    LaunchedEffect(app.packageName) {
        onPing()
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .fadingEdges(scrollState, top = 12.dp, bottom = 24.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${app.packageName} · v${app.versionName} (${app.versionCode})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ToolzOutlinedExpressiveButton(onClick = onLaunchApp) {
                    Icon(Icons.Rounded.OpenInNew, null)
                    Text(stringResource(R.string.w2a_open), modifier = Modifier.padding(start = 6.dp))
                }
            }

            if (!isRemoteSupported) {
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Text(
                        text = "Remote Control requires Android 9 (API 28) or higher for certificate-pinned caller verification.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else if (!app.remoteEnabled) {
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Text(
                        text = "Remote Control is disabled in this app's build configuration. Enable it in Step 4 and rebuild to control it remotely.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                // Status Card
                ExpressiveCard(onClick = onPing, compactGlass = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.VerifiedUser,
                                null,
                                tint = if (status?.paired == true) Color(0xFF10B981) else Color(0xFFF59E0B),
                            )
                            Text(
                                text = when {
                                    status == null -> "Checking connection…"
                                    !status.paired -> "Pairing required"
                                    status.running -> "Connected · App running"
                                    else -> "Paired · App idle"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (status?.paired == true) {
                            if (status.currentUrl.isNotBlank()) {
                                Text(
                                    text = "URL: ${status.currentUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "Cache: ${status.cacheBytes / 1024} KB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        status?.error?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                if (status?.paired != true) {
                    ToolzExpressiveButton(
                        onClick = { pairingLauncher.launch(onCreatePairingIntent(false)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Pair with ${app.appName}")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToolzExpressiveButton(
                            onClick = { onSendCommand("reload", null, null) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Refresh, null)
                            Text("Reload", modifier = Modifier.padding(start = 6.dp))
                        }
                        ToolzOutlinedExpressiveButton(
                            onClick = { onSendCommand("clear_cache", null, null) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Clear Cache")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToolzOutlinedExpressiveButton(
                            onClick = { onSendCommand("clear_cookies", null, null) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Clear Cookies")
                        }
                        ToolzOutlinedExpressiveButton(
                            onClick = { onSendCommand("revoke_pairing", null, null) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.LinkOff, null)
                            Text("Revoke", modifier = Modifier.padding(start = 6.dp))
                        }
                    }

                    // Safe HTTPS-only navigate
                    ExpressiveOutlinedTextField(
                        value = navigateUrl,
                        onValueChange = { navigateUrl = it },
                        label = { Text("Navigate (https:// allowed hosts only)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    )
                    ToolzOutlinedExpressiveButton(
                        onClick = { onSendCommand("navigate", navigateUrl.trim(), null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Navigate")
                    }

                    // Separate JS Injection opt-in
                    if (app.jsInjectionEnabled) {
                        ExpressiveOutlinedTextField(
                            value = jsSnippet,
                            onValueChange = { jsSnippet = it },
                            label = { Text("Live JavaScript Snippet") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        )
                        ToolzOutlinedExpressiveButton(
                            onClick = { onSendCommand("inject_js", jsSnippet, null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Code, null)
                            Text("Run Script", modifier = Modifier.padding(start = 6.dp))
                        }
                        ToolzOutlinedExpressiveButton(
                            onClick = { onSendCommand("clear_live_files", null, null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Clear Live File Overrides")
                        }
                    } else {
                        Text(
                            text = "Live JS/CSS injection was not opted-in for this build.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Privileged Controls (Root / Shizuku / Sui)
            if (privilegedReady) {
                val localPermStates = remember(app.packageName, permissionStates) {
                    mutableStateMapOf<String, Boolean>().apply { putAll(permissionStates) }
                }
                ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = Color(0xFF10B981))
                            Text("Privileged Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ToolzOutlinedExpressiveButton(onClick = onForceStop, modifier = Modifier.weight(1f)) {
                                Text("Force Stop")
                            }
                            ToolzOutlinedExpressiveButton(onClick = onClearData, modifier = Modifier.weight(1f)) {
                                Text("Clear Data")
                            }
                        }
                        manageablePermissions.forEach { (perm, label) ->
                            val granted = localPermStates[perm] == true
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                ExpressiveSwitch(
                                    checked = granted,
                                    onCheckedChange = { next ->
                                        localPermStates[perm] = next
                                        onTogglePermission(perm, next)
                                    },
                                )
                            }
                        }
                    }
                }

                ToolzOutlinedExpressiveButton(
                    onClick = onSilentUninstall,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                    Text("Silent Uninstall (Shizuku/Root)", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                ToolzOutlinedExpressiveButton(
                    onClick = onOpenPrivilegedStatus,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, null)
                    Text("Unlock Silent Uninstall & Permissions", modifier = Modifier.padding(start = 6.dp))
                }
            }

            ToolzOutlinedExpressiveButton(
                onClick = onUninstallApp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                Text("Uninstall App", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}
