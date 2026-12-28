package com.mejdi14.liquidglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private val PopoverFrost = GlassMaterial.Frosted.copy(tint = Color(0xB0FFFFFF))

/**
 * A controlled panel anchored to [trigger]. Supply one focusable trigger such as a [GlassButton]
 * whose click sets [expanded] to true. The outer [modifier] belongs to the trigger container.
 * Outside presses, Escape, Back and accessibility dismissal call [onDismissRequest]. Set
 * [expanded] to false to accept a request or close from an action in [content]. The trigger
 * keeps its layout space while hidden and regains focus when the panel folds away.
 *
 * Install [GlassOverlayHost] once around your screen for same-root glass. With no matching host,
 * a focusable popup uses an opaque backing. The default [material] is frosted for dark ink.
 * [onBackendChanged] reports the panel's renderer during drawing.
 *
 * Supply your own padding and preferred width in [content]. The panel opens below the trigger
 * with an 8 dp gap, flips above when needed and scrolls vertically within the safe viewport.
 * Give nested scrolling children a bounded height. Hoist form values to retain them across closes.
 */
@Composable
public fun GlassPopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    trigger: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    material: GlassMaterial = PopoverFrost,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable () -> Unit,
) {
    AnchoredOverlay(expanded, { onDismissRequest() }, trigger, modifier) { progress ->
        GlassSurface(
            material = material,
            onBackendChanged = onBackendChanged,
            press = {
                val amount = progress.value
                if (amount > 0f && amount < 1f) GlassPress(progress = 4f * amount * (1f - amount)) else null
            },
        ) {
            val radius = material.cornerRadius.takeIf { it.value > 0f } ?: 0.dp
            Box(
                Modifier.clip(RoundedCornerShape(radius))
                    .graphicsLayer { alpha = ((progress.value - 0.55f) / 0.45f).coerceIn(0f, 1f) }
                    .verticalScroll(rememberScrollState()),
            ) { content() }
        }
    }
}
