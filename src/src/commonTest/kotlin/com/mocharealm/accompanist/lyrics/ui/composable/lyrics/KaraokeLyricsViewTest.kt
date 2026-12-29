package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeLyricsViewTest {

    @Test
    fun `resolveFocusedLineScrollMode snaps only on initial layout`() {
        assertEquals(
            FocusedLineScrollMode.Snap,
            resolveFocusedLineScrollMode(previousAutoScrollIndex = null, targetIndex = 6)
        )
        assertEquals(
            FocusedLineScrollMode.Animate,
            resolveFocusedLineScrollMode(previousAutoScrollIndex = 5, targetIndex = 6)
        )
        assertEquals(
            FocusedLineScrollMode.Animate,
            resolveFocusedLineScrollMode(previousAutoScrollIndex = 5, targetIndex = 42)
        )
    }

    @Test
    fun `Japanese lyric translation top padding only applies to kana lyrics`() {
        assertEquals(3f, resolveJapaneseLyricTranslationTopPadding("昨日の僕守る為に").value, 0f)
        assertEquals(0f, resolveJapaneseLyricTranslationTopPadding("只是为了守护昨天的我").value, 0f)
        assertEquals(0f, resolveJapaneseLyricTranslationTopPadding("Let it rain").value, 0f)
    }

    @Test
    fun `wrapped row spacing scales only the part of the line height above the font size`() {
        assertEquals(0f, resolveWrappedRowSpacingPx(lineHeightPx = 120f, fontSizePx = 100f, lineSpacingScale = 1f), 0f)
        assertEquals(20f, resolveWrappedRowSpacingPx(lineHeightPx = 120f, fontSizePx = 100f, lineSpacingScale = 2f), 0.001f)
        assertEquals(-10f, resolveWrappedRowSpacingPx(lineHeightPx = 120f, fontSizePx = 100f, lineSpacingScale = 0.5f), 0.001f)
        assertEquals(0f, resolveWrappedRowSpacingPx(lineHeightPx = 90f, fontSizePx = 100f, lineSpacingScale = 2f), 0f)
    }

    @Test
    fun `resolveFocusedLinePlacementSuppressionMs keeps jump transitions suppressed longer`() {
        assertEquals(
            80L,
            resolveFocusedLinePlacementSuppressionMs(previousAutoScrollIndex = null, targetIndex = 6)
        )
        assertEquals(
            0L,
            resolveFocusedLinePlacementSuppressionMs(previousAutoScrollIndex = 5, targetIndex = 6)
        )
        assertEquals(
            220L,
            resolveFocusedLinePlacementSuppressionMs(previousAutoScrollIndex = 5, targetIndex = 42)
        )
        assertEquals(
            0L,
            resolveFocusedLinePlacementSuppressionMs(previousAutoScrollIndex = 6, targetIndex = 6)
        )
    }

    @Test
    fun `shouldSuppressLinePlacementAnimation only disables placement for manual scroll or explicit suppression`() {
        assertEquals(
            true,
            shouldSuppressLinePlacementAnimation(
                isManualScrolling = true,
                suppressPlacementAnimation = false
            )
        )
        assertEquals(
            true,
            shouldSuppressLinePlacementAnimation(
                isManualScrolling = false,
                suppressPlacementAnimation = true
            )
        )
        assertEquals(
            false,
            shouldSuppressLinePlacementAnimation(
                isManualScrolling = false,
                suppressPlacementAnimation = false
            )
        )
    }

    @Test
    fun `shouldSuppressFocusedLinePlacementAnimation keeps offscreen recovery stable`() {
        assertEquals(
            true,
            shouldSuppressFocusedLinePlacementAnimation(
                useManualViewportRecenter = true,
                animateViewportScroll = false,
                placementSuppressionMs = 0L,
                targetItemVisible = true,
                scrollMode = FocusedLineScrollMode.Animate
            )
        )
        assertEquals(
            true,
            shouldSuppressFocusedLinePlacementAnimation(
                useManualViewportRecenter = false,
                animateViewportScroll = false,
                placementSuppressionMs = 0L,
                targetItemVisible = false,
                scrollMode = FocusedLineScrollMode.Animate
            )
        )
        assertEquals(
            false,
            shouldSuppressFocusedLinePlacementAnimation(
                useManualViewportRecenter = false,
                animateViewportScroll = false,
                placementSuppressionMs = 0L,
                targetItemVisible = true,
                scrollMode = FocusedLineScrollMode.Animate
            )
        )
    }

    @Test
    fun `manual viewport recenter waits for next focused line before starting`() {
        assertEquals(
            true,
            shouldWaitForManualViewportRecenter(
                manualViewportRecenterPending = true,
                manualViewportRecenterTriggerIndex = 8,
                animateViewportScroll = false,
                currentFocusIndex = 8
            )
        )
        assertEquals(
            true,
            shouldStartManualViewportRecenter(
                manualViewportRecenterPending = true,
                manualViewportRecenterTriggerIndex = 8,
                animateViewportScroll = false,
                currentFocusIndex = 9
            )
        )
        assertEquals(
            false,
            shouldStartManualViewportRecenter(
                manualViewportRecenterPending = true,
                manualViewportRecenterTriggerIndex = 8,
                animateViewportScroll = false,
                currentFocusIndex = 8
            )
        )
    }

    @Test
    fun `manual viewport recenter durations stay within non linear budget`() {
        assertEquals(260, resolveManualViewportRecenterMainDurationMs(0f))
        assertEquals(299, resolveManualViewportRecenterMainDurationMs(300f))
        assertEquals(536, resolveManualViewportRecenterMainDurationMs(1_200f))
        assertEquals(760, resolveManualViewportRecenterMainDurationMs(5_000f))
        assertEquals(120, resolveManualViewportRecenterRefineDurationMs(0f))
        assertEquals(120, resolveManualViewportRecenterRefineDurationMs(300f))
        assertEquals(180, resolveManualViewportRecenterRefineDurationMs(5_000f))
    }

    @Test
    fun `shouldAnimateVisibleFocusedLineScroll only animates large visible seek jumps`() {
        assertEquals(
            false,
            shouldAnimateVisibleFocusedLineScroll(
                previousAutoScrollIndex = null,
                targetIndex = 6
            )
        )
        assertEquals(
            false,
            shouldAnimateVisibleFocusedLineScroll(
                previousAutoScrollIndex = 5,
                targetIndex = 6
            )
        )
        assertEquals(
            true,
            shouldAnimateVisibleFocusedLineScroll(
                previousAutoScrollIndex = 5,
                targetIndex = 42
            )
        )
    }

    @Test
    fun `resolveFocusedLineViewportDelta keeps target line anchored to configured viewport offset`() {
        assertEquals(
            0f,
            resolveFocusedLineViewportDelta(
                itemOffset = 420,
                viewportStartOffset = 0,
                stableOffsetPx = 300,
                keepAliveZonePx = 120f
            ),
            0.001f
        )
        assertEquals(
            24f,
            resolveFocusedLineViewportDelta(
                itemOffset = 444,
                viewportStartOffset = 0,
                stableOffsetPx = 300,
                keepAliveZonePx = 120f
            ),
            0.001f
        )
    }

    @Test
    fun `shouldRealignFocusedLineAfterLayout skips adjacent line transitions`() {
        assertEquals(
            true,
            shouldRealignFocusedLineAfterLayout(previousAutoScrollIndex = null, targetIndex = 6)
        )
        assertEquals(
            false,
            shouldRealignFocusedLineAfterLayout(previousAutoScrollIndex = 5, targetIndex = 6)
        )
        assertEquals(
            true,
            shouldRealignFocusedLineAfterLayout(previousAutoScrollIndex = 5, targetIndex = 42)
        )
        assertEquals(
            false,
            shouldRealignFocusedLineAfterLayout(previousAutoScrollIndex = 6, targetIndex = 6)
        )
    }

    @Test
    fun `the focus stays equal until another line, gap or intro begins`() {
        val lyrics = SyncedLyrics(
            listOf(
                SyncedLine("one", null, 6_000, 8_000),
                SyncedLine("two", null, 8_000, 9_000),
                SyncedLine("three", null, 20_000, 22_000)
            )
        )
        val ends = intArrayOf(8_000, 9_000, 22_000)
        val changes = mutableListOf<Pair<Int, FocusState>>()
        for (time in 0..23_000 step 10) {
            val focus = lyrics.focusAt(time, ends, emptyMap(), haveDotsIntro = true)
            if (changes.lastOrNull()?.second != focus) changes += time to focus
        }

        assertEquals(
            listOf(
                0 to FocusState(0, emptyList(), null, true),
                6_000 to FocusState(0, listOf(0), null, false),
                8_000 to FocusState(1, listOf(1), null, false),
                9_000 to FocusState(2, emptyList(), 2, false),
                20_000 to FocusState(2, listOf(2), 2, false),
                20_010 to FocusState(2, listOf(2), null, false),
                22_000 to FocusState(2, emptyList(), null, false)
            ),
            changes
        )
    }

    @Test
    fun `an accompaniment brings its main line into focus`() {
        val lyrics = SyncedLyrics(listOf(SyncedLine("main", null, 1_000, 2_000), backing(1_500, 3_000)))

        assertEquals(
            FocusState(1, listOf(0, 1), null, false),
            lyrics.focusAt(2_500, intArrayOf(2_000, 3_000), mapOf(1 to 0), haveDotsIntro = false)
        )
    }

    private fun backing(start: Int, end: Int) = KaraokeLine.AccompanimentKaraokeLine(
        listOf(KaraokeSyllable("ooh", start, end)), null, KaraokeAlignment.Start, start, end
    )
}
