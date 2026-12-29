package com.airtransfer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.WritableMap

/**
 * JS: NativeModules.AirTransfer
 * Status mesin diambil lewat polling (tanpa event emitter) supaya sederhana dan stabil.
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
        map.putBoolean("cameraOn", AirTransferState.cameraOn)
        map.putString("pendingLink", AirTransferState.pendingLink)
        map.putString("receivedLink", AirTransferState.receivedLink)
        map.putBoolean("linkUnseen", AirTransferState.linkUnseen)
        map.putInt("historyRev", HistoryStore.rev)

        map.putBoolean("xferActive", AirTransferState.xferActive)
        map.putBoolean("xferOut", AirTransferState.xferOut)
        map.putString("xferName", AirTransferState.xferName)
        map.putString("xferPeer", AirTransferState.xferPeer)
        map.putDouble("xferDone", AirTransferState.xferDone.toDouble())
        map.putDouble("xferTotal", AirTransferState.xferTotal.toDouble())
        map.putDouble("xferSpeed", AirTransferState.xferSpeed.toDouble())
        map.putDouble("totalBytes", AppPrefs.totalBytes(reactContext).toDouble())
        map.putDouble("bestSpeed", AppPrefs.bestSpeed(reactContext).toDouble())
        map.putString("deviceName", DeviceNames.friendly(reactContext))

        val peers = Arguments.createArray()
        AirTransferState.peerNames.forEach { peers.pushString(it) }
        map.putArray("peers", peers)

        val radios = Arguments.createArray()
        StartGate.missingRadios(reactContext).forEach { radios.pushString(it.name.lowercase()) }
        map.putArray("radiosOff", radios)

        val files = AirTransferState.pendingFiles
        map.putInt("pendingFileCount", files?.size ?: 0)
        map.putString("pendingFileName", files?.firstOrNull()?.name)
        map.putDouble("pendingFileSize", (files?.sumOf { it.size } ?: 0L).toDouble())
        return map
    }

    // ------------------------------------------------------------------
    // Izin & pengaturan sistem
    // ------------------------------------------------------------------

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

    // ------------------------------------------------------------------
    // Status & kendali service
    // ------------------------------------------------------------------

    @ReactMethod
    fun getStatus(promise: Promise) {
        promise.resolve(statusMap())
    }

    /**
     * Mengaktifkan AirTransfer. Izin rekam layar TIDAK diminta di sini: baru diminta saat gestur remas
     * tanpa berkas/link terlampir, supaya tidak ada rekaman yang berjalan terus di latar belakang.
     */
    @ReactMethod
    fun start(promise: Promise) {
        if (AirTransferState.running) {
            promise.resolve(statusMap())
            return
        }
        try {
            if (StartGate.missingRadios(reactContext).isNotEmpty()) {
                // Bluetooth / Wi-Fi / Lokasi masih mati: ServiceStartActivity meminta pengguna menyalakannya lewat
                // sistem, lalu memulai layanan sendiri setelah semuanya siap.
                val intent = Intent(reactContext, ServiceStartActivity::class.java)
                val activity = reactContext.currentActivity
                if (activity != null) {
                    activity.startActivity(intent)
                } else {
                    reactContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } else {
                val intent = Intent(reactContext, AirTransferService::class.java)
                    .setAction(AirTransferService.ACTION_START)
                ContextCompat.startForegroundService(reactContext, intent)
            }
            promise.resolve(statusMap())
        } catch (e: Exception) {
            promise.reject("START_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun stop(promise: Promise) {
        reactContext.stopService(Intent(reactContext, AirTransferService::class.java))
        AirTransferState.reset()
        promise.resolve(statusMap())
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
    fun clearPendingFiles(promise: Promise) {
        AirTransferState.pendingFiles = null
        if (AirTransferState.running) {
            reactContext.startService(
                Intent(reactContext, AirTransferService::class.java)
                    .setAction(AirTransferService.ACTION_CLEAR_FILES)
            )
        }
        promise.resolve(true)
    }

    // ------------------------------------------------------------------
    // Pengaturan aplikasi
    // ------------------------------------------------------------------

    @ReactMethod
    fun getSettings(promise: Promise) {
        val map = Arguments.createMap()
        map.putString("language", AppPrefs.get(reactContext, AppPrefs.KEY_LANGUAGE, "en"))
        map.putString("theme", AppPrefs.get(reactContext, AppPrefs.KEY_THEME, "system"))
        map.putString("folderLabel", AppPrefs.folderLabel(reactContext))
        map.putBoolean("wifiLock", AppPrefs.get(reactContext, AppPrefs.KEY_WIFI_LOCK, "off") == "on")
        map.putBoolean("customFolder", AppPrefs.getTree(reactContext) != null)
        val version = try {
            @Suppress("DEPRECATION")
            reactContext.packageManager.getPackageInfo(reactContext.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        map.putString("appVersion", version)
        promise.resolve(map)
    }

    @ReactMethod
    fun setSetting(key: String, value: String, promise: Promise) {
        if (key != AppPrefs.KEY_LANGUAGE && key != AppPrefs.KEY_THEME && key != AppPrefs.KEY_WIFI_LOCK) {
            promise.reject("BAD_KEY", "Pengaturan tidak dikenal: $key")
            return
        }
        AppPrefs.set(reactContext, key, value)
        promise.resolve(true)
    }

    /** Membuka pemilih folder Android. Mengembalikan label folder baru, atau null bila dibatalkan. */
    @ReactMethod
    fun pickStorageFolder(promise: Promise) {
        val activity = reactContext.currentActivity
        if (activity == null) {
            promise.reject("NO_ACTIVITY", "Activity tidak tersedia")
            return
        }
        try {
            FolderBridge.callback = { uri ->
                if (uri == null) {
                    promise.resolve(null)
                } else {
                    try {
                        // Lepas izin folder lama, simpan izin permanen untuk folder baru.
                        AppPrefs.getTree(reactContext)?.let { old ->
                            try {
                                reactContext.contentResolver.releasePersistableUriPermission(
                                    Uri.parse(old),
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                )
                            } catch (e: Exception) {
                                // abaikan
                            }
                        }
                        reactContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                        AppPrefs.setTree(reactContext, uri.toString())
                        promise.resolve(AppPrefs.folderLabel(reactContext))
                    } catch (e: Exception) {
                        promise.reject("FOLDER_ERROR", e.message, e)
                    }
                }
            }

            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, FolderBridge.REQUEST_CODE)
        } catch (e: Exception) {
            FolderBridge.callback = null
            promise.reject("FOLDER_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun resetStorageFolder(promise: Promise) {
        AppPrefs.getTree(reactContext)?.let { old ->
            try {
                reactContext.contentResolver.releasePersistableUriPermission(
                    Uri.parse(old),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (e: Exception) {
                // abaikan
            }
        }
        AppPrefs.setTree(reactContext, null)
        promise.resolve(AppPrefs.folderLabel(reactContext))
    }

    // ------------------------------------------------------------------
    // Riwayat
    // ------------------------------------------------------------------

    @ReactMethod
    fun getHistory(promise: Promise) {
        promise.resolve(HistoryStore.json(reactContext))
    }

    @ReactMethod
    fun removeHistoryItem(id: String, promise: Promise) {
        HistoryStore.remove(reactContext, id)
        promise.resolve(true)
    }

    @ReactMethod
    fun clearHistory(promise: Promise) {
        HistoryStore.clear(reactContext)
        promise.resolve(true)
    }

    @ReactMethod
    fun openHistoryItem(id: String, promise: Promise) {
        val item = HistoryStore.find(reactContext, id)
        if (item == null) {
            promise.reject("NOT_FOUND", "Item tidak ditemukan")
            return
        }

        try {
            val intent = if (item.kind == "link" && item.url != null) {
                Intent(Intent.ACTION_VIEW, Uri.parse(item.url))
            } else {
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(Uri.parse(item.uri), item.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            reactContext.startActivity(intent)
            promise.resolve(true)
        } catch (e: ActivityNotFoundException) {
            promise.reject("NO_APP", "Tidak ada aplikasi untuk membuka item ini", e)
        } catch (e: Exception) {
            promise.reject("OPEN_ERROR", e.message, e)
        }
    }
}
