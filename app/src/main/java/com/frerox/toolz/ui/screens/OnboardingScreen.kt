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

package com.frerox.toolz.ui.screens

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.frerox.toolz.ui.liquidglass.engine.recordGlassBackground
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.frerox.toolz.R
import com.frerox.toolz.data.ai.AiSettingsHelper
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.IconShape
import com.frerox.toolz.data.update.UpdateCheckResult
import com.frerox.toolz.ui.components.BouncyShape
import com.frerox.toolz.ui.components.CurrentToolzMark
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveContainedLoadingIndicator
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ExtraLargeExpressiveShape
import com.frerox.toolz.ui.components.MediumExpressiveShape
import com.frerox.toolz.ui.components.SmallExpressiveShape
import com.frerox.toolz.ui.components.SquircleShape
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LiquidGlassDialogContainer
import com.frerox.toolz.ui.liquidglass.LiquidGlassSceneRoot
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.liquidGlassTile
import com.frerox.toolz.ui.screens.settings.IconChangeRestartDialog
import com.frerox.toolz.ui.screens.settings.restartToolzApp
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.ToolzTheme
import com.frerox.toolz.ui.theme.toolzBackground
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface
import com.frerox.toolz.ui.components.ExpressiveBasicAlertDialog

/**
 * Onboarding, redesigned around Material 3 Expressive:
 *  - a warm, calm voice instead of jargon ("Notifications", not "PROTOCOLS")
 *  - spring-driven motion throughout, not just fades
 *  - a live "setup score" so people can see what skipping costs them
 *  - clearer value framing on every permission ask
 */

private const val ExpressiveDamping = Spring.DampingRatioMediumBouncy
private const val ExpressiveStiffnessLow = Spring.StiffnessLow
private const val ExpressiveStiffnessMedium = Spring.StiffnessMedium

