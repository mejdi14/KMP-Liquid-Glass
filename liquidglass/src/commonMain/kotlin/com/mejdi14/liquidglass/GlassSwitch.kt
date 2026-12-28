package com.mejdi14.liquidglass

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val TravelDp = 26f
private val SwitchBlue = Color(0xFF165BD8)

/**
 * A controlled switch. Activation proposes the opposite of [checked] through [onCheckedChange].
 * The caller owns the value. Setting [enabled] to false disables activation.
 *
 * The outer [modifier] applies to one switch target, at least 60 by 48 dp where space permits.
 * Optional non-interactive [content] precedes the track and shares its action and semantics.
 * Without a label supply a localized content description via [modifier].
 *
 * [thumbColor] defaults to white and [checkedColor] to blue. Both are backed with white.
 * Drag toward the logical end to switch on. Release selects the nearest end, or the direction
 * of a flick at 400 dp/s or faster. Declining a proposal returns the knob to [checked].
 * The travelling lens samples its own track. [LocalGlassPreferences] can skip the spring
 * or keep the knob solid. [onBackendChanged] reports the actual renderer during drawing,
 * including a resting lens inside a [GlassBackdrop] and [GlassBackend.Compose] at rest without one.
 */
@Composable
public fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    thumbColor: Color = Color.White,
    checkedColor: Color = SwitchBlue,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: (@Composable () -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled)
    val preferences = LocalGlassPreferences.current
    val restingLens = enabled && LocalBackdrop.current != null &&
        !preferences.forceFallback && !preferences.reducedTransparency
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val change by rememberUpdatedState(onCheckedChange)
    val target = if (checked) 1f else 0f
    val still = preferences.reducedMotion || !enabled
    val motion = remember(still, enabled) { SwitchMotion(target) }
    LaunchedEffect(motion, checked, motion.gesture) {
        if (!still && !motion.dragging) motion.settle(target)
    }
    Row(
        modifier = modifier
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { if (enabled) onCheckedChange(it) },
            )
            .then(if (enabled) Modifier.switchDrag(checked, rtl, still, motion) { change(it) } else Modifier)
            .sizeIn(minWidth = 60.dp, minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (content != null) {
            Box(Modifier.weight(1f, fill = false).padding(end = 12.dp)) { content() }
        }
        val active = checkedColor.takeOrElse { SwitchBlue }.compositeOver(Color.White)
        val thumb = thumbColor.takeOrElse { Color.White }.compositeOver(Color.White)
        val backend = remember(onBackendChanged) { ThumbBackend(onBackendChanged) }
        val artwork = remember(active, thumb, enabled, rtl, preferences, motion, interactions, target) {
            SwitchArtwork(active, thumb, enabled, rtl, preferences, interactions) {
                if (still && !motion.dragging) target else motion.fraction
            }
        }
        Box(
            Modifier.size(60.dp, 48.dp).drawBehind { with(artwork) { drawTrack() } },
            contentAlignment = Alignment.Center,
        ) {
            Spacer(
                Modifier.size(40.dp)
                    .drawWithContent {
                        val bend = artwork.bend
                        val dx = artwork.offsetDp.toPx()
                        when {
                            restingLens -> drawContent()
                            bend > 0f -> translate(dx) { scale(artwork.scale) { this@drawWithContent.drawContent() } }
                            else -> backend.report(GlassBackend.Compose)
                        }
                        // A track-only Compose fallback still needs a solid thumb.
                        val glass = if (!restingLens && backend.lens == GlassBackend.Compose) 0f else bend
                        with(artwork) { drawKnob(dx, glass, restingLens) }
                    }
                    // Use a real layer transform so the backdrop mapping follows the knob.
                    .then(if (restingLens) Modifier.graphicsLayer {
                        translationX = artwork.offsetDp.toPx()
                        scaleX = artwork.scale
                        scaleY = artwork.scale
                    } else Modifier)
                    .drawWithContent {
                        drawContent()
                        backend.report(backend.lens)
                    }
                    .glassUnderlay(ThumbLens, preferences, { backend.lens = it }) { hasScene ->
                        scale(1f / artwork.scale) {
                            translate(-artwork.offsetDp.toPx()) { with(artwork) { drawTrack(hasScene) } }
                        }
                    },
            )
            Spacer(Modifier.size(60.dp, 34.dp).glassFocusRing(interactions))
        }
    }
}

private class SwitchMotion(initial: Float) {
    var fraction by mutableFloatStateOf(initial)
    var dragging by mutableStateOf(false)
    // Keep an end event even when down, move and up arrive between two frames.
    var gesture by mutableIntStateOf(0)
    var velocity = 0f

    suspend fun settle(target: Float) {
        if (fraction == target) {
            velocity = 0f
            return
        }
        val session = gesture
        animate(fraction, target, velocity, spring(dampingRatio = 0.88f, stiffness = 420f)) { value, speed ->
            if (session == gesture) {
                fraction = value.coerceIn(0f, 1f)
                velocity = speed
            }
        }
    }
}

