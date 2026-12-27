package com.airtransfer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Pengaturan aplikasi (bahasa, tema, folder penyimpanan). Disimpan di SharedPreferences. */
object AppPrefs {
    private const val FILE = "airtransfer_prefs"
    const val KEY_LANGUAGE = "language"   // "id" | "en"
    const val KEY_THEME = "theme"         // "system" | "light" | "dark"
    const val KEY_WIFI_LOCK = "wifi_lock"   // "on" | "off"
    private const val KEY_TREE = "storage_tree"
    private const val KEY_TOTAL = "stat_total_bytes"
    private const val KEY_BEST = "stat_best_speed"

    const val DEFAULT_FOLDER_LABEL = "Download/AirTransfer"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(ctx: Context, key: String, def: String): String = prefs(ctx).getString(key, def) ?: def

    fun set(ctx: Context, key: String, value: String) {
        prefs(ctx).edit().putString(key, value).apply()
    }

    /** Menambah total byte yang berhasil ditransfer dan mencatat kecepatan terbaik (byte/detik). */
    @Synchronized
    fun addStats(ctx: Context, bytes: Long, speed: Long) {
        val p = prefs(ctx)
        p.edit()
            .putLong(KEY_TOTAL, p.getLong(KEY_TOTAL, 0L) + bytes.coerceAtLeast(0L))
            .putLong(KEY_BEST, maxOf(p.getLong(KEY_BEST, 0L), speed))
            .apply()
    }

    fun totalBytes(ctx: Context): Long = prefs(ctx).getLong(KEY_TOTAL, 0L)

    fun bestSpeed(ctx: Context): Long = prefs(ctx).getLong(KEY_BEST, 0L)

    fun getTree(ctx: Context): String? = prefs(ctx).getString(KEY_TREE, null)

    fun setTree(ctx: Context, uri: String?) {
        prefs(ctx).edit().apply {
            if (uri == null) remove(KEY_TREE) else putString(KEY_TREE, uri)
        }.apply()
    }

    /** "primary:Download/AirTransfer" -> "Download/AirTransfer"; akar penyimpanan -> "Penyimpanan internal". */
    fun folderLabel(ctx: Context): String {
        val tree = getTree(ctx) ?: return DEFAULT_FOLDER_LABEL
        return try {
            val id = DocumentsContract.getTreeDocumentId(Uri.parse(tree))
            val path = id.substringAfter(':', "")
            if (path.isEmpty()) "Penyimpanan internal" else path
        } catch (e: Exception) {
            DEFAULT_FOLDER_LABEL
        }
    }
}
