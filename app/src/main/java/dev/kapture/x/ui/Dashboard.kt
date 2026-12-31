package dev.kapture.x.ui

import android.text.format.Formatter
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kapture.x.*
import dev.kapture.x.R
import dev.kapture.x.library.RecentRecordings
import java.util.Locale

@Composable
internal fun Dashboard(
    panel: Panel, state: RecorderState, command: (Command) -> Unit, showLibrary: () -> Unit
) {
    var discard by rememberSaveable { mutableStateOf(false) }
    val active = state.phase == Phase.RECORDING || state.phase == Phase.PAUSED
    if (discard && active) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("Discard recording?") },
            text = { Text("This recording will be deleted without saving a copy.") },
            confirmButton = {
                Button(onClick = { discard = false; command(Command.CANCEL) }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { discard = false }) {
                Text("Keep recording", color = MaterialTheme.colorScheme.secondary)
            } }
        )
    }
    LaunchedEffect(active) { if (!active) discard = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 660.dp) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Header(panel, state.phase.busy)
                    RecordControl(panel, state, command) { discard = true }
                }
                Column(Modifier.weight(1.12f).verticalScroll(rememberScrollState()).padding(vertical = 20.dp)) {
                    CaptureOverview(panel, state, command, showLibrary)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Header(panel, state.phase.busy)
                RecordControl(panel, state, command) { discard = true }
                CaptureOverview(panel, state, command, showLibrary)
            }
        }
    }
}

