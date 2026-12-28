package com.mejdi14.liquidglass

import android.os.Build

internal actual fun platformShaderCandidate(): GlassShaderCandidate? =
    androidShaderCandidate(Build.VERSION.SDK_INT)

internal actual val exposeInputErrorCaption: Boolean = false
