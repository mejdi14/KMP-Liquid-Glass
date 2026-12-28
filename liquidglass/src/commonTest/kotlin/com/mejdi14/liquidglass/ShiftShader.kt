package com.mejdi14.liquidglass

/** Positive shift samples the cell to the right in local physical pixels. */
internal const val ShiftShader = """
    uniform shader backdrop;
    uniform float shiftPx;
    half4 main(float2 p) {
        return backdrop.eval(p + float2(shiftPx, 0.0));
    }
"""
