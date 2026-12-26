package vip.mystery0.pixel.geo.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import pixelgeo.composeapp.generated.resources.*
import vip.mystery0.pixel.geo.domain.model.*
import kotlin.math.*

private fun Float.rad() = this * PI / 180.0
internal fun radial(degrees: Float, radius: Float): Offset {
    val radians = degrees.rad()
    return Offset(sin(radians).toFloat() * radius, -cos(radians).toFloat() * radius)
}

@Composable
internal fun CompassCanvas(
    degrees: Float, attitude: Attitude?, delta: BearingDelta?, description: String,
    action: String, enabled: Boolean, toggle: () -> Unit, modifier: Modifier
) {
    val colors = LocalPixelGeoColors.current
    val cardinal = listOf(
        stringResource(Res.string.dir_n), stringResource(Res.string.dir_e),
        stringResource(Res.string.dir_s), stringResource(Res.string.dir_w)
    )
    val level = attitude != null && abs(attitude.pitch) < 1f && abs(attitude.roll) < 1f
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(level) {
        if (level) {
            delay(150)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val levelText = if (attitude == null) "" else stringResource(if (level) Res.string.level else Res.string.not_level)
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val currentAngle = rememberUpdatedState(degrees)
    val currentTilt = rememberUpdatedState(attitude)
    val currentDelta = rememberUpdatedState(delta)
    val isLevel = rememberUpdatedState(level)
    // 更新传感器时只触发绘制。路径、渐变和字形测量随尺寸、主题和语言刷新。
    val face = remember(colors, cardinal, measurer) {
        Modifier.drawWithCache {
            val r = size.minDimension / 2f
            val origin = size.center
            val background = Brush.radialGradient(listOf(colors.dialCenter, colors.dialEdge), origin, r)
            val ticks = List(3) { Path() }
            for (i in 2 until 360 step 2) {
                val kind = when {
                    i % 30 == 0 -> 2
                    i % 10 == 0 -> 1
                    else -> 0
                }
                val start = origin + radial(i.toFloat(), .665f * r)
                val end = origin + radial(i.toFloat(), (.635f - kind * .025f) * r)
                ticks[kind].apply {
                    moveTo(start.x, start.y)
                    lineTo(end.x, end.y)
                }
            }
            fun triangle(tip: Float, base: Float, half: Float) = Path().apply {
                moveTo(origin.x, origin.y - r * tip)
                lineTo(origin.x - r * half, origin.y - r * base)
                lineTo(origin.x + r * half, origin.y - r * base)
                close()
            }
            val pointer = triangle(.935f, .989f, .031f)
            val north = triangle(.665f, .586f, .037f)
            val diamond = Path().apply {
                val y = origin.y - r * .885f
                val d = .015f * r
                moveTo(origin.x, y - d)
                lineTo(origin.x + d, y)
                lineTo(origin.x, y + d)
                lineTo(origin.x - d, y)
                close()
            }
            val labels = List(16) { i ->
                val number = i < 12
                val text = if (number) (i * 30).toString() else cardinal[i - 12]
                val layout = measurer.measure(text, TextStyle(
                    color = if (i == 12) colors.north else colors.ink,
                    fontFamily = if (number) FontFamily.Monospace else FontFamily.Default,
                    fontSize = (r * if (number) .084f else .135f).toSp(),
                    fontWeight = if (number) FontWeight.Medium else FontWeight.SemiBold
                ))
                // 半对角线限制覆盖任何旋转位置，三位数字和放大字号也不会侵入相邻环带。
                val half = Offset(layout.size.width / 2f, layout.size.height / 2f)
                val scale = labelScale(r, half, number)
                val anchor = if (number) radial(i * 30f, .755f * r) else radial((i - 12) * 90f, .445f * r)
                DialLabel(layout, half, scale, anchor)
            }
            val minor = Stroke(.0055f * r)
            val medium = Stroke(.008f * r)
            val major = Stroke(.012f * r)
            val marker = Stroke(.007f * r, join = StrokeJoin.Round)
            onDrawBehind {
                if (r <= 0f) return@onDrawBehind
                val angle = currentAngle.value
                drawCircle(background, r)
                drawPath(pointer, colors.ink)
                currentDelta.value?.let { offset ->
                    val radius = .885f * r
                    if (offset.status != BearingStatus.ALIGNED) {
                        drawArc(colors.bearing, -90f, offset.degrees, false,
                            origin - Offset(radius, radius), Size(radius * 2, radius * 2), style = medium)
                    }
                    rotate(offset.degrees) {
                        drawPath(diamond, colors.dialEdge)
                        drawPath(diamond, colors.bearing, style = marker)
                    }
                }
                rotate(-angle) {
                    drawPath(ticks[0], colors.tickMinor, style = minor)
                    drawPath(ticks[1], colors.tickMedium, style = medium)
                    drawPath(ticks[2], colors.ink, style = major)
                    drawPath(north, colors.north)
                }
                val sine = sin(angle.rad()).toFloat()
                val cosine = cos(angle.rad()).toFloat()
                for (label in labels) {
                    val (x, y) = label.anchor
                    val point = origin + Offset(x * cosine + y * sine, y * cosine - x * sine)
                    scale(label.scale, label.scale, point) {
                        drawText(label.layout, topLeft = point - label.half)
                    }
                }
                drawLevel(r, currentTilt.value, isLevel.value, colors)
            }
        }
    }
    Box(modifier.clip(CircleShape).semantics {
        contentDescription = description
        stateDescription = levelText
    }.clickable(enabled = enabled, onClickLabel = action, role = Role.Button, onClick = toggle).then(face))
}

private data class DialLabel(
    val layout: TextLayoutResult, val half: Offset, val scale: Float, val anchor: Offset
)

internal fun labelScale(radius: Float, half: Offset, number: Boolean): Float {
    val limit = (if (number) .086f else .121f) * radius
    return minOf(1f, limit / half.getDistance().coerceAtLeast(1f))
}

private const val RingRadius = .239f
private const val BubbleRadius = .061f

internal fun bubbleOffset(radius: Float, tilt: Attitude): Offset {
    val displacement = Offset(tilt.roll, tilt.pitch) * (radius * .035f)
    val limit = (RingRadius - BubbleRadius - .006f) * radius
    return displacement * minOf(1f, limit / displacement.getDistance().coerceAtLeast(.001f))
}

private fun DrawScope.drawLevel(r: Float, tilt: Attitude?, level: Boolean, colors: PixelGeoColors) {
    val ring = RingRadius * r
    val radius = BubbleRadius * r
    val color = if (level) colors.level else colors.outline
    drawCircle(color, ring, style = Stroke(if (level) .01f * r else .0045f * r))
    val line = if (level) colors.level else colors.tickMedium
    val x = Offset(.315f * r, 0f)
    val y = Offset(0f, .315f * r)
    drawLine(line, center - x, center + x, .004f * r)
    drawLine(line, center - y, center + y, .004f * r)
    if (tilt == null) return
    val bubble = center + bubbleOffset(r, tilt)
    drawCircle(if (level) colors.level else colors.bubble.copy(alpha = .84f), radius, bubble)
    drawCircle(colors.ink.copy(alpha = .6f), radius * .16f, bubble - Offset(radius * .38f, radius * .38f))
}
