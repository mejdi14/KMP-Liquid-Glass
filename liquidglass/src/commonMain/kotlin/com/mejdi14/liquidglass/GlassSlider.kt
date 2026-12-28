package com.mejdi14.liquidglass

import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SliderBlue = Color(0xFF165BD8)

/**
 * A controlled horizontal slider. Pass the accepted [onValueChange] proposal back as [value].
 * Both [value] and the strictly increasing [valueRange] must be finite. Values are clamped
 * and snapped without calling back. Zero [steps] is continuous. Positive counts specify
 * evenly spaced interior stops, with ties going toward the larger value. Negative counts fail.
 *
 * A track tap proposes on release. Horizontal drags propose as they move. Vertical scrolling,
 * cancellation, disabling [enabled] or replacing the value externally interrupts the edit.
 * [onValueChangeFinished] runs once on release after a changed proposal, including key repeats,
 * or immediately after a successful accessibility change. Arrows move one stop (1% when
 * continuous), Page Up/Down about 10%, Home/End to the limits. Left and right mirror in RTL.
 *
 * [modifier] wraps one focus target. Supply a localized [label] or a content description.
 * A pure [valueFormatter] enables a visible and spoken readout. It also formats both limits
 * to reserve space. Use a light backing for the dark header. [leadingIcon] and [trailingIcon]
 * are decorative. [activeColor] defaults to blue. The thumb samples its own track, honors
 * [LocalGlassPreferences] and reports its renderer via [onBackendChanged].
 * A [GlassBackdrop] keeps the resting lens active.
 */
@Composable
public fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    label: String? = null,
    valueFormatter: ((Float) -> String)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    activeColor: Color = SliderBlue,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val scale = remember(valueRange, steps) { SliderScale(valueRange, steps) }
    val current = scale.normalize(value)
    val readout = valueFormatter?.invoke(current)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val input = remember(scale, enabled, rtl) {
        SliderInput(scale, rtl, current, { change(it) }, { finish?.invoke() })
    }
    SideEffect { input.accept(current) }
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled)
    Column(
        modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {
                if (label != null) contentDescription = label
                if (readout != null) stateDescription = readout
                progressBarRangeInfo = ProgressBarRangeInfo(current, valueRange, steps)
                if (enabled) setProgress { input.setProgress(it) } else disabled()
            }
            .onKeyEvent { enabled && input.key(it) }
            .onFocusChanged { if (!it.isFocused) input.cancelKey() }
            .focusable(enabled, source)
            .hoverable(source, enabled),
    ) {
        if (label != null || readout != null) {
            SliderHeader(label, readout, valueFormatter, scale, enabled)
        }
        Row(
            Modifier.fillMaxWidth().height(48.dp).clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) Box(Modifier.padding(end = 12.dp)) { leadingIcon() }
            SliderTrack(
                input, scale.fraction(current), enabled, interactions,
                activeColor.takeOrElse { SliderBlue }.compositeOver(Color.White),
                onBackendChanged, Modifier.weight(1f).fillMaxHeight(),
            )
            if (trailingIcon != null) Box(Modifier.padding(start = 12.dp)) { trailingIcon() }
        }
    }
}

@Composable
private fun SliderHeader(
    label: String?,
    readout: String?,
    formatter: ((Float) -> String)?,
    scale: SliderScale,
    enabled: Boolean,
) {
    val ink = if (enabled) Color(0xFF152239) else Color(0xFF59667A)
    val style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
        if (label != null) BasicText(label, Modifier.weight(1f).padding(end = 8.dp), style)
        else Spacer(Modifier.weight(1f))
        if (readout != null && formatter != null) {
            val text = style.copy(textAlign = TextAlign.End, fontFeatureSettings = "tnum")
            val measure = rememberTextMeasurer()
            val low = AnnotatedString(formatter(scale.range.start))
            val high = AnnotatedString(formatter(scale.range.endInclusive))
            BasicText(
                AnnotatedString(readout),
                Modifier.layout { child, constraints ->
                    val width = maxOf(measure.measure(low, text).size.width, measure.measure(high, text).size.width)
                    val value = child.measure(constraints.copy(minWidth = width.coerceAtMost(constraints.maxWidth)))
                    layout(value.width, value.height) { value.place(0, 0) }
                },
                text,
            )
        }
    }
}
