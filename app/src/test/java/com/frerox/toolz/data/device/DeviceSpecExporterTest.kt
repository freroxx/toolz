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

package com.frerox.toolz.data.device

import com.frerox.toolz.data.settings.DeviceExportQuota
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSpecExporterTest {

    private val samplePayload = DeviceSpecResponse(
        matchedDevice = "Tecno Camon 30S",
        sourceUrl = "https://www.gsmarena.com/tecno_camon_30s-13420.php?ref=test",
        image = "https://fdn2.gsmarena.com/vv/bigpic/tecno-camon-30s.jpg",
        specifications = mapOf(
            "Display" to mapOf("Size" to "6.78 inches, 109.9 cm2 (~89.5% screen-to-body ratio)"),
            "Platform" to mapOf("Chipset" to "Mediatek Helio G100 (6 nm)"),
            "Battery" to mapOf("Type" to "5000 mAh"),
        ),
    )

    @Test
    fun `extractDevId parses trailing numeric id ignoring query string`() {
        assertEquals("13420", DeviceSpecExporter.extractDevId(samplePayload.sourceUrl))
        assertNull(DeviceSpecExporter.extractDevId("https://example.com/no-id"))
    }

    @Test
    fun `buildShareUrl prefers device id with encoded name and falls back to query`() {
        val url = DeviceSpecExporter.buildShareUrl(samplePayload)
        assertEquals(
            "https://toolz-app.vercel.app/specs?device=13420&name=Tecno+Camon+30S",
            url,
        )

        val fallback = DeviceSpecExporter.buildShareUrl(
            samplePayload.copy(sourceUrl = ""),
        )
        assertEquals(
            "https://toolz-app.vercel.app/specs?q=Tecno+Camon+30S",
            fallback,
        )
    }

    @Test
    fun `formatMarkdown and formatPlainText contain headings and specs`() {
        val md = DeviceSpecExporter.formatMarkdown(samplePayload)
        assertTrue(md.contains("# Tecno Camon 30S"))
        assertTrue(md.contains("| Specification | Value |"))
        assertTrue(md.contains("5000 mAh"))

        val txt = DeviceSpecExporter.formatPlainText(samplePayload)
        assertTrue(txt.contains("Tecno Camon 30S"))
        assertTrue(txt.contains("[Battery]"))
        assertTrue(txt.contains("Type: 5000 mAh"))
    }

    @Test
    fun `DeviceExportQuota calculates percent and reset time`() {
        val q = DeviceExportQuota(used = 5, limit = 20, windowStartMs = 1_000L)
        assertEquals(25, q.percentUsed)
        assertEquals(15, q.remaining)
        assertFalse(q.isExhausted)
        assertEquals(DeviceExportQuota.WINDOW_MS - 500L, q.resetsInMs(nowMs = 1_500L))

        val full = q.copy(used = 20)
        assertEquals(100, full.percentUsed)
        assertTrue(full.isExhausted)
    }
}
