package com.mejdi14.liquidglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.TimeSource

/**
 * One option in [GlassSelect]. Supply a unique stable [key] and a localized [label].
 * Use keys supported by the platform lazy list (on Android, saveable in a Bundle).
 * Consecutive rows with the same non-null [group] share a heading. A row with [enabled]
 * set to false can still display a committed value.
 */
public data class GlassSelectOption<K : Any>(
    public val key: K,
    public val label: String,
    public val enabled: Boolean = true,
    public val group: String? = null,
)

private val SelectFrost = GlassMaterial.Frosted.copy(tint = Color(0xB0FFFFFF))
private val Ink = Color(0xFF132441)
private val Muted = Color(0xFF414F64)
private val Accent = Color(0xFF1747A8)
private val Label = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)

/**
 * A single choice controlled by [selectedKey]. A null or missing key shows [placeholder].
 * Only activating a different enabled option calls [onSelectionChange]. Update [selectedKey]
 * to accept it. Empty [options], no enabled choices or [enabled] set to false disable the trigger.
 *
 * Apply [modifier] to the trigger. Install [GlassOverlayHost] around the screen for same-root
 * backdrop sampling. [material] defaults to a light frost for dark ink. [onBackendChanged]
 * reports the list renderer during drawing. The panel matches the 232 dp default trigger width
 * or its measured width when customized. It flips above when needed and scrolls up to 336 dp.
 *
 * The enabled selection opens highlighted, otherwise the first enabled option. Up and Down
 * wrap, Home and End jump, and typing a label prefix moves focus without changing the selection.
 * Enter and Space activate. Escape, Tab, Back and outside presses dismiss. A new [selectedKey]
 * takes precedence over navigation. Reordering preserves the highlighted key when available.
 */
@Composable
public fun <K : Any> GlassSelect(
    options: List<GlassSelectOption<K>>,
    selectedKey: K?,
    onSelectionChange: (K) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    material: GlassMaterial = SelectFrost,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val snapshot = options.toList()
    val choices = remember(snapshot, selectedKey) { SelectChoices(snapshot, selectedKey) }
    val interactive = enabled && choices.first != null
    val navigation = remember(interactive) { SelectNavigation<K>() }
    SideEffect { navigation.reconcile(choices) }
    val expanded by remember(navigation) { derivedStateOf { navigation.highlighted != null } }
    val clock = remember { TimeSource.Monotonic.markNow() }
    val open = { if (interactive) navigation.open(choices) }
    val activate: (K?) -> Unit = { key: K? -> navigation.activate(choices, key)?.let(onSelectionChange) }
    val keys = { event: KeyEvent ->
        interactive && navigation.handleKey(event, choices, clock.elapsedNow().inWholeMilliseconds, activate)
    }
    AnchoredOverlay(
        expanded = expanded,
        onDismissRequest = { navigation.dismiss() },
        modifier = modifier.width(232.dp),
        connection = ConnectedPanel(material.tint.takeOrElse { Color.White }, keys, open),
        trigger = {
            SelectTrigger(
                choices.selected?.label ?: placeholder, choices.selected == null, interactive,
                expanded, material, keys, open,
            )
        },
    ) { progress ->
        // Outside a clipped source (or with replay off), keep underlying controls from showing
        // through the labels. Opaque samples inside the backdrop replace this backing entirely.
        val radius = material.cornerRadius.takeIf { it.value > 0f }?.coerceAtMost(24.dp) ?: 0.dp
        val shape = RoundedCornerShape(radius)
        GlassSurface(
            modifier = Modifier.background(Color(0xE6FFFFFF), shape),
            material = material, cornerRadius = radius, onBackendChanged = onBackendChanged,
        ) {
            SelectList(choices, navigation.highlighted, progress, shape, activate)
        }
    }
}

private fun <K : Any> SelectNavigation<K>.handleKey(
    event: KeyEvent,
    choices: SelectChoices<K>,
    millis: Long,
    activate: (K?) -> Unit,
): Boolean {
    if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
    val down = event.type == KeyEventType.KeyDown
    when (event.key) {
        Key.DirectionDown, Key.DirectionUp -> if (down) {
            val forward = event.key == Key.DirectionDown
            if (highlighted == null) open(choices, last = !forward) else move(choices, forward)
        }
        Key.MoveHome, Key.MoveEnd -> {
            if (highlighted == null) return false
            if (down) move(choices, forward = event.key == Key.MoveHome, edge = true)
        }
        Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
            if (highlighted == null) return false // Foundation opens the trigger on release.
            if (down) activate(highlighted)
        }
        Key.Tab -> {
            if (highlighted == null) return false
            if (down) dismiss()
        }
        else -> {
            val code = event.utf16CodePoint
            if (code !in 1..0xFFFD || code.toChar().isISOControl() || code.toChar().isWhitespace()) return false
            if (down) {
                if (highlighted == null) open(choices)
                type(choices, code.toChar(), millis)
            }
        }
    }
    return true
}

