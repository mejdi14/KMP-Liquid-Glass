package com.mejdi14.liquidglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalAccessibilityManager
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

internal interface ToastClock {
    fun nowMillis(): Long
    suspend fun sleep(millis: Long)
}

private object MonotonicClock : ToastClock {
    private val origin = TimeSource.Monotonic.markNow()
    override fun nowMillis() = origin.elapsedNow().inWholeMilliseconds
    override suspend fun sleep(millis: Long) = delay(millis)
}

internal val LocalToastClock = staticCompositionLocalOf<ToastClock> { MonotonicClock }

private class Budget(var remaining: Long)

@Composable
internal fun ToastTimeout(state: GlassToastState, entry: ToastEntry, paused: Boolean) {
    if (entry.pending || entry.durationMillis == Long.MAX_VALUE) return
    val accessibility = LocalAccessibilityManager.current
    // Even a message without an optional action has a dismiss button.
    val timeout = accessibility?.calculateRecommendedTimeoutMillis(
        entry.durationMillis, containsIcons = true, containsText = true, containsControls = true,
    )?.coerceAtLeast(entry.durationMillis) ?: entry.durationMillis
    if (timeout == Long.MAX_VALUE) return

    val clock = LocalToastClock.current
    val budget = remember(entry, timeout, clock) { Budget(timeout) }
    // One cancellable sleep, no frame polling. Keep the budget while covered or paused.
    if (!paused) LaunchedEffect(budget) {
        val start = clock.nowMillis()
        try {
            clock.sleep(budget.remaining)
            state.remove(entry)
        } finally {
            budget.remaining = (budget.remaining - (clock.nowMillis() - start)).coerceAtLeast(0)
        }
    }
}
