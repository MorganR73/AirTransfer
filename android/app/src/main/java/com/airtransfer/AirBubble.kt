package com.airtransfer

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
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
        private const val OFF_COLOR = 0xFF334155.toInt()
        private const val ON_COLOR = 0xFF16A34A.toInt()
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val sizePx = (SIZE_DP * density).toInt()

    private var view: TextView? = null

    /** Dipanggil setiap bubble bergeser (tombol batal ikut menempel). */
    var onMoved: (() -> Unit)? = null

    val centerX: Int get() = params.x + sizePx / 2
    val centerY: Int get() = params.y + sizePx / 2
    val radiusPx: Float get() = sizePx / 2f

    private val background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(OFF_COLOR)
        setStroke((2 * density).toInt(), Color.WHITE)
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

        val tv = TextView(context).apply {
            text = "AT"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = this@AirBubble.background
            elevation = 8 * density
        }

        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        tv.setOnTouchListener { _, event ->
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
                            wm.updateViewLayout(tv, params)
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
            wm.addView(tv, params)
            view = tv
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

    /** Lingkar bubble berwarna kuning kalau ada link yang siap dikirim. */
    fun setLinkPending(pending: Boolean) {
        background.setStroke(
            (2 * density).toInt(),
            if (pending) 0xFFF59E0B.toInt() else Color.WHITE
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
}
