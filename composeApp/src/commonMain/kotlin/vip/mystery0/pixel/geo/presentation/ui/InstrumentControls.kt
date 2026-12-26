package vip.mystery0.pixel.geo.presentation.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import org.jetbrains.compose.resources.stringResource
import pixelgeo.composeapp.generated.resources.*
import vip.mystery0.pixel.geo.domain.model.*
import vip.mystery0.pixel.geo.presentation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.abs
import kotlin.math.roundToInt
import vip.mystery0.pixel.geo.domain.usecase.*

internal val formatter = FormatLocationUseCase()
private val bearing = CalculateBearingDeltaUseCase()

@Composable
internal fun FitText(
    text: String, size: Int, color: Color, modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal, mono: Boolean = false, align: TextAlign = TextAlign.Center
) {
    BasicText(
        text, modifier,
        style = TextStyle(
            color = color, fontWeight = weight, textAlign = align,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            fontFeatureSettings = "tnum"
        ),
        maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = size.sp, stepSize = 1.sp)
    )
}

@Composable
internal fun Segments(labels: List<String>, index: Int, modifier: Modifier, select: (Int) -> Unit) {
    val c = LocalPixelGeoColors.current
    Row(
        modifier.height(36.dp).clip(CircleShape).background(c.surfaceElevated)
            .border(1.dp, c.outline, CircleShape).selectableGroup()
    ) {
        labels.forEachIndexed { i, label ->
            val active = i == index
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .background(if (active) c.primary else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { select(i) }.padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) { FitText(label, 13, if (active) c.onPrimary else c.ink, weight = FontWeight.Medium) }
        }
    }
}

@Composable
internal fun TopStatusBar(
    mode: NorthMode, declination: Float?, accuracy: MagneticAccuracy, tight: Boolean, dispatch: (CompassIntent) -> Unit
) {
    val c = LocalPixelGeoColors.current
    val barHeight = if (tight) 40.dp else 48.dp
    val warning = accuracy.hasInterference
    val magneticLabel = stringResource(when {
        warning -> Res.string.magnetic_low
        accuracy == MagneticAccuracy.UNKNOWN -> Res.string.magnetic_pending
        else -> Res.string.magnetic_ok
    })
    val tip = stringResource(Res.string.calibration_action)
    Row(
        Modifier.fillMaxWidth().heightIn(min = barHeight),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val trueNorth = mode == NorthMode.TRUE_NORTH
        Segments(
            listOf(stringResource(Res.string.mode_true_north), stringResource(Res.string.mode_magnetic_north)),
            if (trueNorth) 0 else 1, Modifier.weight(1.3f)
        ) { dispatch(CompassIntent.ToggleNorthMode(if (it == 0) NorthMode.TRUE_NORTH else NorthMode.MAGNETIC_NORTH)) }
        if (trueNorth && declination != null) {
            FitText(stringResource(Res.string.declination, formatter.formatDeclination(declination)), 13, c.muted,
                Modifier.weight(1f))
        } else Spacer(Modifier.weight(1f))
        Row(
            Modifier.weight(1.15f).height(barHeight).clip(CircleShape).then(
                if (warning) Modifier.clickable(onClickLabel = tip, role = Role.Button) {
                    dispatch(CompassIntent.ToggleCalibration)
                } else Modifier
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
        ) {
            Icon(if (warning) InstrumentIcons.WarningAmber else InstrumentIcons.Sensors,
                null, Modifier.size(18.dp), tint = if (warning) c.interference else c.north)
            FitText(magneticLabel, 14, if (warning) c.interference else c.muted, Modifier.weight(1f, false))
        }
    }
}

@Composable
internal fun CalibrationTipBanner(dismiss: () -> Unit) {
    val c = LocalPixelGeoColors.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surfaceElevated)
            .clickable(onClick = dismiss).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(Res.string.calibrate), Modifier.weight(1f), color = c.interference,
            fontSize = 13.sp, lineHeight = 17.sp)
        Icon(InstrumentIcons.Close, null, Modifier.size(18.dp), tint = c.interference)
    }
}

