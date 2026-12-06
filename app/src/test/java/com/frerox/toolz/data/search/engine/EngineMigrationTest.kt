package com.frerox.toolz.data.search.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class EngineMigrationTest {

    @Test
    fun `unknown engines fall back to DUCKDUCKGO`() {
        // GOOGLE was retired and never came back; unknown persisted values must
        // resolve to a real, queryable engine rather than a virtual one.
        val removed = listOf(
            "GOOGLE", "google", "unknown_engine", "", "  ", "not-an-engine"
        )

        for (legacy in removed) {
            assertEquals(legacy, EngineId.DUCKDUCKGO, EngineId.fromString(legacy))
        }
    }

    @Test
    fun `maintained engines parse correctly`() {
        // Every enum entry is reachable by its name, case-insensitively.
        for (engine in EngineId.entries) {
            assertEquals(engine, EngineId.fromString(engine.name))
            assertEquals(engine, EngineId.fromString(engine.name.lowercase()))
        }
    }

    @Test
    fun `previously retired engines are maintained again`() {
        // These were removed at one point and later restored; keep them honest.
        val restored = listOf(
            EngineId.DUCKDUCKGO, EngineId.BRAVE, EngineId.STARTPAGE,
            EngineId.ECOSIA, EngineId.SWISSCOWS, EngineId.MOJEEK, EngineId.PRESEARCH,
        )

        for (engine in restored) {
            assertEquals(engine, EngineId.fromString(engine.name))
            assertEquals(engine, EngineId.fromString(engine.name.lowercase()))
        }
    }
}
