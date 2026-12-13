package com.airtransfer

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max

/**
 * Indeks "sidik jari" 200 foto terbaru di galeri, untuk menemukan FILE ASLI dari foto yang sedang tampil di layar.
 *
 * Alur:
 *  - refresh(): di latar belakang, baca 200 foto terbaru (MediaStore), hitung sidik jari tiap foto SEKALI
 *    (diperkecil -> abu-abu -> dHash 256 bit), simpan ke filesDir. Foto yang id + waktu ubah + ukurannya tidak
 *    berubah dipakai ulang dari simpanan, jadi pemindaian berikutnya hanya menghitung foto baru.
 *  - match(): sidik jari tangkapan layar (bilah sistem dan pinggiran seragam dipangkas) dibandingkan ke indeks.
 *    Dianggap cocok hanya bila jaraknya kecil DAN jelas lebih dekat daripada kandidat kedua; kalau ragu -> null,
 *    dan pemanggil tetap mengirim tangkapan layar (lebih aman daripada salah kirim foto).
 */
object PhotoIndex {

    private const val TAG = "PhotoIndex"
    private const val MAX_PHOTOS = 200
    private const val GRID_W = 17
    private const val GRID_H = 16 // 16 baris x 16 perbandingan = 256 bit
    private const val TARGET_LONG_SIDE = 320
    private const val CACHE_VERSION = 1
    private const val CACHE_FILE = "photo_index_v1.bin"

    // ---- Ambang pencocokan (dari 256 bit). Lihat log "Foto asli cocok / Tidak ada foto yang cocok" untuk menyetel. ----
    const val MATCH_MAX_DIST = 32     // makin kecil makin ketat
    const val MATCH_MIN_MARGIN = 12   // kandidat terbaik harus lebih dekat sekian bit dari kandidat kedua
    private const val ASPECT_TOLERANCE = 0.10f

    class Entry(
        val id: Long,
        val dateModified: Long,
        val size: Long,
        val width: Int,
        val height: Int,
        val name: String,
        val mime: String,
        val hash: LongArray
    )

