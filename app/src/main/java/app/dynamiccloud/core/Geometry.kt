package app.dynamiccloud.core

/**
 * Where the collapsed capsule sits on screen, in px. [windowShiftX] is how far the window had to
 * be moved to stay on screen, so the content can compensate and keep its absolute position.
 */
data class Geometry(
    val screenW: Int = 1440,
    val screenH: Int = 3200,
    val centerX: Int = 720,
    val top: Int = 40,
    val collapsedW: Int = 120,
    val collapsedH: Int = 120,
    val screenCornerPx: Int = 118,
    val windowShiftX: Int = 0,
)
