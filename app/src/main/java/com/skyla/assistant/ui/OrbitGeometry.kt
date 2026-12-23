package com.skyla.assistant.ui

/** Pixel bounds shared by the painted rings, app icons and gesture targets. */
internal data class OrbitGeometry(
    val radius: Float,
    val centerY: Float,
    val middleY: Float,
    val lowerY: Float,
    val coreDiameter: Float,
    val iconSize: Float
) {
    fun y(layer: Float): Float = when {
        layer <= 0f -> centerY
        layer < 1f -> centerY + (middleY - centerY) * layer
        layer < 2f -> middleY + (lowerY - middleY) * (layer - 1f)
        else -> lowerY
    }

    companion object {
        fun fit(width: Float, height: Float, icon: Float, labels: Float): OrbitGeometry {
            val available = (height - labels).coerceAtLeast(0f)
            // Reserve the entire icon at both ends of each ellipse, including during rotation.
            val r = minOf(width * 0.38f, available / 4.15f).coerceAtLeast(0f)
            val iconSize = minOf(icon, r * 0.39f)
            val front = maxOf(r * 1.16f, r + iconSize / 2f)
            val middle = r * 0.26f + iconSize * 0.42f
            val lower = r * 0.22f + iconSize * 0.35f
            val gap = (available - 2f * (front + middle + lower)).coerceAtLeast(0f) / 4f
            val center = gap + front
            val middleY = center + front + gap + middle
            return OrbitGeometry(r, center, middleY, available - gap - lower, r * 1.55f, iconSize)
        }
    }
}
