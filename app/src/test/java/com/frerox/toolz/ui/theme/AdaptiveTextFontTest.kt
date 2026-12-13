package com.frerox.toolz.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveTextFontTest {

    @Test
    fun `disabled always resolves to fixed scale`() {
        assertEquals(1f, effectiveFontScale(false, 1f), 0f)
        assertEquals(1f, effectiveFontScale(false, 0.7f), 0f)
        assertEquals(1f, effectiveFontScale(false, 2f), 0f)
    }

    @Test
    fun `enabled passes system scale through in range`() {
        assertEquals(1f, effectiveFontScale(true, 1f), 0f)
        assertEquals(1.15f, effectiveFontScale(true, 1.15f), 0f)
        assertEquals(0.85f, effectiveFontScale(true, 0.85f), 0f)
        assertEquals(1.30f, effectiveFontScale(true, 1.30f), 0f)
    }

    @Test
    fun `enabled clamps the system extremes`() {
        // Android's smallest/largest accessibility sizes must not shrink body
        // text past readability or blow fixed-height rows apart.
        assertEquals(0.85f, effectiveFontScale(true, 0.7f), 0f)
        assertEquals(1.30f, effectiveFontScale(true, 1.6f), 0f)
        assertEquals(1.30f, effectiveFontScale(true, 2f), 0f)
    }

    @Test
    fun `applying twice is idempotent`() {
        // MainActivity provides the effective density around ToolzTheme, which
        // applies the same rule again; the composition must not drift.
        for (system in listOf(0.7f, 1f, 1.2f, 2f)) {
            val once = effectiveFontScale(true, system)
            assertEquals(once, effectiveFontScale(true, once), 0f)
        }
        assertEquals(1f, effectiveFontScale(false, effectiveFontScale(false, 2f)), 0f)
    }
}
