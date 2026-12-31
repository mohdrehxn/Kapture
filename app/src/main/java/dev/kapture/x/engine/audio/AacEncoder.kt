package dev.kapture.x.engine.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Synchronous AAC-LC codec. Only the audio worker touches input/output buffers. */
internal class AacEncoder(
    private val clock: SampleClock,
    private val channels: Int,
    kbps: Int,
    private val onFormat: (MediaFormat) -> Unit,
    private val onSample: (ByteBuffer, MediaCodec.BufferInfo) -> Unit,
) : Closeable {
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var lastPtsUs = -1L
    private var eos = false

    init {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, clock.rate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, kbps * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * channels * 2)
        }
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
            ?: error("Unsupported AAC format. Try 48 kHz at 128 kbps or no audio.")
        codec = MediaCodec.createByCodecName(name)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
        } catch (failure: Throwable) {
            codec.release()
            throw failure
        }
    }

    fun encode(pcm: ShortArray, frames: Int, firstFrame: Long) {
        var sent = 0
        while (sent < frames) {
            val index = awaitInput()
            val buffer = checkNotNull(codec.getInputBuffer(index))
            buffer.clear()
            val count = minOf(frames - sent, buffer.remaining() / (channels * 2))
            check(count > 0) { "AAC encoder has no room for a PCM frame." }
            buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(pcm, sent * channels, count * channels)
            codec.queueInputBuffer(index, 0, count * channels * 2, clock.timeAt(firstFrame + sent), 0)
            sent += count
        }
        drain(0)
    }

    private fun awaitInput(): Int {
        val limit = System.nanoTime() + 1_000_000_000L
        do {
            val index = codec.dequeueInputBuffer(5_000L)
            if (index >= 0) return index
            drain(0)
        } while (System.nanoTime() < limit)
        error("The AAC encoder stalled. Try a lower recording quality.")
    }

    fun finish(frameCount: Long) {
        codec.queueInputBuffer(awaitInput(), 0, 0, clock.timeAt(frameCount), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        val limit = System.nanoTime() + 1_000_000_000L
        while (!eos && System.nanoTime() < limit) drain(10_000L)
        check(eos) { "The AAC encoder did not finish. Try another audio setting." }
    }

    private fun drain(timeoutUs: Long) {
        while (!eos) {
            val index = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormat(codec.outputFormat)
                index >= 0 -> try {
                    eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        // Some encoders expose a negative priming timestamp. MP4 requires a
                        // nonnegative, increasing presentation timeline for each track.
                        info.presentationTimeUs = maxOf(info.presentationTimeUs, lastPtsUs + 1)
                        lastPtsUs = info.presentationTimeUs
                        onSample(checkNotNull(codec.getOutputBuffer(index)), info)
                    }
                } finally {
                    codec.releaseOutputBuffer(index, false)
                }
            }
        }
    }

    override fun close() {
        try {
            codec.stop()
        } finally {
            codec.release()
        }
    }
}
