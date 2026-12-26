package vip.mystery0.pixel.geo.domain.model

enum class MagneticAccuracy {
    HIGH, MEDIUM, LOW, UNRELIABLE, UNKNOWN;

    val hasInterference get() = this == LOW || this == UNRELIABLE
}

data class CompassHeading(
    val magneticHeading: Float,
    val trueHeading: Float?,
    val magneticDeclination: Float? = null,
    val accuracy: MagneticAccuracy = MagneticAccuracy.UNKNOWN
)
