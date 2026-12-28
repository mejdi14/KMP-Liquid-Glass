package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabBar
import com.mejdi14.liquidglass.LocalGlassPreferences

private val destinations = listOf(
    GlassTab("home", "Home"), GlassTab("find", "Find"),
    GlassTab("saved", "Saved"), GlassTab("me", "Me"),
)
private val coast = listOf(
    GlassTab("map", "Map"), GlassTab("sun", "Sun"),
    GlassTab("tides", "Tides"), GlassTab("notes", "Notes", enabled = false),
)

@Composable
internal fun TabBarDemo(pan: () -> Float) {
    var page by rememberSaveable { mutableStateOf("home") }
    var guide by rememberSaveable { mutableStateOf("tides") }
    var pageBackend by remember { mutableStateOf(GlassBackend.Compose) }
    var guideBackend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            GlassTabBar(destinations, page, { page = it }, onBackendChanged = { pageBackend = it }) { tab, ink ->
                RouteIcon(tab.key, ink)
            }
            GlassTabBar(
                destinations = coast,
                selectedKey = guide,
                onNavigate = { guide = it },
                accentColor = Color(0xFF006457),
                onBackendChanged = { guideBackend = it },
            ) { tab, ink -> RouteIcon(tab.key, ink) }
        }
    }

    val backend = if (guideBackend != GlassBackend.Compose) guideBackend else pageBackend
    val preferences = LocalGlassPreferences.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.align(Alignment.CenterVertically)) {
            if (backend != GlassBackend.Compose || preferences.forceFallback || preferences.reducedTransparency) {
                BackendBadge(preferences, backend)
            } else {
                Text("Drag to preview a destination", style = MaterialTheme.typography.bodyMedium)
            }
        }
        FilledTonalButton(
            onClick = { guide = if (guide == "map") "tides" else "map" },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(if (guide == "map") "Open tides" else "Open map")
        }
    }
}

@Composable
private fun RouteIcon(key: String, ink: Color) {
    val path = remember(key) {
        val outline = when (key) {
            "home" -> "M3 11 L12 3 L21 11 M5 10 V21 H10 V15 H14 V21 H19 V10"
            "find" -> "M17 10 A7 7 0 1 1 3 10 A7 7 0 1 1 17 10 Z M15 15 L21 21"
            "saved" -> "M5 21 V5 Q5 3 7 3 H17 Q19 3 19 5 V21 L12 16 Z"
            "me" -> "M16 7 A4 4 0 1 1 8 7 A4 4 0 1 1 16 7 Z M4 21 C4 12 20 12 20 21 Z"
            "map" -> "M3 6 L9 3 L15 6 L21 3 V18 L15 21 L9 18 L3 21 Z M9 3 V18 M15 6 V21"
            "sun" -> "M17 12 A5 5 0 1 1 7 12 A5 5 0 1 1 17 12 Z M12 2 V4 M12 20 V22 M2 12 H4 M20 12 H22 " +
                "M5 5 L6 6 M18 18 L19 19 M5 19 L6 18 M18 6 L19 5"
            "tides" -> "M3 7 Q7 3 12 7 T21 7 M3 12 Q7 8 12 12 T21 12 M3 17 Q7 13 12 17 T21 17"
            "notes" -> "M5 3 H15 L19 7 V21 H5 Z M9 8 H12 M9 12 H15 M9 16 H15"
            else -> error("Unknown route $key")
        }
        PathParser().parsePathString(outline).toPath()
    }
    Canvas(Modifier.size(24.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, ink, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
