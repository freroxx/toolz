/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.*

/** DEV-SPOOF: sampling rate of the simulated heading stream (milliseconds). */
private const val SPOOF_TICK_MS = 100L

data class CompassState(
    val azimuth: Float = 0f,
    val displayAzimuth: Float = 0f, // Normalized 0-360 for UI text
    val targetHeading: Float? = null,
    val isFullScreen: Boolean = false,
    val qiblaAngle: Float? = null,
    val showQibla: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Int = 0,
    val isLevel: Boolean = true,
    val pitch: Float = 0f,
    val roll: Float = 0f
)

@HiltViewModel
class CompassViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel(), SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _uiState = MutableStateFlow(CompassState())
    val uiState: StateFlow<CompassState> = _uiState.asStateFlow()

    private var lastAccelerometer = FloatArray(3)
    private var lastMagnetometer = FloatArray(3)
    private var lastAccelerometerSet = false
    private var lastMagnetometerSet = false
    
    private var currentAzimuth = 0f
    /** DEV-SPOOF only: the synthetic heading ticker replacing real sensors. */
    private var spoofTicker: Job? = null
    /** True while the screen wants the compass running (start/stopListening parity). */
    private var listeningHardware = false

    init {
        // DEV-SPOOF: live switch — sandbox freezes compass hardware, the simulated
        // heading takes over; leaving the sandbox re-arms the real listeners.
        viewModelScope.launch {
            gate.active(com.frerox.toolz.data.developer.DevToolId.SENSORS).collect { spoofed ->
                if (spoofed) {
                    sensorManager.unregisterListener(this@CompassViewModel)
                    startSpoofTicker()
                } else {
                    stopSpoofTicker()
                    if (listeningHardware) startListening()
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.showQibla.collect { show ->
                _uiState.update { it.copy(showQibla = show) }
                if (show) updateLocationAndQibla()
            }
        }
    }

    /** Kicks the sandboxed heading stream (idempotent). */
    private fun startSpoofTicker() {
        if (spoofTicker?.isActive == true) return
        spoofTicker = viewModelScope.launch {
            while (true) {
                val deg = com.frerox.toolz.data.developer.SpoofSim
                    .headingDeg(SystemClock.elapsedRealtime(), gate.params.value)
                _uiState.update {
                    it.copy(
                        azimuth = deg,
                        displayAzimuth = deg,
                        qiblaAngle = (deg + 118f) % 360f,
                        accuracy = 3,
                        isLevel = true,
                    )
                }
                delay(SPOOF_TICK_MS)
            }
        }
        android.util.Log.w(
            "DevSpoof",
            "Compass sandbox active — sensors off, drifting around ${gate.params.value.compassDeg}°",
        )
    }

    private fun stopSpoofTicker() {
        spoofTicker?.cancel()
        spoofTicker = null
    }

    @SuppressLint("MissingPermission")
    private fun updateLocationAndQibla() {
        // DEV-SPOOF: no real GPS lookup while sandboxed — the ticker's fake
        // qibla offset stands in.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SENSORS)) return
        try {
            val lastKnown = try {
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            } catch (e: Exception) {
                null
            }

            if (lastKnown != null) {
                applyLocation(lastKnown)
            }

            val provider = when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> LocationManager.PASSIVE_PROVIDER
            }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                locationManager.getCurrentLocation(
                    provider,
                    null,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    location?.let { applyLocation(it) }
                }
            } else {
                @Suppress("DEPRECATION")
                locationManager.requestSingleUpdate(
                    provider,
                    { location -> applyLocation(location) },
                    android.os.Looper.getMainLooper()
                )
            }
        } catch (e: SecurityException) {
        } catch (e: Exception) {}
    }

    private fun applyLocation(location: Location) {
        val qibla = calculateQibla(location.latitude, location.longitude)
        _uiState.update { state -> 
            state.copy(
                qiblaAngle = qibla,
                latitude = location.latitude,
                longitude = location.longitude
            )
        }
    }

    private fun calculateQibla(lat: Double, lng: Double): Float {
        val kaabaLat = Math.toRadians(21.422487)
        val kaabaLng = Math.toRadians(39.826206)
        
        val latRad = Math.toRadians(lat)
        val lngRad = Math.toRadians(lng)
        
        val y = sin(kaabaLng - lngRad)
        val x = cos(latRad) * tan(kaabaLat) - sin(latRad) * cos(kaabaLng - lngRad)
        
        var qibla = Math.toDegrees(atan2(y, x)).toFloat()
        return (qibla + 360) % 360
    }

    fun startListening() {
        listeningHardware = true
        // DEV-SPOOF: never register compass hardware while sandboxed — run the
        // simulated heading instead.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SENSORS)) {
            startSpoofTicker()
            return
        }
        if (rotationVector != null) {
            sensorManager.registerListener(this, rotationVector, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            magnetometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        }
    }

    fun stopListening() {
        listeningHardware = false
        // DEV-SPOOF: the simulated heading lives only while the screen is up.
        stopSpoofTicker()
        sensorManager.unregisterListener(this)
    }

    fun setTargetHeading(heading: Float?) {
        _uiState.update { it.copy(targetHeading = heading) }
    }

    fun toggleFullScreen() {
        _uiState.update { it.copy(isFullScreen = !it.isFullScreen) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        // DEV-SPOOF: ignore real hardware while sandboxed.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SENSORS)) return
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientation)
        } else {
            if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                System.arraycopy(event.values, 0, lastAccelerometer, 0, 3)
                lastAccelerometerSet = true
            } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                System.arraycopy(event.values, 0, lastMagnetometer, 0, 3)
                lastMagnetometerSet = true
            }

            if (lastAccelerometerSet && lastMagnetometerSet) {
                if (SensorManager.getRotationMatrix(rotationMatrix, null, lastAccelerometer, lastMagnetometer)) {
                    SensorManager.getOrientation(rotationMatrix, orientation)
                } else return
            } else return
        }

        var azimuthInDegrees = Math.toDegrees(orientation[0].toDouble()).toFloat()
        val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
        val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()

        _uiState.value.latitude?.let { lat ->
            _uiState.value.longitude?.let { lng ->
                val declination = GeomagneticField(
                    lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()
                ).declination
                azimuthInDegrees += declination
            }
        }

        // Fix: Smooth rotation without 360-degree jump
        val targetAzimuth = (azimuthInDegrees + 360) % 360
        val delta = shortestAngleDist(currentAzimuth % 360, targetAzimuth)
        currentAzimuth += delta
        
        _uiState.update { it.copy(
            azimuth = currentAzimuth,
            displayAzimuth = targetAzimuth,
            pitch = pitch,
            roll = roll,
            isLevel = abs(pitch) < 5 && abs(roll) < 5
        ) }
    }
    
    private fun shortestAngleDist(a: Float, b: Float): Float {
        var d = b - a
        while (d < -180) d += 360
        while (d > 180) d -= 360
        return d
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.SENSORS)) return
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            _uiState.update { it.copy(accuracy = accuracy) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopListening()
    }
}
