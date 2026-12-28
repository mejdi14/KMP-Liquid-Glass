import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.renderComposeScene
import com.mejdi14.liquidglass.GlassBackdrop
import com.mejdi14.liquidglass.GlassBackend
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSurface
import kotlin.test.Test
import kotlin.test.assertEquals

class PublishedTest {
    @Test
    fun renderGuideAndCheckBothPaths() {
        for (forced in listOf(false, true)) {
            var path: GlassBackend? = null
            renderComposeScene(240, 120) {
                GlassBackdrop(Modifier.fillMaxSize(), source = {
                    Box(Modifier.fillMaxSize().background(Color.Cyan))
                }) {
                    GlassSurface(
                        preferences = GlassPreferences(forceFallback = forced),
                        onBackendChanged = { path = it },
                    ) { Sunset() }
                }
            }.close()
            assertEquals(if (forced) GlassBackend.Compose else GlassBackend.SkSL, path)
        }
    }
}
