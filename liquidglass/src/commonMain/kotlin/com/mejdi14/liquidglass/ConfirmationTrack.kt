package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

private val ConfirmLens = GlassMaterial.Clear.copy(
    cornerRadius = Dp.Infinity, tint = Color(0x1AFFFFFF), edgeWidth = 10.dp, highlight = 1f, refraction = 8.dp,
)
private val Instruction = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)

@Composable
internal fun ConfirmationTrack(
    modifier: Modifier,
    labels: GlassActionLabels,
    status: GlassActionStatus,
    enabled: Boolean,
    rtl: Boolean,
    position: () -> Float,
    held: Boolean,
    interactions: GlassInteractions,
    fill: Color,
    backend: (GlassBackend) -> Unit,
) {
    val policy = LocalGlassPreferences.current
    val hosted = LocalBackdrop.current != null && !policy.forceFallback && !policy.reducedTransparency
    val measure = rememberTextMeasurer()
    val open = if (policy.reducedMotion) null else animateFloatAsState(
        if (held) 1f else 0f, spring(dampingRatio = 0.76f, stiffness = 420f), label = "Confirmation lens",
    )
    val spinner = rememberPendingSpinner(status, policy.reducedMotion)
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else with(density) { 320.dp.roundToPx() }
        val textBounds = Constraints(maxWidth = (width - with(density) { 80.dp.roundToPx() }).coerceAtLeast(1))
        val layouts = GlassActionStatus.entries.map {
            measure.measure(AnnotatedString(labels[it]), Instruction, constraints = textBounds)
        }
        val height = constraints.constrainHeight(layouts.maxOf { it.size.height } + with(density) { 20.dp.roundToPx() })
        val extent = Size(width.toFloat(), height.toFloat())
        val axis = TrackAxis(extent.width, with(density) { ConfirmInset.toPx() }, rtl)
        val label = layouts[status.ordinal]
        fun DrawScope.track(throughLens: Boolean = false) {
            drawConfirmationTrack(extent, label, status, enabled, rtl, position(), fill, interactions.hovered, hosted, throughLens)
        }
        Spacer(
            Modifier.size(with(density) { width.toDp() }, with(density) { height.toDp() })
                .drawBehind { clipRect { track() } }
                .layout { child, bounds ->
                    val growth = open?.value ?: if (held) 1f else 0f
                    val diameter = minOf((44f + growth * 6f).dp.roundToPx(), width, height)
                    val thumb = child.measure(Constraints.fixed(diameter, diameter))
                    layout(bounds.maxWidth, bounds.maxHeight) {
                        val x = axis.center(position())
                        thumb.place((x - diameter / 2f).roundToInt(), (height - diameter) / 2)
                    }
                }
                .then(spinner?.visibility ?: Modifier)
                .drawWithContent {
                    if (size.isEmpty()) return@drawWithContent
                    drawContent()
                    drawMark(status, enabled, rtl, spinner?.angle ?: -90f)
                }
                .glassUnderlay(ConfirmLens, policy, backend) { hasScene ->
                    // Align the padded lens input with the very same text and fill as the visible track.
                    if (!hasScene) drawRect(Color.White)
                    translate(center.x - axis.center(position()), center.y - height / 2f) { track(hasScene) }
                },
        )
    }
}

private fun DrawScope.drawConfirmationTrack(
    extent: Size,
    label: TextLayoutResult,
    status: GlassActionStatus,
    enabled: Boolean,
    rtl: Boolean,
    fraction: Float,
    fill: Color,
    hovered: Boolean,
    hosted: Boolean,
    throughLens: Boolean,
) {
    val landed = status == GlassActionStatus.Pending || status == GlassActionStatus.Succeeded
    val failed = status == GlassActionStatus.Failed
    val radius = CornerRadius(minOf(extent.minDimension / 2, ConfirmInset.toPx()))
    val base = when {
        failed -> Color(0xFFFFECE8)
        !enabled -> Color(0xFFEBEEF3)
        hovered -> Color(0xFFDCE7F7)
        else -> Color(0xFFE7EEF8)
    }
    val opacity = when {
        landed || failed || !enabled || !hosted -> 1f
        throughLens -> 0.39f
        else -> 0.70f
    }
    drawRoundRect(if (landed) fill else base, size = extent, cornerRadius = radius, alpha = opacity)
    drawRoundRect(Color(0x70FFFFFF), size = extent, cornerRadius = radius, style = Stroke(1.dp.toPx()))
    val color = when {
        landed -> if (fill.luminance() > 0.18f) Color.Black else Color.White
        failed -> Color(0xFF912D24)
        !enabled -> Color(0xFF536078)
        else -> Color(0xFF1E3556)
    }
    // Keep the instruction centered in the remaining space. Once it reaches the end
    // padding, the advancing lens progressively hides it without reflowing the text.
    val inset = ConfirmInset.toPx()
    val distance = (extent.width - 2 * inset).coerceAtLeast(0f) * fraction
    val room = ((extent.width - label.size.width) / 2 - 20.dp.toPx()).coerceAtLeast(0f)
    val shift = if (landed) -20.dp.toPx() else minOf(room, 20.dp.toPx() + distance / 2)
    val x = (extent.width - label.size.width) / 2 + if (rtl) -shift else shift
    drawText(
        label, color,
        topLeft = Offset(x, (extent.height - label.size.height) / 2),
    )
    if (!landed && fraction > 0f) {
        val cut = maxOf(2 * inset, inset + distance + 6.dp.toPx()).coerceAtMost(extent.width)
        drawRoundRect(
            fill, Offset(if (rtl) extent.width - cut else 0f, 0f),
            Size(cut, extent.height), radius, alpha = (distance / inset).coerceIn(0f, 1f),
        )
    }
}

private fun DrawScope.drawMark(status: GlassActionStatus, enabled: Boolean, rtl: Boolean, angle: Float) {
    val ink = when {
        status == GlassActionStatus.Failed -> Color(0xFF912D24)
        !enabled -> Color(0xFF536078)
        else -> Color(0xFF142C50)
    }
    val radius = size.minDimension / 2
    drawCircle(Color(0x35162E50), radius, style = Stroke(1.dp.toPx()))
    // Keep refracted letters away from the sharp glyph even on a busy or light fill.
    val idle = enabled && status == GlassActionStatus.Idle
    drawCircle(if (idle) Color(0x96FFFFFF) else Color(0xF5FFFFFF), radius * if (idle) 0.48f else 0.68f)
    val unit = radius / 22f
    fun point(x: Float, y: Float) = center + Offset(x, y) * unit
    fun line(a: Offset, b: Offset) = drawLine(ink, a, b, 2.4f * unit, StrokeCap.Round)
    when (status) {
        GlassActionStatus.Idle -> {
            val d = if (rtl) -1f else 1f
            val tip = point(3.5f * d, 0f)
            line(point(-2.5f * d, -6f), tip)
            line(point(-2.5f * d, 6f), tip)
        }
        GlassActionStatus.Pending -> drawArc(
            ink, angle, 260f, false, point(-8f, -8f), Size(16f, 16f) * unit,
            style = Stroke(2.4f * unit, cap = StrokeCap.Round),
        )
        GlassActionStatus.Succeeded -> {
            line(point(-7f, 0f), point(-2f, 5f))
            line(point(-2f, 5f), point(7f, -5f))
        }
        GlassActionStatus.Failed -> {
            line(point(-5f, -5f), point(5f, 5f))
            line(point(-5f, 5f), point(5f, -5f))
        }
    }
}
