package io.github.xxparthparekhxx.composekeyboard.input.voice

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal PCM16 little-endian WAV writer. Whisper.cpp accepts WAV and
 * resamples internally; we still record at 16 kHz mono so there is nothing
 * to convert on the hot path.
 */
object WavPcm {
    const val SAMPLE_RATE: Int = 16_000
    const val CHANNELS: Int = 1
    const val BITS_PER_SAMPLE: Int = 16

    fun writeMono16(file: File, samples: ShortArray, sampleRate: Int = SAMPLE_RATE) {
        writeMono16(file, samples, samples.size, sampleRate)
    }

    /**
     * Writes only [sampleCount] samples without copying the recording or
     * allocating a clip-sized ByteBuffer. PCM is emitted through a small chunk.
     */
    fun writeMono16(
        file: File,
        samples: ShortArray,
        sampleCount: Int,
        sampleRate: Int = SAMPLE_RATE
    ) {
        require(sampleCount in 0..samples.size) { "invalid sample count: $sampleCount" }
        val dataBytes = sampleCount * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(CHANNELS.toShort())
            putInt(sampleRate)
            putInt(sampleRate * CHANNELS * BITS_PER_SAMPLE / 8)
            putShort((CHANNELS * BITS_PER_SAMPLE / 8).toShort())
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }
        file.parentFile?.mkdirs()
        BufferedOutputStream(FileOutputStream(file), OUTPUT_BUFFER_BYTES).use { out ->
            out.write(header.array())
            val chunk = ByteArray(OUTPUT_BUFFER_BYTES)
            var from = 0
            while (from < sampleCount) {
                val count = minOf(sampleCount - from, chunk.size / 2)
                for (i in 0 until count) {
                    val value = samples[from + i].toInt()
                    chunk[i * 2] = value.toByte()
                    chunk[i * 2 + 1] = (value ushr 8).toByte()
                }
                out.write(chunk, 0, count * 2)
                from += count
            }
        }
    }

    private const val OUTPUT_BUFFER_BYTES = 8 * 1024
}
