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
import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import vip.mystery0.pixel.geo.util.openInMaps

@Composable
internal fun LocationDataPanel(
    location: LocationModel?, placeText: String?, quality: GpsSignalQuality, format: CoordinateFormat,
    permission: LocationPermissionState, request: () -> Unit, dispatch: (CompassIntent) -> Unit,
    copy: (String, String) -> Unit, tight: Boolean, spacious: Boolean, modifier: Modifier
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val c = LocalPixelGeoColors.current
    val normalHeight = when {
        tight -> 34.dp
        spacious -> 58.dp
        else -> 48.dp
    }
    val headerHeight = if (tight) 38.dp else 48.dp
    val inset = if (tight) 2.dp else 5.dp
    val rows = if (placeText == null) 3 else 4
    // 先预留精度栏、内边距和分隔线，极矮分屏才滚动卡片内部。
    val rowHeight = ((maxHeight - headerHeight - inset * 2) / rows - 1.dp).coerceIn(28.dp, normalHeight)
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (spacious) 20.dp else 12.dp, vertical = inset)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = headerHeight),
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                val (color, description) = when (quality) {
                    GpsSignalQuality.EXCELLENT -> c.gpsExcellent to Res.string.gps_excellent
                    GpsSignalQuality.GOOD -> c.gpsGood to Res.string.gps_good
                    GpsSignalQuality.POOR -> c.gpsPoor to Res.string.gps_poor
                    GpsSignalQuality.NONE -> c.gpsNone to Res.string.gps_none
                }
                val grade = stringResource(description)
                Box(Modifier.size(9.dp).background(color, CircleShape).semantics { contentDescription = grade })
                val accuracy = when {
                    location == null -> stringResource(Res.string.gps_no_signal)
                    quality == GpsSignalQuality.NONE -> stringResource(Res.string.gps_unknown)
                    else -> stringResource(Res.string.gps_accuracy, formatter.decimal(checkNotNull(location.horizontalAccuracy)))
                }
                FitText(accuracy, 14, c.ink, Modifier.weight(1f), align = TextAlign.Start)
                FitText(stringResource(Res.string.datum), 11, c.muted, Modifier.weight(.7f)
                    .border(1.dp, c.outline, CircleShape).padding(vertical = 4.dp, horizontal = 3.dp))
                Segments(
                    listOf(stringResource(Res.string.format_dd), stringResource(Res.string.format_ddm),
                        stringResource(Res.string.format_dms)),
                    format.ordinal, Modifier.weight(1.55f)
                ) { dispatch(CompassIntent.ToggleCoordinateFormat(CoordinateFormat.entries[it])) }
            }
            if (permission == LocationPermissionState.DENIED || permission == LocationPermissionState.DENIED_ALWAYS) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.location_denied), Modifier.weight(1f),
                        fontSize = 13.sp, lineHeight = 17.sp, color = c.muted)
                    TextButton(onClick = request) {
                        Text(stringResource(if (permission == LocationPermissionState.DENIED_ALWAYS)
                            Res.string.settings else Res.string.grant))
                    }
                }
            }
            if (placeText != null) PlaceRow(placeText, rowHeight, copy)
            CoordinateRow(stringResource(Res.string.label_latitude),
                location?.let { formatter.formatLatitude(it.latitude, format) }, InstrumentIcons.LocationOn, rowHeight, copy)
            CoordinateRow(stringResource(Res.string.label_longitude),
                location?.let { formatter.formatLongitude(it.longitude, format) }, InstrumentIcons.LocationOn, rowHeight, copy)
            CoordinateRow(stringResource(Res.string.label_altitude),
                location?.altitude?.let { formatter.formatAltitude(it) }, InstrumentIcons.Terrain, rowHeight, copy)
        }
    }
}

@Composable
private fun PlaceRow(text: String, rowHeight: Dp, copy: (String, String) -> Unit) {
    val c = LocalPixelGeoColors.current
    CopyRow(stringResource(Res.string.label_place), text, rowHeight, copy) {
        Icon(InstrumentIcons.Public, null, Modifier.size(17.dp), tint = c.primary)
        FitText(text, if (rowHeight > 48.dp) 17 else 15, c.primary, Modifier.weight(1f),
            FontWeight.Medium, align = TextAlign.Start)
    }
}

