package io.github.xxparthparekhxx.composekeyboard.input.swipe.nn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B5: [SwipeBeam.bumpScore] runs on the main thread for almost every typed
 * word, and it used to build the word → index map on first use — a 150k-entry
 * HashMap inside the IME's input handling. The map now comes out of [SwipeBeam.build],
 * which already runs off the main thread.
 */
class SwipeBeamWordIndexTest {

    @Test
    fun bumpScore_walksTheTrieForKnownAndMissingWords() {
        val beam = SwipeBeam.build(listOf("hello", "help", "world"), intArrayOf(100, 90, 80))

        assertTrue(beam.bumpScore("help", 200))
        assertTrue(beam.bumpScore("world", 210))
        assertTrue(!beam.bumpScore("absent", 200))
    }

    @Test
    fun bumpScore_handlesWordsThatShareTheSameLetterPath() {
        val beam = SwipeBeam.build(listOf("dont", "don't", "hello"), intArrayOf(100, 90, 80))
        assertTrue(beam.bumpScore("don't", 220))
        assertTrue(beam.bumpScore("dont", 210))
        assertTrue(!beam.bumpScore("donut", 200))
    }
}
