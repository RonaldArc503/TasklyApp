package com.ronaldcolocho.taskly.music

import com.ronaldcolocho.taskly.data.music.parseMusicReleaseTracks
import com.ronaldcolocho.taskly.data.music.parseMusicReleases
import com.ronaldcolocho.taskly.domain.model.MusicRelease
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicReleaseMetadataTest {
    @Test fun catalogKeepsInternationalReleasesInOrderWithRealArtistCredits() {
        val cards = listOf(card("MPRE_first", "Nuevo álbum", "Artista Latino"),
            card("MPRE_second", "新しいシングル", "日本のアーティスト"),
            card("MPRE_first", "Duplicado", "Otro artista"), card("VL_not_album", "Otra lista", "Otro artista"))
        val json = """{
            "contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{
                "sectionListRenderer":{"contents":[{"gridRenderer":{"items":[${cards.joinToString()}]}}]}
            }}}]}}
        }"""

        val releases = parseMusicReleases(json)

        assertEquals(listOf("Nuevo álbum", "新しいシングル"), releases.map { it.title })
        assertEquals(listOf("Artista Latino", "日本のアーティスト"), releases.map { it.artist })
        assertEquals("https://example.test/large.jpg", releases.first().thumbnailUrl)
    }

    @Test fun albumUsesItsTrackShelfAndExcludesUnavailableRows() {
        val release = MusicRelease("MPRE_fixture", "Álbum", "Artista del álbum", "https://example.test/cover.jpg")
        val rows = listOf(track("LsTTClOD8AE", "Primera canción", artist("Cantante invitada")),
            track("CGvZ1xOz_Gk", "Segunda canción"), track("hYvK824FQK8", "No disponible", unavailable = true),
            track("invalid", "Sin identificador válido"))
        val json = """{
            "contents":{"twoColumnBrowseResultsRenderer":{"secondaryContents":{"sectionListRenderer":{"contents":[
                {"musicShelfRenderer":{"contents":[${rows.joinToString()}]}},
                {"musicShelfRenderer":{"contents":[${track("DXiXPhvYuNU", "Recomendación")}]}}
            ]}}}}
        }"""
        val songs = parseMusicReleaseTracks(json, release)

        assertEquals(listOf("Primera canción", "Segunda canción"), songs.map { it.name })
        assertEquals(listOf("Cantante invitada", release.artist), songs.map { it.artist })
        assertEquals(185, songs.first().durationSeconds)
        assertEquals("https://www.youtube.com/watch?v=LsTTClOD8AE", songs.first().url)
        assertEquals(release.thumbnailUrl, songs.first().thumbnailUrl)
    }

    private fun card(id: String, title: String, name: String) = """{"musicTwoRowItemRenderer":{
        "title":{"runs":[{"text":"$title"}]},
        "subtitle":{"runs":[{"text":"Single"},{"text":" · "},${artist(name)}]},
        "navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}},
        "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://example.test/small.jpg","height":120},{"url":"https://example.test/large.jpg","height":226}
        ]}}}
    }}"""

    private fun track(id: String, name: String, artistRun: String = "", unavailable: Boolean = false) =
        """{"musicResponsiveListItemRenderer":{
            "playlistItemData":{"videoId":"$id"},
            "musicItemRendererDisplayPolicy":"${if (unavailable) "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT" else ""}",
            "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$name"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[$artistRun]}}}
            ],
            "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:05"}]}}}]
        }}"""

    private fun artist(name: String) = """{"text":"$name","navigationEndpoint":{"browseEndpoint":{
        "browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}
    }}}"""
}
