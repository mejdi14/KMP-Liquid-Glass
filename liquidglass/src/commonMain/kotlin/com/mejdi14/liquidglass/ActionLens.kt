package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * Signed distance between end-cap centers (negative for RTL) and smooth-min width in px.
 * Reserve two diameters plus a third of a radius for the gap, even in narrow parents.
 * Taper the blend quadratically near coincidence to keep the shoulders inside the lens.
 */
internal fun actionDrop(radius: Float, progress: Float, rtl: Boolean): Offset {
    val p = progress.coerceIn(0f, 1f)
    val separation = (1f - p) * (7f / 3f)
    val blend = minOf(4f * p, 1f, 0.33f * separation * separation)
    return Offset(separation * radius * (if (rtl) -1f else 1f), blend * radius)
}

/** Mirrors the shader's smooth union. x runs from leading to trailing, y from the midline. */
internal fun actionDistance(x: Float, y: Float, size: Size, radius: Float, drop: Offset): Float {
    val dx = x - (size.width - radius)
    val qx = maxOf(radius - x, dx + abs(drop.x))
    val qy = abs(y) - (size.height / 2f - radius)
    val body = if (qx > 0f && qy > 0f) sqrt(qx * qx + qy * qy) else maxOf(qx, qy)
    val circle = sqrt(dx * dx + y * y)
    val k = drop.y
    val h = if (k > 0f) (1f - abs(body - circle) / k).coerceAtLeast(0f) else 0f
    return minOf(body, circle) - radius - k * h * h * 0.25f
}

/** Reuse the contour for shadow, fallback clipping, fill and light. Only the tail changes. */
internal class ActionOutline(private val size: Size, private val radius: Float) {
    private val path = Path()
    private val heights = FloatArray(ceil(radius * 5f).toInt().coerceIn(48, 512) + 1)
    private var last = Offset.Unspecified

    fun resolve(drop: Offset): Path {
        if (drop == last) return path
        last = drop
        path.rewind()
        val w = size.width
        val h = size.height
        val r = radius
        val end = w - abs(drop.x)
        val corner = CornerRadius(r)
        if (drop.y == 0f) {
            val left = if (drop.x < 0f) w - end else 0f
            path.addRoundRect(RoundRect(left, 0f, left + end, h, corner))
            if (drop.x != 0f) {
                val cx = if (drop.x < 0f) r else w - r
                path.addOval(Rect(Offset(cx, h / 2f), r))
            }
            return path
        }

        // Vertical sections of the union are symmetric and monotone away from the midline.
        // Trace each connected run separately so a closing gap never draws a line across it.
        val start = end - r
        val step = (w - start) / heights.lastIndex
        fun physical(x: Float) = if (drop.x < 0f) w - x else x
        fun point(i: Int, side: Float) {
            path.lineTo(physical(start + i * step), h / 2f + side * heights[i])
        }
        var first = 0
        for (i in heights.indices) {
            val x = start + i * step
            if (actionDistance(x, 0f, size, r, drop) > 0f && i != heights.lastIndex) {
                heights[i] = -1f
                continue
            }
            var low = 0f
            var high = h / 2f
            repeat(13) {
                val mid = (low + high) / 2f
                if (actionDistance(x, mid, size, r, drop) <= 0f) low = mid else high = mid
            }
            heights[i] = low
        }
        // The leading corners and the straight portion need no sampling.
        val sign = if (drop.x < 0f) -1f else 1f
        val control = r * 0.552285f
        path.moveTo(physical(start), h)
        path.lineTo(physical(r), h)
        path.cubicTo(physical(r - control), h, physical(0f), h - r + control, physical(0f), h - r)
        path.lineTo(physical(0f), r)
        path.cubicTo(physical(0f), r - control, physical(r - control), 0f, physical(r), 0f)
        for (i in heights.indices) {
            if (heights[i] < 0f) {
                first = i + 1
                continue
            }
            if (first == i && i > 0) path.moveTo(physical(start + i * step) - sign * step / 2f, h / 2f)
            point(i, -1f)
            if (i == heights.lastIndex || heights[i + 1] < 0f) {
                if (i < heights.lastIndex) path.lineTo(physical(start + i * step) + sign * step / 2f, h / 2f)
                for (j in i downTo first) point(j, 1f)
                path.close()
            }
        }
        return path
    }
}
