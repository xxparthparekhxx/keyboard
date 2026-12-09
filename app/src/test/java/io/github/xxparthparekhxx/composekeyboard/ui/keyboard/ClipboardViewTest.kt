package io.github.xxparthparekhxx.composekeyboard.ui.keyboard

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.xxparthparekhxx.composekeyboard.R
import io.github.xxparthparekhxx.composekeyboard.data.ClipboardHistoryManager
import io.github.xxparthparekhxx.composekeyboard.data.awaitHistory
import io.github.xxparthparekhxx.composekeyboard.theme.ComposeKeyboardTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClipboardViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val historyFile get() = File(context.filesDir, "clipboard_history.json")

    @Before
    fun resetHistoryFile() {
        historyFile.delete()
    }

    @Test
    fun pin21stClip_showsPinLimitBannerInPanel() {
        val now = System.currentTimeMillis()
        val persisted = JSONArray()
        for (i in 1..ClipboardHistoryManager.MAX_PINNED) {
            persisted.put(
                JSONObject()
                    .put("id", "pin$i")
                    .put("text", "pinned $i")
                    .put("timestamp", now - i * 1_000L)
                    .put("isPinned", true)
            )
        }
        persisted.put(
            JSONObject()
                .put("id", "clip21")
                .put("text", "unpinned 21")
                .put("timestamp", now)
                .put("isPinned", false)
        )
        historyFile.writeText(persisted.toString())

        val manager = ClipboardHistoryManager(context)
        awaitHistory(manager) { it.size == ClipboardHistoryManager.MAX_PINNED + 1 }

        composeRule.setContent {
            ComposeKeyboardTheme {
                ClipboardView(
                    clipboardManager = manager,
                    hapticEnabled = false,
                    isSearching = false,
                    searchQuery = "",
                    onStartSearch = {},
                    onClearQuery = {},
                    onEndSearch = {},
                    onClipSelected = {},
                    onClose = {}
                )
            }
        }

        val pinDesc = context.getString(R.string.desc_pin_clip)
        val limitMsg = context.getString(R.string.clip_pin_limit, ClipboardHistoryManager.MAX_PINNED)

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("unpinned 21"))
        composeRule.onNodeWithContentDescription(pinDesc).performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching { composeRule.onNodeWithText(limitMsg).assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithText(limitMsg).assertIsDisplayed()
    }

    @Test
    fun clearButton_asksForConfirmation_cancelKeepsUnpinnedClips() {
        val manager = seedPinnedAndUnpinned()
        composeRule.setContent {
            ComposeKeyboardTheme {
                ClipboardView(
                    clipboardManager = manager,
                    hapticEnabled = false,
                    isSearching = false,
                    searchQuery = "",
                    onStartSearch = {},
                    onClearQuery = {},
                    onEndSearch = {},
                    onClipSelected = {},
                    onClose = {}
                )
            }
        }

        val clearLabel = context.getString(R.string.action_clear)
        val cancelLabel = context.getString(R.string.action_cancel)
        val confirmTitle = context.getString(R.string.clip_confirm_title)

        composeRule.onNodeWithText(clearLabel).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(confirmTitle).assertIsDisplayed()
        composeRule.onNodeWithText(cancelLabel).assertIsDisplayed()
        assertEquals(2, manager.history.value.size)

        composeRule.onNodeWithText(cancelLabel).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(confirmTitle).assertDoesNotExist()
        assertEquals(2, manager.history.value.size)
    }

    @Test
    fun clearButton_confirmClearsOnlyUnpinnedClips() {
        val manager = seedPinnedAndUnpinned()
        composeRule.setContent {
            ComposeKeyboardTheme {
                ClipboardView(
                    clipboardManager = manager,
                    hapticEnabled = false,
                    isSearching = false,
                    searchQuery = "",
                    onStartSearch = {},
                    onClearQuery = {},
                    onEndSearch = {},
                    onClipSelected = {},
                    onClose = {}
                )
            }
        }

        val clearLabel = context.getString(R.string.action_clear)
        val confirmTitle = context.getString(R.string.clip_confirm_title)

        composeRule.onNodeWithText(clearLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(confirmTitle).assertIsDisplayed()

        composeRule.onNodeWithText(clearLabel).performClick()
        val remaining = awaitHistory(manager) { it.size == 1 }
        assertEquals(listOf("pinned keep"), remaining.map { it.text })
        assertTrue(remaining.single().isPinned)
    }

    private fun seedPinnedAndUnpinned(): ClipboardHistoryManager {
        val now = System.currentTimeMillis()
        val persisted = JSONArray()
            .put(
                JSONObject()
                    .put("id", "pin1")
                    .put("text", "pinned keep")
                    .put("timestamp", now - 1_000L)
                    .put("isPinned", true)
            )
            .put(
                JSONObject()
                    .put("id", "unpin1")
                    .put("text", "unpinned drop")
                    .put("timestamp", now)
                    .put("isPinned", false)
            )
        historyFile.writeText(persisted.toString())
        return ClipboardHistoryManager(context).also { manager ->
            awaitHistory(manager) { it.size == 2 }
        }
    }
}
