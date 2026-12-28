package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassCard
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val corners = listOf(8, 24, 40)
private val hourPadding = 16.dp

@Composable
internal fun CardDemo(pan: () -> Float) {
    var material by rememberSaveable { mutableIntStateOf(Sample.Clear.ordinal) }
    var radius by rememberSaveable { mutableIntStateOf(1) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    GalleryStage(pan) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.align(Alignment.CenterVertically)) {
                GlassCard {
                    Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                        Text("Sunset", style = MaterialTheme.typography.labelLarge)
                        Text("19:42", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
            TideChart(Sample.entries[material], corners[radius]) { backend = it }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Material", fontWeight = FontWeight.SemiBold)
            Choices(Sample.entries.map { it.name }, material) { material = it }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Corners", fontWeight = FontWeight.SemiBold)
            Choices(corners.map { "$it dp" }, radius) { radius = it }
        }
        Box(Modifier.align(Alignment.CenterVertically)) {
            BackendBadge(LocalGlassPreferences.current, backend)
        }
    }
}

@Composable
private fun TideChart(sample: Sample, radius: Int, onBackendChanged: (GlassBackend) -> Unit) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val still = LocalGlassPreferences.current.reducedMotion
    var destination by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(still) {
        if (still) destination?.let { list.scrollToItem(it) }
    }
    val advance: () -> Unit = {
        scope.launch {
            // Count rapid clicks from the pending hour, even between animation frames.
            val current = destination ?: list.firstVisibleItemIndex
            val next = if (list.canScrollForward) (current + 1) % Hours else 0
            destination = next
            try {
                if (still || next == 0) list.scrollToItem(next) else list.animateScrollToItem(next)
            } finally {
                if (destination == next) destination = null
            }
        }
    }
    val density = LocalDensity.current
    val scale = density.fontScale.coerceAtLeast(1f)
    val lineHeight = MaterialTheme.typography.labelLarge.lineHeight
    val rowHeight = with(density) { lineHeight.toDp() + hourPadding * 2 }
    // The local source scrolls independently of the outer waves. Leave the hours exposed.
    GlassBackdrop(
        modifier = Modifier.width(420.dp).clip(RoundedCornerShape(20.dp)),
        source = {
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                items(Hours) { hour -> TideRow(hour) }
            }
        },
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = rowHeight * 5)
                .padding(start = 52.dp * scale, end = 16.dp, top = 24.dp, bottom = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlassCard(
                modifier = Modifier.width(216.dp),
                material = sample.material,
                cornerRadius = radius.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
                onBackendChanged = onBackendChanged,
            ) {
                Text(
                    "Tide chart", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = advance,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("Next hour", textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private const val Hours = 24

// Relative heights in a sample twelve-hour tide cycle.
private val levels = listOf(.28f, .34f, .46f, .63f, .80f, .94f, 1f, .96f, .84f, .66f, .48f, .32f)

@Composable
private fun TideRow(hour: Int) {
    val even = hour % 2 == 0
    val level = levels[hour % levels.size]
    Box(
        Modifier.fillMaxWidth()
            .background(if (even) Color(0xFFF0F9FF) else Color(0xFFDCEBFF)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Spacer(
                Modifier.fillMaxHeight().fillMaxWidth(level)
                    .background(if (even) Color(0xFF4CDCCC) else Color(0xFF4DA5FF)),
            )
        }
        Text(
            "${hour.toString().padStart(2, '0')}h",
            Modifier.padding(start = 12.dp, top = hourPadding, bottom = hourPadding)
                .semantics { stateDescription = "${(level * 100).roundToInt()}% of high tide" },
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
