package dev.kapture.x.library

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.kapture.x.engine.Mp4Writer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the AVC -> MP4 -> MediaStore -> decoder path without requesting projection consent. */
@RunWith(AndroidJUnit4::class)
class Mp4StorageIntegrationTest {
    @Test fun realEncodedFramesSurvivePublicationAndRename() = runBlocking(Dispatchers.IO) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = RecordingStore(context)
        val output = library.create("AvcStorageTest", "Test")
        var published = false
        try {
            encodeFrames(output)
            val uri = output.publish()
            published = true
            val clip = withTimeout(10_000) {
                library.recordings.first { clips -> clips.any { it.uri == uri.toString() } }
                    .first { it.uri == uri.toString() }
            }
            assertTrue(library.tracks(clip).first().startsWith("H.264"))
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, uri)
                val frame = checkNotNull(reader.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC))
                assertEquals(320, frame.width)
                assertEquals(240, frame.height)
                frame.recycle()
            } finally {
                reader.release()
            }
            val renamed = "Test-${uri.lastPathSegment}"
            library.rename(clip, renamed)
            val refreshed = library.recordings.first().first { it.uri == clip.uri }
            assertEquals(renamed, refreshed.title)
            library.delete(refreshed)
            published = false
            assertFalse(library.recordings.first().any { it.uri == clip.uri })
        } finally {
            output.discard()
            if (published) context.contentResolver.delete(output.uri, null, null)
        }
    }

    private fun encodeFrames(file: PendingRecording) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 320, 240).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val writer = Mp4Writer(file.descriptor.fileDescriptor, false)
            try {
                val info = MediaCodec.BufferInfo()
                val frame = ByteArray(320 * 240 * 3 / 2) { 128.toByte() }
                val deadline = System.nanoTime() + 10_000_000_000L
                var sent = 0
                while (System.nanoTime() < deadline) {
                    if (sent <= 12) {
                        val index = codec.dequeueInputBuffer(5_000)
                        if (index >= 0) {
                            frame.fill((40 + sent * 10).toByte(), 0, 320 * 240)
                            checkNotNull(codec.getInputBuffer(index)).put(frame)
                            val eos = sent == 12
                            codec.queueInputBuffer(
                                index, 0, if (eos) 0 else frame.size, sent * 33_333L,
                                if (eos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                            )
                            sent++
                        }
                    }
                    val index = codec.dequeueOutputBuffer(info, 5_000)
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) writer.format(true, codec.outputFormat)
                    if (index >= 0) {
                        if (info.size > 0) writer.sample(true, checkNotNull(codec.getOutputBuffer(index)), info)
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
                assertEquals(12L, writer.frames)
            } finally {
                assertTrue(writer.finish())
            }
        } finally {
            codec.release()
        }
    }
}
