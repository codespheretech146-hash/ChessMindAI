package com.chessmind.ai.feature.overlay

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
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android 14/15/16-compliant MediaProjection foreground service.
 * - Starts foreground with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION before consuming the token.
 * - Consumes resultCode/resultData exactly once and creates VirtualDisplay exactly once.
 * - Registers MediaProjection.Callback.onStop() for clean teardown (including lock-screen revocation).
 * - Captures single frames strictly on explicit user tap (no silent background harvesting).
 */
class MediaProjectionCaptureService : Service() {

    companion object {
        private const val TAG = "MediaProjectionSvc"
        const val CHANNEL_ID = "chessmind_capture_channel"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.chessmind.ai.action.CAPTURE_START"
        const val ACTION_CAPTURE_ONCE = "com.chessmind.ai.action.CAPTURE_ONCE"
        const val ACTION_STOP = "com.chessmind.ai.action.CAPTURE_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun createStartIntent(context: Context, resultCode: Int, resultData: Intent): Intent =
            Intent(context, MediaProjectionCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, MediaProjectionCaptureService::class.java).apply {
                action = ACTION_STOP
            }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureWidth: Int = 720
    private var captureHeight: Int = 1280
    private var hasConsumedToken: Boolean = false
    private var isStopped: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        serviceScope.launch {
            OverlayBridge.captureRequests.collect {
                grabLatestFrame()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopProjectionAndSelf()
                return START_NOT_STICKY
            }
            ACTION_CAPTURE_ONCE -> {
                grabLatestFrame()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForegroundWithProjectionType()
                if (hasConsumedToken) {
                    Log.w(TAG, "Ignoring duplicate ACTION_START; MediaProjection token is single-use.")
                    return START_NOT_STICKY
                }
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    OverlayBridge.setStatusText("Screen capture consent denied")
                    stopProjectionAndSelf()
                    return START_NOT_STICKY
                }
                initProjection(resultCode, resultData)
            }
            else -> {
                startForegroundWithProjectionType()
                stopProjectionAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithProjectionType() {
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
    }

    private fun initProjection(resultCode: Int, resultData: Intent) {
        try {
            hasConsumedToken = true
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                OverlayBridge.setStatusText("Unable to acquire MediaProjection")
                stopProjectionAndSelf()
                return
            }

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "MediaProjection stopped by system/user")
                    stopProjectionAndSelf()
                }
            }, mainHandler)

            val metrics = resolveDisplayMetrics()
            // Cap resolution slightly to keep frame decoding & OpenCV fast and low-RAM
            val scale = (1080f / maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1)).coerceAtMost(1f)
            captureWidth = (metrics.widthPixels * scale).toInt().coerceAtLeast(360)
            captureHeight = (metrics.heightPixels * scale).toInt().coerceAtLeast(360)

            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            mediaProjection = projection

            // Called exactly ONCE per MediaProjection instance (Android 14+ requirement)
            virtualDisplay = projection.createVirtualDisplay(
                "ChessMindPracticeCapture",
                captureWidth,
                captureHeight,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler,
            )
            OverlayBridge.setProjectionActive(true)
            OverlayBridge.setStatusText("Capture ready · Tap Scan")
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException starting MediaProjection", se)
            OverlayBridge.setStatusText("Capture permission expired — re-enable")
            stopProjectionAndSelf()
        } catch (t: Throwable) {
            Log.e(TAG, "Error starting MediaProjection", t)
            OverlayBridge.setStatusText("Capture error: ${t.message ?: "unknown"}")
            stopProjectionAndSelf()
        }
    }

    private fun grabLatestFrame() {
        val reader = imageReader
        if (reader == null || mediaProjection == null) {
            OverlayBridge.setStatusText("Enable screen capture first")
            return
        }
        try {
            val image = reader.acquireLatestImage()
            if (image == null) {
                OverlayBridge.setStatusText("No new frame yet — move screen slightly & retry")
                return
            }
            image.use { img ->
                val plane = img.planes.firstOrNull() ?: return
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * img.width
                val paddedWidth = img.width + (rowPadding / pixelStride.coerceAtLeast(1))
                val rawBitmap = Bitmap.createBitmap(paddedWidth, img.height, Bitmap.Config.ARGB_8888)
                rawBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (paddedWidth != img.width) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, img.width, img.height).also {
                        rawBitmap.recycle()
                    }
                } else {
                    rawBitmap
                }
                OverlayBridge.setStatusText("Frame captured — scanning board...")
                OverlayBridge.publishCapturedBitmap(cropped)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed grabbing frame", t)
            OverlayBridge.setStatusText("Frame read error: ${t.message ?: "retry"}")
        }
    }

    private fun resolveDisplayMetrics(): DisplayMetrics {
        val dm = DisplayMetrics()
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            dm.widthPixels = bounds.width()
            dm.heightPixels = bounds.height()
            dm.densityDpi = resources.configuration.densityDpi
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
        }
        return dm
    }

    private fun stopProjectionAndSelf() {
        if (isStopped) return
        isStopped = true
        OverlayBridge.setProjectionActive(false)
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        val proj = mediaProjection
        mediaProjection = null
        runCatching { proj?.stop() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopProjectionAndSelf()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ChessMind Screen Capture",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Visible indicator while user-authorized screen capture is active."
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val scanPending = PendingIntent.getService(
            this,
            1,
            Intent(this, MediaProjectionCaptureService::class.java).setAction(ACTION_CAPTURE_ONCE),
            flags,
        )
        val stopPending = PendingIntent.getService(
            this,
            2,
            Intent(this, MediaProjectionCaptureService::class.java).setAction(ACTION_STOP),
            flags,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay_chess)
            .setContentTitle("ChessMind AI · Practice Capture Active")
            .setContentText("Tap Scan in the floating panel or here to analyze the visible board.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Scan Board", scanPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }
}
