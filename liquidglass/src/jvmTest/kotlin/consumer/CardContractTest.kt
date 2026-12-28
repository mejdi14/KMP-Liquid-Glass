package consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CardContractTest {
    @Test
    fun cardWrapsItsColumnAndResolvesPaddingOnEachLayoutChange() {
        var padding by mutableStateOf(PaddingValues(16.dp))
        var direction by mutableStateOf(LayoutDirection.Ltr)
        ImageComposeScene(200, 160) {
            Box {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    GlassCard(Modifier.testTag("card"), contentPadding = padding) {
                        Box(Modifier.size(32.dp, 12.dp).testTag("first"))
                        Box(Modifier.size(20.dp, 16.dp).testTag("second"))
                    }
                }
            }
        }.use { scene ->
            fun bounds(ms: Long): Map<String, Rect> {
                scene.render(ms * 1_000_000L).close()
                return scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                    .mapNotNull { node ->
                        assertFalse(SemanticsActions.OnClick in node.config)
                        assertFalse(SemanticsActions.RequestFocus in node.config)
                        node.config.getOrNull(SemanticsProperties.TestTag)?.let { it to node.boundsInRoot }
                    }.toMap()
            }
            val initial = bounds(0)
            assertEquals(Rect(0f, 0f, 64f, 60f), initial["card"])
            assertEquals(Rect(16f, 16f, 48f, 28f), initial["first"])
            assertEquals(Rect(16f, 28f, 36f, 44f), initial["second"])

            padding = PaddingValues(start = 4.dp, top = 2.dp, end = 12.dp, bottom = 8.dp)
            val compact = bounds(16)
            assertEquals(Rect(0f, 0f, 48f, 38f), compact["card"])
            assertEquals(Rect(4f, 14f, 24f, 30f), compact["second"])

            direction = LayoutDirection.Rtl
            val mirrored = bounds(32)
            assertEquals(compact["card"], mirrored["card"])
            assertEquals(Rect(12f, 2f, 44f, 14f), mirrored["first"])
            assertEquals(Rect(24f, 14f, 44f, 30f), mirrored["second"])
        }
    }
}
