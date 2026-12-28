package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface

@Composable
internal fun MaterialStage(
    sample: Sample,
    preferences: GlassPreferences,
    scale: Float,
    isolate: Boolean,
    onBackendChanged: (GlassBackend) -> Unit,
    pan: () -> Float,
) {
    GlassBackdrop(
        modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)),
        source = {
            CalibrationGrid(Modifier.fillMaxSize().background(Color(0xFFDCECFD)), pan)
        },
    ) {
        // Cover the middle rows after capture. Only a working replay can reveal them.
        val cover = if (isolate) Modifier.background(Color(0xFFBBC7DE)) else Modifier
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(138.dp).then(cover))
            DiagnosticLens(sample, preferences, scale, onBackendChanged)
        }
    }
}

@Composable
private fun DiagnosticLens(
    sample: Sample,
    preferences: GlassPreferences,
    scale: Float,
    onBackendChanged: (GlassBackend) -> Unit,
) {
    // Keep the frame and type at host density while changing the lens' dp-to-pixel scale.
    val host = LocalDensity.current
    Box(Modifier.padding(16.dp).widthIn(max = 244.dp).fillMaxWidth().height(120.dp)) {
        CompositionLocalProvider(LocalDensity provides Density(host.density * scale, host.fontScale)) {
            GlassSurface(Modifier.fillMaxSize(), sample.material, preferences, onBackendChanged) {
                CompositionLocalProvider(LocalDensity provides host) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            sample.name,
                            color = Color(0xFF0B1935),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp,
                        )
                    }
                }
            }
        }
    }
}

private val patches = listOf(0xFF163DC7, 0xFF00AFAE, 0xFFFFDA51, 0xFFFF684D, 0xFFAF80FD, 0xFFFFFFFF)
    .map { Color(it) }

@Composable
private fun CalibrationGrid(modifier: Modifier, pan: () -> Float) {
    val measurer = rememberTextMeasurer()
    Box(modifier.drawWithCache {
        val step = 40.dp.toPx()
        val columns = (size.width / step).toInt() + 5
        val style = TextStyle(Color(0xFF24446E), 11.sp, fontFamily = FontFamily.Monospace)
        val labels = List(columns) { measurer.measure(it.toString().padStart(2, '0'), style) }
        val origin = size.center
        val radius = size.height * 0.65f
        val pool = origin + Offset(-radius * 1.15f, radius * 0.55f)
        val sun = origin + Offset(radius * 1.12f, -radius * 0.46f)
        val water = Brush.radialGradient(listOf(Color(0xFF9FFFE6), Color(0xFF498BFA)), pool, radius)
        val coral = Brush.radialGradient(listOf(Color(0xFFFFDEA1), Color(0xFFFF826B)), sun, radius)
        val line = Color(0x46274572)
        val thin = 1.dp.toPx()
        onDrawBehind {
            translate(left = -pan() * step * 2.5f) {
                drawCircle(water, radius, pool)
                drawCircle(coral, radius, sun)
                drawCircle(Color(0x704AE3DB), radius * 0.55f, origin + Offset(radius, radius))
                drawCircle(Color(0x78FFFFFF), radius * 0.68f, pool, style = Stroke(thin * 2))
                drawCircle(Color(0x85FFFFFF), radius * 0.72f, sun, style = Stroke(thin * 2))
                for (i in 0 until columns) {
                    val x = i * step
                    drawLine(line, Offset(x, 0f), Offset(x, size.height), thin)
                    val labelX = x + step * 0.22f
                    drawText(labels[i], topLeft = Offset(labelX, step * 0.25f))
                    drawText(labels[i], topLeft = Offset(labelX, step * 2.15f))
                }
                for (j in 1..(size.height / step).toInt()) {
                    val y = j * step
                    drawLine(line, Offset(0f, y), Offset(columns * step, y), thin)
                }
                val patch = step * 0.48f
                patches.forEachIndexed { index, color ->
                    drawRect(color, Offset(origin.x + (index - 3) * patch, size.height - step), Size(patch, patch))
                }
            }
        }
    })
}
