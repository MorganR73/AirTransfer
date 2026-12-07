package com.airtransfer

import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.annotations.ReactProp

class CameraPreviewManager : SimpleViewManager<CameraPreviewView>() {

    override fun getName() = "CameraPreview"

    override fun createViewInstance(
        context: ThemedReactContext
    ): CameraPreviewView {
        return CameraPreviewView(context)
    }

    @ReactProp(name = "active", defaultBoolean = false)
    fun setCameraActive(
        view: CameraPreviewView,
        active: Boolean
    ) {
        view.setActive(active)
    }

    override fun onDropViewInstance(view: CameraPreviewView) {
        view.setActive(false)
        super.onDropViewInstance(view)
    }
}
