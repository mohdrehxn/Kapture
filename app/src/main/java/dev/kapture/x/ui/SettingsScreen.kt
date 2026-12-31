package dev.kapture.x.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kapture.x.AudioMode
import kotlin.math.roundToInt

internal val AudioMode.title get() = when (this) {
    AudioMode.NONE -> "Off"
    AudioMode.INTERNAL -> "Internal"
    AudioMode.MIC -> "Mic"
    AudioMode.DUAL -> "Both"
}

internal fun resolution(height: Int) = if (height == 0) "Native" else "${height}p"

@Composable
internal fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, Modifier.semantics { heading() }, fontSize = 29.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.65).sp)
            content()
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
internal fun CardGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Column(content = content)
    }
}

@Composable
internal fun SectionHeader(icon: Mark, title: String) {
    Row(Modifier.padding(top = 6.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(icon, 19.dp, MaterialTheme.colorScheme.secondary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Entry(label: String, value: String, select: (() -> Unit)? = null) {
    val click = if (select == null) Modifier else Modifier.clickable(role = Role.Button, onClick = select)
    Row(Modifier.fillMaxWidth().then(click).heightIn(min = 54.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(0.9f, fill = false), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis, maxLines = 2)
        if (select != null) Glyph(Mark.Next, 15.dp, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SettingsScreen(panel: Panel, busy: Boolean) {
    val s = panel.settings
    val scheme = MaterialTheme.colorScheme
    Page("Settings") {
        if (busy) {
            Note("Finish this session to change settings.")
            return@Page
        }
        CardGroup {
            Entry(Picker.Theme.title, s.theme) { panel.select(Picker.Theme) }
        }
        SectionHeader(Mark.Video, "Capture")
        CardGroup {
            Entry(Picker.Profile.title, s.profile) { panel.select(Picker.Profile) }
            Entry(Picker.Resolution.title, resolution(s.height)) { panel.select(Picker.Resolution) }
            Entry(Picker.Fps.title, "${s.fps} FPS") { panel.select(Picker.Fps) }
            Entry(Picker.Bitrate.title, if (s.mbps == 0) "Auto · ${panel.mbps} Mbps" else "${s.mbps} Mbps") {
                panel.select(Picker.Bitrate)
            }
            Entry(Picker.Countdown.title, if (s.countdown == 0) "Off" else "${s.countdown} seconds") {
                panel.select(Picker.Countdown)
            }
            Entry(Picker.Prefix.title, s.prefix) { panel.select(Picker.Prefix) }
        }
        SectionHeader(Mark.Audio, "Audio")
        CardGroup {
            Entry(Picker.Audio.title, s.audio.title) { panel.select(Picker.Audio) }
            if (s.audio != AudioMode.NONE) {
                Entry(Picker.SampleRate.title, "${s.sampleRate} Hz") { panel.select(Picker.SampleRate) }
                Entry(Picker.Channels.title, if (s.channels == 2) "Stereo" else "Mono") { panel.select(Picker.Channels) }
                Entry(Picker.AudioBitrate.title, "${s.audioKbps} kbps") { panel.select(Picker.AudioBitrate) }
                if (s.audio.internalAudio) Gain("Internal audio", s.internalGain) {
                    panel.change(s.copy(internalGain = it))
                }
                if (s.audio.mic) {
                    Gain("Microphone", s.micGain) { panel.change(s.copy(micGain = it)) }
                    Row(Modifier.fillMaxWidth().toggleable(s.noiseSuppression, role = Role.Switch) {
                        panel.change(s.copy(noiseSuppression = it))
                    }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Noise suppression", style = MaterialTheme.typography.bodyMedium)
                            Text("On supported microphones", style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant)
                        }
                        Switch(s.noiseSuppression, onCheckedChange = null, colors = SwitchDefaults.colors(
                            checkedTrackColor = scheme.secondary, checkedThumbColor = scheme.onSecondary
                        ))
                    }
                }
            }
        }
        if (s.audio.internalAudio) Note("Apps can block playback capture. Their audio may be silent.")
        SectionHeader(Mark.Shield, "Privacy")
        Note("Recordings stay on your device until you share them. Android asks for screen access each time. Open Tools to review permissions.")
    }
}

@Composable
private fun Gain(source: String, gain: Float, onChange: (Float) -> Unit) {
    val level = remember(gain) { SliderState(gain, steps = 39, trackRange = 0f..2f) }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$source gain", style = MaterialTheme.typography.bodyMedium)
            Text("${(level.value * 100).roundToInt()}%", color = scheme.secondary, style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            state = level, onValueChange = { level.value = it }, onValueChangeFinished = { onChange(level.value) },
            modifier = Modifier.semantics { contentDescription = "$source gain" },
            colors = SliderDefaults.colors(thumbColor = scheme.secondary, activeTrackColor = scheme.secondary,
                inactiveTrackColor = scheme.outline)
        )
    }
}
