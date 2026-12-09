package com.airtransfer

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Target "Bagikan" Android. Di aplikasi lain (TikTok, YouTube, ...): Bagikan -> AirTransfer.
 * Link dari teks yang dibagikan disimpan sebagai "siap dikirim" oleh service.
 * Activity ini tanpa tampilan dan langsung menutup diri.
 */
class ShareReceiverActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return

        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val url = LinkPolicy.extractUrl(text)

        if (url == null) {
            Toast.makeText(this, "AirTransfer: tidak ada link pada konten ini", Toast.LENGTH_SHORT).show()
            return
        }

        if (!AirTransferState.running) {
            Toast.makeText(
                this,
                "AirTransfer belum aktif. Buka aplikasi dan tekan Start dulu",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        startService(
            Intent(this, AirTransferService::class.java)
                .setAction(AirTransferService.ACTION_LINK)
                .putExtra(AirTransferService.EXTRA_LINK, url)
        )
    }
}
