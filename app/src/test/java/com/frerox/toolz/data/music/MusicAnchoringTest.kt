/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as part of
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

package com.frerox.toolz.data.music

import com.frerox.toolz.data.backup.RestoredMusicPlan
import com.frerox.toolz.data.backup.isRestoredTrackOnline
import com.frerox.toolz.data.backup.remapPlaylistUris
import com.frerox.toolz.data.backup.remapRestoredMusic
import com.frerox.toolz.data.backup.restoredPlaylistAlreadyExists
import com.frerox.toolz.service.restoredStartPositionMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * E2 music anchoring: fingerprint normalization, user-data merge rules, the
 * pure scan matcher, prune safety gate, and the backup restore remap.
 * (Migration SQL itself is not unit-testable here.)
 */
class MusicAnchoringTest {

    private fun track(
        uri: String,
        title: String = "Song",
        artist: String? = "Artist",
        album: String? = "Album",
        duration: Long = 180_000L,
        path: String? = null,
        sourceUrl: String? = null,
        fingerprint: String = "",
        sizeBytes: Long = 0L,
        deletedAtMs: Long = 0L,
        playCount: Int = 0,
        totalListenMs: Long = 0L,
        lastPlayed: Long = 0L,
        isFavorite: Boolean = false,
        aiLyrics: String? = null,
        aiSongMeaning: String? = null,
        lastAiSync: Long = 0L,
        lrcOffsetMs: Long = 0L,
        karaokeSingCount: Int = 0
    ) = MusicTrack(
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        duration = duration,
        path = path,
        sourceUrl = sourceUrl,
        fingerprint = fingerprint,
        sizeBytes = sizeBytes,
        deletedAtMs = deletedAtMs,
        playCount = playCount,
        totalListenMs = totalListenMs,
        lastPlayed = lastPlayed,
        isFavorite = isFavorite,
        aiLyrics = aiLyrics,
        aiSongMeaning = aiSongMeaning,
        lastAiSync = lastAiSync,
        lrcOffsetMs = lrcOffsetMs,
        karaokeSingCount = karaokeSingCount
    )

    // ── fingerprint ─────────────────────────────────────────────────────────

    @Test
    fun fingerprint_normalizesCaseWhitespaceAndNulls() {
        assertEquals(
            "hey jude|the beatles||1000|2000",
            musicFingerprint("  Hey   Jude ", " The\t Beatles", null, 1000L, 2000L)
        )
        assertEquals(
            musicFingerprint("A", "B", "C", 1L, 2L),
            musicFingerprint("a ", " b", "c", 1L, 2L)
        )
    }

    @Test
    fun fingerprint_coercesNegativesToZero() {
        assertEquals("t|a|b|0|0", musicFingerprint("T", "A", "B", -5L, -9L))
    }

    @Test
    fun sourceUrlFingerprint_isTrimmedVariant() {
        assertEquals("src|https://x/y.mp3", musicFingerprintForSourceUrl("  https://x/y.mp3 "))
    }

    @Test
    fun effectiveFingerprint_prefersStoredThenSourceUrlForOnlineOnly() {
        val stored = track("u1", fingerprint = "stored-fp", sourceUrl = "https://x/y")
        assertEquals("stored-fp", effectiveMusicFingerprint(stored))

        val onlineOnly = track("u2", sourceUrl = "https://x/y", path = null)
        assertEquals("src|https://x/y", effectiveMusicFingerprint(onlineOnly))

        val local = track("u3", title = "T", artist = "A", album = "B", duration = 7L, sizeBytes = 8L)
        assertEquals("t|a|b|7|8", effectiveMusicFingerprint(local))
    }

    // ── mergeUserData ───────────────────────────────────────────────────────

