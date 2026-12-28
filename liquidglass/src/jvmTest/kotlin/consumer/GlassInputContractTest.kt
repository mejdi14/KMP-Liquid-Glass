package consumer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlassInputContractTest {
    @Test
    fun onlyTheOwnerCanAcceptAClearOrReplaceTheSelection() {
        val state = TextFieldState("Port", TextRange(1, 3))
        var clearLabel by mutableStateOf<String?>(null)
        var requests = 0
        ImageComposeScene(320, 130) {
            GlassInput(state, "Port de départ", clearLabel = clearLabel, onClear = {
                if (++requests == 2) state.clearText()
            })
        }.use { scene ->
            fun check(ms: Long, canClear: Boolean) {
                scene.render(ms * 1_000_000L).close()
                val nodes = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)
                val editor = nodes.single { SemanticsProperties.EditableText in it.config }.config
                assertEquals(state.text.toString(), editor[SemanticsProperties.EditableText].text)
                assertEquals(state.selection, editor[SemanticsProperties.TextSelectionRange])
                val actions = nodes.filter {
                    it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Effacer")
                }
                assertEquals(if (canClear) 1 else 0, actions.size)
                if (canClear) assertTrue(actions.single().config[SemanticsActions.OnClick].action!!.invoke())
            }
            check(0, false)
            clearLabel = "Effacer"
            check(16, true)
            assertEquals(TextRange(1, 3), state.selection)
            check(32, true) // Declining the first request leaves selection and clear intact.
            assertTrue(state.text.isEmpty())
            check(48, false)
            state.setTextAndPlaceCursorAtEnd(" ")
            check(64, true)
            assertEquals(3, requests)
        }
    }
}
