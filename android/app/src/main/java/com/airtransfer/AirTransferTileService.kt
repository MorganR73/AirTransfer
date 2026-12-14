package com.airtransfer

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

/**
 * Ubin di panel Pengaturan Cepat (seperti Wi-Fi / Bluetooth) untuk mengaktifkan dan menonaktifkan AirTransfer
 * tanpa membuka aplikasi. Bila izin belum lengkap (pemakaian pertama), ketukan membuka aplikasi untuk memberi izin.
 */
class AirTransferTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        render(AirTransferState.running)
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { toggle() }
        } else {
            toggle()
        }
    }

    private fun toggle() {
        if (AirTransferState.running) {
            stopService(Intent(this, AirTransferService::class.java))
            AirTransferState.reset()
            render(false)
            return
        }

        if (!permissionsReady()) {
            openApp()
            return
        }

        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, AirTransferService::class.java).setAction(AirTransferService.ACTION_START)
            )
            render(true) // service baru menandai dirinya aktif sesaat lagi; ubin dibenahi saat panel dibuka lagi
        } catch (e: Exception) {
            openApp()
        }
    }

    private fun granted(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Sama dengan izin wajib di aplikasi: kamera, perangkat sekitar, bluetooth, lokasi, dan tampil di atas aplikasi lain. */
    private fun permissionsReady(): Boolean {
        if (!granted(Manifest.permission.CAMERA)) return false
        if (!Settings.canDrawOverlays(this)) return false
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.NEARBY_WIFI_DEVICES)) return false
        if (Build.VERSION.SDK_INT >= 31) {
            if (!granted(Manifest.permission.BLUETOOTH_SCAN)) return false
            if (!granted(Manifest.permission.BLUETOOTH_CONNECT)) return false
            if (!granted(Manifest.permission.BLUETOOTH_ADVERTISE)) return false
        }
        return granted(Manifest.permission.ACCESS_COARSE_LOCATION) ||
            granted(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(active: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "AirTransfer"
        if (Build.VERSION.SDK_INT >= 29) {
            val id = AppPrefs.get(this, AppPrefs.KEY_LANGUAGE, "id") == "id"
            tile.subtitle = if (active) (if (id) "Aktif" else "On") else (if (id) "Nonaktif" else "Off")
        }
        tile.updateTile()
    }
}
