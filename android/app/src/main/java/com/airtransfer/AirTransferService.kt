package com.airtransfer

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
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

        private const val TAG = "AirTransfer"
        private const val CHANNEL_ID = "airtransfer_service"
        private const val NOTIF_ID = 4201
        private const val SERVICE_ID = "com.airtransfer.nearby.v1"

        private const val FIST_FRAMES = 5
        private const val OPEN_FRAMES = 4
        private const val ARMED_TIMEOUT_MS = 20_000L
        private const val RECEIVE_TIMEOUT_MS = 10_000L
        private const val MIN_ARMED_BEFORE_RECEIVE_MS = 1_500L
        private const val COOLDOWN_MS = 3_000L
        private const val TRANSITION_WINDOW_MS = 2_500L
    }

    private enum class Gesture { NONE, FIST, OPEN }

    // ---------------- lifecycle owner (untuk CameraX) ----------------
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor()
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

    private var candidate = Gesture.NONE
    private var candidateCount = 0
    private var confirmed = Gesture.NONE
    private var confirmedSeenAt = 0L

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

    override fun onCreate() {
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
        captureThread = HandlerThread("airtransfer-capture").also { it.start() }
        captureHandler = Handler(captureThread.looper)
        client = Nearby.getConnectionsClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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

    private fun toggleCamera() {
        if (!AirTransferState.running) return
        if (cameraWanted) stopCamera() else startCamera()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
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
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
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

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { proxy -> analyze(proxy) }

                provider.unbindAll()
                provider.bindToLifecycle(this, selector, preview, analysis)

                AirTransferState.publishPreview(preview)
                AirTransferState.cameraOn = true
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

    private fun stopCamera() {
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

        candidate = Gesture.NONE
        candidateCount = 0
        confirmed = Gesture.NONE
        confirmedSeenAt = 0L

        if (state == AirTransferState.IDLE) {
            setMessage("Kamera mati. Ketuk bubble AT untuk menyalakan")
        }
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            val lm = landmarker ?: return
            val rotation = proxy.imageInfo.rotationDegrees
            val bitmap = proxy.toBitmap()

            val mpImage = BitmapImageBuilder(bitmap).build()
            val options = ImageProcessingOptions.builder()
                .setRotationDegrees(rotation)
                .build()

            val result = lm.detectForVideo(mpImage, options, SystemClock.uptimeMillis())
            handleRawGesture(classify(result, bitmap.width, bitmap.height, rotation))
        } catch (e: Exception) {
            Log.e(TAG, "analyze gagal", e)
        } finally {
            proxy.close()
        }
    }

    /**
     * Jari dianggap lurus kalau ujung jari lebih jauh dari sendi PIP (diukur dari pergelangan),
     * dan menekuk kalau lebih dekat. FIST = minimal 3 jari menekuk, OPEN = keempat jari lurus.
     */
    private fun classify(
        result: HandLandmarkerResult,
        w: Int,
        h: Int,
        rotation: Int
    ): Gesture {
        val hands = result.landmarks()
        if (hands.isEmpty()) return Gesture.NONE

        val lm = hands[0]
        if (lm.size < 21) return Gesture.NONE

        val rw = if (rotation % 180 == 0) w else h
        val rh = if (rotation % 180 == 0) h else w

        fun dist(a: Int, b: Int): Float {
            val dx = (lm[a].x() - lm[b].x()) * rw
            val dy = (lm[a].y() - lm[b].y()) * rh
            return hypot(dx, dy)
        }

        val tips = intArrayOf(8, 12, 16, 20)
        val pips = intArrayOf(6, 10, 14, 18)

        var extended = 0
        var curled = 0
        for (i in 0..3) {
            val tip = dist(tips[i], 0)
            val pip = dist(pips[i], 0)
            if (tip > pip * 1.15f) {
                extended++
            } else if (tip < pip) {
                curled++
            }
        }

        return when {
            extended == 4 -> Gesture.OPEN
            curled >= 3 -> Gesture.FIST
            else -> Gesture.NONE
        }
    }

    /**
     * Gestur dihitung sebagai TRANSISI antar dua pose yang sudah stabil beberapa frame:
     *   TERBUKA -> REMAS : pengirim mengambil layar
     *   REMAS -> TERBUKA : penerima menerima file
     * Transisi hanya sah kalau pose sebelumnya masih terlihat dalam TRANSITION_WINDOW_MS.
     */
    private fun handleRawGesture(g: Gesture) {
        AirTransferState.gesture = g.name
        val now = SystemClock.elapsedRealtime()

        if (g == candidate) {
            candidateCount++
        } else {
            candidate = g
            candidateCount = 1
        }

        if (g == Gesture.NONE) return

        if (g == confirmed) {
            confirmedSeenAt = now
            return
        }

        val needed = if (g == Gesture.FIST) FIST_FRAMES else OPEN_FRAMES
        if (candidateCount < needed) return

        val previous = confirmed
        val gap = now - confirmedSeenAt
        confirmed = g
        confirmedSeenAt = now

        if (previous != Gesture.NONE && gap <= TRANSITION_WINDOW_MS) {
            mainHandler.post { onTransition(previous, g) }
        }
    }

    // =====================================================================
    // Mesin status AirTransfer (main thread)
    // =====================================================================

    private fun onTransition(from: Gesture, to: Gesture) {
        if (!AirTransferState.running) return

        val now = SystemClock.elapsedRealtime()
        if (now < cooldownUntil) return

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
        incoming.clear()
        cooldownUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS

        setState(AirTransferState.IDLE, text)
    }

    // ---------- FIST: ambil tangkapan layar lalu siaran ----------

    private fun beginGrab() {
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
        ).addOnFailureListener { e ->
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

        client.startDiscovery(
            SERVICE_ID,
            discoveryCallback,
            DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        ).addOnFailureListener { e ->
            Log.e(TAG, "startDiscovery gagal", e)
            endSession("Pencarian Nearby gagal: ${e.message}")
        }

        scheduleTimeout(RECEIVE_TIMEOUT_MS)
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            if (state != AirTransferState.RECEIVING || connecting) return
            connecting = true
            client.stopDiscovery()
            setMessage("Pengirim ditemukan, menghubungkan…")
            client.requestConnection(localName, id, connectionCallback)
                .addOnFailureListener { e ->
                    Log.e(TAG, "requestConnection gagal", e)
                    endSession("Gagal terhubung: ${e.message}")
                }
        }

        override fun onEndpointLost(id: String) = Unit
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            endpointId = id
            // P2P_POINT_TO_POINT: hanya satu koneksi. Berhenti siaran begitu ada yang menghubungi.
            if (state == AirTransferState.ARMED) {
                client.stopAdvertising()
            }
            mainHandler.removeCallbacks(timeoutRunnable)
            setState(AirTransferState.TRANSFERRING, "Menghubungkan…")
            client.acceptConnection(id, payloadCallback)
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (!result.status.isSuccess) {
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
            if (payload.type == Payload.Type.FILE) {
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
                        ioExecutor.execute {
                            val saved = saveReceived(payload)
                            val bitmap = saved?.second?.let { decodeReceived(it) }
                            mainHandler.post { finishReceive(saved, bitmap) }
                        }
                    } else if (update.payloadId == outgoingPayloadId) {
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

        AirTransferState.projectionActive = true
    }

    private fun captureShot(): File? {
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
