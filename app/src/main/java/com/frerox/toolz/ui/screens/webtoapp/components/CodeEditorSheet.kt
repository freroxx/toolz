/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frerox.toolz.data.webtoapp.workspace.WorkspaceFileItem
import com.frerox.toolz.ui.components.ExpressiveFilterChip
import com.frerox.toolz.ui.components.ToolzExpressiveButton
import com.frerox.toolz.ui.components.ToolzOutlinedExpressiveButton
import com.frerox.toolz.ui.components.fadingEdges
import com.frerox.toolz.ui.components.horizontalFadingEdges
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveOutlinedTextField
import com.frerox.toolz.ui.components.ExpressiveSurface

private val QUICK_SNIPPETS = listOf(
    "<div>" to "<div class=\"\">\n  \n</div>",
    "flex" to "display: flex;\nalign-items: center;\njustify-content: center;",
    "listener" to "document.addEventListener('DOMContentLoaded', () => {\n  \n});",
    "ToolzToast" to "window.ToolzBridge?.postMessage(JSON.stringify({ action: 'toast', message: 'Hi!' }));",
    "fetch()" to "fetch('https://').then(r => r.json()).then(console.log);",
)

@Composable
fun CodeEditorDialog(
    filePath: String,
    initialContent: String,
    allFiles: List<WorkspaceFileItem>,
    canPushLiveToPaired: Boolean,
    onSelectFile: (String) -> Unit,
    onSave: (String, String) -> Unit,
    onPreviewLive: () -> Unit,
    onPushLive: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(filePath, initialContent) { mutableStateOf(initialContent) }
    var isDirty by remember(filePath, initialContent) { mutableStateOf(false) }
    val undoStack = remember(filePath) { mutableStateListOf<String>() }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialContent) {
        draft = initialContent
        isDirty = false
        undoStack.clear()
    }

    fun applyEdit(newText: String) {
        if (newText != draft) {
            if (undoStack.size >= 30) undoStack.removeAt(0)
            undoStack.add(draft)
            draft = newText
            isDirty = true
        }
    }

    val ext = filePath.substringAfterLast('.', "").uppercase().ifBlank { "TXT" }
    val lines = remember(draft) { draft.split('\n') }
    val tabScroll = rememberScrollState()
    val codeVScroll = rememberScrollState()
    val codeHScroll = rememberScrollState()
    val snippetScroll = rememberScrollState()

    Dialog(
        onDismissRequest = {
            if (isDirty) showUnsavedDialog = true else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ExpressiveSurface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.86f)
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = filePath,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "$ext · ${lines.size} lines · ${draft.length} chars" + if (isDirty) " · Unsaved" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (undoStack.isNotEmpty()) {
                        ExpressiveIconButton(onClick = {
                            draft = undoStack.removeAt(undoStack.lastIndex)
                            isDirty = draft != initialContent
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                        }
                    }
                    ExpressiveIconButton(onClick = { applyEdit(CodeFormatter.format(draft, ext)) }) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Format Code")
                    }
                    ExpressiveIconButton(onClick = { showFindBar = !showFindBar }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Find & Replace")
                    }
                    ExpressiveIconButton(onClick = onPreviewLive) {
                        Icon(Icons.Rounded.Visibility, contentDescription = "Live Preview")
                    }
                    ExpressiveIconButton(onClick = {
                        if (isDirty) showUnsavedDialog = true else onDismiss()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Editor")
                    }
                }

                // Find & Replace Bar (2 spacious rows so fields are never squashed)
                AnimatedVisibility(visible = showFindBar) {
                    val matchCount = remember(draft, findQuery) {
                        if (findQuery.isEmpty()) 0 else draft.windowed(findQuery.length) { it == findQuery }.count { it }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveOutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            label = { Text("Find ($matchCount matches)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExpressiveOutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                label = { Text("Replace with") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            ToolzOutlinedExpressiveButton(
                                enabled = findQuery.isNotEmpty() && matchCount > 0,
                                onClick = { applyEdit(draft.replace(findQuery, replaceQuery)) },
                            ) { Text("Replace All") }
                        }
                    }
                }

                // File Switcher Tabs
                val editableFiles = remember(allFiles) { allFiles.filter { it.isEditableText } }
                if (editableFiles.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalFadingEdges(tabScroll)
                            .horizontalScroll(tabScroll),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        editableFiles.forEach { item ->
                            ExpressiveFilterChip(
                                selected = item.relativePath == filePath,
                                onClick = {
                                    if (isDirty) onSave(filePath, draft)
                                    onSelectFile(item.relativePath)
                                },
                                label = { Text(item.name) },
                            )
                        }
                    }
                }

                // Line-numbered Code Editor
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .fadingEdges(codeVScroll, top = 8.dp, bottom = 12.dp)
                        .verticalScroll(codeVScroll)
                        .padding(12.dp),
                ) {
                    val editorTextStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    )
                    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
                    val visualLineCount = maxOf(lines.size, textLayout?.lineCount ?: lines.size)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 36.dp),
                    ) {
                        Column(
                            modifier = Modifier.width(44.dp).padding(end = 10.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            for (i in 1..visualLineCount) {
                                Text(
                                    text = i.toString(),
                                    softWrap = false,
                                    maxLines = 1,
                                    style = editorTextStyle.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    ),
                                )
                            }
                        }

                        val isDark = isSystemInDarkTheme()
                        val syntaxTransform = remember(ext, isDark) {
                            CodeSyntaxVisualTransformation(ext, isDark)
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { applyEdit(it) },
                            onTextLayout = { textLayout = it },
                            visualTransformation = syntaxTransform,
                            textStyle = editorTextStyle.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = 260.dp, minHeight = 320.dp)
                                .horizontalFadingEdges(codeHScroll, left = 6.dp, right = 10.dp)
                                .horizontalScroll(codeHScroll),
                        )
                    }
                }

                // Quick Snippet Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdges(snippetScroll)
                        .horizontalScroll(snippetScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QUICK_SNIPPETS.forEach { (label, code) ->
                        ExpressiveFilterChip(
                            selected = false,
                            onClick = {
                                val next = if (draft.endsWith("\n") || draft.isEmpty()) draft + code else "$draft\n$code"
                                applyEdit(next)
                            },
                            label = { Text(label) },
                        )
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ToolzExpressiveButton(
                        onClick = {
                            onSave(filePath, draft)
                            isDirty = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Save, null)
                        Text("Save", modifier = Modifier.padding(start = 6.dp))
                    }
                    if (canPushLiveToPaired) {
                        ToolzOutlinedExpressiveButton(
                            onClick = {
                                onSave(filePath, draft)
                                isDirty = false
                                onPushLive(filePath, draft)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Bolt, null)
                            Text("Push Live", modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        }
    }

    if (showUnsavedDialog) {
        com.frerox.toolz.ui.components.ExpressiveAlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Unsaved Changes") },
            text = { Text("Save edits to $filePath before closing?") },
            confirmButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    onSave(filePath, draft)
                    showUnsavedDialog = false
                    onDismiss()
                }) { Text("Save & Close") }
            },
            dismissButton = {
                com.frerox.toolz.ui.components.ToolzExpressiveTextButton(onClick = {
                    showUnsavedDialog = false
                    onDismiss()
                }) { Text("Discard") }
            },
        )
    }
}
