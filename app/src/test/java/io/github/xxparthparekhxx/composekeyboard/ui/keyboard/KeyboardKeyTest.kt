package io.github.xxparthparekhxx.composekeyboard.ui.keyboard

import android.view.inputmethod.EditorInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import io.github.xxparthparekhxx.composekeyboard.data.KeyModel
import io.github.xxparthparekhxx.composekeyboard.data.KeyType
import io.github.xxparthparekhxx.composekeyboard.data.KeyboardMode
import io.github.xxparthparekhxx.composekeyboard.theme.ComposeKeyboardTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Press handling of [KeyboardKey], which runs through `pointerInput` rather
 * than a click modifier: a short tap types the key, a hold on a key with one
 * alternate commits the alternate, and a hold on a plain key still types that
 * key once (A1).
 *
 * The long-press timeout is a coroutine delay on the composition's scope, so
 * the tests advance the Compose clock rather than sleeping.
 */
@RunWith(RobolectricTestRunner::class)
class KeyboardKeyTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val presses = mutableListOf<KeyType>()
    private val alternates = mutableListOf<String>()

    private fun showKey(key: KeyModel) {
        composeRule.setContent {
            ComposeKeyboardTheme {
                KeyboardKey(
                    key = key,
                    mode = KeyboardMode.LOWERCASE,
                    imeAction = EditorInfo.IME_ACTION_UNSPECIFIED,
                    hapticEnabled = false,
                    onKeyPress = { presses += it },
                    onPopupSelected = { alternates += it }
                )
            }
        }
    }

    @Test
    fun shortTap_typesTheKeyOnce() {
        showKey(KeyModel(KeyType.Character("x")))

        composeRule.onNodeWithContentDescription("x").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf<KeyType>(KeyType.Character("x")), presses)
        assertEquals(emptyList<String>(), alternates)
    }

    @Test
    fun holdWithoutAlternates_stillTypesTheKeyOnce() {
        showKey(KeyModel(KeyType.Character("x")))
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("x").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithContentDescription("x").performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        assertEquals(listOf<KeyType>(KeyType.Character("x")), presses)
        assertEquals(emptyList<String>(), alternates)
    }

    @Test
    fun holdWithOneAlternate_commitsTheAlternateInsteadOfTheKey() {
        showKey(KeyModel(KeyType.Character("r", listOf("4"))))
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("r").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onNodeWithContentDescription("r").performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        assertEquals(emptyList<KeyType>(), presses)
        assertEquals(listOf("4"), alternates)
    }
}
