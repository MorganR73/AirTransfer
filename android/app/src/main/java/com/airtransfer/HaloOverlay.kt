package com.airtransfer

import android.content.Context
import android.graphics.*
import android.os.Build
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView

/** Lingkaran bercahaya di tengah layar. Semua dipanggil dari main thread. */
class HaloOverlay(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val dp = context.resources.displayMetrics.density
    private var root: FrameLayout? = null
    private var absorbing = false
    var visible = false
        private set

    private fun add(): FrameLayout? {
        root?.let { return it }
        val glow = object : View(context) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val r = width / 2f
                paint.shader = RadialGradient(r, r, r,
                    intArrayOf(0xF0FFFFFF.toInt(), 0xCC5EEAD4.toInt(), 0x6614B8A6, 0x0014B8A6),
                    floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(r, r, r, paint)
            }
        }
        val box = FrameLayout(context)
        box.addView(glow, FrameLayout.LayoutParams(-1, -1))
        val size = (280 * dp).toInt()
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.CENTER
        return try {
            wm.addView(box, lp)
            box.scaleX = 0f
            box.scaleY = 0f
            root = box
            box
        } catch (e: Exception) {
            null
        }
    }

    fun show() {
        if (absorbing) return
        val v = add() ?: return
        visible = true
        v.visibility = View.VISIBLE
        v.animate().cancel()
        v.animate().scaleX(1f).scaleY(1f).setDuration(500).withEndAction(null).start()
    }

    fun hide() {
        val v = root ?: return
        if (absorbing || !visible) return
        visible = false
        v.animate().cancel()
        v.animate().scaleX(0f).scaleY(0f).setDuration(500).withEndAction { cancel() }.start()
    }

    fun setHidden(hidden: Boolean) {
        root?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    /** Isi muncul menimpa halo (200 ms), lalu keduanya mengecil ke tengah. */
    fun absorb(bitmap: Bitmap, onEnd: () -> Unit = {}) {
        val v = add() ?: return onEnd()
        absorbing = true
        visible = true
        v.visibility = View.VISIBLE
        v.animate().cancel()
        v.scaleX = 1f
        v.scaleY = 1f
        val image = ImageView(context).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = 0f
        }
        val s = (180 * dp).toInt()
        v.addView(image, FrameLayout.LayoutParams(s, s, Gravity.CENTER))
        image.animate().alpha(1f).setDuration(200).withEndAction {
            v.animate().scaleX(0f).scaleY(0f).setStartDelay(150).setDuration(350).withEndAction {
                cancel()
                onEnd()
            }.start()
        }.start()
    }

    fun cancel() {
        root?.let {
            it.animate().cancel()
            try { wm.removeView(it) } catch (e: Exception) {}
        }
        root = null
        visible = false
        absorbing = false
    }
}
