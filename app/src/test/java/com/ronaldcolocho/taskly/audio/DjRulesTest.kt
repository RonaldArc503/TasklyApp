package com.ronaldcolocho.taskly.audio

import org.junit.Assert.*
import org.junit.Test

class DjRulesTest {
    private fun clip(id: Int, voice: String = "h", duration: Long = 3000L) = DjClip(id, voice, "$id-$voice", duration)

    @Test fun givesSpecificContextPriorityWithoutGuessingGenreOrHistory() {
        val catalog = listOf(9, 17, 25, 26, 38, 57, 62, 74, 169).map { clip(it) }
        val context = DjTransition(periodic = true, favorite = true, theme = DjTheme.CORRIDOS, longAgo = true)
        assertEquals(26, chooseDjClip(catalog, context, "h", emptySet(), emptyMap())?.phrase)
        assertEquals(25, chooseDjClip(catalog, context.copy(likedCurrent = true), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(17, chooseDjClip(catalog, context, "h", setOf(26), emptyMap())?.phrase)
        assertEquals(169, chooseDjClip(catalog, context.copy(restAtMinute = 60), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(38, chooseDjClip(catalog, DjTransition(periodic = true, recommended = true), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(9, chooseDjClip(catalog, DjTransition(periodic = true), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(DjTheme.CORRIDOS, DjTheme.fromPlaylist(" Corridos tumbados "))
        assertNull(DjTheme.fromPlaylist("De todo: reguetón, corridos y salsa"))
        assertFalse(74 in DjTheme.CUMBIA.phrases)
        assertTrue(DjTheme.PARTY.phrases.none { it in 51..52 })
    }

    @Test fun rotatesByVoiceAndUsageThenStableIdAndSkipsOversizedClips() {
        val a = clip(1)
        val b = clip(2)
        val c = clip(2, "m")
        val d = clip(4, "m", duration = 1400L)
        val catalog = listOf(c, b, d, a)
        val opening = DjTransition(opening = true)
        assertEquals(a, chooseDjClip(catalog, opening, "h", emptySet(), emptyMap()))
        assertEquals(b, chooseDjClip(catalog, opening, "h", emptySet(), mapOf(1 to 10, 2 to 5)))
        assertEquals(c, chooseDjClip(catalog, opening, "m", emptySet(), emptyMap()))
        assertEquals(d, chooseDjClip(catalog, opening, "h", setOf(1, 2), emptyMap()))
        assertEquals(d, chooseDjClip(catalog, opening, "h", emptySet(), emptyMap(), availableMs = 1500L))
        assertEquals(d, chooseDjClip(catalog, opening.copy(requestedOpening = listOf(4)), "h", emptySet(), emptyMap()))
        assertNull(chooseDjClip(catalog, opening, "h", setOf(1, 2, 4), emptyMap()))
    }

    @Test fun respectsQuietModeAndDoesNotSpeakUntilATriggerIsEligible() {
        val catalog = listOf(9, 121, 161, 178, 192).map { clip(it) }
        assertNull(chooseDjClip(catalog, DjTransition(), "h", emptySet(), emptyMap()))
        assertNull(chooseDjClip(catalog, DjTransition(theme = DjTheme.FOCUS, periodic = true), "h", emptySet(), emptyMap()))
        assertNull(chooseDjClip(catalog, DjTransition(theme = DjTheme.FOCUS, afterEnd = true), "h", emptySet(), emptyMap()))
        assertEquals(121, chooseDjClip(catalog, DjTransition(theme = DjTheme.FOCUS, opening = true), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(178, chooseDjClip(catalog, DjTransition(sleepSoon = true), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(192, chooseDjClip(catalog, DjTransition(afterEnd = true), "h", emptySet(), emptyMap())?.phrase)
        assertEquals(161, chooseDjClip(catalog, DjTransition(earlySkips = true), "h", emptySet(), emptyMap())?.phrase)
    }

    @Test fun reactsToTheActionAndOnlyCreditsTheUserForAnExplicitSelection() {
        val catalog = listOf(1, 193, 194, 201, 202, 208).map { clip(it) }
        fun phrase(context: DjTransition, used: Set<Int> = emptySet()) =
            chooseDjClip(catalog, context, "h", used, emptyMap())?.phrase

        val opening = DjTransition(opening = true)
        val skip = DjTransition(earlySkips = true)
        assertEquals(1, phrase(opening))
        assertEquals(208, phrase(opening.copy(requestedSourceChange = true)))
        assertEquals(201, phrase(opening.copy(requestedSourceChange = true, themeChanged = true)))
        assertEquals(193, phrase(skip))
        assertEquals(194, phrase(skip, setOf(193)))
        assertEquals(202, phrase(skip.copy(themeChanged = true)))
        assertEquals(202, phrase(DjTransition(periodic = true, themeChanged = true)))
    }

    @Test fun usesLinesAboutThePlayingSongWithoutAnnouncingAnotherOne() {
        val catalog = listOf(9, 16, 64, 67, 169).map { clip(it) }
        val middle = DjTransition(midSong = true, theme = DjTheme.CORRIDOS)
        fun select(context: DjTransition, used: Set<Int> = emptySet()) =
            chooseDjClip(catalog, context, "h", used, emptyMap())?.phrase
        assertEquals(64, select(middle))
        assertEquals(16, select(middle, setOf(64)))
        assertEquals(16, select(middle.copy(theme = null)))
        assertEquals(169, select(middle.copy(restAtMinute = 60)))
        assertNull(select(middle.copy(theme = DjTheme.FOCUS)))
    }
}
