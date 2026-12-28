package com.mejdi14.liquidglass

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Ink = Color(0xFF14233D)
private val Muted = Color(0xFF31445C)
private val Accent = Color(0xFF17459D)
private val Caption = TextStyle(color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
private val Panel = RoundedCornerShape(22.dp)

/**
 * A single-line [GlassInput] with source filters and an inline, scrollable list of matches.
 * Hoist [state] for control of text, selection and IME composition. The caller provides a
 * localized [label], [strings] and pre-ranked [sources] in display order. Use stable source
 * keys and replace snapshots when they change. Equal labels and cross-source item keys are fine.
 *
 * Tap a chip while empty to restrict the next search to that source. Tap it again or press
 * Backspace in the empty field to restore all sources. Escape clears text first, then the
 * filter. Up and Down wrap without moving focus. Enter or the Search IME action invokes
 * [onSelect] with the source key and current match. Selection leaves [state] to the caller.
 *
 * Blank text and composing text start no work. Changing the query, replacing a provider,
 * removing a source, disabling the field or leaving composition cancels affected requests.
 * Only [GlassSearchSource.Provider] work is debounced. [GlassSearchSource.Supplied] updates
 * display immediately. Use [enabled] to disable editing and hide results.
 *
 * [modifier] wraps the entire control, 320 dp wide by default. Allow up to 336 dp for results.
 * [material] styles chips and results with a light veil for dark ink. [onBackendChanged]
 * reports the editor renderer during drawing. [LocalGlassPreferences] applies to all lenses.
 */
@Composable
public fun GlassSearch(
    state: TextFieldState,
    label: String,
    sources: List<GlassSearchSource>,
    strings: GlassSearchStrings,
    onSelect: (sourceKey: String, item: GlassSearchItem) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    material: GlassMaterial = GlassMaterial.Hybrid,
    onBackendChanged: (GlassBackend) -> Unit = {},
) {
    val snapshot = sources.toList()
    snapshot.checkSources()
    val focus = remember { FocusRequester() }
    var filter by remember(state) { mutableStateOf<String?>(null) }
    val active = filter?.takeIf { id -> snapshot.any { it.key == id } }
    val text = state.text.toString()
    val query = text.takeIf { enabled && it.isNotBlank() && state.composition == null }
    val rows = if (query == null) emptyList() else key(state, query) {
        searchRows(query, snapshot, active, strings)
    }
    val cursor = remember(state, query, active) { SearchCursor() }
    SideEffect {
        if (active == null) filter = null
        cursor.reconcile(rows)
    }
    val select: (SearchRow?) -> Unit = { row ->
        if (row?.item != null && state.composition == null && state.text.toString() == query) {
            onSelect(row.source.key, row.item)
        }
    }
    val tint = material.tint.takeOrElse { Color.Transparent }
    val frost = material.copy(tint = Color(0x91FFFFFF).compositeOver(tint))
    Column(modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassInput(
            state, label,
            Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent {
                enabled && searchKey(it, state, cursor, rows, active) { filter = null }
            },
            enabled = enabled,
            prefix = { SearchIcon() },
            clearLabel = strings.clear,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { select(rows.getOrNull(cursor.index(rows))) },
            onBackendChanged = onBackendChanged,
        )
        SearchContent(
            snapshot, active, text.isBlank(), enabled, frost, rows, cursor,
            onFilter = {
                filter = if (active == it) null else it
                focus.requestFocus()
            },
            onSelect = select,
        )
    }
}

@Composable
private fun searchRows(
    query: String,
    sources: List<GlassSearchSource>,
    filter: String?,
    strings: GlassSearchStrings,
): List<SearchRow> {
    val rows = mutableListOf<SearchRow>()
    // Keep the keyed groups adjacent. A conditional around each key can tie it to the old index.
    val visible = if (filter == null) sources else sources.filter { it.key == filter }
    visible.forEach { source ->
        key(source.key) {
            val answer = when (source) {
                is GlassSearchSource.Supplied -> source.forQuery(query)
                is GlassSearchSource.Provider -> {
                    // Independent lifetimes keep sibling edits and reordering from restarting work.
                    val request = remember(source.search, source.debounceMillis) { SearchRequest(query, source) }
                    LaunchedEffect(request) { request.load() }
                    request.results
                }
            }
            rows += remember(source, answer, strings) { source.rows(answer, strings) }
        }
    }
    return rows
}

private fun searchKey(
    event: KeyEvent,
    state: TextFieldState,
    cursor: SearchCursor,
    rows: List<SearchRow>,
    filter: String?,
    reset: () -> Unit,
): Boolean {
    if (state.composition != null || event.isAltPressed || event.isCtrlPressed ||
        event.isMetaPressed || event.isShiftPressed
    ) return false
    val down = event.type == KeyEventType.KeyDown
    when (event.key) {
        Key.DirectionDown, Key.DirectionUp -> {
            if (cursor.index(rows) < 0) return false
            if (down) cursor.move(rows, forward = event.key == Key.DirectionDown)
        }
        Key.Escape, Key.Backspace -> {
            if (state.text.isNotEmpty()) {
                if (event.key == Key.Backspace) return false
                if (down) state.clearText()
            } else if (filter == null) return false
            else if (down) reset()
        }
        else -> return false
    }
    return true
}

@Composable
private fun SearchIcon() {
    Canvas(Modifier.size(18.dp)) {
        val width = 2.dp.toPx()
        drawCircle(Muted, 6.dp.toPx(), Offset(7.dp.toPx(), 7.dp.toPx()), style = Stroke(width))
        drawLine(Muted, Offset(0.64f, 0.64f) * size.minDimension, Offset(0.94f, 0.94f) * size.minDimension,
            width, StrokeCap.Round)
    }
}

@Composable
private fun SearchContent(
    sources: List<GlassSearchSource>,
    filter: String?,
    empty: Boolean,
    enabled: Boolean,
    material: GlassMaterial,
    rows: List<SearchRow>,
    cursor: SearchCursor,
    onFilter: (String) -> Unit,
    onSelect: (SearchRow) -> Unit,
) {
    val open = rows.isNotEmpty()
    val still = !enabled || LocalGlassPreferences.current.reducedMotion
    // Start the empty chips tucked under the editor. Reversals use the same spring as opening.
    var arriving by remember { mutableStateOf(empty && !still) }
    if (arriving) LaunchedEffect(Unit) { arriving = false }
    val target = when {
        open -> 1f
        empty && !arriving -> 0f
        else -> 0.34f
    }
    val transition = if (still) null else updateTransition(target, label = "Search")
    val phase = transition?.animateFloat(
        transitionSpec = { spring(dampingRatio = 0.92f, stiffness = 330f, visibilityThreshold = 0.001f) },
        label = "Search expansion",
    ) { it } ?: rememberUpdatedState(if (open) 1f else 0f)
    val reveal = remember(phase) { derivedStateOf { ((phase.value - 0.34f) / 0.66f).coerceIn(0f, 1f) } }
    val moving = transition != null && (transition.isRunning || transition.currentState != target)
    val exposed by remember(phase) { derivedStateOf { phase.value < 0.18f } }
    val showPanel by remember(reveal) { derivedStateOf { reveal.value > 0f } }
    Box(Modifier.fillMaxWidth()) {
        if (empty || moving && open) {
            FlowRow(
                if (empty && exposed) Modifier else Modifier.clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sources.forEachIndexed { index, source ->
                    key(source.key) {
                        val chosen = filter == source.key
                        GlassButton(
                            onClick = { onFilter(source.key) },
                            modifier = Modifier.semantics { selected = chosen }.graphicsLayer {
                                val merge = (phase.value * (3f + index.coerceAtMost(4) * 0.4f))
                                    .coerceIn(0f, 1f)
                                translationY = -size.height * 0.76f * merge
                                scaleX = 1f - 0.45f * merge
                                scaleY = scaleX
                                alpha = 1f - merge
                            },
                            enabled = enabled && empty && exposed,
                            material = if (chosen) material.copy(tint = Accent) else material,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            BasicText(
                                source.label,
                                style = Caption.copy(
                                    color = if (chosen) Color.White else Ink,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }
        }
        if (open || showPanel) {
            SearchPanel(rows, cursor, reveal, material, onSelect)
        }
    }
}

@Composable
private fun SearchPanel(
    rows: List<SearchRow>,
    cursor: SearchCursor,
    reveal: State<Float>,
    material: GlassMaterial,
    onSelect: (SearchRow) -> Unit,
) {
    // Keep only the measured glass on exit. Requests, old labels and actions disappear at once.
    var lastHeight by remember { mutableIntStateOf(0) }
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        material = material,
        cornerRadius = 22.dp,
    ) {
        Box(Modifier.fillMaxWidth().clip(Panel).layout { measurable, constraints ->
            val list = measurable.measure(constraints)
            if (rows.isNotEmpty()) lastHeight = list.height
            val height = constraints.constrainHeight((lastHeight * reveal.value).roundToInt())
            layout(list.width, height) { list.placeRelative(0, 0) }
        }) {
            if (rows.isNotEmpty()) key(cursor) {
                val highlighted = cursor.index(rows)
                ConnectedList(
                    rows, if (cursor.chosen == null) -1 else highlighted, reveal, Panel, { it.id },
                ) { index, row ->
                    if (row.first) {
                        BasicText(
                            row.source.label, Modifier.semantics { heading() }
                                .padding(start = 14.dp, top = 6.dp, end = 14.dp, bottom = 3.dp),
                            style = Caption.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    if (row.item == null) {
                        BasicText(
                            checkNotNull(row.status),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                            style = TextStyle(color = Ink, fontSize = 15.sp),
                        )
                    } else {
                        SearchMatch(row.source.label, row.item, highlighted == index) { onSelect(row) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchMatch(group: String, item: GlassSearchItem, active: Boolean, onSelect: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val interactions = rememberGlassInteractions(source, enabled = true)
    val background = when {
        interactions.press != null -> Color(0xFFBDD4FF)
        interactions.hovered -> Color(0xFFD8E8FF)
        active -> Color(0xFFE0EAFF)
        else -> Color.Transparent
    }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(background, RoundedCornerShape(16.dp))
            .focusProperties { canFocus = false }
            .clickable(source, indication = null, role = Role.Button, onClick = onSelect)
            .semantics {
                selected = active
                stateDescription = group
                if (active) liveRegion = LiveRegionMode.Polite
            }.padding(horizontal = 14.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(item.label, style = TextStyle(
            color = if (active) Accent else Ink, fontWeight = FontWeight.Medium, fontSize = 15.sp,
        ))
        item.description?.let { BasicText(it, style = Caption) }
    }
}
