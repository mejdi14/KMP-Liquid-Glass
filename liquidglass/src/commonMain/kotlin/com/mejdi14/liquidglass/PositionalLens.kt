package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val TravelGlass = GlassMaterial.Clear.copy(
    cornerRadius = Dp.Infinity, tint = Color.Transparent, edgeWidth = 9.dp,
    refraction = 3.dp, highlight = 0.9f,
)

/**
 * [destination] is a physical rectangle in the artwork's local pixels. Null hides the pill.
 * Supply an opaque [fill] to replace the normal artwork under the lens. Put focus rings
 * and other foreground details on [modifier], outside the single recorded content layer.
 */
@Composable
internal fun PositionalLens(
    destination: () -> Rect?,
    fill: Color,
    held: Boolean,
    dragging: Boolean,
    onBackendChanged: (GlassBackend) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val preferences = LocalGlassPreferences.current
    val target = destination()
    val hosted = LocalBackdrop.current != null
    val animated = if (target != null && !preferences.reducedMotion) {
        animateRectAsState(
            target,
            if (dragging) snap() else spring(dampingRatio = 0.9f, stiffness = 390f),
            label = "Lens bounds",
        )
    } else null
    // Drop the recorded strip as well as the lens input when replay is disabled.
    val artwork = if (preferences.reducedTransparency || preferences.forceFallback) null
        else rememberGraphicsLayer()
    val backend = remember(onBackendChanged) { LensBackend(onBackendChanged) }
    fun position() = if (dragging) target else animated?.value ?: destination()
    fun travelling() = animated != null && (held || animated.value != target)
    fun refracting() = target != null && artwork != null && !artwork.isReleased && (hosted || travelling())

    Box(modifier) {
        Box(
            Modifier.drawWithContent {
                if (artwork != null && refracting()) {
                    artwork.record { this@drawWithContent.drawContent() }
                    drawLayer(artwork)
                } else {
                    val bounds = position()
                    if (bounds != null) {
                        val radius = CornerRadius(bounds.size.minDimension / 2)
                        drawRoundRect(fill, bounds.topLeft, bounds.size, radius)
                        drawRoundRect(
                            Color(0x40112950), bounds.topLeft, bounds.size, radius, style = Stroke(1.dp.toPx()),
                        )
                    }
                    drawContent()
                    backend.report(GlassBackend.Compose)
                }
            },
        ) { content() }
        Spacer(
            Modifier.matchParentSize().layout { measurable, constraints ->
                val bounds = position()?.takeIf { refracting() && !it.isEmpty }
                val lens = bounds?.let {
                    measurable.measure(Constraints.fixed(it.width.roundToInt(), it.height.roundToInt()))
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (lens != null) lens.place(bounds.left.roundToInt(), bounds.top.roundToInt())
                }
            }.drawWithContent {
                drawContent()
                backend.report(backend.lens)
            }.glassUnderlay(TravelGlass, preferences, { backend.lens = it }) { hasScene ->
                drawRect(fill, alpha = if (hasScene) 0.67f else 1f)
                val bounds = position() ?: return@glassUnderlay
                // Center relative to the padded input. Only pixels inside the lens are replaced.
                if (artwork != null && !artwork.isReleased) scale(if (travelling()) 1.09f else 1f) {
                    translate(center.x - bounds.center.x, center.y - bounds.center.y) { drawLayer(artwork) }
                }
            },
        )
    }
}

// The surface remembers its own backend even while unplaced between two trips.
private class LensBackend(private val notify: (GlassBackend) -> Unit) {
    var lens = GlassBackend.Compose
    private var last: GlassBackend? = null

    fun report(renderer: GlassBackend) {
        if (last == renderer) return
        last = renderer
        notify(renderer)
    }
}
