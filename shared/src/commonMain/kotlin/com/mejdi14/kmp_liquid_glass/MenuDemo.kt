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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassMenu
import com.mejdi14.liquidglass.GlassMenuCheck
import com.mejdi14.liquidglass.GlassMenuGroup
import com.mejdi14.liquidglass.GlassMenuItem
import com.mejdi14.liquidglass.GlassMenuRadio
import com.mejdi14.liquidglass.GlassMenuShortcut
import com.mejdi14.liquidglass.GlassSubmenu
import com.mejdi14.liquidglass.LocalGlassPreferences

private val sailingFrost = GlassMaterial.Frosted.copy(tint = Color(0xACDEF5FF), refraction = 14.dp)

@Composable
internal fun MenuDemo(pan: () -> Float) {
    var guests by rememberSaveable { mutableIntStateOf(2) }
    var departure by rememberSaveable { mutableStateOf("Sunset") }
    var dinner by rememberSaveable { mutableStateOf(false) }
    var upperDeck by rememberSaveable { mutableStateOf(true) }
    var side by rememberSaveable { mutableStateOf("Port") }
    var sailingOpen by remember { mutableStateOf(false) }
    var guestsOpen by remember { mutableStateOf(false) }
    val preferences = LocalGlassPreferences.current
    var lastBackend by remember(preferences) { mutableStateOf<GlassBackend?>(null) }

    val shipSide = GlassSubmenu("side", "Ship side", listOf("Port", "Starboard").map { label ->
        GlassMenuRadio(label, label, side == label) { side = label }
    })
    val seating = GlassSubmenu("seating", "Seating", listOf(
        GlassMenuCheck("deck", "Upper deck", upperDeck) { upperDeck = it },
        shipSide,
    ))
    val departures = GlassSubmenu("departure", "Departure", listOf("Sunrise", "Sunset").map { label ->
        GlassMenuRadio(label, label, departure == label) { departure = label }
    })

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 344.dp).padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassMenu(
                expanded = sailingOpen,
                onDismissRequest = { sailingOpen = false },
                items = listOf(
                    GlassMenuGroup("trip", "On board", listOf(
                        GlassMenuCheck("dinner", "Include dinner", dinner) { dinner = it },
                        seating,
                        departures,
                    )),
                    GlassMenuItem(
                        "reset", "Reset sailing",
                        enabled = dinner || !upperDeck || side != "Port" || departure != "Sunset",
                        separatorBefore = true,
                        trailing = { GlassMenuShortcut("Alt+R") },
                    ) {
                        dinner = false
                        upperDeck = true
                        side = "Port"
                        departure = "Sunset"
                    },
                ),
                material = sailingFrost,
                onBackendChanged = { if (sailingOpen) lastBackend = it },
            ) {
                GlassButton(onClick = { sailingOpen = true }, material = sailingFrost) {
                    MenuLabel("Sailing")
                }
            }
            GlassMenu(
                expanded = guestsOpen,
                onDismissRequest = { guestsOpen = false },
                items = listOf(
                    GlassMenuItem("add", "Add guest", enabled = guests < 6) { guests++ },
                    GlassMenuItem("remove", "Remove guest", enabled = guests > 1) { guests-- },
                ),
                onBackendChanged = { if (guestsOpen) lastBackend = it },
            ) {
                GlassButton(onClick = { guestsOpen = true }) { MenuLabel("Guests") }
            }
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val deck = if (upperDeck) "Upper deck" else "Lower deck"
            val party = if (guests == 1) "1 guest" else "$guests guests"
            Text(
                "$departure · $deck · $side · $party" + if (dinner) " · Dinner" else "",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Alt+R is a shortcut hint only.", style = MaterialTheme.typography.bodyMedium)
        }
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
private fun MenuLabel(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.width(8.dp))
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(14.dp)) {
        val tip = Offset(center.x, size.height * 0.66f)
        val y = size.height * 0.34f
        drawLine(ink, Offset(size.width * 0.16f, y), tip, 2.dp.toPx(), StrokeCap.Round)
        drawLine(ink, Offset(size.width * 0.84f, y), tip, 2.dp.toPx(), StrokeCap.Round)
    }
}
