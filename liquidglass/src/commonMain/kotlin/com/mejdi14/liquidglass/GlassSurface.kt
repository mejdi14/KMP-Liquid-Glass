package com.mejdi14.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawModifierNode
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.registerOnLayoutRectChanged
import androidx.compose.ui.node.DelegatableNode.RegistrationHandle
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Renderer actually drawing the surface, independent of hardware capabilities. */
public enum class GlassBackend {
    /** Compose layers, tint and lighting without a runtime shader. */
    Compose,

    /** Android runtime shader on a hardware-accelerated replay layer, API 33 and above. */
    Agsl,

    /** Skia runtime shader on a desktop, iOS or web replay layer. */
    SkSL,
}

/**
 * Independent, caller-controlled overrides. All default to false.
 *
 * @property reducedMotion Skip decorative motion. A stationary surface never requests animation.
 * @property reducedTransparency Replace the backdrop with opaque white underneath the tint.
 * @property forceFallback Bypass backdrop replay and shaders while preserving the chosen transparency.
 */
@Immutable
public data class GlassPreferences(
    public val reducedMotion: Boolean = false,
    public val reducedTransparency: Boolean = false,
    public val forceFallback: Boolean = false,
)

/** Material inherited by surfaces in this subtree. Defaults to [GlassMaterial.Clear]. */
public val LocalGlassMaterial: ProvidableCompositionLocal<GlassMaterial> =
    compositionLocalOf { GlassMaterial.Clear }

/** Accessibility and rendering policy inherited by surfaces. All overrides default to false. */
public val LocalGlassPreferences: ProvidableCompositionLocal<GlassPreferences> =
    compositionLocalOf { GlassPreferences() }

/**
 * Draws a stationary lens behind [content] using [LocalGlassMaterial] and [LocalGlassPreferences].
 * No gesture handler or semantics are installed. The foreground is composed and drawn once.
 * Size and interaction come from [modifier] and the content. The rim follows the lens shape,
 * leaving foreground and focus indicators unclipped. Allow room outside for a soft shadow.
 *
 * Inside a [GlassBackdrop] overlay the lens samples its source. Without a shader, Compose
 * draws undistorted replay, tint and rim. Missing input and forced fallback skip replay.
 */
@Composable
public fun GlassSurface(
    modifier: Modifier = Modifier,
    material: GlassMaterial = LocalGlassMaterial.current,
    preferences: GlassPreferences = LocalGlassPreferences.current,
    content: @Composable () -> Unit,
) {
    GlassSurface(modifier, material, preferences, onBackendChanged = {}, content = content)
}

/**
 * Draws the same lens as [GlassSurface] and reports its backend on first draw and on changes.
 * [onBackendChanged] runs during drawing. Keep it lightweight and avoid changing the lens in response.
 */
@Composable
public fun GlassSurface(
    modifier: Modifier = Modifier,
    material: GlassMaterial = LocalGlassMaterial.current,
    preferences: GlassPreferences = LocalGlassPreferences.current,
    onBackendChanged: (GlassBackend) -> Unit,
    content: @Composable () -> Unit,
) {
    GlassSurface(
        modifier, material, preferences, material.cornerRadius,
        onBackendChanged = onBackendChanged, content = content,
    )
}

/**
 * Overrides the inherited shape or sampling for this lens only. [cornerRadius] defaults to the
 * material radius. Use zero for square corners and [Dp.Infinity] for a capsule or circle.
 * Set [sampleBackdrop] to false to draw only tint and lighting even inside a [GlassBackdrop].
 * The explicit source of the nearest host is the only input. Nested surfaces never sample
 * each other. [onBackendChanged] reports the actual renderer during drawing.
 *
 * [press] is an optional draw-time read of the caller's interaction state. Return null on
 * release, cancellation or disable. Position and progress affect light and local refraction
 * without moving the hit area. Reduced motion skips the read and treatment entirely.
 */
