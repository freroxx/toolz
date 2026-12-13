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

package com.frerox.toolz.data.search.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * META composition contract: Bing and Yahoo are syndicated/duplicative and
 * wall-prone, so they must never re-enter the fan-out (they stay available
 * as single-engine selections). Every META member must have a parser.
 */
class EngineMetaCompositionTest {

    @Test
    fun `meta members are the independent indexes, no bing yahoo qwant`() {
        assertEquals(
            listOf(EngineId.DUCKDUCKGO, EngineId.BRAVE, EngineId.MARGINALIA, EngineId.MOJEEK),
            EngineId.META_MEMBERS,
        )
        assertEquals(EngineId.META_MEMBERS, EngineId.AI_META_MEMBERS)
        assertFalse(EngineId.META_MEMBERS.contains(EngineId.BING))
        assertFalse(EngineId.META_MEMBERS.contains(EngineId.YAHOO))
        assertFalse(EngineId.META_MEMBERS.contains(EngineId.QWANT))
    }

    @Test
    fun `concrete engines are exactly the working parsers`() {
        assertEquals(
            listOf(EngineId.DUCKDUCKGO, EngineId.BRAVE, EngineId.MARGINALIA, EngineId.MOJEEK, EngineId.BING),
            EngineId.CONCRETE,
        )
        // Every META member is concrete (has a registered parser path).
        EngineId.META_MEMBERS.forEach { assertFalse(it.name, !EngineId.CONCRETE.contains(it)) }
    }
}
