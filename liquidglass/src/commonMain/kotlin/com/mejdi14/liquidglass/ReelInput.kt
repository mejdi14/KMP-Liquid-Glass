package com.mejdi14.liquidglass

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Position is measured in rows. Only the accepted value is exposed to accessibility services. */
internal class ReelInput(
    private val model: ReelModel,
    private val wheel: ReelWheel,
    private val scope: CoroutineScope,
    private val propose: (GlassReelValue) -> Unit,
) {
    var position by mutableFloatStateOf(wheel.index.toFloat())
        private set
    var digits by mutableStateOf("")
        private set
    val preview by derivedStateOf(structuralEqualityPolicy()) {
        val nearest = wheel.at(position.roundToInt())
        if (nearest == wheel.selected) null else model.select(wheel, nearest)
    }
    private var reduced = false
    private var motion: Job? = null
    private var destination: Int? = null
    private var scrolling = false
    private var scrollPosition = 0f

    fun motionPolicy(still: Boolean) {
        reduced = still
        if (still && !scrolling) destination?.let { commitIndex(it) }
    }

    fun interrupt() {
        motion?.cancel()
        motion = null
        destination = null
        scrolling = false
        digits = ""
    }

    fun cancel() {
        interrupt()
        position = wheel.index.toFloat()
    }

    private fun commitIndex(index: Int) = commit(model.select(wheel, wheel.at(index)))

    private fun commit(value: GlassReelValue): Boolean {
        cancel()
        if (value == model.value) return false
        propose(value)
        return true
    }

    fun setProgress(number: Float): Boolean =
        number.isFinite() && commit(model.select(wheel, wheel.nearest(number)))

    private fun bound(row: Int): Int = if (wheel.wraps) row else row.coerceIn(0, wheel.lastIndex)

    // The stretch approaches half a row at either limit. No invalid row ever enters the band.
    fun move(row: Float) {
        val edge = if (wheel.wraps) row else row.coerceIn(0f, wheel.lastIndex.toFloat())
        val excess = row - edge
        position = if (reduced) edge.roundToInt().toFloat() else edge + excess / (1f + 2f * abs(excess))
    }

    fun release(velocity: Float, at: Float) {
        val speed = if (velocity.isFinite()) velocity.coerceIn(-80f, 80f) else 0f
        val target = bound((at + speed * 0.125f).roundToInt())
        if (reduced || position == target.toFloat()) {
            commitIndex(target)
        } else {
            motion = scope.launch { settle(target, speed) }
        }
    }

    private suspend fun settle(target: Int, speed: Float) {
        destination = target
        val start = position
        // A critically damped spring stays on the approach side when velocity is at most
        // distance * sqrt(stiffness). Discard outward velocity at an elastic limit.
        val limit = (target - start) * 17f
        val initial = speed.coerceIn(minOf(0f, limit), maxOf(0f, limit))
        animate(start, target.toFloat(), initial, spring(dampingRatio = 1f, stiffness = 300f)) { row, _ ->
            position = row
        }
        commitIndex(target)
    }

    /** Trackpad fractions accumulate until the scroll stream pauses, even without animation. */
    fun scroll(delta: Float) {
        if (!scrolling) scrollPosition = position
        interrupt()
        scrolling = true
        scrollPosition += delta.coerceIn(-8f, 8f)
        if (!wheel.wraps) scrollPosition = scrollPosition.coerceIn(-0.5f, wheel.lastIndex + 0.5f)
        move(scrollPosition)
        val target = bound(scrollPosition.roundToInt())
        motion = scope.launch {
            val deadline = withFrameMillis { it + 100 }
            do {
                val now = withFrameMillis { it }
            } while (now < deadline)
            scrolling = false
            if (reduced || position == target.toFloat()) commitIndex(target) else settle(target, 0f)
        }
    }

    fun confirm() {
        if (digits.isNotEmpty()) {
            val number = digits.fold(0) { n, digit -> n * 10 + digit.digitToInt() }
            commit(model.typed(wheel, number))
        }
    }

    fun key(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return false
        }
        val index = wheel.index
        when (event.key) {
            Key.DirectionUp -> commitIndex(index + 1)
            Key.DirectionDown -> commitIndex(index - 1)
            Key.PageUp -> commitIndex((index + 5).coerceAtMost(wheel.lastIndex))
            Key.PageDown -> commitIndex((index - 5).coerceAtLeast(0))
            Key.MoveHome -> commitIndex(0)
            Key.MoveEnd -> commitIndex(wheel.lastIndex)
            Key.Enter, Key.NumPadEnter -> if (digits.isEmpty()) return false else confirm()
            Key.Escape -> if (digits.isEmpty() && motion == null) return false else cancel()
            Key.Backspace -> if (digits.isEmpty()) return false else digits = digits.dropLast(1)
            else -> {
                val char = event.utf16CodePoint.toChar()
                if (wheel.field == GlassReelField.Period) {
                    val period = when {
                        char.lowercaseChar() == 'a' || event.key == Key.A -> 0
                        char.lowercaseChar() == 'p' || event.key == Key.P -> 1
                        else -> return false
                    }
                    commit(model.select(wheel, period))
                } else {
                    val digit = char.takeIf { it.isDigit() } ?: digitKey(event.key) ?: return false
                    if (digits.isEmpty()) cancel()
                    digits += digit
                    if (digits.length == if (wheel.field == GlassReelField.Year) 4 else 2) confirm()
                }
            }
        }
        return true
    }
}

// Some physical keyboards supply the key without an accompanying Unicode character.
private fun digitKey(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

internal fun Modifier.reelPointer(input: ReelInput, focus: FocusRequester, row: Dp): Modifier =
    pointerInput(input) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll) continue
                val change = event.changes.first()
                val delta = change.scrollDelta.y
                if (!change.isConsumed && delta.isFinite() && delta != 0f) {
                    change.consume()
                    input.scroll(delta)
                }
            }
        }
    }.pointerInput(input, row) {
        awaitEachGesture {
            val down = awaitFirstDown()
            input.interrupt()
            focus.requestFocus()
            val height = row.toPx()
            val start = input.position
            val slop = if (down.type == PointerType.Mouse) 1.dp.toPx() else viewConfiguration.touchSlop
            val tracker = VelocityTracker()
            var lastMove = down.uptimeMillis
            tracker.addPosition(lastMove, down.position)
            var dragging = false
            var released = false
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.singleOrNull() ?: break
                    if (change.id != down.id || change.isConsumed) break
                    val delta = change.position - down.position
                    if (!dragging) {
                        if (abs(delta.x) > slop && abs(delta.x) > abs(delta.y)) break
                        dragging = abs(delta.y) > slop
                    }
                    if (!change.pressed) {
                        change.consume()
                        released = true
                        if (dragging) {
                            val speed = if (change.uptimeMillis - lastMove > 65) 0f
                            else -tracker.calculateVelocity().y / height
                            input.release(speed, start - delta.y / height)
                        } else {
                            val distance = (change.position.y - size.height / 2f) / height
                            input.release(0f, start + distance.roundToInt())
                        }
                        break
                    }
                    lastMove = change.uptimeMillis
                    tracker.addPosition(lastMove, change.position)
                    if (dragging) {
                        change.consume()
                        input.move(start - delta.y / height)
                    }
                }
            } finally {
                if (!released) input.cancel()
            }
        }
    }
