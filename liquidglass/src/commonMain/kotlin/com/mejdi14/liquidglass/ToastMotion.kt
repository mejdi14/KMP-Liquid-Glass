package com.mejdi14.liquidglass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.PI
import kotlin.math.sign
import kotlin.math.sin

/** A single pulse per arrival. Revealing an older message or replacing its text stays quiet. */
internal class ToastArrival(animate: Boolean) {
    private val wave = Animatable(if (animate) 0f else 1f)
    val progress get() = wave.value
    var host: LayoutCoordinates? = null
    var front: LayoutCoordinates? = null

    suspend fun show(still: Boolean) {
        if (still) wave.snapTo(1f)
        else if (wave.value < 1f) wave.animateTo(1f, tween(440, easing = LinearEasing))
    }
}

/**
 * Reuse the registered layer inside two narrow, opposing wave fronts. Drawing on the host
 * outside its scroll clip keeps the disturbance localized to the leading card's perimeter.
 * Nothing outside these bands is replayed. Labels and the glass itself draw afterwards.
 */
@Composable
internal fun Modifier.toastRipple(arrival: ToastArrival, material: GlassMaterial): Modifier {
    val policy = LocalGlassPreferences.current
    val source = LocalBackdrop.current ?: return this
    if (policy.reducedMotion || policy.reducedTransparency || policy.forceFallback) return this
    return onPlaced { arrival.host = it }.drawWithCache {
        val matrix = Matrix()
        val path = Path().apply { fillType = PathFillType.EvenOdd }
        val reach = 28.dp.toPx()
        onDrawBehind {
            val t = arrival.progress
            if (t <= 0f || t >= 1f) return@onDrawBehind
            val host = arrival.host?.takeIf { it.isAttached } ?: return@onDrawBehind
            val front = arrival.front?.takeIf { it.isAttached } ?: return@onDrawBehind
            val bounds = host.localBoundingBoxOf(front, clipBounds = false)
            if (bounds.isEmpty || !bounds.isFinite || source.mapping(host, matrix, reach.toInt()) == null) {
                return@onDrawBehind
            }
            val radius = material.resolve(bounds.size, density).cornerRadius
            val distance = reach * t
            val amplitude = 0.035f * sin(t * PI.toFloat())
            fun band(inset: Float, bend: Float) {
                val outside = inset + 5.dp.toPx()
                path.reset()
                path.addRoundRect(RoundRect(bounds.inflate(outside), CornerRadius(radius + outside)))
                path.addRoundRect(RoundRect(bounds.inflate(inset), CornerRadius(radius + inset)))
                clipPath(path) {
                    withTransform({
                        scale(1f + bend, 1f + bend * 2f, bounds.center)
                        transform(matrix)
                    }) { drawLayer(source.layer) }
                }
            }
            band(distance, amplitude)
            band(distance + 5.dp.toPx(), -amplitude * 0.55f)
        }
    }
}

/** Scale each new row into its own measured space. On collapse, only the space lingers. */
@Composable
internal fun Modifier.unfoldToast(progress: State<Float>?, expanded: Boolean): Modifier {
    if (progress == null) return this
    var lastHeight by remember { mutableIntStateOf(0) }
    return layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val fraction = progress.value.coerceIn(0f, 1f)
        val height = if (expanded) child.height else lastHeight
        layout(child.width, (height * fraction).roundToInt()) {
            child.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0.5f, 0f)
                scaleX = fraction
                scaleY = fraction
                alpha = fraction
            }
        }
    }.onSizeChanged { if (it.height > 0) lastHeight = it.height }
}

internal class ToastSwipe(private val scope: CoroutineScope) {
    private var offset by mutableFloatStateOf(0f)
    private var settle: Job? = null
    var leaving by mutableStateOf(false)
        private set

    fun stopMotion() {
        settle?.cancel()
        offset = 0f
    }

    fun modifier(still: Boolean, dismiss: () -> Unit): Modifier {
        // The recognizer stays at rest. Only the child layer follows the finger.
        val input = if (leaving) Modifier else Modifier.pointerInput(this, still) {
            fun finish(accepted: Boolean) {
                if (still) {
                    offset = 0f
                    if (accepted) dismiss()
                    return
                }
                leaving = accepted
                val end = if (accepted) size.width * sign(offset) else 0f
                settle = scope.launch {
                    animate(
                        initialValue = offset, targetValue = end,
                        animationSpec = if (accepted) tween(140, easing = LinearEasing) else spring(stiffness = 420f),
                    ) { value, _ -> offset = value }
                    if (accepted) dismiss()
                }
            }
            detectHorizontalDragGestures(
                onDragStart = { settle?.cancel() },
                onDragCancel = { finish(false) },
                onDragEnd = { finish(abs(offset) >= size.width * 0.35f) },
            ) { change, dx ->
                change.consume()
                offset = (offset + dx).coerceIn(-size.width.toFloat(), size.width.toFloat())
            }
        }
        return input.graphicsLayer {
            translationX = offset
            alpha = 1f - (abs(offset) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.9f
        }
    }
}
