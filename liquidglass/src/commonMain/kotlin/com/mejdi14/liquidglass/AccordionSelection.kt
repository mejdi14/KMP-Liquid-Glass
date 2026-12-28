package com.mejdi14.liquidglass

/** Resolve the caller's snapshot once. Only user actions propose a new set. */
internal class AccordionSelection<K : Any>(
    items: List<GlassAccordionItem<K>>,
    requested: Set<K>,
    private val allowMultiple: Boolean,
    private val collapsible: Boolean,
) {
    private val byKey = items.associateBy { it.key }
    val expanded: Set<K>

    init {
        require(byKey.size == items.size) { "GlassAccordion needs unique keys" }
        val visible = mutableSetOf<K>()
        for (item in items) {
            if (item.key !in requested) continue
            visible += item.key
            if (!allowMultiple) break
        }
        if (!collapsible && visible.isEmpty()) {
            items.firstOrNull { it.enabled }?.let { visible += it.key }
        }
        expanded = visible
    }

    fun canToggle(key: K): Boolean = byKey[key]?.enabled == true &&
        (key !in expanded || collapsible || expanded.size > 1)

    fun toggle(key: K): Set<K>? = when {
        !canToggle(key) -> null
        key in expanded -> expanded - key
        allowMultiple -> expanded + key
        else -> setOf(key)
    }
}
