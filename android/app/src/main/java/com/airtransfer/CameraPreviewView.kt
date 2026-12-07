package com.airtransfer

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Color
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.facebook.react.uimanager.ThemedReactContext

class CameraPreviewView(
    private val reactContext: ThemedReactContext
) : FrameLayout(reactContext) {

    companion object {
        private const val TAG = "AirTransferCamera"
        private const val MAX_ACTIVITY_RETRY = 25
        private const val RETRY_DELAY_MS = 200L
    }

    private val previewView = PreviewView(reactContext)
    private val statusView = TextView(reactContext)

    private var cameraProvider: ProcessCameraProvider? = null
    private var previewUseCase: Preview? = null

    private var active = false
    private var cameraStarting = false
    private var inLayoutPass = false

    init {
        previewView.layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

        // COMPATIBLE = TextureView. Lebih aman dipakai di dalam hierarki React Native
        // dibanding SurfaceView (yang sering menghasilkan layar hitam karena z-order).
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        addView(previewView)

        // Teks status kecil di tengah preview, hanya tampil kalau ada masalah,
        // supaya penyebab kegagalan kamera bisa dilihat langsung di layar.
        statusView.setTextColor(Color.WHITE)
        statusView.textSize = 12f
        statusView.gravity = Gravity.CENTER
        statusView.setPadding(24, 24, 24, 24)
        statusView.visibility = GONE
        addView(
            statusView,
            LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
    }

    // ------------------------------------------------------------------
    // PERBAIKAN UTAMA (penyebab layar hitam / kamera tidak pernah menyala)
    //
    // React Native mengatur layout view-nya sendiri lewat Yoga dan "menelan"
    // requestLayout() milik Android. PreviewView menambahkan TextureView
    // di dalamnya SETELAH layout pertama (saat CameraX meminta surface).
    // Tanpa pass layout ulang, TextureView itu berukuran 0x0 sehingga surface
    // tidak pernah dibuat -> CameraX tidak punya tempat menggambar -> kamera
    // tidak dibuka sama sekali (tidak ada indikator kamera di Samsung).
    //
    // Solusi standar: paksa measure + layout ulang sendiri setiap requestLayout.
    // ------------------------------------------------------------------
    private val measureAndLayout = Runnable {
        if (inLayoutPass) return@Runnable
        inLayoutPass = true
        try {
            measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
            )
            layout(left, top, right, bottom)
        } finally {
            inLayoutPass = false
        }
    }

    override fun requestLayout() {
        super.requestLayout()
        post(measureAndLayout)
    }

    fun setActive(value: Boolean) {
        if (active == value) return

        active = value

        if (value) {
            startCamera()
        } else {
            stopCamera()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active && cameraProvider == null && !cameraStarting) {
            startCamera()
        }
    }

    override fun onDetachedFromWindow() {
        stopCamera()
        super.onDetachedFromWindow()
    }

    private fun resolveActivity(): Activity? {
        reactContext.reactApplicationContext.currentActivity?.let { return it }

        var ctx: Context? = reactContext
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    private fun showStatus(message: String) {
        Log.e(TAG, message)
        statusView.text = message
        statusView.visibility = VISIBLE
    }

    private fun hideStatus() {
        statusView.visibility = GONE
    }

    private fun startCamera(attempt: Int = 0) {
        if (!active || cameraStarting || cameraProvider != null) return

        val granted = ContextCompat.checkSelfPermission(
            reactContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            showStatus("Izin kamera belum diberikan")
            return
        }

        val activity = resolveActivity()
        val lifecycleOwner = activity as? LifecycleOwner

        if (lifecycleOwner == null) {
            // currentActivity kadang masih null tepat saat view dibuat; coba lagi sebentar.
            if (attempt < MAX_ACTIVITY_RETRY) {
                postDelayed({ startCamera(attempt + 1) }, RETRY_DELAY_MS)
            } else {
                showStatus("Activity tidak ditemukan (lifecycle owner null)")
            }
            return
        }

        cameraStarting = true
        hideStatus()

        val future = ProcessCameraProvider.getInstance(reactContext)

        future.addListener({

            cameraStarting = false

            if (!active) {
                return@addListener
            }

            // Kalau view belum menempel ke window, onAttachedToWindow akan memanggil startCamera lagi.
            if (!isAttachedToWindow) {
                return@addListener
            }

            try {
                val provider = future.get()

                val cameraSelector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    else -> {
                        showStatus("Tidak ada kamera di perangkat ini")
                        return@addListener
                    }
                }

                Log.d(TAG, "Camera selected successfully")

                val preview = Preview.Builder().build()
                preview.surfaceProvider = previewView.surfaceProvider

                provider.unbindAll()

                provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview
                )

                cameraProvider = provider
                previewUseCase = preview

                // Pastikan PreviewView (dan TextureView di dalamnya) mendapat ukuran.
                requestLayout()

                Log.d(TAG, "Camera successfully bound")

            } catch (error: Exception) {
                showStatus("Gagal membuka kamera: ${error.message}")
                Log.e(TAG, "Failed to start camera", error)
            }

        }, ContextCompat.getMainExecutor(reactContext))
    }

    private fun stopCamera() {
        try {
            previewUseCase?.let { useCase ->
                cameraProvider?.unbind(useCase)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unbind camera", e)
        }

        previewUseCase = null
        cameraProvider = null
        cameraStarting = false
    }
}