@Composable
private fun Header(panel: Panel, busy: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Image(painterResource(R.drawable.ic_logo), contentDescription = null, Modifier.size(34.dp))
        Text(stringResource(R.string.app_name), Modifier.weight(1f),
            fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
        Box(Modifier.heightIn(min = 48.dp).clip(CircleShape)
            .then(if (busy) Modifier else Modifier.clickable(role = Role.Button) { panel.select(Picker.Profile) }),
            contentAlignment = Alignment.Center) {
            Row(Modifier.clip(CircleShape).background(scheme.surface)
                .border(1.dp, scheme.outline, CircleShape).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Glyph(Mark.Layers, 18.dp, scheme.secondary)
                Text(panel.settings.profile, style = MaterialTheme.typography.labelLarge)
                if (!busy) Glyph(Mark.Down, 15.dp, scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RecordControl(
    panel: Panel, state: RecorderState, command: (Command) -> Unit, discard: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val phase = state.phase
    val active = phase == Phase.RECORDING || phase == Phase.PAUSED
    val paused = phase == Phase.PAUSED
    val countdown = phase == Phase.COUNTDOWN
    val haptic = LocalHapticFeedback.current
    val action = when {
        active -> Command.STOP
        countdown -> Command.CANCEL
        !phase.busy && panel.video != null -> Command.START
        else -> null
    }
    val label = when (action) {
        Command.STOP -> "Stop recording"
        Command.CANCEL -> "Cancel countdown"
        Command.START -> "Start recording"
        else -> null
    }
    val status = when (phase) {
        Phase.REQUESTING_PERMISSION -> "Waiting for permission"
        Phase.PREPARING -> "Preparing recorder"
        Phase.COUNTDOWN -> "Tap to cancel"
        Phase.RECORDING -> "Recording"
        Phase.PAUSED -> "Paused"
        Phase.RESUMING -> "Resuming"
        Phase.STOPPING -> "Stopping"
        Phase.FINALIZING -> "Saving video"
        else -> panel.video?.let {
            "H.264  ·  ${if (it.hardware) "Hardware" else "Software"}  ·  ${it.widthPx} × ${it.heightPx}"
        } ?: "No compatible H.264 preset available"
    }
    val accent = if (paused) KaptureColors.Silver else scheme.primary
    val foreground = if (paused) KaptureColors.Carbon else scheme.onPrimary
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        val pulse = if (phase == Phase.RECORDING) {
            rememberInfiniteTransition(label = "Recording").animateFloat(
                initialValue = 0.4f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(820), RepeatMode.Reverse), label = "Pulse"
            )
        } else null
        val dialInk = scheme.onSurfaceVariant
        val glow = if (scheme == KaptureDark && !paused) {
            Modifier.background(recordGlow)
        } else Modifier
        Box(Modifier.size(218.dp).then(glow), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                drawCircle(accent.copy(alpha = 0.09f), radius * 0.80f)
                drawCircle(accent.copy(alpha = pulse?.value ?: 0.85f), radius * 0.81f, style = Stroke(1.dp.toPx()))
                // Seconds are filled only while the service reports active capture.
                repeat(60) { i ->
                    rotate(i * 6f) {
                        val major = i % 5 == 0
                        val filled = active && i <= (state.elapsedMs / 1000) % 60
                        drawLine(if (filled) scheme.secondary else dialInk.copy(alpha = if (major) 0.85f else 0.36f),
                            Offset(center.x, 2.dp.toPx()),
                            Offset(center.x, if (major) 13.dp.toPx() else 8.dp.toPx()),
                            if (major) 2.dp.toPx() else 1.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
            val press = if (action != null && label != null) {
                Modifier.clickable(role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    command(action)
                }.clearAndSetSemantics { contentDescription = label }
            } else Modifier
            Box(Modifier.size(154.dp).clip(CircleShape)
                .background(if (action == null) scheme.surface else accent).then(press),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when {
                        active -> {
                            Box(Modifier.size(24.dp).background(foreground, RoundedCornerShape(5.dp)))
                            Text(timer(state.elapsedMs), fontSize = 21.sp, color = foreground, fontWeight = FontWeight.Bold)
                        }
                        countdown -> Text("${(state.elapsedMs + 999) / 1000}", color = foreground,
                            fontWeight = FontWeight.Bold, fontSize = 42.sp)
                        action == Command.START -> {
                            Glyph(Mark.Video, 32.dp, foreground)
                            Text("Record", color = foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        phase.busy -> CircularProgressIndicator(color = scheme.secondary)
                        else -> Glyph(Mark.Screen, 34.dp, scheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(status, Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            if (active) stateDescription = timer(state.elapsedMs)
        }, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
            color = if (active) scheme.onSurface else scheme.onSurfaceVariant)
        if (active) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { command(if (paused) Command.RESUME else Command.PAUSE) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.secondary, contentColor = scheme.onSecondary)) {
                    Glyph(if (paused) Mark.Play else Mark.Pause, 17.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(if (paused) "Resume" else "Pause")
                }
                TextButton(onClick = discard) { Text("Discard", color = scheme.onSurface) }
            }
        }
    }
}

private val recordGlow = Brush.radialGradient(
    0.62f to KaptureColors.Blood,
    0.83f to KaptureColors.Blood.copy(alpha = 0.36f),
    1f to KaptureColors.Blood.copy(alpha = 0f)
)

@Composable
private fun CaptureOverview(
    panel: Panel, state: RecorderState, command: (Command) -> Unit, showLibrary: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val settings = panel.settings
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.phase.busy) {
            CardGroup {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${state.outputFps} fps encoded", style = MaterialTheme.typography.bodyMedium)
                    Text(sizeLabel(state.bytes), style = MaterialTheme.typography.bodyMedium)
                }
                if (settings.audio != AudioMode.NONE) {
                    LinearProgressIndicator(progress = { state.level.coerceIn(0f, 1f) },
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = "Audio level" },
                        color = scheme.secondary, trackColor = scheme.outline)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(settings.audio.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        if (settings.audio.mic && (state.phase == Phase.RECORDING || state.phase == Phase.PAUSED)) {
                            TextButton(onClick = { command(Command.MUTE) }) {
                                Text(if (state.micMuted) "Unmute mic" else "Mute mic", color = scheme.secondary)
                            }
                        }
                    }
                }
            }
        } else {
            CardGroup {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuickOption(Mark.Screen, "Resolution", resolution(settings.height)) { panel.select(Picker.Resolution) }
                    VerticalDivider(Modifier.height(36.dp))
                    QuickOption(Mark.Fps, "Frame rate", "${settings.fps} FPS") { panel.select(Picker.Fps) }
                    VerticalDivider(Modifier.height(36.dp))
                    QuickOption(Mark.Audio, "Audio", settings.audio.title) { panel.select(Picker.Audio) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Glyph(Mark.Storage, 18.dp, scheme.onSurfaceVariant)
            Text("${sizeLabel(panel.freeBytes)} free", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant)
            if (panel.video != null) {
                Text("≈ ${remainingTime(panel.freeBytes, panel.kbps)} left",
                    style = MaterialTheme.typography.labelMedium, color = scheme.secondary)
            }
        }
    }
    RecentRecordings(onShowAll = showLibrary)
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun RowScope.QuickOption(icon: Mark, label: String, value: String, click: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = click).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Glyph(icon, 20.dp, scheme.secondary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun sizeLabel(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes.coerceAtLeast(0))

internal fun timer(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

internal fun remainingTime(freeBytes: Long, kbps: Int): String {
    val minutes = freeBytes.coerceAtLeast(0) / (kbps.coerceAtLeast(1) * 125L * 60)
    return when {
        minutes == 0L -> "<1 min"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}
