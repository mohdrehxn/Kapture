package dev.kapture.x.library

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import dev.kapture.x.ui.kaptureInputColors
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kapture.x.R
import java.text.DateFormat
import java.util.Date

@Composable
internal fun DetailsDialog(clip: Recording, model: LibraryViewModel, dismiss: () -> Unit) {
    val tracks by produceState(emptyList<String>(), clip.uri) { value = model.details(clip) }
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("File details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(clip.filename, style = MaterialTheme.typography.titleSmall)
                Text(clip.path)
                Text(DateFormat.getDateTimeInstance().format(Date(clip.createdMs)))
                HorizontalDivider()
                Text("${clip.dimensions}  ·  ${durationLabel(clip.durationMs)}")
                Text(Formatter.formatFileSize(context, clip.bytes))
                tracks.forEach { Text(it) }
            }
        },
        confirmButton = { TextButton(dismiss) { Text("Done", color = MaterialTheme.colorScheme.secondary) } },
    )
}

@Composable
internal fun NameDialog(
    clip: Recording,
    action: LibraryAction,
    dismiss: () -> Unit,
    confirm: (String) -> Unit,
) {
    val renaming = action == LibraryAction.RENAME
    val brand = stringResource(R.string.app_name)
    var value by rememberSaveable(clip.uri, action) { mutableStateOf(if (renaming) clip.title else "") }
    val name = cleanSegment(value)
    val valid = value == name && (!renaming || name.removeSuffix(".mp4").isNotEmpty())
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(action.label) },
        text = {
            OutlinedTextField(
                value, { value = it }, singleLine = true,
                label = { Text(if (renaming) "File name" else "Folder name") },
                isError = !valid,
                colors = kaptureInputColors(),
                supportingText = {
                    Text(
                        when {
                            !valid -> "Use up to 64 characters with no slashes or reserved symbols."
                            renaming -> name.removeSuffix(".mp4") + ".mp4"
                            else -> "Movies/$brand/$name"
                        }
                    )
                },
            )
        },
        confirmButton = {
            Button(onClick = { confirm(value) }, enabled = valid) { Text(if (renaming) "Save" else "Move") }
        },
        dismissButton = { TextButton(dismiss) { Text("Cancel", color = colors.secondary) } },
    )
}

@Composable
internal fun DeleteDialog(targets: List<Recording>, dismiss: () -> Unit, confirm: () -> Unit) {
    val what = if (targets.size == 1) "“${targets.first().title}”" else "${targets.size} recordings"
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Delete permanently?") },
        text = { Text("This removes $what from this device. You can’t undo this action.") },
        confirmButton = {
            Button(confirm) { Text("Delete") }
        },
        dismissButton = { TextButton(dismiss) { Text("Cancel", color = MaterialTheme.colorScheme.secondary) } },
    )
}
