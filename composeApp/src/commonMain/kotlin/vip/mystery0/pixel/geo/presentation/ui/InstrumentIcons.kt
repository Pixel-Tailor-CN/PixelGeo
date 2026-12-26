package vip.mystery0.pixel.geo.presentation.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// 统一使用 24 单位画布，图标只构建一次，颜色由调用处按状态指定。
internal object InstrumentIcons {
    private fun icon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) { draw() }
        }.build()

    private fun PathBuilder.ring(x: Float, y: Float, radius: Float) {
        moveTo(x - radius, y)
        arcToRelative(radius, radius, 0f, false, true, 2 * radius, 0f)
        arcToRelative(radius, radius, 0f, false, true, -2 * radius, 0f)
        close()
    }

    val Public = icon("Public") {
        ring(12f, 12f, 10f)
        moveTo(2f, 12f)
        horizontalLineTo(22f)
        moveTo(12f, 2f)
        curveTo(6f, 7f, 6f, 17f, 12f, 22f)
        curveTo(18f, 17f, 18f, 7f, 12f, 2f)
        close()
    }

    val LocationOn = icon("LocationOn") {
        moveTo(12f, 22f)
        curveTo(10f, 19.6f, 4.5f, 14.1f, 4.5f, 9.5f)
        curveTo(4.5f, 5.3f, 7.8f, 2f, 12f, 2f)
        curveTo(16.2f, 2f, 19.5f, 5.3f, 19.5f, 9.5f)
        curveTo(19.5f, 14.1f, 14f, 19.6f, 12f, 22f)
        close()
        ring(12f, 9.5f, 2.6f)
    }

    val Terrain = icon("Terrain") {
        moveTo(2f, 19f)
        lineTo(8f, 9.5f)
        lineTo(11f, 14f)
        moveTo(9.5f, 11.75f)
        lineTo(14f, 5f)
        lineTo(22f, 19f)
        horizontalLineTo(2f)
    }

    val ContentCopy = icon("ContentCopy") {
        moveTo(15f, 2f)
        horizontalLineTo(5f)
        quadTo(3f, 2f, 3f, 4f)
        verticalLineTo(16f)
        moveTo(9f, 6f)
        horizontalLineTo(19f)
        quadTo(21f, 6f, 21f, 8f)
        verticalLineTo(20f)
        quadTo(21f, 22f, 19f, 22f)
        horizontalLineTo(9f)
        quadTo(7f, 22f, 7f, 20f)
        verticalLineTo(8f)
        quadTo(7f, 6f, 9f, 6f)
        close()
    }

    val Check = icon("Check") {
        moveTo(3f, 12f)
        lineTo(9f, 18f)
        lineTo(21f, 6f)
    }

    val Map = icon("Map") {
        moveTo(2f, 5.5f)
        lineTo(8.5f, 2.5f)
        lineTo(15.5f, 5.5f)
        lineTo(22f, 2.5f)
        verticalLineTo(18.5f)
        lineTo(15.5f, 21.5f)
        lineTo(8.5f, 18.5f)
        lineTo(2f, 21.5f)
        close()
        moveTo(8.5f, 2.5f)
        verticalLineTo(18.5f)
        moveTo(15.5f, 5.5f)
        verticalLineTo(21.5f)
    }

    val Share = icon("Share") {
        ring(5f, 12f, 2.8f)
        ring(18.5f, 5f, 2.8f)
        ring(18.5f, 19f, 2.8f)
        moveTo(7.5f, 10.7f)
        lineTo(16f, 6.3f)
        moveTo(7.5f, 13.3f)
        lineTo(16f, 17.7f)
    }

    private fun lock(open: Boolean) = icon(if (open) "LockOpen" else "Lock") {
        moveTo(7f, 10f)
        verticalLineTo(7f)
        curveTo(7f, .4f, 17f, .4f, 17f, 7f)
        if (!open) verticalLineTo(10f)
        moveTo(6f, 10f)
        horizontalLineTo(18f)
        quadTo(20f, 10f, 20f, 12f)
        verticalLineTo(20f)
        quadTo(20f, 22f, 18f, 22f)
        horizontalLineTo(6f)
        quadTo(4f, 22f, 4f, 20f)
        verticalLineTo(12f)
        quadTo(4f, 10f, 6f, 10f)
        close()
        moveTo(12f, 15f)
        verticalLineTo(17f)
    }

    val Lock = lock(open = false)
    val LockOpen = lock(open = true)

    val Sensors = icon("Sensors") {
        ring(12f, 12f, 1.6f)
        moveTo(7.8f, 7.8f)
        curveTo(5.5f, 10.1f, 5.5f, 13.9f, 7.8f, 16.2f)
        moveTo(16.2f, 7.8f)
        curveTo(18.5f, 10.1f, 18.5f, 13.9f, 16.2f, 16.2f)
        moveTo(5f, 5f)
        curveTo(1.1f, 8.9f, 1.1f, 15.1f, 5f, 19f)
        moveTo(19f, 5f)
        curveTo(22.9f, 8.9f, 22.9f, 15.1f, 19f, 19f)
    }

    val WarningAmber = icon("WarningAmber") {
        moveTo(12f, 3f)
        lineTo(22f, 21f)
        horizontalLineTo(2f)
        close()
        moveTo(12f, 10f)
        verticalLineTo(14f)
        moveTo(12f, 17f)
        verticalLineTo(17.2f)
    }

    val Close = icon("Close") {
        moveTo(5f, 5f)
        lineTo(19f, 19f)
        moveTo(5f, 19f)
        lineTo(19f, 5f)
    }
}
