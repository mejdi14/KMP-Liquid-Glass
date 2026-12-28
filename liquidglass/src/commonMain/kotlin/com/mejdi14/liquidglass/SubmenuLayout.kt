package com.mejdi14.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round

/** Window pixels, captured only for the open branch of each lazy list. */
internal class SubmenuAnchor {
    var bounds by mutableStateOf<IntRect?>(null)
    var opensRight by mutableStateOf<Boolean?>(null)
}

/** Number of additional columns that can open without covering earlier rows. */
internal fun submenuCapacity(viewport: IntRect, root: IntRect, gap: Int, rtl: Boolean): Int {
    val pitch = (root.width + gap).coerceAtLeast(1)
    val left = (root.left - viewport.left) / pitch
    val right = (viewport.right - root.right) / pitch
    val preferred = if (rtl) left else right
    return if (preferred > 0) preferred else maxOf(left, right, 0)
}

/** Continue away from the ancestors while there's room, then flip or clamp on resize. */
internal class SubmenuPlacement(
    row: IntRect,
    viewport: IntRect,
    size: IntSize,
    gap: Int,
    inset: Int,
    preferRight: Boolean,
) {
    private val rightSpace = viewport.right - row.right - inset - gap
    private val leftSpace = row.left - viewport.left - inset - gap
    val right = when {
        minOf(leftSpace, rightSpace) >= size.width -> preferRight
        leftSpace == rightSpace -> preferRight
        else -> rightSpace > leftSpace
    }
    val edge = if (right) row.right else row.left
    val x = (if (right) edge + inset + gap else edge - inset - gap - size.width)
        .coerceIn(viewport.left, viewport.right - size.width)
    val y = (row.top - inset).coerceIn(viewport.top, viewport.bottom - size.height)
}

@Composable
internal fun SubmenuLayout(
    anchor: SubmenuAnchor,
    previous: SubmenuAnchor?,
    keys: Modifier,
    onLost: () -> Unit,
    content: @Composable (State<Float>) -> Unit,
) {
    val row = anchor.bounds
    if (row == null || row.isEmpty) {
        if (row != null || anchor.opensRight != null) LaunchedEffect(anchor) { onLost() }
        return
    }
    val still = LocalGlassPreferences.current.reducedMotion
    val growth = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) growth.snapTo(1f)
        else if (growth.value != 1f) growth.animateTo(1f, tween(160))
    }
    val progress = growth.asState()
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    Layout(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)
            .onPlaced { origin = it.positionInWindow().round() },
        content = { Box(keys.pointerInput(Unit) {}.focusTarget()) { content(progress) } },
    ) { children, constraints ->
        val viewport = IntRect(origin, IntSize(constraints.maxWidth, constraints.maxHeight))
        val panel = children.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val placement = SubmenuPlacement(
            row, viewport, IntSize(panel.width, panel.height), 6.dp.roundToPx(), 6.dp.roundToPx(),
            previous?.opensRight ?: (layoutDirection == LayoutDirection.Ltr),
        )
        layout(viewport.width, viewport.height) {
            anchor.opensRight = placement.right
            panel.placeWithLayer(placement.x - viewport.left, placement.y - viewport.top) {
                val t = progress.value
                // The near edge starts at the parent row, even after horizontal or vertical clamping.
                val startX = if (placement.right) placement.edge else placement.edge - panel.width
                transformOrigin = TransformOrigin(if (placement.right) 0f else 1f, 0f)
                translationX = (startX - placement.x) * (1f - t)
                translationY = (row.top - placement.y) * (1f - t)
                scaleX = 0.18f + 0.82f * t
                scaleY = t + (1f - t) * row.height.coerceAtMost(panel.height) / panel.height.coerceAtLeast(1)
                alpha = (t * 3f).coerceAtMost(1f)
            }
        }
    }
}
