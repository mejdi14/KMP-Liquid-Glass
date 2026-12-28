package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassBadge
import com.mejdi14.liquidglass.GlassBadgeSeparator
import com.mejdi14.liquidglass.LocalGlassPreferences

@Composable
internal fun BadgeDemo(pan: () -> Float) {
    var ocean by rememberSaveable { mutableStateOf(false) }
    var speed by rememberSaveable { mutableIntStateOf(1) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        GalleryPanel(
            width = 352.dp,
            padding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Coral Bay", Modifier.align(Alignment.CenterVertically).padding(end = 12.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                )
                Box(Modifier.align(Alignment.CenterVertically)) {
                    ForecastBadge(ocean, speed) { backend = it }
                }
            }
            Text("Waves 1.2 m  ·  Wind 8 kt", style = MaterialTheme.typography.bodyMedium)
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Style", fontWeight = FontWeight.SemiBold)
            Choices(listOf("Sunset", "Ocean"), if (ocean) 1 else 0) { ocean = it == 1 }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Speed", fontWeight = FontWeight.SemiBold)
            Choices(listOf("Still", "Normal", "Fast"), speed) { speed = it }
        }
        Box(Modifier.align(Alignment.CenterVertically)) {
            BackendBadge(LocalGlassPreferences.current, backend)
        }
    }
}

@Composable
private fun ForecastBadge(ocean: Boolean, speed: Int, report: (GlassBackend) -> Unit) {
    val rate = when (speed) {
        0 -> 0f
        1 -> .4f
        else -> .8f
    }
    when {
        ocean -> GlassBadge(
            label = "Live",
            separator = GlassBadgeSeparator.Diamond,
            tint = Color(0xF5093061),
            loopsPerSecond = rate,
            style = MaterialTheme.typography.labelLarge,
            onBackendChanged = report,
        )
        speed == 1 -> GlassBadge("Live", onBackendChanged = report)
        else -> GlassBadge("Live", loopsPerSecond = rate, onBackendChanged = report)
    }
}
