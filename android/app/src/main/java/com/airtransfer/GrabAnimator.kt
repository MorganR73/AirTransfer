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
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * Efek foto di jendela overlay (di atas semua aplikasi). Harus dipanggil dari main thread.
 *
 *  play()        : PENGIRIM. Tangkapan layar tetap berukuran & berasio asli, mengecil ke kanan bawah
 *                  (gaya pratinjau screenshot), lalu keluar ke kanan.
 *  playReceive() : PENERIMA. Foto muncul dari tengah dengan rasio yang sama, lalu membesar jadi layar penuh.
 *                  onReveal dipanggil saat foto memenuhi layar.
 *
 * Untuk link (kartu logo platform) pakai fromFullscreen = false / fullscreen = false:
 * kartu muncul di tengah, tidak dibesarkan sampai layar penuh.
 */
class GrabAnimator(private val context: Context) {

    companion object {
        private const val TAG = "GrabAnimator"

        // ---- Posisi & ukuran thumbnail (pengirim) ----
        private const val THUMB_WIDTH_FRACTION = 0.28f   // lebar thumbnail dari lebar layar
        private const val THUMB_BOTTOM_FRACTION = 0.17f  // tepi bawah thumbnail, jarak dari bawah layar
        private const val THUMB_MARGIN_DP = 16           // jarak dari tepi kanan
        private const val THUMB_RADIUS_DP = 14

        // ---- Waktu ----
        private const val SHRINK_MS = 520L
        private const val HOLD_MS = 650L
        private const val EXIT_MS = 340L
        private const val CARD_APPEAR_MS = 160L
        private const val CARD_HOLD_MS = 380L
        private const val POP_MS = 300L
        private const val POP_HOLD_MS = 180L
        private const val CARD_REVEAL_HOLD_MS = 700L
        private const val EXPAND_MS = 450L
        private const val FADE_DELAY_MS = 450L
        private const val FADE_MS = 250L
        private const val DIM_ALPHA = 110
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private var root: FrameLayout? = null
    private val animators = ArrayList<ValueAnimator>()

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    // ------------------------------------------------------------------
    // Pengirim
    // ------------------------------------------------------------------
    fun play(bitmap: Bitmap, fromFullscreen: Boolean = true, onEnd: () -> Unit = {}) {
        cancel()

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels.toFloat()
        val screenH = dm.heightPixels.toFloat()
        val ratio = bitmap.height.toFloat() / bitmap.width

        // Titik akhir: thumbnail di kanan bawah (rasio bitmap dipertahankan).
        val endW = THUMB_WIDTH_FRACTION * screenW
        val endH = endW * ratio
        val endLeft = screenW - THUMB_MARGIN_DP * density - endW
        val endTop = screenH * (1f - THUMB_BOTTOM_FRACTION) - endH

        // Titik awal: layar penuh (screenshot) atau kartu di tengah (link).
        val startW: Float
        val startH: Float
        if (fromFullscreen) {
            startW = screenW
            startH = screenH
        } else {
            startW = screenW * 0.5f
            startH = startW * ratio
        }
        val startLeft = (screenW - startW) / 2f
        val startTop = (screenH - startH) / 2f

        val endRadius = if (fromFullscreen) THUMB_RADIUS_DP * density else 0f
        var radius = 0f

        val container = FrameLayout(context)
        val image = newImage(bitmap) { radius }
        val lp = FrameLayout.LayoutParams(startW.toInt(), startH.toInt(), Gravity.TOP or Gravity.START)
        lp.leftMargin = startLeft.toInt()
        lp.topMargin = startTop.toInt()
        container.addView(image, lp)
        if (!fromFullscreen) image.alpha = 0f

        if (!attach(container)) {
            onEnd()
            return
        }

        // Kartu link: muncul pelan di tengah dulu.
        val appear = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = CARD_APPEAR_MS
            addUpdateListener { image.alpha = it.animatedValue as Float }
        }

        // Fase 1: mengecil dan bergeser ke kanan bawah.
        val shrink = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SHRINK_MS
            startDelay = if (fromFullscreen) 0L else CARD_HOLD_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                lp.width = lerp(startW, endW, t).toInt()
                lp.height = lerp(startH, endH, t).toInt()
                lp.leftMargin = lerp(startLeft, endLeft, t).toInt()
                lp.topMargin = lerp(startTop, endTop, t).toInt()
                image.layoutParams = lp
                radius = endRadius * t
                image.invalidateOutline()
            }
        }

        // Fase 2: diam sebentar, lalu keluar ke kanan.
        val exit = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = EXIT_MS
            startDelay = HOLD_MS
            interpolator = AccelerateInterpolator(1.4f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                image.translationX = t * (screenW - endLeft + 8 * density)
                image.alpha = 1f - 0.4f * t
            }
        }

        doOnEnd(exit) {
            remove()
            onEnd()
        }
        doOnEnd(shrink) { if (root === container) exit.start() }

        animators.add(appear)
        animators.add(shrink)
        animators.add(exit)
        if (!fromFullscreen) appear.start()
        shrink.start()
    }

    // ------------------------------------------------------------------
    // Penerima
    // ------------------------------------------------------------------
    fun playReceive(bitmap: Bitmap, fullscreen: Boolean = true, onReveal: () -> Unit = {}) {
        cancel()

        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val ratio = bitmap.height.toFloat() / bitmap.width

        // Ukuran awal sama dengan thumbnail pengirim, rasio dipertahankan.
        val startW = (THUMB_WIDTH_FRACTION * (if (fullscreen) 1f else 1.4f) * screenW).toInt()
        val startH = (startW * ratio).toInt()
        val startRadius = if (fullscreen) THUMB_RADIUS_DP * density else 0f

        var radius = startRadius
        val container = FrameLayout(context)
        val image = newImage(bitmap) { radius }
        val lp = FrameLayout.LayoutParams(startW, startH, Gravity.CENTER)
        image.alpha = 0f
        image.scaleX = 0.7f
        image.scaleY = 0.7f
        container.addView(image, lp)

        if (!attach(container)) {
            onReveal()
            return
        }

        // Fase 1: foto muncul dari tengah.
        val pop = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = POP_MS
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                val s = 0.7f + 0.3f * t
                image.scaleX = s
                image.scaleY = s
                image.alpha = minOf(1f, t * 2.5f)
                container.setBackgroundColor(Color.argb((DIM_ALPHA * minOf(1f, t)).toInt(), 0, 0, 0))
            }
        }

        // Fase 2: membesar menjadi layar penuh (foto), atau diam sebentar (kartu link).
        val expand = ValueAnimator.ofFloat(0f, 1f).apply {
            if (fullscreen) {
                duration = EXPAND_MS
                startDelay = POP_HOLD_MS
                interpolator = AccelerateInterpolator(1.2f)
                addUpdateListener { a ->
                    val t = a.animatedValue as Float
                    lp.width = lerp(startW.toFloat(), screenW.toFloat(), t).toInt()
                    lp.height = lerp(startH.toFloat(), screenH.toFloat(), t).toInt()
                    image.layoutParams = lp
                    radius = (1f - t) * startRadius
                    image.invalidateOutline()
                    container.setBackgroundColor(Color.argb((DIM_ALPHA * (1f - t)).toInt(), 0, 0, 0))
                }
            } else {
                duration = CARD_REVEAL_HOLD_MS
            }
        }

        // Fase 3: begitu selesai, buka aplikasi / link lalu pudarkan overlay.
        val fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FADE_MS
            startDelay = if (fullscreen) FADE_DELAY_MS else 0L
            addUpdateListener { a ->
                container.alpha = 1f - (a.animatedValue as Float)
            }
        }

        doOnEnd(pop) { if (root === container) expand.start() }
        doOnEnd(expand) {
            if (root === container) {
                onReveal()
                fade.start()
            }
        }
        doOnEnd(fade) { remove() }

        animators.add(pop)
        animators.add(expand)
        animators.add(fade)
        pop.start()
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
