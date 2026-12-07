package com.airtransfer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * Efek "menyerap foto": tangkapan layar mengecil menjadi lingkaran di tengah layar,
 * lalu terseret ke atas dan memudar. Digambar di jendela overlay (di atas semua aplikasi).
 * Harus dipanggil dari main thread.
 */
class GrabAnimator(private val context: Context) {

    companion object {
        private const val TAG = "GrabAnimator"
        private const val CIRCLE_DP = 120
        private const val SHRINK_MS = 650L
        private const val HOLD_MS = 120L
        private const val LIFT_MS = 500L
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: FrameLayout? = null
    private var shrink: ValueAnimator? = null
    private var lift: ValueAnimator? = null

    fun play(bitmap: Bitmap, onEnd: () -> Unit = {}) {
        cancel()

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val circle = (CIRCLE_DP * dm.density).toInt()

        val container = FrameLayout(context)
        val image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(bitmap)
            clipToOutline = true
        }

        var radius = 0f
        image.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }

        val lp = FrameLayout.LayoutParams(screenW, screenH, Gravity.CENTER)
        container.addView(image, lp)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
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
        )
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        try {
            wm.addView(container, params)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menampilkan animasi (izin overlay?)", e)
            return
        }
        root = container

        // Fase 1: layar penuh mengecil menjadi lingkaran.
        val s = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SHRINK_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                val w = (screenW + (circle - screenW) * t).toInt()
                val h = (screenH + (circle - screenH) * t).toInt()
                lp.width = w
                lp.height = h
                image.layoutParams = lp
                radius = t * minOf(w, h) / 2f
                image.invalidateOutline()
                container.setBackgroundColor(Color.argb((110 * t).toInt(), 0, 0, 0))
            }
        }

        // Fase 2: lingkaran terseret ke atas sambil memudar.
        val l = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = LIFT_MS
            startDelay = HOLD_MS
            interpolator = AccelerateInterpolator(1.4f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                image.translationY = -t * (screenH / 2f + circle)
                image.alpha = 1f - t
                container.setBackgroundColor(Color.argb((110 * (1f - t)).toInt(), 0, 0, 0))
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    remove()
                    onEnd()
                }
            })
        }

        s.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (root === container) l.start()
            }
        })

        shrink = s
        lift = l
        s.start()
    }

    fun cancel() {
        shrink?.removeAllListeners()
        shrink?.cancel()
        lift?.removeAllListeners()
        lift?.cancel()
        shrink = null
        lift = null
        remove()
    }

    private fun remove() {
        val r = root ?: return
        try {
            wm.removeView(r)
        } catch (e: Exception) {
            Log.w(TAG, "removeView", e)
        }
        root = null
    }
}
