package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ButtonClear = GlassMaterial.Clear.copy(tint = Color(0x99FFFFFF))
private val ButtonDisabled = GlassMaterial.Clear.copy(tint = Color(0xD6DBE2EC), highlight = 0.3f)

/**
 * A capsule with one [onClick] action and a centered row of non-interactive [content].
 * The outer [modifier] owns the hit target, at least 48 dp in both axes when space allows.
 * [enabled] controls pointer, accessibility and keyboard activation. Supply a dedicated
 * [interactionSource] to observe presses, hover and focus.
 *
 * The default [material] uses clear optics with a 60% white tint for dark text, switching
 * to muted gray when disabled. A supplied material replaces both presets. Pass a copy
 * of [GlassMaterial.Tinted] and choose contrasting ink for a colored button. [contentPadding]
 * defaults to 18 dp horizontally and 10 dp vertically. Use 12 dp all around a 24 dp icon.
 *
 * By default the button merges the semantics of its children. Set [contentDescription] to
 * a localized name for an icon or a transitioning label to replace all child semantics.
 * [onBackendChanged] reports the actual renderer during drawing, as in [GlassSurface].
 */
@Composable
public fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    material: GlassMaterial = if (enabled) ButtonClear else ButtonDisabled,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    interactionSource: MutableInteractionSource? = null,
    contentDescription: String? = null,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled)
    // A replacement source owns a new gesture lifetime, including Foundation’s click recognizer.
    key(source) {
        Box(
            modifier
                .clickable(
                    interactionSource = source,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                ) { if (enabled) onClick() }
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .glassFocusRing(interactions),
            contentAlignment = Alignment.Center,
        ) {
            ButtonLens(
                Modifier.matchParentSize(), material, interactions, enabled, onBackendChanged,
            )
            val label = if (contentDescription == null) Modifier else {
                Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
            }
            Row(
                modifier = label.alpha(if (enabled) 1f else 0.72f).padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
private fun ButtonLens(
    modifier: Modifier,
    material: GlassMaterial,
    interactions: GlassInteractions,
    enabled: Boolean,
    onBackendChanged: (GlassBackend) -> Unit,
) {
    val still = LocalGlassPreferences.current.reducedMotion
    val pressure = if (still || !enabled) null else key(interactions) {
        animateFloatAsState(
            targetValue = if (interactions.press == null) 0f else 1f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
            label = "Glass pressure",
        )
    }
    // Only the lens grows. The label, semantics, focus and pointer bounds stay stationary.
    val swell = if (pressure == null) Modifier else Modifier.graphicsLayer {
        val point = interactions.position
        if (!size.isEmpty() && point.isFinite) {
            // Anchor toward the opposite edge so the pressed side moves furthest.
            transformOrigin = TransformOrigin(
                1f - (point.x / size.width).coerceIn(0f, 1f),
                1f - (point.y / size.height).coerceIn(0f, 1f),
            )
        }
        val growth = 4.dp.toPx() * pressure.value
        scaleX = 1f + growth / size.width.coerceAtLeast(1f)
        scaleY = 1f + growth / size.height.coerceAtLeast(1f)
    }
    GlassSurface(
        modifier = modifier.then(swell).drawWithContent {
            drawContent()
            val held = still && interactions.press != null
            if (held || interactions.hovered) {
                drawRoundRect(
                    Color.White.copy(alpha = if (held) 0.16f else 0.05f),
                    cornerRadius = CornerRadius(size.minDimension / 2f),
                )
            }
        },
        material = material,
        cornerRadius = Dp.Infinity,
        press = {
            val amount = pressure?.value ?: 0f
            if (amount > 0f) GlassPress(interactions.position, amount) else null
        },
        onBackendChanged = onBackendChanged,
    ) {}
}

/** Two colors keep the keyboard outline visible on both light and dark scenery. */
internal fun Modifier.glassFocusRing(interactions: GlassInteractions): Modifier = drawWithContent {
    drawContent()
    if (interactions.focused) {
        val gap = 3.dp.toPx()
        val origin = Offset(-gap, -gap)
        val extent = Size(size.width + gap * 2, size.height + gap * 2)
        val radius = CornerRadius(extent.minDimension / 2f)
        drawRoundRect(Color.White, origin, extent, radius, style = Stroke(4.dp.toPx()))
        drawRoundRect(Color(0xFF153CA4), origin, extent, radius, style = Stroke(2.dp.toPx()))
    }
}
