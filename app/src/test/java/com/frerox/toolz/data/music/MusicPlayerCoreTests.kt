package com.frerox.toolz.data.music

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPlayerCoreTests {

    private fun track(
        uri: String,
        title: String,
        artist: String = "Test Artist",
        album: String = "Test Album",
        duration: Long = 200_000L,
        path: String? = "/storage/emulated/0/Music/$title.mp3",
        thumb: String? = "file:///thumbs/$uri.jpg",
        playCount: Int = 0,
        listenMs: Long = 0L,
        lastPlayed: Long = 0L,
        dateAdded: Long = 1_000_000L,
        favorite: Boolean = false
    ) = MusicTrack(
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        duration = duration,
        path = path,
        thumbnailUri = thumb,
        playCount = playCount,
        totalListenMs = listenMs,
        lastPlayed = lastPlayed,
        dateAdded = dateAdded,
        isFavorite = favorite,
        stableId = uri
    )

    @Test
    fun classifier_filtersWhatsAppAndVoiceNotes_butKeepsStudioRecordings() {
        val whatsapp = track(
            uri = "wa1",
            title = "PTT-20261223-WA0001",
            artist = "Unknown Artist",
            album = "WhatsApp Audio",
            duration = 14_000L,
            path = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/PTT-20261223-WA0001.opus",
            thumb = null
        )
        assertFalse(MusicTrackClassifier.classify(whatsapp).isRealSong)

        val studioMusic = track(
            uri = "sr1",
            title = "Midnight Riff",
            artist = "The Band",
            album = "Studio Recordings",
            duration = 215_000L,
            path = "/storage/emulated/0/Music/Studio Recordings/Midnight Riff.flac",
            thumb = "file:///thumbs/sr1.jpg"
        )
        assertTrue(MusicTrackClassifier.classify(studioMusic).isRealSong)

        val guitarFolder = track(
            uri = "g1",
            title = "Acoustic Etude",
            artist = "Solo Guitarist",
            album = "Guitar Sessions",
            duration = 180_000L,
            path = "/storage/emulated/0/Music/Guitar/Acoustic Etude.mp3",
            thumb = "file:///thumbs/g1.jpg"
        )
        assertTrue(MusicTrackClassifier.classify(guitarFolder).isRealSong)
    }

    @Test
    fun classifier_favoriteOverridesNonMusicFolder() {
        val favoredClip = track(
            uri = "fav1",
            title = "PTT-20260101-WA0009",
            path = "/storage/emulated/0/Recordings/PTT-20260101-WA0009.m4a",
            thumb = null,
            favorite = true
        )
        assertTrue(MusicTrackClassifier.classify(favoredClip).isRealSong)
    }

    @Test
    fun automaticSorter_putsRealSongsAboveOtherAudioAndIsDeterministicForSameSeed() {
        val now = 1_800_000_000_000L
        val nonSong = track(
            uri = "ns",
            title = "Voice Note",
            artist = "Unknown Artist",
            album = "Unknown Album",
            duration = 8_000L,
            path = "/storage/emulated/0/Notifications/ding.ogg",
            thumb = null,
            playCount = 1,
            lastPlayed = now - 10_000L
        )
        val songA = track(uri = "a", title = "Song A", playCount = 10, listenMs = 1_900_000L, lastPlayed = now - 86_400_000L, dateAdded = now - 100_000L)
        val songB = track(uri = "b", title = "Song B", playCount = 2, listenMs = 300_000L, lastPlayed = now - 172_800_000L, dateAdded = now - 50_000L)

        val run1 = AutomaticTrackSorter.sort(listOf(nonSong, songB, songA), nowMs = now, sessionSeed = 42L)
        val run2 = AutomaticTrackSorter.sort(listOf(nonSong, songB, songA), nowMs = now, sessionSeed = 42L)

        assertEquals(run1.map { it.uri }, run2.map { it.uri })
        assertEquals("ns", run1.last().uri)
    }

    @Test
    fun playbackConstants_enforces8SecondRestartThreshold() {
        assertEquals(8_000L, PlaybackConstants.PREVIOUS_RESTART_THRESHOLD_MS)
        assertEquals(
            PreviousTrackAction.RESTART_CURRENT,
            PlaybackConstants.resolvePreviousAction(8_001L, hasPrevious = true, repeatMode = Player.REPEAT_MODE_OFF, mediaItemCount = 3)
        )
        assertEquals(
            PreviousTrackAction.SKIP_PREVIOUS,
            PlaybackConstants.resolvePreviousAction(8_000L, hasPrevious = true, repeatMode = Player.REPEAT_MODE_OFF, mediaItemCount = 3)
        )
        assertEquals(
            PreviousTrackAction.WRAP_TO_LAST,
            PlaybackConstants.resolvePreviousAction(2_000L, hasPrevious = false, repeatMode = Player.REPEAT_MODE_ALL, mediaItemCount = 3)
        )
        assertEquals(
            PreviousTrackAction.RESTART_CURRENT,
            PlaybackConstants.resolvePreviousAction(2_000L, hasPrevious = false, repeatMode = Player.REPEAT_MODE_OFF, mediaItemCount = 3)
        )
    }
}
