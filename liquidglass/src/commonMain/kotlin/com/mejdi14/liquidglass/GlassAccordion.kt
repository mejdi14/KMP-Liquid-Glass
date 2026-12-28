package com.mejdi14.liquidglass

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp

/** A section with a unique, stable [key] and localized [label]. [enabled] gates the header only. */
public data class GlassAccordionItem<K : Any>(
    public val key: K,
    public val label: String,
    public val enabled: Boolean = true,
)

/** The resting shape of each section in [GlassAccordion]. */
public enum class GlassAccordionStyle {
    /** Compact headers fitted to their labels. */
    Pills,
    /** Contiguous, full-width rows. */
    Tiles,
}

/**
 * Displays [items] in order. Accept an [onExpandedKeysChange] request by updating [expandedKeys].
 * Unknown keys are ignored. Unless [allowMultiple] is true, the first matching item wins.
 * With [collapsible] false the last open section stays open and an empty selection shows the
 * first enabled item, if any. Disabled headers may be opened externally. No normalization
 * triggers a callback.
 *
 * [modifier] applies to the group. Set a bounded width for [GlassAccordionStyle.Pills] to
 * grow into cards. [GlassAccordionStyle.Tiles] fills the width and separates open rows.
 * Allow vertical room for the expanded list or put it in a scrolling parent. [content] gets
 * 18 dp of horizontal padding and 16 dp below. Its measured height can change while open.
 * Closed bodies leave composition immediately. Use rememberSaveable inside a body for state
 * that should survive collapse and reorder while its key remains in [items], or hoist it.
 *
 * Tab visits enabled headers and open controls. Up and Down wrap among headers. Home and End
 * move to the first and last. Enter and Space activate. An unhandled Escape requests collapse
 * when allowed. Closing a focused body returns focus to its enabled header.
 *
 * [style] defaults to pills. [material] defaults to the light frost of [GlassCard]. Choose
 * light tints for the dark labels and supply contrasting body content. Each row inherits
 * [LocalGlassPreferences] and reports its renderer through [onBackendChanged] during drawing.
 */
@Composable
public fun <K : Any> GlassAccordion(
    items: List<GlassAccordionItem<K>>,
    expandedKeys: Set<K>,
    onExpandedKeysChange: (Set<K>) -> Unit,
    modifier: Modifier = Modifier,
    allowMultiple: Boolean = false,
    collapsible: Boolean = true,
    style: GlassAccordionStyle = GlassAccordionStyle.Pills,
    material: GlassMaterial = CardFrost,
    onBackendChanged: (GlassBackend) -> Unit = {},
    content: @Composable ColumnScope.(GlassAccordionItem<K>) -> Unit,
) {
    val selection = AccordionSelection(items, expandedKeys, allowMultiple, collapsible)
    val headers = items.map { key(it.key) { remember { FocusRequester() } } }
    val navigation = remember { ListNavigation() }
    Column(modifier) {
        items.forEachIndexed { index, item ->
            key(item.key) {
                fun move(forward: Boolean, edge: Boolean): Boolean {
                    val next = navigation.move(index, items.size, forward, edge) { items[it].enabled }
                    return next != null && headers[next].requestFocus()
                }
                val header = Modifier.focusRequester(headers[index]).onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> move(true, false)
                        Key.DirectionUp -> move(false, false)
                        Key.MoveHome -> move(true, true)
                        Key.MoveEnd -> move(false, true)
                        else -> false
                    }
                }
                AccordionSection(
                    items, index, selection, onExpandedKeysChange, style, material, onBackendChanged,
                    header = header,
                    restoreFocus = {
                        if (item.enabled) headers[index].requestFocus() else move(true, false)
                    },
                ) { content(item) }
            }
        }
    }
}

private const val Stiffness = 320f

