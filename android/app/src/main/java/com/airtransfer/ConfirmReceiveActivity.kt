package com.airtransfer

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Dialog konfirmasi di penerima untuk berkas besar (> 100 MB).
 * Jawaban dikirim ke service lewat AirTransferState.confirmCallback.
 */
class ConfirmReceiveActivity : Activity() {

    companion object {
        const val EXTRA_COUNT = "count"
        const val EXTRA_TOTAL = "total"
        private const val TIMEOUT_MS = 80_000L
    }

    private var answered = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val count = intent.getIntExtra(EXTRA_COUNT, 1)
        val size = SharedFiles.formatSize(intent.getLongExtra(EXTRA_TOTAL, 0L))
        val message = if (count <= 1) {
            "File ini memiliki ukuran $size. Terima file ini?"
        } else {
            "$count file ini memiliki ukuran total $size. Terima file ini?"
        }

        AlertDialog.Builder(this)
            .setTitle("AirTransfer")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("Ya") { _, _ -> answer(true) }
            .setNegativeButton("Tidak") { _, _ -> answer(false) }
            .show()

        handler.postDelayed({ answer(false) }, TIMEOUT_MS)
    }

    private fun answer(ok: Boolean) {
        if (answered) return
        answered = true
        handler.removeCallbacksAndMessages(null)
        AirTransferState.confirmCallback?.invoke(ok)
        AirTransferState.confirmCallback = null
        finish()
    }

    override fun onDestroy() {
        if (!answered) {
            answered = true
            AirTransferState.confirmCallback?.invoke(false)
            AirTransferState.confirmCallback = null
        }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
