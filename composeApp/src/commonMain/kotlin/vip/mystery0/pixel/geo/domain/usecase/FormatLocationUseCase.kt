package vip.mystery0.pixel.geo.domain.usecase

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import vip.mystery0.pixel.geo.domain.model.CoordinateFormat

class FormatLocationUseCase {
    fun formatLatitude(value: Double, format: CoordinateFormat) =
        coordinate(abs(value), format) + if (value < 0) "S" else "N"

    fun formatLongitude(value: Double, format: CoordinateFormat) =
        coordinate(abs(value), format) + if (value < 0) "W" else "E"

    fun formatAltitude(value: Double?) =
        if (value != null && value.isFinite()) "${decimal(value)} m" else "--"

    fun formatDeclination(value: Float): String {
        val number = decimal(value.toDouble())
        return if (number == "0.0" || value < 0) "$number°" else "+$number°"
    }

    fun formatHeadingDegrees(value: Float) =
        ((value % 360f).roundToInt().mod(360)).toString().padStart(3, '0') + "°"

    fun decimal(value: Double): String {
        val tenths = (abs(value) * 10).roundToLong()
        return (if (value < 0 && tenths != 0L) "-" else "") + fixed(tenths, 1)
    }

    private fun fixed(units: Long, digits: Int, width: Int = 1): String {
        val text = units.toString().padStart(width + digits, '0')
        return text.dropLast(digits) + "." + text.takeLast(digits)
    }

    // 先按最终精度舍入，再拆分度、分、秒，避免浮点运算产生 60 秒或 60 分。
    private fun coordinate(value: Double, format: CoordinateFormat): String = when (format) {
        CoordinateFormat.DD -> fixed((value * 1_000_000).roundToLong(), 6) + "°"
        CoordinateFormat.DDM -> {
            val units = (value * 60_000).roundToLong()
            "${units / 60_000}°${fixed(units % 60_000, 3, 2)}′"
        }
        CoordinateFormat.DMS -> {
            val units = (value * 36_000).roundToLong()
            val minutes = (units / 600 % 60).toString().padStart(2, '0')
            "${units / 36_000}°$minutes′${fixed(units % 600, 1, 2)}″"
        }
    }
}
