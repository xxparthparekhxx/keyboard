package io.github.xxparthparekhxx.composekeyboard.ui.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

/** The strip shows what fits, in order, and never a word cut to "…". */
class SuggestionFitTest {

    @Test
    fun everySuggestionShows_whenTheyAllFit() {
        assertEquals(3, SuggestionFit.count(listOf(60f, 70f, 80f), availableDp = 400f))
    }

    @Test
    fun theTailIsDropped_whenItWouldNeedCutting() {
        // 60 + (1 + 70) + (1 + 80) = 212: the third word does not fit in 200.
        assertEquals(2, SuggestionFit.count(listOf(60f, 70f, 80f), availableDp = 200f))
    }

    @Test
    fun aShortWordAfterALongOneDoesNotJumpTheQueue() {
        // Order is rank: once one word does not fit, nothing after it shows.
        assertEquals(1, SuggestionFit.count(listOf(60f, 300f, 20f), availableDp = 200f))
    }

    @Test
    fun theFirstSuggestionAlwaysShows_evenWhenItAloneIsTooWide() {
        assertEquals(1, SuggestionFit.count(listOf(500f, 40f), availableDp = 100f))
    }

    @Test
    fun anExactFitStillShows() {
        assertEquals(2, SuggestionFit.count(listOf(60f, 70f), availableDp = 131f))
        assertEquals(1, SuggestionFit.count(listOf(60f, 70f), availableDp = 130f))
    }

    @Test
    fun nothingToShow_showsNothing() {
        assertEquals(0, SuggestionFit.count(emptyList(), availableDp = 300f))
    }
}
