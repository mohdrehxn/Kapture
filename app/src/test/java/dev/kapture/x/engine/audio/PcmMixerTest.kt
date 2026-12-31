package dev.kapture.x.engine.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PcmMixerTest {
    @Test fun dualAudioAppliesIndependentGainsAndCentersTheMicrophone() {
        val playback = PcmWindow(2).apply { put(0, shortArrayOf(800, -600, -250, -400), 2) }
        val mic = PcmWindow(1).apply { put(0, shortArrayOf(100, 200), 2) }
        val output = ShortArray(4)
        val mixer = PcmMixer(48000, 2, 0.5f, 2f)
        assertEquals(600f / 32767f, mixer.mix(playback, mic, 0, 2, output), 0.00001f)
        assertArrayEquals(shortArrayOf(600, -100, 275, 200), output)
        assertTrue(mixer.micActive && mixer.playbackActive)
    }

    @Test fun downmixUsesBothChannelsAndSumsInWidePrecision() {
        val playback = PcmWindow(2).apply { put(0, shortArrayOf(30000, 24000, -1234, 1234), 2) }
        val output = ShortArray(2)
        val mixer = PcmMixer(44100, 1, 1f, 1f)
        mixer.mix(playback, null, 0, 2, output)
        assertArrayEquals(shortArrayOf(27000, 0), output)
        assertFalse(mixer.micActive)
    }

    @Test fun fullScaleInputsCannotWrapOrInvertPolarity() {
        val playback = PcmWindow(2).apply { put(0, shortArrayOf(32767, 0, -32768, 0), 2) }
        val mic = PcmWindow(1).apply { put(0, shortArrayOf(32767, -32768), 2) }
        val output = ShortArray(4)
        val peak = PcmMixer(48000, 2, 2f, 2f).mix(playback, mic, 0, 2, output)
        assertEquals(1f, peak, 0.0001f)
        assertTrue(output[0].toInt() in 32765..32767)
        assertTrue(output[1].toInt() in 16382..16384)
        assertTrue(output[2].toInt() in -32767..-32765)
        assertTrue(output[3].toInt() in -16384..-16382)
    }

    @Test fun missingFramesAreSilentAndDoNotDelayTheOtherSource() {
        val mic = PcmWindow(1).apply { put(3, shortArrayOf(500, 600), 2) }
        val playback = PcmWindow(2).apply { put(1, shortArrayOf(400, 400, 250, 250), 2) }
        val output = ShortArray(6)
        val mixer = PcmMixer(48000, 1, 1f, 1f)
        mixer.mix(playback, mic, 0, 6, output)
        assertArrayEquals(shortArrayOf(0, 400, 250, 500, 600, 0), output)
        assertEquals(0f, mixer.mix(playback, mic, 16384, 6, output), 0f)
        assertArrayEquals(ShortArray(6), output)
        assertFalse(mixer.micActive || mixer.playbackActive)
    }

    @Test fun pauseAndMuteDropFutureSamplesEvenAcrossWraparound() {
        val mic = PcmWindow(1)
        val first = Int.MAX_VALUE.toLong()
        mic.put(first, shortArrayOf(200, 300, 400), 3)
        assertEquals(300, mic.sample(first + 1, 0))
        mic.discardAfter(first + 1)
        assertEquals(200, mic.sample(first, 0))
        assertEquals(0, mic.sample(first + 1, 0))
        assertEquals(0, mic.sample(first + 2, 0))
    }

    @Test fun longSessionTimestampsDoNotAccumulateRoundingError() {
        for (rate in listOf(44100, 48000)) {
            val clock = SampleClock(rate)
            val fourDays = 4L * 24 * 60 * 60 * 1_000_000
            assertEquals(fourDays, clock.timeAt(clock.frameAt(fourDays)))
            val frame = clock.frameAt(fourDays) + 1024
            assertTrue(abs(clock.frameAt(clock.timeAt(frame)) - frame) <= 1)
        }
    }

    @Test fun inputClockToleratesJitterRejectsStaleStampsAndResetsAtResume() {
        val clock = InputClock(48000)
        assertEquals(0L, clock.place(480, 480, null))
        assertEquals(480L, clock.place(480, 995, null))
        assertEquals(960L, clock.place(480, 1450, 90_000L))
        assertEquals(9000L, clock.place(480, 9600, 9000L))
        clock.reset(10_000L)
        assertEquals(10_000L, clock.place(480, 10_200L, null))
    }
}
