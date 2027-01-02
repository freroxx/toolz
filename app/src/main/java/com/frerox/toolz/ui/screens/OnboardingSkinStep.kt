/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.data.skin.FontCatalog
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.LegacySkins
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.MediumExpressiveShape
import com.frerox.toolz.ui.components.SmallExpressiveShape
import com.frerox.toolz.ui.components.ToolzMarkThemed
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Onboarding App Skin step: pick an icon preset + optional skin.
 * Skippable, polished, offline-first (legacy skins bundled).
 */
@Composable
fun StyleStep(
    state: OnboardingViewModel.OnboardingState,
    onIconPresetChange: (String) -> Unit,
    onIconShapeChange: (String) -> Unit,
    onIconAdaptChange: (Boolean) -> Unit,
    onFontChange: (String) -> Unit,
    resolveFontFamily: (String) -> FontFamily,
    onSkinApply: (com.frerox.toolz.data.skin.SkinDto) -> Unit,
    onNext: () -> Unit,
    started: Boolean = true,
) {
    val offlineFonts = remember { FontCatalog.BUILT_IN.filter { it.bundled } }
    val scroll = rememberScrollState()
    val scheme = MaterialTheme.colorScheme
    val isDark = when (state.themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        OnboardingEntrance(started = started, index = 0) {
            SectionHeader(eyebrow = stringResource(R.string.st_AppSkin_ob_eyebrow), title = stringResource(R.string.st_AppSkin_ob_style_title))
        }
        Spacer(Modifier.height(8.dp))
        OnboardingEntrance(started = started, index = 1) {
            Text(
                stringResource(R.string.st_AppSkin_ob_style_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .fadingEdges(top = 12.dp, bottom = 32.dp),
        ) {
        OnboardingEntrance(started = started, index = 2) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardEyebrow(stringResource(R.string.st_AppSkin_header_app_icon))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.fillMaxWidth().horizontalFadingEdges(left = 10.dp, right = 10.dp),
                    ) {
                        items(IconCatalog.BUILT_IN) { spec ->
                            val sel = spec.id == state.iconPresetId
                            ExpressiveSurface(
                                onClick = { onIconPresetChange(spec.id) },
                                shape = SmallExpressiveShape,
                                color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = if (sel) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.size(72.dp),
                            ) {
                                androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                    ToolzMarkThemed(
                                        presetId = spec.id,
                                        isDark = isDark,
                                        dynamicColor = state.dynamicColor,
                                        scheme = scheme,
                                        shape = state.iconShape,
                                        adaptToTheme = state.iconAdaptTheme,
                                        followDynamic = state.iconFollowDynamic,
                                        modifier = Modifier.size(52.dp),
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "OCTAGON" to stringResource(R.string.st_AppSkin_shape_octagon),
                            "CIRCLE" to stringResource(R.string.st_AppSkin_shape_circle),
                        ).forEach { (s, label) ->
                            val sel = com.frerox.toolz.data.skin.IconShape.parse(state.iconShape) == com.frerox.toolz.data.skin.IconShape.parse(s)
                            ExpressiveSurface(
                                onClick = { onIconShapeChange(s) },
                                shape = SmallExpressiveShape,
                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                    Text(label, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelSmall, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    OnboardingToggleExpressive(
                        title = stringResource(R.string.st_AppSkin_adapt),
                        desc = stringResource(R.string.st_AppSkin_ob_adapt_desc),
                        icon = Icons.Rounded.Palette,
                        checked = state.iconAdaptTheme,
                        onCheckedChange = onIconAdaptChange,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        OnboardingEntrance(started = started, index = 3) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardEyebrow(stringResource(R.string.st_Fonts_ob_header))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        modifier = Modifier.fillMaxWidth().horizontalFadingEdges(left = 10.dp, right = 10.dp),
                    ) {
                        items(offlineFonts, key = { it.id }) { spec ->
                            val sel = spec.id == state.appFontId
                            val fam = remember(spec.id) { resolveFontFamily(spec.id) }
                            val bg by animateColorAsState(
                                targetValue = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                animationSpec = tween(180),
                                label = "obFontBg",
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (sel) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                animationSpec = tween(180),
                                label = "obFontBorder",
                            )
                            ExpressiveSurface(
                                onClick = { onFontChange(spec.id) },
                                shape = SmallExpressiveShape,
                                color = bg,
                                border = BorderStroke(if (sel) 2.dp else 1.dp, borderColor),
                                modifier = Modifier.width(120.dp).heightIn(min = 84.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "Aa",
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = fam),
                                        fontWeight = FontWeight.Bold,
                                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = spec.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fam),
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.st_Fonts_ob_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        OnboardingEntrance(started = started, index = 4) {
            ExpressiveCard(shape = MediumExpressiveShape, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CardEyebrow(stringResource(R.string.st_AppSkin_ob_skins_count, LegacySkins.ALL.take(4).size))
                    LegacySkins.ALL.take(4).forEach { skin ->
                        val sel = skin.id == state.activeSkinId
                        ExpressiveSurface(
                            onClick = { onSkinApply(skin) },
                            shape = SmallExpressiveShape,
                            color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            border = if (sel) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ToolzMarkThemed(
                                    presetId = skin.iconPresetId,
                                    isDark = isDark,
                                    dynamicColor = skin.dynamicColor,
                                    scheme = scheme,
                                    shape = skin.iconShape,
                                    adaptToTheme = skin.iconAdaptTheme,
                                    followDynamic = skin.iconFollowDynamic,
                                    modifier = Modifier.size(44.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(skin.name, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stringResource(
                                            R.string.st_AppSkin_made_by,
                                            skin.author?.takeIf { it.isNotBlank() } ?: "Toolz",
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                    )
                                    Text(skin.description ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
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
