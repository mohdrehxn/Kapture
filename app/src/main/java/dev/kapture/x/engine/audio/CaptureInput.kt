package dev.kapture.x.engine.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import android.media.projection.MediaProjection
import java.io.Closeable

/** One input, serialized by AudioPipeline's input lock. A null projection selects the microphone. */
internal class CaptureInput(
    private val clock: SampleClock,
    private val elapsedUs: () -> Long,
    playbackProjection: MediaProjection?,
) : Closeable {
    private val channels = if (playbackProjection == null) 1 else 2
    private val name = if (playbackProjection == null) "Microphone" else "Internal audio"
    val window = PcmWindow(channels)
    private val position = InputClock(clock.rate)
    private val timestamp = AudioTimestamp()
    private var framesRead = 0L
    private var nextTimestampCheck = 0L
    private val buffer = ShortArray(4096 * channels)
    private var suppressor: NoiseSuppressor? = null
    private val record = createRecord(playbackProjection)
    private var running = false

    // The activity requests RECORD_AUDIO for every non-silent mode before starting the service.
    // Permission can still be revoked between consent and build. Let the session fail in that case.
    @SuppressLint("MissingPermission")
    private fun createRecord(projection: MediaProjection?): AudioRecord {
        val mask = if (projection == null) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(clock.rate, mask, encoding)
        check(minimum > 0) { "$name does not support this sample rate. Try the other rate or no audio." }
        val format = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(clock.rate)
            .setChannelMask(mask)
            .build()
        val builder = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minimum * 2, clock.rate / 10 * channels * 2))
        if (projection != null) {
            val capture = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            builder.setAudioPlaybackCaptureConfig(capture)
        } else {
            builder.setAudioSource(MediaRecorder.AudioSource.MIC)
        }
        val input = builder.build()
        if (input.state != AudioRecord.STATE_INITIALIZED ||
            input.channelCount != channels || input.sampleRate != clock.rate
        ) {
            input.release()
            error("$name format unavailable. Try another sample rate or choose no audio.")
        }
        return input
    }

    fun enableNoiseSuppression(): Boolean = runCatching {
        if (!NoiseSuppressor.isAvailable()) return false
        val effect = NoiseSuppressor.create(record.audioSessionId) ?: return false
        suppressor = effect
        effect.setEnabled(true) == AudioEffect.SUCCESS && effect.enabled
    }.getOrDefault(false)

    fun start() {
        if (running) return
        position.reset(clock.frameAt(elapsedUs()))
        framesRead = 0L
        nextTimestampCheck = 0L
        record.startRecording()
        check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
            "$name unavailable. Close other recording apps or choose no audio."
        }
        running = true
    }

    fun stop() {
        if (!running) return
        val stopFrame = clock.frameAt(elapsedUs())
        record.stop()
        running = false
        window.discardAfter(stopFrame)
    }

    fun poll() {
        if (!running) return
        val size = record.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
        check(size >= 0) { "$name disconnected. Check audio permissions and retry." }
        if (size == 0) return
        val frames = size / channels
        val now = clock.frameAt(elapsedUs())
        val hardwareFrame = if (framesRead >= nextTimestampCheck) {
            nextTimestampCheck = framesRead + clock.rate / 4
            if (record.getTimestamp(timestamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
                // AudioTimestamp describes the hardware head, which can be ahead of this read.
                // Convert its clock to the active session and subtract the unread frame backlog.
                val ageUs = (System.nanoTime() - timestamp.nanoTime) / 1000L
                now - clock.frameAt(ageUs) + framesRead - timestamp.framePosition
            } else null
        } else null
        val first = position.place(frames, now, hardwareFrame)
        window.put(first, buffer, frames)
        framesRead += frames
    }

    fun isSilenced(): Boolean = running && record.activeRecordingConfiguration?.isClientSilenced == true

    override fun close() {
        runCatching { stop() }
        runCatching { suppressor?.release() }
        record.release()
    }
}
