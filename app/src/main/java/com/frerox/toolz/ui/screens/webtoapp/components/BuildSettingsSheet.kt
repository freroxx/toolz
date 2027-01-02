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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.webtoapp.DiagnosticStatus
import com.frerox.toolz.data.webtoapp.WebToAppBuildSettings
import com.frerox.toolz.data.webtoapp.WebsiteCompatibilityReport
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildSettingsSheet(
    settings: WebToAppBuildSettings,
    hasReleaseKeystore: Boolean,
    onUpdateSettings: ((WebToAppBuildSettings) -> WebToAppBuildSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        stringResource(R.string.w2a_build_config_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Target SDK ${settings.targetSdk} · Min SDK ${settings.minSdk} · Compile SDK ${settings.compileSdk}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ExpressiveSurface(
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        stringResource(R.string.w2a_default_signing_flavor),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.frerox.toolz.ui.components.ExpressiveFilterChip(
                            selected = settings.defaultFlavor == "DEBUG",
                            onClick = { onUpdateSettings { it.copy(defaultFlavor = "DEBUG") } },
                            label = { Text("Debug (Fast)") },
                        )
                        com.frerox.toolz.ui.components.ExpressiveFilterChip(
                            selected = settings.defaultFlavor == "RELEASE",
                            enabled = hasReleaseKeystore,
                            onClick = { onUpdateSettings { it.copy(defaultFlavor = "RELEASE") } },
                            label = { Text(if (hasReleaseKeystore) "Release (.p12)" else "Release (No Key)") },
                        )
                    }
                }
            }

            ExpressiveSurface(
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.w2a_auto_bump_version),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(R.string.w2a_auto_bump_version_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        com.frerox.toolz.ui.components.ExpressiveSwitch(
                            checked = settings.autoBumpVersionCodeOnRebuild,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(autoBumpVersionCodeOnRebuild = checked) }
                            },
                        )
                    }

                    ExpressiveDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.w2a_auto_install_after_build),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stringResource(R.string.w2a_auto_install_after_build_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        com.frerox.toolz.ui.components.ExpressiveSwitch(
                            checked = settings.autoInstallAfterBuild,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(autoInstallAfterBuild = checked) }
                            },
                        )
                    }
                }
            }

            ExpressiveSurface(
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.w2a_custom_sdk_scope),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.w2a_custom_sdk_scope_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SdkStepperRow(
                        label = stringResource(R.string.w2a_min_sdk),
                        value = settings.minSdk,
                        min = 26,
                        max = settings.targetSdk,
                        onChange = { v -> onUpdateSettings { it.copy(minSdk = v) } },
                    )
                    SdkStepperRow(
                        label = stringResource(R.string.w2a_target_sdk),
                        value = settings.targetSdk,
                        min = settings.minSdk,
                        max = settings.compileSdk,
                        onChange = { v -> onUpdateSettings { it.copy(targetSdk = v) } },
                    )
                    SdkStepperRow(
                        label = stringResource(R.string.w2a_compile_sdk),
                        value = settings.compileSdk,
                        min = 34,
                        max = 37,
                        onChange = { v -> onUpdateSettings { it.copy(compileSdk = v) } },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SdkStepperRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        ExpressiveIconButton(
            onClick = { onChange((value - 1).coerceAtLeast(min)) },
            enabled = value > min,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(18.dp))
        }
        Text(
            text = "API $value",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        ExpressiveIconButton(
            onClick = { onChange((value + 1).coerceAtMost(max)) },
            enabled = value < max,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase $label", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun WebsiteCompatibilityDialog(
    report: WebsiteCompatibilityReport,
    onDismiss: () -> Unit,
) {
    com.frerox.toolz.ui.components.ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Compatibility Check", fontWeight = FontWeight.Bold)
                Text(
                    report.summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                report.checks.forEach { check ->
                    val (icon, tint) = when (check.status) {
                        DiagnosticStatus.PASS -> Icons.Rounded.CheckCircle to Color(0xFF16A34A)
                        DiagnosticStatus.WARN -> Icons.Rounded.Warning to Color(0xFFD97706)
                        DiagnosticStatus.FAIL -> Icons.Rounded.Error to Color(0xFFDC2626)
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Column {
                            Text(check.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDismiss) {
                Text("Done")
            }
        },
    )
}
