package vip.mystery0.pixel.geo.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import vip.mystery0.pixel.geo.data.geocoder.OfflineGeocoder
import vip.mystery0.pixel.geo.data.repository.UserPreferencesRepository
import vip.mystery0.pixel.geo.data.sensor.CompassSensor
import vip.mystery0.pixel.geo.data.sensor.LocationSensor
import vip.mystery0.pixel.geo.domain.model.*
import vip.mystery0.pixel.geo.domain.usecase.BuildShareTextUseCase
import vip.mystery0.pixel.geo.domain.usecase.CalculateBearingDeltaUseCase

class CompassViewModel(
    private val compassSensor: CompassSensor,
    private val locationSensor: LocationSensor,
    private val preferencesRepository: UserPreferencesRepository,
    private val share: BuildShareTextUseCase,
    private val delta: CalculateBearingDeltaUseCase = CalculateBearingDeltaUseCase(),
    private val offlineGeocoder: OfflineGeocoder? = null,
    private val geocodingDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val state = MutableStateFlow(CompassUiState())
    val uiState = state.asStateFlow()
    private val shares = Channel<String>(Channel.BUFFERED)
    val shareRequests = shares.receiveAsFlow()
    private var running = false
    private var lookup: Job? = null
    private var lookupOrigin: LocationModel? = null

    init {
        compassSensor.headingData.onEach { heading ->
            state.update {
                val valid = if (it.permissionDenied) heading.withoutLocation() else heading
                it.copy(heading = valid, showCalibration = it.showCalibration && valid.accuracy.hasInterference)
                    .withBearing()
            }
        }.launchIn(viewModelScope)
        compassSensor.attitudeData.onEach { attitude ->
            state.update { it.copy(attitude = attitude) }
        }.launchIn(viewModelScope)
        locationSensor.locationData.onEach(::updateLocation).launchIn(viewModelScope)
        preferencesRepository.northMode.distinctUntilChanged().onEach { mode ->
            state.update { it.copy(northMode = mode).withBearing() }
        }.launchIn(viewModelScope)
        preferencesRepository.coordinateFormat.distinctUntilChanged().onEach { format ->
            state.update { it.copy(coordinateFormat = format) }
        }.launchIn(viewModelScope)
    }

    private val CompassUiState.permissionDenied get() =
        locationPermissionState == LocationPermissionState.DENIED ||
            locationPermissionState == LocationPermissionState.DENIED_ALWAYS

    private fun CompassHeading.withoutLocation() = copy(trueHeading = null, magneticDeclination = null)

    private fun resetLookup() {
        lookup?.cancel()
        lookup = null
        lookupOrigin = null
    }

    private fun updateLocation(fix: LocationModel?) {
        val location = fix?.takeIf {
            !state.value.permissionDenied && it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
        }
        val origin = lookupOrigin
        // 始终与上次发起查询的位置比较，避免慢速移动时每一帧都被判为抖动。
        if (origin != null && location != null &&
            distanceKm(origin.latitude, origin.longitude, location.latitude, location.longitude) < 0.1
        ) {
            state.update { it.copy(location = location) }
            return
        }
        resetLookup()
        state.update { it.copy(location = location, place = null) }
        val geocoder = offlineGeocoder ?: return
        if (location == null || state.value.locationPermissionState != LocationPermissionState.GRANTED) return
        lookupOrigin = location
        lookup = viewModelScope.launch {
            val place = try {
                withContext(geocodingDispatcher) { geocoder.resolve(location.latitude, location.longitude) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 资源损坏或暂不可读时保留坐标，下次定位允许重试。
                if (lookupOrigin === location) lookupOrigin = null
                return@launch
            }
            state.update {
                if (it.locationPermissionState == LocationPermissionState.GRANTED &&
                    it.location != null && lookupOrigin === location
                ) it.copy(place = place) else it
            }
        }
    }

    // 缺偏角时保留目标的原始基准，等待下一次有效传感器读数。
    private fun CompassUiState.withBearing(): CompassUiState {
        val lock = lockedBearing ?: return this
        val target = delta.convert(lock, northMode, heading.magneticDeclination)
        val current = currentDegrees
        return copy(
            lockedBearing = target,
            bearingDelta = if (target.mode == northMode && current != null) delta(current, target.degrees) else null
        )
    }

    fun handleIntent(intent: CompassIntent) {
        when (intent) {
            is CompassIntent.ToggleNorthMode -> viewModelScope.launch {
                preferencesRepository.setNorthMode(intent.mode)
            }
            is CompassIntent.ToggleCoordinateFormat -> viewModelScope.launch {
                preferencesRepository.setCoordinateFormat(intent.format)
            }
            is CompassIntent.LockDisplayedBearing -> state.update {
                if (it.currentDegrees == null || it.northMode != intent.mode || it.lockedBearing != null) it
                else it.copy(lockedBearing = LockedBearing(delta.normalize(intent.degrees), intent.mode)).withBearing()
            }
            CompassIntent.ToggleBearingLock -> state.update {
                if (it.lockedBearing != null) it.copy(lockedBearing = null, bearingDelta = null)
                else {
                    val current = it.currentDegrees ?: return@update it
                    it.copy(lockedBearing = LockedBearing(delta.normalize(current), it.northMode)).withBearing()
                }
            }
            CompassIntent.ToggleCalibration -> state.update {
                it.copy(showCalibration = it.heading.accuracy.hasInterference && !it.showCalibration)
            }
            is CompassIntent.PermissionChanged -> {
                if (state.value.locationPermissionState == intent.state) return
                if (intent.state != LocationPermissionState.GRANTED) resetLookup()
                state.update {
                    val next = it.copy(locationPermissionState = intent.state)
                    if (intent.state != LocationPermissionState.GRANTED)
                        next.copy(location = null, place = null, heading = it.heading.withoutLocation())
                        .withBearing() else next
                }
                if (intent.state == LocationPermissionState.GRANTED) {
                    state.value.location?.let(::updateLocation)
                    locationSensor.restartLocationUpdates()
                }
            }
            is CompassIntent.ShareCoordinates -> {
                val current = state.value
                val location = current.location ?: return
                shares.trySend(share.execute(location, current.coordinateFormat, intent.strings))
            }
        }
    }

    fun startSensors() {
        if (running) return
        running = true
        compassSensor.start()
        if (locationSensor !== compassSensor) locationSensor.start()
    }

    fun stopSensors() {
        if (!running) return
        running = false
        compassSensor.stop()
        if (locationSensor !== compassSensor) locationSensor.stop()
    }

    override fun onCleared() = stopSensors()
}
