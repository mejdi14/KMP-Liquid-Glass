package com.mejdi14.liquidglass

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Decorative mark between repeats of a [GlassBadge] label. */
public enum class GlassBadgeSeparator {
    /** Round point in the label color. */
    Dot,

    /** Rotated square in the label color. */
    Diamond,

    /** Leave the interval clear. */
    Space,
}

private val Ember = Color(0xF5AE3504)
private val BadgeLens = GlassMaterial.Clear.copy(
    cornerRadius = Dp.Infinity, tint = Color.Transparent, refraction = 3.dp, edgeWidth = 7.dp,
)
private val BadgeText = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

/**
 * A read-only capsule for a short [label]. The moving strip has one accessible reading.
 * [separator] is decorative. [tint] defaults to burnt orange. [style] overrides the default
 * 14 sp semibold type, with automatic black or white ink unless a color is supplied.
 * Automatic ink assumes a light background behind translucent tints. Check contrast or
 * provide an explicit color for dark scenes. The lens samples the badge strip over an optional registered scene.
 * No [GlassBackdrop] is required.
 *
 * [loopsPerSecond] counts one label plus its separator per cycle. Hover doubles the rate
 * up to a maximum of four cycles per second. Zero, negative or non-finite
 * values and reduced motion center one label. Long labels wrap to two stationary lines with
 * ellipsis, keeping the full label in semantics. [modifier] controls the outer bounds.
 * The default maximum width is 220 dp. Below 40 dp the strip stays still. Offscreen
 * and unfocused windows pause the clock. [LocalGlassPreferences] governs all overrides.
 * [onBackendChanged] reports the actual renderer as in [GlassSurface].
 */
@Composable
public fun GlassBadge(
    label: String,
    modifier: Modifier = Modifier,
    separator: GlassBadgeSeparator = GlassBadgeSeparator.Dot,
    tint: Color = Ember,
    loopsPerSecond: Float = 0.4f,
    style: TextStyle = TextStyle.Default,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val preferences = LocalGlassPreferences.current
    val color = tint.takeOrElse { Ember }
    val onWhite = color.compositeOver(Color.White)
    val fill = if (preferences.reducedTransparency) onWhite else color
    // Pick the higher contrast ink on the light backing used for reduced transparency.
    val ink = style.color.takeOrElse { if (onWhite.luminance() > 0.179f) Color.Black else Color.White }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var inWindow by remember { mutableStateOf(false) }
    var clipped by remember { mutableStateOf(true) }
    BoxWithConstraints(
        modifier.widthIn(max = 220.dp)
            .hoverable(hover)
            .semantics { text = AnnotatedString(label) }
            // Window visibility also handles unplacement. A nested scroll viewport can clip sooner.
            .onVisibilityChanged(minFractionVisible = 0f) { inWindow = it }
            .onGloballyPositioned { clipped = it.boundsInWindow().isEmpty },
        propagateMinConstraints = true,
    ) {
        val inset = minOf(16.dp, maxWidth / 4)
        val layout = measurer.measure(
            text = label.trim(),
            style = BadgeText.merge(style).copy(color = ink, textAlign = TextAlign.Center),
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
            constraints = Constraints(
                maxWidth = with(density) { (maxWidth - inset * 2).roundToPx() },
                maxHeight = constraints.maxHeight,
            ),
        )
        val speed = badgeSpeed(
            loopsPerSecond, preferences.reducedMotion,
            fits = maxWidth >= 40.dp && label.isNotBlank() &&
                layout.lineCount == 1 && !layout.hasVisualOverflow,
        )
        val phase = remember(label, speed > 0f) { mutableDoubleStateOf(0.0) }
        val rate by rememberUpdatedState(if (hovered) minOf(4f, speed * 2f) else speed)
        if (speed > 0f && inWindow && !clipped && LocalWindowInfo.current.isWindowFocused) {
            LaunchedEffect(phase) {
                var last = withFrameNanos { it }
                while (true) {
                    withFrameNanos { now ->
                        phase.doubleValue = advanceBadge(phase.doubleValue, now - last, rate)
                        last = now
                    }
                }
            }
        }
        val width = with(density) { layout.size.width.toDp() } + inset * 2
        val height = with(density) { layout.size.height.toDp() } + 12.dp
        Spacer(
            Modifier.size(maxOf(64.dp, width, height), height)
                .glassUnderlay(BadgeLens, preferences, onBackendChanged) { hasScene ->
                    drawRect(fill, alpha = if (hasScene) 0.92f else 1f)
                    drawBadge(layout, ink, separator, if (speed > 0f) phase.doubleValue else null)
                },
        )
    }
}

internal fun badgeSpeed(requested: Float, reducedMotion: Boolean, fits: Boolean): Float =
    if (reducedMotion || !fits || !requested.isFinite()) 0f else requested.coerceIn(0f, 4f)

internal fun advanceBadge(phase: Double, elapsedNanos: Long, speed: Float): Double =
    (phase + elapsedNanos.coerceAtLeast(0L) / 1e9 * speed) % 1.0

private fun DrawScope.drawBadge(
    layout: TextLayoutResult,
    ink: Color,
    separator: GlassBadgeSeparator,
    phase: Double?,
) {
    val width = layout.size.width.toFloat()
    val origin = Offset(center.x - width / 2f, center.y - layout.size.height / 2f)
    if (phase == null) {
        drawText(layout, topLeft = origin)
        return
    }
    val gap = 20.dp.toPx()
    val period = width + gap
    val travel = (phase * period).toFloat()
    var x = (origin.x + if (layoutDirection == LayoutDirection.Rtl) travel else -travel) % period
    if (x > 0f) x -= period
    while (x < size.width) {
        drawText(layout, topLeft = Offset(x, origin.y))
        val mark = Offset(x + width + gap / 2f, center.y)
        val r = 1.8.dp.toPx()
        when (separator) {
            GlassBadgeSeparator.Dot -> drawCircle(ink, r, mark)
            GlassBadgeSeparator.Diamond -> rotate(45f, mark) {
                drawRect(ink, mark - Offset(r, r), Size(2 * r, 2 * r))
            }
            GlassBadgeSeparator.Space -> Unit
        }
        x += period
    }
}
