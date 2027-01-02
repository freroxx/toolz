/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.frerox.toolz.R
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.IconShape
import com.frerox.toolz.data.skin.PinResult
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.ToolzMarkThemed
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.liquidglass.LiquidGlassChip
import com.frerox.toolz.ui.liquidglass.ToolzMarkGlass
import com.frerox.toolz.ui.liquidglass.GlassCard
import com.frerox.toolz.ui.liquidglass.liquidGlassEffect
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.launch
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

/**
 * Full-screen Icon Catalog: search, filter, preview, apply.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconCatalogScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: () -> Unit,
) {
    val vibrationManager = LocalVibrationManager.current

    val themeMode by viewModel.themeMode.collectAsState(initial = "SYSTEM")
    val dynamicColor by viewModel.dynamicColor.collectAsState(initial = true)
    val presetId by viewModel.appIconPresetId.collectAsState(initial = "grape-haze")
    val shape by viewModel.appIconShape.collectAsState(initial = "HEXAGON")
    val adaptTheme by viewModel.appIconAdaptTheme.collectAsState(initial = true)
    val followDynamic by viewModel.appIconFollowDynamic.collectAsState(initial = true)
    val iconGradient by viewModel.appIconGradientEnabled.collectAsState(initial = true)
    val liquidGlassModeEnabled by viewModel.liquidGlassModeEnabled.collectAsState(initial = false)
    val liquidGlassDisabledIconIds by viewModel.liquidGlassDisabledIconIds.collectAsState(initial = emptySet())
    val catalogBackdrop = LocalLiquidGlassBackdrop.current

    var query by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("All") }

    // Long-press pins the tile with real art, bypassing any launcher icon pack.
    val pinContext = LocalContext.current
    val pinAddedText = stringResource(R.string.st_AppSkin_pin_added)
    val pinUpdatedText = stringResource(R.string.st_AppSkin_pin_updated)
    val pinUnsupportedText = stringResource(R.string.st_AppSkin_pin_unsupported)
    val pinFailedText = stringResource(R.string.st_AppSkin_pin_failed)
    var pinMessage by remember { mutableStateOf<String?>(null) }
    val showPinResult: (PinResult) -> Unit = { result ->
        pinMessage = when (result) {
            PinResult.Pinned -> pinAddedText
            PinResult.Updated -> pinUpdatedText
            PinResult.Unsupported -> pinUnsupportedText
            PinResult.Failed -> pinFailedText
        }
    }
    LaunchedEffect(pinMessage) {
        val message = pinMessage ?: return@LaunchedEffect
        Toast.makeText(pinContext, message, Toast.LENGTH_SHORT).show()
        pinMessage = null
    }

    val isDark = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    val scheme = MaterialTheme.colorScheme
    val current = IconCatalog.find(presetId)
    val scope = rememberCoroutineScope()
    var pendingUndoPreset by remember { mutableStateOf<String?>(null) }
    var pendingTargetPreset by remember { mutableStateOf<String?>(null) }
    val hasCustomPhoto = remember(presetId) {
        presetId == IconCatalog.CUSTOM_ID &&
            com.frerox.toolz.data.skin.CustomIconManager.exists(pinContext)
    }

    pendingUndoPreset?.let { previousId ->
        IconChangeRestartDialog(
            onConfirmRestart = {
                val target = pendingTargetPreset
                pendingUndoPreset = null
                pendingTargetPreset = null
                scope.launch {
                    if (target != null) {
                        awaitIconPresetPersisted(viewModel.appIconPresetId, target)
                    }
                    restartToolzApp(pinContext)
                }
            },
            onCancelUndo = {
                pendingUndoPreset = null
                pendingTargetPreset = null
                viewModel.setAppIconPresetId(previousId)
                Toast.makeText(pinContext, pinContext.getString(R.string.st_Onboarding_IconUndone), Toast.LENGTH_SHORT).show()
            },
        )
    }
    val trimmedQuery = query.trim()
    val filtered = IconCatalog.BUILT_IN.filter {
        (tag == "All" || it.tag == tag) &&
            (trimmedQuery.isBlank() || it.name.contains(trimmedQuery, true) ||
                it.id.contains(trimmedQuery, true) || it.tag.contains(trimmedQuery, true))
    }

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_AppSkin_catalog_title),
                subtitle = stringResource(R.string.st_AppSkin_catalog_sub, IconCatalog.BUILT_IN.size, current.name),
                navigationIcon = {
                    ExpressiveIconButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            onBack()
                        },
                        modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.st_SettingsScreen_u1v2))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                largeFlexible = true,
                modifier = Modifier.statusBarsPadding(),
            )
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().toolzBackground().padding(top = padding.calculateTopPadding())
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live preview of current selection
            Text(
                stringResource(R.string.st_AppSkin_catalog_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
            // Live preview of current selection — fixed height so long names never shift the screen.
            if (liquidGlassModeEnabled) {
                GlassCard(
                    backdrop = catalogBackdrop,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().height(116.dp),
                ) {
                    Row(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        ToolzMarkGlass(
                            spec = current,
                            backdrop = catalogBackdrop,
                            frame = IconShape.parse(shape) ?: IconShape.OCTAGON,
                            isDark = isDark,
                            modifier = Modifier.size(76.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            // The glass preview always draws the official
                            // Liquid Glass mark, whatever preset is picked.
                            Text(stringResource(R.string.st_LiquidGlass_Title), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${iconShapeLabel(shape).lowercase()} · ${iconTagLabel(current.tag).lowercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                ExpressiveSurface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth().height(116.dp),
                ) {
                    Row(modifier = Modifier.padding(16.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        if (hasCustomPhoto) {
                            com.frerox.toolz.ui.components.ToolzMark(
                                presetId = presetId,
                                shape = shape,
                                adaptToTheme = adaptTheme,
                                followDynamic = followDynamic,
                                iconGradient = iconGradient,
                                modifier = Modifier.size(76.dp),
                            )
                        } else {
                            ToolzMarkThemed(
                                presetId = presetId,
                                isDark = isDark,
                                dynamicColor = dynamicColor,
                                scheme = scheme,
                                shape = shape,
                                adaptToTheme = adaptTheme,
                                followDynamic = followDynamic,
                                iconGradient = iconGradient,
                                modifier = Modifier.size(76.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (hasCustomPhoto) stringResource(R.string.st_AppSkin_custom_title) else current.name,
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${iconShapeLabel(shape).lowercase()} · ${iconTagLabel(current.tag).lowercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            val searchFieldGlassModifier = Modifier.fillMaxWidth().liquidGlassEffect(shape = RoundedCornerShape(16.dp))
            ExpressiveOutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.st_AppSkin_search_icons)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        ExpressiveIconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, null, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                modifier = searchFieldGlassModifier,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = if (liquidGlassModeEnabled) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    focusedContainerColor = if (liquidGlassModeEnabled) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    unfocusedBorderColor = if (liquidGlassModeEnabled) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                ),
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.fillMaxWidth().horizontalFadingEdges(left = 12.dp, right = 12.dp),
            ) {
                items(IconCatalog.tags) { t ->
                    val sel = t == tag
                    if (liquidGlassModeEnabled) {
                        LiquidGlassChip(
                            selected = sel,
                            onClick = {
                                vibrationManager?.vibrateClick()
                                tag = t
                            },
                            backdrop = catalogBackdrop,
                            modifier = Modifier,
                        ) {
                            Text(
                                iconTagLabel(t),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        ExpressiveSurface(
                            onClick = {
                                vibrationManager?.vibrateClick()
                                tag = t
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.bouncyClick {},
                        ) {
                            Text(
                                iconTagLabel(t),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp),
                modifier = Modifier.fillMaxSize().fadingEdges(top = 12.dp, bottom = 12.dp).padding(bottom = 24.dp),
            ) {
                if (filtered.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(R.string.st_News_no_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                items(filtered, key = { it.id }) { spec ->
                    val selected = spec.id == presetId
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ExpressiveSurface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            ),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier.size(104.dp).bouncyClick(
                                onClick = {
                                    if (spec.id != presetId) {
                                        pendingUndoPreset = presetId
                                        pendingTargetPreset = spec.id
                                        viewModel.setAppIconPresetId(spec.id)
                                    }
                                },
                                onLongClick = { viewModel.pinPresetToHome(spec.id, showPinResult) },
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(12.dp)) {
                                ToolzMarkThemed(
                                    presetId = spec.id,
                                    isDark = isDark,
                                    dynamicColor = dynamicColor,
                                    scheme = scheme,
                                    shape = shape,
                                    adaptToTheme = adaptTheme,
                                    followDynamic = followDynamic,
                                    iconGradient = iconGradient,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            spec.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
