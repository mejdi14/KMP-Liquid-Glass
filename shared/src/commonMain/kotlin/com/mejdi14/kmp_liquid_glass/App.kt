package com.mejdi14.kmp_liquid_glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassOverlayHost
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlinx.coroutines.launch

private val Ink = Color(0xFF152239)
private val Blue = Color(0xFF254DDE)
private val Paper = Color(0xFFF9FAFC)

internal enum class Sample(val material: GlassMaterial) {
    Clear(GlassMaterial.Clear),
    Frosted(GlassMaterial.Frosted),
    Hybrid(GlassMaterial.Hybrid),
    Tinted(GlassMaterial.Tinted),
}

@Composable
@Preview
fun App() = GalleryApp()

@Composable
internal fun GalleryApp(initial: String = examples.first().id) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue,
            secondaryContainer = Color(0xFFE5EBFF),
            onSecondaryContainer = Color(0xFF1E3891),
            onSurface = Ink,
            surface = Paper,
            surfaceContainerHighest = Color(0xFFE4EAF4),
            outline = Color(0xFF687891),
        ),
    ) {
        Surface(Modifier.fillMaxSize()) {
            GlassOverlayHost { MaterialGallery(initial) }
        }
    }
}

// Keep IDs stable across reorderings and browser context restoration.
private class Example(val id: String, val title: String, val show: @Composable (() -> Float) -> Unit)

private val examples = listOf(
    Example("surface", "Glass surface") { pan -> SurfaceDemo(pan) },
    Example("card", "Glass card") { pan -> CardDemo(pan) },
    Example("button", "Glass button") { pan -> ButtonDemo(pan) },
    Example("badge", "Glass badge") { pan -> BadgeDemo(pan) },
    Example("checkbox", "Glass checkbox") { pan -> CheckboxDemo(pan) },
    Example("switch", "Glass switch") { pan -> SwitchDemo(pan) },
    Example("tabs", "Glass tabs") { pan -> TabsDemo(pan) },
    Example("tab-bar", "Tab bar") { pan -> TabBarDemo(pan) },
    Example("action-button", "Action button") { pan -> ActionButtonDemo(pan) },
    Example("slider", "Glass slider") { pan -> SliderDemo(pan) },
    Example("slide-to-confirm", "Slide to confirm") { pan -> SlideToConfirmDemo(pan) },
    Example("button-group", "Button group") { pan -> ButtonGroupDemo(pan) },
    Example("input", "Input") { pan -> InputDemo(pan) },
    Example("popover", "Popover") { pan -> PopoverDemo(pan) },
    Example("select", "Select") { pan -> SelectDemo(pan) },
    Example("dropdown-menu", "Dropdown menu") { pan -> DropdownMenuDemo(pan) },
    Example("menu", "Menu") { pan -> MenuDemo(pan) },
    Example("search", "Search") { pan -> SearchDemo(pan) },
    Example("dialog", "Dialog") { pan -> DialogDemo(pan) },
    Example("accordion", "Accordion") { pan -> AccordionDemo(pan) },
    Example("toast", "Toast") { pan -> ToastDemo(pan) },
    Example("date-reel", "Date reel") { pan -> DateReelDemo(pan) },
    Example("sweep", "Glass sweep") { pan -> SweepDemo(pan) },
)
internal const val Diagnostics = "diagnostics"

