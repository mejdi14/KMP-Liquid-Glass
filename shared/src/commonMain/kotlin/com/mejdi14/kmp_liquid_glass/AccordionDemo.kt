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
import com.mejdi14.liquidglass.GlassAccordion
import com.mejdi14.liquidglass.GlassAccordionItem
import com.mejdi14.liquidglass.GlassAccordionStyle
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassCheckbox
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences

private val trails = listOf(
    GlassAccordionItem("pools", "Tide pools"),
    GlassAccordionItem("light", "Lighthouse trail"),
    GlassAccordionItem("dunes", "Dune path (closed)", enabled = false),
)

private val tripNotes = listOf(
    GlassAccordionItem("meet", "Meeting point"),
    GlassAccordionItem("pack", "Packing list"),
    GlassAccordionItem("ferry", "Last ferry"),
)

private val mintGlass = GlassMaterial.Hybrid.copy(tint = Color(0x90DBFFF8))

@Composable
internal fun AccordionDemo(pan: () -> Float) {
    var trail by remember { mutableStateOf(setOf("pools")) }
    var notes by remember { mutableStateOf(setOf("meet")) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 280.dp).padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            GlassAccordion(trails, trail, { trail = it }, Modifier.width(320.dp)) { item ->
                Text(
                    when (item.key) {
                        "pools" -> "Follow the blue markers from the pier to the rock pools."
                        "light" -> "Climb the steps behind the boathouse for a view of Coral Bay."
                        else -> "The boardwalk is under repair."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            GlassAccordion(
                items = tripNotes,
                expandedKeys = notes,
                onExpandedKeysChange = { notes = it },
                modifier = Modifier.width(320.dp),
                allowMultiple = true,
                collapsible = false,
                style = GlassAccordionStyle.Tiles,
                material = mintGlass,
                onBackendChanged = { backend = it },
            ) { item ->
                when (item.key) {
                    "meet" -> Text("Look for the coral flag at Pier 3.", style = MaterialTheme.typography.bodyMedium)
                    "pack" -> PackingList()
                    "ferry" -> Text("The last boat leaves at 18:30.", style = MaterialTheme.typography.bodyMedium)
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
            "View one trail at a time and keep several trip notes open.",
            Modifier.align(Alignment.CenterVertically),
            style = MaterialTheme.typography.bodyMedium,
        )
        BackendBadge(LocalGlassPreferences.current, backend)
    }
}

@Composable
private fun PackingList() {
    var water by rememberSaveable { mutableStateOf(false) }
    var binoculars by rememberSaveable { mutableStateOf(false) }
    GlassCheckbox(water, { water = it }, label = "Water bottle")
    GlassCheckbox(binoculars, { binoculars = it }, label = "Binoculars")
}
