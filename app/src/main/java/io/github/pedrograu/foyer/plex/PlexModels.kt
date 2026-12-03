package io.github.pedrograu.foyer.plex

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

data class PlexSection(val key: String, val type: String, val title: String)

/** One title on the home screen. Image fields are server-relative paths, never full URLs. */
data class PlexItem(
    val ratingKey: String,
    val type: String,
    /** Show name for episodes and seasons, otherwise the title. */
    val title: String,
    /** "S1 · E2  Pilot", "Season 2" or the year. */
    val subtitle: String?,
    val episodeTitle: String? = null,
    val posterPath: String?,
    val artPath: String? = null,
    val logoPath: String? = null,
    /** Another background, so a card doesn't repeat the hero; for episodes and seasons, the show's. */
    val cardArtPath: String? = null,
    val stillPath: String? = null,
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
    val seasonKey: String? = null,
    val summary: String? = null,
    val year: Int? = null,
    val contentRating: String? = null,
    /** Audience or critic rating, 0–10. */
    val rating: Float? = null,
    val durationMs: Long? = null,
    /** Watch progress from 0 to 1, or null when not started. */
    val progress: Float?,
)
