package com.airtransfer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator

/**
 * Spinner kecil tepat di bawah kamera depan, tampil selama penerima mencari / menerima file.
 */
class ReceiveSpinner(private val context: Context) {

    companion object {
        private const val TAG = "ReceiveSpinner"
        private const val SIZE_DP = 36

        /** Jarak dari tepi atas layar ke bawah kamera depan (di bawah status bar). */
        fun topOffsetPx(context: Context): Float {
            val res = context.resources
            val id = res.getIdentifier("status_bar_height", "dimen", "android")
            val statusBar = if (id > 0) res.getDimensionPixelSize(id) else (24 * res.displayMetrics.density).toInt()
            return statusBar + 6 * res.displayMetrics.density
        }
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: SpinnerView? = null

    fun show() {
        if (view != null) return

        val density = context.resources.displayMetrics.density
        val size = (SIZE_DP * density).toInt()

        val params = WindowManager.LayoutParams(
            size,
            size,
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topOffsetPx(context).toInt()
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val v = SpinnerView(context)
        try {
            wm.addView(v, params)
            view = v
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menampilkan spinner (izin overlay?)", e)
        }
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

    private class SpinnerView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private var angle = 0f
        private val rect = RectF()

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 15, 23, 42)
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3 * density
            strokeCap = Paint.Cap.ROUND
        }

        private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                angle = it.animatedValue as Float
                invalidate()
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator.start()
        }

        override fun onDetachedFromWindow() {
            animator.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, cx, bgPaint)
            val pad = 8 * density
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawArc(rect, angle, 270f, false, arcPaint)
        }
    }
}
