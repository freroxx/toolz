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

package com.frerox.toolz.ui.screens.utils

import androidx.compose.ui.res.stringResource
import com.frerox.toolz.R
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frerox.toolz.ui.components.ToolzWavyCircularProgressIndicator
import com.frerox.toolz.ui.components.bouncyClick
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.screens.password.components.GeneratorCard
import com.frerox.toolz.ui.theme.LocalPerformanceMode
import com.frerox.toolz.ui.theme.toolzBackground
import com.frerox.toolz.util.password.VaultClipboard
import com.frerox.toolz.util.password.VaultPasswordEngine
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RandomGeneratorScreen(
    viewModel: RandomGeneratorViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    val performanceMode = LocalPerformanceMode.current
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            com.frerox.toolz.ui.components.ExpressiveTopAppBar(
                title = { Text(stringResource(R.string.st_RandomGeneratorScreen_a1b2), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge, letterSpacing = 3.sp) },
                navigationIcon = {
                    ExpressiveIconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.st_RandomGeneratorScreen_c3d4))
                    }
                },
                actions = {
                    ExpressiveIconButton(
                        onClick = { viewModel.clearHistory() },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.st_RandomGeneratorScreen_e5f6))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                modifier = Modifier.statusBarsPadding()
            )
        },
        containerColor = Color.Transparent
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().toolzBackground().padding(top = padding.calculateTopPadding())) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (performanceMode) Modifier else Modifier.fadingEdges(top = 16.dp, bottom = 32.dp))
                    .padding(horizontal = 20.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                
                // --- QUICK UTILS ---
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionChip(stringResource(R.string.st_RandomGeneratorScreen_g7h8), Icons.Rounded.MonetizationOn) { viewModel.flipCoin() }
                    QuickActionChip(stringResource(R.string.st_RandomGeneratorScreen_i9j0), Icons.Rounded.QuestionMark) { viewModel.makeDecision() }
                    QuickActionChip(stringResource(R.string.st_RandomGeneratorScreen_k1l2), Icons.Rounded.Fingerprint) { viewModel.generateUuid() }
                    QuickActionChip(stringResource(R.string.st_RandomGeneratorScreen_m3n4), Icons.Rounded.SortByAlpha) { viewModel.generateLetter() }
                }

                // Luck & Decisions Result
                AnimatedVisibility(
                    visible = (state.coinResult.isNotEmpty() || state.decisionResult.isNotEmpty() || state.generatedUuid.isNotEmpty() || state.generatedLetter.isNotEmpty()) && !state.isGenerating,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    ExpressiveSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    ) {
                        Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val resultText = when {
                                    state.coinResult.isNotEmpty() -> state.coinResult
                                    state.decisionResult.isNotEmpty() -> state.decisionResult
                                    state.generatedUuid.isNotEmpty() -> state.generatedUuid
                                    state.generatedLetter.isNotEmpty() -> state.generatedLetter
                                    else -> ""
                                }
                                val resultLabel = when {
                                    state.coinResult.isNotEmpty() -> stringResource(R.string.st_RandomGeneratorScreen_o5p6)
                                    state.decisionResult.isNotEmpty() -> stringResource(R.string.st_RandomGeneratorScreen_q7r8)
                                    state.generatedUuid.isNotEmpty() -> stringResource(R.string.st_RandomGeneratorScreen_k1l2)
                                    state.generatedLetter.isNotEmpty() -> stringResource(R.string.st_RandomGeneratorScreen_s9t0)
                                    else -> ""
                                }
                                
                                Text(resultLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(8.dp))
                                
                                AnimatedContent(
                                    targetState = resultText,
                                    transitionSpec = {
                                        (scaleIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()).togetherWith(scaleOut() + fadeOut())
                                    },
                                    label = "decision"
                                ) { text ->
                                    Text(
                                        text = text,
                                        style = if (text.length > 20) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.clickable { 
                                            clipboardManager.setText(AnnotatedString(text))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // --- NUMERIC ENTROPY ---
                RandomSection(title = stringResource(R.string.st_RandomGeneratorScreen_u1v2), icon = Icons.Rounded.Pin) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        EntropyTextField(value = state.min, onValueChange = { viewModel.onMinChange(it) }, label = stringResource(R.string.st_RandomGeneratorScreen_w3x4), modifier = Modifier.weight(1f))
                        EntropyTextField(value = state.max, onValueChange = { viewModel.onMaxChange(it) }, label = stringResource(R.string.st_RandomGeneratorScreen_y5z6), modifier = Modifier.weight(1f))
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Numbers, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_RandomGeneratorScreen_a7b8), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(state.quantity.toInt().toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                        }
                        com.frerox.toolz.ui.components.ExpressiveSlider(value = state.quantity, onValueChange = { viewModel.onQuantityChange(it) }, valueRange = 1f..100f)
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Architecture, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_RandomGeneratorScreen_c9d0), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(state.decimalPlaces.toInt().toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.secondary)
                        }
                        com.frerox.toolz.ui.components.ExpressiveSlider(value = state.decimalPlaces, onValueChange = { viewModel.onDecimalPlacesChange(it) }, valueRange = 0f..5f, steps = 4)
                    }

                    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallToggle(stringResource(R.string.st_RandomGeneratorScreen_e1f2), !state.allowDuplicates) { viewModel.onToggleDuplicates(!it) }
                        SmallToggle(stringResource(R.string.st_RandomGeneratorScreen_g3h4), state.sortResults) { viewModel.onToggleSort(it) }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    EntropyButton(
                        text = stringResource(R.string.st_RandomGeneratorScreen_i5j6),
                        icon = Icons.Rounded.Refresh,
                        isLoading = state.isGenerating,
                        onClick = { viewModel.generateNumber() }
                    )
                    
                    AnimatedVisibility(visible = state.randomNumber.isNotEmpty(), enter = expandVertically() + fadeIn()) {
                        ExpressiveSurface(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).clickable { clipboardManager.setText(AnnotatedString(state.randomNumber)) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        ) {
                            Text(
                                state.randomNumber,
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                style = if (state.randomNumber.length > 15) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // --- SECURE KEYGEN (shared card with the vault engine) ---
                RandomSection(title = stringResource(R.string.st_RandomGeneratorScreen_k7l8), icon = Icons.Rounded.Lock) {
                    val keygenContext = LocalContext.current
                    val keygenSpec = remember(
                        state.passwordLength, state.includeLower, state.includeUpper,
                        state.includeNumbers, state.includeSymbols, state.customSymbols,
                        state.excludeAmbiguous, state.pinMode
                    ) {
                        VaultPasswordEngine.PasswordSpec(
                            length = state.passwordLength.toInt()
                                .coerceIn(1, VaultPasswordEngine.MAX_LENGTH),
                            includeLowercase = if (state.pinMode) false else state.includeLower,
                            includeUppercase = if (state.pinMode) false else state.includeUpper,
                            includeNumbers = true,
                            includeSymbols = if (state.pinMode) false else state.includeSymbols,
                            customSymbols = if (state.pinMode) "" else state.customSymbols,
                            excludeAmbiguous = state.excludeAmbiguous,
                            pinMode = state.pinMode
                        )
                    }
                    val keygenReport = remember(state.password) {
                        VaultPasswordEngine.assess(state.password.ifEmpty { "x" })
                    }
                    GeneratorCard(
                        spec = keygenSpec,
                        password = state.password,
                        report = keygenReport,
                        emptyPool = state.passwordError,
                        onSpecChange = { viewModel.applySpec(it) },
                        onRegenerate = { viewModel.generatePassword() },
                        onCopy = {
                            VaultClipboard.copySecret(keygenContext, state.password)
                        },
                        onPreset = { viewModel.applySpec(it) },
                        onMemorable = { viewModel.useMemorable() }
                    )
                }

                // --- LIST ANALYTICS ---
                RandomSection(title = stringResource(R.string.st_RandomGeneratorScreen_i9j1), icon = Icons.AutoMirrored.Rounded.List) {
                    ExpressiveOutlinedTextField(
                        value = state.itemsToPick,
                        onValueChange = { viewModel.onItemsToPickChange(it) },
                        label = { Text(stringResource(R.string.st_RandomGeneratorScreen_k1l3)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = { viewModel.pickItem() },
                            modifier = Modifier.weight(1f).height(50.dp),
                            enabled = !state.isGenerating,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            if (state.isGenerating && state.pickingIndex != -1) {
                                ToolzWavyCircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Rounded.AdsClick, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.st_RandomGeneratorScreen_m3n5))
                            }
                        }
                        com.frerox.toolz.ui.components.ToolzExpressiveButton(
                            onClick = { viewModel.shuffleList() },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.st_RandomGeneratorScreen_o5p7))
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.st_RandomGeneratorScreen_q7r9), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(state.teamCount.toInt().toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.tertiary)
                        }
                        com.frerox.toolz.ui.components.ExpressiveSlider(value = state.teamCount, onValueChange = { viewModel.onTeamCountChange(it) }, valueRange = 2f..10f, steps = 7)
                    }
                    
                    EntropyButton(
                        text = stringResource(R.string.st_RandomGeneratorScreen_s9t1),
                        icon = Icons.Rounded.Groups,
                        onClick = { viewModel.generateTeams() },
                        containerColor = MaterialTheme.colorScheme.tertiary
                    )

                    // Results
                    val items = state.itemsToPick.split("\n").filter { it.isNotBlank() }
                    
                    AnimatedVisibility(visible = state.isGenerating && state.pickingIndex != -1, enter = fadeIn(), exit = fadeOut()) {
                        Text(
                            items.getOrNull(state.pickingIndex) ?: "...",
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        )
                    }

                    AnimatedVisibility(visible = state.pickedItem.isNotEmpty() && !state.isGenerating, enter = fadeIn() + slideInVertically()) {
                        Text(state.pickedItem, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                    }

                    if (state.generatedTeams.isNotEmpty()) {
                        Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.generatedTeams.forEachIndexed { index, team ->
                                ExpressiveSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("TEAM ${index + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.tertiary)
                                        Text(team.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // --- CHROMA GENERATOR ---
                RandomSection(title = stringResource(R.string.st_RandomGeneratorScreen_u1v3), icon = Icons.Rounded.Palette) {
                    val animatedColor by animateColorAsState(Color(state.generatedColor), label = "color", animationSpec = tween(600))
                    
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(animatedColor)
                            .clickable { clipboardManager.setText(AnnotatedString(state.colorName)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                state.colorName,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = if (animatedColor.luminance() > 0.5f) Color.Black else Color.White
                            )
                            Text(
                                stringResource(R.string.st_RandomGeneratorScreen_w3x5),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = (if (animatedColor.luminance() > 0.5f) Color.Black else Color.White).copy(alpha = 0.6f)
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    EntropyButton(
                        text = stringResource(R.string.st_RandomGeneratorScreen_y5z7),
                        icon = Icons.Rounded.ColorLens,
                        onClick = { viewModel.generateColor() },
                        containerColor = animatedColor.copy(alpha = 0.9f).compositeOver(Color.Black)
                    )
                }

                // --- DICE & WORDS ---
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ExpressiveSurface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Casino, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(12.dp))
                            com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = { viewModel.rollDice() }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(12.dp)) {
                                Text(stringResource(R.string.st_RandomGeneratorScreen_a7b9))
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimatedContent(targetState = state.totalDiceSum, label = "dice") { sum ->
                                if (sum > 0) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(sum.toString(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
                                        Text(state.diceResults.joinToString(" "), style = MaterialTheme.typography.labelSmall, modifier = Modifier.alpha(0.6f))
                                    }
                                } else {
                                    Text("-", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.alpha(0.2f))
                                }
                            }
                        }
                    }
                    
                    ExpressiveSurface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.TextFields, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(12.dp))
                            com.frerox.toolz.ui.components.ToolzExpressiveButton(onClick = { viewModel.generateWords() }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)) {
                                Text(stringResource(R.string.st_RandomGeneratorScreen_c9d1))
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimatedContent(targetState = state.generatedWords, label = "words") { words ->
                                if (words.isNotEmpty()) {
                                    Text(words.split("\n").first(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                                } else {
                                    Text("-", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.alpha(0.2f))
                                }
                            }
                        }
                    }
                }

                // --- HISTORY ---
                if (state.history.isNotEmpty()) {
                    SectionHeader(title = stringResource(R.string.st_RandomGeneratorScreen_e1f3), icon = Icons.Rounded.History)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.history.forEach { HistoryItem(it) }
                    }
                }

                Spacer(Modifier.height(100.dp))
            }
        }
    }
}

