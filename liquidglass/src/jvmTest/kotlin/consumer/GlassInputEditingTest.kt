package consumer

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.CommitTextCommand
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.SetComposingTextCommand
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassInput
import java.awt.datatransfer.StringSelection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class GlassInputEditingTest {
    private val clipboard = object : Clipboard {
        override suspend fun getClipEntry() = ClipEntry(StringSelection("東京"))
        override suspend fun setClipEntry(clipEntry: ClipEntry?) = error("Unexpected clipboard write")
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.flatMap {
        it.getAllSemanticsNodes(mergingEnabled = true)
    }

    private fun ImageComposeScene.field(ms: Long): SemanticsNode {
        render(ms * 1_000_000L).close()
        return nodes().single { SemanticsProperties.EditableText in it.config }
    }

    private fun ImageComposeScene.focus() {
        assertTrue(field(0).config[SemanticsActions.RequestFocus].action!!.invoke())
        assertTrue(field(16).config[SemanticsProperties.Focused])
    }

    private fun ImageComposeScene.buttons() = nodes().filter {
        it.config.getOrNull(SemanticsProperties.Role) == Role.Button
    }

    @Test
    fun pasteReplacesReversedSelectionAndExternalValueWins() = runBlocking {
        val state = TextFieldState("a-old-z")
        ImageComposeScene(360, 180, coroutineContext = coroutineContext) {
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                GlassInput(state, "Destination")
            }
        }.use { scene ->
            scene.focus()
            val field = scene.field(32)
            assertTrue(scene.buttons().isEmpty())
            assertTrue(field.config[SemanticsActions.SetSelection].action!!.invoke(5, 2, true))
            val selected = scene.field(48)
            assertEquals(TextRange(5, 2), selected.config[SemanticsProperties.TextSelectionRange])
            assertTrue(selected.config[SemanticsActions.PasteText].action!!.invoke())
            // Desktop Compose reads the in-memory Transferable on Dispatchers.IO.
            withTimeout(5_000) { snapshotFlow { state.text.toString() }.first { it != "a-old-z" } }
            assertEquals("a-東京-z", state.text.toString())
            assertEquals(TextRange(4), state.selection)
            scene.field(64)
            state.edit {
                replace(0, length, "München")
                selection = TextRange(1, 3)
            }
            val replaced = scene.field(80)
            assertEquals(state.text.toString(), replaced.config[SemanticsProperties.EditableText].text)
            assertEquals(state.selection, replaced.config[SemanticsProperties.TextSelectionRange])
            assertTrue(replaced.config[SemanticsProperties.Focused])
        }
    }

    @Test
    fun composingTextSurvivesRecompositionAndSearchWorksFromImeAndEnter() {
        val state = TextFieldState()
        lateinit var ime: PlatformTextInputMethodRequest
        val interceptor = PlatformTextInputInterceptor { request, _ ->
            ime = request
            awaitCancellation()
        }
        val submissions = mutableListOf<String>()
        ImageComposeScene(360, 180) {
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                InterceptPlatformTextInput(interceptor) {
                    GlassInput(
                        state, "検索", clearLabel = "消去",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        onKeyboardAction = { submissions.add(state.text.toString()) },
                    )
                }
            }
        }.use { scene ->
            scene.focus()
            assertTrue(ime.imeOptions.singleLine)
            assertEquals(ImeAction.Search, ime.imeOptions.imeAction)
            ime.onEditCommand(listOf(SetComposingTextCommand("とうきょう", 1)))
            val composing = scene.field(32)
            assertEquals(TextRange(0, 5), state.composition)
            assertEquals(TextRange(5), state.selection)
            assertEquals(state.composition, composing.config[SemanticsProperties.TextCompositionRange])
            assertEquals(ImeAction.Search, composing.config[SemanticsProperties.ImeAction])
            ime.onEditCommand(listOf(CommitTextCommand("東京", 1)))
            scene.field(48)
            assertEquals(TextRange(2), state.selection)
            assertEquals(null, state.composition)
            ime.onImeAction!!.invoke(ImeAction.Search)
            assertEquals(listOf("東京"), submissions)
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            assertEquals(listOf("東京", "東京"), submissions)
            assertEquals("東京", state.text.toString())
        }
    }

    @Test
    fun tabAndSpaceReturnFromClearToTheEditor() {
        val state = TextFieldState("Oslo")
        ImageComposeScene(320, 160) {
            GlassInput(state, "Destination", clearLabel = "Clear destination")
        }.use { scene ->
            scene.focus()
            for (key in listOf(Key.Tab, Key.Spacebar)) {
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                if (key == Key.Tab) {
                    scene.field(32)
                    assertTrue(scene.buttons().single().config[SemanticsProperties.Focused])
                }
            }
            assertTrue(scene.field(48).config[SemanticsProperties.Focused])
            assertTrue(state.text.isEmpty())
            assertTrue(scene.buttons().isEmpty())
        }
    }

    @Test
    fun localizedClearRemovesTextAndSelectionWithoutLosingFocus() {
        for (type in listOf(PointerType.Mouse, PointerType.Touch)) {
            val state = TextFieldState("برلين", TextRange(1, 4))
            ImageComposeScene(360, 180, layoutDirection = LayoutDirection.Rtl) {
                CompositionLocalProvider(LocalClipboard provides clipboard) {
                    GlassInput(
                        state, "الوجهة",
                        clearLabel = "مسح الوجهة", error = "وجهة غير متاحة",
                    )
                }
            }.use { scene ->
                scene.focus()
                val field = scene.field(800)
                assertEquals(listOf("الوجهة"), field.config[SemanticsProperties.ContentDescription])
                assertEquals("وجهة غير متاحة", field.config[SemanticsProperties.Error])
                val spokenText = scene.nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                assertTrue(spokenText.none { it.text == "الوجهة" || it.text == "وجهة غير متاحة" })
                val clear = scene.buttons().single()
                assertEquals(listOf("مسح الوجهة"), clear.config[SemanticsProperties.ContentDescription])
                val bounds = clear.boundsInRoot
                assertTrue(bounds.width >= 48f && bounds.height >= 48f)
                assertTrue(bounds.center.x < field.boundsInRoot.center.x)
                scene.sendPointerEvent(PointerEventType.Press, bounds.center, type = type)
                scene.sendPointerEvent(PointerEventType.Release, bounds.center, type = type)
                assertTrue(scene.field(816).config[SemanticsProperties.Focused])
                assertTrue(state.text.isEmpty())
                assertEquals(TextRange.Zero, state.selection)
                assertTrue(scene.buttons().isEmpty())
                assertTrue(scene.field(1_600).config[SemanticsProperties.Focused])
            }
        }
    }

    @Test
    fun readOnlyCancelsPendingClearAndRetainsSelectionWhileDisabledBlocksIt() {
        val state = TextFieldState("Ottawa")
        var readOnly by mutableStateOf(false)
        var enabled by mutableStateOf(true)
        ImageComposeScene(360, 180) {
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                GlassInput(
                    state, "City",
                    clearLabel = "Clear city", readOnly = readOnly, enabled = enabled,
                )
            }
        }.use { scene ->
            scene.field(0)
            val center = scene.buttons().single().boundsInRoot.center
            scene.sendPointerEvent(PointerEventType.Press, center, type = PointerType.Touch)
            readOnly = true
            val locked = scene.field(16)
            scene.sendPointerEvent(PointerEventType.Release, center, type = PointerType.Touch)
            assertEquals("Ottawa", state.text.toString())
            assertTrue(scene.buttons().isEmpty())
            assertFalse(locked.config[SemanticsProperties.IsEditable])
            assertFalse(SemanticsActions.SetText in locked.config)
            assertFalse(SemanticsActions.PasteText in locked.config)
            assertTrue(locked.config[SemanticsActions.SetSelection].action!!.invoke(0, 3, true))
            assertEquals(TextRange(0, 3), state.selection)
            readOnly = false
            enabled = false
            val disabled = scene.field(32)
            assertTrue(scene.buttons().isEmpty())
            assertTrue(SemanticsProperties.Disabled in disabled.config)
            assertFalse(disabled.config[SemanticsProperties.IsEditable])
            assertFalse(SemanticsActions.SetText in disabled.config)
            assertFalse(disabled.config[SemanticsActions.SetSelection].action!!.invoke(1, 2, true))
            assertEquals("Ottawa", state.text.toString())
            assertEquals(TextRange(0, 3), state.selection)
        }
    }
}
