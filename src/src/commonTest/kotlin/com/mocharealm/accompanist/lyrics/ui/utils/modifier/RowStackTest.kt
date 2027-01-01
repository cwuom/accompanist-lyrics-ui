package com.mocharealm.accompanist.lyrics.ui.utils.modifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RowStackTest {
    private fun tops(tops: List<Int?>, heights: List<Int>, focus: Int, squeeze: Int = 0) =
        tops.indices.map { resolveRowTop(it, focus, squeeze, tops::getOrNull) { row -> heights[row] } }

    @Test
    fun `rows that keep their distance stay where their springs put them`() {
        val rows = listOf(0, 100, 210, 330)
        for (focus in rows.indices) assertEquals(rows, tops(rows, List(4) { 100 }, focus))
    }

    @Test
    fun `rows that lag behind give way to the sung row on both sides`() {
        // Above the sung row they are still too low, below it still too high
        assertEquals(listOf(0, 100, 200, 300, 400), tops(listOf(60, 130, 200, 270, 390), List(5) { 100 }, focus = 2))
    }

    @Test
    fun `a row that is still shrinking keeps the next one away`() {
        assertEquals(listOf(0, 160, 260), tops(listOf(0, 100, 200), listOf(160, 100, 100), focus = 0))
    }

    @Test
    fun `empty edges may overlap but an empty row has none`() {
        assertEquals(listOf(0, 84), tops(listOf(0, 70), listOf(100, 100), focus = 0, squeeze = 16))
        assertEquals(listOf(0, 100, 100), tops(listOf(0, 70, 70), listOf(100, 0, 100), focus = 0, squeeze = 0))
        assertEquals(listOf(0, 100), tops(listOf(0, 70), listOf(100, 0), focus = 0, squeeze = 16))
    }

    @Test
    fun `rows that are not on screen do not hold the others`() {
        val rows = tops(listOf(null, null, 50, 60), List(4) { 100 }, focus = 0)
        assertNull(rows[0])
        assertEquals(listOf(50, 150), rows.drop(2))
    }
}
