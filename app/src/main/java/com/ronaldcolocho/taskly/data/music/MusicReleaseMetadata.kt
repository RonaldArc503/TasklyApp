package com.ronaldcolocho.taskly.data.music

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.ronaldcolocho.taskly.domain.model.MusicRelease
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource
import java.io.IOException

internal val musicReleaseId = Regex("MPRE[A-Za-z0-9_-]{1,96}")
internal val musicVideoId = Regex("[A-Za-z0-9_-]{11}")

internal fun parseMusicReleases(json: String): List<MusicRelease> = musicSections(json).asSequence()
    .flatMap { section ->
        section.obj("gridRenderer")?.objects("items").orEmpty().asSequence()
    }
    .mapNotNull { item ->
        val card = item.obj("musicTwoRowItemRenderer") ?: return@mapNotNull null
        val id = card.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
            ?.takeIf(musicReleaseId::matches) ?: return@mapNotNull null
        val title = card.obj("title")?.text()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        MusicRelease(id, title, card.obj("subtitle")?.artistNames().orEmpty(), card.thumbnailUrl())
    }
    .distinctBy(MusicRelease::browseId)
    .toList()

internal fun parseMusicReleaseTracks(json: String, release: MusicRelease): List<MusicTrack> =
    parseMusicCollectionTracks(json, "musicShelfRenderer", release.thumbnailUrl, release.artist)

internal fun parseMusicCollectionTracks(
    json: String, shelfKey: String, thumbnail: String, artist: String
): List<MusicTrack> {
    // Later shelves can contain recommendations rather than tracks from the collection.
    val shelf = musicSections(json).firstNotNullOfOrNull { it.obj(shelfKey) } ?: return emptyList()
    return shelf.objects("contents").mapNotNull {
        it.obj("musicResponsiveListItemRenderer")?.toMusicTrack(thumbnail, artist)
    }.distinctBy(MusicTrack::id)
}

internal data class MusicPlaylistPage(
    val tracks: List<MusicTrack>, val continuation: String?, val visitorData: String?
)

internal fun parseMusicPlaylistPage(json: String, thumbnail: String, firstPage: Boolean): MusicPlaylistPage {
    val root = JsonParser.parseString(json).asJsonObject
    val shelf = if (firstPage) musicSections(json).firstNotNullOfOrNull { it.obj("musicPlaylistShelfRenderer") }
        else root.obj("continuationContents")?.obj("musicPlaylistShelfContinuation")
    val items = shelf?.objects("contents") ?: if (firstPage) {
        throw IOException("La lista no está disponible en YouTube Music")
    } else {
        val actions = root.objects("onResponseReceivedActions") + root.objects("onResponseReceivedEndpoints")
        actions.firstNotNullOfOrNull { it.obj("appendContinuationItemsAction") }?.objects("continuationItems")
            ?: throw IOException("No se recibió la siguiente página de la lista")
    }
    val next = items.firstNotNullOfOrNull { it.obj("continuationItemRenderer")?.obj("continuationEndpoint")
        ?.obj("continuationCommand")?.string("token") }
        ?: shelf?.objects("continuations")?.firstNotNullOfOrNull {
            it.obj("nextContinuationData")?.string("continuation")
        }
    return MusicPlaylistPage(items.mapNotNull { it.obj("musicResponsiveListItemRenderer")?.toMusicTrack(thumbnail) },
        next, root.obj("responseContext")?.string("visitorData"))
}

internal fun JsonObject.toMusicTrack(defaultThumbnail: String = "", defaultArtist: String = ""): MusicTrack? {
    if (string("musicItemRendererDisplayPolicy") == "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT") return null
    val columns = objects("flexColumns")
    val title = columns.firstOrNull()?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")
    val name = title?.text()?.takeIf(String::isNotBlank) ?: return null
    val id = (obj("playlistItemData")?.string("videoId") ?: title.objects("runs").firstNotNullOfOrNull {
        it.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
    })?.takeIf(musicVideoId::matches) ?: return null
    val artists = columns.drop(1).mapNotNull {
        it.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.artistNames()?.takeIf(String::isNotBlank)
    }.distinct().joinToString(", ").ifBlank { defaultArtist }
    val durationText = objects("fixedColumns").firstOrNull()
        ?.obj("musicResponsiveListItemFixedColumnRenderer")?.obj("text")?.text().orEmpty()
    return MusicTrack(
        id = OnlineMusicSource.trackId(id), url = OnlineMusicSource.reference(id), name = name,
        durationSeconds = durationSeconds(durationText),
        thumbnailUrl = thumbnailUrl().ifBlank { defaultThumbnail }, artist = artists
    )
}

internal fun musicSections(json: String): List<JsonObject> {
    val root = JsonParser.parseString(json).takeIf { it.isJsonObject }?.asJsonObject
    val contents = root?.obj("contents") ?: throw IOException("Catálogo musical no disponible")
    val sections = contents.obj("twoColumnBrowseResultsRenderer")?.obj("secondaryContents")?.obj("sectionListRenderer")
        ?: contents.obj("singleColumnBrowseResultsRenderer")?.objects("tabs")?.firstNotNullOfOrNull {
            it.obj("tabRenderer")?.obj("content")?.obj("sectionListRenderer")
        } ?: throw IOException("Formato del catálogo musical no disponible")
    return sections.objects("contents")
}

internal fun JsonObject.thumbnailUrl(): String = (obj("thumbnailRenderer") ?: obj("thumbnail"))
    ?.obj("musicThumbnailRenderer")?.obj("thumbnail")?.objects("thumbnails")
    ?.filter { it.string("url")?.startsWith("https://") == true }
    ?.maxByOrNull { it.get("height")?.toString()?.toIntOrNull() ?: 0 }?.string("url").orEmpty()

internal fun JsonObject?.artistNames(): String = this?.objects("runs").orEmpty().mapNotNull { run ->
    val browse = run.obj("navigationEndpoint")?.obj("browseEndpoint")
    val type = browse?.obj("browseEndpointContextSupportedConfigs")?.obj("browseEndpointContextMusicConfig")
        ?.string("pageType")
    run.string("text")?.trim()?.takeIf { type == "MUSIC_PAGE_TYPE_ARTIST" && it.isNotEmpty() }
}.distinct().joinToString(", ")

internal fun durationSeconds(text: String): Int {
    val parts = text.split(':')
    if (parts.size !in 2..3) return 0
    val values = parts.map { it.toLongOrNull()?.takeIf { value -> value in 0..Int.MAX_VALUE } ?: return 0 }
    return values.fold(0L) { elapsed, part -> elapsed * 60 + part }
        .takeIf { it <= Int.MAX_VALUE }?.toInt() ?: 0
}

internal fun JsonObject.text(): String = string("simpleText")
    ?: objects("runs").joinToString("") { it.string("text").orEmpty() }

internal fun JsonObject.string(key: String): String? = get(key)?.takeIf {
    it.isJsonPrimitive && it.asJsonPrimitive.isString
}?.asString

internal fun JsonObject.objects(key: String): List<JsonObject> = get(key)?.takeIf { it.isJsonArray }?.asJsonArray
    ?.mapNotNull { it.takeIf { it.isJsonObject }?.asJsonObject }.orEmpty()
