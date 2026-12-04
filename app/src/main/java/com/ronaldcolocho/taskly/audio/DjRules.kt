package com.ronaldcolocho.taskly.audio

import java.text.Normalizer
import java.util.Locale

enum class DjStatus { AVAILABLE, PREPARING, SPEAKING, MUSIC, PAUSED }

data class DjCardState(val status: DjStatus = DjStatus.AVAILABLE, val speaking: Boolean = false)

internal enum class DjTheme(val phrases: List<Int>, vararg val playlistNames: String) {
    HAPPY((41..48).toList(), "alegria", "musica alegre", "alegres"),
    PARTY((49..56).filterNot { it in 51..52 }, "fiesta", "karaoke"),
    CORRIDOS((57..64).toList(), "corridos", "corridos tumbados"),
    REGIONAL(listOf(59, 61, 62, 64), "regional mexicano", "regional"),
    REGGAETON((65..72).toList(), "regueton", "reggaeton"),
    URBAN((66..72).filterNot { it == 68 }, "urbano", "musica urbana"),
    TROPICAL((77..80).toList(), "tropical", "musica tropical"),
    CUMBIA(listOf(73, 76, 77, 78, 79, 80), "cumbia", "cumbias"),
    SALSA(listOf(74, 77, 78, 79, 80), "salsa"),
    MERENGUE(listOf(75, 77, 78, 79, 80), "merengue"),
    ROCK(listOf(81, 82, 85, 86, 88), "rock", "rock en espanol"),
    MELANCHOLY((89..96).toList(), "tristes", "musica triste", "melancolia"),
    HEARTBREAK((97..104).toList(), "despecho", "musica de despecho"),
    ROMANTIC((105..112).toList(), "romanticas", "baladas romanticas", "para dedicar"),
    CALM((113..120).toList(), "calma", "relajacion", "musica suave"),
    FOCUS((121..128).toList(), "enfoque", "para estudiar", "musica para estudiar", "concentracion"),
    WORKOUT(listOf(129, 131, 132, 133, 135), "entrenamiento", "ejercicio", "gym"),
    TRAVEL((137..144).filterNot { it == 141 }, "viaje", "carretera");

    companion object {
        fun fromPlaylist(name: String?): DjTheme? {
            val normalized = Normalizer.normalize(name.orEmpty().trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
            return entries.firstOrNull { normalized in it.playlistNames }
        }

        fun fromKey(key: String): DjTheme? = entries.firstOrNull { it.name == key }
    }
}

internal data class DjClip(val phrase: Int, val voice: String, val file: String, val durationMs: Long)

internal data class DjTransition(
    val opening: Boolean = false,
    val requestedOpening: List<Int> = emptyList(),
    val requestedSourceChange: Boolean = false,
    val morning: Boolean = false,
    val returning: Boolean = false,
    val sleepSoon: Boolean = false,
    val beforeEnd: Boolean = false,
    val afterEnd: Boolean = false,
    val restAtMinute: Int = 0,
    val theme: DjTheme? = null,
    val themeChanged: Boolean = false,
    val earlySkips: Boolean = false,
    val midSong: Boolean = false,
    val longAgo: Boolean = false,
    val likedCurrent: Boolean = false,
    val favorite: Boolean = false,
    val frequent: Boolean = false,
    val recommended: Boolean = false,
    val periodic: Boolean = false
)

internal fun djPhraseChoices(context: DjTransition): List<List<Int>> = buildList {
    if (context.theme == DjTheme.FOCUS && !context.opening && !context.returning && !context.sleepSoon) return@buildList
    if (context.afterEnd) {
        add(listOf(192))
        return@buildList
    }
    if (context.opening) {
        if (context.themeChanged) add((201..207).toList())
        if (context.requestedSourceChange) add((208..212).toList())
        context.theme?.let { add(it.phrases) }
        if (context.requestedOpening.isNotEmpty()) add(context.requestedOpening)
        if (context.morning) add((145..152).toList())
        add(listOf(1, 2, 4, 5, 6, 7, 8))
        return@buildList
    }
    if (context.sleepSoon) add((177..184).toList())
    if (context.beforeEnd) add((189..191).toList())
    if (context.returning) {
        if (context.theme == DjTheme.FOCUS) add(context.theme.phrases)
        add((185..188).toList())
    }
    if (context.restAtMinute == 60) add((169..172).toList())
    if (context.restAtMinute == 120) add((173..176).toList())
    if (context.midSong) {
        val suitable = when (context.theme) {
            DjTheme.HAPPY -> listOf(42, 45, 46)
            DjTheme.PARTY -> listOf(50, 53, 54, 56)
            DjTheme.CORRIDOS, DjTheme.REGIONAL -> listOf(64)
            DjTheme.REGGAETON, DjTheme.URBAN -> listOf(67, 69, 72)
            DjTheme.CUMBIA, DjTheme.SALSA, DjTheme.MERENGUE, DjTheme.TROPICAL -> listOf(77, 78, 79)
            DjTheme.ROCK -> listOf(83, 84, 88)
            DjTheme.MELANCHOLY -> listOf(90, 92, 93, 95)
            DjTheme.HEARTBREAK -> listOf(98, 102)
            DjTheme.ROMANTIC -> listOf(105, 111)
            DjTheme.CALM -> listOf(114, 117, 118)
            DjTheme.WORKOUT -> listOf(131, 132, 133)
            DjTheme.TRAVEL -> listOf(139, 140, 144)
            else -> emptyList()
        }
        add(suitable)
        if (context.favorite) add(listOf(23, 24, 20))
        add(listOf(16, 45, 90, 93, 114, 117))
        return@buildList
    }
    if (context.earlySkips) {
        if (context.themeChanged) add((202..207).toList())
        add((193..200).toList())
        add(listOf(161, 162, 165, 166, 167))
    }
    if (!context.periodic || context.theme == DjTheme.FOCUS) return@buildList
    if (context.themeChanged) {
        add((202..207).toList())
        add(listOf(153, 154, 158, 159))
    }
    if (context.longAgo) add(((if (context.likedCurrent) 25 else 26)..32).toList())
    if (context.favorite) add((17..20).toList())
    if (context.frequent) add((21..24).toList())
    context.theme?.let { add(it.phrases) }
    if (context.recommended) add((33..38).toList())
    add(if (context.theme != null || context.recommended) (9..16).toList() else (9..16).filterNot { it == 14 })
}

internal fun chooseDjClip(
    catalog: List<DjClip>, context: DjTransition, voice: String, usedThisSession: Set<Int>,
    lastUsed: Map<Int, Long>, availableMs: Long = Long.MAX_VALUE
): DjClip? {
    for (phrases in djPhraseChoices(context)) {
        val eligible = catalog.filter { it.phrase in phrases && it.phrase !in usedThisSession && it.durationMs <= availableMs }
        val preferred = eligible.filter { it.voice == voice }.ifEmpty { eligible }
        preferred.minWithOrNull(compareBy<DjClip> { lastUsed[it.phrase] ?: Long.MIN_VALUE }.thenBy { it.phrase })
            ?.let { return it }
    }
    return null
}
