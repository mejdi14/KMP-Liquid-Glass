package com.mejdi14.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** One generation owns one answer slot. Even a repeated query gets a new slot after a change. */
internal class SearchRequest(
    private val query: String,
    private val provider: GlassSearchSource.Provider,
) {
    var results by mutableStateOf<GlassSearchResults>(GlassSearchResults.Loading)
        private set

    suspend fun load() {
        delay(provider.debounceMillis)
        currentCoroutineContext().ensureActive()
        val answer = try {
            GlassSearchResults.Ready(provider.search(query).toList())
        } catch (_: Exception) {
            GlassSearchResults.Error
        }
        // A provider can catch cancellation or use a non-cancellable network bridge.
        currentCoroutineContext().ensureActive()
        results = answer
    }
}

internal fun GlassSearchSource.Supplied.forQuery(text: String): GlassSearchResults =
    if (query == text) results else GlassSearchResults.Loading

internal fun List<GlassSearchSource>.checkSources() {
    require(all { it.key.isNotBlank() && it.label.isNotBlank() }) { "Search sources need a key and label" }
    require(distinctBy { it.key }.size == size) { "Duplicate search source key" }
}

/** A status occupies one non-selectable row. The first match carries its group's heading. */
internal data class SearchRow(
    val source: GlassSearchSource,
    val item: GlassSearchItem?,
    val first: Boolean,
    val status: String? = null,
) {
    // Length prefix separates arbitrary user keys. An empty item key is reserved for status.
    val id = "${source.key.length}:${source.key}${item?.key.orEmpty()}"
}

internal fun GlassSearchSource.rows(results: GlassSearchResults, strings: GlassSearchStrings): List<SearchRow> {
    val message = when (results) {
        GlassSearchResults.Loading -> strings.loading
        GlassSearchResults.Error -> strings.error
        is GlassSearchResults.Ready -> {
            if (results.items.isNotEmpty()) return results.items.mapIndexed { index, item ->
                SearchRow(this, item, first = index == 0)
            }
            strings.empty
        }
    }
    return listOf(SearchRow(this, null, first = true, status = message))
}

/** Follow the best available answer until the user deliberately moves to a particular match. */
internal class SearchCursor {
    private val navigation = ListNavigation()
    var chosen by mutableStateOf<String?>(null)
        private set

    fun index(rows: List<SearchRow>): Int {
        val explicit = rows.indexOfFirst { it.id == chosen }
        return if (explicit >= 0) explicit else rows.indexOfFirst { it.item != null }
    }

    fun move(rows: List<SearchRow>, forward: Boolean) {
        val next = navigation.move(index(rows), rows.size, forward, edge = false) { rows[it].item != null }
        chosen = next?.let { rows[it].id }
    }

    fun reconcile(rows: List<SearchRow>) {
        if (chosen != null && rows.none { it.id == chosen }) chosen = null
    }
}
