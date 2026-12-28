package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassSelect
import com.mejdi14.liquidglass.GlassSelectOption
import com.mejdi14.liquidglass.LocalGlassPreferences

private val routes = listOf(
    GlassSelectOption("coral", "Coral Bay"),
    GlassSelectOption("gull", "Gull Point"),
    GlassSelectOption("cove", "Lighthouse Cove"),
)

private val departures = listOf(
    GlassSelectOption("0930", "09:30 · Pier 2", group = "Morning departures"),
    GlassSelectOption("1100", "11:00 · Pier 3", group = "Morning departures"),
    GlassSelectOption("1700", "17:00 · Sold out", enabled = false, group = "Evening departures"),
    GlassSelectOption("1830", "18:30 · Pier 4", group = "Evening departures"),
)

private val mintFrost = GlassMaterial.Frosted.copy(tint = Color(0xA6DCFFF5), refraction = 14.dp)

@Composable
internal fun SelectDemo(pan: () -> Float) {
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    var departure by rememberSaveable { mutableStateOf("0930") }
    val preferences = LocalGlassPreferences.current
    // The backend callback describes an open list. Discard its result when rendering settings change.
    var lastBackend by remember(preferences) { mutableStateOf<GlassBackend?>(null) }

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 360.dp).padding(top = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassSelect(
                routes, route, { route = it }, placeholder = "Choose a route",
                modifier = Modifier.width(300.dp),
                onBackendChanged = { lastBackend = it },
            )
            GlassSelect(
                options = departures,
                selectedKey = departure,
                onSelectionChange = { departure = it },
                placeholder = "Choose a departure",
                modifier = Modifier.width(300.dp),
                material = mintFrost,
                onBackendChanged = { lastBackend = it },
            )
        }
    }

    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            "Type a few letters to jump to a choice.", Modifier.align(Alignment.CenterVertically),
            style = MaterialTheme.typography.bodyMedium,
        )
        lastBackend?.let {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Last list", style = MaterialTheme.typography.labelLarge)
                BackendBadge(preferences, it)
            }
        }
    }
}
