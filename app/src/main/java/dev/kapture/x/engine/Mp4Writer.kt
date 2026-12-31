package dev.kapture.x.engine

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.FileDescriptor
import java.nio.ByteBuffer

/** Serializes codec callbacks. Only copy samples while waiting for the other track's format. */
internal class Mp4Writer(file: FileDescriptor, private val audio: Boolean) {
    private val muxer = MediaMuxer(file, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private var videoId = -1
    private var audioId = -1
    private var started = false
    private var closed = false
    private var queued = 0
    private data class Block(val track: Int, val data: ByteBuffer, val info: MediaCodec.BufferInfo)
    private val pending = ArrayDeque<Block>()
    @Volatile var bytes = 0L
        private set
    var frames = 0L
        private set

    @Synchronized fun format(video: Boolean, format: MediaFormat) {
        check(!closed && !started)
        if (video) videoId = muxer.addTrack(format) else audioId = muxer.addTrack(format)
        if (videoId == -1 || (audio && audioId == -1)) return
        muxer.start()
        started = true
        while (pending.isNotEmpty()) {
            val block = pending.removeFirst()
            write(block.track, block.data, block.info)
        }
    }

    @Synchronized fun sample(video: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (closed || info.size == 0 || info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) return
        val track = if (video) videoId else audioId
        check(track >= 0)
        if (started) return write(track, data, info)
        check(queued + info.size <= 8 * 1024 * 1024) { "Encoder format timeout" }
        val copy = ByteBuffer.allocateDirect(info.size)
        copy.put(data.duplicate().apply { position(info.offset); limit(info.offset + info.size) })
        copy.flip()
        pending += Block(track, copy, MediaCodec.BufferInfo().apply {
            set(0, info.size, info.presentationTimeUs, info.flags)
        })
        queued += info.size
    }

    private fun write(track: Int, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        muxer.writeSampleData(track, data, info)
        if (track == videoId) frames++
        bytes += info.size
    }

    @Synchronized fun finish(): Boolean {
        if (closed) return false
        closed = true
        try {
            if (!started || frames == 0L) return false
            muxer.stop()
            return true
        } finally {
            pending.clear()
            muxer.release()
        }
    }
}
