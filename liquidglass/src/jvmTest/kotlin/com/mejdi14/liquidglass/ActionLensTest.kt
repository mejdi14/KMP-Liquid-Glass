package com.mejdi14.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActionLensTest {
    private var preferences by mutableStateOf(GlassPreferences())
    private var backend: GlassBackend? = null
    private var progress by mutableFloatStateOf(0f)

    @Test
    fun shaderAndFallbackFormTheSameBridgeBeforeTheTwoCapsTouch() {
        for (rtl in listOf(false, true)) {
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            preferences = GlassPreferences()
            ImageComposeScene(200, 48) {
                GlassBackdrop(Modifier.fillMaxSize(), source = {
                    Box(Modifier.fillMaxSize().background(Color.Black))
                }) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides direction,
                        LocalGlassPreferences provides preferences,
                    ) {
                        Box(Modifier.fillMaxSize().actionLens(
                            GlassMaterial.Clear.copy(tint = Color.White, highlight = 0f),
                            progress = { progress }, press = { null }, onBackendChanged = { backend = it },
                        ))
                    }
                }
            }.use { scene ->
                var ms = 0L
                fun silhouette(forced: Boolean): List<Boolean> {
                    preferences = GlassPreferences(forceFallback = forced)
                    ms += 16
                    return scene.render(ms * 1_000_000L).use { image ->
                        Bitmap.makeFromImage(image).use { pixels ->
                            List(200 * 48) {
                                val x = if (rtl) 199 - it % 200 else it % 200
                                Color(pixels.getColor(x, it / 200)).red > 0.5f
                            }
                        }
                    }
                }
                for (p in listOf(0f, 0.06f, 0.12f, 0.25f, 0.5f, 0.85f, 1f)) {
                    progress = p
                    val shader = silhouette(false)
                    assertEquals(GlassBackend.SkSL, backend)
                    val fallback = silhouette(true)
                    assertEquals(GlassBackend.Compose, backend)
                    val difference = shader.indices.count { shader[it] != fallback[it] }
                    assertTrue(difference < 65, "Different pixels at $p, $direction = $difference")
                    for (mask in listOf(shader, fallback)) {
                        fun inside(x: Int, y: Int) = mask[y * 200 + x]
                        assertFalse(inside(199, 0))
                        assertTrue(inside(176, 24))
                        assertTrue(inside(120, 24))
                        if (p == 0f) assertTrue((144..151).none { inside(it, 24) })
                        if (p >= 0.12f) assertTrue((120..176).all { inside(it, 24) })
                        // At 12% the body ends at 150.72 and the circle starts at 152.
                        // A hard union cannot fill x=151.5. A plain pill would fill y=4.
                        if (p == 0.12f) assertFalse(inside(151, 4))
                        if (p == 1f) assertTrue(inside(151, 4))
                    }
                }
            }
        }
    }

    @Test
    fun interruptingTheMergeSnapsToPolicyAndStopsRequestingFrames() {
        val state = GlassActionState()
        ImageComposeScene(200, 48) {
            CompositionLocalProvider(LocalGlassPreferences provides preferences) {
                GlassActionButton(
                    state, GlassActionLabels("Send", "Sending", "Sent", "Try again"), {},
                    Modifier.fillMaxSize().background(Color.Black),
                    onBackendChanged = { backend = it },
                )
            }
        }.use { scene ->
            fun gap(ms: Int) = scene.render(ms * 1_000_000L).use { image ->
                Bitmap.makeFromImage(image).use { Color(it.getColor(148, 8)) }
            }
            val idle = gap(0)
            val attempt = checkNotNull(state.begin())
            gap(16)
            gap(32)
            preferences = GlassPreferences(reducedMotion = true, reducedTransparency = true)
            val merged = gap(48)
            assertTrue(merged.luminance() > 0.95f)
            assertEquals(GlassBackend.Compose, backend)
            gap(64)
            assertFalse(scene.hasInvalidations())
            attempt.fail()
            assertEquals(idle, gap(80))
            checkNotNull(state.begin()).succeed()
            assertEquals(merged, gap(96))
            state.reset()
            assertEquals(idle, gap(112))
            assertFalse(scene.hasInvalidations())
        }
    }
}
