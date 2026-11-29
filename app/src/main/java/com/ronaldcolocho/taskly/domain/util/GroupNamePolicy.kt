package com.ronaldcolocho.taskly.domain.util

import android.icu.text.BreakIterator

object GroupNamePolicy {
    const val MAX_LENGTH = 25

    fun length(value: String): Int = boundaries(value).count()

    fun limit(value: String): String = value.take(boundaries(value).take(MAX_LENGTH).lastOrNull() ?: 0)

    private fun boundaries(value: String): Sequence<Int> {
        val iterator = BreakIterator.getCharacterInstance().apply { setText(value) }
        return generateSequence { iterator.next().takeIf { it != BreakIterator.DONE } }
    }
}
