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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSpecMapperTest {

    private fun payload(
        vararg sections: Pair<String, Map<String, String>>,
    ): DeviceSpecResponse = DeviceSpecResponse(specifications = mapOf(*sections))

    @Test
    fun `keyFacts uses Display Size first segment capped at 30`() {
        val longSize = "6.7 inches, 123ppi, " + "x".repeat(40)
        val facts = DeviceSpecMapper.keyFacts(
            mapOf("Display" to mapOf("Size" to longSize)),
        )
        assertEquals(1, facts.size)
        assertEquals(DeviceSpecMapper.KeyFactKind.DISPLAY, facts[0].kind)
        assertEquals("6.7 inches", facts[0].value)

        val capped = DeviceSpecMapper.keyFacts(
            mapOf("Display" to mapOf("Size" to "A".repeat(50) + ", rest")),
        )
        assertEquals("A".repeat(30), capped.single().value)
    }

    @Test
    fun `keyFacts falls back to CPU for chipset`() {
        val facts = DeviceSpecMapper.keyFacts(
            mapOf("Platform" to mapOf("CPU" to "Octa-core (1x3.2 GHz), stuff")),
        )
        assertEquals(1, facts.size)
        assertEquals(DeviceSpecMapper.KeyFactKind.CHIPSET, facts[0].kind)
        assertEquals("Octa-core (1x3.2 GHz)", facts[0].value)
    }

    @Test
    fun `keyFacts extracts battery mAh`() {
        val facts = DeviceSpecMapper.keyFacts(
            mapOf("Battery" to mapOf("Type" to "Li-Po 5000 mAh, 25W")),
        )
        assertEquals(
            listOf(DeviceSpecMapper.KeyFact(DeviceSpecMapper.KeyFactKind.BATTERY, "5000 mAh")),
            facts,
        )
    }

    @Test
    fun `keyFacts uses first segment for non-mAh battery`() {
        val facts = DeviceSpecMapper.keyFacts(
            mapOf("Battery" to mapOf("Type" to "Li-Ion 4000mAh, non-removable")),
        )
        // 4000mAh without space still matches the mAh regex.
        assertEquals("4000 mAh", facts.single().value)

        val plain = DeviceSpecMapper.keyFacts(
            mapOf("Battery" to mapOf("Type" to "Removable Li-Ion, 25W")),
        )
        assertEquals("Removable Li-Ion", plain.single().value)
    }

    @Test
    fun `keyFacts filters missing and Not listed sections`() {
        assertTrue(DeviceSpecMapper.keyFacts(emptyMap()).isEmpty())
        assertTrue(
            DeviceSpecMapper.keyFacts(
                mapOf("Display" to mapOf("Size" to "Not listed")),
            ).isEmpty(),
        )
        assertTrue(
            DeviceSpecMapper.keyFacts(
                mapOf("Platform" to mapOf("Chipset" to "   ")),
            ).isEmpty(),
        )
    }

    @Test
    fun `brandOf canonicalizes known brands`() {
        assertEquals("Samsung", DeviceSpecMapper.brandOf("Samsung Galaxy S24"))
        assertEquals("Xiaomi", DeviceSpecMapper.brandOf("Redmi Note 13"))
        assertEquals("Xiaomi", DeviceSpecMapper.brandOf("Poco X6"))
        assertEquals("OnePlus", DeviceSpecMapper.brandOf("OnePlus 12"))
        assertEquals("Samsung", DeviceSpecMapper.brandOf("samsung galaxy"))
        assertEquals("Xiaomi", DeviceSpecMapper.brandOf("REDMI Note"))
        assertNull(DeviceSpecMapper.brandOf("FooPhone"))
        assertNull(DeviceSpecMapper.brandOf(""))
    }

    @Test
    fun `buildCompareRows preserves first-seen section order and pads missing`() {
        val a = payload(
            "Network" to mapOf("Technology" to "5G"),
            "Display" to mapOf("Size" to "6.1 inches"),
        )
        val b = payload(
            "Display" to mapOf("Size" to "6.7 inches", "Type" to "AMOLED"),
            "Battery" to mapOf("Type" to "5000 mAh"),
        )

        val sections = DeviceSpecMapper.buildCompareRows(listOf(a, b))

        assertEquals(listOf("Network", "Display", "Battery"), sections.map { it.name })

        val network = sections[0]
        assertEquals(listOf("5G", "Not listed"), network.rows.single().values)
        assertTrue(network.rows.single().differs)

        val displaySize = sections[1].rows.first { it.key == "Size" }
        assertEquals(listOf("6.1 inches", "6.7 inches"), displaySize.values)
        assertTrue(displaySize.differs)

        val displayType = sections[1].rows.first { it.key == "Type" }
        assertEquals(listOf("Not listed", "AMOLED"), displayType.values)
    }

    @Test
    fun `buildCompareRows differs is case and trim insensitive`() {
        val a = payload("Display" to mapOf("Size" to "  6.1 Inches "))
        val b = payload("Display" to mapOf("Size" to "6.1 inches"))

        val row = DeviceSpecMapper.buildCompareRows(listOf(a, b))
            .single().rows.single()

        assertEquals(listOf("6.1 Inches", "6.1 inches"), row.values)
        assertEquals(false, row.differs)
    }

    @Test
    fun `buildCompareRows blank value becomes Not listed`() {
        val a = payload("Display" to mapOf("Size" to "   "))
        val b = payload("Display" to mapOf("Size" to "6.1 inches"))

        val row = DeviceSpecMapper.buildCompareRows(listOf(a, b))
            .single().rows.single()

        assertEquals(listOf("Not listed", "6.1 inches"), row.values)
        assertTrue(row.differs)
    }

    @Test
    fun `SPEC_BRANDS mirrors website list`() {
        assertEquals(17, DeviceSpecMapper.SPEC_BRANDS.size)
        assertEquals("All", DeviceSpecMapper.SPEC_BRANDS.first())
        assertEquals("Tecno", DeviceSpecMapper.SPEC_BRANDS.last())
    }
}
