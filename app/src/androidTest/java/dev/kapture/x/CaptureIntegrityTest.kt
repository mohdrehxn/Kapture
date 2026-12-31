package dev.kapture.x

import android.content.ContentUris
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media as Video
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileDescriptor
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/**
 * Opt-in post-capture verification. Run on a short clip containing deliberate on-screen motion.
 * Use -e verifyCapture true, optionally -e expectAudio true|false or -e expectSignal true.
 * The test only reads the newest published MP4 owned by this app and reports aggregate metrics.
 */
@RunWith(AndroidJUnit4::class)
class CaptureIntegrityTest {
    private val args = InstrumentationRegistry.getArguments()

    @Test fun verifyLatestRecording() {
        assumeTrue(args.getString("verifyCapture") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val collection = Video.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = context.contentResolver.query(
            collection, arrayOf(Video._ID, Video.SIZE),
            "${Video.OWNER_PACKAGE_NAME} = ? AND ${Video.IS_PENDING} = 0 AND ${Video.MIME_TYPE} = ?",
            arrayOf(context.packageName, "video/mp4"),
            "${Video.DATE_ADDED} DESC, ${Video._ID} DESC",
        )?.use { rows ->
            check(rows.moveToFirst()) { "No published recording found" }
            val bytes = rows.getLong(1)
            report("MP4 bytes=$bytes")
            assertTrue(bytes > 0)
            ContentUris.withAppendedId(collection, rows.getLong(0))
        } ?: error("Could not query recordings")
        checkNotNull(context.contentResolver.openFileDescriptor(uri, "r")).use { file ->
            val reader = MediaExtractor()
            try {
                reader.setDataSource(file.fileDescriptor)
                val tracks = List(reader.trackCount) { Track(it, reader.getTrackFormat(it)) }
                val video = tracks.single { it.mime == MediaFormat.MIMETYPE_VIDEO_AVC }
                val audio = tracks.filter { it.mime == MediaFormat.MIMETYPE_AUDIO_AAC }
                assertEquals(1 + audio.size, tracks.size)
                args.getString("expectAudio")?.let { assertEquals(it.toBooleanStrict(), audio.isNotEmpty()) }
                if (args.getString("expectSignal") == "true") assertTrue(audio.isNotEmpty())
                tracks.forEach { reader.selectTrack(it.index) }
                while (reader.sampleTrackIndex >= 0) {
                    tracks[reader.sampleTrackIndex].visit(reader)
                    if (!reader.advance()) break
                }
                tracks.forEach { it.checkTimeline() }
                checkMotion(file.fileDescriptor, video)
                audio.forEach { track ->
                    val firstSkew = track.first - video.first
                    val lastSkew = track.last - video.last
                    report("audioMinusVideoUs first=$firstSkew last=$lastSkew")
                    checkAudio(file.fileDescriptor, track)
                    // The screen producer can deliver static frames 250 ms apart. Allow one
                    // such interval plus codec startup and one additional AAC packet at the tail.
                    assertTrue("A/V start skew exceeds 150 ms", abs(firstSkew) <= 150_000L)
                    assertTrue("A/V tail skew exceeds 500 ms", abs(lastSkew) <= 500_000L)
                }
            } finally {
                reader.release()
            }
        }
    }

    private class Track(val index: Int, val format: MediaFormat) {
        val mime = format.getString(MediaFormat.KEY_MIME)
        var first = -1L
        var last = -1L
        private var count = 0L
        private var keyFrames = 0
        private var maxGap = 0L
        private var bytes = 0L

        fun visit(reader: MediaExtractor) {
            val pts = reader.sampleTime
            assertTrue("Non-increasing $mime samples ($last to $pts)", pts > last)
            assertTrue("Empty $mime sample", reader.sampleSize > 0)
            val sync = reader.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
            if (count == 0L) {
                first = pts
                if (mime == MediaFormat.MIMETYPE_VIDEO_AVC) assertTrue("Missing initial keyframe", sync)
            } else {
                maxGap = max(maxGap, pts - last)
            }
            last = pts
            if (sync) keyFrames++
            bytes += reader.sampleSize
            count++
        }

        fun checkTimeline() {
            assertTrue("Too few $mime samples", count >= 2 && last > first)
            val length = format.getLong(MediaFormat.KEY_DURATION, -1L)
            val detail = if (mime == MediaFormat.MIMETYPE_VIDEO_AVC) {
                val frameRate = (count - 1) * 1_000_000.0 / (last - first)
                val width = format.getInteger(MediaFormat.KEY_WIDTH)
                val height = format.getInteger(MediaFormat.KEY_HEIGHT)
                "size=${width}x$height keyframes=$keyFrames meanSampleFps=$frameRate"
            } else {
                "rate=${format.getInteger(MediaFormat.KEY_SAMPLE_RATE)} channels=${format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)}"
            }
            report("$mime $detail samples=$count bytes=$bytes firstUs=$first lastUs=$last durationUs=$length maxGapUs=$maxGap")
            assertTrue("Missing track duration", length > 0)
        }
    }

    /** Decode at distributed times, including non-keyframes, and compare scaled RGB pixels in RAM. */
    private fun checkMotion(fd: FileDescriptor, track: Track) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(fd)
            var initial: IntArray? = null
            var largestChange = 0
            var highContrast = false
            val checks = 9
            for (i in 0 until checks) {
                val pts = track.first + (track.last - track.first) * i / (checks - 1)
                val frame = checkNotNull(
                    retriever.getScaledFrameAtTime(pts, MediaMetadataRetriever.OPTION_CLOSEST, 144, 144),
                ) { "No decoded picture at $pts us" }
                try {
                    val pixels = IntArray(frame.width * frame.height)
                    frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                    val reference = initial ?: pixels.also { initial = it }
                    assertEquals(reference.size, pixels.size)
                    val changed = pixels.indices.count { different(reference[it], pixels[it]) }
                    largestChange = max(largestChange, changed * 10_000 / pixels.size)
                    if (pixels.count { different(it, pixels[0]) } > pixels.size / 100) highContrast = true
                } finally {
                    frame.recycle()
                }
            }
            report("decodedPictures=$checks maxChangedPercent=${largestChange / 100.0} spatialDetail=$highContrast")
            assertTrue("Decoded video contains only solid colors", highContrast)
            assertTrue("No substantial motion relative to first frame", largestChange >= 50)
        } finally {
            retriever.release()
        }
    }

    private fun different(x: Int, y: Int): Boolean =
        abs((x and 255) - (y and 255)) > 20 ||
            abs((x shr 8 and 255) - (y shr 8 and 255)) > 20 ||
            abs((x shr 16 and 255) - (y shr 16 and 255)) > 20

    private fun checkAudio(fd: FileDescriptor, track: Track) {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(fd)
            reader.selectTrack(track.index)
            val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                codec.configure(track.format, null, null, 0)
                codec.start()
                var sentEnd = false
                var samples = 0L
                var peak = 0
                val info = MediaCodec.BufferInfo()
                var deadline = System.nanoTime() + 5_000_000_000L
                while (true) {
                    check(System.nanoTime() < deadline) { "AAC decoder stalled" }
                    if (!sentEnd) {
                        val input = codec.dequeueInputBuffer(5_000L)
                        if (input >= 0) {
                            val size = reader.readSampleData(checkNotNull(codec.getInputBuffer(input)), 0)
                            if (size < 0) {
                                codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sentEnd = true
                            } else {
                                codec.queueInputBuffer(input, 0, size, reader.sampleTime, 0)
                                reader.advance()
                            }
                        }
                    }
                    val output = codec.dequeueOutputBuffer(info, 1_000L)
                    if (output >= 0) {
                        deadline = System.nanoTime() + 5_000_000_000L
                        try {
                            if (info.size > 0) {
                                val pcm = checkNotNull(codec.getOutputBuffer(output))
                                    .order(ByteOrder.nativeOrder()).asShortBuffer()
                                samples += pcm.remaining()
                                while (pcm.hasRemaining()) peak = max(peak, abs(pcm.get().toInt()))
                            }
                        } finally {
                            codec.releaseOutputBuffer(output, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
                report("decodedPcmSamples=$samples peakPcm16=$peak")
                assertTrue(samples > 0)
                if (args.getString("expectSignal") == "true") assertTrue("No audio signal", peak > 0)
            } finally {
                codec.release()
            }
        } finally {
            reader.release()
        }
    }

    private companion object {
        fun report(text: String) {
            Log.i("KaptureIntegrity", text)
        }
    }
}
