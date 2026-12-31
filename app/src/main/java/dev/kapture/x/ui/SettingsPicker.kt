package dev.kapture.x.ui

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.kapture.x.*
import kotlin.math.abs

private data class Choice(
    val name: String,
    val description: String?,
    val selected: Boolean,
    val target: RecordingSettings?
)

private fun RecordingSettings.withVideo(option: VideoOption) = copy(
    height = option.height, fps = option.fps,
    mbps = mbps.takeIf { it in option.minMbps..option.maxMbps } ?: 0
)

private fun choices(panel: Panel, picker: Picker): List<Choice> {
    val s = panel.settings
    val video = panel.video
    return when (picker) {
        Picker.Profile -> listOf(
            "General" to "Everyday capture with internal audio",
            "Gaming" to "Higher frame rate with game sound and mic",
            "Creator" to "Internal audio and mic with noise suppression",
            "Developer" to "Silent recording with no countdown"
        ).map { (name, summary) ->
            val preset = RecordingSettings.preset(name).copy(prefix = s.prefix, theme = s.theme)
            Choice(name, summary, s.profile == name, preset.supportedBy(panel.options).takeIf { panel.options.isNotEmpty() })
        }
        Picker.Resolution -> (listOf(360, 480, 720, 1080, 1440, 0) + panel.options.map { it.height })
            .distinct().map { height ->
                val option = panel.options.filter { it.height == height }.minByOrNull { abs(it.fps - s.fps) }
                val detail = option?.let { "${it.widthPx} × ${it.heightPx}  ·  ${it.fps} FPS" }
                    ?: "Unavailable on this display or encoder"
                Choice(resolution(height), detail, height == s.height, option?.let { s.withVideo(it) })
            }
        Picker.Fps -> (listOf(15, 24, 30, 45, 60, 90, 120) + panel.options.map { it.fps })
            .distinct().sorted().map { fps ->
                val option = panel.options.firstOrNull { it.height == s.height && it.fps == fps }
                val detail = if (option == null) "Unavailable at ${resolution(s.height)} on this device" else null
                Choice("$fps FPS", detail, s.fps == fps, option?.let { s.withVideo(it) })
            }
        Picker.Audio -> AudioMode.entries.map { source ->
            val detail = when (source) {
                AudioMode.NONE -> "Record video without audio"
                AudioMode.INTERNAL -> "Eligible media and game audio"
                AudioMode.MIC -> "Microphone only"
                AudioMode.DUAL -> "Mix internal audio and microphone"
            }
            Choice(source.title, detail, s.audio == source, s.copy(audio = source))
        }
        Picker.Bitrate -> listOf(0, 1, 2, 4, 6, 8, 12, 16, 24, 32, 50).map { rate ->
            val enabled = video != null && (rate == 0 || rate in video.minMbps..video.maxMbps)
            val detail = when {
                !enabled -> "Outside this encoder’s bitrate range"
                rate == 0 -> "${video?.autoMbps} Mbps for this preset"
                else -> null
            }
            Choice(if (rate == 0) "Automatic" else "$rate Mbps", detail,
                s.mbps == rate, s.copy(mbps = rate).takeIf { enabled })
        }
        Picker.Countdown -> listOf(0, 3, 5, 10).map {
            Choice(if (it == 0) "Off" else "$it seconds", null, s.countdown == it, s.copy(countdown = it))
        }
        Picker.SampleRate -> listOf(44100, 48000).map {
            Choice("$it Hz", null, s.sampleRate == it, s.copy(sampleRate = it))
        }
        Picker.Channels -> listOf(1, 2).map {
            Choice(if (it == 1) "Mono" else "Stereo", null, s.channels == it, s.copy(channels = it))
        }
        Picker.AudioBitrate -> listOf(64, 96, 128, 160, 192, 224, 256, 320).map {
            Choice("$it kbps", null, s.audioKbps == it, s.copy(audioKbps = it))
        }
        Picker.Theme -> listOf("Dark", "Light", "AMOLED", "System", "Dynamic").map {
            val enabled = it != "Dynamic" || Build.VERSION.SDK_INT >= 31
            val detail = when {
                !enabled -> "Requires Android 12 or newer"
                it == "Dynamic" -> "Use colors from your wallpaper"
                else -> null
            }
            Choice(it, detail, s.theme == it, s.copy(theme = it).takeIf { enabled })
        }
        Picker.Prefix -> emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPicker(panel: Panel, picker: Picker, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val choose: (RecordingSettings) -> Unit = { panel.change(it); onDismiss() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = scheme.surface,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup()
            .padding(bottom = 20.dp)) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(picker.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                when (picker) {
                    Picker.Fps -> Note("This is a target. Motion, display refresh and device load affect recorded FPS.")
                    Picker.Audio -> Note("Android requires audio permission even for playback. Some apps block capture.")
                    Picker.Profile -> Note("Apply a preset to replace your capture settings. Your theme and file prefix stay the same.")
                    Picker.Resolution -> Note("The short edge sets the resolution. Frame rate adjusts to the closest available option.")
                    Picker.AudioBitrate -> Note("Higher rates require a compatible AAC encoder.")
                    Picker.Prefix -> PrefixField(panel.settings, choose)
                    Picker.Bitrate -> panel.video?.let { video -> BitrateField(panel.settings, video, choose) }
                    else -> Unit
                }
            }
            choices(panel, picker).forEach { choice ->
                Row(Modifier.fillMaxWidth().selectable(choice.selected, enabled = choice.target != null,
                    role = Role.RadioButton) { choice.target?.let(choose) }
                    .heightIn(min = 54.dp).padding(horizontal = 22.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val ink = when {
                            choice.target == null -> scheme.onSurfaceVariant
                            choice.selected -> scheme.secondary
                            else -> scheme.onSurface
                        }
                        Text(choice.name, color = ink, fontWeight = FontWeight.SemiBold)
                        choice.description?.let { Note(it) }
                    }
                    if (choice.selected && choice.target != null) {
                        Surface(shape = CircleShape, color = scheme.primary) {
                            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                Glyph(Mark.Check, 18.dp, scheme.onPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrefixField(settings: RecordingSettings, choose: (RecordingSettings) -> Unit) {
    var text by rememberSaveable { mutableStateOf(settings.prefix) }
    OutlinedTextField(
        value = text,
        onValueChange = { new -> text = new.filter { it.isLetterOrDigit() || it in "-_ " }.take(40) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true, label = { Text("Name before timestamp") },
        colors = kaptureInputColors(),
        supportingText = { Text("Use letters, numbers, spaces, hyphens or underscores.") }
    )
    Button(onClick = { choose(settings.copy(prefix = text.trim())) }, enabled = text.isNotBlank()) {
        Text("Save name")
    }
}

@Composable
private fun BitrateField(s: RecordingSettings, video: VideoOption, choose: (RecordingSettings) -> Unit) {
    var text by rememberSaveable { mutableStateOf(s.mbps.takeIf { it > 0 }?.toString().orEmpty()) }
    val rate = text.toIntOrNull() ?: 0
    val valid = rate > 0 && rate in video.minMbps..video.maxMbps
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.filter(Char::isDigit).take(5) },
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, label = { Text("Custom Mbps") },
            colors = kaptureInputColors(),
            supportingText = { Text("${video.minMbps}–${video.maxMbps} Mbps") },
            isError = text.isNotEmpty() && !valid
        )
        Button(onClick = { choose(s.copy(mbps = rate)) }, enabled = valid) { Text("Apply") }
    }
}
