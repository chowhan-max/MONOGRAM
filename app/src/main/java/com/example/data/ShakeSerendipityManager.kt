package com.example.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.example.domain.HapticPulsePreset
import com.example.domain.ShakeEvent
import com.example.domain.ShakeGestureDetector
import com.example.domain.ShakeSensitivity
import com.example.domain.ShakeSerendipityState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Hardware-backed Kinetic Shake-to-Shuffle & Motion Serendipity sensor manager (Feature 15).
 *
 * Uses `Sensor.TYPE_LINEAR_ACCELERATION` (or `Sensor.TYPE_ACCELEROMETER` fallback) to detect
 * intentional kinetic wrist shakes, emits [ShakeEvent]s to interested screens, persists user
 * sensitivity/enabled settings in [SessionStore], and couples every trigger with fluid-glass
 * slosh physics and tactile haptic confirmation.
 */
class ShakeSerendipityManager(
    context: Context,
    private val sessionStore: SessionStore,
    private val fluidPhysicsManager: FluidPhysicsManager,
    private val hapticPulseManager: HapticPulseManager,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val detector = ShakeGestureDetector()

    private val sensorManager: SensorManager? =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val linearAccelSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val rawAccelSensor: Sensor? =
        if (linearAccelSensor == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } else {
            null
        }
    private val activeSensor: Sensor? = linearAccelSensor ?: rawAccelSensor
    val hasAccelerometer: Boolean = activeSensor != null

    private val _state = MutableStateFlow(
        ShakeSerendipityState(
            hasAccelerometer = hasAccelerometer,
        ),
    )
    val state: StateFlow<ShakeSerendipityState> = _state.asStateFlow()

    private val _shakeEvents = MutableSharedFlow<ShakeEvent>(extraBufferCapacity = 4)
    val shakeEvents: SharedFlow<ShakeEvent> = _shakeEvents.asSharedFlow()

    private var activeConsumers = 0
    private var isSensorRegistered = false
    private var lastUiTelemetryUpdateMs = 0L

    init {
        scope.launch {
            combine(
                sessionStore.shakeSerendipityEnabledFlow,
                sessionStore.shakeSensitivityFlow,
            ) { enabled, sensitivity ->
                enabled to sensitivity
            }.collect { (enabled, sensitivity) ->
                _state.update { current ->
                    current.copy(
                        isEnabled = enabled,
                        sensitivity = sensitivity,
                        currentGForce = if (enabled) current.currentGForce else 0f,
                        chargeProgress = if (enabled) current.chargeProgress else 0f,
                    )
                }
                if (!enabled) {
                    synchronized(lock) { detector.reset() }
                }
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 3) return
            val snap = _state.value
            if (!snap.isEnabled) return

            val nowMs = SystemClock.elapsedRealtime()
            val triggered: ShakeEvent?
            val linearG: Float
            val charge: Float

            synchronized(lock) {
                triggered = if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                    detector.onLinearAcceleration(
                        ax = event.values[0],
                        ay = event.values[1],
                        az = event.values[2],
                        nowMs = nowMs,
                        sensitivity = snap.sensitivity,
                    )
                } else {
                    detector.onRawAccelerometer(
                        x = event.values[0],
                        y = event.values[1],
                        z = event.values[2],
                        nowMs = nowMs,
                        sensitivity = snap.sensitivity,
                    )
                }
                linearG = detector.lastLinearG
                charge = detector.chargeProgress
            }

            if (triggered != null) {
                dispatchShakeTrigger(triggered)
            } else if (nowMs - lastUiTelemetryUpdateMs >= 80L) {
                lastUiTelemetryUpdateMs = nowMs
                _state.update { cur ->
                    cur.copy(
                        currentGForce = linearG,
                        chargeProgress = charge,
                    )
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { cur ->
            cur.copy(
                isEnabled = enabled,
                currentGForce = if (enabled) cur.currentGForce else 0f,
                chargeProgress = if (enabled) cur.chargeProgress else 0f,
            )
        }
        if (!enabled) {
            synchronized(lock) { detector.reset() }
        }
        scope.launch {
            sessionStore.setShakeSerendipityEnabled(enabled)
        }
    }

    fun setSensitivity(sensitivity: ShakeSensitivity) {
        _state.update { it.copy(sensitivity = sensitivity) }
        synchronized(lock) { detector.reset() }
        scope.launch {
            sessionStore.setShakeSensitivity(sensitivity)
        }
    }

    /**
     * Triggers an immediate kinetic serendipity shake pulse (ideal for accessibility,
     * one-handed tapping, or devices/emulators without physical accelerometer input).
     */
    fun triggerManualShake() {
        val peak = _state.value.sensitivity.triggerGThreshold + 0.45f
        val event = ShakeEvent(
            peakG = peak,
            timestampMs = SystemClock.elapsedRealtime(),
            isManualTrigger = true,
        )
        dispatchShakeTrigger(event)
    }

    private fun dispatchShakeTrigger(event: ShakeEvent) {
        fluidPhysicsManager.triggerShakeTestImpulse()
        hapticPulseManager.playPulse(
            preset = HapticPulsePreset.EXCITED_SPARK,
            intensity = 0.72f,
        )
        _state.update { cur ->
            cur.copy(
                currentGForce = event.peakG,
                chargeProgress = 1f,
                shakeCount = cur.shakeCount + 1,
                lastShakeTimestampMs = event.timestampMs,
            )
        }
        _shakeEvents.tryEmit(event)
    }

    @Synchronized
    fun startListening() {
        activeConsumers++
        val manager = sensorManager
        val sensor = activeSensor
        if (!isSensorRegistered && manager != null && sensor != null) {
            isSensorRegistered = runCatching {
                manager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_UI)
            }.getOrDefault(false)
        }
    }

    @Synchronized
    fun stopListening() {
        activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
        if (activeConsumers == 0 && isSensorRegistered) {
            runCatching { sensorManager?.unregisterListener(sensorListener) }
            isSensorRegistered = false
            synchronized(lock) { detector.reset() }
        }
    }
}
