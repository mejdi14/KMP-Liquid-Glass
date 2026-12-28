package com.mejdi14.liquidglass

/** One ranked match. [key] identifies it within a source, independently of its localized [label]. */
public data class GlassSearchItem(
    public val key: String,
    public val label: String,
    /** Optional second line, for example a path or a destination. */
    public val description: String? = null,
) {
    init {
        require(key.isNotBlank() && label.isNotBlank()) { "Search items need a key and label" }
    }
}

/** Localized controls and per-source messages. Exception details are never shown to the user. */
public data class GlassSearchStrings(
    /** Accessible name of the clear button. */
    public val clear: String,
    /** Shown while waiting for a source, including its debounce interval. */
    public val loading: String,
    /** Shown for a successful response with no matches. */
    public val empty: String,
    /** Shown when a source fails. */
    public val error: String,
) {
    init {
        require(listOf(clear, loading, empty, error).none { it.isBlank() }) { "Supply localized search strings" }
    }
}

/** The current answer from one source. Other sources can still be pending or usable. */
public sealed interface GlassSearchResults {
    /** Waiting for this query's answer. */
    public data object Loading : GlassSearchResults

    /** The source could not answer this query. */
    public data object Error : GlassSearchResults

    /** A snapshot in display order. Use an empty list for no matches and unique keys for ties. */
    public data class Ready(public val items: List<GlassSearchItem>) : GlassSearchResults {
        init {
            require(items.distinctBy { it.key }.size == items.size) { "Duplicate search item key within a source" }
        }
    }
}

/** One independently searchable group. Replace snapshots when their contents change. */
public sealed interface GlassSearchSource {
    /** Stable, unique source identity across edits, reordering and localization. */
    public val key: String

    /** Localized chip and section name. */
    public val label: String

    /**
     * Caller-managed [results] for the exact [query]. A mismatch shows loading immediately.
     * The owner controls cancellation and freshness for repeated identical queries in this mode.
     */
    public data class Supplied(
        override val key: String,
        override val label: String,
        public val query: String,
        public val results: GlassSearchResults,
    ) : GlassSearchSource

    /**
     * Runs [search] after [debounceMillis] (180 ms by default, zero for immediate work).
     * Return matches in display order. Exceptions show the localized error for this source.
     * Use cancellable suspension and move blocking work off the UI dispatcher in the provider.
     * Keep the function stable for the lifetime of a data source. Replacing it restarts work.
     */
    public data class Provider(
        override val key: String,
        override val label: String,
        public val debounceMillis: Long = 180L,
        public val search: suspend (query: String) -> List<GlassSearchItem>,
    ) : GlassSearchSource {
        init {
            require(debounceMillis >= 0L) { "Search debounce cannot be negative" }
        }
    }
}
