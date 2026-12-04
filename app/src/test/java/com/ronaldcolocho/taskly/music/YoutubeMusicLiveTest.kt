package com.ronaldcolocho.taskly.music

import com.ronaldcolocho.taskly.data.music.YoutubeMusicClient
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.data.music.searchCategory
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Opt-in network smoke test; ordinary unit runs remain offline. */
class YoutubeMusicLiveTest {
    @Test fun discoverFindsTheCereluvUploadInOverviewAndVideosAndCanOpenAudio() {
        assumeTrue(System.getenv("TASKLY_MUSIC_DISCOVER_LIVE_TEST") == "1")
        val music = OnlineMusicRepository(OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build())
        val query = "Mike Wazowski cantando en Portugués | Leandro & Leonardo, Continental - Pense em Mim (Letra)"
        val id = "youtube:7vtJAMGjKYk"
        val overview = music.searchCatalog(query, MusicSearchCategory.ALL)
        assertTrue("Todo debe mostrar la versión destacada de Cereluv", overview.videos.take(3).any { it.id == id })
        val filtered = music.searchCatalog(query, MusicSearchCategory.VIDEOS)
        val video = filtered.videos.first { it.id == id }
        assertEquals("Cereluv", video.sourceChannel)
        music.openDownload(video.url).use { audio ->
            assertTrue(audio.isSuccessful)
            assertTrue(audio.header("Content-Type").orEmpty().startsWith("audio/"))
            assertTrue(checkNotNull(audio.body).byteStream().read(ByteArray(1024)) > 0)
        }
        println("Versión de usuario encontrada en Todo y Videos: ${video.id}, ${video.sourceChannel} — ${video.name}")
    }

    @Test fun discoverVideosReturnsOfficialVideosAndResolvesTheirAudio() {
        assumeTrue(System.getenv("TASKLY_MUSIC_DISCOVER_LIVE_TEST") == "1")
        val http = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
        val music = OnlineMusicRepository(http)
        val query = "Metallica"
        val summary = music.searchCatalog(query, MusicSearchCategory.ALL)
        assertTrue("Todo debe mostrar videos musicales", summary.videos.isNotEmpty())
        val first = music.searchCatalog(query, MusicSearchCategory.VIDEOS)
        assertTrue(first.tracks.isEmpty())
        assertTrue(first.entries.isEmpty())
        val video = first.videos.first { it.name.contains("Nothing Else Matters", ignoreCase = true) }
        val next = music.searchCatalog(query, MusicSearchCategory.VIDEOS, checkNotNull(first.next))
        assertTrue("La siguiente página debe aportar videos nuevos", next.videos.any { item ->
            first.videos.none { it.id == item.id }
        })

        val soda = music.searchCatalog("Soda Stereo De música ligera", MusicSearchCategory.VIDEOS)
        assertTrue(soda.videos.any { it.name.contains("De Música Ligera", ignoreCase = true) })

        val stream = music.resolve(video.url)
        val request = Request.Builder().url(stream.url).header("Range", "bytes=0-1023")
        stream.headers.forEach { (name, value) -> request.header(name, value) }
        http.newCall(request.build()).execute().use { audio ->
            assertTrue("El videoclip debe entregar audio HTTP, recibido ${audio.code}", audio.isSuccessful)
            assertTrue(audio.header("Content-Type").orEmpty().startsWith("audio/"))
            assertTrue(checkNotNull(audio.body).byteStream().read(ByteArray(1024)) > 0)
            println("Videos musicales: Todo=${summary.videos.size}; Metallica=${first.videos.size} + ${next.videos.size}; " +
                "Soda Stereo=${soda.videos.size}; ${video.name}: HTTP ${audio.code} ${audio.header("Content-Type")}.")
        }
    }

