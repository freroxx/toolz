/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.data.whisper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the publish-time audience partition: sealable friends get a leg,
 * unreachable friends (rotated key, no chainable cert) are skipped — never
 * sealed to an untrusted fresh key — and any skip downgrades the stored
 * audience label to CUSTOM so the label describes the published snapshot.
 */
class WhisperStoryAudiencePartitionTest {

    @Test
    fun allSealableKeepsAudienceAndKind() {
        val p = partitionStoryAudience(
            wanted = listOf("a", "b", "c"),
            sealable = setOf("a", "b", "c"),
            kind = WhisperStoryAudience.EVERYONE,
        )
        assertEquals(listOf("a", "b", "c"), p.publishTo)
        assertTrue(p.skipped.isEmpty())
        assertEquals(WhisperStoryAudience.EVERYONE, p.effectiveKind)
    }

    @Test
    fun mixedAudiencePublishesSubsetAndDowngradesLabel() {
        val p = partitionStoryAudience(
            wanted = listOf("a", "b", "c", "d"),
            sealable = setOf("a", "c"),
            kind = WhisperStoryAudience.CLOSE_FRIENDS,
        )
        assertEquals(listOf("a", "c"), p.publishTo)
        assertEquals(listOf("b", "d"), p.skipped)
        assertEquals(WhisperStoryAudience.CUSTOM, p.effectiveKind)
    }

    @Test
    fun noneSealablePublishesNothing() {
        val p = partitionStoryAudience(
            wanted = listOf("a", "b"),
            sealable = emptySet(),
            kind = WhisperStoryAudience.EVERYONE,
        )
        assertTrue(p.publishTo.isEmpty())
        assertEquals(listOf("a", "b"), p.skipped)
        assertEquals(WhisperStoryAudience.CUSTOM, p.effectiveKind)
    }

    @Test
    fun duplicatesCollapseBeforePartition() {
        val p = partitionStoryAudience(
            wanted = listOf("a", "a", "b", "b"),
            sealable = setOf("b"),
            kind = WhisperStoryAudience.CUSTOM,
        )
        assertEquals(listOf("b"), p.publishTo)
        assertEquals(listOf("a"), p.skipped)
        assertEquals(WhisperStoryAudience.CUSTOM, p.effectiveKind)
    }

    @Test
    fun emptyWantedStaysEmptyAndKeepsKind() {
        val p = partitionStoryAudience(
            wanted = emptyList(),
            sealable = emptySet(),
            kind = WhisperStoryAudience.EVERYONE,
        )
        assertTrue(p.publishTo.isEmpty())
        assertTrue(p.skipped.isEmpty())
        assertEquals(WhisperStoryAudience.EVERYONE, p.effectiveKind)
    }

    @Test
    fun unselectedSealableIdsDoNotLeakIntoPublishSet() {
        // The partition is over the WANTED list only: a sealable id the
        // caller did not select must never join the published snapshot.
        val p = partitionStoryAudience(
            wanted = listOf("a"),
            sealable = setOf("a", "outsider"),
            kind = WhisperStoryAudience.CUSTOM,
        )
        assertEquals(listOf("a"), p.publishTo)
        assertTrue(p.skipped.isEmpty())
    }
}
