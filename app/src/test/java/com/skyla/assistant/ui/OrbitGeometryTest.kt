package com.skyla.assistant.ui

import org.junit.Assert.*
import org.junit.Test

class OrbitGeometryTest {
    @Test fun completeRingsFitBetweenHeaderAndSelector() {
        for ((w, h) in listOf(650f to 1100f, 320f to 420f, 280f to 300f, 580f to 180f, 900f to 1400f)) {
            val g = OrbitGeometry.fit(w, h, 96f, 34f)
            val r = g.radius
            val front = maxOf(r * 1.16f, r + g.iconSize / 2)
            val mid = 0.26f * r + g.iconSize * 0.42f
            val bottom = 0.22f * r + g.iconSize * 0.35f
            assertTrue(front < w * 0.46f)
            assertTrue(g.centerY > front)
            assertTrue(g.centerY + front < g.middleY - mid)
            assertTrue(g.middleY + mid < g.lowerY - bottom)
            assertTrue(g.lowerY + bottom < h - 34f)
            assertTrue(g.coreDiameter + g.iconSize < 2f * r)
            assertEquals(g.centerY, g.y(-1f))
            assertEquals(g.lowerY, g.y(3f))
        }
    }

    @Test fun galaxyCoreGrowsWhileTheIconOrbitMovesInward() {
        val g = OrbitGeometry.fit(979f, 1600f, 146f, 96f)
        assertTrue(g.coreDiameter > 540f)
        assertTrue(g.radius < 380f)
        assertTrue(g.lowerY > 1320f)
        assertTrue(g.y(1.5f) in g.middleY..g.lowerY)
    }
}
