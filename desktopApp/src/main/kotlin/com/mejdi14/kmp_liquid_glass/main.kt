package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "KMPLiquidGlass",
    ) {
        App()
    }
}