@Composable
fun EntropyTextField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    ExpressiveOutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

@Composable
fun EntropyButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    isLoading: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primary
) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
        label = "rotate"
    )

    com.frerox.toolz.ui.components.ToolzExpressiveButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp).bouncyClick(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = containerColor),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 0.dp)
    ) {
        if (isLoading) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(24.dp).rotate(rotation))
        } else {
            Icon(icon, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        }
    }
}

@Composable
fun QuickActionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    ExpressiveSurface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f)),
        modifier = Modifier.height(44.dp).bouncyClick(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun RandomSection(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(title = title, icon = icon)
        com.frerox.toolz.ui.components.ExpressiveCard(
            shape = RoundedCornerShape(32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.1f)),
            compactGlass = true,
        ) {
            Column(modifier = Modifier.padding(24.dp)) { content() }
        }
    }
}

@Composable
fun SectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)),
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
    }
}

@Composable
fun SmallToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ExpressiveSurface(
        onClick = { onCheckedChange(!checked) },
        modifier = Modifier.height(40.dp).bouncyClick(onClick = { onCheckedChange(!checked) }),
        color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(12.dp),
        border = if (checked) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)) else null
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            if (checked) Icon(Icons.Rounded.Check, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun HistoryItem(result: RandomResult) {
    val clipboardManager = LocalClipboardManager.current
    val color = when(result.type) {
        "Number" -> MaterialTheme.colorScheme.primary
        "Password" -> MaterialTheme.colorScheme.error
        "Color" -> Color.Magenta
        "Date" -> MaterialTheme.colorScheme.secondary
        "Coin" -> Color(0xFFFFD700)
        "Decision" -> Color(0xFF00BCD4)
        "UUID" -> Color(0xFF9C27B0)
        "Letter" -> Color(0xFFFF5722)
        else -> MaterialTheme.colorScheme.tertiary
    }
    
    ExpressiveSurface(
        modifier = Modifier.fillMaxWidth().clickable { clipboardManager.setText(AnnotatedString(result.value)) },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.05f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when(result.type) {
                        "Number" -> Icons.Rounded.Pin
                        "Password" -> Icons.Rounded.Lock
                        "Color" -> Icons.Rounded.Palette
                        "Date" -> Icons.Rounded.CalendarToday
                        "Coin" -> Icons.Rounded.MonetizationOn
                        "Decision" -> Icons.Rounded.QuestionMark
                        "UUID" -> Icons.Rounded.Fingerprint
                        "Letter" -> Icons.Rounded.SortByAlpha
                        else -> Icons.Rounded.Info
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = color
                )
            }
            
            Spacer(Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(result.type.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, color = color, letterSpacing = 1.sp)
                Text(result.value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            ExpressiveIconButton(onClick = { clipboardManager.setText(AnnotatedString(result.value)) }) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun randomTypeLabel(type: String): String = when (type) {
    "Number" -> stringResource(R.string.st_RandomGeneratorScreen_type_number)
    "Password" -> stringResource(R.string.st_RandomGeneratorScreen_type_password)
    "Color" -> stringResource(R.string.st_RandomGeneratorScreen_type_color)
    "Date" -> stringResource(R.string.st_RandomGeneratorScreen_type_date)
    "Coin" -> stringResource(R.string.st_RandomGeneratorScreen_type_coin)
    "Decision" -> stringResource(R.string.st_RandomGeneratorScreen_type_decision)
    "UUID" -> stringResource(R.string.st_RandomGeneratorScreen_type_uuid)
    "Letter" -> stringResource(R.string.st_RandomGeneratorScreen_type_letter)
    else -> type
}
