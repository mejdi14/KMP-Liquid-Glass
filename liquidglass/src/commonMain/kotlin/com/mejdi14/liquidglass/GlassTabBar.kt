package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val TabBarGlass = GlassMaterial.Hybrid.copy(cornerRadius = Dp.Infinity, tint = Color(0x9DE4EDFC))
private val TabBarBlue = Color(0xFF1345B8)

/**
 * Floating primary navigation for a short list of uniquely keyed [destinations].
 * The app owns [selectedKey] and routing. A null or absent key selects nothing.
 * Only a different enabled key can request [onNavigate]. Empty lists render nothing.
 *
 * [modifier] wraps the group including unconsumed horizontal and bottom safe drawing insets.
 * Each [icon] receives the destination and its ink color in a 24 dp box above the visible
 * [GlassTab.label]. Supply decorative artwork and a short localized label. Use a dark
 * [accentColor] (deep blue by default) for contrast on the light pill.
 *
 * Press and drag to preview. Release over an enabled cell to request navigation.
 * Releasing outside, disabling a destination or changing the route cancels the gesture.
 * The selected enabled destination (otherwise the first enabled one) is the keyboard
 * stop. Arrows wrap in visual order. Home and End go to the first and last enabled keys.
 * Enter and Space activate the focused destination. [LocalGlassPreferences] controls
 * motion and transparency independently. Reduced motion snaps between cells.
 *
 * [onBackendChanged] reports the selection lens during drawing, independently of the
 * surrounding glass surface. A registered [GlassBackdrop] also illuminates the resting selection.
 */
@Composable
public fun <K : Any> GlassTabBar(
    destinations: List<GlassTab<K>>,
    selectedKey: K?,
    onNavigate: (K) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = TabBarBlue,
    onBackendChanged: (GlassBackend) -> Unit = {},
    icon: @Composable (GlassTab<K>, Color) -> Unit,
) {
    if (destinations.isEmpty()) return
    require(destinations.distinctBy { it.key }.size == destinations.size) { "GlassTabBar needs unique keys" }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slots = destinations.associate { it.key to key(it.key) { remember { TabSlot() } } }
    val entry = destinations.firstOrNull { it.enabled && it.key == selectedKey }
        ?: destinations.firstOrNull { it.enabled }
    val focus = slots.values.firstOrNull { it.focused }
    LaunchedEffect(entry?.key) {
        if (focus != null && entry != null) slots.getValue(entry.key).requester.requestFocus()
    }

    val snapshot = destinations.toList()
    val gesture = remember(snapshot, selectedKey, rtl) {
        TabBarGesture(snapshot, selectedKey) { slots[it]?.bounds }
    }
    val navigate by rememberUpdatedState(onNavigate)
    val preview = gesture.preview
    val highlighted = preview?.key ?: selectedKey
    val still = LocalGlassPreferences.current.reducedMotion
    val inset = with(LocalDensity.current) { 6.dp.roundToPx().toFloat() }
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    Box(modifier.windowInsetsPadding(insets), contentAlignment = Alignment.Center) {
        GlassSurface(
            modifier = elasticBar(preview, still),
            material = TabBarGlass,
            press = { gesture.preview?.let { GlassPress(it.pointer + Offset(inset, inset), 0.65f) } },
        ) {
            PositionalLens(
                destination = {
                    if (still || preview == null) slots[highlighted]?.bounds
                    else preview.lens.inflate(inset / 3)
                },
                fill = Color.White,
                held = preview != null,
                dragging = preview?.dragging == true,
                onBackendChanged = onBackendChanged,
                modifier = Modifier.padding(6.dp).tabFocusRing(focus),
            ) {
                Row(
                    Modifier.width(88.dp * destinations.size).height(IntrinsicSize.Max).selectableGroup()
                        .onSizeChanged { gesture.cancel() }
                        .barInput(gesture) { navigate(it) }
                        .onPreviewKeyEvent {
                            if (it.key != Key.MoveHome && it.key != Key.MoveEnd) return@onPreviewKeyEvent false
                            if (it.type == KeyEventType.KeyDown) {
                                val item = if (it.key == Key.MoveHome) destinations.firstOrNull { it.enabled }
                                else destinations.lastOrNull { it.enabled }
                                item?.proposal(selectedKey)?.let(onNavigate)
                            }
                            true
                        },
                ) {
                    for (tab in destinations) key(tab.key) {
                        TabSegment(
                            tab, slots.getValue(tab.key), tab.key == entry?.key,
                            selected = tab.key == selectedKey,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { tab.proposal(selectedKey)?.let(onNavigate) },
                            onArrow = { right ->
                                destinations.adjacentTab(tab.key, right, rtl)?.proposal(selectedKey)?.let(onNavigate)
                            },
                            horizontalPadding = 3.dp,
                            content = {
                                val ink = when {
                                    !tab.enabled -> Color(0xFF48556A)
                                    tab.key == highlighted -> accentColor.takeOrElse { TabBarBlue }
                                    else -> Color(0xFF1E304C)
                                }
                                DestinationLabel(tab.label, ink) { icon(tab, ink) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationLabel(label: String, ink: Color, icon: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
        BasicText(
            label, Modifier.padding(top = 3.dp),
            style = TextStyle(
                color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            ),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

// Transform the drawing only. Stretch from the opposite end so the hit targets stay stationary.
@Composable
private fun elasticBar(preview: TabBarGesture.Preview<*>?, still: Boolean): Modifier {
    if (still) return Modifier
    val target = preview?.pull ?: 0f
    val pull by animateFloatAsState(
        target, if (preview != null) snap() else spring(0.82f, 340f), label = "Bar stretch",
    )
    val lift by animateFloatAsState(
        if (preview != null) 1f else 0f, spring(0.85f, 420f), label = "Bar pressure",
    )
    return Modifier.drawWithContent {
        val dx = if (preview != null) target else pull
        if (size.isEmpty() || (dx == 0f && lift == 0f)) {
            drawContent()
        } else {
            val anchor = Offset(if (dx < 0f) size.width else 0f, center.y)
            scale(1f + abs(dx) / size.width, 1f + lift * 0.045f, anchor) {
                this@drawWithContent.drawContent()
            }
        }
    }
}

// One pointer owner across all cells. Selectable still owns keyboard and accessibility activation.
// Consuming down in Initial prevents a stale child click if navigation cancels the gesture.
private fun <K : Any> Modifier.barInput(
    gesture: TabBarGesture<K>,
    navigate: (K) -> Unit,
): Modifier = pointerInput(gesture) {
    awaitEachGesture {
        val down = awaitFirstDown(pass = PointerEventPass.Initial)
        if (!gesture.press(down.position)) return@awaitEachGesture
        down.consume()
        try {
            while (true) {
                val pointer = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                if (pointer.id != down.id || pointer.isConsumed || gesture.preview == null) break
                if (!pointer.pressed) {
                    pointer.consume()
                    gesture.release(pointer.position)?.let(navigate)
                    break
                }
                if (gesture.preview?.dragging != true) {
                    val delta = pointer.position - down.position
                    if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x)) break
                    if (abs(delta.x) <= viewConfiguration.touchSlop) continue
                }
                pointer.consume()
                gesture.drag(pointer.position, size.width.toFloat())
            }
        } finally {
            gesture.cancel()
        }
    }
}
