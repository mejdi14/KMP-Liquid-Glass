package com.mejdi14.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
 * Installs a [GlassOverlayHost] and a [GlassBackdrop] for one Compose window. Place it outside
 * scrolling containers. It fills the available space within [modifier]. The [source] matches
 * those bounds and draws behind [content]. Keep controls and labels in [content] so they stay
 * sharp. Overlays draw above both slots in registration order.
 *
 * Both slots inherit [material] and [preferences] as their local defaults. Nested hosts have
 * their own source and overlay stack. The source itself never samples an enclosing backdrop.
 *
 * With [GlassPreferences.reducedTransparency] or [GlassPreferences.forceFallback], the host draws
 * [source] directly and exposes no recorded pixels, even to a lens overriding its preferences.
 * Changing policy preserves both slots' remembered state. Use [GlassOverlayHost] around a plain
 * [GlassBackdrop] if individual lenses must opt back into sampling while their parent opts out.
 */
@Composable
public fun GlassHost(
    modifier: Modifier = Modifier,
    material: GlassMaterial = LocalGlassMaterial.current,
    preferences: GlassPreferences = LocalGlassPreferences.current,
    source: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalGlassMaterial provides material,
        LocalGlassPreferences provides preferences,
    ) {
        GlassOverlayHost(modifier) {
            GlassBackdrop(
                modifier = Modifier.fillMaxSize(),
                recordSource = !preferences.reducedTransparency && !preferences.forceFallback,
                source = source,
                content = content,
            )
        }
    }
}

/**
 * Draws [source] once behind [content] and scopes its pixels to [GlassSurface]s in that overlay.
 * Size the host with [modifier] or the overlay. The source matches the resulting bounds and
 * never consumes an enclosing backdrop. Nested hosts supply independent sources.
 *
 * Put overlays in the same Compose root. A separate window needs its own host and source.
 * Keep controls, labels and focus indicators in [content] to exclude them from sampling.
 * This host always records so individual lenses can override the inherited preferences.
 * Use [GlassHost] to skip recording for the entire scene when sampling is disabled.
 */
@Composable
public fun GlassBackdrop(
    modifier: Modifier = Modifier,
    source: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    GlassBackdrop(modifier, recordSource = true, source = source, content = content)
}

@Composable
private fun GlassBackdrop(
    modifier: Modifier,
    recordSource: Boolean,
    source: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    // Only the recording resources leave composition when policy changes.
    val backdrop = if (recordSource) {
        val layer = rememberGraphicsLayer()
        remember(layer) { BackdropSource(layer) }
    } else null
    Box(modifier) {
        CompositionLocalProvider(LocalBackdrop provides null) {
            val drawing = if (backdrop == null) {
                Modifier.drawWithContent { clipRect { this@drawWithContent.drawContent() } }
            } else {
                // Keep invalidations from the overlay out of the source recording pass.
                Modifier.onPlaced { backdrop.coordinates = it }.graphicsLayer().drawWithContent {
                    val layer = backdrop.layer
                    if (size.isEmpty() || layer.isReleased) {
                        drawContent()
                    } else {
                        layer.record { clipRect { this@drawWithContent.drawContent() } }
                        drawLayer(layer)
                    }
                }
            }
            Box(Modifier.matchParentSize().then(drawing)) { source() }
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
