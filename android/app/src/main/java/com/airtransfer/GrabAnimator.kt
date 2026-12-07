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
 * Efek foto di jendela overlay (di atas semua aplikasi). Harus dipanggil dari main thread.
 *
 *  play()        : PENGIRIM. Layar penuh mengecil jadi lingkaran di tengah, lalu terseret ke atas.
 *  playReceive() : PENERIMA. Lingkaran foto jatuh dari bawah kamera ke tengah, lalu
 *                  membesar menjadi layar penuh. onReveal dipanggil saat foto memenuhi layar.
 */
class GrabAnimator(private val context: Context) {

    companion object {
        private const val TAG = "GrabAnimator"
        private const val CIRCLE_DP = 120
        private const val SHRINK_MS = 650L
        private const val HOLD_MS = 120L
        private const val LIFT_MS = 500L
        private const val DROP_MS = 550L
        private const val EXPAND_MS = 450L
        private const val FADE_DELAY_MS = 450L
        private const val FADE_MS = 250L
        private const val DIM_ALPHA = 110
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: FrameLayout? = null
    private val animators = ArrayList<ValueAnimator>()

    // ------------------------------------------------------------------
    // Pengirim
    // ------------------------------------------------------------------
    fun play(bitmap: Bitmap, onEnd: () -> Unit = {}) {
        cancel()

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val circle = (CIRCLE_DP * dm.density).toInt()

        var radius = 0f
        val container = FrameLayout(context)
        val image = newImage(bitmap) { radius }
        val lp = FrameLayout.LayoutParams(screenW, screenH, Gravity.CENTER)
        container.addView(image, lp)

        if (!attach(container)) return

        // Fase 1: layar penuh mengecil menjadi lingkaran.
        val shrink = ValueAnimator.ofFloat(0f, 1f).apply {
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
                container.setBackgroundColor(Color.argb((DIM_ALPHA * t).toInt(), 0, 0, 0))
            }
        }

        // Fase 2: lingkaran terseret ke atas sambil memudar.
        val lift = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = LIFT_MS
            startDelay = HOLD_MS
            interpolator = AccelerateInterpolator(1.4f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                image.translationY = -t * (screenH / 2f + circle)
                image.alpha = 1f - t
                container.setBackgroundColor(Color.argb((DIM_ALPHA * (1f - t)).toInt(), 0, 0, 0))
            }
        }

        doOnEnd(lift) {
            remove()
            onEnd()
        }
        doOnEnd(shrink) { if (root === container) lift.start() }

        animators.add(shrink)
        animators.add(lift)
        shrink.start()
    }

    // ------------------------------------------------------------------
    // Penerima
    // ------------------------------------------------------------------
    fun playReceive(bitmap: Bitmap, onReveal: () -> Unit = {}) {
        cancel()

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val circle = (CIRCLE_DP * dm.density).toInt()

        // Titik awal: tepat di bawah kamera depan (sama dengan posisi spinner).
        val startTop = ReceiveSpinner.topOffsetPx(context) + circle / 2f
        val startOffset = -(screenH / 2f - startTop)

        var radius = circle / 2f
        val container = FrameLayout(context)
        val image = newImage(bitmap) { radius }
        val lp = FrameLayout.LayoutParams(circle, circle, Gravity.CENTER)
        image.alpha = 0f
        image.translationY = startOffset
        container.addView(image, lp)

        if (!attach(container)) {
            onReveal()
            return
        }

        // Fase 1: foto jatuh dari bawah kamera ke tengah layar.
        val drop = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DROP_MS
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                image.translationY = startOffset * (1f - t)
                image.alpha = minOf(1f, t * 3f)
                container.setBackgroundColor(Color.argb((DIM_ALPHA * t).toInt(), 0, 0, 0))
            }
        }

        // Fase 2: lingkaran membesar menjadi layar penuh.
        val expand = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = EXPAND_MS
            interpolator = AccelerateInterpolator(1.2f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                val w = (circle + (screenW - circle) * t).toInt()
                val h = (circle + (screenH - circle) * t).toInt()
                lp.width = w
                lp.height = h
                image.layoutParams = lp
                radius = (1f - t) * circle / 2f
                image.invalidateOutline()
                container.setBackgroundColor(Color.argb((DIM_ALPHA * (1f - t)).toInt(), 0, 0, 0))
            }
        }

        // Fase 3: begitu foto memenuhi layar, buka aplikasi lalu pudarkan overlay.
        val fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_MS
            startDelay = FADE_DELAY_MS
            addUpdateListener { a ->
                container.alpha = 1f - (a.animatedValue as Float)
            }
        }

        doOnEnd(drop) { if (root === container) expand.start() }
        doOnEnd(expand) {
            if (root === container) {
                onReveal()
                fade.start()
            }
        }
        doOnEnd(fade) { remove() }

        animators.add(drop)
        animators.add(expand)
        animators.add(fade)
        drop.start()
    }

    fun cancel() {
        for (a in animators) {
            a.removeAllListeners()
            a.cancel()
        }
        animators.clear()
        remove()
    }

    // ------------------------------------------------------------------
    // util
    // ------------------------------------------------------------------
    private fun doOnEnd(animator: ValueAnimator, block: () -> Unit) {
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                block()
            }
        })
    }

    private fun newImage(bitmap: Bitmap, radiusProvider: () -> Float): ImageView {
        val image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(bitmap)
            clipToOutline = true
        }
        image.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radiusProvider())
            }
        }
        return image
    }

    private fun attach(container: FrameLayout): Boolean {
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

        return try {
            wm.addView(container, params)
            root = container
            true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menampilkan animasi (izin overlay?)", e)
            false
        }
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