@Composable
private fun MaterialGallery(initial: String) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    var expanded by remember { mutableStateOf(false) }
    val diagnostics = selected == Diagnostics
    val current = examples.firstOrNull { it.id == selected } ?: examples.first()
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    var sample by rememberSaveable { mutableIntStateOf(0) }
    var shifted by rememberSaveable(selected) { mutableStateOf(false) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    var forced by rememberSaveable { mutableStateOf(false) }
    var still by rememberSaveable { mutableStateOf(false) }
    var isolate by rememberSaveable { mutableStateOf(false) }
    var opaque by rememberSaveable { mutableStateOf(false) }
    val preferences = GlassPreferences(
        reducedMotion = still,
        reducedTransparency = opaque,
        forceFallback = forced,
    )
    val target = if (shifted) 1f else 0f
    val pan = key(selected) {
        if (preferences.reducedMotion) rememberUpdatedState(target) else {
            animateFloatAsState(target, tween(1200), label = "Backdrop position")
        }
    }

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Column(
        Modifier.safeDrawingPadding().fillMaxWidth().verticalScroll(scroll).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 960.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GalleryHeader(preferences, backend.takeIf { diagnostics }, expanded) { expanded = !expanded }
            if (expanded) {
                val titles = examples.map { it.title } + "Diagnostics"
                val index = if (diagnostics) examples.size else examples.indexOf(current)
                Choices(titles, index) {
                    selected = examples.getOrNull(it)?.id ?: Diagnostics
                    expanded = false
                    scope.launch { scroll.scrollTo(0) }
                }
            }
            if (diagnostics) {
                MaterialStage(Sample.entries[sample], preferences, scale, isolate, { backend = it }) {
                    pan.value
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (diagnostics) {
                    Choices(Sample.entries.map { it.name }, sample) { sample = it }
                } else {
                    Text(
                        current.title, Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    )
                }
                Button(onClick = { shifted = !shifted }, modifier = Modifier.heightIn(min = 48.dp)) {
                    val scene = if (diagnostics) "grid" else "waves"
                    Text(if (shifted) "Reset $scene" else "Pan $scene")
                }
            }
            if (!diagnostics) {
                CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                    key(current.id) { current.show { pan.value } }
                }
            }
            HorizontalDivider(color = Color(0xFFDBE0E9))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (diagnostics) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Lens density", fontWeight = FontWeight.SemiBold)
                        val factors = listOf(1f, 1.5f, 2f)
                        Choices(listOf("1×", "1.5×", "2×"), factors.indexOf(scale)) { scale = factors[it] }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Rendering", fontWeight = FontWeight.SemiBold)
                        Text("Applies to all examples", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Column(Modifier.widthIn(max = 310.dp)) {
                    if (diagnostics) Setting("Isolate replay", isolate) { isolate = it }
                    Setting("Force fallback", forced) { forced = it }
                    Setting("Reduce transparency", opaque) { opaque = it }
                    Setting("Reduce motion", still) { still = it }
                }
            }
        }
    }
}

@Composable
private fun GalleryHeader(
    preferences: GlassPreferences,
    renderer: GlassBackend?,
    expanded: Boolean,
    toggleExamples: () -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.align(Alignment.CenterVertically),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(Modifier.size(36.dp, 32.dp)) {
                val r = size.height * 0.39f
                drawCircle(Blue, r, Offset(r, size.height - r))
                drawCircle(Color(0x994CCDF9), r, Offset(size.width - r, r))
                drawCircle(Ink, r, Offset(size.width - r, r), style = Stroke(1.5.dp.toPx()))
            }
            Text("Liquid Glass", fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
        }
        if (renderer != null) {
            Box(Modifier.align(Alignment.CenterVertically)) { BackendBadge(preferences, renderer) }
        }
        FilledTonalButton(
            onClick = toggleExamples, modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(if (expanded) "Close examples" else "Examples")
        }
    }
}

@Composable
internal fun BackendBadge(preferences: GlassPreferences, renderer: GlassBackend, missing: Boolean = false) {
    val backend = when (renderer) {
        GlassBackend.Agsl -> "Android AGSL"
        GlassBackend.SkSL -> "Skia SkSL"
        GlassBackend.Compose -> when {
            missing || preferences.forceFallback || preferences.reducedTransparency -> "Compose fallback"
            else -> "Compose replay"
        }
    }
    Row(
        Modifier.background(Color(0xFFE4F4ED), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).background(Color(0xFF13805A), CircleShape))
        Text(
            if (preferences.forceFallback) "$backend · forced" else backend,
            color = Color(0xFF175A45),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
internal fun Choices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(
        Modifier.background(Color(0xFFEAEFF6), RoundedCornerShape(18.dp))
            .padding(3.dp).selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                Modifier.clip(RoundedCornerShape(15.dp))
                    .background(if (active) Ink else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { onSelect(index) }
                    // Browser radio buttons expose checked state separately from selection.
                    .semantics { toggleableState = ToggleableState(active) }
                    .sizeIn(minWidth = 52.dp, minHeight = 48.dp).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (active) Color.White else Ink, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun Setting(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(checked, role = Role.Switch, onValueChange = change)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onCheckedChange = null)
    }
}
