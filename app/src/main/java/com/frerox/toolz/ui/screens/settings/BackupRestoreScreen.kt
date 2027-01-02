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

package com.frerox.toolz.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.frerox.toolz.R
import com.frerox.toolz.data.backup.BackupCategory
import com.frerox.toolz.data.backup.BackupItem
import com.frerox.toolz.data.backup.BackupProtection
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.util.secure.SecureContainer

/**
 * Custom contract to support initial directory hint.
 */
class OpenDocumentWithInitial(private val initialUri: Uri?) : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return super.createIntent(context, input).apply {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
    }
}

/**
 * BackupRestoreScreen.
 *
 * Redesign notes:
 *  - Real M3 Expressive text: sentence case, standard type scale weights. The old
 *    ALL-CAPS + FontWeight.Black + letterSpacing headers were poster-design, not M3 —
 *    removed everywhere, including the "DO NOT CLOSE THE APP" shouting during progress.
 *  - Color and shape now carry emphasis (tonal surfaces, a colored category icon,
 *    a filled vs. outlined action pairing) instead of typographic loudness.
 *  - Added a real confirmation state: after a backup or restore finishes, the action
 *    card reflects that plainly ("Backup created just now") instead of just resetting
 *    back to the same buttons with no memory of what happened.
 *  - Custom interval now opens as a full ExpressiveCard-styled sheet-like dialog that
 *    matches the rest of the screen instead of a plain system Dialog with a raw Slider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    viewModel: BackupRestoreViewModel,
    initialRestoreUri: String? = null,
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    LaunchedEffect(initialRestoreUri) {
        if (!initialRestoreUri.isNullOrBlank() && initialRestoreUri != "{initialUri}") {
            runCatching {
                val parsed = android.net.Uri.parse(initialRestoreUri)
                if (parsed.scheme == "content" || parsed.scheme == "file") {
                    viewModel.prepareRestore(parsed)
                }
            }
        }
    }
    var showCustomIntervalDialog by remember { mutableStateOf(false) }
    var showProtectionDialog by remember { mutableStateOf(false) }

    // Directory hint: points the picker at Documents/Toolz_Backups.
    val initialUri = remember {
        "content://com.android.externalstorage.documents/document/primary%3ADocuments%2FToolz_Backups".toUri()
    }

    val backupPicker = rememberLauncherForActivityResult(
        contract = OpenDocumentWithInitial(initialUri)
    ) { uri: Uri? ->
        uri?.let { viewModel.prepareRestore(it) }
    }

    val liquidGlass = LocalLiquidGlassEnabled.current
    val topBarShape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)

    Scaffold(
        topBar = {
            ExpressiveSurface(
                shape = topBarShape,
                color = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = if (liquidGlass) 0.dp else 8.dp,
                modifier = Modifier.liquidGlassEffect(shape = topBarShape),
            ) {
                ExpressiveTopAppBar(
                    title = stringResource(R.string.st_Backup_Title),
                    subtitle = stringResource(R.string.st_Backup_Subtitle),
                    navigationIcon = {
                        ExpressiveIconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.st_SettingsScreen_u1v2))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        },
        containerColor = Color.Transparent,
        modifier = Modifier.toolzBackground(),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .fadingEdges(top = 16.dp, bottom = 24.dp)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            AnimatedVisibility(visible = uiState.error != null) {
                uiState.error?.let { err ->
                    ExpressiveCard(
                        onClick = { viewModel.clearError() },
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        compactGlass = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            ExpressiveIconButton(
                                onClick = { viewModel.clearError() },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.st_SearchScreen_ws_dl_dismiss),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            StaggeredEntrance(index = 0) {
                ActionSection(
                    isExporting = uiState.isExporting,
                    isImporting = uiState.isImporting,
                    progress = uiState.progress,
                    progressFraction = uiState.progressFraction,
                    hasError = uiState.error != null,
                    historyDeferred = uiState.importResult?.historyImportDeferred == true,
                    historySkipped = uiState.importResult?.historyImportSkipped == true,
                    onCreateBackup = { showProtectionDialog = true },
                    onRestoreFile = {
                        backupPicker.launch(arrayOf("application/octet-stream", "*/*"))
                    }
                )
            }

            StaggeredEntrance(index = 1) {
                SectionHeader(
                    title = stringResource(R.string.st_Backup_Section_Include_Title),
                    onSelectAll = { viewModel.selectAll() },
                    onSelectNone = { viewModel.selectNone() }
                )
            }

            BackupCategory.entries.forEachIndexed { index, category ->
                StaggeredEntrance(index = index + 2) {
                    CategorySelectionCard(
                        category = category,
                        selectedItems = uiState.selectedItems,
                        onToggleItem = { viewModel.toggleItem(it) },
                        onToggleCategory = { viewModel.toggleCategory(it) }
                    )
                }
            }

            StaggeredEntrance(index = BackupCategory.entries.size + 2) {
                AutoBackupSection(
                    currentFrequency = uiState.backupFrequency,
                    customDays = uiState.customAutoBackupDays,
                    notificationsEnabled = uiState.backupNotifications,
                    onFrequencyChange = { viewModel.setBackupFrequency(it) },
                    onToggleNotifications = { viewModel.setBackupNotifications(it) },
                    onShowCustomInterval = { showCustomIntervalDialog = true }
                )
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    if (showCustomIntervalDialog) {
        CustomIntervalDialog(
            initialDays = uiState.customAutoBackupDays,
            onDismiss = { showCustomIntervalDialog = false },
            onConfirm = {
                viewModel.setCustomAutoBackupDays(it)
                viewModel.setBackupFrequency("Custom")
                showCustomIntervalDialog = false
            }
        )
    }

    if (showProtectionDialog) {
        BackupProtectionDialog(
            historySelected = uiState.selectedItems.contains(BackupItem.WHISPER_HISTORY),
            credentialsSelected = uiState.selectedItems.contains(BackupItem.PASSWORDS) ||
                uiState.selectedItems.contains(BackupItem.AI_KEYS),
            onDismiss = { showProtectionDialog = false },
            onConfirm = { protection ->
                showProtectionDialog = false
                viewModel.createBackup(protection)
            },
        )
    }

    uiState.pendingEncryptedRestore?.let { uri ->
        BackupUnlockDialog(
            errorMessage = uiState.error,
            onDismiss = { viewModel.cancelPendingRestore() },
            onConfirm = { secret -> viewModel.restoreBackup(uri, secret) },
        )
    }
}

