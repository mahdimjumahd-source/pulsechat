package com.example.service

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
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shared observable state for the active MediaProjection screen capture session.
 */
object ScreenShareState {
    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    private val _latestFrame = MutableStateFlow<Bitmap?>(null)
    val latestFrame: StateFlow<Bitmap?> = _latestFrame.asStateFlow()

    private val _resolutionLabel = MutableStateFlow("")
    val resolutionLabel: StateFlow<String> = _resolutionLabel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    internal fun setSharing(active: Boolean) {
        _isSharing.value = active
        if (!active) {
            _latestFrame.value = null
            _resolutionLabel.value = ""
        }
    }

    internal fun updateFrame(bitmap: Bitmap) {
        _latestFrame.value = bitmap
    }

    internal fun setResolutionLabel(label: String) {
        _resolutionLabel.value = label
    }

    internal fun setError(message: String?) {
        _errorMessage.value = message
    }

    fun clearError() {
        _errorMessage.value = null
    }
}

/**
 * Android 14+ compliant foreground service for MediaProjection screen sharing.
 * Always calls startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) before
 * requesting the MediaProjection instance and registers a MediaProjection.Callback before
 * creating the VirtualDisplay.
 */
class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastFrameTimeMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopCaptureAndService()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCaptureAndService()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_DATA)
                }
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "PulseChat"
                val body = intent.getStringExtra(EXTRA_BODY) ?: "Sharing screen"
                val stopLabel = intent.getStringExtra(EXTRA_STOP_LABEL) ?: "Stop sharing"
                val returnLabel = intent.getStringExtra(EXTRA_RETURN_LABEL)

                ensureNotificationChannel()
                val notification = buildNotification(title, body, stopLabel, returnLabel)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    ScreenShareState.setError(e.localizedMessage ?: "Screen capture failed to start.")
                    ScreenShareState.setSharing(false)
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (resultCode != Activity.RESULT_OK || data == null) {
                    stopCaptureAndService()
                    return START_NOT_STICKY
                }

                startCapture(resultCode, data)
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        releaseCaptureResources()

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (projectionManager == null) {
            ScreenShareState.setError("MediaProjection is not supported on this device.")
            stopCaptureAndService()
            return
        }

        val projection = try {
            projectionManager.getMediaProjection(resultCode, data)
        } catch (e: Exception) {
            ScreenShareState.setError(e.localizedMessage ?: "Unable to start MediaProjection.")
            stopCaptureAndService()
            return
        }

        if (projection == null) {
            stopCaptureAndService()
            return
        }

        val thread = HandlerThread("PulseChatScreenCapture").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler

        mediaProjection = projection
        projection.registerCallback(projectionCallback, handler)

        val (width, height, densityDpi) = computeTargetSize()
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ imgReader ->
            val image = try {
                imgReader.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val now = System.currentTimeMillis()
                // Throttle UI preview frames (~12 fps) to keep CPU/memory smooth
                if (now - lastFrameTimeMs < 80L) return@setOnImageAvailableListener
                lastFrameTimeMs = now

                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width

                val paddedWidth = image.width + rowPadding / pixelStride
                val paddedBitmap = Bitmap.createBitmap(
                    paddedWidth,
                    image.height,
                    Bitmap.Config.ARGB_8888,
                )
                paddedBitmap.copyPixelsFromBuffer(buffer)

                val frameBitmap = if (paddedWidth != image.width) {
                    Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height).also {
                        paddedBitmap.recycle()
                    }
                } else {
                    paddedBitmap
                }
                ScreenShareState.updateFrame(frameBitmap)
            } catch (_: Exception) {
                // Ignore transient frame copy errors
            } finally {
                image.close()
            }
        }, handler)

        virtualDisplay = try {
            projection.createVirtualDisplay(
                "PulseChatScreenShare",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler,
            )
        } catch (e: Exception) {
            ScreenShareState.setError(e.localizedMessage ?: "Failed to create virtual display.")
            stopCaptureAndService()
            return
        }

        ScreenShareState.setResolutionLabel("${width}×${height}")
        ScreenShareState.setError(null)
        ScreenShareState.setSharing(true)
    }

    private fun computeTargetSize(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        val rawWidth: Int
        val rawHeight: Int
        val dpi: Int

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            rawWidth = max(1, bounds.width())
            rawHeight = max(1, bounds.height())
            dpi = resources.configuration.densityDpi
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            rawWidth = max(1, metrics.widthPixels)
            rawHeight = max(1, metrics.heightPixels)
            dpi = metrics.densityDpi
        }

        // Target up to 720p (1280px max edge), preserving aspect ratio and even dimensions
        val maxEdge = max(rawWidth, rawHeight).toFloat()
        val scale = if (maxEdge > 1280f) 1280f / maxEdge else 1f
        val targetW = ((rawWidth * scale).roundToInt()).coerceAtLeast(320) and 1.inv()
        val targetH = ((rawHeight * scale).roundToInt()).coerceAtLeast(320) and 1.inv()
        return Triple(targetW, targetH, dpi.coerceAtLeast(120))
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Screen Sharing",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Active screen sharing session in PulseChat"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        title: String,
        body: String,
        stopLabel: String,
        returnLabel: String?,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, ScreenShareService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
        if (!returnLabel.isNullOrBlank()) {
            builder.addAction(android.R.drawable.ic_menu_call, returnLabel, openPending)
        }
        builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, stopLabel, stopPending)
        return builder.build()
    }

    private fun releaseCaptureResources() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null

        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        captureThread = null
        captureHandler = null
    }

    private fun stopCaptureAndService() {
        releaseCaptureResources()
        ScreenShareState.setSharing(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        releaseCaptureResources()
        ScreenShareState.setSharing(false)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "pulsechat_screen_share"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.example.action.SCREEN_SHARE_START"
        const val ACTION_STOP = "com.example.action.SCREEN_SHARE_STOP"

        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "projection_data"
        private const val EXTRA_TITLE = "notif_title"
        private const val EXTRA_BODY = "notif_body"
        private const val EXTRA_STOP_LABEL = "notif_stop_label"
        private const val EXTRA_RETURN_LABEL = "notif_return_label"

        fun start(
            context: Context,
            resultCode: Int,
            data: Intent,
            title: String,
            body: String,
            stopLabel: String,
            returnLabel: String? = null,
        ) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_STOP_LABEL, stopLabel)
                if (!returnLabel.isNullOrBlank()) {
                    putExtra(EXTRA_RETURN_LABEL, returnLabel)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                ScreenShareState.setSharing(false)
            }
        }
    }
}
