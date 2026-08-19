package com.smartfilemanager.storage

import android.content.Context
import android.net.Uri
import com.smartfilemanager.model.FileItem

class StorageRepository(context: Context) {
    private val saf = SafStorageManager(context)
    fun list(treeUri: Uri): List<FileItem> = saf.listChildren(treeUri)
}
