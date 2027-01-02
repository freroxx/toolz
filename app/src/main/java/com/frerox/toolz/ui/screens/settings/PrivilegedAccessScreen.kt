/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ShizukuSetupBottomSheet
import com.frerox.toolz.ui.components.SmallExpressiveShape
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.rememberToolzHapticFeedback
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.navigation.Screen
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.util.shizuku.ShizukuHelper
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveSurface

private val OuterCorner = 24.dp
private val InnerCorner = 6.dp
private val SegmentGap = 2.dp

private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) OuterCorner else InnerCorner
    val bottom = if (index == count - 1) OuterCorner else InnerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivilegedAccessScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit,
    viewModel: PrivilegedAccessViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = rememberToolzHapticFeedback()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    var showSetupSheet by remember { mutableStateOf(false) }

    val connected = state.masterEnabled && (state.shizukuAuthorized || state.rootSuAvailable)
    var guideExpanded by rememberSaveable { mutableStateOf(!connected) }
    var guideTab by rememberSaveable {
        mutableIntStateOf(if (state.isRootMode || state.isSui || state.rootSuAvailable) 1 else 0)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.actionFeedback) {
        val msg = state.actionFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    val backendTitle = stringResource(
        when {
            !state.masterEnabled -> R.string.st_Privileged_State_Disabled
            state.backendMode == ShizukuHelper.BackendMode.SUI -> R.string.st_Privileged_State_Sui
            state.backendMode == ShizukuHelper.BackendMode.SHIZUKU_ROOT -> R.string.st_Privileged_State_ShizukuRoot
            state.backendMode == ShizukuHelper.BackendMode.SHIZUKU_ADB -> R.string.st_Privileged_State_Shizuku
            state.backendMode == ShizukuHelper.BackendMode.ROOT_SU -> R.string.st_Privileged_State_Root
            state.shizukuRunning -> R.string.st_Privileged_State_AuthNeeded
            else -> R.string.st_Privileged_State_NotConnected
        },
    )

    Scaffold(
        modifier = Modifier
            .toolzBackground()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ExpressiveTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.st_Privileged_Screen_Title),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = {
                    Text(
                        text = backendTitle,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                navigationIcon = {
                    ExpressiveIconButton(onClick = { haptic.click(); onBack() }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.st_Privileged_Back),
                        )
                    }
                },
                actions = {
                    ExpressiveIconButton(onClick = { haptic.click(); viewModel.refresh() }) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.st_Privileged_Refresh),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .fadingEdges(listState, top = 12.dp, bottom = 28.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(SegmentGap),
        ) {
            item(key = "hero") {
                BackendHero(
                    state = state,
                    title = backendTitle,
                    onToggleMaster = { enabled ->
                        haptic.tick()
                        viewModel.setMasterEnabled(enabled)
                    },
                    onPrimaryAction = {
                        haptic.click()
                        if (state.shizukuRunning && !state.shizukuAuthorized) {
                            viewModel.requestAuthorization()
                        } else {
                            showSetupSheet = true
                        }
                    },
                    onTestShell = {
                        haptic.click()
                        viewModel.testPrivilegedShell()
                    },
                )
                Spacer(Modifier.height(16.dp))
            }

            item(key = "tools_header") {
                Text(
                    text = stringResource(R.string.st_Privileged_Section_Tools),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                )
            }

            item(key = "tool_clipboard") {
                ToolSegmentRow(
                    shape = segmentShape(0, 7),
                    icon = Icons.Rounded.ContentPaste,
                    title = stringResource(R.string.st_Privileged_Tool_Clipboard),
                    summary = stringResource(R.string.st_Privileged_Tool_Clipboard_Desc),
                    checked = state.privClipboard,
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = { haptic.tick(); viewModel.setPrivilegedClipboard(it) },
                    onOpen = { haptic.click(); onOpenRoute(Screen.Clipboard.route) },
                )
            }

            item(key = "tool_purgeshot") {
                ToolSegmentRow(
                    shape = segmentShape(1, 7),
                    icon = Icons.Rounded.AutoDelete,
                    title = stringResource(R.string.st_Privileged_Tool_PurgeShot),
                    summary = stringResource(R.string.st_Privileged_Tool_PurgeShot_Desc),
                    checked = state.privPurgeShot,
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = { haptic.tick(); viewModel.setPrivilegedPurgeShot(it) },
                    onOpen = { haptic.click(); onOpenRoute(Screen.PurgeShot.route) },
                    inlineActionLabel = if (state.masterEnabled && state.privPurgeShot && (state.shizukuAuthorized || state.rootSuAvailable)) {
                        stringResource(R.string.st_Privileged_Tool_PurgeShot_Grant)
                    } else null,
                    inlineActionBusy = state.busyAction == "purgeshot_perms",
                    onInlineAction = { haptic.click(); viewModel.forceGrantPurgeShotPermissions() },
                )
            }

            item(key = "tool_cleaner") {
                ToolSegmentRow(
                    shape = segmentShape(2, 7),
                    icon = Icons.Rounded.CleaningServices,
                    title = stringResource(R.string.st_Privileged_Tool_Cleaner),
                    summary = stringResource(R.string.st_Privileged_Tool_Cleaner_Desc),
                    checked = state.privCleaner,
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = { haptic.tick(); viewModel.setPrivilegedCleaner(it) },
                    onOpen = { haptic.click(); onOpenRoute(Screen.FileCleaner.route) },
                )
            }

            item(key = "tool_notifications") {
                ToolSegmentRow(
                    shape = segmentShape(3, 7),
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.st_Privileged_Tool_Notifications),
                    summary = stringResource(R.string.st_Privileged_Tool_Notifications_Desc),
                    checked = state.privNotifications,
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = { haptic.tick(); viewModel.setPrivilegedNotifications(it) },
                    onOpen = { haptic.click(); onOpenRoute(Screen.NotificationVault.route) },
                )
            }

            item(key = "tool_network") {
                ToolSegmentRow(
                    shape = segmentShape(4, 7),
                    icon = Icons.Rounded.WifiTethering,
                    title = stringResource(R.string.st_Privileged_Tool_Network),
                    summary = stringResource(R.string.st_Privileged_Tool_Network_Desc),
                    checked = state.privNetwork,
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = { haptic.tick(); viewModel.setPrivilegedNetwork(it) },
                    onOpen = { haptic.click(); onOpenRoute(Screen.NetworkPowerSuite.route) },
                )
            }

            item(key = "tool_webtoapp") {
                ToolSegmentRow(
                    shape = segmentShape(5, 7),
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.st_Privileged_Tool_WebToApp),
                    summary = stringResource(R.string.st_Privileged_Tool_WebToApp_Desc),
                    checked = state.privWebToApp,
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = { haptic.tick(); viewModel.setPrivilegedWebToApp(it) },
                    onOpen = { haptic.click(); onOpenRoute(Screen.WebToApp.route) },
                )
            }

            item(key = "tool_app_icon") {
                ToolSegmentRow(
                    shape = segmentShape(6, 7),
                    icon = Icons.Rounded.AdminPanelSettings,
                    title = stringResource(R.string.st_Privileged_ForceIconTitle),
                    summary = stringResource(R.string.st_Privileged_ForceIconSummary),
                    checked = state.masterEnabled && (state.shizukuAuthorized || state.rootSuAvailable),
                    masterEnabled = state.masterEnabled,
                    onCheckedChange = {
                        if (state.masterEnabled && (state.shizukuAuthorized || state.rootSuAvailable)) {
                            haptic.click()
                            viewModel.forceApplyAppIcon()
                        }
                    },
                    onOpen = { haptic.click(); onOpenRoute(Screen.AppSkin.route) },
                    inlineActionLabel = if (state.masterEnabled && (state.shizukuAuthorized || state.rootSuAvailable)) {
                        stringResource(R.string.st_Privileged_ForceApply)
                    } else null,
                    inlineActionBusy = state.busyAction == "force_icon",
                    onInlineAction = { haptic.click(); viewModel.forceApplyAppIcon() },
                )
            }

            item(key = "setup_spacer") {
                Spacer(Modifier.height(16.dp))
            }

            item(key = "setup_guide") {
                SetupGuideSection(
                    expanded = guideExpanded,
                    selectedTab = guideTab,
                    onToggleExpand = { haptic.click(); guideExpanded = !guideExpanded },
                    onSelectTab = { haptic.click(); guideTab = it },
                    onOpenSuiReleases = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Sui/releases")),
                            )
                        }
                    },
                    onOpenShizuku = {
                        val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                        if (launch != null) {
                            runCatching { context.startActivity(launch) }
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")),
                                )
                            }
                        }
                    },
                )
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }

    if (state.iconRestartPrompt) {
        IconChangeRestartDialog(
            title = stringResource(R.string.st_Privileged_IconAppliedTitle),
            message = stringResource(R.string.st_AppSkin_RestartIconMessage),
            cancelLabel = stringResource(R.string.st_Privileged_Later),
            onConfirmRestart = {
                viewModel.dismissIconRestartPrompt()
                restartToolzApp(context)
            },
            onCancelUndo = { viewModel.dismissIconRestartPrompt() },
        )
    }

    if (showSetupSheet) {
        ShizukuSetupBottomSheet(
            onDismiss = {
                showSetupSheet = false
                viewModel.refresh()
            },
            onAuthorized = {
                viewModel.refresh()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackendHero(
    state: PrivilegedAccessUiState,
    title: String,
    onToggleMaster: (Boolean) -> Unit,
    onPrimaryAction: () -> Unit,
    onTestShell: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val ready = state.masterEnabled && (state.shizukuAuthorized || state.rootSuAvailable)

    val container by animateColorAsState(
        targetValue = when {
            !state.masterEnabled -> scheme.errorContainer.copy(alpha = 0.5f)
            ready -> scheme.primaryContainer.copy(alpha = 0.65f)
            else -> scheme.surfaceContainerHigh
        },
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "heroBg",
    )

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f)),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            when {
                                !state.masterEnabled -> scheme.error
                                ready -> scheme.primary
                                else -> scheme.surfaceContainerHighest
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (state.isSui || state.isRootMode || state.rootSuAvailable) {
                            Icons.Rounded.AdminPanelSettings
                        } else {
                            Icons.Rounded.Security
                        },
                        contentDescription = null,
                        tint = when {
                            !state.masterEnabled -> scheme.onError
                            ready -> scheme.onPrimary
                            else -> scheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(
                            when {
                                !state.masterEnabled -> R.string.st_Privileged_Desc_Disabled
                                state.isSui && state.shizukuAuthorized -> R.string.st_Privileged_Desc_Sui
                                state.shizukuAuthorized -> R.string.st_Privileged_Desc_Shizuku
                                state.rootSuAvailable -> R.string.st_Privileged_Desc_Root
                                state.shizukuRunning -> R.string.st_Privileged_Desc_AuthNeeded
                                else -> R.string.st_Privileged_Desc_None
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(
                    checked = state.masterEnabled,
                    onCheckedChange = onToggleMaster,
                )
            }

            if (state.masterEnabled) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CapabilityChip(stringResource(R.string.st_Privileged_Chip_Binder), state.shizukuRunning)
                    CapabilityChip(stringResource(R.string.st_Privileged_Chip_Authorized), state.shizukuAuthorized)
                    if (state.isSui) CapabilityChip(stringResource(R.string.st_Privileged_Chip_Sui), true)
                    if (state.rootSuAvailable) CapabilityChip(stringResource(R.string.st_Privileged_Chip_Root), true)
                }

                AnimatedVisibility(visible = state.shellTestResult != null) {
                    ExpressiveSurface(
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surface.copy(alpha = if (liquidGlass) 0.35f else 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.shellTestResult.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolzExpressiveButton(
                        onClick = onPrimaryAction,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp),
                        shape = SmallExpressiveShape,
                    ) {
                        Text(
                            stringResource(
                                when {
                                    state.shizukuRunning && !state.shizukuAuthorized -> R.string.st_Privileged_Action_Authorize
                                    state.shizukuAuthorized -> R.string.st_Privileged_Action_Info
                                    else -> R.string.st_Privileged_Action_Setup
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (state.shizukuAuthorized || state.rootSuAvailable) {
                        ToolzTonalExpressiveButton(
                            onClick = onTestShell,
                            enabled = !state.testingShell,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp),
                            shape = SmallExpressiveShape,
                        ) {
                            if (state.testingShell) {
                                ToolzWavyCircularProgressIndicator(modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Rounded.Terminal, null, Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.st_Privileged_Action_TestShell),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (liquidGlass && backdrop != null) {
        GlassCard(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
        ) {
            content()
        }
    } else {
        ExpressiveSurface(
            shape = RoundedCornerShape(28.dp),
            color = container,
            modifier = Modifier.fillMaxWidth(),
        ) {
            content()
        }
    }
}

@Composable
private fun CapabilityChip(label: String, active: Boolean) {
    val scheme = MaterialTheme.colorScheme
    ExpressiveSurface(
        shape = CircleShape,
        color = if (active) scheme.primary.copy(alpha = 0.14f) else scheme.surface.copy(alpha = 0.45f),
        contentColor = if (active) scheme.primary else scheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (active) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(12.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ToolSegmentRow(
    shape: RoundedCornerShape,
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    masterEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
    inlineActionLabel: String? = null,
    inlineActionBusy: Boolean = false,
    onInlineAction: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val liquidGlass = LocalLiquidGlassEnabled.current
    val effectiveAlpha = if (masterEnabled) 1f else 0.55f

    ExpressiveSurface(
        onClick = onOpen,
        shape = shape,
        color = if (liquidGlass) Color.Transparent else scheme.surfaceContainerHigh,
        border = if (liquidGlass) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .let {
                if (liquidGlass) it.liquidGlassTile(shape, tint = scheme.surfaceContainerHigh.copy(alpha = 0.45f))
                else it
            },
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .alpha(effectiveAlpha),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (masterEnabled && checked) scheme.secondaryContainer
                            else scheme.surfaceContainerHighest,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (masterEnabled && checked) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = if (masterEnabled) summary else stringResource(R.string.st_Privileged_Tool_DisabledMaster),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ExpressiveSwitch(
                    checked = masterEnabled && checked,
                    onCheckedChange = onCheckedChange,
                    enabled = masterEnabled,
                )
            }

            if (inlineActionLabel != null && onInlineAction != null) {
                ToolzTonalExpressiveButton(
                    onClick = onInlineAction,
                    enabled = !inlineActionBusy,
                    modifier = Modifier.heightIn(min = 34.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    if (inlineActionBusy) {
                        ToolzWavyCircularProgressIndicator(modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = inlineActionLabel,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupGuideSection(
    expanded: Boolean,
    selectedTab: Int,
    onToggleExpand: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onOpenSuiReleases: () -> Unit,
    onOpenShizuku: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.st_Privileged_Guide_Title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveFilterChip(
                            selected = selectedTab == 0,
                            onClick = { onSelectTab(0) },
                            label = { Text(stringResource(R.string.st_Privileged_Guide_Unrooted)) },
                        )
                        ExpressiveFilterChip(
                            selected = selectedTab == 1,
                            onClick = { onSelectTab(1) },
                            label = { Text(stringResource(R.string.st_Privileged_Guide_Rooted)) },
                        )
                    }
                    if (selectedTab == 0) {
                        Text(
                            text = stringResource(R.string.st_Privileged_Guide_Unrooted_Body),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        ToolzOutlinedExpressiveButton(
                            onClick = onOpenShizuku,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            shape = SmallExpressiveShape,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_Privileged_Guide_OpenShizuku))
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.st_Privileged_Guide_Rooted_Body),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        ToolzOutlinedExpressiveButton(
                            onClick = onOpenSuiReleases,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                            shape = SmallExpressiveShape,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_Privileged_Guide_GetSui))
                        }
                    }
                }
            }
        }
    }

    if (liquidGlass && backdrop != null) {
        GlassCard(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
        ) {
            body()
        }
    } else {
        ExpressiveSurface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            body()
        }
    }
}
