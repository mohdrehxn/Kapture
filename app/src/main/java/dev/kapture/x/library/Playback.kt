package dev.kapture.x.library

import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.material3.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbnails = Dispatchers.IO.limitedParallelism(2)

@Composable
internal fun PreviewFrame(clip: Recording, modifier: Modifier) {
    val resolver = LocalContext.current.contentResolver
    val bitmap by produceState<ImageBitmap?>(null, clip.uri, clip.createdMs) {
        // ContentResolver maintains the thumbnail cache. Bound concurrent decodes during flings.
        value = withContext(thumbnails) {
            runCatching { resolver.loadThumbnail(clip.uri.toUri(), Size(480, 270), null).asImageBitmap() }
                .getOrNull()
        }
    }
    Box(modifier.background(Color(0xFF13171D)), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Icon(
            Icons.Default.PlayArrow, null,
            Modifier.size(32.dp).background(Color.Black.copy(alpha = .58f), RoundedCornerShape(50)).padding(5.dp),
            tint = Color.White,
        )
        if (clip.favorite) {
            Icon(
                Icons.Default.Favorite, "Favorite",
                Modifier.align(Alignment.TopStart).padding(5.dp).size(21.dp)
                    .background(Color.Black.copy(alpha = .7f), RoundedCornerShape(50)).padding(3.dp),
                tint = Color(0xFFFF695F),
            )
        }
        Text(
            durationLabel(clip.durationMs),
            Modifier.align(Alignment.BottomEnd).padding(5.dp)
                .background(Color.Black.copy(alpha = .8f), RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White, style = MaterialTheme.typography.labelSmall,
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun Playback(clip: Recording, close: () -> Unit) {
    val context = LocalContext.current
    var position by rememberSaveable(clip.uri) { mutableLongStateOf(0) }
    var play by rememberSaveable(clip.uri) { mutableStateOf(true) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    LifecycleStartEffect(clip.uri) {
        val session = ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
            setMediaItem(MediaItem.fromUri(clip.uri), position)
            playWhenReady = play
            prepare()
        }
        player = session
        onStopOrDispose {
            position = session.currentPosition
            play = session.playWhenReady
            player = null
            session.release()
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.Default.Close, "Close playback", tint = Color.White) }
                Text(
                    clip.title, Modifier.weight(1f), color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
                )
                IconButton({ share(context, listOf(clip)) }) {
                    Icon(Icons.Default.Share, "Share recording", tint = Color.White)
                }
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF00E5FF))) {
                Player(player, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}
