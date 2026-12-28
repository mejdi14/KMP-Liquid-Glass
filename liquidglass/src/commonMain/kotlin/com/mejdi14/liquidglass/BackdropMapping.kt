package com.mejdi14.liquidglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.unit.IntSize

/**
 * Source origin and basis vectors in lens-local physical pixels. The visible lens starts at
 * (0, 0), or (padding, padding) within the replay layer. Only [sourceBounds] is intersected
 * with the recording. The rest of [inputSize] stays transparent for edge samples.
 */
internal data class BackdropMapping(
    val origin: Offset,
    val xUnit: Offset,
    val yUnit: Offset,
    val padding: Int,
    val inputSize: IntSize,
    val sourceBounds: Rect,
) {
    fun sourceAt(local: Offset): Offset = inverse(local - origin, xUnit, yUnit)
}

internal fun backdropMapping(
    origin: Offset,
    xUnit: Offset,
    yUnit: Offset,
    lensSize: IntSize,
    sourceSize: IntSize,
    padding: Int,
): BackdropMapping? {
    if (lensSize.width <= 0 || lensSize.height <= 0 || sourceSize.width <= 0 || sourceSize.height <= 0) return null
    if (padding < 0 || padding > (Int.MAX_VALUE - maxOf(lensSize.width, lensSize.height)) / 2) return null
    if (!origin.isFinite || !xUnit.isFinite || !yUnit.isFinite || xUnit.cross(yUnit) == 0.0) return null

    val start = (-padding).toFloat()
    val right = (lensSize.width + padding).toFloat()
    val bottom = (lensSize.height + padding).toFloat()
    fun corner(x: Float, y: Float) = inverse(Offset(x, y) - origin, xUnit, yUnit)

    // Rotation or shear can put either extremum on an off-diagonal corner.
    val a = corner(start, start)
    val b = corner(right, start)
    val c = corner(start, bottom)
    val d = corner(right, bottom)
    if (!a.isFinite || !b.isFinite || !c.isFinite || !d.isFinite) return null
    val bounds = Rect(
        minOf(minOf(a.x, b.x), minOf(c.x, d.x)).coerceAtLeast(0f),
        minOf(minOf(a.y, b.y), minOf(c.y, d.y)).coerceAtLeast(0f),
        maxOf(maxOf(a.x, b.x), maxOf(c.x, d.x)).coerceAtMost(sourceSize.width.toFloat()),
        maxOf(maxOf(a.y, b.y), maxOf(c.y, d.y)).coerceAtMost(sourceSize.height.toFloat()),
    )
    if (bounds.isEmpty) return null
    val inputSize = IntSize(lensSize.width + 2 * padding, lensSize.height + 2 * padding)
    return BackdropMapping(origin, xUnit, yUnit, padding, inputSize, bounds)
}

// Use double precision for the determinant so small but invertible scales survive.
private fun Offset.cross(other: Offset): Double = x.toDouble() * other.y - y.toDouble() * other.x

private fun inverse(delta: Offset, xUnit: Offset, yUnit: Offset): Offset {
    val determinant = xUnit.cross(yUnit)
    return Offset((delta.cross(yUnit) / determinant).toFloat(), (xUnit.cross(delta) / determinant).toFloat())
}
