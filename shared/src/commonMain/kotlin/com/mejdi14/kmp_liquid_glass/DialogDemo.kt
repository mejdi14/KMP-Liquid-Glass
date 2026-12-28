package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassDialog
import com.mejdi14.liquidglass.GlassInput
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences

private enum class TripAction(val label: String) {
    Time("Time"), Rename("Rename"), Delete("Delete"),
}

private val Ice = GlassMaterial.Frosted.copy(tint = Color(0xACE2F8FF), refraction = 16.dp)
private val Indigo = GlassMaterial.Tinted.copy(tint = Color(0xBA0A2682))
private val Pearl = GlassMaterial.Clear.copy(tint = Color(0x94FFFFFF))

@Composable
internal fun DialogDemo(pan: () -> Float) {
    var active by remember { mutableStateOf<TripAction?>(null) }
    var departure by remember { mutableStateOf("18:30") }
    var nextDeparture by remember { mutableStateOf("19:00") }
    var name by remember { mutableStateOf("Sunset sail") }
    var draft by remember { mutableStateOf(TextFieldState(name)) }
    val triggers = remember { TripAction.entries.associateWith { FocusRequester() } }
    val editor = remember { FocusRequester() }
    var deletionSimulated by remember { mutableStateOf(false) }
    val preferences = LocalGlassPreferences.current
    var backend by remember(preferences) { mutableStateOf<GlassBackend?>(null) }

    fun save() {
        val value = draft.text.toString().trim()
        if (active == TripAction.Rename && value.isNotEmpty()) {
            name = value
            active = null
        }
    }

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 344.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            for (action in TripAction.entries) {
                GlassButton(
                    onClick = {
                        deletionSimulated = false
                        when (action) {
                            TripAction.Time -> nextDeparture = if (departure == "18:30") "19:00" else "18:30"
                            TripAction.Rename -> draft = TextFieldState(name)
                            TripAction.Delete -> Unit
                        }
                        active = action
                    },
                    modifier = Modifier.focusRequester(triggers.getValue(action)),
                    material = if (action == TripAction.Rename) Indigo else Pearl,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    val ink = when (action) {
                        TripAction.Time -> MaterialTheme.colorScheme.onSurface
                        TripAction.Rename -> Color.White
                        TripAction.Delete -> Color(0xFF8A142A)
                    }
                    Text(action.label, color = ink, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        GlassDialog(
            visible = active == TripAction.Time,
            onDismissRequest = { active = null },
            title = "Change departure?",
            cancelLabel = "Cancel",
            confirmLabel = "Switch",
            onConfirm = {
                departure = nextDeparture
                active = null
            },
            returnFocus = triggers[TripAction.Time],
            onBackendChanged = { backend = it },
        ) {
            Text("Switch to the $nextDeparture sailing from Pier 4.", style = MaterialTheme.typography.bodyMedium)
        }
        GlassDialog(
            visible = active == TripAction.Rename,
            onDismissRequest = { active = null },
            title = "Rename trip",
            cancelLabel = "Discard",
            confirmLabel = "Save",
            onConfirm = ::save,
            confirmEnabled = draft.text.isNotBlank(),
            initialFocus = editor,
            returnFocus = triggers[TripAction.Rename],
            material = if (preferences.forceFallback) Ice.copy(tint = Color(0xF5E2F8FF)) else Ice,
            onBackendChanged = { backend = it },
        ) {
            GlassInput(
                state = draft,
                label = "Trip name",
                modifier = Modifier.fillMaxWidth().focusRequester(editor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { save() },
            )
        }
        GlassDialog(
            visible = active == TripAction.Delete,
            onDismissRequest = { active = null },
            title = "Delete this trip?",
            cancelLabel = "Cancel",
            confirmLabel = "Delete trip",
            onConfirm = {
                deletionSimulated = true
                active = null
            },
            alert = true,
            destructive = true,
            returnFocus = triggers[TripAction.Delete],
            onBackendChanged = { backend = it },
        ) {
            Text("This demo keeps your itinerary even if you confirm.", style = MaterialTheme.typography.bodyMedium)
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(
                "$name · $departure", style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (deletionSimulated) Text("Deletion simulated", style = MaterialTheme.typography.bodyMedium)
        }
        backend?.let { BackendBadge(preferences, it) }
    }
}
