package com.mejdi14.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val ConfirmBlue = Color(0xFF165BD8)
internal val ConfirmInset = 28.dp

/**
 * Drag the thumb toward the logical end. Reaching the end immediately starts [onConfirm].
 * Otherwise release at or beyond [threshold] (a fraction in (0, 1], default 90%) to confirm.
 * Taps, vertical scrolling and canceled drags do nothing. Enter, Space and the accessibility
 * button action confirm without dragging. [modifier] wraps one focus target.
 *
 * Hoist [state] and supply localized [labels] for all four phases. The callback receives a
 * pending [GlassActionAttempt]. Finish it on the UI thread with [GlassActionAttempt.succeed]
 * or [GlassActionAttempt.fail]. Both results lock the control until [GlassActionState.reset].
 * Reset also interrupts an unfinished gesture. The caller owns cancellation of any running job.
 *
 * [enabled] gates new input. The track fills the available width and grows to fit wrapped
 * labels. [fillColor] defaults to blue and is composited over white. The lens samples the nearest
 * registered scene and its own track, honors [LocalGlassPreferences] and reports its
 * renderer to [onBackendChanged].
 */
@Composable
public fun GlassSlideToConfirm(
    state: GlassActionState,
    labels: GlassActionLabels,
    onConfirm: (GlassActionAttempt) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    threshold: Float = 0.9f,
    fillColor: Color = ConfirmBlue,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val status = state.status
    val available = enabled && status == GlassActionStatus.Idle
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val callback by rememberUpdatedState(onConfirm)
    val input = remember(state, state.resetId, threshold, enabled, rtl) {
        SlideConfirmation(state, threshold) { callback(it) }
    }
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, available)
    var armed by remember(input, available) { mutableStateOf<Key?>(null) }
    val still = LocalGlassPreferences.current.reducedMotion
    val target = when (status) {
        GlassActionStatus.Pending, GlassActionStatus.Succeeded -> 1f
        else -> 0f
    }
    // Reset makes the start grip available immediately, even during a failure's return spring.
    val travel = remember(input) { Animatable(target) }
    val dragging = available && input.dragging
    LaunchedEffect(input, dragging, target, still) {
        when {
            dragging -> snapshotFlow { input.fraction }.collect { travel.snapTo(it) }
            still -> travel.snapTo(target)
            travel.value != target -> travel.animateTo(target, spring(dampingRatio = 0.84f, stiffness = 300f))
        }
    }
    val position = {
        when {
            dragging -> input.fraction
            still -> target
            else -> travel.value.coerceIn(0f, 1f)
        }
    }
    val currentPosition by rememberUpdatedState(position)
    ConfirmationTrack(
        modifier.fillMaxWidth().sizeIn(minWidth = 128.dp, minHeight = 56.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = labels[status]
                liveRegion = LiveRegionMode.Polite
                if (available) onClick { input.confirm() } else disabled()
            }
            .onKeyEvent { event ->
                val key = event.key
                if (key == Key.Escape && armed != null) {
                    armed = null
                    return@onKeyEvent true
                }
                if (!available || (key != Key.Enter && key != Key.NumPadEnter && key != Key.Spacebar)) {
                    return@onKeyEvent false
                }
                when (event.type) {
                    KeyEventType.KeyDown -> if (armed == null) armed = key
                    KeyEventType.KeyUp -> if (armed == key) {
                        armed = null
                        input.confirm()
                    }
                }
                true
            }
            .onFocusChanged { if (!it.isFocused) armed = null }
            .focusable(available, source)
            .hoverable(source, available)
            .glassFocusRing(interactions)
            .then(if (available) Modifier.confirmDrag(input, rtl) { currentPosition() } else Modifier),
        labels, status, enabled, rtl, position, dragging || armed != null, interactions,
        fillColor.takeOrElse { ConfirmBlue }.compositeOver(Color.White), onBackendChanged,
    )
}

private fun Modifier.confirmDrag(
    input: SlideConfirmation,
    rtl: Boolean,
    position: () -> Float,
): Modifier = pointerInput(input) {
    awaitEachGesture {
        val down = awaitFirstDown()
        if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
        val bounds = size
        val axis = TrackAxis(bounds.width.toFloat(), ConfirmInset.toPx(), rtl)
        val grab = down.position.x - axis.center(position())
        val radius = 24.dp.toPx()
        if (abs(grab) > radius || abs(down.position.y - bounds.height / 2f) > radius) return@awaitEachGesture
        val slop = if (down.type == PointerType.Mouse) 1.dp.toPx() else viewConfiguration.touchSlop
        var claimed = false
        try {
            while (true) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                if (bounds != size || change.id != down.id || change.isConsumed) break
                if (!claimed) {
                    val delta = change.position - down.position
                    if (abs(delta.y) > slop && abs(delta.y) >= abs(delta.x)) break
                    if (!change.pressed) break
                    if (abs(delta.x) <= slop) continue
                    if (!input.start()) break
                    claimed = true
                }
                val t = axis.fraction(change.position.x - grab) ?: break
                change.consume()
                input.move(t.toFloat())
                if (!input.dragging) break
                if (!change.pressed) {
                    input.release()
                    break
                }
            }
        } finally {
            if (claimed) input.cancel()
        }
    }
}
