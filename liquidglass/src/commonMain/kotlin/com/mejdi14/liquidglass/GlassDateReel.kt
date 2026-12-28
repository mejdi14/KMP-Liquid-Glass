package com.mejdi14.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val ReelText = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

/**
 * A controlled local date, time or combined picker. Supply the desired parts in [value].
 * Inclusive [min] and [max] must have the same parts. Omitted limits span years 1–9999 and
 * the whole day. [minuteStep] must divide 60 and leave a selectable row within the interval.
 * Off-grid values round to the nearest available minute, ties forward. A carry may advance
 * the date. A time-only value stops at the last available minute of the day. Changing month
 * or year shortens the day as needed. Normalization alone never invokes [onValueChange].
 *
 * Tap, scroll, or drag a wheel. A fling previews dependent rows as it turns and proposes a
 * value once at rest. Whole month, day, hour and minute ranges wrap within their field.
 * Partial ranges, single rows, year and period have ends.
 * Tab between fields. Up/down increment/decrement, Page Up/Down move five rows and Home/End
 * select the limits. Enter digits (four for the year, two otherwise), or A/P for period.
 * Enter or leaving focus commits a short entry. Escape discards it. Invalid entries are ignored.
 * Disabling [enabled] or replacing [value] cancels ongoing motion. The caller accepts a proposal
 * by passing it back. No zone conversion or clock lookup occurs.
 *
 * Set [dateOrder], [hourCycle], [fieldLabel] and [formatValue] together for localization.
 * Defaults use English, month first and a 24-hour clock. Return short single-line text for each
 * row. [modifier] sizes the whole reel. Narrow layouts scroll horizontally. The selection band
 * and lettering stay above [material]. [preferences] and [onBackendChanged] apply to its lens.
 */
