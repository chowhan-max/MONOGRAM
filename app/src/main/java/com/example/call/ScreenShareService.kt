package com.example.call

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Base64
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class ScreenFramePacket(
    val base64Jpeg: String,
    val width: Int,
    val height: Int,
)

/**
 * Process-local reactive hub connecting [ScreenShareService] (Android MediaProjection)
 * to the active WebRTC call UI.
 */
object ScreenShareHub {
    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    private val _frames = MutableSharedFlow<ScreenFramePacket>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val frames: SharedFlow<ScreenFramePacket> = _frames.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    internal fun setSharing(active: Boolean) {
        _isSharing.value = active
    }

    internal fun emitFrame(packet: ScreenFramePacket) {
        _frames.tryEmit(packet)
    }

    internal fun emitError(message: String) {
        _errors.tryEmit(message)
    }
}

/**
 * Play-compliant Foreground Service (`foregroundServiceType="mediaProjection"`) that captures
 * the device screen via Android's official [MediaProjection] API and streams compact JPEG frames
 * to the live WebRTC call (works across both Voice and Video calls, 1-on-1 and Group).
 */
class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastFrameEmitMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system")
            stopCaptureAndSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenShareHub.emitError("Screen sharing permission was cancelled.")
                    stopCaptureAndSelf()
                    return START_NOT_STICKY
                }

                // Android 14+ requires startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                // BEFORE calling MediaProjectionManager.getMediaProjection().
                try {
                    val notification = buildNotification()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    startMediaProjection(resultCode, resultData)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start screen share foreground service", e)
                    ScreenShareHub.emitError("Could not start screen share: ${e.message ?: "System denied access"}")
                    stopCaptureAndSelf()
                }
            }
            else -> stopCaptureAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun startMediaProjection(resultCode: Int, data: Intent) {
        tearDownProjection()

        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        val projection = manager?.getMediaProjection(resultCode, data)
        if (projection == null) {
            ScreenShareHub.emitError("Screen capture session could not be created.")
            stopCaptureAndSelf()
            return
        }

        val thread = HandlerThread("MonogramScreenShare").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler

        projection.registerCallback(projectionCallback, handler)
        mediaProjection = projection

        val (targetW, targetH, densityDpi) = computeCaptureDimensions()
        val reader = ImageReader.newInstance(targetW, targetH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ r ->
            val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameEmitMs < FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                lastFrameEmitMs = now

                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * targetW
                val paddedWidth = targetW + (rowPadding / pixelStride.coerceAtLeast(1))

                val rawBitmap = Bitmap.createBitmap(paddedWidth, targetH, Bitmap.Config.ARGB_8888)
                rawBitmap.copyPixelsFromBuffer(buffer)

                val croppedBitmap = if (paddedWidth > targetW) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, targetW, targetH).also { rawBitmap.recycle() }
                } else {
                    rawBitmap
                }

                val jpegStream = ByteArrayOutputStream(32 * 1024)
                croppedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, jpegStream)
                croppedBitmap.recycle()

                val base64 = Base64.encodeToString(jpegStream.toByteArray(), Base64.NO_WRAP)
                ScreenShareHub.emitFrame(ScreenFramePacket(base64, targetW, targetH))
            } catch (e: Exception) {
                Log.w(TAG, "Frame capture skipped: ${e.message}")
            } finally {
                runCatching { image.close() }
            }
        }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            "MonogramScreenShare",
            targetW,
            targetH,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        )

        ScreenShareHub.setSharing(true)
    }

    private fun computeCaptureDimensions(): Triple<Int, Int, Int> {
        val metrics = resources.displayMetrics
        val (screenW, screenH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm?.currentWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                bounds.width() to bounds.height()
            } else {
                metrics.widthPixels to metrics.heightPixels
            }
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.getRealMetrics(dm)
            if (dm.widthPixels > 0 && dm.heightPixels > 0) {
                dm.widthPixels to dm.heightPixels
            } else {
                metrics.widthPixels to metrics.heightPixels
            }
        }

        val safeW = screenW.coerceAtLeast(360)
        val safeH = screenH.coerceAtLeast(640)
        val longest = max(safeW, safeH)
        val scale = if (longest > MAX_CAPTURE_EDGE) MAX_CAPTURE_EDGE.toFloat() / longest.toFloat() else 1f
        // Ensure even dimensions for hardware/WebRTC encoders
        val targetW = ((safeW * scale).roundToInt().coerceAtLeast(240) / 2) * 2
        val targetH = ((safeH * scale).roundToInt().coerceAtLeast(240) / 2) * 2
        val density = metrics.densityDpi.coerceAtLeast(160)
        return Triple(targetW, targetH, density)
    }

    private fun buildNotification(): Notification {
        ensureNotificationChannel()

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, ScreenShareService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.call_screen_share_notif_title))
            .setContentText(getString(R.string.call_screen_share_notif_body))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.call_stop_screen_share), stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.call_screen_share_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.call_screen_share_notif_body)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun tearDownProjection() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { imageReader?.close() }
        imageReader = null

        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null

        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
    }

    private fun stopCaptureAndSelf() {
        ScreenShareHub.setSharing(false)
        tearDownProjection()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        stopSelf()
    }

    override fun onDestroy() {
        ScreenShareHub.setSharing(false)
        tearDownProjection()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ScreenShareService"
        private const val CHANNEL_ID = "monogram_screen_share"
        private const val NOTIFICATION_ID = 4901
        private const val MAX_CAPTURE_EDGE = 720
        private const val FRAME_INTERVAL_MS = 100L // ~10 FPS crisp screen share
        private const val JPEG_QUALITY = 58

        private const val ACTION_START = "com.example.call.ACTION_START_SCREEN_SHARE"
        private const val ACTION_STOP = "com.example.call.ACTION_STOP_SCREEN_SHARE"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            ScreenShareHub.setSharing(false)
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
