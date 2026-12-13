package com.airtransfer

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/**
 * Target "Bagikan" Android.
 *  - Aplikasi lain (TikTok, YouTube, ...): Bagikan -> AirTransfer. Link dari teks disimpan sebagai "siap dikirim".
 *  - Manajer File (bawaan, ZArchiver, ...): Bagikan -> AirTransfer. Satu atau beberapa berkas, semua tipe.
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
        val action = intent?.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val uris = streamUris(intent)
        if (uris.isNotEmpty()) {
            handleFiles(uris)
            return
        }
        if (action != Intent.ACTION_SEND) return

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

    /** Semua URI berkas pada intent (EXTRA_STREAM dan ClipData), tanpa duplikat. */
    private fun streamUris(intent: Intent): List<Uri> {
        val out = ArrayList<Uri>()

        try {
            if (intent.action == Intent.ACTION_SEND) {
                val one: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (one != null) out.add(one)
            } else {
                val many: List<Uri>? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (many != null) out.addAll(many)
            }
        } catch (e: Exception) {
            // EXTRA_STREAM bukan Uri: abaikan, ClipData di bawah masih dicoba.
        }

        val clip = intent.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                val u = clip.getItemAt(i).uri
                if (u != null && !out.contains(u)) out.add(u)
            }
        }
        return out
    }

    private fun handleFiles(uris: List<Uri>) {
        if (!AirTransferState.running) {
            Toast.makeText(
                this,
                "AirTransfer belum aktif. Buka aplikasi dan tekan Start dulu",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // Izin baca URI hanya berlaku sementara untuk activity ini: teruskan ke service lewat ClipData.
        val clip = ClipData.newRawUri("airtransfer", uris[0])
        for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))

        val forward = Intent(this, AirTransferService::class.java).apply {
            action = AirTransferService.ACTION_FILES
            clipData = clip // setClipData() tidak mengembalikan Intent, jadi tidak bisa dirantai
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startService(forward)
    }
}
