package com.mejdi14.liquidglass

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.hypot

/**
 * Reveal the next [content] behind a refracting wave. Size the host for both scenes with [modifier].
 * Keep it mounted and switch the caller's route in [GlassSweepState.begin]'s change callback.
 * Only one tree owns semantics, focus and input. The old drawing is inert after the handoff.
 * A press, scroll or key in the host ends the reveal without consuming that event.
 *
 * The 900 ms turn gathers for 180 ms. [preferences] inherits [LocalGlassPreferences]. Reduced
 * motion, reduced transparency, missing rendering support or forced fallback skip the animation.
 * Removing the host or replacing [state] cancels it, without undoing an already delivered change.
 */
@Composable
public fun GlassSweep(
    state: GlassSweepState,
    modifier: Modifier = Modifier,
    preferences: GlassPreferences = LocalGlassPreferences.current,
    content: @Composable () -> Unit,
) {
    val host = remember(state) { SweepHost(createSweepEffect()) }
    val enabled = !preferences.reducedMotion && !preferences.reducedTransparency && !preferences.forceFallback
    val policy = rememberUpdatedState(enabled)
    DisposableEffect(state) {
        state.attach { policy.value && host.available && host.effect?.compiled == true }
        onDispose { state.detach() }
    }

    val turn = state.animation
    val capture = if (turn != null && enabled) key(turn) {
        val layer = rememberGraphicsLayer()
        DisposableEffect(layer) { onDispose { host.effect?.release() } }
        remember(layer) { SweepCapture(layer) }
    } else null

    if (turn != null) {
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        LaunchedEffect(turn, enabled) {
            if (capture != null && !capture.recorded) withFrameNanos { }
            if (state.animation !== turn) return@LaunchedEffect
            if (capture == null || !capture.recorded || !host.available ||
                host.effect?.freeze(capture.layer, density, direction) != true
            ) {
                state.advance(turn, 1f)
            } else {
                animate(0f, 1f, animationSpec = tween(900, easing = LinearEasing)) { progress, _ ->
                    state.advance(turn, if (host.available) progress else 1f)
                }
            }
        }
    }

    val input = modifier.then(SweepInput(state))
        .onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown) state.endReveal()
            false
        }

    Box(input.drawWithContent {
        val effect = host.effect
        host.available = enabled && !size.isEmpty() && effect != null && effect.supported(this)
        if (turn == null || state.animation !== turn || capture == null || effect == null || !host.available) {
            drawContent()
        } else if (!capture.draw(this, effect, turn, state.progress)) {
            // The clock delivers any outstanding change outside the draw pass.
            host.available = false
            drawContent()
        }
    }) { content() }
}

private fun GlassSweepState.endReveal() {
    val turn = animation ?: return
    if (turn.change == null) cancel()
}

// Keep the observer attached through release. Removing an ancestor during a press cancels
// the child's gesture. Empty space must still let siblings participate in hit testing.
private data class SweepInput(val state: GlassSweepState) : ModifierNodeElement<SweepObserver>() {
    override fun create() = SweepObserver(state)
    override fun update(node: SweepObserver) { node.state = state }
}

private class SweepObserver(var state: GlassSweepState) : Modifier.Node(), PointerInputModifierNode {
    override fun sharePointerInputWithSiblings(): Boolean = true
    override fun onCancelPointerInput() {}
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Initial) return
        if (pointerEvent.type == PointerEventType.Press || pointerEvent.type == PointerEventType.Scroll) {
            state.endReveal()
        }
    }
}

private class SweepHost(val effect: SweepEffect?) {
    var available = false
}

private class SweepCapture(val layer: GraphicsLayer) {
    private val circle = Path()
    var recorded = false
        private set

    fun draw(scope: ContentDrawScope, effect: SweepEffect, turn: SweepTurn, progress: Float): Boolean = with(scope) {
        if (layer.isReleased || (recorded && layer.size.toSize() != size)) return false
        if (!recorded && turn.change == null) return false
        if (!recorded) {
            layer.record { clipRect { scope.drawContent() } }
            recorded = true
        }
        if (progress == 0f) {
            drawLayer(layer)
            return true
        }
        val width = minOf(112.dp.toPx(), size.minDimension * 0.30f).coerceAtLeast(1f)
        val frame = sweepFrame(turn, size, width, progress)
        val filter = effect.bind(frame) ?: return false
        layer.renderEffect = filter
        clipRect {
            if (turn.change == null) {
                // Clip the live scene slightly inside the opaque shoulder of the outgoing wave.
                val reach = (frame.front + width * 0.26f).coerceAtLeast(0f)
                when (turn.origin) {
                    GlassSweepOrigin.Top -> clipRect(bottom = reach) { scope.drawContent() }
                    GlassSweepOrigin.Bottom -> clipRect(top = size.height - reach) { scope.drawContent() }
                    GlassSweepOrigin.Left -> clipRect(right = reach) { scope.drawContent() }
                    GlassSweepOrigin.Right -> clipRect(left = size.width - reach) { scope.drawContent() }
                    GlassSweepOrigin.Center -> {
                        circle.reset()
                        circle.addOval(Rect(center, reach))
                        clipPath(circle) { scope.drawContent() }
                    }
                }
            }
            drawLayer(layer)
        }
        true
    }
}

private fun sweepFrame(turn: SweepTurn, size: Size, width: Float, progress: Float): SweepFrame {
    val axis = when (turn.origin) {
        GlassSweepOrigin.Top -> Offset(0f, 1f)
        GlassSweepOrigin.Bottom -> Offset(0f, -1f)
        GlassSweepOrigin.Left -> Offset(1f, 0f)
        GlassSweepOrigin.Right -> Offset(-1f, 0f)
        GlassSweepOrigin.Center -> Offset.Zero
    }
    val distance = when {
        axis.x != 0f -> size.width
        axis.y != 0f -> size.height
        else -> hypot(size.width, size.height) / 2f
    }
    val gather = (progress / GatherFraction).coerceAtMost(1f)
    val travel = ((progress - GatherFraction) / (1f - GatherFraction)).coerceAtLeast(0f)
    val ease = travel * (1f + 0.65f * travel * (1f - travel))
    val front = (distance + 1.57f * width) * ease - 0.25f * width
    return SweepFrame(size, axis, front, width, gather, travel, turn.colors)
}
