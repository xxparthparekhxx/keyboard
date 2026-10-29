package io.github.xxparthparekhxx.composekeyboard.input.voice

import android.app.Application
import io.github.xxparthparekhxx.composekeyboard.R
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * D2 and D6 for the downloader: a failed or abandoned download must not leave
 * a partial model on disk, a full disk must fail before the transfer starts,
 * and failures must be reported with translated text rather than
 * `Throwable.message`.
 */
@RunWith(RobolectricTestRunner::class)
class WhisperModelStoreDownloadTest {

    private lateinit var context: Application
    private lateinit var modelDir: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        modelDir = File(context.filesDir, WhisperModelStore.MODELS_DIR)
    }

    @After
    fun tearDown() {
        modelDir.deleteRecursively()
    }

    @Test
    fun failedDownload_removesThePartialFile() = runBlocking {
        val store = storeWith(
            FakeConnection(body = ByteArray(4_096), failAfterBytes = 2_048)
        )

        store.download()

        assertTrue(store.state.value is WhisperModelState.Failed)
        assertFalse("a half-written model must not stay on disk", tmpFile().exists())
    }

    @Test
    fun delete_removesALeftoverPartialFile() = runBlocking {
        modelDir.mkdirs()
        tmpFile().writeBytes(ByteArray(1_024))
        val store = storeWith(FakeConnection())

        store.delete()

        assertFalse("deleting the model must also drop a leftover tmp", tmpFile().exists())
    }

    @Test
    fun download_refusesToStartWhenThereIsNoRoomForIt() = runBlocking {
        var opened = false
        val store = WhisperModelStore(
            context,
            { opened = true; FakeConnection() },
            { WhisperModelStore.EXPECTED_BYTES - 1 }
        )

        store.download()

        assertFalse("the transfer must not start on a full disk", opened)
        val failed = store.state.value
        assertTrue(failed is WhisperModelState.Failed)
        assertEquals(
            R.string.model_no_space,
            (failed as WhisperModelState.Failed).messageRes
        )
        assertFalse(tmpFile().exists())
    }

    @Test
    fun failedDownload_neverShowsRawExceptionText() = runBlocking {
        val store = storeWith(
            FakeConnection(
                connectFailure = IOException(
                    "open failed: EACCES (Permission denied) ${context.filesDir}/models/ggml-tiny.en.bin.tmp"
                )
            )
        )

        store.download()

        val failed = store.state.value as? WhisperModelState.Failed
        assertNotNull(failed)
        // A raw exception message would be untranslated and could carry the
        // cache path; only resource IDs reach the UI.
        assertEquals(
            R.string.model_download_failed_generic,
            failed?.messageRes
        )
    }

    @Test
    fun httpError_isReportedWithTheTranslatedMessage() = runBlocking {
        val store = storeWith(FakeConnection(code = 503))

        store.download()

        val failed = store.state.value as? WhisperModelState.Failed
        assertEquals(R.string.model_download_http, failed?.messageRes)
    }

    private fun storeWith(connection: FakeConnection): WhisperModelStore =
        WhisperModelStore(context, { connection }, { Long.MAX_VALUE })

    private fun tmpFile(): File =
        File(modelDir, "${WhisperModelStore.FILE_NAME}.tmp")

    /**
     * Minimal stand-in for the model host. [body] plus [failAfterBytes] models
     * a connection that drops mid-transfer, which is the case that used to
     * leave a 70 MB tmp file behind.
     */
    private class FakeConnection(
        private val code: Int = 200,
        private val body: ByteArray = ByteArray(0),
        private val failAfterBytes: Int = -1,
        private val connectFailure: Throwable? = null
    ) : HttpURLConnection(URL("https://example.invalid/ggml-tiny.en.bin")) {

        override fun connect() {
            connectFailure?.let { throw it }
        }

        override fun disconnect() {}

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = code

        override fun getInputStream(): InputStream = object : InputStream() {
            private var position = 0

            override fun read(): Int {
                if (failAfterBytes >= 0 && position >= failAfterBytes) {
                    throw IOException("connection reset")
                }
                if (position >= body.size) return -1
                return body[position++].toInt() and 0xff
            }
        }
    }
}
