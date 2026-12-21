package io.github.xxparthparekhxx.composekeyboard.input.swipe.nn

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class SwipeNetTest {

    @Test
    fun keyCentresFor_packsNormalizedCoordinatesWithoutCosineExpansion() {
        val keyX = FloatArray(26) { it / 25f }
        val keyY = FloatArray(26) { (it % 3) / 2f }

        val centres = SwipeNet.keyCentresFor(keyX, keyY)

        assertEquals(2 * SwipeNet.ALPHABET, centres.size)
        for (i in 0 until SwipeNet.ALPHABET) {
            assertEquals(keyX[i], centres[i * 2], 0f)
            assertEquals(keyY[i], centres[i * 2 + 1], 0f)
        }
    }

    @Test
    fun load_and_forward_runsCleanlyOnModelAsset() {
        val assetCandidates = listOf(
            File("src/main/assets/swipe_encoder.castfile.bin"),
            File("app/src/main/assets/swipe_encoder.castfile.bin"),
            File("../app/src/main/assets/swipe_encoder.castfile.bin")
        )
        val assetFile = assetCandidates.firstOrNull { it.exists() }
        assertNotNull("swipe_encoder.castfile.bin not found in test search paths", assetFile)

        val net = FileInputStream(assetFile!!).use { SwipeNet.load(it) }
        assertNotNull(net)

        // Test forward pass with normalized coordinates (e.g. straight line diagonal)
        val xy = FloatArray(SwipeNet.T_IN * 2) { i ->
            val t = (i / 2).toFloat() / (SwipeNet.T_IN - 1)
            t // x in 0..1, y in 0..1
        }
        val keyX = FloatArray(26) { 0.5f }
        val keyY = FloatArray(26) { 0.5f }
        val centres = SwipeNet.keyCentresFor(keyX, keyY)

        net.forward(xy, centres)

        assertEquals(SwipeNet.T_OUT * (SwipeNet.ALPHABET + 1), net.emissions.size)
        for (e in net.emissions) {
            assertFalse("Emissions contained NaN", e.isNaN())
            assertFalse("Emissions contained positive infinity", e == Float.POSITIVE_INFINITY)
            assertTrue("Emissions should be log-probabilities (<= 0)", e <= 0.001f)
        }
    }
}
