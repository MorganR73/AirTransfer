package com.airtransfer

import android.content.Intent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView

/**
 * Status bersama antara Service (pemilik kamera, gestur, Nearby, tangkap layar),
 * modul React Native (polling status dari JS), dan view preview kamera.
 */
object AirTransferState {
    const val OFF = "OFF"
    const val IDLE = "IDLE"
    const val GRABBING = "GRABBING"
    const val ARMED = "ARMED"
    const val RECEIVING = "RECEIVING"
    const val TRANSFERRING = "TRANSFERRING"
    const val ERROR = "ERROR"

    @Volatile var running = false
    @Volatile var state = OFF
    @Volatile var message = ""
    @Volatile var gesture = "NONE"
    @Volatile var openness = -1f
    @Volatile var fps = 0
    @Volatile var inferMs = 0
    @Volatile var frameSize = ""
    @Volatile var powerMode = "OFF"
    @Volatile var projectionActive = false
    @Volatile var cameraOn = false

    // Transfer berkas yang sedang berjalan (untuk kartu Sedang Berlangsung di aplikasi)
    @Volatile var xferActive = false
    @Volatile var xferOut = false
    @Volatile var xferName = ""
    @Volatile var xferPeer = ""
    @Volatile var xferDone = 0L
    @Volatile var xferTotal = 0L
    @Volatile var xferSpeed = 0L   // byte/detik

    // Nama perangkat yang sedang tersambung di sesi ini
    @Volatile var peerNames: List<String> = emptyList()

    fun clearTransfer() {
        xferActive = false
        xferOut = false
        xferName = ""
        xferPeer = ""
        xferDone = 0L
        xferTotal = 0L
        xferSpeed = 0L
    }

    @Volatile var shotPath: String? = null
    @Volatile var shotTime = 0L
    @Volatile var receivedName: String? = null
    @Volatile var receivedUri: String? = null
    @Volatile var receivedTime = 0L
    @Volatile var receivedUnseen = false

    // Link: pendingLink = siap dikirim (pengirim); receivedLink = diterima (penerima)
    @Volatile var pendingLink: String? = null
    @Volatile var pendingLinkAt = 0L

    // Berkas: pendingFiles = siap dikirim (pengirim). confirmCallback = jawaban dialog "Terima file ini?" (penerima)
    @Volatile var pendingFiles: List<SharedFile>? = null
    @Volatile var pendingFilesAt = 0L
    @Volatile var confirmCallback: ((Boolean) -> Unit)? = null
    @Volatile var receivedLink: String? = null
    @Volatile var receivedLinkTime = 0L
    @Volatile var linkUnseen = false

    // ---- Log peristiwa singkat (untuk diagnosis di layar aplikasi) ----
    private val logBuffer = ArrayDeque<String>()

    fun log(line: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        synchronized(logBuffer) {
            logBuffer.addLast("$stamp $line")
            while (logBuffer.size > 24) logBuffer.removeFirst()
        }
    }

    fun logText(): String = synchronized(logBuffer) { logBuffer.joinToString("\n") }

    // ---- Preview (hanya diakses dari main thread) ----
    private var preview: Preview? = null
    private var previewView: PreviewView? = null

    fun publishPreview(p: Preview?) {
        preview = p
        applySurface()
    }

    fun attachView(v: PreviewView) {
        previewView = v
        applySurface()
    }

    fun detachView(v: PreviewView) {
        if (previewView === v) {
            previewView = null
            applySurface()
        }
    }

    private fun applySurface() {
        val p = preview ?: return
        p.surfaceProvider = previewView?.surfaceProvider
    }

    fun reset() {
        running = false
        state = OFF
        message = ""
        gesture = "NONE"
        openness = -1f
        fps = 0
        inferMs = 0
        frameSize = ""
        powerMode = "OFF"
        projectionActive = false
        cameraOn = false
        clearTransfer()
        peerNames = emptyList()
        pendingLink = null
        pendingLinkAt = 0L
        pendingFiles = null
        pendingFilesAt = 0L
        confirmCallback = null
    }
}

/** Jembatan hasil dialog izin rekam layar (MainActivity -> modul RN). */
object ProjectionBridge {
    const val REQUEST_CODE = 7421

    var callback: ((Int, Intent?) -> Unit)? = null

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_CODE) return
        val cb = callback
        callback = null
        cb?.invoke(resultCode, data)
    }
}
