package dev.kapture.x.library

import android.content.Context
import android.provider.MediaStore.Video.Media as Video
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = RecordingStore(context)

    @Test fun pendingDoesNotAppearInLibraryAndDiscardIsIdempotent() {
        val file = store.create("Visibility", "Test")
        try {
            val visible = runBlocking { withTimeout(10_000) { store.recordings.first() } }
            assertFalse(visible.any { it.uri == file.uri.toString() })
            assertTrue(file.descriptor.fileDescriptor.valid())
        } finally {
            file.discard()
            file.discard()
        }
        assertGone(file)
    }

    @Test fun noVideoTrackPreventsPublication() {
        val file = store.create("Invalid")
        try {
            assertTrue(runCatching { file.publish() }.isFailure)
            assertGone(file)
        } finally {
            file.discard()
        }
    }

    @Test fun favoritesUpsertAndRemove() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build()
        try {
            val dao = database.favorites()
            dao.add(Favorite("clip", 1L))
            dao.add(Favorite("clip", 2L))
            assertEquals(listOf(Favorite("clip", 2L)), dao.observe().first())
            dao.remove("clip")
            assertTrue(dao.observe().first().isEmpty())
        } finally {
            database.close()
        }
    }

    private fun assertGone(file: PendingRecording) {
        assertFalse(file.descriptor.fileDescriptor.valid())
        context.contentResolver.query(file.uri, arrayOf(Video._ID), null, null, null)?.use {
            assertFalse(it.moveToFirst())
        }
    }
}