@Composable
public fun GlassSurface(
    modifier: Modifier = Modifier,
    material: GlassMaterial = LocalGlassMaterial.current,
    preferences: GlassPreferences = LocalGlassPreferences.current,
    cornerRadius: Dp = material.cornerRadius,
    sampleBackdrop: Boolean = true,
    press: (() -> GlassPress?)? = null,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val source = if (sampleBackdrop && !preferences.forceFallback && !preferences.reducedTransparency) {
        LocalBackdrop.current
    } else null
    val style = if (cornerRadius == material.cornerRadius) material else material.copy(cornerRadius = cornerRadius)
    val surface = SurfaceElement(
        style, preferences.reducedTransparency, source,
        if (preferences.reducedMotion) null else press, onBackendChanged,
    )
    Box(modifier.then(surface)) { content() }
}

/** Draw local track artwork over the mapped scene, or supply a self-contained track when absent. */
@Composable
internal fun Modifier.glassUnderlay(
    material: GlassMaterial,
    preferences: GlassPreferences,
    onBackendChanged: (GlassBackend) -> Unit,
    draw: DrawScope.(hasScene: Boolean) -> Unit,
): Modifier {
    val bypass = preferences.forceFallback || preferences.reducedTransparency
    val source = if (bypass) null else LocalBackdrop.current
    return then(SurfaceElement(
        material, preferences.reducedTransparency, source, null, onBackendChanged,
        underlay = draw, bypass = bypass,
    ))
}

@Composable
internal fun Modifier.actionLens(
    material: GlassMaterial,
    progress: () -> Float,
    press: () -> GlassPress?,
    onBackendChanged: (GlassBackend) -> Unit,
): Modifier {
    val policy = LocalGlassPreferences.current
    val source = if (policy.forceFallback || policy.reducedTransparency) null else LocalBackdrop.current
    return then(SurfaceElement(
        material.copy(cornerRadius = 24.dp), policy.reducedTransparency, source,
        if (policy.reducedMotion) null else press, onBackendChanged, merge = progress,
    ))
}

private data class SurfaceElement(
    val material: GlassMaterial,
    val opaque: Boolean,
    val source: BackdropSource?,
    val press: (() -> GlassPress?)?,
    val onBackendChanged: (GlassBackend) -> Unit,
    val underlay: (DrawScope.(Boolean) -> Unit)? = null,
    val bypass: Boolean = false,
    val merge: (() -> Float)? = null,
) : ModifierNodeElement<SurfaceNode>() {
    override fun create() = SurfaceNode(this)
    override fun update(node: SurfaceNode) = node.update(this)
}

private class SurfaceNode(private var element: SurfaceElement) : DelegatingNode() {
    private val cache = delegate(CacheDrawModifierNode {
        with(element) { surface(material, opaque, source, press, underlay, bypass, merge, this@SurfaceNode) }
    })
    private var reported: GlassBackend? = null
    private var effect: GlassEffect? = null

    fun report(backend: GlassBackend) {
        if (reported != backend) {
            reported = backend
            element.onBackendChanged(backend)
        }
    }

    fun lensEffect(): GlassEffect? {
        if (effect == null) effect = createGlassEffect()
        return effect
    }

    private var placement: RegistrationHandle? = null

    override fun onAttach() = observePlacement()

    private fun observePlacement() {
        placement?.unregister()
        // A scrolling ancestor can move a retained lens without redrawing its contents.
        placement = if (element.source == null) null else {
            registerOnLayoutRectChanged(0, 0) { cache.invalidateDraw() }
        }
    }

    override fun onDetach() {
        placement?.unregister()
        placement = null
        releaseEffect()
        reported = null
    }

    private fun releaseEffect() {
        effect?.release()
        effect = null
    }

