package com.mejdi14.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs

/** A gesture belongs to one owner snapshot. The visual pull never shifts the hit rectangles. */
internal class TabBarGesture<K : Any>(
    private val destinations: List<GlassTab<K>>,
    private val selectedKey: K?,
    private val bounds: (K) -> Rect?,
) {
    var preview by mutableStateOf<Preview<K>?>(null)
        private set

    internal data class Preview<K>(
        val key: K?,
        val lens: Rect,
        val pointer: Offset,
        val dragging: Boolean = false,
        val pull: Float = 0f,
    )

    private fun hit(at: Offset) = destinations.firstOrNull { it.enabled && bounds(it.key)?.contains(at) == true }

    fun press(at: Offset): Boolean {
        cancel()
        val tab = hit(at) ?: return false
        preview = Preview(tab.key, bounds(tab.key) ?: return false, at)
        return true
    }

    fun drag(at: Offset, width: Float) {
        val current = preview ?: return
        val half = current.lens.width / 2
        val x = at.x.coerceIn(half, (width - half).coerceAtLeast(half))
        val excess = at.x - at.x.coerceIn(0f, width)
        // The extra length approaches half a cell, even far beyond a physical end.
        val pull = half * excess / (half + abs(excess))
        preview = Preview(
            hit(at)?.key, current.lens.translate(x - current.lens.center.x, 0f), at,
            dragging = true, pull = pull,
        )
    }

    fun release(at: Offset): K? {
        if (preview == null) return null
        cancel()
        return hit(at)?.proposal(selectedKey)
    }

    fun cancel() {
        preview = null
    }
}
