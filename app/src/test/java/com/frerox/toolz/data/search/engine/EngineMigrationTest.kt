package com.frerox.toolz.data.search.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EngineMigrationTest {

    @Test
    fun `unknown engines fall back to META`() {
        // Unknown persisted values resolve to META (the independent fan-out)
        // rather than a single guessed engine.
        val removed = listOf(
            "GOOGLE", "google", "unknown_engine", "", "  ", "not-an-engine"
        )

        for (legacy in removed) {
            assertEquals(legacy, EngineId.META, EngineId.fromString(legacy))
        }
    }

    @Test
    fun `working engines parse correctly`() {
        // Tier A + Bing round-trip by name, case-insensitively.
        val working = listOf(
            EngineId.DUCKDUCKGO, EngineId.BRAVE, EngineId.MARGINALIA,
            EngineId.MOJEEK, EngineId.BING, EngineId.META, EngineId.CUSTOM,
        )
        for (engine in working) {
            assertEquals(engine, EngineId.fromString(engine.name))
            assertEquals(engine, EngineId.fromString(engine.name.lowercase()))
        }
    }

    @Test
    fun `removed engines remap to META`() {
        // Live-verified dead ends (Yahoo 500/wall, Qwant DataDome, Presearch
        // signup redirect, Ecosia 403, Startpage Anubis wall, Swisscows
        // JS-only): persisted selections must not dead-end on them.
        val dead = listOf(
            EngineId.YAHOO, EngineId.QWANT, EngineId.PRESEARCH,
            EngineId.ECOSIA, EngineId.SWISSCOWS, EngineId.STARTPAGE,
        )
        for (engine in dead) {
            assertEquals(engine.name, EngineId.META, EngineId.fromString(engine.name))
            assertEquals(engine.name, EngineId.META, EngineId.fromString(engine.name.lowercase()))
        }
        // And none of them is offered as a concrete selectable engine.
        for (engine in dead) {
            assertFalse(engine.name, EngineId.CONCRETE.contains(engine))
        }
    }
}
