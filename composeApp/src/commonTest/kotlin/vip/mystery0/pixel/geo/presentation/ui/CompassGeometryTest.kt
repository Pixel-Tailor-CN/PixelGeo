package vip.mystery0.pixel.geo.presentation.ui

import androidx.compose.ui.geometry.Offset
import kotlin.test.*
import vip.mystery0.pixel.geo.domain.model.Attitude

class CompassGeometryTest {
    @Test fun diagonalBubbleNeverEscapesAndPreservesDirection() {
        for (diameter in listOf(190f, 240f, 320f, 420f)) {
            val radius = diameter / 2f
            val offset = bubbleOffset(radius, Attitude(90f, -180f))
            assertTrue(offset.getDistance() + radius * .061f < radius * .239f)
            assertEquals(-2f, offset.x / offset.y, .0001f)
            assertEquals(Offset.Zero, bubbleOffset(radius, Attitude(0f, 0f)))
        }
    }

    @Test fun labelsStayBetweenTicksAndTargetEvenWithOversizedFonts() {
        for (radius in listOf(95f, 160f, 210f)) {
            for (angle in 0 until 360) {
                val anchor = radial(angle.toFloat(), .755f * radius)
                val half = Offset(32f, 20f)
                val scale = labelScale(radius, half, number = true)
                assertTrue(scale > 0f && scale <= 1f)
                for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                    val corner = anchor + Offset(sx * half.x, sy * half.y) * scale
                    assertTrue(corner.getDistance() < radius * .865f)
                    assertTrue(corner.getDistance() > radius * .665f)
                }
            }
        }
    }
}
