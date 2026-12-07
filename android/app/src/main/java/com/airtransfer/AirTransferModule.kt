package com.airtransfer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.WritableMap

/**
 * JS: NativeModules.AirTransfer.start() / stop() / getStatus()
 * Status diambil lewat polling (tanpa event emitter) supaya sederhana dan stabil.
 */
class AirTransferModule(
    private val reactContext: ReactApplicationContext
) : ReactContextBaseJavaModule(reactContext) {

    override fun getName() = "AirTransfer"

    private fun statusMap(): WritableMap {
        val map = Arguments.createMap()
        map.putBoolean("running", AirTransferState.running)
        map.putString("state", AirTransferState.state)
        map.putString("message", AirTransferState.message)
        map.putString("gesture", AirTransferState.gesture)
        map.putBoolean("projection", AirTransferState.projectionActive)
        map.putString("shotPath", AirTransferState.shotPath)
        map.putDouble("shotTime", AirTransferState.shotTime.toDouble())
        map.putString("receivedName", AirTransferState.receivedName)
        map.putString("receivedUri", AirTransferState.receivedUri)
        map.putDouble("receivedTime", AirTransferState.receivedTime.toDouble())
        return map
    }

    @ReactMethod
    fun getStatus(promise: Promise) {
        promise.resolve(statusMap())
    }

    @ReactMethod
    fun start(promise: Promise) {
        if (AirTransferState.running) {
            promise.resolve(statusMap())
            return
        }

        val activity = reactContext.currentActivity
        if (activity == null) {
            promise.reject("NO_ACTIVITY", "Activity tidak tersedia")
            return
        }

        try {
            val manager = reactContext
                .getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

            ProjectionBridge.callback = { resultCode, data ->
                launchService(resultCode, data)
                promise.resolve(statusMap())
            }

            @Suppress("DEPRECATION")
            activity.startActivityForResult(
                manager.createScreenCaptureIntent(),
                ProjectionBridge.REQUEST_CODE
            )
        } catch (e: Exception) {
            ProjectionBridge.callback = null
            promise.reject("PROJECTION_ERROR", e.message, e)
        }
    }

    private fun launchService(resultCode: Int, data: Intent?) {
        val intent = Intent(reactContext, AirTransferService::class.java).apply {
            action = AirTransferService.ACTION_START
            // Kalau pengguna menolak rekam layar, service tetap jalan sebagai penerima saja.
            if (resultCode == Activity.RESULT_OK && data != null) {
                putExtra(AirTransferService.EXTRA_RESULT_CODE, resultCode)
                putExtra(AirTransferService.EXTRA_DATA, data)
            }
        }
        ContextCompat.startForegroundService(reactContext, intent)
    }

    @ReactMethod
    fun stop(promise: Promise) {
        reactContext.stopService(Intent(reactContext, AirTransferService::class.java))
        AirTransferState.reset()
        promise.resolve(statusMap())
    }
}
