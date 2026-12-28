package com.mejdi14.liquidglass

import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize

/** One cache-owned input per lens. Effects belong on [input], never on the foreground. */
internal class BackdropReplay(
    private val source: BackdropSource?,
    private val input: GraphicsLayer,
    private val material: ResolvedGlassMaterial,
    private val effect: GlassEffect? = null,
    private val underlay: (DrawScope.(Boolean) -> Unit)? = null,
) {
    private val matrix = Matrix()
    private val padding = material.paddingPx

    fun draw(
        scope: DrawScope,
        lens: LayoutCoordinates,
        outline: Path,
        active: ResolvedGlassMaterial = material,
    ): GlassBackend = with(scope) {
        val inset = padding.toFloat()
        // A thumb can bend the scene and its own track in the same pass. Keep the
        // artwork in padded lens space, outside the transform of the recorded scene.
        val mapping = source?.mapping(lens, matrix, padding)
        if (mapping == null && underlay == null) return@with GlassBackend.Compose
        val extent = mapping?.inputSize ?: IntSize(lens.size.width + 2 * padding, lens.size.height + 2 * padding)
        input.record(drawContext.density, layoutDirection, extent) {
            if (source != null && mapping != null) {
                withTransform({
                    clipRect()
                    translate(inset, inset)
                    transform(matrix)
                }) { drawLayer(source.layer) }
            }
            underlay?.invoke(this, mapping != null)
        }
        val filter = effect?.bind(scope, active)
        if (input.renderEffect !== filter) input.renderEffect = filter
        if (filter != null) {
            // The shader supplies final antialiased coverage, tint and light exactly once.
            translate(-inset, -inset) { drawLayer(input) }
            effect.backend
        } else {
            clipPath(outline) {
                translate(-inset, -inset) { drawLayer(input) }
            }
            GlassBackend.Compose
        }
    }
}
