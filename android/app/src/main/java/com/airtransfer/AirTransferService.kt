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
import android.database.ContentObserver
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.os.StatFs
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
import com.google.android.gms.nearby.connection.BandwidthInfo
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionType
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
        const val ACTION_FILES = "com.airtransfer.FILES"
        const val ACTION_CLEAR_FILES = "com.airtransfer.CLEAR_FILES"
        const val ACTION_PROJECTION_RESULT = "com.airtransfer.PROJECTION_RESULT"

        private const val FILE_CONFIRM_BYTES = 100L * 1024 * 1024  // di atas ini penerima ditanya dulu
        private const val FILE_CONFIRM_TIMEOUT_MS = 90_000L
        // Nearby melaporkan kemajuan jarang-jarang, dan peningkatan ke jalur cepat (Wi-Fi) bisa makan puluhan detik,
        // terutama saat aplikasi di latar belakang. Batas lama 30 dtk memutus transfer yang sebenarnya masih jalan.
        private const val FILE_STALL_TIMEOUT_MS = 3 * 60_000L      // tanpa kemajuan selama ini -> gagal
        private const val FILE_SAVE_TIMEOUT_MS = 15 * 60_000L      // menunggu penyimpanan berkas besar

        private const val TAG = "AirTransfer"
        private const val CHANNEL_ID = "airtransfer_service"
        private const val NOTIF_ID = 4201
        // v2: strategi Nearby berubah (P2P_STAR), tidak kompatibel dengan versi lama.
        private const val SERVICE_ID = "com.airtransfer.nearby.v2"

        // ---- Pengirim sebagai hub: beberapa penerima boleh tersambung lebih dulu ----
        private const val BANDWIDTH_WAIT_MS = 6_000L          // tunggu jalur Wi-Fi sebelum kirim berkas
        private const val BANDWIDTH_WAIT_MIN_BYTES = 5L * 1024 * 1024 // berkas kecil langsung dikirim
        private const val MAX_PEERS = 1          // maksimal penerima yang disambungkan bersamaan
        private const val PRESEND_MAX = 3        // maksimal penerima yang sudah diberi potongan terenkripsi sebelum 'lepas'
        private const val TIE_WINDOW_MS = 300L   // tunggu sinyal lepas lain sebelum memilih pemenang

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
        private const val HOLD_LOST_MS = 1_500L      // tangan hilang selama ini sebelum 'lepas' -> batal
        private const val HOLD_CHECK_MS = 300L
        private const val JPEG_QUALITY = 88
        private const val AUTO_OPEN_COOLDOWN_MS = 5_000L
        private const val PALM_LOST_MS = 700L // telapak hilang selama ini -> "..." disembunyikan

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
    private var cancelButton: CancelButton? = null
    private var cancelling = false
    private var halo: HaloOverlay? = null
    private val rxPreview = ArrayList<PreviewActivity.Item>()
    private var openSince = 0L

    private fun halo() = halo ?: HaloOverlay(this).also { halo = it }

    private fun showHalo() {
        if (!Settings.canDrawOverlays(this) || SystemClock.elapsedRealtime() < cooldownUntil) return
        halo().show()
        mainHandler.removeCallbacks(haloWatcher)
        mainHandler.postDelayed(haloWatcher, 100L)
    }

    private val haloWatcher: Runnable = object : Runnable {
        override fun run() {
            val h = halo ?: return
            val now = SystemClock.elapsedRealtime()
            val lost = if (isReceiver) !releaseRequested && now - lastHandAt > 600L
            else state == AirTransferState.IDLE && now - lastOpenAt > 450L
            if (lost) h.hide() else if (h.visible) mainHandler.postDelayed(this, 100L)
        }
    }
    private var indicator: StatusIndicator? = null
    @Volatile private var palmDots = false
    private var landmarker: HandLandmarker? = null

    private var smoothOpenness = -1f
    private var openFrames = 0
    private var fistFrames = 0
    private var pose = Gesture.NONE
    private var lastOpenAt = 0L
    private var lastFistAt = 0L

    private var frameBitmap: Bitmap? = null

    // hemat daya
    @Volatile private var lastHandAt = 0L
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
    private val localName: String get() = DeviceNames.friendly(this)

    private var shotFile: File? = null
    private var isReceiver = false
    private var connecting = false
    private var receiveRetries = 0
    private var lastAutoOpenAt = 0L
    private val expireLinkRunnable = Runnable {
        AirTransferState.log("Link kedaluwarsa")
        clearPendingLink()
    }
    private var endpointId: String? = null // penerima: satu pengirim (spoke)
    private val incoming = HashMap<Long, Payload>()

    // --- sesi pengirim (hub) ---
    private class Peer(val id: String, val joinedAt: Long) {
        var name = ""
        var connected = false
        var sentMeta = false
        var keySent = false
        var releaseAt = 0L
        var queued = 0   // jumlah payload yang diantrekan ke penerima ini
        var done = 0     // yang sudah selesai terkirim
        val pending = HashSet<Long>()
    }

    private val peers = LinkedHashMap<String, Peer>()
    private var selectedPeer: String? = null
    private var decisionPosted = false
    private val decideRunnable = Runnable { decideWinner() }
    private var prepared: Transfer.Prepared? = null
    private var sendDone = false
    private var resuming = false

    // --- mode berkas: pengirim ---
    private var outFiles: List<SharedFile>? = null
    private val filePayloads = LinkedHashMap<Long, Payload>()
    private val fileProgress = HashMap<Long, Long>()
    private var fileTotalBytes = 0L
    private var fileAccepted = false
    private val fastEndpoints = HashSet<String>()     // endpoint yang sudah di jalur cepat
    private var bandwidthWait: Runnable? = null       // pengiriman berkas yang menunggu jalur cepat

    // --- mode berkas: penerima ---
    private var rxOffer: List<Transfer.OfferFile>? = null
    private var rxOfferTotal = 0L
    private var rxAccepted = false
    private val rxFilePayloads = HashMap<Long, Payload>()
    private val rxFileProgress = HashMap<Long, Long>()
    private val rxFileDoneIds = HashSet<Long>()
    private val rxFileSaved = ArrayList<String>()
    private var progressTouchedAt = 0L
    private var lastPeerName = ""
    private var lastReceivedSize = 0L
    private var lastLoggedPct = -1
    private var xferStartAt = 0L
    private var failureRecorded = false

    // --- sesi penerima ---
    private var rxMeta: Transfer.Meta? = null
    private val rxChunks = HashMap<Int, Transfer.Chunk>()
    private var rxKeyId = 0L
    private var rxKey: ByteArray? = null
    private var receiverConnected = false
    private var releaseRequested = false
    private var releaseSent = false
    private var finalizing = false

    private var sessionT0 = 0L

    private var state = AirTransferState.IDLE
    private var transferWakeLock: PowerManager.WakeLock? = null
    private var transferWifiLock: WifiManager.WifiLock? = null
    // payload yang berkasnya sudah dipindah: pembatalan tidak boleh menghapusnya
    private val movedPayloads: MutableSet<Long> = java.util.Collections.synchronizedSet(HashSet<Long>())
    private var armedAt = 0L
    private var cooldownUntil = 0L
    private val timeoutRunnable = Runnable {
        val transferring = (outFiles != null && fileAccepted) || (isReceiver && rxAccepted)
        if (transferring) {
            tl("Timeout: tidak ada kemajuan data")
            endSession("Transfer berhenti: tidak ada kemajuan data")
        } else {
            endSession("Waktu habis, tidak ada perangkat tujuan")
        }
    }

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
            ACTION_FILES -> {
                if (started) handleSharedFiles(intent)
                return START_NOT_STICKY
            }
            ACTION_CLEAR_FILES -> {
                if (started) clearPendingFiles()
                return START_NOT_STICKY
            }
            ACTION_PROJECTION_RESULT -> {
                if (started) onProjectionResult(intent)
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
            Toast.makeText(applicationContext, "Gagal memulai AirTransfer: ${e.message}", Toast.LENGTH_LONG).show()
            AirTransferState.state = AirTransferState.ERROR
            AirTransferState.message = "Gagal memulai service: ${e.message}"
            stopSelf()
            return START_NOT_STICKY
        }

        AirTransferState.running = true
        AirTransferTileService.requestRefresh(this)
        setState(AirTransferState.IDLE, "Siap. Kirim: tangan terbuka lalu remas. Terima: remas lalu buka tangan.")

        registry.currentState = Lifecycle.State.STARTED
        registerPowerListeners()
        startPhotoIndex()

        if (hasProjection && data != null) {
            try {
                setupProjection(resultCode, data)
            } catch (e: Exception) {
                Log.e(TAG, "Projection gagal", e)
                AirTransferState.projectionActive = false
                setMessage("Rekam layar gagal: ${e.message}")
            }
        } else {
            // Izin rekam layar tidak diminta di sini: baru diminta saat gestur kirim (lihat beginGrab).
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
                cancelButton = CancelButton(this, b) { cancelByUser() }
                mainHandler.post(cancelWatcher)
                setMessage("Ketuk bubble AT untuk menyalakan kamera")
            } else {
                toggleCamera()
            }
        } else {
            toggleCamera()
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

    // =====================================================================
    // Pembatalan oleh pengguna (tombol X merah di sisi bubble)
    // =====================================================================

    private val cancelWatcher = object : Runnable {
        override fun run() {
            refreshCancelButton()
            publishPeers()
            if (AirTransferState.running) mainHandler.postDelayed(this, 250L)
        }
    }

    /**
     * Boleh dibatalkan bila: layanan aktif, bubble tampil, bubble Aktif (kamera menyala), dan ada yang bisa dibatalkan:
     * sesi yang sedang berjalan (gestur, mencari, mengirim, menerima) atau berkas/link yang menunggu digestur.
     */
    private fun cancellable(): Boolean {
        if (!AirTransferState.running || bubble == null || !AirTransferState.cameraOn) return false
        if (cancelling || sendDone) return false
        val inSession = state == AirTransferState.GRABBING || state == AirTransferState.ARMED ||
            state == AirTransferState.RECEIVING || state == AirTransferState.TRANSFERRING
        val pending = AirTransferState.pendingLink != null || AirTransferState.pendingFiles != null
        return inSession || pending
    }

    private fun refreshCancelButton() {
        val button = cancelButton ?: return
        if (cancellable()) button.show() else button.hide()
    }

    private fun cancelByUser() {
        if (!AirTransferState.running || cancelling) return
        cancelling = true
        AirTransferState.log("Dibatalkan pengguna (state=$state)")
        buzz()
        halo?.cancel()

        // Hentikan aliran data berkas yang sedang berjalan dan buang salinan parsial di penerima.
        for (id in filePayloads.keys.toList()) {
            try {
                client.cancelPayload(id)
            } catch (e: Exception) {
                Log.w(TAG, "cancelPayload", e)
            }
        }
        for ((id, payload) in rxFilePayloads.entries.toList()) {
            try {
                client.cancelPayload(id)
                if (id !in movedPayloads) payload.asFile()?.let { deleteNearbyCopy(it) }
            } catch (e: Exception) {
                Log.w(TAG, "batal terima", e)
            }
        }

        // Berkas/link yang menunggu gestur ikut dibatalkan.
        clearPendingLink()
        clearPendingFiles()

        if (state == AirTransferState.IDLE) {
            cancelling = false
            setMessage("Dibatalkan")
            return
        }

        if (isReceiver) {
            cancelReceive("Dibatalkan") // memberi tahu pengirim, lalu menutup sesi
        } else {
            for ((id, peer) in peers) {
                if (peer.connected) sendBytes(id, byteArrayOf(Transfer.MSG_CANCEL))
            }
            mainHandler.postDelayed({ endSession("Dibatalkan") }, 150L)
        }
    }

    /** Bluetooth / Wi-Fi / Lokasi mati saat gestur: beri tahu dengan jelas, bukan hanya mengubah teks notifikasi. */
    private fun failRadio(text: String) {
        buzz()
        mainHandler.post {
            try {
                Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.w(TAG, "toast", e)
            }
        }
        endSession(text)
    }

    private fun toggleCamera() {
        if (!AirTransferState.running) return
        when {
            cameraWanted -> stopCamera()
            AirTransferState.projectionActive -> startCamera()
            else -> requestProjectionPermission() // sekali per sesi layanan
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        releaseTransferLocks()
        stopPhotoIndex()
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
        cancelButton?.destroy()
        cancelButton = null
        bubble?.hide()
        bubble = null
        halo?.cancel()
        halo = null
        indicator?.hide()
        indicator = null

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
        AirTransferTileService.requestRefresh(this)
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
        if (newState == AirTransferState.TRANSFERRING || newState == AirTransferState.RECEIVING) {
            acquireTransferLocks()
        } else {
            releaseTransferLocks()
        }
        setMessage(text)
    }

    /** WakeLock selalu dipakai selama sesi transfer; WifiLock hanya bila diaktifkan di Pengaturan. */
    private fun acquireTransferLocks() {
        try {
            if (transferWakeLock == null) {
                val power = getSystemService(Context.POWER_SERVICE) as PowerManager
                transferWakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AirTransfer:transfer")
                    .apply {
                        setReferenceCounted(false)
                        acquire(2 * 60 * 60_000L) // batas pengaman
                    }
            }
            if (transferWifiLock == null && AppPrefs.get(this, AppPrefs.KEY_WIFI_LOCK, "off") == "on") {
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= 34) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                else WifiManager.WIFI_MODE_FULL_HIGH_PERF
                transferWifiLock = wifi.createWifiLock(mode, "AirTransfer:wifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "lock transfer", e)
        }
    }

    private fun releaseTransferLocks() {
        try {
            transferWifiLock?.let { if (it.isHeld) it.release() }
            transferWakeLock?.let { if (it.isHeld) it.release() }
        } catch (e: Exception) {
            Log.w(TAG, "lepas lock", e)
        }
        transferWifiLock = null
        transferWakeLock = null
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
            openSince = 0L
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
                    if (openSince == 0L) openSince = now
                    if (now - openSince >= 250L && state == AirTransferState.IDLE && halo?.visible != true) {
                        mainHandler.post { if (state == AirTransferState.IDLE) showHalo() }
                    }
                    if (pose != Gesture.OPEN) {
                        val fromFist = now - lastFistAt <= TRANSITION_WINDOW_MS
                        pose = Gesture.OPEN
                        if (fromFist) {
                            mainHandler.post { onTransition(Gesture.FIST, Gesture.OPEN) }
                        }
                    }
                    lastOpenAt = now
                    if (!palmDots && state == AirTransferState.IDLE) mainHandler.post { onPalmVisible() }
                }
            }

            s <= FIST_LOW -> {
                openSince = 0L
                AirTransferState.gesture = "FIST"
                openFrames = 0
                fistFrames++
                if (fistFrames >= CONFIRM_FRAMES) {
                    if (pose != Gesture.FIST) {
                        val fromOpen = now - lastOpenAt <= TRANSITION_WINDOW_MS
                        pose = Gesture.FIST
                        if (fromOpen) {
                            mainHandler.post { onTransition(Gesture.OPEN, Gesture.FIST) }
                        } else {
                            // Kepalan muncul tanpa didahului tangan terbuka: kepalan sedang dibawa.
                            mainHandler.post { onFistArrived() }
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

    private fun tl(label: String) {
        AirTransferState.log("$label +${SystemClock.elapsedRealtime() - sessionT0}ms")
    }

    private fun isReceiverActive(): Boolean =
        isReceiver && (state == AirTransferState.RECEIVING || state == AirTransferState.TRANSFERRING)

    private fun onTransition(from: Gesture, to: Gesture) {
        if (!AirTransferState.running) return

        // Penerima yang sedang mencari/terhubung: tangan terbuka = "lepas".
        if (from == Gesture.FIST && to == Gesture.OPEN && isReceiverActive()) {
            requestRelease()
            return
        }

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
            // Penerima yang belum sempat menyiapkan koneksi lebih awal.
            val armedLongEnough = state == AirTransferState.ARMED &&
                now - armedAt > MIN_ARMED_BEFORE_RECEIVE_MS
            if (state == AirTransferState.IDLE || armedLongEnough) beginSeek(releaseNow = true)
        }
    }

    /** Kepalan tiba tanpa didahului tangan terbuka = sedang dibawa: siapkan koneksi lebih awal. */
    private fun onFistArrived() {
        if (!AirTransferState.running) return
        if (state != AirTransferState.IDLE) return
        if (SystemClock.elapsedRealtime() < cooldownUntil) return
        AirTransferState.log("Kepalan tiba: menyiapkan koneksi lebih awal")
        beginSeek(releaseNow = false)
        // Halo penerima hanya bila kepalan bertahan (bukan alarm palsu).
        mainHandler.postDelayed({ if (isReceiver && AirTransferState.gesture == "FIST") showHalo() }, 250L)
    }

    private fun scheduleTimeout(ms: Long) {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, ms)
    }

    private fun resetTransferState() {
        isReceiver = false
        connecting = false
        endpointId = null
        resuming = false

        prepared = null
        mainHandler.removeCallbacks(decideRunnable)
        peers.clear()
        selectedPeer = null
        decisionPosted = false
        sendDone = false

        closeUnsentFilePayloads()
        outFiles = null
        filePayloads.clear()
        fileProgress.clear()
        fileTotalBytes = 0L
        fileAccepted = false
        bandwidthWait?.let { mainHandler.removeCallbacks(it) }
        bandwidthWait = null
        fastEndpoints.clear()
        rxOffer = null
        rxOfferTotal = 0L
        rxAccepted = false
        rxFilePayloads.clear()
        rxFileProgress.clear()
        rxFileDoneIds.clear()
        rxFileSaved.clear()
        movedPayloads.clear()
        rxPreview.clear()
        progressTouchedAt = 0L
        lastLoggedPct = -1
        xferStartAt = 0L
        failureRecorded = false
        AirTransferState.clearTransfer()
        AirTransferState.confirmCallback = null

        rxMeta = null
        rxChunks.clear()
        rxKey = null
        rxKeyId = 0L
        receiverConnected = false
        releaseRequested = false
        releaseSent = false
        finalizing = false
        incoming.clear()
    }

    private fun endSession(text: String) {
        recordFailureIfAny(text)
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.removeCallbacks(holdWatcher)
        cancelling = false
        hideIndicator()
        halo?.hide()
        AirTransferState.log("Sesi selesai: $text")
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (e: Exception) {
            Log.w(TAG, "endSession nearby", e)
        }

        resetTransferState()
        cooldownUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS

        setState(AirTransferState.IDLE, text)
    }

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

    /** Kartu logo platform (TikTok, Instagram, Facebook, YouTube; lainnya ikon rantai) untuk animasi link. */
    private fun makeLinkBitmap(url: String): Bitmap =
        LinkLogos.makeCard(this, LinkLogos.platformOf(LinkPolicy.hostOf(url)))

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

    // ---------- PENGIRIM: buka tangan -> remas ----------

    private fun beginGrab() {
        // Link yang baru dibagikan lebih diutamakan daripada screenshot (tidak butuh rekam layar).
        val nowMs = System.currentTimeMillis()
        val link = AirTransferState.pendingLink
        val linkFresh = link != null && nowMs - AirTransferState.pendingLinkAt <= LINK_TTL_MS
        val files = AirTransferState.pendingFiles
        val filesFresh = files != null && nowMs - AirTransferState.pendingFilesAt <= LINK_TTL_MS

        // Yang paling baru dibagikan didahulukan (keduanya tidak butuh rekam layar).
        if (files != null && filesFresh &&
            (!linkFresh || AirTransferState.pendingFilesAt >= AirTransferState.pendingLinkAt)
        ) {
            beginGrabFiles(files)
            return
        }
        if (link != null && linkFresh) {
            beginGrabLink(link)
            return
        }

        if (!AirTransferState.projectionActive) {
            halo?.hide()
            stopCamera()
            setMessage("Ketuk bubble untuk mengizinkan tangkapan layar")
            return
        }
        resetTransferState()
        sessionT0 = SystemClock.elapsedRealtime()
        buzz()
        AirTransferState.log("Grab layar dimulai")

        // Siaran langsung dimulai, tidak menunggu screenshot selesai.
        startAdvertising()
        if (state != AirTransferState.ARMED) return
        setMessage("Mengambil tangkapan layar…")
        halo?.setHidden(true) // agar halo tidak ikut terekam
        mainHandler.postDelayed({ captureAndPrepare() }, 150L)
    }

    // ---------- Izin rekam layar saat gestur (bukan saat aplikasi diaktifkan) ----------

    private fun requestProjectionPermission() {
        try {
            startActivity(
                Intent(this, ProjectionRequestActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.e(TAG, "dialog rekam layar gagal", e)
            setMessage("Tidak bisa meminta izin rekam layar")
        }
    }

    private fun onProjectionResult(intent: Intent) {
        if (!AirTransferState.running) return
        val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data: Intent? = intent.getParcelableExtra(EXTRA_DATA)
        if (code != Activity.RESULT_OK || data == null) {
            setMessage("Izin ditolak. Ketuk bubble untuk mencoba lagi")
            return
        }
        try {
            startAsForeground(true) // wajib sebelum proyeksi dibuat (Android 14)
            setupProjection(code, data)
            startCamera()
        } catch (e: Exception) {
            Log.e(TAG, "Projection gagal", e)
            releaseCapture()
            AirTransferState.projectionActive = false
            setMessage("Rekam layar gagal: ${e.message}")
        }
    }

    /** Mengambil tangkapan layar, mencari foto aslinya, lalu menyiapkan data kirim. Dipanggil saat proyeksi aktif. */
    private fun captureAndPrepare() {
        ioExecutor.execute {
            val file = captureShot()
            val data = try {
                file?.readBytes()
            } catch (e: Exception) {
                Log.w(TAG, "baca screenshot gagal", e)
                null
            }
            val ready = data?.let { Transfer.prepare(Transfer.KIND_IMAGE, it) }
            val animBitmap: Bitmap? = data?.let {
                try {
                    BitmapFactory.decodeByteArray(
                        it, 0, it.size,
                        BitmapFactory.Options().apply { inSampleSize = 2 }
                    )
                } catch (e: Exception) {
                    null
                }
            }

            // Cari file foto aslinya di galeri. Tidak ada yang cocok / ragu -> tetap kirim tangkapan layar.
            val photo: PhotoIndex.MatchResult? = animBitmap?.let {
                try {
                    PhotoIndex.match(this, it)
                } catch (e: Exception) {
                    Log.w(TAG, "pencocokan foto gagal", e)
                    null
                }
            }

            mainHandler.post {
                if (!AirTransferState.running) return@post
                // Sesi sudah berakhir (dibatalkan / waktu habis) selagi layar diambil.
                if (state != AirTransferState.ARMED && state != AirTransferState.TRANSFERRING) return@post

                if (file == null || data == null || ready == null) {
                    endSession("Gagal mengambil tangkapan layar")
                    return@post
                }

                tl("Screenshot siap (${data.size / 1024} KB, ${ready.chunks.size} potongan)")
                val matched = photo?.entry
                val matchedUri = photo?.uri
                if (photo != null && matched != null && matchedUri != null) {
                    tl("Foto asli cocok: ${matched.name} (jarak ${photo.best}, kedua ${photo.second}, ${photo.ms} ms)")
                    prepared = null // file asli dikirim lewat jalur berkas setelah penerima terpilih
                    outFiles = listOf(SharedFile(matchedUri, matched.name, matched.size, matched.mime))
                } else {
                    prepared = ready
                    if (photo != null) {
                        tl(
                            if (photo.indexSize == 0) "Indeks foto belum siap (izin foto?), kirim tangkapan layar"
                            else "Tidak ada foto yang cocok (terbaik=${photo.best}, kedua=${photo.second}, indeks=${photo.indexSize}, ${photo.ms} ms)"
                        )
                    }
                }
                shotFile = file
                AirTransferState.shotPath = file.absolutePath
                AirTransferState.shotTime = System.currentTimeMillis()

                // Animasi dimulai setelah layar tertangkap, jadi tidak ikut terekam.
                if (animBitmap != null && Settings.canDrawOverlays(this)) {
                    halo().absorb(animBitmap)
                }

                if (state == AirTransferState.ARMED) {
                    setMessage("Siap dikirim. Bawa kepalan ke perangkat tujuan, lalu buka tangan")
                }
                trySendPrepared()
            }
        }
    }

    // ---------- Indeks foto galeri (untuk mencari file asli dari foto yang tampil di layar) ----------

    private var photoObserver: ContentObserver? = null
    private val photoRefreshRunnable = Runnable { PhotoIndex.refresh(this) }

    private fun startPhotoIndex() {
        PhotoIndex.refresh(this)
        try {
            val obs = object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    // Foto baru / berubah: perbarui indeks setelah galeri tenang (hanya foto baru yang dihitung).
                    mainHandler.removeCallbacks(photoRefreshRunnable)
                    mainHandler.postDelayed(photoRefreshRunnable, 3_000L)
                }
            }
            contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, obs)
            photoObserver = obs
        } catch (e: Exception) {
            Log.w(TAG, "observer galeri gagal", e)
        }
    }

    private fun stopPhotoIndex() {
        mainHandler.removeCallbacks(photoRefreshRunnable)
        photoObserver?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (e: Exception) {
                Log.w(TAG, "lepas observer galeri", e)
            }
        }
        photoObserver = null
    }

    // ---------- Progres, statistik, dan riwayat keluar ----------

    private fun outFileLabel(): String {
        val files = outFiles ?: return ""
        return if (files.size == 1) files[0].name else "${files.size} berkas"
    }

    private fun offerLabel(): String {
        val offer = rxOffer ?: return ""
        return if (offer.size == 1) offer[0].name else "${offer.size} berkas"
    }

    private fun publishProgress(outgoing: Boolean, name: String, peer: String, done: Long, total: Long) {
        val now = SystemClock.elapsedRealtime()
        if (xferStartAt == 0L) xferStartAt = now
        val elapsed = (now - xferStartAt).coerceAtLeast(1L)
        AirTransferState.xferOut = outgoing
        AirTransferState.xferName = name
        AirTransferState.xferPeer = peer
        AirTransferState.xferDone = done
        AirTransferState.xferTotal = total
        AirTransferState.xferSpeed = done * 1000L / elapsed
        AirTransferState.xferActive = true
    }

    /** Nama perangkat yang sedang tersambung, untuk layar Devices. */
    private fun publishPeers() {
        val names = ArrayList<String>()
        if (isReceiver) {
            if (receiverConnected && lastPeerName.isNotEmpty()) names.add(lastPeerName)
        } else {
            for (peer in peers.values) if (peer.name.isNotEmpty()) names.add(peer.name)
        }
        AirTransferState.peerNames = names
    }

    /** Pengirim: catat yang terkirim ke riwayat dan tambahkan ke statistik. */
    private fun recordOutgoing() {
        val peerName = selectedPeer?.let { peers[it]?.name } ?: ""
        val files = outFiles
        if (files != null) {
            for (f in files) {
                recordHistory(
                    if (f.mime.startsWith("image/")) "image" else "file",
                    f.name, f.uri.toString(), f.mime, f.size, null, "out", "ok", peerName, ""
                )
            }
            val bytes = fileTotalBytes
            if (bytes > 0L) {
                val elapsed = if (xferStartAt > 0L) SystemClock.elapsedRealtime() - xferStartAt else 0L
                AppPrefs.addStats(this, bytes, if (elapsed > 0L) bytes * 1000L / elapsed else 0L)
            }
        } else if (prepared?.kind == Transfer.KIND_LINK) {
            val url = AirTransferState.pendingLink
            if (url != null) {
                recordHistory("link", LinkPolicy.hostOf(url) ?: "link", null, "text/uri-list", 0L, url, "out", "ok", peerName, "")
            }
        } else {
            val shot = shotFile
            recordHistory(
                "image", shot?.name ?: "Screenshot", null, "image/jpeg", shot?.length() ?: 0L, null,
                "out", "ok", peerName, ""
            )
        }
    }

    /** Berkas yang sudah mulai mengalir tapi sesi berakhir sebelum selesai: catat sebagai gagal/dibatalkan. */
    private fun recordFailureIfAny(reason: String) {
        if (failureRecorded || sendDone) return
        val status = if (cancelling) "cancelled" else "failed"
        val out = outFiles
        if (!isReceiver && out != null && fileAccepted) {
            failureRecorded = true
            val peerName = selectedPeer?.let { peers[it]?.name } ?: ""
            for (f in out) {
                recordHistory(
                    if (f.mime.startsWith("image/")) "image" else "file",
                    f.name, null, f.mime, f.size, null, "out", status, peerName, reason
                )
            }
        } else if (isReceiver && rxAccepted) {
            val offer = rxOffer ?: return
            failureRecorded = true
            for (o in offer) {
                if (!rxFilePayloads.containsKey(o.payloadId)) continue // sudah tersimpan
                recordHistory(
                    if (o.mime.startsWith("image/")) "image" else "file",
                    o.name, null, o.mime, o.size, null, "in", status, lastPeerName, reason
                )
            }
        }
    }

    private fun recordHistory(
        kind: String,
        name: String,
        uri: String?,
        mime: String,
        size: Long,
        url: String?,
        dir: String = "in",
        status: String = "ok",
        device: String = lastPeerName,
        error: String = ""
    ) {
        try {
            val now = System.currentTimeMillis()
            HistoryStore.add(
                this,
                HistoryStore.Item(
                    "$now-${(0..9999).random()}", kind, name, device, size, now, uri, mime, url, dir, status, error
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "catat riwayat gagal", e)
        }
    }

    private fun beginGrabFiles(files: List<SharedFile>) {
        resetTransferState()
        sessionT0 = SystemClock.elapsedRealtime()

        outFiles = files
        prepared = null
        shotFile = null

        buzz()
        AirTransferState.log("Grab berkas: ${files.size} berkas")

        if (Settings.canDrawOverlays(this)) {
            halo().absorb(FileCards.make(files.take(1)))
        }

        startAdvertising()
        if (state == AirTransferState.ARMED) {
            setMessage("Berkas siap dikirim. Bawa kepalan ke perangkat tujuan, lalu buka tangan")
        }
    }

    private val expireFilesRunnable = Runnable {
        AirTransferState.log("Berkas kedaluwarsa")
        clearPendingFiles()
    }

    private fun handleSharedFiles(intent: Intent) {
        val uris = ArrayList<Uri>()
        val clip = intent.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        }
        if (uris.isEmpty()) {
            Toast.makeText(applicationContext, "AirTransfer: tidak ada berkas", Toast.LENGTH_SHORT).show()
            return
        }

        val files = SharedFiles.resolve(this, uris)
        if (files.isEmpty()) {
            Toast.makeText(applicationContext, "AirTransfer: berkas tidak bisa dibaca", Toast.LENGTH_SHORT).show()
            return
        }

        AirTransferState.pendingFiles = files
        AirTransferState.pendingFilesAt = System.currentTimeMillis()
        bubble?.setLinkPending(true)

        val label = if (files.size == 1) files[0].name else "${files.size} berkas"
        AirTransferState.log("Berkas dibagikan: $label")

        mainHandler.removeCallbacks(expireFilesRunnable)
        mainHandler.postDelayed(expireFilesRunnable, LINK_TTL_MS)

        if (state == AirTransferState.IDLE) {
            setMessage("Berkas siap dikirim ($label). Buka tangan lalu remas untuk mengirim")
        }
        Toast.makeText(applicationContext, "Berkas siap dikirim ($label)", Toast.LENGTH_SHORT).show()

        // Gestur butuh kamera: nyalakan otomatis kalau masih mati.
        if (!cameraWanted) startCamera()
    }

    private fun clearPendingFiles() {
        mainHandler.removeCallbacks(expireFilesRunnable)
        AirTransferState.pendingFiles = null
        AirTransferState.pendingFilesAt = 0L
        if (AirTransferState.pendingLink == null) bubble?.setLinkPending(false)
        if (state == AirTransferState.IDLE) {
            setMessage("Kamera aktif. Kirim: tangan terbuka lalu remas. Terima: remas lalu buka tangan.")
        }
    }

    private fun beginGrabLink(link: String) {
        resetTransferState()
        sessionT0 = SystemClock.elapsedRealtime()

        val host = LinkPolicy.hostOf(link) ?: "link"
        prepared = Transfer.prepare(Transfer.KIND_LINK, link.toByteArray(Charsets.UTF_8))
        shotFile = null

        buzz()
        AirTransferState.log("Grab link: $host")

        if (Settings.canDrawOverlays(this)) {
            halo().absorb(makeLinkBitmap(link))
        }

        startAdvertising()
        if (state == AirTransferState.ARMED) {
            setMessage("Link siap dikirim ($host). Bawa kepalan ke perangkat tujuan, lalu buka tangan")
        }
    }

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
            failRadio(it)
            return
        }

        armedAt = SystemClock.elapsedRealtime()
        isReceiver = false
        setState(AirTransferState.ARMED, "Siap dikirim. Buka tangan di depan perangkat tujuan")
        showDots()

        launchAdvertising()
        scheduleTimeout(ARMED_TIMEOUT_MS)
    }

    private fun launchAdvertising() {
        client.startAdvertising(
            localName,
            SERVICE_ID,
            connectionCallback,
            // STAR: pengirim = hub yang boleh menerima beberapa penerima sekaligus.
            AdvertisingOptions.Builder()
                .setStrategy(Strategy.P2P_POINT_TO_POINT)
                .setConnectionType(ConnectionType.DISRUPTIVE)
                .build()
        ).addOnSuccessListener {
            tl("Siaran aktif")
        }.addOnFailureListener { e ->
            Log.e(TAG, "startAdvertising gagal", e)
            endSession("Siaran Nearby gagal: ${e.message}")
        }
    }

    private fun remainingArmedMs(): Long =
        ARMED_TIMEOUT_MS - (SystemClock.elapsedRealtime() - armedAt)

    /** Penerima non-pemenang keluar: cukup dilepas dari daftar, siaran tetap berjalan. */
    private fun dropPeer(id: String, reason: String) {
        peers.remove(id)
        try {
            client.disconnectFromEndpoint(id)
        } catch (e: Exception) {
            Log.w(TAG, "disconnect", e)
        }
        AirTransferState.log("Penerima keluar ($reason), tersisa ${peers.size}")

        if (peers.isEmpty() && selectedPeer == null && state == AirTransferState.TRANSFERRING) {
            val remaining = remainingArmedMs()
            if (remaining <= 3_000L) {
                endSession(reason)
                return
            }
            setState(AirTransferState.ARMED, "Siap dikirim. Bawa kepalan ke perangkat tujuan, lalu buka tangan")
            showDots()
            scheduleTimeout(remaining)
        }
    }

    /** Penerima TERPILIH batal / putus: siaran dilanjutkan selama jendela siaran masih ada. */
    private fun resumeAdvertising(reason: String) {
        val remaining = remainingArmedMs()
        val canResume = !isReceiver && prepared != null && remaining > 3_000L
        AirTransferState.log("Penerima terpilih keluar ($reason)" + if (canResume) ", siaran dilanjutkan" else "")

        selectedPeer?.let { id ->
            try {
                client.disconnectFromEndpoint(id)
            } catch (e: Exception) {
                Log.w(TAG, "disconnect", e)
            }
        }

        if (!canResume) {
            endSession(reason)
            return
        }

        resuming = true
        bandwidthWait?.let { mainHandler.removeCallbacks(it) }
        bandwidthWait = null
        mainHandler.removeCallbacks(decideRunnable)
        peers.clear()
        selectedPeer = null
        decisionPosted = false
        sendDone = false

        setState(AirTransferState.ARMED, "Siap dikirim. Bawa kepalan ke perangkat tujuan, lalu buka tangan")
        showDots()
        launchAdvertising() // siaran dihentikan saat pemenang dipilih
        scheduleTimeout(remaining)
    }

    private fun sendBytes(id: String, bytes: ByteArray): Long {
        val payload = Payload.fromBytes(bytes)
        client.sendPayload(id, payload).addOnFailureListener { e ->
            Log.e(TAG, "sendPayload gagal", e)
            mainHandler.post {
                if (isReceiver) {
                    if (state == AirTransferState.TRANSFERRING && !resuming && !sendDone && !finalizing) {
                        endSession("Gagal mengirim: ${e.message}")
                    }
                } else if (id == selectedPeer) {
                    if (state == AirTransferState.TRANSFERRING && !resuming && !sendDone) {
                        endSession("Gagal mengirim: ${e.message}")
                    }
                } else if (peers.containsKey(id)) {
                    dropPeer(id, "kirim gagal")
                }
            }
        }
        return payload.id
    }

    /** Semua penerima yang sudah tersambung diberi potongan terenkripsi (sebatas PRESEND_MAX; pemenang selalu). */
    private fun trySendPrepared() {
        if (isReceiver) return
        for (peer in peers.values.toList()) {
            trySendPrepared(peer, force = peer.id == selectedPeer)
        }
    }

    /** Potongan terenkripsi langsung dikirim begitu koneksi ada, tanpa menunggu tangan dilepas. KUNCI belum. */
    private fun trySendPrepared(peer: Peer, force: Boolean = false) {
        if (isReceiver || !peer.connected || peer.sentMeta) return
        val p = prepared ?: return
        if (!force && peers.values.count { it.sentMeta } >= PRESEND_MAX) return

        peer.sentMeta = true
        peer.pending.add(sendBytes(peer.id, Transfer.metaMessage(p)))
        for (chunk in p.chunks) {
            peer.pending.add(sendBytes(peer.id, chunk))
        }
        peer.queued += 1 + p.chunks.size
        tl("Potongan masuk antrean kirim (${p.chunks.size}) ke ${peers.size} penerima")

        if (peer.id == selectedPeer) sendKey(peer)
    }

    private fun sendKey(peer: Peer) {
        if (peer.keySent || !peer.sentMeta) return
        val p = prepared ?: return

        peer.keySent = true
        peer.pending.add(sendBytes(peer.id, Transfer.keyMessage(p)))
        peer.queued += 1
        tl("Kunci dikirim ke penerima terpilih")
    }

    private fun onSenderMessage(id: String, data: ByteArray) {
        val peer = peers[id] ?: return
        when (data[0]) {
            Transfer.MSG_RELEASE -> {
                if (selectedPeer != null) return
                peer.releaseAt = SystemClock.elapsedRealtime()
                tl("Sinyal lepas diterima")
                if (!decisionPosted) {
                    decisionPosted = true
                    mainHandler.postDelayed(decideRunnable, TIE_WINDOW_MS)
                }
            }

            Transfer.MSG_CANCEL -> {
                if (id == selectedPeer) resumeAdvertising("penerima membatalkan")
                else dropPeer(id, "penerima membatalkan")
            }

            Transfer.MSG_ACCEPT -> {
                if (id == selectedPeer && outFiles != null) sendFilesWhenFast(peer)
            }

            Transfer.MSG_DECLINE -> {
                if (id == selectedPeer && outFiles != null) endSession("Penerima menolak berkas")
            }

            Transfer.MSG_DONE -> {
                if (id == selectedPeer && outFiles != null && !sendDone) completeSend()
            }
        }
    }

    /**
     * Pilih pemenang di antara penerima yang sudah 'lepas' dalam jendela TIE_WINDOW_MS.
     * Seri: yang tersambung lebih dulu (kepalannya tiba lebih awal) menang.
     * Kunci HANYA dikirim ke pemenang; penerima lain diputus dan hanya memegang data terenkripsi.
     */
    private fun decideWinner() {
        decisionPosted = false
        if (selectedPeer != null || isReceiver) return

        val winner = peers.values
            .filter { it.connected && it.releaseAt > 0L }
            .minByOrNull { it.joinedAt } ?: return

        selectedPeer = winner.id
        tl("Penerima terpilih dari ${peers.size} koneksi")

        try {
            client.stopAdvertising()
        } catch (e: Exception) {
            Log.w(TAG, "stopAdvertising", e)
        }
        for (other in peers.values.filter { it.id != winner.id }) {
            try {
                client.disconnectFromEndpoint(other.id)
            } catch (e: Exception) {
                Log.w(TAG, "disconnect", e)
            }
        }
        peers.keys.retainAll { it == winner.id }

        if (outFiles != null) {
            startFileOffer(winner)
            return
        }

        setMessage("Mengirim…")
        scheduleTimeout(30_000L)

        trySendPrepared(winner, force = true) // bila belum sempat diberi potongan
        sendKey(winner)
        updateSendProgress(winner)
    }

    // ---------- Pengirim: berkas ----------

    /** Penerima terpilih sudah ada: tawarkan daftar berkas. Data baru dikirim setelah penerima setuju. */
    private fun startFileOffer(peer: Peer) {
        val files = outFiles ?: return
        closeUnsentFilePayloads()
        filePayloads.clear()
        fileProgress.clear()
        fileTotalBytes = 0L
        fileAccepted = false

        val offer = ArrayList<Transfer.OfferFile>()
        try {
            for (f in files) {
                val pfd = SharedFiles.openPfd(this, f.uri)
                    ?: throw IllegalStateException("tidak bisa dibuka: ${f.name}")
                val size = if (pfd.statSize >= 0L) pfd.statSize else f.size
                val payload = Payload.fromFile(pfd)
                filePayloads[payload.id] = payload
                offer.add(Transfer.OfferFile(payload.id, size, f.name, f.mime))
                fileTotalBytes += size
            }
        } catch (e: Exception) {
            Log.e(TAG, "buka berkas gagal", e)
            endSession("Berkas tidak bisa dibuka: ${e.message}")
            return
        }

        sendBytes(peer.id, Transfer.offerMessage(offer))
        tl("Tawaran ${offer.size} berkas dikirim")
        setMessage("Menunggu penerima menerima berkas…")
        scheduleTimeout(FILE_CONFIRM_TIMEOUT_MS + 15_000L)
    }

    /** Berkas besar: beri waktu Nearby pindah ke Wi-Fi dulu; lewat batas tunggu, tetap dikirim. */
    private fun sendFilesWhenFast(peer: Peer) {
        if (fileAccepted || bandwidthWait != null) return
        if (fileTotalBytes < BANDWIDTH_WAIT_MIN_BYTES || peer.id in fastEndpoints) {
            sendFilePayloads(peer)
            return
        }
        val task = Runnable {
            bandwidthWait = null
            if (state == AirTransferState.TRANSFERRING && selectedPeer == peer.id && !sendDone) {
                sendFilePayloads(peer)
            }
        }
        bandwidthWait = task
        setMessage("Menyiapkan jalur cepat…")
        mainHandler.postDelayed(task, BANDWIDTH_WAIT_MS)
    }

    private fun sendFilePayloads(peer: Peer) {
        if (fileAccepted) return
        fileAccepted = true
        tl("Penerima setuju, berkas dikirim")
        xferStartAt = SystemClock.elapsedRealtime()
        setMessage("Mengirim berkas…")
        scheduleTimeout(FILE_STALL_TIMEOUT_MS)
        showProgress(0f)

        for (payload in filePayloads.values) {
            peer.pending.add(payload.id)
            client.sendPayload(peer.id, payload).addOnFailureListener { e ->
                Log.e(TAG, "kirim berkas gagal", e)
                mainHandler.post {
                    if (state == AirTransferState.TRANSFERRING && !sendDone) {
                        endSession("Gagal mengirim berkas: ${e.message}")
                    }
                }
            }
        }
    }

    /** Catat di log sesi tiap kelipatan 10% supaya terlihat kapan data mulai mengalir. */
    private fun logFileProgress(fraction: Float) {
        val pct = (fraction * 100f).toInt() / 10 * 10
        if (pct == lastLoggedPct) return
        lastLoggedPct = pct
        tl(if (pct == 0) "Data mulai mengalir" else "Kemajuan $pct%")
    }

    private fun fileFraction(): Float {
        if (fileTotalBytes <= 0L) return 0f
        return (fileProgress.values.sum().toFloat() / fileTotalBytes).coerceIn(0f, 1f)
    }

    private fun onSendFileProgress(id: String, update: PayloadTransferUpdate) {
        if (outFiles == null || id != selectedPeer || !filePayloads.containsKey(update.payloadId)) return
        fileProgress[update.payloadId] = update.bytesTransferred
        peers[id]?.let { updateSendProgress(it) }
        publishProgress(
            true, outFileLabel(), peers[id]?.name ?: "", fileProgress.values.sum(), fileTotalBytes
        )
        logFileProgress(fileFraction())
        touchProgress()
    }

    private fun closeUnsentFilePayloads() {
        for (payload in filePayloads.values) {
            try {
                payload.asFile()?.asParcelFileDescriptor()?.close()
            } catch (e: Exception) {
                Log.w(TAG, "tutup berkas", e)
            }
        }
    }

    /** Perpanjang batas waktu selama data masih bergerak (dibatasi 1x per detik). */
    private fun touchProgress() {
        val now = SystemClock.elapsedRealtime()
        if (now - progressTouchedAt < 1_000L) return
        progressTouchedAt = now
        scheduleTimeout(FILE_STALL_TIMEOUT_MS)
    }

    private fun completeSend() {
        sendDone = true
        tl("Terkirim")
        recordOutgoing()
        if (prepared?.kind == Transfer.KIND_LINK) clearPendingLink()
        if (outFiles != null) clearPendingFiles()
        setMessage("Terkirim")
        buzz()
        // Beri waktu sebentar agar penerima menyelesaikan penyimpanan.
        mainHandler.postDelayed({ endSession("Terkirim") }, 600L)
    }

    // ---------- PENERIMA: remas -> buka tangan ----------

    /**
     * releaseNow = false : kepalan baru tiba; mulai mencari dan menyambung lebih awal, lalu menunggu "lepas".
     * releaseNow = true  : tangan sudah terbuka; mulai mencari dan langsung minta data.
     */
    private fun beginSeek(releaseNow: Boolean) {
        radioProblem()?.let {
            failRadio(it)
            return
        }

        if (state == AirTransferState.ARMED) {
            try {
                client.stopAdvertising()
            } catch (e: Exception) {
                Log.w(TAG, "stopAdvertising", e)
            }
        }

        resetTransferState()
        sessionT0 = SystemClock.elapsedRealtime()
        isReceiver = true
        releaseRequested = releaseNow
        receiveRetries = 0

        if (releaseNow) buzz()
        showDots()
        setState(
            AirTransferState.RECEIVING,
            if (releaseNow) "Mencari pengirim di dekat sini…" else "Menyiapkan koneksi…"
        )
        AirTransferState.log(if (releaseNow) "Mencari pengirim (tangan terbuka)" else "Mencari pengirim (menunggu dilepas)")

        client.startDiscovery(
            SERVICE_ID,
            discoveryCallback,
            DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        ).addOnSuccessListener {
            tl("Pencarian aktif")
        }.addOnFailureListener { e ->
            Log.e(TAG, "startDiscovery gagal", e)
            endSession("Pencarian Nearby gagal: ${e.message}")
        }

        scheduleTimeout(RECEIVE_TIMEOUT_MS)

        if (!releaseNow) {
            mainHandler.removeCallbacks(holdWatcher)
            mainHandler.postDelayed(holdWatcher, HOLD_CHECK_MS)
        }
    }

    private fun requestRelease() {
        if (releaseRequested) return
        releaseRequested = true
        mainHandler.removeCallbacks(holdWatcher)

        tl("Lepas terdeteksi")
        buzz()
        updateReceiveIndicator()
        setMessage(if (receiverConnected) "Menerima…" else "Mencari pengirim di dekat sini…")
        scheduleTimeout(30_000L)

        if (receiverConnected) sendRelease()
    }

    private fun sendRelease() {
        if (releaseSent) return
        val id = endpointId ?: return
        releaseSent = true
        sendBytes(id, byteArrayOf(Transfer.MSG_RELEASE))
        tl("Sinyal lepas dikirim")
    }

    /** Selama kepalan dibawa tapi belum dilepas: tangan hilang terlalu lama -> batalkan dan hapus buffer. */
    private val holdWatcher = object : Runnable {
        override fun run() {
            if (!isReceiver || releaseRequested) return
            if (state != AirTransferState.RECEIVING && state != AirTransferState.TRANSFERRING) return

            val now = SystemClock.elapsedRealtime()
            if (lastHandAt > 0L && now - lastHandAt > HOLD_LOST_MS) {
                cancelReceive("Tangan hilang sebelum dilepas")
                return
            }
            mainHandler.postDelayed(this, HOLD_CHECK_MS)
        }
    }

    private fun cancelReceive(reason: String) {
        releaseRequested = true // hentikan pengawas
        mainHandler.removeCallbacks(holdWatcher)

        val id = endpointId
        if (id != null && receiverConnected) {
            sendBytes(id, byteArrayOf(Transfer.MSG_CANCEL))
        }
        AirTransferState.log("Batal: $reason (buffer dihapus)")

        rxMeta = null
        rxChunks.clear()
        rxKey = null

        mainHandler.postDelayed({ endSession(reason) }, 150L)
    }

    private fun retryDiscovery(reason: String): Boolean {
        if (!isReceiver || receiveRetries >= MAX_RECEIVE_RETRIES) return false
        receiveRetries++
        AirTransferState.log("Ulang pencarian ($receiveRetries/$MAX_RECEIVE_RETRIES): $reason")

        connecting = false
        receiverConnected = false
        endpointId = null
        try {
            client.stopAllEndpoints()
        } catch (e: Exception) {
            Log.w(TAG, "stopAllEndpoints", e)
        }

        setState(AirTransferState.RECEIVING, "Mencari pengirim di dekat sini…")
        showDots()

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
            client.requestConnection(
                localName, id, connectionCallback,
                ConnectionOptions.Builder().setConnectionType(ConnectionType.DISRUPTIVE).build()
            )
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
            if (!isReceiver) {
                // Pengirim (POINT_TO_POINT): hanya satu penerima.
                if (selectedPeer != null || sendDone || peers.size >= MAX_PEERS) {
                    client.rejectConnection(id)
                    return
                }
                peers[id] = Peer(id, SystemClock.elapsedRealtime()).also {
                    it.name = info.endpointName.removePrefix("AirTransfer-")
                }
                tl("Koneksi dimulai dengan ${info.endpointName} (${peers.size}/$MAX_PEERS)")
                resuming = false
                setState(
                    AirTransferState.TRANSFERRING,
                    "Terhubung (${peers.size}), menunggu penerima melepas…"
                )
                if (selectedPeer == null) showSpinner()
                scheduleTimeout(25_000L)
                client.acceptConnection(id, payloadCallback)
                return
            }

            endpointId = id
            lastPeerName = info.endpointName.removePrefix("AirTransfer-")
            tl("Koneksi dimulai dengan ${info.endpointName}")
            setState(
                AirTransferState.TRANSFERRING,
                if (releaseRequested) "Menghubungkan…" else "Terhubung, menunggu dilepas…"
            )
            updateReceiveIndicator()
            client.acceptConnection(id, payloadCallback)
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            tl("Hasil koneksi: ${result.status.statusCode}")

            if (!result.status.isSuccess) {
                if (isReceiver) {
                    if (retryDiscovery("koneksi gagal (${result.status.statusCode})")) return
                    endSession("Koneksi gagal atau ditolak")
                } else if (id == selectedPeer) {
                    resumeAdvertising("koneksi gagal")
                } else {
                    dropPeer(id, "koneksi gagal")
                }
                return
            }

            if (isReceiver) {
                receiverConnected = true
                if (releaseRequested) {
                    setMessage("Terhubung, menerima…")
                    scheduleTimeout(30_000L)
                    sendRelease()
                }
            } else {
                peers[id]?.let {
                    it.connected = true
                    trySendPrepared(it)
                }
            }
        }

        override fun onBandwidthChanged(id: String, info: BandwidthInfo) {
            if (info.quality != BandwidthInfo.Quality.HIGH) return
            fastEndpoints.add(id)
            val task = bandwidthWait ?: return
            if (id == selectedPeer) {
                mainHandler.removeCallbacks(task)
                task.run()
            }
        }

        override fun onDisconnected(id: String) {
            if (isReceiver) {
                if (state != AirTransferState.TRANSFERRING) return
                if (!finalizing) endSession("Koneksi terputus sebelum selesai")
                return
            }

            val peer = peers[id] ?: return
            if (sendDone) return
            if (id == selectedPeer) {
                // Kunci sudah dikirim: penerima selesai dan menutup koneksi lebih dulu.
                if (outFiles != null) {
                    if (fileAccepted && peer.pending.isEmpty()) completeSend()
                    else endSession("Koneksi terputus sebelum selesai")
                } else if (peer.keySent && peer.sentMeta) {
                    completeSend()
                } else {
                    resumeAdvertising("koneksi terputus")
                }
            } else {
                dropPeer(id, "koneksi terputus")
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            if (payload.type == Payload.Type.FILE) {
                // Hanya terima berkas yang ada di tawaran dan sudah disetujui; selain itu dibatalkan.
                if (isReceiver && rxAccepted && rxOffer?.any { it.payloadId == payload.id } == true) {
                    rxFilePayloads[payload.id] = payload
                } else {
                    client.cancelPayload(payload.id)
                }
                return
            }
            if (payload.type != Payload.Type.BYTES) return
            val data = payload.asBytes() ?: return
            if (data.isEmpty()) return

            if (isReceiver) onReceiverMessage(data) else onSenderMessage(id, data)
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) {
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    if (isReceiver) onReceiveFileProgress(update) else onSendFileProgress(id, update)
                }

                PayloadTransferUpdate.Status.SUCCESS -> {
                    if (isReceiver) {
                        onReceiveFileDone(update)
                        return
                    }
                    val peer = peers[id] ?: return
                    if (!peer.pending.remove(update.payloadId)) return

                    if (outFiles != null) {
                        fileProgress[update.payloadId] = update.totalBytes
                        updateSendProgress(peer)
                        if (id == selectedPeer && fileAccepted && peer.pending.isEmpty() && !sendDone) {
                            // Semua byte terkirim; selesai setelah penerima menyimpan (pesan DONE).
                            setMessage("Menunggu penerima menyimpan…")
                            scheduleTimeout(FILE_SAVE_TIMEOUT_MS)
                        }
                        return
                    }

                    peer.done++
                    updateSendProgress(peer)
                    if (id == selectedPeer && peer.keySent && peer.sentMeta &&
                        peer.pending.isEmpty() && !sendDone
                    ) {
                        completeSend()
                    }
                }

                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> {
                    // Penerima non-pemenang diputus sengaja, payload-nya ikut batal: bukan kegagalan sesi.
                    if (!isReceiver && id != selectedPeer) return
                    if (!resuming && !sendDone && !finalizing && state == AirTransferState.TRANSFERRING) {
                        endSession("Transfer gagal")
                    }
                }

                else -> Unit
            }
        }
    }

    private fun onReceiverMessage(data: ByteArray) {
        when (data[0]) {
            Transfer.MSG_META -> {
                val meta = Transfer.parseMeta(data)
                if (meta == null) {
                    AirTransferState.log("Meta ditolak")
                    return
                }
                rxMeta = meta
                tl("Meta diterima (${meta.total} potongan, ${meta.totalBytes / 1024} KB)")
                if (releaseRequested) updateReceiveIndicator()
            }

            Transfer.MSG_CHUNK -> {
                val chunk = Transfer.parseChunk(data) ?: return
                rxChunks[chunk.index] = chunk

                val meta = rxMeta
                if (meta != null) {
                    if (releaseRequested) {
                        AirTransferState.message = "Menerima ${rxChunks.size * 100 / meta.total}%"
                        updateReceiveIndicator()
                    }
                    if (rxChunks.size == meta.total) tl("Semua potongan diterima")
                }
            }

            Transfer.MSG_KEY -> {
                val parsed = Transfer.parseKey(data) ?: return
                rxKeyId = parsed.first
                rxKey = parsed.second
                tl("Kunci diterima")
            }

            Transfer.MSG_OFFER -> {
                onFileOffer(data)
                return
            }

            Transfer.MSG_CANCEL -> {
                // Pengirim membatalkan lewat tombol X.
                if (isReceiver && state != AirTransferState.IDLE) endSession("Pengirim membatalkan")
                return
            }

            else -> return
        }

        tryFinalize()
    }

    // ---------- Penerima: berkas ----------

    private fun freeSpaceBytes(): Long = try {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    } catch (e: Exception) {
        Long.MAX_VALUE
    }

    private fun onFileOffer(data: ByteArray) {
        if (rxOffer != null) return
        val offer = Transfer.parseOffer(data)
        if (offer == null) {
            AirTransferState.log("Tawaran berkas ditolak (tidak valid)")
            declineOffer("Tawaran berkas tidak valid")
            return
        }

        val total = offer.sumOf { it.size }
        rxOffer = offer
        rxOfferTotal = total
        tl("Tawaran ${offer.size} berkas (${SharedFiles.formatSize(total)})")

        // Android 10+: berkas ditulis Nearby dulu lalu disalin ke Download/AirTransfer, jadi butuh ruang 2x.
        val needed = total * (if (Build.VERSION.SDK_INT >= 29) 2L else 1L) + 20L * 1024 * 1024
        if (freeSpaceBytes() < needed) {
            Toast.makeText(
                applicationContext,
                "AirTransfer: ruang penyimpanan tidak cukup (${SharedFiles.formatSize(total)})",
                Toast.LENGTH_LONG
            ).show()
            declineOffer("Ruang penyimpanan tidak cukup")
            return
        }

        if (total <= FILE_CONFIRM_BYTES) {
            acceptOffer()
            return
        }

        // Berkas besar: tanya dulu.
        setMessage("Menunggu konfirmasi…")
        scheduleTimeout(FILE_CONFIRM_TIMEOUT_MS)
        AirTransferState.confirmCallback = { ok ->
            mainHandler.post {
                if (isReceiver && rxOffer === offer) {
                    if (ok) acceptOffer() else declineOffer("Penerimaan ditolak")
                }
            }
        }
        try {
            startActivity(
                Intent(this, ConfirmReceiveActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(ConfirmReceiveActivity.EXTRA_COUNT, offer.size)
                    .putExtra(ConfirmReceiveActivity.EXTRA_TOTAL, total)
            )
        } catch (e: Exception) {
            Log.e(TAG, "dialog konfirmasi gagal", e)
            declineOffer("Tidak bisa menampilkan konfirmasi")
        }
    }

    private fun acceptOffer() {
        if (rxAccepted) return
        val id = endpointId ?: return
        rxAccepted = true
        xferStartAt = SystemClock.elapsedRealtime()
        sendBytes(id, byteArrayOf(Transfer.MSG_ACCEPT))
        tl("Berkas disetujui")
        setMessage("Menerima berkas…")
        scheduleTimeout(FILE_STALL_TIMEOUT_MS)
        showProgress(0f)
    }

    private fun declineOffer(reason: String) {
        endpointId?.let { sendBytes(it, byteArrayOf(Transfer.MSG_DECLINE)) }
        finalizing = true // abaikan putusnya koneksi selama penutupan
        mainHandler.postDelayed({ endSession(reason) }, 400L)
    }

    private fun onReceiveFileProgress(update: PayloadTransferUpdate) {
        if (!rxAccepted || !rxFilePayloads.containsKey(update.payloadId)) return
        rxFileProgress[update.payloadId] = update.bytesTransferred
        publishProgress(false, offerLabel(), lastPeerName, rxFileProgress.values.sum(), rxOfferTotal)
        if (rxOfferTotal > 0L) {
            val f = (rxFileProgress.values.sum().toFloat() / rxOfferTotal).coerceIn(0f, 1f)
            showProgress(f)
            logFileProgress(f)
        }
        touchProgress()
    }

    private fun onReceiveFileDone(update: PayloadTransferUpdate) {
        val payload = rxFilePayloads[update.payloadId] ?: return
        val offer = rxOffer ?: return
        val info = offer.firstOrNull { it.payloadId == update.payloadId } ?: return

        rxFileProgress[update.payloadId] = update.totalBytes
        if (rxOfferTotal > 0L) {
            showProgress((rxFileProgress.values.sum().toFloat() / rxOfferTotal).coerceIn(0f, 1f))
        }

        rxFileDoneIds.add(update.payloadId)
        if (rxFileDoneIds.size == offer.size) {
            // Semua byte sudah masuk; tinggal menyalin ke Download. Jangan batalkan karena koneksi putus / waktu.
            finalizing = true
            scheduleTimeout(FILE_SAVE_TIMEOUT_MS)
            setMessage("Menyimpan berkas…")
        }

        ioExecutor.execute {
            val saved = saveReceivedFile(payload, info)
            mainHandler.post { onReceivedFileSaved(update.payloadId, saved) }
        }
    }

    private fun onReceivedFileSaved(payloadId: Long, saved: Pair<String, String?>?) {
        val offer = rxOffer ?: return
        if (!isReceiver) return
        if (saved == null) {
            endSession("Gagal menyimpan berkas")
            return
        }
        rxFilePayloads.remove(payloadId)
        rxFileSaved.add(saved.first)
        rxPreview.add(PreviewActivity.Item(saved.first, saved.second.orEmpty(),
            offer.firstOrNull { it.payloadId == payloadId }?.mime ?: "application/octet-stream", System.currentTimeMillis()))
        val offered = offer.firstOrNull { it.payloadId == payloadId }
        recordHistory(
            if (offered?.mime?.startsWith("image/") == true) "image" else "file",
            saved.first, saved.second,
            offered?.mime ?: "application/octet-stream", offered?.size ?: 0L, null
        )
        if (rxFileSaved.size < offer.size) return

        // Semua berkas tersimpan.
        if (rxOfferTotal > 0L) {
            val elapsed = if (xferStartAt > 0L) SystemClock.elapsedRealtime() - xferStartAt else 0L
            AppPrefs.addStats(this, rxOfferTotal, if (elapsed > 0L) rxOfferTotal * 1000L / elapsed else 0L)
        }
        endpointId?.let { sendBytes(it, byteArrayOf(Transfer.MSG_DONE)) }
        hideIndicator()
        buzz()

        val label = if (rxFileSaved.size == 1) rxFileSaved[0] else "${rxFileSaved.size} berkas"
        AirTransferState.log("Berkas diterima: $label")
        val items = rxPreview.toList()
        val reveal: () -> Unit = {
            PreviewActivity.open(this, items)
            Toast.makeText(
                applicationContext,
                "AirTransfer: $label tersimpan di Download/AirTransfer",
                Toast.LENGTH_LONG
            ).show()
        }
        if (Settings.canDrawOverlays(this)) {
            val cards = offer.map { SharedFile(Uri.EMPTY, it.name, it.size, it.mime) }
            halo().absorb(FileCards.make(cards.take(1)), reveal)
        } else {
            reveal()
        }

        // Beri waktu sebentar agar pengirim menerima pesan DONE sebelum koneksi ditutup.
        mainHandler.postDelayed({ endSession("Diterima: $label") }, 800L)
    }

    /** Menyalin berkas yang diterima Nearby ke Download/AirTransfer, lalu menghapus salinan Nearby. */
    private fun saveReceivedFile(payload: Payload, info: Transfer.OfferFile): Pair<String, String?>? {
        val file = payload.asFile() ?: return null
        // Coba pindahkan dulu (tanpa menulis ulang isi berkas); bila tidak bisa, salin seperti biasa.
        // Folder pilihan pengguna (SAF) selalu disalin.
        if (AppPrefs.getTree(this) == null) {
            moveReceivedFile(payload.id, file, info)?.let { return it }
        }
        return try {
            val input = ParcelFileDescriptor.AutoCloseInputStream(file.asParcelFileDescriptor())
            val savedName: String
            var savedUri: String? = null
            val custom = createInTree(info.name, info.mime)
            if (custom != null) {
                input.use { i ->
                    val out = contentResolver.openOutputStream(custom) ?: return null
                    out.use { o -> i.copyTo(o, 256 * 1024) }
                }
                savedName = queryDisplayName(custom) ?: info.name
                savedUri = custom.toString()
            } else if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, info.name)
                    put(MediaStore.Downloads.MIME_TYPE, info.mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/AirTransfer")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                input.use { i ->
                    val out = contentResolver.openOutputStream(uri) ?: return null
                    out.use { o -> i.copyTo(o, 256 * 1024) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                savedName = queryDisplayName(uri) ?: info.name
                savedUri = uri.toString()
            } else {
                val base = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                val dir = File(base, "AirTransfer").apply { mkdirs() }
                val target = uniqueFile(dir, info.name)
                input.use { i -> FileOutputStream(target).use { o -> i.copyTo(o, 256 * 1024) } }
                savedName = target.name
                savedUri = "file://" + target.absolutePath
            }
            deleteNearbyCopy(file)
            Pair(savedName, savedUri)
        } catch (e: Exception) {
            Log.e(TAG, "simpan berkas gagal", e)
            null
        }
    }

    /** Membuat dokumen baru di folder pilihan pengguna (bila ada dan izinnya masih berlaku); selain itu null. */
    private fun createInTree(name: String, mime: String): Uri? {
        val tree = AppPrefs.getTree(this) ?: return null
        return try {
            val treeUri = Uri.parse(tree)
            val granted = contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission }
            if (!granted) return null
            val parent = DocumentsContract.buildDocumentUriUsingTree(
                treeUri, DocumentsContract.getTreeDocumentId(treeUri)
            )
            DocumentsContract.createDocument(contentResolver, parent, mime, name)
        } catch (e: Exception) {
            Log.w(TAG, "folder pilihan tidak bisa dipakai, pakai folder bawaan", e)
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }

    private fun uniqueFile(dir: File, name: String): File {
        var target = File(dir, name)
        if (!target.exists()) return target
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 1
        while (target.exists()) {
            target = File(dir, "$base ($n)$ext")
            n++
        }
        return target
    }

    private fun moveReceivedFile(
        payloadId: Long,
        file: Payload.File,
        info: Transfer.OfferFile
    ): Pair<String, String?>? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val uri = file.asUri() ?: return null
                if (uri.authority != MediaStore.AUTHORITY) return null
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, info.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, info.mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/AirTransfer/")
                }
                movedPayloads.add(payloadId)
                if (contentResolver.update(uri, values, null, null) < 1) {
                    movedPayloads.remove(payloadId)
                    return null
                }
                Pair(queryDisplayName(uri) ?: info.name, uri.toString())
            } else {
                @Suppress("DEPRECATION")
                val source = file.asJavaFile() ?: return null
                val base = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                val dir = File(base, "AirTransfer").apply { mkdirs() }
                val target = uniqueFile(dir, info.name)
                movedPayloads.add(payloadId)
                if (!source.renameTo(target)) {
                    movedPayloads.remove(payloadId)
                    return null
                }
                Pair(target.name, "file://" + target.absolutePath)
            }
        } catch (e: Exception) {
            movedPayloads.remove(payloadId)
            Log.w(TAG, "pindah berkas gagal, disalin", e)
            null
        }
    }

    private fun deleteNearbyCopy(file: Payload.File) {
        try {
            val uri = file.asUri()
            if (uri != null) {
                contentResolver.delete(uri, null, null)
            } else {
                file.asJavaFile()?.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "hapus salinan Nearby", e)
        }
    }

    private fun tryFinalize() {
        if (finalizing) return
        val meta = rxMeta ?: return
        val key = rxKey ?: return
        if (rxKeyId != meta.id) return
        if (rxChunks.size != meta.total) return

        finalizing = true
        tl("Mendekripsi")
        val snapshot = HashMap(rxChunks)

        ioExecutor.execute {
            val data = Transfer.decryptAll(meta, key, snapshot)
            mainHandler.post { onDecrypted(meta.kind, data) }
        }
    }

    private fun onDecrypted(kind: Byte, data: ByteArray?) {
        if (!AirTransferState.running) return

        if (data == null) {
            endSession("Data rusak atau kunci tidak cocok")
            return
        }
        tl("Dekripsi selesai")

        if (kind == Transfer.KIND_LINK) {
            handleReceivedLinkUrl(String(data, Charsets.UTF_8))
            return
        }

        ioExecutor.execute {
            val saved = saveImageBytes(data)
            val receivedBytes = data.size.toLong()
            val bitmap = try {
                BitmapFactory.decodeByteArray(
                    data, 0, data.size,
                    BitmapFactory.Options().apply { inSampleSize = 2 }
                )
            } catch (e: Exception) {
                null
            }
            mainHandler.post {
                lastReceivedSize = receivedBytes
                finishReceive(saved, bitmap)
            }
        }
    }

    private fun handleReceivedLinkUrl(url: String) {
        val verdict = LinkPolicy.evaluate(url)
        if (verdict == LinkPolicy.Verdict.INVALID) {
            AirTransferState.log("Link ditolak (tidak valid)")
            mainHandler.postDelayed({ endSession("Link tidak valid ditolak") }, 800L)
            return
        }

        hideIndicator()
        val host = LinkPolicy.hostOf(url) ?: "link"
        recordHistory("link", host, null, "text/uri-list", 0L, url)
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
            halo().absorb(makeLinkBitmap(url), reveal)
        } else {
            reveal()
        }

        // Beri waktu sebentar agar pengirim menerima konfirmasi sebelum koneksi ditutup.
        mainHandler.postDelayed({
            endSession(if (autoOpen) "Membuka link: $host" else "Link diterima, menunggu konfirmasi")
        }, 800L)
    }

    private fun finishReceive(saved: Pair<String, String?>?, bitmap: Bitmap?) {
        hideIndicator()
        tl("Foto tampil")

        if (saved == null) {
            endSession("Gagal menyimpan file yang diterima")
            return
        }

        recordHistory("image", saved.first, saved.second, "image/jpeg", lastReceivedSize, null)
        AirTransferState.receivedName = saved.first
        AirTransferState.receivedUri = saved.second
        AirTransferState.receivedTime = System.currentTimeMillis()
        AirTransferState.receivedUnseen = true

        buzz()

        val items = listOf(PreviewActivity.Item(saved.first, saved.second.orEmpty(), "image/jpeg", System.currentTimeMillis()))
        if (bitmap != null && Settings.canDrawOverlays(this)) {
            halo().absorb(bitmap) { PreviewActivity.open(this, items) }
        } else {
            PreviewActivity.open(this, items)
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

    // ---------- Indikator di bawah kamera: "..." -> spinner -> progress ----------

    private fun statusIndicator(): StatusIndicator? {
        if (!Settings.canDrawOverlays(this)) return null
        return indicator ?: StatusIndicator(this).also { indicator = it }
    }

    private fun showDots() {
        statusIndicator()?.showDots()
    }

    private fun showSpinner() {
        statusIndicator()?.showSpinner()
    }

    private fun showProgress(fraction: Float) {
        statusIndicator()?.showProgress(fraction)
    }

    private fun hideIndicator() {
        palmDots = false
        indicator?.hide()
    }

    /** Penerima: spinner saat terhubung; progress setelah tangan dibuka, mulai dari persen yang sudah masuk. */
    private fun updateReceiveIndicator() {
        val meta = rxMeta
        if (releaseRequested && meta != null && meta.total > 0) {
            showProgress(rxChunks.size.toFloat() / meta.total)
        } else {
            showSpinner()
        }
    }

    /** Pengirim: progress dihitung dari jumlah payload yang sudah selesai terkirim ke penerima terpilih. */
    private fun updateSendProgress(peer: Peer) {
        if (peer.id != selectedPeer) return
        if (outFiles != null) {
            showProgress(fileFraction())
            return
        }
        showProgress(if (peer.queued == 0) 0f else peer.done.toFloat() / peer.queued)
    }

    // ---------- Telapak terlihat (pengirim): "..." langsung muncul ----------

    private val palmWatcher = object : Runnable {
        override fun run() {
            if (!palmDots) return
            if (state != AirTransferState.IDLE) {
                // Sesi sudah berjalan dan mengambil alih indikator.
                palmDots = false
                return
            }
            if (SystemClock.elapsedRealtime() - lastOpenAt > PALM_LOST_MS) {
                hideIndicator()
                return
            }
            mainHandler.postDelayed(this, 200L)
        }
    }

    private fun onPalmVisible() {
        if (!AirTransferState.running || palmDots || state != AirTransferState.IDLE) return
        if (SystemClock.elapsedRealtime() < cooldownUntil) return

        val linkReady = AirTransferState.pendingLink != null &&
            System.currentTimeMillis() - AirTransferState.pendingLinkAt <= LINK_TTL_MS
        val filesReady = AirTransferState.pendingFiles != null &&
            System.currentTimeMillis() - AirTransferState.pendingFilesAt <= LINK_TTL_MS
        // Rekam layar kini diminta saat gestur, jadi perangkat selalu bisa mengirim.

        if (!PhotoIndex.ready) PhotoIndex.refresh(this) // izin foto mungkin baru diberikan
        palmDots = true
        showDots()
        mainHandler.postDelayed(palmWatcher, 200L)
    }

    /** Menyimpan foto JPEG yang diterima ke galeri (Pictures/AirTransfer). Mengembalikan (nama, uri). */
    private fun saveImageBytes(data: ByteArray): Pair<String, String?>? {
        val name = "AirTransfer_${System.currentTimeMillis()}.jpg"
        return try {
            val custom = createInTree(name, "image/jpeg")
            if (custom != null) {
                contentResolver.openOutputStream(custom)?.use { it.write(data) } ?: return null
                return Pair(queryDisplayName(custom) ?: name, custom.toString())
            }
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AirTransfer")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                ) ?: return null

                contentResolver.openOutputStream(uri)?.use { it.write(data) }

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                Pair(name, uri.toString())
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
                val target = File(dir, name)
                FileOutputStream(target).use { it.write(data) }
                Pair(name, "file://" + target.absolutePath)
            }
        } catch (e: Exception) {
            Log.e(TAG, "saveImageBytes gagal", e)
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

    private fun setupProjection(resultCode: Int, data: Intent, keepAttached: Boolean = false) {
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
                    // Sistem menghentikan proyeksi (mis. layar terkunci): minta lagi lewat bubble.
                    stopCamera()
                    setMessage("Izin layar berakhir. Ketuk bubble untuk mengizinkan lagi")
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
        if (pauseCaptureWhenIdle && !keepAttached) {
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
        if (!awaitFrame(1500L)) {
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

            val file = File(dir, "airtransfer_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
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
