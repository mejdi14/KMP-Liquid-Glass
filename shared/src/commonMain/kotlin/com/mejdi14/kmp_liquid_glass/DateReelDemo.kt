package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassDate
import com.mejdi14.liquidglass.GlassDateReel
import com.mejdi14.liquidglass.GlassHourCycle
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassReelField
import com.mejdi14.liquidglass.GlassReelValue
import com.mejdi14.liquidglass.GlassTime
import com.mejdi14.liquidglass.LocalGlassPreferences

private val departureMaterial = GlassMaterial.Hybrid.copy(tint = Color(0x66ABF5E9))

@Composable
internal fun DateReelDemo(pan: () -> Float) {
    var date by remember { mutableStateOf(GlassReelValue(date = GlassDate(2028, 1, 31))) }
    var time by remember { mutableStateOf(GlassReelValue(time = GlassTime(10, 15))) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassDateReel(date, { date = it }, Modifier.width(300.dp))
            GlassDateReel(
                value = time,
                onValueChange = { time = it },
                modifier = Modifier.width(300.dp),
                min = GlassReelValue(time = GlassTime(8, 0)),
                max = GlassReelValue(time = GlassTime(19, 45)),
                minuteStep = 15,
                hourCycle = GlassHourCycle.H12,
                material = departureMaterial,
                onBackendChanged = { backend = it },
            )
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text("Coral Bay departure", style = MaterialTheme.typography.titleMedium)
            Text(
                departureLabel(checkNotNull(date.date), checkNotNull(time.time)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Box(Modifier.align(Alignment.CenterVertically)) {
            BackendBadge(LocalGlassPreferences.current, backend)
        }
    }
}

private fun departureLabel(date: GlassDate, time: GlassTime): String {
    val month = GlassReelField.Month.format(date.month)
    val hour = (time.hour % 12).takeUnless { it == 0 } ?: 12
    val minute = GlassReelField.Minute.format(time.minute)
    val period = GlassReelField.Period.format(time.hour / 12)
    return "$month ${date.day}, ${date.year} at $hour:$minute $period"
}
