package com.frerox.toolz.data.dashboard

import com.frerox.toolz.R
import com.frerox.toolz.data.settings.SettingsRepository
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardV3UnitTest {

    @Test
    fun `status engine emits truthful greeting when idle`() {
        val ctx = StatusEvidenceContext(
            userName = "Alex",
            hourOfDay = 9,
        )
        val candidates = DashboardStatusEngine.candidates(ctx)
        assertTrue(candidates.any { it.id == "greeting_primary" && it.eyebrow == StatusText.of(R.string.st_SearchScreen_greeting_morning) && it.headline == StatusText.literal("Alex") })
        assertFalse(candidates.any { it.id == "music_playing" || it.id == "timer_running" || it.id == "recording" })
    }

    @Test
    fun `privileged setup candidate explains each missing backend briefly`() {
        val base = StatusEvidenceContext(userName = "Alex", hourOfDay = 9)

        // Nothing set up at all.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivNoneDetected),
            DashboardStatusEngine.privilegedSetupCandidate(base)?.headline,
        )
        // Installed but not running.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivShizukuNotRunning),
            DashboardStatusEngine.privilegedSetupCandidate(
                base.copy(shizukuInstalled = true),
            )?.headline,
        )
        // Running but not authorized.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivAllowInShizuku),
            DashboardStatusEngine.privilegedSetupCandidate(
                base.copy(shizukuInstalled = true, shizukuRunning = true),
            )?.headline,
        )
        // Sui variant of the same state.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivSuiNotAllowed),
            DashboardStatusEngine.privilegedSetupCandidate(
                base.copy(shizukuRunning = true, isSui = true),
            )?.headline,
        )
        // Sui detected but not running must not fall through to the
        // "No Shizuku, Sui or root detected" claim.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivSuiNotRunning),
            DashboardStatusEngine.privilegedSetupCandidate(
                base.copy(isSui = true),
            )?.headline,
        )
        // Root alone does not clear the warning.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivRootNoShizuku),
            DashboardStatusEngine.privilegedSetupCandidate(
                base.copy(rootSuAvailable = true),
            )?.headline,
        )
        // Master switch off is its own message.
        assertEquals(
            StatusText.of(R.string.st_StatusHero_PrivMasterOff),
            DashboardStatusEngine.privilegedSetupCandidate(
                base.copy(privilegedMasterEnabled = false, shizukuAuthorized = true),
            )?.headline,
        )
        // Authorized with master on: no warning anywhere in the pool.
        val ready = base.copy(shizukuInstalled = true, shizukuRunning = true, shizukuAuthorized = true)
        assertEquals(null, DashboardStatusEngine.privilegedSetupCandidate(ready))
        assertFalse(DashboardStatusEngine.candidates(ready).any { it.id == "privileged_setup" })
        assertTrue(
            DashboardStatusEngine.candidates(base).any { it.id == "privileged_setup" },
        )
    }

    @Test
    fun `status engine includes music and keeps every urgent candidate timer first`() {
        val ctx = StatusEvidenceContext(
            userName = "Alex",
            hourOfDay = 14,
            isMusicPlaying = true,
            musicTitle = "Midnight City",
            musicArtist = "M83",
            isTimerRinging = true,
            batteryLevel = 8,
            isBatteryCharging = false,
            storageUsedPct = 0.96f,
        )
        val candidates = DashboardStatusEngine.candidates(ctx)
        // Ringing timer, 8% battery and 96% storage are all urgent
        // evidence: all three stay in the pool, timer first by weight.
        assertEquals(3, candidates.count { it.tier == StatusTier.URGENT })
        assertEquals("timer_ringing", candidates.first { it.tier == StatusTier.URGENT }.id)
        assertTrue(candidates.any { it.id == "music_playing" && it.headline == StatusText.literal("Midnight City") })
    }

    @Test
    fun `status engine pick is deterministic for same bucket and signature`() {
        val ctx = StatusEvidenceContext(
            userName = "Sam",
            hourOfDay = 20,
            nowMs = 1_700_000_000_000L,
            isMusicPlaying = true,
            musicTitle = "Track A",
            dueTasksCount = 3,
        )
        val first = DashboardStatusEngine.pick(ctx, rotationStep = 1)
        val second = DashboardStatusEngine.pick(ctx, rotationStep = 1)
        assertEquals(first, second)
    }

    @Test
    fun `status engine pick advances to a different candidate every step`() {
        // Greeting + privileged setup pool (idle context, nothing authorized).
        val ctx = StatusEvidenceContext(userName = "Sam", hourOfDay = 9)
        val ids = DashboardStatusEngine.candidates(ctx).map { it.id }
        assertEquals(2, ids.size)
        val steps = (0..3).map { DashboardStatusEngine.pick(ctx, rotationStep = it).id }
        for (i in 1 until steps.size) {
            assertFalse("step $i repeated ${steps[i]}", steps[i] == steps[i - 1])
        }
    }

    @Test
    fun `status engine pick pins urgent on every step`() {
        val ctx = StatusEvidenceContext(
            userName = "Sam",
            hourOfDay = 9,
            isTimerRinging = true,
            batteryLevel = 100,
        )
        for (step in 0..3) {
            assertEquals("timer_ringing", DashboardStatusEngine.pick(ctx, rotationStep = step).id)
        }
    }

    @Test
    fun `control bar sanitization enforces defaults, dedupe, and max 6`() {
        assertEquals(
            SettingsRepository.DEFAULT_CONTROL_BAR_IDS,
            SettingsRepository.sanitizeControlBarItems(null),
        )
        assertEquals(
            SettingsRepository.DEFAULT_CONTROL_BAR_IDS,
            SettingsRepository.sanitizeControlBarItems("   "),
        )
        val custom = SettingsRepository.sanitizeControlBarItems(
            "UPDATER, OFFLINE, BOGUS, UPDATER, PERFORMANCE, ACTIONS, NEWS, EDIT, DEVELOPER, SETTINGS"
        )
        assertEquals(6, custom.size)
        assertEquals(
            listOf("UPDATER", "OFFLINE", "PERFORMANCE", "ACTIONS", "NEWS", "EDIT"),
            custom,
        )
    }

    @Test
    fun `grid item capabilities lock resize on stats and quick notes`() {
        val statsCaps = GridItemCapabilities.forItem(GridItemType.WIDGET, DashboardWidgetRef.STATS)
        assertTrue(statsCaps.canMove)
        assertFalse(statsCaps.canResize)
        assertTrue(statsCaps.canRemove)

        val notesCaps = GridItemCapabilities.forItem(GridItemType.WIDGET, DashboardWidgetRef.QUICK_NOTES)
        assertTrue(notesCaps.canMove)
        assertFalse(notesCaps.canResize)
        assertTrue(notesCaps.canRemove)

        val toolCaps = GridItemCapabilities.forItem(GridItemType.TOOL, "notepad")
        assertTrue(toolCaps.canMove)
        assertTrue(toolCaps.canResize)
        assertTrue(toolCaps.canRemove)
    }

    @Test
    fun `backup payload v2 round-trips sections and stays compatible with v1`() {
        val payloadV2 = DashboardBackupPayload(
            version = 2,
            homes = listOf(DashboardHomeEntity(id = "h1", title = "Main", iconName = "home", sortOrder = 0, isDefault = true)),
            sections = listOf(DashboardSectionEntity(id = "s1", homeId = "h1", title = "Pinned", sortOrder = 0)),
            gridItems = listOf(DashboardGridItemEntity(id = "i1", homeId = "h1", itemType = GridItemType.TOOL, refId = "timer", sortOrder = 0, sectionId = "s1")),
        )
        val encoded = Json.encodeToString(DashboardBackupPayload.serializer(), payloadV2)
        val decoded = Json.decodeFromString(DashboardBackupPayload.serializer(), encoded)
        assertEquals(2, decoded.version)
        assertEquals("s1", decoded.sections.single().id)
        assertEquals("s1", decoded.gridItems.single().sectionId)

        val legacyJson = """{"version":1,"homes":[{"id":"h1","title":"Main","iconName":"home","sortOrder":0,"isDefault":true,"createdAt":1}],"gridItems":[{"id":"i1","homeId":"h1","itemType":"TOOL","refId":"timer","sortOrder":0}]}"""
        val json = Json { ignoreUnknownKeys = true }
        val decodedLegacy = json.decodeFromString(DashboardBackupPayload.serializer(), legacyJson)
        assertEquals(1, decodedLegacy.version)
        assertTrue(decodedLegacy.sections.isEmpty())
        assertEquals(null, decodedLegacy.gridItems.single().sectionId)
    }
}
