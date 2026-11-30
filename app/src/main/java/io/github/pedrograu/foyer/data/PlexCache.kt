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

    /** Every saved library and its rows (named by [Rows.library] and [Rows.section]). */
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

    /** Every saved show-page title (show, next episode, seasons, episodes), for [ShowPageCleanup]. */
    @Query(
        "SELECT row, ratingKey, updatedAt FROM row_items WHERE row LIKE 'show:%' OR row LIKE 'ondeck:%' " +
            "OR row LIKE 'seasons:%' OR row LIKE 'episodes:%'",
    )
    suspend fun showPageEntries(): List<ShowPageCleanup.Entry>

    /** The saved titles of the given rows, without their details. */
    @Query("SELECT row, ratingKey, updatedAt FROM row_items WHERE row IN (:rows)")
    suspend fun entries(rows: List<String>): List<ShowPageCleanup.Entry>

    @Query("DELETE FROM row_items WHERE row IN (:rows)")
    suspend fun deleteRows(rows: List<String>)

    /**
     * The card backgrounds already found for the given main backgrounds. A main background's
     * path changes when it is replaced on the server, so a stale match can't come back.
     */
    @Query("SELECT DISTINCT artPath, cardArtPath FROM row_items WHERE artPath IN (:artPaths) AND cardArtPath IS NOT NULL")
    suspend fun cardArts(artPaths: List<String>): List<CardArt>

    @Query("DELETE FROM row_items")
    suspend fun clear()
}

/** A main background and the other background shown on its cards. */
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
    /** Newest releases across every library, by release or air date. */
    const val RECENTLY_RELEASED = "recently_released"

    /** A whole Plex library, for its tab. */
    fun library(sectionKey: String) = "library:$sectionKey"

    /** A show page: the show itself, its next episode, its seasons, and a season's episodes. */
    fun show(showKey: String) = "show:$showKey"
    fun onDeck(showKey: String) = "ondeck:$showKey"
    fun seasons(showKey: String) = "seasons:$showKey"
    fun episodes(seasonKey: String) = "episodes:$seasonKey"

    /** The library key of a [library] row name, or null for other rows. */
    fun libraryKey(row: String): String? = row.removePrefix("library:").takeIf { row.startsWith("library:") }

    /** The rows above a library's A–Z grid. */
    enum class SectionRow(val prefix: String) { CONTINUE_WATCHING("libdeck:"), RECENTLY_ADDED("libadded:"), RECENTLY_RELEASED("libreleased:") }

    fun section(kind: SectionRow, sectionKey: String) = kind.prefix + sectionKey

    /** Which library row a [section] row name is, and for which library; null for other rows. */
    fun sectionRow(row: String): Pair<SectionRow, String>? =
        SectionRow.entries.firstOrNull { row.startsWith(it.prefix) }?.let { it to row.removePrefix(it.prefix) }

    /** Every row saved for a library, to forget them all when it is gone. */
    fun allForSection(sectionKey: String): List<String> = listOf(library(sectionKey)) + SectionRow.entries.map { section(it, sectionKey) }
}