private val ExpressiveSpring = spring<Float>(dampingRatio = ExpressiveDamping, stiffness = ExpressiveStiffnessLow)
private val ExpressiveSpringDp = spring<androidx.compose.ui.unit.Dp>(dampingRatio = ExpressiveDamping, stiffness = ExpressiveStiffnessMedium)
private val ExpressiveSpringIntOffset = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = ExpressiveDamping, stiffness = ExpressiveStiffnessLow)
private val ExpressiveSpringIntSize = spring<androidx.compose.ui.unit.IntSize>(dampingRatio = ExpressiveDamping, stiffness = ExpressiveStiffnessMedium)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val outerHaptics = LocalVibrationManager.current
    val pageCount = 10
    val pagerState = rememberPagerState(pageCount = { pageCount })
    var showSkipDialog by remember { mutableStateOf(false) }
    var showIconRestartDialog by remember { mutableStateOf(false) }
    var isFinishing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val reducedMotion = com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled()

    // The footer button already vibrates on press; vibrating here too made
    // every Continue tap buzz twice (three times in Liquid Glass mode).
    val pagerSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )
    val goNext: () -> Unit = {
        scope.launch {
            if (pagerState.isScrollInProgress) return@launch
            val target = (pagerState.currentPage + 1).coerceAtMost(pageCount - 1)
            if (target == pagerState.currentPage) return@launch
            if (reducedMotion) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target, animationSpec = pagerSpring)
        }
    }
    val goPrev: () -> Unit = {
        scope.launch {
            if (pagerState.isScrollInProgress) return@launch
            val target = (pagerState.currentPage - 1).coerceAtLeast(0)
            if (target == pagerState.currentPage) return@launch
            if (reducedMotion) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target, animationSpec = pagerSpring)
        }
    }

    BackHandler(enabled = pagerState.currentPage > 0 && !isFinishing) {
        outerHaptics?.vibrateClick()
        goPrev()
    }

    val isDark = when (uiState.themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    // Live personalization score — a small, honest signal of how "set up" the
    // experience will feel, without gating anything. Purely informative.
    // Counts explicit choices only (name, AI key, deep access). Language and
    // news were dropped from the count: both carry defaults, so counting
    // them started every user at 40% before they touched anything.
    val setupScore = remember(uiState) {
        var total = 0
        var done = 0
        total++; if (uiState.name.isNotBlank()) done++
        total++; if (uiState.groqApiKey.isNotBlank()) done++
        total++; if (uiState.shizukuAuthorized) done++
        done.toFloat() / total
    }

    val onboardingFontFamily = remember(uiState.appFontId) {
        viewModel.resolveFontFamily(uiState.appFontId)
    }

    ToolzTheme(
        darkTheme = isDark,
        dynamicColor = uiState.dynamicColor,
        backgroundGradientEnabled = uiState.backgroundGradient,
        performanceMode = uiState.performanceMode || reducedMotion,
        hapticEnabled = uiState.hapticFeedback,
        vibrationManager = outerHaptics,
        liquidGlassModeEnabled = uiState.liquidGlassEnabled,
        adaptiveTextFonts = uiState.adaptiveTextFonts,
        appFontFamily = onboardingFontFamily,
    ) {
        val bgSource = com.frerox.toolz.ui.liquidglass.engine.rememberBackgroundGlassSource()
        LiquidGlassSceneRoot(
            enabled = uiState.liquidGlassEnabled,
            backgroundSource = if (uiState.liquidGlassEnabled && !uiState.performanceMode) bgSource else null,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Dedicated background layer so Liquid Glass surfaces refract cleanly without recursion
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .recordGlassBackground(
                            source = bgSource,
                            enabled = uiState.liquidGlassEnabled && !uiState.performanceMode,
                            invalidateKey = Triple(isDark, uiState.dynamicColor, uiState.backgroundGradient),
                        )
                        .background(MaterialTheme.colorScheme.background)
                        .toolzBackground()
                )

                Column(modifier = Modifier.fillMaxSize()) {

                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OnboardingBackButton(
                            visible = pagerState.currentPage > 0,
                            onClick = goPrev,
                        )

                        // Step progress: compact morphing pills (~132dp wide
                        // for 10 steps), active dot stretches into a pill.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(pageCount) { index ->
                                val isActive = index == pagerState.currentPage
                                val isPast = index < pagerState.currentPage
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isActive) 24.dp else 8.dp,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    label = "dot_width"
                                )
                                val targetColor = when {
                                    isActive -> MaterialTheme.colorScheme.primary
                                    isPast -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                }
                                val color by androidx.compose.animation.animateColorAsState(
                                    targetValue = targetColor,
                                    animationSpec = tween(200),
                                    label = "dot_color"
                                )
                                Box(
                                    modifier = Modifier
                                        .width(dotWidth)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                            }
                        }

                        SetupScoreBadge(
                            progress = setupScore,
                            onClick = { showSkipDialog = true }
                        )
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f),
                        beyondViewportPageCount = 1,
                        userScrollEnabled = false
                    ) { targetPage ->
                        // Entrances wait for their page to become current, so
                        // the pre-composed neighbour does not play unseen.
                        val isActivePage = pagerState.currentPage == targetPage
                        when (targetPage) {
                            0 -> WelcomeStep(onNext = goNext, started = isActivePage)
                            1 -> UpdateStep(
                                state = uiState.updateState,
                                onCheck = viewModel::checkForUpdates,
                                onNext = goNext,
                                started = isActivePage
                            )
                            2 -> PersonaStep(
                                name = uiState.name,
                                themeMode = uiState.themeMode,
                                dynamicColor = uiState.dynamicColor,
                                gradient = uiState.backgroundGradient,
                                liquidGlassEnabled = uiState.liquidGlassEnabled,
                                adaptiveTextFonts = uiState.adaptiveTextFonts,
                                onNameChange = viewModel::updateName,
                                onThemeChange = viewModel::updateTheme,
                                onDynamicColorChange = viewModel::updateDynamicColor,
                                onGradientChange = viewModel::updateGradient,
                                onLiquidGlassChange = viewModel::updateLiquidGlass,
                                onAdaptiveTextFontsChange = viewModel::updateAdaptiveTextFonts,
                                onNext = goNext,
                                started = isActivePage
                            )
                            3 -> SystemStep(
                                specs = uiState.deviceSpecs,
                                performanceMode = uiState.performanceMode,
                                onPerformanceModeChange = viewModel::updatePerformanceMode,
                                onNext = goNext,
                                started = isActivePage
                            )
                            4 -> IntelligenceStep(
                                apiKey = uiState.groqApiKey,
                                onApiKeyChange = viewModel::updateGroqKey,
                                onNext = goNext,
                                started = isActivePage
                            )
                            5 -> AccessStep(
                                vaultEnabled = uiState.vaultEnabled,
                                shizukuAuthorized = uiState.shizukuAuthorized,
                                onVaultChange = viewModel::updateVault,
                                refreshShizuku = viewModel::refreshShizukuStatus,
                                onNext = goNext,
                                started = isActivePage
                            )
                            6 -> PreferencesStep(
                                state = uiState,
                                onOfflineModeChange = viewModel::updateOfflineMode,
                                onAutoOfflineChange = viewModel::updateAutoOffline,
                                onOfflinePopupChange = viewModel::updateOfflinePopup,
                                onAiSearchChatChange = viewModel::updateAiSearchChat,
                                onClipboardAiChange = viewModel::updateClipboardAi,
                                onAiClipboardMonitoringChange = viewModel::updateAiClipboardMonitoring,
                                onPdfAiToolsChange = viewModel::updatePdfAiTools,
                                onNotepadAiToolsChange = viewModel::updateNotepadAiTools,
                                onMusicAiChange = viewModel::updateMusicAi,
                                onNotificationsChange = viewModel::updateNotifications,
                                onWhisperNotificationsChange = viewModel::updateWhisperNotifications,
                                onBackgroundNotificationsChange = viewModel::updateBackgroundNotifications,
                                onHapticChange = viewModel::updateHapticFeedback,
                                onToolzPillChange = viewModel::updateShowToolzPill,
                                onNewsChange = viewModel::updateNewsEnabled,
                                onNewsNotificationsChange = viewModel::updateNewsNotifications,
                                onNext = goNext,
                                started = isActivePage
                            )
                            7 -> StyleStep(
                                state = uiState,
                                onIconPresetChange = viewModel::updateIconPreset,
                                onIconShapeChange = viewModel::updateIconShape,
                                onIconAdaptChange = viewModel::updateIconAdaptTheme,
                                onFontChange = viewModel::updateAppFont,
                                resolveFontFamily = viewModel::resolveFontFamily,
                                onSkinApply = viewModel::applySkinPreset,
                                onNext = goNext,
                                started = isActivePage
                            )
                            8 -> LanguageStep(
                                selected = uiState.appLanguage,
                                onLanguageChange = viewModel::updateAppLanguage,
                                onNext = goNext,
                                started = isActivePage
                            )
                            9 -> ReadyStep(
                                state = uiState,
                                started = isActivePage,
                                onComplete = {
                                    outerHaptics?.vibrateSuccess()
                                    val iconChanged = uiState.iconPresetId != IconCatalog.DEFAULT_ID ||
                                        IconShape.parse(uiState.iconShape) != IconShape.OCTAGON ||
                                        uiState.liquidGlassEnabled
                                    if (iconChanged) {
                                        showIconRestartDialog = true
                                    } else {
                                        isFinishing = true
                                        viewModel.finishOnboarding()
                                    }
                                }
                            )
                        }
                    }
                }

                // Smooth finish transition overlay
                AnimatedVisibility(
                    visible = isFinishing,
                    enter = fadeIn(tween(360)),
                    exit = fadeOut(tween(360)),
                    modifier = Modifier.fillMaxSize().zIndex(100f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .toolzBackground(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ExpressiveContainedLoadingIndicator(
                                modifier = Modifier.size(132.dp, 76.dp),
                                color = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            Spacer(Modifier.height(28.dp))
                            Text(
                                stringResource(R.string.st_OnboardingScreen_a1b2),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.st_OnboardingScreen_c3d4),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSkipDialog) {
        SkipConfirmationDialogExpressive(
            setupScore = setupScore,
            onConfirm = {
                showSkipDialog = false
                viewModel.skipOnboarding()
            },
            onDismiss = { showSkipDialog = false }
        )
    }

    if (showIconRestartDialog) {
        IconChangeRestartDialog(
            title = stringResource(R.string.st_Onboarding_IconDialog_Title),
            message = stringResource(R.string.st_Onboarding_IconDialog_Message),
            confirmLabel = stringResource(R.string.st_Onboarding_IconDialog_Confirm),
            cancelLabel = stringResource(R.string.st_Onboarding_IconDialog_Undo),
            onConfirmRestart = {
                showIconRestartDialog = false
                isFinishing = true
                viewModel.finishOnboarding {
                    restartToolzApp(context)
                }
            },
            onCancelUndo = {
                showIconRestartDialog = false
                viewModel.updateIconPreset(IconCatalog.DEFAULT_ID)
                viewModel.updateIconShape("OCTAGON")
                Toast.makeText(context, context.getString(R.string.st_Onboarding_IconUndone), Toast.LENGTH_SHORT).show()
                isFinishing = true
                viewModel.finishOnboarding()
            },
        )
    }
}

// ── Setup score badge (new) ────────────────────────────────────────────────
// A quiet ring that fills in as the person completes optional steps (name,
// AI key, notifications, deep access). Replaces the old plain "skip" icon
// with something that actually communicates value.

// Fixed 48dp slot: the button fades/scales inside it instead of the header
// gaining or losing a child (and jumping) mid-animation.
@Composable
private fun OnboardingBackButton(visible: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = visible,
            enter = scaleIn(
                initialScale = 0.7f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(tween(160)),
            exit = scaleOut(
                targetScale = 0.7f,
                animationSpec = tween(160),
            ) + fadeOut(tween(160))
        ) {
            ExpressiveIconButton(onClick = onClick) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.st_OnboardingScreen_4f2d))
            }
        }
    }
}

