package dev.kapture.x.library

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

// Dates guard against stale favorites after the platform rebuilds or reuses a media ID.
@Entity
internal data class Favorite(@PrimaryKey val uri: String, val createdMs: Long)

@Dao
internal interface Favorites {
    @Query("SELECT * FROM Favorite")
    fun observe(): Flow<List<Favorite>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(favorite: Favorite)

    @Query("DELETE FROM Favorite WHERE uri = :uri")
    suspend fun remove(uri: String)
}

@Database(entities = [Favorite::class], version = 1)
internal abstract class LibraryDatabase : RoomDatabase() {
    abstract fun favorites(): Favorites
}
