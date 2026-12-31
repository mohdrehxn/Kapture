package dev.kapture.x.engine

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.kapture.x.*
import dev.kapture.x.library.RecordingStore
import javax.inject.Inject

@AndroidEntryPoint
class CaptureService : Service() {
    @Inject lateinit var session: Session
    @Inject lateinit var store: RecordingStore
    private val thread = HandlerThread("Kapture-AVC")
    private lateinit var worker: Handler
    private var projection: MediaProjection? = null
    private var capture: AvcCapture? = null
    private var countdownEnd = 0L
    private var lastStats = 0L
    private var lastFrame = 0L
    private var lastStorageCheck = 0L
    private var storageWarning = false
    @Volatile private var active = false
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (active) finish(false, "Android ended screen sharing.")
        }
    }

    override fun onCreate() {
        super.onCreate()
        thread.start()
        worker = Handler(thread.looper)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Screen recording", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = Command.entries.firstOrNull { it.name == intent?.action }
        if (command == Command.START && !active && session.phase == Phase.PREPARING) {
            val grant = intent?.let { IntentCompat.getParcelableExtra(it, GRANT, Intent::class.java) }
            val request = session.request
            if (grant == null || request == null) {
                session.end("Screen sharing permission expired. Start again.", true)
                stopSelf(startId)
                return START_NOT_STICKY
            }
            try {
                var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                if (Build.VERSION.SDK_INT >= 30 && request.settings.audio.mic) {
                    types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(NOTICE, notification(), types)
                active = true
                worker.post {
                    guarded {
                        val manager = getSystemService(MediaProjectionManager::class.java)
                        val token = checkNotNull(manager.getMediaProjection(Activity.RESULT_OK, grant))
                        projection = token
                        token.registerCallback(callback, worker)
                        val delay = request.settings.countdown * 1000L
                        countdownEnd = SystemClock.elapsedRealtime() + delay
                        if (delay > 0) session.move(Phase.COUNTDOWN, delay)
                        tick.run()
                    }
                }
            } catch (_: RuntimeException) {
                session.end("Android denied foreground capture. Check microphone access and try again.", true)
                stopSelf(startId)
            }
        } else if (active && command != null) {
            worker.post { if (active) guarded { control(command) } }
        } else if (!active) stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun control(command: Command) {
        when (command) {
            Command.PAUSE -> if (session.move(Phase.PAUSED)) {
                capture?.pause()
                notifyControls()
            }
            Command.RESUME -> if (session.move(Phase.RESUMING)) {
                capture?.resume()
                session.move(Phase.RECORDING)
                notifyControls()
            }
            Command.MUTE -> if (session.request?.settings?.audio?.mic == true && capture != null) {
                val muted = !session.state.value.micMuted
                capture?.mute(muted)
                session.update { it.copy(micMuted = muted) }
                notifyControls()
            }
            Command.STOP, Command.CANCEL -> finish(command == Command.CANCEL)
            else -> Unit
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!active) return
            guarded {
                val now = SystemClock.elapsedRealtime()
                if (capture == null) {
                    val left = countdownEnd - now
                    if (left > 0) {
                        session.update { it.copy(elapsedMs = left) }
                        worker.postDelayed(this, minOf(left, 100))
                        return@guarded
                    }
                    if (availableBytes() < START_SPACE) {
                        finish(false, "Storage is too low. Free at least 128 MB.")
                        return@guarded
                    }
                    val engine = AvcCapture(checkNotNull(projection), checkNotNull(session.request),
                        resources.displayMetrics.densityDpi, store, session) {
                        worker.post { if (active) finish(false, "Audio capture was interrupted.") }
                    }
                    capture = engine
                    engine.start()
                    session.move(Phase.RECORDING)
                    notifyControls()
                }
                val engine = checkNotNull(capture)
                engine.drain()
                if (now - lastStats >= 1000) {
                    val fps = ((engine.frames - lastFrame) * 1000 / (now - lastStats)).toInt()
                    lastStats = now
                    lastFrame = engine.frames
                    session.update { it.copy(outputFps = fps) }
                }
                if (engine.elapsedMs - session.state.value.elapsedMs >= 100) {
                    session.update { it.copy(elapsedMs = engine.elapsedMs, bytes = engine.bytes) }
                }
                if (now - lastStorageCheck >= 1500) {
                    lastStorageCheck = now
                    val free = availableBytes()
                    if (free < START_SPACE / 2) {
                        finish(false, "Stopped to protect remaining storage.")
                        return@guarded
                    }
                    if (!storageWarning && free < 512L * 1024 * 1024) {
                        storageWarning = true
                        session.message("Less than 512 MB available. Stop soon to save your video.")
                        notifyControls()
                    }
                    if (engine.elapsedMs > 10_000 && engine.frames == 0L) {
                        finish(false, "No video frames received. Try a lower quality.")
                        return@guarded
                    }
                }
                worker.postDelayed(this, if (session.phase == Phase.PAUSED) 50L else 6L)
            }
        }
    }

    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            val message = when (e) {
                is SecurityException -> "Android ended access. Check permissions and start again."
                is java.io.IOException -> "Cannot open the encoder or output file. Check storage and quality."
                else -> if (e.message?.startsWith("Could not start the selected audio") == true ||
                    e.message?.startsWith("AAC unavailable") == true) e.message
                    else "Capture failed. Try 720p at 30 FPS with audio off."
            }
            finish(false, message)
        }
    }

    private fun finish(discard: Boolean, reason: String? = null) {
        if (!active) return
        active = false
        worker.removeCallbacks(tick)
        session.move(Phase.STOPPING)
        val hadEngine = capture != null
        session.move(Phase.FINALIZING)
        val saved = runCatching { capture?.finish(discard) == true }.getOrDefault(false)
        capture = null
        runCatching { projection?.unregisterCallback(callback) }
        runCatching { projection?.stop() }
        projection = null
        val message = when {
            saved -> listOfNotNull(reason, "Recording saved in Movies/" + getString(R.string.app_name)).joinToString(" ")
            discard -> "Recording discarded."
            reason != null -> reason
            !hadEngine -> "Recording cancelled."
            else -> "No playable video was saved. Record longer or try lower quality."
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        session.end(message, !saved && !discard && (hadEngine || reason != null))
    }

    private fun notifyControls() {
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTICE, notification()) }
    }

    private fun notification(): Notification {
        val state = session.state.value
        val recording = state.phase == Phase.RECORDING
        val paused = state.phase == Phase.PAUSED
        val title = when {
            paused -> "Paused · %02d:%02d".format(state.elapsedMs / 60000, state.elapsedMs / 1000 % 60)
            recording -> "Recording screen"
            else -> "Preparing screen recording"
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle(title).setSmallIcon(R.drawable.ic_capture)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setWhen(System.currentTimeMillis() - state.elapsedMs)
            .setUsesChronometer(recording).setShowWhen(recording)
        if (storageWarning) builder.setContentText("Low storage. Stop soon to save.")
        fun button(label: String, command: Command) {
            val action = Intent(this, CaptureService::class.java).setAction(command.name)
            builder.addAction(R.drawable.ic_capture, label,
                PendingIntent.getService(this, command.ordinal, action, flags))
        }
        if (paused) button("Resume", Command.RESUME)
        if (recording) button("Pause", Command.PAUSE)
        button(if (paused || recording) "Stop" else "Cancel", if (paused || recording) Command.STOP else Command.CANCEL)
        if ((paused || recording) && session.request?.settings?.audio?.mic == true)
            button(if (state.micMuted) "Unmute mic" else "Mute mic", Command.MUTE)
        return builder.build()
    }

    override fun onDestroy() {
        worker.post { if (active) finish(false, "Service ended.") }
        thread.quitSafely()
        super.onDestroy()
    }

    companion object {
        const val GRANT = "grant"
        const val START_SPACE = 128L * 1024 * 1024
        private const val CHANNEL = "capture"
        private const val NOTICE = 102
    }
}
