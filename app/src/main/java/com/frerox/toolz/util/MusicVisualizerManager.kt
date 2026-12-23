/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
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

package com.frerox.toolz.util

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time spectrum analyzer for Toolz's audio visualizer.
 *
 * Key upgrades:
 * - True multi-channel to mono downmix (fixes stereo interleaving aliasing).
 * - Supports PCM 16-bit LE/BE, 24-bit, 32-bit, and Float32.
 * - 2048-point radix-2 FFT (~21.5 Hz bin resolution at 44.1 kHz) with
 *   precomputed Hann window, bit-reversal, and twiddle tables.
 * - 32 log-spaced bands (40 Hz..16 kHz) using linear fractional-bin
 *   interpolation so low-frequency bars move independently instead of clumping.
 * - Estimated audio-output latency delay compensation (~120 ms) so visuals
 *   stay aligned with what the listener hears instead of running ahead.
 * - dBFS perceptual scale (-62..0 dB) with gentle high-frequency tilt and
 *   positive spectral-flux bass onset detection (40..150 Hz).
 * - Zero steady-state allocation when writing into caller-supplied buffers.
 */
@Singleton
class MusicVisualizerManager @Inject constructor() {

    companion object {
        const val FFT_SIZE = 2048
        const val BAND_COUNT = 32
        private const val RING_SIZE = 16384 // power of 2 (~371ms at 44.1kHz)
        private const val RING_MASK = RING_SIZE - 1
        private const val DEFAULT_DELAY_MS = 120.0
        private const val MIN_DB = -62f
        private const val MAX_DB = 0f
        private const val DB_RANGE = MAX_DB - MIN_DB
        private const val FREQ_MIN = 40.0
        private const val FREQ_MAX = 16_000.0
    }

    private val ringBuffer = FloatArray(RING_SIZE)
    private var writePos = 0
    private var totalSamplesWritten = 0L
    private val lock = Any()

    @Volatile var currentSampleRate: Int = 44100
    @Volatile var currentChannelCount: Int = 2
    @Volatile private var autoSensitivityEnabled: Boolean = true
    @Volatile private var latencyDelaySamples: Int = (44100 * DEFAULT_DELAY_MS / 1000.0).toInt()

