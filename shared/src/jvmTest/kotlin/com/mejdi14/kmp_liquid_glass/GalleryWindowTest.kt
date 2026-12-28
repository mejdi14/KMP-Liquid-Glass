package com.mejdi14.kmp_liquid_glass

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.tooling.ComposeToolingApi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import org.junit.Assume.assumeTrue
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue

/** Smoke-test the actual native canvas. Interaction tests use the deterministic offscreen clock. */
class GalleryWindowTest {
    @Test
    @OptIn(ExperimentalComposeUiApi::class, ComposeToolingApi::class)
    fun renderAllPagesInOneDesktopWindow() {
        assumeTrue(System.getenv("GLASS_WINDOW_TEST") == "1")
        val dir = File("build/reports/glass/window").apply { mkdirs() }
        val pages = listOf(
            "surface", "card", "button", "badge", "checkbox", "switch", "tabs", "tab-bar",
            "action-button", "slider", "slide-to-confirm", "button-group", "input", "popover",
            "select", "dropdown-menu", "menu", "search", "dialog", "accordion", "toast",
            "date-reel", "sweep", Diagnostics,
        )
        lateinit var window: ComposeWindow
        var route by mutableStateOf<Pair<String, CountDownLatch>?>(null)
        SwingUtilities.invokeAndWait {
            window = ComposeWindow()
            window.setBounds(80, 80, 960, 820)
            window.setContent {
                route?.let { (id, ready) ->
                    key(id) { GalleryApp(id) }
                    SideEffect { ready.countDown() }
                }
            }
            window.isVisible = true
        }
        try {
            for (id in pages) {
                val ready = CountDownLatch(1)
                SwingUtilities.invokeAndWait { route = id to ready }
                assertTrue(ready.await(5, TimeUnit.SECONDS), "Composition timed out for $id")
                lateinit var image: BufferedImage
                SwingUtilities.invokeAndWait {
                    window.renderImmediately()
                    image = checkNotNull(window.captureContentToImage())
                    println("$id on ${window.renderApi}, ${image.width} × ${image.height}")
                }
                val colors = mutableSetOf<Int>()
                for (y in 0 until image.height step 24) for (x in 0 until image.width step 24) {
                    colors += image.getRGB(x, y)
                }
                assertTrue(colors.size > 32, "Blank or incomplete frame for $id")
                ImageIO.write(image, "png", File(dir, "$id.png"))
            }
        } finally {
            SwingUtilities.invokeAndWait { window.dispose() }
        }
    }
}