@Composable
private fun CoordinateRow(label: String, value: String?, icon: ImageVector, rowHeight: Dp, copy: (String, String) -> Unit) {
    val c = LocalPixelGeoColors.current
    CopyRow(label, value, rowHeight, copy) {
        Icon(icon, null, Modifier.size(17.dp), tint = c.muted)
        FitText(label, 14, c.muted, Modifier.weight(1f), align = TextAlign.Start)
        FitText(value ?: stringResource(Res.string.empty_value), if (rowHeight > 48.dp) 19 else 17, c.ink,
            Modifier.weight(2.55f), FontWeight.Medium, mono = true, align = TextAlign.End)
    }
}

@Composable
private fun CopyRow(
    label: String, value: String?, rowHeight: Dp, copy: (String, String) -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val c = LocalPixelGeoColors.current
    val feedback = stringResource(Res.string.field_copied, label)
    val action = stringResource(Res.string.copy_field, label)
    var clicks by remember(value) { mutableIntStateOf(0) }
    LaunchedEffect(clicks) {
        if (clicks > 0) {
            delay(1500)
            clicks = 0
        }
    }
    HorizontalDivider(color = c.divider, thickness = .5.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = rowHeight)
            .clickable(value != null, action, Role.Button) {
                if (value != null) {
                    copy(value, feedback)
                    clicks++
                }
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        content()
        Crossfade(clicks > 0, label = "copy") { copied ->
            Icon(if (copied) InstrumentIcons.Check else InstrumentIcons.ContentCopy, null,
                Modifier.size(18.dp), tint = if (value == null) c.gpsNone else if (copied) c.level else c.muted)
        }
    }
}

@Composable
internal fun ActionBar(
    location: LocationModel?, placeText: String?, format: CoordinateFormat, tight: Boolean, dispatch: (CompassIntent) -> Unit,
    copy: (String, String) -> Unit
) {
    val labels = ShareTextStrings(
        stringResource(Res.string.share_text_title), stringResource(Res.string.share_text_lat),
        stringResource(Res.string.share_text_lon), stringResource(Res.string.share_text_alt),
        stringResource(Res.string.share_text_footer),
        placeLabel = stringResource(Res.string.share_text_place),
        placeText = placeText
    )
    val copied = stringResource(Res.string.copied)
    val failed = stringResource(Res.string.map_failed)
    val mapLabel = stringResource(Res.string.map_label)
    fun copyAll(message: String) {
        if (location == null) return
        val text = buildList {
            if (placeText != null) add(placeText)
            add(formatter.formatLatitude(location.latitude, format))
            add(formatter.formatLongitude(location.longitude, format))
            location.altitude?.let { add(formatter.formatAltitude(it)) }
        }
        copy(text.joinToString("\n"), message)
    }
    Row(Modifier.fillMaxWidth().height(if (tight) 40.dp else 48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Action(InstrumentIcons.ContentCopy, stringResource(Res.string.btn_copy), location != null) { copyAll(copied) }
        Action(InstrumentIcons.Map, stringResource(Res.string.btn_maps), location != null, primary = true) {
            if (location != null && !openInMaps(location.latitude, location.longitude, mapLabel)) copyAll(failed)
        }
        Action(InstrumentIcons.Share, stringResource(Res.string.btn_share), location != null) {
            dispatch(CompassIntent.ShareCoordinates(labels))
        }
    }
}

@Composable
private fun RowScope.Action(icon: ImageVector, title: String, enabled: Boolean, primary: Boolean = false, action: () -> Unit) {
    val c = LocalPixelGeoColors.current
    val ink = if (!enabled) c.gpsNone else if (primary) c.onPrimary else c.ink
    Row(
        Modifier.weight(if (primary) 1.55f else 1f).fillMaxHeight().clip(CircleShape)
            .then(if (primary) Modifier.background(if (enabled) c.primary else c.surfaceElevated) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = action).padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        FitText(title, 15, ink, Modifier.weight(1f, false), FontWeight.SemiBold)
    }
}
