package com.diegodpd.launcherwallpanel.motion

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import androidx.core.content.ContextCompat
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import kotlin.math.abs

/**
 * Ultra-lightweight front-camera motion detector using Camera2 + low-res YUV luma differencing.
 * Designed for older Android 8.1+ tablets with limited RAM/CPU.
 */
class CameraMotionDetector(
    private val context: Context,
    private val prefs: WallPanelPrefs,
    private val onMotionDetected: (score: Double) -> Unit,
    private val onActiveChanged: (active: Boolean) -> Unit
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null

    private var previousSample: ByteArray? = null
    private var lastProcessedMs: Long = 0L

    @Volatile
    private var started = false

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        if (started) return
        if (!hasCameraPermission()) {
            Log.w(TAG, "Camera permission not granted; motion detector not started")
            onActiveChanged(false)
            return
        }

        val cameraId = findPreferredCameraId()
        if (cameraId == null) {
            Log.w(TAG, "No suitable camera found")
            onActiveChanged(false)
            return
        }

        started = true
        previousSample = null
        lastProcessedMs = 0L

        val thread = HandlerThread("CameraMotionThread").apply { start() }
        backgroundThread = thread
        val handler = Handler(thread.looper)
        backgroundHandler = handler

        val size = chooseSmallestYuvSize(cameraId)
        Log.i(TAG, "Starting camera motion detector on camera=$cameraId size=${size.width}x${size.height}")

        val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
        reader.setOnImageAvailableListener({ r ->
            val image = try {
                r.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                processImage(image)
            } catch (e: Exception) {
                Log.w(TAG, "Frame processing error: ${e.message}")
            } finally {
                image.close()
            }
        }, handler)
        imageReader = reader

        try {
            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (!started) {
                        camera.close()
                        return
                    }
                    cameraDevice = camera
                    createCaptureSession(camera, reader, handler)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    Log.w(TAG, "Camera disconnected")
                    camera.close()
                    cameraDevice = null
                    onActiveChanged(false)
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    Log.e(TAG, "Camera error: $error")
                    camera.close()
                    cameraDevice = null
                    onActiveChanged(false)
                }
            }, handler)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open camera", e)
            stop()
        }
    }

    @Suppress("DEPRECATION")
    private fun createCaptureSession(
        camera: CameraDevice,
        reader: ImageReader,
        handler: Handler
    ) {
        try {
            val surface = reader.surface
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (!started) {
                            session.close()
                            return
                        }
                        captureSession = session
                        try {
                            val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(surface)
                                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                            }.build()
                            session.setRepeatingRequest(request, null, handler)
                            onActiveChanged(true)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to start repeating request", e)
                            onActiveChanged(false)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        Log.e(TAG, "Camera capture session configuration failed")
                        onActiveChanged(false)
                    }
                },
                handler
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create capture session", e)
            onActiveChanged(false)
        }
    }

    private fun processImage(image: Image) {
        val now = System.currentTimeMillis()
        val intervalMs = prefs.motionIntervalMs
        if (now - lastProcessedMs < intervalMs) return
        lastProcessedMs = now

        val yPlane = image.planes[0]
        val buffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val width = image.width
        val height = image.height

        val step = 4
        val cols = (width + step - 1) / step
        val rows = (height + step - 1) / step
        val sample = ByteArray(cols * rows)

        var idx = 0
        var y = 0
        while (y < height) {
            val rowOffset = y * rowStride
            var x = 0
            while (x < width) {
                val pos = rowOffset + x * pixelStride
                if (pos < buffer.limit()) {
                    sample[idx] = buffer.get(pos)
                }
                idx++
                x += step
            }
            y += step
        }

        val prev = previousSample
        previousSample = sample
        if (prev == null || prev.size != sample.size) return

        // Sensitivity 1..100: higher sensitivity => lower threshold
        val sensitivity = prefs.motionSensitivity
        val pixelDiffThreshold = (36 - (sensitivity * 0.24)).toInt().coerceIn(10, 36)
        val requiredChangedPct = (14.0 - (sensitivity * 0.115)).coerceIn(1.5, 14.0)

        var changedPixels = 0
        var totalDiff = 0L
        for (i in sample.indices) {
            val a = sample[i].toInt() and 0xFF
            val b = prev[i].toInt() and 0xFF
            val diff = abs(a - b)
            totalDiff += diff
            if (diff >= pixelDiffThreshold) {
                changedPixels++
            }
        }

        val changedPct = (changedPixels * 100.0) / sample.size
        if (changedPct >= requiredChangedPct) {
            onMotionDetected(changedPct)
        }
    }

    fun stop() {
        started = false
        onActiveChanged(false)
        try {
            captureSession?.close()
        } catch (_: Exception) {
        }
        captureSession = null

        try {
            cameraDevice?.close()
        } catch (_: Exception) {
        }
        cameraDevice = null

        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        backgroundThread?.quitSafely()
        backgroundThread = null
        backgroundHandler = null
        previousSample = null
    }

    private fun findPreferredCameraId(): String? {
        return try {
            var fallbackId: String? = null
            for (id in cameraManager.cameraIdList) {
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
                    return id
                }
                if (fallbackId == null) {
                    fallbackId = id
                }
            }
            fallbackId
        } catch (e: Exception) {
            Log.e(TAG, "Error listing cameras", e)
            null
        }
    }

    private fun chooseSmallestYuvSize(cameraId: String): Size {
        return try {
            val chars = cameraManager.getCameraCharacteristics(cameraId)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888)
            sizes?.filter { it.width >= 120 && it.height >= 90 }
                ?.minByOrNull { it.width * it.height }
                ?: sizes?.minByOrNull { it.width * it.height }
                ?: Size(320, 240)
        } catch (_: Exception) {
            Size(320, 240)
        }
    }

    companion object {
        private const val TAG = "CameraMotionDetector"
    }
}