@Composable
private fun SetupScoreBadge(progress: Float, onClick: () -> Unit) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        // Bouncy spring overshot past 100% (arc >360°, label reading 104).
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "setup_score"
    )
    val trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    val progressColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center
    ) {
        ExpressiveSurface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(modifier = Modifier.size(36.dp)) {
                    val stroke = 3.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress.coerceIn(0f, 1f),
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    "${(animatedProgress.coerceIn(0f, 1f) * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

// ── Step 0: Welcome ──────────────────────────────────────────────────────────

@Composable
fun WelcomeStep(onNext: () -> Unit, started: Boolean = true) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CenteredScrollContent(modifier = Modifier.weight(1f)) {
        OnboardingEntrance(started = started, index = 0) {
            CurrentToolzMark(
                modifier = Modifier
                    .size(108.dp)
                    .clip(ExtraLargeExpressiveShape)
            )
        }

        Spacer(Modifier.height(24.dp))

        OnboardingEntrance(started = started, index = 1) {
            Text(
                stringResource(R.string.st_OnboardingScreen_e5f6),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(8.dp))

        OnboardingEntrance(started = started, index = 2) {
            Text(
                stringResource(R.string.st_Onboarding_Welcome_Subtitle),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(32.dp))

        OnboardingEntrance(started = started, index = 3) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    WelcomePillarRow(
                        icon = Icons.Rounded.Hub,
                        title = stringResource(R.string.st_Onboarding_Welcome_Pillar1_Title),
                        desc = stringResource(R.string.st_Onboarding_Welcome_Pillar1_Desc)
                    )
                    WelcomePillarRow(
                        icon = Icons.Rounded.Shield,
                        title = stringResource(R.string.st_Onboarding_Welcome_Pillar2_Title),
                        desc = stringResource(R.string.st_Onboarding_Welcome_Pillar2_Desc)
                    )
                    WelcomePillarRow(
                        icon = Icons.Rounded.Layers,
                        title = stringResource(R.string.st_Onboarding_Welcome_Pillar3_Title),
                        desc = stringResource(R.string.st_Onboarding_Welcome_Pillar3_Desc)
                    )
                }
            }
        }

        }
        Spacer(Modifier.height(20.dp))
        OnboardingFooterButton(
            label = stringResource(R.string.st_Onboarding_Welcome_Setup),
            onClick = onNext,
            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
        )
    }
}

