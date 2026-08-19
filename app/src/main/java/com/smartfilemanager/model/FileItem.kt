package com.smartfilemanager.model

import android.net.Uri

data class FileItem(
    val name: String,
    val uri: Uri,
    val mimeType: String?,
    val size: Long,
    val modified: Long,
    val isDirectory: Boolean
)
