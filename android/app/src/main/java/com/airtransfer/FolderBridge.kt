package com.airtransfer

import android.content.Intent
import android.net.Uri

/** Meneruskan hasil pemilih folder (ACTION_OPEN_DOCUMENT_TREE) dari MainActivity ke modul React Native. */
object FolderBridge {
    const val REQUEST_CODE = 7422

    var callback: ((Uri?) -> Unit)? = null

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_CODE) return
        val cb = callback
        callback = null
        cb?.invoke(if (resultCode == android.app.Activity.RESULT_OK) data?.data else null)
    }
}
