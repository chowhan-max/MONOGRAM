package com.example.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.domain.GyroTiltMath
import com.example.domain.TiltSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hardware-backed real-time tilt controller using Android's [SensorManager].
 *
 * Sensor priority chain with automatic graceful fallbacks:
 * 1. TYPE_GAME_ROTATION_VECTOR (gyro + accel fusion, zero magnetic jitter)
 * 2. TYPE_ROTATION_VECTOR (full IMU fusion)
 * 3. TYPE_GYROSCOPE (rate integration with smooth self-centering decay)
 * 4. TYPE_ACCELEROMETER (gravity tilt fallback for budget devices lacking a gyroscope)
 * 5. No-sensor fallback (exposes hasMotionSensor = false so UI enables touch-drag 3D preview)
 */
class GyroscopeTiltManager(context: Context) {

    private val sensorManager: SensorManager? =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val activeSensor: Sensor?
    private val sensorSourceName: String

    init {
        val gameRot = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val rotVec = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gyro = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        when {
            gameRot != null -> {
                activeSensor = gameRot
                sensorSourceName = "game_rotation_vector"
            }
            rotVec != null -> {
                activeSensor = rotVec
                sensorSourceName = "rotation_vector"
            }
            gyro != null -> {
                activeSensor = gyro
                sensorSourceName = "gyroscope"
            }
            accel != null -> {
                activeSensor = accel
                sensorSourceName = "accelerometer"
            }
            else -> {
                activeSensor = null
                sensorSourceName = "none"
            }
        }
    }

    val hasMotionSensor: Boolean
        get() = activeSensor != null

    private val _tilt = MutableStateFlow(
        TiltSample(
            tiltX = 0f,
            tiltY = 0f,
            hasMotionSensor = activeSensor != null,
            sensorSource = sensorSourceName,
        ),
    )
    val tilt: StateFlow<TiltSample> = _tilt.asStateFlow()

    private var activeConsumers = 0
    private var isRegistered = false

    // Baseline hold orientation (in radians) so any comfortable holding posture centers at (0, 0)
    private var hasBaseline = false
    private var baselineRollRad = 0f
    private var baselinePitchRad = 0f

    // Low-pass filtered output state
    private var filteredX = 0f
    private var filteredY = 0f
    private var lastGyroTimestampNs = 0L

    // Reusable matrices to avoid per-frame GC allocations in onSensorChanged
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_GAME_ROTATION_VECTOR,
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    // orientationAngles[1] = pitch, orientationAngles[2] = roll
                    val pitchRad = orientationAngles[1]
                    val rollRad = orientationAngles[2]
                    processAbsoluteOrientation(rollRad, pitchRad)
                }

                Sensor.TYPE_ACCELEROMETER -> {
                    if (event.values.size >= 3) {
                        val (rollRad, pitchRad) = GyroTiltMath.gravityToAnglesRad(
                            ax = event.values[0],
                            ay = event.values[1],
                            az = event.values[2],
                        )
                        processAbsoluteOrientation(rollRad, pitchRad)
                    }
                }

                Sensor.TYPE_GYROSCOPE -> {
                    if (event.values.size >= 2) {
                        val nowNs = event.timestamp
                        if (lastGyroTimestampNs != 0L) {
                            val dtSec = (nowNs - lastGyroTimestampNs) * 1e-9f
                            val nextX = GyroTiltMath.integrateGyroWithDecay(
                                previousTilt = filteredX,
                                angularVelRadPerSec = event.values[1],
                                dtSec = dtSec,
                            )
                            val nextY = GyroTiltMath.integrateGyroWithDecay(
                                previousTilt = filteredY,
                                angularVelRadPerSec = event.values[0],
                                dtSec = dtSec,
                            )
                            filteredX = nextX
                            filteredY = nextY
                            emitTilt(filteredX, filteredY)
                        }
                        lastGyroTimestampNs = nowNs
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun processAbsoluteOrientation(rollRad: Float, pitchRad: Float) {
        if (!hasBaseline) {
            baselineRollRad = rollRad
            baselinePitchRad = pitchRad
            hasBaseline = true
        } else {
            // Very gentle adaptive recentering (0.4% per sample) so changing posture stays natural
            baselineRollRad += GyroTiltMath.shortestAngleDeltaRad(rollRad, baselineRollRad) * 0.004f
            baselinePitchRad += GyroTiltMath.shortestAngleDeltaRad(pitchRad, baselinePitchRad) * 0.004f
        }

        val deltaRoll = GyroTiltMath.shortestAngleDeltaRad(rollRad, baselineRollRad)
        val deltaPitch = GyroTiltMath.shortestAngleDeltaRad(pitchRad, baselinePitchRad)

        val rawX = GyroTiltMath.normalizeAngleRadToTilt(deltaRoll, maxAngleRad = 0.40f)
        val rawY = GyroTiltMath.normalizeAngleRadToTilt(deltaPitch, maxAngleRad = 0.38f)

        filteredX = GyroTiltMath.lowPassFilter(filteredX, rawX, alpha = 0.18f)
        filteredY = GyroTiltMath.lowPassFilter(filteredY, rawY, alpha = 0.18f)

        emitTilt(
            GyroTiltMath.applyDeadzone(filteredX, threshold = 0.01f),
            GyroTiltMath.applyDeadzone(filteredY, threshold = 0.01f),
        )
    }

    private fun emitTilt(x: Float, y: Float) {
        val prev = _tilt.value
        if (kotlin.math.abs(prev.tiltX - x) < 0.003f && kotlin.math.abs(prev.tiltY - y) < 0.003f) {
            return
        }
        _tilt.value = TiltSample(
            tiltX = x,
            tiltY = y,
            hasMotionSensor = true,
            sensorSource = sensorSourceName,
        )
    }

    /**
     * Immediately resets the neutral "zero tilt" angle to the user's current hand position.
     */
    @Synchronized
    fun recenter() {
        hasBaseline = false
        filteredX = 0f
        filteredY = 0f
        lastGyroTimestampNs = 0L
        _tilt.value = TiltSample(
            tiltX = 0f,
            tiltY = 0f,
            hasMotionSensor = activeSensor != null,
            sensorSource = sensorSourceName,
        )
    }

    @Synchronized
    fun startListening() {
        activeConsumers++
        val manager = sensorManager
        val sensor = activeSensor
        if (isRegistered || sensor == null || manager == null) return
        hasBaseline = false
        lastGyroTimestampNs = 0L
        val registered = runCatching {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)
        isRegistered = registered
    }

    @Synchronized
    fun stopListening() {
        activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
        if (activeConsumers == 0 && isRegistered) {
            runCatching { sensorManager?.unregisterListener(listener) }
            isRegistered = false
        }
    }
}
