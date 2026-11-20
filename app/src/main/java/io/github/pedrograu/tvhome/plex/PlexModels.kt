package io.github.pedrograu.tvhome.plex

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

/** One poster on the home screen. */
data class PlexItem(
    val ratingKey: String,
    val type: String,
    val title: String,
    val subtitle: String?,
    /** Server-relative image path such as `/library/metadata/123/thumb/456`. */
    val posterPath: String?,
    /** Watch progress from 0 to 1, or null when not started. */
    val progress: Float?,
)