private fun Modifier.switchDrag(
    checked: Boolean,
    rtl: Boolean,
    still: Boolean,
    motion: SwitchMotion,
    propose: (Boolean) -> Unit,
): Modifier = pointerInput(checked, rtl, motion) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Reserve enough of the short travel for intentional drags below the halfway mark.
        val slop = if (down.type == PointerType.Mouse) 1.dp.toPx()
        else minOf(viewConfiguration.touchSlop, 6.dp.toPx())
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var drag: SwitchDrag? = null
        var lastMove = down.uptimeMillis
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                if (!change.pressed) {
                    if (drag != null) {
                        change.consume()
                        val speed = if (change.uptimeMillis - lastMove > 60) 0f
                        else tracker.calculateVelocity().x / density
                        drag.proposal(checked, speed)?.let(propose)
                        motion.velocity = ((if (rtl) -speed else speed) / TravelDp).coerceIn(-16f, 16f)
                    }
                    break
                }
                lastMove = change.uptimeMillis
                tracker.addPosition(lastMove, change.position)
                if (drag == null) {
                    val delta = change.position - down.position
                    if (abs(delta.y) > slop && abs(delta.y) >= abs(delta.x)) break
                    if (abs(delta.x) <= slop) continue
                    val start = when {
                        !still -> motion.fraction
                        checked -> 1f
                        else -> 0f
                    }
                    drag = SwitchDrag(start, TravelDp.dp.toPx(), rtl)
                    motion.dragging = true
                    motion.gesture++
                    motion.velocity = 0f
                    drag.move(delta.x)
                } else {
                    drag.move(change.position.x - change.previousPosition.x)
                }
                change.consume()
                motion.fraction = drag.fraction
            }
        } finally {
            if (drag != null) {
                motion.dragging = false
                motion.gesture++
            }
        }
    }
}

/** Positions increase toward checked, regardless of layout direction. Only release proposes a value. */
internal class SwitchDrag(start: Float, travelPx: Float, rtl: Boolean) {
    private val direction = if (rtl) -1f else 1f
    private val unitsPerPixel = direction / travelPx
    var fraction = start.coerceIn(0f, 1f)
        private set

    fun move(deltaPx: Float) {
        // Clamp each delta separately so reversing after overshooting responds immediately.
        fraction = (fraction + deltaPx * unitsPerPixel).coerceIn(0f, 1f)
    }

    fun proposal(checked: Boolean, velocityDpPerSecond: Float): Boolean? {
        val velocity = direction * velocityDpPerSecond
        val target = when {
            velocity >= 400f -> true
            velocity <= -400f -> false
            else -> fraction >= 0.5f
        }
        return target.takeIf { it != checked }
    }
}

private val ThumbLens = GlassMaterial.Clear.copy(
    cornerRadius = Dp.Infinity, edgeWidth = 10.dp, refraction = 4.dp, highlight = 0.94f,
)

private class ThumbBackend(private val notify: (GlassBackend) -> Unit) {
    var lens = GlassBackend.Compose
    private var last: GlassBackend? = null

    fun report(renderer: GlassBackend) {
        if (last == renderer) return
        last = renderer
        notify(renderer)
    }
}

private class SwitchArtwork(
    private val active: Color,
    private val thumb: Color,
    private val enabled: Boolean,
    private val rtl: Boolean,
    private val preferences: GlassPreferences,
    private val interactions: GlassInteractions,
    private val position: () -> Float,
) {
    val offsetDp get() = ((position() - 0.5f) * if (rtl) -TravelDp else TravelDp).dp
    private val solidOnly = !enabled || preferences.reducedMotion ||
        preferences.forceFallback || preferences.reducedTransparency
    val bend: Float get() {
        if (solidOnly) return 0f
        val t = position()
        return 4f * t * (1f - t)
    }
    val scale get() = 0.7f + 0.3f * bend

    fun DrawScope.drawTrack(throughLens: Boolean = false) {
        val extent = Size(60.dp.toPx(), 34.dp.toPx())
        val origin = center - Offset(extent.width, extent.height) / 2f
        val radius = CornerRadius(extent.height / 2)
        fun shade(color: Color) = when {
            !enabled -> lerp(color, Color(0xFFDBE1E9), 0.55f)
            interactions.press != null -> lerp(color, Color.Black, 0.12f)
            interactions.hovered -> lerp(color, Color.White, 0.08f)
            else -> color
        }
        // The leading edge passes under the clear knob. Fade it into the end stops.
        val t = position()
        val off = Color(0xFF68778D)
        val trailing = lerp(off, active, ((t - 0.75f) * 4f).coerceAtLeast(0f))
        drawRoundRect(shade(trailing), origin, extent, radius, alpha = if (throughLens) 0.32f else 1f)
        if (t > 0f && t < 1f) {
            val leading = lerp(off, active, (t * 4f).coerceAtMost(1f))
            val edge = center.x + offsetDp.toPx() + (if (rtl) -7.dp.toPx() else 7.dp.toPx())
            clipRect(left = if (rtl) edge else origin.x, right = if (rtl) origin.x + extent.width else edge) {
                drawRoundRect(shade(leading), origin, extent, radius)
            }
        }
        drawRoundRect(Color(0x40112440), origin, extent, radius, style = Stroke(1.dp.toPx()))
    }

    fun DrawScope.drawKnob(dx: Float, glass: Float, restingLens: Boolean) {
        val at = center + Offset(dx, 0f)
        val radius = (14f + 6f * glass).dp.toPx()
        val solid = (1f - glass).coerceIn(0f, 1f) * if (restingLens) 0.28f else 1f
        if (solid > 0f) {
            drawCircle(Color(0x40112245), radius, at + Offset(0f, 1.5.dp.toPx()), alpha = solid)
            drawCircle(if (enabled) thumb else Color(0xFFF4F6F9), radius, at, alpha = solid)
        }
        drawCircle(Color(0x44122545), radius, at, style = Stroke(1.dp.toPx()))
        drawCircle(Color(0xAAFFFFFF), radius - 0.7.dp.toPx(), at, style = Stroke(0.8.dp.toPx()))
    }
}