    fun update(next: SurfaceElement) {
        val changed = element.source !== next.source
        if (element.onBackendChanged !== next.onBackendChanged) reported = null
        element = next
        if (changed && isAttached) observePlacement()
        cache.invalidateDrawCache()
        if ((changed && next.source == null) || next.bypass) releaseEffect()
    }
}

private fun CacheDrawScope.surface(
    material: GlassMaterial,
    opaque: Boolean,
    source: BackdropSource?,
    press: (() -> GlassPress?)?,
    underlay: (DrawScope.(Boolean) -> Unit)?,
    bypass: Boolean,
    merge: (() -> Float)?,
    node: SurfaceNode,
): DrawResult {
    if (size.isEmpty()) return onDrawBehind {}
    val resolved = material.resolve(size, density)
    val lens = if (merge == null) resolved else resolved.copy(
        cornerRadius = minOf(resolved.cornerRadius, size.width * 3f / 13f),
    )
    val radius = CornerRadius(lens.cornerRadius)
    val contour = if (merge == null) null else ActionOutline(size, lens.cornerRadius)
    val rounded = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius)) }
    val fill = if (opaque) lens.tint.compositeOver(Color.White) else lens.tint
    val axis = lens.lightDirection * (size.minDimension / 2f)
    val light = Brush.linearGradient(
        0f to Color.White.copy(alpha = lens.highlight),
        0.52f to Color.White.copy(alpha = lens.highlight * 0.17f),
        1f to Color(0x33101C40),
        start = size.center + axis,
        end = size.center - axis,
    )
    val width = 1.dp.toPx().coerceAtMost(size.minDimension / 2f)
    val inset = Offset(width / 2f, width / 2f)
    val innerSize = Size(size.width - width, size.height - width)
    val innerRadius = CornerRadius((lens.cornerRadius - inset.x).coerceAtLeast(0f))
    val stroke = Stroke(width)
    val drop = 2.dp.toPx()
    val glow = if (press == null) null else Brush.radialGradient(
        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0f)),
        center = Offset.Zero, radius = size.minDimension * 0.8f,
    )
    val replay = if (!bypass && (source != null || underlay != null)) {
        BackdropReplay(source, obtainGraphicsLayer(), lens, node.lensEffect(), underlay)
    } else null
    return onDrawBehind {
        val shape = if (merge == null) lens else lens.copy(
            drop = actionDrop(lens.cornerRadius, merge(), layoutDirection == LayoutDirection.Rtl),
        )
        val outline = contour?.resolve(shape.drop) ?: rounded
        // Keep the cast shadow out of the translucent interior.
        clipPath(outline, ClipOp.Difference) {
            if (contour == null) {
                drawRoundRect(Color(0x09081636), Offset(0f, drop * 3f), size, radius)
                drawRoundRect(Color(0x0F081636), Offset(0f, drop * 2f), size, radius)
                drawRoundRect(Color(0x1B081636), Offset(0f, drop), size, radius)
            } else {
                translate(top = drop * 2f) { drawPath(outline, Color(0x10081636)) }
                translate(top = drop) { drawPath(outline, Color(0x16081636)) }
            }
        }
        val active = shape.withPress(size, press?.invoke())
        val backend = replay?.draw(this, node.requireLayoutCoordinates(), outline, active) ?: GlassBackend.Compose
        if (backend == GlassBackend.Compose) {
            if (contour != null) {
                drawPath(outline, fill)
                drawPath(outline, light, style = stroke)
            } else {
                if (underlay == null) drawRoundRect(fill, cornerRadius = radius)
                else if (replay == null) clipPath(outline) { underlay(false) }
                drawRoundRect(light, inset, innerSize, innerRadius, style = stroke)
            }
        }
        if (glow != null && active.pressProgress > 0f) {
            val position = active.pressPosition
            clipPath(outline) {
                translate(position.x, position.y) {
                    drawRect(glow, topLeft = -position, alpha = active.pressProgress)
                }
            }
        }
        node.report(backend)
    }
}
