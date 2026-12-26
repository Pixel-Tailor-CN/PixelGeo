package vip.mystery0.pixel.geo.domain.model

import kotlin.math.roundToInt

data class OfflinePlace(
    val countryCode: String,
    val partsZh: List<String>,
    val partsEn: List<String>,
    val distanceKm: Double? = null
) {
    fun format(locale: String, nearbyTemplate: String): String {
        val chinese = locale == "zh"
        val parts = if (chinese) partsZh else partsEn
        val distance = distanceKm ?: return parts.joinToString(if (chinese) " · " else ", ")
        val city = if (chinese) parts.last() else parts.first()
        return nearbyTemplate.replace("%2\$s", distance.roundToInt().toString()).replace("%1\$s", city)
    }
}
