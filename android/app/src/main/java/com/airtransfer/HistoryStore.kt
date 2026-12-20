package com.airtransfer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Riwayat transfer di perangkat ini (diterima dan dikirim, termasuk yang gagal/dibatalkan). Disimpan sebagai JSON di filesDir (terbaru di depan). */
object HistoryStore {
    private const val FILE = "history.json"
    private const val MAX_ITEMS = 200

    /** Naik setiap ada perubahan, supaya JS tahu kapan harus memuat ulang. */
    @Volatile
    var rev = 0
        private set

    class Item(
        val id: String,
        val kind: String,     // "image" | "file" | "link"
        val name: String,
        val device: String,   // nama perangkat pengirim; kosong bila tidak diketahui
        val size: Long,
        val time: Long,
        val uri: String?,
        val mime: String,
        val url: String?,
        val dir: String = "in",      // "in" = diterima, "out" = dikirim
        val status: String = "ok",   // "ok" | "failed" | "cancelled"
        val error: String = ""
    )

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    private fun toJson(i: Item) = JSONObject().apply {
        put("id", i.id)
        put("kind", i.kind)
        put("name", i.name)
        put("device", i.device)
        put("size", i.size)
        put("time", i.time)
        put("uri", i.uri ?: JSONObject.NULL)
        put("mime", i.mime)
        put("url", i.url ?: JSONObject.NULL)
        put("dir", i.dir)
        put("status", i.status)
        put("error", i.error)
    }

    private fun fromJson(o: JSONObject) = Item(
        o.getString("id"),
        o.optString("kind", "file"),
        o.optString("name", ""),
        o.optString("device", ""),
        o.optLong("size", 0L),
        o.optLong("time", 0L),
        if (o.isNull("uri")) null else o.optString("uri"),
        o.optString("mime", "application/octet-stream"),
        if (o.isNull("url")) null else o.optString("url"),
        o.optString("dir", "in"),
        o.optString("status", "ok"),
        o.optString("error", "")
    )

    @Synchronized
    private fun readArray(ctx: Context): JSONArray {
        val f = file(ctx)
        if (!f.exists()) return JSONArray()
        return try {
            JSONArray(f.readText())
        } catch (e: Exception) {
            JSONArray()
        }
    }

    @Synchronized
    private fun writeArray(ctx: Context, arr: JSONArray) {
        try {
            file(ctx).writeText(arr.toString())
            rev++
        } catch (e: Exception) {
            // abaikan: riwayat bukan data kritis
        }
    }

    @Synchronized
    fun add(ctx: Context, item: Item) {
        val old = readArray(ctx)
        val out = JSONArray()
        out.put(toJson(item))
        for (i in 0 until minOf(old.length(), MAX_ITEMS - 1)) out.put(old.get(i))
        writeArray(ctx, out)
    }

    @Synchronized
    fun json(ctx: Context): String = readArray(ctx).toString()

    @Synchronized
    fun find(ctx: Context, id: String): Item? {
        val arr = readArray(ctx)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") == id) return fromJson(o)
        }
        return null
    }

    @Synchronized
    fun remove(ctx: Context, id: String) {
        val arr = readArray(ctx)
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != id) out.put(o)
        }
        writeArray(ctx, out)
    }

    @Synchronized
    fun clear(ctx: Context) {
        writeArray(ctx, JSONArray())
    }
}
