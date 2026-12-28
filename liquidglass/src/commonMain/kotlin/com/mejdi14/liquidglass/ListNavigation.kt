package com.mejdi14.liquidglass

/** Cursor movement shared by choices and commands. No ownership of selection or visibility. */
internal class ListNavigation {
    private var prefix = ""
    private var lastTyped = 0L

    fun reset() {
        prefix = ""
    }

    fun move(index: Int, count: Int, forward: Boolean, edge: Boolean, enabled: (Int) -> Boolean): Int? {
        reset()
        val start = if (edge || index < 0) {
            if (forward) -1 else count
        } else index
        for (step in 1..count) {
            val next = (start + if (forward) step else -step).mod(count)
            if (enabled(next)) return next
        }
        return null
    }

    /** Repeating a letter cycles matches. Longer prefixes try the current match first. */
    fun match(index: Int, count: Int, letter: Char, millis: Long, label: (Int) -> String?): Int? {
        if (letter.isISOControl() || letter.isWhitespace()) return null
        val char = letter.lowercaseChar()
        if (millis - lastTyped !in 0L..600L || prefix.singleOrNull() == char) reset()
        lastTyped = millis
        prefix += char
        val start = index + if (prefix.length == 1) 1 else 0
        for (step in 0 until count) {
            val next = (start + step).mod(count)
            if (label(next)?.trimStart()?.startsWith(prefix, ignoreCase = true) == true) return next
        }
        return null
    }
}
