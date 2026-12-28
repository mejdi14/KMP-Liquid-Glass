package com.mejdi14.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced

/**
 * Draws [source] once behind [content] and scopes its pixels to [GlassSurface]s in that overlay.
 * Size the host with [modifier] or the overlay. The source matches the resulting bounds and
 * never consumes an enclosing backdrop. Nested hosts supply independent sources.
 *
 * Put overlays in the same Compose root. A separate window needs its own host and source.
 * Keep controls, labels and focus indicators in [content] to exclude them from sampling.
 */
@Composable
public fun GlassBackdrop(
    modifier: Modifier = Modifier,
    source: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { BackdropSource(layer) }
    Box(modifier) {
        CompositionLocalProvider(LocalBackdrop provides null) {
            Box(
                // Keep invalidations from the overlay out of the source recording pass.
                Modifier.matchParentSize().onPlaced { backdrop.coordinates = it }.graphicsLayer().drawWithContent {
                    if (size.isEmpty() || layer.isReleased) {
                        drawContent()
                    } else {
                        layer.record { clipRect { this@drawWithContent.drawContent() } }
                        drawLayer(layer)
                    }
                },
            ) { source() }
        }
        // Keep even negative-z overlay children after the source.
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            Box { content() }
        }
    }
}

internal val LocalBackdrop = staticCompositionLocalOf<BackdropSource?> { null }

/** Owned by one host. Coordinates are queried in the draw phase, never observed by composition. */
internal class BackdropSource(val layer: GraphicsLayer) {
    var coordinates: LayoutCoordinates? = null

    /** Writes the source-to-lens transform into consumer-owned scratch storage. */
    fun mapping(lens: LayoutCoordinates, matrix: Matrix, padding: Int): BackdropMapping? {
        val source = coordinates ?: return null
        if (!source.isAttached || !lens.isAttached || layer.isReleased) return null
        if (layer.size != source.size) return null
        if (source.findRootCoordinates() !== lens.findRootCoordinates()) return null
        lens.transformFrom(source, matrix)
        // The inverse sampling bounds below require a 2D affine transform.
        // Inverting a scaled layer during dialog motion can round the homogeneous unit
        // to 0.99999994. Snap that residue in both the replay matrix and the bounds check.
        if (matrix[0, 3] != 0f || matrix[1, 3] != 0f || matrix[3, 3] !in 0.999999f..1.000001f) return null
        matrix[3, 3] = 1f
        return backdropMapping(
            origin = Offset(matrix[3, 0], matrix[3, 1]),
            xUnit = Offset(matrix[0, 0], matrix[0, 1]),
            yUnit = Offset(matrix[1, 0], matrix[1, 1]),
            lensSize = lens.size,
            sourceSize = source.size,
            padding = padding,
        )
    }
}
