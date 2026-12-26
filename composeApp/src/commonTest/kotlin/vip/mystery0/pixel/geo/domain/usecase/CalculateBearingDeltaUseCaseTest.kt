package vip.mystery0.pixel.geo.domain.usecase

import kotlin.test.*
import vip.mystery0.pixel.geo.domain.model.*
import vip.mystery0.pixel.geo.domain.model.NorthMode.*

class CalculateBearingDeltaUseCaseTest {
    private val delta = CalculateBearingDeltaUseCase()

    @Test fun shortestTurnCrossesNorth() {
        assertEquals(BearingDelta(2f, BearingStatus.LEFT), delta(359f, 1f))
        assertEquals(BearingDelta(-2f, BearingStatus.RIGHT), delta(1f, 359f))
        assertEquals(9f, delta(33f, 42f).degrees)
        assertEquals(359f, delta.normalize(-721f))
        assertEquals(0f, delta.normalize(720f))
    }

    @Test fun alignmentAndOppositeBoundaries() {
        assertEquals(BearingStatus.ALIGNED, delta(0f, 359.01f).status)
        assertEquals(BearingStatus.RIGHT, delta(1f, 0f).status)
        assertEquals(BearingStatus.LEFT, delta(0f, 179.49f).status)
        assertEquals(BearingStatus.OPPOSITE, delta(0f, 179.5f).status)
        assertEquals(BearingStatus.OPPOSITE, delta(180f, 0f).status)
    }

    @Test fun convertsTargetOnlyWithKnownDeclination() {
        val lock = LockedBearing(358f, MAGNETIC_NORTH)
        val converted = LockedBearing(3f, TRUE_NORTH)
        assertEquals(converted, delta.convert(lock, TRUE_NORTH, 5f))
        assertEquals(lock, delta.convert(converted, MAGNETIC_NORTH, 5f))
        assertEquals(lock, delta.convert(lock, TRUE_NORTH, null))
        assertEquals(353f, delta.convert(lock, TRUE_NORTH, -5f).degrees)
    }
}
