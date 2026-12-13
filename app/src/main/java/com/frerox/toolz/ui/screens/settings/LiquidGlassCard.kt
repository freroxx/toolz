/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Uses backdrop library © Kyant, Apache License 2.0
 * https://github.com/Kyant0/AndroidLiquidGlass
 */

package com.frerox.toolz.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.IconShape
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.LiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.LiquidGlassDefaults
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassConfig
import com.frerox.toolz.ui.liquidglass.ToolzMarkGlass
import com.frerox.toolz.ui.liquidglass.rememberReducedMotionEnabled
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.LiquidSlider
import com.kyant.backdrop.catalog.components.LiquidToggle

/**
 * The authentic Liquid Glass settings card in [AppSkinScreen].
 *
 * Features:
 * - 1-to-1 [LiquidToggle] for enable/disable with cinematic transition
 * - Performance Mode toggle (uses standard M3 components instead of glass shaders)
 * - Three customization sliders: Glass Blur, Opacity, Lens Refraction
 * - All sliders wrapped with 20dp horizontal padding so the glass thumb never clips
 */
@Composable
fun LiquidGlassCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onEnableAnimation: () -> Unit = {},
    onToggleAnimation: ((Boolean) -> Unit)? = null,
    performanceMode: Boolean = false,
    onPerformanceModeChange: (Boolean) -> Unit = {},
    blurRadius: Float = LiquidGlassDefaults.BLUR_DP,
    onBlurRadiusChange: (Float) -> Unit = {},
    tintAlpha: Float = LiquidGlassDefaults.TINT_ALPHA,
    onTintAlphaChange: (Float) -> Unit = {},
    refraction: Float = LiquidGlassDefaults.REFRACTION_DP,
    onRefractionChange: (Float) -> Unit = {},
    onResetCustomization: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val vibrationManager = LocalVibrationManager.current
    val scheme = MaterialTheme.colorScheme
    val backdrop = LocalLiquidGlassBackdrop.current
    val reducedMotion = rememberReducedMotionEnabled()

    // Canvas fallback samples the themed surface (not the system dark flag,
    // which disagrees with the app theme when the user forces light/dark).
    val surfaceColor = scheme.surface
    val effectiveBackdrop = backdrop ?: rememberCanvasBackdrop {
        drawRect(surfaceColor)
    }

    // The slider section only animates when this card's own toggle flips it:
    // opening the screen with Liquid Glass already on must land settled, not
    // play the expand once behind the listener's back.
    var animateOnToggle by remember { mutableStateOf(false) }
    fun handleToggle(next: Boolean) {
        animateOnToggle = true
        vibrationManager?.vibrateClick()
        onToggle(next)
        if (onToggleAnimation != null) {
            onToggleAnimation(next)
        } else if (next) {
            onEnableAnimation()
        }
    }

    val cardTint by animateColorAsState(
        targetValue = if (enabled) {
            scheme.surfaceVariant.copy(alpha = 0.35f)
        } else {
            scheme.surfaceVariant.copy(alpha = 0.20f)
        },
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "liquidGlassCardTint",
    )

    // Slider drags preview locally and persist once on release. Writing each
    // move to DataStore used to recompose every glass surface in the app at
    // drag rate (the root config is provided from MainActivity). The local
    // values feed a subtree config override so this card still previews live,
    // and each `remember(prop)` resets when the persisted value lands (or
    // when Reset Defaults writes new props).
    val rootGlassConfig = LocalLiquidGlassConfig.current
    var localBlur by remember(blurRadius) { mutableFloatStateOf(blurRadius) }
    var localTint by remember(tintAlpha) { mutableFloatStateOf(tintAlpha) }
    var localRefraction by remember(refraction) { mutableFloatStateOf(refraction) }

    CompositionLocalProvider(
        LocalLiquidGlassConfig provides LiquidGlassConfig(
            blurRadiusDp = localBlur,
            tintAlpha = localTint,
            refractionDp = localRefraction,
            performanceMode = rootGlassConfig.performanceMode,
        ),
    ) {
    GlassCard(
        backdrop = backdrop,
        shape = SettingsShape.Section,
        tint = cardTint,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ── Main toggle row ──────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClick(
                        onClick = { handleToggle(!enabled) },
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // ── 3D Liquid Glass Jewel Icon Preview ───────────────────────
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(SettingsShape.Item),
                    contentAlignment = Alignment.Center,
                ) {
                    ToolzMarkGlass(
                        spec = IconCatalog.find(IconCatalog.DEFAULT_ID),
                        backdrop = effectiveBackdrop,
                        frame = IconShape.OCTAGON,
                        modifier = Modifier.size(42.dp),
                    )
                }

                // ── Title, Badge & Subtitle ──────────────────────────────────
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.st_LiquidGlass_Title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (enabled)
                                Color(0xFF9D5FFF).copy(alpha = 0.18f)
                            else
                                scheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                0.5.dp,
                                if (enabled) Color(0xFF9D5FFF).copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.25f),
                            ),
                        ) {
                            Text(
                                text = "12+",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (enabled) Color(0xFFC084FC) else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(
                            if (enabled) R.string.st_LiquidGlass_DescOn else R.string.st_LiquidGlass_DescOff
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        lineHeight = 16.sp,
                    )
                }

                // ── 1-to-1 Kyant LiquidToggle ───────────────────────────────
                LiquidToggle(
                    selected = { enabled },
                    onSelect = { next -> handleToggle(next) },
                    backdrop = effectiveBackdrop,
                )
            }

            // ── Expandable Customization Sliders ──────────────────────────────
            AnimatedVisibility(
                visible = enabled,
                enter = when {
                    reducedMotion -> fadeIn(tween(1))
                    animateOnToggle -> expandVertically(tween(380, easing = FastOutSlowInEasing)) +
                        fadeIn(tween(300, easing = FastOutSlowInEasing))
                    else -> EnterTransition.None
                },
                exit = when {
                    reducedMotion -> fadeOut(tween(1))
                    animateOnToggle -> shrinkVertically(tween(260, easing = FastOutSlowInEasing)) +
                        fadeOut(tween(200, easing = FastOutSlowInEasing))
                    else -> ExitTransition.None
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    HorizontalDivider(
                        color = scheme.outlineVariant.copy(alpha = 0.45f),
                        thickness = 0.5.dp,
                    )

                    // ── Performance Mode Row ─────────────────────────────────
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClick(onClick = {
                                vibrationManager?.vibrateClick()
                                onPerformanceModeChange(!performanceMode)
                            })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_PerformanceMode),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    if (performanceMode) R.string.st_LiquidGlass_PerformanceOn else R.string.st_LiquidGlass_PerformanceOff
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                lineHeight = 15.sp,
                            )
                        }
                        // Use LiquidToggle for the performance toggle (it's inside an enabled LG card)
                        LiquidToggle(
                            selected = { performanceMode },
                            onSelect = { next ->
                                vibrationManager?.vibrateClick()
                                onPerformanceModeChange(next)
                            },
                            backdrop = effectiveBackdrop,
                        )
                    }

                    HorizontalDivider(
                        color = scheme.outlineVariant.copy(alpha = 0.30f),
                        thickness = 0.5.dp,
                    )

                    // ── 1. Blur Radius Slider ────────────────────────────────
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_Blur),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                // Sliders stay interactive in performance mode (values
                                // apply again when it is off), so labels keep full colour.
                                color = scheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_DpValue, localBlur.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.primary,
                            )
                        }
                        // Wrap with Box + horizontal padding to prevent thumb clipping
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LiquidSlider(
                                value = { localBlur },
                                onValueChange = { localBlur = it },
                                onValueChangeFinished = { onBlurRadiusChange(localBlur) },
                                valueRange = LiquidGlassDefaults.BLUR_MIN_DP..LiquidGlassDefaults.BLUR_MAX_DP,
                                visibilityThreshold = 0.05f,
                                backdrop = effectiveBackdrop,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }

                    // ── 2. Tint / Opacity Slider ─────────────────────────────
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_Opacity),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                // Sliders stay interactive in performance mode (values
                                // apply again when it is off), so labels keep full colour.
                                color = scheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_OpacityValue, (localTint * 100).toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.primary,
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LiquidSlider(
                                value = { localTint },
                                onValueChange = { localTint = it },
                                onValueChangeFinished = { onTintAlphaChange(localTint) },
                                valueRange = LiquidGlassDefaults.TINT_MIN..LiquidGlassDefaults.TINT_MAX,
                                visibilityThreshold = 0.005f,
                                backdrop = effectiveBackdrop,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }

                    // ── 3. Refraction Slider ─────────────────────────────────
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_Refraction),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                // Sliders stay interactive in performance mode (values
                                // apply again when it is off), so labels keep full colour.
                                color = scheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_DpValue, localRefraction.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.primary,
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LiquidSlider(
                                value = { localRefraction },
                                onValueChange = { localRefraction = it },
                                onValueChangeFinished = { onRefractionChange(localRefraction) },
                                valueRange = LiquidGlassDefaults.REFRACTION_MIN_DP..LiquidGlassDefaults.REFRACTION_MAX_DP,
                                visibilityThreshold = 0.05f,
                                backdrop = effectiveBackdrop,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }

                    // ── Reset button ─────────────────────────────────────────
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        LiquidButton(
                            onClick = {
                                vibrationManager?.vibrateClick()
                                onResetCustomization()
                            },
                            backdrop = effectiveBackdrop,
                            tint = scheme.primary,
                            // Button tint is scheme.primary; onPrimary guarantees contrast.
                            // Label uses the shared M3 button text style, no
                            // extra inner padding fighting the button padding.
                            contentColor = scheme.onPrimary,
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.st_LiquidGlass_ResetDefaults),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
    }
}
