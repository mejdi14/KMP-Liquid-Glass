package com.mejdi14.liquidglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import kotlin.time.TimeSource

/**
 * A controlled menu of [GlassMenuItem] commands, inline [GlassMenuGroup]s, [GlassMenuCheck]s,
 * [GlassMenuRadio]s and [GlassSubmenu]s. Set [expanded] from the focusable [trigger] and clear
 * it in [onDismissRequest]. [modifier] wraps the trigger. Install [GlassOverlayHost] for replay.
 *
 * Supply a new [items] snapshot when values change. Use stable keys unique within each panel
 * (saveable on Android). Checks and radio choices stay open. A command requests dismissal once,
 * before calling its action. Empty lists show no panel. Shortcut labels are hints only.
 *
 * Press or use the logical forward arrow to open a submenu. Hover also opens side panels.
 * The reverse arrow, Escape and Back return one level. Up/Down wrap, Home/End jump,
 * and typing searches enabled labels.
 * Enter or Space activates the current row. Tab and outside presses dismiss the entire menu.
 *
 * Each 232 dp panel scrolls within the safe viewport and grows from its trigger or parent row.
 * If another panel would obscure an ancestor, a back row and the child entries replace the
 * last visible panel's contents. Use a light [material] behind the dark labels.
 * [onBackendChanged] reports each panel's draw backend. Motion and transparency follow [LocalGlassPreferences].
 */
