package vip.mystery0.pixel.geo.presentation

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import kotlin.test.*
import vip.mystery0.pixel.geo.data.geocoder.OfflineGeocoder
import vip.mystery0.pixel.geo.data.repository.UserPreferencesRepository
import vip.mystery0.pixel.geo.data.sensor.*
import vip.mystery0.pixel.geo.domain.model.*
import vip.mystery0.pixel.geo.domain.model.NorthMode.*
import vip.mystery0.pixel.geo.domain.usecase.*

@OptIn(ExperimentalCoroutinesApi::class)
class CompassViewModelTest {
    private class Sensors : CompassSensor, LocationSensor {
        override val headingData = MutableStateFlow(CompassHeading(33f, 38f, 5f))
        override val attitudeData = MutableStateFlow(Attitude(1f, 2f))
        override val locationData = MutableStateFlow<LocationModel?>(null)
        var restarts = 0
        var starts = 0
        var stops = 0
        override fun start() { starts++ }
        override fun stop() { stops++ }
        override fun restartLocationUpdates() { restarts++ }
    }

    private class Preferences : UserPreferencesRepository {
        override val northMode = MutableStateFlow(MAGNETIC_NORTH)
        override val coordinateFormat = MutableStateFlow(CoordinateFormat.DD)
        override suspend fun setNorthMode(mode: NorthMode) { northMode.value = mode }
        override suspend fun setCoordinateFormat(format: CoordinateFormat) { coordinateFormat.value = format }
    }

