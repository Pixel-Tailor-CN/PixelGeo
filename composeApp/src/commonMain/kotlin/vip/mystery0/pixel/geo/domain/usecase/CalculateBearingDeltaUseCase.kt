package vip.mystery0.pixel.geo.domain.usecase

import kotlin.math.abs
import vip.mystery0.pixel.geo.domain.model.*

class CalculateBearingDeltaUseCase {
    fun normalize(angle: Float): Float {
        val value = angle % 360f
        return if (value < 0f) (value + 360f) % 360f else value
    }

    fun convert(target: LockedBearing, mode: NorthMode, declination: Float?): LockedBearing {
        if (target.mode == mode || declination == null || !declination.isFinite()) return target
        val offset = if (mode == NorthMode.TRUE_NORTH) declination else -declination
        return LockedBearing(normalize(target.degrees + offset), mode)
    }

    operator fun invoke(current: Float, target: Float): BearingDelta {
        val difference = (target - current) % 360f
        val angle = when {
            difference > 180f -> difference - 360f
            difference < -180f -> difference + 360f
            else -> difference
        }
        val status = when {
            abs(angle) < 1f -> BearingStatus.ALIGNED
            abs(angle) >= 179.5f -> BearingStatus.OPPOSITE
            angle > 0 -> BearingStatus.LEFT
            else -> BearingStatus.RIGHT
        }
        return BearingDelta(angle, status)
    }
}
