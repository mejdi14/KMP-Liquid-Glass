package com.mejdi14.liquidglass

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs

/**
 * One segment of [GlassTabs]. Use a unique, stable [key] and a localized [label] even
 * with custom artwork. A disabled option can stay selected but cannot request a change.
 */
public data class GlassTab<K : Any>(
    public val key: K,
    public val label: String,
    public val enabled: Boolean = true,
)

/**
 * A horizontal group of [options] controlled by [selectedKey]. A null or missing key leaves
 * every tab unselected. Empty lists draw nothing. Only activating a different enabled tab
 * calls [onSelectionChange]. The caller can accept a request by updating [selectedKey].
 *
 * [modifier] applies to the group. [highlightColor] defaults to white. Non-interactive
 * [content] replaces the 14 sp label visually. Each tab keeps its [GlassTab.label] for
 * accessibility. Choose a light highlight for the default dark ink and name the group
 * with semantics on [modifier] where the surrounding context does not identify it.
 *
 * The selected enabled tab (otherwise the first enabled tab) is the keyboard stop.
 * Left and right wrap in visual order, skipping disabled options. Enter and Space activate.
 * Tap or drag to an enabled segment and release. On narrow screens the row scrolls instead
 * of dragging the lens. Long labels wrap within the available width.
 *
 * The lens samples the row over the nearest registered scene. [LocalGlassPreferences] can skip motion
 * or use a flat highlight. [onBackendChanged] reports the renderer during drawing,
 * including a resting lens inside a [GlassBackdrop] and [GlassBackend.Compose] at rest without one.
 */
