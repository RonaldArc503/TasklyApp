package com.ronaldcolocho.taskly.music

import com.ronaldcolocho.taskly.data.music.parseMusicCatalogSearch
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSearchMetadataTest {
    @Test fun mixedSearchAndVideoFilterKeepMusicalUploadsAndExcludeUnrelatedVideos() {
        val rows = listOf(
            row("song0000001", "Versión de álbum", "ATV"),
            row("official001", "Videoclip", "OMV"),
            row("lyric000001", "Pense em mim (Letra)", "UGC"),
            row("karaoke0001", "Pense em mim (Karaokê)", "UGC"),
            row("tutorial001", "Reacción al video musical oficial", "UGC"),
            row("lesson00001", "Tutorial de cover", "UGC"),
            row("vlog0000001", "Un día en el estudio", "UGC"),
            row("podcast0001", "Entrevista", "PODCAST_EPISODE"),
            row("unknown0001", "Sin clasificación", "UNKNOWN")
        ).joinToString(",")
        val json = """{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{
            "sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[$rows]}}]}
        }}}]}}}"""

        val summary = parseMusicCatalogSearch(json, MusicSearchCategory.ALL, cursor = null)
        assertEquals(listOf("Versión de álbum"), summary.tracks.map { it.name })
        assertEquals(listOf("Videoclip", "Pense em mim (Letra)", "Pense em mim (Karaokê)"), summary.videos.map { it.name })

        val filtered = parseMusicCatalogSearch(json, MusicSearchCategory.VIDEOS, cursor = null)
        assertTrue(filtered.tracks.isEmpty())
        assertEquals(summary.videos, filtered.videos)
    }

    private fun row(id: String, title: String, type: String) = """{"musicResponsiveListItemRenderer":{
        "playlistItemData":{"videoId":"$id"},
        "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title",
            "navigationEndpoint":{"watchEndpoint":{"videoId":"$id","watchEndpointMusicSupportedConfigs":{
                "watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_$type"}
            }}}}
        ]}}}]
    }}"""
}
