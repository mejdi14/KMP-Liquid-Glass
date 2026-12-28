package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt

private val ToolbarMaterial = GlassMaterial.Clear.copy(tint = Color(0xB3FFFFFF))

/**
 * A toolbar of independent [actions] in one lens. An empty list draws nothing. Use unique
 * stable keys. [modifier] wraps the group and can supply its localized semantic description.
 * [orientation] defaults to horizontal. Items wrap long text within the viewport and
 * the group scrolls along its axis when space runs out. Allow at least 48 dp per target.
 *
 * Tab visits the last focused key once. Arrows wrap along the physical axis, including
 * disabled actions. Home and End go to the logical ends. Enter and Space activate.
 * Removing the focused key moves focus to the same index or the new last command.
 *
 * [material] defaults to clear optics with a 70% white tint. Choose a light tint for
 * the dark labels and provide contrasting icons. The group inherits [LocalGlassPreferences].
 * [onBackendChanged] reports the shared lens renderer during drawing.
 */
@Composable
public fun <K : Any> GlassButtonGroup(
    actions: List<GlassButtonAction<K>>,
    modifier: Modifier = Modifier,
    orientation: Orientation = Orientation.Horizontal,
    material: GlassMaterial = ToolbarMaterial,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    if (actions.isEmpty()) return
    var previous by remember { mutableStateOf<ToolbarStop<K>?>(null) }
    val entry = actions.toolbarStop(previous) ?: return
    var focused by remember { mutableStateOf<K?>(null) }
    // Snapshot focus before a removed child detaches. Never pull it back from outside.
    val restoreFocus = focused != null
    val slots = actions.map { action ->
        key(action.key, action.enabled) {
            val source = remember { MutableInteractionSource() }
            val interactions = rememberGlassInteractions(source, enabled = true)
            remember { CommandSlot(source, interactions) }
        }
    }
    SideEffect { previous = entry }

    val horizontal = orientation == Orientation.Horizontal
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val still = LocalGlassPreferences.current.reducedMotion
    val scroll = rememberScrollState()
    BoxWithConstraints(
        modifier.semantics { isTraversalGroup = true }.onPreviewKeyEvent {
            val index = toolbarDestination(
                it.key, previous?.index ?: entry.index, actions.size, orientation, rtl,
            ) ?: return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                previous = ToolbarStop(actions[index].key, index)
                slots[index].requester.requestFocus()
            }
            true
        },
        contentAlignment = Alignment.Center,
    ) {
        // The icon and two 12 dp insets share the first 48 dp.
        val iconSpace = with(LocalDensity.current) { 24.dp.roundToPx() + 2 * 12.dp.roundToPx() }
        val labelLimit = if (constraints.hasBoundedWidth) (constraints.maxWidth - iconSpace).coerceAtLeast(0)
        else constraints.maxWidth
        val cell = if (horizontal) Modifier.widthIn(max = maxWidth).fillMaxHeight() else Modifier.fillMaxWidth()
        val viewport = when {
            horizontal && constraints.hasBoundedWidth -> Modifier.horizontalScroll(scroll)
            !horizontal && constraints.hasBoundedHeight -> Modifier.verticalScroll(scroll)
            else -> Modifier
        }
        LaunchedEffect(slots[entry.index], orientation) {
            if (restoreFocus && focused != entry.key) slots[entry.index].requester.requestFocus()
        }
        Box {
            ToolbarLens(slots, material, still, onBackendChanged, Modifier.matchParentSize())
            val items = @Composable {
                for ((index, action) in actions.withIndex()) key(action.key, action.enabled) {
                    Command(
                        action, slots[index], horizontal, still, labelLimit,
                        onActivate = {
                            // Pointer and accessibility activations can open an overlay without
                            // focusing the action first. Restore to that same stop on dismissal.
                            previous = ToolbarStop(action.key, index)
                            action.activate()
                        },
                        modifier = cell.onFocusChanged {
                            if (it.isFocused) focused = action.key
                            else if (focused == action.key) focused = null
                        }.focusProperties {
                            canFocus = previous?.key == action.key || focused == action.key
                        }.commandDecoration(
                            horizontal, rtl, index > 0 && action.separatorBefore,
                            focused == action.key, still && slots[index].interactions.press != null,
                        ),
                    )
                }
            }
            if (horizontal) {
                Row(viewport.height(IntrinsicSize.Min)) { items() }
            } else {
                Column(viewport.width(IntrinsicSize.Max)) { items() }
            }
        }
    }
}

private class CommandSlot(val source: MutableInteractionSource, val interactions: GlassInteractions) {
    val requester = FocusRequester()
    var center by mutableStateOf(Offset.Zero)
    var anchor: Rect? = null
}

