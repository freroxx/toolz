package com.frerox.toolz.developer

import com.frerox.toolz.data.developer.SpoofParams
import org.junit.Assert.assertEquals
import org.junit.Test

class SpoofParamsQaTest {

    @Test
    fun `full round trip keeps every field including album and lyrics`() {
        val params = SpoofParams(
            batteryLevel = 42,
            batteryTempC = 36.5f,
            batteryCharging = true,
            stepsToday = 12_345,
            networkPingMs = 87,
            networkDownMbps = 12.5f,
            networkSsid = "Test Wi-Fi",
            compassDeg = 12,
            soundDb = 65,
            lightLux = 900,
            speedKmh = 55,
            altitudeM = 430,
            storageFullPct = 73,
            deviceModel = "Fixture Phone",
            musicTrack = "Test Track",
            musicArtist = "Test Artist",
            musicAlbum = "Test Album",
            musicDurationSecs = 240,
            musicStartPositionSecs = 33,
            musicLyrics = "line one\nline two",
            timerSecs = 90,
            qrPayload = "https://example.test/fixture",
        )
        assertEquals(params, SpoofParams.parse(params.toJson()))
    }

    @Test
    fun `empty object parses to the documented defaults`() {
        assertEquals(SpoofParams(), SpoofParams.parse("{}"))
    }

    @Test
    fun `non-object json falls back to defaults`() {
        assertEquals(SpoofParams(), SpoofParams.parse("[]"))
        assertEquals(SpoofParams(), SpoofParams.parse("123"))
        assertEquals(SpoofParams(), SpoofParams.parse("""{"batteryLevel":""""))
    }

    @Test
    fun `parse clamps the remaining numeric bounds`() {
        val parsed = SpoofParams.parse(
            """
            {
              "batteryTempC": -999,
              "networkDownMbps": -5,
              "compassDeg": 360,
              "musicDurationSecs": 10,
              "musicStartPositionSecs": 999,
              "timerSecs": 99999,
              "soundDb": -1,
              "storageFullPct": -1
            }
            """.trimIndent(),
        )

        assertEquals(SpoofParams.BATTERY_TEMP_MIN, parsed.batteryTempC)
        assertEquals(SpoofParams.DOWNLOAD_MBPS_MIN, parsed.networkDownMbps)
        assertEquals(SpoofParams.COMPASS_MAX, parsed.compassDeg)
        assertEquals(SpoofParams.MUSIC_DURATION_MIN, parsed.musicDurationSecs)
        assertEquals(SpoofParams.MUSIC_START_MAX, parsed.musicStartPositionSecs)
        assertEquals(SpoofParams.TIMER_MAX, parsed.timerSecs)
        assertEquals(SpoofParams.SOUND_MIN, parsed.soundDb)
        assertEquals(SpoofParams.STORAGE_MIN, parsed.storageFullPct)
    }

    @Test
    fun `parse caps the remaining text fields`() {
        val parsed = SpoofParams.parse(
            """
            {
              "deviceModel": "${"d".repeat(100)}",
              "musicArtist": "${"a".repeat(200)}",
              "musicAlbum": "${"b".repeat(100)}",
              "musicLyrics": "${"l".repeat(3000)}"
            }
            """.trimIndent(),
        )

        assertEquals(64, parsed.deviceModel.length)
        assertEquals(128, parsed.musicArtist.length)
        assertEquals(64, parsed.musicAlbum.length)
        assertEquals(2048, parsed.musicLyrics.length)
    }

    @Test
    fun `partial json keeps present values and defaults the rest`() {
        val parsed = SpoofParams.parse("""{"batteryLevel":33,"networkSsid":"CafeNet"}""")
        assertEquals(33, parsed.batteryLevel)
        assertEquals("CafeNet", parsed.networkSsid)
        assertEquals(SpoofParams().stepsToday, parsed.stepsToday)
        assertEquals(SpoofParams().qrPayload, parsed.qrPayload)
    }
}
