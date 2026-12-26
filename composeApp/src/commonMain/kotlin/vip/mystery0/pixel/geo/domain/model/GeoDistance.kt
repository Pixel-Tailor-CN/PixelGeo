package vip.mystery0.pixel.geo.domain.model

import kotlin.math.*

internal const val EARTH_RADIUS_KM = 6371.0
internal const val RAD_PER_DEGREE = PI / 180.0

internal fun distanceKm(lat: Double, lon: Double, otherLat: Double, otherLon: Double): Double {
    val x = sin((otherLat - lat) * RAD_PER_DEGREE / 2)
    val y = sin((otherLon - lon) * RAD_PER_DEGREE / 2)
    val a = x * x + cos(lat * RAD_PER_DEGREE) * cos(otherLat * RAD_PER_DEGREE) * y * y
    return 2 * EARTH_RADIUS_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
