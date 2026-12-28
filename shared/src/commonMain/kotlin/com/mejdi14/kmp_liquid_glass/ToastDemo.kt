package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassButton
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassToast
import com.mejdi14.liquidglass.GlassToastAction
import com.mejdi14.liquidglass.GlassToastState
import com.mejdi14.liquidglass.LocalGlassPreferences

private val lagoon = GlassMaterial.Hybrid.copy(tint = Color(0x99E0FFF6))
private val navy = GlassMaterial.Tinted.copy(tint = Color(0xB308217C))

@Composable
internal fun ToastDemo(pan: () -> Float) {
    val tide = remember { GlassToastState(capacity = 1) }
    val trip = remember { GlassToastState(capacity = 5) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    var lateReply by remember { mutableStateOf<String?>(null) }

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 280.dp).padding(top = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Leave room under each trigger so a new notice doesn't move the other controls.
            val lane = Modifier.width(344.dp).heightIn(min = 176.dp)
            Column(
                lane, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                GlassButton(onClick = { tide.show("Low tide at 13:15") }) {
                    Text("Tide report", style = MaterialTheme.typography.labelLarge)
                }
                GlassToast(tide, onBackendChanged = { backend = it })
            }
            Column(
                lane, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                TripAlerts(trip) { lateReply = it }
                GlassToast(trip, material = lagoon, onBackendChanged = { backend = it })
            }
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            lateReply ?: "Open the stack to see all alerts. Swipe a message to dismiss it.",
            Modifier.align(Alignment.CenterVertically),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (tide.size + trip.size > 0) BackendBadge(LocalGlassPreferences.current, backend)
    }
}

@Composable
private fun TripAlerts(trip: GlassToastState, onLateReply: (String?) -> Unit) {
    var request by remember { mutableStateOf<Long?>(null) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassButton(onClick = {
            trip.show("Bring your ticket")
            trip.show("Meet at the blue flag")
        }) {
            Text("Trip alerts", style = MaterialTheme.typography.labelLarge)
        }
        GlassButton(
            onClick = {
                // Simulate the ferry service replying. A dismissed request stays dismissed.
                val id = request
                if (id == null) {
                    onLateReply(null)
                    request = trip.show("Checking ferry…", pending = true)
                } else {
                    request = null
                    val updated = trip.update(
                        id, "On time at 18:30", durationMillis = 10_000,
                        action = GlassToastAction("Details") { trip.show("Board at Pier 4 by 18:15") },
                    )
                    if (!updated) onLateReply("Ferry on time at 18:30. Board at Pier 4 by 18:15.")
                }
            },
            modifier = Modifier.widthIn(min = 128.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
            material = navy,
        ) {
            Text(
                if (request == null) "Check ferry" else "See result",
                color = Color.White, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
