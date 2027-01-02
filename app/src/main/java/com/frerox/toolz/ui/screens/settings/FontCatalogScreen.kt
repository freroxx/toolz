/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.ui.screens.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.frerox.toolz.R
import com.frerox.toolz.data.skin.CustomFontMeta
import com.frerox.toolz.data.skin.FontCatalog
import com.frerox.toolz.data.skin.FontSpec
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.StaggeredEntrance
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzExpressiveTextButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveButton
import com.frerox.toolz.ui.components.ToolzTonalExpressiveIconButton
import com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.LiquidGlassDialogContainer
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.LocalVibrationManager
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface
import com.frerox.toolz.ui.components.ExpressiveBasicAlertDialog

/**
 * Full-screen Fonts catalog: live interactive specimen, custom .ttf/.otf importer
 * with explanatory info dialog, search, category filters, and built-in library.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontCatalogScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val vibrationManager = LocalVibrationManager.current
    val performanceMode = LocalPerformanceMode.current

    val activeFontId by viewModel.appFontId.collectAsState(initial = FontCatalog.DEFAULT_ID)
    val customFonts by viewModel.customFonts.collectAsState(initial = emptyList())
    val downloadedIds by viewModel.downloadedFontIds.collectAsState()
    val downloadingId by viewModel.downloadingFontId.collectAsState()
    val downloadError by viewModel.fontDownloadError.collectAsState()

    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf("All") }
    var specimenMode by remember { mutableIntStateOf(0) } // 0 = Title, 1 = Body, 2 = Numbers
    var showInfoDialog by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<CustomFontMeta?>(null) }
    var offlineFontName by remember { mutableStateOf<String?>(null) }

    val activeFamily = remember(activeFontId, customFonts, downloadedIds) {
        viewModel.resolveFontFamily(activeFontId, customFonts)
    }
    val activeName = remember(activeFontId, customFonts) {
        viewModel.fontDisplayName(activeFontId, customFonts)
    }
    val isDefaultActive = activeFontId == FontCatalog.DEFAULT_ID

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        importError = null
        viewModel.importCustomFont(uri) { result ->
            importing = false
            result
                .onSuccess { meta ->
                    vibrationManager?.vibrateClick()
                    Toast.makeText(
                        context,
                        context.getString(R.string.st_Fonts_imported_toast, meta.displayName),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                .onFailure { err ->
                    importError = err.message ?: context.getString(R.string.st_Fonts_import_failed)
                }
        }
    }

    val tagLabels = mapOf(
        "All" to stringResource(R.string.st_AppSkin_tag_all),
        "Offline" to stringResource(R.string.st_Fonts_tag_offline),
        "Expressive" to stringResource(R.string.st_Fonts_tag_expressive),
        "Modern" to stringResource(R.string.st_Fonts_tag_modern),
        "Rounded" to stringResource(R.string.st_Fonts_tag_rounded),
        "Readable" to stringResource(R.string.st_Fonts_tag_readable),
        "Serif" to stringResource(R.string.st_Fonts_tag_serif),
        "Mono" to stringResource(R.string.st_Fonts_tag_mono),
    )

    val trimmedQuery = query.trim()
    val filteredBuiltIns = remember(trimmedQuery, selectedTag, downloadedIds) {
        FontCatalog.BUILT_IN.filter { spec ->
            val isOfflineReady = spec.bundled || spec.id == FontCatalog.DEFAULT_ID || downloadedIds.contains(spec.id)
            val tagMatch = when (selectedTag) {
                "All" -> true
                "Offline" -> isOfflineReady
                else -> spec.category.wire == selectedTag
            }
            val queryMatch = trimmedQuery.isBlank() ||
                spec.name.contains(trimmedQuery, ignoreCase = true) ||
                spec.description.contains(trimmedQuery, ignoreCase = true) ||
                spec.category.wire.contains(trimmedQuery, ignoreCase = true)
            tagMatch && queryMatch
        }
    }
    val filteredCustom = remember(customFonts, trimmedQuery, selectedTag) {
        if (selectedTag != "All" && selectedTag != "Offline") emptyList()
        else customFonts.filter { meta ->
            trimmedQuery.isBlank() || meta.displayName.contains(trimmedQuery, ignoreCase = true)
        }
    }

    val openImportPicker = {
        vibrationManager?.vibrateClick()
        importError = null
        importPicker.launch(
            arrayOf(
                "font/ttf",
                "font/otf",
                "application/x-font-ttf",
                "application/x-font-opentype",
                "application/font-sfnt",
                "application/octet-stream",
            ),
        )
    }

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.st_Fonts_title),
                subtitle = stringResource(R.string.st_Fonts_subtitle, FontCatalog.BUILT_IN.size, activeName),
                navigationIcon = {
                    ExpressiveIconButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            onBack()
                        },
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(SettingsShape.Item)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.st_SettingsScreen_u1v2),
                        )
                    }
                },
                actions = {
                    ExpressiveIconButton(
                        onClick = {
                            vibrationManager?.vibrateClick()
                            showInfoDialog = true
                        },
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.st_Fonts_info_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .toolzBackground()
                .padding(top = padding.calculateTopPadding())
                .fadingEdges(top = 8.dp, bottom = 16.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Focal point: live specimen preview of the currently active font
            item(key = "specimen") {
                StaggeredEntrance(index = 0) {
                    ActiveFontSpecimenCard(
                        fontKey = activeFontId,
                        name = activeName,
                        fontFamily = activeFamily,
                        isCustom = FontCatalog.isCustomId(activeFontId),
                        isDefault = isDefaultActive,
                        specimenMode = specimenMode,
                        performanceMode = performanceMode,
                        onSpecimenModeChange = { specimenMode = it },
                        onReset = {
                            vibrationManager?.vibrateClick()
                            viewModel.selectFont(FontCatalog.DEFAULT_ID)
                        },
                    )
                }
            }

            // 2. Import custom font bar + dedicated info button
            item(key = "import_bar") {
                StaggeredEntrance(index = 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToolzTonalExpressiveButton(
                            onClick = openImportPicker,
                            enabled = !importing,
                            shape = SettingsShape.Item,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp),
                        ) {
                            if (importing) {
                                ToolzWavyCircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(R.string.st_Fonts_importing),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(R.string.st_Fonts_import_button),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        ToolzTonalExpressiveIconButton(
                            onClick = {
                                vibrationManager?.vibrateClick()
                                showInfoDialog = true
                            },
                            shape = SettingsShape.Item,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.st_Fonts_info_cd),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Inline error feedback for imports or downloads
            if (importError != null || downloadError != null) {
                item(key = "error_banner") {
                    val message = importError ?: downloadError?.second.orEmpty()
                    val failedId = if (importError == null) downloadError?.first else null
                    ErrorBannerCard(
                        message = message,
                        onRetry = if (failedId != null) {
                            {
                                viewModel.clearFontDownloadError()
                                viewModel.selectFont(failedId)
                            }
                        } else null,
                        onDismiss = {
                            importError = null
                            viewModel.clearFontDownloadError()
                        },
                    )
                }
            }

            // 3. Search input
            item(key = "search") {
                ExpressiveOutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.st_Fonts_search_hint)) },
                    singleLine = true,
                    shape = SettingsShape.Item,
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            ExpressiveIconButton(onClick = { query = "" }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.st_Fonts_clear_search_cd),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    ),
                )
            }

            // 4. Category filter chips
            item(key = "filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdges(left = 8.dp, right = 8.dp),
                ) {
                    items(FontCatalog.filterTags, key = { it }) { tag ->
                        ExpressiveFilterChip(
                            selected = selectedTag == tag,
                            onClick = {
                                vibrationManager?.vibrateClick()
                                selectedTag = tag
                            },
                            label = {
                                Text(
                                    tagLabels[tag] ?: tag,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selectedTag == tag) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                        )
                    }
                }
            }

            // 5. Custom imported fonts ("Your fonts")
            if (filteredCustom.isNotEmpty()) {
                item(key = "header_custom") {
                    SectionLabel(
                        text = stringResource(R.string.st_Fonts_header_custom),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(filteredCustom, key = { it.id }) { meta ->
                    val family = remember(meta.id, customFonts) {
                        viewModel.resolveFontFamily(meta.id, customFonts)
                    }
                    CustomFontCard(
                        meta = meta,
                        fontFamily = family,
                        selected = activeFontId == meta.id,
                        onSelect = {
                            vibrationManager?.vibrateClick()
                            viewModel.selectFont(meta.id)
                        },
                        onDelete = {
                            vibrationManager?.vibrateClick()
                            pendingDelete = meta
                        },
                    )
                }
            }

            // 6. Built-in library
            if (filteredBuiltIns.isNotEmpty()) {
                item(key = "header_library") {
                    SectionLabel(
                        text = stringResource(R.string.st_Fonts_header_library),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                itemsIndexed(filteredBuiltIns, key = { _, spec -> spec.id }) { index, spec ->
                    val isCached = spec.bundled || spec.id == FontCatalog.DEFAULT_ID || downloadedIds.contains(spec.id)
                    val isDownloading = downloadingId == spec.id
                    val previewFamily = remember(spec.id, isCached) {
                        if (isCached) viewModel.resolveFontFamily(spec.id, customFonts)
                        else FontFamily.Default
                    }
                    FontCatalogCard(
                        spec = spec,
                        fontFamily = previewFamily,
                        selected = activeFontId == spec.id,
                        isCached = isCached,
                        isDownloading = isDownloading,
                        performanceMode = performanceMode,
                        onClick = {
                            if (isDownloading) return@FontCatalogCard
                            vibrationManager?.vibrateClick()
                            viewModel.clearFontDownloadError()
                            if (!isCached && !viewModel.hasInternetForFonts()) {
                                offlineFontName = spec.name
                                return@FontCatalogCard
                            }
                            viewModel.selectFont(
                                fontId = spec.id,
                                onOffline = { name -> offlineFontName = name },
                            )
                        },
                    )
                }
            }

            // 7. Empty state (search + filter miss)
            if (filteredBuiltIns.isEmpty() && filteredCustom.isEmpty()) {
                item(key = "empty") {
                    ExpressiveCard(
                        shape = SettingsShape.Section,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        compactGlass = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.st_Fonts_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.st_Fonts_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            ToolzTonalExpressiveButton(
                                onClick = {
                                    query = ""
                                    selectedTag = "All"
                                },
                                shape = SettingsShape.Item,
                            ) {
                                Text(stringResource(R.string.st_Fonts_clear_filters), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInfoDialog) {
        FontFileInfoDialog(onDismiss = { showInfoDialog = false })
    }

    pendingDelete?.let { target ->
        DeleteCustomFontDialog(
            fontName = target.displayName,
            onConfirm = {
                viewModel.deleteCustomFont(target.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    offlineFontName?.let { name ->
        NoInternetFontDialog(
            fontName = name,
            onViewOffline = {
                offlineFontName = null
                selectedTag = "Offline"
            },
            onDismiss = { offlineFontName = null },
        )
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ActiveFontSpecimenCard(
    fontKey: String,
    name: String,
    fontFamily: FontFamily,
    isCustom: Boolean,
    isDefault: Boolean,
    specimenMode: Int,
    performanceMode: Boolean,
    onSpecimenModeChange: (Int) -> Unit,
    onReset: () -> Unit,
) {
    val sampleOptions = listOf(
        stringResource(R.string.st_Fonts_mode_title),
        stringResource(R.string.st_Fonts_mode_body),
        stringResource(R.string.st_Fonts_mode_nums),
    )

    ExpressiveCard(
        shape = SettingsShape.Section,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.st_Fonts_active_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    )
                    AnimatedContent(
                        targetState = Triple(fontKey, name, fontFamily),
                        transitionSpec = {
                            if (performanceMode) fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                            else (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 })
                                .togetherWith(fadeOut(tween(130)) + slideOutVertically(tween(130)) { -it / 5 })
                        },
                        label = "activeFontName",
                    ) { (_, displayName, fam) ->
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = fam),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = !isDefault,
                    enter = fadeIn(tween(if (performanceMode) 0 else 160)),
                    exit = fadeOut(tween(if (performanceMode) 0 else 120)),
                ) {
                    ToolzExpressiveTextButton(onClick = onReset) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.st_Fonts_reset),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Specimen body text crossfades smoothly on font or preview mode switch
            AnimatedContent(
                targetState = Triple(fontKey, specimenMode, fontFamily),
                transitionSpec = {
                    if (performanceMode) fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    else (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240)))
                        .togetherWith(fadeOut(tween(140)))
                },
                label = "activeFontSpecimen",
            ) { (_, mode, fam) ->
                when (mode) {
                    0 -> Text(
                        text = "Aa Bb Cc",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontFamily = fam,
                            lineHeight = 52.sp,
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    1 -> Text(
                        text = stringResource(R.string.st_Fonts_specimen_pangram),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = fam,
                            lineHeight = 24.sp,
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.92f),
                    )
                    else -> Text(
                        text = "0123456789  12:45  98%",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = fam,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                    )
                }
            }

            if (isCustom) {
                Text(
                    text = stringResource(R.string.st_Fonts_custom_local_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
            }

            ToolzConnectedButtonGroup(
                selectedIndex = specimenMode,
                options = sampleOptions,
                onOptionSelected = onSpecimenModeChange,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FontCatalogCard(
    spec: FontSpec,
    fontFamily: FontFamily,
    selected: Boolean,
    isCached: Boolean,
    isDownloading: Boolean,
    performanceMode: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(if (performanceMode) 0 else 180),
        label = "fontCardBg",
    )
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
        },
        animationSpec = tween(if (performanceMode) 0 else 200),
        label = "fontCardBorder",
    )
    val border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)

    ExpressiveCard(
        onClick = onClick,
        shape = SettingsShape.Item,
        containerColor = containerColor,
        contentColor = contentColor,
        border = border,
        compactGlass = true,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                role = Role.RadioButton
                contentDescription = if (selected) "${spec.name}, active" else spec.name
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Left specimen monogram rendered in the font itself
            ExpressiveSurface(
                shape = SettingsShape.Inner,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.size(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = spec.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = fontFamily),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaParts = buildList {
                    add(spec.category.wire)
                    if (spec.variable) add(stringResource(R.string.st_Fonts_variable))
                    if (!isCached && spec.approxSizeKb > 0) add("${spec.approxSizeKb} KB")
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Right state indicator with smooth transition between check, spinner, and download
            val badgeState = when {
                isDownloading -> 1
                selected -> 2
                !isCached -> 3
                else -> 0
            }
            AnimatedContent(
                targetState = badgeState,
                transitionSpec = {
                    if (performanceMode) fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    else (fadeIn(tween(180)) + scaleIn(initialScale = 0.7f, animationSpec = tween(180)))
                        .togetherWith(fadeOut(tween(110)))
                },
                label = "fontBadgeState",
            ) { state ->
                when (state) {
                    1 -> ToolzWavyCircularProgressIndicator(modifier = Modifier.size(22.dp))
                    2 -> ExpressiveSurface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    3 -> Icon(
                        Icons.Rounded.CloudDownload,
                        contentDescription = stringResource(R.string.st_Fonts_download_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp),
                    )
                    else -> Spacer(Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun CustomFontCard(
    meta: CustomFontMeta,
    fontFamily: FontFamily,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val sizeKb = (meta.sizeBytes / 1024L).coerceAtLeast(1L)

    ExpressiveCard(
        onClick = onSelect,
        shape = SettingsShape.Item,
        containerColor = containerColor,
        contentColor = contentColor,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        },
        compactGlass = true,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveSurface(
                shape = SettingsShape.Inner,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = fontFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = meta.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = fontFamily),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val kind = stringResource(
                    if (meta.isVariable) R.string.st_Fonts_variable else R.string.st_Fonts_static,
                )
                Text(
                    text = "${stringResource(R.string.st_Fonts_custom_label)} · $kind · ${sizeKb} KB",
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (selected) {
                ExpressiveSurface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            ExpressiveIconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.st_Fonts_delete_cd, meta.displayName),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ErrorBannerCard(
    message: String,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ExpressiveSurface(
        shape = SettingsShape.Item,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .padding(top = 2.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onRetry != null) {
                    ToolzExpressiveTextButton(onClick = onRetry) {
                        Text(
                            stringResource(R.string.st_Fonts_retry),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                ToolzExpressiveTextButton(onClick = onDismiss) {
                    Text(
                        stringResource(R.string.st_Fonts_dismiss),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FontFileInfoDialog(onDismiss: () -> Unit) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveSurface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.st_Fonts_info_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            InfoPoint(
                title = stringResource(R.string.st_Fonts_info_what_title),
                body = stringResource(R.string.st_Fonts_info_what_body),
            )
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            InfoPoint(
                title = stringResource(R.string.st_Fonts_info_formats_title),
                body = stringResource(R.string.st_Fonts_info_formats_body),
            )
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            InfoPoint(
                title = stringResource(R.string.st_Fonts_info_var_title),
                body = stringResource(R.string.st_Fonts_info_var_body),
            )
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            InfoPoint(
                title = stringResource(R.string.st_Fonts_info_privacy_title),
                body = stringResource(R.string.st_Fonts_info_privacy_body),
            )
            ExpressiveDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            InfoPoint(
                title = stringResource(R.string.st_Fonts_info_where_title),
                body = stringResource(R.string.st_Fonts_info_where_body),
            )

            Spacer(Modifier.height(4.dp))
            ToolzExpressiveButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.st_Fonts_info_got_it), fontWeight = FontWeight.Bold)
            }
        }
    }

    ExpressiveBasicAlertDialog(onDismissRequest = onDismiss) {
        if (liquidGlass) {
            LiquidGlassDialogContainer(
                backdrop = backdrop,
                shape = SettingsShape.Section,
                content = body,
            )
        } else {
            ExpressiveSurface(
                shape = SettingsShape.Section,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = { Column(content = body) },
            )
        }
    }
}

@Composable
private fun InfoPoint(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteCustomFontDialog(
    fontName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.st_Fonts_delete_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.st_Fonts_delete_body, fontName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolzExpressiveTextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.st_Common_Cancel))
                }
                Spacer(Modifier.width(8.dp))
                ToolzExpressiveButton(onClick = onConfirm) {
                    Text(stringResource(R.string.st_Fonts_delete_confirm), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    ExpressiveBasicAlertDialog(onDismissRequest = onDismiss) {
        if (liquidGlass) {
            LiquidGlassDialogContainer(
                backdrop = backdrop,
                shape = SettingsShape.Section,
                content = body,
            )
        } else {
            ExpressiveSurface(
                shape = SettingsShape.Section,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = { Column(content = body) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoInternetFontDialog(
    fontName: String,
    onViewOffline: () -> Unit,
    onDismiss: () -> Unit,
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current

    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveSurface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.st_Fonts_offline_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = stringResource(R.string.st_Fonts_offline_body, fontName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolzExpressiveTextButton(onClick = onViewOffline) {
                    Text(
                        stringResource(R.string.st_Fonts_offline_filter),
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(8.dp))
                ToolzExpressiveButton(onClick = onDismiss) {
                    Text(stringResource(R.string.st_Fonts_info_got_it), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    ExpressiveBasicAlertDialog(onDismissRequest = onDismiss) {
        if (liquidGlass) {
            LiquidGlassDialogContainer(
                backdrop = backdrop,
                shape = SettingsShape.Section,
                content = body,
            )
        } else {
            ExpressiveSurface(
                shape = SettingsShape.Section,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                content = { Column(content = body) },
            )
        }
    }
}
