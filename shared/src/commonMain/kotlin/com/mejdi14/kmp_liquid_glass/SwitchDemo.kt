package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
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
import com.mejdi14.liquidglass.GlassSwitch
import com.mejdi14.liquidglass.LocalGlassPreferences

@Composable
internal fun SwitchDemo(pan: () -> Float) {
    var trails by rememberSaveable { mutableStateOf(false) }
    var ferries by rememberSaveable { mutableStateOf(true) }
    var trailBackend by remember { mutableStateOf(GlassBackend.Compose) }
    var ferryBackend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        GalleryPanel(
            width = 368.dp,
            padding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Coral Bay map", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            GlassSwitch(trails, { trails = it }, onBackendChanged = { trailBackend = it }) {
                Text("Walking trails", Modifier.fillMaxWidth())
            }
            HorizontalDivider(color = Color(0xFFD8DFEB))
            GlassSwitch(
                checked = ferries,
                onCheckedChange = { ferries = it },
                thumbColor = Color(0xFFFFF1CF),
                checkedColor = Color(0xFF006D68),
                onBackendChanged = { ferryBackend = it },
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Ferry routes")
                    Text(
                        "Includes piers and departure times",
                        style = MaterialTheme.typography.bodyMedium, color = Color(0xFF43526A),
                    )
                }
            }
        }
    }

    // At rest both thumbs are solid. Report only an active lens or an explicit fallback.
    val backend = if (trailBackend != GlassBackend.Compose) trailBackend else ferryBackend
    val preferences = LocalGlassPreferences.current
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        if (backend != GlassBackend.Compose || preferences.forceFallback || preferences.reducedTransparency) {
            BackendBadge(preferences, backend)
        } else {
            Text("Tap or drag a switch", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
