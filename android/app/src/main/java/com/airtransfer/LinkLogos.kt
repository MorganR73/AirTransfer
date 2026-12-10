package com.airtransfer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log

/**
 * Kartu logo platform untuk animasi pembagian link (menggantikan latar biru + teks host).
 *
 * Logo dicari di res/drawable dengan nama: logo_tiktok, logo_instagram, logo_facebook, logo_youtube.
 * File yang belum ada, atau platform lain, memakai ikon rantai umum (logo_link bila ada).
 */
object LinkLogos {

    private const val TAG = "LinkLogos"
    private const val SIZE = 512

    enum class Platform(val resName: String, val domains: List<String>) {
        TIKTOK("logo_tiktok", listOf("tiktok.com")),
        INSTAGRAM("logo_instagram", listOf("instagram.com", "instagr.am")),
        FACEBOOK("logo_facebook", listOf("facebook.com", "fb.com", "fb.me", "fb.watch")),
        YOUTUBE("logo_youtube", listOf("youtube.com", "youtu.be")),
        GENERIC("logo_link", emptyList())
    }

    fun platformOf(host: String?): Platform {
        if (host == null) return Platform.GENERIC
        return Platform.values().firstOrNull { p ->
            p.domains.any { host == it || host.endsWith(".$it") }
        } ?: Platform.GENERIC
    }

    fun makeCard(context: Context, platform: Platform): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Kartu putih bersudut bulat supaya logo (hitam/berwarna) terbaca di latar apa pun.
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRoundRect(RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), SIZE * 0.22f, SIZE * 0.22f, paint)

        if (!drawLogo(context, canvas, platform.resName)) {
            if (platform == Platform.GENERIC || !drawLogo(context, canvas, Platform.GENERIC.resName)) {
                drawChain(canvas)
            }
        }
        return bmp
    }

    private fun drawLogo(context: Context, canvas: Canvas, name: String): Boolean {
        return try {
            val id = context.resources.getIdentifier(name, "drawable", context.packageName)
            if (id == 0) return false
            val d = context.resources.getDrawable(id, context.theme) ?: return false

            val box = SIZE * 0.58f
            val iw = if (d.intrinsicWidth > 0) d.intrinsicWidth.toFloat() else box
            val ih = if (d.intrinsicHeight > 0) d.intrinsicHeight.toFloat() else box
            val scale = minOf(box / iw, box / ih)
            val w = iw * scale
            val h = ih * scale
            val l = ((SIZE - w) / 2f).toInt()
            val t = ((SIZE - h) / 2f).toInt()
            d.setBounds(l, t, l + w.toInt(), t + h.toInt())
            d.draw(canvas)
            true
        } catch (e: Exception) {
            Log.w(TAG, "logo $name gagal dimuat", e)
            false
        }
    }

    /** Ikon rantai sederhana untuk platform yang tidak punya logo. */
    private fun drawChain(canvas: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = SIZE * 0.055f
            strokeCap = Paint.Cap.ROUND
            color = 0xFF334155.toInt()
        }
        val h = SIZE * 0.11f
        canvas.save()
        canvas.translate(SIZE / 2f, SIZE / 2f)
        canvas.rotate(-45f)
        canvas.drawRoundRect(RectF(-SIZE * 0.27f, -h, SIZE * 0.05f, h), h, h, p)
        canvas.drawRoundRect(RectF(-SIZE * 0.05f, -h, SIZE * 0.27f, h), h, h, p)
        canvas.restore()
    }
}