@Composable
public fun <K : Any> GlassMenu(
    expanded: Boolean,
    onDismissRequest: (GlassMenuDismissReason) -> Unit,
    items: List<GlassMenuEntry<K>>,
    modifier: Modifier = Modifier,
    material: GlassMaterial = MenuFrost,
    onBackendChanged: (GlassBackend) -> Unit = {},
    trigger: @Composable () -> Unit,
) {
    val open = expanded && items.isNotEmpty()
    val root = if (open) menuRows(items) else emptyList()
    val menu = remember(open) { MenuPath(root) }
    val panels = menu.panels(root)
    val latest by rememberUpdatedState(panels)
    val dismiss by rememberUpdatedState(onDismissRequest)
    val path = menu.path.take(panels.lastIndex)
    var capacity by remember(menu) { mutableIntStateOf(0) }
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    val columns = minOf(path.size, capacity)
    val anchors = List(columns) { depth -> remember(menu, path.take(depth + 1)) { SubmenuAnchor() } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val held = remember(menu) { mutableSetOf<Key>() }
    val clock = remember { TimeSource.Monotonic.markNow() }
    DisposableEffect(menu) { onDispose { menu.cursor.close() } }
    SideEffect { menu.reconcile(panels) }

    // One session gate for all depths. Resolve live entries by key, including for accessibility
    // callbacks retained across a reorder, disable or branch replacement.
    fun activate(parent: List<K>, key: K?) {
        val row = latest.getOrNull(parent.size)?.firstOrNull { it.key == key } ?: return
        menu.activate(parent, row, dismiss)
    }

    @Composable
    fun panel(column: Int, progress: State<Float>) {
        // When another column would obscure a parent, drill down inside the last column.
        val depth = if (column == columns) path.size else column
        val parent = path.take(depth)
        val rows = if (open) panels[depth] else menuRows(items)
        val back = if (depth > column) panels[depth - 1].first { it.key == parent.last() } else null
        key(parent) {
            MenuPanel(
                rows, path.getOrNull(depth) ?: menu.cursor.focused, progress, material, onBackendChanged,
                open = open, child = anchors.getOrNull(column),
                highlight = { row, hover -> menu.highlight(parent, row, hover && column < capacity) },
                activate = { activate(parent, it) },
                collapse = { menu.returnTo(depth) },
                back = back?.let { row ->
                    GlassMenuItem(
                        row.key, row.label,
                        leading = { MenuMark(row, Modifier.graphicsLayer { scaleX = -1f }, Color(0xFF1747A8)) },
                        onClick = { menu.back() },
                    )
                },
            )
        }
    }

    AnchoredOverlay(
        expanded = open, trigger = trigger, modifier = modifier, dismissOnAnchorLoss = true,
        onDismissRequest = { reason ->
            val step = reason == GlassMenuDismissReason.Escape || reason == GlassMenuDismissReason.Back ||
                reason == GlassMenuDismissReason.Accessibility
            if (!step || !menu.back()) dismiss(reason)
        },
        onKeyEvent = { event ->
            val rows = latest.last()
            val down = event.type == KeyEventType.KeyDown
            val key = event.key
            if (!down) held.remove(key)
            when {
                event.isCtrlPressed || event.isMetaPressed || event.isAltPressed -> false
                key == Key.DirectionLeft || key == Key.DirectionRight -> {
                    if (down) {
                        if ((key == Key.DirectionLeft) == rtl) {
                            val row = rows.firstOrNull { it.key == menu.cursor.focused }
                            if (row is GlassSubmenu) menu.highlight(menu.path, row, openChild = true)
                        } else menu.back()
                    }
                    true
                }
                // A held activation must not run a newly focused child, or toggle a check repeatedly.
                down && (key == Key.Enter || key == Key.NumPadEnter || key == Key.Spacebar) && !held.add(key) -> true
                else -> menu.cursor.handleKey(
                    event, rows, clock.elapsedNow().inWholeMilliseconds, { activate(menu.path, it) }, dismiss,
                )
            }
        },
        onPosition = { viewport, panel -> capacity = submenuCapacity(viewport, panel, gap, rtl) },
        submenus = { keys ->
            for (depth in 1..columns) key(path.take(depth)) {
                SubmenuLayout(
                    anchors[depth - 1], anchors.getOrNull(depth - 2), keys,
                    onLost = { menu.returnTo(depth - 1) },
                ) { progress -> panel(depth, progress) }
            }
        },
    ) { progress -> panel(0, progress) }
}

@Composable
private fun <K : Any> MenuPanel(
    rows: List<GlassMenuEntry<K>>,
    focus: K?,
    progress: State<Float>,
    material: GlassMaterial,
    onBackendChanged: (GlassBackend) -> Unit,
    open: Boolean,
    child: SubmenuAnchor?,
    highlight: (GlassMenuEntry<K>, Boolean) -> Unit,
    activate: (K) -> Unit,
    collapse: () -> Unit,
    back: GlassMenuItem<K>?,
) {
    val radius = material.cornerRadius.takeIf { it.value > 0f }?.coerceAtMost(24.dp) ?: 0.dp
    val shape = RoundedCornerShape(radius)
    GlassSurface(
        modifier = Modifier.width(232.dp).background(Color(0xE6FFFFFF), shape),
        material = material, cornerRadius = radius, onBackendChanged = onBackendChanged,
    ) {
        val index = rows.indexOfFirst { it.key == focus }
        // Keep Escape and Back reachable when the focused item is disabled or removed and
        // there is no other enabled row to take focus.
        val fallback = remember { FocusRequester() }
        val empty = open && child == null && index < 0
        LaunchedEffect(empty) { if (empty) fallback.requestFocus() }
        Column(if (empty) Modifier.focusRequester(fallback).focusTarget() else Modifier) {
            if (back != null) {
                MenuRow(
                    back, focused = false, onFocus = {}, onClick = back.onClick,
                    modifier = Modifier.padding(horizontal = 6.dp).semantics {
                        collapse { back.onClick(); true }
                    },
                )
            }
            ConnectedList(rows, index, progress, shape, { it.key }) { position, row ->
                if (position > 0 && (row is GlassMenuGroup || (row is GlassMenuItem && row.separatorBefore))) {
                    Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        .height(1.dp).background(Color(0x33132441)))
                }
                if (row is GlassMenuGroup) {
                    BasicText(
                        row.label, Modifier.padding(horizontal = 14.dp, vertical = 6.dp).semantics { heading() },
                        style = TextStyle(color = Color(0xFF425578), fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    )
                } else {
                    val expanded = child != null && position == index
                    val anchor = if (child != null && expanded) {
                        DisposableEffect(child) { onDispose { child.bounds = null } }
                        Modifier.onGloballyPositioned { child.bounds = it.boundsInWindow().roundToIntRect() }
                    } else Modifier
                    val hover by rememberUpdatedState { highlight(row, true) }
                    MenuRow(
                        row, focused = position == index, requestFocus = position == index && !expanded,
                        onFocus = { highlight(row, false) }, onClick = { activate(row.key) },
                        modifier = anchor.pointerInput(row.key) {
                            // Only entering another enabled row changes branches. The gap, separator,
                            // child padding and synthetic exits never close a submenu.
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if ((event.type == PointerEventType.Move || event.type == PointerEventType.Enter) &&
                                        event.changes.any { it.type == PointerType.Mouse && !it.pressed }
                                    ) hover()
                                }
                            }
                        }.semantics {
                            when (row) {
                                is GlassMenuCheck -> toggleableState = ToggleableState(row.checked)
                                is GlassMenuRadio -> selected = row.selected
                                is GlassSubmenu -> if (expanded) collapse { collapse(); true }
                                    else if (row.enabled) expand { activate(row.key); true }
                                else -> Unit
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun MenuMark(item: GlassMenuEntry<*>, modifier: Modifier, ink: Color) {
    Canvas(modifier.size(18.dp)) {
        val stroke = 1.8.dp.toPx()
        val accent = Color(0xFF1747A8)
        when (item) {
            is GlassMenuCheck -> {
                val box = 15.dp.toPx()
                val start = Offset((size.width - box) * 0.5f, (size.height - box) * 0.5f)
                val corner = CornerRadius(4.dp.toPx())
                if (item.checked) {
                    drawRoundRect(accent, start, Size(box, box), corner)
                    val joint = Offset(size.width * 0.42f, size.height * 0.68f)
                    drawLine(Color.White, Offset(size.width * 0.25f, center.y), joint, stroke, StrokeCap.Round)
                    drawLine(Color.White, joint, Offset(size.width * 0.76f, size.height * 0.32f), stroke, StrokeCap.Round)
                } else drawRoundRect(ink, start, Size(box, box), corner, style = Stroke(1.3.dp.toPx()))
            }
            is GlassMenuRadio -> {
                drawCircle(if (item.selected) accent else ink, 7.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                if (item.selected) drawCircle(accent, 4.dp.toPx())
            }
            is GlassSubmenu -> {
                val dx = 2.5.dp.toPx() * if (layoutDirection == LayoutDirection.Ltr) 1 else -1
                val tip = Offset(center.x + dx, center.y)
                drawLine(ink, Offset(center.x - dx, 4.dp.toPx()), tip, stroke, StrokeCap.Round)
                drawLine(ink, Offset(center.x - dx, 14.dp.toPx()), tip, stroke, StrokeCap.Round)
            }
            else -> Unit
        }
    }
}
