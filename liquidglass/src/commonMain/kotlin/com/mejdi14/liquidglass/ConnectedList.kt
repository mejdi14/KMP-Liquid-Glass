package com.mejdi14.liquidglass

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Bound the list to its host, reveal the active row and stagger only visible children. */
@Composable
internal fun <T> ConnectedList(
    rows: List<T>,
    index: Int,
    progress: State<Float>,
    shape: RoundedCornerShape,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    content: @Composable (position: Int, row: T) -> Unit,
) {
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = index.coerceAtLeast(0))
    LaunchedEffect(rows.size, index) {
        if (index < 0) return@LaunchedEffect
        val layout = scroll.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
        val end = layout.viewportEndOffset - layout.afterContentPadding
        if (item == null || item.offset < 0 || item.size > end) {
            scroll.scrollToItem(index)
        } else if (item.offset + item.size > end) {
            scroll.scrollBy((item.offset + item.size - end).toFloat())
        }
    }
    LazyColumn(
        modifier.fillMaxWidth().heightIn(max = 336.dp).clip(shape),
        state = scroll, contentPadding = PaddingValues(6.dp),
    ) {
        itemsIndexed(rows, key = { _, row -> key(row) }) { position, row ->
            Column(Modifier.graphicsLayer {
                val stagger = (position - scroll.firstVisibleItemIndex).coerceIn(0, 7) * 0.035f
                alpha = ((progress.value - 0.4f - stagger) / 0.35f).coerceIn(0f, 1f)
                translationY = 6.dp.toPx() * (1f - alpha)
            }) {
                content(position, row)
            }
        }
    }
}
