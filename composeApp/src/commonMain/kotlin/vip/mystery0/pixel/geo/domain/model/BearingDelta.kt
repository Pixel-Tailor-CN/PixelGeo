package vip.mystery0.pixel.geo.domain.model

data class LockedBearing(val degrees: Float, val mode: NorthMode)

enum class BearingStatus { LEFT, RIGHT, ALIGNED, OPPOSITE }

// 正值表示当前朝向偏左，应顺时针转向目标。
data class BearingDelta(val degrees: Float, val status: BearingStatus)
