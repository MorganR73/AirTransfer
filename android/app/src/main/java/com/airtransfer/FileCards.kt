package com.airtransfer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale

/**
 * Kartu berkas untuk animasi berbagi berkas: halaman dokumen dengan sudut terlipat dan label ekstensi
 * (ZIP, APK, PDF, ...). Beberapa berkas: dua halaman bertumpuk dan lencana jumlah.
 */
object FileCards {

    private const val SIZE = 512

    fun make(files: List<SharedFile>): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRoundRect(RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), SIZE * 0.22f, SIZE * 0.22f, paint)

        val w = SIZE * 0.40f
        val h = SIZE * 0.52f
        val baseLeft = (SIZE - w) / 2f
        val baseTop = (SIZE - h) / 2f
        val multiple = files.size > 1
        val dx = if (multiple) SIZE * 0.045f else 0f
        val dy = if (multiple) SIZE * 0.04f else 0f

        if (multiple) {
            drawPage(canvas, paint, baseLeft + dx, baseTop - dy, w, h, 0xFF93C5FD.toInt(), 0xFFBFDBFE.toInt())
        }
        val l = baseLeft - dx
        val t = baseTop + dy
        drawPage(canvas, paint, l, t, w, h, 0xFF2563EB.toInt(), 0xFF93C5FD.toInt())

        // Label ekstensi di badan halaman.
        val label = extensionLabel(files.firstOrNull()?.name)
        paint.color = 0xFFFFFFFF.toInt()
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = if (label.length <= 3) w * 0.36f else w * 0.28f
        canvas.drawText(label, l + w / 2f, t + h * 0.72f, paint)

        // Lencana jumlah berkas.
        if (multiple) {
            val cx = SIZE * 0.80f
            val cy = SIZE * 0.20f
            paint.color = 0xFFEF4444.toInt()
            canvas.drawCircle(cx, cy, SIZE * 0.10f, paint)
            paint.color = 0xFFFFFFFF.toInt()
            paint.textSize = SIZE * 0.10f
            val text = if (files.size > 99) "99+" else files.size.toString()
            canvas.drawText(text, cx, cy + SIZE * 0.035f, paint)
        }
        return bmp
    }

    private fun extensionLabel(name: String?): String {
        val ext = name?.substringAfterLast('.', "")?.trim().orEmpty()
        if (ext.isEmpty() || ext.length > 5) return "FILE"
        return ext.uppercase(Locale.ROOT)
    }

    private fun drawPage(c: Canvas, p: Paint, l: Float, t: Float, w: Float, h: Float, body: Int, fold: Int) {
        val corner = w * 0.30f
        val r = w * 0.08f

        val page = Path().apply {
            moveTo(l + r, t)
            lineTo(l + w - corner, t)
            lineTo(l + w, t + corner)
            lineTo(l + w, t + h - r)
            quadTo(l + w, t + h, l + w - r, t + h)
            lineTo(l + r, t + h)
            quadTo(l, t + h, l, t + h - r)
            lineTo(l, t + r)
            quadTo(l, t, l + r, t)
            close()
        }
        p.color = body
        c.drawPath(page, p)

        val flap = Path().apply {
            moveTo(l + w - corner, t)
            lineTo(l + w, t + corner)
            lineTo(l + w - corner, t + corner)
            close()
        }
        p.color = fold
        c.drawPath(flap, p)
    }
}