@Composable
private fun <K : Any> SelectList(
    choices: SelectChoices<K>,
    highlighted: K?,
    progress: State<Float>,
    shape: RoundedCornerShape,
    activate: (K?) -> Unit,
) {
    val rows = choices.options
    val index = choices.indexOf(highlighted)
    ConnectedList(rows, index, progress, shape, { it.key }, Modifier.selectableGroup()) { position, row ->
        if (row.group != null && rows.getOrNull(position - 1)?.group != row.group) {
            BasicText(
                row.group,
                Modifier.semantics { heading() }.padding(start = 14.dp, top = 10.dp, bottom = 4.dp),
                style = Label.copy(fontSize = 12.sp, color = Muted, fontWeight = FontWeight.SemiBold),
            )
        }
        SelectRow(row, choices.selectedKey == row.key, highlighted == row.key) { activate(row.key) }
    }
}

@Composable
private fun SelectTrigger(
    text: String,
    empty: Boolean,
    enabled: Boolean,
    expanded: Boolean,
    material: GlassMaterial,
    keys: (KeyEvent) -> Boolean,
    onOpen: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled)
    val color = if (enabled && !empty) Ink else Muted
    GlassSurface(
        modifier = Modifier.fillMaxWidth()
            .onPreviewKeyEvent(keys)
            .semantics {
                if (enabled && !expanded) expand {
                    onOpen()
                    true
                }
            }
            .clickable(source, indication = null, enabled = enabled, role = Role.DropdownList, onClick = onOpen)
            .glassFocusRing(interactions),
        material = material,
        cornerRadius = Dp.Infinity,
        press = {
            when {
                interactions.press != null -> GlassPress(interactions.position)
                interactions.hovered -> GlassPress(progress = 0.35f)
                else -> null
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text, Modifier.weight(1f), style = Label.copy(color = color),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Canvas(Modifier.size(16.dp)) {
                val rise = if (expanded) -2.5.dp.toPx() else 2.5.dp.toPx()
                val tip = Offset(center.x, center.y + rise)
                val stroke = 2.dp.toPx()
                drawLine(color, Offset(stroke, center.y - rise), tip, stroke, StrokeCap.Round)
                drawLine(color, Offset(size.width - stroke, center.y - rise), tip, stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SelectRow(option: GlassSelectOption<*>, selected: Boolean, highlighted: Boolean, onClick: () -> Unit) {
    val color = if (option.enabled) Ink else Muted
    val shape = RoundedCornerShape(16.dp)
    val focus = remember { FocusRequester() }
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, option.enabled)
    LaunchedEffect(highlighted) { if (highlighted) focus.requestFocus() }
    val background = when {
        interactions.press != null -> Color(0xFFC6DAFF)
        highlighted -> Color(0xFFE0EAFF)
        interactions.hovered -> Color(0x99FFFFFF)
        else -> Color.Transparent
    }
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(background)
            .then(if (highlighted) Modifier.border(1.5.dp, Accent, shape) else Modifier)
            .focusRequester(focus)
            .selectable(
                selected, source, indication = null, enabled = option.enabled,
                role = Role.RadioButton, onClick = onClick,
            )
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(option.label, Modifier.weight(1f), style = Label.copy(color = color))
        if (!option.enabled && !selected) Canvas(Modifier.size(18.dp)) {
            drawLine(
                Muted, Offset(4.dp.toPx(), center.y), Offset(size.width - 4.dp.toPx(), center.y),
                1.5.dp.toPx(), StrokeCap.Round,
            )
        }
        if (selected) Canvas(Modifier.size(18.dp)) {
            val joint = Offset(size.width * 0.39f, size.height * 0.74f)
            drawLine(Accent, Offset(size.width * 0.1f, center.y), joint, 2.dp.toPx(), StrokeCap.Round)
            drawLine(Accent, joint, Offset(size.width * 0.9f, size.height * 0.23f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
