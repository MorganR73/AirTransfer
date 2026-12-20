package com.airtransfer

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.location.LocationManagerCompat

/**
 * Syarat sebelum layanan boleh aktif: izin lengkap dan radio (Bluetooth, Wi-Fi, Lokasi) menyala.
 * Dipakai bersama oleh ubin Pengaturan Cepat, tombol di aplikasi, dan ServiceStartActivity.
 */
object StartGate {

    enum class Radio { BLUETOOTH, WIFI, LOCATION }

    /** Radio yang masih mati. Daftar kosong = siap. Sama dengan pengecekan radioProblem() di service. */
    fun missingRadios(ctx: Context): List<Radio> {
        val off = ArrayList<Radio>()
        try {
            val bt = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            if (bt == null || !bt.isEnabled) off.add(Radio.BLUETOOTH)
        } catch (e: Exception) {
            // abaikan: sama seperti pengecekan di service
        }
        try {
            val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifi == null || !wifi.isWifiEnabled) off.add(Radio.WIFI)
        } catch (e: Exception) {
            // abaikan
        }
        try {
            val loc = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (loc == null || !LocationManagerCompat.isLocationEnabled(loc)) off.add(Radio.LOCATION)
        } catch (e: Exception) {
            // abaikan
        }
        return off
    }

    private fun granted(ctx: Context, permission: String) =
        ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Sama dengan izin wajib di aplikasi: kamera, perangkat sekitar, bluetooth, lokasi, dan tampil di atas aplikasi lain. */
    fun permissionsReady(ctx: Context): Boolean {
        if (!granted(ctx, Manifest.permission.CAMERA)) return false
        if (!Settings.canDrawOverlays(ctx)) return false
        if (Build.VERSION.SDK_INT >= 33 && !granted(ctx, Manifest.permission.NEARBY_WIFI_DEVICES)) return false
        if (Build.VERSION.SDK_INT >= 31) {
            if (!granted(ctx, Manifest.permission.BLUETOOTH_SCAN)) return false
            if (!granted(ctx, Manifest.permission.BLUETOOTH_CONNECT)) return false
            if (!granted(ctx, Manifest.permission.BLUETOOTH_ADVERTISE)) return false
        }
        return granted(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ||
            granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun isIndonesian(ctx: Context): Boolean =
        AppPrefs.get(ctx, AppPrefs.KEY_LANGUAGE, "id") == "id"

    fun tr(ctx: Context, id: String, en: String): String = if (isIndonesian(ctx)) id else en

    fun label(ctx: Context, radio: Radio): String = when (radio) {
        Radio.BLUETOOTH -> "Bluetooth"
        Radio.WIFI -> "Wi-Fi"
        Radio.LOCATION -> tr(ctx, "Lokasi", "Location")
    }
}
