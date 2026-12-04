package com.ronaldcolocho.taskly.domain.model

internal data class MusicMoodOption(val title: String, val params: String)

internal data class MusicMoodGroup(val title: String, val options: List<MusicMoodOption>)

internal data class MusicMoodShelf(
    val title: String,
    val tracks: List<MusicTrack>,
    val collections: List<MusicMoodCollection>
)

internal data class MusicMoodCollection(
    val browseId: String,
    val title: String,
    val byline: String,
    val thumbnailUrl: String,
    val albumArtist: String = ""
)