    @Test
    fun merge_sumsCountersTakesMaxAndKeepsTargetIdentity() {
        val target = track(
            uri = "live", title = "Live Title", playCount = 3, totalListenMs = 100L,
            lastPlayed = 10L, karaokeSingCount = 2, lastAiSync = 5L
        )
        val source = track(
            uri = "old", title = "Old Title", playCount = 4, totalListenMs = 250L,
            lastPlayed = 99L, karaokeSingCount = 1, lastAiSync = 3L
        )
        val merged = mergeUserData(target, source)
        assertEquals("live", merged.uri)
        assertEquals("Live Title", merged.title)
        assertEquals(7, merged.playCount)
        assertEquals(350L, merged.totalListenMs)
        assertEquals(99L, merged.lastPlayed)
        assertEquals(3, merged.karaokeSingCount)
        assertEquals(5L, merged.lastAiSync)
    }

    @Test
    fun merge_favoriteOrLatestNonBlankAiAndLrcRule() {
        val target = track(
            uri = "live", isFavorite = false, aiLyrics = "old lyrics",
            aiSongMeaning = "old meaning", lrcOffsetMs = -300L
        )
        val source = track(
            uri = "old", isFavorite = true, aiLyrics = "  ",
            aiSongMeaning = "new meaning", lrcOffsetMs = 0L
        )
        val merged = mergeUserData(target, source)
        assertTrue(merged.isFavorite)
        // blank source AI text never wins; non-blank source does
        assertEquals("old lyrics", merged.aiLyrics)
        assertEquals("new meaning", merged.aiSongMeaning)
        // source lrcOffset 0 (unset) keeps target's
        assertEquals(-300L, merged.lrcOffsetMs)

        val sourceWithOffset = source.copy(lrcOffsetMs = 450L)
        assertEquals(450L, mergeUserData(target, sourceWithOffset).lrcOffsetMs)
    }

    // ── resolveScanMatch ────────────────────────────────────────────────────

    @Test
    fun scanMatch_uriBeatsPathAndFingerprint() {
        val byUri = track("u://1", path = "/a/one.mp3")
        val byPath = track("u://2", path = "/a/two.mp3")
        val scanned = track("u://1", path = "/a/two.mp3", fingerprint = "fp")
        assertSame(byUri, resolveScanMatch(scanned, ScanMatchIndexes(listOf(byPath, byUri)), setOf("u://1")))
    }

    @Test
    fun scanMatch_pathBeatsFingerprint() {
        val byPath = track("u://2", path = "/a/two.mp3")
        val deadByFingerprint = track(
            "u://3", path = "/a/three.mp3", fingerprint = "fp", deletedAtMs = 5L
        )
        val scanned = track("u://9", path = "/a/two.mp3", fingerprint = "fp")
        assertSame(
            byPath,
            resolveScanMatch(scanned, ScanMatchIndexes(listOf(deadByFingerprint, byPath)), setOf("u://9"))
        )
    }

    @Test
    fun scanMatch_sourceUrlTier() {
        val bySourceUrl = track("u://2", sourceUrl = "https://x/song")
        val scanned = track("u://9", sourceUrl = "https://x/song")
        assertSame(bySourceUrl, resolveScanMatch(scanned, ScanMatchIndexes(listOf(bySourceUrl)), setOf("u://9")))
    }

    @Test
    fun scanMatch_fingerprintSingletonDeadCandidateResurrects() {
        val tombstoned = track(
            "u://old", path = "/gone/song.mp3", fingerprint = "fp", deletedAtMs = 42L
        )
        val scanned = track("u://new", path = "/moved/song.mp3", fingerprint = "fp")
        assertSame(
            tombstoned,
            resolveScanMatch(scanned, ScanMatchIndexes(listOf(tombstoned)), setOf("u://new"))
        )
    }

    @Test
    fun scanMatch_fingerprintMissingFromScanCountsAsDead() {
        // Live row whose uri is absent from this scan (file moved/re-indexed):
        // dead for fingerprint purposes even though not tombstoned.
        val staleLive = track("u://old", path = "/a.mp3", fingerprint = "fp")
        val scanned = track("u://new", path = "/b.mp3", fingerprint = "fp")
        assertSame(
            staleLive,
            resolveScanMatch(scanned, ScanMatchIndexes(listOf(staleLive)), setOf("u://new"))
        )
    }

