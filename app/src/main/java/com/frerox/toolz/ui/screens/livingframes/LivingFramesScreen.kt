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

package com.frerox.toolz.ui.screens.livingframes

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import com.frerox.toolz.ui.components.ExpressiveSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.frerox.toolz.R
import com.frerox.toolz.data.livingframes.LivingFrame
import com.frerox.toolz.data.livingframes.LivingFrameEngine
import com.frerox.toolz.data.livingframes.LivingFrameEstimate
import com.frerox.toolz.data.livingframes.LivingFrameFit
import com.frerox.toolz.data.livingframes.LivingFrameFps
import com.frerox.toolz.data.livingframes.LivingFrameLoopMode
import android.appwidget.AppWidgetManager
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.frerox.toolz.data.livingframes.LivingFrameLoopTransition
import com.frerox.toolz.data.livingframes.LivingFrameQuality
import com.frerox.toolz.data.livingframes.LivingFrameType
import com.frerox.toolz.data.livingframes.LivingFramesRepository
import com.frerox.toolz.ui.components.ExpressiveCard
import com.frerox.toolz.ui.components.ExpressiveSwitch
import com.frerox.toolz.ui.components.ExtraLargeExpressiveShape
import com.frerox.toolz.ui.components.ExpressiveLoadingIndicator
import com.frerox.toolz.ui.components.ExpressiveTopAppBar
import com.frerox.toolz.ui.components.LargeExpressiveShape
import com.frerox.toolz.ui.components.SmallExpressiveShape
import com.frerox.toolz.ui.components.SquircleShape
import com.frerox.toolz.ui.components.ToolzConnectedButtonGroup
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.liquidglass.LiquidGlassDialogContainer
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassBackdrop
import com.frerox.toolz.ui.liquidglass.LocalLiquidGlassEnabled
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveDropdownMenu
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface
import com.frerox.toolz.ui.components.ExpressiveBasicAlertDialog

private enum class Source(
    @StringRes val titleRes: Int,
    @StringRes val hintRes: Int,
    val icon: ImageVector
) {
    GIF(R.string.lw_source_gif, R.string.lw_source_gif_hint, Icons.Rounded.Gif),
    VIDEO(R.string.lw_source_video, R.string.lw_source_video_hint, Icons.Rounded.Videocam),
    PHOTO(R.string.lw_source_photo, R.string.lw_source_photo_hint, Icons.Rounded.Photo),
    SLIDESHOW(
        R.string.lw_source_slideshow,
        R.string.lw_source_slideshow_hint,
        Icons.Rounded.Slideshow
    )
}

/** Nominal dp widths of a launcher cell block, so corner radius previews at true proportion. */
private enum class Aspect(
    @StringRes val labelRes: Int,
    val ratio: Float,
    val nominalWidthDp: Float
) {
    SQUARE(R.string.lw_aspect_square, 1f, 156f),
    WIDE(R.string.lw_aspect_wide, 2f, 320f),
    TALL(R.string.lw_aspect_tall, 0.5f, 156f)
}

