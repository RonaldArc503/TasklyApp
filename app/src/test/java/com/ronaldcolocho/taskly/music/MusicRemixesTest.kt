package com.ronaldcolocho.taskly.music

import com.ronaldcolocho.taskly.data.music.selectVersionsAndRemixes
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicRemixesTest {
    @Test fun alternatesSourcesAndDeduplicatesTheVisibleQueue() {
        val versions = (1..8).map { track("version-$it") }
        val remixes = listOf(versions[2]) + (1..8).map { track("remix-$it") }

        val songs = selectVersionsAndRemixes(versions, remixes)

        assertEquals(12, songs.size)
        assertEquals(songs.size, songs.map { it.id }.distinct().size)
        assertEquals(listOf("version-1", "version-3", "version-2", "remix-1", "remix-2"),
            songs.take(5).map { it.id })
    }

    @Test fun anUnevenSelectionKeepsTracksFromTheOtherSource() {
        val few = listOf(track("version"))
        val many = listOf(track("remix-1"), track("remix-2"))

        assertEquals(few + many, selectVersionsAndRemixes(few, many))
    }

    private fun track(id: String) = MusicTrack(id, "", id)
}
