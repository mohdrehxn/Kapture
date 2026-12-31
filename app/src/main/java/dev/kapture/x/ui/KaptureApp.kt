package dev.kapture.x.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kapture.x.*
import dev.kapture.x.library.LibraryScreen

private enum class Destination(val mark: Mark) {
    Home(Mark.Home), Recordings(Mark.Library), Tools(Mark.Tools), Live(Mark.Live), Settings(Mark.Settings)
}

internal enum class Picker(val title: String) {
    Profile("Recording profile"), Resolution("Resolution"), Fps("Frame rate"), Audio("Audio source"),
    Bitrate("Video bitrate"), Countdown("Countdown"), SampleRate("Sample rate"), Channels("Channels"),
    AudioBitrate("AAC bitrate"), Prefix("File name prefix"), Theme("Appearance")
}

internal data class Panel(
    val settings: RecordingSettings,
    val options: List<VideoOption>,
    val freeBytes: Long,
    val change: (RecordingSettings) -> Unit,
    val select: (Picker) -> Unit
) {
    val video = options.firstOrNull { it.height == settings.height && it.fps == settings.fps }
    val mbps = settings.mbps.takeIf { it > 0 } ?: video?.autoMbps ?: 0
    val kbps = mbps * 1000 + if (settings.audio == AudioMode.NONE) 0 else settings.audioKbps
}

@Composable
fun KaptureApp(
    settings: RecordingSettings, state: RecorderState, options: List<VideoOption>, freeBytes: Long,
    onChange: (RecordingSettings) -> Unit, onCommand: (Command) -> Unit
) {
    KaptureTheme(settings.theme) {
        var page by rememberSaveable { mutableStateOf(Destination.Home) }
        var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
        val panel = Panel(settings, options, freeBytes, onChange) { picker = it }
        val pageStates = rememberSaveableStateHolder()
        val snackbar = remember { SnackbarHostState() }
        BackHandler(page != Destination.Home && picker == null) { page = Destination.Home }
        LaunchedEffect(state.message) {
            val message = state.message ?: return@LaunchedEffect
            snackbar.showSnackbar(message, actionLabel = "Dismiss", duration = SnackbarDuration.Long)
            onCommand(Command.DISMISS)
        }
        val scheme = MaterialTheme.colorScheme
        val backdrop = if (scheme == KaptureDark) Modifier.drawWithCache {
            val glow = Brush.radialGradient(
                colors = listOf(KaptureColors.Blood.copy(alpha = 0.52f), KaptureColors.Blood.copy(alpha = 0f)),
                center = Offset(size.width * 0.93f, 0f),
                radius = size.minDimension * 0.92f
            )
            onDrawBehind { drawRect(glow) }
        } else Modifier
        Surface(Modifier.fillMaxSize(), color = scheme.background) {
            BoxWithConstraints(backdrop.safeDrawingPadding()) {
                val rail = maxWidth >= 720.dp || (maxWidth >= 540.dp && maxHeight < 420.dp)
                Row(Modifier.fillMaxSize()) {
                    if (rail) {
                        Column(
                            Modifier.width(96.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface)
                                .verticalScroll(rememberScrollState()).selectableGroup(),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Destination.entries.forEach { tab ->
                                TabItem(tab, page, Modifier.fillMaxWidth()) { page = tab }
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            pageStates.SaveableStateProvider(page.name) {
                                when (page) {
                                    Destination.Home -> Dashboard(panel, state, onCommand) {
                                        page = Destination.Recordings
                                    }
                                    Destination.Recordings -> LibraryScreen()
                                    Destination.Tools -> ToolsScreen(panel)
                                    Destination.Live -> LiveScreen(panel)
                                    Destination.Settings -> SettingsScreen(panel, state.phase.busy)
                                }
                            }
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                        }
                        if (!rail) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                                .selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                                Destination.entries.forEach { tab ->
                                    TabItem(tab, page, Modifier.weight(if (tab == Destination.Recordings) 1.28f else 1f)) {
                                        page = tab
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        picker?.let { SettingsPicker(panel, it, onDismiss = { picker = null }) }
    }
}

@Composable
private fun TabItem(tab: Destination, current: Destination, modifier: Modifier, onClick: () -> Unit) {
    val active = current == tab
    val scheme = MaterialTheme.colorScheme
    val ink by animateColorAsState(if (active) scheme.secondary else scheme.onSurfaceVariant, label = "Tab")
    val indicator by animateColorAsState(if (active) scheme.primary else Color.Transparent, label = "Selection")
    Column(
        modifier.selectable(active, role = Role.Tab, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            Modifier.clip(CircleShape).background(indicator)
                .padding(horizontal = 15.dp, vertical = 5.dp)
        ) {
            Glyph(tab.mark, 21.dp, if (active) scheme.onPrimary else ink)
        }
        Text(tab.name, fontSize = 11.sp, lineHeight = 14.sp, color = ink,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
    }
}