@Composable
private fun <K : Any> AccordionSection(
    items: List<GlassAccordionItem<K>>,
    index: Int,
    selection: AccordionSelection<K>,
    onExpandedKeysChange: (Set<K>) -> Unit,
    style: GlassAccordionStyle,
    material: GlassMaterial,
    onBackendChanged: (GlassBackend) -> Unit,
    header: Modifier,
    restoreFocus: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val item = items[index]
    val expanded = item.key in selection.expanded
    val pills = style == GlassAccordionStyle.Pills
    val previousOpen = items.getOrNull(index - 1)?.key in selection.expanded
    val nextOpen = items.getOrNull(index + 1)?.key in selection.expanded
    val still = LocalGlassPreferences.current.reducedMotion
    fun toggle(): Boolean {
        val next = selection.toggle(item.key) ?: return false
        onExpandedKeysChange(next)
        return true
    }

    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, item.enabled)
    val state = rememberSaveableStateHolder()
    var inBody by remember { mutableStateOf(false) }
    // Snapshot ownership before disposal clears focus. An external close must not steal it.
    val returnToHeader = !expanded && inBody
    LaunchedEffect(expanded) { if (returnToHeader) restoreFocus() }

    val gap = when {
        index == 0 -> 0.dp
        expanded || previousOpen -> 10.dp
        pills -> 6.dp
        else -> 0.dp
    }
    val radius = when {
        expanded -> 18.dp
        pills -> 26.dp
        previousOpen || nextOpen -> 12.dp
        else -> 6.dp
    }
    val corners = if (still) radius else animateDpAsState(radius, spring(stiffness = Stiffness)).value
    val space = if (still) gap else animateDpAsState(gap, spring(stiffness = Stiffness)).value
    val target = if (expanded) 1f else 0f
    val progress = if (still) target else animateFloatAsState(target, spring(stiffness = Stiffness)).value
    GlassSurface(
        modifier = Modifier.padding(top = space).onKeyEvent {
            it.key == Key.Escape && it.type == KeyEventType.KeyDown && expanded && toggle()
        },
        material = material,
        cornerRadius = corners,
        press = {
            when {
                interactions.press != null -> GlassPress(interactions.position)
                interactions.hovered -> GlassPress(progress = 0.3f)
                else -> null
            }
        },
        onBackendChanged = onBackendChanged,
    ) {
        Layout(
            modifier = Modifier.clip(RoundedCornerShape(corners)),
            content = {
                // Disabling and re-enabling during a pointer sequence must cancel the old click.
                key(item.enabled) {
                    AccordionHeader(
                        item, expanded, still, corners, interactions.focused,
                        header.semantics {
                            heading()
                            when {
                                !selection.canToggle(item.key) -> disabled()
                                expanded -> collapse { toggle() }
                                else -> expand { toggle() }
                            }
                        }.clickable(source, indication = null, enabled = item.enabled, role = Role.Button) {
                            toggle()
                        },
                    )
                }
                // The envelope can shrink after the real body (including focus and input) is gone.
                val envelope = if (still) Modifier else Modifier.animateContentSize(spring(stiffness = Stiffness))
                Box(Modifier.fillMaxWidth().then(envelope)) {
                    if (expanded) state.SaveableStateProvider("body") {
                        Column(
                            Modifier.onFocusChanged { inBody = it.hasFocus }.focusGroup()
                                .graphicsLayer {
                                    alpha = progress
                                    translationY = (1f - progress) * 6.dp.toPx()
                                }
                                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                            content = content,
                        )
                    }
                }
            },
        ) { children, constraints ->
            // Measure answers at their final width. A growing pill reveals them without reflow.
            val natural = if (pills || !constraints.hasBoundedWidth) {
                constraints.constrainWidth(children[0].maxIntrinsicWidth(constraints.maxHeight))
            } else constraints.maxWidth
            val full = if (constraints.hasBoundedWidth) constraints.maxWidth else natural
            val width = lerp(natural, full, progress.coerceIn(0f, 1f))
            val title = children[0].measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0))
            val body = children[1].measure(constraints.offset(vertical = -title.height).copy(minWidth = 0))
            val height = constraints.constrainHeight(title.height + body.height)
            layout(if (constraints.hasBoundedWidth) width else maxOf(width, body.width), height) {
                title.placeRelative(0, 0)
                body.placeRelative(0, title.height)
            }
        }
    }
}

@Composable
private fun AccordionHeader(
    item: GlassAccordionItem<*>,
    expanded: Boolean,
    still: Boolean,
    radius: Dp,
    focused: Boolean,
    modifier: Modifier,
) {
    val ink = if (item.enabled) Color(0xFF142540) else Color(0xFF212E41)
    val outline = if (focused) Modifier.border(2.dp, Color(0xFF153CA4), RoundedCornerShape(radius)) else Modifier
    Row(
        modifier.then(outline).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            remember(item.label) { AnnotatedString(item.label) }, Modifier.weight(1f),
            style = TextStyle(color = ink, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
        )
        // Only the disclosure mark can overshoot. Its box, the card and the next header stay bounded.
        val angle = if (expanded) 180f else 0f
        val rotation = if (still) null else animateFloatAsState(
            angle, spring(dampingRatio = 0.68f, stiffness = Stiffness, visibilityThreshold = 0.5f),
        )
        Canvas(Modifier.size(16.dp).graphicsLayer { rotationZ = rotation?.value ?: angle }) {
            val stroke = 2.dp.toPx()
            val rise = if (item.enabled) 2.5.dp.toPx() else 0f
            val tip = Offset(center.x, center.y + rise)
            drawLine(ink, Offset(stroke, center.y - rise), tip, stroke, StrokeCap.Round)
            drawLine(ink, Offset(size.width - stroke, center.y - rise), tip, stroke, StrokeCap.Round)
        }
    }
}
