package com.ronaldcolocho.taskly.data.music

import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodGroup
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.domain.model.MusicMoodShelf
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource

internal const val MUSIC_MOOD_CATEGORY = "FEmusic_moods_and_genres_category"
internal val musicPlaylistBrowseId = Regex("VL[A-Za-z0-9_-]{1,128}")

internal fun parseMusicMoodGroups(json: String): List<MusicMoodGroup> = musicSections(json).mapNotNull { section ->
    val grid = section.obj("gridRenderer") ?: return@mapNotNull null
    val title = grid.obj("header")?.obj("gridHeaderRenderer")?.obj("title")?.text()
        ?.takeIf(String::isNotBlank) ?: return@mapNotNull null
    val options = grid.objects("items").mapNotNull { item ->
        val button = item.obj("musicNavigationButtonRenderer") ?: return@mapNotNull null
        val endpoint = button.obj("clickCommand")?.obj("browseEndpoint") ?: return@mapNotNull null
        if (endpoint.string("browseId") != MUSIC_MOOD_CATEGORY) return@mapNotNull null
        val params = endpoint.string("params")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val label = button.obj("buttonText")?.text()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        MusicMoodOption(label, params)
    }.distinctBy(MusicMoodOption::params)
    if (options.isEmpty()) null else MusicMoodGroup(title, options)
}

internal fun parseMusicMoodShelves(json: String): List<MusicMoodShelf> = musicSections(json).mapNotNull { section ->
    val carousel = section.obj("musicCarouselShelfRenderer")
    val grid = section.obj("gridRenderer")
    val header = carousel?.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")
        ?: grid?.obj("header")?.obj("gridHeaderRenderer")
    val title = header?.obj("title")?.text()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
    val rows = carousel?.objects("contents") ?: grid?.objects("items").orEmpty()
    val tracks = mutableListOf<MusicTrack>()
    val collections = mutableListOf<MusicMoodCollection>()
    for (row in rows) {
        val song = row.obj("musicResponsiveListItemRenderer")?.toMusicTrack()
        if (song != null) {
            tracks += song
            continue
        }
        val card = row.obj("musicTwoRowItemRenderer") ?: continue
        val endpoint = card.obj("navigationEndpoint") ?: continue
        val name = card.obj("title")?.text()?.takeIf(String::isNotBlank) ?: continue
        val byline = card.obj("subtitle")
        val thumbnail = card.thumbnailUrl()
        val browseId = endpoint.obj("browseEndpoint")?.string("browseId").orEmpty()
        val album = musicReleaseId.matches(browseId)
        if (album || musicPlaylistBrowseId.matches(browseId)) {
            collections += MusicMoodCollection(browseId, name, byline?.text().orEmpty(), thumbnail,
                albumArtist = if (album) byline.artistNames() else "")
            continue
        }
        val video = endpoint.obj("watchEndpoint")?.string("videoId")?.takeIf(musicVideoId::matches) ?: continue
        tracks += MusicTrack(OnlineMusicSource.trackId(video), OnlineMusicSource.reference(video), name,
            thumbnailUrl = thumbnail, artist = byline.artistNames())
    }
    if (tracks.isEmpty() && collections.isEmpty()) null
    else MusicMoodShelf(title, tracks.distinctBy(MusicTrack::id), collections.distinctBy(MusicMoodCollection::browseId))
}
