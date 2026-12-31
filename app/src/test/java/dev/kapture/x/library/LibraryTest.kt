package dev.kapture.x.library

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    private val first = Recording("1", "Hike.mp4", "Movies", 10, 900, 21, 720, 1280, true)
    private val next = Recording("2", "AUDIT.mp4", "Movies", 20, 2100, 9, 720, 1280)
    private val clips = listOf(first, next)

    @Test fun namesStayInsideOneSegment() {
        assertEquals("_a_b", cleanSegment(" ../a\\b "))
        assertEquals("", cleanSegment(".."))
        assertEquals("旅行 🎥", cleanSegment("旅行 🎥"))
        assertEquals("x".repeat(63), cleanSegment("x".repeat(63) + "🎥"))
        val now = LocalDateTime.of(2026, 1, 2, 3, 4, 5)
        assertEquals("App_2026-01-02_03-04-05_000.mp4", outputName("..", "App", now))
    }

    @Test fun durationsDoNotRollOverAtMidnight() {
        assertEquals("00:00", durationLabel(-1))
        assertEquals("01:05", durationLabel(65_012))
        assertEquals("24:01:05", durationLabel(86_465_012))
    }

    @Test fun filtersComposeAndSortIndependently() {
        assertEquals(listOf(first), clips.filtered(" hiK ", true, LibraryOrder.NEWEST))
        assertTrue(clips.filtered("audit", true, LibraryOrder.NEWEST).isEmpty())
        assertEquals(clips, clips.filtered("", false, LibraryOrder.SIZE))
        assertEquals(clips.reversed(), clips.filtered("", false, LibraryOrder.NEWEST))
        assertEquals(clips.reversed(), clips.filtered("", false, LibraryOrder.NAME))
        assertEquals(clips.reversed(), clips.filtered("", false, LibraryOrder.DURATION))
    }
}
