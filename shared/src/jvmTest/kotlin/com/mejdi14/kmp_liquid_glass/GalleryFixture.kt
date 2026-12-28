package com.mejdi14.kmp_liquid_glass

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import java.io.File

internal fun ImageComposeScene.node(label: String, action: Boolean? = null): SemanticsNode =
    semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = true).single { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true &&
            (action == null || (SemanticsActions.OnClick in node.config) == action)
    }

internal fun ImageComposeScene.click(label: String) {
    val center = node(label, action = true).boundsInRoot.center
    sendPointerEvent(PointerEventType.Press, center)
    sendPointerEvent(PointerEventType.Release, center)
}

internal fun ImageComposeScene.frame(ms: Long, name: String? = null) {
    render(ms * 1_000_000L).use { image ->
        if (name != null) {
            val dir = File("build/reports/glass").apply { mkdirs() }
            checkNotNull(image.encodeToData()).use { File(dir, "$name.png").writeBytes(it.bytes) }
        }
    }
}
