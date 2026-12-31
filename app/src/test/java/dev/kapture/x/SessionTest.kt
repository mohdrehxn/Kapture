package dev.kapture.x

import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    private val option = VideoOption(720, 30, 720, 1280, true, 1, 10, 4)
    private val request = CaptureRequest(RecordingSettings(), option)

    @Test fun startIsExclusiveAndRevocationReleasesTheReservation() {
        val session = Session()
        assertFalse(session.move(Phase.PAUSED))
        assertTrue(session.reserve(request))
        assertFalse(session.reserve(request))
        assertFalse(session.move(Phase.RECORDING))
        for (next in listOf(Phase.PREPARING, Phase.COUNTDOWN, Phase.RECORDING, Phase.PAUSED,
            Phase.RESUMING, Phase.RECORDING, Phase.STOPPING, Phase.FINALIZING)) {
            assertTrue(session.move(next))
            assertFalse(session.move(next))
            assertFalse(session.reserve(request))
        }
        session.end("Revoked", true)
        assertNull(session.request)
        assertEquals(Phase.ERROR, session.phase)
        assertTrue(session.reserve(request))
    }

    @Test fun permissionDenialDoesNotStartTheEncoder() {
        val session = Session()
        session.reserve(request)
        session.end("Declined")
        assertFalse(session.phase.busy)
        assertFalse(session.move(Phase.PREPARING))
        assertNull(session.request)
    }

    @Test fun activeTimeOmitsRepeatedPausesWithoutRoundingEachSegment() {
        var nanos = 0L
        val clock = RecordingClock { nanos }
        repeat(1000) {
            clock.resume()
            nanos += 11_123_456
            clock.resume()
            clock.pause()
            nanos += 90_000_000
            clock.pause()
        }
        assertEquals(11_123_456L, clock.elapsedUs())
    }

    @Test fun dimensionsAreAlignedWithoutUpscaling() {
        assertEquals(720 to 1600, outputSize(1080, 2400, 720, 16, 16))
        assertEquals(1920 to 1080, outputSize(1920, 1080, 0, 2, 2))
        assertEquals(720 to 1280, outputSize(720, 1280, 1080, 8, 8))
    }

    @Test fun fallbackPreservesAutoAndBoundsExplicitBitrate() {
        val options = listOf(option, option.copy(height = 480, fps = 60))
        val result = RecordingSettings(fps = 60, mbps = 50).supportedBy(options)
        assertEquals(720, result.height)
        assertEquals(30, result.fps)
        assertEquals(10, result.mbps)
        assertEquals(0, RecordingSettings().supportedBy(options).mbps)
    }
}
