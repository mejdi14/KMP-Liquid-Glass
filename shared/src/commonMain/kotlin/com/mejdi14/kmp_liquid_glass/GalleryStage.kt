package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassSurface
import com.mejdi14.liquidglass.LocalGlassPreferences

private val panel = GlassMaterial.Hybrid.copy(
    cornerRadius = 32.dp, edgeWidth = 22.dp, refraction = 19.dp,
    blur = 9.dp, tint = Color(0x85F7FCFF),
)

/** Keep the artwork moving through the control group without blurring labels or hit targets. */
@Composable
internal fun GalleryPanel(
    width: Dp,
    padding: PaddingValues,
    verticalArrangement: Arrangement.Vertical,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val material = if (LocalGlassPreferences.current.forceFallback) {
        panel.copy(tint = Color(0xD9FFFFFF))
    } else panel
    GlassSurface(Modifier.width(width), material) {
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement, horizontalAlignment, content)
    }
}

/** Size to the example, with a centered, padded overlay and a single explicit source. */
@Composable
internal fun GalleryStage(
    pan: () -> Float,
    modifier: Modifier = Modifier,
    registered: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val frame = modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
    val overlay: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 320.dp).padding(20.dp),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
    if (registered) {
        GlassBackdrop(frame, source = { GalleryScenery(pan) }, content = overlay)
    } else {
        Box(frame) {
            Box(Modifier.matchParentSize()) { GalleryScenery(pan) }
            overlay()
        }
    }
}
