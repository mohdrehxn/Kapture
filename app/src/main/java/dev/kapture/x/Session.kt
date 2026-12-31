package dev.kapture.x

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

enum class AudioMode(val internalAudio: Boolean, val mic: Boolean) {
    NONE(false, false), INTERNAL(true, false), MIC(false, true), DUAL(true, true)
}

data class RecordingSettings(
    val profile: String = "General",
    val height: Int = 1080,
    val fps: Int = 30,
    val mbps: Int = 0,
    val audio: AudioMode = AudioMode.INTERNAL,
    val micGain: Float = 1f,
    val internalGain: Float = 1f,
    val sampleRate: Int = 48000,
    val channels: Int = 2,
    val audioKbps: Int = 160,
    val noiseSuppression: Boolean = false,
    val countdown: Int = 3,
    val prefix: String = "Kapture",
    val theme: String = "Dark"
) {
    companion object {
        fun preset(name: String) = when (name) {
            "Gaming" -> RecordingSettings(name, fps = 60, mbps = 16, audio = AudioMode.DUAL)
            "Creator" -> RecordingSettings(name, audio = AudioMode.DUAL, noiseSuppression = true)
            "Developer" -> RecordingSettings(name, height = 720, audio = AudioMode.NONE, countdown = 0)
            else -> RecordingSettings()
        }
    }
}

data class VideoOption(
    val height: Int, val fps: Int, val widthPx: Int, val heightPx: Int,
    val hardware: Boolean, val minMbps: Int, val maxMbps: Int, val autoMbps: Int,
    val codecName: String = ""
)

enum class Phase {
    IDLE, REQUESTING_PERMISSION, PREPARING, COUNTDOWN, RECORDING, PAUSED, RESUMING,
    STOPPING, FINALIZING, COMPLETED, ERROR;

    val busy get() = this != IDLE && this != COMPLETED && this != ERROR
}

enum class Command { START, PAUSE, RESUME, STOP, CANCEL, MUTE, DISMISS }

data class RecorderState(
    val phase: Phase = Phase.IDLE,
    val elapsedMs: Long = 0,
    val message: String? = null,
    val level: Float = 0f,
    val micMuted: Boolean = false,
    val outputFps: Int = 0,
    val bytes: Long = 0L
)

data class CaptureRequest(val settings: RecordingSettings, val video: VideoOption)

@Singleton
class Session @Inject constructor() {
    private val mutable = MutableStateFlow(RecorderState())
    val state = mutable.asStateFlow()
    val phase get() = mutable.value.phase

    @Volatile var request: CaptureRequest? = null
        private set

    @Synchronized fun reserve(capture: CaptureRequest): Boolean {
        if (phase.busy) return false
        request = capture
        mutable.value = RecorderState(Phase.REQUESTING_PERMISSION)
        return true
    }

    @Synchronized fun move(next: Phase, remainingMs: Long = 0): Boolean {
        val allowed = when (phase) {
            Phase.REQUESTING_PERMISSION -> next == Phase.PREPARING
            Phase.PREPARING -> next in setOf(Phase.COUNTDOWN, Phase.RECORDING, Phase.STOPPING)
            Phase.COUNTDOWN -> next in setOf(Phase.RECORDING, Phase.STOPPING)
            Phase.RECORDING -> next == Phase.PAUSED || next == Phase.STOPPING
            Phase.PAUSED -> next == Phase.RESUMING || next == Phase.STOPPING
            Phase.RESUMING -> next == Phase.RECORDING || next == Phase.STOPPING
            Phase.STOPPING -> next == Phase.FINALIZING
            else -> false
        }
        if (allowed) mutable.update {
            it.copy(phase = next, elapsedMs = when {
                next == Phase.COUNTDOWN -> remainingMs
                it.phase == Phase.COUNTDOWN -> 0
                else -> it.elapsedMs
            }, level = 0f)
        }
        return allowed
    }

    fun update(change: (RecorderState) -> RecorderState) = mutable.update(change)
    fun message(text: String?) = update { it.copy(message = text) }

    @Synchronized fun end(message: String?, failed: Boolean = false) {
        request = null
        mutable.value = RecorderState(if (failed) Phase.ERROR else Phase.COMPLETED, message = message)
    }
}

/** An active-time clock with one origin shared by AAC blocks and surface timestamps. */
class RecordingClock(private val now: () -> Long = System::nanoTime) {
    private var baseNs = 0L
    private var accumulatedNs = 0L
    private var running = false
    @Synchronized fun resume() {
        if (!running) {
            baseNs = now()
            running = true
        }
    }
    @Synchronized fun pause() {
        if (running) {
            accumulatedNs += (now() - baseNs).coerceAtLeast(0L)
            running = false
        }
    }
    @Synchronized fun elapsedUs() =
        (accumulatedNs + if (running) (now() - baseNs).coerceAtLeast(0L) else 0L) / 1000
}
