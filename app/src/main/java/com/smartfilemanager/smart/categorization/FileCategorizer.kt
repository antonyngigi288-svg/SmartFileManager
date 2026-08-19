package com.smartfilemanager.smart.categorization

object FileCategorizer {
    fun category(mime: String?): String = when {
        mime?.startsWith("image/") == true -> "Images"
        mime?.startsWith("video/") == true -> "Videos"
        mime?.startsWith("audio/") == true -> "Audio"
        mime?.contains("pdf") == true || mime?.startsWith("text/") == true -> "Documents"
        else -> "Other"
    }
}
