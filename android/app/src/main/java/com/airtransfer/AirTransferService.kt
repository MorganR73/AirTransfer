package com.airtransfer

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.location.LocationManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Size
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.hypot

/**
 * Pemilik semua mesin AirTransfer (jalan sebagai foreground service supaya tetap
 * aktif saat aplikasi lain dibuka):
 *
 *  kamera depan -> MediaPipe Hand Landmarker -> gestur FIST / OPEN
 *  FIST  : ambil tangkapan layar (MediaProjection) -> siaran Nearby (ARMED)
 *  OPEN  : cari pengirim ARMED terdekat -> terima file -> simpan ke galeri
 */
class AirTransferService : Service(), LifecycleOwner {

    companion object {
        const val ACTION_START = "com.airtransfer.START"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "projectionData"
        const val ACTION_LINK = "com.airtransfer.LINK"
        const val ACTION_CLEAR_LINK = "com.airtransfer.CLEAR_LINK"
        const val EXTRA_LINK = "link"

        private const val TAG = "AirTransfer"
        private const val CHANNEL_ID = "airtransfer_service"
        private const val NOTIF_ID = 4201
        private const val SERVICE_ID = "com.airtransfer.nearby.v1"

        // Skor "keterbukaan" tangan 0..1 (0 = kepalan, 1 = telapak terbuka) dengan histeresis.
        private const val OPEN_HIGH = 0.70f
        private const val FIST_LOW = 0.35f
        private const val SMOOTH_ALPHA = 0.6f
        private const val CONFIRM_FRAMES = 2
        private const val MIN_PALM_FRACTION = 0.06f
        private const val ARMED_TIMEOUT_MS = 20_000L
        private const val RECEIVE_TIMEOUT_MS = 15_000L
        private const val MIN_ARMED_BEFORE_RECEIVE_MS = 1_500L
        private const val COOLDOWN_MS = 3_000L
        private const val TRANSITION_WINDOW_MS = 2_000L
        private const val MAX_RECEIVE_RETRIES = 3
        private const val LINK_TTL_MS = 5 * 60_000L
        private const val AUTO_OPEN_COOLDOWN_MS = 5_000L

        // ---- Hemat daya ----
        private const val ACTIVE_HOLD_MS = 2_500L      // tetap mode AKTIF sekian lama setelah tangan terakhir terlihat
        private const val IDLE_INTERVAL_MS = 250L      // mode HEMAT: analisis ~4 fps
        private const val HOT_IDLE_INTERVAL_MS = 500L  // HP mulai panas: ~2 fps
        private const val HOT_ACTIVE_INTERVAL_MS = 100L // HP mulai panas: maksimal ~10 fps saat aktif
        private const val AUTO_OFF_MS = 5 * 60_000L    // kamera mati sendiri kalau tidak ada tangan selama ini
    }

    private enum class Gesture { NONE, FIST, OPEN }

