package vip.mystery0.pixel.geo.presentation

import vip.mystery0.pixel.geo.domain.model.*

sealed interface CompassIntent {
    data class ToggleNorthMode(val mode: NorthMode) : CompassIntent
    data class ToggleCoordinateFormat(val format: CoordinateFormat) : CompassIntent
    data class PermissionChanged(val state: LocationPermissionState) : CompassIntent
    data class LockDisplayedBearing(val degrees: Float, val mode: NorthMode) : CompassIntent
    data object ToggleBearingLock : CompassIntent
    data object ToggleCalibration : CompassIntent
    data class ShareCoordinates(val strings: ShareTextStrings) : CompassIntent
}