@Composable
internal fun ColumnScope.DirectionInstrument(
    state: CompassUiState, compact: Boolean, tablet: Boolean, tight: Boolean, dispatch: (CompassIntent) -> Unit
) {
    val raw = state.currentDegrees
    // 只累积最短旋转量，盘面、读数和锁定轨道共用弹簧的同一帧。
    var target by remember { mutableFloatStateOf(raw ?: 0f) }
    LaunchedEffect(raw) {
        if (raw != null) target += bearing(bearing.normalize(target), raw).degrees
    }
    val animated by animateFloatAsState(
        target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "heading"
    )
    val degrees = bearing.normalize(animated)
    val heading = if (raw == null) stringResource(Res.string.empty_value) else formatter.formatHeadingDegrees(degrees)
    val direction = if (raw == null) stringResource(Res.string.getting_gps_signal) else stringResource(
        when (((degrees + 22.5f) / 45).toInt() % 8) {
            0 -> Res.string.dir_n
            1 -> Res.string.dir_ne
            2 -> Res.string.dir_e
            3 -> Res.string.dir_se
            4 -> Res.string.dir_s
            5 -> Res.string.dir_sw
            6 -> Res.string.dir_w
            else -> Res.string.dir_nw
        }
    )
    val attitude = state.attitude
    val tilt = if (attitude == null) stringResource(Res.string.attitude_unknown) else stringResource(
        Res.string.attitude_format, formatter.decimal(abs(attitude.pitch.toDouble())),
        formatter.decimal(abs(attitude.roll.toDouble()))
    )
    val locked = state.lockedBearing
    val delta = if (state.bearingDelta != null && locked != null) bearing(degrees, locked.degrees) else null
    val lockText = when {
        locked == null -> stringResource(Res.string.lock_hint)
        delta == null -> stringResource(Res.string.bearing_wait)
        else -> {
            val amount = abs(delta.degrees).roundToInt().toString()
            val offset = when (delta.status) {
                BearingStatus.LEFT -> stringResource(Res.string.bearing_left, amount)
                BearingStatus.RIGHT -> stringResource(Res.string.bearing_right, amount)
                BearingStatus.ALIGNED -> stringResource(Res.string.bearing_aligned)
                BearingStatus.OPPOSITE -> stringResource(Res.string.bearing_opposite)
            }
            stringResource(Res.string.bearing_format, formatter.formatHeadingDegrees(locked.degrees), offset)
        }
    }
    val displayedAngle = rememberUpdatedState(degrees)
    val toggle = remember(dispatch, locked, state.northMode) {
        {
            dispatch(if (locked == null) CompassIntent.LockDisplayedBearing(displayedAngle.value, state.northMode)
                else CompassIntent.ToggleBearingLock)
        }
    }
    val enabled = raw != null || locked != null
    val action = stringResource(if (locked == null) Res.string.lock_action else Res.string.unlock_action)
    if (tight && raw != null) {
        val c = LocalPixelGeoColors.current
        Row(
            Modifier.fillMaxWidth().height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            FitText(heading, 29, c.ink, Modifier.weight(1f, false), FontWeight.SemiBold, mono = true)
            FitText(direction, 16, c.primary, Modifier.weight(.45f, false))
            FitText(tilt, 13, c.muted, Modifier.weight(1.7f, false))
        }
    } else HeadingReadout(heading, direction, tilt, raw == null, compact, tablet)
    if (!compact) Spacer(Modifier.height(if (tablet) 14.dp else 6.dp))
    BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = minOf(maxHeight, maxWidth, if (tablet) 420.dp else 368.dp)
        CompassCanvas(
            degrees, attitude, delta, stringResource(Res.string.dial_description, heading, direction, tilt, lockText),
            action, enabled, toggle, Modifier.size(diameter)
        )
    }
    BearingLockPill(lockText, locked != null, enabled, action, tight, toggle)
}

@Composable
private fun HeadingReadout(
    heading: String, direction: String, tilt: String, waiting: Boolean, compact: Boolean, tablet: Boolean
) {
    val c = LocalPixelGeoColors.current
    val size = if (compact) 34 else if (tablet) 68 else 54
    Row(
        Modifier.fillMaxWidth().height((size * 1.18f).dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FitText(heading, size, c.ink, Modifier.weight(1.7f, false), FontWeight.SemiBold, mono = true)
        FitText(direction, if (waiting) 14 else size / 2, c.primary, Modifier.weight(if (waiting) 3f else 1f, false))
    }
    FitText(tilt, if (compact) 13 else 15, c.muted, Modifier.heightIn(max = 26.dp))
}

@Composable
private fun BearingLockPill(text: String, locked: Boolean, enabled: Boolean, action: String, tight: Boolean, toggle: () -> Unit) {
    val c = LocalPixelGeoColors.current
    val color = if (!enabled) c.gpsNone else if (locked) c.bearing else c.muted
    Row(
        Modifier.height(if (tight) 38.dp else 48.dp).clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = action, role = Role.Button, onClick = toggle)
            .padding(vertical = if (tight) 3.dp else 6.dp).background(c.surfaceElevated, CircleShape)
            .border(1.dp, if (locked) c.bearing else c.outline, CircleShape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(if (locked) InstrumentIcons.Lock else InstrumentIcons.LockOpen, null, Modifier.size(16.dp), tint = color)
        FitText(text, 14, color, Modifier.weight(1f, false), FontWeight.Medium)
    }
}
