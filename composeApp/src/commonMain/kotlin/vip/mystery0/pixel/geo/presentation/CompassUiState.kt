package vip.mystery0.pixel.geo.presentation

import vip.mystery0.pixel.geo.domain.model.*

enum class GpsSignalQuality { NONE, EXCELLENT, GOOD, POOR }

data class CompassUiState(
    val heading: CompassHeading = CompassHeading(0f, null),
    val location: LocationModel? = null,
    val place: OfflinePlace? = null,
    val northMode: NorthMode = NorthMode.MAGNETIC_NORTH,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.DD,
    val locationPermissionState: LocationPermissionState = LocationPermissionState.UNKNOWN,
    val attitude: Attitude? = null,
    val lockedBearing: LockedBearing? = null,
    val bearingDelta: BearingDelta? = null,
    val showCalibration: Boolean = false
) {
    val currentDegrees get() = when (northMode) {
        NorthMode.MAGNETIC_NORTH -> heading.magneticHeading
        NorthMode.TRUE_NORTH -> heading.trueHeading
    }

    val gpsSignalQuality: GpsSignalQuality get() {
        val meters = location?.horizontalAccuracy
        return when {
            meters == null || !meters.isFinite() || meters < 0 -> GpsSignalQuality.NONE
            meters < 10 -> GpsSignalQuality.EXCELLENT
            meters <= 50 -> GpsSignalQuality.GOOD
            else -> GpsSignalQuality.POOR
        }
    }
}
