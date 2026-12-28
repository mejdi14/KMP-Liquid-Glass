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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassActionAttempt
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassActionStatus
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassSlideToConfirm
import com.mejdi14.liquidglass.LocalGlassPreferences

private val checkInLabels = GlassActionLabels("Slide to check in", "Checking in", "Checked in", "Check-in failed")
private val upgradeLabels = GlassActionLabels("Slide to upgrade", "Requesting upgrade", "Room upgraded", "Upgrade declined")

@Composable
internal fun SlideToConfirmDemo(pan: () -> Float) {
    val checkIn = remember { GlassActionState() }
    val upgrade = remember { GlassActionState() }
    var pending by remember { mutableStateOf<GlassActionAttempt?>(null) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }

    GalleryStage(pan) {
        GalleryPanel(
            width = 408.dp,
            padding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Coral Bay Hotel", Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            GlassSlideToConfirm(checkIn, checkInLabels, onConfirm = { it.succeed() })
            GlassSlideToConfirm(
                state = upgrade,
                labels = upgradeLabels,
                onConfirm = { pending = it },
                threshold = 0.75f,
                fillColor = Color(0xFF006D68),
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
        val target = Modifier.heightIn(min = 48.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Choose the hotel's reply while the request is in flight.
            if (request != null) {
                FilledTonalButton(
                    onClick = {
                        request.succeed()
                        pending = null
                    },
                    modifier = target,
                ) { Text("Approve") }
                FilledTonalButton(
                    onClick = {
                        request.fail()
                        pending = null
                    },
                    modifier = target,
                ) { Text("Decline") }
            } else if (upgrade.status == GlassActionStatus.Failed) {
                FilledTonalButton(upgrade::reset, target) { Text("Try again") }
            }
            TextButton(
                onClick = {
                    checkIn.reset()
                    upgrade.reset()
                    pending = null
                },
                modifier = target,
                enabled = checkIn.status != GlassActionStatus.Idle || upgrade.status != GlassActionStatus.Idle,
            ) { Text("Reset") }
        }
    }
}
