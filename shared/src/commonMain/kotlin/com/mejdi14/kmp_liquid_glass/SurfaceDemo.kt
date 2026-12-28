package com.mejdi14.kmp_liquid_glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPress
import com.mejdi14.liquidglass.GlassSurface
import com.mejdi14.liquidglass.LocalGlassMaterial
import com.mejdi14.liquidglass.LocalGlassPreferences

@Composable
internal fun SurfaceDemo(pan: () -> Float) {
    var missing by rememberSaveable { mutableStateOf(false) }
    var pressure by rememberSaveable { mutableStateOf(false) }
    var backend by remember { mutableStateOf(GlassBackend.Compose) }
    val preferences = LocalGlassPreferences.current
    GalleryStage(pan, registered = !missing) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val minimum = 108.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val columns = when {
                maxWidth >= minimum * 4 + 48.dp -> 4
                maxWidth >= minimum * 2 + 16.dp -> 2
                else -> 1
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                for (line in Sample.entries.chunked(columns)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (sample in line) {
                            CompositionLocalProvider(LocalGlassMaterial provides sample.material) {
                                val feedback = remember(sample, preferences.reducedMotion) { LensFeedback() }
                                val amount = animateFloatAsState(
                                    feedback.strength, spring(dampingRatio = 0.68f, stiffness = 510f),
                                    label = "Lens pressure",
                                )
                                GlassSurface(
                                    Modifier.weight(1f).then(
                                        if (preferences.reducedMotion) Modifier
                                        else feedback.modifier { amount.value },
                                    ),
                                    cornerRadius = when (sample) {
                                        Sample.Clear -> Dp.Infinity
                                        Sample.Frosted -> 32.dp
                                        Sample.Hybrid -> 48.dp
                                        Sample.Tinted -> 18.dp
                                    },
                                    press = {
                                        when {
                                            amount.value > 0.001f -> GlassPress(feedback.point, amount.value)
                                            pressure -> GlassPress()
                                            else -> null
                                        }
                                    },
                                    onBackendChanged = { if (sample == Sample.Clear) backend = it },
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth().heightIn(min = 156.dp).padding(8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            sample.name,
                                            Modifier.background(Color(0xEDFFFFFF), CircleShape)
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            color = Color(0xFF132343),
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.align(Alignment.CenterVertically)) { BackendBadge(preferences, backend, missing) }
        if (!preferences.reducedMotion) {
            Box(Modifier.widthIn(max = 190.dp)) {
                Setting("Show pressure", pressure) { pressure = it }
            }
        }
        Box(Modifier.widthIn(max = 210.dp)) {
            Setting("Remove backdrop", missing) { missing = it }
        }
    }
}

// Observe the preview without consuming scroll or changing the control's hit area.
private class LensFeedback {
    var point by mutableStateOf(Offset.Unspecified)
    var strength by mutableFloatStateOf(0f)

    fun modifier(amount: () -> Float): Modifier = Modifier.pointerInput(this) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull() ?: continue
                    val position = pointer.position
                    val inside = event.type != PointerEventType.Exit &&
                        position.x in 0f..size.width.toFloat() && position.y in 0f..size.height.toFloat()
                    if (inside) point = position
                    strength = when {
                        !inside -> 0f
                        pointer.pressed -> 1f
                        pointer.type == PointerType.Mouse -> 0.48f
                        else -> 0f
                    }
                }
            }
        } finally {
            strength = 0f
        }
    }.graphicsLayer {
        scaleX = 1f + 0.045f * amount()
        scaleY = 1f + 0.065f * amount()
    }
}
