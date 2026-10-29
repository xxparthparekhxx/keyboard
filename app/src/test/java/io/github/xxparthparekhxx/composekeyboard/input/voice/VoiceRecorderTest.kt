package io.github.xxparthparekhxx.composekeyboard.input.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * D5: the recorder has to tell speech from room noise, otherwise Whisper
 * invents a sentence over silence and types it.
 */
class VoiceRecorderTest {

    @Test
    fun `digital silence has no energy`() {
        assertEquals(0.0, voiceRms(ShortArray(1_600), 1_600), 0.001)
    }

    @Test
    fun `room noise stays under the speech threshold`() {
        val noise = ShortArray(1_600) { 40 }
        assertTrue(voiceRms(noise, noise.size) < MIN_SPEECH_RMS)
    }

    @Test
    fun `a spoken-level tone clears the speech threshold`() {
        val tone = ShortArray(1_600) { i ->
            (3_000 * sin(2 * PI * i / 40.0)).toInt().toShort()
        }
        assertTrue(voiceRms(tone, tone.size) > MIN_SPEECH_RMS)
    }

    @Test
    fun `energy is measured only over the recorded samples`() {
        val samples = ShortArray(1_600)
        samples[1_500] = 30_000
        assertEquals(0.0, voiceRms(samples, 1_000), 0.001)
        assertTrue(voiceRms(samples, 1_600) > MIN_SPEECH_RMS)
    }

    @Test
    fun `the threshold sits between the two`() {
        assertFalse(MIN_SPEECH_RMS <= 40.0)
        assertTrue(MIN_SPEECH_RMS < 3_000.0)
    }
}
