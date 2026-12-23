package com.frerox.toolz.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class MusicVisualizerManagerTest {

    @Test
    fun stereoDownmixAndFft_detectsPeakEnergyWithoutNaN() {
        val manager = MusicVisualizerManager()
        val sr = 44100
        manager.updateFormat(sampleRate = sr, channelCount = 2)

        // Generate 4096 stereo frames of a 440Hz sine wave (identical L/R).
        val frames = 4096
        val buf = ByteBuffer.allocate(frames * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 16000.0).toInt().toShort()
            buf.putShort(s) // L
            buf.putShort(s) // R
        }
        buf.flip()
        manager.onPcm16Data(buf, channels = 2)

        val bands = FloatArray(MusicVisualizerManager.BAND_COUNT)
        val ok = manager.computeSpectrum(bands, sampleRate = sr, sensitivity = 1.0f)
        assertTrue(ok)
        assertTrue(bands.all { it.isFinite() && it in 0f..1f })
        assertTrue(bands.maxOrNull()!! > 0.35f)
        assertTrue(manager.getLastRmsEnergy() > 0.1f)
    }

    @Test
    fun returnsFalseBeforeFirstWindowFills() {
        val manager = MusicVisualizerManager()
        val bands = FloatArray(MusicVisualizerManager.BAND_COUNT)
        assertEquals(false, manager.computeSpectrum(bands))
    }
}
