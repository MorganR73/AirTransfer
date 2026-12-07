package com.airtransfer

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.camera.view.PreviewView
import com.facebook.react.uimanager.ThemedReactContext

/**
 * View preview kamera. Kamera sebenarnya dimiliki oleh AirTransferService
 * (supaya tetap jalan saat aplikasi di background). View ini hanya
 * "menempelkan" PreviewView ke use case Preview milik service.
 */
class CameraPreviewView(
    context: ThemedReactContext
) : FrameLayout(context) {

    private val previewView = PreviewView(context)
    private var active = false

    init {
        previewView.layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

        // COMPATIBLE = TextureView, aman di dalam hierarki React Native.
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        addView(previewView)
    }

    // React Native menelan requestLayout() Android; tanpa ini TextureView di dalam
    // PreviewView (yang ditambahkan belakangan) tetap berukuran 0x0 -> layar hitam.
    private var inLayoutPass = false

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
        active = value
        sync()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        sync()
    }

    override fun onDetachedFromWindow() {
        AirTransferState.detachView(previewView)
        super.onDetachedFromWindow()
    }

    private fun sync() {
        if (active && isAttachedToWindow) {
            AirTransferState.attachView(previewView)
        } else {
            AirTransferState.detachView(previewView)
        }
    }
}