    @Test
    fun scanMatch_fingerprintMultipleLiveRowsNeverMerges() {
        val a = track("u://a", path = "/a.mp3", fingerprint = "fp")
        val b = track("u://b", path = "/b.mp3", fingerprint = "fp")
        val scanned = track("u://new", path = "/c.mp3", fingerprint = "fp")
        // Both rows are claimed by this scan (uris present) → alive → no merge.
        assertNull(
            resolveScanMatch(scanned, ScanMatchIndexes(listOf(a, b)), setOf("u://new", "u://a", "u://b"))
        )
    }

    @Test
    fun scanMatch_fingerprintMultipleDeadCandidatesAmbiguous() {
        val a = track("u://a", path = "/a.mp3", fingerprint = "fp", deletedAtMs = 1L)
        val b = track("u://b", path = "/b.mp3", fingerprint = "fp", deletedAtMs = 2L)
        val scanned = track("u://new", path = "/c.mp3", fingerprint = "fp")
        assertNull(resolveScanMatch(scanned, ScanMatchIndexes(listOf(a, b)), setOf("u://new")))
    }

    @Test
    fun scanMatch_fileMissingDeadUrisParameterCountsAsDead() {
        val a = track("u://a", path = "/a.mp3", fingerprint = "fp")
        val scanned = track("u://new", path = "/c.mp3", fingerprint = "fp")
        // uri present in scan set (so otherwise alive) but caller found its file gone.
        assertSame(
            a,
            resolveScanMatch(scanned, ScanMatchIndexes(listOf(a)), setOf("u://new", "u://a"), setOf("u://a"))
        )
    }

    // ── prune gate ──────────────────────────────────────────────────────────

    @Test
    fun pruneGate_emptyScanAndThreshold() {
        assertTrue(shouldSkipPrune(scannedCount = 0, libraryCount = 50, candidateCount = 1))
        assertTrue(!shouldSkipPrune(scannedCount = 0, libraryCount = 50, candidateCount = 0))
        // threshold = max(10, 50/5) = 10; exactly at threshold still prunes
        assertTrue(!shouldSkipPrune(scannedCount = 10, libraryCount = 50, candidateCount = 10))
        assertTrue(shouldSkipPrune(scannedCount = 10, libraryCount = 50, candidateCount = 11))
        // small libraries: threshold floors at 10
        assertTrue(!shouldSkipPrune(scannedCount = 2, libraryCount = 5, candidateCount = 3))
        assertTrue(shouldSkipPrune(scannedCount = 2, libraryCount = 5, candidateCount = 11))
    }

    // ── backup remap ────────────────────────────────────────────────────────

    @Test
    fun backupRemap_exactUriMerges() {
        val live = track("u://same", playCount = 1)
        val incoming = track("u://same", playCount = 9, sourceUrl = "https://x/other")
        val plans = remapRestoredMusic(listOf(incoming), listOf(live), nowMs = 100L) { false }
        assertEquals(1, plans.size)
        val plan = plans.single() as RestoredMusicPlan.Merge
        assertSame(live, plan.live)
    }

    @Test
    fun backupRemap_sourceUrlThenFingerprintThenBasenameDuration() {
        val liveByUrl = track("u://url", sourceUrl = "https://x/song", path = "/l/a.mp3")
        val byUrl = track("u://elsewhere", sourceUrl = "https://x/song", path = "/other/b.mp3")
        val plan = remapRestoredMusic(listOf(byUrl), listOf(liveByUrl), 100L) { false }.single()
        assertEquals("u://url", (plan as RestoredMusicPlan.Merge).live.uri)

        val liveByFp = track(
            "u://fp", title = "T", artist = "A", album = "B", duration = 10L,
            sizeBytes = 20L, path = "/l/c.mp3", fingerprint = "t|a|b|10|20"
        )
        val byFp = track(
            "u://elsewhere2", title = "t", artist = "a", album = "b", duration = 10L,
            sizeBytes = 20L, path = "/other/d.mp3"
        )
        val fpPlan = remapRestoredMusic(listOf(byFp), listOf(liveByFp), 100L) { false }.single()
        assertEquals("u://fp", (fpPlan as RestoredMusicPlan.Merge).live.uri)

        // fingerprint differs (size differs) but basename+duration match
        val liveByBase = track(
            "u://base", path = "/music/song.mp3", duration = 42L, sizeBytes = 999L,
            fingerprint = "different"
        )
        val byBase = track("u://elsewhere3", path = "/other/song.mp3", duration = 42L, sizeBytes = 1L)
        val basePlan = remapRestoredMusic(listOf(byBase), listOf(liveByBase), 100L) { false }.single()
        assertEquals("u://base", (basePlan as RestoredMusicPlan.Merge).live.uri)
    }

