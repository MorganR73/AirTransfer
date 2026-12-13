package com.airtransfer

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale

/** Satu berkas yang dibagikan dari aplikasi lain (Manajer File, ZArchiver, dll). */
class SharedFile(val uri: Uri, val name: String, val size: Long, val mime: String)

object SharedFiles {

    private const val TAG = "SharedFiles"
    const val MAX_FILES = 64

    /** Membaca nama, ukuran, dan tipe tiap URI. Berkas yang tidak terbaca dilewati. */
    fun resolve(context: Context, uris: List<Uri>): List<SharedFile> {
        val out = ArrayList<SharedFile>()
        for (uri in uris.take(MAX_FILES)) {
            try {
                out.add(describe(context, uri))
            } catch (e: Exception) {
                Log.w(TAG, "berkas dilewati: $uri", e)
            }
        }
        return out
    }

    private fun describe(context: Context, uri: Uri): SharedFile {
        val cr = context.contentResolver
        var name: String? = null
        var size = -1L

        if (uri.scheme == "content") {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                    }
                }
        } else if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            name = f.name
            size = f.length()
        }

        val finalName = name ?: uri.lastPathSegment ?: "berkas"

        if (size < 0L) {
            size = try {
                openPfd(context, uri)?.use { it.statSize } ?: 0L
            } catch (e: Exception) {
                0L
            }
        }

        var mime = if (uri.scheme == "content") cr.getType(uri) else null
        if (mime == null) {
            val ext = finalName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        }
        return SharedFile(uri, finalName, size, mime ?: "application/octet-stream")
    }

    fun openPfd(context: Context, uri: Uri): ParcelFileDescriptor? =
        if (uri.scheme == "file") {
            ParcelFileDescriptor.open(File(uri.path ?: ""), ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            context.contentResolver.openFileDescriptor(uri, "r")
        }

    /** "340 MB", "1,2 GB", dst. */
    fun formatSize(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        val b = bytes.toDouble()
        return when {
            b >= gb -> String.format(Locale.getDefault(), "%.1f GB", b / gb)
            b >= mb -> String.format(Locale.getDefault(), "%.0f MB", b / mb)
            b >= kb -> String.format(Locale.getDefault(), "%.0f KB", b / kb)
            else -> "$bytes B"
        }
    }
}
