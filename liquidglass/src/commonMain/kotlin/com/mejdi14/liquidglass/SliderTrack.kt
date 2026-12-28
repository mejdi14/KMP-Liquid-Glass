package com.mejdi14.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val SliderLens = GlassMaterial.Clear.copy(
    cornerRadius = Dp.Infinity, tint = Color(0x10FFFFFF), edgeWidth = 12.dp,
    refraction = 5.dp, highlight = 0.96f,
)

@Composable
internal fun SliderTrack(
    input: SliderInput,
    fraction: Float,
    enabled: Boolean,
    interactions: GlassInteractions,
    active: Color,
    backend: (GlassBackend) -> Unit,
    modifier: Modifier,
) {
    val policy = LocalGlassPreferences.current
    val restingLens = enabled && LocalBackdrop.current != null
    val moving = enabled && !policy.reducedMotion
    val held = input.held
    val open = if (moving) animateFloatAsState(
        if (held) 1f else 0f, spring(dampingRatio = 0.79f, stiffness = 420f), label = "Slider aperture",
    ) else null
    val stretch = remember(input) { Animatable(0f) }
    if (moving && held) {
        val speed = input.speed
        LaunchedEffect(speed) {
            stretch.snapTo((speed / 1600f).coerceIn(0f, 1f))
            stretch.animateTo(0f, spring(dampingRatio = 1f, stiffness = 150f))
        }
    }
    fun aperture() = open?.value?.coerceIn(0f, 1f) ?: if (held) 1f else 0f
    fun fill() = when {
        !enabled -> lerp(active, Color(0xFFBBC4D3), 0.5f)
        interactions.hovered -> lerp(active, Color.Black, 0.1f)
        else -> active
    }
    var width by remember { mutableIntStateOf(0) }
    val report = remember(backend) { SliderBackend(backend) }
    Spacer(
        modifier.then(if (enabled) Modifier.sliderPointer(input) else Modifier)
            .glassFocusRing(interactions)
            .onSizeChanged { width = it.width }
            .drawBehind {
                val x = TrackAxis(size.width, SliderInset.toPx(), input.rtl).center(fraction)
                rail(0f, size.width, x, input.rtl, fill())
            }
            .layout { child, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val amount = aperture()
                val pull = if (moving && held) stretch.value else 0f
                val x = TrackAxis(w.toFloat(), SliderInset.toPx(), input.rtl).center(fraction)
                // Leave both icon slots clear, even during a fast flick into an end stop.
                val limit = (2 * (minOf(x, w - x) + 10.dp.toPx())).roundToInt()
                val desired = SliderThumbWidth + (amount * (32f + 14f * pull)).dp
                val lensWidth = minOf(w, limit, desired.roundToPx())
                val lensHeight = (24f + amount * (14f - 3f * pull)).dp.roundToPx().coerceAtMost(h)
                val thumb = child.measure(Constraints.fixed(lensWidth, lensHeight))
                layout(w, h) {
                    thumb.place((x - thumb.width / 2f).roundToInt(), (h - thumb.height) / 2)
                }
            }
            .drawWithContent {
                if (size.isEmpty()) return@drawWithContent
                val amount = aperture()
                val glass = (restingLens || amount > 0f) && !policy.reducedTransparency && !policy.forceFallback
                val cap = CornerRadius(size.minDimension / 2)
                if (glass) {
                    drawContent()
                } else {
                    drawRoundRect(Color(0x27132347), Offset(0f, 2.dp.toPx()), size, cap)
                }
                report.update(if (glass) report.lens else GlassBackend.Compose)
                val solid = when {
                    !glass -> 1f
                    restingLens -> 0.26f * (1f - amount)
                    else -> 1f - amount
                }
                val face = if (enabled) Color.White else Color(0xFFE7EBF1)
                drawRoundRect(face, cornerRadius = cap, alpha = solid)
                drawRoundRect(Color(0x66162E50), cornerRadius = cap, style = Stroke(1.dp.toPx()))
                if (!glass && amount > 0f) {
                    drawCircle(fill(), 3.dp.toPx(), alpha = amount)
                }
            }
            .glassUnderlay(SliderLens, policy, { report.lens = it }) { hasScene ->
                // The padded sample and the visible thumb have the same center.
                val dx = TrackAxis(width.toFloat(), SliderInset.toPx(), input.rtl).center(fraction)
                drawRect(if (hasScene) Color(0x58FFFFFF) else Color.White)
                scale(1f + 0.26f * aperture()) {
                    rail(center.x - dx, width.toFloat(), center.x, input.rtl, fill())
                }
            },
    )
}

private fun DrawScope.rail(left: Float, width: Float, split: Float, rtl: Boolean, active: Color) {
    val height = 8.dp.toPx()
    val origin = Offset(left, center.y - height / 2)
    val extent = Size(width, height)
    val radius = CornerRadius(height / 2)
    drawRoundRect(Color(0xFFADB9CC), origin, extent, radius)
    clipRect(left = if (rtl) split else left, right = if (rtl) left + width else split) {
        drawRoundRect(active, origin, extent, radius)
    }
}

private class SliderBackend(private val notify: (GlassBackend) -> Unit) {
    var lens = GlassBackend.Compose
    private var last: GlassBackend? = null

    fun update(value: GlassBackend) {
        if (last == value) return
        last = value
        notify(value)
    }
}
