package vip.mystery0.pixel.geo.domain.model

enum class LocationPermissionState { UNKNOWN, GRANTED, DENIED, DENIED_ALWAYS }

data class LocationModel(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val horizontalAccuracy: Double?
)

data class ShareTextStrings(
    val title: String,
    val latLabel: String,
    val lonLabel: String,
    val altLabel: String,
    val footer: String,
    val placeLabel: String? = null,
    val placeText: String? = null
)
