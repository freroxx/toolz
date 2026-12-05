/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp

import com.frerox.toolz.ui.screens.webtoapp.components.CodeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteDiagnosticsAndFormatterTest {

    @Test
    fun `normalizeUrl prepends https when scheme missing`() {
        assertEquals("https://example.com", WebsiteDiagnostics.normalizeUrl("example.com"))
        assertEquals("http://localhost:8080", WebsiteDiagnostics.normalizeUrl("http://localhost:8080"))
        assertEquals("https://toolz.dev/app", WebsiteDiagnostics.normalizeUrl("  https://toolz.dev/app  "))
    }

    @Test
    fun `normalizeHexColor expands shorthand and validates hex`() {
        assertEquals("#AABBCC", WebsiteDiagnostics.normalizeHexColor("#abc"))
        assertEquals("#2563EB", WebsiteDiagnostics.normalizeHexColor("#2563eb"))
        assertNull(WebsiteDiagnostics.normalizeHexColor("blue"))
        assertNull(WebsiteDiagnostics.normalizeHexColor("#12345"))
    }

    @Test
    fun `resolveAbsoluteUrl resolves relative manifest icon paths`() {
        assertEquals(
            "https://example.com/icons/icon-192.png",
            WebsiteDiagnostics.resolveAbsoluteUrl("https://example.com/manifest.json", "icons/icon-192.png"),
        )
        assertEquals(
            "https://cdn.example.com/logo.png",
            WebsiteDiagnostics.resolveAbsoluteUrl("https://example.com/app/manifest.json", "https://cdn.example.com/logo.png"),
        )
    }

    @Test
    fun `CodeFormatter indents html and json cleanly`() {
        val formattedHtml = CodeFormatter.format("<div><p>Hello</p></div>", "html")
        assertTrue(formattedHtml.contains("  <p>Hello</p>"))

        val formattedJson = CodeFormatter.format("""{"name":"Toolz","ok":true}""", "json")
        assertTrue(formattedJson.contains("\n  \"name\": \"Toolz\""))
    }
}
