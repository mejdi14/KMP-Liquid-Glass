package com.mejdi14.kmp_liquid_glass

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

/** Decorative backdrop for gallery examples. The host owns motion and supplies progress in 0..1. */
@Composable
internal fun GalleryScenery(pan: () -> Float) {
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = size.height
        val sun = Offset(w * 0.74f, h * 0.23f)
        val radius = (size.minDimension * 0.115f).coerceAtLeast(1f)
        val sky = Brush.verticalGradient(
            0f to Color(0xFF2936AD),
            0.15f to Color(0xFF785AEF),
            0.26f to Color(0xFFEE83CD),
            0.36f to Color(0xFFFF926E),
            0.48f to Color(0xFFFFEAB7),
        )
        val dusk = Brush.radialGradient(
            listOf(Color(0xDD148EFF), Color(0x771A4ACC), Color(0x002146CD)),
            Offset(w * 0.12f, h * 0.04f), maxOf(w * 0.52f, h * 0.44f),
        )
        val glow = Brush.radialGradient(
            listOf(Color(0xFFFFFDEA), Color(0xEEFFBD5D), Color(0x00FF7D52)),
            sun, radius * 3.8f,
        )
        val gulls = Path().apply {
            fun gull(x: Float, y: Float, span: Float) {
                moveTo(x - span, y)
                val dip = y + span * 0.55f
                cubicTo(x - span * 0.5f, y, x - span * 0.2f, y + span * 0.2f, x, dip)
                cubicTo(x + span * 0.2f, y + span * 0.2f, x + span * 0.5f, y, x + span, y)
            }
            gull(w * 0.24f, h * 0.16f, radius * 0.32f)
            gull(w * 0.32f, h * 0.11f, radius * 0.21f)
            gull(w * 0.38f, h * 0.18f, radius * 0.16f)
        }

        // The extra width keeps the ends of the curves offscreen even at full travel.
        fun wave(left: Color, right: Color, vararg heights: Float): Pair<Path, Brush> {
            val path = Path().apply {
                var x = -0.06f * w
                val step = 1.5f * w / heights.lastIndex
                moveTo(x, heights.first() * h)
                for (i in 1..heights.lastIndex) {
                    cubicTo(
                        x + step * 0.45f, heights[i - 1] * h,
                        x + step * 0.55f, heights[i] * h,
                        x + step, heights[i] * h,
                    )
                    x += step
                }
                lineTo(x, h * 1.1f)
                lineTo(-0.06f * w, h * 1.1f)
                close()
            }
            return path to Brush.linearGradient(
                0f to left, 0.42f to right, 0.76f to left, 1f to right,
                start = Offset(0f, h * 0.25f), end = Offset(w * 1.46f, h * 0.92f),
            )
        }
        val waves = listOf(
            wave(Color(0xFF501AC1), Color(0xFFFF5F8F), 0.42f, 0.24f, 0.48f, 0.32f, 0.48f),
            wave(Color(0xFF141C9A), Color(0xFF9573FF), 0.29f, 0.55f, 0.34f, 0.59f, 0.29f, 0.53f),
            wave(Color(0xFF1161E1), Color(0xFF47E9FB), 0.63f, 0.39f, 0.65f, 0.41f, 0.66f),
            wave(Color(0xFF1628B6), Color(0xFF047BFF), 0.44f, 0.72f, 0.49f, 0.80f, 0.47f, 0.72f),
            wave(Color(0xFF098BC9), Color(0xFF3AF4DB), 0.88f, 0.60f, 0.93f, 0.59f, 0.89f),
            wave(Color(0xFF101074), Color(0xFF1F5EF3), 0.62f, 0.90f, 0.73f, 0.95f, 0.65f, 0.93f),
        )
        // Broad reflected sky on the crests, then a crisp filament for the lens to bend.
        val reflections = listOf(68f, 38f, 18f, 7f).map { Stroke((h * it / 320f).coerceAtLeast(1f)) }
        val foam = Brush.horizontalGradient(
            listOf(Color(0xEEFFFFFF), Color(0x5DDFFFFF), Color(0xFFFFFFFF), Color(0xAAF4EFFF)),
            endX = w * 1.4f,
        )
        val hairline = Stroke(1.dp.toPx())
        val edge = Stroke(2.dp.toPx())
        onDrawBehind {
            val travel = pan().coerceIn(0f, 1f) * w
            clipRect {
                drawRect(sky)
                drawRect(dusk)
                translate(left = -travel * 0.1f) {
                    drawCircle(glow, radius * 3.8f, sun)
                    drawCircle(Color(0xFFFFFCE1), radius, sun)
                    drawCircle(Color(0x99FFFFFF), radius * 1.23f, sun, style = hairline)
                    drawCircle(Color(0x55FFFFFF), radius * 1.9f, sun, style = hairline)
                    drawPath(gulls, Color(0xFF343875), style = edge)
                }
                waves.forEachIndexed { index, (path, brush) ->
                    translate(left = -travel * (0.13f + index * 0.05f)) {
                        drawPath(path, brush)
                        clipPath(path) {
                            reflections.forEach { drawPath(path, foam, alpha = 0.105f, style = it) }
                        }
                        drawPath(path, foam, style = edge)
                        translate(top = h * 0.05f) { drawPath(path, foam, alpha = 0.48f, style = hairline) }
                    }
                }
            }
        }
    })
}
