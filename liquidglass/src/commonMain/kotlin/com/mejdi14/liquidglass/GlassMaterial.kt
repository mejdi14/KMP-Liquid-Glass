package com.mejdi14.liquidglass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/**
 * Optical inputs for one lens. Use [Clear] to reset to the defaults or copy a preset to customize it.
 * Distances are resolved at draw density and limited to half the shorter side of the lens.
 * Negative and unspecified distances resolve to zero. [Dp.Infinity] selects the upper limit.
 *
 * @property cornerRadius Rounded corner radius, 24 dp by default. Use [Dp.Infinity] for a capsule.
 * @property edgeWidth Width of the inner refraction band, 16 dp by default.
 * @property refraction Maximum backdrop displacement, 15 dp by default. Zero disables bending.
 * @property blur Backdrop blur radius, zero by default. Requires a blur-capable backend.
 * @property tint Center overlay color, white at about 14% opacity by default. Unspecified means transparent.
 *   With a shader, the illuminated bevel lets more scenery through translucent tints.
 * @property highlight Rim light intensity from 0 to 1, default 0.9. Non-finite values disable it.
 * @property lightDirection Vector toward the light in local coordinates, with positive y down.
 *   The renderer normalizes it. Zero and non-finite vectors use the default upper-left diagonal.
 */
@Immutable
public data class GlassMaterial(
    public val cornerRadius: Dp = 24.dp,
    public val edgeWidth: Dp = 16.dp,
    public val refraction: Dp = 15.dp,
    public val blur: Dp = 0.dp,
    public val tint: Color = Color(0x24FFFFFF),
    public val highlight: Float = 0.9f,
    public val lightDirection: Offset = Offset(-1f, -1f),
) {
    public companion object {
        /** Light white veil, sharp refraction and no blur. */
        public val Clear: GlassMaterial = GlassMaterial()

        /** Soft 12 dp blur with less displacement and a milky white veil. */
        public val Frosted: GlassMaterial = Clear.copy(
            edgeWidth = 19.dp,
            refraction = 12.dp,
            blur = 12.dp,
            tint = Color(0x52FFFFFF),
        )

        /** Clear refraction with a wider edge, a light 4 dp blur and a brighter veil. */
        public val Hybrid: GlassMaterial = Clear.copy(
            edgeWidth = 21.dp,
            refraction = 17.dp,
            blur = 4.dp,
            tint = Color(0x38FFFFFF),
        )

        /** Clear optics under a translucent blue tint. */
        public val Tinted: GlassMaterial = Clear.copy(tint = Color(0x505A95FF))
    }
}

/**
 * Optional decorative pressure, supplied by a control that owns the actual input.
 * [position] is measured in local pixels from the top left. It clamps to the lens bounds.
 * Unspecified or non-finite positions use the center, including for keyboard activation.
 * [progress] ranges from zero (rest) to one (fully pressed). Non-finite values reset to rest.
 */
@Immutable
public data class GlassPress(
    public val position: Offset = Offset.Unspecified,
    public val progress: Float = 1f,
)

/** Distances in local physical pixels and a unit vector toward the light. */
internal data class ResolvedGlassMaterial(
    val cornerRadius: Float,
    val edgeWidth: Float,
    val refraction: Float,
    val blur: Float,
    val tint: Color,
    val highlight: Float,
    val lightDirection: Offset,
    val pressPosition: Offset = Offset.Zero,
    val pressProgress: Float = 0f,
    val drop: Offset = Offset.Zero,
)

/** Apply pressure to a cached, unpressed material. Sampling support stays constant. */
internal fun ResolvedGlassMaterial.withPress(size: Size, press: GlassPress?): ResolvedGlassMaterial {
    if (press == null || !press.progress.isFinite() || press.progress <= 0f) return this
    val position = if (press.position.isFinite) Offset(
        press.position.x.coerceIn(0f, size.width),
        press.position.y.coerceIn(0f, size.height),
    ) else size.center
    return copy(pressPosition = position, pressProgress = press.progress.coerceAtMost(1f))
}

/** Empty or invalid bounds suppress all distances. Invalid density falls back to one pixel per dp. */
internal fun GlassMaterial.resolve(size: Size, density: Float): ResolvedGlassMaterial {
    val limit = if (size.width.isFinite() && size.height.isFinite()) {
        minOf(size.width, size.height).coerceAtLeast(0f) / 2f
    } else {
        0f
    }
    val scale = if (density.isFinite() && density > 0f) density else 1f
    fun Dp.pixels(): Float = if (value > 0f) (value * scale).coerceAtMost(limit) else 0f

    return ResolvedGlassMaterial(
        cornerRadius = cornerRadius.pixels(),
        edgeWidth = edgeWidth.pixels(),
        refraction = refraction.pixels(),
        blur = blur.pixels(),
        tint = tint.takeOrElse { Color.Transparent },
        highlight = if (highlight.isFinite()) highlight.coerceIn(0f, 1f) else 0f,
        lightDirection = lightDirection.normalizedLight(),
    )
}

private fun Offset.normalizedLight(): Offset {
    val light = if (isFinite && (x != 0f || y != 0f)) this else GlassMaterial.Clear.lightDirection
    // Double precision keeps the length of even the largest finite Float vector representable.
    val length = hypot(light.x.toDouble(), light.y.toDouble())
    return Offset((light.x / length).toFloat(), (light.y / length).toFloat())
}
