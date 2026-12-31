package dev.kapture.x.engine.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class AacEncoderTest {
    @Test fun encodeMuxAndDecodeCalibrationSignal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("aac-roundtrip", ".m4a", context.cacheDir)
        try {
            encode(file)
            decode(file)
        } finally {
            file.delete()
        }
    }

    private fun encode(file: File) {
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var previous = -1L
        try {
            AacEncoder(
                SampleClock(48000), 2, 160,
                onFormat = {
                    track = muxer.addTrack(it)
                    muxer.start()
                },
                onSample = { buffer, info ->
                    assertTrue(info.presentationTimeUs > previous)
                    previous = info.presentationTimeUs
                    muxer.writeSampleData(track, buffer, info)
                },
            ).use { codec ->
                val block = ShortArray(480 * 2) { if (it % 96 < 48) 6000 else -6000 }
                repeat(100) { codec.encode(block, 480, it * 480L) }
                codec.finish(48000L)
            }
            muxer.stop()
            assertTrue(previous in 940_000L..1_100_000L)
        } finally {
            muxer.release()
        }
    }

    private fun decode(file: File) {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(file.path)
            assertEquals(1, reader.trackCount)
            val format = reader.getTrackFormat(0)
            assertEquals(MediaFormat.MIMETYPE_AUDIO_AAC, format.getString(MediaFormat.KEY_MIME))
            assertEquals(48000, format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
            assertEquals(2, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
            reader.selectTrack(0)
            val decoder = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                decoder.configure(format, null, null, 0)
                decoder.start()
                val info = MediaCodec.BufferInfo()
                var done = false
                var audible = false
                val deadline = System.nanoTime() + 5_000_000_000L
                while (!audible && System.nanoTime() < deadline) {
                    if (!done) {
                        val index = decoder.dequeueInputBuffer(5_000)
                        if (index >= 0) {
                            val size = reader.readSampleData(checkNotNull(decoder.getInputBuffer(index)), 0)
                            done = size < 0
                            if (done) {
                                decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            } else {
                                decoder.queueInputBuffer(index, 0, size, reader.sampleTime, 0)
                                reader.advance()
                            }
                        }
                    }
                    val index = decoder.dequeueOutputBuffer(info, 5_000)
                    if (index >= 0) {
                        val pcm = checkNotNull(decoder.getOutputBuffer(index))
                            .order(ByteOrder.nativeOrder()).asShortBuffer()
                        while (!audible && pcm.hasRemaining()) audible = abs(pcm.get().toInt()) > 1000
                        decoder.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
                assertTrue("Decoded AAC contained no calibration signal", audible)
            } finally {
                decoder.release()
            }
        } finally {
            reader.release()
        }
    }
}
