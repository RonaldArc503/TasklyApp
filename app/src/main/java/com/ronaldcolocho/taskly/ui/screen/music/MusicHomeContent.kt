package com.ronaldcolocho.taskly.ui.screen.music

import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource

internal data class MusicHomeContent(
    val quickAccess: List<MusicTrack>,
    val quickPicks: List<MusicTrack>,
    val mixSeed: MusicTrack?
)

internal data class MusicHomeMix(
    val seed: MusicTrack,
    val tracks: List<MusicTrack> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false
)

internal fun musicHomeContent(history: List<MusicTrack>, favorites: List<MusicTrack>): MusicHomeContent {
    val recent = history.filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }
    val played = recent.distinctBy(::musicHomeTrackKey).associateBy(::musicHomeTrackKey)
    val accessCandidates = (recent.take(4) + favorites + recent).distinctBy(::musicHomeTrackKey)
    // Leave room for different picks when the listener has only a few songs.
    val quickAccess = accessCandidates.take((accessCandidates.size - 2).coerceIn(1, 6))
    val accessed = quickAccess.mapTo(HashSet(), ::musicHomeTrackKey)
    val favoritePicks = favorites.sortedBy { played[musicHomeTrackKey(it)]?.playCount ?: 0 }
    val frequentPicks = recent.sortedByDescending { it.playCount }
    return MusicHomeContent(
        quickAccess = quickAccess,
        quickPicks = (favoritePicks + frequentPicks).asSequence()
            .filterNot { musicHomeTrackKey(it) in accessed }
            .distinctBy(::musicHomeTrackKey)
            .take(12)
            .toList(),
        mixSeed = recent.firstOrNull { OnlineMusicSource.youtubeId(it.url) != null }
    )
}

internal fun musicHomeMixTracks(seed: MusicTrack, related: List<MusicTrack>): List<MusicTrack> {
    val seedKey = musicHomeTrackKey(seed)
    return related.asSequence()
        .filterNot { musicHomeTrackKey(it) == seedKey }
        .distinctBy(::musicHomeTrackKey)
        .take(12)
        .toList()
}

private fun musicHomeTrackKey(track: MusicTrack): String =
    OnlineMusicSource.youtubeId(track.url)?.let(OnlineMusicSource::trackId) ?: track.id
