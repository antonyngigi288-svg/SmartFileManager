package com.smartfilemanager.fileengine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

class FileOperations(private val context: Context) {
    fun delete(uri: Uri): Boolean = runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
    fun rename(uri: Uri, newName: String): Uri? = runCatching { DocumentsContract.renameDocument(context.contentResolver, uri, newName) }.getOrNull()
    fun share(uri: Uri, mimeType: String?) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType ?: "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share file"))
    }
}
