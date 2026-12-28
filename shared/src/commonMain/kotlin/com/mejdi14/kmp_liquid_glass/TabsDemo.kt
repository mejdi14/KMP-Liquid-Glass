package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import com.mejdi14.liquidglass.GlassTab
import com.mejdi14.liquidglass.GlassTabs
import com.mejdi14.liquidglass.LocalGlassPreferences

private val times = listOf(GlassTab("am", "Dawn"), GlassTab("mid", "Noon"), GlassTab("pm", "Dusk"))
private val readings = listOf(GlassTab("air", "Air"), GlassTab("water", "Water"))

@Composable
internal fun TabsDemo(pan: () -> Float) {
    var time by rememberSaveable { mutableStateOf("mid") }
    var reading by rememberSaveable { mutableStateOf("air") }
    var timeBackend by remember { mutableStateOf(GlassBackend.Compose) }
    var readingBackend by remember { mutableStateOf(GlassBackend.Compose) }
    val temperature = when (time) {
        "am" -> if (reading == "air") 18 else 20
        "mid" -> if (reading == "air") 26 else 22
        else -> if (reading == "air") 23 else 21
    }
    GalleryStage(pan) {
        GalleryPanel(
            width = 336.dp,
            padding = PaddingValues(horizontal = 12.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Coral Bay forecast", style = MaterialTheme.typography.titleMedium)
            Text(
                "$temperature °C", style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
            )
            GlassTabs(times, time, { time = it }, onBackendChanged = { timeBackend = it })
            GlassTabs(
                options = readings,
                selectedKey = reading,
                onSelectionChange = { reading = it },
                highlightColor = Color(0xFF92F0DA),
                onBackendChanged = { readingBackend = it },
            ) { tab ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val marker = if (tab.key == "air") Color(0xFFB45112) else Color(0xFF2157C8)
                    Spacer(Modifier.size(9.dp).background(marker, CircleShape))
                    Text(tab.label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
    val backend = if (timeBackend != GlassBackend.Compose) timeBackend else readingBackend
    val preferences = LocalGlassPreferences.current
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        if (backend != GlassBackend.Compose || preferences.forceFallback || preferences.reducedTransparency) {
            BackendBadge(preferences, backend)
        } else {
            Text("Choose a time and a reading", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
