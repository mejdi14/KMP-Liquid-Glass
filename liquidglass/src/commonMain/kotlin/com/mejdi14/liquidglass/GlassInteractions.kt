package com.mejdi14.liquidglass

import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** Follow Foundation's gesture ownership. A late release must never clear a newer press. */
internal class GlassInteractions {
    var press by mutableStateOf<PressInteraction.Press?>(null)
        private set
    var position by mutableStateOf(Offset.Unspecified)
        private set
    private var hover by mutableStateOf<HoverInteraction.Enter?>(null)
    private var focus by mutableStateOf<FocusInteraction.Focus?>(null)

    val hovered get() = hover != null
    val focused get() = focus != null

    fun accept(event: Interaction) {
        when (event) {
            is PressInteraction.Press -> {
                position = event.pressPosition
                press = event
            }
            // Keep the last location until the return spring comes to rest.
            is PressInteraction.Release -> if (press === event.press) press = null
            is PressInteraction.Cancel -> if (press === event.press) press = null
            is HoverInteraction.Enter -> hover = event
            is HoverInteraction.Exit -> if (hover === event.enter) hover = null
            is FocusInteraction.Focus -> focus = event
            is FocusInteraction.Unfocus -> if (focus === event.focus) focus = null
        }
    }
}

@Composable
internal fun rememberGlassInteractions(source: InteractionSource, enabled: Boolean): GlassInteractions {
    val interactions = remember(source, enabled) { GlassInteractions() }
    if (enabled) {
        LaunchedEffect(interactions) { source.interactions.collect(interactions::accept) }
    }
    return interactions
}
