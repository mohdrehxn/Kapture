package dev.kapture.x.library

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media as Video
import androidx.core.net.toUri
import androidx.room.Room
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.kapture.x.R
import java.io.IOException
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

interface RecordingRepository {
    val recordings: Flow<List<Recording>>
    suspend fun favorite(clip: Recording)
    suspend fun delete(clip: Recording)
    fun rename(clip: Recording, title: String)
    fun move(clip: Recording, folder: String)
    fun copy(clip: Recording, destination: Uri)
    fun tracks(clip: Recording): List<String>
}

/** Private pending row. Call publish only after MediaMuxer.stop and release. */
class PendingRecording internal constructor(
    private val resolver: ContentResolver,
    val uri: Uri,
    val descriptor: ParcelFileDescriptor,
) {
    private var closed = false

    @Synchronized
    fun publish(): Uri {
        check(!closed)
        try {
            // Query the completed container, not a byte count or the encoder configuration.
            descriptor.use { file ->
                inspect(file) { extractor ->
                    val video = (0 until extractor.trackCount).firstOrNull {
                        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
                    } ?: throw IOException("No video track")
                    extractor.selectTrack(video)
                    if (extractor.sampleTime < 0 || extractor.sampleSize <= 0) {
                        throw IOException("No encoded video frames")
                    }
                }
            }
            val values = ContentValues().apply { put(Video.IS_PENDING, 0) }
            if (resolver.update(uri, values, null, null) != 1) throw IOException("Could not save recording")
            closed = true
            return uri
        } catch (error: Exception) {
            discard()
            throw error
        }
    }

    @Synchronized
    fun discard() {
        if (closed) return
        closed = true
        runCatching { descriptor.close() }
        // If storage is disconnected, MediaStore expires pending rows automatically.
        runCatching { resolver.delete(uri, null, null) }
    }
}

private inline fun <T> inspect(file: ParcelFileDescriptor, read: (MediaExtractor) -> T): T {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.fileDescriptor)
        read(extractor)
    } finally {
        extractor.release()
    }
}

@Singleton
class RecordingStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : RecordingRepository {
    private val resolver = context.contentResolver
    private val videos = Video.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val brand get() = cleanSegment(context.getString(R.string.app_name))
    private val favorites by lazy {
        Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db").build().favorites()
    }

    private fun path(folder: String): String {
        val leaf = cleanSegment(folder)
        return Environment.DIRECTORY_MOVIES + "/" + brand + "/" + if (leaf.isEmpty()) "" else "$leaf/"
    }

    /** Synchronous. Invoke on the multimedia worker before initializing the muxer. */
    fun create(name: String = "", folder: String = ""): PendingRecording {
        val values = ContentValues().apply {
            put(Video.DISPLAY_NAME, outputName(name, brand, LocalDateTime.now()))
            put(Video.MIME_TYPE, "video/mp4")
            put(Video.RELATIVE_PATH, path(folder))
            put(Video.IS_PENDING, 1)
        }
        val uri = resolver.insert(videos, values) ?: throw IOException("Cannot create a video in Movies")
        try {
            val fd = resolver.openFileDescriptor(uri, "rw") ?: throw IOException("Cannot open video file")
            return PendingRecording(resolver, uri, fd)
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
    }

    // Observe external changes (including deletes in Gallery) only while a screen collects.
    private val changes = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(videos, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    override val recordings = combine(
        changes.map { query() },
        flow { emitAll(favorites.observe()) },
    ) { videos, stars ->
        val byUri = stars.associate { it.uri to it.createdMs }
        videos.map { it.copy(favorite = byUri[it.uri] == it.createdMs) }
    }.flowOn(Dispatchers.IO)

    private fun query(): List<Recording> {
        val columns = arrayOf(
            Video._ID, Video.DISPLAY_NAME, Video.RELATIVE_PATH, Video.DATE_ADDED,
            Video.DURATION, Video.SIZE, Video.WIDTH, Video.HEIGHT,
        )
        val selection = "${Video.OWNER_PACKAGE_NAME} = ? AND ${Video.IS_PENDING} = 0"
        return resolver.query(
            videos, columns, selection, arrayOf(context.packageName),
            "${Video.DATE_ADDED} DESC, ${Video._ID} DESC",
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Recording(
                            uri = ContentUris.withAppendedId(videos, cursor.getLong(0)).toString(),
                            filename = cursor.getString(1).orEmpty(),
                            path = cursor.getString(2).orEmpty(),
                            createdMs = cursor.getLong(3) * 1000,
                            durationMs = cursor.getLong(4),
                            bytes = cursor.getLong(5),
                            width = cursor.getInt(6),
                            height = cursor.getInt(7),
                        )
                    )
                }
            }
        } ?: throw IOException("Cannot read the media library")
    }

    override suspend fun favorite(clip: Recording) {
        if (clip.favorite) favorites.remove(clip.uri) else favorites.add(Favorite(clip.uri, clip.createdMs))
    }

    override suspend fun delete(clip: Recording) {
        check(resolver.delete(clip.uri.toUri(), null, null) == 1)
        favorites.remove(clip.uri)
    }

    override fun rename(clip: Recording, title: String) {
        val name = cleanSegment(title).removeSuffix(".mp4")
        require(name.isNotEmpty())
        update(clip, Video.DISPLAY_NAME, "$name.mp4")
    }

    override fun move(clip: Recording, folder: String) = update(clip, Video.RELATIVE_PATH, path(folder))

    private fun update(clip: Recording, column: String, value: String) {
        val values = ContentValues().apply { put(column, value) }
        check(resolver.update(clip.uri.toUri(), values, null, null) == 1)
    }

    override fun copy(clip: Recording, destination: Uri) {
        require(clip.uri != destination.toString())
        checkNotNull(resolver.openInputStream(clip.uri.toUri())).use { input ->
            checkNotNull(resolver.openOutputStream(destination, "w")).use { output ->
                val size = input.copyTo(output, 128 * 1024)
                check(size > 0 && (clip.bytes == 0L || size == clip.bytes))
            }
        }
    }

    override fun tracks(clip: Recording): List<String> =
        checkNotNull(resolver.openFileDescriptor(clip.uri.toUri(), "r")).use { file ->
            inspect(file) { extractor ->
                List(extractor.trackCount) { index ->
                    val format = extractor.getTrackFormat(index)
                    val mime = format.getString(MediaFormat.KEY_MIME)
                    val parts = mutableListOf(
                        when (mime) {
                            "video/avc" -> "H.264"
                            "video/hevc" -> "HEVC"
                            "audio/mp4a-latm" -> "AAC"
                            else -> mime.orEmpty()
                        }
                    )
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        parts += "${format.getNumber(MediaFormat.KEY_FRAME_RATE)} fps"
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        parts += "${format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)} ch"
                    }
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        parts += "${format.getInteger(MediaFormat.KEY_SAMPLE_RATE)} Hz"
                    }
                    parts.joinToString("  ·  ")
                }
            }
        }
}
