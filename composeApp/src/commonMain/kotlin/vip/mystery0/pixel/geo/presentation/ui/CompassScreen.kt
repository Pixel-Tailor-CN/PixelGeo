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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.icerock.moko.permissions.*
import dev.icerock.moko.permissions.compose.BindEffect
import dev.icerock.moko.permissions.compose.rememberPermissionsControllerFactory
import dev.icerock.moko.permissions.location.LOCATION
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel
import vip.mystery0.pixel.geo.util.*

@Composable
private fun bindSensors(model: CompassViewModel): () -> Unit {
    val factory = rememberPermissionsControllerFactory()
    val controller = remember(factory) { factory.createPermissionsController() }
    BindEffect(controller)
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var requesting by remember { mutableStateOf(false) }

    fun notify(state: LocationPermissionState) = model.handleIntent(CompassIntent.PermissionChanged(state))
    fun request() {
        if (requesting) return
        requesting = true
        scope.launch {
            try {
                controller.providePermission(Permission.LOCATION)
                notify(LocationPermissionState.GRANTED)
            } catch (_: DeniedAlwaysException) {
                notify(LocationPermissionState.DENIED_ALWAYS)
            } catch (_: DeniedException) {
                notify(LocationPermissionState.DENIED)
            } catch (_: RequestCanceledException) {
                notify(LocationPermissionState.DENIED)
            } finally {
                requesting = false
            }
        }
    }

    DisposableEffect(lifecycle, controller, model) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> model.startSensors()
                Lifecycle.Event.ON_STOP -> model.stopSensors()
                Lifecycle.Event.ON_RESUME -> scope.launch {
                    if (requesting) return@launch
                    val previous = model.uiState.value.locationPermissionState
                    when (controller.getPermissionState(Permission.LOCATION)) {
                        PermissionState.Granted -> notify(LocationPermissionState.GRANTED)
                        PermissionState.DeniedAlways -> notify(LocationPermissionState.DENIED_ALWAYS)
                        PermissionState.Denied -> notify(LocationPermissionState.DENIED)
                        else -> when (previous) {
                            LocationPermissionState.UNKNOWN -> request()
                            LocationPermissionState.DENIED_ALWAYS -> Unit
                            else -> notify(LocationPermissionState.DENIED)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            model.stopSensors()
        }
    }
    return {
        if (model.uiState.value.locationPermissionState == LocationPermissionState.DENIED_ALWAYS) {
            controller.openAppSettings()
        } else request()
    }
}

@Composable
fun CompassScreen(viewModel: CompassViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permission = bindSensors(viewModel)
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val copy: (String, String) -> Unit = remember(haptic) {
        { value, message ->
            copyToClipboard(AnnotatedString(value))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                withTimeoutOrNull(1_500) { snackbar.showSnackbar(message) }
            }
        }
    }
    LaunchedEffect(viewModel) { viewModel.shareRequests.collect { shareText(it) } }
    val dispatch = remember(viewModel) { viewModel::handleIntent }
    val locale = stringResource(Res.string.place_locale)
    val nearby = stringResource(Res.string.place_nearby)
    val placeText = remember(state.place, locale, nearby) { state.place?.format(locale, nearby) }
    val colors = LocalPixelGeoColors.current
    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        val landscape = maxWidth > maxHeight
        val tablet = if (landscape) maxWidth >= 840.dp else maxWidth >= 600.dp
        val compact = maxHeight < if (landscape) 390.dp else 680.dp
        val tight = maxHeight < if (landscape) 310.dp else 590.dp
        val inset = when {
            compact -> 8.dp
            tablet -> 24.dp
            else -> 16.dp
        }
        val gap = when {
            compact -> 2.dp
            tablet -> 16.dp
            else -> 8.dp
        }
        val screen = Modifier.widthIn(max = if (landscape) 1120.dp else 640.dp)
            .fillMaxSize().padding(horizontal = inset, vertical = gap)
        val status = @Composable {
            TopStatusBar(state.northMode, state.heading.magneticDeclination, state.heading.accuracy, tight, dispatch)
            if (state.showCalibration) CalibrationTipBanner { dispatch(CompassIntent.ToggleCalibration) }
        }
        val panel = @Composable { modifier: Modifier ->
            LocationDataPanel(
                state.location, placeText, state.gpsSignalQuality, state.coordinateFormat,
                state.locationPermissionState, permission, dispatch, copy, tight, tablet && !compact, modifier
            )
        }
        val actions = @Composable {
            ActionBar(state.location, placeText, state.coordinateFormat, tight, dispatch, copy)
        }
        if (landscape) {
            Row(screen, horizontalArrangement = Arrangement.spacedBy(if (tablet) 28.dp else 16.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    DirectionInstrument(state, compact, tablet, tight, dispatch)
                }
                Column(
                    Modifier.weight(1.05f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically)
                ) {
                    status()
                    panel(Modifier.weight(1f, fill = false))
                    actions()
                }
            }
        } else {
            val panelHeight = if (tight) (maxHeight - 300.dp).coerceIn(156.dp, 184.dp)
                else (maxHeight - 390.dp).coerceIn(208.dp, 296.dp)
            Column(
                screen, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically)
            ) {
                status()
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    DirectionInstrument(state, compact, tablet, tight, dispatch)
                }
                panel(Modifier.heightIn(max = panelHeight))
                actions()
            }
        }
        // 避开系统剪贴板预览和底部操作，横屏时落在双栏之间。
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).padding(top = gap + 4.dp)) { data ->
            Surface(
                color = colors.surfacePressed, contentColor = colors.ink, shape = CircleShape,
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text(data.visuals.message, Modifier.padding(horizontal = 18.dp, vertical = 9.dp), fontSize = 14.sp)
            }
        }
    }
}