    // Precomputed FFT tables
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
    }
    private val bitReversed = IntArray(FFT_SIZE).also { table ->
        val bits = Integer.numberOfTrailingZeros(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            var x = i
            var rev = 0
            repeat(bits) {
                rev = (rev shl 1) or (x and 1)
                x = x ushr 1
            }
            table[i] = rev
        }
    }
    private val twiddleCos = FloatArray(FFT_SIZE / 2) { k -> cos(-2.0 * PI * k / FFT_SIZE).toFloat() }
    private val twiddleSin = FloatArray(FFT_SIZE / 2) { k -> sin(-2.0 * PI * k / FFT_SIZE).toFloat() }

    // Scratch arrays reused on every analysis pass (synchronized via dspLock).
    private val dspLock = Any()
    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)
    private val magnitudes = FloatArray(FFT_SIZE / 2)
    private val prevBassMags = FloatArray(16)
    private val bandCenterFreqs = DoubleArray(BAND_COUNT) { i ->
        val t = i.toDouble() / (BAND_COUNT - 1).coerceAtLeast(1)
        FREQ_MIN * (FREQ_MAX / FREQ_MIN).pow(t)
    }
    private val bandFreqEdges = DoubleArray(BAND_COUNT + 1) { i ->
        val t = i.toDouble() / BAND_COUNT
        FREQ_MIN * (FREQ_MAX / FREQ_MIN).pow(t)
    }
    private val bandTilt = FloatArray(BAND_COUNT) { i ->
        // Gentle perceptual +3 dB/oct tilt so treble remains lively.
        val t = i.toFloat() / (BAND_COUNT - 1).coerceAtLeast(1)
        1.0f + t * 0.42f
    }

    // Adaptive gain state
    private var runningPeakDb = -18f
    private var noiseFloorDb = -58f
    private var lastAnalyzedSampleRate = -1
    private var bassBinStart = 2
    private var bassBinEnd = 8
    private var lastBassFlux = 0f
    private var lastRms = 0f

    fun setAutoSensitivity(enabled: Boolean) {
        autoSensitivityEnabled = enabled
    }

    fun updateFormat(sampleRate: Int, channelCount: Int) {
        val sr = sampleRate.takeIf { it > 0 } ?: 44100
        val ch = channelCount.coerceAtLeast(1)
        currentSampleRate = sr
        currentChannelCount = ch
        // Clamp delay so FFT window always fits comfortably inside the ring buffer.
        latencyDelaySamples = ((sr * DEFAULT_DELAY_MS / 1000.0).toInt())
            .coerceIn(0, RING_SIZE - FFT_SIZE - 1)
    }

    fun reset() {
        synchronized(lock) {
            ringBuffer.fill(0f)
            writePos = 0
            totalSamplesWritten = 0L
        }
        synchronized(dspLock) {
            prevBassMags.fill(0f)
            runningPeakDb = -18f
            noiseFloorDb = -58f
            lastBassFlux = 0f
            lastRms = 0f
        }
    }

    /** Writes normalized mono float samples (-1..1) into the ring buffer. */
    fun pushMonoSamples(samples: FloatArray, count: Int = samples.size) {
        if (count <= 0) return
        synchronized(lock) {
            for (i in 0 until count) {
                ringBuffer[writePos] = samples[i].coerceIn(-1f, 1f)
                writePos = (writePos + 1) and RING_MASK
            }
            totalSamplesWritten += count
        }
    }

    /** Downmixes interleaved PCM 16-bit LE samples into mono float frames. */
    fun onPcm16Data(buffer: ByteBuffer, channels: Int = currentChannelCount) {
        val ch = channels.coerceAtLeast(1)
        val totalShorts = buffer.remaining() / 2
        val frames = totalShorts / ch
        if (frames <= 0) return
        val invCh = 1f / (ch * 32768f)
        synchronized(lock) {
            repeat(frames) {
                var sum = 0f
                repeat(ch) { sum += buffer.short.toFloat() }
                ringBuffer[writePos] = (sum * invCh).coerceIn(-1f, 1f)
                writePos = (writePos + 1) and RING_MASK
            }
            totalSamplesWritten += frames
        }
    }

    /** Downmixes interleaved PCM 32-bit float samples into mono frames. */
    fun onPcmFloatData(buffer: ByteBuffer, channels: Int = currentChannelCount) {
        val ch = channels.coerceAtLeast(1)
        val totalFloats = buffer.remaining() / 4
        val frames = totalFloats / ch
        if (frames <= 0) return
        val invCh = 1f / ch
        synchronized(lock) {
            repeat(frames) {
                var sum = 0f
                repeat(ch) { sum += buffer.float }
                ringBuffer[writePos] = (sum * invCh).coerceIn(-1f, 1f)
                writePos = (writePos + 1) and RING_MASK
            }
            totalSamplesWritten += frames
        }
    }

    /** Downmixes interleaved PCM 24-bit (3 bytes LE) samples into mono frames. */
    fun onPcm24Data(buffer: ByteBuffer, channels: Int = currentChannelCount) {
        val ch = channels.coerceAtLeast(1)
        val totalSamples = buffer.remaining() / 3
        val frames = totalSamples / ch
        if (frames <= 0) return
        val invCh = 1f / (ch * 8_388_608f)
        synchronized(lock) {
            repeat(frames) {
                var sum = 0f
                repeat(ch) {
                    val b0 = buffer.get().toInt() and 0xFF
                    val b1 = buffer.get().toInt() and 0xFF
                    val b2 = buffer.get().toInt() // sign-extended MSB
                    val sample = (b2 shl 16) or (b1 shl 8) or b0
                    sum += sample.toFloat()
                }
                ringBuffer[writePos] = (sum * invCh).coerceIn(-1f, 1f)
                writePos = (writePos + 1) and RING_MASK
            }
            totalSamplesWritten += frames
        }
    }

    /** Downmixes interleaved PCM 32-bit integer samples into mono frames. */
    fun onPcm32Data(buffer: ByteBuffer, channels: Int = currentChannelCount) {
        val ch = channels.coerceAtLeast(1)
        val totalInts = buffer.remaining() / 4
        val frames = totalInts / ch
        if (frames <= 0) return
        val invCh = 1f / (ch * 2_147_483_648f)
        synchronized(lock) {
            repeat(frames) {
                var sum = 0f
                repeat(ch) { sum += buffer.int.toFloat() }
                ringBuffer[writePos] = (sum * invCh).coerceIn(-1f, 1f)
                writePos = (writePos + 1) and RING_MASK
            }
            totalSamplesWritten += frames
        }
    }

    /**
     * Zero-allocation spectrum extraction into [outBands] (length [BAND_COUNT]).
     * Returns true when fresh audio data was analyzed, false if waiting for fill.
     */
    fun computeSpectrum(
        outBands: FloatArray,
        sampleRate: Int = currentSampleRate,
        sensitivity: Float = 1.0f
    ): Boolean {
        val sr = sampleRate.takeIf { it > 0 } ?: 44100
        synchronized(dspLock) {
            var sumSq = 0f
            synchronized(lock) {
                if (totalSamplesWritten < FFT_SIZE) return false
                val maxDelay = (totalSamplesWritten - FFT_SIZE).coerceIn(0L, (RING_SIZE - FFT_SIZE).toLong()).toInt()
                val delay = latencyDelaySamples.coerceAtMost(maxDelay)
                var readPos = (writePos - delay - FFT_SIZE) and RING_MASK
                for (i in 0 until FFT_SIZE) {
                    val s = ringBuffer[readPos]
                    sumSq += s * s
                    val dst = bitReversed[i]
                    real[dst] = s * hannWindow[i]
                    imag[dst] = 0f
                    readPos = (readPos + 1) and RING_MASK
                }
            }

            lastRms = sqrt(sumSq / FFT_SIZE).coerceIn(0f, 1f)
            fftInPlaceBitReversed(real, imag)

            val half = FFT_SIZE / 2
            val invNorm = 2f / FFT_SIZE
            for (k in 0 until half) {
                magnitudes[k] = sqrt(real[k] * real[k] + imag[k] * imag[k]) * invNorm
            }

            if (sr != lastAnalyzedSampleRate) {
                lastAnalyzedSampleRate = sr
                val binWidth = sr.toDouble() / FFT_SIZE
                bassBinStart = (40.0 / binWidth).toInt().coerceIn(1, half - 2)
                bassBinEnd = (150.0 / binWidth).toInt().coerceIn(bassBinStart + 1, half - 1)
            }

            // Positive spectral flux in 40..150 Hz for kick/bass onset energy.
            var flux = 0f
            val bassCount = (bassBinEnd - bassBinStart).coerceAtMost(prevBassMags.size)
            for (i in 0 until bassCount) {
                val mag = magnitudes[bassBinStart + i]
                val diff = mag - prevBassMags[i]
                if (diff > 0f) flux += diff
                prevBassMags[i] = mag
            }
            lastBassFlux = (flux * 4.5f * sensitivity.coerceIn(0.2f, 2.0f)).coerceIn(0f, 1f)

            val binWidth = sr.toDouble() / FFT_SIZE
            val count = minOf(outBands.size, BAND_COUNT)
            var frameMaxDb = MIN_DB
            var frameMinDb = MAX_DB

            for (i in 0 until count) {
                val fStart = bandFreqEdges[i]
                val fEnd = bandFreqEdges[i + 1]
                val startBinF = (fStart / binWidth).coerceIn(1.0, (half - 2).toDouble())
                val endBinF = (fEnd / binWidth).coerceIn(startBinF + 0.01, (half - 1).toDouble())

                // Linear fractional-bin interpolation for narrow low-end bands so
                // adjacent bass bars don't jump identically on a single shared bin.
                val mag = if (endBinF - startBinF < 1.25) {
                    val centerBin = (bandCenterFreqs[i] / binWidth).coerceIn(1.0, (half - 2).toDouble())
                    val idx = centerBin.toInt()
                    val frac = (centerBin - idx).toFloat()
                    magnitudes[idx] * (1f - frac) + magnitudes[idx + 1] * frac
                } else {
                    val b0 = startBinF.toInt()
                    val b1 = endBinF.toInt().coerceIn(b0 + 1, half)
                    var peak = 0f
                    for (j in b0 until b1) {
                        if (magnitudes[j] > peak) peak = magnitudes[j]
                    }
                    peak
                }

                val db = (20f * log10(mag.coerceAtLeast(1e-5f))).coerceIn(MIN_DB, MAX_DB)
                if (db > frameMaxDb) frameMaxDb = db
                if (db < frameMinDb) frameMinDb = db
                outBands[i] = db
            }

            if (autoSensitivityEnabled) {
                // Smoothly track dynamic range with fast attack / slow release.
                noiseFloorDb = if (frameMinDb < noiseFloorDb) {
                    noiseFloorDb * 0.85f + frameMinDb * 0.15f
                } else {
                    noiseFloorDb * 0.992f + frameMinDb * 0.008f
                }.coerceIn(MIN_DB, -24f)

                val targetPeak = frameMaxDb.coerceAtLeast(noiseFloorDb + 16f)
                runningPeakDb = if (targetPeak > runningPeakDb) {
                    runningPeakDb * 0.78f + targetPeak * 0.22f
                } else {
                    runningPeakDb * 0.975f + targetPeak * 0.025f
                }.coerceIn(-40f, 0f)
            }

            val refFloor = if (autoSensitivityEnabled) noiseFloorDb else MIN_DB
            val refSpan = if (autoSensitivityEnabled) {
                (runningPeakDb - refFloor).coerceAtLeast(14f)
            } else {
                DB_RANGE
            }
            val sensGain = if (autoSensitivityEnabled) 1.0f else sensitivity.coerceIn(0.2f, 2.0f)

            for (i in 0 until count) {
                val norm = ((outBands[i] - refFloor) / refSpan) * bandTilt[i] * sensGain
                outBands[i] = norm.coerceIn(0f, 1f)
            }
            return true
        }
    }

    fun getLastBassEnergy(): Float = lastBassFlux
    fun getLastRmsEnergy(): Float = lastRms

    /** Legacy helper returning a snapshot on a 0..100 scale if needed by older callers. */
    fun getSpectrum(sampleRate: Int = currentSampleRate): FloatArray? {
        val out = FloatArray(BAND_COUNT)
        return if (computeSpectrum(out, sampleRate)) {
            for (i in out.indices) out[i] *= 100f
            out
        } else null
    }

    private fun fftInPlaceBitReversed(re: FloatArray, im: FloatArray) {
        val n = re.size
        var size = 2
        while (size <= n) {
            val half = size ushr 1
            val step = n / size
            var i = 0
            while (i < n) {
                var tableIdx = 0
                for (k in 0 until half) {
                    val wr = twiddleCos[tableIdx]
                    val wi = twiddleSin[tableIdx]
                    val evenIdx = i + k
                    val oddIdx = evenIdx + half
                    val tr = wr * re[oddIdx] - wi * im[oddIdx]
                    val ti = wr * im[oddIdx] + wi * re[oddIdx]
                    re[oddIdx] = re[evenIdx] - tr
                    im[oddIdx] = im[evenIdx] - ti
                    re[evenIdx] += tr
                    im[evenIdx] += ti
                    tableIdx += step
                }
                i += size
            }
            size = size shl 1
        }
    }
}

