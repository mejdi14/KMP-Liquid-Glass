package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassSearch
import com.mejdi14.liquidglass.GlassSearchItem
import com.mejdi14.liquidglass.GlassSearchResults
import com.mejdi14.liquidglass.GlassSearchSource
import com.mejdi14.liquidglass.GlassSearchStrings
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlinx.coroutines.delay

private val places = listOf(
    GlassSearchItem("coral", "Coral Bay", "East beach"),
    GlassSearchItem("gull", "Gull Point", "North trail"),
    GlassSearchItem("cove", "Lighthouse Cove", "South shore"),
)
private val trips = listOf(
    GlassSearchItem("coral", "Coral Bay", "Pier 3 · 09:30"),
    GlassSearchItem("dawn", "Dawn cruise", "Pier 2 · 06:00"),
    GlassSearchItem("sunset", "Sunset sail", "Pier 4 · 18:30"),
)
private val seaFrost = GlassMaterial.Frosted.copy(tint = Color(0x72D8FFF6), refraction = 14.dp)

private fun searchStrings(clear: String) = GlassSearchStrings(
    clear = clear, loading = "Searching…", empty = "No matches", error = "Temporarily offline",
)

private fun List<GlassSearchItem>.matching(query: String) =
    filter { it.label.contains(query.trim(), ignoreCase = true) }

// Keep provider identities stable. Trips arrives first, even though Places appears above it.
private fun exploreSources() = listOf(
    GlassSearchSource.Provider("places", "Places") { query ->
        delay(700)
        if (query.trim().equals("dawn", ignoreCase = true)) error("Simulated outage")
        places.matching(query)
    },
    GlassSearchSource.Provider("trips", "Trips") { query ->
        delay(120)
        trips.matching(query)
    },
)

@Composable
internal fun SearchDemo(pan: () -> Float) {
    val saved = remember { TextFieldState() }
    val explore = remember { TextFieldState() }
    val providers = remember { exploreSources() }
    var selection by remember { mutableStateOf<String?>(null) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }

    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 280.dp).padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val query = saved.text.toString()
            val favorites = GlassSearchSource.Supplied(
                "favorites", "Favorites", query, GlassSearchResults.Ready(places.matching(query)),
            )
            GlassSearch(
                state = saved,
                label = "Saved stops",
                sources = listOf(favorites),
                strings = searchStrings("Clear saved search"),
                onSelect = { _, item ->
                    selection = "Selected ${item.label} · Favorites"
                    saved.clearText()
                },
                modifier = Modifier.width(344.dp),
            )
            GlassSearch(
                state = explore,
                label = "Explore",
                sources = providers,
                strings = searchStrings("Clear Explore search"),
                onSelect = { source, item ->
                    selection = "Selected ${item.label} · ${providers.first { it.key == source }.label}"
                    explore.clearText()
                },
                modifier = Modifier.width(344.dp),
                material = seaFrost,
                onBackendChanged = { backend = it },
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                selection ?: "Choose a chip to narrow your search.",
                Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall,
            )
            BackendBadge(LocalGlassPreferences.current, backend)
        }
        Text(
            "In Explore, try “bay” for matching names or “dawn” for trips while Places is offline.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Use the arrow keys to browse, Enter to choose and Esc to clear.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
