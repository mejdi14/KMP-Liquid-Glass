package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPopover
import com.mejdi14.liquidglass.LocalGlassPreferences

private enum class TripPanel(val label: String) {
    Route("Route"), Rename("Rename"), Boarding("Boarding"), Sunset("Sunset"),
}

private val deepBlue = GlassMaterial.Tinted.copy(tint = Color(0xB109217D))
private val seaMist = GlassMaterial.Hybrid.copy(tint = Color(0xA1E3FCFF))

@Composable
internal fun PopoverDemo(pan: () -> Float) {
    var active by remember { mutableStateOf<TripPanel?>(null) }
    var name by remember { mutableStateOf("Sunset sail") }
    var draft by remember { mutableStateOf(TextFieldState(name)) }
    var triggerBackend by remember { mutableStateOf(GlassBackend.Compose) }
    var panelBackend by remember { mutableStateOf(GlassBackend.Compose) }
    val dismiss = { active = null }

    @Composable
    fun Details(panel: TripPanel, title: String, note: String) {
        GlassPopover(
            expanded = active == panel,
            onDismissRequest = dismiss,
            trigger = {
                GlassButton(onClick = { active = panel }) {
                    Text(panel.label, style = MaterialTheme.typography.labelLarge)
                }
            },
            onBackendChanged = { panelBackend = it },
        ) {
            Column(Modifier.width(232.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    GalleryStage(pan) {
        Column(Modifier.fillMaxWidth().heightIn(min = 328.dp), verticalArrangement = Arrangement.SpaceBetween) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Details(TripPanel.Route, "Coral Bay", "A 45-minute loop around Gull Point.")
                GlassPopover(
                    expanded = active == TripPanel.Rename,
                    onDismissRequest = dismiss,
                    trigger = {
                        GlassButton(
                            onClick = {
                                draft = TextFieldState(name)
                                active = TripPanel.Rename
                            },
                            material = deepBlue,
                            onBackendChanged = { triggerBackend = it },
                        ) {
                            Text(
                                TripPanel.Rename.label, color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                    material = seaMist,
                    onBackendChanged = { panelBackend = it },
                ) {
                    RenameTrip(draft, dismiss) {
                        name = it
                        dismiss()
                    }
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Details(TripPanel.Boarding, "Pier 4", "Meet at the blue flag by 18:15.")
                Details(TripPanel.Sunset, "19:42", "Watch from the west end of the pier.")
            }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "$name · 18:30",
            Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        BackendBadge(LocalGlassPreferences.current, if (active == null) triggerBackend else panelBackend)
    }
}

@Composable
private fun RenameTrip(draft: TextFieldState, cancel: () -> Unit, save: (String) -> Unit) {
    fun submit() {
        val name = draft.text.toString().trim()
        if (name.isNotEmpty()) save(name)
    }

    Column(Modifier.width(264.dp).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassInput(
            draft, label = "Trip name", modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = cancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
            }
            Button(onClick = ::submit, enabled = draft.text.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Save")
            }
        }
    }
}
