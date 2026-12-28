package com.mejdi14.liquidglass

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Test APK only. No window permissions or gallery dependency. */
internal class GlassProbeActivity : ComponentActivity()

internal class GlassSceneDeviceTest {
    @Test
    fun liveAndFallbackPathsShareOneHardwareWindow() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val intent = Intent(instrumentation.targetContext, GlassProbeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as GlassProbeActivity
        val backends = arrayOfNulls<GlassBackend>(4)
        val ready = CountDownLatch(1)
        val crop = Rect()
        val material = GlassMaterial(
            cornerRadius = 16.dp, edgeWidth = 16.dp, refraction = 8.dp,
            tint = Color.Transparent, highlight = 0f,
        )
        fun report(index: Int, backend: GlassBackend) {
            backends[index] = backend
            if (backends.all { it != null }) {
                // Let the recorded frame reach the window before issuing PixelCopy.
                val view = activity.window.decorView
                view.postOnAnimation { view.postOnAnimation { ready.countDown() } }
            }
        }
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    CompositionLocalProvider(
                        LocalDensity provides Density(1f),
                        LocalLayoutDirection provides LayoutDirection.Ltr,
                    ) {
                        Box(Modifier.size(192.dp, 128.dp).background(Color.Magenta).onGloballyPositioned {
                            val p = it.positionInWindow()
                            crop.set(0, 0, 192, 128)
                            crop.offsetTo(p.x.toInt(), p.y.toInt())
                        }) {
                            GlassBackdrop(Modifier.size(192.dp, 128.dp), source = {
                                Canvas(Modifier.size(192.dp, 128.dp)) {
                                    for (x in 0 until 192 step 16) {
                                        drawRect(
                                            if (x % 32 == 0) Color.Red else Color.Blue,
                                            Offset(x.toFloat(), 0f), Size(16f, 128f),
                                        )
                                    }
                                }
                            }) {
                                Box(Modifier.size(192.dp, 128.dp).background(Color.Magenta))
                                GlassSurface(
                                    Modifier.offset(8.dp, 8.dp).size(80.dp, 48.dp), material,
                                    onBackendChanged = { report(0, it) },
                                ) {
                                    Box(Modifier.offset(32.dp, 8.dp).size(1.dp, 32.dp).background(Color.Green))
                                }
                                GlassSurface(
                                    Modifier.offset(104.dp, 8.dp).size(80.dp, 48.dp), material,
                                    GlassPreferences(reducedTransparency = true), { report(1, it) },
                                ) {}
                                GlassSurface(
                                    Modifier.offset(8.dp, 72.dp).size(80.dp, 48.dp), material,
                                    GlassPreferences(forceFallback = true), { report(2, it) },
                                ) {}
                            }
                            GlassSurface(
                                Modifier.offset(104.dp, 72.dp).size(80.dp, 48.dp), material,
                                onBackendChanged = { report(3, it) },
                            ) {}
                        }
                    }
                }
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "No window draw")
            assertEquals(glassBackend(), backends[0])
            for (i in 1..3) assertEquals(GlassBackend.Compose, backends[i])
            if (Build.VERSION.SDK_INT >= 26) checkWindow(activity, crop)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @RequiresApi(26)
    private fun checkWindow(activity: ComponentActivity, crop: Rect) {
        val pixels = Bitmap.createBitmap(crop.width(), crop.height(), Bitmap.Config.ARGB_8888)
        val copied = CountDownLatch(1)
        var status = -1
        PixelCopy.request(activity.window, crop, pixels, {
            status = it
            copied.countDown()
        }, Handler(Looper.getMainLooper()))
        assertTrue(copied.await(5, TimeUnit.SECONDS))
        assertEquals(PixelCopy.SUCCESS, status)
        fun check(x: Int, y: Int, color: Color) = assertEquals(color.toArgb(), pixels.getPixel(x, y), "($x,$y)")
        check(17, 32, if (Build.VERSION.SDK_INT >= 33) Color.Red else Color.Blue)
        check(40, 32, Color.Green)
        check(41, 32, Color.Red)
        check(48, 32, Color.Blue)
        check(8, 8, Color.Magenta)
        check(144, 32, Color.White)
        check(48, 96, Color.Magenta)
        check(144, 96, Color.Magenta)
        pixels.recycle()
    }
}
