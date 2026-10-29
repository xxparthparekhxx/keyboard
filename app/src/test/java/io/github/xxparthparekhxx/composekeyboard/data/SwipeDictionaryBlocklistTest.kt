package io.github.xxparthparekhxx.composekeyboard.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/**
 * B2: the shipped lexicon contains slurs, so without a blocklist the strip
 * offers them as completions and a swipe can produce them. A word the user
 * types is a different thing — that is their own vocabulary, so it stays
 * learnable and comes back as a suggestion from then on.
 *
 * Runs against the real shipped assets: the point is that the words really are
 * in `swipe_words.txt` and really are kept out of what the decoder offers.
 */
@RunWith(RobolectricTestRunner::class)
class SwipeDictionaryBlocklistTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    /** The words the audit reproduced with, plus the inflections around them. */
    private val audited = setOf(
        "cun", "cunt", "cunts", "cunty", "cunting",
        "fag", "fags", "faggot", "faggots", "faggotry", "faggoty",
        "nigger", "niggers", "nigga", "niggas",
        "retard", "retards", "retarded"
    )

    @Before
    fun clearLearnedWords() {
        File(context.filesDir, "swipe_user_words.txt").delete()
    }

    /** A fresh instance, so each test loads the assets and the user file again. */
    private fun newDictionary(): SwipeDictionary {
        val dictionary = SwipeDictionary(context, openAsset = { name -> asset(name).inputStream() })
        dictionary.load()
        return dictionary
    }

    private fun asset(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name"),
            File("../app/src/main/assets/$name")
        )
        return candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("asset $name not found in $candidates")
    }

    @Test
    fun shippedAsset_stillContainsTheSlursTheUserMayType() {
        // The words stay in the asset so a user who types one can learn it;
        // load() is what keeps them out of the offered lexicon.
        val words = asset("swipe_words.txt").readLines(Charsets.UTF_8)
            .filter { it.isNotEmpty() && it[0] != '#' && '\t' in it }
            .map { it.substringBefore('\t') }
            .toSet()
        assertTrue("expected a full lexicon, found ${words.size} entries", words.size > 100_000)
        for (word in audited) {
            assertTrue("$word missing from swipe_words.txt; the filter test proves nothing", word in words)
        }
    }

    @Test
    fun shippedLexicon_offersNoBlockedWord() {
        val dictionary = newDictionary()
        val offered = dictionary.allWords().first.toSet()
        assertEquals(emptySet<String>(), offered.intersect(audited))
    }

    @Test
    fun completions_neverOfferABlockedWord() {
        val dictionary = newDictionary()
        assertTrue("expected completions for \"hel\"", dictionary.getCompletions("hel").isNotEmpty())

        for (prefix in listOf("fag", "cun")) {
            val completions = dictionary.getCompletions(prefix)
            assertTrue(
                "blocked words offered for \"$prefix\": $completions",
                completions.none { it in audited }
            )
        }
    }

    @Test
    fun learnedBlockedWord_isOfferedAgain() {
        val dictionary = newDictionary()
        repeat(3) { dictionary.learn("fag") }

        assertEquals("fag", dictionary.getCompletions("fag").first())
        assertTrue("fag" in dictionary.allWords().first)
    }

    @Test
    fun learnedBlockedWord_survivesAReload() {
        val first = newDictionary()
        repeat(3) { first.learn("fag") }
        first.persistLearnedWords()

        val reloaded = newDictionary()
        assertEquals("fag", reloaded.getCompletions("fag").first())
        // Its unlearned siblings stay blocked.
        assertFalse("faggot" in reloaded.allWords().first)
    }
}
