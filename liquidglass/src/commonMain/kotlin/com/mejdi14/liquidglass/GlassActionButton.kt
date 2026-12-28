package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ActionClear = GlassMaterial.Clear.copy(tint = Color(0x9FFFFFFF))

/**
 * One asynchronous action. Hoist [state] and supply localized [labels]. Activation calls
 * [GlassActionState.begin] before [onAction], so even two clicks in one frame start one job.
 * The caller runs the work and calls [GlassActionAttempt.succeed] or [GlassActionAttempt.fail]
 * on the UI thread. Failure allows retry. Call [GlassActionState.reset] after cancellation or
 * to start over. Disabling or removing the button does not cancel the caller's work.
 *
 * The outer [modifier] owns one target including the gap. Allow room for a 48 dp droplet
 * and for wrapped text. The largest label sets the resting size. [enabled] gates new input.
 * The default [material] has a light backing for dark [contentColor]. Custom materials should
 * contrast with the ink and use the same fixed capsule and drop geometry. [onBackendChanged]
 * reports the actual lens renderer during draw. Inherits [LocalGlassPreferences].
 */
@Composable
public fun GlassActionButton(
    state: GlassActionState,
    labels: GlassActionLabels,
    onAction: (GlassActionAttempt) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    material: GlassMaterial = ActionClear,
    contentColor: Color = Color(0xFF152239),
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    key(state) {
        val status = state.status
        val available = enabled && status.canStart
        val source = remember { MutableInteractionSource() }
        val interactions = rememberGlassInteractions(source, available)
        val still = LocalGlassPreferences.current.reducedMotion
        val target = if (status.canStart) 0f else 1f
        val merge = if (still) null else animateFloatAsState(
            target, spring(dampingRatio = 1f, stiffness = 78f), label = "Action droplet",
        )
        val ink = if (enabled) contentColor else contentColor.copy(alpha = contentColor.alpha * 0.78f)
        Box(
            modifier
                .clickable(source, indication = null, enabled = available, role = Role.Button) {
                    if (available) state.begin()?.let(onAction)
                }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .sizeIn(minWidth = 120.dp, minHeight = 48.dp)
                .glassFocusRing(interactions)
                .actionLens(
                    material, progress = { merge?.value ?: target },
                    press = {
                        when {
                            interactions.press != null -> GlassPress(interactions.position)
                            interactions.hovered -> GlassPress(progress = 0.25f)
                            else -> null
                        }
                    },
                    onBackendChanged = onBackendChanged,
                ),
            contentAlignment = Alignment.Center,
        ) {
            ActionLabel(labels, status, ink)
            ActionMark(Modifier.matchParentSize(), status, ink, still)
        }
    }
}

@Composable
private fun ActionLabel(labels: GlassActionLabels, status: GlassActionStatus, ink: Color) {
    val style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    val measurer = rememberTextMeasurer()
    // Reserve all four measurements, but compose only the current text and its semantics.
    Box(
        Modifier.padding(start = 18.dp, end = 74.dp, top = 10.dp, bottom = 10.dp)
            .layout { child, constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                var width = constraints.minWidth
                var height = constraints.minHeight
                for (phase in GlassActionStatus.entries) {
                    val size = measurer.measure(AnnotatedString(labels[phase]), style, constraints = loose).size
                    width = maxOf(width, size.width)
                    height = maxOf(height, size.height)
                }
                val box = child.measure(constraints.copy(minWidth = width, minHeight = height))
                layout(box.width, box.height) { box.place(0, 0) }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Keep the measuring and rendering overloads consistent for multiline font metrics.
        BasicText(AnnotatedString(labels[status]), style = style)
    }
}

@Composable
private fun ActionMark(modifier: Modifier, status: GlassActionStatus, ink: Color, still: Boolean) {
    val spinner = rememberPendingSpinner(status, still)
    Canvas(modifier.then(spinner?.visibility ?: Modifier)) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        val r = minOf(24.dp.toPx(), size.height / 2f, size.width * 3f / 13f)
        val center = Offset(if (rtl) r else size.width - r, size.height / 2f)
        val unit = r / 24f
        val width = 2.2f * unit
        fun point(x: Float, y: Float) = center + Offset(x, y) * unit
        fun line(a: Offset, b: Offset) = drawLine(ink, a, b, width, StrokeCap.Round)
        when (status) {
            GlassActionStatus.Pending -> drawArc(
                ink, spinner?.angle ?: -90f, 260f, false, point(-8f, -8f),
                Size(16f, 16f) * unit, style = Stroke(width, cap = StrokeCap.Round),
            )
            GlassActionStatus.Succeeded -> {
                line(point(-8f, 0f), point(-2f, 6f))
                line(point(-2f, 6f), point(9f, -6f))
            }
            GlassActionStatus.Idle, GlassActionStatus.Failed -> {
                val d = if (rtl) -1f else 1f
                val tip = point(8f * d, 0f)
                line(point(-8f * d, 0f), tip)
                line(point(d, -7f), tip)
                line(point(d, 7f), tip)
            }
        }
    }
}
