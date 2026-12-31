package dev.kapture.x.ui

import android.Manifest.permission.RECORD_AUDIO
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.Locale
import kotlin.math.roundToInt

private data class Permissions(val audio: Boolean, val notifications: Boolean)

private fun Context.permissionStatus() = Permissions(
    checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED,
    NotificationManagerCompat.from(this).areNotificationsEnabled()
)

private fun Context.managePermissions(notifications: Boolean) {
    val intent = if (notifications) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    try {
        startActivity(intent)
    } catch (_: RuntimeException) {
        Toast.makeText(this, "Open App info from your launcher to review permissions.", Toast.LENGTH_LONG).show()
    }
}

@Composable
internal fun ToolsScreen(panel: Panel) {
    val context = LocalContext.current
    var permissions by remember(context) { mutableStateOf(context.permissionStatus()) }
    LifecycleResumeEffect(context) {
        permissions = context.permissionStatus()
        onPauseOrDispose { }
    }
    Page("Tools") {
        panel.video?.let { video ->
            SectionHeader(Mark.Storage, "Recording size")
            CardGroup {
                var minutes by rememberSaveable { mutableIntStateOf(10) }
                val projected = estimateBytes(panel.kbps, minutes)
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("$minutes min  ·  ≈ ${sizeLabel(projected)}", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                    Range(minutes, 1, 180, "Duration in minutes") { minutes = it }
                    Note("${resolution(video.height)} at ${video.fps} FPS with ${panel.mbps} Mbps video. Includes selected audio. Actual size varies with motion.")
                    if (projected >= panel.freeBytes) {
                        Text("This estimate exceeds available space.", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        SectionHeader(Mark.Screen, "Device capabilities")
        CardGroup {
            Entry("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
            Entry("Android", "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
            panel.video?.let {
                Entry("H.264 encoder", it.codecName)
                Entry("Video bitrate range", "${it.minMbps}–${it.maxMbps} Mbps")
            }
            panel.options.groupBy { it.height }.forEach { (height, options) ->
                Entry(resolution(height), options.joinToString(", ") { it.fps.toString() } + " FPS")
            }
        }
        Note("These are supported encoder configurations. Device temperature, screen activity and refresh rate affect actual output.")
        SectionHeader(Mark.Shield, "Permissions")
        CardGroup {
            Entry("Audio permission", if (permissions.audio) "Allowed" else "Off") {
                context.managePermissions(notifications = false)
            }
            Entry("Notifications", if (permissions.notifications) "Allowed" else "Off") {
                context.managePermissions(notifications = true)
            }
        }
        Note("Tap either row to review or revoke access in Android settings. For silent video, choose Off under Audio. Without notifications, use Home to pause or stop.")
        Note("Screen sharing requires consent for each recording. Use the Android sharing control to revoke it. Secure windows may appear black.")
        Note("For touch indicators, enable Show taps in Android’s Developer options. Turn it off after recording.")
    }
}

@Composable
internal fun LiveScreen(panel: Panel) {
    var rate by rememberSaveable { mutableIntStateOf(panel.mbps.coerceIn(1, 50)) }
    var minutes by rememberSaveable { mutableIntStateOf(30) }
    val audioKbps = panel.kbps - panel.mbps * 1000
    val total = rate * 1000 + audioKbps
    Page("Live") {
        SectionHeader(Mark.Live, "Upload planner")
        Note("Plan the bandwidth for a live session. This version records locally and cannot broadcast.")
        CardGroup {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("≈ ${sizeLabel(estimateBytes(total, minutes))}",
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${String.format(Locale.ROOT, "%.2f", total / 1000.0)} Mbps of media",
                    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Video bitrate  ·  $rate Mbps", style = MaterialTheme.typography.labelLarge)
                Range(rate, 1, 50, "Video bitrate in megabits per second") { rate = it }
                Text("Session length  ·  $minutes min", style = MaterialTheme.typography.labelLarge)
                Range(minutes, 1, 180, "Session duration in minutes") { minutes = it }
                Note("Includes $audioKbps kbps of audio from your profile. Allow extra capacity for network overhead and upload fluctuations.")
            }
        }
    }
}

@Composable
private fun Range(value: Int, start: Int, end: Int, description: String, update: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val slider = remember(start, end) { SliderState(value.toFloat(), trackRange = start.toFloat()..end.toFloat()) }
    Slider(state = slider, onValueChange = { slider.value = it; update(it.roundToInt()) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
        colors = SliderDefaults.colors(
            activeTrackColor = scheme.secondary, inactiveTrackColor = scheme.outline, thumbColor = scheme.secondary
        ))
}

// Decimal kilobits per second to bytes. Uses Long before the first multiplication.
internal fun estimateBytes(kbps: Int, minutes: Int) = kbps * 125L * 60 * minutes
