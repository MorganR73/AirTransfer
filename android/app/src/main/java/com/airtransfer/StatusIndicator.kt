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
import kotlin.math.PI
import kotlin.math.sin

/**
 * Indikator kecil tepat di bawah kamera depan (overlay). Tinggi selalu sama (36 dp), bentuk berganti:
 *
 *  showDots()      : "..." bergelombang  -> menunggu / mencari perangkat
 *  showSpinner()   : lingkaran berputar  -> sudah terhubung
 *  showProgress(f) : bilah progres 0..1  -> data sedang berpindah
 *
 * Semua dipanggil dari main thread. Memanggil mode yang sama berulang kali murah.
 */
class StatusIndicator(private val context: Context) {

    companion object {
        private const val TAG = "StatusIndicator"
        private const val HEIGHT_DP = 36
        private const val DOTS_WIDTH_DP = 64
        private const val PROGRESS_WIDTH_DP = 120

        /** Jarak dari tepi atas layar ke bawah kamera depan (di bawah status bar). */
        fun topOffsetPx(context: Context): Float {
            val res = context.resources
            val id = res.getIdentifier("status_bar_height", "dimen", "android")
            val statusBar = if (id > 0) res.getDimensionPixelSize(id) else (24 * res.displayMetrics.density).toInt()
            return statusBar + 6 * res.displayMetrics.density
        }
    }

    private enum class Mode { DOTS, SPINNER, PROGRESS }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density

    private var view: IndicatorView? = null
    private var params: WindowManager.LayoutParams? = null
    private var mode: Mode? = null

    fun showDots() = setMode(Mode.DOTS)

    fun showSpinner() = setMode(Mode.SPINNER)

    fun showProgress(fraction: Float) {
        setMode(Mode.PROGRESS)
        view?.setProgress(fraction.coerceIn(0f, 1f))
    }

    fun hide() {
        val v = view ?: return
        try {
            wm.removeView(v)
        } catch (e: Exception) {
            Log.w(TAG, "removeView", e)
        }
        view = null
        params = null
        mode = null
    }

    private fun widthPx(m: Mode): Int = when (m) {
        Mode.DOTS -> (DOTS_WIDTH_DP * density).toInt()
        Mode.SPINNER -> (HEIGHT_DP * density).toInt()
        Mode.PROGRESS -> (PROGRESS_WIDTH_DP * density).toInt()
    }

    private fun setMode(m: Mode) {
        if (mode == m && view != null) return

        val existing = view
        val lp = params
        if (existing != null && lp != null) {
            lp.width = widthPx(m)
            try {
                wm.updateViewLayout(existing, lp)
            } catch (e: Exception) {
                Log.w(TAG, "updateViewLayout", e)
            }
        } else {
            val newParams = WindowManager.LayoutParams(
                widthPx(m),
                (HEIGHT_DP * density).toInt(),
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

            val v = IndicatorView(context)
            try {
                wm.addView(v, newParams)
                view = v
                params = newParams
            } catch (e: Exception) {
                Log.e(TAG, "Gagal menampilkan indikator (izin overlay?)", e)
                return
            }
        }

        mode = m
        view?.changeMode(m)
    }

    private class IndicatorView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private val rect = RectF()

        private var mode = Mode.DOTS
        private var phase = 0f           // 0..1, berulang
        private var shown = 0f           // progres yang digambar
        private var progressReady = false
        private var progressAnim: ValueAnimator? = null

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 15, 23, 42)
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3 * density
            strokeCap = Paint.Cap.ROUND
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 255, 255, 255)
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        private val ticker = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
        }

        fun changeMode(m: Mode) {
            mode = m
            if (m == Mode.PROGRESS) {
                progressReady = false
                shown = 0f
            }
            invalidate()
        }

        fun setProgress(f: Float) {
            if (!progressReady) {
                progressReady = true
                shown = f
                invalidate()
                return
            }
            progressAnim?.cancel()
            progressAnim = ValueAnimator.ofFloat(shown, f).apply {
                duration = 140L
                addUpdateListener {
                    shown = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            ticker.start()
        }

        override fun onDetachedFromWindow() {
            ticker.cancel()
            progressAnim?.cancel()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            rect.set(0f, 0f, w, h)
            canvas.drawRoundRect(rect, h / 2f, h / 2f, bgPaint)

            when (mode) {
                Mode.SPINNER -> {
                    val pad = 8 * density
                    rect.set(pad, pad, w - pad, h - pad)
                    canvas.drawArc(rect, phase * 360f, 270f, false, arcPaint)
                }

                Mode.DOTS -> {
                    val gap = 10 * density
                    val radius = 3.5f * density
                    val startX = w / 2f - gap
                    for (i in 0 until 3) {
                        val t = (((phase - i * 0.16f) % 1f) + 1f) % 1f
                        val k = 0.5f + 0.5f * sin(2.0 * PI * t).toFloat()
                        dotPaint.alpha = (110 + 145 * k).toInt()
                        canvas.drawCircle(
                            startX + i * gap,
                            h / 2f - 2.5f * density * k + 1.2f * density,
                            radius * (0.75f + 0.25f * k),
                            dotPaint
                        )
                    }
                }

                Mode.PROGRESS -> {
                    val inset = 14 * density
                    val barH = 6 * density
                    val left = inset
                    val right = w - inset
                    val top = h / 2f - barH / 2f
                    val bottom = h / 2f + barH / 2f
                    rect.set(left, top, right, bottom)
                    canvas.drawRoundRect(rect, barH / 2f, barH / 2f, trackPaint)
                    if (shown > 0.001f) {
                        rect.set(left, top, left + (right - left) * shown.coerceIn(0f, 1f), bottom)
                        canvas.drawRoundRect(rect, barH / 2f, barH / 2f, fillPaint)
                    }
                }
            }
        }
    }
}
