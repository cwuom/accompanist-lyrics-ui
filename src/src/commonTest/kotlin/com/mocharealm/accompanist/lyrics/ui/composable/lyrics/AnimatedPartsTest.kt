package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import org.junit.Assert.assertEquals
import org.junit.Test

class AnimatedPartsTest {
    private fun parts(vararg syllables: String) =
        splitIntoAnimatedParts(syllables.map { KaraokeSyllable(it, 0, 1) }).map { part -> part.joinToString("") { it.content } }

    @Test
    fun `text without spaces after a latin word is not part of that word`() {
        assertEquals(listOf("dear", "運", "命", "は", "不"), parts("dear", "運", "命", "は", "不"))
        assertEquals(listOf("愛", "forever", "愛"), parts("愛", "for", "ever", "愛"))
    }

    @Test
    fun `a word in syllables stays together and punctuation stays with what it follows`() {
        assertEquals(listOf("wonderful "), parts("won", "der", "ful "))
        assertEquals(listOf("「dear", "運、", "命"), parts("「", "dear", "運", "、", "命"))
        assertEquals(emptyList<String>(), parts())
    }

    @Test
    fun `only words whose ends would leave the line swell less`() {
        assertEquals(1f, resolveSwellFactor(width = 200f, peak = 0.1, maxOverhang = 12f), 0f)
        assertEquals(1f, resolveSwellFactor(width = 900f, peak = 0.0, maxOverhang = 12f), 0f)
        for (width in listOf(260f, 900f)) {
            val factor = resolveSwellFactor(width, peak = 0.1, maxOverhang = 12f)
            assertEquals(12f, width / 2f * 0.1f * factor, 0.001f)
        }
    }
}
