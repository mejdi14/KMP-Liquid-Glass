package com.mejdi14.liquidglass

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/** All distances are physical pixels in the same window, including the safe viewport's origin. */
internal class OverlayPosition(
    val anchor: IntRect,
    val viewport: IntRect,
    private val gap: Int,
    minimumHeight: Int,
) {
    private val below = viewport.bottom - anchor.bottom - gap
    private val above = anchor.top - viewport.top - gap
    private val available = maxOf(above, below).coerceIn(0, viewport.height)

    // On a very short viewport, allow overlap instead of reducing a form to a sliver.
    val maxHeight: Int = if (available < minimumHeight) viewport.height else available

    fun hasRoom(target: IntOffset, size: IntSize): Boolean {
        val margin = maxOf(viewport.width, viewport.height) * 0.02f
        return target.x - viewport.left >= margin && target.y - viewport.top >= margin &&
            viewport.right - target.x - size.width >= margin && viewport.bottom - target.y - size.height >= margin
    }

    /** Prefer below, flip above, then clamp. Start alignment mirrors without mirroring window X. */
    fun place(size: IntSize, direction: LayoutDirection): IntOffset {
        val left = anchor.left
        val right = anchor.right - size.width
        val preferred = if (direction == LayoutDirection.Ltr) left else right
        val alternate = if (direction == LayoutDirection.Ltr) right else left
        val range = viewport.left..maxOf(viewport.left, viewport.right - size.width)
        val x = if (preferred !in range && alternate in range) alternate else preferred.coerceIn(range)
        val y = if (below >= size.height || below >= above) anchor.bottom + gap
            else anchor.top - gap - size.height
        return IntOffset(
            x,
            y.coerceIn(viewport.top, maxOf(viewport.top, viewport.bottom - size.height)),
        )
    }
}
