package dev.kapture.x.engine.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Compute time from the cumulative sample count. Rounding each block would drift at 44.1 kHz. */
internal class SampleClock(val rate: Int) {
    fun frameAt(us: Long): Long = us * rate / 1_000_000L
    fun timeAt(frame: Long): Long = frame * 1_000_000L / rate
}

/**
 * One bounded buffer per capture source. Each slot is tagged with an absolute active-time frame
 * number, so an interrupted or late source adds silence, never stale samples from an earlier lap.
 * Android delivers PCM at the negotiated client sample rate, independently of the input device.
 */
internal class PcmWindow(private val channels: Int) {
    private val tags = LongArray(CAPACITY) { Long.MIN_VALUE }
    private val samples = ShortArray(CAPACITY * channels)

    fun put(firstFrame: Long, data: ShortArray, frames: Int) {
        for (i in 0 until frames) {
            val frame = firstFrame + i
            val slot = frame.toInt() and (CAPACITY - 1)
            tags[slot] = frame
            samples[slot * channels] = data[i * channels]
            if (channels == 2) samples[slot * 2 + 1] = data[i * 2 + 1]
        }
    }

    fun sample(frame: Long, channel: Int): Int {
        val slot = frame.toInt() and (CAPACITY - 1)
        return if (tags[slot] == frame) samples[slot * channels + channel].toInt() else 0
    }

    fun discardAfter(firstExcludedFrame: Long) {
        for (i in tags.indices) if (tags[i] >= firstExcludedFrame) tags[i] = Long.MIN_VALUE
    }

    private companion object {
        const val CAPACITY = 16_384 // 341 ms at 48 kHz. Power of two for wraparound.
    }
}

/** Keep blocks contiguous across normal polling jitter. Re-anchor after underruns or clock skew. */
internal class InputClock(private val rate: Int) {
    private var epoch = 0L
    private var nextFrame: Long? = null

    fun reset(startFrame: Long) {
        epoch = startFrame
        nextFrame = null
    }

    fun place(frames: Int, nowFrame: Long, hardwareFrame: Long?): Long {
        val fallback = nowFrame - frames
        // Some virtual and Bluetooth inputs return stale timestamps while changing routes.
        val measured = hardwareFrame?.takeIf { it in (fallback - rate / 10)..(fallback + rate / 50) }
        val expected = nextFrame
        val first = when {
            expected == null -> measured ?: fallback
            measured != null && abs(measured - expected) > rate / 100 -> measured
            expected < fallback - rate / 10 || expected > fallback + rate / 50 -> fallback
            else -> expected
        }.coerceAtLeast(epoch)
        nextFrame = first + frames
        return first
    }
}

/** Stereo playback + centered mono microphone. The same peak limiter gain preserves stereo balance. */
internal class PcmMixer(
    private val rate: Int,
    private val channels: Int,
    private val internalGain: Float,
    private val micGain: Float,
) {
    private var limiter = 1f
    private val release = 1f / (rate * 0.05f)
    var playbackActive = false
        private set
    var micActive = false
        private set

    fun mix(
        playback: PcmWindow?,
        microphone: PcmWindow?,
        firstFrame: Long,
        count: Int,
        output: ShortArray,
    ): Float {
        var peak = 0f
        playbackActive = false
        micActive = false
        for (i in 0 until count) {
            val frame = firstFrame + i
            val left = playback?.sample(frame, 0) ?: 0
            val right = playback?.sample(frame, 1) ?: 0
            val mic = microphone?.sample(frame, 0) ?: 0
            if (left != 0 || right != 0) playbackActive = true
            if (mic != 0) micActive = true

            val center = mic * micGain
            val l = (if (channels == 1) (left + right) * 0.5f else left.toFloat()) * internalGain + center
            val r = if (channels == 2) right * internalGain + center else l
            val amplitude = max(abs(l), abs(r))
            // Instant attack, gradual recovery toward unity. Work in Float to avoid PCM16 overflow.
            val ceiling = if (amplitude > 32767f) 32767f / amplitude else 1f
            limiter = min(ceiling, limiter + (1f - limiter) * release)
            peak = max(peak, amplitude * limiter)
            output[i * channels] = (l * limiter).toInt().toShort()
            if (channels == 2) output[i * 2 + 1] = (r * limiter).toInt().toShort()
        }
        return (peak / 32767f).coerceAtMost(1f)
    }
}
