/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.webtoapp.remote.PrivilegedAccessStatus
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivilegedStatusSheet(
    status: PrivilegedAccessStatus,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenPrivilegedSettings: () -> Unit,
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = if (status.isPrivilegedReady) Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.w2a_privileged_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = status.displayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (status.isPrivilegedReady) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ExpressiveIconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.w2a_refresh_status))
                }
            }

            ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusLine("Master Switch (Settings)", if (status.masterEnabled) "Enabled" else "Disabled", status.masterEnabled)
                    StatusLine("Web to App Toggle", if (status.toolEnabled) "Enabled" else "Disabled", status.toolEnabled)
                    StatusLine("Shizuku / Sui Binder", if (status.shizukuRunning) "Running" else "Not Running", status.shizukuRunning)
                    StatusLine("Shizuku Permission", if (status.shizukuAuthorized) "Authorized" else "Not Granted", status.shizukuAuthorized)
                    StatusLine("Root (su) Binary", if (status.rootAvailable) "Detected" else "Not Detected", status.rootAvailable)
                }
            }

            ExpressiveCard(onClick = {}, enabled = false, compactGlass = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (status.isPrivilegedReady) "Privileged Features Active" else "Optional Enhancements",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• Silent 1-tap APK install & version updates\n• Silent uninstall from My Apps\n• Force-stop & clear app data without Remote Control\n• Pre-grant or revoke Camera, Mic, Location & Notifications",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (status.masterEnabled && status.shizukuRunning && !status.shizukuAuthorized) {
                ToolzExpressiveButton(
                    onClick = onRequestShizukuPermission,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Grant Shizuku Permission")
                }
            }

            ToolzOutlinedExpressiveButton(
                onClick = {
                    onDismiss()
                    onOpenPrivilegedSettings()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Settings, null)
                Text("Open Privileged Access Settings", modifier = Modifier.padding(start = 8.dp))
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) Color(0xFF10B981) else Color(0xFFF59E0B),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
