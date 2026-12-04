package com.ronaldcolocho.taskly.data.music

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodShelf
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource
import java.io.IOException

internal val musicArtistBrowseId = Regex("UC[A-Za-z0-9_-]{22}")
private const val titleWordSeparator = """[^\p{L}\p{M}\p{N}_]"""
private val musicUploadTitle = Regex(
    """(?:^|$titleWordSeparator)(?:letras?|lyrics?|karaok[eê]|cover|remix|mashup|cantando|singing|videoclip(?:e)?|music video|v[ií]deo musical|clipe oficial)(?:$|$titleWordSeparator)""",
    RegexOption.IGNORE_CASE
)
private val nonMusicUploadTitle = Regex(
    """(?:^|$titleWordSeparator)(?:reacci[oó]n(?:es)?|reacciona(?:ndo)?|reactions?|reagindo|tutoria(?:is|l(?:es|s)?)|podcasts?|entrevistas?|interviews?|backstage|an[aá]lisis|lessons?|reviews?|c[oó]mo tocar|how to play)(?:$|$titleWordSeparator)""",
    RegexOption.IGNORE_CASE
)

internal data class MusicCatalogCursor(val token: String, val visitorData: String?)

internal data class MusicCatalogSearchPage(
    val tracks: List<MusicTrack>,
    val videos: List<MusicTrack>,
    val entries: List<MusicMoodCollection>,
    val next: MusicCatalogCursor?
)

internal fun MusicMoodCollection.searchCategory(): MusicSearchCategory = when {
    musicArtistBrowseId.matches(browseId) -> MusicSearchCategory.ARTISTS
    musicReleaseId.matches(browseId) -> MusicSearchCategory.ALBUMS
    else -> MusicSearchCategory.PLAYLISTS
}

internal fun parseMusicCatalogSearch(
    json: String,
    category: MusicSearchCategory,
    cursor: MusicCatalogCursor?
): MusicCatalogSearchPage {
    val root = JsonParser.parseString(json).asJsonObject
    val continuationShelf = root.obj("continuationContents")?.obj("musicShelfContinuation")
    val actions = root.objects("onResponseReceivedActions") + root.objects("onResponseReceivedEndpoints")
    val continuationItems = actions.firstNotNullOfOrNull { it.obj("appendContinuationItemsAction") }
    val sections = if (cursor == null) {
        root.obj("contents")?.obj("tabbedSearchResultsRenderer")?.objects("tabs")
            ?.firstNotNullOfOrNull { it.obj("tabRenderer")?.obj("content")?.obj("sectionListRenderer") }
            ?.objects("contents") ?: throw IOException("Formato de búsqueda de YouTube Music no disponible")
    } else {
        if (continuationShelf == null && continuationItems == null) {
            throw IOException("No se recibió la siguiente página de búsqueda")
        }
        emptyList()
    }
    val playable = mutableListOf<Pair<MusicSearchCategory, MusicTrack>>()
    val entries = mutableListOf<MusicMoodCollection>()
    val includePlayable = category == MusicSearchCategory.ALL || category == MusicSearchCategory.VIDEOS
    val shelves = sections.mapNotNull { it.obj("musicShelfRenderer") } + listOfNotNull(continuationShelf)
    val rows = shelves.flatMap { it.objects("contents") } +
        sections.flatMap { it.obj("itemSectionRenderer")?.objects("contents").orEmpty() } +
        continuationItems?.objects("continuationItems").orEmpty()

    for (card in sections.mapNotNull { it.obj("musicCardShelfRenderer") }) {
        val title = card.obj("title")
        val subtitle = card.obj("subtitle")
        val endpoint = card.obj("onTap") ?: title?.objects("runs")?.firstNotNullOfOrNull { it.obj("navigationEndpoint") }
        val entry = catalogEntry(endpoint, title, subtitle, card.thumbnailUrl())
        if (entry != null) entries += entry
        if (includePlayable) {
            val watch = endpoint?.obj("watchEndpoint")
            val videoId = watch?.string("videoId")?.takeIf(musicVideoId::matches)
            val name = title?.text()?.takeIf(String::isNotBlank)
            if (videoId != null && name != null) {
                watch.musicVideoType().playableCategory(name, subtitle)?.let { kind ->
                    playable += kind to MusicTrack(
                        OnlineMusicSource.trackId(videoId), OnlineMusicSource.reference(videoId), name,
                        durationSeconds = subtitle.searchDuration(), thumbnailUrl = card.thumbnailUrl(),
                        artist = subtitle.artistNames(),
                        sourceChannel = if (kind == MusicSearchCategory.VIDEOS) subtitle.userChannelName() else ""
                    )
                }
            }
            val artist = entry?.takeIf { musicArtistBrowseId.matches(it.browseId) }?.title.orEmpty()
            card.objects("contents").forEach { row ->
                row.obj("musicResponsiveListItemRenderer")?.searchTrack(artist)?.let(playable::add)
            }
        }
    }

    for (item in rows) {
        val row = item.obj("musicResponsiveListItemRenderer") ?: continue
        val columns = row.objects("flexColumns").map {
            it.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")
        }
        val title = columns.firstOrNull()
        val endpoint = row.obj("navigationEndpoint") ?: title?.objects("runs")
            ?.firstNotNullOfOrNull { it.obj("navigationEndpoint") }
        val entry = catalogEntry(endpoint, title, columns.getOrNull(1), row.thumbnailUrl())
        if (entry != null) entries += entry
        else if (includePlayable) row.searchTrack()?.let(playable::add)
    }
    val token = rows.firstNotNullOfOrNull { it.obj("continuationItemRenderer")?.obj("continuationEndpoint")
        ?.obj("continuationCommand")?.string("token") }
        ?: shelves.firstNotNullOfOrNull { shelf ->
            shelf.objects("continuations").firstNotNullOfOrNull {
                it.obj("nextContinuationData")?.string("continuation")
            }
        }
    val visitorData = root.obj("responseContext")?.string("visitorData") ?: cursor?.visitorData
    return MusicCatalogSearchPage(
        tracks = if (category == MusicSearchCategory.ALL) playable.tracksOf(MusicSearchCategory.SONGS) else emptyList(),
        videos = playable.tracksOf(MusicSearchCategory.VIDEOS),
        entries = entries.distinctBy(MusicMoodCollection::browseId)
            .filter { category == MusicSearchCategory.ALL || it.searchCategory() == category },
        next = token?.takeIf { it.isNotBlank() && it != cursor?.token }?.let { MusicCatalogCursor(it, visitorData) }
    )
}

