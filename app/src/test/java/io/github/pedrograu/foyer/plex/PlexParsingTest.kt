package io.github.pedrograu.foyer.plex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlexParsingTest {

    @Test
    fun pinTokenIsNullUntilApproved() {
        assertNull(PlexParsing.pinToken("""{"id":1,"code":"ABCD","authToken":null}"""))
        assertEquals("tok", PlexParsing.pinToken("""{"id":1,"code":"ABCD","authToken":"tok"}"""))
    }

    @Test
    fun parsesPin() {
        val pin = PlexParsing.pin("""{"id":42,"code":"WXYZ","authToken":null}""")
        assertEquals(42L, pin.id)
        assertEquals("WXYZ", pin.code)
    }

    @Test
    fun keepsOnlyServersAndOnlyHttpsNonRelayConnections() {
        val json = """
            [
              {"name":"Phone","provides":"client,player","clientIdentifier":"p1","connections":[]},
              {"name":"NAS","provides":"server","clientIdentifier":"m1","owned":true,"accessToken":"t",
               "connections":[
                 {"protocol":"http","uri":"http://192.168.1.5:32400","local":true,"relay":false},
                 {"protocol":"https","uri":"https://remote.plex.direct:32400","local":false,"relay":false},
                 {"protocol":"https","uri":"https://relay.plex.direct:8443","local":false,"relay":true},
                 {"protocol":"https","uri":"https://192-168-1-5.abc.plex.direct:32400","local":true,"relay":false}
               ]}
            ]
        """.trimIndent()

        val servers = PlexParsing.servers(json)
        assertEquals(1, servers.size)
        assertTrue(servers[0].owned)

        val order = PlexParsing.connectionOrder(servers[0]).map { it.uri }
        assertEquals(
            listOf("https://192-168-1-5.abc.plex.direct:32400", "https://remote.plex.direct:32400"),
            order,
        )
    }

    @Test
    fun offersOwnServersFirstThenSharedOnesByName() {
        fun server(name: String, owned: Boolean) = PlexServer(name, name, owned, null, emptyList())
        val ordered = PlexParsing.serverOrder(
            listOf(server("zoe", false), server("Home", true), server("ana", false), server("Attic", true)),
        )
        assertEquals(listOf("Attic", "Home", "ana", "zoe"), ordered.map { it.name })
    }

    @Test
    fun releaseDates() {
        val json = """
            {"MediaContainer":{"Metadata":[
              {"ratingKey":"10","type":"episode","title":"Pilot","grandparentRatingKey":"1","originallyAvailableAt":"2026-11-14"},
              {"ratingKey":"11","type":"movie","title":"Film","originallyAvailableAt":"2024-03-01T00:00:00Z"},
              {"ratingKey":"12","type":"movie","title":"Undated"}
            ]}}
        """.trimIndent()

        val items = PlexParsing.items(json)
        assertEquals("2026-11-14", items[0].releasedAt)
        assertEquals("1", items[0].showKey)
        assertEquals("2024-03-01", items[1].releasedAt)
        assertNull(items[2].releasedAt)
    }

    @Test
    fun episodesShowTheShowPosterAndEpisodeLabel() {
        val json = """
            {"MediaContainer":{"Metadata":[
              {"ratingKey":"10","type":"episode","title":"Pilot","grandparentTitle":"Show",
               "grandparentThumb":"/library/metadata/1/thumb/9","thumb":"/ep.jpg",
               "parentIndex":1,"index":2,"duration":1000,"viewOffset":250},
              {"ratingKey":"11","type":"movie","title":"Film","year":2024,"thumb":"/m.jpg"}
            ]}}
        """.trimIndent()

        val items = PlexParsing.items(json)
        assertEquals("Pilot", items[0].episodeTitle)
        assertEquals("Show", items[0].title)
        assertEquals("S1 · E2  Pilot", items[0].subtitle)
        assertEquals("/library/metadata/1/thumb/9", items[0].posterPath)
        assertEquals(0.25f, items[0].progress!!, 0.001f)

        assertEquals("Film", items[1].title)
        assertEquals("2024", items[1].subtitle)
        assertNull(items[1].progress)
    }

    @Test
    fun heroFieldsPreferTheShowArtForEpisodes() {
        val json = """
            {"MediaContainer":{"Metadata":[
              {"ratingKey":"20","type":"episode","title":"Ep","grandparentTitle":"Show",
               "art":"/ep-art","grandparentArt":"/show-art","summary":"Things happen.",
               "contentRating":"TV-14","audienceRating":8.1,"duration":2880000},
              {"ratingKey":"21","type":"movie","title":"Film","art":"/film-art","rating":6.5}
            ]}}
        """.trimIndent()

        val items = PlexParsing.items(json)
        assertEquals("/show-art", items[0].artPath)
        assertEquals("Things happen.", items[0].summary)
        assertEquals("TV-14", items[0].contentRating)
        assertEquals(8.1f, items[0].rating!!, 0.001f)
        assertEquals(2_880_000L, items[0].durationMs)

        assertEquals("/film-art", items[1].artPath)
        assertEquals(6.5f, items[1].rating!!, 0.001f)
        assertNull(items[1].summary)
    }

    @Test
    fun logosAndEpisodeStills() {
        val json = """
            {"MediaContainer":{"Metadata":[
              {"ratingKey":"30","type":"movie","title":"Film",
               "Image":[{"type":"coverPoster","url":"/p"},{"type":"clearLogo","url":"/library/metadata/30/clearLogo/5"}]},
              {"ratingKey":"31","type":"episode","title":"Ep","grandparentTitle":"Show","grandparentRatingKey":"7",
               "thumb":"/library/metadata/31/thumb/9","grandparentThumb":"/show-poster"},
              {"ratingKey":"32","type":"movie","title":"No logo"}
            ]}}
        """.trimIndent()

        val items = PlexParsing.items(json)
        assertEquals("/library/metadata/30/clearLogo/5", items[0].logoPath)
        // Episodes don't carry their show's logo; the show's key is kept to look it up.
        assertNull(items[1].logoPath)
        assertEquals("7", items[1].showKey)
        assertEquals("/library/metadata/31/thumb/9", items[1].stillPath)
        assertEquals("/show-poster", items[1].posterPath)
        assertNull(items[2].logoPath)
        assertNull(items[2].stillPath)
    }

    @Test
    fun logoUrlsKeepTransparency() {
        val url = PlexImages.logo("https://h:32400", "/library/metadata/30/clearLogo/5")!!
        assertTrue(url.contains("format=png"))
        assertTrue(!url.contains("minSize"))
    }

    @Test
    fun imageUrlsAreResizedAndTokenFree() {
        val url = PlexImages.backdrop("https://1-2-3-4.abc.plex.direct:32400/", "/library/metadata/1/art/2")!!
        assertTrue(url.startsWith("https://1-2-3-4.abc.plex.direct:32400/photo/:/transcode?"))
        assertTrue(url.contains("width=1920") && url.contains("height=1080"))
        assertTrue(url.contains("url=%2Flibrary%2Fmetadata%2F1%2Fart%2F2"))
        assertTrue(!url.contains("Token", ignoreCase = true))
        assertNull(PlexImages.card(null, "/x"))
        assertNull(PlexImages.card("https://h", null))
    }

    @Test
    fun resumePointInSeconds() {
        val item = PlexItem(ratingKey = "1", type = "movie", title = "Film", subtitle = null, posterPath = null,
            durationMs = 6_000_000L, progress = 0.25f)
        assertEquals(1500L, PlexIntents.resumeSeconds(item))
        assertNull(PlexIntents.resumeSeconds(item.copy(progress = null)))
        assertNull(PlexIntents.resumeSeconds(item.copy(durationMs = null)))
    }

    @Test
    fun keepsOnlyMovieAndShowLibraries() {
        val json = """
            {"MediaContainer":{"Directory":[
              {"key":"1","type":"movie","title":"Películas"},
              {"key":"2","type":"show","title":"Series"},
              {"key":"3","type":"artist","title":"Music"}
            ]}}
        """.trimIndent()
        assertEquals(
            listOf(PlexSection("1", "movie", "Películas"), PlexSection("2", "show", "Series")),
            PlexParsing.sections(json),
        )
    }

    @Test
    fun savedLibraryListReadsBack() {
        val sections = listOf(PlexSection("1", "movie", "Películas"), PlexSection("7", "show", "Anime"))
        assertEquals(sections, PlexParsing.sections(PlexParsing.encodeSections(sections)))
    }

    @Test
    fun readsSortTitleAndAddedAt() {
        val json = """{"MediaContainer":{"Metadata":[{"ratingKey":"5","type":"show","title":"The Office","titleSort":"Office, The","addedAt":1700000000}]}}"""
        val item = PlexParsing.items(json).single()
        assertEquals("Office, The", item.sortTitle)
        assertEquals(1_700_000_000L, item.addedAt)
    }

    @Test
    fun watchedSeasonsAndEpisodes() {
        val json = """
            {"MediaContainer":{"Metadata":[
              {"ratingKey":"1","type":"season","title":"Season 1","index":1,"leafCount":10,"viewedLeafCount":10},
              {"ratingKey":"2","type":"season","title":"Season 2","index":2,"leafCount":10,"viewedLeafCount":3},
              {"ratingKey":"3","type":"episode","title":"Ep","index":5,"parentIndex":2,"parentRatingKey":"2","viewCount":1},
              {"ratingKey":"4","type":"episode","title":"Ep","index":6,"parentIndex":2,"parentRatingKey":"2"}
            ]}}
        """.trimIndent()
        val items = PlexParsing.items(json)
        assertEquals(listOf(true, false, true, false), items.map { it.watched })
        assertEquals(listOf(1, 2, 5, 6), items.map { it.index })
        assertEquals("2", items[2].seasonKey)
    }

    @Test
    fun nextEpisodeOfAShow() {
        val json = """
            {"MediaContainer":{"Metadata":[{"ratingKey":"7","type":"show","title":"Show",
              "OnDeck":{"Metadata":[{"ratingKey":"70","type":"episode","title":"Next","grandparentTitle":"Show",
                "parentIndex":2,"index":5,"parentRatingKey":"72","duration":1000,"viewOffset":400}]}}]}}
        """.trimIndent()
        val next = PlexParsing.onDeck(json)!!
        assertEquals("70", next.ratingKey)
        assertEquals("72", next.seasonKey)
        assertEquals(0.4f, next.progress!!, 0.001f)
        assertNull(PlexParsing.onDeck("""{"MediaContainer":{"Metadata":[{"ratingKey":"7","type":"show","title":"Show"}]}}"""))
    }

    @Test
    fun searchKeepsMoviesAndShowsOnly() {
        val json = """
            {"MediaContainer":{"Hub":[
              {"type":"movie","Metadata":[{"ratingKey":"1","type":"movie","title":"Film"}]},
              {"type":"actor","Metadata":[{"ratingKey":"9","type":"person","title":"Someone"}]},
              {"type":"show","Metadata":[{"ratingKey":"2","type":"show","title":"Show"},{"ratingKey":"1","type":"movie","title":"Film"}]},
              {"type":"episode"}
            ]}}
        """.trimIndent()
        assertEquals(listOf("1", "2"), PlexParsing.searchResults(json).map { it.ratingKey })
        assertTrue(PlexParsing.searchResults("""{"MediaContainer":{}}""").isEmpty())
    }

    @Test
    fun emptyContainerGivesNoItems() {
        assertTrue(PlexParsing.items("""{"MediaContainer":{"size":0}}""").isEmpty())
    }

    @Test
    fun otherArtSkipsTheSelectedBackground() {
        val json = """
            {"MediaContainer":{"size":3,"Metadata":[
              {"key":"/library/metadata/7/file?url=metadata%3A%2F%2Fart%2Fa","selected":true},
              {"key":"https://image.tmdb.org/t/p/original/b.jpg","selected":false,"provider":"tmdb"},
              {"key":"https://image.tmdb.org/t/p/original/c.jpg","selected":false}
            ]}}
        """.trimIndent()
        assertEquals("https://image.tmdb.org/t/p/original/b.jpg", PlexParsing.otherArt(json))
    }

    @Test
    fun otherArtPrefersTvdbBackgrounds() {
        val json = """
            {"MediaContainer":{"Metadata":[
              {"key":"/selected","selected":true,"provider":"tvdb"},
              {"key":"https://image.tmdb.org/t/p/original/promo.jpg","selected":false,"provider":"tmdb"},
              {"key":"https://metadata-static.plex.tv/e/x/clean.jpg","selected":false,"provider":"tvdb"}
            ]}}
        """.trimIndent()
        assertEquals("https://metadata-static.plex.tv/e/x/clean.jpg", PlexParsing.otherArt(json))
    }

    @Test
    fun otherArtReadsSelectedAsANumber() {
        val json = """{"MediaContainer":{"Metadata":[{"key":"/a","selected":1},{"key":"/b","selected":0}]}}"""
        assertEquals("/b", PlexParsing.otherArt(json))
    }

    @Test
    fun otherArtIsNullWithOnlyOneBackground() {
        assertNull(PlexParsing.otherArt("""{"MediaContainer":{"Metadata":[{"key":"/a","selected":true}]}}"""))
        assertNull(PlexParsing.otherArt("""{"MediaContainer":{"size":0}}"""))
    }
}
