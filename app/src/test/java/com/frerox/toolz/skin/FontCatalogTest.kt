package com.frerox.toolz.data.skin

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FontCatalogTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Test
    fun catalogHasUniqueIdsAndOpenLicenses() {
        val ids = FontCatalog.BUILT_IN.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertTrue(FontCatalog.BUILT_IN.size >= 30)
        assertEquals(6, FontCatalog.BUILT_IN.count { it.bundled && it.id != FontCatalog.DEFAULT_ID })
        FontCatalog.BUILT_IN.forEach { spec ->
            assertTrue("bad license for ${spec.id}", spec.license in setOf("System", "OFL-1.1", "Apache-2.0"))
            if (!spec.bundled) {
                assertNotNull("missing url for ${spec.id}", spec.downloadUrl)
                assertNotNull("missing sha256 for ${spec.id}", spec.sha256)
                assertEquals("bad sha256 len for ${spec.id}", 64, spec.sha256?.length)
            }
        }
    }

    @Test
    fun normalizeForSkinMapsLocalAndInvalidToSystem() {
        assertEquals(FontCatalog.DEFAULT_ID, FontCatalog.normalizeForSkin(null))
        assertEquals(FontCatalog.DEFAULT_ID, FontCatalog.normalizeForSkin(""))
        assertEquals(FontCatalog.DEFAULT_ID, FontCatalog.normalizeForSkin("   "))
        assertEquals(FontCatalog.DEFAULT_ID, FontCatalog.normalizeForSkin("custom:abcd1234"))
        assertEquals(FontCatalog.DEFAULT_ID, FontCatalog.normalizeForSkin("unknown-font"))
        assertEquals("bricolage-grotesque", FontCatalog.normalizeForSkin("BRICOLAGE-GROTESQUE"))
    }

    @Test
    fun skinFontValidationAndFingerprintParity() {
        val base = SkinDto(id = "1", name = "Test Look", themeMode = "DARK", dynamicColor = false, iconPresetId = "lagoon")
        assertNull(base.validate())
        assertNull(base.copy(fontId = "fraunces").validate())
        assertNotNull(base.copy(fontId = "nonexistent-font").validate())

        // Legacy null, empty string, and explicit "system" hash identically.
        assertEquals(base.copy(fontId = null).fingerprint(), base.copy(fontId = "system").fingerprint())
        assertEquals(base.copy(fontId = "").fingerprint(), base.copy(fontId = "system").fingerprint())
        assertNotEquals(base.copy(fontId = "system").fingerprint(), base.copy(fontId = "fraunces").fingerprint())

        val raw = json.encodeToString(SkinDto.serializer(), base.copy(fontId = "outfit"))
        val decoded = json.decodeFromString(SkinDto.serializer(), raw)
        assertEquals("outfit", decoded.fontId)
    }

    @Test
    fun validatorAcceptsMinimalSfntAndRejectsBadFiles() {
        assertFalse(FontFileValidator.inspect(ByteArray(0)).valid)
        assertFalse(FontFileValidator.inspect("wOFF1234567890".toByteArray()).valid)
        assertFalse(FontFileValidator.inspect("wOF21234567890".toByteArray()).valid)
        assertFalse(FontFileValidator.inspect("PK\u0003\u00040000000000".toByteArray()).valid)
        assertFalse(FontFileValidator.inspect("PNG\r\n0000000000".toByteArray()).valid)

        // Minimal valid TrueType SFNT with a single 'head' table record.
        val buf = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(0x00010000) // TrueType sfntVersion
        buf.putShort(1)        // numTables
        buf.putShort(16)       // searchRange
        buf.putShort(0)        // entrySelector
        buf.putShort(0)        // rangeShift
        buf.put("head".toByteArray(Charsets.ISO_8859_1))
        buf.putInt(0)          // checkSum
        buf.putInt(28)         // offset
        buf.putInt(4)          // length
        val res = FontFileValidator.inspect(buf.array())
        assertTrue(res.valid)
        assertFalse(res.isVariable)
    }

    @Test
    fun sanitizeDisplayNameCleansSeparatorsAndExtension() {
        assertEquals("Plus Jakarta Sans", FontFileValidator.sanitizeDisplayName("Plus_Jakarta-Sans.ttf"))
        assertEquals("Custom Font", FontFileValidator.sanitizeDisplayName(".otf"))
    }
}
