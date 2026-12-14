package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.domain.FluidPhysicsSimulator
import com.example.domain.FluidPhysicsSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Hardware-backed Zero-Static "Fluid Physics" controller:
 * - Reads `TYPE_LINEAR_ACCELERATION` (or `TYPE_ACCELEROMETER` fallback) so shaking
 *   the phone literally sloshes the liquid-glass cards with underdamped 2D spring physics.
 * - Accepts touch velocity, scroll velocity (for fast-scroll chromatic aberration),
 *   and Like/tap shockwaves from any screen.
 * - Optional opt-in `AudioRecord` ambient sound level listener so ambient music/voice
 *   creates live capillary ripples across the clear liquid glass.
 * - Automatically idles the 60fps integrator when energy decays to zero (zero battery drain).
 */
class FluidPhysicsManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val simulator = FluidPhysicsSimulator()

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

    init {
        simulator.configureHardware(hasAccelerometer)
    }

    private val _state = MutableStateFlow(simulator.snapshot())
    val state: StateFlow<FluidPhysicsSnapshot> = _state.asStateFlow()

    private var activeConsumers = 0
    private var isSensorRegistered = false
    private var simJob: Job? = null
    private var ambientAudioJob: Job? = null

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 3) return
            val wakesLoop: Boolean
            synchronized(lock) {
                if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
                    simulator.onLinearAcceleration(event.values[0], event.values[1], event.values[2])
                } else {
                    simulator.onRawAccelerometer(event.values[0], event.values[1], event.values[2])
                }
                wakesLoop = simulator.snapshot().hasActiveMotion
            }
            if (wakesLoop) {
                ensureSimulationRunning()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Triggers an expanding physical refractive shockwave across the glass surface
     * (e.g. tapping Like, double-tapping a post, or interacting with a hero card).
     */
    fun triggerShockwave(
        originX: Float = 0.5f,
        originY: Float = 0.5f,
        strength: Float = 1.0f,
        warmth: Float = 1.0f,
    ) {
        synchronized(lock) {
            simulator.triggerShockwave(
                originX = originX,
                originY = originY,
                strength = strength,
                warmth = warmth,
            )
            _state.value = simulator.snapshot()
        }
        ensureSimulationRunning()
    }

    /**
     * Feeds vertical scroll delta (px over [dtSec]) so fast scrolling bends light
     * with subtle chromatic aberration across glass edges.
     */
    fun onScrollDelta(deltaPx: Float, dtSec: Float = 0.016f) {
        val velPxPerSec = deltaPx / dtSec.coerceAtLeast(0.004f)
        synchronized(lock) {
            simulator.onScrollVelocityPxPerSec(velPxPerSec)
            _state.value = simulator.snapshot()
        }
        ensureSimulationRunning()
    }

    /**
     * Feeds pointer drag velocity (px/sec) into fluid ripples and edge dispersion.
     */
    fun onTouchVelocity(vxPxPerSec: Float, vyPxPerSec: Float) {
        synchronized(lock) {
            simulator.onTouchVelocityPxPerSec(vxPxPerSec, vyPxPerSec)
        }
        ensureSimulationRunning()
    }

    /**
     * Synthetic shake impulse so users on emulators without physical accelerometers
     * can still experience and test liquid-glass sloshing.
     */
    fun triggerShakeTestImpulse() {
        synchronized(lock) {
            simulator.injectShakeImpulse()
            simulator.triggerShockwave(0.5f, 0.45f, strength = 0.9f, warmth = 0.25f)
            _state.value = simulator.snapshot()
        }
        ensureSimulationRunning()
    }

    /**
     * Opt-in ambient sound reactivity tying real microphone loudness to live
     * capillary waves on the liquid glass surface.
     */
    fun setAmbientSoundEnabled(enabled: Boolean) {
        synchronized(lock) {
            simulator.setAmbientSoundEnabled(enabled)
            _state.value = simulator.snapshot()
        }
        if (enabled) {
            startAmbientAudioLoop()
            ensureSimulationRunning()
        } else {
            stopAmbientAudioLoop()
        }
    }

    @Synchronized
    fun startListening() {
        activeConsumers++
        val manager = sensorManager
        val sensor = activeSensor
        if (!isSensorRegistered && manager != null && sensor != null) {
            isSensorRegistered = runCatching {
                manager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME)
            }.getOrDefault(false)
        }
        if (_state.value.isAmbientSoundEnabled) {
            startAmbientAudioLoop()
            ensureSimulationRunning()
        }
    }

    @Synchronized
    fun stopListening() {
        activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
        if (activeConsumers == 0) {
            if (isSensorRegistered) {
                runCatching { sensorManager?.unregisterListener(sensorListener) }
                isSensorRegistered = false
            }
            stopAmbientAudioLoop()
            simJob?.cancel()
            simJob = null
        }
    }

    private fun ensureSimulationRunning() {
        if (simJob?.isActive == true) return
        simJob = scope.launch {
            var lastNs = System.nanoTime()
            while (currentCoroutineContext().isActive) {
                delay(16L) // ~60fps physics step
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastNs) * 1e-9f).coerceIn(0.004f, 0.045f)
                lastNs = nowNs

                val snap = synchronized(lock) {
                    simulator.step(dtSec)
                }
                _state.value = snap
                if (!snap.hasActiveMotion && !snap.isAmbientSoundEnabled) {
                    break
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAmbientAudioLoop() {
        if (ambientAudioJob?.isActive == true) return
        if (!hasRecordAudioPermission()) {
            synchronized(lock) {
                simulator.setAmbientSoundEnabled(false)
                _state.value = simulator.snapshot()
            }
            return
        }

        ambientAudioJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                synchronized(lock) {
                    simulator.setAmbientSoundEnabled(false)
                    _state.value = simulator.snapshot()
                }
                return@launch
            }

            val frameSize = 512
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, frameSize * 4),
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                synchronized(lock) {
                    simulator.setAmbientSoundEnabled(false)
                    _state.value = simulator.snapshot()
                }
                return@launch
            }

            val buf = ShortArray(frameSize)
            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) return@launch
                while (currentCoroutineContext().isActive) {
                    val read = recorder.read(buf, 0, frameSize)
                    if (read <= 0) {
                        if (read < 0) break
                        continue
                    }
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val v = buf[i] / 32768.0
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val norm = ((rms - 0.012f) * 4.5f).coerceIn(0f, 1f)
                    synchronized(lock) {
                        simulator.onAmbientSoundLevel(norm)
                    }
                }
            } catch (_: Throwable) {
                // Gracefully release if another audio stream (e.g. WebRTC call) preempts the mic
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                synchronized(lock) {
                    simulator.onAmbientSoundLevel(0f)
                }
            }
        }
    }

    private fun stopAmbientAudioLoop() {
        ambientAudioJob?.cancel()
        ambientAudioJob = null
        synchronized(lock) {
            simulator.onAmbientSoundLevel(0f)
        }
    }
}
