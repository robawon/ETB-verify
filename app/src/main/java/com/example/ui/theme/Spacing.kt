package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Strict 8pt spacing grid (4pt allowed for tight internal gaps only).
 */
object AppSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 40.dp
    val xxxl = 48.dp
}

/**
 * Unified corner-radius family — one coherent geometric language app-wide.
 */
object AppRadius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val pill = 999.dp

    val smallShape = RoundedCornerShape(sm)
    val mediumShape = RoundedCornerShape(md)
    val largeShape = RoundedCornerShape(lg)
    val pillShape = RoundedCornerShape(pill)
}

/**
 * Restrained motion system: 150–250ms ease-out only, never bouncy or distracting.
 */
object AppMotion {
    const val FAST_MS = 150
    const val STANDARD_MS = 220
    val EaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
}
