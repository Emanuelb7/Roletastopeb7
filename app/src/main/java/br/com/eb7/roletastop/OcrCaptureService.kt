package br.com.eb7.roletastop

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class OcrCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null

    private val handler = Handler(Looper.getMainLooper())

    private val recognizer by lazy {
        TextRecognition.getClient(
            TextRecognizerOptions.DEFAULT_OPTIONS
        )
    }

    private var busy = false

    private val capture = object : Runnable {
        override fun run() {

            val image = try {
                reader?.acquireLatestImage()
            } catch (_: Exception) {
                null
            }

            if (image != null && !busy) {
                busy = true
                processImage(image)
            } else {
                image?.close()
            }

            if (projection != null) {
                handler.postDelayed(this, 2200)
            }
        }
    }

    private fun processImage(image: Image) {
        var imageClosed = false
        var bitmap: Bitmap? = null
        var croppedBitmap: Bitmap? = null

        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            bitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )

            bitmap!!.copyPixelsFromBuffer(buffer)

            val width = image.width
            val height = image.height

            image.close()
            imageClosed = true

            val cropped = Bitmap.createBitmap(
                bitmap!!,
                0,
                0,
                width,
                height
            )

            croppedBitmap = cropped
            bitmap!!.recycle()
            bitmap = null

            recognizer.process(
                InputImage.fromBitmap(cropped, 0)
            )
                .addOnSuccessListener { result ->
                    sendBroadcast(
                        Intent(ACTION_OCR)
                            .setPackage(packageName)
                            .putExtra(EXTRA_TEXT, result.text)
                    )
                }
                .addOnCompleteListener {
                    if (!cropped.isRecycled) {
                        cropped.recycle()
                    }
                    busy = false
                }

        } catch (_: Exception) {

            if (!imageClosed) {
                try {
                    image.close()
                } catch (_: Exception) {
                }
            }

            bitmap?.recycle()
            croppedBitmap?.recycle()
            busy = false
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()

        val notification = NotificationCompat.Builder(
            this,
            CHANNEL
        )
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Roletastop EB7 ativo")
            .setContentText("Leitura local da tela em andamento")
            .setOngoing(true)
            .build()

        try {

            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    7,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(7, notification)
            }

            val resultCode = intent?.getIntExtra(
                EXTRA_RESULT,
                Activity.RESULT_CANCELED
            ) ?: Activity.RESULT_CANCELED

            val data: Intent? =
                if (Build.VERSION.SDK_INT >= 33) {
                    intent?.getParcelableExtra(
                        EXTRA_DATA,
                        Intent::class.java
                    )
                } else {
                    @Suppress("DEPRECATION")
                    intent?.getParcelableExtra(EXTRA_DATA)
                }

            if (resultCode != Activity.RESULT_OK || data == null) {
                stopSelf()
                return START_NOT_STICKY
            }

            val manager =
                getSystemService(MEDIA_PROJECTION_SERVICE)
                    as MediaProjectionManager

            projection = manager.getMediaProjection(
                resultCode,
                data
            )

            val metrics = resources.displayMetrics

            reader = ImageReader.newInstance(
                metrics.widthPixels,
                metrics.heightPixels,
                PixelFormat.RGBA_8888,
                2
            )

            projection?.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        stopSelf()
                    }
                },
                handler
            )

            display = projection?.createVirtualDisplay(
                "EB7-OCR",
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader?.surface,
                null,
                handler
            )

            handler.post(capture)

        } catch (_: Exception) {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager =
                getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "Captura Roletastop",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(capture)
        display?.release()
        reader?.close()
        projection?.stop()
        recognizer.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_OCR =
            "br.com.eb7.roletastop.OCR"

        const val ACTION_STOP =
            "br.com.eb7.roletastop.STOP"

        const val EXTRA_TEXT = "ocr_text"
        const val EXTRA_RESULT = "result_code"
        const val EXTRA_DATA = "projection_data"
        const val CHANNEL = "eb7_capture"
    }
}
