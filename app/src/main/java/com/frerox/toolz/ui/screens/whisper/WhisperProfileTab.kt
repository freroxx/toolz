/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.whisper

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
    val profile = uiState.currentProfile ?: return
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .fadingEdges(top = 20.dp, bottom = 32.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Hero Avatar Section
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(contentAlignment = Alignment.Center) {
                WhisperAvatar(
                    profile = profile,
                    size = 104.dp,
                    onClick = onShowAvatarOptions,
                    onLongClick = { onViewAvatarFull(profile) },
                    bustCache = true, // L-16: bust right after a self-upload/edit
                )
                if (uiState.isUploadingAvatar) {
                    // M3 Expressive contained loading overlays the avatar circle
                    // while the encrypted upload (downscale → seal → host wrap)
                    // is in flight.
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.32f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        ExpressiveContainedLoadingIndicator()
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                tonalElevation = 4.dp,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .size(36.dp)
                    .bouncyClick(onClick = onShowAvatarOptions)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.CameraAlt,
                        stringResource(R.string.cd_ChangePhoto),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Header Title & Username
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                profile.effectiveName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.clickable {
                        haptic.click()
                        com.frerox.toolz.util.SensitiveClipboard.copy(context, "@${profile.effectiveUsername}")
                        // V2-FIX M-M8: copy now confirms with haptic (click above) + toast.
                        toastState.show(credentialCopiedMsg, WhisperToastType.SUCCESS)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "@${profile.effectiveUsername}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.cd_Whisper_CopyUsername), modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.clickable {
                        haptic.click()
                        showAccountSwitcher = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = if (savedAccounts.size > 1) {
                                "${savedAccounts.size}/${com.frerox.toolz.data.whisper.WhisperAccountStore.MAX_ACCOUNTS}"
                            } else {
                                "Switch"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // Status Badges
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        if (isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (isPrivate) stringResource(R.string.st_Whisper_Private) else stringResource(R.string.st_Whisper_Public),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (profile.publicKey != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Key,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (profile.publicKey != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        // V6-R2 (review): was a hardcoded English "E2EE (P-256)" literal.
                        // Now localized and architecture-aware: forward secrecy is the
                        // headline guarantee since the Double Ratchet went live.
                        when {
                            profile.publicKey != null && com.frerox.toolz.data.whisper.WhisperProtocolConfig.ratchetEnabled ->
                                stringResource(R.string.st_Whisper_Badge_Fs)
                            profile.publicKey != null -> stringResource(R.string.st_Whisper_Profile_E2EEBadge)
                            else -> stringResource(R.string.st_Whisper_Profile_StandardAuth)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (profile.publicKey != null) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ── V6-R3 REDESIGN: clear top-to-bottom hierarchy ──
        // 1 Account (fields + save together) → 2 Privacy & discovery →
        // 3 Security → 4 Backup → 5 Danger zone. Same state and handlers as
        // before; only grouping/order/containers changed.

        // ═══ 1. ACCOUNT — display name, bio, save action in ONE card ═══
        SectionHeader(stringResource(R.string.st_Whisper_Section_Account))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.st_Whisper_Profile_DisplayName)) },
                    leadingIcon = { Icon(Icons.Rounded.Badge, null) },
                    singleLine = true,
                    shape = MediumExpressiveShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 160) bio = it },
                    label = { Text(stringResource(R.string.st_Whisper_Profile_Bio)) },
                    leadingIcon = { Icon(Icons.Rounded.Info, null) },
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = MediumExpressiveShape,
                    supportingText = { Text("${bio.length}/160") },
                    modifier = Modifier.fillMaxWidth(),
                )
                // Save lives with the fields it saves (was stranded at page bottom).
                val saveButtonAnim by animateFloatAsState(
                    targetValue = if (hasUnsaved) 1f else 0.7f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                )
                ToolzExpressiveButton(
                    onClick = {
                        haptic.success()
                        doSave()
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp).graphicsLayer { alpha = saveButtonAnim },
                    enabled = hasUnsaved,
                ) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (hasUnsaved) stringResource(R.string.st_Whisper_Profile_SaveChanges) else stringResource(R.string.st_Whisper_Profile_NoChanges),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // ═══ 2. PRIVACY & DISCOVERY ═══
        SectionHeader(stringResource(R.string.st_Whisper_Section_PrivacyDiscovery))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Profile Visibility: Public vs Private
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.st_Whisper_ProfileVisibility), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    ToolzConnectedButtonGroup(
                        selectedIndex = if (isPrivate) 1 else 0,
                        options = listOf(stringResource(R.string.st_Whisper_Public), stringResource(R.string.st_Whisper_Private)),
                        onOptionSelected = { isPrivate = it == 1 },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        if (isPrivate) stringResource(R.string.st_Whisper_Profile_PrivateDesc) else stringResource(R.string.st_Whisper_Profile_PublicDesc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // Hide from Discover Toggle
                ExpressiveCard(
                    onClick = {
                        if (!isHidden) {
                            showDiscoveryWarningDialog = true
                        } else {
                            isHidden = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.PersonSearch,
                            null,
                            tint = if (isHidden) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.st_Whisper_HideFromDiscover), fontWeight = FontWeight.Bold)
                            // V2-FIX M-H2: reuse the identical existing copy from the
                            // hide-from-discover confirm dialog instead of a hardcoded literal.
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
        }

        // ═══ 3. SECURITY ═══
        SectionHeader(stringResource(R.string.st_Whisper_Section_Security))
        val myFingerprint = viewModel.myFingerprint
        if (myFingerprint != null) {
            // V2-FIX L14: the inert ExpressiveCard(onClick = {}) wrapper is gone — a plain
            // Surface keeps the identical look without dead press feedback; the real
            // actions stay on the copy button and the rotate button below.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            stringResource(R.string.st_Whisper_Fingerprint_Title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        stringResource(R.string.st_Whisper_Fingerprint_Desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                myFingerprint,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolzExpressiveIconButton(onClick = {
                                haptic.click()
                                com.frerox.toolz.util.SensitiveClipboard.copy(context, myFingerprint)
                                // V2-FIX M-M8: copy now confirms with haptic (click above) + toast.
                                toastState.show(credentialCopiedMsg, WhisperToastType.SUCCESS)
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.cd_Whisper_CopyFingerprint), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    // V6-R2 (review): QR path replaces eyeballing the 8 hex groups — partner scans this.
                    ToolzTonalExpressiveButton(
                        onClick = { haptic.click(); showVerifyQrDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_Whisper_QrShowButton), fontWeight = FontWeight.SemiBold)
                    }
                    // V6-R2: non-debug encryption status — states the live guarantee
                    // (per-message forward secrecy) instead of leaving users to infer it
                    // from a protocol badge. Static copy; no session plumbing needed.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                stringResource(R.string.st_Whisper_Fs_Title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                stringResource(R.string.st_Whisper_Fs_Desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    // PHASE 1 (roadmap §1.3): debug builds expose the protocol event
                    // ring buffer for field diagnosis — never compiled into release UX.
                    if (BuildConfig.DEBUG) {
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
                    ToolzOutlinedExpressiveButton(
                        onClick = {
                            haptic.click()
                            showRotateKeyDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SyncLock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.st_Whisper_Fingerprint_RotateButton), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ═══ 4. BACKUP (AUBUP) ═══
        SectionHeader(stringResource(R.string.st_Whisper_Section_Backup))
        // AUBUP: Auth User Backup Program Card
        ExpressiveCard(
            onClick = { showCreateAccessFileDialog = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.EnhancedEncryption,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        stringResource(R.string.st_Whisper_Aubup_SaveAccessFile),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    ToolzExpressiveIconButton(onClick = {
                        haptic.click()
                        showAubupInfoDialog = true
                    }) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.st_Whisper_AccessFileInfo),
                            modifier = Modifier.size(18.dp),
                            // V6-R6 FIX: was tinted primary ON a primary-filled button —
                            // invisible icon inside a plain colored circle.
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Text(
                    stringResource(R.string.st_Whisper_Aubup_SaveAccessFileDesc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ToolzOutlinedExpressiveButton(
                    onClick = {
                        haptic.click()
                        showCreateAccessFileDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.st_Whisper_Aubup_CreateBackup), fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // ═══ 5. DEVICES ═══
        DevicesSection(
            uiState = uiState,
            viewModel = viewModel,
            toastState = toastState,
            isTokenUser = viewModel.isAnonymousTokenUser,
        )

        // ═══ 6. DANGER ZONE — logout (common) first, deletion last ═══
        SectionHeader(stringResource(R.string.st_Whisper_Section_DangerZone))

        // Logout — plain tap opens the confirmation dialog; the old hidden "hold 3s"
        // gesture is gone because it silently reset onboarding without signing out.
        ToolzOutlinedExpressiveButton(
            onClick = { haptic.click(); showLogoutDialog = true },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.st_Whisper_Profile_LogOut), fontWeight = FontWeight.Bold)
        }

        // Delete Account
        ToolzOutlinedExpressiveButton(
            onClick = { haptic.click(); showDeleteAccountDialog = true },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(Icons.Rounded.DeleteForever, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.st_Whisper_DeleteAccount), fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(20.dp))
    }

    // AUBUP Info Dialog
    if (showAubupInfoDialog) {
        AlertDialog(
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

        AlertDialog(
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
                        FilterChip(
                            selected = !usePassword,
                            onClick = { usePassword = false; whisperCode = ""; confirmWhisperCode = ""; codeError = null },
                            label = { Text(stringResource(R.string.st_Whisper_Aubup_SecretModePin)) },
                        )
                        FilterChip(
                            selected = usePassword,
                            onClick = { usePassword = true; whisperCode = ""; confirmWhisperCode = ""; codeError = null },
                            label = { Text(stringResource(R.string.st_Whisper_Aubup_SecretModePassword)) },
                        )
                    }

                    OutlinedTextField(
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

                    OutlinedTextField(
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
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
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
        AlertDialog(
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
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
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
            onDismiss = {
                showConnectAccount = false
                reauthTarget = null
            },
        )
    }

    // Material 3 Expressive Logout Confirmation Dialog
    if (showLogoutDialog) {
        AlertDialog(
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
        AlertDialog(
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
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text(stringResource(R.string.st_Whisper_Bypass_PasswordLabel)) },
                            leadingIcon = { Icon(Icons.Rounded.Lock, null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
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
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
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
        AlertDialog(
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
            TextButton(onClick = onDisconnect) {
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

    AlertDialog(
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
                OutlinedTextField(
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
    ModalBottomSheet(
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
                Surface(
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
                Surface(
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
                            else -> IconButton(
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

            Surface(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectAccountSheet(
    prefillAccount: com.frerox.toolz.data.whisper.WhisperAccountStore.SavedAccount?,
    onConnect: (usernameOrToken: String, password: String?, isTokenMode: Boolean, onDone: (ok: Boolean, err: String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var isTokenMode by remember { mutableStateOf(prefillAccount?.isTokenAccount == true) }
    var usernameOrToken by remember {
        mutableStateOf(
            if (prefillAccount?.isTokenAccount == false) prefillAccount.username else "",
        )
    }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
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
                    selected = !isTokenMode,
                    onClick = { if (!busy) { isTokenMode = false; error = null } },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text("Username")
                }
                SegmentedButton(
                    selected = isTokenMode,
                    onClick = { if (!busy) { isTokenMode = true; error = null } },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text("Whisper Token")
                }
            }

            OutlinedTextField(
                value = usernameOrToken,
                onValueChange = { usernameOrToken = it; error = null },
                label = { Text(if (isTokenMode) "Whisper token (64 hex chars)" else "Username") },
                singleLine = true,
                enabled = !busy,
                shape = MediumExpressiveShape,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!isTokenMode) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text("Password") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MediumExpressiveShape,
                    modifier = Modifier.fillMaxWidth(),
                )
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
                        busy = true
                        error = null
                        onConnect(
                            usernameOrToken,
                            if (isTokenMode) null else password,
                            isTokenMode,
                        ) { ok, msg ->
                            busy = false
                            if (!ok) error = msg
                        }
                    },
                    enabled = !busy && usernameOrToken.isNotBlank() && (isTokenMode || password.isNotBlank()),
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
