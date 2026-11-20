package io.github.pedrograu.tvhome.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import io.github.pedrograu.tvhome.plex.PlexItem
import kotlinx.coroutines.flow.Flow

/**
 * Local copy of the Plex rows, so the home screen draws instantly at start-up and still shows
 * your rows when the server is off. Holds metadata only (titles, summaries, image paths,
 * progress): no tokens, no full URLs. Lives in the app's private storage and is wiped on sign-out.
 */
@Entity(tableName = "row_items", primaryKeys = ["row", "ratingKey"])
data class RowItemEntity(
    val row: String,
    val position: Int,
    val ratingKey: String,
    val type: String,
    val title: String,
    val subtitle: String?,
    val episodeTitle: String?,
    val posterPath: String?,
    val artPath: String?,
    val logoPath: String?,
    val stillPath: String?,
    val summary: String?,
    val year: Int?,
    val contentRating: String?,
    val rating: Float?,
    val durationMs: Long?,
    val progress: Float?,
    val updatedAt: Long,
) {
    fun toItem() = PlexItem(
        ratingKey = ratingKey,
        type = type,
        title = title,
        subtitle = subtitle,
        episodeTitle = episodeTitle,
        posterPath = posterPath,
        artPath = artPath,
        logoPath = logoPath,
        stillPath = stillPath,
        summary = summary,
        year = year,
        contentRating = contentRating,
        rating = rating,
        durationMs = durationMs,
        progress = progress,
    )

    companion object {
        fun from(row: String, position: Int, item: PlexItem, now: Long) = RowItemEntity(
            row = row,
            position = position,
            ratingKey = item.ratingKey,
            type = item.type,
            title = item.title,
            subtitle = item.subtitle,
            episodeTitle = item.episodeTitle,
            posterPath = item.posterPath,
            artPath = item.artPath,
            logoPath = item.logoPath,
            stillPath = item.stillPath,
            summary = item.summary,
            year = item.year,
            contentRating = item.contentRating,
            rating = item.rating,
            durationMs = item.durationMs,
            progress = item.progress,
            updatedAt = now,
        )
    }
}

@Dao
interface RowDao {

    @Query("SELECT * FROM row_items ORDER BY row, position")
    fun observeAll(): Flow<List<RowItemEntity>>

    @Query("DELETE FROM row_items WHERE row = :row")
    suspend fun deleteRow(row: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<RowItemEntity>)

    /** Swaps a whole row in one transaction, so the screen never sees it half-written. */
    @Transaction
    suspend fun replaceRow(row: String, items: List<RowItemEntity>) {
        deleteRow(row)
        insertAll(items)
    }

    @Query("DELETE FROM row_items")
    suspend fun clear()
}

@Database(entities = [RowItemEntity::class], version = 2, exportSchema = false)
abstract class PlexCacheDb : RoomDatabase() {

    abstract fun rows(): RowDao

    companion object {
        @Volatile private var instance: PlexCacheDb? = null

        fun get(context: Context): PlexCacheDb =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, PlexCacheDb::class.java, "plex-cache.db")
                    // It's a cache: if the schema changes, rebuild it from the server.
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}

object Rows {
    const val CONTINUE_WATCHING = "continue_watching"
    const val RECENTLY_ADDED = "recently_added"
}
