package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassSlider
import com.mejdi14.liquidglass.LocalGlassPreferences

@Composable
internal fun SliderDemo(pan: () -> Float) {
    var brightness by rememberSaveable { mutableFloatStateOf(0.68f) }
    var points by rememberSaveable { mutableFloatStateOf(9.5f) }
    var brightnessBackend by remember { mutableStateOf(GlassBackend.Compose) }
    var sizeBackend by remember { mutableStateOf(GlassBackend.Compose) }

    GalleryStage(pan) {
        GalleryPanel(
            width = 408.dp,
            padding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassSlider(
                brightness, { brightness = it }, label = "Brightness",
                onBackendChanged = { brightnessBackend = it },
            )
            HorizontalDivider(color = Color(0xFFD8DFEB))
            GlassSlider(
                value = points,
                onValueChange = { points = it },
                valueRange = 8f..20f,
                steps = 23,
                label = "Text size",
                valueFormatter = { "${it.toInt()}.${(it * 10).toInt() % 10} pt" },
                leadingIcon = { SizeIcon(0.7f) },
                trailingIcon = { SizeIcon(1f) },
                activeColor = Color(0xFF006D68),
                onBackendChanged = { sizeBackend = it },
            )
        }
    }

    val backend = if (sizeBackend != GlassBackend.Compose) sizeBackend else brightnessBackend
    val preferences = LocalGlassPreferences.current
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        if (backend != GlassBackend.Compose || preferences.forceFallback || preferences.reducedTransparency) {
            BackendBadge(preferences, backend)
        } else {
            Text("Hold and drag a thumb to adjust", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SizeIcon(factor: Float) {
    Canvas(Modifier.size(24.dp)) {
        val ink = Color(0xFF344963)
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            scale(factor, pivot = Offset(12f, 12f)) {
                drawLine(ink, Offset(5f, 20f), Offset(12f, 4f), 2f, StrokeCap.Round)
                drawLine(ink, Offset(19f, 20f), Offset(12f, 4f), 2f, StrokeCap.Round)
                drawLine(ink, Offset(8f, 14f), Offset(16f, 14f), 2f)
            }
        }
    }
}
