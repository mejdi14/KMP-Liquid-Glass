package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shape of the small lens, independent of the toggle target. */
public enum class GlassCheckboxShape {
    /** A 24 dp square with 7 dp corners. */
    RoundedSquare,

    /** A 24 dp disc. */
    Circle,
}

private val CheckBlue = Color(0xFF1655CE)
private val SquareCap = GlassMaterial.Clear.copy(
    cornerRadius = 7.dp, edgeWidth = 7.dp, refraction = 1.5.dp, tint = Color.Transparent,
)
private val RoundCap = SquareCap.copy(cornerRadius = Dp.Infinity)

/**
 * A controlled choice. Activation requests the inverse of [checked] via [onCheckedChange].
 * The owner can accept, decline or reset the value. Setting [enabled] to false disables activation.
 *
 * The outer [modifier] applies to one toggle target of at least 48 dp where space permits.
 * [label] and [description] wrap beside the cap in dark ink for a light background.
 * When both are absent, supply a localized content description via [modifier] semantics.
 *
 * [shape] defaults to [GlassCheckboxShape.RoundedSquare]. [checkedColor] defaults to blue.
 * Translucent colors are backed with white before choosing black or white ink for the check.
 * The cap refracts its own fill and stroke without a [GlassBackdrop]. [LocalGlassPreferences]
 * can snap the stroke immediately or bypass refraction while retaining the mark and focus ring.
 * [onBackendChanged] reports the cap renderer during drawing, as in [GlassSurface].
 */
@Composable
public fun GlassCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    description: String? = null,
    shape: GlassCheckboxShape = GlassCheckboxShape.RoundedSquare,
    checkedColor: Color = CheckBlue,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled)
    Row(
        modifier = modifier
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { if (enabled) onCheckedChange(it) },
            )
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckboxCap(checked, enabled, shape, checkedColor, interactions, onBackendChanged)
        if (!label.isNullOrBlank() || !description.isNullOrBlank()) {
            Column(Modifier.padding(start = 12.dp)) {
                if (!label.isNullOrBlank()) {
                    BasicText(
                        label,
                        style = TextStyle(
                            color = if (enabled) Color(0xFF142139) else Color(0xFF424F65),
                            fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
                        ),
                    )
                }
                if (!description.isNullOrBlank()) {
                    BasicText(
                        description,
                        style = TextStyle(color = Color(0xFF2D3C54), fontSize = 14.sp, lineHeight = 20.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckboxCap(
    checked: Boolean,
    enabled: Boolean,
    shape: GlassCheckboxShape,
    checkedColor: Color,
    interactions: GlassInteractions,
    onBackendChanged: (GlassBackend) -> Unit,
) {
    val preferences = LocalGlassPreferences.current
    val cap = if (shape == GlassCheckboxShape.Circle) RoundCap else SquareCap
    val fill = if (enabled) {
        checkedColor.takeOrElse { CheckBlue }.compositeOver(Color.White)
    } else Color(0xFF64738B)
    val ink = if (fill.luminance() > 0.179f) Color.Black else Color.White
    val empty = if (enabled) Color(0xFFF6F9FF) else Color(0xFFDCE2EC)
    val sheen = remember {
        Brush.verticalGradient(
            0f to Color(0x65FFFFFF), 0.38f to Color.Transparent,
            0.7f to Color.Transparent, 1f to Color(0x26162B56),
        )
    }
    val target = if (checked) 1f else 0f
    val still = preferences.reducedMotion || !enabled
    val progress = if (still) null else animateFloatAsState(
        target, spring(dampingRatio = 1f, stiffness = 480f), label = "Check stroke",
    )
    val pressure = if (still) null else animateFloatAsState(
        if (interactions.press == null) 0f else 1f,
        spring(dampingRatio = 0.65f, stiffness = 600f), label = "Check pressure",
    )
    val squeeze = if (pressure == null) Modifier else Modifier.graphicsLayer {
        val scale = 1f - 0.09f * pressure.value
        scaleX = scale
        scaleY = scale
    }
    Spacer(
        Modifier.size(24.dp)
            .glassFocusRing(interactions)
            .then(squeeze)
            .glassUnderlay(cap, preferences, onBackendChanged) { hasScene ->
                drawChoice(cap.cornerRadius, progress?.value ?: target, empty, fill, ink, sheen, hasScene && enabled)
                if (interactions.press != null) drawRect(Color(0x24102B62))
                else if (interactions.hovered) drawRect(Color(0x12102B62))
            },
    )
}

private fun DrawScope.drawChoice(
    radius: Dp,
    progress: Float,
    empty: Color,
    fill: Color,
    ink: Color,
    sheen: Brush,
    translucent: Boolean,
) {
    // The shader records extra padding on all sides. Align the artwork around its center.
    val unit = 24.dp.roundToPx() / 24f
    val tint = (progress / 0.55f).coerceIn(0f, 1f)
    val edge = Color(0xFF52617B)
    val outline = if (ink == Color.Black) edge else lerp(edge, fill, tint)
    if (!translucent) drawRect(outline)
    val half = 10.5f * unit
    drawRoundRect(
        lerp(empty, fill, tint), center - Offset(half, half), Size(2 * half, 2 * half),
        CornerRadius((radius.toPx() - 1.5f * unit).coerceIn(0f, half)),
        alpha = if (translucent) 0.44f + 0.5f * tint else 1f,
    )
    if (translucent) {
        drawRoundRect(
            outline, center - Offset(half, half), Size(2 * half, 2 * half),
            CornerRadius((radius.toPx() - unit).coerceIn(0f, half)), style = Stroke(unit),
        )
    }
    drawRect(sheen)

    // Both legs follow the same spring in either direction. Skip the round cap at zero length.
    val stroke = ((progress - 0.2f) / 0.8f).coerceIn(0f, 1f)
    if (stroke <= 0f) return
    val start = center + Offset(-6f, 0f) * unit
    val bend = center + Offset(-1.6f, 4.2f) * unit
    val end = center + Offset(6f, -4.4f) * unit
    val width = 2.6f * unit
    // The short leg accounts for about 35% of the total length.
    drawLine(ink, start, lerp(start, bend, (stroke / 0.35f).coerceAtMost(1f)), width, StrokeCap.Round)
    if (stroke > 0.35f) {
        drawLine(ink, bend, lerp(bend, end, (stroke - 0.35f) / 0.65f), width, StrokeCap.Round)
    }
}
