package com.mejdi14.kmp_liquid_glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences

private val stops = listOf("Coral Bay", "Gull Point", "Sunset Beach")
private val ocean = GlassMaterial.Tinted.copy(tint = Color(0xB1081B6F))

@Composable
internal fun ButtonDemo(pan: () -> Float) {
    var stop by rememberSaveable { mutableIntStateOf(0) }
    var saved by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    val place = stops[stop]
    val bookmarked = place in saved
    val last = stop == stops.lastIndex
    val preferences = LocalGlassPreferences.current
    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlassButton(onClick = { if (stop > 0) stop-- }, enabled = stop > 0) {
                Text("Back", style = MaterialTheme.typography.labelLarge)
            }
            GlassButton(
                onClick = { saved = if (place in saved) saved - place else saved + place },
                contentPadding = PaddingValues(12.dp),
                contentDescription = if (bookmarked) "Remove $place from saved stops" else "Save $place",
            ) {
                Bookmark(bookmarked)
            }
            GlassButton(
                onClick = { stop = (stop + 1) % stops.size },
                // Reserve space for both labels so the hit area stays put on rapid clicks.
                modifier = Modifier.widthIn(min = 148.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
                material = ocean,
                onBackendChanged = { backend = it },
            ) {
                AdvanceLabel(last, preferences.reducedMotion)
                Spacer(Modifier.width(10.dp))
                Canvas(Modifier.size(18.dp)) {
                    val dx = size.width * if (layoutDirection == LayoutDirection.Rtl) -.4f else .4f
                    val tip = center + Offset(dx, 0f)
                    val stroke = 2.dp.toPx()
                    drawLine(Color.White, center - Offset(dx, 0f), tip, stroke, StrokeCap.Round)
                    drawLine(Color.White, tip, center + Offset(dx * .25f, dx * .75f), stroke, StrokeCap.Round)
                    drawLine(Color.White, tip, center + Offset(dx * .25f, -dx * .75f), stroke, StrokeCap.Round)
                }
            }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Stop ${stop + 1} of ${stops.size} · $place",
            Modifier.align(Alignment.CenterVertically),
            style = MaterialTheme.typography.titleMedium,
        )
        BackendBadge(preferences, backend)
    }
}

@Composable
private fun AdvanceLabel(last: Boolean, still: Boolean) {
    // Replace the text immediately. Only its drawing moves, with no outgoing semantics.
    val motion = if (still) Modifier else {
        val progress = animateFloatAsState(if (last) 1f else 0f, tween(180), label = "Next stop")
        Modifier.graphicsLayer {
            val t = progress.value
            translationY = -16.dp.toPx() * t * (1f - t)
        }
    }
    Text(
        if (last) "Start over" else "Next stop",
        motion, color = Color.White, fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun Bookmark(saved: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val unit = size.width / 24f
        val mark = Path().apply {
            moveTo(5 * unit, 3 * unit)
            lineTo(19 * unit, 3 * unit)
            lineTo(19 * unit, 21 * unit)
            lineTo(12 * unit, 16 * unit)
            lineTo(5 * unit, 21 * unit)
            close()
        }
        if (saved) drawPath(mark, ink)
        drawPath(mark, ink, style = Stroke(2 * unit, join = StrokeJoin.Round))
    }
}
