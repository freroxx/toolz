/*
 * Copyright (C) 2026 Toolz Contributors
 */

package com.frerox.toolz.util

import com.frerox.toolz.util.haptics.HapticKind
import com.frerox.toolz.util.haptics.HapticMapping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticMappingTest {

    @Test
    fun `coerceIntensity clamps below min and above max`() {
        assertEquals(HapticMapping.MIN_INTENSITY, HapticMapping.coerceIntensity(0f), 0.0f)
        assertEquals(HapticMapping.MIN_INTENSITY, HapticMapping.coerceIntensity(-3f), 0.0f)
        assertEquals(HapticMapping.MAX_INTENSITY, HapticMapping.coerceIntensity(5f), 0.0f)
        assertEquals(HapticMapping.MAX_INTENSITY, HapticMapping.coerceIntensity(Float.POSITIVE_INFINITY), 0.0f)
        assertEquals(HapticMapping.MIN_INTENSITY, HapticMapping.coerceIntensity(Float.NEGATIVE_INFINITY), 0.0f)
    }

    @Test
    fun `coerceIntensity maps NaN to default and keeps normal values`() {
        assertEquals(HapticMapping.DEFAULT_INTENSITY, HapticMapping.coerceIntensity(Float.NaN), 0.0f)
        assertEquals(HapticMapping.DEFAULT_INTENSITY, HapticMapping.coerceIntensity(HapticMapping.DEFAULT_INTENSITY), 0.0f)
        assertEquals(0.7f, HapticMapping.coerceIntensity(0.7f), 0.001f)
        assertEquals(HapticMapping.MIN_INTENSITY, HapticMapping.coerceIntensity(0.1f), 0.0f)
        assertEquals(HapticMapping.MAX_INTENSITY, HapticMapping.coerceIntensity(1.0f), 0.0f)
    }

    @Test
    fun `amplitudeFor is monotonic in intensity`() {
        val intensities = listOf(0.1f, 0.3f, 0.5f, 0.7f, 1.0f)
        val amps = intensities.map { HapticMapping.amplitudeFor(it) }
        amps.zipWithNext().forEach { (lower, higher) ->
            assertTrue("expected $higher >= $lower", higher >= lower)
        }
        assertTrue(amps.last() > amps.first())
    }

    @Test
    fun `amplitudeFor stays within 1 to 255`() {
        val intensities = listOf(-1f, 0f, 0.1f, 0.5f, 1.0f, 5f, Float.NaN)
        val factors = listOf(0f, 0.5f, 1.0f, 1.15f, 3f)
        for (intensity in intensities) {
            for (factor in factors) {
                val amp = HapticMapping.amplitudeFor(intensity, factor)
                assertTrue("amp $amp out of range for $intensity/$factor", amp in 1..255)
            }
        }
    }

    @Test
    fun `amplitudeFor caps factor at full strength`() {
        assertEquals(255, HapticMapping.amplitudeFor(1.0f))
        assertEquals(255, HapticMapping.amplitudeFor(1.0f, 1.15f))
        assertTrue(HapticMapping.amplitudeFor(0.5f, 1.15f) > HapticMapping.amplitudeFor(0.5f))
        assertTrue(HapticMapping.amplitudeFor(0.5f, 1.15f) <= 255)
    }

    @Test
    fun `every spec starts off and keeps timings paired with amplitudes`() {
        for (kind in HapticKind.values()) {
            for (hasAmplitudeControl in listOf(true, false)) {
                for (intensity in listOf(0.1f, 0.5f, 1.0f)) {
                    val spec = HapticMapping.specFor(kind, intensity, hasAmplitudeControl)
                    assertEquals(kind, spec.kind)
                    assertEquals(spec.timings.size, spec.amplitudes.size)
                    assertEquals(0L, spec.timings.first())
                    assertEquals(0, spec.amplitudes.first())
                }
            }
        }
    }

    @Test
    fun `click amplitude spans weak to full`() {
        val full = HapticMapping.specFor(HapticKind.CLICK, 1.0f, hasAmplitudeControl = true)
        assertEquals(255, full.amplitudes[1])
        val weak = HapticMapping.specFor(HapticKind.CLICK, 0.1f, hasAmplitudeControl = true)
        assertTrue("weak amp ${weak.amplitudes[1]} should be <= 30", weak.amplitudes[1] <= 30)
    }

    @Test
    fun `tick is weaker than click at same intensity`() {
        for (intensity in listOf(0.1f, 0.5f, 1.0f)) {
            val click = HapticMapping.specFor(HapticKind.CLICK, intensity, hasAmplitudeControl = true)
            val tick = HapticMapping.specFor(HapticKind.TICK, intensity, hasAmplitudeControl = true)
            assertTrue("tick ${tick.amplitudes[1]} should be < click ${click.amplitudes[1]}", tick.amplitudes[1] < click.amplitudes[1])
        }
    }

    @Test
    fun `no amplitude control encodes intensity in click duration`() {
        val durations = listOf(0.1f, 0.5f, 1.0f).map { intensity ->
            HapticMapping.specFor(HapticKind.CLICK, intensity, hasAmplitudeControl = false).timings[1]
        }
        assertTrue(durations.zipWithNext().all { (lower, higher) -> higher > lower })
    }

    @Test
    fun `no amplitude control uses full amplitude on every on phase`() {
        for (kind in HapticKind.values()) {
            val spec = HapticMapping.specFor(kind, 0.5f, hasAmplitudeControl = false)
            spec.amplitudes.filterIndexed { index, _ -> index % 2 == 1 }.forEach { amp ->
                assertEquals("kind $kind on-phase amp", 255, amp)
            }
        }
    }

    @Test
    fun `success and error keep their pattern shape`() {
        val success = HapticMapping.specFor(HapticKind.SUCCESS, 0.5f, hasAmplitudeControl = true)
        assertEquals(listOf(0L, 25L, 70L, 45L), success.timings)
        assertEquals(0, success.amplitudes[2])

        val error = HapticMapping.specFor(HapticKind.ERROR, 0.5f, hasAmplitudeControl = true)
        assertEquals(listOf(0L, 40L, 60L, 40L), error.timings)
        assertEquals(0, error.amplitudes[2])

        val successNoAmp = HapticMapping.specFor(HapticKind.SUCCESS, 0.5f, hasAmplitudeControl = false)
        assertEquals(4, successNoAmp.timings.size)
        assertEquals(60L, successNoAmp.timings[2])

        val errorNoAmp = HapticMapping.specFor(HapticKind.ERROR, 0.5f, hasAmplitudeControl = false)
        assertEquals(4, errorNoAmp.timings.size)
        assertEquals(55L, errorNoAmp.timings[2])
    }

    @Test
    fun `finish uses the long timer pattern in both modes`() {
        val expected = listOf(0L, 300L, 100L, 300L, 100L, 600L)
        for (hasAmplitudeControl in listOf(true, false)) {
            val spec = HapticMapping.specFor(HapticKind.FINISH, 0.5f, hasAmplitudeControl)
            assertEquals(expected, spec.timings)
        }
    }

    @Test
    fun `specFor is deterministic`() {
        for (kind in HapticKind.values()) {
            for (hasAmplitudeControl in listOf(true, false)) {
                val first = HapticMapping.specFor(kind, 0.42f, hasAmplitudeControl)
                val second = HapticMapping.specFor(kind, 0.42f, hasAmplitudeControl)
                assertEquals(first.timings, second.timings)
                assertEquals(first.amplitudes, second.amplitudes)
                assertEquals(first.kind, second.kind)
            }
        }
    }
}
