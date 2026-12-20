package io.github.xxparthparekhxx.composekeyboard.input.swipe.nn

import java.io.InputStream
import kotlin.math.ln

/**
 * The swipe encoder, as compiled Kotlin.
 *
 * [GeneratedSwipeEncoder] is the output of castfile, a compiler from ONNX
 * models to plain source code, run on the encoder's ONNX export with
 * `--target kotlin --kt-float-madd` (plain Float multiply-then-add per step,
 * the way this net was written by hand). This class is a thin adapter that
 * keeps the API the decoder was written against.
 *
 * The compiled graph takes the raw trace (planar, [2, T_IN]) plus the 26 key
 * centres and does everything itself: Savitzky-Golay smoothing, curvature, the
 * temporal convolutional trunk, the cosine basis sampling and the CTC emission
 * log-softmax. The adapter therefore only repacks inputs; it passes the
 * normalized interleaved key centres straight to the graph.
 *
 * Reads `assets/swipe_encoder.castfile.bin`, the weights blob that castfile
 * writes beside the generated class.
 */
class SwipeNet private constructor(private val net: GeneratedSwipeEncoder) {

    private val trace = net.inputs[0]
    private val keys = net.inputs[1]
    private val gateLogits = FloatArray(T_OUT)

    init {
        require(trace.size == 2 * T_IN && keys.size == 2 * ALPHABET) {
            "encoder inputs are ${trace.size} and ${keys.size} floats, expected ${2 * T_IN} and ${2 * ALPHABET}"
        }
        require(net.outputs[0].size == T_OUT * (ALPHABET + 1) && net.outputs[1].size == T_OUT) {
            "encoder outputs do not have the expected shape"
        }
    }

    /** Per-timestep log emissions over 26 letters + blank, row-major [t][27]. */
    val emissions: FloatArray get() = net.outputs[0]

    /**
     * Raw gate logits, one per output step. The compiled graph returns
     * sigmoid(gate), so this is its logit, recovered with the probability
     * clamped to the f32 range (accurate to f32 rounding except where the gate
     * saturates).
     */
    val gate: FloatArray
        get() {
            val p = net.outputs[1]
            for (t in 0 until T_OUT) {
                val q = p[t].coerceIn(1e-30f, 1f - 1.1920929e-7f)
                gateLogits[t] = ln(q / (1f - q))
            }
            return gateLogits
        }

    /**
     * Runs the network.
     *
     * @param xy trajectory as [x0,y0,x1,y1,...], [T_IN] points, already resampled
     *           uniformly in time and normalized to the keyboard's [0,1] box.
     * @param keyCentres interleaved normalized (x, y) key centres for the active layout.
     */
    fun forward(xy: FloatArray, keyCentres: FloatArray) {
        require(keyCentres.size == 2 * ALPHABET) {
            "key centres contain ${keyCentres.size} floats, expected ${2 * ALPHABET}"
        }
        // The graph wants the trace planar: all x, then all y.
        for (t in 0 until T_IN) {
            trace[t] = xy[2 * t]
            trace[T_IN + t] = xy[2 * t + 1]
        }
        keyCentres.copyInto(keys)
        net.run()
    }

    companion object {
        const val T_IN = 64
        const val T_OUT = 32
        const val ALPHABET = 26
        const val N_DCT = 8
        const val N_COEFF = N_DCT * N_DCT

        /**
         * Packs normalized per-key centres as interleaved (x, y) values. The
         * generated encoder computes its own cosine basis from these coordinates.
         */
        fun keyCentresFor(keyX: FloatArray, keyY: FloatArray): FloatArray {
            require(keyX.size == ALPHABET && keyY.size == ALPHABET) {
                "expected $ALPHABET x/y key centres"
            }
            val centres = FloatArray(2 * ALPHABET)
            for (i in 0 until ALPHABET) {
                centres[i * 2] = keyX[i]
                centres[i * 2 + 1] = keyY[i]
            }
            return centres
        }

        /** Reads the castfile weights blob (`swipe_encoder.castfile.bin`). */
        fun load(stream: InputStream): SwipeNet = SwipeNet(GeneratedSwipeEncoder(stream))
    }
}