    private val sensors = Sensors()
    private fun scenario(
        geocoder: OfflineGeocoder? = null,
        check: CompassViewModel.() -> Unit
    ) = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val model = CompassViewModel(
            sensors, sensors, Preferences(), BuildShareTextUseCase(FormatLocationUseCase()),
            offlineGeocoder = geocoder, geocodingDispatcher = dispatcher
        )
        try {
            model.startSensors()
            model.check()
        } finally {
            model.stopSensors()
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private val beijing = OfflinePlace("CN", listOf("北京市", "东城区"), listOf("Dongcheng", "Beijing", "China"))

    @Test fun resolvesFromLastLookupAndResetsAfterSignalLossOrRevocation() {
        val queries = mutableListOf<Double>()
        scenario(OfflineGeocoder { lat, _ -> queries.add(lat); beijing }) {
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
            val first = LocationModel(39.9, 116.4, null, 4.0)
            sensors.locationData.value = first
            assertEquals(beijing, uiState.value.place)
            sensors.locationData.value = first.copy(latitude = 39.9005)
            sensors.locationData.value = first.copy(latitude = 39.90089)
            assertEquals(listOf(39.9), queries)
            val moved = first.copy(latitude = 39.90090)
            sensors.locationData.value = moved
            assertEquals(listOf(39.9, 39.90090), queries)
            sensors.locationData.value = null
            assertNull(uiState.value.place)
            sensors.locationData.value = moved
            assertEquals(3, queries.size)
            assertEquals(beijing, uiState.value.place)
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.DENIED))
            assertNull(uiState.value.place)
            sensors.locationData.value = first
            assertEquals(3, queries.size)
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
            sensors.locationData.value = moved
            assertEquals(4, queries.size)
        }
    }

    @Test fun earlyFixWaitsForPermissionAndOceanMissIsCachedAcrossDateLine() {
        var queries = 0
        scenario(OfflineGeocoder { _, _ -> queries++; null }) {
            val fix = LocationModel(0.0, 179.9998, null, 5.0)
            sensors.locationData.value = fix
            assertEquals(0, queries)
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
            assertEquals(1, queries)
            sensors.locationData.value = fix.copy(longitude = -179.9998)
            assertEquals(1, queries)
            assertNull(uiState.value.place)
            sensors.locationData.value = fix.copy(longitude = -179.998)
            assertEquals(2, queries)
        }
    }

    @Test fun transientLookupFailureKeepsCoordinatesAndAllowsRetry() {
        var queries = 0
        scenario(OfflineGeocoder { _, _ ->
            if (++queries == 1) error("Missing resource")
            beijing
        }) {
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
            val fix = LocationModel(39.9, 116.4, null, 5.0)
            sensors.locationData.value = fix
            assertEquals(fix, uiState.value.location)
            assertNull(uiState.value.place)
            sensors.locationData.value = fix.copy(horizontalAccuracy = 4.0)
            assertEquals(beijing, uiState.value.place)
        }
    }

    @Test fun movingAndRevocationCancelPendingLookups() {
        var cancellations = 0
        scenario(OfflineGeocoder { lat, _ ->
            if (lat == 39.9) beijing else try {
                awaitCancellation()
            } finally {
                cancellations++
            }
        }) {
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
            val first = LocationModel(30.0, 116.4, null, 4.0)
            sensors.locationData.value = first
            sensors.locationData.value = first.copy(latitude = 39.9)
            assertEquals(1, cancellations)
            assertEquals(beijing, uiState.value.place)
            sensors.locationData.value = first
            assertNull(uiState.value.place)
            handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.DENIED_ALWAYS))
            assertEquals(2, cancellations)
            assertNull(uiState.value.place)
        }
    }

    @Test fun signalIncludesBothYellowEndpoints() = scenario {
        handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
        for ((accuracy, quality) in listOf(
            9.9 to GpsSignalQuality.EXCELLENT, 10.0 to GpsSignalQuality.GOOD,
            50.0 to GpsSignalQuality.GOOD, 50.1 to GpsSignalQuality.POOR,
            null to GpsSignalQuality.NONE, -1.0 to GpsSignalQuality.NONE,
            Double.NaN to GpsSignalQuality.NONE
        )) {
            sensors.locationData.value = LocationModel(0.0, 0.0, null, accuracy)
            assertEquals(quality, uiState.value.gpsSignalQuality, "$accuracy")
        }
    }

    @Test fun lockFollowsNorthModeAndCanBeCleared() = scenario {
        handleIntent(CompassIntent.ToggleBearingLock)
        assertEquals(LockedBearing(33f, MAGNETIC_NORTH), uiState.value.lockedBearing)
        sensors.headingData.value = CompassHeading(24f, 29f, 5f)
        handleIntent(CompassIntent.ToggleNorthMode(TRUE_NORTH))
        assertEquals(LockedBearing(38f, TRUE_NORTH), uiState.value.lockedBearing)
        assertEquals(BearingDelta(9f, BearingStatus.LEFT), uiState.value.bearingDelta)
        handleIntent(CompassIntent.ToggleBearingLock)
        assertNull(uiState.value.lockedBearing)
        assertNull(uiState.value.bearingDelta)
    }

    @Test fun missingDeclinationSuspendsThenRestoresLock() = scenario {
        sensors.headingData.value = CompassHeading(33f, null)
        handleIntent(CompassIntent.ToggleBearingLock)
        handleIntent(CompassIntent.ToggleNorthMode(TRUE_NORTH))
        assertEquals(LockedBearing(33f, MAGNETIC_NORTH), uiState.value.lockedBearing)
        assertNull(uiState.value.bearingDelta)
        sensors.headingData.value = CompassHeading(34f, 39f, 5f)
        assertEquals(LockedBearing(38f, TRUE_NORTH), uiState.value.lockedBearing)
        assertEquals(-1f, uiState.value.bearingDelta?.degrees)
    }

    @Test fun permissionAndLifecycleTransitionsAreIdempotent() = scenario {
        startSensors()
        assertEquals(1, sensors.starts)
        fun permission(value: LocationPermissionState) = handleIntent(CompassIntent.PermissionChanged(value))
        permission(LocationPermissionState.DENIED)
        assertEquals(0, sensors.restarts)
        repeat(2) { permission(LocationPermissionState.GRANTED) }
        assertEquals(1, sensors.restarts)
        sensors.locationData.value = LocationModel(1.0, 2.0, null, 4.8)
        assertNotNull(uiState.value.location)
        permission(LocationPermissionState.DENIED_ALWAYS)
        assertNull(uiState.value.location)
        assertEquals(GpsSignalQuality.NONE, uiState.value.gpsSignalQuality)
        permission(LocationPermissionState.GRANTED)
        assertEquals(2, sensors.restarts)
        stopSensors()
        stopSensors()
        assertEquals(1, sensors.stops)
    }

    @Test fun neverLocksAnUnavailableTrueHeading() = scenario {
        sensors.headingData.value = CompassHeading(75f, null)
        handleIntent(CompassIntent.ToggleNorthMode(TRUE_NORTH))
        handleIntent(CompassIntent.ToggleBearingLock)
        assertNull(uiState.value.lockedBearing)
        assertNull(uiState.value.currentDegrees)
    }

    @Test fun locksVisibleHeadingWhileDialIsSettling() = scenario {
        sensors.headingData.value = CompassHeading(51f, 56f, 5f)
        handleIntent(CompassIntent.LockDisplayedBearing(42f, MAGNETIC_NORTH))
        assertEquals(LockedBearing(42f, MAGNETIC_NORTH), uiState.value.lockedBearing)
        assertEquals(BearingDelta(-9f, BearingStatus.RIGHT), uiState.value.bearingDelta)
    }

    @Test fun revokingPermissionInvalidatesTrueNorthAndDropsLateFixes() = scenario {
        handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.GRANTED))
        handleIntent(CompassIntent.ToggleNorthMode(TRUE_NORTH))
        handleIntent(CompassIntent.ToggleBearingLock)
        handleIntent(CompassIntent.PermissionChanged(LocationPermissionState.DENIED))
        sensors.locationData.value = LocationModel(2.0, 1.0, null, 4.8)
        sensors.headingData.value = CompassHeading(35f, 40f, 5f)
        assertNull(uiState.value.location)
        assertNull(uiState.value.currentDegrees)
        assertNull(uiState.value.bearingDelta)
        assertEquals(LockedBearing(38f, TRUE_NORTH), uiState.value.lockedBearing)
    }

    @Test fun calibrationOnlyDuringInterference() = scenario {
        handleIntent(CompassIntent.ToggleCalibration)
        assertFalse(uiState.value.showCalibration)
        sensors.headingData.value = CompassHeading(42f, null, accuracy = MagneticAccuracy.UNRELIABLE)
        handleIntent(CompassIntent.ToggleCalibration)
        assertTrue(uiState.value.showCalibration)
        sensors.headingData.value = CompassHeading(42f, null, accuracy = MagneticAccuracy.HIGH)
        assertFalse(uiState.value.showCalibration)
        handleIntent(CompassIntent.ToggleCoordinateFormat(CoordinateFormat.DDM))
        assertEquals(CoordinateFormat.DDM, uiState.value.coordinateFormat)
    }
}
