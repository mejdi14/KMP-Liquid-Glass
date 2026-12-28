package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.renderComposeScene
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FallbackRenderTest {
    @Test
    fun firstFrameKeepsForegroundAndAdjacentLensesIndependent() {
        renderComposeScene(160, 90) {
            Row {
                GlassSurface(Modifier.size(80.dp), preferences = GlassPreferences(forceFallback = true)) {
                    Box(Modifier.size(32.dp).background(Color.Red))
                }
                GlassSurface(
                    Modifier.size(80.dp),
                    GlassMaterial.Tinted,
                    GlassPreferences(reducedTransparency = true),
                ) {}
            }
        }.use { image ->
            Bitmap.makeFromImage(image).use { pixels ->
                fun alpha(x: Int, y: Int) = pixels.getColor(x, y) ushr 24
                assertEquals(0xFFFF0000.toInt(), pixels.getColor(24, 24))
                assertEquals(0x24, alpha(40, 40))
                assertTrue(alpha(40, 0) > alpha(40, 40))
                assertTrue(alpha(40, 81) in 1..64)
                assertEquals(0, alpha(40, 86))
                assertEquals(0, alpha(159, 0))
                assertEquals(255, alpha(120, 40))
            }
        }
    }
}
