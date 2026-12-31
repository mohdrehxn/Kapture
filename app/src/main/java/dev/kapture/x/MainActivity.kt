package dev.kapture.x

import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.RECORD_AUDIO
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.kapture.x.engine.CaptureService
import dev.kapture.x.ui.KaptureApp

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model by viewModels<RecorderViewModel>()
    private val session get() = model.session
    private val projection = registerForActivityResult(StartActivityForResult()) { result ->
        if (session.phase != Phase.REQUESTING_PERMISSION) return@registerForActivityResult
        if (result.resultCode != RESULT_OK || result.data == null) {
            session.end("Screen sharing was cancelled.")
        } else if (session.move(Phase.PREPARING)) {
            try {
                val start = Intent(this, CaptureService::class.java)
                    .setAction(Command.START.name).putExtra(CaptureService.GRANT, result.data)
                ContextCompat.startForegroundService(this, start)
            } catch (_: RuntimeException) {
                session.end("Android blocked startup. Keep the app visible and try again.", true)
            }
        }
    }

    private val permissions = registerForActivityResult(RequestMultiplePermissions()) {
        if (session.phase == Phase.REQUESTING_PERMISSION) requestProjection()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val options by model.options.collectAsStateWithLifecycle()
            val state by session.state.collectAsStateWithLifecycle()
            val free by model.free.collectAsStateWithLifecycle()
            KaptureApp(settings, state, options, free, model::save, ::command)
        }
    }

    override fun onResume() {
        super.onResume()
        if (model.options.value.isNotEmpty() && !session.phase.busy) model.refresh()
    }

    private fun command(command: Command) {
        when (command) {
            Command.DISMISS -> session.message(null)
            Command.START -> {
                val settings = model.settings.value
                val video = model.options.value.firstOrNull {
                    it.height == settings.height && it.fps == settings.fps
                } ?: return session.message("Choose a supported resolution and frame rate.")
                if (model.free.value < CaptureService.START_SPACE) {
                    return session.message("Free at least 128 MB of storage before recording.")
                }
                if (!session.reserve(CaptureRequest(settings, video))) return
                val needed = buildList {
                    if (settings.audio != AudioMode.NONE && checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED)
                        add(RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(POST_NOTIFICATIONS) != PERMISSION_GRANTED)
                        add(POST_NOTIFICATIONS)
                }
                if (needed.isEmpty()) requestProjection() else permissions.launch(needed.toTypedArray())
            }
            else -> if (session.phase == Phase.REQUESTING_PERMISSION && command == Command.CANCEL) {
                session.end("Recording cancelled.")
            } else if (session.phase.busy) {
                runCatching { startService(Intent(this, CaptureService::class.java).setAction(command.name)) }
                    .onFailure { session.message("Use the capture notification or Android sharing controls.") }
            }
        }
    }

    private fun requestProjection() {
        val request = session.request ?: return
        if (request.settings.audio != AudioMode.NONE && checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            session.end("Android requires audio permission even for playback. Choose No audio or enable it in App info.", true)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(POST_NOTIFICATIONS) != PERMISSION_GRANTED) {
            session.message("Notifications are off. Return here to control recording.")
        }
        try {
            projection.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
        } catch (_: RuntimeException) {
            session.end("Screen capture is unavailable. Check device or work profile restrictions.", true)
        }
    }
}