@Composable
private fun WelcomePillarRow(
    icon: ImageVector,
    title: String,
    desc: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ExpressiveSurface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── Step 1: Update ───────────────────────────────────────────────────────────

@Composable
fun UpdateStep(
    state: UpdateCheckResult?,
    onCheck: () -> Unit,
    onNext: () -> Unit,
    started: Boolean = true
) {
    LaunchedEffect(Unit) {
        if (state == null) onCheck()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CenteredScrollContent(modifier = Modifier.weight(1f)) {
        OnboardingEntrance(started = started, index = 0) {
            Text(
                stringResource(R.string.st_OnboardingScreen_m3n4),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(40.dp))

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (fadeIn(tween(450)) + scaleIn(initialScale = 0.85f, animationSpec = tween(450)))
                        .togetherWith(fadeOut(tween(300)))
                },
                label = "update_anim"
            ) { updateState ->
                when (updateState) {
                    null -> {
                        ExpressiveContainedLoadingIndicator(
                            modifier = Modifier.size(180.dp),
                            color = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                        )
                    }
                    is UpdateCheckResult.NewUpdate -> {
                        ExpressiveSurface(
                            shape = SquircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.size(140.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(60.dp))
                            }
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        ExpressiveSurface(
                            shape = SquircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.size(140.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(60.dp))
                            }
                        }
                    }
                    else -> {
                        ExpressiveSurface(
                            shape = SquircleShape,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            modifier = Modifier.size(140.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(60.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(40.dp))

        OnboardingEntrance(started = started, index = 1) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (fadeIn(tween(450)) + scaleIn(initialScale = 0.92f, animationSpec = tween(450)))
                        .togetherWith(fadeOut(tween(300)))
                },
                label = "text"
            ) { updateState ->
                val title = when (updateState) {
                    null -> stringResource(R.string.st_OnboardingScreen_o5p6)
                    is UpdateCheckResult.NewUpdate -> stringResource(R.string.st_OnboardingScreen_q7r8)
                    is UpdateCheckResult.UpToDate -> stringResource(R.string.st_OnboardingScreen_s9t0)
                    else -> stringResource(R.string.st_OnboardingScreen_u1v2)
                }
                val desc = when (updateState) {
                    null -> stringResource(R.string.st_OnboardingScreen_w3x4)
                    is UpdateCheckResult.NewUpdate -> stringResource(
                        R.string.st_Update_OnboardingAvailable,
                        updateState.version,
                    )
                    is UpdateCheckResult.UpToDate -> stringResource(R.string.st_OnboardingScreen_y5z6)
                    else -> stringResource(R.string.st_OnboardingScreen_a7b8)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        desc,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        }

        }
        Spacer(Modifier.height(20.dp))
        val isUpdateError = state is UpdateCheckResult.Error
        OnboardingFooterButton(
            label = stringResource(
                when (state) {
                    is UpdateCheckResult.NewUpdate -> R.string.st_Update_OnboardingUpdate
                    is UpdateCheckResult.Error -> R.string.st_OnboardingScreen_try_again
                    else -> R.string.st_Update_OnboardingContinue
                },
            ),
            onClick = { if (isUpdateError) onCheck() else onNext() },
            enabled = state != null,
        )
    }
}

// ── Step 2: Persona ──────────────────────────────────────────────────────────

@Composable
fun PersonaStep(
    name: String,
    themeMode: String,
    dynamicColor: Boolean,
    gradient: Boolean,
    liquidGlassEnabled: Boolean,
    adaptiveTextFonts: Boolean,
    onNameChange: (String) -> Unit,
    onThemeChange: (String) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onGradientChange: (Boolean) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onAdaptiveTextFontsChange: (Boolean) -> Unit,
    onNext: () -> Unit,
    started: Boolean = true
) {
    val themeOptions = listOf("LIGHT", "SYSTEM", "DARK")
    val themeLabels = listOf(
        stringResource(R.string.st_Onboarding_Theme_Light),
        stringResource(R.string.st_Onboarding_Theme_Auto),
        stringResource(R.string.st_Onboarding_Theme_Dark)
    )
    val surfaceLabels = listOf(
        stringResource(R.string.st_Onboarding_Surface_M3),
        stringResource(R.string.st_Onboarding_Surface_LiquidGlass)
    )
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(
                eyebrow = stringResource(R.string.st_Onboarding_Step2_Eyebrow),
                title = stringResource(R.string.st_Onboarding_Persona_Title)
            )
        }

        Spacer(Modifier.height(24.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .fadingEdges(top = 12.dp, bottom = 32.dp),
        ) {
        OnboardingEntrance(started = started, index = 1) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(24.dp)) {
                    CardEyebrow(stringResource(R.string.st_Onboarding_Persona_NameEyebrow))
                    Spacer(Modifier.height(12.dp))
                    ExpressiveOutlinedTextField(
                        value = name,
                        onValueChange = onNameChange,
                        placeholder = { Text(stringResource(R.string.st_Onboarding_Persona_NamePlaceholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = SquircleShape,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onNext() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )

                    Spacer(Modifier.height(24.dp))

                    CardEyebrow(stringResource(R.string.st_Onboarding_Persona_AppearanceEyebrow))
                    Spacer(Modifier.height(12.dp))
                    ToolzConnectedButtonGroup(
                        selectedIndex = themeOptions.indexOf(themeMode).coerceAtLeast(0),
                        options = themeLabels,
                        onOptionSelected = { onThemeChange(themeOptions[it]) },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    )

                    Spacer(Modifier.height(20.dp))

                    CardEyebrow(stringResource(R.string.st_Onboarding_Persona_SurfaceEyebrow))
                    Spacer(Modifier.height(10.dp))
                    ToolzConnectedButtonGroup(
                        selectedIndex = if (liquidGlassEnabled) 1 else 0,
                        options = surfaceLabels,
                        onOptionSelected = { onLiquidGlassChange(it == 1) },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    )

                    Spacer(Modifier.height(18.dp))

                    OnboardingToggleExpressive(
                        title = stringResource(R.string.st_Onboarding_Persona_DynamicTitle),
                        desc = stringResource(R.string.st_Onboarding_Persona_DynamicDesc),
                        icon = Icons.Rounded.Palette,
                        checked = dynamicColor,
                        onCheckedChange = onDynamicColorChange
                    )
                    AnimatedVisibility(visible = !liquidGlassEnabled) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            OnboardingToggleExpressive(
                                title = stringResource(R.string.st_Onboarding_Persona_GradientTitle),
                                desc = stringResource(R.string.st_Onboarding_Persona_GradientDesc),
                                icon = Icons.Rounded.Gradient,
                                checked = gradient,
                                onCheckedChange = onGradientChange
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OnboardingToggleExpressive(
                        title = stringResource(R.string.st_Settings_AdaptiveTextFonts),
                        desc = stringResource(R.string.st_Settings_AdaptiveTextFonts_Desc),
                        icon = Icons.Rounded.TextFields,
                        checked = adaptiveTextFonts,
                        onCheckedChange = onAdaptiveTextFontsChange
                    )
                }
            }
        }

        }
        Spacer(Modifier.height(16.dp))
        OnboardingFooterButton(
            label = stringResource(R.string.st_Onboarding_Continue),
            onClick = onNext,
            enabled = name.isNotBlank(),
        )
        if (name.isBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.st_Onboarding_Persona_AddNameHint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ── Step 3: System ───────────────────────────────────────────────────────────

@Composable
fun SystemStep(
    specs: com.frerox.toolz.util.DeviceSpecHelper.DeviceSpecs?,
    performanceMode: Boolean,
    onPerformanceModeChange: (Boolean) -> Unit,
    onNext: () -> Unit,
    started: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(
                eyebrow = stringResource(R.string.st_Onboarding_Step3_Eyebrow),
                title = stringResource(R.string.st_Onboarding_System_Title)
            )
        }

        Spacer(Modifier.height(28.dp))

        CenteredScrollContent(modifier = Modifier.weight(1f)) {
        OnboardingEntrance(started = started, index = 1) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExpressiveSurface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.st_Onboarding_System_HardwareTitle), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(24.dp))

                    InfoSpecRow(
                        stringResource(R.string.st_Onboarding_System_Memory),
                        specs?.let { "${String.format("%.1f", it.totalRamGb)} GB" }
                            ?: stringResource(R.string.st_Onboarding_System_Unknown),
                    )
                    Spacer(Modifier.height(10.dp))
                    InfoSpecRow(
                        stringResource(R.string.st_Onboarding_System_AndroidVersion),
                        specs?.androidVersion?.toString() ?: stringResource(R.string.st_Onboarding_System_Unknown)
                    )

                    Spacer(Modifier.height(20.dp))

                    if (specs != null) {
                        val ramFraction = (specs.totalRamGb / 16.0).toFloat().coerceIn(0f, 1f)
                        ToolzWavyLinearProgressIndicator(
                            progress = { ramFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                    }

                    Spacer(Modifier.height(28.dp))

                    OnboardingToggleExpressive(
                        title = stringResource(R.string.st_Onboarding_System_PerformanceTitle),
                        desc = stringResource(R.string.st_Onboarding_System_PerformanceDesc),
                        icon = Icons.Rounded.Speed,
                        checked = performanceMode,
                        onCheckedChange = onPerformanceModeChange
                    )

                    AnimatedVisibility(
                        visible = specs?.recommendPerformanceMode == true && !performanceMode,
                        enter = expandVertically(
                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                        ) + fadeIn(),
                        exit = shrinkVertically(
                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                        ) + fadeOut()
                    ) {
                        Column {
                            Spacer(Modifier.height(14.dp))
                            ExpressiveSurface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                shape = MediumExpressiveShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        stringResource(R.string.st_Onboarding_System_PerformanceHint),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        }
        Spacer(Modifier.height(20.dp))
        OnboardingFooterButton(
            label = stringResource(R.string.st_Onboarding_Continue),
            onClick = onNext,
        )
    }
}

// ── Step 4: Intelligence ─────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntelligenceStep(apiKey: String, onApiKeyChange: (String) -> Unit, onNext: () -> Unit, started: Boolean = true) {
    var showGuide by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(
                eyebrow = stringResource(R.string.st_Onboarding_Step4_Eyebrow),
                title = stringResource(R.string.st_Onboarding_Intelligence_Title)
            )
        }

        Spacer(Modifier.height(28.dp))

        CenteredScrollContent(modifier = Modifier.weight(1f)) {
        OnboardingEntrance(started = started, index = 1) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(24.dp)) {
                    CardEyebrow(stringResource(R.string.st_Onboarding_Intelligence_KeyEyebrow))
                    Spacer(Modifier.height(12.dp))

                    ExpressiveOutlinedTextField(
                        value = apiKey,
                        onValueChange = onApiKeyChange,
                        placeholder = { Text(stringResource(R.string.st_Onboarding_Intelligence_KeyPlaceholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = SquircleShape,
                        singleLine = true,
                        trailingIcon = {
                            ExpressiveIconButton(onClick = { showGuide = true }) {
                                Icon(Icons.AutoMirrored.Rounded.HelpOutline, null)
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )

                    Spacer(Modifier.height(20.dp))

                    ToolzOutlinedExpressiveButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys"))
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = MediumExpressiveShape
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.st_Onboarding_Intelligence_GetKey), fontWeight = FontWeight.SemiBold)
                    }

                    Spacer(Modifier.height(20.dp))

                    ExpressiveSurface(
                        onClick = { showGuide = true },
                        shape = MediumExpressiveShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.st_Onboarding_Intelligence_WhyTitle), fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.st_Onboarding_Intelligence_WhyBody),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        }
        Spacer(Modifier.height(20.dp))
        OnboardingFooterButton(
            label = stringResource(
                if (apiKey.isBlank()) R.string.st_Onboarding_SkipForNow
                else R.string.st_Onboarding_Continue
            ),
            onClick = onNext,
        )
    }

    if (showGuide) {
        ExpressiveModalBottomSheet(
            onDismissRequest = { showGuide = false },
            sheetState = sheetState,
            shape = ExtraLargeExpressiveShape
        ) {
            val sheetScroll = rememberScrollState()
            Column(
                Modifier
                    .padding(28.dp)
                    .navigationBarsPadding()
                    .verticalScroll(sheetScroll)
                    .fadingEdges(top = 12.dp, bottom = 32.dp)
            ) {
                Text(stringResource(R.string.st_Onboarding_Intelligence_GuideTitle), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(20.dp))
                val steps = AiSettingsHelper.tutorials["Groq"] ?: emptyList()
                steps.forEachIndexed { i, step ->
                    Row(Modifier.padding(vertical = 8.dp)) {
                        ExpressiveSurface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("${i + 1}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(step, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(28.dp))
                ToolzExpressiveButton(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion { showGuide = false }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = BouncyShape
                ) {
                    Text(stringResource(R.string.st_Onboarding_GotIt))
                }
            }
        }
    }
}

// ── Step 5: Access ───────────────────────────────────────────────────────────

@Composable
fun AccessStep(
    vaultEnabled: Boolean,
    shizukuAuthorized: Boolean,
    onVaultChange: (Boolean) -> Unit,
    refreshShizuku: () -> Unit,
    onNext: () -> Unit,
    started: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permVersion by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    var showAdvancedSpecials by remember { mutableStateOf(false) }
    var showShizukuSetup by remember { mutableStateOf(false) }
    // Set after a denial with no rationale left: the system dialog will not
    // show again, so the row falls back to opening app settings.
    var notifBlocked by remember { mutableStateOf(false) }
    val shizukuFlowAuthorized by com.frerox.toolz.util.shizuku.ShizukuHelper.authorizedState
        .collectAsStateWithLifecycle()

    fun findActivity(): android.app.Activity? {
        var ctx: android.content.Context? = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) return ctx
            ctx = ctx.baseContext
        }
        return ctx as? android.app.Activity
    }

    val singleGroupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permVersion++
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val grantedNow = androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val activity = findActivity()
            notifBlocked = !grantedNow && activity != null &&
                !activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permVersion++
                refreshShizuku()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun isGranted(perm: String): Boolean {
        return try {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, perm
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) { false }
    }

    val notifGranted = remember(permVersion) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) isGranted(Manifest.permission.POST_NOTIFICATIONS)
        else true
    }
    val cameraMicPerms = remember { arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO) }
    val cameraMicGranted = remember(permVersion) { cameraMicPerms.all { isGranted(it) } }

    val mediaPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
            )
        } else {
            @Suppress("DEPRECATION")
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            )
        }
    }
    val mediaGranted = remember(permVersion) { mediaPerms.all { isGranted(it) } }

    val locationPerms = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.toTypedArray()
    }
    // The location bundle mixes location with sensors nearby devices need
    // (step counter, Bluetooth scan, Wi-Fi). Any one granted counts: requiring
    // all of them left this row permanently unchecked after a partial grant.
    val locationGranted = remember(permVersion) { locationPerms.any { isGranted(it) } }

    val overlayGranted = remember(permVersion) { canDrawOverlays(context) }
    val exactAlarmGranted = remember(permVersion) { canScheduleExactAlarms(context) }
    val usageStatsGranted = remember(permVersion) { hasUsageStatsPermission(context) }
    val notificationListenerGranted = remember(permVersion) { hasNotificationListenerPermission(context) }
    val accessibilityGranted = remember(permVersion) { isAccessibilityServiceEnabled(context) }
    val allFilesGranted = remember(permVersion) { hasAllFilesAccess(context) }
    val installPackagesGranted = remember(permVersion) { canRequestPackageInstalls(context) }
    val writeSettingsGranted = remember(permVersion) { canWriteSystemSettings(context) }

    val coreGrantedCount = listOf(notifGranted, cameraMicGranted, mediaGranted, locationGranted).count { it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(
                eyebrow = stringResource(R.string.st_Onboarding_Step5_Eyebrow),
                title = stringResource(R.string.st_Onboarding_Access_Title)
            )
        }

        Spacer(Modifier.height(8.dp))

        OnboardingEntrance(started = started, index = 1) {
            Text(
                stringResource(R.string.st_Onboarding_Access_Body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().fadingEdges(top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            item {
                ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CardEyebrow(stringResource(R.string.st_Onboarding_Access_CoreEyebrow))
                        Spacer(Modifier.height(4.dp))
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            AccessRow(
                                title = stringResource(R.string.st_Onboarding_Access_Notifications_Title),
                                desc = stringResource(R.string.st_Onboarding_Access_Notifications_Desc),
                                icon = Icons.Rounded.NotificationsActive,
                                granted = notifGranted,
                                actionLabel = stringResource(
                                    if (notifBlocked) R.string.st_Whisper_DailyUp_OpenSettings
                                    else R.string.st_PurgeShot_Permissions_Grant
                                ),
                                onClick = {
                                    if (notifBlocked) {
                                        openAppNotificationSettings(context)
                                    } else {
                                        singleGroupLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                                    }
                                },
                            )
                        }
                        AccessRow(
                            title = stringResource(R.string.st_Onboarding_Access_Camera_Title),
                            desc = stringResource(R.string.st_Onboarding_Access_Camera_Desc),
                            icon = Icons.Rounded.Mic,
                            granted = cameraMicGranted,
                            onClick = {
                                val missing = cameraMicPerms.filter { !isGranted(it) }.toTypedArray()
                                if (missing.isNotEmpty()) singleGroupLauncher.launch(missing)
                            },
                        )
                        AccessRow(
                            title = stringResource(R.string.st_Onboarding_Access_Media_Title),
                            desc = stringResource(R.string.st_Onboarding_Access_Media_Desc),
                            icon = Icons.Rounded.Storage,
                            granted = mediaGranted,
                            onClick = {
                                val missing = mediaPerms.filter { !isGranted(it) }.toTypedArray()
                                if (missing.isNotEmpty()) singleGroupLauncher.launch(missing)
                            },
                        )
                        AccessRow(
                            title = stringResource(R.string.st_Onboarding_Access_Location_Title),
                            desc = stringResource(R.string.st_Onboarding_Access_Location_Desc),
                            icon = Icons.Rounded.LocationOn,
                            granted = locationGranted,
                            onClick = {
                                val missing = locationPerms.filter { !isGranted(it) }.toTypedArray()
                                if (missing.isNotEmpty()) singleGroupLauncher.launch(missing)
                            },
                        )
                    }
                }
            }

            item {
                ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CardEyebrow(stringResource(R.string.st_Onboarding_Access_SystemEyebrow))
                            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showAdvancedSpecials = !showAdvancedSpecials }) {
                                Text(stringResource(
                                    if (showAdvancedSpecials) R.string.st_Onboarding_Access_Hide
                                    else R.string.st_Onboarding_Access_ShowAll
                                ))
                            }
                        }
                        AccessRow(
                            title = stringResource(R.string.st_Onboarding_Access_Overlay_Title),
                            desc = stringResource(R.string.st_Onboarding_Access_Overlay_Desc),
                            icon = Icons.Rounded.Layers,
                            granted = overlayGranted,
                            onClick = { openOverlaySettings(context) },
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            AccessRow(
                                title = stringResource(R.string.st_Onboarding_Access_Alarms_Title),
                                desc = stringResource(R.string.st_Onboarding_Access_Alarms_Desc),
                                icon = Icons.Rounded.Alarm,
                                granted = exactAlarmGranted,
                                onClick = { openExactAlarmSettings(context) },
                            )
                        }
                        // The vault toggle only works once the listener
                        // permission exists, so the permission stays visible
                        // here: grant first, then the switch takes over.
                        AccessRow(
                            title = stringResource(R.string.st_Onboarding_Vault_Title),
                            desc = stringResource(R.string.st_Onboarding_Access_Vault_Desc),
                            icon = Icons.Rounded.Security,
                            granted = notificationListenerGranted,
                            trailing = if (notificationListenerGranted) {
                                { ExpressiveSwitch(vaultEnabled, onVaultChange) }
                            } else null,
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            },
                        )
                        AccessRow(
                            title = stringResource(R.string.st_Onboarding_Access_Shizuku_Title),
                            desc = stringResource(R.string.st_Onboarding_Access_Shizuku_Desc),
                            icon = Icons.Rounded.Shield,
                            granted = shizukuAuthorized || shizukuFlowAuthorized,
                            actionLabel = stringResource(
                                if (com.frerox.toolz.util.shizuku.ShizukuHelper.isAvailable())
                                    R.string.st_PurgeShot_Permissions_Authorize
                                else
                                    R.string.st_PurgeShot_Permissions_Setup
                            ),
                            onClick = {
                                if (com.frerox.toolz.util.shizuku.ShizukuHelper.isAvailable()) {
                                    com.frerox.toolz.util.shizuku.ShizukuHelper.requestAuthorization { permVersion++ }
                                } else {
                                    showShizukuSetup = true
                                }
                            },
                        )
                        AnimatedVisibility(visible = showAdvancedSpecials) {
                            Column {
                                AccessRow(stringResource(R.string.st_Onboarding_Access_Usage_Title), stringResource(R.string.st_Onboarding_Access_Usage_Desc), Icons.Rounded.Analytics, usageStatsGranted) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                }
                                AccessRow(stringResource(R.string.st_Onboarding_Access_Accessibility_Title), stringResource(R.string.st_Onboarding_Access_Accessibility_Desc), Icons.Rounded.Hub, accessibilityGranted) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    AccessRow(stringResource(R.string.st_Onboarding_Access_AllFiles_Title), stringResource(R.string.st_Onboarding_Access_AllFiles_Desc), Icons.Rounded.FolderOpen, allFilesGranted) {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                        }
                                    }
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    AccessRow(stringResource(R.string.st_Onboarding_Access_Install_Title), stringResource(R.string.st_Onboarding_Access_Install_Desc), Icons.Rounded.SystemUpdate, installPackagesGranted) {
                                        openInstallUnknownSettings(context)
                                    }
                                }
                                AccessRow(stringResource(R.string.st_Onboarding_Access_SystemSettings_Title), stringResource(R.string.st_Onboarding_Access_SystemSettings_Desc), Icons.Rounded.Settings, writeSettingsGranted) {
                                    openWriteSettings(context)
                                }
                            }
                        }
                    }
                }
            }

        }

        Spacer(Modifier.height(16.dp))

        // Notification preferences (push, background status, Whisper) live on
        // the next step only — repeating them here made the same decision
        // twice and implied the first one had not stuck.
        OnboardingFooterButton(
            label = stringResource(
                if (coreGrantedCount == 0) R.string.st_Onboarding_SkipForNow
                else R.string.st_Onboarding_Continue
            ),
            onClick = onNext,
        )
        if (coreGrantedCount == 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.st_Onboarding_Skip_BodyNone),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showShizukuSetup) {
        com.frerox.toolz.ui.components.ShizukuSetupBottomSheet(
            onDismiss = { showShizukuSetup = false }
        )
    }
}

