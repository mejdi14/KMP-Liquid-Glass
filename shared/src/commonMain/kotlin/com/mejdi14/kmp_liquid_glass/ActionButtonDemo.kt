package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassActionAttempt
import com.mejdi14.liquidglass.GlassActionButton
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassActionStatus
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences

private val saveLabels = GlassActionLabels("Save trip", "Saving", "Trip saved", "Retry save")
private val inviteLabels = GlassActionLabels("Send invite", "Sending", "Invite sent", "Retry invite")
private val indigo = GlassMaterial.Tinted.copy(tint = Color(0xB5111B62))

@Composable
internal fun ActionButtonDemo(pan: () -> Float) {
    val trip = remember { GlassActionState() }
    val invite = remember { GlassActionState() }
    var pending by remember { mutableStateOf<GlassActionAttempt?>(null) }
    var attempts by remember { mutableIntStateOf(0) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            GlassActionButton(trip, saveLabels, onAction = { it.succeed() })
            GlassActionButton(
                state = invite,
                labels = inviteLabels,
                // Stand in for a server. The controls below decide when and how it replies.
                onAction = {
                    attempts++
                    pending = it
                },
                material = indigo,
                contentColor = Color.White,
                onBackendChanged = { backend = it },
            )
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.align(Alignment.CenterVertically)) {
            BackendBadge(LocalGlassPreferences.current, backend)
        }
        val request = pending
        val message = when (invite.status) {
            GlassActionStatus.Idle -> if (attempts == 0) "Send an invite to try different outcomes." else "Invite canceled"
            GlassActionStatus.Pending -> "Attempt $attempts"
            GlassActionStatus.Failed -> "Delivery failed. Try sending again."
            GlassActionStatus.Succeeded -> "Delivered in $attempts " + if (attempts == 1) "attempt" else "attempts"
        }
        Text(
            message, Modifier.align(Alignment.CenterVertically).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        val target = Modifier.heightIn(min = 48.dp)
        if (request == null) {
            FilledTonalButton(
                onClick = {
                    trip.reset()
                    invite.reset()
                    attempts = 0
                },
                enabled = attempts > 0 || trip.status != GlassActionStatus.Idle,
                modifier = target,
            ) { Text("Reset") }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        request.succeed()
                        pending = null
                    },
                    modifier = target,
                ) { Text("Deliver") }
                FilledTonalButton(
                    onClick = {
                        request.fail()
                        pending = null
                    },
                    modifier = target,
                ) { Text("Fail") }
                TextButton(
                    onClick = {
                        invite.reset()
                        pending = null
                    },
                    modifier = target,
                ) { Text("Cancel") }
            }
        }
    }
}
