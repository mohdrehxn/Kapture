package dev.kapture.x.library

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import dev.kapture.x.ui.kaptureInputColors
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kapture.x.ui.Glyph
import dev.kapture.x.ui.Mark
import java.text.DateFormat
import java.util.Date

@Composable
fun RecentRecordings(onShowAll: () -> Unit) {
    val model: LibraryViewModel = viewModel()
    val library by model.state.collectAsStateWithLifecycle()
    var playing by rememberSaveable { mutableStateOf<String?>(null) }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Recent recordings", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onShowAll) {
            Text("View all", color = MaterialTheme.colorScheme.secondary)
        }
    }
    if (library.items.isEmpty()) {
        EmptyLibrary(library, model::retry)
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        ) {
            items(library.items.take(6), key = { it.uri }) { clip ->
                Column(
                    Modifier.width(174.dp).clip(MaterialTheme.shapes.medium)
                        .clickable(onClickLabel = "Play recording") { playing = clip.uri }
                ) {
                    PreviewFrame(clip, Modifier.fillMaxWidth().aspectRatio(1.7f).clip(MaterialTheme.shapes.medium))
                    Text(
                        clip.title, Modifier.padding(start = 4.dp, top = 7.dp, bottom = 5.dp),
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    library.items.firstOrNull { it.uri == playing }?.let { Playback(it) { playing = null } }
}

@Composable
private fun EmptyLibrary(library: LibraryState, retry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth()
            .border(1.dp, colors.outline, MaterialTheme.shapes.medium)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph(Mark.Library, 24.dp, colors.secondary)
        Text(
            when {
                library.failed -> "Couldn’t load your recordings."
                library.loading -> "Loading recordings…"
                else -> "Your first recording will appear here."
            },
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
        if (library.failed) TextButton(retry) { Text("Retry", color = colors.secondary) }
    }
}

internal enum class LibraryAction(val label: String) {
    PLAY("Play"), FAVORITE("Favorite"), SHARE("Share"), COPY("Save a copy"), RENAME("Rename"),
    MOVE("Move to folder"), DETAILS("File details"), SELECT("Select"), DELETE("Delete")
}

@Composable
fun LibraryScreen() {
    val context = LocalContext.current
    val model: LibraryViewModel = viewModel()
    val library by model.state.collectAsStateWithLifecycle()
    val copying by model.copying.collectAsStateWithLifecycle()
    var listing by rememberSaveable { mutableStateOf(false) }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var order by rememberSaveable { mutableStateOf(LibraryOrder.NEWEST) }
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(library.items, query, favorites, order) {
        library.items.filtered(query, favorites, order)
    }
    var selection by rememberSaveable { mutableStateOf(listOf<String>()) }
    val selectedItems = remember(library.items, selection) { library.items.filter { it.uri in selection } }
    var openUri by rememberSaveable { mutableStateOf<String?>(null) }
    var action by rememberSaveable { mutableStateOf<LibraryAction?>(null) }
    val open = library.items.firstOrNull { it.uri == openUri }
    var copyUri by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val source = library.items.firstOrNull { it.uri == copyUri }
        if (uri != null && source != null) model.copy(source, uri)
        copyUri = null
    }
    LaunchedEffect(model) {
        model.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    BackHandler(selectedItems.isNotEmpty()) { selection = emptyList() }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectedItems.isNotEmpty()) {
                LibraryButton("Clear selection", Icons.Default.Close) { selection = emptyList() }
                Text("${selectedItems.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                LibraryButton("Share selected", Icons.Default.Share) { share(context, selectedItems) }
                LibraryButton("Delete selected", Icons.Default.Delete) {
                    openUri = null
                    action = LibraryAction.DELETE
                }
            } else {
                Column(Modifier.weight(1f)) {
                    Text("Recordings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (library.items.isNotEmpty()) {
                        val total = remember(library.items) { library.items.sumOf { it.bytes } }
                        Text(
                            "${library.items.size} saved  ·  ${Formatter.formatShortFileSize(context, total)}",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (library.items.isNotEmpty()) {
                    LibraryButton(
                        if (listing) "Grid view" else "List view",
                        if (listing) Mark.Tools.image else Icons.AutoMirrored.Filled.List,
                    ) { listing = !listing }
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        LibraryButton("Sort by ${order.label}", Mark.Settings.image) { expanded = true }
                        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                            LibraryOrder.entries.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.label) },
                                    trailingIcon = { if (order == item) Glyph(Mark.Check, tint = colors.secondary) },
                                    onClick = { order = item; expanded = false },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (copying) {
            Text("Saving a copy…", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.secondary)
        }
        if (library.items.isEmpty()) {
            EmptyLibrary(library, model::retry)
        } else {
            LazyVerticalGrid(
                columns = if (listing) GridCells.Fixed(1) else GridCells.Adaptive(154.dp),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 20.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (selectedItems.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                query, { query = it }, Modifier.weight(1f), singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                placeholder = { Text("Search recordings", maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.Search, null) },
                                trailingIcon = if (query.isEmpty()) null else {
                                    { LibraryButton("Clear search", Icons.Default.Close) { query = "" } }
                                },
                                colors = kaptureInputColors(),
                            )
                            IconToggleButton(
                                favorites, { favorites = it },
                                Modifier.background(if (favorites) colors.secondaryContainer else colors.surface, MaterialTheme.shapes.medium),
                            ) {
                                Icon(
                                    if (favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    "Favorites only", tint = if (favorites) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            if (favorites && query.isEmpty()) "Mark a recording as a favorite to find it here."
                            else "No recordings match your search.",
                            Modifier.padding(12.dp), color = colors.onSurfaceVariant,
                        )
                    }
                }
                items(visible, key = { it.uri }) { clip ->
                    val picked = clip.uri in selection
                    fun toggle() {
                        selection = if (picked) selection - clip.uri else selection + clip.uri
                    }
                    RecordingTile(clip, listing, picked, selectedItems.isNotEmpty(), copying) { request ->
                        when (request) {
                            LibraryAction.SELECT -> toggle()
                            LibraryAction.SHARE -> share(context, listOf(clip))
                            LibraryAction.FAVORITE -> model.favorite(clip)
                            LibraryAction.COPY -> {
                                copyUri = clip.uri
                                save.launch(clip.filename)
                            }
                            else -> { openUri = clip.uri; action = request }
                        }
                    }
                }
            }
        }
    }
    val dismiss = { action = null }
    when (val request = action) {
        LibraryAction.PLAY -> if (open != null) Playback(open, dismiss)
        LibraryAction.DETAILS -> if (open != null) DetailsDialog(open, model, dismiss)
        LibraryAction.RENAME, LibraryAction.MOVE -> if (open != null) {
            NameDialog(open, request, dismiss) { name ->
                if (request == LibraryAction.RENAME) model.rename(open, name) else model.move(open, name)
                dismiss()
            }
        }
        LibraryAction.DELETE -> {
            val targets = if (openUri == null) selectedItems else listOfNotNull(open)
            if (targets.isNotEmpty()) DeleteDialog(targets, dismiss) {
                model.delete(targets)
                selection = emptyList()
                dismiss()
            }
        }
        else -> Unit
    }
}

@Composable
private fun LibraryButton(label: String, icon: ImageVector, click: () -> Unit) {
    IconButton(click) { Icon(icon, label, Modifier.size(22.dp)) }
}

@Composable
private fun RecordingTile(
    clip: Recording,
    listing: Boolean,
    picked: Boolean,
    selecting: Boolean,
    copying: Boolean,
    request: (LibraryAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val select = { request(LibraryAction.SELECT) }
    val shape = MaterialTheme.shapes.medium
    val modifier = Modifier.fillMaxWidth().clip(shape).background(colors.surface)
        .border(if (picked) 2.dp else 1.dp, if (picked) colors.secondary else colors.outline, shape)
        .semantics { if (selecting) selected = picked }
        .combinedClickable(
            role = Role.Button, onLongClickLabel = "Select recording", onLongClick = select,
            onClickLabel = if (selecting) "Toggle selection" else "Play recording",
            onClick = { request(if (selecting) LibraryAction.SELECT else LibraryAction.PLAY) },
        )
    val info: @Composable RowScope.() -> Unit = {
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 9.dp, bottom = 10.dp)) {
            Text(clip.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                Formatter.formatShortFileSize(context, clip.bytes), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            if (listing) Text(
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(clip.createdMs)),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (selecting) {
            Checkbox(
                picked, { select() },
                colors = CheckboxDefaults.colors(checkedColor = colors.secondary, checkmarkColor = colors.onSecondary),
            )
        } else {
            Box {
                LibraryButton("Actions for ${clip.title}", Icons.Default.MoreVert) { menu = true }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    LibraryAction.entries.forEach { action ->
                        val label = if (action == LibraryAction.FAVORITE && clip.favorite) "Unfavorite" else action.label
                        DropdownMenuItem(
                            text = { Text(label, color = if (action == LibraryAction.DELETE) colors.error else colors.onSurface) },
                            enabled = action != LibraryAction.COPY || !copying,
                            onClick = { menu = false; request(action) },
                        )
                    }
                }
            }
        }
    }
    if (listing) {
        Row(modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            PreviewFrame(clip, Modifier.size(100.dp, 76.dp).clip(RoundedCornerShape(13.dp)))
            info()
        }
    } else {
        Column(modifier) {
            PreviewFrame(clip, Modifier.fillMaxWidth().aspectRatio(1.55f))
            Row(verticalAlignment = Alignment.CenterVertically, content = info)
        }
    }
}