// ── Step 6: Preferences ──────────────────────────────────────────────────────
// Curated subset of Settings grouped into AI / Notifications /
// Interface (Interaction & HUD) / News, plus Offline controls.
// Same polished design: SectionHeader + ExpressiveCard + OnboardingToggleExpressive.

@Composable
fun PreferencesStep(
    state: OnboardingViewModel.OnboardingState,
    onOfflineModeChange: (Boolean) -> Unit,
    onAutoOfflineChange: (Boolean) -> Unit,
    onOfflinePopupChange: (Boolean) -> Unit,
    onAiSearchChatChange: (Boolean) -> Unit,
    onClipboardAiChange: (Boolean) -> Unit,
    onAiClipboardMonitoringChange: (Boolean) -> Unit,
    onPdfAiToolsChange: (Boolean) -> Unit,
    onNotepadAiToolsChange: (Boolean) -> Unit,
    onMusicAiChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onWhisperNotificationsChange: (Boolean) -> Unit,
    onBackgroundNotificationsChange: (Boolean) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onToolzPillChange: (Boolean) -> Unit,
    onNewsChange: (Boolean) -> Unit,
    onNewsNotificationsChange: (Boolean) -> Unit,
    onNext: () -> Unit,
    started: Boolean = true
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(
                eyebrow = stringResource(R.string.st_Onboarding_Step6_Eyebrow),
                title = stringResource(R.string.st_Onboarding_Preferences_Title)
            )
        }
        Spacer(Modifier.height(12.dp))
        OnboardingEntrance(started = started, index = 1) {
            Text(
                stringResource(R.string.st_Onboarding_Preferences_Body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .fadingEdges(top = 12.dp, bottom = 32.dp),
        ) {
        OnboardingEntrance(started = started, index = 2) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardEyebrow(stringResource(R.string.st_Onboarding_Preferences_OfflineEyebrow))
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_OfflineMode_Title), stringResource(R.string.st_Onboarding_OfflineMode_Desc), Icons.Rounded.CloudOff, state.offlineMode, onOfflineModeChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_AutoOffline_Title), stringResource(R.string.st_Onboarding_AutoOffline_Desc), Icons.Rounded.Sync, state.autoOffline, onAutoOfflineChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_OfflinePopup_Title), stringResource(R.string.st_Onboarding_OfflinePopup_Desc), Icons.Rounded.Notifications, state.offlinePopup, onOfflinePopupChange)
                    Spacer(Modifier.height(8.dp))
                    CardEyebrow(stringResource(R.string.st_Onboarding_Preferences_AiEyebrow))
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_AiSearchChat_Title), stringResource(R.string.st_Onboarding_AiSearchChat_Desc), Icons.Rounded.AutoAwesome, state.aiSearchChat, onAiSearchChatChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_ClipboardAi_Title), stringResource(R.string.st_Onboarding_ClipboardAi_Desc), Icons.Rounded.ContentPaste, state.clipboardAi, onClipboardAiChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_ClipboardMonitoring_Title), stringResource(R.string.st_Onboarding_ClipboardMonitoring_Desc), Icons.Rounded.AutoAwesome, state.aiClipboardMonitoring, onAiClipboardMonitoringChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_PdfAi_Title), stringResource(R.string.st_Onboarding_PdfAi_Desc), Icons.Rounded.DocumentScanner, state.pdfAiTools, onPdfAiToolsChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_NotepadAi_Title), stringResource(R.string.st_Onboarding_NotepadAi_Desc), Icons.Rounded.EditNote, state.notepadAiTools, onNotepadAiToolsChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_MusicAi_Title), stringResource(R.string.st_Onboarding_MusicAi_Desc), Icons.Rounded.MusicNote, state.musicAi, onMusicAiChange)
                    Spacer(Modifier.height(8.dp))
                    CardEyebrow(stringResource(R.string.st_Onboarding_Preferences_NotificationsEyebrow))
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_PushNotifications_Title), stringResource(R.string.st_Onboarding_PushNotifications_Desc), Icons.Rounded.NotificationsActive, state.notificationsEnabled, onNotificationsChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_WhisperMessages_Title), stringResource(R.string.st_Onboarding_WhisperMessages_PrefsDesc), Icons.Rounded.NotificationsActive, state.whisperNotificationsEnabled, onWhisperNotificationsChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_BackgroundStatus_Title), stringResource(R.string.st_Onboarding_BackgroundStatus_Desc), Icons.Rounded.NotificationsOff, state.backgroundNotificationsEnabled, onBackgroundNotificationsChange)
                    Spacer(Modifier.height(8.dp))
                    CardEyebrow(stringResource(R.string.st_Onboarding_Preferences_InterfaceEyebrow))
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_Haptic_Title), stringResource(R.string.st_Onboarding_Haptic_Desc), Icons.Rounded.Vibration, state.hapticFeedback, onHapticChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_FloatingPill_Title), stringResource(R.string.st_Onboarding_FloatingPill_Desc), Icons.Rounded.Hub, state.showToolzPill, onToolzPillChange)
                    Spacer(Modifier.height(8.dp))
                    CardEyebrow(stringResource(R.string.st_Onboarding_Preferences_NewsEyebrow))
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_News_Title), stringResource(R.string.st_Onboarding_News_Desc), Icons.Rounded.Newspaper, state.newsEnabled, onNewsChange)
                    OnboardingToggleExpressive(stringResource(R.string.st_Onboarding_NewsNotifications_Title), stringResource(R.string.st_Onboarding_NewsNotifications_Desc), Icons.Rounded.Notifications, state.newsNotifications, onNewsNotificationsChange)
                }
            }
        }
        }
        Spacer(Modifier.height(16.dp))
        OnboardingFooterButton(
            label = stringResource(R.string.st_Onboarding_Continue),
            onClick = onNext,
        )
    }
}