    // ---------------- lifecycle owner (untuk CameraX) ----------------
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "airtransfer-analysis")
    }
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var captureThread: HandlerThread
    private lateinit var captureHandler: Handler

    private var started = false

    // ---------------- kamera + gestur ----------------
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraWanted = false
    private var bubble: AirBubble? = null
    private var grabAnimator: GrabAnimator? = null
    private var spinner: ReceiveSpinner? = null
    private var landmarker: HandLandmarker? = null

    private var smoothOpenness = -1f
    private var openFrames = 0
    private var fistFrames = 0
    private var pose = Gesture.NONE
    private var lastOpenAt = 0L
    private var lastFistAt = 0L

    private var frameBitmap: Bitmap? = null

    // hemat daya
    private var lastHandAt = 0L
    private var lastAnalyzedAt = 0L
    private var cameraOnAt = 0L
    private var autoOffPosted = false
    private var thermalLevel = 0 // 0 normal, 1 hangat, 2 panas sekali
    private var resumeCameraOnUnlock = false
    @Volatile private var pauseCaptureWhenIdle = true
    @Volatile private var captureAttached = true
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null
    private var lastFrameAt = 0L
    private var fpsEma = 0f
    private var inferEma = 0f

    // ---------------- tangkap layar ----------------
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val imageLock = Any()
    private var latestImage: Image? = null

    // ---------------- Nearby ----------------
    private lateinit var client: ConnectionsClient
    private val localName: String get() = "AirTransfer-" + Build.MODEL

    private var shotFile: File? = null
    private var isReceiver = false
    private var connecting = false
    private var receiveRetries = 0
    private var outgoingLink: String? = null
    private var lastAutoOpenAt = 0L
    private val expireLinkRunnable = Runnable {
        AirTransferState.log("Link kedaluwarsa")
        clearPendingLink()
    }
    private var endpointId: String? = null
    private var outgoingPayloadId = -1L
    private val incoming = HashMap<Long, Payload>()

    private var state = AirTransferState.IDLE
    private var armedAt = 0L
    private var cooldownUntil = 0L
    private val timeoutRunnable = Runnable { endSession("Waktu habis, tidak ada perangkat tujuan") }

    // =====================================================================
    // Service
    // =====================================================================

    override fun onBind(intent: Intent?): IBinder? = null

    // Layar mati -> kamera dijeda (HP di saku tidak perlu mendeteksi gestur). Lanjut setelah dibuka kunci.
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (cameraWanted) {
                        resumeCameraOnUnlock = true
                        stopCamera("layar mati")
                    }
                }

                Intent.ACTION_USER_PRESENT -> {
                    if (resumeCameraOnUnlock) {
                        resumeCameraOnUnlock = false
                        startCamera()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
        captureThread = HandlerThread("airtransfer-capture").also { it.start() }
        captureHandler = Handler(captureThread.looper)
        client = Nearby.getConnectionsClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LINK -> {
                if (started) handleSharedLink(intent.getStringExtra(EXTRA_LINK))
                return START_NOT_STICKY
            }
            ACTION_CLEAR_LINK -> {
                if (started) clearPendingLink()
                return START_NOT_STICKY
            }
        }

        if (started) return START_NOT_STICKY
        started = true

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED

        val data: Intent? = if (intent == null) null else if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_DATA)
        }

        val hasProjection = resultCode == Activity.RESULT_OK && data != null

        try {
            startAsForeground(hasProjection)
        } catch (e: Exception) {
            Log.e(TAG, "startForeground gagal", e)
            AirTransferState.state = AirTransferState.ERROR
            AirTransferState.message = "Gagal memulai service: ${e.message}"
            stopSelf()
            return START_NOT_STICKY
        }

        AirTransferState.running = true
        setState(AirTransferState.IDLE, "Siap. Kirim: tangan terbuka lalu remas. Terima: remas lalu buka tangan.")

        registry.currentState = Lifecycle.State.STARTED
        registerPowerListeners()

        if (hasProjection && data != null) {
            try {
                setupProjection(resultCode, data)
            } catch (e: Exception) {
                Log.e(TAG, "Projection gagal", e)
                AirTransferState.projectionActive = false
                setMessage("Rekam layar gagal: ${e.message}")
            }
        } else {
            setMessage("Izin rekam layar tidak diberikan: hanya bisa menerima")
        }

        if (!setupLandmarker()) {
            AirTransferState.state = AirTransferState.ERROR
            stopSelf()
            return START_NOT_STICKY
        }

        // Kamera baru menyala saat bubble diketuk. Tanpa izin overlay, kamera langsung menyala.
        if (Settings.canDrawOverlays(this)) {
            val b = AirBubble(this) { toggleCamera() }
            if (b.show()) {
                bubble = b
                setMessage("Ketuk bubble AT untuk menyalakan kamera")
            } else {
                startCamera()
            }
        } else {
            startCamera()
        }
        return START_NOT_STICKY
    }

    private fun registerPowerListeners() {
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(
                this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "registerReceiver layar gagal", e)
        }

        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                val listener = PowerManager.OnThermalStatusChangedListener { status ->
                    mainHandler.post { onThermalStatus(status) }
                }
                thermalListener = listener
                pm.addThermalStatusListener(ContextCompat.getMainExecutor(this), listener)
                onThermalStatus(pm.currentThermalStatus)
            } catch (e: Exception) {
                Log.w(TAG, "thermal listener gagal", e)
            }
        }
    }

    private fun unregisterPowerListeners() {
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "unregisterReceiver", e)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                thermalListener?.let {
                    (getSystemService(Context.POWER_SERVICE) as PowerManager)
                        .removeThermalStatusListener(it)
                }
            } catch (e: Exception) {
                Log.w(TAG, "remove thermal listener", e)
            }
        }
        thermalListener = null
    }

    private fun onThermalStatus(status: Int) {
        if (Build.VERSION.SDK_INT < 29) return
        val level = when {
            status >= PowerManager.THERMAL_STATUS_SEVERE -> 2
            status >= PowerManager.THERMAL_STATUS_MODERATE -> 1
            else -> 0
        }
        if (level == thermalLevel) return
        thermalLevel = level
        AirTransferState.log("Suhu HP: level=$level (status=$status)")

        if (level == 2 && cameraWanted) {
            resumeCameraOnUnlock = false
            stopCamera("HP terlalu panas")
        }
    }

    private fun toggleCamera() {
        if (!AirTransferState.running) return
        if (cameraWanted) stopCamera() else startCamera()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        unregisterPowerListeners()
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (e: Exception) {
            Log.e(TAG, "stop nearby", e)
        }

        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
            Log.e(TAG, "unbind camera", e)
        }
        AirTransferState.publishPreview(null)
        bubble?.hide()
        bubble = null
        grabAnimator?.cancel()
        grabAnimator = null
        spinner?.hide()
        spinner = null

        analysisExecutor.shutdownNow()
        try {
            landmarker?.close()
        } catch (e: Exception) {
            Log.e(TAG, "close landmarker", e)
        }
        landmarker = null

        releaseCapture()
        captureThread.quitSafely()
        ioExecutor.shutdown()

        registry.currentState = Lifecycle.State.DESTROYED
        AirTransferState.reset()
        super.onDestroy()
    }

    private fun startAsForeground(hasProjection: Boolean) {
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        if (hasProjection) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }

        // Tanpa dua tipe ini, Android membatasi pemindaian Bluetooth (Nearby) saat app di background:
        //  - connectedDevice : service berinteraksi dengan perangkat di sekitar
        //  - location        : hasil pemindaian BLE tetap dikirim ke app di background
        if (checkSelfPermission(Manifest.permission.CHANGE_WIFI_STATE) == PackageManager.PERMISSION_GRANTED) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        }
        val locationGranted =
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (locationGranted) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        AirTransferState.log("Foreground service types=$types")

        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification("AirTransfer aktif"), types)
    }

    private fun buildNotification(text: String): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "AirTransfer", NotificationManager.IMPORTANCE_LOW)
            )
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("AirTransfer")
            .setContentText(text)
            .setOngoing(true)

        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    this, 0, launch,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
        }
        return builder.build()
    }

    private fun setMessage(text: String) {
        AirTransferState.message = text
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIF_ID, buildNotification(text))
        } catch (e: Exception) {
            Log.w(TAG, "notify gagal", e)
        }
    }

    private fun setState(newState: String, text: String) {
        state = newState
        AirTransferState.state = newState
        setMessage(text)
    }

    private fun buzz() {
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(70)
            }
        } catch (e: Exception) {
            Log.w(TAG, "vibrate gagal", e)
        }
    }

    // =====================================================================
    // Kamera + MediaPipe
    // =====================================================================

    private fun setupLandmarker(): Boolean {
        return try {
            val bytes = assets.open("hand_landmarker.task").use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size)
            buffer.put(bytes)
            buffer.rewind()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.3f)
                .setMinHandPresenceConfidence(0.3f)
                .setMinTrackingConfidence(0.3f)
                .build()

            landmarker = HandLandmarker.createFromOptions(this, options)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Landmarker gagal", e)
            AirTransferState.message =
                "Model gestur (hand_landmarker.task) tidak bisa dimuat: ${e.message}"
            false
        }
    }

    private fun startCamera() {
        if (cameraWanted) return
        cameraWanted = true

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!cameraWanted) return@addListener

            try {
                val provider = future.get()
                cameraProvider = provider

                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    else -> {
                        cameraWanted = false
                        setMessage("Tidak ada kamera di perangkat ini")
                        return@addListener
                    }
                }

                val preview = Preview.Builder().build()

                // Resolusi kecil cukup untuk model tangan (input model ~192-224 px) dan jauh lebih cepat.
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(480, 360),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { proxy -> analyze(proxy) }

                provider.unbindAll()
                provider.bindToLifecycle(this, selector, preview, analysis)

                AirTransferState.publishPreview(preview)
                AirTransferState.cameraOn = true
                cameraOnAt = SystemClock.elapsedRealtime()
                autoOffPosted = false
                bubble?.setActive(true)
                if (state == AirTransferState.IDLE) {
                    setMessage("Kamera aktif. Kirim: tangan terbuka lalu remas. Terima: remas lalu buka tangan.")
                }
                Log.d(TAG, "Kamera + analisis terpasang")
            } catch (e: Exception) {
                cameraWanted = false
                AirTransferState.cameraOn = false
                bubble?.setActive(false)
                Log.e(TAG, "Gagal membuka kamera", e)
                setMessage("Gagal membuka kamera: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun stopCamera(pausedBy: String? = null) {
        cameraWanted = false
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
            Log.w(TAG, "unbind camera", e)
        }
        AirTransferState.publishPreview(null)
        AirTransferState.cameraOn = false
        AirTransferState.gesture = "NONE"
        bubble?.setActive(false)

        resetGestureState()
        updateCaptureState(false)
        AirTransferState.powerMode = "OFF"

        if (state == AirTransferState.IDLE) {
            if (pausedBy != null) {
                setMessage("Kamera dijeda ($pausedBy). Ketuk bubble AT untuk menyalakan lagi")
            } else {
                setMessage("Kamera mati. Ketuk bubble AT untuk menyalakan")
            }
        }
    }

    private fun resetGestureState() {
        smoothOpenness = -1f
        openFrames = 0
        fistFrames = 0
        pose = Gesture.NONE
        lastOpenAt = 0L
        lastFistAt = 0L
        lastFrameAt = 0L
        lastHandAt = 0L
        fpsEma = 0f
        inferEma = 0f
        AirTransferState.openness = -1f
        AirTransferState.fps = 0
        AirTransferState.inferMs = 0
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            val lm = landmarker ?: return
            val started = SystemClock.elapsedRealtime()

            // ---- Hemat daya: mode AKTIF (tangan terlihat) vs HEMAT (tidak ada tangan) ----
            val active = started - lastHandAt <= ACTIVE_HOLD_MS
            val minInterval = when {
                active -> if (thermalLevel >= 1) HOT_ACTIVE_INTERVAL_MS else 0L
                else -> if (thermalLevel >= 1) HOT_IDLE_INTERVAL_MS else IDLE_INTERVAL_MS
            }
            AirTransferState.powerMode = when {
                thermalLevel >= 1 -> "PANAS"
                active -> "AKTIF"
                else -> "HEMAT"
            }
            updateCaptureState(active)

            if (!active && !autoOffPosted &&
                started - maxOf(lastHandAt, cameraOnAt) > AUTO_OFF_MS
            ) {
                autoOffPosted = true
                mainHandler.post {
                    AirTransferState.log("Kamera dimatikan otomatis (tidak ada tangan)")
                    stopCamera("tidak ada tangan 5 menit")
                }
            }

            if (started - lastAnalyzedAt < minInterval) return
            lastAnalyzedAt = started

            val rotation = proxy.imageInfo.rotationDegrees
            val bitmap = frameToBitmap(proxy)

            val mpImage = BitmapImageBuilder(bitmap).build()
            val options = ImageProcessingOptions.builder()
                .setRotationDegrees(rotation)
                .build()

            val result = lm.detectForVideo(mpImage, options, SystemClock.uptimeMillis())

            val now = SystemClock.elapsedRealtime()
            updatePerf(now, now - started, bitmap.width, bitmap.height)
            handleOpenness(opennessOf(result, bitmap.width, bitmap.height, rotation), now)
        } catch (e: Exception) {
            Log.e(TAG, "analyze gagal", e)
        } finally {
            proxy.close()
        }
    }

    /** Memakai ulang satu bitmap agar tidak membuat sampah memori di setiap frame. */
    private fun frameToBitmap(proxy: ImageProxy): Bitmap {
        val plane = proxy.planes[0]
        if (plane.pixelStride == 4 && plane.rowStride == proxy.width * 4) {
            var bmp = frameBitmap
            if (bmp == null || bmp.width != proxy.width || bmp.height != proxy.height) {
                bmp = Bitmap.createBitmap(proxy.width, proxy.height, Bitmap.Config.ARGB_8888)
                frameBitmap = bmp
            }
            val buffer = plane.buffer
            buffer.rewind()
            bmp!!.copyPixelsFromBuffer(buffer)
            return bmp
        }
        return proxy.toBitmap()
    }

    private fun updatePerf(now: Long, inferMs: Long, w: Int, h: Int) {
        if (lastFrameAt > 0L && now > lastFrameAt) {
            val instFps = 1000f / (now - lastFrameAt)
            fpsEma = if (fpsEma == 0f) instFps else fpsEma * 0.8f + instFps * 0.2f
        }
        lastFrameAt = now
        inferEma = if (inferEma == 0f) inferMs.toFloat() else inferEma * 0.8f + inferMs * 0.2f

        AirTransferState.fps = fpsEma.toInt()
        AirTransferState.inferMs = inferEma.toInt()
        AirTransferState.frameSize = "${w}x$h"
    }

    /**
     * Skor keterbukaan 0..1: rata-rata keempat jari, tiap jari dinilai dari jarak ujung jari ke
     * pergelangan dibagi ukuran telapak (pergelangan -> pangkal jari tengah). Tidak bergantung
     * pada arah tangan. Mengembalikan null kalau tidak ada tangan atau tangan terlalu kecil/jauh.
     */
    private fun opennessOf(
        result: HandLandmarkerResult,
        w: Int,
        h: Int,
        rotation: Int
    ): Float? {
        val hands = result.landmarks()
        if (hands.isEmpty()) return null

        val lm = hands[0]
        if (lm.size < 21) return null

        val rw = if (rotation % 180 == 0) w else h
        val rh = if (rotation % 180 == 0) h else w

        fun dist(a: Int, b: Int): Float {
            val dx = (lm[a].x() - lm[b].x()) * rw
            val dy = (lm[a].y() - lm[b].y()) * rh
            return hypot(dx, dy)
        }

        val palm = dist(9, 0)
        if (palm < MIN_PALM_FRACTION * maxOf(rw, rh)) return null

        val tips = intArrayOf(8, 12, 16, 20)
        var sum = 0f
        for (tip in tips) {
            val ratio = dist(tip, 0) / palm
            sum += ((ratio - 1.0f) / 0.7f).coerceIn(0f, 1f)
        }
        return sum / tips.size
    }

    /**
     * Transisi dideteksi langsung dari skor yang dihaluskan dengan histeresis:
     *   skor >= OPEN_HIGH  -> TERBUKA,  skor <= FIST_LOW -> REMAS,  di antaranya = peralihan.
     * Cukup CONFIRM_FRAMES frame di zona tujuan, asalkan pose lawan terlihat dalam
     * TRANSITION_WINDOW_MS terakhir. Jadi "buka -> remas" langsung terpicu begitu tangan menutup.
     */
    private fun handleOpenness(score: Float?, now: Long) {
        if (score == null) {
            openFrames = 0
            fistFrames = 0
            smoothOpenness = -1f
            AirTransferState.gesture = "NONE"
            AirTransferState.openness = -1f
            return
        }

        lastHandAt = now

        smoothOpenness = if (smoothOpenness < 0f) {
            score
        } else {
            smoothOpenness + SMOOTH_ALPHA * (score - smoothOpenness)
        }
        val s = smoothOpenness
        AirTransferState.openness = s

        when {
            s >= OPEN_HIGH -> {
                AirTransferState.gesture = "OPEN"
                fistFrames = 0
                openFrames++
                if (openFrames >= CONFIRM_FRAMES) {
                    if (pose != Gesture.OPEN) {
                        val fromFist = now - lastFistAt <= TRANSITION_WINDOW_MS
                        pose = Gesture.OPEN
                        if (fromFist) {
                            mainHandler.post { onTransition(Gesture.FIST, Gesture.OPEN) }
                        }
                    }
                    lastOpenAt = now
                }
            }

            s <= FIST_LOW -> {
                AirTransferState.gesture = "FIST"
                openFrames = 0
                fistFrames++
                if (fistFrames >= CONFIRM_FRAMES) {
                    if (pose != Gesture.FIST) {
                        val fromOpen = now - lastOpenAt <= TRANSITION_WINDOW_MS
                        pose = Gesture.FIST
                        if (fromOpen) {
                            mainHandler.post { onTransition(Gesture.OPEN, Gesture.FIST) }
                        }
                    }
                    lastFistAt = now
                }
            }

            else -> {
                AirTransferState.gesture = "MID"
                openFrames = 0
                fistFrames = 0
            }
        }
    }

    // =====================================================================
    // Mesin status AirTransfer (main thread)
    // =====================================================================

    private fun onTransition(from: Gesture, to: Gesture) {
        if (!AirTransferState.running) return

        val now = SystemClock.elapsedRealtime()
        if (now < cooldownUntil) {
            AirTransferState.log("Gestur ${from.name}->${to.name} diabaikan (jeda)")
            return
        }
        AirTransferState.log("Gestur ${from.name}->${to.name} (state=$state)")

        if (from == Gesture.OPEN && to == Gesture.FIST) {
            // Pengirim: tangan terbuka lalu meremas.
            if (state == AirTransferState.IDLE) beginGrab()
        } else if (from == Gesture.FIST && to == Gesture.OPEN) {
            // Penerima: tangan meremas lalu terbuka.
            val armedLongEnough = state == AirTransferState.ARMED &&
                now - armedAt > MIN_ARMED_BEFORE_RECEIVE_MS
            if (state == AirTransferState.IDLE || armedLongEnough) beginReceive()
        }
    }

    private fun scheduleTimeout(ms: Long) {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, ms)
    }

    private fun endSession(text: String) {
        mainHandler.removeCallbacks(timeoutRunnable)
        hideSpinner()
        AirTransferState.log("Sesi selesai: $text")
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (e: Exception) {
            Log.w(TAG, "endSession nearby", e)
        }

        isReceiver = false
        connecting = false
        endpointId = null
        outgoingPayloadId = -1L
        outgoingLink = null
        incoming.clear()
        cooldownUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS

        setState(AirTransferState.IDLE, text)
    }

    // ---------- FIST: ambil tangkapan layar lalu siaran ----------

    // ---------- Link yang dibagikan dari aplikasi lain ----------

    private fun handleSharedLink(url: String?) {
        if (url == null || LinkPolicy.evaluate(url) == LinkPolicy.Verdict.INVALID) {
            Toast.makeText(applicationContext, "AirTransfer: link tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        val host = LinkPolicy.hostOf(url) ?: "link"
        AirTransferState.pendingLink = url
        AirTransferState.pendingLinkAt = System.currentTimeMillis()
        bubble?.setLinkPending(true)
        AirTransferState.log("Link dibagikan: $host")

        mainHandler.removeCallbacks(expireLinkRunnable)
        mainHandler.postDelayed(expireLinkRunnable, LINK_TTL_MS)

        if (state == AirTransferState.IDLE) {
            setMessage("Link siap dikirim ($host). Buka tangan lalu remas untuk mengirim")
        }
        Toast.makeText(applicationContext, "Link siap dikirim ($host)", Toast.LENGTH_SHORT).show()

        // Gestur butuh kamera: nyalakan otomatis kalau masih mati.
        if (!cameraWanted) startCamera()
    }

    private fun clearPendingLink() {
        mainHandler.removeCallbacks(expireLinkRunnable)
        AirTransferState.pendingLink = null
        AirTransferState.pendingLinkAt = 0L
        bubble?.setLinkPending(false)
        if (state == AirTransferState.IDLE) {
            setMessage("Kamera aktif. Kirim: tangan terbuka lalu remas. Terima: remas lalu buka tangan.")
        }
    }

    private fun beginGrabLink(link: String) {
        outgoingLink = link
        shotFile = null
        val host = LinkPolicy.hostOf(link) ?: "link"

        buzz()
        AirTransferState.log("Grab link: $host")

        if (Settings.canDrawOverlays(this)) {
            val animator = grabAnimator ?: GrabAnimator(this).also { grabAnimator = it }
            animator.play(makeLinkBitmap(host))
        }

        startAdvertising()
        setMessage("Link siap dikirim ($host). Bawa kepalan ke perangkat tujuan, lalu buka tangan")
    }

    /** Kartu biru bertuliskan LINK + nama domain, dipakai sebagai "foto" pada animasi. */
    private fun makeLinkBitmap(host: String): Bitmap {
        val dm = resources.displayMetrics
        val w = dm.widthPixels / 2
        val h = dm.heightPixels / 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            0xFF0F172A.toInt(), 0xFF2563EB.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        paint.color = 0xFFFFFFFF.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textSize = w * 0.16f
        canvas.drawText("LINK", w / 2f, h / 2f - w * 0.02f, paint)

        paint.typeface = android.graphics.Typeface.DEFAULT
        paint.alpha = 220
        paint.textSize = w * 0.07f
        canvas.drawText(host.take(22), w / 2f, h / 2f + w * 0.12f, paint)
        return bmp
    }

    private fun handleReceivedLink(bytes: ByteArray?) {
        val text = bytes?.toString(Charsets.UTF_8) ?: ""
        val url = if (text.startsWith("LINK|")) text.removePrefix("LINK|") else null
        val verdict = if (url == null) LinkPolicy.Verdict.INVALID else LinkPolicy.evaluate(url)

        if (url == null || verdict == LinkPolicy.Verdict.INVALID) {
            AirTransferState.log("Link ditolak (tidak valid)")
            mainHandler.postDelayed({ endSession("Link tidak valid ditolak") }, 800L)
            return
        }

        hideSpinner()
        val host = LinkPolicy.hostOf(url) ?: "link"
        val now = SystemClock.elapsedRealtime()
        val autoOpen = verdict == LinkPolicy.Verdict.TRUSTED &&
            now - lastAutoOpenAt > AUTO_OPEN_COOLDOWN_MS

        AirTransferState.receivedLink = url
        AirTransferState.receivedLinkTime = System.currentTimeMillis()
        if (autoOpen) {
            lastAutoOpenAt = now
        } else {
            AirTransferState.linkUnseen = true
        }
        AirTransferState.log("Link diterima: $host (${if (autoOpen) "dibuka otomatis" else "butuh konfirmasi"})")

        buzz()

        val reveal: () -> Unit = { if (autoOpen) openUrl(url) else openApp() }
        if (Settings.canDrawOverlays(this)) {
            val animator = grabAnimator ?: GrabAnimator(this).also { grabAnimator = it }
            animator.playReceive(makeLinkBitmap(host), reveal)
        } else {
            reveal()
        }

        // Beri waktu sebentar agar pengirim menerima konfirmasi sebelum koneksi ditutup.
        mainHandler.postDelayed({
            endSession(if (autoOpen) "Membuka link: $host" else "Link diterima, menunggu konfirmasi")
        }, 800L)
    }

    private fun openUrl(url: String) {
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Gagal membuka link", e)
            openApp()
        }
    }

    private fun beginGrab() {
        outgoingLink = null

        // Link yang baru dibagikan lebih diutamakan daripada screenshot (tidak butuh rekam layar).
        val link = AirTransferState.pendingLink
        if (link != null &&
            System.currentTimeMillis() - AirTransferState.pendingLinkAt <= LINK_TTL_MS
        ) {
            beginGrabLink(link)
            return
        }

        if (!AirTransferState.projectionActive) {
            cooldownUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS
            setMessage("Rekam layar tidak aktif: perangkat ini hanya bisa menerima")
            return
        }

        buzz()
        setState(AirTransferState.GRABBING, "Mengambil tangkapan layar…")

        ioExecutor.execute {
            val file = captureShot()

            // Versi kecil untuk animasi (dibuat di luar main thread).
            val animBitmap: Bitmap? = file?.let {
                try {
                    BitmapFactory.decodeFile(
                        it.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = 2 }
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "decode untuk animasi gagal", e)
                    null
                }
            }

            mainHandler.post {
                if (!AirTransferState.running) return@post
                if (file == null) {
                    endSession("Gagal mengambil tangkapan layar")
                    return@post
                }
                shotFile = file
                AirTransferState.shotPath = file.absolutePath
                AirTransferState.shotTime = System.currentTimeMillis()

                // Animasi dimulai setelah layar tertangkap, jadi tidak ikut terekam.
                if (animBitmap != null && Settings.canDrawOverlays(this)) {
                    val animator = grabAnimator ?: GrabAnimator(this).also { grabAnimator = it }
                    animator.play(animBitmap)
                }

                startAdvertising()
            }
        }
    }

    /** Nearby butuh Bluetooth, Wi-Fi (tidak harus tersambung), dan Lokasi menyala. */
    private fun radioProblem(): String? {
        val off = ArrayList<String>()
        try {
            val bt = (getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            if (bt == null || !bt.isEnabled) off.add("Bluetooth")
        } catch (e: Exception) {
            Log.w(TAG, "cek Bluetooth", e)
        }
        try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifi == null || !wifi.isWifiEnabled) off.add("Wi-Fi")
        } catch (e: Exception) {
            Log.w(TAG, "cek Wi-Fi", e)
        }
        try {
            val loc = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (loc == null || !LocationManagerCompat.isLocationEnabled(loc)) off.add("Lokasi")
        } catch (e: Exception) {
            Log.w(TAG, "cek Lokasi", e)
        }
        return if (off.isEmpty()) null
        else "Nyalakan " + off.joinToString(", ") + " lalu coba lagi"
    }

    private fun startAdvertising() {
        radioProblem()?.let {
            endSession(it)
            return
        }
        armedAt = SystemClock.elapsedRealtime()
        isReceiver = false
        setState(
            AirTransferState.ARMED,
            "Siap dikirim. Bawa kepalan ke perangkat tujuan, lalu buka tangan"
        )

        client.startAdvertising(
            localName,
            SERVICE_ID,
            connectionCallback,
            AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        ).addOnSuccessListener {
            AirTransferState.log("Siaran aktif")
        }.addOnFailureListener { e ->
            Log.e(TAG, "startAdvertising gagal", e)
            endSession("Siaran Nearby gagal: ${e.message}")
        }

        scheduleTimeout(ARMED_TIMEOUT_MS)
    }

    // ---------- OPEN: cari pengirim ----------

    private fun beginReceive() {
        radioProblem()?.let {
            endSession(it)
            return
        }
        if (state == AirTransferState.ARMED) {
            try {
                client.stopAdvertising()
            } catch (e: Exception) {
                Log.w(TAG, "stopAdvertising", e)
            }
        }

        isReceiver = true
        connecting = false
        buzz()
        setState(AirTransferState.RECEIVING, "Mencari pengirim di dekat sini…")
        showSpinner()
        receiveRetries = 0

        client.startDiscovery(
            SERVICE_ID,
            discoveryCallback,
            DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        ).addOnSuccessListener {
            AirTransferState.log("Pencarian aktif")
        }.addOnFailureListener { e ->
            Log.e(TAG, "startDiscovery gagal", e)
            endSession("Pencarian Nearby gagal: ${e.message}")
        }

        scheduleTimeout(RECEIVE_TIMEOUT_MS)
    }

    /**
     * Pengirim lama yang masih tercache atau koneksi yang gagal sesaat sering membuat pencarian
     * "berhenti" tiba-tiba. Selama masih ada jatah ulang, cari lagi alih-alih mengakhiri sesi.
     */
    private fun retryDiscovery(reason: String): Boolean {
        if (!isReceiver || receiveRetries >= MAX_RECEIVE_RETRIES) return false
        receiveRetries++
        AirTransferState.log("Ulang pencarian ($receiveRetries/$MAX_RECEIVE_RETRIES): $reason")

        connecting = false
        endpointId = null
        try {
            client.stopAllEndpoints()
        } catch (e: Exception) {
            Log.w(TAG, "stopAllEndpoints", e)
        }

        setState(AirTransferState.RECEIVING, "Mencari pengirim di dekat sini…")

        client.startDiscovery(
            SERVICE_ID,
            discoveryCallback,
            DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        ).addOnFailureListener { e ->
            Log.e(TAG, "startDiscovery ulang gagal", e)
            endSession("Pencarian Nearby gagal: ${e.message}")
        }

        scheduleTimeout(RECEIVE_TIMEOUT_MS)
        return true
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            if (state != AirTransferState.RECEIVING || connecting) return
            connecting = true
            AirTransferState.log("Pengirim ditemukan: ${info.endpointName}")
            client.stopDiscovery()
            setMessage("Pengirim ditemukan, menghubungkan…")
            client.requestConnection(localName, id, connectionCallback)
                .addOnFailureListener { e ->
                    Log.e(TAG, "requestConnection gagal", e)
                    if (!retryDiscovery("requestConnection gagal: ${e.message}")) {
                        endSession("Gagal terhubung: ${e.message}")
                    }
                }
        }

        override fun onEndpointLost(id: String) = Unit
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            endpointId = id
            AirTransferState.log("Koneksi diminta oleh/ke ${info.endpointName}")
            // P2P_POINT_TO_POINT: hanya satu koneksi. Berhenti siaran begitu ada yang menghubungi.
            if (state == AirTransferState.ARMED) {
                client.stopAdvertising()
            }
            mainHandler.removeCallbacks(timeoutRunnable)
            setState(AirTransferState.TRANSFERRING, "Menghubungkan…")
            client.acceptConnection(id, payloadCallback)
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            AirTransferState.log("Hasil koneksi: ${result.status.statusCode}")
            if (!result.status.isSuccess) {
                if (isReceiver && retryDiscovery("koneksi gagal (${result.status.statusCode})")) {
                    return
                }
                endSession("Koneksi gagal atau ditolak")
                return
            }

            if (isReceiver) {
                setMessage("Terhubung, menerima file…")
                scheduleTimeout(60_000L)
            } else {
                sendShot(id)
            }
        }

        override fun onDisconnected(id: String) {
            if (state == AirTransferState.TRANSFERRING) {
                endSession("Koneksi terputus sebelum selesai")
            }
        }
    }

    private fun sendShot(id: String) {
        val link = outgoingLink
        if (link != null) {
            try {
                val payload = Payload.fromBytes(("LINK|" + link).toByteArray(Charsets.UTF_8))
                outgoingPayloadId = payload.id
                client.sendPayload(id, payload)
                setMessage("Mengirim link…")
                scheduleTimeout(30_000L)
            } catch (e: Exception) {
                Log.e(TAG, "kirim link gagal", e)
                endSession("Gagal mengirim link: ${e.message}")
            }
            return
        }

        val file = shotFile
        if (file == null || !file.exists()) {
            endSession("Tangkapan layar tidak ditemukan")
            return
        }

        try {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val payload = Payload.fromFile(pfd)
            outgoingPayloadId = payload.id
            client.sendPayload(id, payload)
            setMessage("Mengirim…")
            scheduleTimeout(60_000L)
        } catch (e: Exception) {
            Log.e(TAG, "sendPayload gagal", e)
            endSession("Gagal mengirim: ${e.message}")
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            if (payload.type == Payload.Type.FILE || payload.type == Payload.Type.BYTES) {
                incoming[payload.id] = payload
            }
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) {
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    if (update.totalBytes > 0) {
                        val pct = (update.bytesTransferred * 100 / update.totalBytes).toInt()
                        setMessage(if (isReceiver) "Menerima $pct%" else "Mengirim $pct%")
                    }
                }

                PayloadTransferUpdate.Status.SUCCESS -> {
                    if (isReceiver) {
                        val payload = incoming[update.payloadId] ?: return
                        if (payload.type == Payload.Type.BYTES) {
                            handleReceivedLink(payload.asBytes())
                            return
                        }
                        ioExecutor.execute {
                            val saved = saveReceived(payload)
                            val bitmap = saved?.second?.let { decodeReceived(it) }
                            mainHandler.post { finishReceive(saved, bitmap) }
                        }
                    } else if (update.payloadId == outgoingPayloadId) {
                        if (outgoingLink != null) clearPendingLink()
                        setMessage("Terkirim")
                        buzz()
                        // Beri waktu sebentar agar sisi penerima menyelesaikan penyimpanan.
                        mainHandler.postDelayed({ endSession("Terkirim") }, 1_000L)
                    }
                }

                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> endSession("Transfer gagal")

                else -> Unit
            }
        }
    }

    private fun finishReceive(saved: Pair<String, String?>?, bitmap: Bitmap?) {
        hideSpinner()

        if (saved == null) {
            endSession("Gagal menyimpan file yang diterima")
            return
        }

        AirTransferState.receivedName = saved.first
        AirTransferState.receivedUri = saved.second
        AirTransferState.receivedTime = System.currentTimeMillis()
        AirTransferState.receivedUnseen = true

        buzz()

        if (bitmap != null && Settings.canDrawOverlays(this)) {
            // Foto "terserap" masuk dari bawah kamera, lalu aplikasi terbuka menampilkannya.
            val animator = grabAnimator ?: GrabAnimator(this).also { grabAnimator = it }
            animator.playReceive(bitmap) { openApp() }
        } else {
            Toast.makeText(applicationContext, "AirTransfer: diterima ${saved.first}", Toast.LENGTH_LONG).show()
        }

        endSession("Diterima: ${saved.first}")
    }

    private fun openApp() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Gagal membuka aplikasi", e)
        }
    }

    private fun decodeReceived(uriString: String): Bitmap? {
        return try {
            contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                BitmapFactory.decodeStream(
                    input,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = 2 }
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "decode foto diterima gagal", e)
            null
        }
    }

    private fun showSpinner() {
        if (!Settings.canDrawOverlays(this)) return
        val sp = spinner ?: ReceiveSpinner(this).also { spinner = it }
        sp.show()
    }

    private fun hideSpinner() {
        spinner?.hide()
    }

    /** Menyimpan file Nearby ke galeri (Pictures/AirTransfer). Mengembalikan (nama, uri). */
    private fun saveReceived(payload: Payload): Pair<String, String?>? {
        val nearbyFile = payload.asFile() ?: return null
        val name = "AirTransfer_${System.currentTimeMillis()}.png"

        return try {
            val source: InputStream? = if (Build.VERSION.SDK_INT >= 29) {
                nearbyFile.asUri()?.let { contentResolver.openInputStream(it) }
            } else {
                nearbyFile.asJavaFile()?.let { FileInputStream(it) }
            }
            if (source == null) return null

            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AirTransfer")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                ) ?: return null

                source.use { input ->
                    contentResolver.openOutputStream(uri)?.use { out -> input.copyTo(out) }
                }

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)

                // Hapus salinan sementara milik Nearby (Download/Nearby).
                try {
                    nearbyFile.asUri()?.let { contentResolver.delete(it, null, null) }
                } catch (e: Exception) {
                    Log.w(TAG, "hapus file sementara Nearby gagal", e)
                }
                Pair(name, uri.toString())
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
                val target = File(dir, name)
                source.use { input -> FileOutputStream(target).use { out -> input.copyTo(out) } }
                Pair(name, "file://" + target.absolutePath)
            }
        } catch (e: Exception) {
            Log.e(TAG, "saveReceived gagal", e)
            null
        }
    }

    // =====================================================================
    // Tangkap layar (MediaProjection)
    // =====================================================================

    private fun screenSize(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            Pair(b.width(), b.height())
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    private fun setupProjection(resultCode: Int, data: Intent) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val p = manager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("MediaProjection null")
        projection = p

        // Wajib didaftarkan sebelum createVirtualDisplay (Android 14+).
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post {
                    AirTransferState.projectionActive = false
                    releaseCapture()
                    if (AirTransferState.running) {
                        setMessage("Rekam layar dihentikan sistem: hanya bisa menerima")
                    }
                }
            }
        }, captureHandler)

        val (w, h) = screenSize()
        val density = resources.displayMetrics.densityDpi

        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        imageReader = reader

        // Simpan frame terbaru saja; saat FIST tinggal dikonversi menjadi file.
        reader.setOnImageAvailableListener({ r ->
            try {
                val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                synchronized(imageLock) {
                    latestImage?.close()
                    latestImage = image
                }
            } catch (e: Exception) {
                Log.w(TAG, "acquireLatestImage", e)
            }
        }, captureHandler)

        virtualDisplay = p.createVirtualDisplay(
            "AirTransferCapture",
            w, h, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler
        )

        captureAttached = true
        AirTransferState.projectionActive = true

        // Layar baru direkam saat ada tangan di depan kamera (lihat updateCaptureState).
        if (pauseCaptureWhenIdle) {
            captureHandler.post { detachCapture() }
        }
    }

    /** Menyambung / memutus penyaluran layar ke ImageReader agar tidak membebani GPU saat standby. */
    private fun updateCaptureState(wantAttached: Boolean) {
        if (!pauseCaptureWhenIdle || !AirTransferState.projectionActive) return
        if (state != AirTransferState.IDLE) return
        if (wantAttached == captureAttached) return
        captureAttached = wantAttached
        captureHandler.post {
            if (wantAttached) attachCapture() else detachCapture()
        }
    }

    private fun attachCapture() {
        try {
            val surface = imageReader?.surface ?: return
            virtualDisplay?.setSurface(surface)
            captureAttached = true
        } catch (e: Exception) {
            Log.w(TAG, "attachCapture", e)
        }
    }

    private fun detachCapture() {
        try {
            virtualDisplay?.setSurface(null)
        } catch (e: Exception) {
            Log.w(TAG, "detachCapture", e)
        }
        synchronized(imageLock) {
            latestImage?.close()
            latestImage = null
        }
        captureAttached = false
    }

    private fun awaitFrame(timeoutMs: Long): Boolean {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < end) {
            synchronized(imageLock) {
                if (latestImage != null) return true
            }
            try {
                Thread.sleep(20)
            } catch (e: InterruptedException) {
                return false
            }
        }
        return false
    }

    private fun captureShot(): File? {
        // Kalau layar sedang "dijeda" (hemat daya), sambungkan lalu tunggu frame segar.
        if (!captureAttached) {
            captureAttached = true
            captureHandler.post { attachCapture() }
        }
        if (!awaitFrame(700L)) {
            if (pauseCaptureWhenIdle) {
                // Perangkat ini tidak mengirim frame setelah disambung ulang: matikan mode hemat capture.
                pauseCaptureWhenIdle = false
                AirTransferState.log("Capture hemat gagal menghasilkan frame; dimatikan untuk sesi ini")
            }
            return null
        }

        return try {
            val bitmap: Bitmap = synchronized(imageLock) {
                val image = latestImage ?: return null
                val plane = image.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val paddedWidth = rowStride / pixelStride

                val full = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                val buffer = plane.buffer
                buffer.rewind()
                full.copyPixelsFromBuffer(buffer)

                if (paddedWidth != image.width) {
                    Bitmap.createBitmap(full, 0, 0, image.width, image.height)
                } else {
                    full
                }
            }

            val dir = File(cacheDir, "shots").apply { mkdirs() }
            // Bersihkan tangkapan lama.
            dir.listFiles()?.forEach { it.delete() }

            val file = File(dir, "airtransfer_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file
        } catch (e: Exception) {
            Log.e(TAG, "captureShot gagal", e)
            null
        }
    }

    private fun releaseCapture() {
        try {
            virtualDisplay?.release()
        } catch (e: Exception) {
            Log.w(TAG, "release virtualDisplay", e)
        }
        virtualDisplay = null

        synchronized(imageLock) {
            try {
                latestImage?.close()
            } catch (e: Exception) {
                Log.w(TAG, "close image", e)
            }
            latestImage = null
        }

        try {
            imageReader?.close()
        } catch (e: Exception) {
            Log.w(TAG, "close reader", e)
        }
        imageReader = null

        try {
            projection?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "stop projection", e)
        }
        projection = null
    }
}
