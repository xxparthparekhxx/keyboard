package io.github.xxparthparekhxx.composekeyboard.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import io.github.xxparthparekhxx.composekeyboard.service.ComposeInputMethodService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Captures must react to the clipboard content changing, not to the keyboard
 * simply regaining focus: re-seeing the same clip never refreshes its
 * timestamp, a deleted clip stays deleted while its content is still current,
 * and nothing is recorded while this keyboard is not the selected IME.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35]) // SDK 36+ needs Java 21; 35 is the newest this suite runs (see ComposeInputMethodServiceTest).
class ClipboardHistoryCaptureTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val clipboard: ClipboardManager =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private val historyFile get() = File(context.filesDir, "clipboard_history.json")
    private val corruptFile get() = File(context.filesDir, "clipboard_history.json.corrupt")

    @Before
    fun resetState() {
        historyFile.delete()
        corruptFile.delete()
        selectOurIme()
    }

    @Test
    fun capture_skipsRecordingWhenAnotherKeyboardIsSelected() {
        putDefaultIme("com.example.otherkeyboard/.OtherImeService")
        setPrimaryText("hello")
        val manager = ClipboardHistoryManager(context)
        manager.captureCurrentClip()

        val history = awaitHistory(manager) { true }
        assertTrue(history.isEmpty())
    }

    @Test
    fun capture_recordsWhenThisKeyboardIsSelected() {
        setPrimaryText("hello")
        val manager = ClipboardHistoryManager(context)
        manager.captureCurrentClip()

        val history = awaitHistory(manager) { history -> history.size == 1 }
        assertEquals("hello", history.first().text)
    }

    @Test
    fun capture_reSeeingTheSameClip_neitherRefreshesTimestampNorMoves() {
        setPrimaryText("first")
        val manager = ClipboardHistoryManager(context)
        manager.captureCurrentClip()

        val history = awaitHistory(manager) { history -> history.size == 1 }
        val captured = history.first()

        Thread.sleep(30)
        manager.captureCurrentClip()
        Thread.sleep(100)

        assertEquals(listOf(captured), manager.history.value)
    }

    @Test
    fun capture_deletedClip_staysGoneUntilTheClipboardChanges() {
        setPrimaryText("alpha")
        val manager = ClipboardHistoryManager(context)
        manager.captureCurrentClip()
        val captured = awaitHistory(manager) { history -> history.size == 1 }.first()

        manager.deleteClip(captured.id)
        awaitHistory(manager) { history -> history.isEmpty() }

        // A field regains focus while the very same clip is still current.
        manager.captureCurrentClip()
        settle()
        assertFalse(manager.history.value.any { it.text == "alpha" })

        // The clipboard content changes: the new clip is recorded, alpha stays gone.
        setPrimaryText("beta")
        manager.captureCurrentClip()
        settle()
        assertEquals("beta", manager.history.value.first().text)
        assertFalse(manager.history.value.any { it.text == "alpha" })
    }

    /**
     * API < 26 has no clip timestamps, so identity is the text digest: a clip
     * re-copied verbatim carries the same identity, and a deleted clip stays
     * gone even though the very same content is back on the clipboard.
     */
    @Test
    @Config(sdk = [24])
    fun capture_deletedClip_onDigestIdentities_staysGoneEvenWhenReSeen() {
        setPrimaryText("alpha")
        val manager = ClipboardHistoryManager(context)
        manager.captureCurrentClip()
        val captured = awaitHistory(manager) { history -> history.size == 1 }.first()
        manager.deleteClip(captured.id)
        awaitHistory(manager) { history -> history.isEmpty() }

        // The same text is copied again; the digest identity is unchanged.
        setPrimaryText("alpha")
        manager.captureCurrentClip()
        settle()
        assertTrue(manager.history.value.isEmpty())

        setPrimaryText("beta")
        manager.captureCurrentClip()
        settle()
        assertEquals("beta", manager.history.value.first().text)
    }

    @Test
    fun capture_clearedClips_stayGoneUntilTheClipboardChanges() {
        setPrimaryText("alpha")
        val manager = ClipboardHistoryManager(context)
        manager.captureCurrentClip()
        awaitHistory(manager) { history -> history.size == 1 }

        manager.clearAllUnpinned()
        awaitHistory(manager) { history -> history.isEmpty() }

        manager.captureCurrentClip()
        settle()
        assertTrue(manager.history.value.isEmpty())
    }

    @Test
    fun capture_truncatesVeryLongClips() {
        val text = "x".repeat(ClipboardHistoryManager.MAX_CLIP_CHARS + 10)
        val manager = ClipboardHistoryManager(context)
        manager.addClip(text)

        val history = awaitHistory(manager) { history -> history.size == 1 }
        assertEquals(ClipboardHistoryManager.MAX_CLIP_CHARS, history.first().text.length)
    }

    @Test
    fun loadHistory_skipsAMalformedEntry_keepsTheRest() {
        val now = System.currentTimeMillis()
        historyFile.writeText(
            """[
                {"id":"good1","text":"first","timestamp":$now,"isPinned":false},
                "not an object",
                {"id":"bad","timestamp":$now},
                {"id":"good2","text":"second","timestamp":$now,"isPinned":false}
            ]"""
        )
        val manager = ClipboardHistoryManager(context)

        val history = awaitHistory(manager) { history -> history.size == 2 }
        assertEquals(setOf("first", "second"), history.map { it.text }.toSet())
        // Only a wholly unreadable file is quarantined, not one with bad entries.
        assertFalse(historyFile.parentFile?.list()?.any { it.endsWith(".corrupt") } ?: false)
    }

    @Test
    fun loadHistory_renamesAnUnreadableFile_andStartsFresh() {
        val original = "definitely not json"
        historyFile.writeText(original)
        val manager = ClipboardHistoryManager(context)

        assertTrue(awaitCorruptFile())
        assertTrue(manager.history.value.isEmpty())
        assertFalse(historyFile.exists())
        assertEquals(original, corruptFile.readText())
    }

    @Test
    fun capture_afterProcessRestart_keepsAStoredClipsAge() {
        // A clip copied 50 minutes ago is still on the clipboard when the
        // keyboard process restarts. Its first sighting in the new process
        // must not restart its one-hour expiry.
        val copiedAt = System.currentTimeMillis() - 50 * 60 * 1000L
        historyFile.writeText(
            org.json.JSONArray().put(
                org.json.JSONObject()
                    .put("id", "stored")
                    .put("text", "still on the clipboard")
                    .put("timestamp", copiedAt)
                    .put("isPinned", false)
            ).toString()
        )
        setPrimaryText("still on the clipboard")
        val manager = ClipboardHistoryManager(context)
        awaitHistory(manager) { history -> history.size == 1 }

        manager.captureCurrentClip()
        settle()

        assertEquals(copiedAt, manager.history.value.single().timestamp)
    }

    private fun setPrimaryText(text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText("text", text))
        // The Robolectric clock (clip timestamps are uptime-based) does not
        // advance by itself; without a sleep consecutive clips can carry the
        // same timestamp and look identical to the identity check.
        SystemClock.sleep(15)
    }

    /**
     * Points the system's selected-IME setting at another keyboard (or ours).
     * Ours is derived the same way the manager derives it, because the
     * Robolectric application's package name is not the app's.
     */
    private fun putDefaultIme(component: String) {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD,
            component
        )
    }

    private fun selectOurIme() =
        putDefaultIme(
            ComponentName(context, ComposeInputMethodService::class.java).flattenToShortString()
        )

    private fun awaitCorruptFile(): Boolean {
        val deadline = System.currentTimeMillis() + 5_000
        while (!corruptFile.exists() && System.currentTimeMillis() < deadline) {
            Thread.sleep(5)
        }
        return corruptFile.exists()
    }

    /** Waits a short while, long enough for the async captures to flush. */
    private fun settle() {
        Thread.sleep(300)
    }

}
