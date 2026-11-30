package io.github.pedrograu.foyer.plex

/** A sign-in PIN from plex.tv. The user types [code] at plex.tv/link. */
data class PlexPin(val id: Long, val code: String)

data class PlexConnection(
    val uri: String,
    val protocol: String,
    val local: Boolean,
    val relay: Boolean,
)

data class PlexServer(
    val name: String,
    val machineId: String,
    val owned: Boolean,
    /** Token scoped to this server. Secret: never log or display it. */
    val accessToken: String?,
    val connections: List<PlexConnection>,
)

/** A library on the server: its id, kind ("movie" or "show") and name. */
data class PlexSection(val key: String, val type: String, val title: String)

/** One title on the home screen. Image fields are server-relative paths, never full URLs. */
data class PlexItem(
    val ratingKey: String,
    val type: String,
    /** Show name for episodes and seasons, otherwise the title. */
    val title: String,
    /** "S1 · E2  Pilot", "Season 2" or the year. */
    val subtitle: String?,
    /** Episode title, when [type] is an episode. */
    val episodeTitle: String? = null,
    /** Portrait poster, e.g. `/library/metadata/123/thumb/456`. */
    val posterPath: String?,
    /** Wide background art for the hero area. */
    val artPath: String? = null,
    /** The title's logo (a transparent PNG), for shows and movies that have one. */
    val logoPath: String? = null,
    /**
     * Another of the title's backgrounds (for episodes and seasons, the show's), so a row card
     * doesn't repeat the hero background behind it. Read from `/arts`; null when there is none.
     */
    val cardArtPath: String? = null,
    /** An episode's own 16:9 still frame. */
    val stillPath: String? = null,
    /** For episodes and seasons, the show's ratingKey (to open the show, and look up its logo). */
    val showKey: String? = null,
    /** The title used for A–Z order ("Office, The"), when it differs from [title]. */
    val sortTitle: String? = null,
    /** When it was added to the library, in seconds since 1970. */
    val addedAt: Long? = null,
    /** When it was first released or aired, as "YYYY-MM-DD". */
    val releasedAt: String? = null,
    /** Fully watched (a movie or episode played to the end; every episode of a season or show). */
    val watched: Boolean = false,
    /** A season's or episode's number (season 0 is "Specials"). */
    val index: Int? = null,
    /** For episodes, their season's ratingKey. */
    val seasonKey: String? = null,
    val summary: String? = null,
    val year: Int? = null,
    /** Age rating such as "PG-13" or "TV-MA". */
    val contentRating: String? = null,
    /** Audience or critic rating, 0–10. */
    val rating: Float? = null,
    val durationMs: Long? = null,
    /** Watch progress from 0 to 1, or null when not started. */
    val progress: Float?,
)
