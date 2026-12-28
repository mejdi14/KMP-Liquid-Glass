package consumer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.renderComposeScene
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mejdi14.liquidglass.BackdropReplay
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassMaterial
import com.mejdi14.liquidglass.LocalBackdrop
import com.mejdi14.liquidglass.resolve
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals

class BackdropInputTest {
    @Test
    fun fullInputIncludesNeighborPixelsOutsideFinalMask() {
        lateinit var lens: LayoutCoordinates
        renderComposeScene(160, 80) {
            GlassBackdrop(Modifier.fillMaxSize(), source = {
                Box(Modifier.fillMaxSize().background(Color.Blue))
                Box(Modifier.offset(20.dp, 20.dp).size(40.dp).background(Color.Green))
            }) {
                val source = checkNotNull(LocalBackdrop.current)
                Box(Modifier.fillMaxSize().background(Color.Magenta))
                Box(Modifier.offset(20.dp, 20.dp).size(40.dp).onPlaced { lens = it }.drawWithCache {
                    val input = obtainGraphicsLayer()
                    val material = GlassMaterial(refraction = 4.dp, blur = 6.dp).resolve(size, density)
                    val replay = BackdropReplay(source, input, material)
                    val mask = Path().apply { addOval(Rect(0f, 0f, 40f, 40f)) }
                    onDrawBehind {
                        replay.draw(this, lens, mask)
                        // Expose the unfiltered layer alongside the output, in this test only.
                        assertEquals(IntSize(60, 60), input.size)
                        translate(70f, -10f) { drawLayer(input) }
                    }
                })
            }
        }.use { image ->
            Bitmap.makeFromImage(image).use { pixels ->
                assertEquals(Color.Magenta.toArgb(), pixels.getColor(22, 22))
                assertEquals(Color.Green.toArgb(), pixels.getColor(40, 40))
                assertEquals(Color.Green.toArgb(), pixels.getColor(102, 22))
                for (x in listOf(90, 149)) for (y in listOf(10, 69)) {
                    assertEquals(Color.Blue.toArgb(), pixels.getColor(x, y))
                }
            }
        }
    }
}
