package com.airtransfer

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.facebook.react.uimanager.ThemedReactContext

class CameraPreviewView(
    context: ThemedReactContext
) : FrameLayout(context) {

    private val previewView = PreviewView(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var previewUseCase: Preview? = null

    private var active = false
    private var cameraStarting = false

    init {
        previewView.layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        previewView.implementationMode =
            PreviewView.ImplementationMode.COMPATIBLE

        addView(previewView)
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

    private fun startCamera() {
        if (cameraStarting || cameraProvider != null) return

        val reactContext = context as? ThemedReactContext ?: return

        val activity = reactContext
            .reactApplicationContext
            .currentActivity ?: return

        val lifecycleOwner = activity as? LifecycleOwner ?: return

        cameraStarting = true

        val future = ProcessCameraProvider.getInstance(reactContext)

        future.addListener({

            cameraStarting = false

            if (!active || !isAttachedToWindow) {
                return@addListener
            }

            try {
                val provider = future.get()

                val hasFrontCamera = provider.hasCamera(
                    CameraSelector.DEFAULT_FRONT_CAMERA
                )

                Log.d(
                    "AirTransferCamera",
                    "Front camera available: $hasFrontCamera"
                )

                if (!hasFrontCamera) return@addListener

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                provider.unbindAll()

                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview
                )

                cameraProvider = provider
                previewUseCase = preview

                Log.d(
                    "AirTransferCamera",
                    "Camera successfully bound"
                )

            } catch (error: Exception) {
                Log.e(
                    "AirTransferCamera",
                    "Failed to start camera",
                    error
                )
            }

        }, ContextCompat.getMainExecutor(reactContext))
    }

    private fun stopCamera() {
        previewUseCase?.let { useCase ->
            cameraProvider?.unbind(useCase)
        }

        previewUseCase = null
        cameraProvider = null
    }

    override fun onDetachedFromWindow() {
        stopCamera()
        super.onDetachedFromWindow()
    }
}