package com.airtransfer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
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
        map.putString("log", AirTransferState.logText())
        map.putString("gesture", AirTransferState.gesture)
        map.putDouble("openness", AirTransferState.openness.toDouble())
        map.putInt("fps", AirTransferState.fps)
        map.putInt("inferMs", AirTransferState.inferMs)
        map.putString("frameSize", AirTransferState.frameSize)
        map.putString("powerMode", AirTransferState.powerMode)
        map.putBoolean("projection", AirTransferState.projectionActive)
        map.putBoolean("cameraOn", AirTransferState.cameraOn)
        map.putString("shotPath", AirTransferState.shotPath)
        map.putDouble("shotTime", AirTransferState.shotTime.toDouble())
        map.putString("receivedName", AirTransferState.receivedName)
        map.putString("receivedUri", AirTransferState.receivedUri)
        map.putString("pendingLink", AirTransferState.pendingLink)
        map.putString("receivedLink", AirTransferState.receivedLink)
        map.putBoolean("linkUnseen", AirTransferState.linkUnseen)
        map.putDouble("receivedTime", AirTransferState.receivedTime.toDouble())
        map.putBoolean("receivedUnseen", AirTransferState.receivedUnseen)
        return map
    }

    @ReactMethod
    fun canDrawOverlays(promise: Promise) {
        promise.resolve(Settings.canDrawOverlays(reactContext))
    }

    @ReactMethod
    fun openOverlaySettings(promise: Promise) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + reactContext.packageName)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            reactContext.startActivity(intent)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("OVERLAY_SETTINGS", e.message, e)
        }
    }

    @ReactMethod
    fun markLinkSeen(promise: Promise) {
        AirTransferState.linkUnseen = false
        promise.resolve(true)
    }

    @ReactMethod
    fun clearPendingLink(promise: Promise) {
        AirTransferState.pendingLink = null
        if (AirTransferState.running) {
            reactContext.startService(
                Intent(reactContext, AirTransferService::class.java)
                    .setAction(AirTransferService.ACTION_CLEAR_LINK)
            )
        }
        promise.resolve(true)
    }

    @ReactMethod
    fun markReceivedSeen(promise: Promise) {
        AirTransferState.receivedUnseen = false
        promise.resolve(true)
    }

    @ReactMethod
    fun isIgnoringBatteryOptimizations(promise: Promise) {
        val pm = reactContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        promise.resolve(pm.isIgnoringBatteryOptimizations(reactContext.packageName))
    }

    @ReactMethod
    fun requestIgnoreBatteryOptimizations(promise: Promise) {
        try {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + reactContext.packageName)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            reactContext.startActivity(intent)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("BATTERY_SETTINGS", e.message, e)
        }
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

                // Beri waktu service naik ke foreground (saat app masih terlihat),
                // lalu sembunyikan app supaya hanya bubble yang tampak.
                if (Settings.canDrawOverlays(reactContext)) {
                    Handler(Looper.getMainLooper()).postDelayed({
                        reactContext.currentActivity?.moveTaskToBack(true)
                    }, 1_500L)
                }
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
