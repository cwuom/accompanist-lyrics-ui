package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.utils.easing.DipAndRise
import com.mocharealm.accompanist.lyrics.ui.utils.easing.Swell
import com.mocharealm.accompanist.lyrics.ui.utils.isPunctuation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineDrawingCostTest {
    private fun lyrics(vararg lines: ISyncedLine) = SyncedLyrics(lines.toList())

    private fun plain(start: Int, end: Int) = SyncedLine("line", null, start, end)

    @Test
    fun `only sung words and long pauses need the time of every frame`() {
        val sung = KaraokeLine.MainKaraokeLine(
            listOf(KaraokeSyllable("a", 0, 100)), null, KaraokeAlignment.Start, 0, 100
        )
        assertFalse(lyrics().movesWithEveryFrame())
        assertFalse(lyrics(plain(5_000, 6_000), plain(11_000, 12_000)).movesWithEveryFrame())
        assertTrue("dots before the first line", lyrics(plain(5_001, 6_000)).movesWithEveryFrame())
        assertTrue("dots in a long pause", lyrics(plain(0, 1_000), plain(6_001, 7_000)).movesWithEveryFrame())
        assertTrue("words", lyrics(plain(0, 1_000), sung).movesWithEveryFrame())
    }

    @Test
    fun `a word keeps the curves that belong to its length`() {
        listOf("a" to 300L, "love" to 1_800L, "forever" to 9_000L).forEach { (content, duration) ->
            val word = WordAnimationInfo(wordStartTime = 500, wordEndTime = 500 + duration, wordContent = content)
            val intensity = (duration - 200f * content.length) / 1000
            val dip = DipAndRise(dip = (0.5 * intensity).coerceIn(0.0, 0.5))
            val swell = Swell((0.1 * intensity).coerceIn(0.0, 0.1))
            for (step in 0..20) {
                assertEquals(dip.transform(step / 20f), word.dipAndRise.transform(step / 20f), 0f)
                assertEquals(swell.transform(step / 20f), word.swell.transform(step / 20f), 0f)
            }
        }
    }

    @Test
    fun `every character counts as punctuation exactly when its category says so`() {
        val categories = listOf(
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.END_PUNCTUATION,
            Character.FINAL_QUOTE_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION,
            Character.OTHER_PUNCTUATION, Character.START_PUNCTUATION
        ).map { it.toInt() }
        for (char in Char.MIN_VALUE..Char.MAX_VALUE) {
            val expected = char.isWhitespace() || char == '～' || Character.getType(char) in categories
            assertEquals("U+%04X".format(char.code), expected, char.toString().isPunctuation())
        }
    }
}
