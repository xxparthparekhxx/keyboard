package io.github.xxparthparekhxx.composekeyboard.input.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * D5: the recorder has to tell speech from room noise, otherwise Whisper
 * invents a sentence over silence and types it. H-1: it must not reject
 * ordinary speech because the clip around it is quiet.
 */
class VoiceRecorderTest {

    private val window = WavPcm.SAMPLE_RATE / 10

    /** A tone whose RMS is [rms], standing in for voiced speech. */
    private fun tone(samples: Int, rms: Double): ShortArray {
        val amplitude = rms * Math.sqrt(2.0)
        return ShortArray(samples) { i -> (amplitude * sin(2 * PI * i / 40.0)).toInt().toShort() }
    }

    @Test
    fun `digital silence has no energy`() {
        assertEquals(0.0, loudestWindowRms(ShortArray(1_600), 1_600, window), 0.001)
    }

    @Test
    fun `room noise stays under the speech threshold`() {
        val noise = ShortArray(3 * WavPcm.SAMPLE_RATE) { 10 }
        assertTrue(loudestWindowRms(noise, noise.size, window) < MIN_SPEECH_RMS)
    }

    @Test
    fun `speech at typing distance followed by a pause clears the threshold`() {
        // 1.5 s at ~70 dB SPL (about 250 RMS) then 1.5 s of a quiet room. The
        // whole-clip average is about 177, which the old bar of 300 rejected.
        val speech = tone(WavPcm.SAMPLE_RATE * 3 / 2, 250.0)
        val clip = speech + ShortArray(WavPcm.SAMPLE_RATE * 3 / 2) { 10 }
        assertTrue(loudestWindowRms(clip, clip.size, window) >= MIN_SPEECH_RMS)
    }

    @Test
    fun `energy is measured only over the recorded samples`() {
        val samples = ShortArray(1_600)
        samples[1_500] = 30_000
        assertEquals(0.0, loudestWindowRms(samples, 1_000, window), 0.001)
        assertTrue(loudestWindowRms(samples, 1_600, window) > MIN_SPEECH_RMS)
    }

    @Test
    fun `the threshold sits between a quiet room and quiet speech`() {
        assertFalse(MIN_SPEECH_RMS <= 10.0)
        assertTrue(MIN_SPEECH_RMS < 250.0)
    }
}
