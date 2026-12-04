package com.ronaldcolocho.taskly.ui.screen.music

import com.ronaldcolocho.taskly.domain.model.MusicTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicHomeContentTest {
    @Test fun shortcutsAndPicksUseDifferentTracksEvenWithLittleHistory() {
        val online = MusicTrack("youtube:dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "Escucha reciente", playCount = 8, lastPlayedAt = 20)
        val local = localTrack("local", lastPlayedAt = 30)
        val sameRecording = online.copy(id = "another-id", url = "https://youtu.be/dQw4w9WgXcQ")
        val favorite = localTrack("favorite")

        val home = musicHomeContent(listOf(online, local), listOf(sameRecording, favorite))

        assertEquals(listOf(local.id), home.quickAccess.map { it.id })
        assertEquals(listOf(favorite.id, sameRecording.id), home.quickPicks.map { it.id })
        assertEquals(online, home.mixSeed)
    }

    @Test fun emptyOrLocalOnlyHistoryDoesNotStartOnlineMix() {
        val empty = musicHomeContent(emptyList(), emptyList())
        assertTrue(empty.quickAccess.isEmpty())
        assertTrue(empty.quickPicks.isEmpty())
        assertNull(empty.mixSeed)
        assertNull(musicHomeContent(listOf(localTrack("recent", lastPlayedAt = 30)), emptyList()).mixSeed)
    }

    @Test fun mixDropsTheSeedAndDuplicateReferencesAndLimitsTheQueue() {
        val seed = MusicTrack("seed", "https://music.youtube.com/watch?v=dQw4w9WgXcQ", "Semilla")
        val alias = seed.copy(id = "alias", url = "https://youtu.be/dQw4w9WgXcQ")
        val unrelated = (1..15).map { localTrack("track-$it") }

        assertEquals(unrelated.take(12), musicHomeMixTracks(seed, listOf(alias, unrelated.first()) + unrelated))
    }

    private fun localTrack(id: String, lastPlayedAt: Long = 0) =
        MusicTrack(id, "file:///music/$id", id, lastPlayedAt = lastPlayedAt)
}
