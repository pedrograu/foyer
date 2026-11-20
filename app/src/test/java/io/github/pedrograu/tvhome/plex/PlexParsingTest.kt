package io.github.pedrograu.tvhome.plex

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
        assertEquals("Show", items[0].title)
        assertEquals("S1 · E2  Pilot", items[0].subtitle)
        assertEquals("/library/metadata/1/thumb/9", items[0].posterPath)
        assertEquals(0.25f, items[0].progress!!, 0.001f)

        assertEquals("Film", items[1].title)
        assertEquals("2024", items[1].subtitle)
        assertNull(items[1].progress)
    }

    @Test
    fun emptyContainerGivesNoItems() {
        assertTrue(PlexParsing.items("""{"MediaContainer":{"size":0}}""").isEmpty())
    }
}
