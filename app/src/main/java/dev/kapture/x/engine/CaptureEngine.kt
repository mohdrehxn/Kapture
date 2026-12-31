package dev.kapture.x.engine

import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Bundle
import android.os.SystemClock
import android.view.Surface
import dev.kapture.x.*
import dev.kapture.x.engine.audio.AudioPipeline
import dev.kapture.x.library.PendingRecording
import dev.kapture.x.library.RecordingStore

internal interface CaptureEngine {
    fun start()
    fun pause()
    fun resume()
    fun drain()
    fun mute(muted: Boolean)
    fun finish(discard: Boolean): Boolean
}

/** Called only on the service capture thread. AAC has its own worker and shares the writer. */
internal class AvcCapture(
    private val projection: MediaProjection,
    private val request: CaptureRequest,
    private val density: Int,
    private val store: RecordingStore,
    private val session: Session,
    private val audioError: () -> Unit
) : CaptureEngine {
    private val settings = request.settings
    private val video = request.video
    private var file: PendingRecording? = null
    private var writer: Mp4Writer? = null
    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private var display: VirtualDisplay? = null
    private var audio: AudioPipeline? = null
    private val info = MediaCodec.BufferInfo()
    private var started = false
    private var paused = false
    private var waitForSync = true
    private var offsetUs = 0L
    private var lastUs = -1L
    private val clock = RecordingClock()
    val elapsedMs get() = clock.elapsedUs() / 1000
    val bytes get() = writer?.bytes ?: 0L
    val frames get() = writer?.frames ?: 0L

    override fun start() {
        val output = store.create(settings.prefix).also { file = it }
        val mux = Mp4Writer(output.descriptor.fileDescriptor, settings.audio != AudioMode.NONE)
            .also { writer = it }
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, video.widthPx, video.heightPx)
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
            android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        format.setInteger(MediaFormat.KEY_BIT_RATE, (settings.mbps.takeIf { it > 0 } ?: video.autoMbps) * 1_000_000)
        format.setInteger(MediaFormat.KEY_FRAME_RATE, video.fps)
        format.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, video.fps.toFloat())
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        format.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        // Static screens may stop producing buffers. Refresh the last picture to preserve duration.
        format.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 250_000)
        val encoder = MediaCodec.createByCodecName(video.codecName).also { codec = it }
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface = encoder.createInputSurface()
        encoder.start()
        started = true
        clock.resume()
        display = checkNotNull(projection.createVirtualDisplay(
            "Screen recording", video.widthPx, video.heightPx, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null
        ))
        if (settings.audio != AudioMode.NONE) {
            audio = AudioPipeline(projection, settings, clock::elapsedUs,
                { mux.format(false, it) }, { buffer, sample -> mux.sample(false, buffer, sample) },
                { value -> session.update { it.copy(level = value) } }, session::message, { audioError() })
                .also { it.start() }
        }
    }

    override fun pause() {
        display?.surface = null
        clock.pause()
        paused = true
        audio?.pause()
        drain()
    }

    override fun resume() {
        drain()
        waitForSync = true
        codec?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        clock.resume()
        audio?.resume()
        paused = false
        display?.surface = surface
    }

    override fun mute(muted: Boolean) { audio?.muteMic(muted) }
    override fun drain() { drainVideo(false) }

    private fun drainVideo(final: Boolean) {
        val encoder = codec ?: return
        val mux = writer ?: return
        val deadline = SystemClock.elapsedRealtime() + if (final) 2500 else 15
        do {
            val index = encoder.dequeueOutputBuffer(info, if (final) 10_000 else 0)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> mux.format(true, encoder.outputFormat)
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!final) return
                index >= 0 -> {
                    try {
                        if (!paused && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            // A resumed segment must start with an independent picture. Rebase each
                            // segment to active time without counting the disconnected interval.
                            if (waitForSync && info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) {
                                offsetUs = info.presentationTimeUs - if (lastUs < 0) 0 else clock.elapsedUs()
                                waitForSync = false
                            }
                            if (!waitForSync) {
                                info.presentationTimeUs = (info.presentationTimeUs - offsetUs)
                                    .coerceAtMost(clock.elapsedUs()).coerceAtLeast(lastUs + 1)
                                lastUs = info.presentationTimeUs
                                mux.sample(true, checkNotNull(encoder.getOutputBuffer(index)), info)
                            }
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    } finally {
                        encoder.releaseOutputBuffer(index, false)
                    }
                }
            }
        } while (SystemClock.elapsedRealtime() < deadline)
    }

    override fun finish(discard: Boolean): Boolean {
        clock.pause()
        runCatching { display?.release() }
        display = null
        runCatching { audio?.close() }
        if (started && !discard) runCatching {
            codec?.signalEndOfInputStream()
            drainVideo(true)
        }
        if (started) runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { surface?.release() }
        started = false
        val valid = runCatching { writer?.finish() == true }.getOrDefault(false)
        val output = file ?: return false
        file = null
        if (!valid || discard) {
            output.discard()
            return false
        }
        return runCatching { output.publish() }.isSuccess
    }
}
