package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup
import com.mejdi14.liquidglass.GlassDropdownMenu
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassMenuItem
import com.mejdi14.liquidglass.LocalGlassPreferences

private val ports = listOf("Coral Bay", "Gull Point", "Pier 4")
private val originalRoute = ports.take(2)
private val seaFoam = GlassMaterial.Frosted.copy(tint = Color(0xA8DCFFF5))

@Composable
internal fun DropdownMenuDemo(pan: () -> Float) {
    var route by rememberSaveable { mutableStateOf(originalRoute) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var moreBounds by remember { mutableStateOf<Rect?>(null) }
    val preferences = LocalGlassPreferences.current
    var lastBackend by remember(preferences) { mutableStateOf<GlassBackend?>(null) }

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 304.dp).padding(top = 52.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassDropdownMenu(
                expanded = adding,
                onDismissRequest = { adding = false },
                items = ports.map { port ->
                    GlassMenuItem(port, port, enabled = port !in route) { route = route + port }
                },
                onBackendChanged = { if (adding) lastBackend = it },
            ) {
                GlassButton(onClick = { adding = true }, enabled = route.size < ports.size) {
                    Text("Add stop", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    RouteIcon("M6 9 L12 15 L18 9")
                }
            }
            GlassDropdownMenu(
                expanded = editing,
                onDismissRequest = { editing = false },
                items = listOf(
                    GlassMenuItem(
                        "reverse", "Reverse route", enabled = route.size >= 2,
                        leading = { RouteIcon("M4 7 H20 L16 3 M20 17 H4 L8 21") },
                    ) { route = route.reversed() },
                    GlassMenuItem(
                        "reset", "Reset route", enabled = route != originalRoute,
                        leading = { RouteIcon("M4 4 V10 H10 M4 10 A8.5 8.5 0 1 1 5 17") },
                    ) { route = originalRoute },
                    GlassMenuItem(
                        "clear", "Clear route", enabled = route.isNotEmpty(),
                        separatorBefore = true, destructive = true,
                        leading = {
                            RouteIcon(
                                "M4 6 H20 M9 6 V3 H15 V6 M6 6 L7 21 H17 L18 6 M10 10 V17 M14 10 V17",
                                Color(0xFF8A142B),
                            )
                        },
                    ) { route = emptyList() },
                ),
                actionAnchor = { moreBounds },
                material = seaFoam,
                onBackendChanged = { if (editing) lastBackend = it },
            ) {
                GlassButtonGroup(
                    actions = listOf(
                        GlassButtonAction("remove", "Remove last", enabled = route.isNotEmpty()) {
                            route = route.dropLast(1)
                        },
                        GlassButtonAction(
                            "more", "More", separatorBefore = true,
                            onAnchorChanged = { moreBounds = it },
                        ) { editing = true },
                    ),
                    material = seaFoam,
                )
            }
        }
    }

    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            route.joinToString(" → ").ifEmpty { "Add a stop to begin" },
            Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
        )
        lastBackend?.let {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Last menu", style = MaterialTheme.typography.labelLarge)
                BackendBadge(preferences, it)
            }
        }
    }
}

@Composable
private fun RouteIcon(outline: String, ink: Color = MaterialTheme.colorScheme.onSurface) {
    val path = remember(outline) { PathParser().parsePathString(outline).toPath() }
    Canvas(Modifier.size(20.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, ink, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