/**
 * Chooses whether the archive is plain or wrapped in an authenticated
 * container. Uses a full-width Material 3 Expressive bottom sheet so option
 * chips never squash or wrap awkwardly.
 */
private enum class ProtectionChoice { NONE, PIN, PASSWORD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupProtectionDialog(
    historySelected: Boolean,
    credentialsSelected: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (BackupProtection) -> Unit,
) {
    // History always forces a real password; credentials force some secret
    // (PIN or password). The no-protection option is hidden in both cases.
    val secretRequired = historySelected || credentialsSelected
    var choice by remember { mutableStateOf(ProtectionChoice.PASSWORD) }
    var secret by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    val mode = if (choice == ProtectionChoice.PIN) {
        SecureContainer.SecretMode.PIN
    } else {
        SecureContainer.SecretMode.PASSWORD
    }
    val assessment = SecureContainer.assessSecret(secret, mode)
    val mismatch = confirm.isNotEmpty() && secret != confirm
    val needsSecret = choice != ProtectionChoice.NONE
    val canSubmit = !needsSecret || (assessment.valid && secret == confirm)

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveSurface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.st_Backup_Protect_Title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.st_Backup_Protect_Desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (secretRequired) {
                ExpressiveSurface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            stringResource(
                                if (historySelected) {
                                    R.string.st_Backup_History_RequiresPasswordHint
                                } else {
                                    R.string.st_Backup_Credentials_RequireSecretHint
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            if (!historySelected) {
                val optionCount = if (credentialsSelected) 2 else 3
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    if (!credentialsSelected) {
                        SegmentedButton(
                            selected = choice == ProtectionChoice.NONE,
                            onClick = { choice = ProtectionChoice.NONE; secret = ""; confirm = "" },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = optionCount),
                        ) {
                            Text(
                                stringResource(R.string.st_Backup_Protect_NoPassword),
                                maxLines = 1,
                            )
                        }
                    }
                    SegmentedButton(
                        selected = choice == ProtectionChoice.PIN,
                        onClick = { choice = ProtectionChoice.PIN; secret = ""; confirm = "" },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = if (credentialsSelected) 0 else 1,
                            count = optionCount,
                        ),
                    ) {
                        Text(
                            stringResource(R.string.st_Backup_Protect_Pin),
                            maxLines = 1,
                        )
                    }
                    SegmentedButton(
                        selected = choice == ProtectionChoice.PASSWORD,
                        onClick = { choice = ProtectionChoice.PASSWORD; secret = ""; confirm = "" },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = if (credentialsSelected) 1 else 2,
                            count = optionCount,
                        ),
                    ) {
                        Text(
                            stringResource(R.string.st_Backup_Protect_Password),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (needsSecret) {
                ExpressiveOutlinedTextField(
                    value = secret,
                    onValueChange = {
                        secret = if (choice == ProtectionChoice.PASSWORD) {
                            it.take(256)
                        } else {
                            it.filter(Char::isDigit).take(6)
                        }
                    },
                    label = {
                        Text(
                            stringResource(
                                if (choice == ProtectionChoice.PASSWORD) {
                                    R.string.st_Backup_Protect_PasswordLabel
                                } else {
                                    R.string.st_Backup_Protect_PinLabel
                                }
                            )
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        ExpressiveIconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (choice == ProtectionChoice.PASSWORD) {
                            KeyboardType.Password
                        } else {
                            KeyboardType.NumberPassword
                        },
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                ExpressiveOutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = if (choice == ProtectionChoice.PASSWORD) {
                            it.take(256)
                        } else {
                            it.filter(Char::isDigit).take(6)
                        }
                    },
                    label = { Text(stringResource(R.string.st_Backup_Protect_ConfirmLabel)) },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (choice == ProtectionChoice.PASSWORD) {
                            KeyboardType.Password
                        } else {
                            KeyboardType.NumberPassword
                        },
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            when {
                needsSecret && mismatch -> Text(
                    stringResource(R.string.st_Backup_Protect_Mismatch),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
                needsSecret && assessment.warning == SecureContainer.SecretWarning.WEAK_PIN -> Text(
                    stringResource(R.string.st_Backup_Protect_WeakPin),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
                needsSecret && assessment.warning == SecureContainer.SecretWarning.SHORT_PASSWORD -> Text(
                    stringResource(R.string.st_Backup_Protect_ShortPassword),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                !needsSecret -> Text(
                    stringResource(R.string.st_Backup_Protect_PlainWarning),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ToolzOutlinedExpressiveButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.st_Common_Cancel))
                }
                ToolzExpressiveButton(
                    onClick = {
                        onConfirm(
                            if (needsSecret) {
                                BackupProtection.Secret(value = secret, mode = mode)
                            } else {
                                BackupProtection.None
                            }
                        )
                    },
                    enabled = canSubmit,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.st_Backup_Protect_Create), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupUnlockDialog(
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var secret by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveSurface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.st_Backup_Unlock_Title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.st_Backup_Unlock_Desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ExpressiveOutlinedTextField(
                value = secret,
                onValueChange = { secret = it.take(256) },
                label = { Text(stringResource(R.string.st_Backup_Unlock_Label)) },
                singleLine = true,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    ExpressiveIconButton(onClick = { showSecret = !showSecret }) {
                        Icon(
                            if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = null,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ToolzOutlinedExpressiveButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.st_Common_Cancel))
                }
                ToolzExpressiveButton(
                    onClick = { onConfirm(secret) },
                    enabled = secret.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.st_Backup_Unlock_Action), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row {
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onSelectAll) { Text(stringResource(R.string.st_Backup_Section_Include_SelectAll), style = MaterialTheme.typography.labelLarge) }
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onSelectNone) { Text(stringResource(R.string.st_Backup_Section_Include_None), style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorySelectionCard(
    category: BackupCategory,
    selectedItems: Set<BackupItem>,
    onToggleItem: (BackupItem) -> Unit,
    onToggleCategory: (BackupCategory) -> Unit
) {
    val itemsInCategory = BackupItem.entries.filter { it.category == category }
    val selectedInCategory = itemsInCategory.filter { selectedItems.contains(it) }
    val isAllSelected = selectedInCategory.isNotEmpty() && selectedInCategory.size == itemsInCategory.size
    val isPartiallySelected = selectedInCategory.isNotEmpty() && !isAllSelected

    ExpressiveCard(
        onClick = { onToggleCategory(category) },
        compactGlass = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                val icon: ImageVector = when (category) {
                    BackupCategory.PRODUCTIVITY -> Icons.Rounded.RocketLaunch
                    BackupCategory.SECURITY -> Icons.Rounded.VerifiedUser
                    BackupCategory.PERSONAL -> Icons.Rounded.Person
                    BackupCategory.WHISPER -> Icons.Rounded.Shield
                    BackupCategory.SYSTEM -> Icons.Rounded.SettingsSuggest
                }
                ExpressiveSurface(
                    color = if (isAllSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        icon,
                        null,
                        tint = if (isAllSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(when(category) {
                            BackupCategory.PRODUCTIVITY -> R.string.st_Backup_Cat_Productivity
                            BackupCategory.SECURITY -> R.string.st_Backup_Cat_Security
                            BackupCategory.PERSONAL -> R.string.st_Backup_Cat_Personal
                            BackupCategory.WHISPER -> R.string.st_Backup_Cat_Whisper
                            BackupCategory.SYSTEM -> R.string.st_Backup_Cat_System
                        }),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (selectedInCategory.isEmpty()) stringResource(R.string.st_Backup_Category_NotIncluded)
                        else stringResource(R.string.st_Backup_Category_Count_Other, selectedInCategory.size, itemsInCategory.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ExpressiveTriStateCheckbox(
                    state = when {
                        isAllSelected -> ToggleableState.On
                        isPartiallySelected -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    },
                    onClick = { onToggleCategory(category) },
                )
            }

            Spacer(Modifier.height(16.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsInCategory.forEach { item ->
                    val itemLabel = when (item) {
                        BackupItem.NOTES -> stringResource(R.string.st_Backup_Item_Notes)
                        BackupItem.TASKS -> stringResource(R.string.st_Backup_Item_Tasks)
                        BackupItem.CALENDAR -> stringResource(R.string.st_Backup_Item_Calendar)
                        BackupItem.AI_KEYS -> stringResource(R.string.st_Backup_Item_AiKeys)
                        BackupItem.PASSWORDS -> stringResource(R.string.st_Backup_Item_Passwords)
                        BackupItem.AI_HISTORY -> stringResource(R.string.st_Backup_Item_AiHistory)
                        BackupItem.SEARCH_HISTORY -> stringResource(R.string.st_Backup_Item_SearchHistory)
                        BackupItem.NOTIFICATIONS -> stringResource(R.string.st_Backup_Item_Notifications)
                        BackupItem.CLIPBOARD -> stringResource(R.string.st_Backup_Item_Clipboard)
                        BackupItem.WHISPER_ACCESS -> stringResource(R.string.st_Backup_Item_WhisperAccess)
                        BackupItem.WHISPER_STATE -> stringResource(R.string.st_Backup_Item_WhisperState)
                        BackupItem.WHISPER_HISTORY -> stringResource(R.string.st_Backup_Item_WhisperHistory)
                        BackupItem.SETTINGS -> stringResource(R.string.st_Backup_Item_Settings)
                        BackupItem.STEPS -> stringResource(R.string.st_Backup_Item_Steps)
                        BackupItem.MATH_HISTORY -> stringResource(R.string.st_Backup_Item_MathHistory)
                        BackupItem.PDF_METADATA -> stringResource(R.string.st_Backup_Item_PdfMetadata)
                        BackupItem.WEB_TO_APP -> stringResource(R.string.st_Backup_Item_WebToApp)
                        BackupItem.MUSIC -> stringResource(R.string.st_Backup_Item_Music)
                        BackupItem.DASHBOARD_CUSTOMIZATION -> item.displayName
                        BackupItem.CATALOG_DATA -> stringResource(R.string.st_Backup_Item_CatalogData)
                        BackupItem.OTHERS -> stringResource(R.string.st_Backup_Item_Others)
                    }
                    ExpressiveFilterChip(
                        selected = selectedItems.contains(item),
                        onClick = { onToggleItem(item) },
                        label = { Text(itemLabel, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionSection(
    isExporting: Boolean,
    isImporting: Boolean,
    progress: String?,
    progressFraction: Float,
    hasError: Boolean,
    historyDeferred: Boolean,
    historySkipped: Boolean,
    onCreateBackup: () -> Unit,
    onRestoreFile: () -> Unit
) {
    val isBusy = isExporting || isImporting
    val context = LocalContext.current

    var justCompleted by remember { mutableStateOf<String?>(null) }
    var wasBusy by remember { mutableStateOf(false) }
    var wasExporting by remember { mutableStateOf(false) }
    LaunchedEffect(isBusy, isExporting, hasError) {
        if (isBusy) {
            wasExporting = isExporting
        } else if (wasBusy) {
            justCompleted = if (hasError) {
                null
            } else {
                when {
                    wasExporting -> context.getString(R.string.st_Backup_Section_Action_Completed_Export)
                    historyDeferred -> context.getString(R.string.st_Backup_Section_Action_Completed_ImportDeferred)
                    historySkipped -> context.getString(R.string.st_Backup_Section_Action_Completed_ImportSkipped)
                    else -> context.getString(R.string.st_Backup_Section_Action_Completed_Import)
                }
            }
        }
        wasBusy = isBusy
    }

    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isBusy) progressFraction.coerceIn(0.04f, 1f) else 0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow,
        ),
        label = "backup_progress",
    )

    ExpressiveCard(
        onClick = {},
        enabled = false,
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        compactGlass = true,
        elevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(targetState = isBusy, label = "backup_action_state") { busy ->
                if (busy) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.Center) {
                            ToolzWavyCircularProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.size(64.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "${(animatedProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        AnimatedContent(
                            targetState = progress ?: if (isExporting) stringResource(R.string.st_Backup_Section_Action_Exporting) else stringResource(R.string.st_Backup_Section_Action_Importing),
                            label = "backup_step_label",
                        ) { label ->
                            Text(
                                label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        ToolzWavyLinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.st_Backup_Section_Action_BusyDesc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolzExpressiveButton(
                                onClick = onCreateBackup,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.st_Backup_Section_Action_NewBackup), fontWeight = FontWeight.SemiBold, softWrap = false)
                            }

                            ToolzOutlinedExpressiveButton(
                                onClick = onRestoreFile,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.st_Backup_Section_Action_Restore), softWrap = false)
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Real confirmation, not just an action button — reflects what
                        // actually just happened on this screen, if anything did.
                        ExpressiveSurface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = CircleShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (justCompleted != null) Icons.Rounded.CheckCircle else Icons.Rounded.FolderOpen,
                                    null,
                                    tint = if (justCompleted != null) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    justCompleted ?: stringResource(R.string.st_Backup_Section_Action_DefaultPath),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveTriStateCheckbox(
    state: ToggleableState,
    onClick: () -> Unit,
) {
    val active = state != ToggleableState.Off
    val containerColor by animateColorAsState(
        targetValue = when (state) {
            ToggleableState.On -> MaterialTheme.colorScheme.primary
            ToggleableState.Indeterminate -> MaterialTheme.colorScheme.secondaryContainer
            ToggleableState.Off -> Color.Transparent
        },
        animationSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
        label = "tri_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = when (state) {
            ToggleableState.On -> MaterialTheme.colorScheme.primary
            ToggleableState.Indeterminate -> MaterialTheme.colorScheme.secondary
            ToggleableState.Off -> MaterialTheme.colorScheme.outline
        },
        label = "tri_border",
    )
    val contentColor = when (state) {
        ToggleableState.On -> MaterialTheme.colorScheme.onPrimary
        ToggleableState.Indeterminate -> MaterialTheme.colorScheme.onSecondaryContainer
        ToggleableState.Off -> Color.Transparent
    }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1f else 0.94f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
        ),
        label = "tri_scale",
    )

    ExpressiveSurface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(2.dp, borderColor),
        modifier = Modifier
            .size(26.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut())
                },
                label = "tri_icon",
            ) { target ->
                when (target) {
                    ToggleableState.On -> Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    ToggleableState.Indeterminate -> Icon(
                        Icons.Rounded.Remove,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    ToggleableState.Off -> Spacer(Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderSimple(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoBackupSection(
    currentFrequency: String,
    customDays: Int,
    notificationsEnabled: Boolean,
    onFrequencyChange: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onShowCustomInterval: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeaderSimple(title = stringResource(R.string.st_Backup_Automation_Title))

        ExpressiveCard(
            onClick = {},
            enabled = false,
            compactGlass = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ExpressiveSurface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            Icons.Rounded.Update,
                            null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(10.dp).size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.st_Backup_Automation_Scheduled),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (currentFrequency == "Never") stringResource(R.string.st_Backup_Automation_Off)
                            else if (currentFrequency == "Custom") stringResource(R.string.st_Backup_Automation_Custom_Other, customDays)
                            else currentFrequency,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpressiveSwitch(
                        checked = currentFrequency != "Never",
                        onCheckedChange = { if (it) onFrequencyChange("Daily") else onFrequencyChange("Never") }
                    )
                }

                AnimatedVisibility(visible = currentFrequency != "Never") {
                    Column {
                        Spacer(Modifier.height(24.dp))
                        
                        Text(
                            stringResource(R.string.st_Backup_Automation_Freq),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
                        )

                        val freqOptions = listOf("Daily", "Weekly", "Monthly", "Custom")
                        val freqSelectedIndex = when (currentFrequency) {
                            "Daily" -> 0
                            "Weekly" -> 1
                            "Monthly" -> 2
                            "Custom" -> 3
                            else -> 0
                        }

                        ToolzConnectedButtonGroup(
                            selectedIndex = freqSelectedIndex,
                            options = listOf(
                                "Daily", "Weekly", "Monthly",
                                if (currentFrequency == "Custom") "${customDays}d" else "Custom"
                            ),
                            onOptionSelected = { index ->
                                if (index == 3) onShowCustomInterval()
                                else onFrequencyChange(freqOptions[index])
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(24.dp))
                        ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(20.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.st_Backup_Automation_Notifications),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    stringResource(R.string.st_Backup_Automation_NotificationsDesc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ExpressiveSwitch(
                                checked = notificationsEnabled,
                                onCheckedChange = onToggleNotifications
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomIntervalDialog(
    initialDays: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var days by remember { mutableStateOf(initialDays.coerceIn(1, 30)) }

    Dialog(onDismissRequest = onDismiss) {
        ExpressiveCard(
            onClick = {},
            enabled = false,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ExpressiveSurface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Rounded.Update,
                        null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(14.dp).size(24.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.st_Backup_CustomInterval_Title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.st_Backup_CustomInterval_Desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "$days",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        stringResource(if (days == 1) R.string.st_Backup_CustomInterval_Days_One else R.string.st_Backup_CustomInterval_Days_Other, days).substringAfter("$days"),
                        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(20.dp))
                ExpressiveSlider(
                    value = days.toFloat(),
                    onValueChange = { days = it.toInt() },
                    valueRange = 1f..30f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolzOutlinedExpressiveButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.st_Backup_CustomInterval_Cancel))
                    }
                    ToolzExpressiveButton(
                        onClick = { onConfirm(days) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.st_Backup_CustomInterval_Set))
                    }
                }
            }
        }
    }
}