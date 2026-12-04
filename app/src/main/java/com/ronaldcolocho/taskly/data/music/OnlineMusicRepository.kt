package com.ronaldcolocho.taskly.data.music

import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource
import com.ronaldcolocho.taskly.domain.model.MusicRelease
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.Page
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OnlineMusicRepository @Inject constructor(private val http: OkHttpClient) {
    private val client by lazy { YoutubeMusicClient(http) }
    private val streams = object : LinkedHashMap<String, ResolvedMusicStream>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedMusicStream>) = size > 64
    }

    fun search(query: String, page: Page? = null) = client.search(query, page)
    internal fun searchCatalog(
        query: String, category: MusicSearchCategory, cursor: MusicCatalogCursor? = null
    ): MusicCatalogSearchPage {
        val page = client.searchCatalog(query, category, cursor)
        if (category != MusicSearchCategory.ALL || cursor != null || page.videos.isNotEmpty()) return page

        // The mixed response can omit music videos even when the video filter has matches.
        return try {
            page.copy(videos = client.searchCatalog(query, MusicSearchCategory.VIDEOS).videos)
        } catch (_: IOException) {
            page
        }
    }
    internal fun artist(artist: MusicMoodCollection) = client.artist(artist)
    fun related(reference: String) = client.related(reference)
    internal fun newReleases() = client.newReleases()
    internal fun releaseTracks(release: MusicRelease) = client.releaseTracks(release)
    internal fun moodGroups() = client.moodGroups()
    internal fun moodShelves(option: MusicMoodOption) = client.moodShelves(option)
    internal fun moodCollectionTracks(collection: MusicMoodCollection) = client.moodCollectionTracks(collection)
    internal fun fullPlaylistTracks(browseId: String, thumbnail: String) = client.fullPlaylistTracks(browseId, thumbnail)

    internal suspend fun versionsAndRemixes(): List<MusicTrack> = coroutineScope {
        val versions = async(Dispatchers.IO) { client.playlistTracks(ACOUSTIC_COVERS_PLAYLIST) }
        val remixes = async(Dispatchers.IO) { client.playlistTracks(POP_REMIXES_PLAYLIST) }
        selectVersionsAndRemixes(versions.await(), remixes.await())
    }

    @Synchronized fun resolve(reference: String, refresh: Boolean = false): ResolvedMusicStream {
        val id = OnlineMusicSource.youtubeId(reference) ?: throw IOException("Canción no válida.")
        if (!refresh) streams[id]?.takeIf { it.expiresAtMs > System.currentTimeMillis() + 60_000 }?.let { return it }
        streams.remove(id)
        return client.resolve(reference).also { streams[id] = it }
    }

    /** Downloads retain the stable reference in the catalog and resolve only at network access. */
    fun openDownload(reference: String): okhttp3.Response {
        for (attempt in 0..1) {
            val stream = resolve(reference, refresh = attempt > 0)
            val request = Request.Builder().url(stream.url)
            stream.headers.forEach { (name, value) -> request.header(name, value) }
            stream.contentLength?.let { request.header("Range", "bytes=0-${it - 1}") }
            val response = http.newCall(request.build()).execute()
            if (attempt == 0 && response.code in listOf(403, 410, 416)) response.close()
            else {
                if (response.isSuccessful && stream.contentLength != null &&
                    response.body?.contentLength()?.takeIf { it > 0 }?.let { it != stream.contentLength } == true) {
                    response.close()
                    throw IOException("YouTube entregó una descarga incompleta. Vuelve a intentarlo.")
                }
                return response
            }
        }
        throw IOException("No se pudo descargar la canción.")
    }

    private companion object {
        // Editorial playlists maintained by YouTube Music.
        const val ACOUSTIC_COVERS_PLAYLIST = "VLRDCLAK5uy_km8j1Msn0n8FTLRIw0krI9k2sf-t1Z4hg"
        const val POP_REMIXES_PLAYLIST = "VLRDCLAK5uy_lFlKms7Zm3D734_wJr1p7ErNkAivAHGVs"
    }
}

internal fun selectVersionsAndRemixes(versions: List<MusicTrack>, remixes: List<MusicTrack>): List<MusicTrack> =
    (0 until maxOf(versions.size, remixes.size)).asSequence()
        .flatMap { sequenceOf(versions.getOrNull(it), remixes.getOrNull(it)) }
        .filterNotNull()
        .distinctBy(MusicTrack::id)
        .take(12)
        .toList()