private val CAPTURE_FPS_CHOICES = listOf(15, 24, 25, 30, 50, 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LivingDialog(
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    content: @Composable () -> Unit,
    confirm: @Composable () -> Unit,
    dismiss: (@Composable () -> Unit)? = null
) {
    val liquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current
    ExpressiveBasicAlertDialog(onDismissRequest = onDismiss) {
        val body: @Composable () -> Unit = {
            Column(
                Modifier.padding(24.dp).imePadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                title()
                content()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismiss?.invoke()
                    if (dismiss != null) Spacer(Modifier.width(8.dp))
                    confirm()
                }
            }
        }
        if (liquidGlass) {
            LiquidGlassDialogContainer(
                backdrop = backdrop,
                shape = ExtraLargeExpressiveShape,
                content = { body() }
            )
        } else {
            ExpressiveSurface(
                shape = ExtraLargeExpressiveShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) { body() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LivingWidgetsScreen(
    onBack: () -> Unit,
    viewModel: LivingFramesViewModel = hiltViewModel()
) {
    val performanceMode = LocalPerformanceMode.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val placed by viewModel.placed.collectAsStateWithLifecycle()
    val placedLoaded by viewModel.placedLoaded.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val selected = ui.selected

    var showSources by rememberSaveable { mutableStateOf(false) }
    var showQuality by rememberSaveable { mutableStateOf(false) }
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var playing by rememberSaveable { mutableStateOf(false) }
    var aspect by rememberSaveable { mutableStateOf(Aspect.SQUARE) }
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    var pinHelpId by rememberSaveable { mutableStateOf<String?>(null) }
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }

    // Preview player lives at screen level, not inside the stage list item:
    // scrolling the stage off-screen must not dispose/release it mid-play.
    var previewPlayer by remember(selected?.id) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(selected?.id) {
        onDispose {
            previewPlayer?.let {
                runCatching { if (it.isPlaying) it.stop() }
                runCatching { it.release() }
            }
            previewPlayer = null
        }
    }

    // Imports, deletes and external pins can change the selected set without
    // going through the library tile. Reset to paused so preview only plays
    // when the user chooses to play it.
    LaunchedEffect(selected?.id) { playing = false }

    LaunchedEffect(Unit) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    LaunchedEffect(ui.importError) {
        val error = ui.importError
        if (error != null) {
            // Persistent until acted on: a timed-out error used to vanish
            // with no way back to Retry.
            val result = snackbar.showSnackbar(
                message = error,
                actionLabel = context.getString(R.string.lw_import_retry),
                duration = SnackbarDuration.Indefinite
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.retryImport()
            } else {
                viewModel.clearImportError()
            }
        }
    }

    BackHandler(enabled = ui.import != null) { showLeaveDialog = true }

    val gifPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        it?.let(viewModel::importGif)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        it?.let(viewModel::onVideoPicked)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        it?.let(viewModel::importPhoto)
    }
    val slidesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(LivingFramesRepository.MAX_SLIDES)
    ) { if (it.isNotEmpty()) viewModel.importSlideshow(it) }

    fun openSources() {
        showQuality = false
        showSources = true
    }

    fun pick(source: Source) {
        showSources = false
        // Don't let the user pick media that will only be rejected: an
        // import (or a video probe) is already running.
        if (ui.import != null || ui.probingVideo) {
            scope.launch {
                snackbar.showSnackbar(context.getString(R.string.lw_already_importing))
            }
            return
        }
        when (source) {
            Source.GIF -> gifPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            Source.VIDEO -> videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            Source.PHOTO -> photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            Source.SLIDESHOW -> slidesPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    fun pin(frame: LivingFrame) {
        val mgr = context.getSystemService(AppWidgetManager::class.java)
        if (mgr == null || !mgr.isRequestPinAppWidgetSupported) {
            pinHelpId = frame.id
            return
        }
        if (viewModel.pinToHome(frame)) {
            scope.launch { snackbar.showSnackbar(context.getString(R.string.lw_pin_added)) }
        } else {
            pinHelpId = frame.id
        }
    }

    // ── Dialogs & sheets ─────────────────────────────────────────────────

    ui.import?.let { imp ->
        if (!ui.importHidden) {
            LivingDialog(
                onDismiss = viewModel::hideImport,
                title = {
                    Text(
                        imp.label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Null progress = worker hasn't reported a frame
                        // yet: indeterminate, not a stuck-looking 0%.
                        imp.progress?.let { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${(p * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                        if (imp.progress != null) {
                            com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                                progress = { imp.progress ?: 0f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            stringResource(R.string.lw_import_keep_using),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (ui.importStaleWaiting) {
                            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = viewModel::restartImport) {
                                Text(stringResource(R.string.lw_import_restart))
                            }
                        }
                    }
                },
                confirm = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = viewModel::hideImport) {
                        Text(stringResource(R.string.lw_run_background))
                    }
                },
                dismiss = {
                    com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = viewModel::cancelImport) {
                        Text(stringResource(R.string.lw_cancel))
                    }
                }
            )
        }
    }

    if (ui.probingVideo) {
        LivingDialog(
            onDismiss = { viewModel.cancelVideoProbe() },
            title = {
                Text(
                    stringResource(R.string.lw_video_loading),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            content = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressiveLoadingIndicator()
                }
            },
            confirm = {},
            dismiss = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = viewModel::cancelVideoProbe) {
                    Text(stringResource(R.string.lw_cancel))
                }
            }
        )
    }

    if (showLeaveDialog) {
        LivingDialog(
            onDismiss = { showLeaveDialog = false },
            title = {
                Text(
                    stringResource(R.string.lw_leave_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            content = { Text(stringResource(R.string.lw_leave_body)) },
            confirm = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        showLeaveDialog = false
                        onBack()
                    }
                ) { Text(stringResource(R.string.lw_leave_anyway)) }
            },
            dismiss = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(R.string.lw_leave_keep))
                }
            }
        )
    }

    val deleteFrame = ui.frames.firstOrNull { it.id == deleteTargetId }
    LaunchedEffect(deleteTargetId, deleteFrame) {
        if (deleteTargetId != null && deleteFrame == null) deleteTargetId = null
    }
    if (deleteTargetId != null && deleteFrame != null) {
        LivingDialog(
            onDismiss = { deleteTargetId = null },
            title = {
                Text(
                    stringResource(R.string.lw_delete_title, livingFrameDisplayName(deleteFrame)),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            content = {
                Text(
                    stringResource(
                        if (!placedLoaded || placed.isEmpty()) R.string.lw_delete_body
                        else R.string.lw_delete_body_placed
                    )
                )
            },
            confirm = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = {
                        deleteTargetId = null
                        viewModel.delete(deleteFrame.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.lw_delete)) }
            },
            dismiss = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { deleteTargetId = null }) {
                    Text(stringResource(R.string.lw_keep))
                }
            }
        )
    }

    val renameFrame = ui.frames.firstOrNull { it.id == renameTargetId }
    LaunchedEffect(renameTargetId, renameFrame) {
        if (renameTargetId != null && renameFrame == null) renameTargetId = null
    }
    if (renameTargetId != null && renameFrame != null) {
        val saveIfValid = {
            if (renameText.isNotBlank()) {
                viewModel.setName(renameFrame.id, renameText.trim().take(40))
                renameTargetId = null
            }
        }
        LivingDialog(
            onDismiss = { renameTargetId = null },
            title = {
                Text(
                    stringResource(R.string.lw_rename),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            content = {
                ExpressiveOutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(40) },
                    label = { Text(stringResource(R.string.lw_rename)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { saveIfValid() }),
                    supportingText = {
                        if (renameText.isBlank()) {
                            Text(
                                stringResource(R.string.lw_name_required),
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text("${renameText.length}/40")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirm = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = saveIfValid) { Text(stringResource(R.string.lw_save)) }
            },
            dismiss = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { renameTargetId = null }) {
                    Text(stringResource(R.string.lw_cancel))
                }
            }
        )
    }

    val detailsFrame = ui.frames.firstOrNull { it.id == detailsId }
    LaunchedEffect(detailsId, detailsFrame) {
        if (detailsId != null && detailsFrame == null) detailsId = null
    }
    if (detailsFrame != null) {
        DetailsDialog(frame = detailsFrame, onDismiss = { detailsId = null })
    }

    val pinHelpFrame = ui.frames.firstOrNull { it.id == pinHelpId }
    LaunchedEffect(pinHelpId, pinHelpFrame) {
        if (pinHelpId != null && pinHelpFrame == null) pinHelpId = null
    }
    if (pinHelpFrame != null) {
        LivingDialog(
            onDismiss = { pinHelpId = null },
            title = {
                Text(
                    stringResource(R.string.lw_pin_help_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            content = {
                Text(stringResource(R.string.lw_pin_help_body, livingFrameDisplayName(pinHelpFrame)))
            },
            confirm = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = { pinHelpId = null }) {
                    Text(stringResource(R.string.lw_got_it))
                }
            }
        )
    }

    if (showSources) {
        ExpressiveModalBottomSheet(onDismissRequest = { showSources = false }) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.lw_source_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.lw_source_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SourceGrid(onPick = ::pick)
                ImportQualityRow(
                    quality = ui.importQuality,
                    expanded = showQuality,
                    onToggle = { showQuality = !showQuality },
                    onChange = viewModel::setImportQuality
                )
                }
            }
        }
    }

    ui.pendingVideo?.let { pv ->
        ClipSheet(
            pending = pv,
            viewModel = viewModel,
            quality = ui.importQuality,
            onCancel = viewModel::cancelVideo,
            onConfirm = { start, length, fps, chosenQuality, includeAudio ->
                viewModel.confirmVideo(start, length, fps, chosenQuality, includeAudio = includeAudio)
            }
        )
    }

    // ── Screen ─────────────────────────────────────────────────────────────

    Scaffold(
        topBar = {
            ExpressiveTopAppBar(
                title = stringResource(R.string.lw_title),
                subtitle = stringResource(R.string.lw_subtitle),
                navigationIcon = {
                    ExpressiveIconButton(
                        // Same leave flow as system Back: the toolbar arrow
                        // must not bypass the "keep importing?" choice.
                        onClick = {
                            if (ui.import != null) showLeaveDialog = true else onBack()
                        },
                        modifier = Modifier
                            .padding(8.dp)
                            .clip(SmallExpressiveShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.lw_back)
                        )
                    }
                },
                actions = {
                    if (selected != null) {
                        ExpressiveIconButton(onClick = { openSources() }) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.lw_new)
                            )
                        }
                    }
                },
                modifier = Modifier.statusBarsPadding()
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (selected != null) {
                val liquidGlass = LocalLiquidGlassEnabled.current
                val barShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                val barContent: @Composable () -> Unit = {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        ToolzExpressiveButton(
                            onClick = { pin(selected) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp),
                            shape = LargeExpressiveShape
                        ) {
                            Icon(Icons.Rounded.AddToHomeScreen, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    if (!placedLoaded || placed.isEmpty()) R.string.lw_add_to_home
                                    else R.string.lw_add_another_copy
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (liquidGlass) {
                    ExpressiveCard(
                        onClick = {},
                        enabled = false,
                        shape = barShape,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        compactGlass = true
                    ) { barContent() }
                } else {
                    ExpressiveSurface(
                        shape = barShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shadowElevation = 12.dp
                    ) { barContent() }
                }
            }
        },
        containerColor = Color.Transparent
    ) { padding ->
        Box(
            Modifier.fillMaxSize().toolzBackground(),
            contentAlignment = Alignment.TopCenter
        ) {
            // One scrolling list for the whole screen: the stage is the
            // first item (it scrolls away), so every setting below stays
            // reachable at any screen height/font scale. A fixed stage
            // above a weighted list starved the list to zero height on
            // short/landscape screens.
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .then(if (performanceMode) Modifier else Modifier.fadingEdges(top = 12.dp, bottom = 24.dp))
                    .padding(top = padding.calculateTopPadding()),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 4.dp,
                        bottom = padding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (ui.import != null && ui.importHidden) {
                        item(key = "importProgress") {
                            ImportProgressCard(
                                state = ui.import!!,
                                onShow = viewModel::showImport,
                                onCancel = viewModel::cancelImport
                            )
                        }
                    }
                    when {
                        !ui.loaded -> item {
                            Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                                ExpressiveLoadingIndicator()
                            }
                        }

                        selected == null -> item(key = "empty") {
                            if (ui.loadFailed) {
                                LoadFailedCard(onRetry = viewModel::retryLoad)
                            } else {
                                EmptyState(
                                    quality = ui.importQuality,
                                    showQuality = showQuality,
                                    onToggleQuality = { showQuality = !showQuality },
                                    onQuality = viewModel::setImportQuality,
                                    onPick = ::pick,
                                    storage = ui.storage,
                                    cleaning = ui.cleaningStorage,
                                    onCleanup = viewModel::cleanupStorage
                                )
                            }
                        }

                        else -> {
                            item(key = "stage") {
                                StageSection(
                                    frame = selected,
                                    viewModel = viewModel,
                                    aspect = aspect,
                                    playing = playing,
                                    performanceMode = performanceMode,
                                    player = previewPlayer,
                                    onPlayerChange = { previewPlayer = it },
                                    placedCount = placed.size,
                                    onAspect = { aspect = it },
                                    onTogglePlay = { playing = !playing },
                                    onRename = {
                                        renameTargetId = selected.id
                                        renameText = selected.name
                                    },
                                    onDetails = { detailsId = selected.id },
                                    onDelete = { deleteTargetId = selected.id }
                                )
                            }
                            item(key = "library") {
                                Library(
                                    frames = ui.frames,
                                    selectedId = selected.id,
                                    coverOf = viewModel::coverFile,
                                    onSelect = {
                                        viewModel.select(it)
                                        playing = false
                                    },
                                    onNew = { openSources() }
                                )
                            }
                            item(key = "customize") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        stringResource(R.string.lw_make_it_yours),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    CustomizePanel(
                                        frame = selected,
                                        nextIn = placed.firstNotNullOfOrNull { it.nextSlideIn },
                                        vm = viewModel,
                                        skipBusy = ui.busySkip
                                    )
                                }
                            }
                            if (placed.isNotEmpty()) {
                                item(key = "placed") {
                                    PlacedWidgetsPanel(
                                        placed = placed,
                                        busyIds = ui.busyWidgets,
                                        onRefresh = viewModel::refreshWidget
                                    )
                                }
                            }
                            ui.storage?.let { storage ->
                                if (storage.usedBytes > 0L || storage.orphanBytes > 0L) {
                                    item(key = "storage") {
                                        StoragePanel(
                                            storage = storage,
                                            cleaning = ui.cleaningStorage,
                                            onCleanup = viewModel::cleanupStorage
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
        }
    }
}


// ── Empty & recovery states ──────────────────────────────────────────────

@Composable
private fun EmptyState(
    quality: LivingFrameQuality,
    showQuality: Boolean,
    onToggleQuality: () -> Unit,
    onQuality: (LivingFrameQuality) -> Unit,
    onPick: (Source) -> Unit,
    storage: com.frerox.toolz.data.livingframes.LivingFramesStorage?,
    cleaning: Boolean,
    onCleanup: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.lw_empty_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.lw_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SourceGrid(onPick = onPick)
        ImportQualityRow(
            quality = quality,
            expanded = showQuality,
            onToggle = onToggleQuality,
            onChange = onQuality
        )
        Text(
            stringResource(R.string.lw_empty_resize),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        storage?.let {
            if (it.usedBytes > 0L || it.orphanBytes > 0L) {
                StoragePanel(storage = it, cleaning = cleaning, onCleanup = onCleanup)
            }
        }
    }
}

@Composable
private fun LoadFailedCard(onRetry: () -> Unit) {
    ExpressiveCard(
        onClick = {},
        enabled = false,
        shape = SquircleShape,
        containerColor = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Warning, null, Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.lw_load_failed_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                stringResource(R.string.lw_load_failed_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            ToolzExpressiveButton(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
                shape = LargeExpressiveShape
            ) { Text(stringResource(R.string.lw_try_again), fontWeight = FontWeight.SemiBold) }
        }
    }
}

// ── Stage (live preview) ─────────────────────────────────────────────────

@Composable
private fun ImportProgressCard(
    state: ImportState,
    onShow: () -> Unit,
    onCancel: () -> Unit
) {
    ExpressiveSurface(
        shape = SquircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressiveLoadingIndicator()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.lw_running_in_background),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                state.progress?.let { p ->
                    Text(
                        "${(p * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            if (state.progress != null) {
                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(
                    progress = { state.progress ?: 0f },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                com.frerox.toolz.ui.components.ToolzWavyLinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onCancel) { Text(stringResource(R.string.lw_cancel)) }
                Spacer(Modifier.width(8.dp))
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onShow) { Text(stringResource(R.string.lw_show_progress)) }
            }
        }
    }
}

@Composable
private fun StageSection(
    frame: LivingFrame,
    viewModel: LivingFramesViewModel,
    aspect: Aspect,
    playing: Boolean,
    performanceMode: Boolean,
    player: MediaPlayer?,
    onPlayerChange: (MediaPlayer?) -> Unit,
    placedCount: Int,
    onAspect: (Aspect) -> Unit,
    onTogglePlay: () -> Unit,
    onRename: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit
) {
    var retryKey by rememberSaveable(frame.id) { mutableIntStateOf(0) }
    var menuOpen by rememberSaveable(frame.id) { mutableStateOf(false) }
    var tick by rememberSaveable(frame.id) { mutableIntStateOf(0) }
    var soundOn by rememberSaveable(frame.id) { mutableStateOf(false) }
    var prepared by remember(frame.id) { mutableStateOf(false) }

    val playbackFps = LivingFrameEngine.playbackFps(frame)
    val intervalMs = if (frame.isSlideshow) 2_400 else LivingFrameFps.intervalMs(playbackFps)
    val steps = remember(frame) {
        if (frame.isSlideshow) {
            (0 until frame.frameCount).map { LivingFrameEngine.DisplayStep(it, it, 0f) }
        } else {
            LivingFrameEngine.displaySteps(frame)
        }
    }
    LaunchedEffect(steps) {
        if (steps.isNotEmpty()) tick = tick.coerceIn(0, steps.lastIndex)
    }
    val stepIndex = tick.coerceIn(0, steps.lastIndex.coerceAtLeast(0))
    val step = steps.getOrNull(stepIndex)
    val previewSide = if (performanceMode) 360 else 560

    val previewPair by produceState<Pair<ImageBitmap?, ImageBitmap?>?>(
        null, frame.id, frame.createdAt, step?.from, step?.to, previewSide, retryKey
    ) {
        val s = step
        value = if (s == null) {
            null
        } else {
            val from = viewModel.previewFrameAt(frame, s.from, previewSide)
            val to = if (s.blended) viewModel.previewFrameAt(frame, s.to, previewSide) else null
            from to to
        }
    }

    LaunchedEffect(playing, steps, intervalMs, frame.id) {
        if (!playing || steps.size < 2) return@LaunchedEffect
        launch {
            val ahead = if (performanceMode) 2 else 4
            var lastPrefetchedTick = -1
            while (true) {
                val cur = tick.coerceIn(0, steps.lastIndex)
                if (cur != lastPrefetchedTick) {
                    lastPrefetchedTick = cur
                    for (offset in 0..ahead) {
                        val s = steps[(cur + offset) % steps.size]
                        viewModel.previewFrameAt(frame, s.from, previewSide)
                        if (s.blended) viewModel.previewFrameAt(frame, s.to, previewSide)
                    }
                }
                delay(16L)
            }
        }
        val intervalNs = intervalMs.coerceAtLeast(1) * 1_000_000L
        var acc = 0L
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            acc += now - last
            last = now
            if (acc >= intervalNs) {
                // Advance from the shared tick state (not a local copy) so
                // scrubbing/restart while playing is never fought back.
                // Long math: acc/interval can exceed Int range after hours.
                val advance = ((acc / intervalNs) % steps.size).toInt()
                acc %= intervalNs
                tick = (tick.coerceIn(0, steps.lastIndex) + advance) % steps.size
            }
        }
    }

    var lastAudioSyncNanos by remember(frame.id) { mutableLongStateOf(0L) }
    val syncAudio: () -> Unit = sync@{
        val p = player
        val audioUi = soundOn && playing && frame.hasAudio &&
            frame.loopMode == LivingFrameLoopMode.LOOP
        if (!audioUi) {
            if (p != null) runCatching { if (p.isPlaying) p.pause() }
        } else {
            // syncAudio runs per preview tick; throttle all work (including
            // create retries after a failure) to ~4 Hz.
            val nowNs = System.nanoTime()
            if (nowNs - lastAudioSyncNanos < 250_000_000L) return@sync
            lastAudioSyncNanos = nowNs
            val targetMs = (tick.toLong() * intervalMs * frame.speed).toLong()
            if (p == null) {
                val path = viewModel.audioFilePath(frame.id)
                var mpRef: MediaPlayer? = null
                val created = if (path == null) {
                    null
                } else {
                    try {
                        val mp = MediaPlayer()
                        mpRef = mp
                        mp.apply {
                            setDataSource(path)
                            isLooping = true
                            setOnPreparedListener(object : MediaPlayer.OnPreparedListener {
                                override fun onPrepared(preparedMp: MediaPlayer) {
                                    prepared = true
                                    // The user may have paused/muted/switched sets
                                    // (or loop mode) while preparing: never start
                                    // audio then; target from live tick, not captured.
                                    val liveTarget =
                                        (tick.toLong() * intervalMs * frame.speed).toLong()
                                    if (soundOn && playing && player === preparedMp &&
                                        frame.loopMode == LivingFrameLoopMode.LOOP
                                    ) {
                                        val dur = preparedMp.duration.takeIf { it > 0 }
                                        val target = if (dur != null) {
                                            liveTarget.coerceIn(0L, dur.toLong())
                                        } else {
                                            liveTarget.coerceIn(0L, Int.MAX_VALUE.toLong())
                                        }
                                        runCatching { preparedMp.seekTo(target.toInt()) }
                                        runCatching {
                                            val params = preparedMp.playbackParams
                                            params.speed = frame.speed
                                            preparedMp.playbackParams = params
                                        }
                                        runCatching { preparedMp.start() }
                                    }
                                }
                            })
                            setOnErrorListener(object : MediaPlayer.OnErrorListener {
                                override fun onError(errMp: MediaPlayer, what: Int, extra: Int): Boolean {
                                    prepared = false
                                    runCatching { errMp.release() }
                                    if (player === errMp) onPlayerChange(null)
                                    // Broken audio must stop here: leaving
                                    // soundOn set recreated a player every
                                    // tick and looped the failure forever.
                                    soundOn = false
                                    return true
                                }
                            })
                        }
                    } catch (t: Throwable) {
                        runCatching { mpRef?.release() }
                        soundOn = false
                        null
                    }
                }
                if (created != null) {
                    prepared = false
                    onPlayerChange(created)
                    try {
                        created.prepareAsync()
                    } catch (t: Throwable) {
                        runCatching { created.release() }
                        onPlayerChange(null)
                        soundOn = false
                    }
                }
            } else if (prepared) {
                val dur = runCatching { p.duration }.getOrNull()?.takeIf { it > 0 }
                val target = if (dur != null) targetMs.coerceIn(0L, dur.toLong()) else targetMs
                val drift = runCatching { kotlin.math.abs(p.currentPosition - target) }.getOrDefault(0L)
                if (drift > 300L) {
                    runCatching { p.seekTo(target.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()) }
                }
                runCatching {
                    val params = p.playbackParams
                    if (params.speed != frame.speed) {
                        params.speed = frame.speed
                        p.playbackParams = params
                    }
                }
                runCatching { if (!p.isPlaying) p.start() }
            }
        }
    }
    LaunchedEffect(playing, soundOn, tick) { syncAudio() }

    val stageH = (LocalConfiguration.current.screenHeightDp * 0.38f).coerceIn(140f, 300f).dp
    val sizeSpec: AnimationSpec<Dp> = if (performanceMode) {
        tween(0)
    } else {
        tween(180)
    }
    val summary = frameSummary(frame)
    val placedSuffix = when (placedCount) {
        0 -> ""
        1 -> " · " + stringResource(R.string.lw_home_screen_suffix)
        else -> " · " + stringResource(R.string.lw_home_screen_suffix_count, placedCount)
    }
    val aspectLabels = Aspect.entries.map { stringResource(it.labelRes) }
    val canPlay = frame.isAnimated || frame.isSlideshow

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    livingFrameDisplayName(frame),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    summary + placedSuffix,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                ExpressiveIconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.lw_more_actions)
                    )
                }
                ExpressiveDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lw_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lw_details)) },
                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                        onClick = { menuOpen = false; onDetails() }
                    )
                    ExpressiveDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.lw_delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }

        Column {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .height(stageH)
                    .clip(SquircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val w = minOf(maxWidth, maxHeight * aspect.ratio)
                val h = w / aspect.ratio
                val animW by animateDpAsState(w, sizeSpec, label = "pw")
                val animH by animateDpAsState(h, sizeSpec, label = "ph")
                val corner = (frame.cornerRadiusDp * (animW.value / aspect.nominalWidthDp)).dp
                val previewShape = RoundedCornerShape(corner)
                Box(Modifier.size(animW, animH), contentAlignment = Alignment.Center) {
                    val pair = previewPair
                    when {
                        pair == null -> PreviewLoading()
                        pair.first == null -> PreviewUnavailable(onRetry = { retryKey++ })
                        else -> {
                            val fromBitmap = pair.first!!
                            val toBitmap = pair.second
                            val s = step
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (canPlay) {
                                            // Touch target only: the labelled Play/Pause
                                            // button below is the single TalkBack stop
                                            // for this action.
                                            Modifier.clickable(onClick = onTogglePlay)
                                                .clearAndSetSemantics { }
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                if (s != null && s.blended && toBitmap != null) {
                                    val eased = s.mix * s.mix * (3f - 2f * s.mix)
                                    val isZoom = frame.loopTransition == LivingFrameLoopTransition.ZOOM_FADE
                                    Box(Modifier.fillMaxSize()) {
                                        PreviewImage(
                                            fromBitmap, frame, previewShape,
                                            scale = if (isZoom) 1f + 0.08f * eased else 1f
                                        )
                                        PreviewImage(
                                            toBitmap, frame, previewShape,
                                            alphaScale = eased,
                                            scale = if (isZoom) 1.06f - 0.06f * eased else 1f
                                        )
                                    }
                                } else {
                                    PreviewImage(fromBitmap, frame, previewShape)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Aspect sits directly under the canvas it reshapes (was below
        // transport + scrub, separated from its preview by two rows).
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.lw_preview_shape),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            ToolzConnectedButtonGroup(
                selectedIndex = Aspect.entries.indexOf(aspect),
                options = aspectLabels,
                onOptionSelected = { onAspect(Aspect.entries[it]) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (canPlay) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tonal, not filled: Pin (bottom bar) is the screen's only
                // filled primary; Play is a local preview toggle.
                ToolzExpressiveButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    shape = LargeExpressiveShape
                ) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        null,
                        Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (playing) R.string.lw_pause_preview else R.string.lw_play_preview
                        ),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                ExpressiveIconButton(onClick = { tick = 0 }) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.lw_restart_preview)
                    )
                }
                if (frame.hasAudio && frame.loopMode == LivingFrameLoopMode.LOOP) {
                    // One stable description + selected state: TalkBack used
                    // to hear a different action name depending on direction
                    // and never learned whether sound was on.
                    val soundDesc = stringResource(R.string.lw_preview_audio_toggle)
                    ExpressiveIconButton(
                        onClick = { soundOn = !soundOn },
                        modifier = Modifier.semantics { selected = soundOn }
                    ) {
                        Icon(
                            if (soundOn) Icons.AutoMirrored.Rounded.VolumeUp
                            else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = soundDesc,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (steps.size > 1) {
                val stepMs = stepIndex * intervalMs.toLong()
                val totalMs = steps.size * intervalMs.toLong()
                val timeText = seconds(stepMs) + " / " + seconds(totalMs)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ExpressiveSlider(
                        value = stepIndex.toFloat(),
                        onValueChange = { tick = it.roundToInt() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { stateDescription = timeText },
                        valueRange = 0f..steps.lastIndex.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Text(
                        timeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }

    }
}


@Composable
private fun PreviewLoading() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExpressiveLoadingIndicator()
        Text(
            stringResource(R.string.lw_preparing_preview),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PreviewUnavailable(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(24.dp)
    ) {
        Icon(
            Icons.Rounded.Warning, null, Modifier.size(28.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            stringResource(R.string.lw_preview_unavailable),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(R.string.lw_preview_unavailable_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onRetry) {
            Text(stringResource(R.string.lw_try_again))
        }
    }
}

@Composable
private fun frameSummary(frame: LivingFrame): String = when {
    frame.isSlideshow -> stringResource(
        R.string.lw_summary_slideshow,
        stringResource(R.string.lw_type_slideshow),
        pluralStringResource(
            R.plurals.lw_photos_count,
            frame.frameCount,
            frame.frameCount
        )
    )
    frame.isAnimated -> {
        val fps = LivingFrameEngine.playbackFps(frame)
        val ms = LivingFrameEngine.displayDurationMs(
            frame.frameCount, frame.sourceFps, fps, frame.speed,
            frame.loopMode, frame.loopTransition
        )
        stringResource(
            R.string.lw_summary_animated,
            stringResource(
                if (frame.type == LivingFrameType.GIF) R.string.lw_type_gif
                else R.string.lw_type_video
            ),
            seconds(ms)
        )
    }
    frame.type == LivingFrameType.PHOTO -> stringResource(R.string.lw_type_photo)
    frame.type == LivingFrameType.GIF -> stringResource(R.string.lw_type_gif)
    else -> stringResource(R.string.lw_type_video)
}

@Composable
private fun previewNote(frame: LivingFrame, shownFrames: Int): String? {
    if (!frame.isAnimated || shownFrames <= 0 || shownFrames >= frame.frameCount) return null
    val fps = LivingFrameEngine.playbackFps(frame)
    val shown = LivingFrameEngine.displayDurationMs(
        shownFrames, frame.sourceFps, fps, frame.speed, frame.loopMode, frame.loopTransition
    )
    val total = LivingFrameEngine.displayDurationMs(
        frame.frameCount, frame.sourceFps, fps, frame.speed, frame.loopMode, frame.loopTransition
    )
    if (shown >= total) return null
    // Videos intentionally preview their first half. Say so, but do not claim
    // "half" when the decode cap shortened it even further.
    val half = frame.type == LivingFrameType.VIDEO &&
        shownFrames >= (frame.frameCount / 2).coerceAtLeast(1)
    return if (half) {
        stringResource(R.string.lw_preview_half_note, seconds(shown), seconds(total))
    } else {
        stringResource(R.string.lw_preview_excerpt_note, seconds(shown), seconds(total))
    }
}

@Composable
private fun seconds(ms: Long): String = when {
    ms < 1000 -> stringResource(R.string.lw_duration_ms, ms.toInt())
    ms < 60_000 -> stringResource(R.string.lw_duration_seconds, ms / 1000f)
    else -> stringResource(R.string.lw_interval_min, ((ms + 30_000) / 60_000).toInt())
}

@Composable
private fun PreviewImage(
    bitmap: ImageBitmap,
    frame: LivingFrame,
    shape: Shape,
    alphaScale: Float = 1f,
    scale: Float = 1f
) {
    val alpha = (frame.opacity * alphaScale.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val scaleMod = if (scale != 1f) Modifier.graphicsLayer { scaleX = scale; scaleY = scale } else Modifier
        if (frame.fit == LivingFrameFit.FILL) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape).then(scaleMod).alpha(alpha)
            )
        } else {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .aspectRatio(bitmap.width / bitmap.height.toFloat())
                    .clip(shape)
                    .then(scaleMod)
                    .alpha(alpha)
            )
        }
    }
}

// ── Library ──────────────────────────────────────────────────────────────

@Composable
private fun Library(
    frames: List<LivingFrame>,
    selectedId: String,
    coverOf: (String) -> java.io.File,
    onSelect: (String) -> Unit,
    onNew: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.lw_your_widgets),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        LazyRow(
            Modifier.fillMaxWidth().horizontalFadingEdges(left = 16.dp, right = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
        ) {
            items(frames, key = { it.id }) { f ->
                LibraryTile(f, f.id == selectedId, coverOf(f.id)) { onSelect(f.id) }
            }
            item(key = "new") {
                Column(
                    Modifier.width(92.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpressiveSurface(
                        onClick = onNew,
                        shape = SquircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(92.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.lw_new)
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.lw_new_short),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryTile(frame: LivingFrame, selected: Boolean, cover: java.io.File, onClick: () -> Unit) {
    val corner by animateDpAsState(
        if (selected) 28.dp else 20.dp,
        tween(120),
        label = "tileShape"
    )
    val shape = RoundedCornerShape(corner)
    val icon = when (frame.type) {
        LivingFrameType.GIF -> Icons.Rounded.Gif
        LivingFrameType.VIDEO -> Icons.Rounded.Videocam
        LivingFrameType.PHOTO -> Icons.Rounded.Photo
        LivingFrameType.SLIDESHOW -> Icons.Rounded.Slideshow
    }
    val tileStateDescription = typeLabel(frame) +
        if (selected) ", " + stringResource(R.string.lw_selected) else ""
    Column(
        Modifier
            .width(92.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                stateDescription = tileStateDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .size(92.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .then(
                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
                    else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                )
        ) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, Modifier.size(14.dp), tint = Color.White) }
        }
        Text(
            livingFrameDisplayName(frame),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

// ── Sources & import quality ─────────────────────────────────────────────

@Composable
private fun SourceGrid(onPick: (Source) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Neutral containers like every other card on this screen (stage,
    // quality row, placed rows); the per-source hue lives only in the icon
    // tint, where it identifies without turning the grid into four clashing
    // fills.
    val iconTints = listOf(
        colors.primary,
        colors.secondary,
        colors.tertiary,
        colors.onSurface
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Source.entries.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { col, source ->
                    val i = row * 2 + col
                    ExpressiveCard(
                        onClick = { onPick(source) },
                        shape = SquircleShape,
                        containerColor = colors.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(source.icon, null, Modifier.size(30.dp), tint = iconTints[i])
                            Column {
                                Text(
                                    stringResource(source.titleRes),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface
                                )
                                Text(
                                    stringResource(source.hintRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportQualityRow(
    quality: LivingFrameQuality,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (LivingFrameQuality) -> Unit
) {
    val qualityOptions = LivingFrameQuality.entries.map { qualityLabel(it) }
    val selectedQualityLabel = qualityLabel(quality)
    val qualityToggleDescription = stringResource(
        if (expanded) R.string.lw_quality_toggle_hide else R.string.lw_quality_toggle_show
    )
    ExpressiveSurface(
        shape = SquircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = qualityToggleDescription, onClick = onToggle)
                    .semantics(mergeDescendants = true) { stateDescription = qualityToggleDescription }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Tune, null, Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.lw_quality),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(
                            R.string.lw_quality_summary,
                            selectedQualityLabel,
                            qualityHint(quality)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolzConnectedButtonGroup(
                        selectedIndex = LivingFrameQuality.entries.indexOf(quality),
                        options = qualityOptions,
                        onOptionSelected = { onChange(LivingFrameQuality.entries[it]) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        stringResource(R.string.lw_quality_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun qualityHint(quality: LivingFrameQuality): String = when (quality) {
    LivingFrameQuality.COMPACT -> stringResource(R.string.lw_quality_hint_standard)
    LivingFrameQuality.HIGH -> stringResource(R.string.lw_quality_hint_high)
    LivingFrameQuality.ULTRA -> stringResource(R.string.lw_quality_hint_maximum)
}

@Composable
private fun qualityLabel(quality: LivingFrameQuality): String = when (quality) {
    LivingFrameQuality.COMPACT -> stringResource(R.string.lw_quality_standard)
    LivingFrameQuality.HIGH -> stringResource(R.string.lw_quality_high)
    LivingFrameQuality.ULTRA -> stringResource(R.string.lw_quality_maximum)
}

// ── Details ──────────────────────────────────────────────────────────────

@Composable
private fun DetailsDialog(frame: LivingFrame, onDismiss: () -> Unit) {
    LivingDialog(
        onDismiss = onDismiss,
        title = {
            Text(
                stringResource(R.string.lw_details),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow(stringResource(R.string.lw_detail_type), typeLabel(frame))
                if (frame.isSlideshow) {
                    DetailRow(
                        stringResource(R.string.lw_detail_photos),
                        pluralStringResource(
                            R.plurals.lw_photos_count,
                            frame.frameCount,
                            frame.frameCount
                        )
                    )
                } else if (frame.isAnimated) {
                    DetailRow(
                        stringResource(R.string.lw_detail_length),
                        seconds(frameDurationMs(frame))
                    )
                    DetailRow(
                        stringResource(R.string.lw_detail_frames),
                        pluralStringResource(
                            R.plurals.lw_frames_count,
                            frame.frameCount,
                            frame.frameCount
                        )
                    )
                    DetailRow(
                        stringResource(R.string.lw_detail_plays_at),
                        stringResource(
                            R.string.lw_fps_value,
                            LivingFrameEngine.playbackFps(frame)
                        )
                    )
                    DetailRow(
                        stringResource(R.string.lw_detail_captured_at),
                        stringResource(
                            R.string.lw_detail_captured_value,
                            frame.sourceFps,
                            qualityLabel(frame.quality)
                        )
                    )
                } else {
                    DetailRow(
                        stringResource(R.string.lw_detail_size),
                        "${frame.width}×${frame.height}"
                    )
                    DetailRow(
                        stringResource(R.string.lw_detail_quality),
                        qualityLabel(frame.quality)
                    )
                }
                if (frame.resolutionPercent != 100) {
                    DetailRow(
                        stringResource(R.string.lw_detail_detail),
                        "${frame.resolutionPercent}%"
                    )
                }
                if (frame.storedBytes > 0L) {
                    DetailRow(
                        stringResource(R.string.lw_detail_on_disk),
                        LivingFramesRepository.formatBytes(frame.storedBytes)
                    )
                }
            }
        },
        confirm = {
            com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onDismiss) { Text(stringResource(R.string.lw_done)) }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun typeLabel(frame: LivingFrame): String = when (frame.type) {
    LivingFrameType.SLIDESHOW -> stringResource(R.string.lw_type_slideshow)
    LivingFrameType.PHOTO -> stringResource(R.string.lw_type_photo)
    LivingFrameType.GIF -> stringResource(R.string.lw_type_gif)
    LivingFrameType.VIDEO -> stringResource(R.string.lw_type_video_loop)
}

private fun frameDurationMs(frame: LivingFrame): Long = LivingFrameEngine.displayDurationMs(
    frame.frameCount,
    frame.sourceFps,
    LivingFrameEngine.playbackFps(frame),
    frame.speed,
    frame.loopMode,
    frame.loopTransition
)

// ── Video clip picker ────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClipSheet(
    pending: PendingVideo,
    viewModel: LivingFramesViewModel,
    quality: LivingFrameQuality,
    onCancel: () -> Unit,
    onConfirm: (
        startMs: Long,
        lengthMs: Long,
        fps: Int,
        quality: LivingFrameQuality,
        includeAudio: Boolean
    ) -> Unit
) {
    val maxLenMs = minOf(pending.durationMs, LivingFramesRepository.MAX_CLIP_MS).coerceAtLeast(500L)
    var lengthMs by rememberSaveable(pending.uri.toString()) {
        mutableLongStateOf(minOf(8_000L, maxLenMs))
    }
    var dragStart by rememberSaveable(pending.uri.toString()) { mutableFloatStateOf(0f) }
    var committedStartMs by rememberSaveable(pending.uri.toString()) { mutableLongStateOf(0L) }
    val maxStart = (pending.durationMs - lengthMs).coerceAtLeast(0L)
    val startMs = committedStartMs.coerceIn(0L, maxStart)
    val endMs = minOf(startMs + lengthMs, (pending.durationMs - 100L).coerceAtLeast(startMs))
    // Thumbs follow the drag position (bucketed to the decode key) so scrubbing
    // previews where the cut will land, not only after release.
    val dragThumbMs = (dragStart.roundToLong().coerceIn(0L, maxStart) / 250L * 250L)
        .coerceAtMost((pending.durationMs - 1L).coerceAtLeast(0L))
    val endThumbMs = minOf(
        dragThumbMs + lengthMs,
        (pending.durationMs - 100L).coerceAtLeast(dragThumbMs)
    )

    var sheetQuality by rememberSaveable(pending.uri.toString()) { mutableStateOf(quality) }
    var includeAudio by rememberSaveable(pending.uri.toString()) { mutableStateOf(true) }

    val nativeFps = if (pending.fps > 0f) LivingFrameFps.snap(pending.fps) else 30
    // Snap the initial choice into the capture-choice set so the chips never
    // highlight a value different from the one actually used.
    var chosenFps by rememberSaveable(pending.uri.toString()) {
        mutableIntStateOf(
            CAPTURE_FPS_CHOICES.minByOrNull { kotlin.math.abs(it - nativeFps) } ?: nativeFps
        )
    }
    var advanced by rememberSaveable(pending.uri.toString()) { mutableStateOf(false) }
    // The preset and the 900-frame ceiling both cap what can be captured;
    // show the real rate instead of pretending 60 fps was stored.
    val effectiveFps = LivingFrameFps.atMost(
        minOf(
            chosenFps.toFloat(),
            sheetQuality.maxCaptureFps.toFloat(),
            LivingFramesRepository.MAX_FRAMES * 1000f / lengthMs
        )
    )
    val frameCount = (lengthMs / 1000f * effectiveFps).roundToInt()
        .coerceIn(2, LivingFramesRepository.MAX_FRAMES)
    val stored = LivingFrameEstimate.storedSize(pending.width, pending.height, sheetQuality)
    val estimate = LivingFrameEstimate.bytes(
        pending.width,
        pending.height,
        sheetQuality,
        frameCount
    )
    val presetLengths = listOf(3_000L, 6_000L, 8_000L, 15_000L, 30_000L, 60_000L)
        .filter { it <= maxLenMs }
    val lengthOptions = if (pending.durationMs <= 300_000L && pending.durationMs !in presetLengths) {
        presetLengths + pending.durationMs
    } else {
        presetLengths
    }
    val qualityOptions = LivingFrameQuality.entries.map { qualityLabel(it) }
    val selectedQualityLabel = qualityLabel(sheetQuality)

    val startSliderLabel = clock(startMs)
    val clipMoreOptionsDesc = stringResource(
        if (advanced) R.string.lw_fewer_options else R.string.lw_more_options
    )

    ExpressiveModalBottomSheet(
        onDismissRequest = onCancel,
        // Reject swipe-to-hidden: the sheet body scrolls, and a downward
        // swipe at scroll-top would otherwise dismiss and lose the trim.
        // Dismissal is via the explicit Cancel button below.
        sheetState = rememberModalBottomSheetState(
            confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden },
            skipPartiallyExpanded = true
        )
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        ) {
            Text(
                stringResource(R.string.lw_clip_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            val subtitleParts = buildList {
                add(stringResource(R.string.lw_clip_subtitle))
                if (pending.fps > 0f) add(stringResource(R.string.lw_clip_original_fps, nativeFps))
                if (pending.hasAudio) add(stringResource(R.string.lw_clip_with_audio))
            }
            Text(
                subtitleParts.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ClipThumb(
                        uri = pending.uri,
                        viewModel = viewModel,
                        atMs = dragThumbMs,
                        badge = clock(dragThumbMs),
                        modifier = Modifier.weight(1f)
                    )
                    ClipThumb(
                        uri = pending.uri,
                        viewModel = viewModel,
                        atMs = endThumbMs,
                        badge = clock(endThumbMs),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (maxStart > 0L) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SettingHeader(
                            stringResource(R.string.lw_clip_start),
                            clock(dragThumbMs)
                        )
                        ExpressiveSlider(
                            value = dragStart.coerceIn(0f, maxStart.toFloat()),
                            onValueChange = { dragStart = it },
                            onValueChangeFinished = {
                                committedStartMs = dragStart.roundToLong().coerceIn(0L, maxStart)
                            },
                            modifier = Modifier.semantics { stateDescription = startSliderLabel },
                            valueRange = 0f..maxStart.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingHeader(
                        stringResource(R.string.lw_clip_length),
                        seconds(lengthMs)
                    )
                    if (lengthOptions.isNotEmpty()) {
                        ChoiceChips(
                            options = lengthOptions,
                            selected = lengthOptions.firstOrNull { it == lengthMs },
                            label = {
                                if (it == pending.durationMs && pending.durationMs !in presetLengths) {
                                    stringResource(R.string.lw_clip_whole)
                                } else {
                                    stringResource(R.string.lw_clip_seconds, it / 1000)
                                }
                            },
                            onSelect = { lengthMs = it }
                        )
                    }
                    Text(
                        stringResource(
                            R.string.lw_clip_estimate,
                            LivingFramesRepository.formatBytes(estimate)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (pending.hasAudio) {
                    SwitchRow(
                        title = stringResource(R.string.lw_clip_sound),
                        checked = includeAudio,
                        onChange = { includeAudio = it }
                    )
                } else {
                    Text(
                        stringResource(R.string.lw_no_audio),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(
                    onClick = { advanced = !advanced },
                    modifier = Modifier.fillMaxWidth().semantics { stateDescription = clipMoreOptionsDesc }
                ) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (advanced) R.string.lw_fewer_options
                            else R.string.lw_more_options
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        if (advanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        null,
                        Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(
                    visible = advanced,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SettingBlock(
                            stringResource(R.string.lw_smoothness),
                            stringResource(R.string.lw_fps_value, effectiveFps)
                        ) {
                            // 6 numeric options: chips wrap safely at 360 dp
                            // where a 6-segment group ellipsised its labels.
                            ChoiceChips(
                                options = CAPTURE_FPS_CHOICES,
                                selected = chosenFps,
                                label = { "$it" },
                                onSelect = { chosenFps = it }
                            )
                            if (effectiveFps < chosenFps) {
                                Text(
                                    stringResource(R.string.lw_clip_limited, effectiveFps),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        SettingBlock(
                            stringResource(R.string.lw_quality),
                            selectedQualityLabel
                        ) {
                            ToolzConnectedButtonGroup(
                                selectedIndex = LivingFrameQuality.entries.indexOf(sheetQuality),
                                options = qualityOptions,
                                onOptionSelected = { sheetQuality = LivingFrameQuality.entries[it] },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                stringResource(
                                    R.string.lw_clip_stored,
                                    stored.first,
                                    stored.second
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.lw_cancel))
                }
                ToolzExpressiveButton(
                    onClick = { onConfirm(startMs, lengthMs, effectiveFps, sheetQuality, includeAudio) },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    shape = LargeExpressiveShape
                ) {
                    Text(stringResource(R.string.lw_clip_create), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ClipThumb(
    uri: Uri,
    viewModel: LivingFramesViewModel,
    atMs: Long,
    badge: String,
    modifier: Modifier = Modifier
) {
    val thumb by produceState<ImageBitmap?>(null, uri, atMs / 250L) {
        value = null
        delay(120L)
        viewModel.videoThumb(uri, atMs / 250L * 250L)?.let { value = it }
    }
    Box(
        modifier
            .aspectRatio(16f / 9f)
            .clip(SquircleShape)
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        val t = thumb
        if (t == null) ExpressiveLoadingIndicator()
        else Image(t, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        ExpressiveSurface(
            shape = RoundedCornerShape(10.dp),
            color = Color.Black.copy(alpha = 0.65f),
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            Text(
                badge,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}


private fun clock(ms: Long): String =
    if (ms >= 3_600_000L) {
        String.format(Locale.US, "%d:%02d:%02d", ms / 3_600_000, (ms / 60_000) % 60, (ms / 1000) % 60)
    } else {
        String.format(Locale.US, "%d:%02d.%d", ms / 60_000, (ms / 1000) % 60, (ms % 1000) / 100)
    }
