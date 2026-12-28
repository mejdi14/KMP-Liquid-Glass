package com.mejdi14.liquidglass

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal val SliderInset = 18.dp
internal val SliderThumbWidth = 34.dp

/** One edit owns the thumb. The accepted value alone drives placement, text and semantics. */
internal class SliderInput(
    val scale: SliderScale,
    val rtl: Boolean,
    initial: Float,
    private val change: (Float) -> Unit,
    private val finish: () -> Unit,
) {
    private var current = initial
    private var edit by mutableStateOf<SliderEdit?>(null)
    private var activeKey: Key? = null
    val held get() = edit != null
    var speed by mutableFloatStateOf(0f)
        private set

    fun accept(value: Float) {
        if (current != value && edit?.proposed != value) cancel()
        current = value
    }

    private fun cancel() {
        edit?.cancel()
        edit = null
        activeKey = null
        speed = 0f
    }

    private fun complete() {
        val changed = edit?.finish() == true
        cancel()
        if (changed) finish()
    }

    fun setProgress(value: Float): Boolean {
        if (!value.isFinite()) return false
        val target = scale.normalize(value)
        if (target == current) return false
        cancel()
        change(target)
        finish()
        return true
    }

    fun cancelKey() {
        if (activeKey != null) cancel()
    }

    fun key(event: KeyEvent): Boolean {
        val key = event.key
        if (event.type == KeyEventType.KeyUp) {
            if (activeKey != key) return false
            complete()
            return true
        }
        if (event.type != KeyEventType.KeyDown) return false
        val base = if (activeKey == key) edit?.proposed ?: current else current
        val target = when (key) {
            Key.MoveHome -> scale.range.start
            Key.MoveEnd -> scale.range.endInclusive
            Key.DirectionRight -> scale.move(base, if (rtl) -1 else 1, false)
            Key.DirectionLeft -> scale.move(base, if (rtl) 1 else -1, false)
            Key.DirectionUp, Key.PageUp -> scale.move(base, 1, key == Key.PageUp)
            Key.DirectionDown, Key.PageDown -> scale.move(base, -1, key == Key.PageDown)
            else -> return false
        }
        if (activeKey != key) {
            cancel()
            activeKey = key
            edit = SliderEdit(current)
        }
        if (edit?.propose(target) == true) change(target)
        return true
    }

    fun press(): SliderEdit {
        cancel()
        return SliderEdit(current).also { edit = it }
    }

    fun owns(session: SliderEdit): Boolean = edit === session

    fun move(session: SliderEdit, fraction: Double, velocity: Float) {
        speed = velocity
        val target = scale.at(fraction)
        if (session.propose(target)) change(target)
    }

    fun end(session: SliderEdit, released: Boolean) {
        if (owns(session)) {
            if (released) complete() else cancel()
        }
    }
}

internal fun Modifier.sliderPointer(input: SliderInput): Modifier = pointerInput(input) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val axis = TrackAxis(size.width.toFloat(), SliderInset.toPx(), input.rtl)
        if (axis.fraction(down.position.x) == null) return@awaitEachGesture
        val session = input.press()
        // Keep the grab point under the finger. A tap on the existing thumb is a no-op.
        val center = axis.center(input.scale.fraction(session.proposed))
        val offset = down.position.x - center
        val grabbed = abs(offset) <= SliderThumbWidth.toPx() / 2
        val startWidth = size.width
        val slop = if (down.type == PointerType.Mouse) 1.dp.toPx() else viewConfiguration.touchSlop
        var dragging = false
        var released = false
        try {
            while (true) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                if (size.width != startWidth || !input.owns(session) || change.id != down.id || change.isConsumed) break
                val delta = change.position - down.position
                if (!dragging) {
                    if (abs(delta.y) > slop && abs(delta.y) >= abs(delta.x)) break
                    if (change.pressed && abs(delta.x) <= slop) continue
                    if (grabbed && abs(delta.x) <= slop) {
                        change.consume()
                        break
                    }
                    dragging = true
                }
                val x = change.position.x
                val t = axis.fraction(if (grabbed) x - offset else x) ?: break
                change.consume()
                val elapsed = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1)
                val velocity = abs(change.position.x - change.previousPosition.x) / density * 1000f / elapsed
                input.move(session, t, velocity)
                if (!change.pressed) {
                    released = true
                    break
                }
            }
        } finally {
            input.end(session, released)
        }
    }
}
