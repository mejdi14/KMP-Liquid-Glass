package consumer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.CommitTextCommand
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.SetComposingTextCommand
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.GlassSearch
import com.mejdi14.liquidglass.GlassSearchItem
import com.mejdi14.liquidglass.GlassSearchResults
import com.mejdi14.liquidglass.GlassSearchSource
import com.mejdi14.liquidglass.GlassSearchStrings
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class SearchInputTest {
    private val state = TextFieldState()
    private val strings = GlassSearchStrings("Clear query", "Searching", "No matches", "Offline")
    private val selections = mutableListOf<Pair<String, String>>()
    private var sources by mutableStateOf(emptyList<GlassSearchSource>())
    private var enabled by mutableStateOf(true)
    private var mounted by mutableStateOf(true)
    private lateinit var ime: PlatformTextInputMethodRequest
    private var time = 0L

    private class Request(val query: String) {
        val reply = CompletableDeferred<List<GlassSearchItem>>()
        var ignoreCancellation = false
        var cancelled = false
        var returned = false

        suspend fun await(): List<GlassSearchItem> {
            val items = try {
                reply.await()
            } catch (e: CancellationException) {
                cancelled = true
                if (!ignoreCancellation) throw e
                // Simulate an external service delivering an answer after cancellation.
                withContext(NonCancellable) { reply.await() }
            }
            returned = true
            return items
        }
    }

    private class Service(key: String) {
        val calls = mutableListOf<Request>()
        val source = GlassSearchSource.Provider(key, key, debounceMillis = 0L) { query ->
            val request = Request(query)
            calls += request
            request.await()
        }
    }

    private fun withSearch(vararg initial: GlassSearchSource, test: ImageComposeScene.() -> Unit) {
        sources = initial.toList()
        val interceptor = PlatformTextInputInterceptor { request, _ ->
            ime = request
            awaitCancellation()
        }
        ImageComposeScene(440, 620) {
            CompositionLocalProvider(
                LocalGlassPreferences provides GlassPreferences(reducedMotion = true, forceFallback = true),
            ) {
                InterceptPlatformTextInput(interceptor) {
                    if (mounted) GlassSearch(
                        state, "Search", sources, strings,
                        onSelect = { key, item -> selections.add(key to item.key) },
                        enabled = enabled,
                    )
                }
            }
        }.use { scene ->
            scene.settle()
            scene.test()
        }
    }

    private fun ImageComposeScene.settle() {
        // Dispatch effects, apply their replies and measure the resulting semantics.
        repeat(4) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.editor() = nodes().single { SemanticsProperties.EditableText in it.config }.config

    private fun ImageComposeScene.named(label: String) = nodes().filter { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } ||
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { label in it }
    }

    private fun ImageComposeScene.action(label: String) = named(label).single { SemanticsActions.OnClick in it.config }

    private fun ImageComposeScene.focus() {
        assertTrue(editor()[SemanticsActions.RequestFocus].action!!.invoke())
        settle()
        assertTrue(editor()[SemanticsProperties.Focused])
    }

    private fun ImageComposeScene.query(text: String) {
        state.setTextAndPlaceCursorAtEnd(text)
        settle()
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        settle()
    }

    private fun ImageComposeScene.tap(label: String, type: PointerType) {
        val point = action(label).boundsInRoot.center
        sendPointerEvent(PointerEventType.Press, point, timeMillis = time, type = type)
        sendPointerEvent(PointerEventType.Release, point, timeMillis = time + 8, type = type)
        settle()
    }

    @Test
    fun lateAnswerCannotReplaceANewerSearchForTheSameTextAfterClear() {
        val cities = Service("Cities")
        withSearch(cities.source) {
            query("p")
            val first = cities.calls.single()
            first.ignoreCancellation = true
            query("pa")
            assertTrue(first.cancelled)
            assertTrue(action(strings.clear).config[SemanticsActions.OnClick].action!!.invoke())
            settle()
            assertTrue(cities.calls[1].cancelled)
            assertTrue(state.text.isEmpty())
            assertTrue(named(strings.loading).isEmpty())
            query("p")
            assertEquals(listOf("p", "pa", "p"), cities.calls.map { it.query })
            cities.calls.last().reply.complete(listOf(GlassSearchItem("new", "Porto")))
            settle()
            first.reply.complete(listOf(GlassSearchItem("old", "Prague")))
            settle()
            assertTrue(first.returned)
            assertTrue(named("Prague").isEmpty())
            assertTrue(editor()[SemanticsProperties.Focused])
            key(Key.Enter)
            assertEquals(listOf("Cities" to "new"), selections)
            assertEquals("p", state.text.toString())
        }
    }

    @Test
    fun replacementWithSameKeyRemovalDisableAndDisposalCancelPendingWork() {
        val original = Service("Cities")
        val replacement = Service("Cities")
        val stations = Service("Stations")
        withSearch(original.source, stations.source) {
            query("ber")
            val old = original.calls.single()
            old.ignoreCancellation = true
            val removed = stations.calls.single()
            sources = listOf(replacement.source)
            settle()
            assertTrue(old.cancelled)
            assertTrue(removed.cancelled)
            assertEquals("ber", replacement.calls.single().query)
            old.reply.complete(listOf(GlassSearchItem("old", "Bern")))
            settle()
            assertTrue(old.returned)
            assertTrue(named("Bern").isEmpty())
            assertTrue(named(strings.loading).isNotEmpty())
            enabled = false
            settle()
            assertTrue(replacement.calls.single().cancelled)
            assertTrue(SemanticsProperties.Disabled in editor())
            assertTrue(SemanticsActions.SetText !in editor())
            query("berl")
            assertEquals(1, replacement.calls.size)
            enabled = true
            settle()
            assertEquals(listOf("ber", "berl"), replacement.calls.map { it.query })
            mounted = false
            settle()
            assertTrue(replacement.calls.last().cancelled)
            assertTrue(selections.isEmpty())
        }
    }

    @Test
    fun reorderingAndLocalRefreshKeepSiblingRequestsAndReleaseRemovedFilters() {
        val cities = Service("Cities")
        val trips = Service("Trips")
        val local = GlassSearchSource.Supplied("pins", "Pins", "bay", GlassSearchResults.Loading)
        withSearch(cities.source, trips.source, local) {
            query("bay")
            sources = listOf(
                local.copy(results = GlassSearchResults.Ready(listOf(GlassSearchItem("1", "Bay walk")))),
                trips.source, cities.source.copy(label = "Towns"),
            )
            settle()
            assertTrue(named("Bay walk").isNotEmpty())
            assertTrue(!cities.calls.single().cancelled && !trips.calls.single().cancelled)
            query("")
            tap("Towns", PointerType.Mouse)
            query("b")
            assertEquals(1, trips.calls.size)
            sources = listOf(trips.source)
            settle()
            assertTrue(cities.calls.last().cancelled)
            assertEquals("b", trips.calls.last().query)
            sources = listOf(trips.source, cities.source)
            settle()
            assertEquals(2, trips.calls.size)
            assertEquals(3, cities.calls.size)
        }
    }

    @Test
    fun keyboardWrapScrollsADeepListWithoutMovingEditorFocus() {
        val matches = List(40) { GlassSearchItem(it.toString(), "Stop $it") }
        withSearch(GlassSearchSource.Supplied("route", "Stops", "s", GlassSearchResults.Ready(matches))) {
            focus()
            query("s")
            key(Key.DirectionUp)
            val last = action("Stop 39")
            assertTrue(last.config[SemanticsProperties.Selected])
            assertTrue(last.boundsInRoot.height >= 48f)
            key(Key.Enter)
            key(Key.DirectionDown)
            assertTrue(action("Stop 0").config[SemanticsProperties.Selected])
            assertEquals(listOf("route" to "39"), selections)
            assertTrue(editor()[SemanticsProperties.Focused])
        }
    }

    @Test
    fun lateGroupAndPartialFailurePreserveTheHighlightedSourceAndItem() {
        val cities = Service("Cities")
        val stations = Service("Stations")
        val hotels = Service("Hotels")
        val paris = GlassSearchItem("1", "Paris")
        withSearch(cities.source, stations.source, hotels.source) {
            focus()
            query("pa")
            stations.calls.single().reply.complete(listOf(GlassSearchItem("2", "Paros"), paris))
            hotels.calls.single().reply.completeExceptionally(IllegalStateException("server detail"))
            settle()
            assertTrue(named(strings.loading).isNotEmpty())
            assertTrue(named(strings.error).isNotEmpty())
            assertTrue(named("server detail").isEmpty())
            key(Key.DirectionDown)
            cities.calls.single().reply.complete(listOf(paris))
            settle()
            assertEquals(2, named("Paris").size)
            assertTrue(named(strings.loading).isEmpty())
            assertTrue(selections.isEmpty())
            key(Key.Enter)
            key(Key.DirectionDown)
            key(Key.Enter)
            key(Key.DirectionUp)
            key(Key.Enter)
            assertEquals(listOf("Stations" to "1", "Cities" to "1", "Stations" to "1"), selections)
            assertTrue(editor()[SemanticsProperties.Focused])
        }
    }

    @Test
    fun suppliedResultsOnlyExposeMatchesForTheCurrentQuery() {
        fun supplied(query: String, vararg items: GlassSearchItem) = GlassSearchSource.Supplied(
            "Cities", "Cities", query, GlassSearchResults.Ready(items.toList()),
        )
        withSearch(supplied("old", GlassSearchItem("1", "Oslo"))) {
            query("rome")
            assertTrue(named("Oslo").isEmpty())
            assertTrue(named(strings.loading).isNotEmpty())
            sources = listOf(supplied("rome"))
            settle()
            assertTrue(named(strings.empty).isNotEmpty())
            sources = listOf(supplied("rome", GlassSearchItem("2", "Rome")))
            settle()
            assertTrue(named(strings.empty).isEmpty())
            assertTrue(action("Rome").config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(listOf("Cities" to "2"), selections)
            query("romer")
            assertTrue(named("Rome").isEmpty())
            assertTrue(named(strings.loading).isNotEmpty())
        }
    }

    @Test
    fun chipFiltersProviderWorkAndBackspaceOnEmptyRestoresAllSources() {
        val cities = Service("Cities")
        val stations = Service("Stations")
        withSearch(cities.source, stations.source) {
            tap("Cities", PointerType.Mouse)
            focus()
            query("b")
            assertTrue(stations.calls.isEmpty())
            key(Key.Escape)
            assertTrue(cities.calls.single().cancelled)
            assertTrue(state.text.isEmpty())
            key(Key.Backspace)
            query("b")
            assertEquals(2, cities.calls.size)
            stations.calls.single().reply.complete(listOf(GlassSearchItem("3", "Berlin")))
            settle()
            tap("Berlin", PointerType.Touch)
            assertEquals(listOf("Stations" to "3"), selections)
        }
    }

    @Test
    fun committingUnchangedComposingTextStartsOneSearchAndImeSelectsOnce() {
        val cities = Service("Cities")
        withSearch(cities.source) {
            focus()
            assertEquals(ImeAction.Search, ime.imeOptions.imeAction)
            ime.onEditCommand(listOf(SetComposingTextCommand("東京", 1)))
            settle()
            assertEquals(TextRange(0, 2), state.composition)
            assertEquals(TextRange(2), state.selection)
            assertTrue(cities.calls.isEmpty())
            ime.onEditCommand(listOf(CommitTextCommand("東京", 1)))
            settle()
            assertEquals(null, state.composition)
            assertEquals("東京", cities.calls.single().query)
            cities.calls.single().reply.complete(listOf(GlassSearchItem("tokyo", "東京駅")))
            settle()
            ime.onImeAction!!.invoke(ImeAction.Search)
            assertEquals(listOf("Cities" to "tokyo"), selections)
            assertEquals("東京", state.text.toString())
            assertEquals(TextRange(2), state.selection)
        }
    }
}