internal fun parseMusicArtist(json: String, artist: MusicMoodCollection): List<MusicMoodShelf> {
    val songs = parseMusicCollectionTracks(json, "musicShelfRenderer", artist.thumbnailUrl, artist.title)
    val albums = parseMusicMoodShelves(json).flatMap { it.collections }
        .filter { musicReleaseId.matches(it.browseId) }.distinctBy(MusicMoodCollection::browseId)
    return listOf(
        MusicMoodShelf("Canciones más escuchadas", songs, emptyList()),
        MusicMoodShelf("Álbumes y sencillos", emptyList(), albums)
    ).filter { it.tracks.isNotEmpty() || it.collections.isNotEmpty() }
}

private fun catalogEntry(endpoint: JsonObject?, title: JsonObject?, subtitle: JsonObject?, cover: String): MusicMoodCollection? {
    val browse = endpoint?.obj("browseEndpoint") ?: return null
    val id = browse.string("browseId") ?: return null
    val name = title?.text()?.takeIf(String::isNotBlank) ?: return null
    val pageType = browse.obj("browseEndpointContextSupportedConfigs")?.obj("browseEndpointContextMusicConfig")
        ?.string("pageType")
    return when {
        musicArtistBrowseId.matches(id) && pageType == "MUSIC_PAGE_TYPE_ARTIST" ->
            MusicMoodCollection(id, name, subtitle?.text().orEmpty().ifBlank { "Artista" }, cover)
        musicReleaseId.matches(id) -> MusicMoodCollection(id, name, subtitle?.text().orEmpty(), cover, subtitle.artistNames())
        musicPlaylistBrowseId.matches(id) -> MusicMoodCollection(id, name, subtitle?.text().orEmpty(), cover)
        else -> null
    }
}

private fun JsonObject.searchTrack(artist: String = ""): Pair<MusicSearchCategory, MusicTrack>? {
    val columns = objects("flexColumns").map { it.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text") }
    val title = columns.firstOrNull() ?: return null
    val endpoints = title.objects("runs").mapNotNull { it.obj("navigationEndpoint") }
    val overlayEndpoint = obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")?.obj("content")
        ?.obj("musicPlayButtonRenderer")?.obj("playNavigationEndpoint")
    val category = (endpoints + listOfNotNull(obj("navigationEndpoint"), overlayEndpoint))
        .firstNotNullOfOrNull { it.obj("watchEndpoint").musicVideoType() }
        .playableCategory(title.text(), columns.getOrNull(1)) ?: return null
    val track = toMusicTrack(defaultArtist = artist) ?: return null
    return category to track.copy(
        durationSeconds = track.durationSeconds.takeIf { it > 0 }
            ?: columns.drop(1).firstNotNullOfOrNull { it.searchDuration().takeIf { duration -> duration > 0 } } ?: 0,
        sourceChannel = if (category == MusicSearchCategory.VIDEOS) columns.getOrNull(1).userChannelName() else ""
    )
}

private fun JsonObject?.userChannelName(): String = this?.objects("runs").orEmpty().firstNotNullOfOrNull { run ->
    val pageType = run.obj("navigationEndpoint")?.obj("browseEndpoint")
        ?.obj("browseEndpointContextSupportedConfigs")?.obj("browseEndpointContextMusicConfig")?.string("pageType")
    run.string("text")?.takeIf { pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" }
}.orEmpty()

private fun JsonObject?.searchDuration(): Int = this?.objects("runs").orEmpty().firstNotNullOfOrNull {
    durationSeconds(it.string("text").orEmpty()).takeIf { seconds -> seconds > 0 }
} ?: 0

private fun List<Pair<MusicSearchCategory, MusicTrack>>.tracksOf(category: MusicSearchCategory): List<MusicTrack> =
    mapNotNull { (kind, track) -> track.takeIf { kind == category } }.distinctBy(MusicTrack::id)

private fun JsonObject?.musicVideoType(): String? = this?.obj("watchEndpointMusicSupportedConfigs")
    ?.obj("watchEndpointMusicConfig")?.string("musicVideoType")

private fun String?.playableCategory(title: String, byline: JsonObject?): MusicSearchCategory? = when (this) {
    "MUSIC_VIDEO_TYPE_ATV" -> MusicSearchCategory.SONGS
    "MUSIC_VIDEO_TYPE_OMV" -> MusicSearchCategory.VIDEOS
    // shortcut: search rows do not identify which UGC uploads are musical; prefer a provider music role when available.
    "MUSIC_VIDEO_TYPE_UGC" -> MusicSearchCategory.VIDEOS.takeIf {
        !nonMusicUploadTitle.containsMatchIn(title) &&
            (musicUploadTitle.containsMatchIn(title) || byline.artistNames().isNotBlank())
    }
    else -> null
}