// ── Step 7: Language ─────────────────────────────────────────────────────────
// Shows available languages so users can choose. Same polished design.

@Composable
fun LanguageStep(
    selected: String,
    onLanguageChange: (String) -> Unit,
    onNext: () -> Unit,
    started: Boolean = true
) {
    val activeLabel = stringResource(R.string.st_Settings_Language_Active)
    // The list scrolls in the space the header leaves it and Continue is
    // pinned below it. The previous layout centred a non-scrollable column
    // taller than the screen, which pushed the button off the bottom.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(
                eyebrow = stringResource(R.string.st_Onboarding_Language_Eyebrow),
                title = stringResource(R.string.st_Onboarding_Language_Title)
            )
        }
        Spacer(Modifier.height(12.dp))
        OnboardingEntrance(started = started, index = 1) {
            Text(
                stringResource(R.string.st_Onboarding_Language_Body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
        }
        Spacer(Modifier.height(20.dp))
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().fadingEdges(top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(AppLanguages.all, key = { it.code }) { language ->
                val isSelected = selected == language.code
                ExpressiveSurface(
                    onClick = {
                        // Store only: the locale is applied once onboarding finishes,
                        // so the activity is not recreated mid-flow (which reset the pager).
                        onLanguageChange(language.code)
                    },
                    shape = MediumExpressiveShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExpressiveSurface(
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    language.flag,
                                    fontSize = 20.sp,
                                    modifier = Modifier.clearAndSetSemantics {}
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            language.name,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(Icons.Rounded.CheckCircle, activeLabel,
                                tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        OnboardingFooterButton(
            label = stringResource(R.string.st_Onboarding_Continue),
            onClick = onNext,
        )
    }
}

// ── Step 8: Ready ────────────────────────────────────────────────────────────

@Composable
fun ReadyStep(state: OnboardingViewModel.OnboardingState, onComplete: () -> Unit, started: Boolean = true) {
    val themeLabel = stringResource(
        when (state.themeMode) {
            "LIGHT" -> R.string.st_Onboarding_Theme_Light
            "DARK" -> R.string.st_Onboarding_Theme_Dark
            else -> R.string.st_Onboarding_Theme_Auto
        }
    )
    val surfaceLabel = stringResource(
        if (state.liquidGlassEnabled) R.string.st_Onboarding_Surface_LiquidGlass
        else R.string.st_Onboarding_Surface_M3
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 16.dp)
            .zIndex(10f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CenteredScrollContent(modifier = Modifier.weight(1f)) {
        OnboardingEntrance(started = started, index = 0) {
            CurrentToolzMark(
                modifier = Modifier
                    .size(112.dp)
                    .clip(ExtraLargeExpressiveShape)
            )
        }

        Spacer(Modifier.height(28.dp))

        OnboardingEntrance(started = started, index = 1) {
            Text(
                stringResource(R.string.st_Onboarding_Ready_Title),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(10.dp))

        OnboardingEntrance(started = started, index = 2) {
            Text(
                stringResource(
                    R.string.st_Onboarding_Ready_Welcome,
                    state.name.ifBlank { stringResource(R.string.st_Onboarding_Ready_Friend) },
                    themeLabel,
                    surfaceLabel
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        }

        }
        Spacer(Modifier.height(20.dp))
        OnboardingFooterButton(
            label = stringResource(R.string.st_Onboarding_Ready_Launch),
            onClick = onComplete,
            trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
        )
    }
}

// ── Shared ───────────────────────────────────────────────────────────────────

// Onboarding's entrance: the shared StaggeredEntrance defaults (32px slide,
// 0.92 scale, low-bounce springs, all items at once) read busy next to the
// pager slide. Onboarding pages instead settle in with a short stagger, a
// smaller rise, and bounceless springs — quiet, sequential, done.
@Composable
internal fun OnboardingEntrance(index: Int, started: Boolean = true, content: @Composable () -> Unit) {
    StaggeredEntrance(
        index = index,
        started = started,
        spatialOffset = IntOffset(0, 20),
        delayMillis = (index * 60).toLong(),
        enter = fadeIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = 0.01f,
            ),
        ) + slideInVertically(
            initialOffsetY = { 20 },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ) + scaleIn(
            initialScale = 0.97f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ),
        exit = fadeOut(
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
        ) + scaleOut(
            targetScale = 0.98f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
        ),
        content = content,
    )
}

// Every step ends the same way: one full-width button pinned to the bottom
// of the page, clear of the navigation bar, never inside a scroll area.
@Composable
internal fun OnboardingFooterButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
) {
    ToolzExpressiveButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(60.dp),
        shape = ExtraLargeExpressiveShape,
        enabled = enabled,
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
        if (trailingIcon != null) {
            Spacer(Modifier.width(10.dp))
            Icon(trailingIcon, null, modifier = Modifier.size(20.dp))
        }
    }
}

// Vertically centred scrollable body for the short display steps. The
// min-height is the viewport height, so Arrangement.Center centres when the
// content fits and simply starts at the top (no clipping) when it does not.
// Edges fade only toward content that is actually scrollable.
@Composable
internal fun CenteredScrollContent(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier = modifier) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .fadingEdges(top = 12.dp, bottom = 32.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

@Composable
internal fun SectionHeader(eyebrow: String, title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column {
            Text(
                eyebrow.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (trailing != null) {
            ExpressiveSurface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            ) {
                Text(
                    trailing,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
internal fun CardEyebrow(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp
    )
}

@Composable
fun OnboardingToggleExpressive(
    title: String,
    desc: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (liquidGlass) 0.28f else 0.35f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (liquidGlass) 0.22f else 1f),
        animationSpec = tween(300),
        label = "toggle_container"
    )
    val rowModifier = if (liquidGlass) {
        Modifier
            .fillMaxWidth()
            .liquidGlassTile(
                shape = MediumExpressiveShape,
                tint = containerColor,
                rimColor = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f),
                shadowRadius = 2.dp,
            )
    } else {
        Modifier.fillMaxWidth()
    }

    ExpressiveSurface(
        onClick = { onCheckedChange(!checked) },
        shape = MediumExpressiveShape,
        color = if (liquidGlass) Color.Transparent else containerColor,
        border = if (!liquidGlass && checked) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null,
        modifier = rowModifier
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f))
            }
            Spacer(Modifier.width(8.dp))
            ExpressiveSwitch(checked, onCheckedChange)
        }
    }
}

@Composable
private fun AccessRow(
    title: String,
    desc: String,
    icon: ImageVector,
    granted: Boolean,
    actionLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val clickable = !granted && onClick != null
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(SmallExpressiveShape)
        .then(if (clickable) Modifier.clickable { onClick.invoke() } else Modifier)
    ExpressiveSurface(
        shape = SmallExpressiveShape,
        color = Color.Transparent,
        modifier = rowModifier
    ) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(if (granted) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            if (granted && trailing != null) {
                trailing()
            } else if (granted) {
                ExpressiveSurface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(14.dp))
                        Text(
                            stringResource(R.string.st_PurgeShot_Permissions_Granted),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            } else {
                ExpressiveSurface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(
                        actionLabel ?: stringResource(R.string.st_PurgeShot_Permissions_Grant),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoSpecRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        Text(value, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkipConfirmationDialogExpressive(
    setupScore: Float = 0f,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val dialogBody: @Composable ColumnScope.() -> Unit = {
        Column(
            Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExpressiveSurface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Insights, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.st_Onboarding_Skip_Title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                if (setupScore > 0f)
                    stringResource(R.string.st_Onboarding_Skip_BodyProgress, (setupScore * 100).toInt())
                else
                    stringResource(R.string.st_Onboarding_Skip_BodyNone),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(28.dp))
            ToolzExpressiveButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.st_Onboarding_Skip_KeepGoing), fontWeight = FontWeight.SemiBold)
            }
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onConfirm, modifier = Modifier.padding(top = 6.dp)) {
                Text(stringResource(R.string.st_Onboarding_Skip_Anyway), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
            }
        }
    }

    ExpressiveBasicAlertDialog(onDismissRequest = onDismiss) {
        if (liquidGlass) {
            LiquidGlassDialogContainer(
                backdrop = backdrop,
                shape = ExtraLargeExpressiveShape,
                content = dialogBody,
            )
        } else {
            ExpressiveSurface(
                shape = ExtraLargeExpressiveShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = { Column(content = dialogBody) },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun WelcomeStepPreview() {
    ToolzTheme(performanceMode = true) {
        WelcomeStep(onNext = {})
    }
}

@Preview(showBackground = true)
@Composable
fun UpdateStepPreview() {
    ToolzTheme(performanceMode = true) {
        UpdateStep(state = null, onCheck = {}, onNext = {})
    }
}

@Preview(showBackground = true)
@Composable
fun PersonaStepPreview() {
    ToolzTheme(performanceMode = true) {
        PersonaStep(
            name = "Explorer",
            themeMode = "SYSTEM",
            dynamicColor = true,
            gradient = true,
            liquidGlassEnabled = false,
            adaptiveTextFonts = true,
            onNameChange = {},
            onThemeChange = {},
            onDynamicColorChange = {},
            onGradientChange = {},
            onLiquidGlassChange = {},
            onAdaptiveTextFontsChange = {},
            onNext = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SystemStepPreview() {
    ToolzTheme(performanceMode = true) {
        SystemStep(
            specs = null,
            performanceMode = false,
            onPerformanceModeChange = {},
            onNext = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun IntelligenceStepPreview() {
    ToolzTheme(performanceMode = true) {
        IntelligenceStep(
            apiKey = "",
            onApiKeyChange = {},
            onNext = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun AccessStepPreview() {
    ToolzTheme(performanceMode = true) {
        AccessStep(
            vaultEnabled = true,
            shizukuAuthorized = false,
            onVaultChange = {},
            refreshShizuku = {},
            onNext = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PreferencesStepPreview() {
    ToolzTheme(performanceMode = true) {
        PreferencesStep(
            state = OnboardingViewModel.OnboardingState(name = "Explorer"),
            onOfflineModeChange = {},
            onAutoOfflineChange = {},
            onOfflinePopupChange = {},
            onAiSearchChatChange = {},
            onClipboardAiChange = {},
            onAiClipboardMonitoringChange = {},
            onPdfAiToolsChange = {},
            onNotepadAiToolsChange = {},
            onMusicAiChange = {},
            onNotificationsChange = {},
            onWhisperNotificationsChange = {},
            onBackgroundNotificationsChange = {},
            onHapticChange = {},
            onToolzPillChange = {},
            onNewsChange = {},
            onNewsNotificationsChange = {},
            onNext = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun LanguageStepPreview() {
    ToolzTheme(performanceMode = true) {
        LanguageStep(selected = "en", onLanguageChange = {}, onNext = {})
    }
}

@Preview(showBackground = true)
@Composable
fun ReadyStepPreview() {
    ToolzTheme(performanceMode = true) {
        ReadyStep(state = OnboardingViewModel.OnboardingState(name = "Explorer"), onComplete = {})
    }
}

private fun hasUsageStatsPermission(context: Context): Boolean {
    return try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps?.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps?.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }
}

private fun hasNotificationListenerPermission(context: Context): Boolean {
    return try {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        flat != null && flat.contains(context.packageName)
    } catch (e: Exception) {
        false
    }
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return try {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)?.any {
            it.resolveInfo.serviceInfo.packageName == context.packageName
        } == true
    } catch (e: Exception) {
        false
    }
}

private fun hasAllFilesAccess(context: Context): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.os.Environment.isExternalStorageManager()
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    } catch (_: Exception) { false }
}

private fun canDrawOverlays(context: Context): Boolean {
    return try {
        Settings.canDrawOverlays(context)
    } catch (_: Exception) { false }
}

private fun canScheduleExactAlarms(context: Context): Boolean {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
            am?.canScheduleExactAlarms() == true
        } else true
    } catch (_: Exception) { false }
}

private fun canRequestPackageInstalls(context: Context): Boolean {
    return try {
        context.packageManager.canRequestPackageInstalls()
    } catch (_: Exception) { false }
}

private fun canWriteSystemSettings(context: Context): Boolean {
    return try {
        Settings.System.canWrite(context)
    } catch (_: Exception) { false }
}

private fun openAppNotificationSettings(context: Context) {
    try {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
        context.startActivity(intent)
    } catch (_: Exception) { }
}

private fun openOverlaySettings(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        )
    } catch (_: Exception) {
        try { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) { }
    }
}

private fun openExactAlarmSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } else {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    } catch (_: Exception) { }
}

private fun openInstallUnknownSettings(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } else {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    } catch (_: Exception) { }
}

private fun openWriteSettings(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        )
    } catch (_: Exception) { }
}
