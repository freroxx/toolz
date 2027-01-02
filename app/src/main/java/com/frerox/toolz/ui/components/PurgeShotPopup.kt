/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.ui.components

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.frerox.toolz.data.purgeshot.PurgeShotPreset
import com.frerox.toolz.data.purgeshot.PurgeShotUtils
import com.frerox.toolz.ui.theme.LocalPerformanceMode

/**
 * PurgeShot M3 Expressive popup — clean, fluid, no blur.
 *
 * Supports batched screenshots (multiple URIs shown as a grid of thumbnails).
 * No auto-dismiss — user MUST make an explicit choice (Keep / Auto / Delete / timer).
 * No delayed scheduled popup — immediately calls back so scheduled notification is posted.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PurgeShotPopup(
    screenshotUri: Uri?,
    displayName: String,
    presets: List<PurgeShotPreset>,
    autoDurationMillis: Long,
    fileSizeLabel: String? = null,
    onSelectDuration: (PurgeShotPreset) -> Unit,
    onDismiss: () -> Unit,
    onDeleteNow: (() -> Unit)? = null,
    onKeepForever: () -> Unit = onDismiss,
    onOpenSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    screenshotUris: List<Uri> = listOfNotNull(screenshotUri),
    /** Strict mode locks the prompt until the user picks an action. */
    strictMode: Boolean = true,
    /** Bumped by the host activity when a back press is blocked. */
    strictBlockPulse: Int = 0,
) {
    val haptic = rememberToolzHapticFeedback()
    val isMultiple = screenshotUris.size > 1
    val performanceMode = LocalPerformanceMode.current
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var showBlockedHint by remember { mutableStateOf(false) }
    var localBlockPulse by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }
    // 0 = off-screen bottom, 1 = resting in the centre. Snapped to 1 in
    // performance mode so the popup appears instantly instead of animating.
    val enter = remember { Animatable(if (performanceMode) 1f else 0f) }
    val scrimInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val popupDescription = stringResource(R.string.st_PurgeShot_Popup_Desc)
    val keepForeverDescription = stringResource(R.string.st_PurgeShot_KeepForever_Desc)
    val autoTimeDescription = stringResource(R.string.st_PurgeShot_AutoTime_Desc)
    val deleteNowDescription = stringResource(R.string.st_PurgeShot_DeleteImmediately_Desc)
    val strictModeDescription = stringResource(R.string.st_PurgeShot_StrictMode_Desc)

    // Smooth glide from the bottom edge into the centre. A critically-damped
    // spring avoids an overshoot while still feeling physical; the scrim fades
    // in underneath it.
    LaunchedEffect(performanceMode) {
        if (performanceMode) {
            enter.snapTo(1f)
        } else if (enter.value < 1f) {
            enter.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 300f),
            )
        }
    }

    // Feedback when strict mode blocks a back gesture or an outside tap.
    LaunchedEffect(strictBlockPulse, localBlockPulse) {
        if (strictMode && (strictBlockPulse > 0 || localBlockPulse > 0)) {
            haptic.tick()
            showBlockedHint = true
            repeat(2) {
                shakeOffset.animateTo(1f, tween(55))
                shakeOffset.animateTo(-1f, tween(55))
            }
            shakeOffset.animateTo(0f, tween(55))
            kotlinx.coroutines.delay(2_200)
            showBlockedHint = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // Draw the scrim in the draw phase so the entrance animation does
            // not trigger a recomposition on every frame.
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.52f * enter.value)) }
            // Consume taps on the scrim. When strict mode is off the scrim is
            // an explicit "tap outside to keep" action; when it is on the tap
            // does nothing except show the locked hint, so the screen stays
            // locked until a real choice is made.
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
            ) {
                if (strictMode) localBlockPulse++ else onDismiss()
            }
            .semantics { contentDescription = popupDescription },
        contentAlignment = Alignment.Center
    ) {
        // Starts one full screen height below the resting position, so the
        // card visibly glides in from the bottom edge.
        val slideDistance = maxHeight
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val progress = enter.value
                    translationX = shakeOffset.value.dp.toPx()
                    translationY = (1f - progress) * slideDistance.toPx() + dragOffsetY.dp.toPx()
                    val dragFade = (1f - kotlin.math.abs(dragOffsetY) / 520f).coerceIn(0.6f, 1f)
                    alpha = (progress * dragFade).coerceIn(0f, 1f)
                    val scale = 0.94f + 0.06f * progress
                    scaleX = scale
                    scaleY = scale
                }
                .pointerInput(strictMode) {
                    // Swipe-to-dismiss is an implicit action; strict mode keeps
                    // the prompt until the user taps a real button.
                    if (strictMode) return@pointerInput
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (kotlin.math.abs(dragOffsetY) > 120) {
                                haptic.tick()
                                onKeepForever()
                            } else dragOffsetY = 0f
                        }
                    ) { _, dragAmount -> dragOffsetY += dragAmount * 0.55f }
                }
        ) {
            ExpressiveCard(
                onClick = {},
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(36.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                elevation = 0.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.12f))
            ) {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .padding(20.dp)
                            .verticalScroll(scrollState),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Drag handle
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        )
                        Spacer(Modifier.height(16.dp))

                        // ── Header ──────────────────────────────────────────────
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExpressiveSurface(
                                modifier = Modifier.size(50.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.DeleteSweep, null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.st_PurgeShot_Title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                                AnimatedContent(
                                    targetState = screenshotUris.size,
                                    transitionSpec = { (fadeIn() + slideInVertically()).togetherWith(fadeOut() + slideOutVertically()) },
                                    label = "popupTitleMorph"
                                ) { count ->
                                    Text(
                                        if (count > 1) stringResource(R.string.st_PurgeShot_DeleteTheseScreenshots, count) else stringResource(R.string.st_PurgeShot_DeleteThisScreenshot),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                                if (!isMultiple && fileSizeLabel != null) {
                                    Text(
                                        fileSizeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        if (strictMode) {
                            Spacer(Modifier.height(10.dp))
                            ExpressiveSurface(
                                shape = RoundedCornerShape(14.dp),
                                // Opaque scheme pair (no alpha): ToolzTheme derives
                                // onPrimaryContainer for contrast against the
                                // container as-is; fading either side over the
                                // card broke that derivation for pale accents.
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = strictModeDescription }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        stringResource(R.string.st_PurgeShot_StrictMode),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                    Text(
                                        stringResource(R.string.st_PurgeShot_StrictMode_Desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = showBlockedHint) {
                            ExpressiveSurface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        stringResource(R.string.st_PurgeShot_StrictMode_Blocked),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // ── Thumbnail(s) ─────────────────────────────────────────
                        AnimatedContent(
                            targetState = isMultiple,
                            transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(180))) },
                            label = "thumbnailMorph"
                        ) { multiple ->
                            if (multiple) {
                                MultiScreenshotGrid(uris = screenshotUris, count = screenshotUris.size)
                            } else {
                                SingleThumbnail(uri = screenshotUris.firstOrNull() ?: screenshotUri, displayName = displayName)
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // ── Timer preset grid ────────────────────────────────────
                        Text(
                            stringResource(R.string.st_PurgeShot_ChooseWhenToDelete),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Spacer(Modifier.height(14.dp))

                        val visiblePresets = presets.take(6)
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            userScrollEnabled = false
                        ) {
                            items(visiblePresets) { preset ->
                                val isAuto = preset.durationMillis == PurgeShotPreset.AUTO_SENTINEL ||
                                    preset.label.equals("Auto", ignoreCase = true)
                                PurgePresetChip(
                                    preset = preset,
                                    isAuto = isAuto,
                                    onClick = {
                                        haptic.success()
                                        onSelectDuration(preset)
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))

                        // ── Action buttons ───────────────────────────────────
                        // Row 1: Keep + Auto
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ToolzOutlinedExpressiveButton(
                                onClick = { haptic.tick(); onKeepForever() },
                                modifier = Modifier.weight(1f).semantics { contentDescription = keepForeverDescription },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(vertical = 14.dp)
                            ) {
                                Icon(Icons.Rounded.Block, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.st_PurgeShot_Keep), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
                            }

                            // Auto button
                            ExpressiveSurface(
                                onClick = {
                                    haptic.tick()
                                    val autoPreset = presets.find { it.durationMillis == autoDurationMillis }
                                        ?: PurgeShotPreset(presetLabelFor(autoDurationMillis), autoDurationMillis, "timer")
                                    onSelectDuration(autoPreset)
                                },
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.weight(1f).semantics { contentDescription = autoTimeDescription }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.st_PurgeShot_AutoWithTime, presetLabelFor(autoDurationMillis)),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Row 2: Delete now button — full-width, error container color, below keep/auto
                        if (onDeleteNow != null) {
                            Spacer(Modifier.height(10.dp))
                            ToolzExpressiveButton(
                                onClick = { haptic.success(); onDeleteNow() },
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = deleteNowDescription },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(vertical = 14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            ) {
                                Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isMultiple) stringResource(R.string.st_PurgeShot_DeleteAllNow) else stringResource(R.string.st_PurgeShot_DeleteNow),
                                    fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        if (onOpenSettings != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    stringResource(R.string.st_PurgeShot_SmartAutoSkipsPopup),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { onOpenSettings.invoke() }
                                )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleThumbnail(uri: Uri?, displayName: String) {
    val screenshotDescription = stringResource(R.string.st_PurgeShot_Screenshot_Desc, displayName)
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 200.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            var imageState by remember { mutableStateOf<AsyncImagePainter.State?>(null) }
            AsyncImage(
                model = uri,
                contentDescription = screenshotDescription,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)),
                contentScale = ContentScale.Crop,
                onState = { imageState = it }
            )
            if (imageState is AsyncImagePainter.State.Error) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.BrokenImage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    Text(stringResource(R.string.st_PurgeShot_PreviewUnavailable), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // Bottom scrim label
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Color.Black.copy(alpha = 0.45f),
                        RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Image, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
                    Text(
                        displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiScreenshotGrid(uris: List<Uri>, count: Int) {
    val displayUris = uris.take(4)
    val remaining = count - displayUris.size

    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val rows = displayUris.chunked(2)
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEachIndexed { idx, uri ->
                        Box(modifier = Modifier.weight(1f)) {
                            ExpressiveSurface(
                                modifier = Modifier.fillMaxWidth().height(90.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Box {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    if (idx == displayUris.lastIndex && remaining > 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "+$remaining",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Black,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    repeat(2 - row.size) { Box(modifier = Modifier.weight(1f)) {} }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(R.string.st_PurgeShot_ScreenshotsCount, count),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PurgePresetChip(
    preset: PurgeShotPreset,
    isAuto: Boolean,
    onClick: () -> Unit
) {
    val icon = iconFor(preset.iconName)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val autoBadge = stringResource(R.string.st_PurgeShot_AutoBadge)
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 420f),
        label = "chipScale"
    )
    ExpressiveSurface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (isAuto) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .height(86.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (isAuto) Modifier.border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f), RoundedCornerShape(22.dp)) else Modifier
            ),
        tonalElevation = if (isAuto) 1.dp else 0.dp,
        interactionSource = interaction
    ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ExpressiveSurface(
                    modifier = Modifier.size(28.dp),
                    shape = CircleShape,
                    color = if (isAuto) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, modifier = Modifier.size(16.dp), tint = if (isAuto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    preset.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = if (isAuto) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isAuto) {
                    Text(
                        autoBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp
                    )
                } else {
                    Text(
                        durationToHumane(preset.durationMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }
}

private fun durationToHumane(millis: Long): String {
    val s = millis / 1000
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60}m"
        s < 86400 -> "${s / 3600}h"
        else -> "${s / 86400}d"
    }
}

private fun iconFor(name: String): ImageVector = when (name.lowercase()) {
    "timer" -> Icons.Rounded.Timer
    "schedule" -> Icons.Rounded.Schedule
    "hourglass_top" -> Icons.Rounded.HourglassTop
    "hourglass_empty" -> Icons.Rounded.HourglassEmpty
    "today" -> Icons.Rounded.Today
    "date_range" -> Icons.Rounded.DateRange
    "wb_sunny" -> Icons.Rounded.WbSunny
    "nights_stay" -> Icons.Rounded.NightsStay
    "calendar_today" -> Icons.Rounded.CalendarToday
    "event_repeat" -> Icons.Rounded.EventRepeat
    "calendar_month" -> Icons.Rounded.CalendarMonth
    "auto_awesome" -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.Timer
}

private fun presetLabelFor(duration: Long): String = PurgeShotUtils.formatDurationLabel(duration)
