package com.airtransfer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView

/** Animasi overlay pengirim (play) dan penerima (playReceive). Panggil dari main thread. */
class GrabAnimator(private val context: Context) {

    companion object {
        private const val TAG = "GrabAnimator"

        // ---- Posisi & ukuran thumbnail (pengirim) ----
        private const val THUMB_WIDTH_FRACTION = 0.28f   // lebar thumbnail dari lebar layar
        private const val THUMB_BOTTOM_FRACTION = 0.17f  // tepi bawah thumbnail, jarak dari bawah layar
        private const val THUMB_MARGIN_DP = 16           // jarak dari tepi kanan
        private const val THUMB_RADIUS_DP = 14

        private const val CARD_END_FRACTION = 0.20f
        private const val BORDER_PX = 5

        // ---- Waktu ----
        private const val SHRINK_MS = 520L
        private const val HOLD_MS = 650L
        private const val EXIT_MS = 340L
        private const val CARD_APPEAR_MS = 160L
        private const val CARD_HOLD_MS = 380L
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
        val endW = (if (fromFullscreen) THUMB_WIDTH_FRACTION else CARD_END_FRACTION) * screenW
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
            startW = screenW * 0.34f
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
        // Screenshot: border putih mengikuti sudut yang membulat.
        val border = GradientDrawable()
        if (fromFullscreen) image.foreground = border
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
                radius = endRadius * minOf(1f, t * 4f)
                border.cornerRadius = radius
                if (t > 0f) border.setStroke(BORDER_PX, Color.WHITE)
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
    // Penerima: cincin muncul, isi menimpa, lalu keduanya membesar sampai tepi layar
    // ------------------------------------------------------------------
    fun playReceive(bitmap: Bitmap, onReveal: () -> Unit = {}) {
        cancel()
        val screenW = context.resources.displayMetrics.widthPixels.toFloat()
        val ratio = bitmap.height.toFloat() / bitmap.width
        val ringStart = screenW * 0.40f
        val itemStart = screenW * 0.26f
        var radius = 24 * density

        val container = FrameLayout(context)
        val edges = FrameLayout(context).apply { alpha = 0f }
        val depth = (36 * density).toInt()
        fun edge(w: Int, h: Int, g: Int, o: GradientDrawable.Orientation) {
            val v = View(context)
            v.background = GradientDrawable(o, intArrayOf(0xE67FE7F0.toInt(), 0x007FE7F0))
            edges.addView(v, FrameLayout.LayoutParams(w, h, g))
        }
        edge(depth, -1, Gravity.START, GradientDrawable.Orientation.LEFT_RIGHT)
        edge(depth, -1, Gravity.END, GradientDrawable.Orientation.RIGHT_LEFT)
        edge(-1, depth, Gravity.TOP, GradientDrawable.Orientation.TOP_BOTTOM)
        edge(-1, depth, Gravity.BOTTOM, GradientDrawable.Orientation.BOTTOM_TOP)

        val ring = View(context)
        ring.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke((14 * density).toInt(), Color.WHITE)
        }
        val image = newImage(bitmap) { radius }
        val ringLp = FrameLayout.LayoutParams(ringStart.toInt(), ringStart.toInt(), Gravity.CENTER)
        val imageLp = FrameLayout.LayoutParams(itemStart.toInt(), (itemStart * ratio).toInt(), Gravity.CENTER)
        container.addView(ring, ringLp)
        container.addView(image, imageLp)
        container.addView(edges, FrameLayout.LayoutParams(-1, -1))
        ring.scaleX = 0f
        ring.scaleY = 0f
        image.alpha = 0f

        if (!attach(container, passTouch = false)) {
            onReveal()
            return
        }

        val ringIn = anim(320L, 0L, OvershootInterpolator(1.3f)) { t ->
            ring.scaleX = t
            ring.scaleY = t
            container.setBackgroundColor(Color.argb((DIM_ALPHA * t.coerceIn(0f, 1f)).toInt(), 0, 0, 0))
        }
        val itemIn = anim(260L, 0L, DecelerateInterpolator()) { t ->
            image.alpha = t
            image.scaleX = 0.6f + 0.4f * t
            image.scaleY = 0.6f + 0.4f * t
        }
        // Lebar isi dan diameter cincin sama-sama berakhir selebar layar, pada saat yang sama.
        val grow = anim(520L, 220L, AccelerateDecelerateInterpolator()) { t ->
            val d = lerp(ringStart, screenW, t).toInt()
            ringLp.width = d
            ringLp.height = d
            ring.layoutParams = ringLp
            val w = lerp(itemStart, screenW, t)
            imageLp.width = w.toInt()
            imageLp.height = (w * ratio).toInt()
            image.layoutParams = imageLp
            radius = 24 * density * (1f - t)
            image.invalidateOutline()
        }
        val shine = anim(260L, 0L, DecelerateInterpolator()) { t -> edges.alpha = t }
        val fade = anim(FADE_MS, FADE_DELAY_MS, DecelerateInterpolator()) { t -> container.alpha = 1f - t }

        doOnEnd(ringIn) { if (root === container) itemIn.start() }
        doOnEnd(itemIn) { if (root === container) grow.start() }
        doOnEnd(grow) { if (root === container) shine.start() }
        doOnEnd(shine) {
            if (root === container) {
                onReveal()
                fade.start()
            }
        }
        doOnEnd(fade) { remove() }
        ringIn.start()
    }

    private fun anim(ms: Long, delay: Long, curve: TimeInterpolator, step: (Float) -> Unit): ValueAnimator {
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = ms
        a.startDelay = delay
        a.interpolator = curve
        a.addUpdateListener { step(it.animatedValue as Float) }
        animators.add(a)
        return a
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

    private fun attach(container: FrameLayout, passTouch: Boolean = true): Boolean {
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
                (if (passTouch) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0) or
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
