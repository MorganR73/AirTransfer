package com.airtransfer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle

/**
 * Activity tanpa tampilan yang memunculkan dialog izin rekam layar milik sistem.
 * Dipanggil service saat gestur remas tanpa berkas/link terlampir; jawabannya dikirim balik ke service.
 */
class ProjectionRequestActivity : Activity() {

    private companion object {
        const val REQUEST = 7431
    }

    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // dibuat ulang sistem: dialog sudah ada / sudah dijawab

        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            @Suppress("DEPRECATION")
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST)
        } catch (e: Exception) {
            reply(RESULT_CANCELED, null)
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST) reply(resultCode, data)
    }

    private fun reply(resultCode: Int, data: Intent?) {
        if (answered) return
        answered = true
        try {
            startService(
                Intent(this, AirTransferService::class.java)
                    .setAction(AirTransferService.ACTION_PROJECTION_RESULT)
                    .putExtra(AirTransferService.EXTRA_RESULT_CODE, resultCode)
                    .apply { if (data != null) putExtra(AirTransferService.EXTRA_DATA, data) }
            )
        } catch (e: Exception) {
            // service sudah berhenti: tidak ada yang perlu dikabari
        }
        finish()
    }

    override fun onDestroy() {
        // Ditutup sistem tanpa jawaban (mis. layar dikunci): anggap ditolak.
        if (!answered && isFinishing) reply(RESULT_CANCELED, null)
        super.onDestroy()
    }
}
