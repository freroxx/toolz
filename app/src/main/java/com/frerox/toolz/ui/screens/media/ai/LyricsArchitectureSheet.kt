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

package com.frerox.toolz.ui.screens.media.ai

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frerox.toolz.R
import com.frerox.toolz.ui.components.ExpressiveDivider
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

data class ArchitectureLayerInfo(
    val stepIndex: String,
    @StringRes val titleRes: Int,
    @StringRes val badgeRes: Int,
    @StringRes val summaryRes: Int,
    @StringRes val technicalDetailsRes: Int,
    val icon: ImageVector,
    val isLocal: Boolean
)

/** Material 3 Expressive press-scale modifier kept for callers in the ai package. */
@Composable
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "bouncyScale"
    )

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

enum class ArchitectureFilterTab { ALL, LOCAL, ONLINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsArchitectureSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFilter by remember { mutableStateOf(ArchitectureFilterTab.ALL) }
    var expandedStep by remember { mutableStateOf<String?>(null) }

    val allLayers = remember {
        listOf(
            ArchitectureLayerInfo(
                stepIndex = "01",
                titleRes = R.string.st_LyricsArchitectureSheet_ldc_title,
                badgeRes = R.string.st_LyricsArchitectureSheet_ldc_badge,
                summaryRes = R.string.st_LyricsArchitectureSheet_ldc_summary,
                technicalDetailsRes = R.string.st_LyricsArchitectureSheet_ldc_details,
                icon = Icons.Rounded.Storage,
                isLocal = true
            ),
            ArchitectureLayerInfo(
                stepIndex = "02",
                titleRes = R.string.st_LyricsArchitectureSheet_eam_title,
                badgeRes = R.string.st_LyricsArchitectureSheet_eam_badge,
                summaryRes = R.string.st_LyricsArchitectureSheet_eam_summary,
                technicalDetailsRes = R.string.st_LyricsArchitectureSheet_eam_details,
                icon = Icons.Rounded.AudioFile,
                isLocal = true
            ),
            ArchitectureLayerInfo(
                stepIndex = "03",
                titleRes = R.string.st_LyricsArchitectureSheet_sss_title,
                badgeRes = R.string.st_LyricsArchitectureSheet_sss_badge,
                summaryRes = R.string.st_LyricsArchitectureSheet_sss_summary,
                technicalDetailsRes = R.string.st_LyricsArchitectureSheet_sss_details,
                icon = Icons.Rounded.Description,
                isLocal = true
            ),
            ArchitectureLayerInfo(
                stepIndex = "04",
                titleRes = R.string.st_LyricsArchitectureSheet_lse_title,
                badgeRes = R.string.st_LyricsArchitectureSheet_lse_badge,
                summaryRes = R.string.st_LyricsArchitectureSheet_lse_summary,
                technicalDetailsRes = R.string.st_LyricsArchitectureSheet_lse_details,
                icon = Icons.Rounded.CloudDownload,
                isLocal = false
            ),
            ArchitectureLayerInfo(
                stepIndex = "05",
                titleRes = R.string.st_LyricsArchitectureSheet_cce_title,
                badgeRes = R.string.st_LyricsArchitectureSheet_cce_badge,
                summaryRes = R.string.st_LyricsArchitectureSheet_cce_summary,
                technicalDetailsRes = R.string.st_LyricsArchitectureSheet_cce_details,
                icon = Icons.Rounded.ClosedCaption,
                isLocal = false
            ),
            ArchitectureLayerInfo(
                stepIndex = "06",
                titleRes = R.string.st_LyricsArchitectureSheet_spaf_title,
                badgeRes = R.string.st_LyricsArchitectureSheet_spaf_badge,
                summaryRes = R.string.st_LyricsArchitectureSheet_spaf_summary,
                technicalDetailsRes = R.string.st_LyricsArchitectureSheet_spaf_details,
                icon = Icons.Rounded.Public,
                isLocal = false
            )
        )
    }

    val visibleLayers = remember(selectedFilter, allLayers) {
        when (selectedFilter) {
            ArchitectureFilterTab.ALL -> allLayers
            ArchitectureFilterTab.LOCAL -> allLayers.filter { it.isLocal }
            ArchitectureFilterTab.ONLINE -> allLayers.filter { !it.isLocal }
        }
    }

    val localCount = remember(allLayers) { allLayers.count { it.isLocal } }
    val onlineCount = remember(allLayers) { allLayers.count { !it.isLocal } }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(36.dp, 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.st_LyricsArchitectureSheet_engine_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.st_LyricsArchitectureSheet_pipeline_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ExpressiveIconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.st_LyricsArchitectureSheet_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Segmented filter
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val items = listOf(
                    ArchitectureFilterTab.ALL to stringResource(R.string.st_LyricsArchitectureSheet_all_count, allLayers.size),
                    ArchitectureFilterTab.LOCAL to stringResource(R.string.st_LyricsArchitectureSheet_local_count, localCount),
                    ArchitectureFilterTab.ONLINE to stringResource(R.string.st_LyricsArchitectureSheet_online_count, onlineCount)
                )
                items.forEachIndexed { index, (tab, label) ->
                    SegmentedButton(
                        selected = selectedFilter == tab,
                        onClick = { selectedFilter = tab },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = items.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            // Unified grouped list matching exact lookup order in NowPlayingAiViewModel
            ExpressiveSurface(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(visibleLayers, key = { _, l -> l.stepIndex }) { index, layer ->
                        val isExpanded = expandedStep == layer.stepIndex
                        val chevronRot by animateFloatAsState(
                            targetValue = if (isExpanded) 180f else 0f,
                            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium),
                            label = "archChevron"
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedStep = if (isExpanded) null else layer.stepIndex }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveSurface(
                                    modifier = Modifier.size(38.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (layer.isLocal) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            layer.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(19.dp),
                                            tint = if (layer.isLocal) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = layer.stepIndex,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = stringResource(layer.titleRes),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(layer.summaryRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp).rotate(chevronRot)
                                )
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column(
                                    modifier = Modifier.padding(start = 50.dp, top = 10.dp, end = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(layer.technicalDetailsRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        text = if (layer.isLocal) "Offline stage" else "Online stage (skipped in Offline mode)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (index < visibleLayers.lastIndex) {
                            ExpressiveDivider(
                                modifier = Modifier.padding(start = 66.dp, end = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                            )
                        }
                    }
                }
            }

            com.frerox.toolz.ui.components.ToolzExpressiveButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.st_LyricsArchitectureSheet_got_it), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
