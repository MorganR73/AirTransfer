package com.airtransfer

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * Pintu masuk tunggal untuk menyalakan layanan dari ubin Pengaturan Cepat dan dari aplikasi.
 *
 *  1. Izin belum lengkap -> buka aplikasi agar izin diminta di sana.
 *  2. Bluetooth / Wi-Fi / Lokasi masih mati -> minta pengguna menyalakannya lewat dialog atau panel sistem.
 *  3. Semua siap -> mulai layanan SELAGI activity ini tampil di depan.
 *
 * Langkah 3 sengaja dilakukan dari activity yang terlihat: foreground service bertipe kamera dan lokasi tidak
 * boleh dimulai dari latar belakang (Android 11+). Itu penyebab ubin tampak "On" lalu kembali "Off".
 */
class ServiceStartActivity : Activity() {

    private companion object {
        const val RC_BLUETOOTH = 7441
        const val RC_WIFI = 7442
        const val RC_LOCATION = 7443
        const val RADIO_WAIT_MS = 5_000L
        const val SERVICE_WAIT_MS = 4_000L
        const val POLL_MS = 250L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val asked = HashSet<StartGate.Radio>()
    private var closed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { // dibuat ulang sistem: dialog lama sudah hilang
            finishQuietly()
            return
        }
        proceed()
    }

    private fun proceed() {
        if (closed) return
        if (AirTransferState.running) {
            finishQuietly()
            return
        }
        if (!StartGate.permissionsReady(this)) {
            openApp()
            finishQuietly()
            return
        }

        val missing = StartGate.missingRadios(this)
        if (missing.isEmpty()) {
            launchService()
            return
        }

        val next = missing.firstOrNull { it !in asked }
        if (next == null) {
            fail(missing) // sudah diminta, tetap mati
            return
        }
        asked.add(next)
        ask(next)
    }

    private fun ask(radio: StartGate.Radio) {
        try {
            when (radio) {
                StartGate.Radio.BLUETOOTH -> {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), RC_BLUETOOTH)
                }

                StartGate.Radio.WIFI -> {
                    if (Build.VERSION.SDK_INT >= 29) {
                        toast(
                            StartGate.tr(
                                this,
                                "Nyalakan Wi-Fi agar AirTransfer bisa mengirim dan menerima",
                                "Turn on Wi-Fi so AirTransfer can send and receive"
                            )
                        )
                        val action = if (Build.VERSION.SDK_INT >= 30) {
                            Settings.Panel.ACTION_WIFI
                        } else {
                            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                        }
                        @Suppress("DEPRECATION")
                        startActivityForResult(Intent(action), RC_WIFI)
                    } else {
                        // Android 9 ke bawah: aplikasi masih boleh menyalakan Wi-Fi langsung.
                        val wifi = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
                        @Suppress("DEPRECATION")
                        wifi.isWifiEnabled = true
                        waitFor(radio)
                    }
                }

                StartGate.Radio.LOCATION -> {
                    toast(
                        StartGate.tr(
                            this,
                            "Nyalakan Lokasi agar perangkat di sekitar bisa ditemukan",
                            "Turn on Location so nearby devices can be found"
                        )
                    )
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), RC_LOCATION)
                }
            }
        } catch (e: Exception) {
            fail(listOf(radio))
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            RC_BLUETOOTH -> {
                if (resultCode == RESULT_OK) waitFor(StartGate.Radio.BLUETOOTH) else fail(listOf(StartGate.Radio.BLUETOOTH))
            }
            RC_WIFI -> waitFor(StartGate.Radio.WIFI)
            RC_LOCATION -> waitFor(StartGate.Radio.LOCATION)
        }
    }

    /** Radio butuh sesaat untuk benar-benar menyala setelah dialog ditutup. */
    private fun waitFor(radio: StartGate.Radio) {
        val end = SystemClock.elapsedRealtime() + RADIO_WAIT_MS
        val check = object : Runnable {
            override fun run() {
                if (closed) return
                val ready = radio !in StartGate.missingRadios(this@ServiceStartActivity)
                if (ready || SystemClock.elapsedRealtime() >= end) {
                    proceed() // bila masih mati, proceed() akan menandainya gagal
                } else {
                    handler.postDelayed(this, POLL_MS)
                }
            }
        }
        handler.post(check)
    }

    private fun launchService() {
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, AirTransferService::class.java).setAction(AirTransferService.ACTION_START)
            )
        } catch (e: Exception) {
            toast(StartGate.tr(this, "Gagal menyalakan AirTransfer: ${e.message}", "Could not start AirTransfer: ${e.message}"))
            finishQuietly()
            return
        }

        // Tetap tampil sampai service benar-benar berjalan, baru ditutup.
        val end = SystemClock.elapsedRealtime() + SERVICE_WAIT_MS
        val check = object : Runnable {
            override fun run() {
                if (closed) return
                if (AirTransferState.running || SystemClock.elapsedRealtime() >= end) {
                    finishQuietly()
                } else {
                    handler.postDelayed(this, 100L)
                }
            }
        }
        handler.post(check)
    }

    private fun fail(radios: List<StartGate.Radio>) {
        val names = radios.joinToString(", ") { StartGate.label(this, it) }
        toast(
            StartGate.tr(
                this,
                "AirTransfer belum aktif. Nyalakan dulu: $names",
                "AirTransfer is not active. Turn on first: $names"
            )
        )
        finishQuietly()
    }

    private fun openApp() {
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // abaikan
        }
    }

    private fun toast(text: String) {
        try {
            Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            // abaikan
        }
    }

    private fun finishQuietly() {
        if (closed) return
        closed = true
        handler.removeCallbacksAndMessages(null)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
