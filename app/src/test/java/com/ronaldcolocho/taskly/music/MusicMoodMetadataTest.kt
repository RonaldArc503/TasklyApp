package com.ronaldcolocho.taskly.music

import com.ronaldcolocho.taskly.data.music.parseMusicMoodGroups
import com.ronaldcolocho.taskly.data.music.parseMusicMoodShelves
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicMoodMetadataTest {
    @Test fun optionsPreserveDifferentBrowseParametersAndRejectOtherDestinations() {
        val options = listOf(
            option("Calma", "opaque%3Dcalm"), option("Rock", "opaque%3Drock"), option("Duplicado", "opaque%3Drock"),
            option("Otra página", "other", browseId = "FEmusic_home")
        )
        val index = page("""{"gridRenderer":{"header":{"gridHeaderRenderer":{"title":{"simpleText":"Géneros"}}},
            "items":[${options.joinToString()}]}}""")

        val group = parseMusicMoodGroups(index).single()

        assertEquals("Géneros", group.title)
        assertEquals(listOf("Calma", "Rock"), group.options.map { it.title })
        assertEquals(listOf("opaque%3Dcalm", "opaque%3Drock"), group.options.map { it.params })
    }

    @Test fun collectionKeepsProviderSectionsAndRealTrackAndBrowseIds() {
        val tracks = """{"musicResponsiveListItemRenderer":{
            "playlistItemData":{"videoId":"LsTTClOD8AE"},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Canción"}]}}}]
        }}"""
        val video = """{"musicTwoRowItemRenderer":{
            "title":{"simpleText":"Vídeo"},"navigationEndpoint":{"watchEndpoint":{"videoId":"4jA-_g_iSY0"}}
        }}"""
        val playlist = card("Lista real", "VLPL_example")
        val album = card("Álbum real", "MPREb_example")
        val page = page(listOf(shelf("Canciones", tracks, tracks), shelf("Vídeos", video),
            shelf("Listas", playlist), shelf("Álbumes", album), shelf("Sin contenido", card("Omitir", "UC_artist")))
            .joinToString())

        val shelves = parseMusicMoodShelves(page)

        assertEquals(listOf("Canciones", "Vídeos", "Listas", "Álbumes"), shelves.map { it.title })
        assertEquals(listOf("youtube:LsTTClOD8AE"), shelves[0].tracks.map { it.id })
        assertEquals("youtube:4jA-_g_iSY0", shelves[1].tracks.single().id)
        assertEquals("VLPL_example", shelves[2].collections.single().browseId)
        assertEquals("MPREb_example", shelves[3].collections.single().browseId)
    }

    private fun page(sections: String) = """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
        {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[$sections]}}}}
    ]}}}"""

    private fun option(title: String, params: String, browseId: String = "FEmusic_moods_and_genres_category") =
        """{"musicNavigationButtonRenderer":{"buttonText":{"simpleText":"$title"},
            "clickCommand":{"browseEndpoint":{"browseId":"$browseId","params":"$params"}}}}"""

    private fun shelf(title: String, vararg items: String) = """{"musicCarouselShelfRenderer":{
        "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"simpleText":"$title"}}},
        "contents":[${items.joinToString()}]
    }}"""

    private fun card(title: String, id: String) = """{"musicTwoRowItemRenderer":{
        "title":{"simpleText":"$title"},"navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}}
    }}"""
}
