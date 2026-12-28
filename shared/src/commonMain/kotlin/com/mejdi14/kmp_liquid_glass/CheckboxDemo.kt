package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilledTonalButton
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
import com.mejdi14.liquidglass.GlassCheckbox
import com.mejdi14.liquidglass.GlassCheckboxShape
import com.mejdi14.liquidglass.LocalGlassPreferences

@Composable
internal fun CheckboxDemo(pan: () -> Float) {
    var forecast by rememberSaveable { mutableStateOf(false) }
    var tide by rememberSaveable { mutableStateOf(true) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        GalleryPanel(
            width = 384.dp,
            padding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Coral Bay reminders", Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            GlassCheckbox(forecast, { forecast = it }, label = "Morning forecast")
            GlassCheckbox(
                checked = tide,
                onCheckedChange = { tide = it },
                label = "Low tide at the rock pools",
                description = "Get a reminder 30 minutes before low tide so you have time to walk from the pier.",
                shape = GlassCheckboxShape.Circle,
                checkedColor = Color(0xFF006D68),
                onBackendChanged = { backend = it },
            )
            GlassCheckbox(
                checked = false,
                onCheckedChange = {},
                enabled = false,
                label = "Last ferry home",
                description = "No departures this week",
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
        FilledTonalButton(
            onClick = {
                forecast = false
                tide = true
            },
            enabled = forecast || !tide,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text("Restore defaults")
        }
    }
}
