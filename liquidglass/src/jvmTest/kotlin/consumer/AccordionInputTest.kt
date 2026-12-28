package consumer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Press
import androidx.compose.ui.input.pointer.PointerEventType.Companion.Release
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.mejdi14.liquidglass.GlassAccordion
import com.mejdi14.liquidglass.GlassAccordionItem
import com.mejdi14.liquidglass.GlassAccordionStyle
import com.mejdi14.liquidglass.GlassPreferences
import com.mejdi14.liquidglass.LocalGlassPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class AccordionInputTest {
    private val address = GlassAccordionItem(10, "Address")
    private val locked = GlassAccordionItem(20, "Billing", enabled = false)
    private val delivery = GlassAccordionItem(30, "Delivery")
    private val notes = GlassAccordionItem(40, "Notes")
    private var items by mutableStateOf(listOf(address, locked, delivery, notes))
    private var expanded by mutableStateOf(emptySet<Int>())
    private val requests = mutableListOf<Set<Int>>()
    private var time = 0L

    private fun withAccordion(
        allowMultiple: Boolean = false,
        collapsible: Boolean = true,
        accept: Boolean = true,
        style: GlassAccordionStyle = GlassAccordionStyle.Pills,
        direction: LayoutDirection = LayoutDirection.Ltr,
        reducedMotion: Boolean = true,
        test: ImageComposeScene.() -> Unit,
    ) {
        ImageComposeScene(380, 540) {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalGlassPreferences provides GlassPreferences(reducedMotion = reducedMotion, forceFallback = true),
            ) {
                Column {
                    BasicText("Before", Modifier.focusable())
                    GlassAccordion(
                        items = items,
                        expandedKeys = expanded,
                        onExpandedKeysChange = {
                            requests.add(it)
                            if (accept) expanded = it
                        },
                        allowMultiple = allowMultiple,
                        collapsible = collapsible,
                        style = style,
                    ) { item ->
                        var edits by rememberSaveable { mutableStateOf(0) }
                        BasicText(
                            "Edit ${item.label} ($edits)",
                            Modifier.clickable { edits++ }.padding(16.dp),
                        )
                    }
                    BasicText("After", Modifier.focusable())
                }
            }
        }.use { scene ->
            scene.frames()
            scene.test()
        }
    }

    private fun ImageComposeScene.frames(count: Int = 3) {
        repeat(count) {
            time += 16
            render(time * 1_000_000L).close()
        }
    }

    private fun ImageComposeScene.nodes() = semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true)

    private fun ImageComposeScene.node(label: String) = nodes().single {
        it.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text == label
    }

    private fun ImageComposeScene.assertBodyAbsent(label: String) {
        assertTrue(nodes().none { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("Edit $label (") } == true
        }, label)
    }

    private fun ImageComposeScene.focus(label: String) {
        assertTrue(node(label).config[SemanticsActions.RequestFocus].action!!.invoke())
        frames()
        assertFocused(label)
    }

    private fun ImageComposeScene.assertFocused(label: String) {
        assertTrue(node(label).config[SemanticsProperties.Focused], label)
    }

    private fun ImageComposeScene.key(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frames()
    }

    private fun ImageComposeScene.tap(label: String, type: PointerType = PointerType.Touch) {
        val point = node(label).boundsInRoot.center
        sendPointerEvent(Press, point, timeMillis = time, type = type)
        sendPointerEvent(Release, point, timeMillis = time + 8, type = type)
        frames()
    }

    @Test
    fun namedHeaderActionsTrackExpansionAndDisabledHeadersIgnoreInput() = withAccordion {
        assertEquals(items.size, nodes().count { it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
        for (item in items) {
            val header = node(item.label)
            assertEquals(Role.Button, header.config[SemanticsProperties.Role])
            assertEquals(!item.enabled, SemanticsProperties.Disabled in header.config)
            assertEquals(item.enabled, SemanticsActions.Expand in header.config)
            assertFalse(SemanticsActions.Collapse in header.config)
            assertTrue(header.boundsInRoot.height >= 48f, item.label)
            assertBodyAbsent(item.label)
        }
        tap("Billing")
        val _ = node("Billing").config.getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        frames()
        assertTrue(requests.isEmpty())
        assertTrue(node("Address").config[SemanticsActions.Expand].action!!.invoke())
        frames()
        assertFalse(SemanticsActions.Expand in node("Address").config)
        assertTrue(SemanticsActions.OnClick in node("Edit Address (0)").config)
        assertTrue(node("Address").config[SemanticsActions.Collapse].action!!.invoke())
        frames()
        assertBodyAbsent("Address")
        assertEquals(listOf(setOf(10), emptySet()), requests)
    }

    @Test
    fun rtlArrowsSkipDisabledAndWrapUntilEnterSpaceOrEscapeChangesExpansion() = withAccordion(
        direction = LayoutDirection.Rtl,
    ) {
        focus("Before")
        key(Key.Tab)
        assertFocused("Address")
        key(Key.DirectionDown)
        assertFocused("Delivery")
        key(Key.MoveEnd)
        assertFocused("Notes")
        key(Key.DirectionDown)
        assertFocused("Address")
        key(Key.DirectionUp)
        assertFocused("Notes")
        key(Key.MoveHome)
        assertFocused("Address")
        assertTrue(requests.isEmpty())
        key(Key.Enter)
        assertTrue(SemanticsActions.Collapse in node("Address").config)
        key(Key.DirectionDown)
        key(Key.Spacebar)
        assertBodyAbsent("Address")
        assertFocused("Delivery")
        key(Key.Escape)
        assertBodyAbsent("Delivery")
        assertFocused("Delivery")
        key(Key.Tab)
        assertFocused("Notes")
        key(Key.Tab)
        assertFocused("After")
        assertEquals(listOf(setOf(10), setOf(30), emptySet()), requests)
    }

    @Test
    fun refusedRequestsLeaveTheSameActionsAndBodiesUntilTheCallerUpdates() = withAccordion(accept = false) {
        tap("Address")
        tap("Address", PointerType.Mouse)
        assertBodyAbsent("Address")
        assertTrue(SemanticsActions.Expand in node("Address").config)
        expanded = setOf(delivery.key)
        frames()
        tap("Delivery")
        assertTrue(SemanticsActions.Collapse in node("Delivery").config)
        assertTrue(SemanticsActions.OnClick in node("Edit Delivery (0)").config)
        assertEquals(listOf(setOf(10), setOf(10), emptySet()), requests)
    }

    @Test
    fun multipleTilesCanCloseOnlyWhileAnotherRemainsOpen() {
        expanded = setOf(address.key)
        withAccordion(allowMultiple = true, collapsible = false, style = GlassAccordionStyle.Tiles) {
            assertFalse(SemanticsActions.Collapse in node("Address").config)
            tap("Address")
            tap("Delivery", PointerType.Mouse)
            assertTrue(SemanticsActions.Collapse in node("Delivery").config)
            assertTrue(node("Address").config[SemanticsActions.Collapse].action!!.invoke())
            frames()
            assertBodyAbsent("Address")
            assertFalse(SemanticsActions.Collapse in node("Delivery").config)
            focus("Delivery")
            key(Key.Escape)
            key(Key.Enter)
            assertTrue(SemanticsActions.OnClick in node("Edit Delivery (0)").config)
            assertEquals(listOf(setOf(10, 30), setOf(30)), requests)
        }
    }

    @Test
    fun externalCollapseImmediatelyReturnsBodyFocusAndRemovesItsTabStop() {
        expanded = setOf(address.key)
        withAccordion(reducedMotion = false) {
            frames(40)
            focus("Address")
            key(Key.Tab)
            assertFocused("Edit Address (0)")
            expanded = emptySet()
            frames()
            assertBodyAbsent("Address")
            assertFocused("Address")
            key(Key.Tab)
            assertFocused("Delivery")
            frames(40)
            assertFocused("Delivery")
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun escapeInBodyReturnsToItsHeaderButExternalChangesRespectOtherFocus() = withAccordion {
        tap("Address")
        focus("Edit Address (0)")
        key(Key.Escape)
        assertFocused("Address")
        assertBodyAbsent("Address")
        expanded = setOf(address.key)
        frames()
        focus("After")
        expanded = emptySet()
        frames()
        assertFocused("After")
        assertEquals(listOf(setOf(10), emptySet()), requests)
    }

    @Test
    fun saveableEditsFollowEachKeyThroughCollapseAndReordering() = withAccordion(allowMultiple = true) {
        tap("Address")
        tap("Edit Address (0)")
        tap("Delivery")
        tap("Edit Delivery (0)")
        tap("Edit Delivery (1)")
        tap("Address")
        assertBodyAbsent("Address")
        items = listOf(delivery, locked, address, notes)
        frames()
        assertTrue(node("Delivery").boundsInRoot.top < node("Address").boundsInRoot.top)
        tap("Address")
        assertTrue(SemanticsActions.OnClick in node("Edit Address (1)").config)
        assertTrue(SemanticsActions.OnClick in node("Edit Delivery (2)").config)
        assertEquals(listOf(setOf(10), setOf(10, 30), setOf(30), setOf(10, 30)), requests)
    }

    @Test
    fun disablingAHeaderDuringTouchCancelsItsPendingActivation() = withAccordion {
        val point = node("Address").boundsInRoot.center
        sendPointerEvent(Press, point, timeMillis = time, type = PointerType.Touch)
        frames()
        items = listOf(GlassAccordionItem(address.key, address.label, enabled = false), locked, delivery, notes)
        frames()
        assertTrue(SemanticsProperties.Disabled in node("Address").config)
        items = listOf(address, locked, delivery, notes)
        frames()
        sendPointerEvent(Release, point, timeMillis = time, type = PointerType.Touch)
        frames()
        assertTrue(requests.isEmpty())
        tap("Address")
        assertEquals(listOf(setOf(10)), requests)
    }
}
