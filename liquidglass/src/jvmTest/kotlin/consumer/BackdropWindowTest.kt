package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.tooling.ComposeToolingApi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassSurface
import org.junit.Assume.assumeTrue
import java.awt.Point
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BackdropWindowTest {
    @Test
    @OptIn(ExperimentalComposeUiApi::class, ComposeToolingApi::class)
    fun movingNativeWindowKeepsGridAligned() {
        assumeTrue("Requires an interactive desktop", System.getenv("GLASS_WINDOW_TEST") == "1")
        lateinit var window: ComposeWindow
        lateinit var originalLocation: Point
        var originalWidth = 0
        val backends = arrayOfNulls<GlassBackend>(2)
        val flat = GlassMaterial(edgeWidth = 24.dp, refraction = 0.dp, tint = Color.Transparent, highlight = 0f)
        fun render(name: String) = SwingUtilities.invokeAndWait {
            window.renderImmediately()
            val image = checkNotNull(window.captureContentToImage())
            if (name == "window") {
                originalWidth = image.width
                originalLocation = window.locationOnScreen
            }
            if (name == "moved") assertNotEquals(originalLocation, window.locationOnScreen)
            if (name == "resized") assertTrue(image.width > originalWidth)
            val dir = File("build/reports/glass").apply { mkdirs() }
            ImageIO.write(image, "png", File(dir, "$name.png"))
            println("$name at ${window.locationOnScreen} on ${window.renderApi}, ${image.width} × ${image.height}")
            backends.forEachIndexed { index, backend ->
                assertEquals(GlassBackend.SkSL, backend, "$name lens $index")
            }
            val scale = image.width.toFloat() / window.contentPane.width
            fun sample(x: Int, y: Int) = image.getRGB((x * scale).toInt(), (y * scale).toInt())
            assertEquals(Color.Magenta.toArgb(), sample(16, 76))
            assertNotEquals(sample(62, 16), sample(86, 16))
            // Both lenses start on the same stripe phase. Only the second bends at its rim.
            for (x in 44..131) assertEquals(sample(x, 16), sample(x, 76), "$name flat column $x")
            for (x in 184..231) assertEquals(sample(x, 16), sample(x, 76), "$name bent center column $x")
            assertEquals(Color.Blue.toArgb(), sample(46, 76))
            assertEquals(Color.Blue.toArgb(), sample(166, 16))
            // At depth 6 dp the profile displaces the sample about 13 dp left into cyan.
            assertEquals(Color.Cyan.toArgb(), sample(166, 76), "$name bent rim")
        }
        SwingUtilities.invokeAndWait {
            window = ComposeWindow()
            window.setBounds(80, 90, 280, 190)
            window.setContent {
                GlassBackdrop(Modifier.fillMaxSize(), source = {
                    Box(Modifier.fillMaxSize().background(Color.Cyan))
                    for (x in 0..6) {
                        Box(Modifier.offset((x * 40).dp).size(12.dp, 120.dp).background(Color.Blue))
                    }
                }) {
                    Box(Modifier.offset(y = 40.dp).size(280.dp, 80.dp).background(Color.Magenta))
                    GlassSurface(
                        Modifier.offset(40.dp, 44.dp).size(96.dp, 64.dp), flat,
                        onBackendChanged = { backends[0] = it },
                    ) {}
                    GlassSurface(
                        Modifier.offset(160.dp, 44.dp).size(96.dp, 64.dp), flat.copy(refraction = 16.dp),
                        onBackendChanged = { backends[1] = it },
                    ) {}
                }
            }
            window.isVisible = true
        }
        try {
            render("window")
            SwingUtilities.invokeAndWait { window.setLocation(192, 154) }
            render("moved")
            val resized = CountDownLatch(1)
            SwingUtilities.invokeAndWait {
                window.contentPane.addComponentListener(object : ComponentAdapter() {
                    override fun componentResized(e: ComponentEvent) {
                        if (window.contentPane.width >= 340) resized.countDown()
                    }
                })
                window.setSize(340, 210)
            }
            assertTrue(resized.await(5, TimeUnit.SECONDS))
            render("resized")
        } finally {
            SwingUtilities.invokeAndWait { window.dispose() }
        }
    }
}
