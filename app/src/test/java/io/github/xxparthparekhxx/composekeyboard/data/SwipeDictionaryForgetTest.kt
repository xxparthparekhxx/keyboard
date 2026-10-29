package io.github.xxparthparekhxx.composekeyboard.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * B3: every hand-typed typo was learned, and nothing could take one back.
 *
 * A word learn() promotes must score the same in the running dictionary as it
 * does after the next start (it used to drop from USER_BASE_SCORE + boost to
 * USER_BASE_SCORE), and forget() must be able to take the word back out of the
 * lexicon, the decoder's buckets, the learned-word file and the trie.
 */
@RunWith(RobolectricTestRunner::class)
class SwipeDictionaryForgetTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val lexicon = "hello\t150\nhelp\t140\nhelmet\t130\n"

    private fun dictionary(text: String = lexicon) =
        SwipeDictionaryTest.loadedDictionary(tmp.root, text)

    private fun SwipeDictionary.scoreOf(word: String): Int {
        val (words, scores) = allWords()
        val index = words.indexOf(word)
        assertTrue("$word is not in the lexicon", index >= 0)
        return scores[index]
    }

    @Test
    fun promotedWord_keepsItsScoreAcrossAReload() {
        val first = dictionary()
        repeat(3) { first.learn("quizzify") }
        val liveScore = first.scoreOf("quizzify")
        first.persistLearnedWords()

        val reloaded = dictionary()
        assertEquals(liveScore, reloaded.scoreOf("quizzify"))
    }

    @Test
    fun forget_removesAPromotedWordAndAsksForARebuild() {
        val dict = dictionary()
        repeat(3) { dict.learn("quizzify") }
        assertTrue("quizzify" in dict.allWords().first)
        val revision = dict.lexiconVersion

        assertTrue(dict.forget("quizzify"))

        assertTrue("quizzify" !in dict.allWords().first)
        assertTrue("quizzify" !in dict.getCompletions("qui"))
        assertTrue(
            "forget must move lexiconVersion so the neural trie rebuilds",
            dict.lexiconVersion > revision
        )
    }

    @Test
    fun forget_removesTheBoostFromAShippedWordButKeepsTheWord() {
        val dict = dictionary()
        val baseScore = dict.scoreOf("hello")
        repeat(2) { dict.learn("hello") }
        assertEquals(baseScore + 12, dict.scoreOf("hello"))

        assertTrue(dict.forget("hello"))

        assertEquals(baseScore, dict.scoreOf("hello"))
        assertTrue("a shipped word stays in the lexicon", "hello" in dict.allWords().first)
        assertEquals("learning again starts over", baseScore + 6, dict.learn("hello"))
    }

    @Test
    fun forget_nothingLearnedChangesNothing() {
        val dict = dictionary()
        assertTrue(!dict.forget("hello"))
        assertEquals(150, dict.scoreOf("hello"))
    }

    @Test
    fun forgottenWord_staysForgottenAfterAReload() {
        val first = dictionary()
        repeat(3) { first.learn("quizzify") }
        first.persistLearnedWords()
        assertTrue("quizzify" in dictionary().allWords().first)

        assertTrue(dictionary().forget("quizzify"))

        assertTrue("quizzify" !in dictionary().allWords().first)
    }

    @Test
    fun forgottenWord_losesItsLearnedCasing() {
        val dict = dictionary()
        repeat(2) { dict.learn("Helpful", deliberateCasing = true) }
        assertEquals("Helpful", dict.getDisplayForm("helpful"))

        assertTrue(dict.forget("helpful"))

        assertEquals("helpful", dict.getDisplayForm("helpful"))
    }
}
