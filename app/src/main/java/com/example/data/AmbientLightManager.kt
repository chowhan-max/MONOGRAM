package com.example.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.domain.AmbientAtmosphereMode
import com.example.domain.AmbientLightShaderMapper
import com.example.domain.AmbientLightSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Hardware-backed `Sensor.TYPE_LIGHT` manager for Feature 14 (Ambient Light & Twilight Adaptive Shaders).
 * Smoothly filters lux readings via EMA and combines them with the user's persisted atmosphere mode
 * so Clear Liquid Glass shaders adapt seamlessly from pitch dark to bright daylight without flicker.
 */
class AmbientLightManager(
    context: Context,
    private val sessionStore: SessionStore,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private val sensorManager: SensorManager? =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val lightSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    val hasLightSensor: Boolean = lightSensor != null

    private var currentMode: AmbientAtmosphereMode = AmbientAtmosphereMode.SENSOR_AUTO
    private var lastRawLux: Float = 120f
    private var smoothedLux: Float = 120f
    private var hasReceivedHardwareSample: Boolean = false
    private var activeConsumers = 0
    private var isSensorRegistered = false

    private val _state = MutableStateFlow(
        AmbientLightShaderMapper.mapSnapshot(
            mode = currentMode,
            rawLux = lastRawLux,
            smoothedLux = smoothedLux,
            hasLightSensor = hasLightSensor,
        ),
    )
    val state: StateFlow<AmbientLightSnapshot> = _state.asStateFlow()

    init {
        scope.launch {
            sessionStore.ambientLightModeFlow.collect { savedMode ->
                synchronized(lock) {
                    currentMode = savedMode
                    publishLocked()
                }
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val raw = event.values.firstOrNull() ?: return
            if (raw.isNaN() || raw < 0f) return
            synchronized(lock) {
                lastRawLux = raw
                smoothedLux = if (!hasReceivedHardwareSample) {
                    hasReceivedHardwareSample = true
                    raw
                } else {
                    smoothedLux * 0.76f + raw * 0.24f
                }
                publishLocked()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun setMode(mode: AmbientAtmosphereMode) {
        synchronized(lock) {
            currentMode = mode
            publishLocked()
        }
        scope.launch {
            sessionStore.setAmbientLightMode(mode)
        }
    }

    /**
     * Allows live previewing of lighting conditions (useful on emulators or while indoors).
     */
    fun injectPreviewLux(lux: Float) {
        val clamped = lux.coerceIn(0f, 10_000f)
        synchronized(lock) {
            lastRawLux = clamped
            smoothedLux = clamped
            hasReceivedHardwareSample = true
            publishLocked()
        }
    }

    fun startListening() {
        synchronized(lock) {
            activeConsumers += 1
            if (!isSensorRegistered && lightSensor != null && sensorManager != null) {
                isSensorRegistered = sensorManager.registerListener(
                    sensorListener,
                    lightSensor,
                    SensorManager.SENSOR_DELAY_UI,
                )
            }
        }
    }

    fun stopListening() {
        synchronized(lock) {
            activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
            if (activeConsumers == 0 && isSensorRegistered && sensorManager != null) {
                sensorManager.unregisterListener(sensorListener)
                isSensorRegistered = false
            }
        }
    }

    private fun publishLocked() {
        _state.value = AmbientLightShaderMapper.mapSnapshot(
            mode = currentMode,
            rawLux = lastRawLux,
            smoothedLux = smoothedLux,
            hasLightSensor = hasLightSensor,
        )
    }
}
