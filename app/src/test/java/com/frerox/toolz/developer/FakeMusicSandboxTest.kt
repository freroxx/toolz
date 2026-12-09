/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.developer

import com.frerox.toolz.data.developer.FakeMusicSandbox
import com.frerox.toolz.data.developer.SpoofParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeMusicSandboxTest {

    private val lrcLine = Regex("\\[\\d{2}:\\d{2}\\.\\d{2}] .*")

    @Test
    fun `head track uses params and synced lyrics`() {
        val params = SpoofParams(
            musicTrack = "Params Song",
            musicArtist = "Params Artist",
            musicAlbum = "Params Album",
            musicDurationSecs = 120,
            musicLyrics = "first line\nsecond line\nthird line",
        )
        val head = FakeMusicSandbox.library(params).first()

        assertEquals("fixture://0", head.uri)
        assertEquals("Params Song", head.title)
        assertEquals("Params Artist", head.artist)
        assertEquals("Params Album", head.album)
        assertEquals(120_000L, head.duration)

        val lines = head.aiLyrics.orEmpty().lines()
        assertEquals(3, lines.size)
        assertTrue(lines.all { lrcLine.matches(it) })
        assertTrue(lines.first().startsWith("[00:04."))
    }

    @Test
    fun `user supplied LRC is kept verbatim`() {
        val raw = "[00:01.00] already synced\n[00:05.00] second"
        val head = FakeMusicSandbox.library(
            SpoofParams(musicLyrics = raw, musicDurationSecs = 60)
        ).first()

        assertEquals(raw, head.aiLyrics)
    }

    @Test
    fun `pool lyrics are synced and inside duration`() {
        val tracks = FakeMusicSandbox.library(SpoofParams())
        val lrcStamp = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2})]")
        tracks.drop(1).forEach { track ->
            val lines = track.aiLyrics.orEmpty().lines()
            assertTrue(lines.isNotEmpty())
            lines.forEach { line ->
                val m = lrcStamp.find(line)!!
                val ms = m.groupValues[1].toLong() * 60_000 +
                    m.groupValues[2].toLong() * 1_000 +
                    m.groupValues[3].toLong() * 10
                assertTrue("$line exceeds ${track.title}", ms < track.duration)
            }
        }
    }

    @Test
    fun `catalog fixtures carry fixture source urls`() {
        val params = SpoofParams(musicTrack = "Catalog Head")
        val library = FakeMusicSandbox.library(params)
        val catalog = FakeMusicSandbox.catalog(params)

        assertEquals(library.size, catalog.size)
        assertEquals("Catalog Head", catalog.first().title)
        catalog.zip(library).forEach { (cat, track) ->
            assertEquals(track.uri, cat.sourceUrl)
            assertEquals(track.uri.removePrefix("fixture://"), cat.id)
            assertEquals(track.duration, cat.duration)
        }
    }

    @Test
    fun `synced lyrics clamp to short tracks`() {
        val many = (1..40).map { "line $it" }
        val out = FakeMusicSandbox.syncedLyrics(many, 30_000L).lines()
        assertEquals(40, out.size)
        assertTrue(out.last().startsWith("[00:29."))
    }
}
