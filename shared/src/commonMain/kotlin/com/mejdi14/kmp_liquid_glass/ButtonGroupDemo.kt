package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButtonAction
import com.mejdi14.liquidglass.GlassButtonGroup
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences

private val sailings = listOf("17:30", "18:00", "18:30", "19:00", "19:30")
private val seaGlass = GlassMaterial.Hybrid.copy(tint = Color(0x8EE1FFF9))

@Composable
internal fun ButtonGroupDemo(pan: () -> Float) {
    var departure by rememberSaveable { mutableIntStateOf(2) }
    var guests by rememberSaveable { mutableIntStateOf(2) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }

    GalleryStage(pan) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            GlassButtonGroup(
                actions = listOf(
                    GlassButtonAction(
                        "add", "Add guest", enabled = guests < 6,
                        icon = { SailIcon(AddGuest) }, revealLabel = true,
                    ) { guests = (guests + 1).coerceAtMost(6) },
                    GlassButtonAction(
                        "remove", "Remove guest", enabled = guests > 1,
                        icon = { SailIcon(RemoveGuest) }, revealLabel = true,
                    ) { guests = (guests - 1).coerceAtLeast(1) },
                    GlassButtonAction(
                        "reset", "Reset", enabled = guests != 2 || departure != 2,
                        separatorBefore = true, icon = { SailIcon(ResetSailing) }, revealLabel = true,
                    ) {
                        departure = 2
                        guests = 2
                    },
                ),
                orientation = Orientation.Vertical,
                material = seaGlass,
                onBackendChanged = { backend = it },
            )
            GlassButtonGroup(
                actions = listOf(
                    GlassButtonAction("earlier", "Earlier", enabled = departure > 0) {
                        departure = (departure - 1).coerceAtLeast(0)
                    },
                    GlassButtonAction("later", "Later", enabled = departure < sailings.lastIndex) {
                        departure = (departure + 1).coerceAtMost(sailings.lastIndex)
                    },
                ),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val party = if (guests == 1) "1 guest" else "$guests guests"
        Text(
            "Sunset sail · ${sailings[departure]} · $party",
            Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
        )
        BackendBadge(LocalGlassPreferences.current, backend)
    }
}

private const val RemoveGuest = "M12 7 A3.5 3.5 0 1 1 5 7 A3.5 3.5 0 1 1 12 7 Z " +
    "M2 20 C2 12 15 12 15 20 M15 10 H22"
private const val AddGuest = "$RemoveGuest M18.5 6.5 V13.5"
private const val ResetSailing = "M4 4 V10 H10 M4 10 A8.5 8.5 0 1 1 5 17"

@Composable
private fun SailIcon(outline: String) {
    val path = remember(outline) { PathParser().parsePathString(outline).toPath() }
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, ink, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