@Composable
public fun <K : Any> GlassTabs(
    options: List<GlassTab<K>>,
    selectedKey: K?,
    onSelectionChange: (K) -> Unit,
    modifier: Modifier = Modifier,
    highlightColor: Color = Color.White,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable (GlassTab<K>) -> Unit = {
        BasicText(
            it.label,
            style = TextStyle(
                color = if (it.enabled) Color(0xFF142540) else Color(0xFF52617A),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    },
) {
    if (options.isEmpty()) return
    require(options.distinctBy { it.key }.size == options.size) { "GlassTabs needs unique keys" }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slots = options.associate { it.key to key(it.key) { remember { TabSlot() } } }
    val selected = slots[selectedKey]
    val entry = options.firstOrNull { it.enabled && it.key == selectedKey }
        ?: options.firstOrNull { it.enabled }
    val scroll = rememberScrollState()
    val change by rememberUpdatedState(onSelectionChange)
    val snapshot = options.toList()
    val gesture = remember(snapshot, selectedKey, rtl) { TabGesture(snapshot, slots, selectedKey) }
    val currentGesture by rememberUpdatedState(gesture)
    val focus = slots.values.firstOrNull { it.focused }
    val inset = with(LocalDensity.current) { 4.dp.roundToPx() }
    val bounds = selected?.bounds
    LaunchedEffect(bounds, scroll.viewportSize, scroll.maxValue, rtl, inset) {
        if (bounds != null && scroll.viewportSize > 0 && scroll.maxValue > 0) {
            // ScrollState counts from the logical start. Keep a programmatic selection visible.
            val start = if (rtl) scroll.viewportSize + scroll.maxValue - 2 * inset - bounds.right.toInt()
            else bounds.left.toInt()
            val end = start + bounds.width.toInt() + 2 * inset
            scroll.scrollTo(scroll.value.coerceIn((end - scroll.viewportSize).coerceAtMost(start), start))
        }
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        LaunchedEffect(entry?.key) {
            if (focus != null && entry != null) slots.getValue(entry.key).requester.requestFocus()
        }

        val width = (maxWidth - 8.dp).coerceAtLeast(48.dp)
        val scrolling = if (constraints.hasBoundedWidth) Modifier.horizontalScroll(scroll) else Modifier
        val policy = LocalGlassPreferences.current
        val translucent = LocalBackdrop.current != null && !policy.reducedTransparency && !policy.forceFallback
        Box(
            Modifier.clip(CircleShape).background(if (translucent) Color(0x78DCE6F4) else Color(0xFFE1E9F4))
                .then(scrolling).selectableGroup().padding(4.dp),
        ) {
            PositionalLens(
                destination = { gesture.preview ?: selected?.bounds },
                fill = highlightColor.takeOrElse { Color.White }.compositeOver(Color.White),
                held = gesture.preview != null,
                dragging = gesture.dragging,
                onBackendChanged = onBackendChanged,
                modifier = Modifier.tabFocusRing(focus),
            ) {
                Row(
                    Modifier.tabDrag(scroll, { currentGesture }) { change(it) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (option in options) key(option.key) {
                        TabSegment(
                            option, slots.getValue(option.key), option.key == entry?.key,
                            selected = option.key == selectedKey,
                            modifier = Modifier.widthIn(max = width),
                            onClick = { option.proposal(selectedKey)?.let(change) },
                            onArrow = { right ->
                                options.adjacentTab(option.key, right, rtl)?.proposal(selectedKey)?.let(change)
                            },
                            content = content,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun <K : Any> TabSegment(
    option: GlassTab<K>,
    slot: TabSlot,
    entry: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onArrow: (Boolean) -> Unit,
    content: @Composable (GlassTab<K>) -> Unit,
    horizontalPadding: Dp = 16.dp,
) {
    val hovered by slot.source.collectIsHoveredAsState()
    Box(
        modifier.onPlaced { slot.bounds = Rect(it.positionInParent(), it.size.toSize()) }
            .focusRequester(slot.requester)
            .onFocusChanged { slot.focused = it.isFocused }
            .focusProperties { canFocus = entry || slot.focused }
            .onPreviewKeyEvent {
                val right = it.key == Key.DirectionRight
                if (!right && it.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                if (it.type == KeyEventType.KeyDown) {
                    onArrow(right)
                }
                true
            }
            .selectable(
                selected = selected,
                interactionSource = slot.source, indication = null,
                enabled = option.enabled, role = Role.Tab,
                onClick = onClick,
            )
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .background(if (hovered) Color(0x10143A80) else Color.Transparent, CircleShape)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.clearAndSetSemantics { text = AnnotatedString(option.label) }) {
            content(option)
        }
    }
}

// Foundation owns taps. Claim horizontal movement only when the strip fits its viewport.
private fun <K : Any> Modifier.tabDrag(
    scroll: ScrollState,
    current: () -> TabGesture<K>,
    change: (K) -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val gesture = current()
        val start = gesture.optionAt(down.position) ?: return@awaitEachGesture
        val origin = gesture.slots.getValue(start.key).bounds ?: return@awaitEachGesture
        gesture.preview = origin
        try {
            while (true) {
                // A stale release must not reach the child's selectable after an owner update.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (current() !== gesture) {
                    event.changes.firstOrNull { it.id == down.id }?.consume()
                    break
                }
                val pointer = awaitPointerEvent().changes.singleOrNull() ?: break
                if (pointer.id != down.id || pointer.isConsumed) break
                if (!pointer.pressed) {
                    if (gesture.dragging) {
                        pointer.consume()
                        gesture.optionAt(pointer.position)?.proposal(gesture.selectedKey)?.let(change)
                    }
                    break
                }
                val delta = pointer.position - down.position
                if (!gesture.dragging) {
                    if (abs(delta.y) > viewConfiguration.touchSlop) break
                    if (scroll.viewportSize > 0 && scroll.maxValue > 0) break
                    if (abs(delta.x) <= viewConfiguration.touchSlop) continue
                    gesture.dragging = true
                }
                pointer.consume()
                val dx = delta.x.coerceIn(-origin.left, (size.width - origin.right).coerceAtLeast(0f))
                gesture.preview = origin.translate(dx, 0f)
            }
        } finally {
            gesture.preview = null
            gesture.dragging = false
        }
    }
}

internal fun Modifier.tabFocusRing(focus: TabSlot?): Modifier = drawWithContent {
    drawContent()
    focus?.bounds?.let {
        drawRoundRect(
            Color(0xFF153CA4), it.topLeft, it.size,
            CornerRadius(it.size.minDimension / 2), style = Stroke(2.dp.toPx()),
        )
    }
}

internal class TabSlot {
    val source = MutableInteractionSource()
    val requester = FocusRequester()
    var focused by mutableStateOf(false)
    var bounds by mutableStateOf<Rect?>(null)
}

private class TabGesture<K : Any>(
    private val options: List<GlassTab<K>>,
    val slots: Map<K, TabSlot>,
    val selectedKey: K?,
) {
    fun optionAt(point: Offset) = options.firstOrNull {
        it.enabled && slots.getValue(it.key).bounds?.contains(point) == true
    }

    var preview by mutableStateOf<Rect?>(null)
    var dragging by mutableStateOf(false)
}

internal fun <K : Any> GlassTab<K>.proposal(selectedKey: K?): K? =
    key.takeIf { enabled && it != selectedKey }

/** Arrow navigation starts from keyboard focus, which can differ from the accepted selection. */
internal fun <K : Any> List<GlassTab<K>>.adjacentTab(from: K, right: Boolean, rtl: Boolean): GlassTab<K>? {
    val index = indexOfFirst { it.key == from }
    if (index < 0) return null
    val step = if (right != rtl) 1 else -1
    for (distance in 1 until size) {
        val candidate = this[(index + distance * step + size) % size]
        if (candidate.enabled) return candidate
    }
    return null
}
