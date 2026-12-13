package com.airtransfer

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.Locale

object DeviceNames {
    /**
     * Nama yang ditampilkan di perangkat lain (Riwayat), mis. "Samsung Galaxy A13".
     * Memakai nama perangkat yang diatur pengguna; bila tidak ada, merek + model.
     */
    fun friendly(ctx: Context): String {
        val set = try {
            Settings.Global.getString(ctx.contentResolver, "device_name")
        } catch (e: Exception) {
            null
        }?.trim()

        val brand = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

        if (!set.isNullOrEmpty()) {
            // "Galaxy A13" -> "Samsung Galaxy A13"; "Samsung Galaxy A13" tetap.
            val startsWithBrand = brand.isNotEmpty() && set.startsWith(brand, ignoreCase = true)
            val looksLikeModelName = set.startsWith("Galaxy", ignoreCase = true) ||
                set.startsWith("Pixel", ignoreCase = true) ||
                set.startsWith("Redmi", ignoreCase = true) ||
                set.startsWith("Note", ignoreCase = true)
            val full = if (!startsWithBrand && looksLikeModelName && brand.isNotEmpty()) "$brand $set" else set
            return full.take(40)
        }
        val model = Build.MODEL.orEmpty()
        return (if (model.startsWith(brand, ignoreCase = true)) model else "$brand $model").trim().take(40)
    }
}
