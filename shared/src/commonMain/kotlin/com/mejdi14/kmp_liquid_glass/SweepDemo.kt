package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mejdi14.liquidglass.GlassSweep
import com.mejdi14.liquidglass.GlassSweepColors
import com.mejdi14.liquidglass.GlassSweepOrigin
import com.mejdi14.liquidglass.GlassSweepState

private val sunrise = GlassSweepColors(
    deep = Color(0xFFA62967), vivid = Color(0xFFFF635E),
    light = Color(0xFFFFBD73), pale = Color(0xFFFFF6CA),
)

@Composable
internal fun SweepDemo(pan: () -> Float) {
    val state = remember { GlassSweepState() }
    // Keep only durable choices across a replacement of the browser canvas.
    var changes by rememberSaveable { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(GlassSweepOrigin.Left.ordinal) }
    val origin = GlassSweepOrigin.entries[selected]

    GalleryStage(pan) {
        GlassSweep(state, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
            BayScene(day = changes % 2 == 1)
        }
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Custom origin", style = MaterialTheme.typography.titleSmall)
            val origins = GlassSweepOrigin.entries
            Choices(origins.map { it.name }, selected) { selected = it }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Scene changes · $changes", style = MaterialTheme.typography.titleSmall)
                if (failed) {
                    Text(
                        "Couldn’t load the next scene.", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val target = Modifier.heightIn(min = 48.dp)
                val muted = Color(0xFF52617A)
                FilledTonalButton(
                    onClick = {
                        failed = false
                        state.begin { changes++ }?.succeed()
                    },
                    modifier = target, enabled = !state.isRunning,
                    colors = ButtonDefaults.filledTonalButtonColors(disabledContentColor = muted),
                ) { Text("Quick sweep") }
                Button(
                    onClick = {
                        failed = false
                        state.begin(origin, sunrise) { changes++ }?.succeed()
                    },
                    modifier = target, enabled = !state.isRunning,
                    colors = ButtonDefaults.buttonColors(disabledContentColor = muted),
                ) { Text("Custom sweep") }
                TextButton(
                    onClick = {
                        state.begin(origin, sunrise) { changes++ }?.let {
                            it.fail()
                            failed = true
                        }
                    },
                    modifier = target, enabled = !state.isRunning,
                    colors = ButtonDefaults.textButtonColors(disabledContentColor = muted),
                ) { Text("Simulate failure") }
            }
        }
    }
}

@Composable
private fun BayScene(day: Boolean) {
    // Keep the horizon above the type even when a large font makes the poster taller.
    Column(
        Modifier.fillMaxWidth().heightIn(min = 280.dp).bayLight(day)
            .padding(start = 24.dp, end = 24.dp, top = 184.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (day) "Coral Bay · 06:12" else "Coral Bay · 21:14",
            color = Color.White, style = MaterialTheme.typography.labelLarge,
        )
        Text(
            if (day) "Daybreak" else "Moonrise",
            color = Color.White, style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp,
        )
    }
}

private fun Modifier.bayLight(day: Boolean) = drawWithCache {
    val w = size.width
    val h = 146.dp.toPx()
    val sky = Brush.verticalGradient(
        if (day) listOf(Color(0xFFBB6190), Color(0xFFFF956B), Color(0xFFFFE192))
        else listOf(Color(0xFF121C54), Color(0xFF364C9B), Color(0xFF6DDED3)),
        endY = h,
    )
    val sea = Brush.verticalGradient(
        if (day) listOf(Color(0xFFE37763), Color(0xFF603359), Color(0xFF351D43))
        else listOf(Color(0xFF2699B3), Color(0xFF124571), Color(0xFF0C1C46)),
        startY = h, endY = h * 1.5f,
    )
    val light = if (day) Color(0xFFFFF8D3) else Color(0xFFDEFFFF)
    val center = if (day) Offset(w * .56f, h * .88f) else Offset(w * .72f, h * .48f)
    val radius = minOf(w * .13f, h * (if (day) .34f else .20f)).coerceAtLeast(1f)
    val glow = Brush.radialGradient(listOf(light.copy(alpha = .46f), light.copy(alpha = 0f)), center, radius * 3)
    val headlands = Path().apply {
        moveTo(0f, h * .38f)
        cubicTo(w * .18f, h * .43f, w * .17f, h * .86f, w * .32f, h * .83f)
        lineTo(w * .46f, h)
        lineTo(0f, h)
        close()
        moveTo(w, h * .63f)
        lineTo(w * .89f, h * .74f)
        lineTo(w * .81f, h * .93f)
        lineTo(w * .74f, h)
        lineTo(w, h)
        close()
    }
    onDrawBehind {
        drawRect(sky)
        if (!day) repeat(38) { i ->
            val point = Offset(w * (i * 37 % 97) / 97f, h * (i * i % 59) / 71f)
            drawCircle(light, (if (i % 7 == 0) 1.4.dp else .7.dp).toPx(), point, alpha = .78f)
        }
        drawCircle(glow, radius * 3, center)
        drawCircle(light, radius, center)
        drawPath(headlands, if (day) Color(0xFF8F455C) else Color(0xFF20306E))
        drawRect(sea, Offset(0f, h), Size(w, size.height - h))
        // Let the reflection fade before it reaches the caption on a narrow stage.
        val ripples = if (w < 480.dp.toPx()) 9 else 24
        repeat(ripples) { i ->
            val y = h + (2 + 4 * i).dp.toPx()
            val x = center.x + radius * ((i * 17 % 13) - 6) / 12f
            val extent = radius * (.15f + (i * 3 % 8) * .10f)
            drawLine(
                light, Offset(x - extent, y), Offset(x + extent, y),
                strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round, alpha = .8f * (1f - i.toFloat() / ripples),
            )
        }
    }
}
