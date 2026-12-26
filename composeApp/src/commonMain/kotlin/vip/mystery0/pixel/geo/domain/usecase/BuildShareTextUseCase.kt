package vip.mystery0.pixel.geo.domain.usecase

import vip.mystery0.pixel.geo.domain.model.*

class BuildShareTextUseCase(private val formatter: FormatLocationUseCase) {
    fun execute(location: LocationModel, format: CoordinateFormat, strings: ShareTextStrings) =
        buildString {
            appendLine(strings.title)
            if (!strings.placeText.isNullOrBlank()) {
                appendLine(strings.placeLabel.orEmpty() + strings.placeText)
            }
            appendLine(strings.latLabel + formatter.formatLatitude(location.latitude, format))
            appendLine(strings.lonLabel + formatter.formatLongitude(location.longitude, format))
            if (location.altitude?.isFinite() == true) {
                appendLine(strings.altLabel + formatter.formatAltitude(location.altitude))
            }
            append(strings.footer)
        }
}
