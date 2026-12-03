package io.github.pedrograu.foyer.plex

import org.json.JSONArray
import org.json.JSONObject

/** Pure JSON parsing for plex.tv and Plex Media Server responses (unit-tested). */
object PlexParsing {

    fun pin(json: String): PlexPin {
        val o = JSONObject(json)
        return PlexPin(id = o.getLong("id"), code = o.getString("code"))
    }

    /** Returns the account token once the user has entered the code, otherwise null. */
    fun pinToken(json: String): String? {
        val o = JSONObject(json)
        return o.optStringOrNull("authToken")
    }

    fun servers(json: String): List<PlexServer> {
        val array = JSONArray(json)
        return (0 until array.length()).map { array.getJSONObject(it) }
            .filter { it.optString("provides").split(",").contains("server") }
            .map { o ->
                val conns = o.optJSONArray("connections") ?: JSONArray()
                PlexServer(
                    name = o.optString("name", "Plex"),
                    machineId = o.getString("clientIdentifier"),
                    owned = o.optBoolean("owned", false),
                    accessToken = o.optStringOrNull("accessToken"),
                    connections = (0 until conns.length()).map { conns.getJSONObject(it) }.map { c ->
                        PlexConnection(
                            uri = c.getString("uri"),
                            protocol = c.optString("protocol"),
                            local = c.optBoolean("local", false),
                            relay = c.optBoolean("relay", false),
                        )
                    },
                )
            }
    }