@Composable
public fun GlassDateReel(
    value: GlassReelValue,
    onValueChange: (GlassReelValue) -> Unit,
    modifier: Modifier = Modifier,
    min: GlassReelValue? = null,
    max: GlassReelValue? = null,
    minuteStep: Int = 1,
    hourCycle: GlassHourCycle = GlassHourCycle.H24,
    dateOrder: GlassDateOrder = GlassDateOrder.MonthDayYear,
    enabled: Boolean = true,
    fieldLabel: (GlassReelField) -> String = { it.label },
    formatValue: (GlassReelField, Int) -> String = { field, number -> field.format(number) },
    material: GlassMaterial = LocalGlassMaterial.current,
    preferences: GlassPreferences = LocalGlassPreferences.current,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val model = remember(value, min, max, minuteStep, hourCycle, dateOrder) {
        ReelModel(value, min, max, minuteStep, hourCycle, dateOrder)
    }
    val scope = rememberCoroutineScope()
    val change by rememberUpdatedState(onValueChange)
    val inputs = remember(model, enabled) {
        model.wheels.map { ReelInput(model, it, scope) { next -> change(next) } }
    }
    DisposableEffect(inputs) { onDispose { inputs.forEach { it.cancel() } } }
    SideEffect { inputs.forEach { it.motionPolicy(preferences.reducedMotion) } }
    // Project the nearest row onto dependent drums only. Keep the original hit targets, value
    // and semantics until the owner accepts the edit. Read this projection in the draw phase.
    val preview = remember(inputs) {
        derivedStateOf {
            val next = inputs.firstNotNullOfOrNull { it.preview }
            if (next == null) model.wheels
            else ReelModel(next, min, max, minuteStep, hourCycle, dateOrder).wheels
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val density = LocalDensity.current
    val row = with(density) { maxOf(48.dp, 32.sp.toDp()) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Reserve stable space for changing month and period names without laying out 9999 years.
        val widths = model.wheels.map { wheel ->
            val samples = when (wheel.field) {
                GlassReelField.Month, GlassReelField.Period -> wheel.rows
                else -> listOf(wheel.selected, wheel.rows.last)
            }
            val width = samples.maxOf { number ->
                val label = formatValue(wheel.field, wheel.display(number))
                measurer.measure(label, ReelText, maxLines = 1).size.width
            }
            with(density) { maxOf(64.dp, width.toDp() + 16.dp) }
        }
        val natural = widths.fold(20.dp, Dp::plus)
        val width = natural.coerceIn(minWidth, maxWidth)
        val extra = (width - natural).coerceAtLeast(0.dp) / widths.size
        val radius = material.cornerRadius.takeIf { it.value > 0f }?.coerceAtMost(24.dp) ?: 0.dp
        GlassSurface(
            Modifier.width(width), material, preferences, cornerRadius = radius,
            onBackendChanged = onBackendChanged,
        ) {
            Box(
                Modifier.fillMaxWidth().padding(3.dp)
                    .background(
                        if (preferences.forceFallback || preferences.reducedTransparency || LocalBackdrop.current == null)
                            Color(0xD6F8FBFF) else Color(0x5EF8FBFF),
                        RoundedCornerShape((radius - 3.dp).coerceAtLeast(0.dp)),
                    )
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Spacer(
                    Modifier.fillMaxWidth().height(row)
                        .background(if (enabled) Color(0xEC153957) else Color(0xFF515F70), RoundedCornerShape(14.dp)),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).focusGroup()) {
                    model.wheels.forEachIndexed { index, wheel ->
                        key(wheel.field) {
                            ReelDrum(
                                wheel, inputs[index], { preview.value[index] },
                                fieldLabel(wheel.field), formatValue, measurer, row, enabled,
                                Modifier.size(widths[index] + extra, row * 4.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelDrum(
    wheel: ReelWheel,
    input: ReelInput,
    preview: () -> ReelWheel,
    label: String,
    format: (GlassReelField, Int) -> String,
    measurer: TextMeasurer,
    row: Dp,
    enabled: Boolean,
    modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val current = format(wheel.field, wheel.display(wheel.selected))
    val gestures = if (enabled) Modifier.reelPointer(input, focus, row) else Modifier
    Spacer(
        modifier.semantics {
            contentDescription = label
            stateDescription = current
            liveRegion = LiveRegionMode.Polite
            progressBarRangeInfo = ProgressBarRangeInfo(
                wheel.selected.toFloat(), wheel.rows.first.toFloat()..wheel.rows.last.toFloat(),
                (wheel.lastIndex - 1).coerceAtLeast(0),
            )
            if (enabled) setProgress { input.setProgress(it) } else disabled()
        }.then(gestures)
            .onKeyEvent { enabled && input.key(it) }
            .focusRequester(focus)
            .onFocusChanged {
                focused = it.isFocused
                if (!focused && enabled) input.confirm()
            }
            .focusable(enabled)
            .drawBehind {
                val height = row.toPx()
                clipRect {
                    val offset = input.position - wheel.index
                    val visible = if (offset == 0f) preview() else wheel
                    drawDrum(visible, visible.index + offset, input.digits, height, measurer, format)
                    if (focused && enabled) {
                        val inset = 4.dp.toPx()
                        for (x in listOf(inset, size.width - inset)) {
                            drawLine(
                                Color(0xFF92EAFF), Offset(x, center.y - height / 4),
                                Offset(x, center.y + height / 4), 2.dp.toPx(), StrokeCap.Round,
                            )
                        }
                    }
                }
            },
    )
}

// Project five visible rows around a cylinder. Clip the ink at both edges of the stationary band.
private fun DrawScope.drawDrum(
    wheel: ReelWheel,
    position: Float,
    digits: String,
    row: Float,
    measurer: TextMeasurer,
    format: (GlassReelField, Int) -> String,
) {
    val nearest = position.roundToInt()
    val turn = (PI / 9).toFloat()
    val radius = row / sin(turn)
    val top = center.y - row / 2
    val bottom = top + row
    for (index in nearest - 3..nearest + 3) {
        if (!wheel.wraps && index !in 0..wheel.lastIndex) continue
        val distance = index - position
        if (abs(distance) > 3f) continue
        val angle = distance * turn
        val y = center.y + sin(angle) * radius
        val depth = cos(angle)
        val text = if (index == nearest && digits.isNotEmpty()) digits
        else format(wheel.field, wheel.display(wheel.at(index)))
        val layout = measurer.measure(text, ReelText, maxLines = 1)
        val origin = Offset(center.x - layout.size.width / 2f, y - layout.size.height / 2f)
        fun DrawScope.ink(color: Color) {
            scale(0.75f + depth * 0.25f, depth, Offset(center.x, y)) {
                drawText(layout, color, topLeft = origin)
            }
        }
        val edgeFade = ((size.height / 2 - abs(y - center.y)) / (row * 0.35f)).coerceIn(0f, 1f)
        val outside = Color(0xFF20344C).copy(alpha = depth * edgeFade)
        if (y - layout.size.height / 2f < top) clipRect(bottom = top) { ink(outside) }
        if (y + layout.size.height / 2f > bottom) clipRect(top = bottom) { ink(outside) }
        if (abs(y - center.y) < (row + layout.size.height) / 2) {
            clipRect(top = top, bottom = bottom) { ink(Color.White) }
        }
    }
}
