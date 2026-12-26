package vip.mystery0.pixel.geo.data.sensor

import kotlinx.coroutines.flow.Flow
import vip.mystery0.pixel.geo.domain.model.LocationModel

interface LocationSensor {
    val locationData: Flow<LocationModel?>
    fun start()
    fun stop()
    fun restartLocationUpdates()
}
