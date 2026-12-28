package com.mejdi14.liquidglass

import kotlin.math.floor

/** Steps count interior stops. Double intermediates keep even a full signed Float span finite. */
internal class SliderScale(val range: ClosedFloatingPointRange<Float>, val steps: Int) {
    private val start = range.start
    private val end = range.endInclusive
    private val span = end.toDouble() - start
    private val intervals = steps.toDouble() + 1

    init {
        require(start.isFinite() && end.isFinite() && start < end) { "Expected a finite increasing range" }
        require(steps >= 0) { "Expected a non-negative number of slider steps" }
    }

    private fun ratio(value: Float): Double = (value.toDouble() - start) / span
    private fun nearest(fraction: Double): Double = floor(fraction * intervals + 0.5)

    fun normalize(value: Float): Float {
        require(value.isFinite()) { "Expected a finite slider value" }
        val bounded = value.coerceIn(start, end)
        return if (steps == 0) bounded else at(ratio(bounded))
    }

    fun fraction(value: Float): Float = ratio(value).toFloat().coerceIn(0f, 1f)

    fun at(fraction: Double): Float {
        val t = if (steps == 0) fraction else nearest(fraction) / intervals
        return when {
            t <= 0.0 -> start
            t >= 1.0 -> end
            else -> (start + span * t).toFloat()
        }
    }

    fun move(value: Float, direction: Int, page: Boolean): Float {
        val amount = if (steps == 0) {
            if (page) 0.1 else 0.01
        } else {
            (if (page) nearest(0.1).coerceAtLeast(1.0) else 1.0) / intervals
        }
        return at(ratio(value) + direction * amount)
    }
}

/** Maps logical progress to physical pixels using fixed end insets, independent of lens growth. */
internal class TrackAxis(width: Float, inset: Float, private val rtl: Boolean) {
    private val travel = (width - 2 * inset).coerceAtLeast(0f)
    private val left = (width - travel) / 2

    fun center(fraction: Float): Float = left + travel * if (rtl) 1f - fraction else fraction

    fun fraction(x: Float): Double? {
        if (travel == 0f || !x.isFinite()) return null
        val t = ((x.toDouble() - left) / travel).coerceIn(0.0, 1.0)
        return if (rtl) 1.0 - t else t
    }
}

/** Coalesce repeated stops even when several events arrive before the owner's next composition. */
internal class SliderEdit(initial: Float) {
    var proposed = initial
        private set
    private var changed = false
    private var ended = false

    fun propose(value: Float): Boolean {
        if (ended || value == proposed) return false
        proposed = value
        changed = true
        return true
    }

    fun cancel() {
        ended = true
    }

    fun finish(): Boolean {
        if (ended) return false
        ended = true
        return changed
    }
}