@Composable
private fun ToolbarLens(
    slots: List<CommandSlot>,
    material: GlassMaterial,
    still: Boolean,
    onBackendChanged: (GlassBackend) -> Unit,
    modifier: Modifier,
) {
    val pressed = slots.firstOrNull { it.interactions.press != null }
    val active = pressed ?: slots.firstOrNull { it.interactions.hovered }
        ?: slots.firstOrNull { it.interactions.focused }
    var last by remember { mutableStateOf<CommandSlot?>(null) }
    SideEffect { if (active != null || last !in slots) last = active }
    val target = active ?: last?.takeIf { it in slots }
    val pressure = if (still) null else animateFloatAsState(
        if (pressed != null) 1f else if (active != null) 0.45f else 0f,
        spring(dampingRatio = 0.72f, stiffness = 520f), label = "Toolbar pressure",
    )
    var origin by remember { mutableStateOf(Offset.Zero) }
    val swell = if (still) Modifier else Modifier.graphicsLayer {
        val growth = 4.dp.toPx() * (pressure?.value ?: 0f)
        scaleX = 1f + growth / size.width.coerceAtLeast(1f)
        scaleY = 1f + growth / size.height.coerceAtLeast(1f)
    }
    GlassSurface(
        modifier = modifier.onGloballyPositioned { origin = it.positionInRoot() }.then(swell),
        material = material,
        press = {
            val amount = pressure?.value ?: 0f
            if (target == null || amount <= 0f) null else GlassPress(target.center - origin, amount)
        },
        onBackendChanged = onBackendChanged,
    ) {}
}

@Composable
private fun Command(
    action: GlassButtonAction<*>,
    slot: CommandSlot,
    horizontal: Boolean,
    still: Boolean,
    labelLimit: Int,
    onActivate: () -> Unit,
    modifier: Modifier,
) {
    val report = action.onAnchorChanged
    if (report != null) DisposableEffect(report) {
        slot.anchor?.let(report)
        onDispose { report(null) }
    }
    val input = if (action.enabled) {
        Modifier.cancelOutsideRelease().clickable(
            interactionSource = slot.source, indication = null, role = Role.Button, onClick = onActivate,
        )
    } else {
        Modifier.hoverable(slot.source).focusable(interactionSource = slot.source)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                disabled()
            }
    }
    val interactions = slot.interactions
    Box(
        modifier.onGloballyPositioned {
            slot.center = it.positionInRoot() + it.size.toSize().center
            if (report != null) {
                val bounds = it.boundsInRoot().takeUnless { rect -> rect.isEmpty }
                if (slot.anchor != bounds) {
                    slot.anchor = bounds
                    report(bounds)
                }
            }
        }.focusRequester(slot.requester)
            .then(input)
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = if (action.icon == null) 16.dp else 12.dp, vertical = 10.dp),
        contentAlignment = if (!horizontal && action.icon != null) Alignment.CenterStart else Alignment.Center,
    ) {
        val reveal = action.icon != null && action.revealLabel
        val show = !reveal || interactions.focused || interactions.hovered || interactions.press != null
        Row(
            Modifier.clearAndSetSemantics { text = AnnotatedString(action.label) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            action.icon?.let { icon ->
                Box(Modifier.size(24.dp).alpha(if (action.enabled) 1f else 0.55f), Alignment.Center) { icon() }
            }
            CommandLabel(action, show, labelLimit, animate = reveal && !still)
        }
    }
}

@Composable
private fun CommandLabel(action: GlassButtonAction<*>, show: Boolean, labelLimit: Int, animate: Boolean) {
    val amount = if (animate) animateFloatAsState(
        if (show) 1f else 0f, tween(280, delayMillis = if (show) 0 else 100), label = "Command label",
    ) else null
    if (!show && (amount?.value ?: 0f) == 0f) return
    val reveal = if (amount == null) Modifier else Modifier.clipToBounds().layout { measurable, constraints ->
        // The column already reports the interpolated intrinsic width. Lay out the word
        // against the final viewport once, then uncover it without reflowing each frame.
        val word = measurable.measure(constraints.copy(minWidth = 0, maxWidth = labelLimit))
        val width = constraints.constrainWidth((word.width * amount.value).roundToInt())
        layout(width, word.height) { word.placeRelative(0, 0) }
    }
    BasicText(
        action.label,
        reveal.padding(start = if (action.icon == null) 0.dp else 8.dp),
        style = TextStyle(
            color = if (action.enabled) Color(0xFF142540) else Color(0xFF32405A),
            fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
        ),
    )
}

// A release may arrive without an intervening move. Cancel it before clickable sees an up.
private fun Modifier.cancelOutsideRelease(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            for (change in awaitPointerEvent(PointerEventPass.Initial).changes) {
                if (change.changedToUp() && !Rect(Offset.Zero, size.toSize()).contains(change.position)) {
                    change.consume()
                }
            }
        }
    }
}

private fun Modifier.commandDecoration(
    horizontal: Boolean,
    rtl: Boolean,
    separator: Boolean,
    focused: Boolean,
    held: Boolean,
): Modifier = drawWithContent {
    drawContent()
    if (separator) {
        val x = if (rtl) size.width else 0f
        val half = 12.dp.toPx()
        val start = if (horizontal) Offset(x, center.y - half) else Offset(center.x - half, 0f)
        val end = if (horizontal) Offset(x, center.y + half) else Offset(center.x + half, 0f)
        drawLine(Color(0x66142540), start, end, 1.dp.toPx())
    }
    if (focused || held) {
        val inset = 3.dp.toPx().coerceAtMost(size.minDimension / 2f)
        val origin = Offset(inset, inset)
        val extent = Size(size.width - 2 * inset, size.height - 2 * inset)
        val radius = CornerRadius(21.dp.toPx())
        if (held) drawRoundRect(Color(0x22153CA4), origin, extent, radius)
        if (focused) {
            drawRoundRect(Color.White, origin, extent, radius, style = Stroke(4.dp.toPx()))
            drawRoundRect(Color(0xFF153CA4), origin, extent, radius, style = Stroke(2.dp.toPx()))
        }
    }
}
