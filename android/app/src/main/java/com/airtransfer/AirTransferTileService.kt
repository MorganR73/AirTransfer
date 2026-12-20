
package com.airtransfer

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Ubin di panel Pengaturan Cepat untuk mengaktifkan
 * dan menonaktifkan AirTransfer tanpa membuka aplikasi utama.
 *
 * ServiceStartActivity menangani pemeriksaan izin dan
 * proses memulai foreground service.
 */
class AirTransferTileService : TileService() {

    companion object {
        /** Meminta sistem memperbarui ubin. */
        fun requestRefresh(context: Context) {
            try {
                TileService.requestListeningState(
                    context,
                    ComponentName(
                        context,
                        AirTransferTileService::class.java
                    )
                )
            } catch (e: Exception) {
                // Ubin belum ditambahkan pengguna.
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            render(AirTransferState.running)
            handler.postDelayed(this, 600L)
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        handler.removeCallbacks(ticker)
        ticker.run()
    }

    override fun onStopListening() {
        handler.removeCallbacks(ticker)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()

        if (isLocked) {
            unlockAndRun {
                toggle()
            }
        } else {
            toggle()
        }
    }

    private fun toggle() {
        if (AirTransferState.running) {
            stopService(
                Intent(this, AirTransferService::class.java)
            )

            AirTransferState.reset()
            render(false)
            return
        }

        openStartActivity()
    }

    private fun openStartActivity() {
        val intent = Intent(
            this,
            ServiceStartActivity::class.java
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this,
                1,
                intent,
                PendingIntent.FLAG_IMMUTABLE or
                    PendingIntent.FLAG_UPDATE_CURRENT
            )

            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(active: Boolean) {
        val tile = qsTile ?: return

        tile.state = if (active) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }

        tile.label = "AirTransfer"

        if (Build.VERSION.SDK_INT >= 29) {
            val id = AppPrefs.get(
                this,
                AppPrefs.KEY_LANGUAGE,
                "id"
            ) == "id"

            tile.subtitle = if (active) {
                if (id) "Aktif" else "On"
            } else {
                if (id) "Nonaktif" else "Off"
            }
        }

        tile.updateTile()
    }
}