    @Test
    fun backupRemap_unmatchedInsertsTombstonedWhenFileAbsent() {
        val incoming = track("u://gone", path = "/nope.mp3", playCount = 5, lastPlayed = 77L)
        val plan = remapRestoredMusic(listOf(incoming), emptyList(), nowMs = 500L) { false }.single()
        val insert = plan as RestoredMusicPlan.Insert
        assertEquals(500L, insert.row.deletedAtMs)
        assertEquals(5, insert.row.playCount)
        assertEquals(77L, insert.row.lastPlayed)
        assertTrue(insert.row.fingerprint.isNotBlank())
    }

    @Test
    fun backupRemap_unmatchedInsertsLiveWhenFilePresent() {
        val incoming = track("u://here", path = "/here.mp3")
        val plan = remapRestoredMusic(listOf(incoming), emptyList(), nowMs = 500L) { true }.single()
        val insert = plan as RestoredMusicPlan.Insert
        assertEquals(0L, insert.row.deletedAtMs)
        assertEquals(500L, insert.row.lastSeenMs)
    }

    @Test
    fun backupRemap_ambiguousFingerprintDoesNotMerge() {
        val a = track("u://a", path = "/x/a.mp3", fingerprint = "fp-equal")
        val b = track("u://b", path = "/x/b.mp3", fingerprint = "fp-equal")
        val incoming = track("u://new", path = "/y/c.mp3", fingerprint = "fp-equal")
        val plan = remapRestoredMusic(listOf(incoming), listOf(a, b), 100L) { false }.single()
        assertTrue(plan is RestoredMusicPlan.Insert)
    }

    @Test
    fun playlistRemap_remapsKeepsLiveDropsMissingAndDedupes() {
        val remapped = remapPlaylistUris(
            trackUris = listOf("old://1", "live://2", "gone://3", "old://1"),
            uriRemap = mapOf("old://1" to "new://1"),
            liveUris = setOf("new://1", "live://2")
        )
        assertEquals(listOf("new://1", "live://2"), remapped)
    }

    // ── completion fixes: wrong-track position / idempotent merge ──────────

    @Test
    fun restoredPosition_wrongTrackResetsSameTrackClamps() {
        // Start track is a different song than the saved current → reset.
        assertEquals(
            0L,
            restoredStartPositionMs(90_000L, "u://saved", "u://other", 180_000L, "u://saved")
        )
        // Same track by saved uri → clamped to duration as before.
        assertEquals(
            180_000L,
            restoredStartPositionMs(999_000L, "u://saved", "u://saved", 180_000L, null)
        )
        // Same track via its triple-resolved (re-indexed) uri → position kept.
        assertEquals(
            90_000L,
            restoredStartPositionMs(90_000L, "u://old", "u://new", 180_000L, "u://new")
        )
        // Unknown duration → at-least-zero clamp; negative input → 0.
        assertEquals(5_000L, restoredStartPositionMs(5_000L, "u://a", "u://a", 0L, null))
        assertEquals(0L, restoredStartPositionMs(-5L, "u://a", null, 100L, null))
    }

