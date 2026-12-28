package com.mejdi14.liquidglass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Maintain a light reading surface for dark ink even when the backend cannot blur the source.
internal val CardFrost = GlassMaterial.Frosted.copy(tint = Color(0x99FFFFFF))

/**
 * Places [content] in a padded column on a stationary [GlassSurface]. The card adds no
 * gestures or semantics. Attach actions to the outer [modifier] or to individual children.
 * [contentPadding] defaults to 16 dp on each side and resolves start and end in layout direction.
 *
 * [material] defaults to [GlassMaterial.Frosted] with a 60% white tint for dark text.
 * Pass [GlassMaterial.Clear] for a crisp center and refracting rim, or supply your own
 * tint for contrast. [cornerRadius] overrides the material radius for this card only.
 * Use zero for square corners and [Dp.Infinity] for a capsule.
 *
 * The nearest [GlassBackdrop] supplies live pixels as its source changes. The card starts
 * no animation and inherits [LocalGlassPreferences]. Without a source, the tint, lighting
 * and unclipped foreground remain. [onBackendChanged] reports the actual renderer on
 * first draw and changes during drawing.
 */
@Composable
public fun GlassCard(
    modifier: Modifier = Modifier,
    material: GlassMaterial = CardFrost,
    cornerRadius: Dp = material.cornerRadius,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        material = material,
        cornerRadius = cornerRadius,
        onBackendChanged = onBackendChanged,
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}
