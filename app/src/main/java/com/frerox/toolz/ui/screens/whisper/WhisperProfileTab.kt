/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.whisper

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.R
import com.frerox.toolz.data.whisper.*
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
/**
 * P4c: Profile tab extracted verbatim from WhisperMainScreen.kt (the "Next PR"
 * promised in WhisperMainScreenComponents.kt). Physical move only — no logic
 * edits; visibility widened private → internal so the pager can keep calling it.
 */

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileTab(
    uiState: WhisperUiState,
    viewModel: WhisperViewModel,
    toastState: WhisperToastState,
    saveTrigger: Int,
    discardTrigger: Int,
    onUnsavedChangesChanged: (Boolean) -> Unit,
    onProfileSaved: () -> Unit,
    onLoggedOut: () -> Unit,
    onShowAvatarOptions: () -> Unit,
    onViewAvatarFull: (WhisperProfile) -> Unit,
) {
    val profile = uiState.currentProfile
    if (profile == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            ToolzLoadingIndicator()
        }
        return
    }
    val haptic = rememberToolzHapticFeedback()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialDisplayName = profile.displayName ?: ""
    val initialBio = profile.bio ?: ""
    val initialIsPrivate = profile.isPrivate
    val initialIsHidden = profile.isHiddenFromDiscover

    // Reset the form only when a different account loads; refreshed profile data after a
    // save should not wipe edits the user is still making. rememberSaveable keeps the
    // in-progress edits across rotation/process recreation too.
    var displayName by rememberSaveable(profile.id) { mutableStateOf(initialDisplayName) }
    var bio by rememberSaveable(profile.id) { mutableStateOf(initialBio) }
    var isPrivate by rememberSaveable(profile.id) { mutableStateOf(initialIsPrivate) }
    var isHidden by rememberSaveable(profile.id) { mutableStateOf(initialIsHidden) }
    
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showDiscoveryWarningDialog by remember { mutableStateOf(false) }
    var showAubupInfoDialog by remember { mutableStateOf(false) }
    var showCreateAccessFileDialog by remember { mutableStateOf(false) }
    var showRotateKeyDialog by remember { mutableStateOf(false) }
    // V3-FIX: QR verification entry point — show my own verification QR for in-person scan.
    var showVerifyQrDialog by remember { mutableStateOf(false) }
    // PHASE 1 (roadmap §1.3): debug-only protocol diagnostics viewer.
    var showProtocolDiagnostics by remember { mutableStateOf(false) }
    var isRotatingKey by remember { mutableStateOf(false) }
    var showAccountSwitcher by remember { mutableStateOf(false) }
    var showConnectAccount by remember { mutableStateOf(false) }
    var reauthTarget by remember { mutableStateOf<com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount?>(null) }
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val switchingAccountId by viewModel.switchingAccountId.collectAsStateWithLifecycle()

    // Resolved in composition scope: stringResource is composable-only and cannot be
    // called from the non-composable doSave() callback.
    val nameUpdatedMsg = stringResource(R.string.st_Whisper_DisplayNameUpdated)
    val bioUpdatedMsg = stringResource(R.string.st_Whisper_BioUpdated)
    val setPrivateMsg = stringResource(R.string.st_Whisper_ProfileSetPrivate)
    val setPublicMsg = stringResource(R.string.st_Whisper_ProfileSetPublic)
    val hiddenMsg = stringResource(R.string.st_Whisper_HiddenFromDiscover)
    val visibleMsg = stringResource(R.string.st_Whisper_VisibleInDiscover)
    val profileSavedMsg = stringResource(R.string.st_Whisper_ProfileSaved)
    // M-M8 copy feedback (existing shared "credential copied" key).
    val credentialCopiedMsg = stringResource(R.string.st_Whisper_CredentialCopied)

    // Track unsaved changes and notify parent
    val hasUnsaved = displayName != initialDisplayName || bio != initialBio ||
                    isPrivate != initialIsPrivate || isHidden != initialIsHidden
    
    LaunchedEffect(hasUnsaved) {
        onUnsavedChangesChanged(hasUnsaved)
    }

    // V2-FIX L15: doSave is declared before its callers so the dialog save trigger routes
    // through the SAME logic as the Save button — identical diff-toasts and one success
    // path that clears the parent flag / pending tab switch (failure keeps them pending).
    fun doSave() {
        val prevName = initialDisplayName
        val prevBio = initialBio
        val prevPrivate = initialIsPrivate
        val prevHidden = initialIsHidden

        viewModel.updateProfile(
            displayName, bio, isPrivate, isHidden,
        ) {
            val toasts = mutableListOf<String>()
            if (displayName != prevName) toasts.add(nameUpdatedMsg)
            if (bio != prevBio) toasts.add(bioUpdatedMsg)
            if (isPrivate != prevPrivate) toasts.add(if (isPrivate) setPrivateMsg else setPublicMsg)
            if (isHidden != prevHidden) toasts.add(if (isHidden) hiddenMsg else visibleMsg)
            if (toasts.isEmpty()) toasts.add(profileSavedMsg)
            toastState.show(toasts.joinToString(" · "), WhisperToastType.SUCCESS)
            // Unified completion; never runs on failure, so a pending tab switch survives.
            onProfileSaved()
        }
    }

    // Save trigger from UnsavedChangesDialog — routed through doSave()
    // V6-R2 (review): HorizontalPager re-runs these effects with stale non-zero
    // counters on every tab re-entry, silently re-saving (network write + toasts).
    // Same one-shot guard as pickPhotoTrigger below: rememberSaveable watermark so
    // neither recomposition nor process recreation replays an already-handled value.
    var lastHandledSaveTrigger by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(saveTrigger) {
        if (saveTrigger > lastHandledSaveTrigger) {
            lastHandledSaveTrigger = saveTrigger
            doSave()
        }
    }

    // Discard trigger from UnsavedChangesDialog
    var lastHandledDiscardTrigger by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(discardTrigger) {
        if (discardTrigger > lastHandledDiscardTrigger) {
            lastHandledDiscardTrigger = discardTrigger
            displayName = initialDisplayName
            bio = initialBio
            isPrivate = initialIsPrivate
            isHidden = initialIsHidden
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            // Reads and bounded-size checks never run on the main thread; any failure
            // (including readBounded's require for oversized files) is caught here and
            // surfaced as a toast instead of crashing the picker.
            scope.launch(Dispatchers.IO) {
                val result = runCatching {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Could not open picked image")
                    stream.use { s ->
                        // Bound the read so a huge picker image can never exhaust memory.
                        val bytes = s.readBounded(MAX_AVATAR_READ_BYTES)
                        // V2-FIX L17 (comment-only): GetContent cannot guarantee a MIME type —
                        // sniffing magic bytes is overkill here and PickVisualMedia is NOT a
                        // drop-in replacement for every vendor picker, so keep the
                        // conservative image/jpeg fallback and let the server validate.
                        val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                        bytes to mimeType
                    }
                }
                result
                    .onSuccess { (bytes, mimeType) -> viewModel.uploadAvatar(bytes, mimeType) }
                    .onFailure { err ->
                        // V2-FIX L18: runCatching swallows CancellationException — rethrow so
                        // leaving the screen mid-read actually cancels instead of surfacing
                        // a bogus "could not read image" toast.
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        // V6-R2 (review): oversized avatars hit readBounded's require("Avatar
                        // file is too large.") and previously showed the generic read-error.
                        val tooLarge = err.message?.contains("too large", ignoreCase = true) == true
                        toastState.show(
                            context.getString(
                                if (tooLarge) R.string.st_Whisper_Error_ImageTooLarge
                                else R.string.st_Whisper_Error_ReadImage,
                            ),
                            WhisperToastType.ERROR,
                        )
                    }
            }
        }
    }

    val pickTrigger by viewModel.pickPhotoTrigger.collectAsStateWithLifecycle()
    // V2-FIX M-H1: pickPhotoTrigger is a hot StateFlow — its last value used to re-fire on
    // every collection restart (tab re-entry, process recreation), silently relaunching
    // the picker. Consume one-shot via the VM AND keep the last-consumed counter in
    // rememberSaveable so recreation can't replay an already-handled trigger.
    var lastConsumedPickTrigger by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(pickTrigger) {
        if (pickTrigger > lastConsumedPickTrigger) {
            lastConsumedPickTrigger = pickTrigger
            viewModel.consumePickPhotoTrigger()
            imagePickerLauncher.launch("image/*")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .fadingEdges(top = 20.dp, bottom = 32.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ═══ IDENTITY HEADER ═══
            ExpressiveCard(
                shape = WhisperTokens.ShapeHero,
                compactGlass = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        WhisperAvatar(
                            profile = profile,
                            size = 68.dp,
                            onClick = onShowAvatarOptions,
                            onLongClick = { onViewAvatarFull(profile) },
                            bustCache = true,
                        )
                        if (uiState.isUploadingAvatar) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                ToolzLoadingIndicator(modifier = Modifier.size(26.dp))
                            }
                        } else {
                            ExpressiveSurface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(24.dp)
                                    .bouncyClick(onClick = onShowAvatarOptions),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.CameraAlt,
                                        contentDescription = stringResource(R.string.cd_ChangePhoto),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = profile.effectiveName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.click()
                                    com.frerox.toolz.util.SensitiveClipboard.copy(context, "@${profile.effectiveUsername}")
                                    toastState.show(credentialCopiedMsg, WhisperToastType.SUCCESS)
                                }
                                .padding(vertical = 2.dp, horizontal = 2.dp),
                        ) {
                            Text(
                                text = "@${profile.effectiveUsername}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_Whisper_CopyUsername),
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (bio.isNotBlank()) {
                            Text(
                                text = bio,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ToolzTonalExpressiveIconButton(
                            onClick = {
                                haptic.click()
                                showVerifyQrDialog = true
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                Icons.Rounded.QrCode2,
                                contentDescription = stringResource(R.string.st_Whisper_QrShowButton),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = {
                                haptic.click()
                                showAccountSwitcher = true
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            if (switchingAccountId != null) {
                                ToolzLoadingIndicator(modifier = Modifier.size(18.dp))
                            } else {
                                Icon(
                                    Icons.Rounded.SwapHoriz,
                                    contentDescription = "Switch account",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            // ═══ PROFILE DETAILS ═══
            SectionHeader(stringResource(R.string.st_Whisper_Tab_Profile))
            ExpressiveCard(
                shape = WhisperTokens.ShapeCard,
                compactGlass = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveOutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.st_Whisper_Profile_DisplayName)) },
                        leadingIcon = { Icon(Icons.Rounded.Badge, null) },
                        singleLine = true,
                        shape = WhisperTokens.ShapeInner,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ExpressiveOutlinedTextField(
                        value = bio,
                        onValueChange = { if (it.length <= 160) bio = it },
                        label = { Text(stringResource(R.string.st_Whisper_Profile_Bio)) },
                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                        minLines = 2,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        shape = WhisperTokens.ShapeInner,
                        supportingText = { Text("${bio.length}/160") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ═══ PRIVACY & DISCOVERY ═══
            SectionHeader(stringResource(R.string.st_Whisper_Section_PrivacyDiscovery))
            ExpressiveCard(
                shape = WhisperTokens.ShapeCard,
                compactGlass = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.st_Whisper_ProfileVisibility),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        ToolzConnectedButtonGroup(
                            selectedIndex = if (isPrivate) 1 else 0,
                            options = listOf(
                                stringResource(R.string.st_Whisper_Public),
                                stringResource(R.string.st_Whisper_Private),
                            ),
                            onOptionSelected = { isPrivate = it == 1 },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            if (isPrivate) {
                                stringResource(R.string.st_Whisper_Profile_PrivateDesc)
                            } else {
                                stringResource(R.string.st_Whisper_Profile_PublicDesc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ExpressiveDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.click()
                                if (!isHidden) {
                                    showDiscoveryWarningDialog = true
                                } else {
                                    isHidden = false
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.PersonSearch,
                            contentDescription = null,
                            tint = if (isHidden) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.st_Whisper_HideFromDiscover),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                stringResource(R.string.st_Whisper_HideDiscoverConfirmDesc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = isHidden,
                            onCheckedChange = {
                                if (it) showDiscoveryWarningDialog = true
                                else isHidden = false
                            },
                        )
                    }
                }
            }

            // ═══ SECURITY & ENCRYPTION ═══
            SectionHeader(stringResource(R.string.st_Whisper_Section_Security))
            val myFingerprint = viewModel.myFingerprint
            if (myFingerprint != null) {
                ExpressiveCard(
                    shape = WhisperTokens.ShapeCard,
                    compactGlass = true,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                stringResource(R.string.st_Whisper_Fingerprint_Title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            ExpressiveSurface(
                                shape = CircleShape,
                                color = if (profile.publicKey != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                            ) {
                                Text(
                                    text = when {
                                        profile.publicKey != null && com.frerox.toolz.data.whisper.WhisperProtocolConfig.ratchetEnabled ->
                                            stringResource(R.string.st_Whisper_Badge_Fs)
                                        profile.publicKey != null -> stringResource(R.string.st_Whisper_Profile_E2EEBadge)
                                        else -> stringResource(R.string.st_Whisper_Profile_StandardAuth)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (profile.publicKey != null) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        ExpressiveSurface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = WhisperTokens.ShapeInner,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(WhisperTokens.ShapeInner)
                                .clickable {
                                    haptic.click()
                                    com.frerox.toolz.util.SensitiveClipboard.copy(context, myFingerprint)
                                    toastState.show(credentialCopiedMsg, WhisperToastType.SUCCESS)
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    myFingerprint,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_Whisper_CopyFingerprint),
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ToolzTonalExpressiveButton(
                                onClick = { haptic.click(); showVerifyQrDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.st_Whisper_QrShowButton), maxLines = 1)
                            }
                            ToolzOutlinedExpressiveButton(
                                onClick = {
                                    haptic.click()
                                    showRotateKeyDialog = true
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.SyncLock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.st_Whisper_Fingerprint_RotateButton), maxLines = 1)
                            }
                        }

                        if (BuildConfig.DEBUG) {
                            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            WhisperOptionsListItem(
                                leadingIcon = Icons.Rounded.BugReport,
                                label = stringResource(R.string.st_Whisper_Diag_Title),
                                onClick = { showProtocolDiagnostics = true },
                            )
                            if (showProtocolDiagnostics) {
                                WhisperDiagnosticsDialog(
                                    lines = com.frerox.toolz.data.whisper.ProtocolDiagnostics.snapshot(),
                                    counters = com.frerox.toolz.data.whisper.ProtocolDiagnostics.counters.toMap(),
                                    onDismiss = { showProtocolDiagnostics = false },
                                    onCopy = {
                                        haptic.click()
                                        com.frerox.toolz.util.SensitiveClipboard.copy(
                                            context,
                                            buildString {
                                                com.frerox.toolz.data.whisper.ProtocolDiagnostics.counters.forEach { (k, v) -> appendLine("$k: $v") }
                                                appendLine()
                                                com.frerox.toolz.data.whisper.ProtocolDiagnostics.snapshot().forEach { appendLine(it) }
                                            },
                                        )
                                        toastState.show(context.getString(R.string.st_Whisper_Diag_Copied), WhisperToastType.SUCCESS)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // ═══ BACKUP (AUBUP) ═══
            SectionHeader(stringResource(R.string.st_Whisper_Section_Backup))
            ExpressiveCard(
                onClick = { showCreateAccessFileDialog = true },
                shape = WhisperTokens.ShapeCard,
                compactGlass = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.EnhancedEncryption,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            stringResource(R.string.st_Whisper_Aubup_SaveAccessFile),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        ExpressiveIconButton(
                            onClick = {
                                haptic.click()
                                showAubupInfoDialog = true
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.st_Whisper_AccessFileInfo),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.st_Whisper_Aubup_SaveAccessFileDesc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToolzTonalExpressiveButton(
                        onClick = {
                            haptic.click()
                            showCreateAccessFileDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_Whisper_Aubup_CreateBackup), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // ═══ DEVICES ═══
            DevicesSection(
                uiState = uiState,
                viewModel = viewModel,
                toastState = toastState,
                isTokenUser = viewModel.isAnonymousTokenUser,
            )

            // ═══ ACCOUNT ACTIONS ═══
            SectionHeader(stringResource(R.string.st_Whisper_Section_DangerZone))
            ExpressiveCard(
                shape = WhisperTokens.ShapeCard,
                compactGlass = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.click()
                                showLogoutDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            stringResource(R.string.st_Whisper_Profile_LogOut),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    ExpressiveDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.click()
                                showDeleteAccountDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            stringResource(R.string.st_Whisper_DeleteAccount),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(if (hasUnsaved) 84.dp else 24.dp))
        }

        // Floating sticky Save bar when unsaved changes exist
        AnimatedVisibility(
            visible = hasUnsaved,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            ExpressiveSurface(
                shape = WhisperTokens.ShapeHero,
                color = if (com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled.current) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .whisperGlassChrome(shape = WhisperTokens.ShapeHero),
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Unsaved changes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                        onClick = {
                            haptic.click()
                            displayName = initialDisplayName
                            bio = initialBio
                            isPrivate = initialIsPrivate
                            isHidden = initialIsHidden
                        },
                    ) {
                        Text("Discard")
                    }
                    ToolzExpressiveButton(
                        onClick = {
                            haptic.success()
                            doSave()
                        },
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.st_Whisper_Profile_SaveChanges), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // AUBUP Info Dialog
    if (showAubupInfoDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showAubupInfoDialog = false },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Icon(
                    Icons.Rounded.EnhancedEncryption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    stringResource(R.string.st_Whisper_Aubup_InfoTitle),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    stringResource(R.string.st_Whisper_Aubup_InfoDesc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                ToolzExpressiveButton(onClick = { showAubupInfoDialog = false }) {
                    Text(stringResource(R.string.st_Whisper_Aubup_GotIt), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // AUBUP Create Access File Dialog
    if (showCreateAccessFileDialog) {
        var usePassword by remember { mutableStateOf(false) }
        var whisperCode by remember { mutableStateOf("") }
        var confirmWhisperCode by remember { mutableStateOf("") }
        var codeError by remember { mutableStateOf<String?>(null) }
        var isCreating by remember { mutableStateOf(false) }

        val secretMode = if (usePassword) {
            com.frerox.toolz.util.secure.SecureContainer.SecretMode.PASSWORD
        } else {
            com.frerox.toolz.util.secure.SecureContainer.SecretMode.PIN
        }
        val assessment = com.frerox.toolz.util.secure.SecureContainer.assessSecret(whisperCode, secretMode)
        val codeMismatchMsg = stringResource(R.string.st_Whisper_Aubup_CodeMismatch)
        val canSubmit = assessment.valid && whisperCode == confirmWhisperCode && !isCreating

        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { if (!isCreating) showCreateAccessFileDialog = false },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    stringResource(R.string.st_Whisper_Aubup_SaveAccessFile),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(
                            if (usePassword) R.string.st_Whisper_Aubup_EnterPassword
                            else R.string.st_Whisper_Aubup_EnterWhisperCode
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.frerox.toolz.ui.components.ExpressiveFilterChip(
                            selected = !usePassword,
                            onClick = { usePassword = false; whisperCode = ""; confirmWhisperCode = ""; codeError = null },
                            label = { Text(stringResource(R.string.st_Whisper_Aubup_SecretModePin)) },
                        )
                        com.frerox.toolz.ui.components.ExpressiveFilterChip(
                            selected = usePassword,
                            onClick = { usePassword = true; whisperCode = ""; confirmWhisperCode = ""; codeError = null },
                            label = { Text(stringResource(R.string.st_Whisper_Aubup_SecretModePassword)) },
                        )
                    }

                    ExpressiveOutlinedTextField(
                        value = whisperCode,
                        onValueChange = {
                            val next = if (usePassword) it.take(256) else it.filter(Char::isDigit).take(6)
                            whisperCode = next
                            codeError = null
                        },
                        label = {
                            Text(
                                stringResource(
                                    if (usePassword) R.string.st_Whisper_Aubup_PasswordLabel
                                    else R.string.st_Whisper_Aubup_WhisperCodeLabel
                                )
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (usePassword) KeyboardType.Password else KeyboardType.NumberPassword
                        ),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = MediumExpressiveShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ExpressiveOutlinedTextField(
                        value = confirmWhisperCode,
                        onValueChange = {
                            val next = if (usePassword) it.take(256) else it.filter(Char::isDigit).take(6)
                            confirmWhisperCode = next
                            codeError = null
                        },
                        label = {
                            Text(
                                stringResource(
                                    if (usePassword) R.string.st_Whisper_Aubup_ConfirmPasswordLabel
                                    else R.string.st_Whisper_Aubup_ConfirmCodeLabel
                                )
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (usePassword) KeyboardType.Password else KeyboardType.NumberPassword
                        ),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = MediumExpressiveShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    when {
                        codeError != null -> Text(
                            text = codeError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        confirmWhisperCode.isNotEmpty() && whisperCode != confirmWhisperCode -> Text(
                            text = codeMismatchMsg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        !usePassword -> Text(
                            text = stringResource(R.string.st_Whisper_Aubup_PinWeakWarning),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        assessment.warning == com.frerox.toolz.util.secure.SecureContainer.SecretWarning.SHORT_PASSWORD -> Text(
                            text = stringResource(R.string.st_Whisper_Aubup_PasswordShortHint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                ToolzExpressiveButton(
                    onClick = {
                        if (!assessment.valid) {
                            codeError = if (usePassword) {
                                context.getString(R.string.st_Whisper_Aubup_PasswordShortError)
                            } else {
                                context.getString(R.string.st_Whisper_Aubup_CodeLengthError)
                            }
                            return@ToolzExpressiveButton
                        }
                        if (whisperCode != confirmWhisperCode) {
                            codeError = codeMismatchMsg
                            return@ToolzExpressiveButton
                        }
                        isCreating = true
                        viewModel.createAccessFile(
                            whisperCode = whisperCode,
                            secretMode = secretMode,
                            onSuccess = { file ->
                                isCreating = false
                                showCreateAccessFileDialog = false
                                haptic.success()
                                // V2-FIX B3: pre-Q devices write to the world-readable
                                // legacy Downloads dir — warn loudly on the success toast.
                                var createdMsg = context.getString(R.string.st_Whisper_Aubup_FileCreatedSuccess, profile.effectiveUsername)
                                if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
                                    // Localized here (UI layer); the English-only constant in
                                    // WhisperAubupManager.WARNING_LEGACY_STORAGE is no longer used.
                                    createdMsg += "\n" + context.getString(R.string.st_Whisper_Aubup_LegacyStorageWarning)
                                }
                                toastState.show(createdMsg, WhisperToastType.SUCCESS)
                            },
                            onError = { err ->
                                isCreating = false
                                codeError = err
                                toastState.show(err, WhisperToastType.ERROR)
                            }
                        )
                    },
                    enabled = canSubmit
                ) {
                    if (isCreating) {
                        ToolzWavyCircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text(stringResource(R.string.st_Whisper_Aubup_CreateBackup), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                ToolzOutlinedExpressiveButton(
                    onClick = { showCreateAccessFileDialog = false },
                    enabled = !isCreating
                ) {
                    Text(stringResource(R.string.st_Whisper_Friends_Cancel), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // V3-FIX: verification QR dialog — encodes whisper-verify:<username>:<fingerprint>.
    // viewModel.myFingerprint is the same cached value shown in the fingerprint card above.
    val myQrFingerprint = viewModel.myFingerprint
    if (showVerifyQrDialog && myQrFingerprint != null) {
        WhisperVerifyQrDialog(
            username = profile.effectiveUsername,
            fingerprint = myQrFingerprint,
            onDismiss = { showVerifyQrDialog = false },
        )
    }

    // Rotate Key Dialog
    if (showRotateKeyDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { if (!isRotatingKey) showRotateKeyDialog = false },
            shape = RoundedCornerShape(28.dp),
            icon = {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            },
            title = { Text(stringResource(R.string.st_Whisper_RotateKey_Title), fontWeight = FontWeight.Bold) },
            text = {
                // V2-FIX M-H2: the exact copy already exists as a resource — reuse it.
                Text(
                    stringResource(R.string.st_Whisper_RotateKey_Desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                ToolzExpressiveButton(
                    onClick = {
                        isRotatingKey = true
                        viewModel.rotateEncryptionKey { success ->
                            isRotatingKey = false
                            showRotateKeyDialog = false
                            if (success) {
                                haptic.success()
                                toastState.show(context.getString(R.string.st_Whisper_RotateKey_Success), WhisperToastType.SUCCESS)
                            } else {
                                toastState.show(context.getString(R.string.st_Whisper_RotateKey_Failed), WhisperToastType.ERROR)
                            }
                        }
                    },
                    enabled = !isRotatingKey
                ) {
                    if (isRotatingKey) {
                        ToolzWavyCircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text(stringResource(R.string.st_Whisper_RotateKey_Action), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                ToolzOutlinedExpressiveButton(
                    onClick = { showRotateKeyDialog = false },
                    enabled = !isRotatingKey
                ) {
                    Text(stringResource(R.string.st_Whisper_Friends_Cancel), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showAccountSwitcher) {
        AccountSwitcherSheet(
            accounts = savedAccounts,
            activeUserId = profile.id,
            switchingAccountId = switchingAccountId,
            onSelectAccount = { acc ->
                viewModel.switchToAccount(
                    targetUserId = acc.userId,
                    onComplete = { handle ->
                        showAccountSwitcher = false
                        toastState.show("Switched to $handle", WhisperToastType.SUCCESS)
                    },
                    onError = { msg ->
                        toastState.show(msg, WhisperToastType.ERROR)
                    },
                    onNeedsReauth = { expired ->
                        showAccountSwitcher = false
                        reauthTarget = expired
                        showConnectAccount = true
                        toastState.show(
                            "Session expired for @${expired.username} — sign in again",
                            WhisperToastType.ERROR,
                        )
                    },
                )
            },
            onRemoveAccount = { uid -> viewModel.removeSavedAccount(uid) },
            onAddAccount = {
                showAccountSwitcher = false
                reauthTarget = null
                showConnectAccount = true
            },
            onDismiss = { if (switchingAccountId == null) showAccountSwitcher = false },
        )
    }

    if (showConnectAccount) {
        ConnectAccountSheet(
            prefillAccount = reauthTarget,
            onConnect = { usernameOrToken, password, isTokenMode, onDone ->
                viewModel.connectAndSwitchAccount(
                    usernameOrToken = usernameOrToken,
                    password = password,
                    isTokenMode = isTokenMode,
                    onSuccess = { handle ->
                        onDone(true, null)
                        showConnectAccount = false
                        reauthTarget = null
                        toastState.show("Switched to $handle", WhisperToastType.SUCCESS)
                    },
                    onError = { msg ->
                        onDone(false, msg)
                    },
                )
            },
            onConnectWithAccessFile = { bytes, code, onDone ->
                viewModel.connectWithAccessFile(
                    bytes = bytes,
                    whisperCode = code,
                    onSuccess = { handle ->
                        onDone(true, null)
                        showConnectAccount = false
                        reauthTarget = null
                        toastState.show("Switched to $handle", WhisperToastType.SUCCESS)
                    },
                    onError = { msg ->
                        onDone(false, msg)
                    },
                )
            },
            onDismiss = {
                showConnectAccount = false
                reauthTarget = null
            },
        )
    }

    // Material 3 Expressive Logout Confirmation Dialog
    if (showLogoutDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            shape = RoundedCornerShape(32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            icon = {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(28.dp))
                }
            },
            title = { Text(stringResource(R.string.st_Whisper_Profile_LogOutTitle), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.st_Whisper_Profile_LogOutDesc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                ToolzExpressiveButton(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.signOut {
                            onLoggedOut()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.st_Whisper_Profile_LogOut), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                ToolzOutlinedExpressiveButton(onClick = { showLogoutDialog = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.st_Whisper_Friends_Cancel), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // M3 Expressive Account Deletion Dialog
    if (showDeleteAccountDialog) {
        val isTokenUser = viewModel.isAnonymousTokenUser
        var passwordInput by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }
        // V2-FIX M-M5: mirror the rotate-key busy pattern — the VM has no deleting flag,
        // so track it locally; buttons lock and a spinner runs until the deletion verdict
        // arrives (a surfaced error releases the hold since deleteAccount reports
        // failures only through handleError).
        var isDeletingAccount by remember { mutableStateOf(false) }
        LaunchedEffect(uiState.error) {
            if (uiState.error != null) isDeletingAccount = false
        }
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            icon = {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(28.dp))
                }
            },
            title = {
                Text(
                    stringResource(R.string.st_Whisper_DeleteAccount_Title),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (isTokenUser) stringResource(R.string.st_Whisper_DeleteAccount_Desc_Token)
                        else stringResource(R.string.st_Whisper_DeleteAccount_Desc_Password),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isTokenUser) {
                        ExpressiveOutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text(stringResource(R.string.st_Whisper_Bypass_PasswordLabel)) },
                            leadingIcon = { Icon(Icons.Rounded.Lock, null) },
                            trailingIcon = {
                                ExpressiveIconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    // V2-FIX M-H2: existing localized content descriptions.
                                    Icon(
                                        if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (passwordVisible) stringResource(R.string.cd_Whisper_HidePassword)
                                        else stringResource(R.string.cd_Whisper_ShowPassword)
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                ToolzExpressiveButton(
                    onClick = {
                        isDeletingAccount = true
                        viewModel.deleteAccount(
                            password = if (isTokenUser) null else passwordInput.ifBlank { null }
                        ) {
                            isDeletingAccount = false
                            showDeleteAccountDialog = false
                            onLoggedOut()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    enabled = (isTokenUser || passwordInput.isNotBlank()) && !isDeletingAccount,
                ) {
                    if (isDeletingAccount) {
                        ToolzWavyCircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text(stringResource(R.string.st_Whisper_DeleteAccount), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                ToolzOutlinedExpressiveButton(
                    onClick = { showDeleteAccountDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isDeletingAccount,
                ) {
                    Text(stringResource(R.string.st_Whisper_Friends_Cancel), fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Whisper Discovery Warning Dialog
    if (showDiscoveryWarningDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showDiscoveryWarningDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            icon = {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(28.dp))
                }
            },
            title = {
                Text(stringResource(R.string.st_Whisper_HideDiscoverConfirmTitle), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Text(
                    stringResource(R.string.st_Whisper_HideDiscoverWarning_Body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                ToolzExpressiveButton(
                    onClick = {
                        haptic.success()
                        isHidden = true
                        showDiscoveryWarningDialog = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.st_Whisper_HideMe), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                ToolzOutlinedExpressiveButton(
                    onClick = { showDiscoveryWarningDialog = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.st_Whisper_KeepVisible))
                }
            }
        )
    }
}

/**
 * Connected installs for this account.
 *
 * The registry is owner-only server state; this section is pure inventory plus
 * a disconnect action that requires re-proving the account secret. A missing
 * backend (older deploy) degrades to a quiet "unavailable" line instead of
 * blocking the rest of the profile.
 */
@Composable
private fun DevicesSection(
    uiState: WhisperUiState,
    viewModel: WhisperViewModel,
    toastState: WhisperToastState,
    isTokenUser: Boolean,
) {
    val haptic = rememberToolzHapticFeedback()
    val context = LocalContext.current
    var pendingDisconnect by remember { mutableStateOf<WhisperDevice?>(null) }

    LaunchedEffect(Unit) { viewModel.refreshDevices() }

    SectionHeader(stringResource(R.string.st_Whisper_Devices_Section))
    ExpressiveCard(
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    stringResource(R.string.st_Whisper_Devices_Title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                ToolzExpressiveIconButton(onClick = {
                    haptic.click()
                    viewModel.refreshDevices()
                }) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.st_Whisper_Devices_Refresh),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Text(
                stringResource(R.string.st_Whisper_Devices_Desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when {
                uiState.isLoadingDevices && uiState.devices.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        contentAlignment = Alignment.Center,
                    ) { ToolzLoadingIndicator() }
                }
                uiState.devices.isEmpty() -> Text(
                    stringResource(
                        if (uiState.devicesError != null) R.string.st_Whisper_Devices_Unavailable
                        else R.string.st_Whisper_Devices_Empty
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    uiState.devices.forEach { device ->
                        DeviceRow(
                            device = device,
                            onDisconnect = { pendingDisconnect = device },
                        )
                    }
                }
            }
        }
    }

    pendingDisconnect?.let { device ->
        DisconnectDeviceDialog(
            device = device,
            isTokenUser = isTokenUser,
            onDismiss = { pendingDisconnect = null },
            onConfirm = { secret, done ->
                viewModel.disconnectDevice(device.id, secret) { ok, error ->
                    done(ok, error)
                    if (ok) {
                        pendingDisconnect = null
                        haptic.success()
                        toastState.show(
                            context.getString(R.string.st_Whisper_Devices_Disconnected, device.name),
                            WhisperToastType.SUCCESS,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun DeviceRow(
    device: WhisperDevice,
    onDisconnect: () -> Unit,
) {
    val lastSeen = remember(device.lastSeenAtMs) {
        if (device.lastSeenAtMs <= 0L) {
            ""
        } else {
            android.text.format.DateUtils.getRelativeTimeSpanString(
                device.lastSeenAtMs,
                System.currentTimeMillis(),
                android.text.format.DateUtils.MINUTE_IN_MILLIS,
            ).toString()
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (device.revoked) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.primaryContainer
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (device.platform == "web" || device.platform == "desktop") Icons.Rounded.Computer
                else Icons.Rounded.Smartphone,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (device.revoked) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (device.isCurrent) {
                    Text(
                        stringResource(R.string.st_Whisper_Devices_ThisDevice),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            val status = when {
                device.revoked -> stringResource(R.string.st_Whisper_Devices_Revoked)
                lastSeen.isBlank() -> device.platform.replaceFirstChar { it.uppercase() }
                else -> stringResource(R.string.st_Whisper_Devices_LastSeen, lastSeen)
            }
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!device.isCurrent && !device.revoked) {
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDisconnect) {
                Text(
                    stringResource(R.string.st_Whisper_Devices_Disconnect),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DisconnectDeviceDialog(
    device: WhisperDevice,
    isTokenUser: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (secret: String, done: (Boolean, String?) -> Unit) -> Unit,
) {
    var secret by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    com.frerox.toolz.ui.components.ExpressiveAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(28.dp),
        icon = {
            Icon(
                Icons.Rounded.DevicesOther,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                stringResource(R.string.st_Whisper_Devices_DisconnectTitle),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (isTokenUser) R.string.st_Whisper_Devices_DisconnectDescToken
                        else R.string.st_Whisper_Devices_DisconnectDesc,
                        device.name,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpressiveOutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it.take(256); error = null },
                    label = {
                        Text(
                            stringResource(
                                if (isTokenUser) R.string.st_Whisper_Devices_TokenLabel
                                else R.string.st_Whisper_Devices_PasswordLabel
                            )
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MediumExpressiveShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        confirmButton = {
            ToolzExpressiveButton(
                onClick = {
                    busy = true
                    error = null
                    onConfirm(secret) { ok, message ->
                        busy = false
                        if (!ok) error = message
                    }
                },
                enabled = secret.isNotBlank() && !busy,
            ) {
                if (busy) {
                    ToolzLoadingIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        stringResource(R.string.st_Whisper_Devices_Disconnect),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        dismissButton = {
            ToolzOutlinedExpressiveButton(
                onClick = onDismiss,
                enabled = !busy,
            ) {
                Text(stringResource(R.string.st_Whisper_Friends_Cancel), fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSwitcherSheet(
    accounts: List<com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount>,
    activeUserId: String,
    switchingAccountId: String?,
    onSelectAccount: (com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onDismiss: () -> Unit,
) {
    val maxAccounts = com.frerox.toolz.data.whisper.WhisperAccountStore.MAX_ACCOUNTS
    val atLimit = accounts.size >= maxAccounts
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Accounts",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                ExpressiveSurface(
                    shape = CircleShape,
                    color = if (atLimit) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = "${accounts.size} / $maxAccounts",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (atLimit) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            accounts.forEach { acc ->
                val isActive = acc.userId == activeUserId
                val isSwitching = switchingAccountId == acc.userId
                ExpressiveSurface(
                    onClick = { if (!isActive && switchingAccountId == null) onSelectAccount(acc) },
                    enabled = !isActive && switchingAccountId == null,
                    shape = RoundedCornerShape(22.dp),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GroupAvatar(
                            name = acc.effectiveName,
                            groupId = acc.userId,
                            size = 44.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.effectiveName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (acc.needsReauth) {
                                    "@${acc.username} · Session expired, tap to sign in"
                                } else {
                                    "@${acc.username}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (acc.needsReauth) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        when {
                            isSwitching -> ToolzLoadingIndicator(modifier = Modifier.size(20.dp))
                            isActive -> Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            else -> ExpressiveIconButton(
                                onClick = { onRemoveAccount(acc.userId) },
                                enabled = switchingAccountId == null,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove account",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            ExpressiveSurface(
                onClick = onAddAccount,
                enabled = !atLimit && switchingAccountId == null,
                shape = RoundedCornerShape(22.dp),
                color = if (!atLimit) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        tint = if (!atLimit) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Add account",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!atLimit) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (atLimit) {
                            Text(
                                text = "Maximum $maxAccounts accounts reached",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class ConnectAccountMode { USERNAME, TOKEN, ACCESS_FILE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectAccountSheet(
    prefillAccount: com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount?,
    onConnect: (usernameOrToken: String, password: String?, isTokenMode: Boolean, onDone: (ok: Boolean, err: String?) -> Unit) -> Unit,
    onConnectWithAccessFile: (bytes: ByteArray, whisperCode: String, onDone: (ok: Boolean, err: String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember {
        mutableStateOf(
            if (prefillAccount?.isTokenAccount == true) ConnectAccountMode.TOKEN else ConnectAccountMode.USERNAME,
        )
    }
    var usernameOrToken by remember {
        mutableStateOf(
            if (prefillAccount?.isTokenAccount == false) prefillAccount.username else "",
        )
    }
    var password by remember { mutableStateOf("") }
    var accessFileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var accessFileName by remember { mutableStateOf<String?>(null) }
    var whisperCode by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val read = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    require(bytes.size <= 256 * 1024) { "Access file too large." }
                    bytes
                } ?: error("Could not read file.")
            }
            val displayName = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "access.aubup"
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                read.onSuccess { bytes ->
                    accessFileBytes = bytes
                    accessFileName = displayName
                    error = null
                }.onFailure { err ->
                    error = err.message ?: "Could not open access file."
                }
            }
        }
    }

    ExpressiveModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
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
            Text(
                text = if (prefillAccount != null) {
                    "Sign in to @${prefillAccount.username}"
                } else {
                    "Connect another account"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == ConnectAccountMode.USERNAME,
                    onClick = { if (!busy) { mode = ConnectAccountMode.USERNAME; error = null } },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                ) {
                    Text("Username", maxLines = 1)
                }
                SegmentedButton(
                    selected = mode == ConnectAccountMode.TOKEN,
                    onClick = { if (!busy) { mode = ConnectAccountMode.TOKEN; error = null } },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                ) {
                    Text("Token", maxLines = 1)
                }
                SegmentedButton(
                    selected = mode == ConnectAccountMode.ACCESS_FILE,
                    onClick = { if (!busy) { mode = ConnectAccountMode.ACCESS_FILE; error = null } },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                ) {
                    Text("Access File", maxLines = 1)
                }
            }

            when (mode) {
                ConnectAccountMode.USERNAME -> {
                    ExpressiveOutlinedTextField(
                        value = usernameOrToken,
                        onValueChange = { usernameOrToken = it; error = null },
                        label = { Text("Username") },
                        singleLine = true,
                        enabled = !busy,
                        shape = WhisperTokens.ShapeInner,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ExpressiveOutlinedTextField(
                        value = password,
                        onValueChange = { password = it; error = null },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = WhisperTokens.ShapeInner,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ConnectAccountMode.TOKEN -> {
                    ExpressiveOutlinedTextField(
                        value = usernameOrToken,
                        onValueChange = { usernameOrToken = it; error = null },
                        label = { Text("Whisper token (64 hex chars)") },
                        singleLine = true,
                        enabled = !busy,
                        shape = WhisperTokens.ShapeInner,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ConnectAccountMode.ACCESS_FILE -> {
                    ToolzOutlinedExpressiveButton(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            accessFileName ?: "Choose .aubup access file",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ExpressiveOutlinedTextField(
                        value = whisperCode,
                        onValueChange = { whisperCode = it; error = null },
                        label = { Text("Whisper recovery code") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = WhisperTokens.ShapeInner,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            error?.let {
                Text(
                    text = it,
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
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.st_Whisper_Cancel))
                }
                ToolzExpressiveButton(
                    onClick = {
                        if (mode == ConnectAccountMode.ACCESS_FILE) {
                            val bytes = accessFileBytes
                            if (bytes == null) {
                                error = "Select an access file first."
                                return@ToolzExpressiveButton
                            }
                            if (whisperCode.isBlank()) {
                                error = "Enter your Whisper recovery code."
                                return@ToolzExpressiveButton
                            }
                            busy = true
                            error = null
                            onConnectWithAccessFile(bytes, whisperCode) { ok, msg ->
                                busy = false
                                if (!ok) error = msg
                            }
                        } else {
                            val isToken = mode == ConnectAccountMode.TOKEN
                            busy = true
                            error = null
                            onConnect(
                                usernameOrToken,
                                if (isToken) null else password,
                                isToken,
                            ) { ok, msg ->
                                busy = false
                                if (!ok) error = msg
                            }
                        }
                    },
                    enabled = !busy && when (mode) {
                        ConnectAccountMode.USERNAME -> usernameOrToken.isNotBlank() && password.isNotBlank()
                        ConnectAccountMode.TOKEN -> usernameOrToken.isNotBlank()
                        ConnectAccountMode.ACCESS_FILE -> accessFileBytes != null && whisperCode.isNotBlank()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    if (busy) {
                        ToolzLoadingIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("Connect & Switch", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