    fun serverOrder(servers: List<PlexServer>): List<PlexServer> =
        servers.sortedWith(compareBy<PlexServer> { !it.owned }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    /**
     * Connections to try, best first. Only HTTPS is used, so the token is never sent in
     * clear text; relays are skipped because they are slow and bandwidth-limited.
     */
    fun connectionOrder(server: PlexServer): List<PlexConnection> =
        server.connections
            .filter { it.protocol == "https" && !it.relay && it.uri.startsWith("https://") }
            .sortedByDescending { it.local }

    /** The server's movie and TV libraries (other kinds, such as music, are left out). */
    fun sections(json: String): List<PlexSection> {
        val container = JSONObject(json).optJSONObject("MediaContainer") ?: return emptyList()
        val dirs = container.optJSONArray("Directory") ?: return emptyList()
        return (0 until dirs.length()).map { dirs.getJSONObject(it) }
            .map { PlexSection(it.optString("key"), it.optString("type"), it.optString("title")) }
            .filter { it.key.isNotBlank() && (it.type == "movie" || it.type == "show") }
    }

    /** Saves a library list in the same shape the server sends, so [sections] reads it back. */
    fun encodeSections(sections: List<PlexSection>): String {
        val dirs = JSONArray()
        sections.forEach { dirs.put(JSONObject().put("key", it.key).put("type", it.type).put("title", it.title)) }
        return JSONObject().put("MediaContainer", JSONObject().put("Directory", dirs)).toString()
    }

    /**
     * Search results from `/hubs/search`: the movies and shows hubs, in the server's order of
     * relevance. Other hubs (people, music, …) are left out.
     */
    fun searchResults(json: String): List<PlexItem> {
        val hubs = JSONObject(json).optJSONObject("MediaContainer")?.optJSONArray("Hub") ?: return emptyList()
        return (0 until hubs.length()).map { hubs.getJSONObject(it) }
            .filter { it.optString("type") == "movie" || it.optString("type") == "show" }
            .flatMap { hub ->
                val m = hub.optJSONArray("Metadata") ?: JSONArray()
                (0 until m.length()).map { item(m.getJSONObject(it)) }
            }
            .distinctBy { it.ratingKey }
    }

    fun items(json: String): List<PlexItem> {
        val container = JSONObject(json).optJSONObject("MediaContainer") ?: return emptyList()
        val metadata = container.optJSONArray("Metadata") ?: return emptyList()
        return (0 until metadata.length()).map { item(metadata.getJSONObject(it)) }
    }

    private fun item(o: JSONObject): PlexItem {
        val type = o.optString("type")
        val title = o.optString("title")
        val duration = o.optLong("duration", 0)
        val offset = o.optLong("viewOffset", 0)
        val progress = if (duration > 0 && offset > 0) (offset.toFloat() / duration).coerceIn(0f, 1f) else null
        val year = o.optInt("year", 0).takeIf { it > 0 }
        val rating = (o.optDouble("audienceRating").takeUnless { it.isNaN() }
            ?: o.optDouble("rating").takeUnless { it.isNaN() })?.toFloat()
        val logo = clearLogo(o)
        val common = PlexItem(
            ratingKey = o.getString("ratingKey"),
            type = type,
            title = title,
            subtitle = year?.toString(),
            posterPath = o.optStringOrNull("thumb"),
            artPath = o.optStringOrNull("art"),
            logoPath = logo,
            sortTitle = o.optStringOrNull("titleSort"),
            addedAt = o.optLong("addedAt", 0).takeIf { it > 0 },
            releasedAt = o.optStringOrNull("originallyAvailableAt")?.take(10),
            summary = o.optStringOrNull("summary"),
            year = year,
            contentRating = o.optStringOrNull("contentRating"),
            rating = rating,
            durationMs = duration.takeIf { it > 0 },
            progress = progress,
            watched = watched(o),
            index = o.optInt("index", -1).takeIf { it >= 0 },
        )

        return when (type) {
            "episode" -> common.copy(
                title = o.optStringOrNull("grandparentTitle") ?: title,
                subtitle = episodeLabel(o, title),
                episodeTitle = title,
                posterPath = o.optStringOrNull("grandparentThumb") ?: o.optStringOrNull("parentThumb")
                    ?: o.optStringOrNull("thumb"),
                artPath = o.optStringOrNull("grandparentArt") ?: o.optStringOrNull("art"),
                stillPath = o.optStringOrNull("thumb"),
                showKey = o.optStringOrNull("grandparentRatingKey"),
                seasonKey = o.optStringOrNull("parentRatingKey"),
            )
            "season" -> common.copy(
                title = o.optStringOrNull("parentTitle") ?: title,
                subtitle = title,
                posterPath = o.optStringOrNull("thumb") ?: o.optStringOrNull("parentThumb"),
                artPath = o.optStringOrNull("art") ?: o.optStringOrNull("parentArt"),
                summary = o.optStringOrNull("summary") ?: o.optStringOrNull("parentSummary"),
                showKey = o.optStringOrNull("parentRatingKey"),
                progress = null,
            )
            else -> common
        }
    }

    /** Movies and episodes: played at least once. Shows and seasons: every episode played. */
    private fun watched(o: JSONObject): Boolean {
        val leaves = o.optInt("leafCount", -1)
        return if (leaves > 0) o.optInt("viewedLeafCount", 0) >= leaves else o.optInt("viewCount", 0) > 0
    }

    /**
     * The episode to play next for a show, from `/library/metadata/<show>?includeOnDeck=1`:
     * the one in progress or the next unwatched one. Null when there is none (all watched, or
     * the server didn't say).
     */
    fun onDeck(json: String): PlexItem? {
        val show = JSONObject(json).optJSONObject("MediaContainer")?.optJSONArray("Metadata")?.optJSONObject(0) ?: return null
        val episode = show.optJSONObject("OnDeck")?.optJSONArray("Metadata")?.optJSONObject(0) ?: return null
        return item(episode)
    }

    /**
     * From `/library/metadata/<id>/arts`: a background that isn't the selected one, or null
     * when the title has only one. TheTVDB's backgrounds come first, as its rules keep text
     * off them; TMDB's can be promo art with the title on it, and nothing in the list says
     * which. Agent backgrounds the server hasn't downloaded are listed by their web address;
     * the server's photo transcoder fetches those itself.
     */
    fun otherArt(json: String): String? {
        val metadata = JSONObject(json).optJSONObject("MediaContainer")?.optJSONArray("Metadata") ?: return null
        val others = (0 until metadata.length()).map { metadata.getJSONObject(it) }
            .filter { !selected(it) && it.optStringOrNull("key") != null }
        return (others.firstOrNull { it.optString("provider") == "tvdb" } ?: others.firstOrNull())
            ?.optStringOrNull("key")
    }

    /** Servers send `selected` as true/false, or as 1/0. */
    private fun selected(o: JSONObject): Boolean = when (val v = o.opt("selected")) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> v == "1" || v.equals("true", ignoreCase = true)
        else -> false
    }

    /** The `clearLogo` entry of the item's `Image` list (newer servers list it there). */
    private fun clearLogo(o: JSONObject): String? {
        val images = o.optJSONArray("Image") ?: return null
        return (0 until images.length()).map { images.getJSONObject(it) }
            .firstOrNull { it.optString("type") == "clearLogo" }
            ?.optStringOrNull("url")
    }

    private fun episodeLabel(o: JSONObject, title: String): String {
        val season = o.optInt("parentIndex", -1)
        val episode = o.optInt("index", -1)
        return if (season >= 0 && episode >= 0) "S$season · E$episode  $title" else title
    }

    /** org.json returns the string "null" for JSON null; treat that and blanks as absent. */
    private fun JSONObject.optStringOrNull(name: String): String? =
        if (!has(name) || isNull(name)) null else optString(name).takeIf { it.isNotBlank() }
}
