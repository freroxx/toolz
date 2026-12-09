package com.frerox.toolz.data.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSkinQaTest {

    private fun validSkin() = SkinDto(
        id = "x",
        name = "My Skin",
        themeMode = "DARK",
        dynamicColor = false,
        iconPresetId = "lagoon",
    )

    @Test
    fun `skin name validation trims and enforces 3 to 32 chars`() {
        assertNull(validSkin().copy(name = "abc").validate())
        assertNull(validSkin().copy(name = "a".repeat(32)).validate())
        assertNull(validSkin().copy(name = "  abc  ").validate())
        assertEquals("Name too short", validSkin().copy(name = "ab").validate())
        assertEquals("Name too short", validSkin().copy(name = "  ab  ").validate())
        assertEquals("Name too short", validSkin().copy(name = "   ").validate())
        assertEquals("Name too long", validSkin().copy(name = "a".repeat(33)).validate())
    }

    @Test
    fun `skin theme mode validation normalises case before checking`() {
        assertNull(validSkin().copy(themeMode = "SYSTEM").validate())
        assertNull(validSkin().copy(themeMode = "LIGHT").validate())
        assertNull(validSkin().copy(themeMode = "dark").validate())
        assertNull(validSkin().copy(themeMode = "Dark").validate())
        assertNull(validSkin().copy(themeMode = "system").validate())
        assertEquals("Bad themeMode", validSkin().copy(themeMode = "BLUE").validate())
        assertEquals("Bad themeMode", validSkin().copy(themeMode = "").validate())
    }

    @Test
    fun `skin icon shape validation accepts legacy wire names`() {
        assertNull(validSkin().copy(iconShape = "HEXAGON").validate())
        assertNull(validSkin().copy(iconShape = "hexagon").validate())
        assertNull(validSkin().copy(iconShape = "Pill").validate())
        assertEquals("Bad iconShape", validSkin().copy(iconShape = "").validate())
        assertEquals("Bad iconShape", validSkin().copy(iconShape = "SQUARE").validate())
    }

    @Test
    fun `skin icon preset validation accepts built-ins only`() {
        assertNull(validSkin().copy(iconPresetId = "lagoon").validate())
        assertNull(validSkin().copy(iconPresetId = IconCatalog.DEFAULT_ID).validate())
        assertEquals("Unknown icon", validSkin().copy(iconPresetId = "").validate())
        // "custom"/CUSTOM_ID name a device-local photo that cannot travel
        // with a shared skin, so validation rejects both.
        assertEquals("Unknown icon", validSkin().copy(iconPresetId = "custom").validate())
        assertEquals("Unknown icon", validSkin().copy(iconPresetId = IconCatalog.CUSTOM_ID).validate())
    }

    @Test
    fun `fingerprint normalises theme case and unknown icon and shape`() {
        val base = validSkin()
        assertEquals(base.fingerprint(), base.copy(themeMode = "dark").fingerprint())
        assertEquals(
            base.copy(iconPresetId = IconCatalog.DEFAULT_ID).fingerprint(),
            base.copy(iconPresetId = "no-such-preset").fingerprint(),
        )
        assertEquals(
            base.copy(iconShape = "OCTAGON").fingerprint(),
            base.copy(iconShape = "SQUARE").fingerprint(),
        )
    }

    @Test
    fun `fingerprint ignores identity and publication fields`() {
        val base = validSkin()
        assertEquals(
            base.fingerprint(),
            base.copy(id = "other", author = "someone", featured = true, status = "archived").fingerprint(),
        )
        assertNotEquals(base.fingerprint(), base.copy(secondary = 0xFF112233).fingerprint())
        assertNotEquals(base.fingerprint(), base.copy(iconAdaptTheme = false).fingerprint())
        assertNotEquals(base.fingerprint(), base.copy(iconFollowDynamic = false).fingerprint())
        assertNotEquals(base.fingerprint(), base.copy(iconFg = 0xFF112233).fingerprint())
        assertNotEquals(base.fingerprint(), base.copy(iconStroke = 0xFF112233).fingerprint())
    }

    @Test
    fun `fingerprint distinguishes null colour from explicit argb values`() {
        val base = validSkin()
        // null encodes as "null", never as a real ARGB value: -1L (unsigned
        // 4294967295, opaque white) is a distinct look from "no override".
        assertNotEquals(base.fingerprint(), base.copy(primary = -1L).fingerprint())
        assertNotEquals(base.fingerprint(), base.copy(primary = 0L).fingerprint())
        // Unsigned masking: -1L and 0xFFFFFFFFL are the same ARGB value.
        assertEquals(
            base.copy(primary = -1L).fingerprint(),
            base.copy(primary = 0xFFFFFFFFL).fingerprint(),
        )
    }

    @Test
    fun `icon catalog invariants hold for every preset`() {
        assertEquals(IconCatalog.BUILT_IN.size, IconCatalog.BUILT_IN.map { it.id }.distinct().size)
        IconCatalog.BUILT_IN.forEach { spec ->
            assertTrue("blank id ${spec.id}", spec.id.isNotBlank())
            assertTrue("blank name ${spec.id}", spec.name.isNotBlank())
            assertTrue("unknown tag ${spec.tag}", spec.tag in IconCatalog.tags)
        }
        assertEquals("All", IconCatalog.tags.first())
        assertTrue(IconCatalog.BUILT_IN.any { it.id == IconCatalog.DEFAULT_ID })
        assertTrue(IconCatalog.BUILT_IN.any { it.id == IconCatalog.LIQUID_GLASS_ID })
        assertFalse(IconCatalog.BUILT_IN.any { it.id == IconCatalog.CUSTOM_ID })
        assertEquals(IconCatalog.DEFAULT_ID, IconCatalog.find(null).id)
    }

    @Test
    fun `minimal icon spec defaults its theme colours from the body`() {
        val spec = IconSpec(id = "x", name = "X", rim = 1L, bodyStart = 2L, disc = 3L)
        assertNull(spec.bodyEnd)
        assertNull(spec.carve)
        assertEquals(2L, spec.themePrimaryLight)
        assertEquals(2L, spec.themeSecondaryLight)
        assertEquals(2L, spec.themePrimaryDark)
        assertEquals(2L, spec.themeSecondaryDark)
        assertEquals(2L, spec.themePrimary(isDark = false))
        assertEquals(2L, spec.themeSecondary(isDark = true))
    }

    @Test
    fun `launcher aliases round trip every preset in both shapes`() {
        IconCatalog.BUILT_IN.forEach { spec ->
            assertEquals(spec.id, LauncherIconManager.presetIdForAlias(LauncherIconManager.aliasName(spec.id)))
            assertEquals(
                spec.id,
                LauncherIconManager.presetIdForAlias(LauncherIconManager.aliasName(spec.id, "CIRCLE")),
            )
        }
        assertEquals(
            IconCatalog.BUILT_IN.size * 2,
            LauncherIconManager.allAliasNames().size,
        )
    }

    @Test
    fun `launcher alias shape parsing falls back to octagon`() {
        assertTrue(LauncherIconManager.isCircleShape("circle"))
        assertTrue(LauncherIconManager.isCircleShape("PILL"))
        assertFalse(LauncherIconManager.isCircleShape("hexagon"))
        assertFalse(LauncherIconManager.isCircleShape("OCTAGON"))
        assertFalse(LauncherIconManager.isCircleShape(null))
        assertFalse(LauncherIconManager.isCircleShape(""))
        assertEquals(
            ".Icon_grape_haze_circle",
            LauncherIconManager.aliasName("no-such-preset", "CIRCLE"),
        )
        assertEquals(
            ".Icon_grape_haze",
            LauncherIconManager.aliasName("no-such-preset", "SQUARE"),
        )
    }

    @Test
    fun `preset tile resource names derive from the canonical preset`() {
        assertEquals("ic_fg_teal_pop", PresetTileRenderer.fgName("teal-pop", null))
        assertEquals("ic_fg_teal_pop_circle", PresetTileRenderer.fgName("teal-pop", "CIRCLE"))
        assertEquals("ic_fg_grape_haze_circle", PresetTileRenderer.fgName("no-such", "PILL"))
        assertEquals("ic_bg_teal_pop", PresetTileRenderer.bgName("teal-pop"))
        assertEquals("ic_bg_grape_haze", PresetTileRenderer.bgName("no-such"))
    }

    @Test
    fun `legacy skins have unique ids`() {
        assertEquals(LegacySkins.ALL.size, LegacySkins.ALL.map { it.id }.distinct().size)
    }
}
