package io.github.pedrograu.foyer.data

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
import io.github.pedrograu.foyer.plex.PlexItem
import kotlinx.coroutines.flow.Flow

/** Metadata only: no tokens, no full URLs. Wiped on sign-out. */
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
    val cardArtPath: String?,
    val sortTitle: String?,
    val addedAt: Long?,
    val releasedAt: String?,
    val showKey: String?,
    val watched: Boolean,
    val itemIndex: Int?,
    val seasonKey: String?,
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
        cardArtPath = cardArtPath,
        sortTitle = sortTitle,
        addedAt = addedAt,
        releasedAt = releasedAt,
        showKey = showKey,
        watched = watched,
        index = itemIndex,
        seasonKey = seasonKey,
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
            cardArtPath = item.cardArtPath,
            sortTitle = item.sortTitle,
            addedAt = item.addedAt,
            releasedAt = item.releasedAt,
            showKey = item.showKey,
            watched = item.watched,
            itemIndex = item.index,
            seasonKey = item.seasonKey,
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

    @Query("SELECT * FROM row_items WHERE row IN (:rows) ORDER BY row, position")
    fun observeRows(rows: List<String>): Flow<List<RowItemEntity>>

    @Query(
        "SELECT * FROM row_items WHERE row LIKE 'library:%' OR row LIKE 'libdeck:%' OR row LIKE 'libadded:%' " +
            "OR row LIKE 'libreleased:%' ORDER BY row, position",
    )
    fun observeLibraries(): Flow<List<RowItemEntity>>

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

    @Query(
        "SELECT row, ratingKey, updatedAt FROM row_items WHERE row LIKE 'show:%' OR row LIKE 'ondeck:%' " +
            "OR row LIKE 'seasons:%' OR row LIKE 'episodes:%'",
    )
    suspend fun showPageEntries(): List<ShowPageCleanup.Entry>

    @Query("SELECT row, ratingKey, updatedAt FROM row_items WHERE row IN (:rows)")
    suspend fun entries(rows: List<String>): List<ShowPageCleanup.Entry>

    @Query("DELETE FROM row_items WHERE row IN (:rows)")
    suspend fun deleteRows(rows: List<String>)

    /** A replaced background gets a new path, so a stale match can't come back. */
    @Query("SELECT DISTINCT artPath, cardArtPath FROM row_items WHERE artPath IN (:artPaths) AND cardArtPath IS NOT NULL")
    suspend fun cardArts(artPaths: List<String>): List<CardArt>

    @Query("DELETE FROM row_items")
    suspend fun clear()
}

data class CardArt(val artPath: String, val cardArtPath: String)

@Database(entities = [RowItemEntity::class], version = 7, exportSchema = false)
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
    const val RECENTLY_RELEASED = "recently_released"

    fun library(sectionKey: String) = "library:$sectionKey"

    fun show(showKey: String) = "show:$showKey"
    fun onDeck(showKey: String) = "ondeck:$showKey"
    fun seasons(showKey: String) = "seasons:$showKey"
    fun episodes(seasonKey: String) = "episodes:$seasonKey"

    fun libraryKey(row: String): String? = row.removePrefix("library:").takeIf { row.startsWith("library:") }

    enum class SectionRow(val prefix: String) { CONTINUE_WATCHING("libdeck:"), RECENTLY_ADDED("libadded:"), RECENTLY_RELEASED("libreleased:") }

    fun section(kind: SectionRow, sectionKey: String) = kind.prefix + sectionKey

    fun sectionRow(row: String): Pair<SectionRow, String>? =
        SectionRow.entries.firstOrNull { row.startsWith(it.prefix) }?.let { it to row.removePrefix(it.prefix) }

    fun allForSection(sectionKey: String): List<String> = listOf(library(sectionKey)) + SectionRow.entries.map { section(it, sectionKey) }
}
