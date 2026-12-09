package io.github.xxparthparekhxx.composekeyboard.ui.keyboard

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import io.github.xxparthparekhxx.composekeyboard.theme.ComposeKeyboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmojiPickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun backspace_repeatsDeleteWhileHeld() {
        var deleteCount = 0
        composeRule.setContent {
            ComposeKeyboardTheme {
                EmojiPicker(
                    hapticEnabled = false,
                    onEmojiSelected = {},
                    onDelete = { deleteCount++ },
                    onSwitchToKeyboard = {}
                )
            }
        }
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("Delete").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(650)
        composeRule.onNodeWithContentDescription("Delete").performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        assertTrue("Expected holding Delete to repeat, got $deleteCount", deleteCount >= 3)
    }

    @Test
    fun backspace_exposesButtonRoleAndClickSemantics() {
        var deleteCount = 0
        composeRule.setContent {
            ComposeKeyboardTheme {
                EmojiPicker(
                    hapticEnabled = false,
                    onEmojiSelected = {},
                    onDelete = { deleteCount++ },
                    onSwitchToKeyboard = {}
                )
            }
        }

        val node = composeRule.onNodeWithContentDescription("Delete")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        node.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals(1, deleteCount)
    }
}
