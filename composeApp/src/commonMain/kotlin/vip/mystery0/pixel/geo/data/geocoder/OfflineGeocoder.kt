package vip.mystery0.pixel.geo.data.geocoder

import vip.mystery0.pixel.geo.domain.model.OfflinePlace

fun interface OfflineGeocoder {
    suspend fun resolve(latitude: Double, longitude: Double): OfflinePlace?
}
