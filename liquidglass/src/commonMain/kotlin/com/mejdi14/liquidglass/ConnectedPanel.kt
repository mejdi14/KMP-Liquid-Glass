package com.mejdi14.liquidglass

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/** Keep the trigger in place. A choice list matches its width, a command menu may be wider. */
internal class ConnectedPanel(
    val tint: Color,
    val onKeyEvent: (KeyEvent) -> Boolean,
    val onReopen: (() -> Unit)? = null,
    val matchAnchorWidth: Boolean = true,
)

/** Window pixels. Grow away from the touching edges, reversing the axis after a flip. */
internal fun connectedBounds(anchor: IntRect, target: IntOffset, size: IntSize, progress: Float): Rect {
    val t = progress.coerceIn(0f, 1f)
    val below = target.y >= anchor.bottom
    val above = target.y + size.height <= anchor.top
    val startWidth = minOf(anchor.width.toFloat(), size.width * 0.72f)
    val width = startWidth + (size.width - startWidth) * t
    val height = size.height * t + minOf(size.height.toFloat(), anchor.height * 0.32f) * (1f - t)
    // Keep a narrow action connected even when the panel has to align its opposite edge.
    val startCenter = anchor.left + anchor.width * 0.5f
    val center = startCenter + (target.x + size.width * 0.5f - startCenter) * t
    val left = center - width / 2f
    // Stretch past the resting gap, then release the tension. Respect a clamped, overlapping panel.
    val stretch = t + 6f * t * (1f - t)
    val top = when {
        below -> anchor.bottom + (target.y - anchor.bottom) * stretch
        above -> anchor.top - (anchor.top - target.y - size.height) * stretch - height
        else -> target.y + (size.height - height) / 2f
    }
    return Rect(left, top, left + width, top + height)
}

/** A temporary meniscus between two independently sampled surfaces. No extra backdrop capture. */
internal fun Modifier.drawConnection(
    anchor: OverlayAnchor,
    origin: () -> IntOffset,
    measured: State<IntSize>,
    progress: State<Float>,
    tint: Color,
): Modifier = drawWithCache {
    val gap = 8.dp.roundToPx()
    val minimum = 144.dp.roundToPx()
    val path = Path()
    val edges = Path()
    val stroke = Stroke(1.dp.toPx())
    val fill = tint.compositeOver(Color(0x99E0EFFF))
    onDrawWithContent {
        drawContent()
        val p = progress.value
        if (p <= 0f || p >= 0.84f || measured.value == IntSize.Zero) return@onDrawWithContent
        val start = anchor.bounds
        val viewport = IntRect(origin(), size.toIntSize())
        val target = OverlayPosition(start, viewport, gap, minimum).place(measured.value, layoutDirection)
        val end = connectedBounds(start, target, measured.value, p)
        val down = end.top >= start.bottom
        if (!down && end.bottom > start.top) return@onDrawWithContent
        val left = maxOf(start.left.toFloat(), end.left)
        val right = minOf(start.right.toFloat(), end.right)
        if (right <= left) return@onDrawWithContent

        val release = p / 0.84f
        val x = (left + right) / 2f - viewport.left
        val from = (if (down) start.bottom else start.top) - viewport.top
        val to = (if (down) end.top else end.bottom) - viewport.top
        val overlap = if (down) 2.dp.toPx() else -2.dp.toPx()
        val a = from - overlap
        val b = to + overlap
        val mid = (a + b) * 0.5f
        val shoulder = (right - left) * (0.41f - release * 0.29f)
        val waist = shoulder * (1f - release) * (1f - release)
        fun Path.sides(join: Boolean) {
            reset()
            moveTo(x - shoulder, a)
            cubicTo(x - waist, a, x - waist, mid - overlap, x - waist, mid)
            cubicTo(x - waist, mid + overlap, x - waist, b, x - shoulder, b)
            if (join) lineTo(x + shoulder, b) else moveTo(x + shoulder, b)
            cubicTo(x + waist, b, x + waist, mid + overlap, x + waist, mid)
            cubicTo(x + waist, mid - overlap, x + waist, a, x + shoulder, a)
            if (join) close()
        }
        path.sides(join = true)
        edges.sides(join = false)
        val alpha = minOf(1f, 6f * p, 6f * (1f - release))
        drawPath(path, fill, alpha)
        drawPath(edges, Color(0xBCFFFFFF), alpha, style = stroke)
    }
}
