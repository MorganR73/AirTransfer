package com.airtransfer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lingkaran merah kecil dengan "X" yang tertaut di sisi bubble AT, untuk membatalkan sesi atau kiriman yang menunggu.
 *
 *  - Muncul meluncur keluar dari balik bubble (membesar, berputar, sedikit memantul), hilang dengan arah sebaliknya.
 *  - Mengikuti bubble saat digeser, dan pindah sisi supaya tidak keluar layar.
 *  - Saat ditekan mengecil, saat dilepas berputar dan menutup sambil memanggil [onCancel].
 *
 * Semua dipanggil dari main thread.
 */
class CancelButton(
    private val context: Context,
    private val bubble: AirBubble,
    private val onCancel: () -> Unit
) {
    companion object {
        private const val TAG = "CancelButton"
        private const val SIZE_DP = 30       // lingkaran merah
        private const val WINDOW_DP = 36     // jendela sedikit lebih besar: ruang untuk pantulan saat membesar
        private const val COLOR = 0xFFDC2626.toInt()
        private const val COLOR_PRESSED = 0xFFB91C1C.toInt()
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val windowPx = (WINDOW_DP * density).toInt()

    private var view: XView? = null
    private var shown = false
    private var originDx = 0f // arah ke pusat bubble: dari sinilah tombol "keluar"
    private var originDy = 0f

    private val params = WindowManager.LayoutParams(
        windowPx,
        windowPx,
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        },
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    init {
        bubble.onMoved = {
            if (shown) {
                place()
                updateLayout()
            }
        }
    }

    fun show() {
        if (shown) return
        shown = true

        val v = view ?: XView(context).also { created ->
            created.contentDescription = StartGate.tr(context, "Batalkan", "Cancel")
            attachTouch(created)
            place()
            try {
                wm.addView(created, params)
            } catch (e: Exception) {
                Log.e(TAG, "Gagal menampilkan tombol batal", e)
                shown = false
                return
            }
            view = created
        }
        place()
        updateLayout()

        // Meluncur keluar dari balik bubble.
        v.animate().cancel()
        v.alpha = 0f
        v.scaleX = 0.2f
        v.scaleY = 0.2f
        v.rotation = -120f
        v.translationX = originDx
        v.translationY = originDy
        v.animate()
            .alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
            .translationX(0f).translationY(0f)
            .setDuration(320)
            .setInterpolator(OvershootInterpolator(1.8f))
            .start()
    }

    fun hide() {
        if (!shown) return
        shown = false
        val v = view ?: return
        v.animate().cancel()
        v.animate()
            .alpha(0f).scaleX(0.2f).scaleY(0.2f).rotation(90f)
            .translationX(originDx).translationY(originDy)
            .setDuration(180)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction { if (!shown) removeView() }
            .start()
    }

    fun destroy() {
        shown = false
        bubble.onMoved = null
        view?.animate()?.cancel()
        removeView()
    }

    private fun removeView() {
        val v = view ?: return
        try {
            wm.removeView(v)
        } catch (e: Exception) {
            Log.w(TAG, "removeView", e)
        }
        view = null
    }

    private fun updateLayout() {
        val v = view ?: return
        try {
            wm.updateViewLayout(v, params)
        } catch (e: Exception) {
            Log.w(TAG, "updateViewLayout", e)
        }
    }

    /** Menempel di sisi bubble yang menghadap tengah layar, agak ke bawah (ke atas bila bubble di dasar layar). */
    private fun place() {
        val metrics = context.resources.displayMetrics
        val buttonR = SIZE_DP * density / 2f
        // Sedikit tumpang tindih dengan bubble supaya tampak tertaut.
        val dist = bubble.radiusPx + buttonR - 3 * density

        val bubbleOnRight = bubble.centerX > metrics.widthPixels / 2
        val roomBelow = bubble.centerY < metrics.heightPixels - (140 * density)
        val angle = Math.toRadians(40.0)

        val dx = (cos(angle) * dist).toFloat() * (if (bubbleOnRight) -1f else 1f)
        val dy = (sin(angle) * dist).toFloat() * (if (roomBelow) 1f else -1f)

        val cx = bubble.centerX + dx
        val cy = bubble.centerY + dy
        params.x = (cx - windowPx / 2f).toInt().coerceIn(0, (metrics.widthPixels - windowPx).coerceAtLeast(0))
        params.y = (cy - windowPx / 2f).toInt().coerceIn(0, (metrics.heightPixels - windowPx).coerceAtLeast(0))

        originDx = -dx
        originDy = -dy
    }

    private fun attachTouch(v: XView) {
        v.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.pressedNow = true
                    v.invalidate()
                    v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90).start()
                    true
                }

                MotionEvent.ACTION_MOVE -> true

                MotionEvent.ACTION_UP -> {
                    val inside = event.x in 0f..v.width.toFloat() && event.y in 0f..v.height.toFloat()
                    v.pressedNow = false
                    v.invalidate()
                    if (inside) {
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        // Berputar dan menutup, lalu minta service membatalkan.
                        v.animate().cancel()
                        v.animate()
                            .rotation(v.rotation + 90f).scaleX(0.2f).scaleY(0.2f).alpha(0f)
                            .setDuration(200)
                            .start()
                        onCancel()
                    } else {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    v.pressedNow = false
                    v.invalidate()
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    true
                }

                else -> false
            }
        }
    }

    private inner class XView(ctx: Context) : View(ctx) {
        var pressedNow = false

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 2 * density
        }
        private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 2.6f * density
            strokeCap = Paint.Cap.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = SIZE_DP * density / 2f - ring.strokeWidth / 2f
            fill.color = if (pressedNow) COLOR_PRESSED else COLOR
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r, ring)
            val a = r * 0.38f
            canvas.drawLine(cx - a, cy - a, cx + a, cy + a, cross)
            canvas.drawLine(cx - a, cy + a, cx + a, cy - a, cross)
        }
    }
}
