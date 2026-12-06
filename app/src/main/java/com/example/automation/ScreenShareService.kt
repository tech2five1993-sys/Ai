package com.example.automation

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
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android MediaProjection Foreground Service for Live Screen Sharing.
 * Captures scaled screen frames into an in-memory Bitmap so Gemini 3.8 Live Vision
 * can see the user's screen and execute remembered screen tasks via Accessibility.
 */
class ScreenShareService : Service() {

    companion object {
        private const val TAG = "ScreenShareService"
        private const val CHANNEL_ID = "yasmin_screen_share_channel"
        private const val NOTIFICATION_ID = 4402
        private const val ACTION_START = "com.example.action.START_SCREEN_SHARE"
        private const val ACTION_STOP = "com.example.action.STOP_SCREEN_SHARE"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        private val frameLock = Any()
        @Volatile
        private var latestBitmapInternal: Bitmap? = null

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _latestPreview = MutableStateFlow<Bitmap?>(null)
        val latestPreview: StateFlow<Bitmap?> = _latestPreview.asStateFlow()

        private val _lastCapturedAtMs = MutableStateFlow(0L)
        val lastCapturedAtMs: StateFlow<Long> = _lastCapturedAtMs.asStateFlow()

        private val _statusMessage = MutableStateFlow("Screen sharing is OFF")
        val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

        fun createCaptureIntent(context: Context): Intent {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            return mgr.createScreenCaptureIntent()
        }

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        /** Returns an immutable copy of the most recent shared screen frame for Gemini Vision. */
        fun captureLatestBitmapCopy(): Bitmap? {
            synchronized(frameLock) {
                val bmp = latestBitmapInternal ?: return null
                if (bmp.isRecycled) return null
                return runCatching { bmp.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
            }
        }
    }

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastFrameCaptureTime = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopProjectionAndSelf()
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
                    _statusMessage.value = "Screen sharing permission cancelled"
                    stopProjectionAndSelf()
                    return START_NOT_STICKY
                }
                startForegroundWithNotification()
                startProjection(resultCode, resultData)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithNotification() {
        createNotificationChannel()
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenShareService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Yasmin Screen Sharing Active")
            .setContentText("Yasmin aapki screen dekh kar voice tasks kar sakti hai.")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        releaseProjectionResources()
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                _statusMessage.value = "MediaProjection unavailable on this device"
                stopProjectionAndSelf()
                return
            }
            mediaProjection = projection

            val thread = HandlerThread("YasminScreenCapture").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler

            // Android 14+ (API 34) requires registering MediaProjection.Callback BEFORE createVirtualDisplay()
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopProjectionAndSelf()
                }
            }, handler)

            val metrics = resolveScreenMetrics()
            val maxShortEdge = 720
            val scale = if (minOf(metrics.widthPixels, metrics.heightPixels) > maxShortEdge) {
                maxShortEdge.toFloat() / minOf(metrics.widthPixels, metrics.heightPixels).toFloat()
            } else {
                1f
            }
            val width = (metrics.widthPixels * scale).toInt().coerceAtLeast(360) and 0xFFFE
            val height = (metrics.heightPixels * scale).toInt().coerceAtLeast(360) and 0xFFFE
            val density = metrics.densityDpi.coerceAtLeast(160)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            reader.setOnImageAvailableListener({ r ->
                val now = System.currentTimeMillis()
                val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                try {
                    // Throttle bitmap conversion to ~1.5 FPS to keep CPU/RAM ultra-low
                    if (now - lastFrameCaptureTime < 650L && latestBitmapInternal != null) {
                        return@setOnImageAvailableListener
                    }
                    lastFrameCaptureTime = now
                    val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val fullWidth = width + rowPadding / pixelStride

                    val rawBmp = Bitmap.createBitmap(fullWidth, height, Bitmap.Config.ARGB_8888)
                    rawBmp.copyPixelsFromBuffer(buffer)
                    val cropped = if (fullWidth != width) {
                        Bitmap.createBitmap(rawBmp, 0, 0, width, height).also { rawBmp.recycle() }
                    } else {
                        rawBmp
                    }

                    synchronized(frameLock) {
                        latestBitmapInternal = cropped
                    }
                    _latestPreview.value = cropped
                    _lastCapturedAtMs.value = now
                } catch (e: Exception) {
                    Log.w(TAG, "Frame capture skipped: ${e.message}")
                } finally {
                    runCatching { image.close() }
                }
            }, handler)

            virtualDisplay = projection.createVirtualDisplay(
                "YasminScreenShare",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )

            _isSharing.value = true
            _statusMessage.value = "Live Screen Sharing ON (${width}x${height})"
            DiagnosticsLogger.logInfo(
                DiagnosticCategory.SYSTEM,
                "Screen Sharing Started",
                "Live MediaProjection active at ${width}x${height}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            _statusMessage.value = "Screen share error: ${e.localizedMessage ?: "Permission failed"}"
            DiagnosticsLogger.logError(
                DiagnosticCategory.SYSTEM,
                "Screen Share Failed",
                e.localizedMessage ?: "MediaProjection failed",
                "Screen Share dobara ON karein aur 'Start now' allow karein."
            )
            stopProjectionAndSelf()
        }
    }

    private fun resolveScreenMetrics(): DisplayMetrics {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            dm.widthPixels = bounds.width()
            dm.heightPixels = bounds.height()
            dm.densityDpi = resources.displayMetrics.densityDpi
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
        }
        return dm
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yasmin Screen Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while Yasmin is viewing your screen for visual guidance and tasks."
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun releaseProjectionResources() {
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { mediaProjection?.stop() }
        runCatching { captureThread?.quitSafely() }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        captureThread = null
        captureHandler = null
        synchronized(frameLock) {
            latestBitmapInternal = null
        }
        _latestPreview.value = null
    }

    private fun stopProjectionAndSelf() {
        releaseProjectionResources()
        _isSharing.value = false
        _statusMessage.value = "Screen sharing stopped"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        releaseProjectionResources()
        _isSharing.value = false
        super.onDestroy()
    }
}
