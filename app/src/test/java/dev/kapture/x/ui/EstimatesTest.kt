package dev.kapture.x.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class EstimatesTest {
    @Test
    fun timerHandlesNegativeTicksAndLongSessions() {
        assertEquals("00:00:00", timer(-12))
        assertEquals("01:05:09", timer(3_909_999L))
        assertEquals("100:00:00", timer(360_000_000L))
    }

    @Test
    fun estimateIncludesAudioAndPreservesLargeFileSizes() {
        assertEquals(612_000_000L, estimateBytes(8_160, 10))
        assertEquals(67_932_000_000L, estimateBytes(50_320, 180))
        assertEquals("3h 0m", remainingTime(67_932_000_000L, 50_320))
        assertEquals("<1 min", remainingTime(0, 8000))
    }

    @Test
    fun storageEstimatesDoNotRoundUp() {
        assertEquals("59 min", remainingTime(3_599_999_999L, 8000))
        assertEquals("1h 0m", remainingTime(3_600_000_000L, 8000))
    }
}