    @Test fun discoverSearchReturnsRealCategoriesAndOpensTheirDetails() {
        assumeTrue(System.getenv("TASKLY_MUSIC_DISCOVER_LIVE_TEST") == "1")
        val music = OnlineMusicRepository(OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build())
        val query = "Metallica"
        val overview = music.searchCatalog(query, MusicSearchCategory.ALL)
        assertTrue("Todo debe incluir canciones", overview.tracks.isNotEmpty())
        val entries = overview.entries.groupBy { it.searchCategory() }
        for (category in listOf(MusicSearchCategory.ARTISTS, MusicSearchCategory.ALBUMS, MusicSearchCategory.PLAYLISTS)) {
            assertTrue("Todo debe incluir ${category.label}", entries[category].orEmpty().isNotEmpty())
        }
        val songs = music.search(query)
        assertTrue("Canciones debe devolver pistas del artista", songs.tracks.any { it.artist.contains(query, true) })
        val artists = music.searchCatalog(query, MusicSearchCategory.ARTISTS)
        val artist = artists.entries.first { it.title.equals(query, ignoreCase = true) }
        val artistPage = music.artist(artist)
        val artistTracks = artistPage.flatMap { it.tracks }
        val artistAlbums = artistPage.flatMap { it.collections }
        assertTrue("La ficha del artista debe mostrar sus canciones", artistTracks.isNotEmpty())
        assertTrue("La ficha del artista debe mostrar sus álbumes", artistAlbums.isNotEmpty())

        val albums = music.searchCatalog(query, MusicSearchCategory.ALBUMS)
        val album = albums.entries.first { it.albumArtist.contains(query, true) }
        assertTrue("El álbum debe abrir con sus canciones", music.moodCollectionTracks(album).isNotEmpty())
        val nextAlbumPage = music.searchCatalog(query, MusicSearchCategory.ALBUMS, checkNotNull(albums.next))
        assertTrue("Cargar más álbumes debe agregar resultados", nextAlbumPage.entries.any { it !in albums.entries })

        val lists = music.searchCatalog(query, MusicSearchCategory.PLAYLISTS)
        val playlist = lists.entries.first()
        assertTrue("La lista pública debe abrir con sus canciones", music.fullPlaylistTracks(playlist.browseId, playlist.thumbnailUrl).isNotEmpty())
        val nextListPage = music.searchCatalog(query, MusicSearchCategory.PLAYLISTS, checkNotNull(lists.next))
        assertTrue("Cargar más listas debe agregar resultados", nextListPage.entries.any { it !in lists.entries })

        val accented = music.searchCatalog("Café Tacvba", MusicSearchCategory.ARTISTS)
        assertTrue("La consulta con tilde debe identificar al artista", accented.entries.any { it.title.contains("Tacvba", true) })
        println("Descubrir $query: Todo=${overview.tracks.size} canciones, ${entries.mapValues { it.value.size }}; " +
            "filtros=${songs.tracks.size} canciones, ${artists.entries.size} artistas, " +
            "${albums.entries.size} álbumes (+${nextAlbumPage.entries.size}), ${lists.entries.size} listas (+${nextListPage.entries.size}); " +
            "fichas abiertas: ${artist.title}, ${album.title}, ${playlist.title}; tilde: ${accented.entries.first().title}.")
    }

    @Test fun fullPlaylistFollowsTheProviderContinuation() {
        assumeTrue(System.getenv("TASKLY_MUSIC_COPY_LIVE_TEST") == "1")
        val repository = OnlineMusicRepository(OkHttpClient.Builder().build())
        val songs = repository.fullPlaylistTracks("VLRDCLAK5uy_lFlKms7Zm3D734_wJr1p7ErNkAivAHGVs", "")
        assertTrue("La lista de Pop Remixado tiene más de una página", songs.size > 100)
        assertEquals(songs.size, songs.distinctBy { it.id }.size)
        println("Pop Remixado completo: ${songs.size} canciones")
    }

    @Test fun versionsAndRemixesReturnsRealTracksForTheHomeQueue() = kotlinx.coroutines.runBlocking {
        assumeTrue(System.getenv("TASKLY_MUSIC_REMIXES_LIVE_TEST") == "1")
        val repository = OnlineMusicRepository(OkHttpClient.Builder().build())
        val tracks = repository.versionsAndRemixes()
        assertEquals(12, tracks.size)
        assertEquals(tracks.size, tracks.distinctBy { it.id }.size)
        assertTrue(tracks.all { it.name.isNotBlank() && it.url.startsWith("https://www.youtube.com/watch?v=") })
        assertTrue(tracks.any { it.name.contains("remix", ignoreCase = true) })
        println("Versiones y remixes: ${tracks.size} canciones; ${tracks.take(6).joinToString { it.name }}")
    }

    @Test fun everyMoodAndGenreOpensItsProviderCollection() {
        assumeTrue(System.getenv("TASKLY_MUSIC_MOODS_LIVE_TEST") == "1")
        val repository = OnlineMusicRepository(OkHttpClient.Builder().build())
        val options = repository.moodGroups().flatMap { it.options }.distinctBy { it.params }
        assertTrue("YouTube Music debe entregar estados de ánimo y géneros", options.isNotEmpty())
        val collections = options.associate { option -> option.title to repository.moodShelves(option) }
        assertTrue("Categorías sin contenido: ${collections.filterValues { it.isEmpty() }.keys}",
            collections.values.all { it.isNotEmpty() })
        val entries = collections.values.flatten().flatMap { it.collections }
        val playlist = entries.first { it.browseId.startsWith("VL") }
        val album = entries.first { it.browseId.startsWith("MPRE") }
        val playlistTracks = repository.moodCollectionTracks(playlist)
        val albumTracks = repository.moodCollectionTracks(album)
        assertTrue(playlistTracks.isNotEmpty())
        assertTrue(albumTracks.isNotEmpty())
        assertTrue(collections.values.flatten().any { it.tracks.isNotEmpty() })
        println("${options.size} categorías; ${playlist.title}: ${playlistTracks.size} canciones; " +
            "${album.title}: ${albumTracks.size} canciones")
    }

