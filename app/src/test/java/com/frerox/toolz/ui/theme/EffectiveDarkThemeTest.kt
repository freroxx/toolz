package com.frerox.toolz.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class EffectiveDarkThemeTest {

    @Test
    fun `forced modes win over the system`() {
        assertEquals(false, effectiveDarkTheme("LIGHT", systemDark = true))
        assertEquals(true, effectiveDarkTheme("DARK", systemDark = false))
    }

    @Test
    fun `system and unknown values follow the system`() {
        assertEquals(true, effectiveDarkTheme("SYSTEM", systemDark = true))
        assertEquals(false, effectiveDarkTheme("SYSTEM", systemDark = false))
        assertEquals(true, effectiveDarkTheme("BLUE", systemDark = true))
        assertEquals(false, effectiveDarkTheme("", systemDark = false))
        assertEquals(true, effectiveDarkTheme(null, systemDark = true))
    }

    @Test
    fun `stored values are case and whitespace tolerant`() {
        // Legacy/restored settings and server-feed skins have shipped
        // lower-case modes; they must resolve to the intended look, not SYSTEM.
        assertEquals(true, effectiveDarkTheme("dark", systemDark = false))
        assertEquals(false, effectiveDarkTheme("Light", systemDark = true))
        assertEquals(false, effectiveDarkTheme(" light ", systemDark = true))
        assertEquals(true, effectiveDarkTheme("system", systemDark = true))
    }
}
