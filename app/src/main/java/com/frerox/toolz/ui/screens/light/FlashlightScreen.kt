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

package com.frerox.toolz.ui.screens.light

import android.Manifest
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.R
import com.frerox.toolz.ui.components.*
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ─────────────────────────────────────────────────────────────
//  Design tokens
// ─────────────────────────────────────────────────────────────

private val BeamYellow = Color(0xFFFFEE58)
private val BeamAmber  = Color(0xFFFBC02D)
private val BeamWhite  = Color(0xFFFFFDE7)

private val TimerPresets = listOf(0, 1, 2, 5, 10, 15, 30, 45, 60, 90, 120)

// ─────────────────────────────────────────────────────────────
//  Main screen
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun FlashlightScreen(
    viewModel: FlashlightViewModel,
    onBack: () -> Unit,
    onOpenScreenLight: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA)
    val performanceMode = LocalPerformanceMode.current
    var showSettings by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_FlashlightScreen_f1a2),
                subtitle = stringResource(R.string.st_FlashlightScreen_3d5b),
                navigationIcon = {
                    ToolzExpressiveIconButton(
                        onClick  = onBack,
                        modifier = Modifier.padding(8.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.st_FlashlightScreen_9e2c))
                    }
                },
                actions = {
                    ToolzExpressiveIconButton(
                        onClick = onOpenScreenLight,
                        modifier = Modifier.padding(vertical = 8.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Monitor, stringResource(R.string.fl_open_screen_light))
                    }
                    ToolzExpressiveIconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Settings, stringResource(R.string.fl_open_settings))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                modifier = Modifier.statusBarsPadding()
            )
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Box(modifier = Modifier
            .fillMaxSize()
            .toolzBackground()
            .padding(top = padding.calculateTopPadding())
        ) {
            if (cameraPermission.status.isGranted) {
                FlashlightContent(
                    state    = state,
                    onToggle = viewModel::toggleFlashlight,
                    onSetMode       = viewModel::setMode,
                    onSetBrightness = viewModel::setBrightness,
                    onSetStrobe     = viewModel::setStrobeInterval,
                    onSetTimer      = viewModel::setTimer,
                    onSetDiscoRange = viewModel::setDiscoRange,
                    onOpenTimerSheet = { showTimerSheet = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (performanceMode) Modifier else Modifier.fadingEdges(top = 24.dp, bottom = 24.dp)),
                )
            } else {
                PermissionContent(
                    onRequest = { cameraPermission.launchPermissionRequest() },
                    modifier  = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (showSettings) {
        FlashlightSettingsSheet(
            state = state,
            onDismiss = { showSettings = false },
            onSetDefaultModeEnabled = viewModel::setDefaultModeEnabled,
            onSetDefaultMode = viewModel::setDefaultMode,
            onSetAlwaysIntensityEnabled = viewModel::setAlwaysIntensityEnabled,
            onSetAlwaysIntensity = viewModel::setAlwaysIntensity,
            onSetAlwaysStrobeEnabled = viewModel::setAlwaysStrobeEnabled,
            onSetAlwaysStrobe = viewModel::setAlwaysStrobe,
            onSetAlwaysPaceEnabled = viewModel::setAlwaysPaceEnabled,
            onSetAlwaysPace = viewModel::setAlwaysPaceRange,
        )
    }

    if (showTimerSheet) {
        FlashlightTimerSheet(
            currentMinutes = state.timerMinutes,
            remainingSeconds = state.remainingSeconds,
            onSetTimer = viewModel::setTimer,
            onDismiss = { showTimerSheet = false },
        )
    }
}

// ─────────────────────────────────────────────────────────────
//  Flashlight content
// ─────────────────────────────────────────────────────────────

@Composable
private fun FlashlightContent(
    state: FlashlightState,
    onToggle: () -> Unit,
    onSetMode: (FlashlightMode) -> Unit,
    onSetBrightness: (Float) -> Unit,
    onSetStrobe: (Long) -> Unit,
    onSetTimer: (Int) -> Unit,
    onSetDiscoRange: (Long, Long) -> Unit,
    onOpenTimerSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current

    // Continuous glow pulses are the heaviest part of this screen, so they are
    // replaced by a static halo in performance mode.
    val outerGlowRaw: Float
    val midGlowRaw: Float
    if (performanceMode) {
        outerGlowRaw = 1f
        midGlowRaw = 1f
    } else {
        val glowInf = rememberInfiniteTransition(label = "glow")
        // Outer halo pulse
        val outer by glowInf.animateFloat(
            initialValue  = 0.72f,
            targetValue   = 1.0f,
            animationSpec = infiniteRepeatable(
                tween(2200, easing = FastOutSlowInEasing),
                RepeatMode.Reverse,
            ),
            label = "outerGlow",
        )
        // Mid ring pulse (offset phase)
        val mid by glowInf.animateFloat(
            initialValue  = 1.0f,
            targetValue   = 0.72f,
            animationSpec = infiniteRepeatable(
                tween(2200, easing = FastOutSlowInEasing),
                RepeatMode.Reverse,
            ),
            label = "midGlow",
        )
        outerGlowRaw = outer
        midGlowRaw = mid
    }

    // Animate the logical brightness instead of snapping the glow to zero on
    // every strobe pulse. The beam surface stays opaque in every mode.
    val animatedBrightness by animateFloatAsState(
        targetValue = if (state.isOn) state.brightness else 0f,
        animationSpec = tween(480, easing = FastOutSlowInEasing),
        label = "beamBrightness",
    )

    // SOS dot blink animation
    val sosDotAlpha: Float
    if (performanceMode) {
        sosDotAlpha = 1f
    } else {
        val sosInf = rememberInfiniteTransition(label = "sos")
        val alpha by sosInf.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(400), RepeatMode.Reverse),
            label = "sosDot",
        )
        sosDotAlpha = alpha
    }

    val buttonScale by animateFloatAsState(
        if (state.isOn) 1.03f else 1.0f,
        spring(Spring.DampingRatioMediumBouncy),
        label = "buttonScale",
    )
    val buttonColor by animateColorAsState(
        targetValue = if (state.isOn) BeamYellow else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(320),
        label = "buttonColor",
    )
    val buttonElevation by animateDpAsState(
        targetValue = if (state.isOn) 24.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "buttonElevation",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (state.isOn) 3.dp else 1.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "buttonBorderWidth",
    )
    val borderColor by animateColorAsState(
        targetValue = if (state.isOn) BeamWhite.copy(alpha = 0.6f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        animationSpec = tween(320),
        label = "buttonBorderColor",
    )

    Column(
        modifier              = modifier,
        horizontalAlignment   = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(0.3f))

        // ── Glow rings + main button ───────────────────────────────────────
        Box(
            modifier         = Modifier.size(320.dp),
            contentAlignment = Alignment.Center,
        ) {
            StaggeredEntrance(index = 0) {
                Box(contentAlignment = Alignment.Center) {
                    // Outermost diffuse halo
                    GlowRing(
                        size   = 310.dp,
                        scale  = outerGlowRaw,
                        alpha  = 0.20f * animatedBrightness,
                        color  = BeamYellow,
                        solid  = false,
                    )
                    // Mid ring
                    GlowRing(
                        size   = 240.dp,
                        scale  = midGlowRaw,
                        alpha  = 0.30f * animatedBrightness,
                        color  = BeamYellow,
                        solid  = false,
                    )
                    // Inner solid ring
                    GlowRing(
                        size   = 195.dp,
                        scale  = 1f,
                        alpha  = 0.55f * animatedBrightness,
                        color  = BeamAmber,
                        solid  = true,
                    )
                }
            }

            // Main toggle button — always reflects the logical beam state so a
            // pulsing strobe can still be stopped with a single tap.
            ExpressiveSurface(
                modifier = Modifier
                    .size(170.dp)
                    .scale(buttonScale)
                    .expressivePressScale(remember { MutableInteractionSource() }, true)
                    .bouncyClick { onToggle() },
                shape  = CircleShape,
                color  = buttonColor,
                tonalElevation = if (state.isOn) 12.dp else 2.dp,
                shadowElevation = buttonElevation,
                border = BorderStroke(borderWidth, borderColor),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = state.isOn,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.78f)) togetherWith
                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.78f))
                        },
                        label = "beamIcon",
                    ) { isOn ->
                        Icon(
                            imageVector = if (isOn) Icons.Rounded.FlashlightOn
                            else Icons.Rounded.FlashlightOff,
                            contentDescription = if (isOn) stringResource(R.string.st_FlashlightScreen_7c4d)
                            else stringResource(R.string.st_FlashlightScreen_5f6e),
                            modifier = Modifier.size(68.dp),
                            tint = if (isOn) Color.Black
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // ── Status chip ────────────────────────────────────────────────────
        StaggeredEntrance(index = 1) {
            AnimatedContent(
                targetState = state.isOn to state.mode,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(140)) + scaleOut(targetScale = 0.94f))
                },
                label = "statusChip",
            ) { (isOn, mode) ->
                ExpressiveSurface(
                    color  = if (isOn) BeamYellow.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape  = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isOn) BeamAmber.copy(alpha = 0.3f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    ),
                ) {
                    Row(
                        modifier              = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        val dotAlpha = when {
                            !isOn -> 0.4f
                            mode == FlashlightMode.SOS -> sosDotAlpha
                            else -> 1f
                        }
                        Box(
                            Modifier
                                .size(7.dp)
                                .alpha(dotAlpha)
                                .background(
                                    if (isOn) BeamAmber else MaterialTheme.colorScheme.outline,
                                    CircleShape,
                                )
                        )
                        Text(
                            text = if (isOn) {
                                when (mode) {
                                    FlashlightMode.STEADY -> stringResource(R.string.st_FlashlightScreen_3c4d)
                                    FlashlightMode.STROBE -> stringResource(R.string.st_FlashlightScreen_6a1b)
                                    FlashlightMode.SOS    -> stringResource(R.string.st_FlashlightScreen_4d9c)
                                    FlashlightMode.DISCO  -> stringResource(R.string.st_FlashlightScreen_1b2c)
                                }
                            } else {
                                stringResource(R.string.st_FlashlightScreen_2b8a)
                            },
                            style         = MaterialTheme.typography.labelSmall,
                            fontWeight    = FontWeight.Black,
                            letterSpacing = 1.5.sp,
                            color         = if (isOn) BeamAmber
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Timer Indicator
        AnimatedVisibility(
            visible = state.remainingSeconds != null,
            enter = fadeIn(tween(360)) + expandVertically(spring(stiffness = Spring.StiffnessLow)),
            exit = fadeOut(tween(220)) + shrinkVertically(spring(stiffness = Spring.StiffnessLow))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                ExpressiveCard(
                    onClick = onOpenTimerSheet,
                    modifier = Modifier
                        .widthIn(min = 200.dp)
                        .padding(horizontal = 48.dp),
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    elevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Timer,
                                null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val remaining = state.remainingSeconds ?: 0
                            Text(
                                text = stringResource(R.string.fl_timer_remaining, remaining / 60, remaining % 60),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Black
                            )
                            Spacer(Modifier.weight(1f))
                            ToolzExpressiveIconButton(
                                onClick = { onSetTimer(0) },
                                modifier = Modifier.size(30.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                shape = CircleShape,
                            ) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.fl_timer_cancel), modifier = Modifier.size(16.dp))
                            }
                        }

                        val totalSeconds = (state.timerMinutes * 60).toFloat()
                        val currentSeconds = (state.remainingSeconds ?: 0).toFloat()
                        val progress = if (totalSeconds > 0) currentSeconds / totalSeconds else 0f

                        ToolzWavyLinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.st_FlashlightScreen_5d6e),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // ── Controls panel ─────────────────────────────────────────────────
        StaggeredEntrance(index = 2) {
            ControlsPanel(
                state           = state,
                onSetMode       = onSetMode,
                onSetBrightness = onSetBrightness,
                onSetStrobe     = onSetStrobe,
                onSetTimer      = onSetTimer,
                onSetDiscoRange = onSetDiscoRange,
                onOpenTimerSheet = onOpenTimerSheet,
                modifier        = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Controls panel — brightness, mode, strobe speed, timer
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ControlsPanel(
    state: FlashlightState,
    onSetMode: (FlashlightMode) -> Unit,
    onSetBrightness: (Float) -> Unit,
    onSetStrobe: (Long) -> Unit,
    onSetTimer: (Int) -> Unit,
    onSetDiscoRange: (Long, Long) -> Unit,
    onOpenTimerSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExpressiveCard(
        onClick = {},
        enabled = false,
        modifier = modifier.fillMaxWidth(),
        shape    = RoundedCornerShape(28.dp),
        containerColor    = MaterialTheme.colorScheme.surfaceContainerLow,
        border   = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        elevation = 0.dp
    ) {
        Column(
            modifier            = Modifier
                .padding(22.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // ── Mode selector ─────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ControlLabel(
                    icon  = Icons.Rounded.SettingsSuggest,
                    label = stringResource(R.string.st_FlashlightScreen_7e8f),
                )
                MorphingModeSelector(
                    selected = state.mode,
                    onSelected = onSetMode,
                )
            }

            // ── Brightness slider ─────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    ControlLabel(
                        icon  = Icons.Rounded.Tune,
                        label = stringResource(R.string.st_FlashlightScreen_9f0a),
                    )
                    if (!state.isBrightnessSupported) {
                        Text(
                            stringResource(R.string.st_FlashlightScreen_a1b2),
                            style      = MaterialTheme.typography.labelSmall,
                            color      = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Text(
                            "${(state.brightness * 100).toInt()}%",
                            style      = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                ExpressiveSlider(
                    value          = state.brightness,
                    onValueChange  = onSetBrightness,
                    enabled        = state.isBrightnessSupported,
                    valueRange     = 0.1f..1.0f,
                    modifier       = Modifier.fillMaxWidth()
                )
            }

            // ── Mode-specific controls ───────────────────────────────────
            AnimatedContent(
                targetState = state.mode,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f)) togetherWith
                        (fadeOut(tween(140)) + scaleOut(targetScale = 0.98f)) using
                        SizeTransform(
                            clip = false,
                            sizeAnimationSpec = { _, _ ->
                                spring(
                                    dampingRatio = 0.82f,
                                    stiffness = Spring.StiffnessMediumLow,
                                )
                            }
                        )
                },
                label = "modeControls",
            ) { mode ->
                when (mode) {
                    FlashlightMode.STROBE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val sliderValue = 1f - ((state.strobeIntervalMs - 40f) / (500f - 40f))
                            val freqHz = (1000f / (2f * state.strobeIntervalMs)).let {
                                if (it >= 10f) "${it.toInt()} Hz" else "%.1f Hz".format(it)
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment     = Alignment.CenterVertically,
                            ) {
                                ControlLabel(
                                    icon  = Icons.Rounded.FlashOn,
                                    label = stringResource(R.string.st_FlashlightScreen_c3d4),
                                )
                                Text(
                                    freqHz,
                                    style      = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Black,
                                    color      = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ExpressiveSlider(
                                value         = sliderValue,
                                onValueChange = { v ->
                                    val ms = (500f - v * (500f - 40f)).roundToLong().coerceIn(40L, 500L)
                                    onSetStrobe(ms)
                                },
                                valueRange    = 0f..1f,
                                modifier      = Modifier.fillMaxWidth(),
                                colors        = SliderDefaults.colors(
                                    thumbColor         = MaterialTheme.colorScheme.tertiary,
                                    activeTrackColor   = MaterialTheme.colorScheme.tertiary,
                                ),
                            )
                        }
                    }

                    FlashlightMode.DISCO -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment     = Alignment.CenterVertically,
                            ) {
                                ControlLabel(
                                    icon  = Icons.Rounded.MusicNote,
                                    label = stringResource(R.string.st_FlashlightScreen_e5f6),
                                )
                                Text(
                                    "${state.discoIntervalRange.first}ms - ${state.discoIntervalRange.second}ms",
                                    style      = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Black,
                                    color      = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ExpressiveRangeSlider(
                                value = state.discoIntervalRange.first.toFloat()..state.discoIntervalRange.second.toFloat(),
                                onValueChange = { range ->
                                    onSetDiscoRange(range.start.toLong(), range.endInclusive.toLong())
                                },
                                valueRange = 30f..1000f,
                                modifier = Modifier.fillMaxWidth(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.tertiary,
                                    activeTrackColor = MaterialTheme.colorScheme.tertiary,
                                )
                            )
                        }
                    }

                    FlashlightMode.SOS -> {
                        ExpressiveSurface(
                            color  = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.18f),
                            shape  = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment     = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Warning, null,
                                    modifier = Modifier.size(17.dp),
                                    tint     = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    stringResource(R.string.st_FlashlightScreen_k1l2),
                                    style      = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color      = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    FlashlightMode.STEADY -> {
                        // Steady has no extra controls; the height morph still
                        // runs so switching back feels deliberate.
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }

            // ── Timer entry point ────────────────────────────────────────
            TimerControlRow(
                state = state,
                onOpenTimerSheet = onOpenTimerSheet,
                onCancel = { onSetTimer(0) },
            )
        }
    }
}

@Composable
private fun TimerControlRow(
    state: FlashlightState,
    onOpenTimerSheet: () -> Unit,
    onCancel: () -> Unit,
) {
    ExpressiveSurface(
        onClick = onOpenTimerSheet,
        shape = MediumExpressiveShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveSurface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            ) {
                Icon(
                    Icons.Rounded.Timer,
                    null,
                    modifier = Modifier.padding(8.dp).size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.st_FlashlightScreen_g7h8),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp,
                )
                Text(
                    text = when {
                        state.remainingSeconds != null -> {
                            val remaining = state.remainingSeconds
                            stringResource(R.string.fl_timer_remaining, remaining / 60, remaining % 60)
                        }
                        state.timerMinutes > 0 -> timerLengthLabel(state.timerMinutes)
                        else -> stringResource(R.string.fl_timer_off)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (state.timerMinutes > 0 || state.remainingSeconds != null) {
                ToolzExpressiveIconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(34.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.fl_timer_cancel), modifier = Modifier.size(16.dp))
                }
            } else {
                Icon(
                    Icons.Rounded.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Settings bottom sheet
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FlashlightSettingsSheet(
    state: FlashlightState,
    onDismiss: () -> Unit,
    onSetDefaultModeEnabled: (Boolean) -> Unit,
    onSetDefaultMode: (FlashlightMode) -> Unit,
    onSetAlwaysIntensityEnabled: (Boolean) -> Unit,
    onSetAlwaysIntensity: (Float) -> Unit,
    onSetAlwaysStrobeEnabled: (Boolean) -> Unit,
    onSetAlwaysStrobe: (Long) -> Unit,
    onSetAlwaysPaceEnabled: (Boolean) -> Unit,
    onSetAlwaysPace: (Long, Long) -> Unit,
) {
    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 6.dp)
                    .size(44.dp, 5.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                        CircleShape,
                    )
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.fl_settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    text = stringResource(R.string.fl_settings_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ── Default mode ─────────────────────────────────────────────
            ExpressiveSurface(
                shape = LargeExpressiveShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.SettingsSuggest,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.fl_default_mode),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                stringResource(R.string.fl_default_mode_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = state.defaultModeEnabled,
                            onCheckedChange = onSetDefaultModeEnabled,
                        )
                    }
                    AnimatedVisibility(
                        visible = state.defaultModeEnabled,
                        enter = fadeIn(tween(200)) + expandVertically(spring(stiffness = Spring.StiffnessLow)),
                        exit = fadeOut(tween(140)) + shrinkVertically(spring(stiffness = Spring.StiffnessLow)),
                    ) {
                        MorphingModeSelector(
                            selected = state.defaultMode,
                            onSelected = onSetDefaultMode,
                        )
                    }
                }
            }

            SettingSliderBlock(
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.fl_always_intensity),
                description = stringResource(R.string.fl_always_intensity_desc),
                checked = state.alwaysIntensityEnabled,
                onCheckedChange = onSetAlwaysIntensityEnabled,
                value = state.alwaysIntensity,
                valueRange = 0.1f..1.0f,
                onValueChange = onSetAlwaysIntensity,
                valueLabel = "${(state.alwaysIntensity * 100).toInt()}%",
            )

            SettingSliderBlock(
                icon = Icons.Rounded.FlashOn,
                title = stringResource(R.string.fl_always_strobe),
                description = stringResource(R.string.fl_always_strobe_desc),
                checked = state.alwaysStrobeEnabled,
                onCheckedChange = onSetAlwaysStrobeEnabled,
                value = 1f - ((state.alwaysStrobeMs - 40f) / (500f - 40f)),
                valueRange = 0f..1f,
                onValueChange = { v ->
                    onSetAlwaysStrobe(
                        (500f - v * (500f - 40f)).roundToLong().coerceIn(40L, 500L)
                    )
                },
                valueLabel = strobeFrequencyLabel(state.alwaysStrobeMs),
                accent = MaterialTheme.colorScheme.tertiary,
            )

            SettingRangeBlock(
                icon = Icons.Rounded.MusicNote,
                title = stringResource(R.string.fl_always_pace),
                description = stringResource(R.string.fl_always_pace_desc),
                checked = state.alwaysPaceEnabled,
                onCheckedChange = onSetAlwaysPaceEnabled,
                value = state.alwaysPaceRange,
                onValueChange = onSetAlwaysPace,
            )

            Text(
                text = stringResource(R.string.fl_saved_automatically),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingSliderBlock(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueLabel: String,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    ExpressiveSurface(
        shape = LargeExpressiveShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                )
            }
            AnimatedVisibility(
                visible = checked,
                enter = fadeIn(tween(200)) + expandVertically(spring(stiffness = Spring.StiffnessLow)),
                exit = fadeOut(tween(140)) + shrinkVertically(spring(stiffness = Spring.StiffnessLow)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        valueLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Black,
                        color = accent,
                    )
                    ExpressiveSlider(
                        value = value,
                        onValueChange = onValueChange,
                        valueRange = valueRange,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                        ),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingRangeBlock(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    value: Pair<Long, Long>,
    onValueChange: (Long, Long) -> Unit,
) {
    ExpressiveSurface(
        shape = LargeExpressiveShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                )
            }
            AnimatedVisibility(
                visible = checked,
                enter = fadeIn(tween(200)) + expandVertically(spring(stiffness = Spring.StiffnessLow)),
                exit = fadeOut(tween(140)) + shrinkVertically(spring(stiffness = Spring.StiffnessLow)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${value.first}ms - ${value.second}ms",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    ExpressiveRangeSlider(
                        value = value.first.toFloat()..value.second.toFloat(),
                        onValueChange = { range ->
                            onValueChange(range.start.toLong(), range.endInclusive.toLong())
                        },
                        valueRange = 30f..1000f,
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.tertiary,
                            activeTrackColor = MaterialTheme.colorScheme.tertiary,
                        ),
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Auto-off timer bottom sheet
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FlashlightTimerSheet(
    currentMinutes: Int,
    remainingSeconds: Int?,
    onSetTimer: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(currentMinutes) {
        mutableFloatStateOf(if (currentMinutes > 0) currentMinutes.toFloat() else 5f)
    }
    val draftMinutes = draft.roundToInt().coerceIn(0, 120)

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 6.dp)
                    .size(44.dp, 5.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                        CircleShape,
                    )
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.fl_timer_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                )
                Text(
                    stringResource(R.string.fl_timer_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ExpressiveSurface(
                shape = ExtraLargeExpressiveShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.Timer,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    AnimatedContent(
                        targetState = draftMinutes,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.9f)) togetherWith
                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.9f))
                        },
                        label = "timerDraft",
                    ) { minutes ->
                        Text(
                            text = if (minutes == 0) stringResource(R.string.fl_timer_off)
                            else timerLengthLabel(minutes),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    if (remainingSeconds != null && currentMinutes > 0) {
                        Text(
                            text = stringResource(
                                R.string.fl_timer_remaining,
                                remainingSeconds / 60,
                                remainingSeconds % 60,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(TimerPresets) { minutes ->
                    ExpressiveFilterChip(
                        selected = draftMinutes == minutes,
                        onClick = { draft = minutes.toFloat() },
                        label = {
                            Text(
                                if (minutes == 0) stringResource(R.string.fl_timer_off)
                                else timerLengthLabel(minutes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.fl_timer_off),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.fl_timer_hours, 2),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveSlider(
                    value = draft,
                    onValueChange = { draft = it.roundToInt().toFloat() },
                    valueRange = 0f..120f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.fl_timer_slider_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (currentMinutes > 0 || remainingSeconds != null) {
                    ToolzOutlinedExpressiveButton(
                        onClick = {
                            onSetTimer(0)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text(stringResource(R.string.fl_timer_cancel), fontWeight = FontWeight.Black)
                    }
                }
                ToolzExpressiveButton(
                    onClick = {
                        onSetTimer(draftMinutes)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(
                        text = when {
                            draftMinutes == 0 -> stringResource(R.string.fl_timer_off)
                            currentMinutes > 0 || remainingSeconds != null ->
                                stringResource(R.string.fl_timer_update)
                            else -> stringResource(R.string.fl_timer_start)
                        },
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Morphing mode selector
// ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MorphingModeSelector(
    selected: FlashlightMode,
    onSelected: (FlashlightMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val performanceMode = LocalPerformanceMode.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlashlightMode.entries.forEach { mode ->
            val isSelected = mode == selected
            val corner by animateDpAsState(
                targetValue = if (isSelected) 22.dp else 14.dp,
                animationSpec = if (performanceMode) tween(100) else spring(
                    dampingRatio = 0.7f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "modeCorner",
            )
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0.96f,
                animationSpec = if (performanceMode) tween(100) else spring(
                    dampingRatio = 0.7f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "modeScale",
            )
            val container by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                animationSpec = tween(240),
                label = "modeContainer",
            )
            val content by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(240),
                label = "modeContent",
            )

            ExpressiveSurface(
                onClick = { onSelected(mode) },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                shape = RoundedCornerShape(corner),
                color = container,
                contentColor = content,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = modeDisplayName(mode),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Helpers
// ─────────────────────────────────────────────────────────────

@Composable
private fun modeDisplayName(mode: FlashlightMode): String = stringResource(
    when (mode) {
        FlashlightMode.STEADY -> R.string.fl_mode_steady
        FlashlightMode.STROBE -> R.string.fl_mode_strobe
        FlashlightMode.SOS -> R.string.fl_mode_sos
        FlashlightMode.DISCO -> R.string.fl_mode_disco
    }
)

@Composable
private fun timerLengthLabel(minutes: Int): String = when {
    minutes <= 0 -> stringResource(R.string.fl_timer_off)
    minutes < 60 -> stringResource(R.string.fl_timer_minutes, minutes)
    minutes % 60 == 0 -> stringResource(R.string.fl_timer_hours, minutes / 60)
    else -> stringResource(R.string.fl_timer_hours_minutes, minutes / 60, minutes % 60)
}

private fun strobeFrequencyLabel(ms: Long): String =
    (1000f / (2f * ms)).let {
        if (it >= 10f) "${it.toInt()} Hz" else "%.1f Hz".format(it)
    }

@Composable
private fun GlowRing(
    size: Dp,
    scale: Float,
    alpha: Float,
    color: Color,
    solid: Boolean,
) {
    Box(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .alpha(alpha)
            .background(
                if (solid) Brush.radialGradient(
                    listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0.0f))
                ) else Brush.radialGradient(
                    listOf(Color.Transparent, color.copy(alpha = 0.6f), Color.Transparent),
                    radius = size.value * 1.5f,
                ),
                CircleShape,
            )
    )
}

@Composable
private fun ControlLabel(icon: ImageVector, label: String) {
    Row(
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            icon, null,
            tint     = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            label,
            style         = MaterialTheme.typography.labelSmall,
            fontWeight    = FontWeight.Black,
            color         = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp,
        )
    }
}

// ─────────────────────────────────────────────────────────────
//  Permission request screen
// ─────────────────────────────────────────────────────────────

@Composable
private fun PermissionContent(
    onRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier            = Modifier.padding(40.dp),
        ) {
            ExpressiveSurface(
                modifier = Modifier.size(120.dp),
                shape    = RoundedCornerShape(36.dp),
                color    = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                border   = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.FlashlightOn, null,
                        modifier = Modifier.size(56.dp),
                        tint     = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
            Text(
                stringResource(R.string.st_FlashlightScreen_m3n4),
                style      = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.st_FlashlightScreen_o5p6),
                textAlign = TextAlign.Center,
                style     = MaterialTheme.typography.bodyMedium,
                color     = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 22.sp,
            )
            Spacer(Modifier.height(36.dp))
            ToolzExpressiveButton(
                onClick  = onRequest,
                shape    = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(58.dp),
            ) {
                Text(stringResource(R.string.st_FlashlightScreen_q7r8), fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
//  Utility
// ─────────────────────────────────────────────────────────────

private fun Float.roundToLong(): Long = (this + 0.5f).toLong()

@Preview(showBackground = true)
@Composable
fun FlashlightScreenPreview() {
    com.frerox.toolz.ui.theme.ToolzTheme {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            FlashlightContent(
                state = FlashlightState(
                    isOn = true,
                    mode = FlashlightMode.DISCO,
                    timerMinutes = 5,
                    remainingSeconds = 299,
                    defaultModeEnabled = true,
                    alwaysIntensityEnabled = true,
                ),
                onToggle = {},
                onSetMode = {},
                onSetBrightness = {},
                onSetStrobe = {},
                onSetTimer = {},
                onSetDiscoRange = { _, _ -> },
                onOpenTimerSheet = {},
            )
        }
    }
}