    @Test fun internationalReleasesReturnArtworkAndAlbumTracks() {
        assumeTrue(System.getenv("TASKLY_MUSIC_RELEASES_LIVE_TEST") == "1")
        val repository = OnlineMusicRepository(OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build())
        val releases = repository.newReleases()
        assertTrue("El catálogo debe devolver lanzamientos", releases.isNotEmpty())
        assertTrue(releases.any { it.artist.isNotBlank() && it.thumbnailUrl.startsWith("https://") })
        assertEquals(releases.size, releases.distinctBy { it.browseId }.size)
        val launch = releases.first()
        val tracks = repository.releaseTracks(launch)
        assertTrue("El lanzamiento debe devolver pistas", tracks.isNotEmpty())
        assertTrue(tracks.all { it.name.isNotBlank() && it.url.startsWith("https://www.youtube.com/watch?v=") })
        println("Catálogo internacional: ${releases.size} lanzamientos; ${launch.title}: ${tracks.size} pistas")
        println(releases.take(8).joinToString(" | ") { "${it.title} - ${it.artist}" })
    }

    @Test fun songRadioReturnsRelatedTracksWithCurrentMetadata() {
        assumeTrue(System.getenv("TASKLY_MUSIC_RADIO_LIVE_TEST") == "1")
        val source = "https://www.youtube.com/watch?v=DXiXPhvYuNU"
        val related = OnlineMusicRepository(OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()).related(source)
        assertTrue("La radio debe devolver canciones similares", related.isNotEmpty())
        assertTrue(related.all { it.url != source && it.name.isNotBlank() && it.thumbnailUrl.isNotBlank() })
        assertTrue("El catálogo musical debe entregar al menos un artista identificado", related.any { it.artist.isNotBlank() })
        assertTrue(related.all { it.artist.isBlank() || "LETRAS4K" !in it.artist })
        assertEquals(related.size, related.map { it.id }.distinct().size)
        println("Radio de Necio: ${related.size} canciones; primeras=${related.take(3).map { it.name to it.artist }}")
    }

    @Test fun searchAndReadAudioRange() {
        assumeTrue(System.getenv("TASKLY_MUSIC_LIVE_TEST") == "1")
        val http = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build()
        val client = YoutubeMusicClient(http)
        val results = client.search("Kevin MacLeod Carefree")
        assertTrue("La búsqueda debe devolver canciones", results.tracks.isNotEmpty())
        val track = results.tracks.first()
        println("Búsqueda real: ${results.tracks.size} resultados; probando ${track.id}")
        results.nextPage?.let { page ->
            val more = client.search("Kevin MacLeod Carefree", page)
            assertTrue("La continuación debe devolver más canciones", more.tracks.isNotEmpty())
            println("Paginación real: ${more.tracks.size} resultados adicionales")
        }
        val stream = client.resolve(track.url)
        val request = Request.Builder().url(stream.url).header("Range", "bytes=0-65535")
        stream.headers.forEach { (name, value) -> request.header(name, value) }
        http.newCall(request.build()).execute().use { response ->
            assertTrue("Audio HTTP ${response.code}", response.isSuccessful)
            val firstBytes = ByteArray(1024)
            val read = response.body!!.byteStream().read(firstBytes)
            assertTrue("Debe recibir datos de audio", read > 0)
            assertFalse(response.header("Content-Type").orEmpty().contains("text/html"))
            println("Audio real recibido: HTTP ${response.code}; ${response.header("Content-Type")}; $read bytes iniciales")
        }
        val music = OnlineMusicRepository(http)
        music.openDownload(track.url).use { response ->
            assertTrue("Descarga HTTP ${response.code}", response.isSuccessful)
            val body = response.body!!
            val expected = body.contentLength()
            var total = 0L
            body.byteStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    total += count
                }
            }
            assertTrue(total > 0)
            if (expected > 0) assertEquals(expected, total)
            println("Descarga completa real: $total bytes")
        }
    }
}