@androidx.media3.common.util.UnstableApi
class VisualizerAudioProcessor(private val manager: MusicVisualizerManager) : BaseAudioProcessor() {

    private var inputEncoding: Int = C.ENCODING_PCM_16BIT
    private var channelCount: Int = 2

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        inputEncoding = inputAudioFormat.encoding
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        manager.updateFormat(inputAudioFormat.sampleRate, channelCount)
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_16BIT_BIG_ENDIAN,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        try {
            val duplicate = inputBuffer.asReadOnlyBuffer().order(
                if (inputEncoding == C.ENCODING_PCM_16BIT_BIG_ENDIAN) ByteOrder.BIG_ENDIAN
                else ByteOrder.nativeOrder()
            )
            when (inputEncoding) {
                C.ENCODING_PCM_FLOAT -> manager.onPcmFloatData(duplicate, channelCount)
                C.ENCODING_PCM_24BIT -> manager.onPcm24Data(duplicate, channelCount)
                C.ENCODING_PCM_32BIT -> manager.onPcm32Data(duplicate, channelCount)
                else -> manager.onPcm16Data(duplicate, channelCount)
            }
        } catch (_: Exception) {
            // Visualizer failures must never disrupt audio playback.
        }

        val output = replaceOutputBuffer(remaining)
        if (output !== inputBuffer) {
            output.put(inputBuffer)
        } else {
            inputBuffer.position(inputBuffer.limit())
        }
        output.flip()
    }
}
