package com.smartfilemanager.search

import com.smartfilemanager.model.FileItem

object SearchFilters {
    fun images(items: List<FileItem>) = items.filter { it.mimeType?.startsWith("image/") == true }
    fun videos(items: List<FileItem>) = items.filter { it.mimeType?.startsWith("video/") == true }
    fun audio(items: List<FileItem>) = items.filter { it.mimeType?.startsWith("audio/") == true }
    fun documents(items: List<FileItem>) = items.filter { item ->
        val m = item.mimeType.orEmpty(); m.startsWith("text/") || m.contains("pdf") || m.contains("document") || m.contains("sheet")
    }
}
