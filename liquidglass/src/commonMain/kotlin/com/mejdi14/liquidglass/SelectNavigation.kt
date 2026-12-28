package com.mejdi14.liquidglass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A snapshot of caller-owned data. Labels need not be unique. */
internal class SelectChoices<K : Any>(
    val options: List<GlassSelectOption<K>>,
    val selectedKey: K?,
) {
    private val indices = options.indices.associateBy { options[it].key }
    init {
        require(indices.size == options.size) { "GlassSelect needs unique keys" }
    }

    val selected = options.getOrNull(indexOf(selectedKey))
    val first = options.firstOrNull { it.enabled }
    fun indexOf(key: K?): Int = indices[key] ?: -1
    fun enabled(key: K?): Boolean = options.getOrNull(indexOf(key))?.enabled == true
}

/** A null highlight means closed. Only activation can return a change to the caller. */
internal class SelectNavigation<K : Any> {
    var highlighted by mutableStateOf<K?>(null)
        private set
    private var initialSelection: K? = null
    private val navigation = ListNavigation()

    fun open(choices: SelectChoices<K>, last: Boolean = false) {
        navigation.reset()
        initialSelection = choices.selectedKey
        highlighted = choices.selected?.takeIf { it.enabled }?.key
            ?: (if (last) choices.options.lastOrNull { it.enabled } else choices.first)?.key
    }

    fun reconcile(choices: SelectChoices<K>) {
        if (highlighted != null && (choices.selectedKey != initialSelection || !choices.enabled(highlighted))) {
            open(choices)
        }
    }

    fun dismiss() {
        highlighted = null
        navigation.reset()
    }

    fun activate(choices: SelectChoices<K>, key: K?): K? {
        if (highlighted == null || !choices.enabled(key)) return null
        dismiss()
        return key?.takeUnless { it == choices.selectedKey }
    }

    fun move(choices: SelectChoices<K>, forward: Boolean, edge: Boolean = false) {
        val current = highlighted ?: return
        val rows = choices.options
        val next = navigation.move(choices.indexOf(current), rows.size, forward, edge) { rows[it].enabled }
        if (next != null) highlighted = rows[next].key
    }

    fun type(choices: SelectChoices<K>, letter: Char, nowMillis: Long) {
        val current = highlighted ?: return
        val rows = choices.options
        val next = navigation.match(choices.indexOf(current), rows.size, letter, nowMillis) {
            rows[it].takeIf { row -> row.enabled }?.label
        }
        if (next != null) highlighted = rows[next].key
    }
}