    class MatchResult(
        val entry: Entry?,
        val best: Int,
        val second: Int,
        val indexSize: Int,
        val ms: Long
    ) {
        val uri: Uri?
            get() = entry?.let { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.id) }
    }

    private class Row(val id: Long, val dateModified: Long, val size: Long, val name: String, val mime: String)

    private class Variant(val hash: LongArray, val aspect: Float)

    @Volatile
    private var entries: List<Entry> = emptyList()

    @Volatile
    var ready = false
        private set

    private val building = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "photo-index").apply { priority = Thread.MIN_PRIORITY }
    }

    // ------------------------------------------------------------------
    // Pembuatan indeks
    // ------------------------------------------------------------------

    private fun canRead(context: Context): Boolean {
        val perms = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return perms.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    /** Aman dipanggil berulang: bila pemindaian sedang jalan, panggilan baru diabaikan. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (!canRead(app)) return
        if (!building.compareAndSet(false, true)) return

        worker.execute {
            try {
                rebuild(app)
            } catch (e: Exception) {
                Log.e(TAG, "indeks gagal", e)
                AirTransferState.log("Indeks foto gagal: ${e.message}")
            } finally {
                building.set(false)
            }
        }
    }

    private fun rebuild(context: Context) {
        val t0 = SystemClock.elapsedRealtime()

        val cached = HashMap<Long, Entry>()
        val seed = if (entries.isNotEmpty()) entries else loadCache(context)
        for (e in seed) cached[e.id] = e

        val rows = queryRecent(context)
        val out = ArrayList<Entry>(rows.size)
        var fresh = 0

        for (r in rows) {
            val old = cached[r.id]
            if (old != null && old.dateModified == r.dateModified && old.size == r.size) {
                out.add(old)
                continue
            }
            val e = computeEntry(context, r) ?: continue
            out.add(e)
            fresh++
            if (fresh % 10 == 0) entries = ArrayList(out) // sebagian sudah bisa dipakai
        }

        entries = out
        ready = true
        if (fresh > 0 || cached.size != out.size) saveCache(context, out)

        AirTransferState.log(
            "Indeks foto: ${out.size} foto ($fresh dihitung baru) dalam ${SystemClock.elapsedRealtime() - t0} ms"
        )
    }

    private fun queryRecent(context: Context): List<Row> {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED
        )

        val cursor = if (Build.VERSION.SDK_INT >= 26) {
            val args = Bundle().apply {
                putInt(ContentResolver.QUERY_ARG_LIMIT, MAX_PHOTOS)
                putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Images.Media.DATE_ADDED))
                putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
            }
            context.contentResolver.query(uri, projection, args, null)
        } else {
            context.contentResolver.query(uri, projection, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")
        }

        val rows = ArrayList<Row>()
        cursor?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iName = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val iMime = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val iMod = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            while (c.moveToNext() && rows.size < MAX_PHOTOS) {
                rows.add(
                    Row(
                        c.getLong(iId),
                        c.getLong(iMod),
                        c.getLong(iSize),
                        c.getString(iName) ?: "foto",
                        c.getString(iMime) ?: "image/jpeg"
                    )
                )
            }
        }
        return rows
    }

    private fun computeEntry(context: Context, r: Row): Entry? {
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, r.id)
        val bmp = decodeSmall(context, uri) ?: return null
        return try {
            val hash = fingerprint(bmp) ?: return null
            Entry(r.id, r.dateModified, r.size, bmp.width, bmp.height, r.name, r.mime, hash)
        } finally {
            bmp.recycle()
        }
    }

    /** Membuka foto dan langsung memperkecilnya saat dibaca (bagian paling lambat; hanya dilakukan sekali per foto). */
    private fun decodeSmall(context: Context, uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val longSide = max(info.size.width, info.size.height)
                    decoder.setTargetSampleSize(max(1, longSide / TARGET_LONG_SIDE))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                decodeSmallLegacy(context, uri)
            }
        } catch (e: Exception) {
            Log.w(TAG, "decode gagal: $uri", e)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun decodeSmallLegacy(context: Context, uri: Uri): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= TARGET_LONG_SIDE) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        val orientation = (try {
            cr.openInputStream(uri)?.use {
                android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (e: Exception) {
            null
        }) ?: android.media.ExifInterface.ORIENTATION_NORMAL

        val degrees = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    // ------------------------------------------------------------------
    // Sidik jari (dHash 256 bit)
    // ------------------------------------------------------------------

    private fun fingerprint(src: Bitmap): LongArray? {
        val w = src.width
        val h = src.height
        if (w < GRID_W || h < GRID_H) return null
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        return fingerprintPixels(px, w, h)
    }

    /** Rata-rata kecerahan per sel 17x16, lalu bandingkan tiap sel dengan tetangga kanannya. */
    private fun fingerprintPixels(px: IntArray, w: Int, h: Int): LongArray? {
        if (w < GRID_W || h < GRID_H) return null

        val cells = GRID_W * GRID_H
        val sum = LongArray(cells)
        val cnt = IntArray(cells)
        for (y in 0 until h) {
            val gy = y * GRID_H / h
            val row = y * w
            for (x in 0 until w) {
                val gx = x * GRID_W / w
                val p = px[row + x]
                val luma = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
                val i = gy * GRID_W + gx
                sum[i] += luma.toLong()
                cnt[i]++
            }
        }

        val avg = FloatArray(cells) { if (cnt[it] > 0) sum[it].toFloat() / cnt[it] else 0f }

        // Gambar nyaris rata (layar kosong/hitam) tidak informatif: jangan dicocokkan.
        var mn = 255f
        var mx = 0f
        for (v in avg) {
            if (v < mn) mn = v
            if (v > mx) mx = v
        }
        if (mx - mn < 6f) return null

        val bits = LongArray(4)
        for (gy in 0 until GRID_H) {
            for (gx in 0 until GRID_W - 1) {
                if (avg[gy * GRID_W + gx] > avg[gy * GRID_W + gx + 1]) {
                    val bit = gy * (GRID_W - 1) + gx
                    bits[bit ushr 6] = bits[bit ushr 6] or (1L shl (bit and 63))
                }
            }
        }
        return bits
    }

    private fun hamming(a: LongArray, b: LongArray): Int {
        var d = 0
        for (i in a.indices) d += (a[i] xor b[i]).countOneBits()
        return d
    }

    // ------------------------------------------------------------------
    // Pencocokan tangkapan layar
    // ------------------------------------------------------------------

    fun match(context: Context, shot: Bitmap): MatchResult {
        val t0 = SystemClock.elapsedRealtime()
        val list = entries
        if (list.isEmpty()) return MatchResult(null, -1, -1, 0, 0L)

        val variants = screenshotVariants(context, shot)

        var best = Int.MAX_VALUE
        var second = Int.MAX_VALUE
        var bestEntry: Entry? = null

        for (e in list) {
            val ea = e.width.toFloat() / e.height
            var d = Int.MAX_VALUE
            for (v in variants) {
                if (abs(v.aspect - ea) / ea > ASPECT_TOLERANCE) continue
                val dist = hamming(v.hash, e.hash)
                if (dist < d) d = dist
            }
            if (d == Int.MAX_VALUE) continue

            if (d < best) {
                second = best
                best = d
                bestEntry = e
            } else if (d < second) {
                second = d
            }
        }

        val ok = bestEntry != null && best <= MATCH_MAX_DIST &&
            (second == Int.MAX_VALUE || second - best >= MATCH_MIN_MARGIN)

        return MatchResult(
            if (ok) bestEntry else null,
            if (best == Int.MAX_VALUE) -1 else best,
            if (second == Int.MAX_VALUE) -1 else second,
            list.size,
            SystemClock.elapsedRealtime() - t0
        )
    }

    private fun barHeight(context: Context, name: String): Int {
        val res = context.resources
        val id = res.getIdentifier(name, "dimen", "android")
        return if (id > 0) res.getDimensionPixelSize(id) else 0
    }

    /**
     * Beberapa dugaan "bagian layar yang berisi foto":
     *  A = layar tanpa bilah status/navigasi, B = A tanpa pinggiran seragam (letterbox),
     *  dan untuk keduanya versi yang dipangkas 8% atas-bawah (toolbar galeri yang menumpuk foto).
     */
    private fun screenshotVariants(context: Context, shot: Bitmap): List<Variant> {
        val dm = context.resources.displayMetrics
        val scaleY = shot.height / dm.heightPixels.toFloat()
        val top = (barHeight(context, "status_bar_height") * scaleY).toInt()
        val bottom = (barHeight(context, "navigation_bar_height") * scaleY).toInt()

        val w = shot.width
        val h = shot.height - top - bottom
        if (h < GRID_H * 4 || w < GRID_W * 4) return emptyList()

        val px = IntArray(w * h)
        shot.getPixels(px, 0, w, 0, top, w, h)

        val out = ArrayList<Variant>()
        addVariants(px, w, h, out)

        val box = trimUniform(px, w, h)
        if (box != null) {
            val bw = box[2] - box[0]
            val bh = box[3] - box[1]
            if (bw >= w * 0.3f && bh >= h * 0.3f && (bw < w || bh < h)) {
                val sub = IntArray(bw * bh)
                for (y in 0 until bh) System.arraycopy(px, (box[1] + y) * w + box[0], sub, y * bw, bw)
                addVariants(sub, bw, bh, out)
            }
        }
        return out
    }

    private fun addVariants(px: IntArray, w: Int, h: Int, out: MutableList<Variant>) {
        val aspect = w.toFloat() / h
        fingerprintPixels(px, w, h)?.let { out.add(Variant(it, aspect)) }

        val cut = (h * 0.08f).toInt()
        val ch = h - 2 * cut
        if (ch >= GRID_H * 4) {
            val sub = IntArray(w * ch)
            System.arraycopy(px, cut * w, sub, 0, w * ch)
            fingerprintPixels(sub, w, ch)?.let { out.add(Variant(it, aspect)) }
        }
    }

    private fun lumaOf(p: Int): Int =
        (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000

    private fun rowUniform(px: IntArray, w: Int, y: Int): Boolean {
        var mn = 255
        var mx = 0
        var x = 0
        while (x < w) {
            val l = lumaOf(px[y * w + x])
            if (l < mn) mn = l
            if (l > mx) mx = l
            x += 4
        }
        return mx - mn < 14
    }

    private fun colUniform(px: IntArray, w: Int, top: Int, bottom: Int, x: Int): Boolean {
        var mn = 255
        var mx = 0
        var y = top
        while (y < bottom) {
            val l = lumaOf(px[y * w + x])
            if (l < mn) mn = l
            if (l > mx) mx = l
            y += 4
        }
        return mx - mn < 14
    }

    /** Kotak [kiri, atas, kanan, bawah] tanpa baris/kolom seragam di pinggir; null bila semuanya seragam. */
    private fun trimUniform(px: IntArray, w: Int, h: Int): IntArray? {
        var top = 0
        while (top < h && rowUniform(px, w, top)) top++
        var bottom = h
        while (bottom > top && rowUniform(px, w, bottom - 1)) bottom--
        if (bottom - top < 8) return null

        var left = 0
        while (left < w && colUniform(px, w, top, bottom, left)) left++
        var right = w
        while (right > left && colUniform(px, w, top, bottom, right - 1)) right--
        if (right - left < 8) return null

        return intArrayOf(left, top, right, bottom)
    }

    // ------------------------------------------------------------------
    // Simpanan di filesDir (bukan cache: tidak ikut terhapus oleh "Hapus cache")
    // ------------------------------------------------------------------

    private fun saveCache(context: Context, list: List<Entry>) {
        try {
            DataOutputStream(File(context.filesDir, CACHE_FILE).outputStream().buffered()).use { o ->
                o.writeInt(CACHE_VERSION)
                o.writeInt(list.size)
                for (e in list) {
                    o.writeLong(e.id)
                    o.writeLong(e.dateModified)
                    o.writeLong(e.size)
                    o.writeInt(e.width)
                    o.writeInt(e.height)
                    o.writeUTF(e.name)
                    o.writeUTF(e.mime)
                    for (v in e.hash) o.writeLong(v)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "simpan indeks gagal", e)
        }
    }

    private fun loadCache(context: Context): List<Entry> {
        val f = File(context.filesDir, CACHE_FILE)
        if (!f.exists()) return emptyList()
        return try {
            DataInputStream(f.inputStream().buffered()).use { i ->
                if (i.readInt() != CACHE_VERSION) return emptyList()
                val n = i.readInt()
                if (n < 0 || n > 5000) return emptyList()
                val out = ArrayList<Entry>(n)
                repeat(n) {
                    val id = i.readLong()
                    val mod = i.readLong()
                    val size = i.readLong()
                    val w = i.readInt()
                    val h = i.readInt()
                    val name = i.readUTF()
                    val mime = i.readUTF()
                    val hash = LongArray(4) { i.readLong() }
                    out.add(Entry(id, mod, size, w, h, name, mime, hash))
                }
                out
            }
        } catch (e: Exception) {
            Log.w(TAG, "baca indeks gagal", e)
            emptyList()
        }
    }
}
