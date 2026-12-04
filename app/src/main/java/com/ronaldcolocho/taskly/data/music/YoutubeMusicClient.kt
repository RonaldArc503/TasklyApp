package com.ronaldcolocho.taskly.data.music

import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.MusicRelease
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.domain.model.MusicMoodShelf
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import com.google.gson.JsonObject
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException

data class MusicSearchPage(val tracks: List<MusicTrack>, val nextPage: Page?)

class ResolvedMusicStream(
    val url: String,
    val headers: Map<String, String>,
    val expiresAtMs: Long,
    val contentLength: Long?
) {
    override fun toString() = "ResolvedMusicStream(redacted)"
}

/** Blocking network operations; callers run on IO, including Media3's loader thread. */
class YoutubeMusicClient(client: OkHttpClient) {
    init { initialize(client) }
    private val musicHttp = client.newBuilder().callTimeout(12, java.util.concurrent.TimeUnit.SECONDS).build()

    fun search(query: String, page: Page? = null): MusicSearchPage {
        require(query.isNotBlank()) { "Escribe una canción o artista." }
        val extractor = ServiceList.YouTube.getSearchExtractor(
            query.trim(), listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), ""
        )
        val result = if (page == null) {
            extractor.fetchPage()
            extractor.initialPage
        } else extractor.getPage(page)
        return MusicSearchPage(tracksFrom(result.items.filterIsInstance<StreamInfoItem>()), result.nextPage?.takeIf { Page.isValid(it) })
    }

    internal fun searchCatalog(query: String, category: MusicSearchCategory, cursor: MusicCatalogCursor? = null): MusicCatalogSearchPage {
        require(query.isNotBlank())
        val filter = when (category) {
            MusicSearchCategory.ALL -> null
            MusicSearchCategory.VIDEOS -> "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D"
            MusicSearchCategory.ARTISTS -> "EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D"
            MusicSearchCategory.ALBUMS -> "EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D"
            MusicSearchCategory.PLAYLISTS -> "Eg-KAQwIABAAGAAgACgBMABqChAEEAUQAxAKEAk%3D"
            MusicSearchCategory.SONGS -> error("Las canciones usan el extractor de búsqueda musical")
        }
        val payload = musicPayload(visitorData = cursor?.visitorData).apply {
            if (cursor == null) {
                addProperty("query", query.trim())
                filter?.let { addProperty("params", it) }
            } else {
                addProperty("continuation", cursor.token)
            }
        }
        return parseMusicCatalogSearch(musicRequest("search", payload, "Búsqueda musical"), category, cursor)
    }

    internal fun artist(artist: MusicMoodCollection): List<MusicMoodShelf> {
        require(musicArtistBrowseId.matches(artist.browseId))
        return parseMusicArtist(browse(artist.browseId), artist)
    }

    fun related(reference: String): List<MusicTrack> {
        val id = OnlineMusicSource.youtubeId(reference) ?: throw IOException("Canción no válida.")
        val payload = musicPayload().apply {
            addProperty("videoId", id); addProperty("playlistId", "RDAMVM$id")
            addProperty("isAudioOnly", true); addProperty("enablePersistentPlaylistPanel", true)
        }
        return parseMusicRadioMetadata(musicRequest("next", payload, "Radio musical"), id)
    }

    internal fun newReleases(): List<MusicRelease> = parseMusicReleases(browse("FEmusic_new_releases_albums"))

    internal fun releaseTracks(release: MusicRelease): List<MusicTrack> {
        require(musicReleaseId.matches(release.browseId))
        return parseMusicReleaseTracks(browse(release.browseId), release)
    }

    internal fun moodGroups() = parseMusicMoodGroups(browse("FEmusic_moods_and_genres"))

    internal fun moodShelves(option: MusicMoodOption) = parseMusicMoodShelves(
        browse(MUSIC_MOOD_CATEGORY, params = option.params, maxBytes = 8 * 1024 * 1024L)
    )

    internal fun moodCollectionTracks(collection: MusicMoodCollection): List<MusicTrack> {
        if (musicPlaylistBrowseId.matches(collection.browseId)) {
            return playlistTracks(collection.browseId, collection.thumbnailUrl)
        }
        require(musicReleaseId.matches(collection.browseId))
        return parseMusicCollectionTracks(browse(collection.browseId), "musicShelfRenderer",
            collection.thumbnailUrl, collection.albumArtist)
    }

    internal fun playlistTracks(browseId: String, thumbnail: String = ""): List<MusicTrack> {
        require(musicPlaylistBrowseId.matches(browseId))
        return parseMusicCollectionTracks(browse(browseId), "musicPlaylistShelfRenderer", thumbnail, artist = "")
    }

    internal fun fullPlaylistTracks(browseId: String, thumbnail: String): List<MusicTrack> {
        require(musicPlaylistBrowseId.matches(browseId))
        var page = parseMusicPlaylistPage(browse(browseId), thumbnail, firstPage = true)
        var visitorData = page.visitorData
        val tracks = page.tracks.toMutableList()
        val seen = mutableSetOf<String>()
        while (true) {
            val next = page.continuation ?: break
            if (!seen.add(next) || seen.size > 100) throw IOException("No se pudo cargar la lista completa")
            val payload = musicPayload(country = null, visitorData = visitorData).apply { addProperty("continuation", next) }
            page = parseMusicPlaylistPage(musicRequest("browse", payload, "Catálogo musical"), thumbnail, firstPage = false)
            visitorData = page.visitorData ?: visitorData
            tracks += page.tracks
        }
        return tracks.distinctBy(MusicTrack::id)
    }

    private fun browse(browseId: String, params: String? = null, maxBytes: Long = 2 * 1024 * 1024L): String {
        val payload = musicPayload(country = null).apply {
            addProperty("browseId", browseId)
            params?.let { addProperty("params", it) }
        }
        return musicRequest("browse", payload, "Catálogo musical", maxBytes)
    }

    private fun musicPayload(country: String? = "SV", visitorData: String? = null) = JsonObject().apply {
        val clientContext = JsonObject().apply {
            addProperty("clientName", "WEB_REMIX")
            addProperty("clientVersion", YoutubeParsingHelper.getYoutubeMusicClientVersion())
            addProperty("hl", "es")
            country?.let { addProperty("gl", it) }
            visitorData?.let { addProperty("visitorData", it) }
        }
        add("context", JsonObject().apply { add("client", clientContext) })
    }

    private fun musicRequest(endpoint: String, payload: JsonObject, label: String, maxBytes: Long = 2 * 1024 * 1024L): String {
        val request = okhttp3.Request.Builder().url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        YoutubeParsingHelper.getYoutubeMusicHeaders().forEach { (name, values) -> values.forEach { request.addHeader(name, it) } }
        request.header("User-Agent", USER_AGENT)
        return musicHttp.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("$label HTTP ${response.code}")
            val source = response.body?.source() ?: throw IOException("$label sin respuesta")
            source.request(maxBytes + 1)
            if (source.buffer.size > maxBytes) throw IOException("$label excede el tamaño permitido")
            source.buffer.readUtf8()
        }
    }

    private fun tracksFrom(items: List<StreamInfoItem>): List<MusicTrack> = items.mapNotNull { item ->
            val id = OnlineMusicSource.youtubeId(item.url) ?: return@mapNotNull null
            MusicTrack(
                id = OnlineMusicSource.trackId(id), url = OnlineMusicSource.reference(id),
                name = item.name, durationSeconds = item.duration.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                thumbnailUrl = item.thumbnails.maxByOrNull { it.height }?.url.orEmpty(),
                artist = item.uploaderName.orEmpty()
            )
        }.distinctBy { it.id }

    fun resolve(reference: String): ResolvedMusicStream {
        val id = OnlineMusicSource.youtubeId(reference) ?: throw IOException("Canción no válida.")
        val extractor = ServiceList.YouTube.getStreamExtractor(OnlineMusicSource.reference(id))
        extractor.fetchPage()
        val streams = extractor.audioStreams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                it.content.toHttpUrlOrNull()?.let { url ->
                    url.isHttps && (url.host == "googlevideo.com" || url.host.endsWith(".googlevideo.com"))
                } == true
        }
        // Keep one representation across refreshes so old/new cached ranges never mix codecs or bitrates.
        val stream = streams.firstOrNull { it.itag == 140 }
            ?: throw IOException("YouTube no entregó audio M4A compatible. Intenta otra canción o vuelve a intentarlo más tarde.")
        val url = stream.content.toHttpUrlOrNull() ?: throw IOException("Enlace de audio no válido.")
        val expires = url.queryParameter("expire")?.toLongOrNull()?.times(1000)
            ?: (System.currentTimeMillis() + 5 * 60_000)
        return ResolvedMusicStream(url.toString(), mapOf("User-Agent" to USER_AGENT), expires,
            stream.itagItem?.contentLength?.takeIf { it > 0 }
                ?: url.queryParameter("clen")?.toLongOrNull()?.takeIf { it > 0 })
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
        private var initialized = false

        @Synchronized private fun initialize(client: OkHttpClient) {
            if (initialized) return
            NewPipe.init(object : Downloader() {
                override fun execute(request: Request): Response {
                    val body = request.dataToSend()?.toRequestBody()
                    val builder = okhttp3.Request.Builder().url(request.url())
                        .header("User-Agent", USER_AGENT)
                    request.headers().forEach { (name, values) ->
                        builder.removeHeader(name)
                        values.forEach { builder.addHeader(name, it) }
                    }
                    builder.method(request.httpMethod(), body)
                    return client.newCall(builder.build()).execute().use { response ->
                        if (response.code == 429) throw ReCaptchaException("YouTube limitó temporalmente las solicitudes.", request.url())
                        Response(response.code, response.message, response.headers.toMultimap(),
                            response.body?.string().orEmpty(), response.request.url.toString())
                    }
                }
            }, Localization("es", "SV"))
            initialized = true
        }
    }
}
