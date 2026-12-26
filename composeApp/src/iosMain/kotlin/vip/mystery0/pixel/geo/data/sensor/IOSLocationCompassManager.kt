package vip.mystery0.pixel.geo.data.sensor

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.CoreLocation.*
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSOperationQueue
import platform.UIKit.*
import platform.darwin.NSObject
import vip.mystery0.pixel.geo.domain.model.*
import vip.mystery0.pixel.geo.util.activeScene
import kotlin.math.*

@OptIn(ExperimentalForeignApi::class)
class IOSLocationCompassManager : CompassSensor, LocationSensor {
    private val locationManager = CLLocationManager()
    private val motionManager = CMMotionManager()
    private val heading = MutableStateFlow(CompassHeading(0f, null))
    private val attitude = MutableStateFlow<Attitude?>(null)
    private val location = MutableStateFlow<LocationModel?>(null)
    override val headingData = heading.asStateFlow()
    override val attitudeData = attitude.asStateFlow()
    override val locationData = location.asStateFlow()
    private var running = false
    private var locating = false
    private var scene: UIWindowScene? = null

    private val delegate = object : NSObject(), CLLocationManagerDelegateProtocol {
        override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
            if (!running) return
            val magnetic = didUpdateHeading.magneticHeading
            val trueNorth = didUpdateHeading.trueHeading.takeIf { it >= 0 && locating }
            val error = didUpdateHeading.headingAccuracy
            val accuracy = when {
                error < 0 -> MagneticAccuracy.UNRELIABLE
                error <= 15 -> MagneticAccuracy.HIGH
                error <= 35 -> MagneticAccuracy.MEDIUM
                else -> MagneticAccuracy.LOW
            }
            val declination = if (magnetic >= 0 && trueNorth != null) {
                ((trueNorth - magnetic + 540.0) % 360.0 - 180.0).toFloat()
            } else null
            heading.value = CompassHeading(
                if (magnetic >= 0) magnetic.toFloat() else heading.value.magneticHeading,
                trueNorth?.toFloat(), declination, accuracy
            )
        }

        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
            if (!locating) return
            val fix = didUpdateLocations.lastOrNull() as? CLLocation ?: return
            location.value = fix.coordinate.useContents {
                LocationModel(
                    latitude, longitude,
                    fix.altitude.takeIf { fix.verticalAccuracy >= 0 && it.isFinite() },
                    fix.horizontalAccuracy.takeIf { it >= 0 && it.isFinite() }
                )
            }
        }

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            updateAuthorization(manager.authorizationStatus)
        }

        override fun locationManager(manager: CLLocationManager, didChangeAuthorizationStatus: CLAuthorizationStatus) {
            updateAuthorization(didChangeAuthorizationStatus)
        }
    }

    init {
        locationManager.delegate = delegate
        locationManager.desiredAccuracy = kCLLocationAccuracyBest
        locationManager.headingFilter = kCLHeadingFilterNone
    }

    private fun updateAuthorization(status: CLAuthorizationStatus) {
        if (!running) return
        val granted = status == kCLAuthorizationStatusAuthorizedAlways ||
            status == kCLAuthorizationStatusAuthorizedWhenInUse
        if (granted && !locating) {
            locating = true
            locationManager.startUpdatingLocation()
        } else if (!granted && locating) {
            stopLocation(clearData = true)
        }
    }

    override fun restartLocationUpdates() {
        updateAuthorization(locationManager.authorizationStatus)
    }

    // 界面横向与设备横向的命名恰好相反，平放时也应沿用窗口的实际方向。
    private fun refreshOrientation(): CLDeviceOrientation {
        if (scene?.activationState != UISceneActivationStateForegroundActive) {
            scene = activeScene()
        }
        val orientation = when (scene?.interfaceOrientation) {
            UIInterfaceOrientationLandscapeLeft -> CLDeviceOrientationLandscapeRight
            UIInterfaceOrientationLandscapeRight -> CLDeviceOrientationLandscapeLeft
            UIInterfaceOrientationPortraitUpsideDown -> CLDeviceOrientationPortraitUpsideDown
            UIInterfaceOrientationPortrait -> CLDeviceOrientationPortrait
            else -> locationManager.headingOrientation
        }
        if (locationManager.headingOrientation != orientation) locationManager.headingOrientation = orientation
        return orientation
    }

    override fun start() {
        if (running) return
        running = true
        refreshOrientation()
        locationManager.startUpdatingHeading()
        restartLocationUpdates()
        if (!motionManager.isDeviceMotionAvailable()) return
        motionManager.deviceMotionUpdateInterval = 1.0 / 60
        motionManager.startDeviceMotionUpdatesToQueue(NSOperationQueue.mainQueue) { motion, error ->
            if (running && motion != null && error == null) {
                val orientation = refreshOrientation()
                // 先把重力向量旋至屏幕坐标系，再求欧拉角，避免复合倾斜时直接交换角度。
                attitude.value = motion.gravity.useContents {
                    val horizontal = when (orientation) {
                        CLDeviceOrientationLandscapeRight -> y
                        CLDeviceOrientationLandscapeLeft -> -y
                        CLDeviceOrientationPortraitUpsideDown -> -x
                        else -> x
                    }
                    val vertical = when (orientation) {
                        CLDeviceOrientationLandscapeRight -> -x
                        CLDeviceOrientationLandscapeLeft -> x
                        CLDeviceOrientationPortraitUpsideDown -> -y
                        else -> y
                    }
                    Attitude(
                        (asin(vertical.coerceIn(-1.0, 1.0)) * 180 / PI).toFloat(),
                        (atan2(horizontal, -z) * 180 / PI).toFloat()
                    )
                }
            }
        }
    }

    private fun stopLocation(clearData: Boolean) {
        if (locating) locationManager.stopUpdatingLocation()
        locating = false
        if (clearData) {
            location.value = null
            heading.value = heading.value.copy(trueHeading = null, magneticDeclination = null)
        }
    }

    override fun stop() {
        if (!running) return
        running = false
        scene = null
        stopLocation(clearData = false)
        locationManager.stopUpdatingHeading()
        motionManager.stopDeviceMotionUpdates()
    }
}
