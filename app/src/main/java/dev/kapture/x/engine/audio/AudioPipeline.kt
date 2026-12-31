package dev.kapture.x.engine.audio

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Process
import dev.kapture.x.AudioMode
import dev.kapture.x.RecordingSettings
import java.io.Closeable
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * A single worker polls both sources without blocking, mixes and feeds AAC. The recording service
 * owns the active clock and freezes it before pause/close. The muxer consumes onSample synchronously.
 * No callbacks or codec operations run under the input lock.
 */
class AudioPipeline(
    private val projection: MediaProjection,
    private val settings: RecordingSettings,
    private val elapsedUs: () -> Long,
    private val onFormat: (MediaFormat) -> Unit,
    private val onSample: (ByteBuffer, MediaCodec.BufferInfo) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onWarning: (String) -> Unit,
    private val onError: (Throwable) -> Unit,
) : Closeable {
    private val clock = SampleClock(settings.sampleRate)
    private val mixer = PcmMixer(clock.rate, settings.channels, settings.internalGain, settings.micGain)
    private val blockFrames = clock.rate / 100
    private val output = ShortArray(blockFrames * settings.channels)
    private val inputLock = Any()
    private var playback: CaptureInput? = null
    private var mic: CaptureInput? = null
    private var worker: Thread? = null
    @Volatile private var stopping = false
    @Volatile private var paused = false
    @Volatile private var muted = false
    private var encoded = 0L
    private var lastLevelFrame = 0L
    private var lastPlaybackFrame = 0L
    private var lastMicFrame = 0L
    private var peak = 0f

    fun start() {
        if (settings.audio == AudioMode.NONE) return
        check(worker == null && !stopping)
        require(clock.rate == 44_100 || clock.rate == 48_000)
        require(settings.channels in 1..2 && settings.audioKbps in 64..320)
        val encoder = try {
            AacEncoder(clock, settings.channels, settings.audioKbps, onFormat, onSample)
        } catch (e: Exception) {
            throw IllegalStateException("AAC unavailable. Try 48 kHz at 128 kbps or no audio.", e)
        }
        try {
            if (settings.audio.internalAudio) playback = CaptureInput(clock, elapsedUs, projection)
            if (settings.audio.mic) {
                mic = CaptureInput(clock, elapsedUs, null)
                if (settings.noiseSuppression && mic?.enableNoiseSuppression() != true) {
                    onWarning("Noise suppression is unavailable. Recording the original microphone signal.")
                }
            }
            playback?.start()
            mic?.start()
            worker = Thread({ runWorker(encoder) }, "Kapture-AAC").also { it.start() }
        } catch (failure: Throwable) {
            release(encoder)
            throw IllegalStateException(
                "Could not start the selected audio. Check permissions and other recording apps or choose no audio.",
                failure,
            )
        }
    }

    fun pause() = synchronized(inputLock) {
        if (stopping || paused) return@synchronized
        paused = true
        mic?.stop()
        playback?.stop()
    }

    fun resume() = synchronized(inputLock) {
        if (stopping || !paused) return@synchronized
        playback?.start()
        if (!muted) mic?.start()
        paused = false
    }

    fun muteMic(muted: Boolean) = synchronized(inputLock) {
        if (stopping || mic == null || this.muted == muted) return@synchronized
        if (muted) mic?.stop() else if (!paused) mic?.start()
        this.muted = muted
    }

    private fun runWorker(encoder: AacEncoder) {
        var failure: Throwable? = null
        try {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            while (!stopping) {
                synchronized(inputLock) {
                    playback?.poll()
                    mic?.poll()
                }
                // Delay encoding, not presentation, by 80 ms to tolerate unequal source delivery.
                // A source that stalls beyond this window contributes silence without stalling video.
                val available = clock.frameAt(elapsedUs()) - if (paused) 0L else blockFrames * 8L
                while (!stopping && encoded + blockFrames <= available) encodeBlock(encoder, blockFrames)
                Thread.sleep(if (paused) 25L else 5L)
            }
            val end = clock.frameAt(elapsedUs())
            synchronized(inputLock) {
                playback?.poll()
                mic?.poll()
                playback?.stop()
                mic?.stop()
            }
            while (encoded < end) encodeBlock(encoder, minOf(end - encoded, blockFrames.toLong()).toInt())
            encoder.finish(encoded)
        } catch (e: Throwable) {
            failure = e
        } finally {
            stopping = true
            release(encoder)
        }
        failure?.let(onError)
    }

    private fun encodeBlock(encoder: AacEncoder, frames: Int) {
        val level = synchronized(inputLock) {
            mixer.mix(playback?.window, mic?.window, encoded, frames, output)
        }
        encoder.encode(output, frames, encoded)
        encoded += frames
        peak = max(peak, level)
        if (mixer.playbackActive) lastPlaybackFrame = encoded
        if (mixer.micActive || muted) lastMicFrame = encoded
        if (encoded - lastLevelFrame >= clock.rate / 10) {
            if (!paused && !stopping) onLevel(peak)
            peak = 0f
            lastLevelFrame = encoded
        }
        if (settings.audio.internalAudio && encoded - lastPlaybackFrame >= clock.rate * 5L) {
            onWarning("No internal audio detected. Playback may be quiet or the source app may block capture.")
            lastPlaybackFrame = Long.MAX_VALUE
        }
        if (settings.audio.mic && !muted && encoded - lastMicFrame >= clock.rate * 5L) {
            val silenced = synchronized(inputLock) { mic?.isSilenced() == true }
            onWarning(
                if (silenced) "Android silenced the microphone. Check for calls or other recording apps."
                else "No microphone signal detected. Check the system mic switch and input device.",
            )
            lastMicFrame = Long.MAX_VALUE
        }
    }

    private fun release(encoder: AacEncoder) {
        synchronized(inputLock) {
            runCatching { mic?.close() }
            runCatching { playback?.close() }
            mic = null
            playback = null
        }
        runCatching { encoder.close() }
    }

    override fun close() {
        stopping = true
        val thread = worker ?: return
        if (thread != Thread.currentThread()) thread.join()
    }
}
