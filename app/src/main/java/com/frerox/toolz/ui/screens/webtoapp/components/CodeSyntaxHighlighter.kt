/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.ui.screens.webtoapp.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import org.json.JSONArray
import org.json.JSONObject

class CodeSyntaxVisualTransformation(
    private val extension: String,
    private val isDark: Boolean,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = highlightCode(text.text, extension, isDark)
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    companion object {
        private val JS_KEYWORDS = Regex(
            "\\b(const|let|var|function|return|if|else|for|while|switch|case|break|continue|class|extends|import|export|from|default|async|await|try|catch|finally|throw|new|typeof|instanceof|true|false|null|undefined|this|window|document|console)\\b"
        )
        private val STRING_REGEX = Regex("(\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`(?:\\\\.|[^`\\\\])*`)")
        private val COMMENT_BLOCK_REGEX = Regex("/\\*[\\s\\S]*?\\*/")
        private val COMMENT_LINE_REGEX = Regex("//[^\\n]*")
        private val HTML_COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
        private val HTML_TAG_REGEX = Regex("</?[a-zA-Z0-9-]+|/?\\s*>")
        private val HTML_ATTR_REGEX = Regex("\\b([a-zA-Z_:][a-zA-Z0-9_.:-]*)\\s*=")
        private val CSS_PROP_REGEX = Regex("\\b([a-zA-Z-]+)\\s*:")
        private val NUMBER_REGEX = Regex("\\b\\d+(?:\\.\\d+)?(?:px|rem|em|vh|vw|%|ms|s)?\\b")
        private val HEX_COLOR_REGEX = Regex("#[0-9a-fA-F]{3,8}\\b")

        fun highlightCode(code: String, extension: String, isDark: Boolean): AnnotatedString {
            val tagColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
            val attrColor = if (isDark) Color(0xFFC4B5FD) else Color(0xFF6D28D9)
            val keywordColor = if (isDark) Color(0xFFF472B6) else Color(0xFFBE185D)
            val stringColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
            val numberColor = if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C)
            val commentColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

            return buildAnnotatedString {
                append(code)
                when (extension.lowercase()) {
                    "html", "htm", "svg", "xml" -> {
                        HTML_TAG_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
                        }
                        HTML_ATTR_REGEX.findAll(code).forEach { m ->
                            val g = m.groups[1] ?: return@forEach
                            addStyle(SpanStyle(color = attrColor), g.range.first, g.range.last + 1)
                        }
                        STRING_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = stringColor), it.range.first, it.range.last + 1)
                        }
                        HTML_COMMENT_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                        }
                    }
                    "css" -> {
                        CSS_PROP_REGEX.findAll(code).forEach { m ->
                            val g = m.groups[1] ?: return@forEach
                            addStyle(SpanStyle(color = attrColor), g.range.first, g.range.last + 1)
                        }
                        HEX_COLOR_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                        }
                        NUMBER_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = numberColor), it.range.first, it.range.last + 1)
                        }
                        STRING_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = stringColor), it.range.first, it.range.last + 1)
                        }
                        COMMENT_BLOCK_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                        }
                    }
                    "json" -> {
                        CSS_PROP_REGEX.findAll(code).forEach { m ->
                            val g = m.groups[1] ?: return@forEach
                            addStyle(SpanStyle(color = attrColor), g.range.first, g.range.last + 1)
                        }
                        STRING_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = stringColor), it.range.first, it.range.last + 1)
                        }
                        NUMBER_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = numberColor), it.range.first, it.range.last + 1)
                        }
                        Regex("\\b(true|false|null)\\b").findAll(code).forEach {
                            addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
                        }
                    }
                    else -> {
                        JS_KEYWORDS.findAll(code).forEach {
                            addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1)
                        }
                        NUMBER_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = numberColor), it.range.first, it.range.last + 1)
                        }
                        STRING_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = stringColor), it.range.first, it.range.last + 1)
                        }
                        COMMENT_LINE_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                        }
                        COMMENT_BLOCK_REGEX.findAll(code).forEach {
                            addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                        }
                    }
                }
            }
        }
    }
}

object CodeFormatter {
    private val VOID_HTML_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr", "!doctype",
    )

    fun format(code: String, extension: String): String {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return code
        return when (extension.lowercase()) {
            "json" -> formatJson(trimmed)
            "html", "htm", "svg", "xml" -> formatHtml(trimmed)
            else -> formatBraces(trimmed)
        }
    }

    private fun formatJson(raw: String): String {
        val expanded = buildString {
            var inString = false
            var escaped = false
            for (ch in raw) {
                if (escaped) {
                    append(ch)
                    escaped = false
                    continue
                }
                if (ch == '\\' && inString) {
                    append(ch)
                    escaped = true
                    continue
                }
                if (ch == '"') inString = !inString
                if (!inString) {
                    when (ch) {
                        '{', '[' -> append(ch).append('\n')
                        '}', ']' -> append('\n').append(ch)
                        ',' -> append(ch).append('\n')
                        ':' -> append(": ")
                        else -> if (!ch.isWhitespace()) append(ch)
                    }
                } else {
                    append(ch)
                }
            }
        }
        return formatBraces(expanded)
    }

    private fun formatHtml(raw: String): String {
        val lines = raw.replace(Regex(">\\s*<"), ">\n<").lines()
        val out = StringBuilder()
        var indent = 0
        for (line in lines) {
            val t = line.trim()
            if (t.isEmpty()) continue
            val isClosing = t.startsWith("</")
            if (isClosing && indent > 0) indent--
            out.append("  ".repeat(indent)).append(t).append('\n')
            val tagMatch = Regex("^<([a-zA-Z0-9!-]+)").find(t)
            val tagName = tagMatch?.groupValues?.getOrNull(1)?.lowercase()
            val opensTag = tagName != null &&
                !isClosing &&
                !t.endsWith("/>") &&
                !t.contains("</$tagName>") &&
                tagName !in VOID_HTML_TAGS
            if (opensTag) indent++
        }
        return out.toString().trimEnd()
    }

    private fun formatBraces(raw: String): String {
        val out = StringBuilder()
        var indent = 0
        for (line in raw.lines()) {
            val t = line.trim()
            if (t.isEmpty()) {
                out.append('\n')
                continue
            }
            if (t.startsWith("}") || t.startsWith("]")) {
                if (indent > 0) indent--
            }
            out.append("  ".repeat(indent)).append(t).append('\n')
            val openCount = t.count { it == '{' || it == '[' }
            val closeCount = t.count { it == '}' || it == ']' }
            val net = openCount - closeCount - if (t.startsWith("}") || t.startsWith("]")) -1 else 0
            indent = (indent + net).coerceAtLeast(0)
        }
        return out.toString().trimEnd()
    }
}