    @Test
    fun mergeExactUri_takesMaxCountsKeepsOtherMergeRules() {
        val target = track(
            uri = "u://same", playCount = 9, totalListenMs = 500L,
            lastPlayed = 10L, karaokeSingCount = 2
        )
        val source = track(
            uri = "u://same", playCount = 9, totalListenMs = 500L,
            lastPlayed = 99L, karaokeSingCount = 3, isFavorite = true
        )
        val merged = mergeExactUriUserData(target, source)
        // Idempotent: restoring the same backup twice must not double counts.
        assertEquals(9, merged.playCount)
        assertEquals(500L, merged.totalListenMs)
        // Other mergeUserData rules unchanged.
        assertEquals(5, merged.karaokeSingCount)
        assertEquals(99L, merged.lastPlayed)
        assertTrue(merged.isFavorite)

        // The remap marks only the exact-uri tier for the max rule.
        val live = track("u://same", playCount = 1)
        val incoming = track("u://same", playCount = 9)
        val exactPlan = remapRestoredMusic(listOf(incoming), listOf(live), 100L) { false }.single()
            as RestoredMusicPlan.Merge
        assertTrue(exactPlan.exactUri)

        val liveByFp = track(
            "u://fp", title = "T", artist = "A", album = "B", duration = 10L,
            sizeBytes = 20L, path = "/l/c.mp3", fingerprint = "t|a|b|10|20"
        )
        val byFp = track(
            "u://elsewhere", title = "t", artist = "a", album = "b", duration = 10L,
            sizeBytes = 20L, path = "/other/d.mp3"
        )
        val fpPlan = remapRestoredMusic(listOf(byFp), listOf(liveByFp), 100L) { false }.single()
            as RestoredMusicPlan.Merge
        assertTrue(!fpPlan.exactUri)
    }

    // ── completion fixes: online predicate / bidirectional fingerprint ─────

    @Test
    fun restoredTrackOnline_sourceUrlOrHttpUri() {
        assertTrue(isRestoredTrackOnline(track("https://x/song.mp3")))
        assertTrue(isRestoredTrackOnline(track("http://x/song.mp3")))
        assertTrue(isRestoredTrackOnline(track("u://1", sourceUrl = "https://x/y")))
        assertTrue(!isRestoredTrackOnline(track("content://media/1")))
        assertTrue(!isRestoredTrackOnline(track("u://1", sourceUrl = "  ")))
        assertTrue(!isRestoredTrackOnline(track("u://1", path = "/music/a.mp3")))
    }

    @Test
    fun backupRemap_fingerprintTierIsBidirectional() {
        // Live row carries a stored fingerprint that only the INCOMING row's
        // recomputed spelling produces (incoming stored spelling differs,
        // live recomputed spelling differs) — matches only bidirectionally.
        val live = track(
            "u://live", title = "Different", artist = "A", album = "B", duration = 99L,
            sizeBytes = 20L, path = "/l/live.mp3", fingerprint = "t|a|b|10|20"
        )
        val incoming = track(
            "u://inc", title = "T", artist = "A", album = "B", duration = 10L,
            sizeBytes = 20L, path = "/other/inc.mp3", fingerprint = "sql-other-spelling"
        )
        val plan = remapRestoredMusic(listOf(incoming), listOf(live), 100L) { false }.single()
        assertEquals("u://live", (plan as RestoredMusicPlan.Merge).live.uri)
    }

    @Test
    fun playlistAlreadyExists_matchesNameSystemFlagAndUriSet() {
        val existing = listOf(
            Playlist(id = 7, name = "Favs", isSystemPlaylist = true, trackUris = listOf("u://2", "u://1"))
        )
        // Uri-set equality is order-free.
        assertTrue(restoredPlaylistAlreadyExists("Favs", true, listOf("u://1", "u://2"), existing))
        assertTrue(!restoredPlaylistAlreadyExists("Favs", false, listOf("u://1", "u://2"), existing))
        assertTrue(!restoredPlaylistAlreadyExists("Other", true, listOf("u://1", "u://2"), existing))
        assertTrue(!restoredPlaylistAlreadyExists("Favs", true, listOf("u://1"), existing))
    }
}
