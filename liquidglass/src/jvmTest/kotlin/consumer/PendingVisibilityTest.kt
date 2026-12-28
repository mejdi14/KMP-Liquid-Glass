package consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassActionButton
import com.mejdi14.liquidglass.GlassActionLabels
import com.mejdi14.liquidglass.GlassActionState
import com.mejdi14.liquidglass.GlassSlideToConfirm
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingVisibilityTest {
    @Test
    fun actionPausesWhileClipped() = exercise(slide = false)

    @Test
    fun confirmationPausesWhileClipped() = exercise(slide = true)

    private fun exercise(slide: Boolean) {
        val state = GlassActionState()
        val attempt = checkNotNull(state.begin())
        val labels = GlassActionLabels("Send", "Sending", "Sent", "Retry")
        var y by mutableStateOf(0)
        ImageComposeScene(320, 200) {
            Box(Modifier.size(320.dp, 80.dp).clipToBounds()) {
                val position = Modifier.offset(y = y.dp)
                if (slide) GlassSlideToConfirm(state, labels, {}, position)
                else GlassActionButton(state, labels, {}, position)
            }
        }.use { scene ->
            var now = 0L
            fun advance() {
                repeat(12) {
                    scene.render(now).close()
                    now += 16_000_000L
                }
            }
            advance()
            assertTrue(scene.hasInvalidations())
            y = 100 // Still in the window, outside the scrolling parent.
            advance()
            assertFalse(scene.hasInvalidations())
            y = 0
            advance()
            assertTrue(scene.hasInvalidations())
            attempt.succeed()
            advance()
            assertFalse(scene.hasInvalidations())
        }
    }
}
