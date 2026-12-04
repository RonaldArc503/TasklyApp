package com.ronaldcolocho.taskly.music

import com.ronaldcolocho.taskly.data.music.YoutubeMusicClient
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Opt-in network smoke test; ordinary unit runs remain offline. */
class YoutubeMusicLiveTest {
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
