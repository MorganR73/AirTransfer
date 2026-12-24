package com.airtransfer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.abs

/**
 * Tombol melayang (bubble) AirTransfer di atas semua aplikasi.
 * Ketuk = nyalakan / matikan kamera. Bisa digeser. Butuh izin "Tampil di atas aplikasi lain".
 */
class AirBubble(
    private val context: Context,
    private val onTap: () -> Unit
) {
    companion object {
        private const val TAG = "AirBubble"
        private const val SIZE_DP = 56
        private const val CORNER_RADIUS_DP = 16f
        private const val OFF_COLOR = 0xFF172B43.toInt()
        private const val ON_COLOR = 0xFF079DD5.toInt()
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val sizePx = (SIZE_DP * density).toInt()

    private var view: BubbleIconView? = null

    /** Dipanggil setiap bubble bergeser (tombol batal ikut menempel). */
    var onMoved: (() -> Unit)? = null

    val centerX: Int get() = params.x + sizePx / 2
    val centerY: Int get() = params.y + sizePx / 2
    // Jarak dari pusat ke tepi rounded-square pada sudut penempatan tombol X (40°).
    val radiusPx: Float get() = (sizePx / 2f) / 0.766f

    private val background = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = CORNER_RADIUS_DP * density
        setColor(OFF_COLOR)
        setStroke((1.5f * density).toInt(), 0x66FFFFFF)
    }

    private val params = WindowManager.LayoutParams(
        sizePx,
        sizePx,
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        },
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = context.resources.displayMetrics.widthPixels - sizePx - (12 * density).toInt()
        y = (160 * density).toInt()
    }

    fun show(): Boolean {
        if (view != null) return true

        val bubbleView = BubbleIconView(context).apply {
            contentDescription = "AirTransfer"
            background = this@AirBubble.background
            elevation = 8 * density
        }

        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubbleView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (moved || abs(dx) > slop || abs(dy) > slop) {
                        moved = true
                        params.x = startX + dx
                        params.y = startY + dy
                        try {
                            wm.updateViewLayout(bubbleView, params)
                            onMoved?.invoke()
                        } catch (e: Exception) {
                            Log.w(TAG, "updateViewLayout", e)
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap()
                    true
                }

                else -> false
            }
        }

        return try {
            wm.addView(bubbleView, params)
            view = bubbleView
            true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menampilkan bubble (izin overlay?)", e)
            false
        }
    }

    fun setActive(active: Boolean) {
        background.setColor(if (active) ON_COLOR else OFF_COLOR)
        view?.invalidate()
    }

    /** Border berubah kuning kalau ada link yang siap dikirim. */
    fun setLinkPending(pending: Boolean) {
        background.setStroke(
            (1.5f * density).toInt(),
            if (pending) 0xFFF59E0B.toInt() else 0x66FFFFFF
        )
        view?.invalidate()
    }

    fun hide() {
        val v = view ?: return
        try {
            wm.removeView(v)
        } catch (e: Exception) {
            Log.w(TAG, "removeView", e)
        }
        view = null
    }

    /**
     * Simbol AirTransfer bergaya AirPlay: panel perangkat dengan penanda transfer
     * berbentuk panah di bawahnya. Digambar langsung agar tidak menambah dependency ikon.
     */
    private inner class BubbleIconView(ctx: Context) : View(ctx) {
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val cx = width / 2f
            val cy = height / 2f

            // Bingkai perangkat / layar.
            val left = cx - 12f * density
            val top = cy - 13f * density
            val right = cx + 12f * density
            val bottom = cy + 5f * density
            canvas.drawRoundRect(
                left, top, right, bottom,
                3f * density, 3f * density, iconPaint
            )

            // Panah transfer mengarah ke atas dari bagian bawah simbol.
            val arrow = Path().apply {
                moveTo(cx, cy + 9f * density)
                lineTo(cx - 7f * density, cy + 17f * density)
                moveTo(cx, cy + 9f * density)
                lineTo(cx + 7f * density, cy + 17f * density)
                moveTo(cx - 7f * density, cy + 17f * density)
                lineTo(cx + 7f * density, cy + 17f * density)
            }
            canvas.drawPath(arrow, iconPaint)
        }
    }
}
