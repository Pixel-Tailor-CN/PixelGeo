package vip.mystery0.pixel.geo.data.sensor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.*
import android.hardware.display.DisplayManager
import android.os.Looper
import android.view.Display
import android.view.Surface
import com.google.android.gms.location.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import vip.mystery0.pixel.geo.domain.model.*

class AndroidCompassSensor(
    private val context: Context,
    private val fusedLocationClient: FusedLocationProviderClient
) : CompassSensor, LocationSensor {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    private val rotation = sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val heading = MutableStateFlow(CompassHeading(0f, null))
    private val attitude = MutableStateFlow<Attitude?>(null)
    private val location = MutableStateFlow<LocationModel?>(null)
    override val headingData = heading.asStateFlow()
    override val attitudeData = attitude.asStateFlow()
    override val locationData = location.asStateFlow()

    private val matrix = FloatArray(9)
    private val screenMatrix = FloatArray(9)
    private val angles = FloatArray(3)
    private var running = false
    private var activeCallback: LocationCallback? = null

    private fun publish(magnetic: Float, declination: Float?) {
        heading.value = heading.value.copy(
            magneticHeading = magnetic,
            trueHeading = declination?.let { (magnetic + it + 360f) % 360f },
            magneticDeclination = declination
        )
    }

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!running) return
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            // 使用显示器相对自然方向的旋转角，也适用于自然横屏的平板。
            when (display?.rotation) {
                Surface.ROTATION_90 -> remap(SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X)
                Surface.ROTATION_180 -> remap(SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y)
                Surface.ROTATION_270 -> remap(SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X)
                else -> remap(SensorManager.AXIS_X, SensorManager.AXIS_Y)
            }
            SensorManager.getOrientation(screenMatrix, angles)
            publish((degrees(0) + 360f) % 360f, heading.value.magneticDeclination)
            attitude.value = Attitude(degrees(1), degrees(2))
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            heading.value = heading.value.copy(accuracy = when (accuracy) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> MagneticAccuracy.HIGH
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> MagneticAccuracy.MEDIUM
                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> MagneticAccuracy.LOW
                SensorManager.SENSOR_STATUS_UNRELIABLE -> MagneticAccuracy.UNRELIABLE
                else -> MagneticAccuracy.UNKNOWN
            })
        }
    }

    private fun remap(x: Int, y: Int) = SensorManager.remapCoordinateSystem(matrix, x, y, screenMatrix)
    private fun degrees(index: Int) = Math.toDegrees(angles[index].toDouble()).toFloat()

    override fun start() {
        if (running) return
        running = true
        rotation?.let { sensors?.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        restartLocationUpdates()
    }

    override fun restartLocationUpdates() {
        if (!running || activeCallback != null) return
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) return

        val handleFix: (android.location.Location) -> Unit = { fix ->
            val altitude = fix.altitude.takeIf { fix.hasAltitude() && it.isFinite() }
            val accuracy = fix.accuracy.toDouble().takeIf { fix.hasAccuracy() && it.isFinite() && it >= 0 }
            location.value = LocationModel(fix.latitude, fix.longitude, altitude, accuracy)
            // 每次定位仅计算一次地磁场。缺少高度时仅在模型估算中采用海平面。
            val declination = GeomagneticField(
                fix.latitude.toFloat(), fix.longitude.toFloat(), altitude?.toFloat() ?: 0f,
                System.currentTimeMillis()
            ).declination
            publish(heading.value.magneticHeading, declination)
        }
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                if (activeCallback !== this) return
                val fix = result.lastLocation ?: return
                handleFix(fix)
            }
        }
        activeCallback = callback
        try {
            if (location.value == null) {
                fusedLocationClient.lastLocation.addOnSuccessListener { fix ->
                    if (activeCallback === callback && location.value == null && fix != null) {
                        handleFix(fix)
                    }
                }
            }
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
            fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { if (activeCallback === callback) activeCallback = null }
        } catch (_: SecurityException) {
            activeCallback = null
        }
    }

    override fun stop() {
        if (!running) return
        running = false
        sensors?.unregisterListener(listener)
        activeCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        activeCallback = null
    }
}
