package dev.kapture.x.library

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Module
@InstallIn(SingletonComponent::class)
internal interface LibraryBindings {
    @Binds fun repository(store: RecordingStore): RecordingRepository
}

internal data class LibraryState(
    val items: List<Recording> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

@HiltViewModel
internal class LibraryViewModel @Inject constructor(
    private val repository: RecordingRepository,
) : ViewModel() {
    private val refresh = MutableStateFlow(0)
    private val notices = Channel<String>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()
    val copying = MutableStateFlow(false)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val state = refresh.flatMapLatest {
        repository.recordings.map { LibraryState(items = it) }.catch { emit(LibraryState(failed = true)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), LibraryState(loading = true))

    fun retry() { refresh.value++ }

    private fun change(
        failure: String,
        success: String? = null,
        work: suspend RecordingRepository.() -> Unit,
    ) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { work(repository) }
                if (success != null) notices.send(success)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                notices.send(failure)
            } finally {
                retry()
            }
        }
    }

    fun favorite(clip: Recording) = change("Couldn’t update favorites") { this.favorite(clip) }
    fun rename(clip: Recording, title: String) = change("Couldn’t rename this recording") { this.rename(clip, title) }
    fun move(clip: Recording, folder: String) = change("Couldn’t move this recording", "Recording moved") {
        this.move(clip, folder)
    }

    fun delete(clips: List<Recording>) = change("Some recordings could not be deleted") {
        clips.forEach { this.delete(it) }
    }

    fun copy(clip: Recording, uri: Uri) {
        if (!copying.compareAndSet(false, true)) return
        change("Couldn’t finish the copy. The original is safe.", "Copy saved") {
            try {
                this.copy(clip, uri)
            } finally {
                copying.value = false
            }
        }
    }

    suspend fun details(clip: Recording) = withContext(Dispatchers.IO) {
        try {
            repository.tracks(clip)
        } catch (_: Exception) {
            listOf("Track information unavailable")
        }
    }
}

internal fun share(context: Context, clips: List<Recording>) {
    if (clips.isEmpty()) return
    val uris = clips.mapTo(ArrayList()) { it.uri.toUri() }
    val intent = Intent().apply {
        type = "video/mp4"
        if (uris.size == 1) {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            action = Intent.ACTION_SEND_MULTIPLE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        clipData = ClipData.newRawUri(null, uris.first()).also { data ->
            uris.drop(1).forEach { data.addItem(ClipData.Item(it)) }
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Share recordings"))
    } catch (_: Exception) {
        Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
    }
}
