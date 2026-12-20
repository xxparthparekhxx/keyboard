package io.github.xxparthparekhxx.composekeyboard.ui.keyboard

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.xxparthparekhxx.composekeyboard.input.swipe.SwipeConstants
import io.github.xxparthparekhxx.composekeyboard.input.swipe.SwipeTrace
import kotlin.math.pow

/**
 * Pre-allocated point buffers to avoid object allocations in hot draw loop.
 * UI operations run strictly on the Main thread.
 */
private const val MAX_SMOOTH_POINTS = 512
private const val TRAIL_ALPHA_BANDS = 12

/**
 * Drawing buffers belong to one remembered keyboard surface. This avoids
 * class-load-time native Path allocation and prevents concurrent surfaces from
 * mutating the same paths or spline arrays.
 */
internal class SwipeTrailDrawState {
    val smoothX = FloatArray(MAX_SMOOTH_POINTS)
    val smoothY = FloatArray(MAX_SMOOTH_POINTS)
    val trailPaths = Array(TRAIL_ALPHA_BANDS) { Path() }
    val trailBandUsed = BooleanArray(TRAIL_ALPHA_BANDS)
    val easedWidths = FloatArray(TRAIL_ALPHA_BANDS)
    val easedAlphas = FloatArray(TRAIL_ALPHA_BANDS)

    init {
        for (band in 0 until TRAIL_ALPHA_BANDS) {
            val t = (band + 0.5f) / TRAIL_ALPHA_BANDS
            easedWidths[band] = t.pow(1.5f)
            easedAlphas[band] = t.pow(1.3f)
        }
    }
}

/**
 * Paints an authentic Gboard-style glide trail that smoothly follows the finger.
 *
 * Design:
 * - Fluid, tapered ribbon matching Gboard's Material glide tracer.
 * - Continuous quadratic Bézier spline smoothing eliminating touch polygon kinks.
 * - Soft edge anti-aliased bloom layer for silky smooth rendering.
 * - Smooth exponential alpha and width dissipation along the trail.
 * - Clean rounded fingertip cap.
 * - Zero allocations during frame drawing for smooth 120 FPS performance.
 */
internal fun DrawScope.drawSwipeTrail(
    path: SwipeTrace,
    color: Color,
    headWidth: Float,
    state: SwipeTrailDrawState
) {
    val smoothX = state.smoothX
    val smoothY = state.smoothY
    val trailPaths = state.trailPaths
    val trailBandUsed = state.trailBandUsed
    val count = path.size
    if (count < 2) return

    val now = path.timeAt(count - 1)
    var start = count - 1
    while (start > 0 &&
        now - path.timeAt(start - 1) <= SwipeConstants.TRAIL_DURATION_MS &&
        count - start < SwipeConstants.MAX_TRAIL_SEGMENTS
    ) {
        start--
    }

    val activeCount = count - start
    if (activeCount < 2) return

    // --- 1. Compute smoothed spline points ---
    var smoothCount = 0

    if (activeCount == 2) {
        smoothX[0] = path.x(start)
        smoothY[0] = path.y(start)
        smoothX[1] = path.x(start + 1)
        smoothY[1] = path.y(start + 1)
        smoothCount = 2
    } else {
        smoothX[smoothCount] = path.x(start)
        smoothY[smoothCount] = path.y(start)
        smoothCount++

        val firstMidX = (path.x(start) + path.x(start + 1)) * 0.5f
        val firstMidY = (path.y(start) + path.y(start + 1)) * 0.5f
        smoothX[smoothCount] = firstMidX
        smoothY[smoothCount] = firstMidY
        smoothCount++

        for (k in 1 until activeCount - 1) {
            val idx = start + k
            val p0X = (path.x(idx - 1) + path.x(idx)) * 0.5f
            val p0Y = (path.y(idx - 1) + path.y(idx)) * 0.5f

            val p1X = path.x(idx)
            val p1Y = path.y(idx)

            val p2X = (path.x(idx) + path.x(idx + 1)) * 0.5f
            val p2Y = (path.y(idx) + path.y(idx + 1)) * 0.5f

            // Intermediate Bézier step at u = 0.5 for fluid curvature
            if (smoothCount < MAX_SMOOTH_POINTS - 2) {
                val subX = 0.25f * p0X + 0.5f * p1X + 0.25f * p2X
                val subY = 0.25f * p0Y + 0.5f * p1Y + 0.25f * p2Y
                smoothX[smoothCount] = subX
                smoothY[smoothCount] = subY
                smoothCount++
            }

            if (smoothCount < MAX_SMOOTH_POINTS - 1) {
                smoothX[smoothCount] = p2X
                smoothY[smoothCount] = p2Y
                smoothCount++
            }
        }

        // Final point (fingertip head)
        if (smoothCount < MAX_SMOOTH_POINTS) {
            smoothX[smoothCount] = path.x(count - 1)
            smoothY[smoothCount] = path.y(count - 1)
            smoothCount++
        }
    }

    if (smoothCount < 2) return

    val totalSegments = smoothCount - 1
    val baseAlpha = if (color.alpha <= 0.05f) 0.95f else color.alpha

    // --- 2. Batch the ribbon into a small number of alpha/width bands ---
    // Segment t increases monotonically, so every band is one contiguous path.
    // Reusing these paths keeps frame drawing allocation-free while reducing
    // the old two drawLine calls per segment (up to 1,022 on a long swipe) to
    // at most two drawPath calls per band.
    for (band in 0 until TRAIL_ALPHA_BANDS) {
        trailPaths[band].reset()
        trailBandUsed[band] = false
    }
    for (i in 0 until totalSegments) {
        val t = (i + 1).toFloat() / totalSegments
        val band = (t * TRAIL_ALPHA_BANDS).toInt().coerceAtMost(TRAIL_ALPHA_BANDS - 1)
        val ribbon = trailPaths[band]
        if (!trailBandUsed[band]) {
            ribbon.moveTo(smoothX[i], smoothY[i])
            trailBandUsed[band] = true
        }
        ribbon.lineTo(smoothX[i + 1], smoothY[i + 1])
    }

    for (band in 0 until TRAIL_ALPHA_BANDS) {
        if (!trailBandUsed[band]) continue
        val easedWidth = state.easedWidths[band]
        val easedAlpha = state.easedAlphas[band]
        val ribbon = trailPaths[band]

        drawPath(
            path = ribbon,
            color = color.copy(alpha = baseAlpha * 0.22f * easedAlpha),
            style = Stroke(
                width = headWidth * (0.22f + 1.25f * easedWidth),
                cap = StrokeCap.Butt,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            path = ribbon,
            color = color.copy(alpha = baseAlpha * (0.08f + 0.92f * easedAlpha)),
            style = Stroke(
                width = headWidth * (0.12f + 0.88f * easedWidth),
                cap = StrokeCap.Butt,
                join = StrokeJoin.Round
            )
        )
    }

    // --- 3. Clean Fingertip Rounded Cap ---
    val headOffset = Offset(path.x(count - 1), path.y(count - 1))

    // Subtle outer halo
    drawCircle(
        color = color.copy(alpha = baseAlpha * 0.25f),
        radius = headWidth * 0.65f,
        center = headOffset
    )

    // Solid fingertip cap matching the ribbon head
    drawCircle(
        color = color.copy(alpha = baseAlpha * 0.95f),
        radius = headWidth * 0.48f,
        center = headOffset
    )
}
